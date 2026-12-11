package com.example.vehicle.sprite

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.model.AnimationIntensity
import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.LightsState
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.VehicleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun scheduledPathKeepsSensorDrivenCompositeLayersUntilTheTransitionSettles() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)
        val cache = VehicleSpriteCache(
            assets = context.assets,
            decodeOverride = { _, reusable ->
                reusable ?: Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            }
        )
        val machine = VehicleShowcaseStateMachine(playStartupSpin = false)

        try {
            val state = VehicleState(
                speedKmh = SignalValue(0, SignalStatus.LIVE),
                doors = DoorsState(trunk = DoorOpenState.OPEN),
                lights = LightsState(lowBeam = true, positionLamp = true)
            )
            machine.update(state, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 16L)
            val path = machine.activeSchedulePathFrames()
            assertTrue("Opening components should create an automatic camera path", path != null)

            cache.pinSchedulePathFrames(manifest, path!!, machine)
            assertTrue("Orbit and sensor overlay path did not finish decoding", cache.awaitIdle())
            assertTrue(
                "The scheduled path must retain overlay assets in addition to its orbit frames",
                cache.schedulePinnedAssetCount() > path.size
            )

            val visibleFrame = machine.currentOrbitIndex()
            val visiblePlan = machine.buildFrameCompositePlan(manifest, visibleFrame)
            val keepOverlays = buildSet {
                visiblePlan.groundPools.forEach { add(it.assetPath) }
                visiblePlan.patches.forEach { add(it.layer.assetPath) }
                visiblePlan.lamps.forEach { add(it.layer.assetPath) }
            }
            cache.releaseSchedulePathFrames(
                keepOrbitAssetPaths = setOf(manifest.orbitAssetPaths[visibleFrame]),
                keepOverlayAssetPaths = keepOverlays
            )

            assertEquals(0, cache.schedulePinnedAssetCount())
            assertTrue(cache.peekOrbitFrame(manifest, visibleFrame) != null)
            keepOverlays.forEach { path ->
                assertTrue("Visible sensor layer was not promoted: $path", cache.isOverlayCached(path))
            }
        } finally {
            cache.close()
        }
    }

    @Test
    fun replanningCameraPathPreservesTheCurrentlyVisibleOrbitFrame() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)
        val cache = VehicleSpriteCache(
            assets = context.assets,
            decodeOverride = { _, reusable ->
                reusable ?: Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            }
        )
        val machine = VehicleShowcaseStateMachine(playStartupSpin = false)

        try {
            val parked = VehicleState(speedKmh = SignalValue(0, SignalStatus.LIVE))
            val doorOpen = parked.copy(doors = DoorsState(trunk = DoorOpenState.OPEN))
            machine.update(doorOpen, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 16L)
            val firstPath = machine.activeSchedulePathFrames()
            assertTrue(firstPath != null)
            cache.pinSchedulePathFrames(manifest, firstPath!!, machine)
            assertTrue(cache.awaitIdle())

            val nextState = parked.copy(speedKmh = SignalValue(45, SignalStatus.LIVE))
            machine.update(nextState, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 32L)
            val replannedPath = machine.activeSchedulePathFrames()
            assertTrue(replannedPath != null)
            val currentFrame = machine.currentOrbitIndex()

            cache.pinSchedulePathFrames(manifest, replannedPath!!, machine)
            assertTrue(cache.awaitIdle())
            assertTrue(
                "Replanning must retain the exact currently visible frame",
                cache.peekOrbitFrame(manifest, currentFrame) != null
            )
        } finally {
            cache.close()
        }
    }

    @Test
    fun memoryTrimPreservesTheCurrentlyVisibleComposite() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)
        val cache = VehicleSpriteCache(
            assets = context.assets,
            decodeOverride = { _, reusable ->
                reusable ?: Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            }
        )

        try {
            val visibleIndex = 4
            val orbitPath = manifest.orbitAssetPaths[visibleIndex]
            val overlayPath = manifest.ground.textures.values.first()
            cache.prewarmOrbitFrame(manifest, visibleIndex)
            cache.prewarmOverlay(overlayPath)
            assertTrue(cache.awaitIdle())

            val visibleBitmap = cache.acquireOrbitFrameForDisplay(manifest, visibleIndex)
            assertTrue("The display frame should be acquired before it is pinned", visibleBitmap != null)
            cache.beginVisibleComposite(orbitPath, visibleBitmap)
            val visibleOverlay = cache.getOverlayOrRequest(overlayPath) {}
            assertTrue("The active overlay should be available to the renderer", visibleOverlay != null)
            cache.finishVisibleComposite()
            cache.trimOptionalMemory()

            assertEquals(0, cache.orbitCacheCount())
            assertEquals(0, cache.overlayCacheCount())
            assertTrue(
                "Memory trimming must keep the exact visible orbit frame",
                cache.peekOrbitFrame(manifest, visibleIndex) != null
            )
            assertTrue(
                "Memory trimming must keep the currently visible overlay",
                cache.isOverlayCached(overlayPath)
            )
        } finally {
            cache.close()
        }
    }

    @Test
    fun indicatorBlinkDoesNotCountAsCameraOrPanelMotion() {
        val machine = VehicleShowcaseStateMachine(playStartupSpin = false)
        val state = VehicleState(
            lights = LightsState(leftIndicatorActive = true)
        )

        machine.update(state, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 1_000L)

        assertFalse(
            "Indicator blinking alone must not schedule orbit prefetch",
            machine.isMotionOrPanelAnimating()
        )
        assertTrue(
            "Blink animation must remain active for rendering the lamp fade",
            machine.isActivelyAnimating()
        )
    }

    @Test
    fun pathPinnedOrbitBitmapIsNeverReturnedToReusablePool() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)
        val cache = VehicleSpriteCache(
            assets = context.assets,
            maxOrbitEntries = 4,
            maxOverlayEntries = 16,
            decodeOverride = { path, reusable ->
                val bitmap = reusable ?: Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
                val color = (0xFF000000L or (path.hashCode().toLong() and 0x00FFFFFFL)).toInt()
                bitmap.eraseColor(color)
                bitmap
            }
        )

        try {
            cache.prewarmOrbitFrame(manifest, 0)
            assertTrue(cache.awaitIdle())
            val pinnedPath = manifest.orbitAssetPaths[0]
            val pinnedBitmap = cache.peekOrbitFrame(manifest, 0)
            assertTrue(pinnedBitmap != null)
            val originalPixel = pinnedBitmap!!.getPixel(0, 0)

            cache.pinSchedulePathFrames(manifest, intArrayOf(0))
            for (index in 1..5) {
                cache.prewarmOrbitFrame(manifest, index)
                assertTrue("Orbit frame $index did not finish decoding", cache.awaitIdle())
            }

            assertEquals(
                "An orbit allocation still pinned to the active route must never be reused for another asset",
                originalPixel,
                pinnedBitmap.getPixel(0, 0)
            )
            assertTrue(cache.peekOrbitFrame(manifest, 0) === pinnedBitmap)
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
