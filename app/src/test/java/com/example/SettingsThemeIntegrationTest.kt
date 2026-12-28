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
import com.example.CockpitRoute
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Locale
import java.util.concurrent.TimeUnit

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

    private fun openSettingsRouteWithoutDashboardIdleWait(viewModel: CockpitViewModel) {
        val previousAutoAdvance = composeTestRule.mainClock.autoAdvance
        composeTestRule.mainClock.autoAdvance = false
        try {
            composeTestRule.runOnUiThread {
                viewModel.dismissScreensaver()
                viewModel.navigateTo(CockpitRoute.SETTINGS)
            }
            composeTestRule.mainClock.advanceTimeByFrame()
            assertFalse(
                "Screensaver state must be cleared before entering Settings",
                viewModel.screensaverVisible.value
            )
            assertEquals(CockpitRoute.SETTINGS, viewModel.currentRoute.value)

            // Finish AnimatedContent's finite Dashboard exit while its continuous MediaCard
            // animation stays paused. Only then is a global Compose idle wait safe.
            composeTestRule.mainClock.advanceTimeBy(700L)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
        } finally {
            if (viewModel.currentRoute.value == CockpitRoute.SETTINGS) {
                composeTestRule.mainClock.advanceTimeBy(700L)
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            }
            composeTestRule.mainClock.autoAdvance = previousAutoAdvance
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_search_input").assertIsDisplayed()
    }

    @Test
    fun themePickerExposesExactlyFourSelectableThemesWithoutCustomOrRetiredChoices() {
        val viewModel = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        assertSame(composeTestRule.activity.application, viewModel.getApplication())
        val defaultSettings = LauncherSettings()

        try {
            val languageUpdate = viewModel.updateSettings { it.copy(language = AppLanguage.AR) }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                languageUpdate.isCompleted && viewModel.settings.value.language == AppLanguage.AR
            }
            openSettingsRouteWithoutDashboardIdleWait(viewModel)

            composeTestRule.onNodeWithTag("settings_cat_0").performScrollTo().performClick()
            // Display sections are collapsed by default; expand the palette section before
            // asserting its selectable theme controls.
            composeTestRule.onNodeWithTag("settings_section_display-palette")
                .performScrollTo()
                .performClick()
            val selectableTags = palettes.map { "theme_palette_${it.name.lowercase(Locale.ROOT)}" }
            // The click action synchronizes the accordion update. Query semantics directly;
            // do not call fetchSemanticsNodes() inside waitUntil, where synchronization can block
            // beyond the wall-clock timeout if Compose never reaches global idleness.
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
        assertSame(composeTestRule.activity.application, viewModel.getApplication())
        val defaultSettings = LauncherSettings()

        try {
            openSettingsRouteWithoutDashboardIdleWait(viewModel)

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
                    // performClick synchronizes the category change. Read the resulting semantics
                    // tree directly instead of polling it from a waitUntil predicate.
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
