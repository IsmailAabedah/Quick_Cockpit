package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.McuAudioSettings
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.RadioState
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.components.CockpitPageViewport
import com.example.ui.screens.MediaHubScreen
import com.example.ui.strings.LocalizedStrings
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
class MediaHubThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    private fun renderMediaHub(
        settings: LauncherSettings,
        viewportHeight: Dp,
        selectedSources: MutableList<MediaSourceType> = mutableListOf(),
        tunedFrequencies: MutableList<Int> = mutableListOf(),
        phoneLaunches: MutableList<Int> = mutableListOf()
    ) {
        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                Box(
                    modifier = Modifier
                        .size(width = 562.dp, height = viewportHeight)
                        .testTag("media_hub_test_viewport")
                ) {
                    CockpitPageViewport(modifier = Modifier.fillMaxSize()) {
                        MediaHubScreen(
                            mediaState = MediaState(
                                activeSource = MediaSourceType.RADIO,
                                radio = RadioState(
                                    frequencyRaw = 9800,
                                    isActive = true,
                                    isAvailable = true
                                ),
                                updatedAtMs = 1L
                            ),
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
                            onLaunchEasyConnected = { phoneLaunches += it },
                            mcuAudio = McuAudioSettings(),
                            onSetMcuSoundKey = { _, _ -> },
                            onApplyEqPreset = { _ -> },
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
    }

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
            val phoneLaunches = mutableListOf<Int>()

            renderMediaHub(
                settings = settings,
                viewportHeight = 342.dp,
                selectedSources = selectedSources,
                tunedFrequencies = tunedFrequencies,
                phoneLaunches = phoneLaunches
            )

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("media_hub_test_viewport").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_source_toolbar").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_tab_radio").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_tab_usb").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_tab_bt").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_tab_aux").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_tab_video").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_audio_open_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_phone_link_button").assertIsDisplayed()
            assertTrue(
                "The redundant Media Center title must not occupy the source page",
                composeTestRule.onAllNodesWithText("مركز الوسائط").fetchSemanticsNodes().isEmpty()
            )
            composeTestRule.onNodeWithTag("radio_tuner_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_favorites_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_frequency_display").assertIsDisplayed()

            val toolbarBounds = composeTestRule.onNodeWithTag("media_source_toolbar")
                .fetchSemanticsNode().boundsInRoot
            val tabsBounds = composeTestRule.onNodeWithTag("media_source_tabs")
                .fetchSemanticsNode().boundsInRoot
            val audioBounds = composeTestRule.onNodeWithTag("media_audio_open_button")
                .fetchSemanticsNode().boundsInRoot
            val phoneBounds = composeTestRule.onNodeWithTag("media_phone_link_button")
                .fetchSemanticsNode().boundsInRoot
            assertEquals("Tabs must share the toolbar row for $palette", toolbarBounds.top, tabsBounds.top, 1f)
            assertEquals("Audio must share the toolbar row for $palette", toolbarBounds.top, audioBounds.top, 1f)
            assertEquals("Phone link must share the toolbar row for $palette", toolbarBounds.top, phoneBounds.top, 1f)
            assertTrue("Phone link belongs at the far-left end for $palette", phoneBounds.left < audioBounds.left)
            assertTrue("Source tabs remain to the right of toolbar actions for $palette", tabsBounds.left > audioBounds.right)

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
            composeTestRule.onNodeWithTag("usb_file_browser_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("usb_player_panel").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_tab_bt").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("bt_connection_title").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bt_controls_hint").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_tab_aux").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("aux_source_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("aux_open_factory_button").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_tab_video").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_player_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("video_gallery_panel").assertIsDisplayed()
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

            composeTestRule.onNodeWithTag("media_phone_link_button").performClick()
            assertEquals("Phone-link action must keep its original target for $palette", listOf(7), phoneLaunches)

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

    @Test
    fun mediaHubPanelsStayInsideNotificationCompressedViewportAcrossAllThemes() {
        palettes.forEach { palette ->
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette,
                autoDetectMediaSource = false,
                preferredMediaSource = MediaSourceType.RADIO
            )
            renderMediaHub(settings = settings, viewportHeight = 284.dp)
            composeTestRule.waitForIdle()

            val viewportBounds = composeTestRule.onNodeWithTag("media_hub_test_viewport")
                .fetchSemanticsNode().boundsInRoot
            val toolbarBounds = composeTestRule.onNodeWithTag("media_source_toolbar")
                .fetchSemanticsNode().boundsInRoot
            val contentBounds = composeTestRule.onNodeWithTag("media_content_viewport")
                .fetchSemanticsNode().boundsInRoot
            assertTrue("Toolbar must stay inside the remaining viewport for $palette", toolbarBounds.bottom <= viewportBounds.bottom + 1f)
            assertTrue("Source content must start below the toolbar for $palette", contentBounds.top >= toolbarBounds.bottom - 1f)
            assertTrue("Source content must not extend beyond the alert-compressed viewport for $palette", contentBounds.bottom <= viewportBounds.bottom + 1f)
            composeTestRule.onNodeWithTag("media_tab_video").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_audio_open_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_phone_link_button").assertIsDisplayed()
            val radioPanelBounds = composeTestRule.onNodeWithTag("radio_tuner_panel")
                .fetchSemanticsNode().boundsInRoot
            val frequencyBounds = composeTestRule.onNodeWithTag("radio_frequency_display")
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Radio frequency must remain visible inside its panel for $palette: " +
                    "frequency=$frequencyBounds panel=$radioPanelBounds " +
                    "content=$contentBounds viewport=$viewportBounds",
                frequencyBounds.width > 0f &&
                    frequencyBounds.height > 0f &&
                    frequencyBounds.left >= radioPanelBounds.left - 1f &&
                    frequencyBounds.right <= radioPanelBounds.right + 1f &&
                    frequencyBounds.top >= radioPanelBounds.top - 1f &&
                    frequencyBounds.bottom <= radioPanelBounds.bottom + 1f &&
                    frequencyBounds.top >= contentBounds.top - 1f &&
                    frequencyBounds.bottom <= contentBounds.bottom + 1f
            )
            composeTestRule.onNodeWithTag("radio_seek_previous_button").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_tab_usb").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("usb_file_browser_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("usb_player_panel").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_tab_bt").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("bt_connection_hero").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bt_controls_hint").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_tab_aux").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("aux_source_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("aux_open_factory_button").assertIsDisplayed()

            composeTestRule.onNodeWithTag("media_tab_video").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_player_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("video_gallery_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("video_blocked_notice").assertIsDisplayed()
            composeTestRule.onNodeWithTag("video_factory_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("picture_factory_button").assertIsDisplayed()
        }
    }
}
