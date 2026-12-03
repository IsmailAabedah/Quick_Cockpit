package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.ObdDiagnosticState
import com.example.model.AnimationIntensity
import com.example.model.AppLanguage
import com.example.model.DashboardLayoutType
import com.example.model.DayNightMode
import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.LauncherSettings
import com.example.model.LightsState
import com.example.model.LiveTripMetrics
import com.example.model.MediaState
import com.example.model.PowerMode
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.VehicleDetailsScreen
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import com.example.vehicle.sprite.GroundPoolKey
import com.example.vehicle.sprite.SpriteComponentId
import com.example.vehicle.sprite.SpriteLampKey
import com.example.vehicle.sprite.SpriteManifestParser
import com.example.vehicle.sprite.VehicleShowcaseStateMachine
import com.example.vehicle.sprite.VehicleSpriteCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
class VehicleSpriteShowcaseTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun stage1_manifestParsesAll48OrbitFramesGroundMatricesLampsPatchesAndBootLamps() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)

        assertEquals(640, manifest.frameWidth)
        assertEquals(400, manifest.frameHeight)
        assertEquals(7.5f, manifest.orbitStepDeg, 0.01f)
        assertEquals(48, manifest.orbitAssetPaths.size)
        assertEquals(48, manifest.ground.matrices.size)
        assertEquals(256, manifest.ground.textureWidth)
        assertEquals(480, manifest.ground.textureHeight)
        assertEquals(GroundPoolKey.entries.toSet(), manifest.ground.textures.keys)

        val assets = context.assets
        manifest.orbitAssetPaths.forEach { path ->
            assets.open(path).use { stream ->
                assertTrue("Empty orbit asset $path", stream.readBytes().isNotEmpty())
            }
        }
        manifest.ground.textures.values.forEach { texPath ->
            assets.open(texPath).use { stream ->
                assertTrue("Empty ground texture $texPath", stream.readBytes().isNotEmpty())
            }
        }
        manifest.ground.matrices.forEach { m ->
            assertEquals(6, m.size)
        }

        // Verify all 48 frames have valid layers & 3-step patches (with nested bootlamps)
        for (k in 0 until 48) {
            val layers = manifest.layersByFrame[k].orEmpty()
            layers.values.forEach { spec ->
                assets.open(spec.assetPath).use { assertTrue(it.readBytes().isNotEmpty()) }
                assertTrue(spec.w > 0 && spec.h > 0)
            }
            val patches = manifest.patchesByFrame[k].orEmpty()
            assertTrue("Expected patches at frame $k", patches.isNotEmpty())
            patches.values.forEach { stepMap ->
                assertEquals(setOf(1, 2, 3), stepMap.keys)
                stepMap.values.forEach { stepSpec ->
                    assets.open(stepSpec.layer.assetPath).use { assertTrue(it.readBytes().isNotEmpty()) }
                    assertTrue(stepSpec.layer.w > 0 && stepSpec.layer.h > 0)
                    stepSpec.bootLamps.values.forEach { bl ->
                        assets.open(bl.assetPath).use { assertTrue(it.readBytes().isNotEmpty()) }
                        assertTrue(bl.w > 0 && bl.h > 0)
                    }
                }
            }
        }
    }

    @Test
    fun stage2_composeLogicStateMachineSpringSensorLampsBootLampsAnd3StepBlending() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)

        // Exact step_weights(p) verification matching compose_reference.py
        val (s0, w0At0) = VehicleShowcaseStateMachine.stepWeights(0f)
        assertTrue(s0.isEmpty())
        assertEquals(1f, w0At0, 0.001f)

        val (s02, w0At02) = VehicleShowcaseStateMachine.stepWeights(0.2f)
        assertEquals(listOf(1 to 0.6f), s02.map { it.first to (Math.round(it.second * 100f) / 100f) })
        assertEquals(0.4f, w0At02, 0.01f)

        val (s05, w0At05) = VehicleShowcaseStateMachine.stepWeights(0.5f)
        assertEquals(listOf(1 to 0.5f, 2 to 0.5f), s05.map { it.first to (Math.round(it.second * 100f) / 100f) })
        assertEquals(0f, w0At05, 0.001f)

        val (s1, w0At1) = VehicleShowcaseStateMachine.stepWeights(1.0f)
        assertEquals(listOf(3 to 1.0f), s1)
        assertEquals(0f, w0At1, 0.001f)

        // 1. Frame schedule verification matching motion_reference.py (max dwell <= 70ms, zero asymptote)
        for (degCount in intArrayOf(24, 12, 6)) {
            val durs = VehicleShowcaseStateMachine.computeFrameScheduleDurations(degCount)
            assertEquals(degCount, durs.size)
            assertEquals(16f, durs.first(), 0.01f)
            assertEquals(70f, durs.last(), 0.01f)
            assertTrue("No frame dwell may exceed 70ms", durs.maxOrNull()!! <= 70.01f)
        }

        // Startup sweep: 225° -> 90° (30 frames) over ~1.1-1.2s via realistic 16ms VSync schedule ticks
        val sm = VehicleShowcaseStateMachine(playStartupSpin = true, initialNowMs = 0L)
        assertEquals(225f, sm.currentAngleDeg, 0.1f)
        val parkedAllOff = VehicleState(
            speedKmh = SignalValue(0, SignalStatus.LIVE),
            powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE)
        )
        val startupSeen = LinkedHashSet<Int>().apply { add(sm.currentOrbitIndex()) }
        for (t in 16L..600L step 16L) {
            sm.update(parkedAllOff, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = t)
            startupSeen.add(sm.currentOrbitIndex())
        }
        assertFalse(sm.startupDone)
        assertTrue("Expected forward sweep progress after 600ms, got ${sm.currentAngleDeg}", sm.currentAngleDeg != 225f)
        for (t in 616L..1200L step 16L) {
            sm.update(parkedAllOff, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = t)
            startupSeen.add(sm.currentOrbitIndex())
        }
        assertTrue(sm.startupDone)
        assertEquals(90f, sm.currentAngleDeg, 0.01f)
        assertTrue("Expected all startup frames without skipping (seen=${startupSeen.size})", startupSeen.size >= 31)

        // 2. Driving (90° -> 0°, 12 frames shortest path) finishes via explicit schedule without skipping frames + STRICT SENSOR RULE
        val drivingNoLights = VehicleState(
            speedKmh = SignalValue(65, SignalStatus.LIVE),
            powerMode = SignalValue(PowerMode.IGNITION_ON, SignalStatus.LIVE),
            lights = LightsState(drl = true) // DRL does NOT turn on head layer per v2 table
        )
        val seenIndices = LinkedHashSet<Int>()
        seenIndices.add(sm.currentOrbitIndex())
        var simTime = 1216L
        while (simTime <= 2000L) {
            sm.update(drivingNoLights, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = simTime)
            seenIndices.add(sm.currentOrbitIndex())
            simTime += 16L
        }
        assertEquals(0f, sm.targetAngleDeg, 0.1f)
        assertEquals("Expected exact arrival at 0° without asymptote", 0f, sm.currentAngleDeg, 0.01f)
        assertTrue("Expected every intermediate frame along 12->0 path (seen=${seenIndices.size})", seenIndices.size >= 13)
        val noLightsPlan = sm.buildDrawPlan(manifest)
        assertTrue("Headlights MUST stay OFF unless lowBeam/highBeam sensor is true", noLightsPlan.frameA.lamps.isEmpty())
        assertTrue("Ground pools MUST stay empty when lamps are OFF", noLightsPlan.frameA.groundPools.isEmpty())

        // 3. Lamps never force rotation + ground pools + head/tail/brake exact alphas
        val lowAndTailOnParked = VehicleState(
            speedKmh = SignalValue(0, SignalStatus.LIVE),
            lights = LightsState(lowBeam = true, positionLamp = true)
        )
        for (t in 2016L..3200L step 16L) {
            sm.update(lowAndTailOnParked, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = t)
        }
        assertEquals(90f, sm.currentAngleDeg, 0.01f) // back to parked angle 90°
        val angleBeforeLampToggle = sm.targetAngleDeg
        val lowTailPlan = sm.buildFrameCompositePlan(manifest, 12) // frame 12 = 90°
        assertEquals(0.75f, lowTailPlan.lamps.first { it.key == SpriteLampKey.HEAD }.alpha, 0.02f)
        assertEquals(0.45f, lowTailPlan.lamps.first { it.key == SpriteLampKey.TAIL_BODY }.alpha, 0.02f)
        assertEquals(0.85f, lowTailPlan.groundPools.first { it.key == GroundPoolKey.HEAD_LOW }.alpha, 0.02f)
        assertEquals(0.55f, lowTailPlan.groundPools.first { it.key == GroundPoolKey.TAIL }.alpha, 0.02f)

        // Toggle highBeam + brake + reverse: target angle must NOT change because of lamps!
        val rearLightsState = VehicleState(
            speedKmh = SignalValue(0, SignalStatus.LIVE),
            lights = LightsState(highBeam = true, positionLamp = true, brakeLamp = true, reverseLamp = true),
            isInReverse = true
        )
        sm.update(rearLightsState, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 3230L)
        assertEquals("Lamps must NEVER change target angle", angleBeforeLampToggle, sm.targetAngleDeg, 0.01f)

        // Check rear frame 18 (135°) & 20 (150°) with closed boot: brake3 & rev come from normal layers[k], brake pool replaces tail pool
        val closedRearPlan = sm.buildFrameCompositePlan(manifest, 18)
        assertTrue(closedRearPlan.groundPools.any { it.key == GroundPoolKey.BRAKE && it.alpha == 0.90f })
        assertTrue("Brake pool must replace tail pool", closedRearPlan.groundPools.none { it.key == GroundPoolKey.TAIL })
        assertTrue(closedRearPlan.groundPools.any { it.key == GroundPoolKey.REV && it.alpha == 0.80f })
        assertTrue(closedRearPlan.lamps.any { it.key == SpriteLampKey.BRAKE3 && !it.isBootMountedPatchLamp && it.alpha > 0.9f })
        assertTrue(closedRearPlan.lamps.any { it.key == SpriteLampKey.REV && !it.isBootMountedPatchLamp && it.alpha > 0.9f })

        // 4. Open boot with brake & reverse -> moving `bootlamp` patches render & flat layers[k] brake3/rev are suppressed
        val bootOpenState = rearLightsState.copy(doors = DoorsState(trunk = DoorOpenState.OPEN))
        for (t in 3260L..3900L step 16L) {
            sm.update(bootOpenState, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = t)
        }
        assertEquals(1f, sm.panelProgressOf(SpriteComponentId.BOOT), 0.01f)
        val openRearPlan18 = sm.buildFrameCompositePlan(manifest, 18)
        assertTrue("Open boot at 135° must render moving bootlamp brake3", openRearPlan18.lamps.any { it.key == SpriteLampKey.BRAKE3 && it.isBootMountedPatchLamp })
        assertTrue("Open boot at 135° must render moving bootlamp rev", openRearPlan18.lamps.any { it.key == SpriteLampKey.REV && it.isBootMountedPatchLamp })
        assertFalse("Flat closed brake3 layer must not draw when boot fully open", openRearPlan18.lamps.any { it.key == SpriteLampKey.BRAKE3 && !it.isBootMountedPatchLamp })
        assertFalse("Flat closed rev layer must not draw when boot fully open", openRearPlan18.lamps.any { it.key == SpriteLampKey.REV && !it.isBootMountedPatchLamp })

        val openRearPlan20 = sm.buildFrameCompositePlan(manifest, 20)
        assertTrue("Open boot at 150° must render moving bootlamp rev", openRearPlan20.lamps.any { it.key == SpriteLampKey.REV && it.isBootMountedPatchLamp })
        assertFalse("Flat closed brake3 layer must stay suppressed at 150°", openRearPlan20.lamps.any { it.key == SpriteLampKey.BRAKE3 && !it.isBootMountedPatchLamp })

        // 5. Manual rotation to fractional yaw (116.25° = 15.5 * 7.5°) renders single crisp flipbook frame 16 (blend=False) with boot patch + lamps visible
        sm.beginDrag()
        sm.dragByAngleDelta(116.25f - sm.currentAngleDeg)
        sm.endDrag(nowMs = 3930L)
        sm.update(bootOpenState, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 3960L)
        val angleAt3960 = sm.currentAngleDeg
        // Calling update() again at the exact same timestamp must be a 0ms no-op (prevents Compose re-entry jitter)
        sm.update(bootOpenState, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 3960L)
        assertEquals(angleAt3960, sm.currentAngleDeg, 0.0001f)
        val flipbookPlan = sm.buildDrawPlan(manifest)
        assertEquals(16, flipbookPlan.frameA.orbitIndex)
        assertTrue("Frame blending must remain disabled (blend=False)", flipbookPlan.frameB == null)
        assertEquals(0f, flipbookPlan.blendFraction, 0.0001f)
        assertTrue("Open boot patch must remain visible at manual yaw", flipbookPlan.frameA.patches.any { it.component == SpriteComponentId.BOOT })
        assertTrue("Lamps must remain visible at manual yaw", flipbookPlan.frameA.lamps.isNotEmpty())
    }

    @Test
    fun stage3_lruSpriteCacheCapsAt12AndPrefetchesDirectionalFrames() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)
        val cache = VehicleSpriteCache(
            assets = context.assets,
            maxOrbitEntries = 12,
            decodeOverride = { _, reusable ->
                reusable ?: Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
            }
        )

        try {
            // Exact peek returns null before any orbit frame is cached.
            assertTrue(cache.peekOrbitFrame(manifest, 16) == null)

            // Decode one frame at a time so assertions observe completed LRU insertions,
            // not timing assumptions about four concurrent background workers.
            for (i in 0 until 20) {
                cache.getOrbitFrameOrRequest(manifest, i) {}
                assertTrue("Timed out waiting for orbit frame $i", cache.awaitIdle())
            }
            assertTrue("Orbit LRU size (${cache.orbitCacheCount()}) must stay <= 12", cache.orbitCacheCount() <= 12)
            assertTrue("Orbit LRU should utilize > 8 entries up to 12", cache.orbitCacheCount() >= 9)
            assertNotNull(cache.peekOrbitFrame(manifest, 19))

            // The requested frame may decode before the fallback scan on a fast worker.
            // Both 19 (nearest cached frame) and 25 (already decoded exact frame) are valid.
            val fallbackIdx = cache.resolveReadyOrbitIndex(manifest, 25) {}
            assertTrue("Expected cached fallback 19 or exact frame 25, got $fallbackIdx", fallbackIdx == 19 || fallbackIdx == 25)
            assertTrue("Timed out waiting for requested fallback frame", cache.awaitIdle())

            cache.prewarmDirectionalOrbitFrames(manifest, currentIndex = 12, directionSign = 1, aheadCount = 8)
            assertTrue("Timed out waiting for directional prefetch", cache.awaitIdle())
            assertTrue(cache.orbitCacheCount() <= 12)

            // Pinned base frames (parked 12 & driving 0) remain resident under LRU pressure.
            cache.pinBaseModeAssets(manifest)
            assertTrue("Timed out waiting for pinned base assets", cache.awaitIdle())
            assertNotNull(cache.peekOrbitFrame(manifest, 12))
            assertNotNull(cache.peekOrbitFrame(manifest, 0))
            assertTrue("Expected pinned base assets in cache", cache.pinnedAssetCount() > 0)
        } finally {
            cache.close()
        }
    }

    @Test
    fun stage4_dashboardAndDetailsRenderQuickPack3AcrossAllThemesAndDayNightOn952x600() {
        val state = VehicleState(
            speedKmh = SignalValue(42, SignalStatus.LIVE),
            doors = DoorsState(frontLeft = DoorOpenState.OPEN, trunk = DoorOpenState.OPEN),
            lights = LightsState(lowBeam = true, positionLamp = true, leftIndicatorActive = true, brakeLamp = true)
        )
        var settingsState by mutableStateOf(
            LauncherSettings(
                language = AppLanguage.AR,
                layout = DashboardLayoutType.LUXURY_COCKPIT,
                palette = ThemePalette.MIDNIGHT_LUXURY,
                dayNightMode = DayNightMode.NIGHT,
                showVehicleGraphic = true
            )
        )
        var showDetails by mutableStateOf(false)

        composeRule.setContent {
            val s = settingsState
            QuickCockpitTheme(settings = s, illuminationOn = s.dayNightMode == DayNightMode.NIGHT) {
                if (!showDetails) {
                    DashboardScreen(
                        vehicleState = state,
                        mediaState = MediaState(),
                        liveTrip = LiveTripMetrics(),
                        activeAlerts = emptyList(),
                        pinnedApps = emptyList(),
                        settings = s,
                        previewLayout = null,
                        strings = LocalizedStrings.get(s.language),
                        loadAppIcon = { _, _ -> null },
                        onApplyPreview = {},
                        onCancelPreview = {},
                        onSelectMediaSource = {},
                        onPlayPause = {},
                        onNext = {},
                        onPrev = {},
                        onOpenFactoryMedia = {},
                        onLaunchNav = {},
                        onLaunchPhoneLink = {},
                        onLaunchApp = {},
                        onNavigate = {}
                    )
                } else {
                    VehicleDetailsScreen(
                        vehicleState = state,
                        obdState = ObdDiagnosticState(),
                        settings = s,
                        strings = LocalizedStrings.get(s.language),
                        onOpenFactoryCarSettings = {},
                        onDiscoverObd = {},
                        onConnectWifiObd = {},
                        onDisconnectObd = {}
                    )
                }
            }
        }

        // Check all 8 ThemePalettes across DAY & NIGHT on DashboardScreen
        for (palette in ThemePalette.entries) {
            for (mode in listOf(DayNightMode.DAY, DayNightMode.NIGHT)) {
                composeRule.runOnUiThread {
                    settingsState = settingsState.copy(palette = palette, dayNightMode = mode)
                }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("vehicle_sprite_viewport").assertIsDisplayed()
                composeRule.onNodeWithTag("vehicle_canvas_fallback").assertDoesNotExist()
            }
        }

        // Switch to VehicleDetailsScreen & verify controls work cleanly without falling back
        composeRule.runOnUiThread {
            showDetails = true
            settingsState = settingsState.copy(palette = ThemePalette.EMERALD_DRIVE, dayNightMode = DayNightMode.NIGHT)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vehicle_sprite_viewport").assertIsDisplayed()
        composeRule.onNodeWithTag("hood_preview_toggle").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("reset_camera_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vehicle_sprite_viewport").assertIsDisplayed()
        composeRule.onNodeWithTag("vehicle_canvas_fallback").assertDoesNotExist()
    }
}
