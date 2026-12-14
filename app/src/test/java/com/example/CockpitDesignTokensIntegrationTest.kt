package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.DayNightMode
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.ui.components.CockpitAmbientBackdrop
import com.example.ui.components.CockpitFilterChip
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitIconContainer
import com.example.ui.components.CockpitMetricSurface
import com.example.ui.components.CockpitPrimaryButton
import com.example.ui.components.CockpitSecondaryButton
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitSegmentedTab
import com.example.ui.components.CockpitSeparator
import com.example.ui.components.CockpitStatusPill
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class CockpitDesignTokensIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun sharedDesignPrimitivesRenderForEveryThemeOnTheHeadUnitViewport() {
        val palettes = listOf(
            ThemePalette.MIDNIGHT_LUXURY to CockpitDesignProfile.MIDNIGHT_LUXURY,
            ThemePalette.OBSIDIAN_SPORT to CockpitDesignProfile.OBSIDIAN_SPORT,
            ThemePalette.CHAMPAGNE_TITANIUM to CockpitDesignProfile.CHAMPAGNE_TITANIUM,
            ThemePalette.DAYLIGHT_SILVER to CockpitDesignProfile.DAYLIGHT_SILVER
        )
        val selectedPalette = mutableStateOf(palettes.first().first)
        val selectedDayNightMode = mutableStateOf(DayNightMode.NIGHT)
        var tabClicks = 0

        composeTestRule.activity.setContent {
            QuickCockpitTheme(
                settings = LauncherSettings(
                    language = AppLanguage.AR,
                    palette = selectedPalette.value,
                    dayNightMode = selectedDayNightMode.value
                ),
                hourOfDay = 23
            ) {
                CockpitAmbientBackdrop(
                    modifier = Modifier.fillMaxSize().testTag("design_tokens_backdrop")
                ) {
                    Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                    Text(
                        text = LocalCockpitThemeSpec.current.designProfile.name,
                        modifier = Modifier.testTag("design_tokens_profile")
                    )
                    CockpitSectionHeader(
                        title = "معلومات المركبة",
                        badge = "مباشر",
                        modifier = Modifier.testTag("design_tokens_header")
                    )
                    CockpitGlassCard(
                        modifier = Modifier.fillMaxWidth()
                            .height(104.dp)
                            .testTag("design_tokens_card")
                    ) {
                        Row {
                            CockpitIconContainer(modifier = Modifier.testTag("design_tokens_icon")) {
                                Text("I")
                            }
                            CockpitMetricSurface(
                                modifier = Modifier.width(132.dp).height(58.dp).testTag("design_tokens_metric")
                            ) {
                                Text("42")
                            }
                        }
                    }
                    Row {
                        CockpitSegmentedTab(
                            label = "عرض",
                            selected = true,
                            onClick = { tabClicks++ },
                            modifier = Modifier.testTag("design_tokens_tab")
                        )
                        CockpitPrimaryButton(
                            text = "تشغيل",
                            onClick = {},
                            modifier = Modifier.testTag("design_tokens_primary_btn")
                        )
                        CockpitSecondaryButton(
                            onClick = {},
                            modifier = Modifier.testTag("design_tokens_secondary_btn")
                        ) {
                            Text("خيار")
                        }
                        CockpitFilterChip(
                            label = "الكل",
                            selected = true,
                            onClick = {},
                            modifier = Modifier.testTag("design_tokens_filter_chip")
                        )
                    }
                    CockpitStatusPill(
                        label = "جاهز",
                        color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("design_tokens_status")
                    )
                    CockpitSeparator(modifier = Modifier.testTag("design_tokens_separator"))
                    }
                }
            }
        }

        var expectedClicks = 0
        listOf(DayNightMode.DAY, DayNightMode.NIGHT).forEach { mode ->
            palettes.forEach { (palette, profile) ->
                composeTestRule.runOnUiThread {
                    selectedPalette.value = palette
                    selectedDayNightMode.value = mode
                }
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("design_tokens_backdrop").assertIsDisplayed()
                composeTestRule.onNodeWithTag("design_tokens_profile").assertTextEquals(profile.name)
                listOf(
                    "design_tokens_header",
                    "design_tokens_card",
                    "design_tokens_icon",
                    "design_tokens_metric",
                    "design_tokens_tab",
                    "design_tokens_primary_btn",
                    "design_tokens_secondary_btn",
                    "design_tokens_filter_chip",
                    "design_tokens_status",
                    "design_tokens_separator"
                ).forEach { tag ->
                    composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
                }
                composeTestRule.onNodeWithTag("design_tokens_tab").performClick()
                expectedClicks++
                assertEquals(expectedClicks, tabClicks)
            }
        }
    }
}