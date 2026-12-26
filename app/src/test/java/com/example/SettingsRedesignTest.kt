package com.example

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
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
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class SettingsRedesignTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun dismissScreensaverBeforeEachSettingsTest() {
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        println("SETTINGS_TEST_SETUP_DISMISS_SCREENSAVER_BEGIN")
        dismissScreensaverForSettingsTest(vm)
        println("SETTINGS_TEST_SETUP_DISMISS_SCREENSAVER_COMPLETE")
    }

    /**
     * DataStore writes are asynchronous. Wait for both the ViewModel job and the published
     * settings snapshot so one Robolectric test cannot leak preferences into the next.
     */
    private fun resetSettingsAndAwait(vm: CockpitViewModel) {
        val resetJob = vm.updateSettings { LauncherSettings() }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            resetJob.isCompleted && vm.settings.value == LauncherSettings()
        }
    }

    /**
     * The ViewModel owns screensaver visibility and dismissScreensaver() updates its StateFlow
     * synchronously. Apply one bounded Compose frame for the corresponding recomposition, but
     * do not query the semantics tree from shared setup: semantics synchronization can wait for
     * global Compose idleness while the Dashboard's continuous animation is still composed.
     */
    private fun dismissScreensaverForSettingsTest(vm: CockpitViewModel) {
        val previousAutoAdvance = composeTestRule.mainClock.autoAdvance
        composeTestRule.mainClock.autoAdvance = false
        try {
            vm.dismissScreensaver()
            composeTestRule.mainClock.advanceTimeByFrame()
            assertFalse(
                "Screensaver state must be cleared before a settings test",
                vm.screensaverVisible.value
            )
        } finally {
            composeTestRule.mainClock.autoAdvance = previousAutoAdvance
        }
    }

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
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val sStringsAr = LocalizedStrings.settings(AppLanguage.AR)
        val stringsAr = LocalizedStrings.get(AppLanguage.AR)

        try {
            val languageUpdate = vm.updateSettings { it.copy(language = AppLanguage.AR) }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                languageUpdate.isCompleted && vm.settings.value.language == AppLanguage.AR
            }

            // A playing MediaCard from a prior test can keep an infinite rotation alive.
            // Freeze before performClick(), because Compose semantics actions wait for global idleness.
            assertFalse(vm.screensaverVisible.value)
            pauseClockForDashboardAnimation()
            println("DAY_NIGHT_STAGE=dashboard_clock_paused")

            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndDrainMainLooper()
                vm.currentRoute.value == CockpitRoute.SETTINGS &&
                    composeTestRule.onAllNodesWithTag("settings_section_display-day-night").fetchSemanticsNodes().isNotEmpty()
            }
            // AnimatedContent can keep the outgoing Dashboard composed after the Settings
            // destination first appears. Finish that finite exit while the infinite media
            // rotation remains frozen; only then is global Compose idleness safe to await.
            finishDashboardExitTransitionWhileClockPaused()
            resumeClockAfterDashboardIsDisposed()
            println("DAY_NIGHT_STAGE=settings_ready")

            // Expand Day/Night, then change its mode independently from Palette.
            composeTestRule.onNodeWithTag("settings_section_display-day-night").performScrollTo().performClick()
            composeTestRule.onNodeWithTag("day_night_DAY").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                vm.settings.value.dayNightMode == DayNightMode.DAY
            }
            assertEquals(ThemePalette.MIDNIGHT_LUXURY, vm.settings.value.palette)

            // Switch Gauge Style independently to DIGITAL.
            composeTestRule.onNodeWithTag("settings_section_display-gauge-style").performScrollTo().performClick()
            composeTestRule.onNodeWithTag("gauge_style_DIGITAL").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                vm.settings.value.gaugeStyle == GaugeStyle.DIGITAL
            }

            // Verify Dashboard renders AdaptiveSpeedometer without error in Day mode + Digital style.
            // The click starts while Settings is visible (no MediaCard animation is composed yet).
            composeTestRule.onNodeWithTag("nav_home").assertIsDisplayed().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                vm.currentRoute.value == CockpitRoute.DASHBOARD &&
                    composeTestRule.onAllNodesWithTag("dashboard_speed_gauge").fetchSemanticsNodes().isNotEmpty()
            }
            // Dashboard may now contain a playing MediaCard; pause before any further semantics action.
            pauseClockForDashboardAnimation()
            println("DAY_NIGHT_STAGE=dashboard_clock_paused_after_gauge")
            composeTestRule.onNodeWithTag("dashboard_speed_gauge").assertIsDisplayed()

            // Return to Settings -> Category 5 (Vehicle, System & Privacy) and check safe Reset Confirmation Dialog.
            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndDrainMainLooper()
                vm.currentRoute.value == CockpitRoute.SETTINGS &&
                    composeTestRule.onAllNodesWithTag("settings_cat_5").fetchSemanticsNodes().isNotEmpty()
            }
            finishDashboardExitTransitionWhileClockPaused()
            resumeClockAfterDashboardIsDisposed()
            println("DAY_NIGHT_STAGE=settings_ready_for_reset_confirmation")
            composeTestRule.onNodeWithTag("settings_cat_5").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.onNodeWithText(sStringsAr.settingsVehicleSystem).assertIsDisplayed()
            composeTestRule.onNodeWithTag("settings_section_vehicle-data").performScrollTo().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                composeTestRule.onAllNodesWithTag("settings_reset_trigger_btn").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("settings_reset_trigger_btn").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                composeTestRule.onAllNodesWithText(sStringsAr.confirmResetTitle).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithText(sStringsAr.confirmResetTitle).assertIsDisplayed()
            assertOnlySystemConfirmationDialog(
                expectedTitle = sStringsAr.confirmResetTitle,
                otherTitles = listOf("مسح سجل الرحلات؟", "مسح أرشيف التنبيهات؟"),
                operation = "reset settings"
            )
            assertSettingsConfirmationButtonsSeparated(
                confirmTag = "settings_reset_confirm_action",
                cancelTag = "settings_reset_cancel_action",
                operation = "reset settings"
            )
            assertConfirmationKeepsRtlOrderForFirstHalfSecond(
                confirmTag = "settings_reset_confirm_action",
                cancelTag = "settings_reset_cancel_action",
                operation = "reset settings"
            )

            // Settings should NOT be reset until user confirms
            assertEquals(GaugeStyle.DIGITAL, vm.settings.value.gaugeStyle)
            composeTestRule.onNodeWithText(stringsAr.cancel).performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                composeTestRule.mainClock.advanceTimeByFrame()
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                composeTestRule.onAllNodesWithText(sStringsAr.confirmResetTitle).fetchSemanticsNodes().isEmpty()
                    && composeTestRule.onAllNodesWithTag(
                        "settings_system_confirmation_dialog",
                        useUnmergedTree = true
                    ).fetchSemanticsNodes().isEmpty()
            }
            assertEquals(DayNightMode.DAY, vm.settings.value.dayNightMode)
        } finally {
            // Never restore automatic clock advancement while the Dashboard's infinite cover
            // transition is still composed; leave the test Activity on the finite Settings route.
            if (vm.currentRoute.value == CockpitRoute.DASHBOARD) {
                pauseClockForDashboardAnimation()
                composeTestRule.onNodeWithTag("nav_settings").performClick()
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    advanceComposeFrameAndDrainMainLooper()
                    vm.currentRoute.value == CockpitRoute.SETTINGS
                }
                finishDashboardExitTransitionWhileClockPaused()
                resumeClockAfterDashboardIsDisposed()
            }
            resetSettingsAndAwait(vm)
            composeTestRule.mainClock.autoAdvance = true
        }
    }


    @Test
    fun settingsAccordionAndSearchNavigateToTheExactGroup() {
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        try {
            assertFalse(vm.screensaverVisible.value)

            // A previous test can leave a playing MediaCard composed on Dashboard. Freeze its
            // infinite rotation before performClick(), because Compose semantics actions wait for
            // global idleness and that animation prevents the Dashboard from ever becoming idle.
            pauseClockForDashboardAnimation()
            println("SETTINGS_ACCORDION_STAGE=dashboard_clock_paused")

            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndDrainMainLooper()
                vm.currentRoute.value == CockpitRoute.SETTINGS
            }

            // The route changes before AnimatedContent has necessarily disposed the outgoing
            // Dashboard. Finish that finite exit while the MediaCard rotation remains paused.
            finishDashboardExitTransitionWhileClockPaused()
            resumeClockAfterDashboardIsDisposed()
            println("SETTINGS_ACCORDION_STAGE=settings_ready")

            val firstSectionByCategory = listOf(
                "display-home-editor",
                "media-source",
                "alert-voice-engine",
                "language-interface",
                "navigation-app",
                "vehicle-odometer"
            )
            firstSectionByCategory.forEachIndexed { category, sectionKey ->
                if (category > 0) {
                    composeTestRule.onNodeWithTag("settings_cat_$category")
                        .performScrollTo()
                        .performClick()
                }
                val collapsedTag = "settings_section_state_${sectionKey}_collapsed_managed"
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                    composeTestRule.onAllNodesWithTag(collapsedTag).fetchSemanticsNodes().isNotEmpty()
                }
                composeTestRule.onNodeWithTag(collapsedTag).assertIsDisplayed()
            }

            // Returning to the first category still leaves its section closed until the user opens it.
            composeTestRule.onNodeWithTag("settings_cat_0")
                .performScrollTo()
                .performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                composeTestRule.onAllNodesWithTag("settings_section_state_display-home-editor_collapsed_managed")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("settings_section_display-day-night").performScrollTo().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                composeTestRule.onAllNodesWithTag("settings_section_state_display-day-night_expanded_managed").fetchSemanticsNodes().isNotEmpty() &&
                    composeTestRule.onAllNodesWithTag("day_night_DAY").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("day_night_DAY").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("settings_section_display-day-night").performScrollTo().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                composeTestRule.onAllNodesWithTag("settings_section_state_display-day-night_collapsed_managed").fetchSemanticsNodes().isNotEmpty()
            }
            // The header state must collapse before the conditional content is removed.
            composeTestRule.onNodeWithTag("day_night_DAY").assertDoesNotExist()

            composeTestRule.onNodeWithTag("settings_search_input").performTextInput("سطوع")
            composeTestRule.onNodeWithTag("settings_search_result_display-brightness").assertIsDisplayed().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                composeTestRule.onAllNodesWithTag("settings_screen_brightness_slider").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("settings_section_display-brightness").assertIsDisplayed()
            composeTestRule.onNodeWithTag("settings_screen_brightness_slider").performScrollTo().assertIsDisplayed()
        } finally {
            // Recover to a finite Settings route even if an assertion fails while Dashboard is
            // still active. Never restore autoAdvance while its infinite MediaCard is composed.
            if (vm.currentRoute.value == CockpitRoute.DASHBOARD) {
                pauseClockForDashboardAnimation()
                composeTestRule.onNodeWithTag("nav_settings").performClick()
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    advanceComposeFrameAndDrainMainLooper()
                    vm.currentRoute.value == CockpitRoute.SETTINGS
                }
            }
            if (!composeTestRule.mainClock.autoAdvance && vm.currentRoute.value == CockpitRoute.SETTINGS) {
                finishDashboardExitTransitionWhileClockPaused()
                resumeClockAfterDashboardIsDisposed()
            }
            resetSettingsAndAwait(vm)
            composeTestRule.mainClock.autoAdvance = true
        }
    }

    @Test
    fun tripAndAlertHistoryDeletionRequireSeparateConfirmation() {
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val stringsAr = LocalizedStrings.get(AppLanguage.AR)
        try {
            val languageUpdate = vm.updateSettings { it.copy(language = AppLanguage.AR) }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                languageUpdate.isCompleted && vm.settings.value.language == AppLanguage.AR
            }
            assertFalse(vm.screensaverVisible.value)

            // Dashboard can retain a playing MediaCard with an infinite animation. Freeze it
            // before the first semantics action: performClick() waits for global Compose idle.
            pauseClockForDashboardAnimation()
            println("TRIP_ALERT_STAGE=dashboard_clock_paused")

            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                advanceComposeFrameAndDrainMainLooper()
                vm.currentRoute.value == CockpitRoute.SETTINGS &&
                    composeTestRule.onAllNodesWithTag("settings_cat_5").fetchSemanticsNodes().isNotEmpty()
            }

            // Route state may change before AnimatedContent disposes the outgoing Dashboard.
            // Finish that finite exit while the infinite MediaCard rotation remains paused.
            finishDashboardExitTransitionWhileClockPaused()
            resumeClockAfterDashboardIsDisposed()
            println("TRIP_ALERT_STAGE=settings_ready")

            composeTestRule.onNodeWithTag("settings_cat_5").performScrollTo().performClick()
            composeTestRule.onNodeWithTag("settings_section_vehicle-data").performScrollTo().performClick()

            composeTestRule.onNodeWithTag("settings_clear_trips_btn").performScrollTo().performClick()
            composeTestRule.onNodeWithText("مسح سجل الرحلات؟").assertIsDisplayed()
            assertOnlySystemConfirmationDialog(
                expectedTitle = "مسح سجل الرحلات؟",
                otherTitles = listOf(
                    LocalizedStrings.settings(AppLanguage.AR).confirmResetTitle,
                    "مسح أرشيف التنبيهات؟"
                ),
                operation = "clear trip history"
            )
            assertSettingsConfirmationButtonsSeparated(
                confirmTag = "settings_clear_trips_confirm_action",
                cancelTag = "settings_clear_trips_cancel_action",
                operation = "clear trip history"
            )
            assertConfirmationKeepsRtlOrderForFirstHalfSecond(
                confirmTag = "settings_clear_trips_confirm_action",
                cancelTag = "settings_clear_trips_cancel_action",
                operation = "clear trip history"
            )
            composeTestRule.onNodeWithText(stringsAr.cancel).performClick()
            waitForSystemConfirmationDismissed()

            composeTestRule.onNodeWithTag("settings_clear_alerts_btn").performScrollTo().performClick()
            composeTestRule.onNodeWithText("مسح أرشيف التنبيهات؟").assertIsDisplayed()
            assertOnlySystemConfirmationDialog(
                expectedTitle = "مسح أرشيف التنبيهات؟",
                otherTitles = listOf(
                    LocalizedStrings.settings(AppLanguage.AR).confirmResetTitle,
                    "مسح سجل الرحلات؟"
                ),
                operation = "clear alert archive"
            )
            assertSettingsConfirmationButtonsSeparated(
                confirmTag = "settings_clear_alerts_confirm_action",
                cancelTag = "settings_clear_alerts_cancel_action",
                operation = "clear alert history"
            )
            assertConfirmationKeepsRtlOrderForFirstHalfSecond(
                confirmTag = "settings_clear_alerts_confirm_action",
                cancelTag = "settings_clear_alerts_cancel_action",
                operation = "clear alert history"
            )
            composeTestRule.onNodeWithText(stringsAr.cancel).performClick()
            waitForSystemConfirmationDismissed()
            println("TRIP_ALERT_STAGE=confirmation_paths_complete")
        } finally {
            try {
                // If an assertion fails during the initial route change, do not leave the
                // continuous Dashboard animation running into Compose rule teardown.
                if (vm.currentRoute.value == CockpitRoute.DASHBOARD) {
                    pauseClockForDashboardAnimation()
                    composeTestRule.onNodeWithTag("nav_settings").performClick()
                    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                        advanceComposeFrameAndDrainMainLooper()
                        vm.currentRoute.value == CockpitRoute.SETTINGS
                    }
                }
                if (
                    vm.currentRoute.value == CockpitRoute.SETTINGS &&
                    !composeTestRule.mainClock.autoAdvance
                ) {
                    finishDashboardExitTransitionWhileClockPaused()
                    resumeClockAfterDashboardIsDisposed()
                }
            } finally {
                vm.dismissScreensaver()
            }
        }
    }

    /**
     * Isolates the ViewModel/DataStore persistence path from Compose pointer/semantics dispatch.
     * Kept as a regression guard so a tile-click failure cannot be misdiagnosed as a storage timeout.
     */
    @Test
    fun remoteKeySensitivityAppearsOnlyWhenTheExperimentalAlertIsEnabled() {
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        try {
            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                vm.currentRoute.value == CockpitRoute.SETTINGS
            }
            composeTestRule.onNodeWithTag("settings_cat_2").performClick()
            composeTestRule.onNodeWithTag("settings_section_alert-remote-key").performScrollTo().performClick()

            assertTrue(
                composeTestRule.onAllNodesWithTag("settings_remote_key_sensitivity_slider")
                    .fetchSemanticsNodes().isEmpty()
            )
            composeTestRule.onNodeWithTag("settings_remote_key_alert_switch").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                vm.settings.value.experimentalRemoteKeyAlertEnabled &&
                    composeTestRule.onAllNodesWithTag("settings_remote_key_sensitivity_slider").fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("settings_remote_key_sensitivity_slider")
                .performScrollTo()
                .assertIsDisplayed()
        } finally {
            resetSettingsAndAwait(vm)
        }
    }

    @Test
    fun fixedWeatherCityPersistsCoordinatesAndDisablesVehicleGpsMode() {
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        try {
            // Do not rely on DataStore state left by another Robolectric test method.
            // The test below specifically verifies the ON -> OFF transition.
            println("FIXED_WEATHER_STAGE=setup_update_begin")
            val setupJob = vm.updateSettings { it.copy(weatherUseVehicleLocation = true) }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                setupJob.isCompleted && vm.settings.value.weatherUseVehicleLocation
            }
            println("FIXED_WEATHER_STAGE=setup_update_complete")
            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                vm.currentRoute.value == CockpitRoute.SETTINGS
            }
            println("FIXED_WEATHER_STAGE=settings_route_ready")
            composeTestRule.onNodeWithTag("settings_cat_0").performClick()
            composeTestRule.onNodeWithTag("settings_section_display-weather").performScrollTo().performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                composeTestRule.onAllNodesWithTag("settings_section_state_display-weather_expanded_managed")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            println("FIXED_WEATHER_STAGE=weather_section_expanded")

            val vehicleGpsSwitchTag = "settings_weather_vehicle_location_switch"
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                vm.settings.value.weatherUseVehicleLocation &&
                    composeTestRule.onAllNodesWithTag(vehicleGpsSwitchTag).fetchSemanticsNodes().isNotEmpty()
            }
            val vehicleGpsSwitch = composeTestRule.onNodeWithTag(
                vehicleGpsSwitchTag,
                useUnmergedTree = true
            )
            vehicleGpsSwitch.performScrollTo().assertIsDisplayed()
            vehicleGpsSwitch.assertIsOn().performTouchInput { click() }

            // Separate the persisted state transition from Compose's rendered semantics. A single
            // combined predicate hid which side of the switch contract was failing.
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                !vm.settings.value.weatherUseVehicleLocation
            }
            vehicleGpsSwitch.assertIsOff()
            println("FIXED_WEATHER_STAGE=vehicle_location_disabled")
            val baghdadCityTag = "settings_weather_city_Baghdad"
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                composeTestRule.onAllNodesWithTag(baghdadCityTag).fetchSemanticsNodes().isNotEmpty()
            }

            // The city choices live in a horizontal scroller inside the vertically
            // scrollable settings page. Bring that row into the viewport first, then scroll
            // its own horizontal content to the selected city.
            composeTestRule.onNodeWithTag("settings_weather_city_row").performScrollTo()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag(baghdadCityTag).performScrollTo()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag(baghdadCityTag).assertIsDisplayed().performClick()
            println("FIXED_WEATHER_STAGE=baghdad_city_clicked")
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                !vm.settings.value.weatherUseVehicleLocation &&
                    vm.settings.value.weatherCityLabel == "Baghdad" &&
                    kotlin.math.abs(vm.settings.value.weatherLat - 33.3152) < 0.0001 &&
                    kotlin.math.abs(vm.settings.value.weatherLon - 44.3661) < 0.0001
            }
            assertEquals("Baghdad", vm.settings.value.weatherCityLabel)
            println("FIXED_WEATHER_STAGE=complete")
        } finally {
            resetSettingsAndAwait(vm)
        }
    }

    @Test
    fun viewModelSettingsUpdatePublishesDayNightChange() {
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val originalMode = vm.settings.value.dayNightMode
        val requestedMode = if (originalMode == DayNightMode.DAY) DayNightMode.NIGHT else DayNightMode.DAY
        try {
            val completionFailure = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
            val updateJob = vm.updateSettings { it.copy(dayNightMode = requestedMode) }
            updateJob.invokeOnCompletion { cause -> completionFailure.set(cause) }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                updateJob.isCompleted && vm.settings.value.dayNightMode == requestedMode
            }
            assertFalse(
                "Settings update coroutine was cancelled or failed: ${completionFailure.get()}",
                updateJob.isCancelled
            )
            assertEquals(requestedMode, vm.settings.value.dayNightMode)
        } finally {
            // This test owns only Day/Night. Restore the original field rather than writing a
            // full LauncherSettings() snapshot that can overwrite unrelated persisted settings.
            val restoreJob = vm.updateSettings { it.copy(dayNightMode = originalMode) }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                restoreJob.isCompleted && vm.settings.value.dayNightMode == originalMode
            }
            assertEquals(originalMode, vm.settings.value.dayNightMode)
        }
    }



    


    private fun assertOnlySystemConfirmationDialog(
        expectedTitle: String,
        otherTitles: List<String>,
        operation: String
    ) {
        val dialogCount = composeTestRule.onAllNodesWithTag(
            "settings_system_confirmation_dialog",
            useUnmergedTree = true
        ).fetchSemanticsNodes().size
        assertEquals("$operation must have exactly one active confirmation dialog", 1, dialogCount)
        composeTestRule.onNodeWithText(expectedTitle).assertIsDisplayed()
        otherTitles.forEach { title ->
            assertTrue(
                "$operation must not compose another confirmation title: $title",
                composeTestRule.onAllNodesWithText(title).fetchSemanticsNodes().isEmpty()
            )
        }
    }

    private fun waitForSystemConfirmationDismissed() {
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            composeTestRule.onAllNodesWithTag(
                "settings_system_confirmation_dialog",
                useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun assertConfirmationKeepsRtlOrderForFirstHalfSecond(
        confirmTag: String,
        cancelTag: String,
        operation: String
    ) {
        // Sample every rendered frame for 500ms. This catches a transient platform-LTR
        // first frame followed by a later RTL correction, not just the settled final state.
        repeat(32) { frame ->
            val dialogCount = composeTestRule.onAllNodesWithTag(
                "settings_system_confirmation_dialog",
                useUnmergedTree = true
            ).fetchSemanticsNodes().size
            assertEquals("$operation must keep one in-window confirmation surface at frame $frame", 1, dialogCount)

            val confirmBounds = composeTestRule.onNodeWithTag(confirmTag)
                .fetchSemanticsNode().boundsInRoot
            val cancelBounds = composeTestRule.onNodeWithTag(cancelTag)
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "$operation Confirm must stay on the physical right from its first rendered frame; frame=$frame confirm=$confirmBounds cancel=$cancelBounds",
                confirmBounds.center.x > cancelBounds.center.x
            )
            advanceComposeFrameAndDrainMainLooper()
        }
    }

    private fun assertSettingsConfirmationButtonsSeparated(
        confirmTag: String,
        cancelTag: String,
        operation: String
    ) {
        val confirmBounds = composeTestRule.onNodeWithTag(confirmTag)
            .fetchSemanticsNode().boundsInRoot
        val cancelBounds = composeTestRule.onNodeWithTag(cancelTag)
            .fetchSemanticsNode().boundsInRoot
        val leftButton = if (confirmBounds.center.x < cancelBounds.center.x) confirmBounds else cancelBounds
        val rightButton = if (confirmBounds.center.x < cancelBounds.center.x) cancelBounds else confirmBounds
        val visibleGapPx = rightButton.left - leftButton.right
        val requiredGapPx = with(composeTestRule.density) { 10.dp.toPx() }
        assertTrue(
            "$operation confirmation buttons must have a visible 10dp minimum gap; confirm=$confirmBounds cancel=$cancelBounds",
            visibleGapPx >= requiredGapPx
        )
    }

    private fun pauseClockForDashboardAnimation() {
        // The Dashboard may contain an infinite MediaCard rotation. A global idle wait here
        // can never complete, so pause/advance Compose and drain only a bounded looper slice.
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.mainClock.advanceTimeBy(500L)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
    }

    private fun advanceComposeFrameAndDrainMainLooper() {
        composeTestRule.mainClock.advanceTimeBy(16L)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
    }

    private fun finishDashboardExitTransitionWhileClockPaused() {
        // The route-state/tag predicate can become true before AnimatedContent has finished
        // disposing the outgoing Dashboard. Advance beyond its finite exit transition while
        // the infinite MediaCard animation is still paused.
        composeTestRule.mainClock.advanceTimeBy(600L)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
    }

    private fun resumeClockAfterDashboardIsDisposed() {
        // This is safe only after finishDashboardExitTransitionWhileClockPaused() and the
        // Dashboard's outgoing content has been removed.
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
    }

}
