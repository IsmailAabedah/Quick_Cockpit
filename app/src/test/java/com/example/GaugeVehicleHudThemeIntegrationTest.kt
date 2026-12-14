package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.DayNightMode
import com.example.model.GaugeStyle
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.NumeralStyle
import com.example.model.SpeedSource
import com.example.model.SpeedUnit
import com.example.model.ThemePalette
import com.example.ui.components.AdaptiveSpeedometer
import com.example.ui.components.circularSpeedometerReadoutBackground
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.GearSelectorStrip
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.theme.CockpitDesignProfile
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
class GaugeVehicleHudThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    @Test
    fun circularReadoutBackgroundIsTransparentAcrossAllFourThemes() {
        listOf(
            CockpitDesignProfile.MIDNIGHT_LUXURY,
            CockpitDesignProfile.OBSIDIAN_SPORT,
            CockpitDesignProfile.CHAMPAGNE_TITANIUM,
            CockpitDesignProfile.DAYLIGHT_SILVER
        ).forEach { profile ->
            assertEquals(
                "$profile must not render a square speed readout panel",
                Color.Transparent,
                circularSpeedometerReadoutBackground(profile)
            )
        }
    }

    @Test
    fun allGaugeStylesAndGearSelectorRenderAcrossFourThemesInDayAndNight() {
        val settingsState = mutableStateOf(
            LauncherSettings(
                language = AppLanguage.AR,
                palette = palettes.first(),
                dayNightMode = DayNightMode.DAY
            )
        )
        val gaugeStyleState = mutableStateOf(GaugeStyle.CIRCULAR)

        composeTestRule.setContent {
            val settings = settingsState.value
            val gaugeStyle = gaugeStyleState.value
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 634f,
                        heightDp = 400f
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        AdaptiveSpeedometer(
                            gaugeStyle = gaugeStyle,
                            speedKmh = 42,
                            speedUnit = SpeedUnit.KMH,
                            speedSource = SpeedSource.CAN,
                            numeralStyle = NumeralStyle.WESTERN,
                            unitLabel = "كم/س",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .testTag("gauge_speedometer")
                        )

                        GearSelectorStrip(
                            gear = GearPosition.D,
                            sportStep = null,
                            numeralStyle = NumeralStyle.WESTERN,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp)
                        )
                    }
                }
            }
        }

        val dayNightModes = listOf(DayNightMode.DAY, DayNightMode.NIGHT)
        val gaugeStyles = listOf(
            GaugeStyle.CIRCULAR,
            GaugeStyle.SEGMENTED,
            GaugeStyle.DIGITAL,
            GaugeStyle.MINIMALIST
        )

        for (mode in dayNightModes) {
            for (palette in palettes) {
                for (style in gaugeStyles) {
                    composeTestRule.runOnUiThread {
                        settingsState.value = settingsState.value.copy(
                            palette = palette,
                            dayNightMode = mode
                        )
                        gaugeStyleState.value = style
                    }
                    composeTestRule.waitForIdle()

                    composeTestRule.onNodeWithTag("gauge_speedometer").assertIsDisplayed()
                    composeTestRule.onNodeWithTag("speedometer_unit_label").assertIsDisplayed()
                    composeTestRule.onNodeWithTag("gear_selector_strip").assertIsDisplayed()
                }
            }
        }
    }

    @Test
    fun circularSpeedReadoutSitsSlightlyBelowDialCenterAcrossThemesAndLighting() {
        val settingsState = mutableStateOf(
            LauncherSettings(
                language = AppLanguage.AR,
                palette = palettes.first(),
                dayNightMode = DayNightMode.DAY
            )
        )

        composeTestRule.setContent {
            QuickCockpitTheme(settings = settingsState.value) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                ) {
                    AdaptiveSpeedometer(
                        gaugeStyle = GaugeStyle.CIRCULAR,
                        speedKmh = 86,
                        speedUnit = SpeedUnit.KMH,
                        speedSource = SpeedSource.CAN,
                        numeralStyle = NumeralStyle.WESTERN,
                        unitLabel = "كم/س",
                        dashboardEmphasis = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .testTag("gauge_speedometer")
                    )
                    GearSelectorStrip(
                        gear = GearPosition.D,
                        sportStep = null,
                        numeralStyle = NumeralStyle.WESTERN,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        compact = true
                    )
                }
            }
        }

        // The Robolectric qualifier is land-hdpi, which fixes the test density at 1.5x.
        val density = 1.5f
        for (mode in listOf(DayNightMode.DAY, DayNightMode.NIGHT)) {
            for (palette in palettes) {
                composeTestRule.runOnUiThread {
                    settingsState.value = settingsState.value.copy(
                        palette = palette,
                        dayNightMode = mode
                    )
                }
                composeTestRule.waitForIdle()

                composeTestRule.onNodeWithTag("gauge_speedometer").assertIsDisplayed()
                composeTestRule.onNodeWithTag("circular_speedometer_readout").assertIsDisplayed()
                composeTestRule.onNodeWithTag("speedometer_value").assertIsDisplayed()
                composeTestRule.onNodeWithTag("speedometer_unit_label").assertIsDisplayed()
                composeTestRule.onNodeWithTag("circular_speedometer_dial_canvas").assertIsDisplayed()
                composeTestRule.onNodeWithTag("gear_selector_strip").assertIsDisplayed()

                val dialCanvasBounds = composeTestRule.onNodeWithTag("circular_speedometer_dial_canvas")
                    .fetchSemanticsNode().boundsInRoot
                val speedValueBounds = composeTestRule.onNodeWithTag("speedometer_value")
                    .fetchSemanticsNode().boundsInRoot
                val gearBounds = composeTestRule.onNodeWithTag("gear_selector_strip")
                    .fetchSemanticsNode().boundsInRoot
                val dialBounds = composeTestRule.onNodeWithTag("gauge_speedometer")
                    .fetchSemanticsNode().boundsInRoot
                val readoutBounds = composeTestRule.onNodeWithTag("circular_speedometer_readout")
                    .fetchSemanticsNode().boundsInRoot
                val downwardOffsetDp =
                    (readoutBounds.center.y - dialBounds.center.y) / density
                val dialTopInsetDp = (dialCanvasBounds.top - dialBounds.top) / density
                val dialBottomInsetDp = (dialBounds.bottom - dialCanvasBounds.bottom) / density
                val speedValueHeightDp = speedValueBounds.height / density

                assertTrue(
                    "Dashboard-emphasized dial must use the reduced safe inset for $palette / $mode; " +
                        "top=$dialTopInsetDp dp bottom=$dialBottomInsetDp dp",
                    dialTopInsetDp in 1f..3.5f && dialBottomInsetDp in 1f..3.5f
                )
                assertTrue(
                    "Dashboard speed digits must be visibly larger for $palette / $mode; " +
                        "measured text height=$speedValueHeightDp dp",
                    speedValueHeightDp >= 23f
                )
                assertTrue(
                    "Gear selector must remain below the speedometer without overlap for $palette / $mode",
                    gearBounds.top >= dialBounds.bottom - 1f
                )

                assertTrue(
                    "Circular readout must sit modestly below the dial center for $palette / $mode; " +
                        "actual offset=$downwardOffsetDp dp",
                    downwardOffsetDp in 8f..25f
                )
            }
        }
    }

}
