package com.example

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class SettingsThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    private val categorySectionTags = listOf(
        "settings_section_display-home-editor",
        "settings_section_media-source",
        "settings_section_alert-voice-engine",
        "settings_section_language-interface",
        "settings_section_navigation-app",
        "settings_section_vehicle-odometer"
    )

    @Test
    fun themePickerExposesExactlyFourSelectableThemesWithoutCustomOrRetiredChoices() {
        val viewModel = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val defaultSettings = LauncherSettings()

        try {
            composeTestRule.runOnUiThread {
                viewModel.dismissScreensaver()
                viewModel.updateSettings { it.copy(language = AppLanguage.AR) }
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                viewModel.currentRoute.value == CockpitRoute.SETTINGS &&
                    composeTestRule.onAllNodesWithTag("settings_search_input").fetchSemanticsNodes().isNotEmpty()
            }

            composeTestRule.onNodeWithTag("settings_cat_0").performScrollTo().performClick()
            // Display sections are collapsed by default; expand the palette section before
            // asserting its selectable theme controls.
            composeTestRule.onNodeWithTag("settings_section_display-palette")
                .performScrollTo()
                .performClick()
            val selectableTags = palettes.map { "theme_palette_${it.name.lowercase(Locale.ROOT)}" }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                selectableTags.all { tag ->
                    composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
                }
            }

            selectableTags.forEach { tag ->
                assertEquals(1, composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().size)
            }
            listOf(
                "لون مخصص ضمن هوية Midnight",
                "ياقوت ملكي",
                "كربون كهرماني",
                "زمردي"
            ).forEach { retiredLabel ->
                assertTrue(
                    "Retired theme must not be selectable: $retiredLabel",
                    composeTestRule.onAllNodesWithText(retiredLabel).fetchSemanticsNodes().isEmpty()
                )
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

    @Test
    fun settingsShellAndAllCategoriesRenderAcrossFourThemes() {
        val viewModel = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val defaultSettings = LauncherSettings()

        try {
            composeTestRule.runOnUiThread { viewModel.dismissScreensaver() }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                viewModel.currentRoute.value == CockpitRoute.SETTINGS &&
                    composeTestRule.onAllNodesWithTag("settings_search_input").fetchSemanticsNodes().isNotEmpty()
            }

            palettes.forEach { palette ->
                composeTestRule.runOnUiThread {
                    viewModel.updateSettings { it.copy(language = AppLanguage.AR, palette = palette) }
                }
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                    viewModel.settings.value.palette == palette
                }

                composeTestRule.onNodeWithTag("settings_search_input").assertIsDisplayed()

                categorySectionTags.forEachIndexed { index, sectionTag ->
                    // The compact category strip is horizontally scrollable. Compose's
                    // bring-into-view animation is flaky under Robolectric when repeated
                    // across six tabs and four theme recompositions, so invoke the semantic
                    // click action directly and wait for the selected category's section.
                    composeTestRule.onNodeWithTag("settings_cat_$index").performClick()
                    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                        Shadows.shadowOf(Looper.getMainLooper()).idle()
                        composeTestRule.onAllNodesWithTag(sectionTag).fetchSemanticsNodes().isNotEmpty()
                    }
                    // A count assertion confirms the selected category is composed exactly once;
                    // visibility scrolling is covered by the dedicated Settings UI tests.
                    assertEquals(
                        "Selected category content must be composed exactly once: $sectionTag",
                        1,
                        composeTestRule.onAllNodesWithTag(sectionTag).fetchSemanticsNodes().size
                    )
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
