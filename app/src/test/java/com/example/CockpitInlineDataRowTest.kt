package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.ui.components.CockpitInlineDataRow
import com.example.ui.theme.QuickCockpitTheme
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
                    assertTrue("Separator $index must have visible width", bounds.width > 0f)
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
