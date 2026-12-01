package com.example

import android.Manifest
import android.app.AppOpsManager
import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.alerts.ArabicAudioClip
import com.example.alerts.ArabicAudioManager
import com.example.data.AppCatalogRepository
import com.example.data.AppDatabase
import com.example.data.ConnectivityRepository
import com.example.data.SettingsRepository
import com.example.media.BluetoothRepository
import com.example.media.MediaSourceCoordinator
import com.example.media.RadioRepository
import com.example.media.UsbMediaRepository
import com.example.model.AlertVoicePersona
import com.example.model.AppLanguage
import com.example.model.DashboardLayoutType
import com.example.model.DayNightMode
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.SteeringButtonAction
import com.example.model.ThemePalette
import com.example.service.FloatingReturnController
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.LogicRepository
import com.example.vehicle.McuRepository
import com.example.vehicle.SystemStateRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class CockpitTwelveFixesTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun brightnessLockPersistsAndReEnforcesTargetOnExternalChange() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        Shadows.shadowOf(ctx as Application).grantPermissions(Manifest.permission.WRITE_SETTINGS)
        val appOps = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        Shadows.shadowOf(appOps).setMode(
            AppOpsManager.OPSTR_WRITE_SETTINGS,
            Process.myUid(),
            ctx.packageName,
            AppOpsManager.MODE_ALLOWED
        )
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val catalog = AppCatalogRepository(ctx, db.appPreferenceDao(), scope, Dispatchers.Unconfined, diag)
        val repo = ConnectivityRepository(ctx, catalog, diag)
        repo.start()

        assertTrue(repo.applyBrightnessLock(preventAutoDim = true, targetBrightness = 185))
        assertEquals(185, Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS))
        assertEquals(
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
        )

        // Advance uptime past the 300ms self-write guard window, simulate external system dim
        SystemClock.setCurrentTimeMillis(SystemClock.currentThreadTimeMillis() + 500L)
        Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 45)
        Settings.System.putInt(
            ctx.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        )
        // Ensure elapsedRealtime advances enough or call applyBrightnessLock/notify observer after advancing Robolectric looper
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400))
        ctx.contentResolver.notifyChange(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS), null)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        assertEquals(185, Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS))
        assertEquals(
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
        )
        assertEquals(185, repo.screenBrightness.value)

        repo.stop()
        db.close()
        scope.cancel()
    }

    @Test
    fun bluetoothPlayPauseTogglesWhenIsMusicActiveFalseAndStopWorks() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val shadowAudio = Shadows.shadowOf(audioManager)
        val shadowApp = Shadows.shadowOf(ctx as Application)
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val logic = LogicRepository(diag, scope, Dispatchers.Unconfined)
        val bt = BluetoothRepository(ctx, logic, diag, scope, Dispatchers.Unconfined)

        logic.handleEvent("onSourceChanged", "3", "0")
        bt.start()
        assertFalse(bt.state.value.isPlaying)

        // First play/pause -> transitions to playing even though AudioManager.isMusicActive stays false
        bt.playPause()
        delay(500L)
        assertTrue(bt.state.value.isPlaying)

        // Second play/pause -> toggles back to paused!
        bt.playPause()
        delay(500L)
        assertFalse(bt.state.value.isPlaying)

        // Resume, then stop dispatches KEYCODE_MEDIA_STOP and sets playing false
        bt.playPause()
        delay(500L)
        assertTrue(bt.state.value.isPlaying)

        bt.stopPlayback()
        delay(200L)
        assertFalse(bt.state.value.isPlaying)
        assertTrue(shadowAudio.dispatchedMediaKeyEvents.any { it.keyCode == KeyEvent.KEYCODE_MEDIA_STOP })
        val mediaBtns = shadowApp.broadcastIntents.filter { it.action == android.content.Intent.ACTION_MEDIA_BUTTON }
        assertTrue(mediaBtns.isNotEmpty())
        assertTrue(mediaBtns.all { it.`package` == "com.zhonghong.bluetooth" })

        bt.stop()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        scope.cancel()
    }

    @Test
    fun mediaCoordinatorSelectSourceSwitchesBetweenRadioUsbAndBt() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val shadowApp = Shadows.shadowOf(ctx as Application)
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val logic = LogicRepository(diag, scope, Dispatchers.Unconfined)
        val mcu = McuRepository(diag, scope, Dispatchers.Unconfined)
        val sys = SystemStateRepository(ctx, diag, scope)
        val usb = UsbMediaRepository(ctx, diag, scope)
        val bt = BluetoothRepository(ctx, logic, diag, scope, Dispatchers.Unconfined)
        val radio = RadioRepository(mcu, logic, diag, scope)
        val coordinator = MediaSourceCoordinator(logic, mcu, sys, usb, bt, radio, scope, ctx)

        coordinator.start()
        delay(60L)

        coordinator.selectSource(MediaSourceType.BLUETOOTH_MUSIC)
        delay(120L)
        assertEquals(MediaSourceType.BLUETOOTH_MUSIC, coordinator.mediaState.value.activeSource)
        assertTrue(shadowApp.broadcastIntents.any { it.action == "net.easyconn.a2dp.acquire" })

        coordinator.selectSource(MediaSourceType.RADIO)
        delay(120L)
        assertEquals(MediaSourceType.RADIO, coordinator.mediaState.value.activeSource)

        coordinator.selectSource(MediaSourceType.USB_MUSIC)
        delay(120L)
        assertEquals(MediaSourceType.USB_MUSIC, coordinator.mediaState.value.activeSource)

        bt.stop()
        usb.stop()
        scope.cancel()
    }

    @Test
    fun floatingReturnControllerSuppressesVisibilityAfterReverseExitGrace() {
        val oldGrace = FloatingReturnController.reverseExitGraceMs
        try {
            FloatingReturnController.reset()
            FloatingReturnController.reverseExitGraceMs = 80L

            FloatingReturnController.update(
                enabled = true,
                launcherForeground = false,
                hasWindowFocus = false,
                inReverse = true,
                inActiveCall = false
            )
            assertFalse(FloatingReturnController.state.value.shouldBeVisible)

            // Exit reverse gear -> grace window must keep floating button hidden immediately
            FloatingReturnController.update(inReverse = false)
            assertTrue(FloatingReturnController.state.value.reverseExitGraceActive)
            assertFalse(FloatingReturnController.state.value.shouldBeVisible)

            // After grace expires and Robolectric MainLooper clock advances -> button becomes eligible
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(150))
            assertFalse(FloatingReturnController.state.value.reverseExitGraceActive)
            assertTrue(FloatingReturnController.state.value.shouldBeVisible)
        } finally {
            FloatingReturnController.reverseExitGraceMs = oldGrace
            FloatingReturnController.reset()
        }
    }

    @Test
    fun arabicAudioManagerInvokesDuckCallbackDuringAlertClip() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val audio = ArabicAudioManager(ctx, scope, diag)
        val events = mutableListOf<Boolean>()
        audio.onExternalSourceDuckChanged = { events.add(it) }

        audio.playClip(ArabicAudioClip.OVERSPEED, 80)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(events.contains(true))

        audio.releasePlayerAndFocus()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse(audio.isDuckingActive)
        assertEquals(false, events.lastOrNull())

        scope.cancel()
    }

    @Test
    fun mediaCardNeverClipsAndKeepsLtrTransportOrderAcrossAllSixLayoutsInRtl() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]

        composeTestRule.runOnUiThread {
            vm.updateSettings { it.copy(language = AppLanguage.AR, showMediaCard = true) }
        }
        composeTestRule.waitForIdle()

        DashboardLayoutType.entries.forEach { layout ->
            composeTestRule.runOnUiThread { vm.applyDashboardLayout(layout) }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.settings.value.layout == layout &&
                    composeTestRule.onAllNodesWithTag("media_card").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.waitForIdle()

            val cardBounds = composeTestRule.onNodeWithTag("media_card").assertIsDisplayed().getBoundsInRoot()
            val prevBounds = composeTestRule.onNodeWithTag("media_prev_button").assertIsDisplayed().getBoundsInRoot()
            val playBounds = composeTestRule.onNodeWithTag("media_play_pause_button").assertIsDisplayed().getBoundsInRoot()
            val nextBounds = composeTestRule.onNodeWithTag("media_next_button").assertIsDisplayed().getBoundsInRoot()

            // Strictly LTR physical order: |< left of Play, Play left of >| even in Arabic RTL
            assertTrue("Prev button should be left of Next on $layout", prevBounds.left < nextBounds.left)
            assertTrue("Prev button should be left of Play on $layout", prevBounds.left < playBounds.left)
            // Zero top/bottom clipping inside MediaCard
            assertTrue("Play button top clipped on $layout", playBounds.top >= cardBounds.top)
            assertTrue("Play button bottom clipped on $layout", playBounds.bottom <= cardBounds.bottom + 1.dp)
        }
    }

    @Test
    fun mediaHubRestoresActiveBtTabShowsBtControlsInLtrAndWeatherTopBarControlsWork() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]

        try {
            // 1. Measure TopStatusStrip baseline height
            val baseTopBarRect = composeTestRule.onNodeWithTag("top_status_strip").getBoundsInRoot()
            val baseTopBarHeight = baseTopBarRect.bottom - baseTopBarRect.top

            // 2. Activate Bluetooth source and verify MediaHub auto-opens BT tab with Stop & LTR Prev/Next
            composeTestRule.runOnUiThread {
                vm.updateSettings { it.copy(language = AppLanguage.AR, showWeatherCard = true) }
                vm.selectMediaSource(MediaSourceType.BLUETOOTH_MUSIC)
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.mediaState.value.activeSource == MediaSourceType.BLUETOOTH_MUSIC &&
                    vm.settings.value.showWeatherCard &&
                    composeTestRule.onAllNodesWithTag("top_weather_chip").fetchSemanticsNodes().isNotEmpty()
            }
            // Weather chip appears immediately even before network fetch completes!
            composeTestRule.onNodeWithTag("top_weather_chip").assertIsDisplayed()

            composeTestRule.onNodeWithTag("nav_media").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("bt_activate_button").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("bt_stop_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bt_play_pause_button").assertIsDisplayed()
            val btPrev = composeTestRule.onNodeWithTag("bt_prev_button").assertIsDisplayed().getBoundsInRoot()
            val btNext = composeTestRule.onNodeWithTag("bt_next_button").assertIsDisplayed().getBoundsInRoot()
            assertTrue("BT prev button must sit to the left of BT next button", btPrev.left < btNext.left)

            // 3. Verify TopStatusStrip element toggles + scale keep exact bar height and fallback Settings rail works
            composeTestRule.runOnUiThread {
                vm.updateSettings {
                    it.copy(
                        topBarElementScale = 1.15f,
                        topBarShowClock = false,
                        topBarShowMediaPill = false,
                        topBarShowSettings = false,
                        showWeatherCard = false
                    )
                }
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                !vm.settings.value.topBarShowClock &&
                    !vm.settings.value.topBarShowMediaPill &&
                    !vm.settings.value.topBarShowSettings &&
                    !vm.settings.value.showWeatherCard &&
                    composeTestRule.onAllNodesWithTag("nav_settings_rail").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("top_clock_group").assertDoesNotExist()
            composeTestRule.onNodeWithTag("top_media_pill").assertDoesNotExist()
            composeTestRule.onNodeWithTag("top_weather_chip").assertDoesNotExist()
            composeTestRule.onNodeWithTag("nav_settings").assertDoesNotExist()
            composeTestRule.onNodeWithTag("nav_settings_rail").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()

            val scaledTopBarRect = composeTestRule.onNodeWithTag("top_status_strip").getBoundsInRoot()
            val scaledTopBarHeight = scaledTopBarRect.bottom - scaledTopBarRect.top
            assertTrue(
                "TopStatusStrip height changed on scale ($baseTopBarHeight -> $scaledTopBarHeight)",
                abs(baseTopBarHeight.value - scaledTopBarHeight.value) <= 1.0f
            )

            // 4. Verify Steering wheel key capture & custom action assignment in Settings
            composeTestRule.runOnUiThread {
                vm.onAndroidKeyDown(KeyEvent.KEYCODE_F12)
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("settings_search_input").performTextReplacement("steering")
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("steering_assign_last_key_btn").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("steering_assign_last_key_btn").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("steering_assign_action_MEDIA_NEXT").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.steeringMappings.value.any {
                    it.mcuCode == KeyEvent.KEYCODE_F12 && it.actionName == SteeringButtonAction.MEDIA_NEXT.name
                }
            }
        } finally {
            composeTestRule.runOnUiThread {
                vm.updateSettings { LauncherSettings() }
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.settings.value.topBarShowSettings &&
                    vm.settings.value.topBarShowClock &&
                    vm.settings.value.topBarShowMediaPill
            }
        }
    }

    @Test
    fun neuralArabicVoicePersonasAndSpeedControlsWork() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ArabicAudioClip.entries.forEach { clip ->
            listOf(
                clip.rawResIdFor(AlertVoicePersona.NEURAL_FEMALE),
                clip.rawResIdFor(AlertVoicePersona.NEURAL_MALE)
            ).forEach { resId ->
                ctx.resources.openRawResourceFd(resId).use { fd ->
                    assertNotNull("Missing raw resource $resId for ${clip.name}", fd)
                    assertTrue("Empty raw resource $resId for ${clip.name}", fd.length > 0L)
                }
            }
        }

        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val audio = ArabicAudioManager(ctx, scope, diag)
        audio.playClip(
            clip = ArabicAudioClip.DRIVER_SEATBELT,
            volumePercent = 85,
            speechRate = 1.25f,
            voicePersona = AlertVoicePersona.NEURAL_MALE
        )
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(ArabicAudioClip.DRIVER_SEATBELT.maleRawResId, audio.lastPlayedRawResId)
        assertEquals(1.25f, audio.lastPlayedSpeechRate, 0.001f)
        assertEquals(AlertVoicePersona.NEURAL_MALE, audio.lastPlayedPersona)
        audio.releasePlayerAndFocus()
        scope.cancel()

        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        try {
            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("settings_search_input").performTextReplacement("voice")
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("alert_voice_male_chip").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("alert_voice_female_chip").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("alert_voice_male_chip").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.onNodeWithTag("alert_speech_rate_slider").performScrollTo().assertIsDisplayed()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.settings.value.alertVoicePersona == AlertVoicePersona.NEURAL_MALE
            }
        } finally {
            composeTestRule.runOnUiThread {
                vm.updateSettings { LauncherSettings() }
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.settings.value.alertVoicePersona == AlertVoicePersona.NEURAL_FEMALE
            }
        }
    }

    @Test
    fun windowFlagKeepScreenOnPreventsTenSecondDimAndThemeFastCachePersistsAcrossRecreation() = runBlocking {
        composeTestRule.waitForIdle()
        val window = composeTestRule.activity.window
        composeTestRule.runOnUiThread {
            applyWindowBrightnessLock(
                win = window,
                preventAutoDim = true,
                lockedBrightness = 0.72f,
                screensaverVisible = false
            )
        }
        assertTrue((window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0)
        assertEquals(0.72f, window.attributes.screenBrightness, 0.01f)

        // Turning off preventAutoBrightnessDim or showing screensaver clears FLAG_KEEP_SCREEN_ON
        composeTestRule.runOnUiThread {
            applyWindowBrightnessLock(
                win = window,
                preventAutoDim = false,
                lockedBrightness = null,
                screensaverVisible = false
            )
        }
        assertTrue((window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) == 0)

        // Verify fast-cache keeps user palette & dayNightMode synchronously upon SettingsRepository recreation
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repo1 = SettingsRepository(ctx, scope1)
        try {
            repo1.update {
                it.copy(
                    palette = ThemePalette.OBSIDIAN_SPORT,
                    dayNightMode = DayNightMode.NIGHT
                )
            }
            val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo2 = SettingsRepository(ctx, scope2)
            assertEquals(ThemePalette.OBSIDIAN_SPORT, repo2.settingsState.value.palette)
            assertEquals(DayNightMode.NIGHT, repo2.settingsState.value.dayNightMode)
            scope2.cancel()
        } finally {
            repo1.resetDefaults()
            scope1.cancel()
        }
    }
}
