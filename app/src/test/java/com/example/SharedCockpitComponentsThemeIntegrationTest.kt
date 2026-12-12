package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.TpmsHistoryEntity
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.DataProviderMode
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.components.CockpitContrastOutlinedButton
import com.example.ui.components.CockpitModeTile
import com.example.ui.components.CockpitModernSlider
import com.example.ui.components.CockpitSwitchRow
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.MediaCard
import com.example.ui.components.TpmsHistoryCard
import com.example.ui.components.TopStatusStrip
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
class SharedCockpitComponentsThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    @Test
    fun sharedControlsMediaAndVehicleStatusRemainUsableAcrossAllFourThemes() {
        val strings = LocalizedStrings.get(AppLanguage.AR)
        val history = listOf(
            TpmsHistoryEntity(
                recordedAtMs = System.currentTimeMillis(),
                odometerKm = null,
                flPressureBar = 2.30,
                frPressureBar = 2.32,
                rlPressureBar = 2.28,
                rrPressureBar = 2.31,
                flTempC = 24,
                frTempC = 25,
                rlTempC = 23,
                rrTempC = 24
            )
        )
        val settingsState = mutableStateOf(
            LauncherSettings(
                language = AppLanguage.AR,
                palette = palettes.first(),
                topBarShowFactoryExit = true
            )
        )
        val selectedSources = mutableListOf<MediaSourceType>()
        var switchValue = false
        var modeTileClicks = 0
        var outlinedButtonClicks = 0
        var playPauseClicks = 0
        var previousClicks = 0
        var nextClicks = 0

        val mediaState = MediaState(
            activeSource = MediaSourceType.RADIO,
            title = "Shared Theme Test",
            artist = "Quick Cockpit"
        )

        // Compose once. Theme changes below flow through state so this remains a
        // single isolated Compose test without launching MainActivity or ViewModels.
        composeTestRule.setContent {
            val settings = settingsState.value
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 634f,
                        heightDp = 400f
                    )
                ) {
                    Box(modifier = Modifier.fillMaxSize().testTag("shared_components_viewport")) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("shared_top_status_host")
                            ) {
                                TopStatusStrip(
                                    currentRoute = CockpitRoute.DASHBOARD,
                                    vehicleState = VehicleState(providerMode = DataProviderMode.SIMULATION),
                                    connectivity = ConnectivityState(),
                                    mediaState = mediaState,
                                    settings = settings,
                                    strings = strings,
                                    onToggleWifi = {},
                                    onToggleBt = {},
                                    onNavigate = {},
                                    onEmergencyExitLongPress = {},
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            CockpitModernSlider(
                                label = "Shared slider",
                                valueText = "50",
                                value = 50f,
                                onValueChange = {},
                                valueRange = 0f..100f,
                                sliderTestTag = "shared_slider"
                            )

                            CockpitSwitchRow(
                                label = "Shared switch",
                                checked = switchValue,
                                onCheckedChange = { switchValue = it },
                                switchTestTag = "shared_switch"
                            )

                            CockpitContrastOutlinedButton(
                                text = "Shared action",
                                onClick = { outlinedButtonClicks++ },
                                modifier = Modifier.testTag("shared_outlined_button")
                            )

                            CockpitModeTile(
                                title = "Shared mode",
                                selected = false,
                                onClick = { modeTileClicks++ },
                                modifier = Modifier.testTag("shared_mode_tile")
                            )

                            MediaCard(
                                mediaState = mediaState,
                                strings = strings,
                                onSelectSource = { selectedSources += it },
                                onPlayPause = { playPauseClicks++ },
                                onNext = { nextClicks++ },
                                onPrev = { previousClicks++ },
                                onOpenFactory = {},
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                            )

                            TpmsHistoryCard(
                                history = history,
                                settings = settings,
                                strings = strings,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("shared_tpms_history_card")
                            )
                        }
                    }
                }
            }
        }

        palettes.forEach { palette ->
            switchValue = false
            modeTileClicks = 0
            outlinedButtonClicks = 0
            playPauseClicks = 0
            previousClicks = 0
            nextClicks = 0
            selectedSources.clear()

            composeTestRule.runOnUiThread {
                settingsState.value = settingsState.value.copy(palette = palette)
            }
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("shared_components_viewport").assertIsDisplayed()
            // Previous palette checks scroll to the lower media/TPMS controls.
            // Bring the top status surface back into the viewport for each theme pass.
            composeTestRule.onNodeWithTag("shared_top_status_host").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("top_clock_time").assertIsDisplayed()
            composeTestRule.onNodeWithTag("demo_banner").assertIsDisplayed()
            composeTestRule.onNodeWithTag("emergency_exit_rail_button").assertIsDisplayed()

            composeTestRule.onNodeWithTag("shared_slider").performScrollTo().assertIsDisplayed()

            composeTestRule.onNodeWithTag("shared_switch").performScrollTo().performClick()
            assertEquals("Switch callback must remain connected for $palette", true, switchValue)

            composeTestRule.onNodeWithTag("shared_outlined_button").performScrollTo().performClick()
            assertEquals("Outlined action must remain connected for $palette", 1, outlinedButtonClicks)

            composeTestRule.onNodeWithTag("shared_mode_tile").performScrollTo().performClick()
            assertEquals("Mode tile callback must remain connected for $palette", 1, modeTileClicks)

            composeTestRule.onNodeWithTag("media_card").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_source_usb_music").performScrollTo().performClick()
            assertEquals(
                "Media source selection must remain connected for $palette",
                MediaSourceType.USB_MUSIC,
                selectedSources.last()
            )

            composeTestRule.onNodeWithTag("media_play_pause_button").performScrollTo().performClick()
            composeTestRule.onNodeWithTag("media_prev_button").performScrollTo().performClick()
            composeTestRule.onNodeWithTag("media_next_button").performScrollTo().performClick()
            assertEquals("Play/pause callback must remain connected for $palette", 1, playPauseClicks)
            assertEquals("Previous callback must remain connected for $palette", 1, previousClicks)
            assertEquals("Next callback must remain connected for $palette", 1, nextClicks)

            composeTestRule.onNodeWithTag("shared_tpms_history_card").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithText("أمامي أيسر").performScrollTo().assertIsDisplayed()
        }
    }
}
