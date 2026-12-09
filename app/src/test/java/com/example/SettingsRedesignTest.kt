package com.example

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import com.example.model.AppLanguage
import com.example.model.DayNightMode
import com.example.model.GaugeStyle
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.resolveDaylightState
import com.example.ui.theme.resolveCockpitThemeSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class SettingsRedesignTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun resolveDaylightStateWorksForAutoWithHeadlightsAndClockFallback() {
        // Explicit Day/Night override clock and CAN signals
        assertTrue(resolveDaylightState(DayNightMode.DAY, illuminationOn = true, hasLiveIlluminationSignal = true, hourOfDay = 23))
        assertFalse(resolveDaylightState(DayNightMode.NIGHT, illuminationOn = false, hasLiveIlluminationSignal = true, hourOfDay = 12))

        // AUTO strictly follows head unit clock (06:00..18:59 Day, 19:00..05:59 Night)
        // and does NOT flip randomly when illuminationOn / hasLiveIlluminationSignal changes
        for (live in listOf(false, true)) {
            for (ill in listOf(false, true)) {
                assertFalse(resolveDaylightState(DayNightMode.AUTO, illuminationOn = ill, hasLiveIlluminationSignal = live, hourOfDay = 0))
                assertFalse(resolveDaylightState(DayNightMode.AUTO, illuminationOn = ill, hasLiveIlluminationSignal = live, hourOfDay = 5))
                assertTrue(resolveDaylightState(DayNightMode.AUTO, illuminationOn = ill, hasLiveIlluminationSignal = live, hourOfDay = 6))
                assertTrue(resolveDaylightState(DayNightMode.AUTO, illuminationOn = ill, hasLiveIlluminationSignal = live, hourOfDay = 12))
                assertTrue(resolveDaylightState(DayNightMode.AUTO, illuminationOn = ill, hasLiveIlluminationSignal = live, hourOfDay = 18))
                assertFalse(resolveDaylightState(DayNightMode.AUTO, illuminationOn = ill, hasLiveIlluminationSignal = live, hourOfDay = 19))
                assertFalse(resolveDaylightState(DayNightMode.AUTO, illuminationOn = ill, hasLiveIlluminationSignal = live, hourOfDay = 22))
                assertFalse(resolveDaylightState(DayNightMode.AUTO, illuminationOn = ill, hasLiveIlluminationSignal = live, hourOfDay = 23))
            }
        }
    }

    @Test
    fun selectedPaletteIdentityRemainsStableAcrossDayNightModesAndLifecycleHours() {
        val hours = listOf(0, 5, 6, 12, 18, 19, 23)

        ThemePalette.entries.forEach { palette ->
            DayNightMode.entries.forEach { mode ->
                hours.forEach { hour ->
                    val spec = resolveCockpitThemeSpec(
                        settings = LauncherSettings(palette = palette, dayNightMode = mode),
                        hourOfDay = hour
                    )

                    assertEquals(
                        "Selected palette must not be replaced: palette=$palette mode=$mode hour=$hour",
                        palette,
                        spec.effectivePalette
                    )

                    val expectedDaylight = when (mode) {
                        DayNightMode.DAY -> true
                        DayNightMode.NIGHT -> false
                        DayNightMode.AUTO -> hour in 6..18
                    }
                    assertEquals(
                        "Only AUTO may follow the clock: mode=$mode hour=$hour",
                        expectedDaylight,
                        spec.isDaylight
                    )
                }
            }
        }
    }

    @Test
    fun separatedDayNightAndGaugeStyleUpdateDashboardAndResetRequiresConfirmation() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val sStringsAr = LocalizedStrings.settings(AppLanguage.AR)
        val stringsAr = LocalizedStrings.get(AppLanguage.AR)

        try {
            // Dismiss any active overlay directly so it cannot consume the Settings tap.
            vm.dismissScreensaver()
            composeTestRule.waitForIdle()
            assertFalse(vm.screensaverVisible.value)

            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.currentRoute.value == CockpitRoute.SETTINGS &&
                    composeTestRule.onAllNodesWithTag("day_night_DAY").fetchSemanticsNodes().isNotEmpty()
            }

            // Switch Day/Night independently from Palette
            composeTestRule.onNodeWithTag("day_night_DAY").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.settings.value.dayNightMode == DayNightMode.DAY
            }
            assertEquals(ThemePalette.MIDNIGHT_LUXURY, vm.settings.value.palette)

            // Switch Gauge Style independently to DIGITAL
            composeTestRule.onNodeWithTag("gauge_style_DIGITAL").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.settings.value.gaugeStyle == GaugeStyle.DIGITAL
            }

            // Verify Dashboard renders AdaptiveSpeedometer without error in Day mode + Digital style
            composeTestRule.onNodeWithTag("nav_home").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.currentRoute.value == CockpitRoute.DASHBOARD &&
                    composeTestRule.onAllNodesWithTag("dashboard_speed_gauge").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("dashboard_speed_gauge").assertIsDisplayed()

            // Return to Settings -> Category 5 (Vehicle, System & Privacy) and check safe Reset Confirmation Dialog
            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("settings_cat_5").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("settings_cat_5").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("settings_reset_trigger_btn").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("settings_reset_trigger_btn").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithText(sStringsAr.confirmResetTitle).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText(sStringsAr.confirmResetTitle).assertIsDisplayed()

            // Settings should NOT be reset until user confirms
            assertEquals(GaugeStyle.DIGITAL, vm.settings.value.gaugeStyle)
            composeTestRule.onNodeWithText(stringsAr.cancel).performClick()
            composeTestRule.waitForIdle()
            assertEquals(DayNightMode.DAY, vm.settings.value.dayNightMode)
        } finally {
            composeTestRule.runOnUiThread {
                vm.updateSettings { LauncherSettings() }
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.settings.value.dayNightMode == DayNightMode.AUTO &&
                    vm.settings.value.gaugeStyle == GaugeStyle.CIRCULAR
            }
        }
    }

    /**
     * Isolates the ViewModel/DataStore persistence path from Compose pointer/semantics dispatch.
     * Kept as a regression guard so a tile-click failure cannot be misdiagnosed as a storage timeout.
     */
    @Test
    fun viewModelSettingsUpdatePublishesDayNightChange() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        try {
            val completionFailure = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
            val updateJobRef = java.util.concurrent.atomic.AtomicReference<kotlinx.coroutines.Job?>(null)
            composeTestRule.runOnUiThread {
                val job = vm.updateSettings { it.copy(dayNightMode = DayNightMode.DAY) }
                job.invokeOnCompletion { cause -> completionFailure.set(cause) }
                updateJobRef.set(job)
            }
            val updateJob = requireNotNull(updateJobRef.get()) { "Settings update job was not created on Main" }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                updateJob.isCompleted
            }
            assertFalse(
                "Settings update coroutine was cancelled or failed: ${completionFailure.get()}",
                updateJob.isCancelled
            )
            assertEquals(DayNightMode.DAY, vm.settings.value.dayNightMode)
        } finally {
            composeTestRule.runOnUiThread {
                vm.updateSettings { LauncherSettings() }
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.settings.value.dayNightMode == DayNightMode.AUTO
            }
        }
    }



    
    /**
     * Reproduces the observed failure mode: the first DataStore write succeeded while the next
     * sequential write stalled when the repository observer shared the Main dispatcher.
     */
    @Test
    fun settingsRepositoryCommitsConsecutiveUpdates() {
        composeTestRule.waitForIdle()
        val repository = (composeTestRule.activity.application as QuickCockpitApplication).settingsRepository
        val initialMode = repository.settingsState.value.dayNightMode

        runBlocking(Dispatchers.IO) {
            withTimeout(5_000L) {
                repository.update { it.copy(dayNightMode = DayNightMode.DAY) }
            }
            assertEquals(DayNightMode.DAY, repository.settingsState.value.dayNightMode)

            withTimeout(5_000L) {
                repository.update { it.copy(dayNightMode = DayNightMode.NIGHT) }
            }
            assertEquals(DayNightMode.NIGHT, repository.settingsState.value.dayNightMode)

            withTimeout(5_000L) {
                repository.update { it.copy(dayNightMode = initialMode) }
            }
        }
        assertEquals(initialMode, repository.settingsState.value.dayNightMode)
    }

}
