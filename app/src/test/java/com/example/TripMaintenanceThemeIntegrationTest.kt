package com.example

import android.os.Looper
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import org.junit.Assert.assertEquals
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
class TripMaintenanceThemeIntegrationTest {

    private fun fuelStatusLabel(language: AppLanguage, fullTank: Boolean): String =
        when (language) {
            AppLanguage.AR -> if (fullTank) "تعبئة كاملة" else "تعبئة جزئية"
            AppLanguage.EN -> if (fullTank) "Full tank" else "Partial refill"
            AppLanguage.FA -> if (fullTank) "باک کامل" else "سوخت‌گیری جزئی"
        }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    private val tabContentTags = listOf(
        "tab_trips",
        "fuel_history_tab",
        "maintenance_schedule_header",
        "trip_tpms_history_card"
    )

    @Test
    @Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
    fun fuelEntryNormalizesArabicAndPersianDigitsBeforeValidationAndSave() {
        composeTestRule.onNodeWithTag("nav_trip").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("tab_fuel").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("tab_fuel").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("open_fuel_entry_form").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("open_fuel_entry_form").performClick()

        val litersField = composeTestRule.onNodeWithTag("fuel_entry_liters")
        litersField.performTextInput("۱۲٫۵")
        litersField.assertIsDisplayed()
        litersField.assertTextContains("12.5")

        val odometerField = composeTestRule.onNodeWithTag("fuel_entry_odometer")
        odometerField.performTextClearance()
        odometerField.performTextInput("٤٥٠٠٠")
        odometerField.assertTextContains("45000")

        val costField = composeTestRule.onNodeWithTag("fuel_entry_cost")
        costField.performTextInput("۱٬۲۵۰")
        costField.assertTextContains("1250")

        composeTestRule.onNodeWithTag("fuel_entry_full_tank").assertIsDisplayed()
        val viewModel = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val previousMaxId = viewModel.fuelLogs.value.maxOfOrNull { it.id } ?: 0L
        composeTestRule.onNodeWithTag("save_fuel_log_btn").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            viewModel.fuelLogs.value.maxOfOrNull { it.id }?.let { it > previousMaxId } == true
        }
        composeTestRule.onNodeWithTag("fuel_history_list").assertIsDisplayed()

        val savedLog = viewModel.fuelLogs.value.maxByOrNull { it.id }!!
        assertTrue(savedLog.fullTank.not())
        val iconTag = "fuel_log_type_icon_${savedLog.id}"
        val icon = composeTestRule.onNodeWithTag(iconTag)
        val partialLabel = fuelStatusLabel(viewModel.settings.value.language, fullTank = false)
        icon.assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodes(hasTestTag(iconTag) and hasClickAction()).fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithContentDescription(partialLabel).assertIsDisplayed()
        composeTestRule.onNodeWithText(partialLabel).assertIsDisplayed()

