package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import com.example.model.AppLanguage
import com.example.model.DayNightMode
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.ui.components.CockpitInlineDataRow
import com.example.ui.theme.LocalCockpitDesignTokens
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.theme.QuickCockpitTheme
import com.example.ui.theme.cockpitInlineSeparatorColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class CockpitInlineDataRowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    @Test
    fun metadataDividersStayVerticalAndMirrorAcrossThemesAndLanguages() {
        val settingsState = mutableStateOf(
            LauncherSettings(language = AppLanguage.AR, palette = palettes.first())
        )

        composeTestRule.setContent {
            QuickCockpitTheme(settings = settingsState.value) {
                Box(modifier = Modifier.size(width = 320.dp, height = 48.dp)) {
                    CockpitInlineDataRow(
                        items = listOf("FIRST", "SECOND", "THIRD"),
                        modifier = Modifier.fillMaxWidth(),
                        semanticsTag = "inline_metadata_row",
                        style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                        separatorHeight = 12.dp,
                        itemGap = 7.dp,
                        separatorTestTag = "cockpit_inline_separator"
                    )
                }
            }
        }

        val languages = listOf(AppLanguage.AR, AppLanguage.FA, AppLanguage.EN)
        for (palette in palettes) {
            for (language in languages) {
                composeTestRule.runOnUiThread {
                    settingsState.value = settingsState.value.copy(
                        palette = palette,
                        language = language
                    )
                }
                composeTestRule.waitForIdle()

                val row = composeTestRule.onNodeWithTag("inline_metadata_row")
                    .assertIsDisplayed()
                    .fetchSemanticsNode()
                    .boundsInRoot
                val separators = composeTestRule.onAllNodesWithTag(
                    "cockpit_inline_separator",
                    useUnmergedTree = true
                ).fetchSemanticsNodes()

                assertEquals("$palette / $language must have exactly two separators", 2, separators.size)
                separators.forEachIndexed { index, node ->
                    val bounds = node.boundsInRoot
                    assertTrue("Separator $index must have a crisp head-unit width", bounds.width >= 1.2f)
                    assertTrue("Separator $index must be vertically oriented", bounds.height > bounds.width * 2f)
                    assertTrue("Separator $index must stay inside its metadata row", bounds.left >= row.left && bounds.right <= row.right)
                    assertTrue("Separator $index must stay inside the row height", bounds.top >= row.top && bounds.bottom <= row.bottom)
                }

                val first = composeTestRule.onNodeWithText("FIRST", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                val last = composeTestRule.onNodeWithText("THIRD", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                if (language == AppLanguage.EN) {
                    assertTrue("$palette English must lay out values left-to-right", first.center.x < last.center.x)
                } else {
                    assertTrue("$palette RTL languages must lay out values right-to-left", first.center.x > last.center.x)
                }
            }
        }
    }

    @Test
    fun inlineDividerMaintainsAtLeastThreeToOneContrastAcrossDayNightThemes() {
        val settingsState = mutableStateOf(
            LauncherSettings(
                language = AppLanguage.AR,
                palette = palettes.first(),
                dayNightMode = DayNightMode.DAY
            )
        )
        val dividerColor = mutableStateOf(Color.Unspecified)
        val surfaceColor = mutableStateOf(Color.Unspecified)

        composeTestRule.setContent {
            QuickCockpitTheme(settings = settingsState.value, hourOfDay = 12) {
                val colorScheme = MaterialTheme.colorScheme
                val isDaylight = LocalCockpitThemeSpec.current.isDaylight
                val tokens = LocalCockpitDesignTokens.current
                SideEffect {
                    dividerColor.value = cockpitInlineSeparatorColor(
                        colorScheme = colorScheme,
                        isDaylight = isDaylight,
                        tokens = tokens
                    )
                    surfaceColor.value = colorScheme.surface
                }
            }
        }

        for (mode in listOf(DayNightMode.DAY, DayNightMode.NIGHT)) {
            for (palette in palettes) {
                composeTestRule.runOnUiThread {
                    settingsState.value = settingsState.value.copy(
                        palette = palette,
                        dayNightMode = mode
                    )
                }
                composeTestRule.waitForIdle()

                val background = surfaceColor.value
                val foreground = dividerColor.value.compositeOver(background)
                val foregroundLuminance = foreground.luminance()
                val backgroundLuminance = background.luminance()
                val lighter = maxOf(foregroundLuminance, backgroundLuminance)
                val darker = minOf(foregroundLuminance, backgroundLuminance)
                val contrastRatio = (lighter + 0.05f) / (darker + 0.05f)

                assertTrue(
                    "$palette / $mode inline divider contrast was $contrastRatio, expected at least 3:1",
                    contrastRatio >= 3f
                )
            }
        }
    }

    @Test
    fun blankMetadataDoesNotRenderDecorativeSeparators() {
        composeTestRule.setContent {
            QuickCockpitTheme(settings = LauncherSettings()) {
                Box(modifier = Modifier.size(width = 320.dp, height = 48.dp)) {
                    CockpitInlineDataRow(
                        items = listOf("", "  "),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        assertTrue(
            "Blank metadata must not create visible divider nodes",
            composeTestRule.onAllNodesWithTag(
                "cockpit_inline_separator",
                useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty()
        )
    }
}
