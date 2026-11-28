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
import kotlin.math.abs

/**
 * Bounded LRU sprite cache for pre-rendered Saipa Quick WebP layers.
 * - Strictly keeps at most 8 full 640x400 orbit frames in memory (~1MB each).
 * - Loads door patches and lamp glows lazily on demand into a small secondary LRU cache.
 * - Decodes off the main thread and reuses evicted 640x400 mutable Bitmaps via inBitmap.
 */
class VehicleSpriteCache(
    private val assets: AssetManager,
    private val maxOrbitEntries: Int = DEFAULT_ORBIT_LRU_SIZE,
    private val maxOverlayEntries: Int = DEFAULT_OVERLAY_LRU_SIZE,
    private val decodeOverride: ((String, Bitmap?) -> Bitmap?)? = null
) {
    private val reusableOrbitPool = ArrayDeque<Bitmap>(MAX_REUSABLE_POOL)
    private val poolLock = Any()

    private val orbitCache = object : LruCache<String, Bitmap>(maxOrbitEntries.coerceIn(4, 8)) {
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

    private val overlayCache = LruCache<String, Bitmap>(maxOverlayEntries.coerceAtLeast(8))
    private val inFlight = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    private val listeners = ConcurrentHashMap<String, MutableList<() -> Unit>>()
    private val decoderExecutor: ExecutorService = Executors.newFixedThreadPool(2) { runnable ->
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

    fun getOrbitFrameOrRequest(
        manifest: VehicleSpriteManifest,
        orbitIndex: Int,
        onDecoded: () -> Unit
    ): Bitmap? {
        val count = manifest.orbitAssetPaths.size
        if (count == 0) return null
        val normalized = ((orbitIndex % count) + count) % count
        val key = manifest.orbitAssetPaths[normalized]

        val hit = orbitCache.get(key)
        if (hit != null && !hit.isRecycled) {
            orbitHits++
            return hit
        }

        orbitMisses++
        requestAsyncDecode(key, isOrbitFrame = true, onDecoded = onDecoded)

        // While background decode runs, return nearest already-cached orbit frame so UI never flashes blank
        val snapshot = orbitCache.snapshot()
        var bestBmp: Bitmap? = null
        var bestDist = Int.MAX_VALUE
        for ((cachedPath, bmp) in snapshot) {
            if (bmp.isRecycled) continue
            val idx = manifest.orbitAssetPaths.indexOf(cachedPath)
            if (idx >= 0) {
                val rawDiff = abs(idx - normalized)
                val dist = minOf(rawDiff, count - rawDiff)
                if (dist < bestDist) {
                    bestDist = dist
                    bestBmp = bmp
                }
            }
        }
        return bestBmp
    }

    fun prewarmOrbitFrame(manifest: VehicleSpriteManifest, orbitIndex: Int) {
        val count = manifest.orbitAssetPaths.size
        if (count == 0) return
        val normalized = ((orbitIndex % count) + count) % count
        val key = manifest.orbitAssetPaths[normalized]
        if (orbitCache.get(key) == null) {
            requestAsyncDecode(key, isOrbitFrame = true, onDecoded = null)
        }
    }

    fun getOverlayOrRequest(assetPath: String, onDecoded: () -> Unit): Bitmap? {
        val hit = overlayCache.get(assetPath)
        if (hit != null && !hit.isRecycled) return hit
        requestAsyncDecode(assetPath, isOrbitFrame = false, onDecoded = onDecoded)
        return null
    }

    fun prewarmOverlay(assetPath: String) {
        if (overlayCache.get(assetPath) == null) {
            requestAsyncDecode(assetPath, isOrbitFrame = false, onDecoded = null)
        }
    }

    private fun requestAsyncDecode(
        assetPath: String,
        isOrbitFrame: Boolean,
        onDecoded: (() -> Unit)?
    ) {
        if (onDecoded != null) {
            listeners.compute(assetPath) { _, existing ->
                (existing ?: mutableListOf()).apply {
                    if (size < 4) add(onDecoded)
                }
            }
        }
        if (!inFlight.add(assetPath)) return

        decoderExecutor.execute {
            try {
                val decoded = decodeAssetBitmap(assetPath, allowPoolReuse = isOrbitFrame)
                if (decoded != null) {
                    if (isOrbitFrame) {
                        orbitCache.put(assetPath, decoded)
                    } else {
                        overlayCache.put(assetPath, decoded)
                    }
                }
            } catch (_: Throwable) {
                // Ignore transient decode failure safely
            } finally {
                inFlight.remove(assetPath)
                val callbacks = listeners.remove(assetPath)
                callbacks?.forEach { cb ->
                    try {
                        cb()
                    } catch (_: Throwable) {
                    }
                }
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
            // Put unused candidate back or drop cleanly if incompatible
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
        synchronized(poolLock) {
            reusableOrbitPool.clear()
        }
    }

    companion object {
        const val DEFAULT_ORBIT_LRU_SIZE = 8
        const val DEFAULT_OVERLAY_LRU_SIZE = 18
        private const val MAX_REUSABLE_POOL = 3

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