        // Clear the save confirmation so the next assertion isolates feedback from touching the icon.
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            viewModel.feedbackEvent.value != null
        }
        composeTestRule.runOnUiThread {
            viewModel.feedbackEvent.value?.let { viewModel.dismissFeedback(it.id) }
        }
        assertNull(viewModel.feedbackEvent.value)
        icon.performTouchInput { click() }
        composeTestRule.waitForIdle()
        assertNull("A read-only status icon must not emit a confirmation", viewModel.feedbackEvent.value)
        assertTrue(viewModel.fuelLogs.value.first { it.id == savedLog.id }.fullTank.not())
    }

    @Test
    @Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
    fun entryFormCheckboxCanSaveFullTankAndHistoryIconRemainsReadOnly() {
        composeTestRule.onNodeWithTag("nav_trip").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("tab_fuel").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("tab_fuel").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("open_fuel_entry_form").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("open_fuel_entry_form").performClick()

        composeTestRule.onNodeWithTag("fuel_entry_full_tank").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("fuel_entry_liters").performTextInput("35")
        composeTestRule.onNodeWithTag("fuel_entry_odometer").performTextClearance()
        composeTestRule.onNodeWithTag("fuel_entry_odometer").performTextInput("45000")

        val viewModel = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val previousMaxId = viewModel.fuelLogs.value.maxOfOrNull { it.id } ?: 0L
        composeTestRule.onNodeWithTag("save_fuel_log_btn").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            viewModel.fuelLogs.value.maxOfOrNull { it.id }?.let { it > previousMaxId } == true
        }
        val savedLog = viewModel.fuelLogs.value.maxByOrNull { it.id }!!
        assertTrue(savedLog.fullTank)
        val iconTag = "fuel_log_type_icon_${savedLog.id}"
        val icon = composeTestRule.onNodeWithTag(iconTag)
        val fullLabel = fuelStatusLabel(viewModel.settings.value.language, fullTank = true)
        icon.assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(fullLabel).assertIsDisplayed()
        composeTestRule.onNodeWithText(fullLabel).assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodes(hasTestTag(iconTag) and hasClickAction()).fetchSemanticsNodes().isEmpty())

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            viewModel.feedbackEvent.value != null
        }
        composeTestRule.runOnUiThread {
            viewModel.feedbackEvent.value?.let { viewModel.dismissFeedback(it.id) }
        }
        assertNull(viewModel.feedbackEvent.value)
        icon.performTouchInput { click() }
        composeTestRule.waitForIdle()
        assertNull("A read-only status icon must not emit a confirmation", viewModel.feedbackEvent.value)
        assertTrue(viewModel.fuelLogs.value.first { it.id == savedLog.id }.fullTank)
    }

    @Test
    fun tripFuelMaintenanceAndTpmsSurfacesRenderAcrossAllThemes() {
        val viewModel = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val defaultSettings = LauncherSettings()

        try {
            composeTestRule.runOnUiThread { viewModel.dismissScreensaver() }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("nav_trip").performClick()
            composeTestRule.waitUntil(timeoutMillis = 10_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("tab_trips").fetchSemanticsNodes().isNotEmpty()
            }

            palettes.forEach { palette ->
                composeTestRule.runOnUiThread {
                    viewModel.updateSettings { it.copy(language = AppLanguage.AR, palette = palette) }
                }
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                    viewModel.settings.value.palette == palette
                }

                val tabTags = listOf("tab_trips", "tab_fuel", "tab_maintenance", "tab_tpms")
                tabTags.forEachIndexed { index, tabTag ->
                    composeTestRule.onNodeWithTag(tabTag).performClick()
                    val contentTag = tabContentTags[index]
                    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                        Shadows.shadowOf(Looper.getMainLooper()).idle()
                        composeTestRule.onAllNodesWithTag(contentTag).fetchSemanticsNodes().isNotEmpty()
                    }
                    composeTestRule.onNodeWithTag(contentTag).assertIsDisplayed()
                    when (index) {
                        0 -> {
                            composeTestRule.onAllNodesWithTag("trip_metric_tile").assertCountEquals(5)
                        }
                        1 -> {
                            composeTestRule.onNodeWithTag("fuel_analytics_tab").performClick()
                            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                                Shadows.shadowOf(Looper.getMainLooper()).idle()
                                composeTestRule.onAllNodesWithTag("fuel_analytics_total_cost")
                                    .fetchSemanticsNodes().isNotEmpty()
                            }
                            listOf(
                                "fuel_analytics_total_cost",
                                "fuel_analytics_total_liters",
                                "fuel_analytics_avg_consumption",
                                "fuel_analytics_cost_per_km"
                            ).forEach { metricTag ->
                                composeTestRule.onNodeWithTag(metricTag)
                                    .performScrollTo()
                                    .assertIsDisplayed()
                            }
                        }
                    }
                }

                assertEquals(palette, viewModel.settings.value.palette)
            }
        } finally {
            composeTestRule.runOnUiThread { viewModel.updateSettings { defaultSettings } }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                viewModel.settings.value.palette == defaultSettings.palette &&
                    viewModel.settings.value.language == defaultSettings.language
            }
        }
    }
}
