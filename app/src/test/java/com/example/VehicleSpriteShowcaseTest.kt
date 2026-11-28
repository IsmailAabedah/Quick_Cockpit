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
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.VehicleDetailsScreen
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import com.example.vehicle.sprite.SpriteComponentId
import com.example.vehicle.sprite.SpriteLampGroup
import com.example.vehicle.sprite.SpriteManifestParser
import com.example.vehicle.sprite.VehicleShowcaseStateMachine
import com.example.vehicle.sprite.VehicleSpriteCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
class VehicleSpriteShowcaseTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun stage1_manifestParsesAll24OrbitFramesAndAll7PosesWithValidAssets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)

        assertEquals(640, manifest.frameWidth)
        assertEquals(400, manifest.frameHeight)
        assertEquals(24, manifest.orbitAssetPaths.size)
        assertEquals(listOf(0, 45, 90, 135, 225, 270, 315), manifest.supportedPosesSorted)

        val assets = context.assets
        manifest.orbitAssetPaths.forEach { path ->
            assets.open(path).use { stream ->
                assertTrue("Empty orbit file $path", stream.readBytes().isNotEmpty())
            }
        }
        manifest.poses.forEach { (poseDeg, spec) ->
            assertEquals(poseDeg / 15, spec.orbitFrame)
            assertEquals(SpriteComponentId.entries.toSet(), spec.doors.keys)
            spec.doors.values.forEach { (step1, step2) ->
                assets.open(step1.assetPath).use { assertTrue(it.readBytes().isNotEmpty()) }
                assets.open(step2.assetPath).use { assertTrue(it.readBytes().isNotEmpty()) }
                assertTrue(step1.w > 0 && step1.h > 0)
                assertTrue(step2.w > 0 && step2.h > 0)
            }
            spec.lamps.values.forEach { lamp ->
                assets.open(lamp.assetPath).use { assertTrue(it.readBytes().isNotEmpty()) }
                assertTrue(lamp.w > 0 && lamp.h > 0)
            }
        }
    }

    @Test
    fun stage2_stateMachineStartupDrivingDoorsCloseHoldAndBrake3Hiding() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)

        // 1. Startup half-turn: orbit 15 (225°) ascending to 90° over 1.2s
        val sm = VehicleShowcaseStateMachine(playStartupSpin = true, initialNowMs = 0L)
        assertEquals(225f, sm.currentAngleDeg, 0.1f)
        val parked = VehicleState(speedKmh = SignalValue(0, SignalStatus.LIVE))
        sm.update(parked, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 0L)
        assertNull("Overlays hidden during startup spin", sm.settledPoseDeg)

        sm.update(parked, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 600L)
        assertEquals(337.5f, sm.currentAngleDeg, 2f)

        sm.update(parked, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 1200L)
        assertTrue(sm.startupDone)
        assertEquals(90f, sm.currentAngleDeg, 0.5f)
        assertEquals(90, sm.settledPoseDeg)

        // Fade-in over 150ms
        sm.update(parked, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 1350L)
        assertEquals(1f, sm.overlayFade, 0.05f)

        // 2. Driving moves smoothly to 0°; higher speed shortens transition duration without changing direction
        val fastMs = VehicleShowcaseStateMachine.computeOrbitDurationMs(90f, speedKmh = 100, isGentleDrift = false)
        val slowMs = VehicleShowcaseStateMachine.computeOrbitDurationMs(90f, speedKmh = 20, isGentleDrift = false)
        assertTrue("Expected fast ($fastMs) < slow ($slowMs)", fastMs < slowMs)

        val driving = VehicleState(speedKmh = SignalValue(75, SignalStatus.LIVE))
        sm.update(driving, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 1400L)
        assertNull(sm.settledPoseDeg)
        assertEquals(0f, sm.overlayFade, 0.01f)
        sm.update(driving, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 2600L)
        assertEquals(0f, sm.currentAngleDeg, 0.5f)
        assertEquals(0, sm.settledPoseDeg)

        // 3. Door open picks closest preferred pose (at 0°, FL prefers [90,45] -> picks 45°), orbits first, then crossfades 2 steps
        val flOpen = VehicleState(
            speedKmh = SignalValue(0, SignalStatus.LIVE),
            doors = DoorsState(frontLeft = DoorOpenState.OPEN)
        )
        sm.update(flOpen, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 2650L)
        assertEquals("Door must wait for orbit settle before opening", 0f, sm.panelProgressOf(SpriteComponentId.DOOR_DSIDE_F), 0.01f)

        // Finish orbit to 45°
        sm.update(flOpen, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 3600L)
        assertEquals(45, sm.settledPoseDeg)
        // Fade overlay in (150ms) and step through cross-fade mid-point (>0.5)
        for (t in 3620L..3940L step 40L) {
            sm.update(flOpen, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = t)
        }
        val midPlan = sm.buildDrawPlan(manifest)
        val flCmds = midPlan.patches.filter { it.component == SpriteComponentId.DOOR_DSIDE_F }
        assertTrue("Expected non-empty crossfade patches, got $flCmds", flCmds.isNotEmpty())
        val alphaSum = flCmds.sumOf { it.alpha.toDouble() }
        assertTrue("Step1+Step2 alpha must not exceed overlayFade (~1.0), got $alphaSum", alphaSum <= 1.05)

        // Complete opening (400ms)
        sm.update(flOpen, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 4200L)
        assertEquals(1f, sm.panelProgressOf(SpriteComponentId.DOOR_DSIDE_F), 0.01f)

        // 4. Closing door holds pose ~3 seconds before returning to 90°
        sm.update(parked, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 4250L)
        for (t in 4300L..4800L step 50L) {
            sm.update(parked, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = t)
        }
        assertEquals(0f, sm.panelProgressOf(SpriteComponentId.DOOR_DSIDE_F), 0.01f)
        // Still within 3s hold at 6000ms -> stays on 45°
        sm.update(parked, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 6000L)
        assertEquals(45, sm.settledPoseDeg)
        // After 3s hold (>7250ms) -> returns smoothly to 90°
        sm.update(parked, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 7400L)
        sm.update(parked, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = 8600L)
        assertEquals(90, sm.settledPoseDeg)

        // 5. Lamps + brake3 hiding when boot opens
        val brakeAndLow = VehicleState(
            speedKmh = SignalValue(0, SignalStatus.LIVE),
            lights = LightsState(lowBeam = true, positionLamp = true, brakeLamp = true, reverseLamp = true),
            isInReverse = true
        )
        for (t in 8650L..9800L step 50L) {
            sm.update(brakeAndLow, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = t)
        }
        assertEquals(135, sm.settledPoseDeg)
        val brakeClosedPlan = sm.buildDrawPlan(manifest)
        val lampAlphas = brakeClosedPlan.lamps.associate { it.group to it.alpha }
        assertEquals(0.55f, lampAlphas[SpriteLampGroup.HEAD] ?: 0f, 0.03f)
        assertEquals(1.0f, lampAlphas[SpriteLampGroup.REAR] ?: 0f, 0.03f)
        assertEquals(1.0f, lampAlphas[SpriteLampGroup.BRAKE3] ?: 0f, 0.03f)
        assertEquals(1.0f, lampAlphas[SpriteLampGroup.REV] ?: 0f, 0.03f)

        // Open boot -> brake3 MUST disappear as soon as bootProgress > 0!
        val bootOpenWithBrake = brakeAndLow.copy(doors = DoorsState(trunk = DoorOpenState.OPEN))
        for (t in 9850L..10100L step 40L) {
            sm.update(bootOpenWithBrake, hoodPreviewOpen = false, AnimationIntensity.NORMAL, nowMs = t)
        }
        assertTrue(sm.panelProgressOf(SpriteComponentId.BOOT) > 0.1f)
        val bootPlan = sm.buildDrawPlan(manifest)
        assertTrue("brake3 MUST hide whenever boot opening > 0", bootPlan.lamps.none { it.group == SpriteLampGroup.BRAKE3 })
    }

    @Test
    fun stage3_lruSpriteCacheStrictlyCapsOrbitBitmapsAt8() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manifest = SpriteManifestParser.loadFromAssets(context)
        val stubBmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val cache = VehicleSpriteCache(
            assets = context.assets,
            maxOrbitEntries = 8,
            decodeOverride = { _, _ -> stubBmp }
        )

        for (i in 0 until 15) {
            cache.getOrbitFrameOrRequest(manifest, i) {}
            Thread.sleep(25)
        }
        assertTrue("Orbit LRU size (${cache.orbitCacheCount()}) must never exceed 8", cache.orbitCacheCount() <= 8)
    }

    @Test
    fun stage4_dashboardAndDetailsRenderSpriteShowcaseAcrossThemesOn952x600() {
        val state = VehicleState(
            speedKmh = SignalValue(42, SignalStatus.LIVE),
            doors = DoorsState(frontLeft = DoorOpenState.OPEN),
            lights = LightsState(lowBeam = true, leftIndicatorActive = true, frontFog = true)
        )
        var settingsState by androidx.compose.runtime.mutableStateOf(
            LauncherSettings(
                language = AppLanguage.AR,
                layout = DashboardLayoutType.LUXURY_COCKPIT,
                palette = ThemePalette.MIDNIGHT_LUXURY,
                dayNightMode = DayNightMode.NIGHT,
                showVehicleGraphic = true
            )
        )
        var showDetails by androidx.compose.runtime.mutableStateOf(false)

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

        // Check Midnight Luxury, Daylight Silver & Obsidian Sport on DashboardScreen
        listOf(
            ThemePalette.MIDNIGHT_LUXURY to DayNightMode.NIGHT,
            ThemePalette.DAYLIGHT_SILVER to DayNightMode.DAY,
            ThemePalette.OBSIDIAN_SPORT to DayNightMode.AUTO
        ).forEach { (palette, mode) ->
            composeRule.runOnUiThread {
                settingsState = settingsState.copy(palette = palette, dayNightMode = mode)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("vehicle_sprite_viewport").assertIsDisplayed()
            composeRule.onNodeWithTag("vehicle_canvas_fallback").assertDoesNotExist()
        }

        // Switch to VehicleDetailsScreen & verify controls work cleanly without vanishing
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
