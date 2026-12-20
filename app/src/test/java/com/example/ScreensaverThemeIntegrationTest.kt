package com.example

import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
import com.example.ui.screens.screensaverBackdropColors
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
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

    private fun waitForTagPresence(tag: String, expected: Boolean) {
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            // The test freezes auto-advance to keep the screensaver's infinite glow
            // animation from making the test idle check unstable. Explicitly advance
            // Compose frames here so state changes are recomposed while waiting.
            composeTestRule.mainClock.advanceTimeByFrame()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val isPresent = composeTestRule.onAllNodesWithTag(
                tag,
                useUnmergedTree = true
            ).fetchSemanticsNodes().isNotEmpty()
            isPresent == expected
        }
    }

    private fun assertTagAbsent(tag: String) {
        waitForTagPresence(tag, expected = false)
        assertTrue(
            "Expected screensaver surface '$tag' to be absent",
            composeTestRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        )
    }

    private fun assertTagDisplayed(tag: String) {
        waitForTagPresence(tag, expected = true)
        composeTestRule.onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun screensaverBackdropKeepsTheCenterTranslucentAcrossAllThemes() {
        val accent = Color.White
        val profiles = listOf(
            CockpitDesignProfile.MIDNIGHT_LUXURY,
            CockpitDesignProfile.OBSIDIAN_SPORT,
            CockpitDesignProfile.CHAMPAGNE_TITANIUM,
            CockpitDesignProfile.DAYLIGHT_SILVER
        )

        profiles.forEach { profile ->
            val colors = screensaverBackdropColors(
                profile = profile,
                accent = accent,
                glow = 0.16f
            )

            assertEquals("Expected three radial stops for $profile", 3, colors.size)
            assertEquals(
                "The center stop must remain translucent for $profile",
                0.16f,
                colors.first().alpha,
                1f / 255f
            )
            assertEquals("The middle vignette stop stays opaque for $profile", 1f, colors[1].alpha, 0.001f)
            assertEquals("The outer vignette stop stays opaque for $profile", 1f, colors[2].alpha, 0.001f)
        }

        assertEquals(
            "Glow clamping must not make the center fully opaque",
            0.28f,
            screensaverBackdropColors(
                CockpitDesignProfile.MIDNIGHT_LUXURY,
                accent,
                glow = 4f
            ).first().alpha,
            1f / 255f
        )
        assertEquals(
            "Glow clamping must preserve a non-zero but translucent center",
            0.08f,
            screensaverBackdropColors(
                CockpitDesignProfile.MIDNIGHT_LUXURY,
                accent,
                glow = -4f
            ).first().alpha,
            1f / 255f
        )
    }

    @Test
    fun allScreensaverStylesRenderAcrossAllFourThemesAndPreserveVisibleSections() {
        val initial = LauncherSettings(
            language = AppLanguage.AR,
            dayNightMode = DayNightMode.DAY,
            screensaverStyle = ScreensaverStyle.DIGITAL,
            screensaverShowVehicleInfo = true,
            screensaverShowMediaInfo = true,
            screensaverShowWeatherInfo = true,
            showWeatherCard = true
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
                    // Give the overlay the same deterministic head-unit viewport used by
                    // the other screen integration tests. LocalCockpitMetrics affects
                    // responsive decisions only; it does not size the Android window.
                    Box(
                        modifier = Modifier
                            .size(width = 634.dp, height = 400.dp)
                            .testTag("screensaver_theme_test_viewport")
                    ) {
                        ScreensaverOverlay(
                            vehicleState = VehicleState(),
                            mediaState = MediaState(
                                title = "Theme Test Track",
                                artist = "Quick Cockpit"
                            ),
                            liveTrip = LiveTripMetrics(),
                            weather = WeatherState(temperatureC = 21.0),
                            settings = settings,
                            strings = LocalizedStrings.get(AppLanguage.AR),
                            onDismiss = { dismissCount.value++ },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("screensaver_overlay")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("screensaver_theme_test_viewport").assertIsDisplayed()
        composeTestRule.onNodeWithTag("screensaver_overlay").assertIsDisplayed()

        palettes.forEach { palette ->
            styles.forEach { style ->
                composeTestRule.runOnUiThread {
                    settingsState.value = initial.copy(palette = palette, screensaverStyle = style)
                }
                composeTestRule.mainClock.advanceTimeByFrame()

                composeTestRule.onNodeWithTag("screensaver_overlay").assertIsDisplayed()
                assertTagDisplayed("screensaver_brand_icon")
                assertTagDisplayed("screensaver_clock")
                assertTagDisplayed("screensaver_date")

                when (style) {
                    ScreensaverStyle.MINIMAL -> {
                        assertTagAbsent("screensaver_vehicle_chips")
                        assertTagAbsent("screensaver_vehicle_card")
                        assertTagAbsent("screensaver_media_card")
                    }
                    ScreensaverStyle.DIGITAL -> {
                        assertTagDisplayed("screensaver_vehicle_chips")
                        assertTagDisplayed("screensaver_media_card")
                        assertTagAbsent("screensaver_vehicle_card")
                    }
                    ScreensaverStyle.LUXURY -> {
                        assertTagDisplayed("screensaver_vehicle_card")
                        assertTagDisplayed("screensaver_media_card")
                        assertTagAbsent("screensaver_vehicle_chips")
                    }
                }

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
