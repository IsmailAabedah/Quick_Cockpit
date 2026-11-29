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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class SettingsRedesignTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun resolveDaylightStateWorksForAutoWithHeadlightsAndClockFallback() {
        // Explicit Day/Night override illumination & clock
        assertTrue(resolveDaylightState(DayNightMode.DAY, illuminationOn = true, hasLiveIlluminationSignal = true, hourOfDay = 23))
        assertFalse(resolveDaylightState(DayNightMode.NIGHT, illuminationOn = false, hasLiveIlluminationSignal = true, hourOfDay = 12))

        // AUTO with live vehicle illumination signal
        assertTrue(resolveDaylightState(DayNightMode.AUTO, illuminationOn = false, hasLiveIlluminationSignal = true, hourOfDay = 22))
        assertFalse(resolveDaylightState(DayNightMode.AUTO, illuminationOn = true, hasLiveIlluminationSignal = true, hourOfDay = 12))

        // AUTO without live signal falls back to daytime/nighttime clock hours
        assertTrue(resolveDaylightState(DayNightMode.AUTO, illuminationOn = false, hasLiveIlluminationSignal = false, hourOfDay = 11))
        assertFalse(resolveDaylightState(DayNightMode.AUTO, illuminationOn = false, hasLiveIlluminationSignal = false, hourOfDay = 21))
    }

    @Test
    fun separatedDayNightAndGaugeStyleUpdateDashboardAndResetRequiresConfirmation() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val sStringsAr = LocalizedStrings.settings(AppLanguage.AR)
        val stringsAr = LocalizedStrings.get(AppLanguage.AR)

        try {
            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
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
}
