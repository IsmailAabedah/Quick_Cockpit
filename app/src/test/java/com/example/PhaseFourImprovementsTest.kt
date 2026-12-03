package com.example

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.IntentFilter
import android.os.Looper
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import androidx.lifecycle.ViewModelProvider
import com.example.alerts.ArabicAudioClip
import com.example.data.AppCatalogRepository
import com.example.data.AppDatabase
import com.example.data.ConnectivityRepository
import com.example.media.M3uPlaylistParser
import com.example.model.AppLanguage
import com.example.model.TpmsWheelState
import com.example.model.WheelPosition
import com.example.service.FloatingReturnController
import com.example.service.FloatingReturnPolicyState
import com.example.ui.strings.LocalizedStrings
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.SimulationPreset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class PhaseFourImprovementsTest {
    @Before
    fun disableVisualWelcomeAndAutomaticDriveModeInUiTests() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        composeTestRule.runOnUiThread {
            vm.updateSettings { it.copy(startupWelcomeEnabled = false, autoDriveModeEnabled = false) }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.settings.value.startupWelcomeEnabled
        }
    }



    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun floatingReturnControllerHidesInstantlyInsideLauncherReverseOrCallAndShowsOutsideOnly() {
        FloatingReturnController.reset()
        val outsideReady = FloatingReturnPolicyState(
            enabled = true,
            launcherForeground = false,
            hasWindowFocus = false,
            inReverse = false,
            inActiveCall = false
        )
        assertTrue(outsideReady.shouldBeVisible)
        assertFalse(outsideReady.copy(launcherForeground = true).shouldBeVisible)
        assertFalse(outsideReady.copy(hasWindowFocus = true).shouldBeVisible)
        assertFalse(outsideReady.copy(inReverse = true).shouldBeVisible)
        assertFalse(outsideReady.copy(inActiveCall = true).shouldBeVisible)
        assertFalse(outsideReady.copy(enabled = false).shouldBeVisible)

        FloatingReturnController.update(
            enabled = true,
            launcherForeground = false,
            hasWindowFocus = false,
            inReverse = false,
            inActiveCall = false
        )
        assertTrue(FloatingReturnController.state.value.shouldBeVisible)

        FloatingReturnController.update(launcherForeground = true)
        assertFalse(FloatingReturnController.state.value.shouldBeVisible)
    }

    @Test
    fun connectivityRepositoryOpensSystemWifiAndBtSettingsWithoutZhongHongDialerHijack() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val shadowApp = Shadows.shadowOf(ctx as Application)
        val shadowPm = Shadows.shadowOf(ctx.packageManager)

        val wifiComp = ComponentName("com.android.settings", "com.android.settings.wifi.WifiSettingsActivity")
        val btComp = ComponentName("com.android.settings", "com.android.settings.bluetooth.BluetoothSettingsActivity")
        shadowPm.addActivityIfNotPresent(wifiComp)
        shadowPm.addActivityIfNotPresent(btComp)
        shadowPm.addIntentFilterForActivity(wifiComp, IntentFilter(Settings.ACTION_WIFI_SETTINGS).apply {
            addCategory(android.content.Intent.CATEGORY_DEFAULT)
        })
        shadowPm.addIntentFilterForActivity(btComp, IntentFilter(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
            addCategory(android.content.Intent.CATEGORY_DEFAULT)
        })

        val diag = DiagnosticCenter()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
        val catalog = AppCatalogRepository(ctx, db.appPreferenceDao(), scope, Dispatchers.Unconfined, diag)
        val repo = ConnectivityRepository(ctx, catalog, diag)

        shadowApp.clearNextStartedActivities()
        repo.openWifiSettings()
        val wifiIntent = shadowApp.nextStartedActivity
        assertNotNull(wifiIntent)
        assertEquals(Settings.ACTION_WIFI_SETTINGS, wifiIntent.action)

        shadowApp.clearNextStartedActivities()
        repo.openBluetoothSettings()
        val btIntent = shadowApp.nextStartedActivity
        assertNotNull(btIntent)
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, btIntent.action)
        assertNull(btIntent.component)

        repo.stop()
        db.close()
        scope.cancel()
    }

    @Test
    fun m3uParserExtractsGroupsLogosAndDeduplicatesUrls() {
        val raw = """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://example.com/a.png" group-title="الأخبار",العربية مباشر
            https://stream.example.com/live/arabiya.m3u8
            #EXTINF:-1 group-title="الرياضة",قناة رياضية
            https://stream.example.com/live/sports.m3u8
            #EXTINF:-1 group-title="مكرر",مكرر
            https://stream.example.com/live/arabiya.m3u8
        """.trimIndent()

        val parsed = M3uPlaylistParser.parseText(raw)
        assertEquals(2, parsed.size)
        assertEquals("العربية مباشر", parsed[0].name)
        assertEquals("الأخبار", parsed[0].groupTitle)
        assertEquals("https://example.com/a.png", parsed[0].logoUrl)
        assertEquals("قناة رياضية", parsed[1].name)
        assertEquals("الرياضة", parsed[1].groupTitle)
    }

    @Test
    fun bundledArabicAudioMp3ClipsAndDetailedTpmsStringsExist() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ArabicAudioClip.entries.forEach { clip ->
            ctx.resources.openRawResourceFd(clip.rawResId).use { fd ->
                assertNotNull("Missing raw clip ${clip.name}", fd)
                assertTrue("Empty raw clip ${clip.name}", fd.length > 0L)
            }
        }

        val ar = LocalizedStrings.get(AppLanguage.AR)
        val low = TpmsWheelState(WheelPosition.FL, pressureBar = 1.7, isReady = true, pressureStatus = 2, systemConfigured = true)
        val veryLow = low.copy(pressureStatus = 1)
        val high = low.copy(pressureStatus = 3)
        val veryHigh = low.copy(pressureStatus = 4)
        val leak = low.copy(airLeakError = true)
        val fault = low.copy(sensorError = true)
        val normal = low.copy(pressureStatus = 0)
        val lowBat = normal.copy(lowBattery = true)
        val cached = TpmsWheelState(WheelPosition.FL, pressureBar = 2.2, isReady = false, isCached = true, systemConfigured = true)

        assertEquals("منخفض", ar.tpmsWheelConditionLabel(low))
        assertEquals("منخفض جداً", ar.tpmsWheelConditionLabel(veryLow))
        assertEquals("مرتفع", ar.tpmsWheelConditionLabel(high))
        assertEquals("مرتفع جداً", ar.tpmsWheelConditionLabel(veryHigh))
        assertEquals("تسريب هواء", ar.tpmsWheelConditionLabel(leak))
        assertEquals("خلل في الحساس", ar.tpmsWheelConditionLabel(fault))
        assertEquals("طبيعي", ar.tpmsWheelConditionLabel(normal))
        assertEquals("بطارية منخفضة", ar.tpmsWheelConditionLabel(lowBat))
        assertEquals("آخر قراءة", ar.tpmsWheelConditionLabel(cached))
    }

    @Test
    fun dashboardAndSettingsRenderWithoutClutterHintsOrRawEnums() {
        composeTestRule.waitForIdle()

        // Home clutter hints must stay removed
        composeTestRule.onNodeWithText("اسحب لتدوير السيارة • انقر لفتح التفاصيل").assertDoesNotExist()
        composeTestRule.onNodeWithText("ثبّت تطبيقاتك المفضلة من شاشة التطبيقات لتظهر هنا").assertDoesNotExist()

        // Navigate to Settings and verify zero exposed English enum / MCU key leakage
        composeTestRule.onNodeWithTag("nav_settings").performClick()
        composeTestRule.waitForIdle()

        val forbidden = listOf(
            "ROYAL_SAPPHIRE",
            "CHAMPAGNE_TITANIUM",
            "CARBON_AMBER",
            "SYS_VOL",
            "SYS_MID",
            "AUTO_ICM_FIRST",
            "WESTERN",
            "SPORT_ANALOG",
            "BASS_BOOST"
        )
        forbidden.forEach { rawToken ->
            composeTestRule.onNodeWithText(rawToken).assertDoesNotExist()
        }

        // Open Media -> IPTV tab while moving (initial sim speed = 64): must lock video & IPTV
        composeTestRule.onNodeWithTag("nav_media").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_tab_iptv").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("تم إيقاف الفيديو والبث أثناء حركة السيارة حفاظاً على السلامة").assertIsDisplayed()
        composeTestRule.onNodeWithTag("iptv_search_input").assertDoesNotExist()

        // Switch vehicle to PARKED_READY: IPTV search + M3U import must unlock and display
        val vm = androidx.lifecycle.ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        composeTestRule.runOnUiThread {
            vm.applySimulationPreset(SimulationPreset.PARKED_READY)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("iptv_search_input").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("iptv_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("iptv_open_m3u_dialog").assertIsDisplayed()
    }
}
