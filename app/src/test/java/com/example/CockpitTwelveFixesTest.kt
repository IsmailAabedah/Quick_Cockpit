package com.example

import android.Manifest
import android.app.AppOpsManager
import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.lifecycle.ViewModelProvider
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
import com.example.model.BtControlRoute
import com.example.model.DashboardLayoutType
import com.example.model.DayNightMode
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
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
import kotlinx.coroutines.withTimeout
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class CockpitTwelveFixesTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun activityViewModelFactoryUsesTheCurrentActivityApplicationGraph() {
        val activity = composeTestRule.activity
        val app = activity.application as QuickCockpitApplication
        val first = ViewModelProvider(activity)[CockpitViewModel::class.java]
        val second = ViewModelProvider(activity)[CockpitViewModel::class.java]

        assertSame("AndroidViewModel must receive this Activity's Application", app, first.getApplication())
        assertSame("The Activity must retain one ViewModel instance", first, second)
        assertSame("The ViewModel must observe this Application's coordinator state", app.mediaCoordinator.mediaState, first.mediaState)
    }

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
    fun bluetoothMusicControlsDoNotFallbackToAndroidMediaKeysWhenSerialPortIsUnavailable() = runBlocking {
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

        repeat(200) {
            if (!bt.state.value.btControlProbeComplete) delay(10L)
        }
        assertTrue(bt.state.value.btControlProbeComplete)
        assertFalse(bt.state.value.btControlAvailable)

        // With no writable serial endpoint, the Bluetooth music actions must fail closed.
        assertFalse(bt.playPause())
        assertFalse(bt.stopPlayback())
        assertFalse(bt.next())
        assertFalse(bt.previous())
        assertFalse(bt.state.value.isPlaying)
        assertTrue(shadowAudio.dispatchedMediaKeyEvents.isEmpty())
        assertTrue(shadowApp.broadcastIntents.none {
            it.action == android.content.Intent.ACTION_MEDIA_BUTTON
        })

        bt.stop()
        scope.cancel()
    }

    @Test(timeout = 30_000L)
    fun mediaCoordinatorSelectSourceSwitchesBetweenRadioUsbAndBt() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val shadowApp = Shadows.shadowOf(ctx as Application)
        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val logic = LogicRepository(diag, scope, Dispatchers.Unconfined)
        installFakeLogicSourceBinder(logic)
        val mcu = McuRepository(diag, scope, Dispatchers.Unconfined)
        val sys = SystemStateRepository(ctx, diag, scope)
        val usb = UsbMediaRepository(ctx, diag, scope)
        val bt = BluetoothRepository(
            ctx, logic, diag, scope, Dispatchers.Unconfined,
            requestA2dpAcquire = {
                System.out.println("CI_SOURCE_SWITCH: A2DP request entered")
                ctx.sendBroadcast(android.content.Intent("net.easyconn.a2dp.acquire")
                    .setPackage("com.zhonghong.bluetooth"))
                val previous = logic.querySourceIdSync() ?: logic.state.value.sourceId
                logic.handleEvent("onSourceChanged", "3", previous.toString())
                System.out.println("CI_SOURCE_SWITCH: fake Logic acknowledged source 3")
            }
        )
        val radio = RadioRepository(TestRadioMcuPort(), logic, diag, scope, Dispatchers.Unconfined)
        val coordinator = MediaSourceCoordinator(logic, mcu, sys, usb, bt, radio, scope, ctx)

        try {
            coordinator.start()

            // Keep the public coordinator API consumed by CockpitViewModel covered by this test.
            coordinator.setUsbNavigationFolder("/storage/udisk2/Music")
            val navigationPathField = UsbMediaRepository::class.java
                .getDeclaredField("navigationFolderPath").apply { isAccessible = true }
            assertEquals("/storage/udisk2/Music", navigationPathField.get(usb))
            withTimeout(1_000L) {
                while (coordinator.mediaState.value.usbSelectedFolderPath != "/storage/udisk2/Music") {
                    delay(10L)
                }
            }
            coordinator.clearUsbNavigationSession()
            assertEquals(null, navigationPathField.get(usb))
            // Disposing the Media Hub clears only the OEM browser's transient navigation
            // session. The launcher-owned folder remains available to Dashboard transport.
            assertEquals("/storage/udisk2/Music", coordinator.mediaState.value.usbSelectedFolderPath)
            // The explicit Play All command clears the app-owned folder scope so Dashboard
            // NEXT/PREV subsequently use the complete USB library as well.
            coordinator.playAllUsbTracks()
            assertEquals(null, navigationPathField.get(usb))
            withTimeout(1_000L) {
                while (coordinator.mediaState.value.usbSelectedFolderPath != null) delay(10L)
            }

            val fakeUsbBinder = object : android.os.Binder() {
                private var playing = false
                override fun onTransact(
                    code: Int,
                    data: android.os.Parcel,
                    reply: android.os.Parcel?,
                    flags: Int
                ): Boolean {
                    data.enforceInterface(UsbMediaRepository.IFACE)
                    when (code) {
                        UsbMediaRepository.TX_IS_PLAYING -> {
                            reply?.writeNoException()
                            reply?.writeInt(if (playing) 1 else 0)
                            return true
                        }
                        UsbMediaRepository.TX_GET_TITLE,
                        UsbMediaRepository.TX_GET_ALBUM,
                        UsbMediaRepository.TX_GET_ARTIST -> {
                            reply?.writeNoException()
                            reply?.writeString("")
                            return true
                        }
                        UsbMediaRepository.TX_SET_MUSIC_SOURCE -> {
                            reply?.writeNoException()
                            return true
                        }
                        UsbMediaRepository.TX_PLAY -> {
                            playing = true
                            reply?.writeNoException()
                            return true
                        }
                        UsbMediaRepository.TX_PAUSE -> {
                            playing = false
                            reply?.writeNoException()
                            return true
                        }
                    }
                    return super.onTransact(code, data, reply, flags)
                }
            }
            UsbMediaRepository::class.java.getDeclaredField("binder").apply { isAccessible = true }
                .set(usb, fakeUsbBinder)
            delay(60L)

            System.out.println("CI_SOURCE_SWITCH: begin Bluetooth selection")
            val bluetoothSelected = withTimeout(5_000L) {
                coordinator.selectSourceAndAwait(MediaSourceType.BLUETOOTH_MUSIC)
            }
            System.out.println("CI_SOURCE_SWITCH: Bluetooth selection finished selected=$bluetoothSelected")
            assertTrue("Bluetooth source selection did not complete within 5s", bluetoothSelected)
            assertEquals(3, logic.querySourceIdSync())
            assertTrue(shadowApp.broadcastIntents.any { it.action == "net.easyconn.a2dp.acquire" })

            System.out.println("CI_SOURCE_SWITCH: begin Radio selection")
            val radioSelected = withTimeout(6_000L) {
                coordinator.selectSourceAndAwait(MediaSourceType.RADIO)
            }
            System.out.println("CI_SOURCE_SWITCH: Radio selection finished selected=$radioSelected")
            assertTrue("Radio source selection did not complete within 6s", radioSelected)
            withTimeout(3_000L) {
                while (coordinator.mediaState.value.activeSource != MediaSourceType.RADIO) delay(20L)
            }
            assertTrue("Radio PLAYSTATE was not confirmed", radio.state.value.isPlaying)

            System.out.println("CI_SOURCE_SWITCH: begin USB selection")
            val usbSelected = withTimeout(6_000L) {
                coordinator.selectSourceAndAwait(MediaSourceType.USB_MUSIC)
            }
            System.out.println("CI_SOURCE_SWITCH: USB selection finished selected=$usbSelected")
            assertTrue("USB source selection did not complete within 6s", usbSelected)
            withTimeout(2_000L) {
                while (coordinator.mediaState.value.activeSource != MediaSourceType.USB_MUSIC) delay(20L)
            }
            assertTrue("Factory USB PLAYSTATE was not confirmed", usb.state.value.isPlaying)
        } finally {
            System.out.println("CI_SOURCE_SWITCH: begin coordinator cleanup")
            try {
                withTimeout(5_000L) { coordinator.stopAndAwait() }
                System.out.println("CI_SOURCE_SWITCH: coordinator cleanup completed")
            } finally {
                bt.stop()
                scope.cancel()
            }
        }
    }

    @Test
    fun floatingReturnControllerSuppressesVisibilityAfterReverseExitGrace() {
        val oldGrace = FloatingReturnController.reverseExitGraceMs
        try {
            FloatingReturnController.reset()
            FloatingReturnController.reverseExitGraceMs = 80L

            FloatingReturnController.reportLauncherLifecycleForeground(false)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(600))

            FloatingReturnController.update(
                enabled = true,
                hasWindowFocus = false,
                inReverse = true,
                reverseStateKnown = true,
                inActiveCall = false
            )
            assertFalse(FloatingReturnController.state.value.shouldBeVisible)

            // Exit reverse gear -> grace window must keep floating button hidden immediately
            FloatingReturnController.update(inReverse = false, reverseStateKnown = true)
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
    fun arabicAudioManagerSignalsNativeNavigationDuckWithoutChangingAndroidMusicVolume() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxMusic = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(10)
        val initialMusic = (maxMusic * 8 / 10).coerceAtLeast(4)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, initialMusic, 0)
        val maxAlarm = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(5)
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxAlarm, 0)

        val overspeedUri = Uri.parse("android.resource://${ctx.packageName}/${ArabicAudioClip.OVERSPEED.rawResId}")
        ShadowMediaPlayer.addMediaInfo(
            DataSource.toDataSource(ctx, overspeedUri),
            ShadowMediaPlayer.MediaInfo(2_500, 0)
        )

        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val audio = ArabicAudioManager(ctx, scope, diag, Dispatchers.Unconfined)
        val events = mutableListOf<Boolean>()
        audio.onNavigationVoiceStateChanged = { active -> events.add(active) }

        try {
            audio.playClip(ArabicAudioClip.OVERSPEED, 85)
            // Voice playback immediately requests the factory NAVI_VOICE start state.
            assertTrue(events.contains(true))
            assertTrue(audio.isDuckingActive)
            assertTrue(audio.isPlaybackActive())
            assertFalse(audio.isMusicStreamDucked)
            assertEquals(initialMusic, audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
            assertTrue(audio.lastAlertStreamType != AudioManager.STREAM_MUSIC)
            assertEquals(maxAlarm, audioManager.getStreamVolume(AudioManager.STREAM_ALARM))

            audio.releasePlayerAndFocus()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertFalse(audio.isDuckingActive)
            assertFalse(audio.isMusicStreamDucked)
            assertEquals(initialMusic, audioManager.getStreamVolume(AudioManager.STREAM_MUSIC))
            assertEquals(false, events.lastOrNull())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun mediaCardNeverClipsAndKeepsLtrTransportOrderAcrossAllSixLayoutsInRtl() {
        pauseComposeClockForContinuousAnimations()
        val vm = activeActivityViewModel()
        val app = composeTestRule.activity.application as QuickCockpitApplication
        val logic = app.logicRepository
        val binderField = logic.javaClass.getDeclaredField("logicBinder").apply { isAccessible = true }
        val previousBinder = binderField.get(logic)
        val previousSource = logic.state.value.sourceId
        val previousThirdSource = logic.state.value.thirdSourceId
        val previousSettings = vm.settings.value
        try {
            // This source may already be 3 because another UI test touched the shared application.
            // Force and await a real neutral -> Bluetooth edge; StateFlow correctly suppresses
            // equal-value writes, so assigning 3 again is not a synchronization operation.
            seedBluetoothPresentationState(logic, vm)
            composeTestRule.runOnUiThread {
                vm.updateSettings { it.copy(language = AppLanguage.AR, showMediaCard = true) }
            }
            try {
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    advanceComposeFrameAndIdleMainLooper()
                    vm.settings.value.language == AppLanguage.AR &&
                        vm.settings.value.showMediaCard &&
                        logic.state.value.sourceId == 3 &&
                        logic.state.value.thirdSourceId == 4096 &&
                        vm.mediaState.value.rawLogicSourceId == 3 &&
                        vm.mediaState.value.activeSource == MediaSourceType.BLUETOOTH_MUSIC &&
                        composeTestRule.onAllNodesWithTag("media_card").fetchSemanticsNodes().isNotEmpty()
                }
            } catch (failure: Throwable) {
                throw AssertionError(
                    "MediaCard fixture did not settle: logicSource=${logic.state.value.sourceId}, " +
                        "thirdSource=${logic.state.value.thirdSourceId}, rawSource=${vm.mediaState.value.rawLogicSourceId}, " +
                        "activeSource=${vm.mediaState.value.activeSource}, language=${vm.settings.value.language}, " +
                        "showMediaCard=${vm.settings.value.showMediaCard}, route=${vm.currentRoute.value}",
                    failure
                )
            }

            DashboardLayoutType.entries.forEach { layout ->
                composeTestRule.runOnUiThread { vm.applyDashboardLayout(layout) }
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    advanceComposeFrameAndIdleMainLooper()
                         vm.settings.value.layout == layout &&
                        composeTestRule.onAllNodesWithTag("media_card").fetchSemanticsNodes().isNotEmpty()
                }
                advanceComposeAnimationsAndWait()

                assertTrue(
                    "Bluetooth home card must not show a redundant Stop button on $layout",
                    composeTestRule.onAllNodesWithTag("media_stop_button").fetchSemanticsNodes().isEmpty()
                )
                val cardBounds = composeTestRule.onNodeWithTag("media_card").assertIsDisplayed().getBoundsInRoot()
                val prevBounds = composeTestRule.onNodeWithTag("media_prev_button").assertIsDisplayed().getBoundsInRoot()
                val playBounds = composeTestRule.onNodeWithTag("media_play_pause_button").assertIsDisplayed().getBoundsInRoot()
                val nextBounds = composeTestRule.onNodeWithTag("media_next_button").assertIsDisplayed().getBoundsInRoot()

                // Strictly LTR physical order: |< left of Play, Play left of >| even in Arabic RTL
                assertTrue("Prev button should be left of Next on $layout", prevBounds.left < nextBounds.left)
                assertTrue("Prev button should be left of Play on $layout", prevBounds.left < playBounds.left)
                assertTrue("Play button top clipped on $layout", playBounds.top >= cardBounds.top)
                assertTrue("Play button bottom clipped on $layout", playBounds.bottom <= cardBounds.bottom + 1.dp)
            }
        } finally {
            try {
                composeTestRule.runOnUiThread {
                    vm.updateSettings { previousSettings }
                }
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    advanceComposeFrameAndIdleMainLooper()
                    vm.settings.value == previousSettings
                }
            } finally {
                composeTestRule.runOnUiThread {
                    logic.handleEvent("onThirdSourceChanged", previousThirdSource.toString(), "4096")
                    logic.handleEvent("onSourceChanged", previousSource.toString(), "3")
                    binderField.set(logic, previousBinder)
                }
            }
        }
    }

    @Test
    fun mediaHubRestoresActiveBtTabAndTopBarRemainsCompactAndOrdered() {
        pauseComposeClockForContinuousAnimations()
        val vm = activeActivityViewModel()

        // This is a MediaHub/UI test, not a hardware A2DP integration test. Install the
        // test Binder, force a real neutral -> Bluetooth Logic edge, and wait for the app's
        // MediaState collector to consume both snapshots before checking the presentation.
        val app = composeTestRule.activity.application as QuickCockpitApplication
        val logic = app.logicRepository
        val binderField = logic.javaClass.getDeclaredField("logicBinder").apply { isAccessible = true }
        val previousBinder = binderField.get(logic)
        val previousSource = logic.state.value.sourceId
        val previousThirdSource = logic.state.value.thirdSourceId

        try {
            seedBluetoothPresentationState(logic, vm)
            composeTestRule.runOnUiThread {
                vm.updateSettings { LauncherSettings().copy(language = AppLanguage.AR, showWeatherCard = true) }
            }

            // 1. Measure TopStatusStrip baseline height after the fixture has been installed.
            val baseTopBarRect = composeTestRule.onNodeWithTag("top_status_strip").assertIsDisplayed().getBoundsInRoot()
            val baseTopBarHeight = baseTopBarRect.bottom - baseTopBarRect.top

            // 2. Verify the fake Logic source and setting write are visible in the ViewModel.
            advanceComposeAnimationsAndWait()
            try {
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    advanceComposeFrameAndIdleMainLooper()
                         logic.state.value.sourceId == 3 &&
                        logic.state.value.thirdSourceId == 4096 &&
                        vm.mediaState.value.rawLogicSourceId == 3 &&
                        vm.mediaState.value.activeSource == MediaSourceType.BLUETOOTH_MUSIC &&
                        vm.settings.value.language == AppLanguage.AR &&
                        vm.settings.value.showWeatherCard
                }
            } catch (failure: Throwable) {
                throw AssertionError(
                    "MediaHub fixture did not settle: logicSource=${logic.state.value.sourceId}, " +
                        "thirdSource=${logic.state.value.thirdSourceId}, rawSource=${vm.mediaState.value.rawLogicSourceId}, " +
                        "activeSource=${vm.mediaState.value.activeSource}, language=${vm.settings.value.language}, " +
                        "showWeatherCard=${vm.settings.value.showWeatherCard}",
                    failure
                )
            }
            assertTrue("The seeded BT source must remain reflected in the ViewModel", vm.settings.value.showWeatherCard)
            // Source, weather, GPS and launcher-map shortcuts are intentionally absent from the top bar.
            composeTestRule.onNodeWithTag("top_media_pill").assertDoesNotExist()
            composeTestRule.onNodeWithTag("top_weather_chip").assertDoesNotExist()
            composeTestRule.onNodeWithTag("top_ambient_temp").assertIsDisplayed()
            composeTestRule.onNodeWithTag("top_gps_button").assertDoesNotExist()
            composeTestRule.onNodeWithTag("nav_launch_maps").assertDoesNotExist()

            // Physical order is anchored to the original clock/date position: time/date stay on the right.
            composeTestRule.onNodeWithTag("top_clock_group").assertIsDisplayed()
            composeTestRule.onNodeWithTag("top_clock_time").assertIsDisplayed()
            composeTestRule.onNodeWithTag("top_clock_date").assertIsDisplayed()
            composeTestRule.onNodeWithTag("top_ambient_temp").assertIsDisplayed()
            val physicalLeftToRightOrder = mutableListOf(
                "emergency_exit_rail_button",
                "nav_notification_center",
                "nav_settings",
                "nav_diagnostics",
                "top_bt_button",
                "top_wifi_button"
            )
            if (composeTestRule.onAllNodesWithTag("top_usb_icon").fetchSemanticsNodes().isNotEmpty()) {
                physicalLeftToRightOrder += "top_usb_icon"
            }
            physicalLeftToRightOrder += listOf(
                "top_ambient_temp",
                "top_clock_date",
                "top_clock_time"
            )
            val leftEdges = physicalLeftToRightOrder.map { tag ->
                composeTestRule.onNodeWithTag(tag).assertIsDisplayed().getBoundsInRoot().left
            }
            assertTrue(
                "Factory exit must be leftmost; clock/date must keep their original right-side position",
                leftEdges.zipWithNext().all { (left, right) -> left < right }
            )
            val exitBounds = composeTestRule.onNodeWithTag("emergency_exit_rail_button").getBoundsInRoot()
            val exitWidth = (exitBounds.right - exitBounds.left).value
            val exitHeight = (exitBounds.bottom - exitBounds.top).value
            assertTrue(
                "Factory exit should be a compact icon-only square",
                abs(exitWidth - exitHeight) <= 1f
            )

            composeTestRule.onNodeWithTag("nav_media").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndIdleMainLooper()
                composeTestRule.onAllNodesWithTag("bt_connection_title").fetchSemanticsNodes().isNotEmpty()
            }
            advanceComposeAnimationsAndWait()
            composeTestRule.onNodeWithTag("bt_connection_title").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bt_play_pause_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bt_open_factory_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bt_stop_button").assertDoesNotExist()
            val btPrev = composeTestRule.onNodeWithTag("bt_prev_button").assertIsDisplayed().getBoundsInRoot()
            val btNext = composeTestRule.onNodeWithTag("bt_next_button").assertIsDisplayed().getBoundsInRoot()
            assertTrue("BT prev button must sit to the left of BT next button", btPrev.left < btNext.left)

            // 3. Verify TopStatusStrip element toggles + scale keep exact bar height and fallback Settings rail works
            composeTestRule.runOnUiThread {
                vm.updateSettings {
                    it.copy(
                        topBarElementScale = 1.15f,
                        topBarShowClock = false,
                        topBarShowSettings = false,
                        showWeatherCard = false
                    )
                }
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndIdleMainLooper()
                !vm.settings.value.topBarShowClock &&
                    !vm.settings.value.topBarShowSettings &&
                    !vm.settings.value.showWeatherCard &&
                    composeTestRule.onAllNodesWithTag("nav_settings_rail").fetchSemanticsNodes().isNotEmpty()
            }
            advanceComposeAnimationsAndWait()
            composeTestRule.onNodeWithTag("top_clock_group").assertDoesNotExist()
            composeTestRule.onNodeWithTag("top_media_pill").assertDoesNotExist()
            composeTestRule.onNodeWithTag("top_weather_chip").assertDoesNotExist()
            composeTestRule.onNodeWithTag("nav_settings").assertDoesNotExist()
            composeTestRule.onNodeWithTag("nav_settings_rail").assertIsDisplayed().performClick()
            advanceComposeAnimationsAndWait()

            val scaledTopBarRect = composeTestRule.onNodeWithTag("top_status_strip").getBoundsInRoot()
            val scaledTopBarHeight = scaledTopBarRect.bottom - scaledTopBarRect.top
            assertTrue(
                "TopStatusStrip height changed on scale ($baseTopBarHeight -> $scaledTopBarHeight)",
                abs(baseTopBarHeight.value - scaledTopBarHeight.value) <= 1.0f
            )

        } finally {
            try {
                composeTestRule.runOnUiThread {
                    vm.updateSettings { LauncherSettings() }
                }
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    advanceComposeFrameAndIdleMainLooper()
                    vm.settings.value.topBarShowSettings &&
                        vm.settings.value.topBarShowClock &&
                        vm.settings.value.topBarShowMediaPill
                }
            } finally {
                composeTestRule.runOnUiThread {
                    logic.handleEvent("onThirdSourceChanged", previousThirdSource.toString(), "4096")
                    logic.handleEvent("onSourceChanged", previousSource.toString(), "3")
                    binderField.set(logic, previousBinder)
                }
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
        idleMainLooperBriefly()
        assertEquals(ArabicAudioClip.DRIVER_SEATBELT.maleRawResId, audio.lastPlayedRawResId)
        assertEquals(1.25f, audio.lastPlayedSpeechRate, 0.001f)
        assertEquals(AlertVoicePersona.NEURAL_MALE, audio.lastPlayedPersona)
        audio.releasePlayerAndFocus()
        scope.cancel()

        pauseComposeClockForContinuousAnimations()
        val vm = activeActivityViewModel()
        try {
            composeTestRule.onNodeWithTag("nav_settings").performClick()
            advanceComposeAnimationsAndWait()
            // The dashboard (and its infinite MediaCard rotation) is now disposed. Resume the
            // normal test clock so Settings scroll/bring-into-view actions can settle normally.
            resumeComposeClockAfterLeavingDashboard()
            composeTestRule.onNodeWithTag("settings_search_input").performTextReplacement("voice")
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndIdleMainLooper()
                composeTestRule.onAllNodesWithTag("settings_search_result_alert-voice-engine").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("settings_search_result_alert-voice-engine").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndIdleMainLooper()
                composeTestRule.onAllNodesWithTag("alert_voice_male_chip").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("alert_voice_female_chip").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("alert_voice_male_chip").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.onNodeWithTag("alert_speech_rate_slider").performScrollTo().assertIsDisplayed()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndIdleMainLooper()
                vm.settings.value.alertVoicePersona == AlertVoicePersona.NEURAL_MALE
            }
        } finally {
            composeTestRule.runOnUiThread {
                vm.updateSettings { LauncherSettings() }
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndIdleMainLooper()
                vm.settings.value.alertVoicePersona == AlertVoicePersona.NEURAL_FEMALE
            }
        }
    }

    @Test(timeout = 30_000L)
    fun windowFlagKeepScreenOnPreventsTenSecondDimAndThemeFastCachePersistsAcrossRecreation() = runBlocking {
        // This test checks Window attributes and DataStore persistence, not Compose semantics.
        // Waiting for Compose idle here is unnecessary and can stall on ongoing UI frames.
        System.out.println("CI_DIAG windowFlag: test started without waiting for Compose idle")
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
        System.out.println("CI_DIAG windowFlag: window attribute assertions completed")

        // Verify fast-cache keeps user palette & dayNightMode synchronously upon SettingsRepository recreation.
        // Give this regression its own DataStore file so MainActivity's live settings stream cannot
        // contend with this test's migration/edit sequence.
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val fastCacheName = "quick_cockpit_settings_fast_cache_regression_test"
        val fastPrefs = ctx.applicationContext.getSharedPreferences(fastCacheName, Context.MODE_PRIVATE)
        fastPrefs.edit().putBoolean("auto_drive_mode", true).commit()

        val testDataStoreFile = File(
            ctx.filesDir,
            "datastore/quick_cockpit_settings_fast_cache_regression_test.preferences_pb"
        )
        testDataStoreFile.parentFile?.mkdirs()
        testDataStoreFile.delete()

        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val isolatedDataStore = PreferenceDataStoreFactory.create(
            scope = scope1,
            produceFile = { testDataStoreFile }
        )
        val repo1 = SettingsRepository(ctx, scope1, fastCacheName, isolatedDataStore)
        var scope2: CoroutineScope? = null
        try {
            withTimeout(10_000L) {
                while (fastPrefs.contains("auto_drive_mode")) delay(25L)
            }
            System.out.println("CI_DIAG windowFlag: isolated settings repository initialized")
            System.out.println("CI_DIAG windowFlag: first settings write started")
            withTimeout(10_000L) {
                repo1.update {
                    it.copy(
                        palette = ThemePalette.OBSIDIAN_SPORT,
                        dayNightMode = DayNightMode.NIGHT,
                        homeCustomLayoutEnabled = true,
                        homeModuleOrder = "vehicle,media,speed,navigation,sensors,trip"
                    )
                }
            }
            System.out.println("CI_DIAG windowFlag: first settings write completed")
            // Each repository launches a DataStore migration before cleaning its legacy fast-cache
            // keys. Wait for that initialization to finish before cancelling its scope; otherwise
            // a cancelled, still-queued DataStore edit can hold the shared store lock and make the
            // final reset time out intermittently in CI.
            fastPrefs.edit().putBoolean("auto_drive_mode", true).commit()
            val recreatedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            scope2 = recreatedScope
            val repo2 = SettingsRepository(ctx, recreatedScope, fastCacheName, isolatedDataStore)
            withTimeout(10_000L) {
                while (fastPrefs.contains("auto_drive_mode")) delay(25L)
            }
            System.out.println("CI_DIAG windowFlag: recreated repository initialization completed")
            assertEquals(ThemePalette.OBSIDIAN_SPORT, repo2.settingsState.value.palette)
            assertEquals(DayNightMode.NIGHT, repo2.settingsState.value.dayNightMode)
            assertTrue(repo2.settingsState.value.homeCustomLayoutEnabled)
            assertEquals(
                "vehicle,media,speed,navigation,sensors,trip",
                repo2.settingsState.value.homeModuleOrder
            )
            assertEquals(5, LauncherSettings().dangerRepeatCooldownSec)
            assertEquals(5, repo2.settingsState.value.dangerRepeatCooldownSec)
            recreatedScope.cancel()
            scope2 = null

            // Verify legacy fast-cache value 25 without migration flag upgrades to 5s automatically
            fastPrefs.edit()
                .putBoolean("auto_drive_mode", true)
                .putBoolean("cached_once", true)
                .putInt("danger_cooldown_sec", 25)
                .remove("migrated_danger_cooldown_v2")
                .commit()
            val scope3 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val repo3 = SettingsRepository(ctx, scope3, fastCacheName, isolatedDataStore)
                withTimeout(10_000L) {
                    while (fastPrefs.contains("auto_drive_mode")) delay(25L)
                }
                assertEquals(5, repo3.settingsState.value.dangerRepeatCooldownSec)
            } finally {
                scope3.cancel()
            }
        } finally {
            System.out.println("CI_DIAG windowFlag: cleanup started")
            try {
                withTimeout(10_000L) { repo1.resetDefaults() }
            } finally {
                ctx.applicationContext.getSharedPreferences(fastCacheName, Context.MODE_PRIVATE)
                    .edit().clear().commit()
                scope2?.cancel()
                scope1.cancel()
                testDataStoreFile.delete()
                System.out.println("CI_DIAG windowFlag: cleanup completed")
            }
        }
    }

    @Test
    fun bluetoothSerialTestSectionIsRemovedFromSettings() {
        pauseComposeClockForContinuousAnimations()
        // This is a static Settings-page regression; it does not need to mutate the
        // application-wide active media source as a test precondition.
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        advanceComposeAnimationsAndWait()
        composeTestRule.onNodeWithTag("settings_cat_1").performClick()
        advanceComposeAnimationsAndWait()

        composeTestRule.onNodeWithText("التحكم بموسيقى البلوتوث")
            .assertDoesNotExist()
        composeTestRule.onNodeWithTag("bt_serial_test_toggle_play_pause")
            .assertDoesNotExist()
    }

    /**
     * Resolve through MainActivity's own per-Activity factory and assert that the ViewModel
     * is backed by the same Application instance attached to the rendered Activity.
     */
    private fun activeActivityViewModel(): CockpitViewModel {
        val activity = composeTestRule.activity
        val viewModel = ViewModelProvider(activity)[CockpitViewModel::class.java]
        assertSame(activity.application, viewModel.getApplication())
        return viewModel
    }

    /**
     * Installs a deterministic Logic Binder and proves the real source pipeline consumes a
     * new Bluetooth edge. Reassigning source 3 when Logic already contains 3 is a no-op for
     * StateFlow, so it cannot wake a stale MediaSourceCoordinator snapshot.
     */
    private fun seedBluetoothPresentationState(
        logic: LogicRepository,
        vm: CockpitViewModel
    ) {
        val app = composeTestRule.activity.application as QuickCockpitApplication
        val coordinator = app.mediaCoordinator
        assertSame(app, vm.getApplication())
        assertSame(vm, activeActivityViewModel())
        assertSame(coordinator.mediaState, vm.mediaState)
        var neutralSourceId = MediaSourceType.NONE.logicSourceId
        composeTestRule.runOnUiThread {
            installFakeLogicSourceBinder(logic)
            val currentSourceId = logic.state.value.sourceId
            neutralSourceId = if (currentSourceId == MediaSourceType.NONE.logicSourceId) {
                MediaSourceType.UNKNOWN.logicSourceId
            } else {
                MediaSourceType.NONE.logicSourceId
            }
            logic.handleEvent(
                "onThirdSourceChanged",
                MediaSourceType.NONE.logicSourceId.toString(),
                logic.state.value.thirdSourceId.toString()
            )
            logic.handleEvent(
                "onSourceChanged",
                neutralSourceId.toString(),
                currentSourceId.toString()
            )
        }

        try {
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndIdleMainLooper()
                vm.mediaState.value.rawLogicSourceId == neutralSourceId &&
                    vm.mediaState.value.rawThirdSourceId == MediaSourceType.NONE.logicSourceId
            }
        } catch (failure: Throwable) {
            throw AssertionError(
                "MediaSourceCoordinator did not consume neutral Logic edge: " +
                    "logicSource=${logic.state.value.sourceId}, " +
                    "rawSource=${vm.mediaState.value.rawLogicSourceId}, " +
                    "logicThird=${logic.state.value.thirdSourceId}, " +
                    "rawThird=${vm.mediaState.value.rawThirdSourceId}",
                failure
            )
        }

        composeTestRule.runOnUiThread {
            logic.handleEvent(
                "onSourceChanged",
                MediaSourceType.BLUETOOTH_MUSIC.logicSourceId.toString(),
                neutralSourceId.toString()
            )
        }
        try {
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndIdleMainLooper()
                logic.state.value.sourceId == MediaSourceType.BLUETOOTH_MUSIC.logicSourceId &&
                    vm.mediaState.value.rawLogicSourceId == MediaSourceType.BLUETOOTH_MUSIC.logicSourceId &&
                    vm.mediaState.value.rawThirdSourceId == MediaSourceType.NONE.logicSourceId &&
                    vm.mediaState.value.activeSource == MediaSourceType.BLUETOOTH_MUSIC
            }
        } catch (failure: Throwable) {
            throw AssertionError(
                "MediaSourceCoordinator did not consume Bluetooth Logic edge: " +
                    "logicSource=${logic.state.value.sourceId}, " +
                    "mediaSource=${vm.mediaState.value.rawLogicSourceId}, " +
                    "thirdSource=${logic.state.value.thirdSourceId}, " +
                    "mediaThirdSource=${vm.mediaState.value.rawThirdSourceId}, " +
                    "activeSource=${vm.mediaState.value.activeSource}",
                failure
            )
        }
    }

    /**
     * MainActivity hosts MediaCard, whose cover uses an intentional infinite rotation while
     * playback is active. Do not let ComposeTestRule auto-advance that never-ending animation
     * when synchronizing semantics; advance the finite initial transitions explicitly instead.
     */
    private fun idleMainLooperBriefly() {
        // A full main-looper drain can keep processing frames forever while MediaCard animates.
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.MILLISECONDS)
    }

    private fun advanceComposeFrameAndIdleMainLooper() {
        composeTestRule.mainClock.advanceTimeBy(16L)
        idleMainLooperBriefly()
    }

    private fun pauseComposeClockForContinuousAnimations() {
        // Do not wait for global Compose idleness while an infinite MediaCard transition
        // is still composed. Freeze its clock, advance one finite frame window, then only
        // drain the Android main looper briefly.
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.mainClock.advanceTimeBy(500L)
        idleMainLooperBriefly()
    }

    private fun advanceComposeAnimationsAndWait(durationMillis: Long = 500L) {
        // The test clock is intentionally frozen from auto-advance; advance finite transitions
        // explicitly and avoid waitForIdle() while the Dashboard's infinite rotation exists.
        composeTestRule.mainClock.advanceTimeBy(durationMillis)
        idleMainLooperBriefly()
    }

    private fun resumeComposeClockAfterLeavingDashboard() {
        // Call only after navigation has removed the Dashboard and its infinite MediaCard animation.
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
    }
}
