package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.McuAudioSettings
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.RadioState
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.screens.MediaHubScreen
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
class MediaHubThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    @Test
    fun mediaSourcesAndAudioPanelRemainUsableAcrossAllThemes() {
        palettes.forEach { palette ->
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette,
                autoDetectMediaSource = false,
                preferredMediaSource = MediaSourceType.RADIO
            )
            val selectedSources = mutableListOf<MediaSourceType>()
            val tunedFrequencies = mutableListOf<Int>()
            val mediaState = MediaState(
                activeSource = MediaSourceType.RADIO,
                radio = RadioState(frequencyRaw = 9800, isActive = true, isAvailable = true),
                updatedAtMs = 1L
            )

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(
                            widthDp = 634f,
                            heightDp = 400f
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 634.dp, height = 400.dp)
                                .testTag("media_hub_test_viewport")
                        ) {
                            MediaHubScreen(
                                mediaState = mediaState,
                                vehicleState = VehicleState(),
                                settings = settings,
                                radioFavorites = emptyList(),
                                strings = LocalizedStrings.get(AppLanguage.AR),
                                onSelectSource = { selectedSources += it },
                                onPlayPause = {},
                                onNext = {},
                                onPrev = {},
                                onTuneFm = { tunedFrequencies += it },
                                onTuneAm = { _ -> },
                                onSaveRadioFavorite = { _, _, _ -> },
                                onDeleteRadioFavorite = { _ -> },
                                onOpenFactoryRadio = {},
                                onOpenFactoryUsbMusic = {},
                                onSetUsbNavigationScope = { _ -> },
                                onOpenFactoryBtMusic = {},
                                onOpenFactoryVideo = {},
                                onOpenFactoryPicture = {},
                                onOpenFactoryAux = {},
                                onLaunchEasyConnected = { _ -> },
                                mcuAudio = McuAudioSettings(),
                                onSetMcuSoundKey = { _, _ -> },
                                onApplyEqPreset = {},
                                onRestoreMcuAudio = {},
                                onTriggerBeep = {},
                                onOpenFactorySound = {},
                                onOpenFactoryEq = {},
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("media_hub_test_viewport").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_factory_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_frequency_display").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_tune_increase_button").performClick()
            assertEquals(
                "FM tuning callback must remain connected for $palette",
                9810,
                tunedFrequencies.last()
            )
            composeTestRule.onNodeWithTag("radio_tune_decrease_button").performClick()
            assertEquals(
                "FM tuning control must return to its baseline for $palette",
                9800,
                tunedFrequencies.last()
            )

            composeTestRule.onNodeWithTag("media_tab_usb").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("usb_player_panel", useUnmergedTree = true).assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_tab_bt").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("bt_connection_title").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_tab_aux").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("aux_open_factory_button").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_tab_video").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_blocked_notice").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_audio_open_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("audio_control_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_master_volume_card").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_audio_back_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("media_tab_radio").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("radio_frequency_display").assertIsDisplayed()

            assertEquals(
                "Source-selection callbacks must remain connected for $palette",
                listOf(
                    MediaSourceType.USB_MUSIC,
                    MediaSourceType.BLUETOOTH_MUSIC,
                    MediaSourceType.AUX,
                    MediaSourceType.RADIO
                ),
                selectedSources
            )
        }
    }
}
