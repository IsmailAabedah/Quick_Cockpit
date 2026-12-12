package com.example

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class TripMaintenanceThemeIntegrationTest {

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
                    composeTestRule.onNodeWithTag(tabTag).performScrollTo().performClick()
                    val contentTag = tabContentTags[index]
                    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                        Shadows.shadowOf(Looper.getMainLooper()).idle()
                        composeTestRule.onAllNodesWithTag(contentTag).fetchSemanticsNodes().isNotEmpty()
                    }
                    composeTestRule.onNodeWithTag(contentTag).performScrollTo().assertIsDisplayed()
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
