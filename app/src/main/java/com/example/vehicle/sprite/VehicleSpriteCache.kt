package com.example.vehicle.sprite

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Bounded LRU sprite cache for pre-rendered Saipa Quick v2 WebP layers.
 * - Retains up to 12 full 640x400 orbit frames in memory (configurable for tests).
 * - Prefetches 4-6 adjacent orbit frames in motion direction on a background thread.
 * - Loads component patches, lamp glows, bootlamps, and ground pool textures lazily into an overlay LRU.
 * - Reuses evicted mutable 640x400 Bitmaps via BitmapFactory.Options.inBitmap.
 */
class VehicleSpriteCache(
    private val assets: AssetManager,
    private val maxOrbitEntries: Int = DEFAULT_ORBIT_LRU_SIZE,
    private val maxOverlayEntries: Int = DEFAULT_OVERLAY_LRU_SIZE,
    private val decodeOverride: ((String, Bitmap?) -> Bitmap?)? = null
) : AutoCloseable {
    private val reusableOrbitPool = ArrayDeque<Bitmap>(MAX_REUSABLE_POOL)
    private val poolLock = Any()

    private val orbitCache = object : LruCache<String, Bitmap>(maxOrbitEntries.coerceIn(4, 48)) {
        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            if (evicted && newValue == null && !oldValue.isRecycled && oldValue.isMutable) {
                synchronized(poolLock) {
                    if (reusableOrbitPool.size < MAX_REUSABLE_POOL) {
                        reusableOrbitPool.addLast(oldValue)
                    }
                }
            }
        }
    }

    private val overlayCache = LruCache<String, Bitmap>(maxOverlayEntries.coerceAtLeast(16))
    private val pinnedBaseBitmaps = ConcurrentHashMap<String, Bitmap>()
    private val pinnedPathBitmaps = ConcurrentHashMap<String, Bitmap>()
    private val pendingPins = ConcurrentHashMap<String, ConcurrentHashMap<String, Bitmap>>()
    @Volatile
    private var lastPinnedPathSignature: Int = 0
    private val inFlight = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val decodeIdleMonitor = Object()
    // Access is guarded by decodeIdleMonitor together with inFlight to keep API-23 compatibility
    // and make listener registration/completion atomic for each asset path.
    private val listeners = mutableMapOf<String, MutableList<() -> Unit>>()
    private val decoderExecutor: ExecutorService = Executors.newFixedThreadPool(4) { runnable ->
        Thread(runnable, "QuickSpriteDecode").apply { isDaemon = true }
    }

    @Volatile
    var orbitHits: Int = 0
        private set

    @Volatile
    var orbitMisses: Int = 0
        private set

    fun orbitCacheCount(): Int = orbitCache.size()
    fun overlayCacheCount(): Int = overlayCache.size()
    fun pinnedAssetCount(): Int = pinnedBaseBitmaps.size + pinnedPathBitmaps.size

    /**
     * Waits until every decode request submitted before this call has completed.
     * Useful for deterministic cache validation and controlled shutdown; production rendering
     * remains fully asynchronous.
     */
    fun awaitIdle(timeoutMillis: Long = 5_000L): Boolean {
        require(timeoutMillis >= 0L) { "timeoutMillis must not be negative" }
        val deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis)
        synchronized(decodeIdleMonitor) {
            while (inFlight.isNotEmpty()) {
                val remainingNanos = deadlineNanos - System.nanoTime()
                if (remainingNanos <= 0L) return false
                TimeUnit.NANOSECONDS.timedWait(decodeIdleMonitor, remainingNanos)
            }
        }
        return true
    }

    /**
     * Stops this cache's private decoder pool. Shared application caches are not closed while in use.
     */
    override fun close() {
        decoderExecutor.shutdown()
        if (!decoderExecutor.awaitTermination(2, TimeUnit.SECONDS)) {
            decoderExecutor.shutdownNow()
        }
    }

    private fun lookupMemoryOrbit(assetPath: String): Bitmap? {
        pinnedBaseBitmaps[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        pinnedPathBitmaps[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        return orbitCache.get(assetPath)?.takeIf { !it.isRecycled }
    }

    private fun lookupMemoryOverlay(assetPath: String): Bitmap? {
        pinnedBaseBitmaps[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        pinnedPathBitmaps[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        return overlayCache.get(assetPath)?.takeIf { !it.isRecycled }
    }

    /**
     * Exact cache lookup without wrong-angle fallback — used to verify ready frames without
     * decoding synchronously on the UI draw thread.
     */
    fun peekOrbitFrame(manifest: VehicleSpriteManifest, orbitIndex: Int): Bitmap? {
        val count = manifest.orbitAssetPaths.size
        if (count == 0) return null
        val normalized = ((orbitIndex % count) + count) % count
        return lookupMemoryOrbit(manifest.orbitAssetPaths[normalized])
    }

    fun isOverlayCached(assetPath: String): Boolean = lookupMemoryOverlay(assetPath) != null

    /**
     * Resolves an already-decoded orbit frame index ready to draw on the UI thread without decoding
     * synchronously. If [orbitIndex] is missing, queues its background decode and returns the closest
     * cached orbit index so ground pools, body, patches, and lamps always match one exact angle.
     */
    fun resolveReadyOrbitIndex(
        manifest: VehicleSpriteManifest,
        orbitIndex: Int,
        onDecoded: () -> Unit
    ): Int? {
        val count = manifest.orbitAssetPaths.size
        if (count == 0) return null
        val normalized = ((orbitIndex % count) + count) % count
        val key = manifest.orbitAssetPaths[normalized]

        if (lookupMemoryOrbit(key) != null) {
            orbitHits++
            return normalized
        }

        orbitMisses++
        requestAsyncDecode(key, isOrbitFrame = true, onDecoded = onDecoded)

        var bestIdx: Int? = null
        var bestDist = Int.MAX_VALUE
        fun considerPath(path: String, bmp: Bitmap) {
            if (bmp.isRecycled) return
            val idx = manifest.orbitAssetPaths.indexOf(path)
            if (idx >= 0) {
                val rawDiff = abs(idx - normalized)
                val dist = minOf(rawDiff, count - rawDiff)
                if (dist < bestDist) {
                    bestDist = dist
                    bestIdx = idx
                }
            }
        }
        for ((path, bmp) in orbitCache.snapshot()) considerPath(path, bmp)
        for ((path, bmp) in pinnedPathBitmaps) considerPath(path, bmp)
        for ((path, bmp) in pinnedBaseBitmaps) considerPath(path, bmp)
        return bestIdx
    }

    fun getOrbitFrameOrRequest(
        manifest: VehicleSpriteManifest,
        orbitIndex: Int,
        onDecoded: () -> Unit
    ): Bitmap? {
        val readyIdx = resolveReadyOrbitIndex(manifest, orbitIndex, onDecoded) ?: return null
        return peekOrbitFrame(manifest, readyIdx)
    }

    /**
     * Permanently pins parked (90° = 12) & driving (0° = 0) base frames, their lamp layers, and all
     * ground pool textures in memory (Rule 7 of Section 5-b).
     */
    fun pinBaseModeAssets(manifest: VehicleSpriteManifest) {
        val count = manifest.orbitAssetPaths.size
        if (count == 0) return
        for (baseIdx in intArrayOf(12, 0)) {
            val idx = ((baseIdx % count) + count) % count
            pinOrbitTo(manifest.orbitAssetPaths[idx], pinnedBaseBitmaps)
            manifest.layersByFrame[idx]?.values?.forEach { layer ->
                pinOverlayTo(layer.assetPath, pinnedBaseBitmaps)
            }
        }
        manifest.ground.textures.values.forEach { texPath ->
            pinOverlayTo(texPath, pinnedBaseBitmaps)
        }
    }

    /**
     * Pins frames and active overlays along an upcoming rotation/return schedule path so none are
     * evicted by LRU mid-rotation (Rule 7 of Section 5-b).
     */
    fun pinSchedulePathFrames(
        manifest: VehicleSpriteManifest,
        pathFrames: IntArray,
        stateMachine: VehicleShowcaseStateMachine? = null
    ) {
        val sig = pathFrames.contentHashCode()
        if (sig == lastPinnedPathSignature || pathFrames.isEmpty()) return
        lastPinnedPathSignature = sig
        pinnedPathBitmaps.clear()

        val count = manifest.orbitAssetPaths.size
        if (count == 0) return
        for (rawIdx in pathFrames) {
            val idx = ((rawIdx % count) + count) % count
            pinOrbitTo(manifest.orbitAssetPaths[idx], pinnedPathBitmaps)
            if (stateMachine != null) {
                val plan = stateMachine.buildFrameCompositePlan(manifest, idx)
                for (pool in plan.groundPools) pinOverlayTo(pool.assetPath, pinnedPathBitmaps)
                for (patch in plan.patches) pinOverlayTo(patch.layer.assetPath, pinnedPathBitmaps)
                for (lamp in plan.lamps) pinOverlayTo(lamp.layer.assetPath, pinnedPathBitmaps)
            }
        }
    }

    private fun pinOrbitTo(assetPath: String, targetMap: ConcurrentHashMap<String, Bitmap>) {
        val existing = lookupMemoryOrbit(assetPath)
        if (existing != null) {
            targetMap.putIfAbsent(assetPath, existing)
        } else {
            requestAsyncDecode(assetPath, isOrbitFrame = true, pinTarget = targetMap, onDecoded = null)
        }
    }

    private fun pinOverlayTo(assetPath: String, targetMap: ConcurrentHashMap<String, Bitmap>) {
        val existing = lookupMemoryOverlay(assetPath)
        if (existing != null) {
            targetMap.putIfAbsent(assetPath, existing)
        } else {
            requestAsyncDecode(assetPath, isOrbitFrame = false, pinTarget = targetMap, onDecoded = null)
        }
    }

    fun prewarmOrbitFrame(manifest: VehicleSpriteManifest, orbitIndex: Int) {
        val count = manifest.orbitAssetPaths.size
        if (count == 0) return
        val normalized = ((orbitIndex % count) + count) % count
        val key = manifest.orbitAssetPaths[normalized]
        if (lookupMemoryOrbit(key) == null) {
            requestAsyncDecode(key, isOrbitFrame = true, onDecoded = null)
        }
    }

    fun prewarmStartupFrames(manifest: VehicleSpriteManifest) {
        pinBaseModeAssets(manifest)
        // Priority order: initial angle (225°=30) & parked angle (90°=12), then sweep 30..47, 0..12, and ±8 around parked
        prewarmOrbitFrame(manifest, 30)
        prewarmOrbitFrame(manifest, 12)
        for (offset in 1..30) {
            prewarmOrbitFrame(manifest, (30 + offset) % 48)
        }
        for (offset in 1..8) {
            prewarmOrbitFrame(manifest, 12 + offset)
            prewarmOrbitFrame(manifest, 12 - offset)
        }
    }

    fun prewarmDirectionalOrbitFrames(
        manifest: VehicleSpriteManifest,
        currentIndex: Int,
        directionSign: Int,
        aheadCount: Int = 8,
        stateMachine: VehicleShowcaseStateMachine? = null
    ) {
        val count = manifest.orbitAssetPaths.size.coerceAtLeast(1)
        val stepDir = if (directionSign < 0) -1 else 1
        val radius = aheadCount.coerceIn(1, 8)
        // Warm ±radius adjacent frames around currentIndex, prioritizing direction of motion
        for (offset in 1..radius) {
            val aheadIdx = (((currentIndex + stepDir * offset) % count) + count) % count
            prewarmOrbitFrame(manifest, aheadIdx)
            val behindIdx = (((currentIndex - stepDir * offset) % count) + count) % count
            prewarmOrbitFrame(manifest, behindIdx)

            if (stateMachine != null) {
                val aheadPlan = stateMachine.buildFrameCompositePlan(manifest, aheadIdx)
                for (pool in aheadPlan.groundPools) prewarmOverlay(pool.assetPath)
                for (patch in aheadPlan.patches) prewarmOverlay(patch.layer.assetPath)
                for (lamp in aheadPlan.lamps) prewarmOverlay(lamp.layer.assetPath)
                if (offset <= 4) {
                    val behindPlan = stateMachine.buildFrameCompositePlan(manifest, behindIdx)
                    for (pool in behindPlan.groundPools) prewarmOverlay(pool.assetPath)
                    for (patch in behindPlan.patches) prewarmOverlay(patch.layer.assetPath)
                    for (lamp in behindPlan.lamps) prewarmOverlay(lamp.layer.assetPath)
                }
            }
        }
    }

    fun getOverlayOrRequest(assetPath: String, onDecoded: () -> Unit): Bitmap? {
        lookupMemoryOverlay(assetPath)?.let { return it }
        requestAsyncDecode(assetPath, isOrbitFrame = false, onDecoded = onDecoded)
        return null
    }

    fun prewarmOverlay(assetPath: String) {
        if (lookupMemoryOverlay(assetPath) == null) {
            requestAsyncDecode(assetPath, isOrbitFrame = false, onDecoded = null)
        }
    }

    private fun requestAsyncDecode(
        assetPath: String,
        isOrbitFrame: Boolean,
        pinTarget: ConcurrentHashMap<String, Bitmap>? = null,
        onDecoded: (() -> Unit)?
    ) {
        if (pinTarget != null) {
            pendingPins[assetPath] = pinTarget
        }
        val shouldStartDecode = synchronized(decodeIdleMonitor) {
            if (onDecoded != null) {
                val callbacks = listeners.getOrPut(assetPath) { mutableListOf() }
                if (callbacks.size < MAX_LISTENERS_PER_ASSET) {
                    callbacks.add(onDecoded)
                }
            }
            inFlight.add(assetPath)
        }
        if (!shouldStartDecode) return

        try {
            decoderExecutor.execute {
                try {
                    val activePin = pinTarget ?: pendingPins.remove(assetPath)
                    val decoded = decodeAssetBitmap(assetPath, allowPoolReuse = isOrbitFrame && activePin == null)
                    if (decoded != null) {
                        val resolvedPin = pendingPins.remove(assetPath) ?: activePin
                        if (resolvedPin != null) {
                            resolvedPin[assetPath] = decoded
                        } else if (isOrbitFrame) {
                            orbitCache.put(assetPath, decoded)
                        } else {
                            overlayCache.put(assetPath, decoded)
                        }
                    }
                } catch (_: Throwable) {
                    pendingPins.remove(assetPath)
                } finally {
                    finishDecodeRequest(assetPath)
                }
            }
        } catch (_: RejectedExecutionException) {
            pendingPins.remove(assetPath)
            finishDecodeRequest(assetPath)
        }
    }

    /**
     * Drains callbacks while the request remains marked in-flight. A callback may enqueue another
     * listener for the same asset; the loop captures it before atomically closing the request.
     * This prevents a callback from being stranded between listener removal and inFlight removal.
     */
    private fun finishDecodeRequest(assetPath: String) {
        var nextCallbackIndex = 0
        while (true) {
            val nextCallback = synchronized(decodeIdleMonitor) {
                val callbacks = listeners[assetPath]
                if (callbacks == null || nextCallbackIndex >= callbacks.size) {
                    listeners.remove(assetPath)
                    inFlight.remove(assetPath)
                    if (inFlight.isEmpty()) decodeIdleMonitor.notifyAll()
                    null
                } else {
                    callbacks[nextCallbackIndex++]
                }
            } ?: return

            try {
                nextCallback()
            } catch (_: Throwable) {
            }
        }
    }

    private fun decodeAssetBitmap(assetPath: String, allowPoolReuse: Boolean): Bitmap? {
        val reusedTarget = if (allowPoolReuse) pollReusableBitmap() else null
        decodeOverride?.let { override ->
            val custom = override(assetPath, reusedTarget)
            if (custom != null) return custom
        }

        if (reusedTarget != null) {
            val opts = BitmapFactory.Options().apply {
                inMutable = true
                inSampleSize = 1
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inBitmap = reusedTarget
            }
            val reusedResult = runCatching {
                assets.open(assetPath).use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.getOrNull()
            if (reusedResult != null) return reusedResult
            synchronized(poolLock) {
                if (!reusedTarget.isRecycled && reusableOrbitPool.size < MAX_REUSABLE_POOL) {
                    reusableOrbitPool.addLast(reusedTarget)
                }
            }
        }

        val fallbackOpts = BitmapFactory.Options().apply {
            inMutable = allowPoolReuse
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return assets.open(assetPath).use { stream ->
            BitmapFactory.decodeStream(stream, null, fallbackOpts)
        }
    }

    private fun pollReusableBitmap(): Bitmap? {
        synchronized(poolLock) {
            while (reusableOrbitPool.isNotEmpty()) {
                val candidate = reusableOrbitPool.removeFirst()
                if (!candidate.isRecycled) return candidate
            }
            return null
        }
    }

    fun clear() {
        orbitCache.evictAll()
        overlayCache.evictAll()
        pinnedBaseBitmaps.clear()
        pinnedPathBitmaps.clear()
        lastPinnedPathSignature = 0
        synchronized(poolLock) {
            reusableOrbitPool.clear()
        }
    }

    companion object {
        const val DEFAULT_ORBIT_LRU_SIZE = 32
        const val DEFAULT_OVERLAY_LRU_SIZE = 96
        private const val MAX_REUSABLE_POOL = 8
        private const val MAX_LISTENERS_PER_ASSET = 4

        @Volatile
        private var sharedInstance: VehicleSpriteCache? = null

        fun shared(context: Context): VehicleSpriteCache {
            sharedInstance?.let { return it }
            return synchronized(this) {
                sharedInstance ?: VehicleSpriteCache(context.applicationContext.assets).also {
                    sharedInstance = it
                }
            }
        }
    }
}
