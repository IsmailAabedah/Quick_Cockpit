package com.example.vehicle.sprite

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Memory-aware LRU cache for the active 640x400 Quick Pack 3 WebP sprite layers.
 * - Keeps a small byte-bounded idle working set; scheduled motion assets are pinned only for the
 *   lifetime of the schedule so the startup spin and automatic camera transitions remain seamless.
 * - Keeps the parked/driving base frames and their required base overlays available.
 * - Loads all sprite layers asynchronously and reuses a very small number of mutable orbit bitmaps.
 * - Reports unique retained bitmap bytes for diagnostics and deterministic tests.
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
            if (evicted && newValue == null &&
                !pinnedBaseBitmaps.containsKey(key) &&
                !pinnedVisibleOrbitBitmaps.containsKey(key) &&
                !pinnedPathOrbitBitmaps.containsKey(key) &&
                !oldValue.isRecycled && oldValue.isMutable
            ) {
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
    private val pinnedVisibleOrbitBitmaps = ConcurrentHashMap<String, Bitmap>()
    private val pinnedVisibleOverlayBitmaps = ConcurrentHashMap<String, Bitmap>()
    private val pendingVisibleOverlayBitmaps = ConcurrentHashMap<String, Bitmap>()
    private val pinnedPathOrbitBitmaps = ConcurrentHashMap<String, Bitmap>()
    private val pinnedPathOverlayBitmaps = ConcurrentHashMap<String, Bitmap>()
    private val requestedBasePins = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val requestedPathOrbitPins = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val requestedPathOverlayPins = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val pinLock = Any()
    @Volatile
    private var lastPinnedPathSignature: Int = 0
    private val inFlight = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val decodeIdleMonitor = Object()
    // Access is guarded by decodeIdleMonitor together with inFlight to keep API-23 compatibility
    // and make listener registration/completion atomic for each asset path.
    private val listeners = mutableMapOf<String, MutableList<() -> Unit>>()
    private val decoderExecutor = ThreadPoolExecutor(
        DECODE_WORKER_COUNT,
        DECODE_WORKER_COUNT,
        0L,
        TimeUnit.MILLISECONDS,
        ArrayBlockingQueue<Runnable>(DECODE_QUEUE_CAPACITY),
        { runnable -> Thread(runnable, "QuickSpriteDecode").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy()
    )

    @Volatile
    var orbitHits: Int = 0
        private set

    @Volatile
    var orbitMisses: Int = 0
        private set

    fun orbitCacheCount(): Int = orbitCache.size()
    fun overlayCacheCount(): Int = overlayCache.size()
    fun pinnedAssetCount(): Int = pinnedBaseBitmaps.size + pinnedVisibleOrbitBitmaps.size +
        pinnedVisibleOverlayBitmaps.size + pendingVisibleOverlayBitmaps.size +
        pinnedPathOrbitBitmaps.size + pinnedPathOverlayBitmaps.size
    fun schedulePinnedAssetCount(): Int = pinnedPathOrbitBitmaps.size + pinnedPathOverlayBitmaps.size +
        requestedPathOrbitPins.size + requestedPathOverlayPins.size
    fun decodeQueueSize(): Int = decoderExecutor.queue.size

    /** Bytes in the unpinned orbit LRU, excluding the small reusable bitmap pool. */
    fun orbitCacheBytes(): Long = orbitCache.snapshot().values.fold(0L) { total, bitmap ->
        total + bitmapAllocationBytes(bitmap)
    }

    /** Bytes in the unpinned overlay LRU. */
    fun overlayCacheBytes(): Long = overlayCache.snapshot().values.fold(0L) { total, bitmap ->
        total + bitmapAllocationBytes(bitmap)
    }

    /**
     * Counts each retained Bitmap allocation exactly once even when the same bitmap is referenced
     * by an LRU and one or more pin maps.
     */
    fun retainedBitmapBytes(): Long {
        val seen = Collections.newSetFromMap(IdentityHashMap<Bitmap, Boolean>())
        var total = 0L
        fun include(bitmap: Bitmap) {
            if (!bitmap.isRecycled && seen.add(bitmap)) total += bitmapAllocationBytes(bitmap)
        }

        orbitCache.snapshot().values.forEach(::include)
        overlayCache.snapshot().values.forEach(::include)
        pinnedBaseBitmaps.values.forEach(::include)
        pinnedVisibleOrbitBitmaps.values.forEach(::include)
        pinnedVisibleOverlayBitmaps.values.forEach(::include)
        pendingVisibleOverlayBitmaps.values.forEach(::include)
        pinnedPathOrbitBitmaps.values.forEach(::include)
        pinnedPathOverlayBitmaps.values.forEach(::include)
        synchronized(poolLock) {
            reusableOrbitPool.forEach(::include)
        }
        return total
    }

    /**
     * Starts a new visible composite and pins the exact base bitmap already selected for drawing.
     * Passing the resolved bitmap avoids a race with asynchronous LRU eviction between lookup and
     * the visible pin being installed.
     */
    fun beginVisibleComposite(orbitAssetPath: String?, orbitBitmap: Bitmap?) {
        synchronized(pinLock) {
            pinnedVisibleOrbitBitmaps.clear()
            pendingVisibleOverlayBitmaps.clear()
            if (orbitAssetPath != null && orbitBitmap != null && !orbitBitmap.isRecycled) {
                pinnedVisibleOrbitBitmaps[orbitAssetPath] = orbitBitmap
            }
        }
    }

    /** Atomically publishes only the overlay bitmaps actually used by the just-finished draw. */
    fun finishVisibleComposite() {
        synchronized(pinLock) {
            pinnedVisibleOverlayBitmaps.clear()
            pinnedVisibleOverlayBitmaps.putAll(pendingVisibleOverlayBitmaps)
            pendingVisibleOverlayBitmaps.clear()
        }
    }

    /**
     * Convenience helper for deterministic tests and non-Canvas consumers. The Canvas renderer
     * uses beginVisibleComposite/finishVisibleComposite while getOverlayOrRequest pins layers.
     */
    fun retainVisibleComposite(orbitAssetPath: String?, overlayAssetPaths: Collection<String>) {
        synchronized(pinLock) {
            val visibleOrbit = orbitAssetPath?.let { lookupMemoryOrbit(it) }
            val visibleOverlays = LinkedHashMap<String, Bitmap>()
            for (path in overlayAssetPaths) {
                lookupMemoryOverlay(path)?.let { visibleOverlays[path] = it }
            }
            pinnedVisibleOrbitBitmaps.clear()
            pinnedVisibleOverlayBitmaps.clear()
            if (orbitAssetPath != null && visibleOrbit != null) {
                pinnedVisibleOrbitBitmaps[orbitAssetPath] = visibleOrbit
            }
            pinnedVisibleOverlayBitmaps.putAll(visibleOverlays)
            pendingVisibleOverlayBitmaps.clear()
        }
    }

    /**
     * Frees optional idle LRUs and reusable decode buffers while preserving permanent base pins,
     * active schedule pins, and the currently visible composite.
     */
    fun trimOptionalMemory() {
        synchronized(pinLock) {
            orbitCache.evictAll()
            overlayCache.evictAll()
            synchronized(poolLock) {
                reusableOrbitPool.clear()
            }
        }
    }

    private fun bitmapAllocationBytes(bitmap: Bitmap): Long {
        if (bitmap.isRecycled) return 0L
        return runCatching { bitmap.allocationByteCount.toLong() }
            .getOrDefault(bitmap.byteCount.toLong())
    }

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
        pinnedVisibleOrbitBitmaps[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        pinnedPathOrbitBitmaps[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        return orbitCache.get(assetPath)?.takeIf { !it.isRecycled }
    }

    private fun lookupMemoryOverlay(assetPath: String): Bitmap? {
        pinnedBaseBitmaps[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        pinnedVisibleOverlayBitmaps[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        pendingVisibleOverlayBitmaps[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        pinnedPathOverlayBitmaps[assetPath]?.takeIf { !it.isRecycled }?.let { return it }
        return overlayCache.get(assetPath)?.takeIf { !it.isRecycled }
    }

    /**
     * Exact cache lookup without wrong-angle fallback — used to verify ready frames without
     * decoding synchronously on the UI draw thread.
     */
    /**
     * Acquires and visibly pins the exact frame selected for the next Canvas draw. The returned
     * bitmap cannot be recycled into the inBitmap pool while the current composite is displayed.
     */
    fun acquireOrbitFrameForDisplay(manifest: VehicleSpriteManifest, orbitIndex: Int): Bitmap? {
        val count = manifest.orbitAssetPaths.size
        if (count == 0) return null
        val normalized = ((orbitIndex % count) + count) % count
        val path = manifest.orbitAssetPaths[normalized]
        synchronized(pinLock) {
            val bitmap = lookupMemoryOrbit(path) ?: return null
            pinnedVisibleOrbitBitmaps.clear()
            pinnedVisibleOrbitBitmaps[path] = bitmap
            return bitmap
        }
    }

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
        var bestIdx: Int? = null

        synchronized(pinLock) {
            val exact = lookupMemoryOrbit(key)
            if (exact != null) {
                pinnedVisibleOrbitBitmaps.clear()
                pinnedVisibleOrbitBitmaps[key] = exact
                orbitHits++
                return normalized
            }

            orbitMisses++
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
            for ((path, bmp) in pinnedVisibleOrbitBitmaps) considerPath(path, bmp)
            for ((path, bmp) in pinnedPathOrbitBitmaps) considerPath(path, bmp)
            for ((path, bmp) in pinnedBaseBitmaps) considerPath(path, bmp)

            // Pin the exact fallback frame before returning it to Canvas; an asynchronous cache
            // trim must not recycle its inBitmap allocation while it is being drawn.
            val fallbackPath = bestIdx?.let { manifest.orbitAssetPaths.getOrNull(it) }
            val fallbackBitmap = fallbackPath?.let { lookupMemoryOrbit(it) }
            if (fallbackPath != null && fallbackBitmap != null) {
                pinnedVisibleOrbitBitmaps.clear()
                pinnedVisibleOrbitBitmaps[fallbackPath] = fallbackBitmap
            }
        }

        requestAsyncDecode(key, isOrbitFrame = true, onDecoded = onDecoded)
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
        if (pathFrames.isEmpty()) {
            releaseSchedulePathFrames()
            return
        }
        val sig = pathFrames.contentHashCode()
        val count = manifest.orbitAssetPaths.size
        if (count == 0) return
        if (sig == lastPinnedPathSignature) {
            retryDeferredScheduleDecodes()
            return
        }
        // A new target can be selected while the camera is already between angles. Keep the
        // exact currently visible base frame and its active composite layers across this re-plan;
        // discard only the old route's no-longer-visible temporary assets.
        val keepOrbitPaths = stateMachine?.let { machine ->
            setOfNotNull(manifest.orbitAssetPaths.getOrNull(machine.currentOrbitIndex()))
        }.orEmpty()
        val keepOverlayPaths = HashSet<String>()
        stateMachine?.let { machine ->
            val visiblePlan = machine.buildFrameCompositePlan(manifest, machine.currentOrbitIndex())
            visiblePlan.groundPools.forEach { keepOverlayPaths.add(it.assetPath) }
            visiblePlan.patches.forEach { keepOverlayPaths.add(it.layer.assetPath) }
            visiblePlan.lamps.forEach { keepOverlayPaths.add(it.layer.assetPath) }
        }
        synchronized(pinLock) {
            lastPinnedPathSignature = sig
            pinnedPathOrbitBitmaps.keys.retainAll(keepOrbitPaths)
            pinnedPathOverlayBitmaps.keys.retainAll(keepOverlayPaths)
            requestedPathOrbitPins.retainAll(keepOrbitPaths)
            requestedPathOverlayPins.retainAll(keepOverlayPaths)
        }
        for (rawIdx in pathFrames) {
            val idx = ((rawIdx % count) + count) % count
            pinOrbitTo(manifest.orbitAssetPaths[idx], pinnedPathOrbitBitmaps)
            if (stateMachine != null) {
                val plan = stateMachine.buildFrameCompositePlan(manifest, idx)
                for (pool in plan.groundPools) pinOverlayTo(pool.assetPath, pinnedPathOverlayBitmaps)
                for (patch in plan.patches) pinOverlayTo(patch.layer.assetPath, pinnedPathOverlayBitmaps)
                for (lamp in plan.lamps) pinOverlayTo(lamp.layer.assetPath, pinnedPathOverlayBitmaps)
            }
        }
    }

    /**
     * A full motion path may enqueue orbit frames plus multiple sensor-driven overlays. If the
     * bounded decoder queue temporarily fills, rejected schedule requests remain marked as
     * requested and are retried gradually as workers free capacity. Only a few retries are added
     * per VSync call, preventing a burst of UI-thread work.
     */
    private fun retryDeferredScheduleDecodes() {
        if (decoderExecutor.queue.remainingCapacity() < MIN_QUEUE_CAPACITY_FOR_RETRY) return
        var scheduled = 0
        for (path in requestedPathOrbitPins) {
            if (!inFlight.contains(path)) {
                requestAsyncDecode(path, isOrbitFrame = true, onDecoded = null)
                scheduled++
                if (scheduled >= MAX_SCHEDULE_RETRIES_PER_TICK) return
            }
        }
        for (path in requestedPathOverlayPins) {
            if (!inFlight.contains(path)) {
                requestAsyncDecode(path, isOrbitFrame = false, onDecoded = null)
                scheduled++
                if (scheduled >= MAX_SCHEDULE_RETRIES_PER_TICK) return
            }
        }
    }

    private fun pinOrbitTo(assetPath: String, targetMap: ConcurrentHashMap<String, Bitmap>) {
        val existing = lookupMemoryOrbit(assetPath)
        if (existing != null) {
            targetMap.putIfAbsent(assetPath, existing)
        } else {
            synchronized(pinLock) {
                if (targetMap === pinnedBaseBitmaps) requestedBasePins.add(assetPath)
                else requestedPathOrbitPins.add(assetPath)
            }
            requestAsyncDecode(assetPath, isOrbitFrame = true, onDecoded = null)
        }
    }

    private fun pinOverlayTo(assetPath: String, targetMap: ConcurrentHashMap<String, Bitmap>) {
        val existing = lookupMemoryOverlay(assetPath)
        if (existing != null) {
            targetMap.putIfAbsent(assetPath, existing)
        } else {
            synchronized(pinLock) {
                if (targetMap === pinnedBaseBitmaps) requestedBasePins.add(assetPath)
                else requestedPathOverlayPins.add(assetPath)
            }
            requestAsyncDecode(assetPath, isOrbitFrame = false, onDecoded = null)
        }
    }

    /**
     * Releases the temporary schedule working set. The currently displayed frame and its active
     * overlays are promoted into the ordinary LRUs so the first idle draw never flashes blank.
     * In-flight decodes consult the active path-pin sets at completion, so released paths cannot be
     * re-pinned by a late worker.
     */
    fun releaseSchedulePathFrames(
        keepOrbitAssetPaths: Set<String> = emptySet(),
        keepOverlayAssetPaths: Set<String> = emptySet()
    ) {
        synchronized(pinLock) {
            requestedPathOrbitPins.clear()
            requestedPathOverlayPins.clear()
            for ((path, bitmap) in pinnedPathOrbitBitmaps) {
                if (path in keepOrbitAssetPaths && !pinnedBaseBitmaps.containsKey(path)) {
                    orbitCache.put(path, bitmap)
                }
            }
            for ((path, bitmap) in pinnedPathOverlayBitmaps) {
                if (path in keepOverlayAssetPaths && !pinnedBaseBitmaps.containsKey(path)) {
                    overlayCache.put(path, bitmap)
                }
            }
            pinnedPathOrbitBitmaps.clear()
            pinnedPathOverlayBitmaps.clear()
            lastPinnedPathSignature = 0
            // Keep the visible frame/pins stable while the LRU is reduced to its idle byte
            // budget; this uses the same lock order as decode insertion and memory trimming.
            trimOrbitCacheToByteBudget()
            trimOverlayCacheToByteBudget()
        }
    }

    private fun trimOrbitCacheToByteBudget() {
        synchronized(orbitCache) {
            var bytes = orbitCache.snapshot().values.fold(0L) { total, bitmap ->
                total + bitmapAllocationBytes(bitmap)
            }
            while (bytes > MAX_ORBIT_CACHE_BYTES) {
                val oldest = orbitCache.snapshot().entries.firstOrNull() ?: break
                orbitCache.remove(oldest.key)
                bytes -= bitmapAllocationBytes(oldest.value)
            }
        }
    }

    private fun trimOverlayCacheToByteBudget() {
        synchronized(overlayCache) {
            var bytes = overlayCache.snapshot().values.fold(0L) { total, bitmap ->
                total + bitmapAllocationBytes(bitmap)
            }
            while (bytes > MAX_OVERLAY_CACHE_BYTES) {
                val oldest = overlayCache.snapshot().entries.firstOrNull() ?: break
                overlayCache.remove(oldest.key)
                bytes -= bitmapAllocationBytes(oldest.value)
            }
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

    fun prewarmStartupFrames(
        manifest: VehicleSpriteManifest,
        initialOrbitIndex: Int = VehicleShowcaseStateMachine.STARTUP_START_FRAME
    ) {
        // Enqueue the first visible frame before the parked/driving support assets so the
        // very first draw resolves to the intended startup angle rather than a distant fallback.
        prewarmOrbitFrame(manifest, initialOrbitIndex)
        pinBaseModeAssets(manifest)
    }

    fun prewarmDirectionalOrbitFrames(
        manifest: VehicleSpriteManifest,
        currentIndex: Int,
        directionSign: Int,
        aheadCount: Int = 4,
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

    /**
     * Warms only the composite overlays for an automatic camera schedule. The orbit route itself
     * is already pinned by pinSchedulePathFrames(), so decoding orbit frames again is redundant.
     */
    fun prewarmDirectionalOverlays(
        manifest: VehicleSpriteManifest,
        currentIndex: Int,
        directionSign: Int,
        aheadCount: Int = 4,
        stateMachine: VehicleShowcaseStateMachine
    ) {
        val count = manifest.orbitAssetPaths.size.coerceAtLeast(1)
        val stepDir = if (directionSign < 0) -1 else 1
        val radius = aheadCount.coerceIn(1, 6)
        for (offset in 1..radius) {
            val aheadIdx = (((currentIndex + stepDir * offset) % count) + count) % count
            val plan = stateMachine.buildFrameCompositePlan(manifest, aheadIdx)
            for (pool in plan.groundPools) prewarmOverlay(pool.assetPath)
            for (patch in plan.patches) prewarmOverlay(patch.layer.assetPath)
            for (lamp in plan.lamps) prewarmOverlay(lamp.layer.assetPath)
        }
    }

    fun getOverlayOrRequest(assetPath: String, onDecoded: () -> Unit): Bitmap? {
        synchronized(pinLock) {
            lookupMemoryOverlay(assetPath)?.let {
                pendingVisibleOverlayBitmaps[assetPath] = it
                return it
            }
        }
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
        onDecoded: (() -> Unit)?
    ) {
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
                    val requestedAsPin = synchronized(pinLock) {
                        requestedBasePins.contains(assetPath) ||
                            if (isOrbitFrame) requestedPathOrbitPins.contains(assetPath)
                            else requestedPathOverlayPins.contains(assetPath)
                    }
                    val decoded = decodeAssetBitmap(
                        assetPath,
                        allowPoolReuse = isOrbitFrame && !requestedAsPin
                    )
                    if (decoded != null) {
                        val pinned = synchronized(pinLock) {
                            val pinBase = requestedBasePins.remove(assetPath)
                            val pinPath = if (isOrbitFrame) {
                                requestedPathOrbitPins.remove(assetPath)
                            } else {
                                requestedPathOverlayPins.remove(assetPath)
                            }
                            if (pinBase) pinnedBaseBitmaps[assetPath] = decoded
                            if (pinPath) {
                                if (isOrbitFrame) pinnedPathOrbitBitmaps[assetPath] = decoded
                                else pinnedPathOverlayBitmaps[assetPath] = decoded
                            }
                            pinBase || pinPath
                        }

                        if (!pinned) {
                            synchronized(pinLock) {
                                if (isOrbitFrame) {
                                    orbitCache.put(assetPath, decoded)
                                    trimOrbitCacheToByteBudget()
                                } else {
                                    overlayCache.put(assetPath, decoded)
                                    trimOverlayCacheToByteBudget()
                                }
                            }
                        }
                    }
                } catch (_: Throwable) {
                    synchronized(pinLock) {
                        requestedBasePins.remove(assetPath)
                        requestedPathOrbitPins.remove(assetPath)
                        requestedPathOverlayPins.remove(assetPath)
                    }
                } finally {
                    finishDecodeRequest(assetPath)
                }
            }
        } catch (_: RejectedExecutionException) {
            // Keep the pin intent for a later on-screen retry, but do not block the UI thread by
            // running a rejected decode inline.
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
        synchronized(pinLock) {
            requestedBasePins.clear()
            requestedPathOrbitPins.clear()
            requestedPathOverlayPins.clear()
            pinnedBaseBitmaps.clear()
            pinnedVisibleOrbitBitmaps.clear()
            pinnedVisibleOverlayBitmaps.clear()
            pendingVisibleOverlayBitmaps.clear()
            pinnedPathOrbitBitmaps.clear()
            pinnedPathOverlayBitmaps.clear()
            lastPinnedPathSignature = 0
            orbitCache.evictAll()
            overlayCache.evictAll()
            synchronized(poolLock) {
                reusableOrbitPool.clear()
            }
        }
    }

    companion object {
        const val DEFAULT_ORBIT_LRU_SIZE = 10
        const val DEFAULT_OVERLAY_LRU_SIZE = 128
        const val MAX_ORBIT_CACHE_BYTES = 8 * 1024 * 1024L
        const val MAX_OVERLAY_CACHE_BYTES = 3 * 1024 * 1024L
        private const val MAX_REUSABLE_POOL = 2
        private const val DECODE_WORKER_COUNT = 2
        private const val DECODE_QUEUE_CAPACITY = 256
        private const val MIN_QUEUE_CAPACITY_FOR_RETRY = 8
        private const val MAX_SCHEDULE_RETRIES_PER_TICK = 8
        private const val MAX_LISTENERS_PER_ASSET = 4

        @Volatile
        private var sharedInstance: VehicleSpriteCache? = null

        fun trimSharedOptionalMemory() {
            sharedInstance?.trimOptionalMemory()
        }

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
