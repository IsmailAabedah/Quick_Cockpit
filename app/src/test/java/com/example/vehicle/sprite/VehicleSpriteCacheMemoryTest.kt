package com.example.vehicle.sprite

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class VehicleSpriteCacheMemoryTest {

    @Test
    fun orbitAndOverlayLrusRespectTheirByteBudgets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)
        val cache = VehicleSpriteCache(
            assets = context.assets,
            maxOrbitEntries = 48,
            maxOverlayEntries = 96,
            decodeOverride = { _, reusable ->
                reusable ?: Bitmap.createBitmap(640, 400, Bitmap.Config.ARGB_8888)
            }
        )

        try {
            for (index in 0 until 13) {
                cache.prewarmOrbitFrame(manifest, index)
                assertTrue("Orbit decode $index did not finish", cache.awaitIdle())
            }
            assertTrue(
                "Orbit LRU exceeded its byte budget: ${cache.orbitCacheBytes()}",
                cache.orbitCacheBytes() <= VehicleSpriteCache.MAX_ORBIT_CACHE_BYTES
            )

            val groundPaths = manifest.ground.textures.values.toList()
            for (path in groundPaths.take(5)) {
                cache.prewarmOverlay(path)
                assertTrue("Overlay decode did not finish for $path", cache.awaitIdle())
            }
            assertTrue(
                "Overlay LRU exceeded its byte budget: ${cache.overlayCacheBytes()}",
                cache.overlayCacheBytes() <= VehicleSpriteCache.MAX_OVERLAY_CACHE_BYTES
            )

            val maxOrbitFrameBytes = 640L * 400L * 4L
            val maximumExpectedRetainedBytes =
                VehicleSpriteCache.MAX_ORBIT_CACHE_BYTES + 2L * maxOrbitFrameBytes +
                    VehicleSpriteCache.MAX_OVERLAY_CACHE_BYTES
            assertTrue(
                "Retained unique bitmap allocations exceeded the LRU + reusable-pool allowance: ${cache.retainedBitmapBytes()}",
                cache.retainedBitmapBytes() <= maximumExpectedRetainedBytes
            )
        } finally {
            cache.close()
        }
    }

    @Test
    fun schedulePinsAreReleasedAndOnlyTheVisibleFrameIsPromoted() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)
        val cache = VehicleSpriteCache(
            assets = context.assets,
            decodeOverride = { _, reusable ->
                reusable ?: Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            }
        )

        try {
            val visibleIndex = 7
            val visiblePath = manifest.orbitAssetPaths[visibleIndex]
            cache.pinSchedulePathFrames(manifest, intArrayOf(visibleIndex, visibleIndex + 1))
            assertTrue("Scheduled frames did not decode", cache.awaitIdle())
            assertTrue(cache.schedulePinnedAssetCount() > 0)

            cache.releaseSchedulePathFrames(
                keepOrbitAssetPaths = setOf(visiblePath),
                keepOverlayAssetPaths = emptySet()
            )

            assertEquals(0, cache.schedulePinnedAssetCount())
            assertTrue(
                "The currently visible frame should remain available after releasing the path",
                cache.peekOrbitFrame(manifest, visibleIndex) != null
            )
        } finally {
            cache.close()
        }
    }

    @Test
    fun releasingPathDuringDecodeCannotRecreateStalePathPins() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)
        val cache = VehicleSpriteCache(
            assets = context.assets,
            decodeOverride = { _, reusable ->
                reusable ?: Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            }
        )

        try {
            cache.pinSchedulePathFrames(manifest, intArrayOf(20, 21, 22, 23))
            cache.releaseSchedulePathFrames()
            assertTrue("Pending decodes did not settle", cache.awaitIdle())
            assertEquals(
                "A late decoder must not recreate a released schedule pin",
                0,
                cache.schedulePinnedAssetCount()
            )
        } finally {
            cache.close()
        }
    }
}
