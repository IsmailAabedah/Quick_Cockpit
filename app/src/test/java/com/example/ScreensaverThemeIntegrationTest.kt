package com.example

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.model.AppLanguage
import com.example.model.DayNightMode
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.MediaState
import com.example.model.ScreensaverStyle
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.model.WeatherState
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.screens.ScreensaverOverlay
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class ScreensaverThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    private val styles = listOf(
        ScreensaverStyle.MINIMAL,
        ScreensaverStyle.DIGITAL,
        ScreensaverStyle.LUXURY
    )

    @Test
    fun allScreensaverStylesRenderAcrossAllFourThemesAndRemainDismissible() {
        val initial = LauncherSettings(
            language = AppLanguage.AR,
            dayNightMode = DayNightMode.DAY,
            screensaverStyle = ScreensaverStyle.DIGITAL
        )
        val settingsState = mutableStateOf(initial)
        val dismissCount = mutableStateOf(0)

        composeTestRule.activity.setContent {
            val settings = settingsState.value
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 634f,
                        heightDp = 400f
                    )
                ) {
                    ScreensaverOverlay(
                        vehicleState = VehicleState(),
                        mediaState = MediaState(),
                        liveTrip = LiveTripMetrics(),
                        weather = WeatherState(),
                        settings = settings,
                        strings = LocalizedStrings.get(AppLanguage.AR),
                        onDismiss = { dismissCount.value++ }
                    )
                }
            }
        }

        palettes.forEach { palette ->
            styles.forEach { style ->
                composeTestRule.runOnUiThread {
                    settingsState.value = initial.copy(palette = palette, screensaverStyle = style)
                }
                composeTestRule.waitForIdle()
                composeTestRule.onNodeWithTag("screensaver_overlay").assertIsDisplayed()
                assertEquals(palette, settingsState.value.palette)
                assertEquals(style, settingsState.value.screensaverStyle)
            }
        }

        composeTestRule.onNodeWithTag("screensaver_overlay").performClick()
        composeTestRule.runOnIdle {
            assertEquals(1, dismissCount.value)
        }
    }
}
