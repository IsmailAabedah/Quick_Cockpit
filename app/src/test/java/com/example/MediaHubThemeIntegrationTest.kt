package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.model.AppLanguage
import com.example.model.AudioEqPreset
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
        radioActions: MutableList<String> = mutableListOf(),
        savedRadioFrequencies: MutableList<Int> = mutableListOf(),
        audioPresets: MutableList<AudioEqPreset> = mutableListOf(),
        audioState: McuAudioSettings = McuAudioSettings(),
        audioWrites: MutableList<Pair<String, Int>> = mutableListOf(),
        radioState: RadioState = RadioState(
            frequencyRaw = 9800,
            isActive = true,
            isAvailable = true,
            stationName = "راديو الاختبار",
            radioText = "بث مباشر",
            signalLevel = 12,
            isSignalLevelAvailable = true,
            hasSignal = true
        ),
        clearUsbSessions: MutableList<Unit> = mutableListOf(),
        mediaStateOverride: MediaState? = null,
        localUsbActions: MutableList<String> = mutableListOf(),
        usbQueueActions: MutableList<String> = mutableListOf()
    ) {
        composeTestRule.activity.setContent {
            var displayedSettings by remember(settings) { mutableStateOf(settings) }
            QuickCockpitTheme(settings = displayedSettings) {
                Box(
                    modifier = Modifier
                        .size(width = 562.dp, height = viewportHeight)
                        .testTag("media_hub_test_viewport")
                ) {
                    CockpitPageViewport(modifier = Modifier.fillMaxSize()) {
                        MediaHubScreen(
                            mediaState = mediaStateOverride ?: MediaState(
                                activeSource = MediaSourceType.RADIO,
                                radio = radioState,
                                updatedAtMs = 1L
                            ),
                            vehicleState = VehicleState(),
                            settings = displayedSettings,
                            radioFavorites = emptyList(),
                            strings = LocalizedStrings.get(AppLanguage.AR),
                            onSelectSource = { selectedSources += it },
                            onPlayPause = { radioActions += "play" },
                            onNext = { radioActions += "next" },
                            onPrev = { radioActions += "previous" },
                            onTuneFm = { tunedFrequencies += it },
                            onTuneAm = { _ -> },
                            onStartRadioAutoScan = { radioActions += "scan" },
                            onStopRadioAutoScan = { radioActions += "stop_scan" },
                            onSaveRadioFavorite = { _, frequency, _ -> savedRadioFrequencies += frequency },
                            onDeleteRadioFavorite = { _ -> },
                            onOpenFactoryRadio = {},
                            onOpenFactoryUsbMusic = {},
                            onUsbLocalPlayPause = { localUsbActions += "toggle" },
                            onUsbLocalNext = { localUsbActions += "next" },
                            onUsbLocalPrevious = { localUsbActions += "previous" },
                            onPlayUsbFolder = { usbQueueActions += "folder:$it" },
                            onPlayUsbAll = { usbQueueActions += "all" },
                            onRefreshUsbLibrary = { usbQueueActions += "refresh" },
                            onSetUsbNavigationFolder = { _ -> },
                            onClearUsbNavigationSession = { clearUsbSessions += Unit },
                            onOpenFactoryBtMusic = {},
                            onOpenFactoryVideo = {},
                            onOpenFactoryPicture = {},
                            onOpenFactoryAux = {},
                            mcuAudio = audioState,
                            onSetMcuSoundKey = { key, value -> audioWrites += key to value },
                            onApplyEqPreset = { preset ->
                                audioPresets += preset
                                displayedSettings = displayedSettings.copy(audioEqPreset = preset)
                            },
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

    private fun assertTagAbsent(tag: String) {
        val nodes = composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes()
        assertTrue("Expected no node with tag '$tag', but found ${nodes.size}", nodes.isEmpty())
    }

    @Test
    fun usbFolderNavigationSessionIsClearedWhenLeavingTheUsbTab() {
        val clearedSessions = mutableListOf<Unit>()
        renderMediaHub(
            settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = ThemePalette.MIDNIGHT_LUXURY,
                autoDetectMediaSource = false,
                preferredMediaSource = MediaSourceType.RADIO
            ),
            viewportHeight = 342.dp,
            clearUsbSessions = clearedSessions
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_tab_usb").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("usb_file_browser_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_tab_radio").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Leaving the USB tab must clear its repository navigation session", 1, clearedSessions.size)
    }

    @Test
    fun usbTransportNeverControlsAnotherSourceWhenLocalSessionIsInactive() {
        val tracks = listOf(
            com.example.model.UsbTrackItem(1L, "/usb/Music/one.mp3", "one.mp3", "/usb/Music", "Local song", "Artist", "Album")
        )
        val radioActions = mutableListOf<String>()
        val localActions = mutableListOf<String>()
        val usbQueueActions = mutableListOf<String>()
        renderMediaHub(
            settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = ThemePalette.MIDNIGHT_LUXURY,
                autoDetectMediaSource = false,
                preferredMediaSource = MediaSourceType.RADIO
            ),
            viewportHeight = 342.dp,
            radioActions = radioActions,
            localUsbActions = localActions,
            usbQueueActions = usbQueueActions,
            mediaStateOverride = MediaState(
                activeSource = MediaSourceType.RADIO,
                isPlaying = true,
                title = "Radio title must not appear as a USB track",
                usbMounted = true,
                usbLocalLibraryReady = true,
                usbLocalTracks = tracks,
                updatedAtMs = 1L
            )
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_tab_usb").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("usb_play_pause_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("usb_play_all_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("usb_folder_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("usb_play_folder_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("usb_play_all_button").performClick()
        assertEquals(listOf("folder:/usb/Music", "all"), usbQueueActions)
        assertTrue(radioActions.isEmpty())
        assertTrue(localActions.isEmpty())
        assertTrue(
            composeTestRule.onAllNodesWithText(
                "Radio title must not appear as a USB track",
                useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty()
        )

        renderMediaHub(
            settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = ThemePalette.MIDNIGHT_LUXURY,
                autoDetectMediaSource = false,
                preferredMediaSource = MediaSourceType.USB_MUSIC
            ),
            viewportHeight = 342.dp,
            radioActions = radioActions,
            localUsbActions = localActions,
            mediaStateOverride = MediaState(
                activeSource = MediaSourceType.USB_MUSIC,
                isPlaying = true,
                title = "Local song",
                artist = "Artist",
                usbMounted = true,
                usbLocalPlaybackActive = true,
                usbLocalTrackPath = tracks.single().path,
                usbLocalQueueCount = 1,
                usbLocalQueueTracks = tracks,
                usbLocalQueueIndex = 0,
                usbLocalLibraryReady = true,
                usbLocalTracks = tracks,
                updatedAtMs = 2L
            )
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_tab_usb").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("usb_play_pause_button").assertIsEnabled().performClick()
        assertEquals(listOf("toggle"), localActions)
        assertTrue(radioActions.isEmpty())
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
            val radioActions = mutableListOf<String>()
            val savedRadioFrequencies = mutableListOf<Int>()

            renderMediaHub(
                settings = settings,
                viewportHeight = 342.dp,
                selectedSources = selectedSources,
                tunedFrequencies = tunedFrequencies,
                radioActions = radioActions,
                savedRadioFrequencies = savedRadioFrequencies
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
            assertTagAbsent("media_phone_link_button")
            assertTrue(
                "The redundant Media Center title must not occupy the source page",
                composeTestRule.onAllNodesWithText("مركز الوسائط").fetchSemanticsNodes().isEmpty()
            )
            composeTestRule.onNodeWithTag("radio_tuner_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_favorites_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_frequency_display").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_station_name").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_signal_level").assertIsDisplayed()
            composeTestRule.onNodeWithText("راديو الاختبار", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithText("بث مباشر", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithText("قوة الإشارة").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_aps_scan_button").assertIsDisplayed()
            composeTestRule.onNodeWithText("بحث المحطات").assertIsDisplayed()

            val toolbarBounds = composeTestRule.onNodeWithTag("media_source_toolbar")
                .fetchSemanticsNode().boundsInRoot
            val tabsBounds = composeTestRule.onNodeWithTag("media_source_tabs")
                .fetchSemanticsNode().boundsInRoot
            val audioBounds = composeTestRule.onNodeWithTag("media_audio_open_button")
                .fetchSemanticsNode().boundsInRoot
            val radioTabBounds = composeTestRule.onNodeWithTag("media_tab_radio")
                .fetchSemanticsNode().boundsInRoot
            val usbTabBounds = composeTestRule.onNodeWithTag("media_tab_usb")
                .fetchSemanticsNode().boundsInRoot
            val btTabBounds = composeTestRule.onNodeWithTag("media_tab_bt")
                .fetchSemanticsNode().boundsInRoot
            val auxTabBounds = composeTestRule.onNodeWithTag("media_tab_aux")
                .fetchSemanticsNode().boundsInRoot
            val videoTabBounds = composeTestRule.onNodeWithTag("media_tab_video")
                .fetchSemanticsNode().boundsInRoot
            val allTabBounds = listOf(
                "radio" to radioTabBounds,
                "usb" to usbTabBounds,
                "bt" to btTabBounds,
                "aux" to auxTabBounds,
                "video" to videoTabBounds
            )
            assertEquals("Tabs must share the toolbar row for $palette", toolbarBounds.top, tabsBounds.top, 1f)
            assertEquals("Audio must share the toolbar row for $palette", toolbarBounds.top, audioBounds.top, 1f)
            assertTrue(
                "The enlarged source toolbar should be about 60dp or taller for $palette",
                toolbarBounds.height >= with(composeTestRule.density) { 60.dp.toPx() }
            )
            allTabBounds.forEach { (tabName, bounds) ->
                assertTrue(
                    "Source tab '$tabName' height (${bounds.height}px) must be at least as tall as the Audio action (${audioBounds.height}px) for $palette",
                    bounds.height >= audioBounds.height - 1f
                )
            }
            assertTrue("Audio action should fill the enlarged toolbar for $palette", audioBounds.height >= with(composeTestRule.density) { 60.dp.toPx() })
            assertTrue("Source tabs remain to the right of the Audio action for $palette", tabsBounds.left > audioBounds.right)
            val minimumTabWidth = allTabBounds.minOf { it.second.width }
            val maximumTabWidth = allTabBounds.maxOf { it.second.width }
            assertTrue(
                "The five media source buttons must have equal measured widths for $palette",
                maximumTabWidth - minimumTabWidth <= 1f
            )
            val tabGroupLeft = allTabBounds.minOf { it.second.left }
            val tabGroupRight = allTabBounds.maxOf { it.second.right }
            assertEquals(
                "The five equal-width source buttons and their gaps must fill the available tab viewport for $palette",
                tabsBounds.width,
                tabGroupRight - tabGroupLeft,
                1.5f
            )

            val decreaseBtnBounds = composeTestRule.onNodeWithTag("radio_tune_decrease_button")
                .fetchSemanticsNode().boundsInRoot
            val decreaseLabelBounds = composeTestRule.onNodeWithTag("radio_tune_decrease_label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val increaseBtnBounds = composeTestRule.onNodeWithTag("radio_tune_increase_button")
                .fetchSemanticsNode().boundsInRoot
            val increaseLabelBounds = composeTestRule.onNodeWithTag("radio_tune_increase_label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            assertEquals(
                "-0.1 label must be centered horizontally inside its box for $palette",
                (decreaseBtnBounds.left + decreaseBtnBounds.right) / 2f,
                (decreaseLabelBounds.left + decreaseLabelBounds.right) / 2f,
                1.5f
            )
            assertEquals(
                "-0.1 label must be centered vertically inside its box for $palette",
                (decreaseBtnBounds.top + decreaseBtnBounds.bottom) / 2f,
                (decreaseLabelBounds.top + decreaseLabelBounds.bottom) / 2f,
                1.5f
            )
            assertEquals(
                "+0.1 label must be centered horizontally inside its box for $palette",
                (increaseBtnBounds.left + increaseBtnBounds.right) / 2f,
                (increaseLabelBounds.left + increaseLabelBounds.right) / 2f,
                1.5f
            )
            assertEquals(
                "+0.1 label must be centered vertically inside its box for $palette",
                (increaseBtnBounds.top + increaseBtnBounds.bottom) / 2f,
                (increaseLabelBounds.top + increaseLabelBounds.bottom) / 2f,
                1.5f
            )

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
            val radioDeckBounds = composeTestRule.onNodeWithTag("radio_transport_deck")
                .fetchSemanticsNode().boundsInRoot
            val radioPrimaryRowBounds = composeTestRule.onNodeWithTag("radio_transport_primary_row")
                .fetchSemanticsNode().boundsInRoot
            val radioSecondaryRowBounds = composeTestRule.onNodeWithTag("radio_transport_secondary_row")
                .fetchSemanticsNode().boundsInRoot
            val radioTuningBounds = composeTestRule.onNodeWithTag("radio_tuning_controls")
                .fetchSemanticsNode().boundsInRoot
            val radioPreviousBounds = composeTestRule.onNodeWithTag("radio_seek_previous_button")
                .fetchSemanticsNode().boundsInRoot
            val radioPlayBounds = composeTestRule.onNodeWithTag("radio_play_pause_button")
                .fetchSemanticsNode().boundsInRoot
            val radioNextBounds = composeTestRule.onNodeWithTag("radio_seek_next_button")
                .fetchSemanticsNode().boundsInRoot
            val saveFavoriteBounds = composeTestRule.onNodeWithTag("radio_save_favorite_button")
                .fetchSemanticsNode().boundsInRoot
            val apsSearchBounds = composeTestRule.onNodeWithTag("radio_aps_scan_button")
                .fetchSemanticsNode().boundsInRoot
            val tunerPanelBounds = composeTestRule.onNodeWithTag("radio_tuner_panel")
                .fetchSemanticsNode().boundsInRoot
            val favoritesPanelBounds = composeTestRule.onNodeWithTag("radio_favorites_panel")
                .fetchSemanticsNode().boundsInRoot
            val viewportBounds = composeTestRule.onNodeWithTag("media_hub_test_viewport")
                .fetchSemanticsNode().boundsInRoot
            val primaryTouchInsetAllowance = with(composeTestRule.density) { 4.dp.toPx() }
            val secondaryTouchMin = with(composeTestRule.density) { 36.dp.toPx() }
            assertTrue(
                "The radio frame must contain the full measured height of both action rows for $palette",
                radioDeckBounds.height + 1f >=
                    radioPrimaryRowBounds.height + radioSecondaryRowBounds.height
            )
            assertTrue(
                "The three primary controls must share the first row for $palette",
                radioPrimaryRowBounds.top >= radioDeckBounds.top - 1f &&
                    radioPrimaryRowBounds.bottom <= radioSecondaryRowBounds.top + 1f
            )
            assertTrue(
                "The save/search actions must occupy a distinct row below previous/play/next for $palette",
                radioSecondaryRowBounds.top > radioPrimaryRowBounds.top &&
                    radioSecondaryRowBounds.bottom <= radioDeckBounds.bottom + 1f
            )
            assertTrue(
                "The radio deck must remain inside the tuner card and measured viewport for $palette",
                radioDeckBounds.left >= tunerPanelBounds.left - 1f &&
                    radioDeckBounds.right <= tunerPanelBounds.right + 1f &&
                    radioDeckBounds.top >= tunerPanelBounds.top - 1f &&
                    radioDeckBounds.bottom <= tunerPanelBounds.bottom + 1f &&
                    radioDeckBounds.bottom <= viewportBounds.bottom + 1f
            )
            val deckLeftInset = radioDeckBounds.left - tunerPanelBounds.left
            val deckRightInset = tunerPanelBounds.right - radioDeckBounds.right
            val deckBottomInset = tunerPanelBounds.bottom - radioDeckBounds.bottom
            assertEquals(
                "The radio action frame must keep equal left and right margins for $palette",
                deckLeftInset,
                deckRightInset,
                1.5f
            )
            assertEquals(
                "The bottom margin of the radio action frame must match its horizontal margins for $palette",
                deckLeftInset,
                deckBottomInset,
                1.5f
            )
            assertTrue(
                "The radio deck must remain visually separated from the tuning controls for $palette",
                radioDeckBounds.top - radioTuningBounds.bottom >= with(composeTestRule.density) { 10.dp.toPx() }
            )
            val primaryActionBounds = listOf(
                radioPreviousBounds,
                radioPlayBounds,
                radioNextBounds
            )
            assertTrue(
                "Previous, play and next must retain the primary row's usable height minus the action's 2 dp vertical insets for $palette " +
                    "(row=${radioPrimaryRowBounds.height}, actions=${primaryActionBounds.map { it.height }})",
                primaryActionBounds.all {
                    it.height >= radioPrimaryRowBounds.height - primaryTouchInsetAllowance
                }
            )
            assertTrue(
                "Previous, play and next controls must remain entirely inside the primary row for $palette",
                primaryActionBounds.all {
                    it.top >= radioPrimaryRowBounds.top - 1f &&
                        it.bottom <= radioPrimaryRowBounds.bottom + 1f
                }
            )
            val radioPreviousIcon = composeTestRule.onNodeWithTag("radio_transport_previous_icon", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val radioPreviousLabel = composeTestRule.onNodeWithTag("radio_transport_previous_label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val radioPlayIcon = composeTestRule.onNodeWithTag("radio_transport_play_icon", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val radioPlayLabel = composeTestRule.onNodeWithTag("radio_transport_play_label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val radioNextIcon = composeTestRule.onNodeWithTag("radio_transport_next_icon", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val radioNextLabel = composeTestRule.onNodeWithTag("radio_transport_next_label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val radioContentInset = with(composeTestRule.density) { 2.dp.toPx() }
            assertTrue(
                "Radio transport icons and labels must stay clear of their button borders for $palette",
                radioPreviousIcon.top >= radioPreviousBounds.top + radioContentInset &&
                    radioPreviousLabel.bottom <= radioPreviousBounds.bottom - radioContentInset &&
                    radioPlayIcon.top >= radioPlayBounds.top + radioContentInset &&
                    radioPlayLabel.bottom <= radioPlayBounds.bottom - radioContentInset &&
                    radioNextIcon.top >= radioNextBounds.top + radioContentInset &&
                    radioNextLabel.bottom <= radioNextBounds.bottom - radioContentInset
            )
            assertTrue(
                "Save current station and APS search must share the lower row and retain usable touch height for $palette " +
                    "(primary=${radioPrimaryRowBounds.height / composeTestRule.density.density}dp, " +
                    "row=${radioSecondaryRowBounds.height / composeTestRule.density.density}dp, " +
                    "save=${saveFavoriteBounds.height / composeTestRule.density.density}dp, " +
                    "search=${apsSearchBounds.height / composeTestRule.density.density}dp, " +
                    "frame=${radioDeckBounds.height / composeTestRule.density.density}dp, " +
                    "tuner=${tunerPanelBounds.height / composeTestRule.density.density}dp, " +
                    "viewport=${viewportBounds.height / composeTestRule.density.density}dp)",
                saveFavoriteBounds.height >= secondaryTouchMin &&
                    apsSearchBounds.height >= secondaryTouchMin &&
                    saveFavoriteBounds.top >= radioSecondaryRowBounds.top - 1f &&
                    saveFavoriteBounds.bottom <= radioSecondaryRowBounds.bottom + 1f &&
                    apsSearchBounds.top >= radioSecondaryRowBounds.top - 1f &&
                    apsSearchBounds.bottom <= radioSecondaryRowBounds.bottom + 1f
            )
            val saveLabelBounds = composeTestRule.onNodeWithTag("radio_transport_save_label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val searchLabelBounds = composeTestRule.onNodeWithTag("radio_transport_scan_label", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Lower-row action labels must remain inside their buttons for $palette",
                saveLabelBounds.left >= saveFavoriteBounds.left &&
                    saveLabelBounds.right <= saveFavoriteBounds.right &&
                    saveLabelBounds.top >= saveFavoriteBounds.top &&
                    saveLabelBounds.bottom <= saveFavoriteBounds.bottom &&
                    searchLabelBounds.left >= apsSearchBounds.left &&
                    searchLabelBounds.right <= apsSearchBounds.right &&
                    searchLabelBounds.top >= apsSearchBounds.top &&
                    searchLabelBounds.bottom <= apsSearchBounds.bottom
            )
            listOf(
                "previous" to radioPreviousBounds,
                "play" to radioPlayBounds,
                "next" to radioNextBounds,
                "save" to saveFavoriteBounds,
                "search" to apsSearchBounds
            ).forEach { (label, bounds) ->
                assertTrue(
                    "$label action must stay inside the RTL right-hand tuner card for $palette",
                    bounds.left >= tunerPanelBounds.left - 1f &&
                        bounds.right <= tunerPanelBounds.right + 1f &&
                        bounds.top >= tunerPanelBounds.top - 1f &&
                        bounds.bottom <= tunerPanelBounds.bottom + 1f &&
                        bounds.center.x > favoritesPanelBounds.center.x
                )
            }
            assertTrue(
                "The lower-row actions must retain enough width for their horizontal icon/label layout for $palette",
                saveFavoriteBounds.width >= with(composeTestRule.density) { 90.dp.toPx() } &&
                    apsSearchBounds.width >= with(composeTestRule.density) { 90.dp.toPx() }
            )
            composeTestRule.onNodeWithText("حفظ المحطة الحالية").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_seek_previous_button").performClick()
            composeTestRule.onNodeWithTag("radio_play_pause_button").performClick()
            composeTestRule.onNodeWithTag("radio_seek_next_button").performClick()
            composeTestRule.onNodeWithTag("radio_save_favorite_button").performClick()
            composeTestRule.onNodeWithTag("radio_aps_scan_button").performClick()
            assertEquals("All five radio strip actions must retain their callbacks for $palette", listOf("previous", "play", "next", "scan"), radioActions)
            assertEquals("Save favorite must preserve the selected FM value for $palette", listOf(9800), savedRadioFrequencies)

            composeTestRule.onNodeWithTag("media_tab_usb").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("usb_file_browser_panel").assertIsDisplayed()
            assertEquals(
                "Opening USB is browse-only and must not select or start the factory USB player for $palette",
                emptyList<MediaSourceType>(),
                selectedSources
            )
            composeTestRule.onNodeWithTag("usb_player_panel").assertIsDisplayed()
            assertTrue(
                "The redundant USB AUDIO subheading must be removed for $palette",
                composeTestRule.onAllNodesWithText("USB AUDIO").fetchSemanticsNodes().isEmpty()
            )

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
            assertVideoCardsBalanced(palette)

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
                "Only explicit Bluetooth, AUX and Radio selections may change the source; USB browsing must not do so for $palette",
                listOf(
                    MediaSourceType.BLUETOOTH_MUSIC,
                    MediaSourceType.AUX,
                    MediaSourceType.RADIO
                ),
                selectedSources
            )
        }
    }

    @Test
    fun radioMetadataShowsExplicitFallbackWhenRdsFieldsAreUnavailable() {
        val settings = LauncherSettings(
            language = AppLanguage.AR,
            palette = ThemePalette.MIDNIGHT_LUXURY,
            autoDetectMediaSource = false,
            preferredMediaSource = MediaSourceType.RADIO
        )
        renderMediaHub(
            settings = settings,
            viewportHeight = 342.dp,
            radioState = RadioState(
                frequencyRaw = 9800,
                isActive = true,
                isAvailable = true
            )
        )
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("radio_station_name").assertIsDisplayed()
        composeTestRule.onNodeWithTag("radio_station_name").assertTextEquals("اسم المحطة غير متاح")
        composeTestRule.onNodeWithTag("radio_signal_level").assertIsDisplayed()
        composeTestRule.onNodeWithTag("radio_signal_level").assertTextEquals("—")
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
            renderMediaHub(settings = settings, viewportHeight = 240.dp)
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
            assertTrue(
                "The ultra-compact toolbar must retain a usable minimum height for $palette",
                toolbarBounds.height >= with(composeTestRule.density) { 38.dp.toPx() }
            )
            val compressedAudioBounds = composeTestRule.onNodeWithTag("media_audio_open_button")
                .fetchSemanticsNode().boundsInRoot
            listOf("media_tab_radio", "media_tab_usb", "media_tab_bt", "media_tab_aux", "media_tab_video").forEach { tag ->
                val tabBounds = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertTrue(
                    "Compressed tab $tag height (${tabBounds.height}px) must stay at least as tall as the Audio action for $palette",
                    tabBounds.height >= compressedAudioBounds.height - 1f
                )
            }
            composeTestRule.onNodeWithTag("media_tab_video").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_audio_open_button").assertIsDisplayed()
            assertTagAbsent("media_phone_link_button")
            composeTestRule.onNodeWithTag("media_tab_radio").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            val frequencyBounds = composeTestRule.onNodeWithTag("radio_frequency_display")
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Radio frequency must remain visible inside the actual remaining viewport for $palette: " +
                    "frequency=$frequencyBounds content=$contentBounds viewport=$viewportBounds",
                frequencyBounds.width > 0f &&
                    frequencyBounds.height > 0f &&
                    frequencyBounds.left >= contentBounds.left - 1f &&
                    frequencyBounds.right <= contentBounds.right + 1f &&
                    frequencyBounds.top >= contentBounds.top - 1f &&
                    frequencyBounds.bottom <= contentBounds.bottom + 1f
            )
            composeTestRule.onNodeWithTag("radio_transport_deck").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_transport_primary_row").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_transport_secondary_row").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_seek_previous_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_play_pause_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_seek_next_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_save_favorite_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_aps_scan_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_station_name").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_signal_level").assertIsDisplayed()
            val compressedTunerBounds = composeTestRule.onNodeWithTag("radio_tuner_panel")
                .fetchSemanticsNode().boundsInRoot
            val compressedFavoritesBounds = composeTestRule.onNodeWithTag("radio_favorites_panel")
                .fetchSemanticsNode().boundsInRoot
            val compressedDeckBounds = composeTestRule.onNodeWithTag("radio_transport_deck")
                .fetchSemanticsNode().boundsInRoot
            val compressedPrimaryRowBounds = composeTestRule.onNodeWithTag("radio_transport_primary_row")
                .fetchSemanticsNode().boundsInRoot
            val compressedSecondaryRowBounds = composeTestRule.onNodeWithTag("radio_transport_secondary_row")
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "The lower radio action row must remain below the seek/play row in the compressed viewport for $palette",
                compressedSecondaryRowBounds.top >= compressedPrimaryRowBounds.bottom
            )
            assertTrue(
                "The complete two-row deck must remain within the alert-reduced card and content viewport for $palette",
                compressedDeckBounds.top >= compressedTunerBounds.top - 1f &&
                    compressedDeckBounds.bottom <= compressedTunerBounds.bottom + 1f &&
                    compressedDeckBounds.top >= contentBounds.top - 1f &&
                    compressedDeckBounds.bottom <= contentBounds.bottom + 1f &&
                    compressedDeckBounds.bottom <= viewportBounds.bottom + 1f
            )
            listOf("save" to "radio_save_favorite_button", "search" to "radio_aps_scan_button").forEach { (label, tag) ->
                val bounds = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertTrue(
                    "$label action must stay inside the compressed tuner card and measured viewport for $palette",
                    bounds.left >= compressedTunerBounds.left - 1f &&
                        bounds.right <= compressedTunerBounds.right + 1f &&
                        bounds.top >= compressedTunerBounds.top - 1f &&
                        bounds.bottom <= compressedTunerBounds.bottom + 1f &&
                        bounds.bottom <= contentBounds.bottom + 1f &&
                        bounds.bottom <= viewportBounds.bottom + 1f
                )
                assertTrue(
                    "$label action must remain on the right of the saved-stations panel for $palette",
                    bounds.center.x > compressedFavoritesBounds.center.x
                )
                assertTrue(
                    "$label action must remain entirely in the second row of the framed deck for $palette",
                    bounds.top >= compressedSecondaryRowBounds.top - 1f &&
                        bounds.bottom <= compressedSecondaryRowBounds.bottom + 1f
                )
                assertTrue(
                    "$label action must retain a compact touch target in the notification-compressed viewport for $palette",
                    bounds.height >= with(composeTestRule.density) { 29.dp.toPx() }
                )
            }
            val compressedStationBounds = composeTestRule.onNodeWithTag("radio_station_name")
                .fetchSemanticsNode().boundsInRoot
            val compressedSignalBounds = composeTestRule.onNodeWithTag("radio_signal_level")
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Station metadata must stay inside the alert-reduced tuner card for $palette",
                compressedStationBounds.top >= compressedTunerBounds.top - 1f &&
                    compressedStationBounds.bottom <= compressedTunerBounds.bottom + 1f
            )
            assertTrue(
                "Signal readout must stay inside the alert-reduced tuner card for $palette",
                compressedSignalBounds.top >= compressedTunerBounds.top - 1f &&
                    compressedSignalBounds.bottom <= compressedTunerBounds.bottom + 1f
            )
            val compressedRadioDeck = composeTestRule.onNodeWithTag("radio_transport_deck")
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Radio transport strip must remain tappable with the global alert visible for $palette",
                compressedRadioDeck.height >= with(composeTestRule.density) { 41.dp.toPx() }
            )
            composeTestRule.onNodeWithTag("radio_tuning_scroll_viewport").assertIsDisplayed()
            // The adjustment panel may need to scroll in the tighter alert viewport, but
            // the action deck must remain pinned and fully visible while its last control is reached.
            composeTestRule.onNodeWithTag("radio_tune_increase_button")
                .performScrollTo()
                .assertIsDisplayed()
            val deckAfterTuningScroll = composeTestRule.onNodeWithTag("radio_transport_deck")
                .fetchSemanticsNode().boundsInRoot
            assertEquals(
                "Scrolling the tuning controls must not move the pinned radio action deck for $palette",
                compressedDeckBounds.bottom,
                deckAfterTuningScroll.bottom,
                1f
            )
            composeTestRule.onNodeWithTag("radio_save_favorite_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("radio_aps_scan_button").assertIsDisplayed()

            val usbTracks = listOf(
                com.example.model.UsbTrackItem(
                    99L,
                    "/usb/Music/one.mp3",
                    "one.mp3",
                    "/usb/Music",
                    "USB test song",
                    "Artist",
                    "Album"
                )
            )
            val usbActions = mutableListOf<String>()
            renderMediaHub(
                settings = settings,
                viewportHeight = 240.dp,
                usbQueueActions = usbActions,
                mediaStateOverride = MediaState(
                    activeSource = MediaSourceType.RADIO,
                    isPlaying = true,
                    title = "Radio title must stay outside USB",
                    usbMounted = true,
                    usbLocalLibraryReady = true,
                    usbLocalTracks = usbTracks,
                    updatedAtMs = 3L
                )
            )
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("media_tab_usb").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("usb_file_browser_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("usb_player_panel").assertIsDisplayed()

            val usbViewport = composeTestRule.onNodeWithTag("media_hub_test_viewport")
                .fetchSemanticsNode().boundsInRoot
            val usbContent = composeTestRule.onNodeWithTag("media_content_viewport")
                .fetchSemanticsNode().boundsInRoot
            val browser = composeTestRule.onNodeWithTag("usb_file_browser_panel")
                .fetchSemanticsNode().boundsInRoot
            val player = composeTestRule.onNodeWithTag("usb_player_panel")
                .fetchSemanticsNode().boundsInRoot

            fun assertUsbControlInside(tag: String, panel: androidx.compose.ui.geometry.Rect) {
                val bounds = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertTrue(
                    "$tag must remain inside its USB card and the alert-compressed viewport for $palette: $bounds",
                    bounds.width > 0f && bounds.height > 0f &&
                        bounds.left >= panel.left - 1f && bounds.right <= panel.right + 1f &&
                        bounds.top >= panel.top - 1f && bounds.bottom <= panel.bottom + 1f &&
                        bounds.left >= usbContent.left - 1f && bounds.right <= usbContent.right + 1f &&
                        bounds.top >= usbContent.top - 1f && bounds.bottom <= usbContent.bottom + 1f &&
                        bounds.bottom <= usbViewport.bottom + 1f
                )
            }

            listOf(
                "usb_search_field",
                "usb_folder_filters",
                "usb_folder_actions",
                "usb_refresh_library_button",
                "usb_track_list",
                "usb_play_all_button"
            ).forEach { assertUsbControlInside(it, browser) }
            listOf(
                "usb_open_factory_button",
                "usb_queue_mode",
                "usb_track_summary",
                "usb_play_pause_button"
            ).forEach { assertUsbControlInside(it, player) }

            composeTestRule.onNodeWithTag("usb_refresh_library_button").assertIsEnabled()
            composeTestRule.onNodeWithTag("usb_folder_1").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("usb_play_folder_button").assertIsEnabled()
            assertUsbControlInside("usb_play_folder_button", browser)
            composeTestRule.onNodeWithTag("usb_play_folder_button").performClick()
            composeTestRule.onNodeWithTag("usb_play_all_button").assertIsEnabled().performClick()
            composeTestRule.onNodeWithTag("usb_play_pause_button").assertIsNotEnabled()
            assertEquals(
                "Compact USB actions remain callable without routing transport to Radio",
                listOf("folder:/usb/Music", "all"),
                usbActions
            )
            assertTrue(
                "The redundant USB AUDIO subheading must be removed for $palette",
                composeTestRule.onAllNodesWithText("USB AUDIO").fetchSemanticsNodes().isEmpty()
            )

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
            assertVideoCardsBalanced(palette)
        }
    }

    private fun assertVideoCardsBalanced(palette: ThemePalette) {
        val playerHeader = composeTestRule.onNodeWithTag("video_player_header")
            .fetchSemanticsNode().boundsInRoot
        val galleryHeader = composeTestRule.onNodeWithTag("video_gallery_header")
            .fetchSemanticsNode().boundsInRoot
        val playerTitle = composeTestRule.onNodeWithTag("video_player_title")
            .fetchSemanticsNode().boundsInRoot
        val galleryTitle = composeTestRule.onNodeWithTag("video_gallery_title")
            .fetchSemanticsNode().boundsInRoot
        val playerStatus = composeTestRule.onNodeWithTag("video_player_status_slot")
            .fetchSemanticsNode().boundsInRoot
        val galleryStatus = composeTestRule.onNodeWithTag("video_gallery_status_slot")
            .fetchSemanticsNode().boundsInRoot
        val playerStatusBadge = composeTestRule.onNodeWithTag("video_player_status_badge")
            .fetchSemanticsNode().boundsInRoot
        val galleryStatusBadge = composeTestRule.onNodeWithTag("video_gallery_status_badge")
            .fetchSemanticsNode().boundsInRoot
        val playerStatusLabel = composeTestRule.onNodeWithTag("video_player_status_label")
            .fetchSemanticsNode().boundsInRoot
        val galleryStatusLabel = composeTestRule.onNodeWithTag("video_gallery_status_label")
            .fetchSemanticsNode().boundsInRoot
        val playerButton = composeTestRule.onNodeWithTag("video_factory_button")
            .fetchSemanticsNode().boundsInRoot
        val galleryButton = composeTestRule.onNodeWithTag("picture_factory_button")
            .fetchSemanticsNode().boundsInRoot
        val playerCard = composeTestRule.onNodeWithTag("video_player_panel")
            .fetchSemanticsNode().boundsInRoot
        val galleryCard = composeTestRule.onNodeWithTag("video_gallery_panel")
            .fetchSemanticsNode().boundsInRoot

        assertEquals("Video and gallery headers must start at the same height for $palette", playerHeader.top, galleryHeader.top, 1f)
        assertEquals("Video and gallery header heights must match for $palette", playerHeader.height, galleryHeader.height, 1f)
        assertEquals("Video and gallery titles must align vertically for $palette", playerTitle.top, galleryTitle.top, 1f)
        assertEquals("Video and gallery title heights must match for $palette", playerTitle.height, galleryTitle.height, 1f)
        assertEquals("Status slots must align for $palette", playerStatus.top, galleryStatus.top, 1f)
        assertEquals("Status slot heights must match for $palette", playerStatus.height, galleryStatus.height, 1f)
        assertEquals("Video status text must be centered horizontally inside its own badge for $palette", (playerStatusBadge.left + playerStatusBadge.right) / 2f, (playerStatusLabel.left + playerStatusLabel.right) / 2f, 1f)
        assertEquals("Video status text must be centered vertically inside its own badge for $palette", (playerStatusBadge.top + playerStatusBadge.bottom) / 2f, (playerStatusLabel.top + playerStatusLabel.bottom) / 2f, 1f)
        assertEquals("Gallery status text must be centered horizontally inside its own badge for $palette", (galleryStatusBadge.left + galleryStatusBadge.right) / 2f, (galleryStatusLabel.left + galleryStatusLabel.right) / 2f, 1f)
        assertEquals("Gallery status text must be centered vertically inside its own badge for $palette", (galleryStatusBadge.top + galleryStatusBadge.bottom) / 2f, (galleryStatusLabel.top + galleryStatusLabel.bottom) / 2f, 1f)
        val badgeMaxExtraPaddingPx = with(composeTestRule.density) { 32.dp.toPx() }
        assertTrue(
            "Video status badge must fit snugly around its label instead of stretching wide for $palette",
            playerStatusBadge.width - playerStatusLabel.width <= badgeMaxExtraPaddingPx
        )
        assertTrue(
            "Gallery status badge must fit snugly around its label instead of stretching wide for $palette",
            galleryStatusBadge.width - galleryStatusLabel.width <= badgeMaxExtraPaddingPx
        )
        assertTrue("Video status badge must remain inside its status slot for $palette", playerStatusBadge.left >= playerStatus.left - 1f && playerStatusBadge.right <= playerStatus.right + 1f)
        assertTrue("Gallery status badge must remain inside its status slot for $palette", galleryStatusBadge.left >= galleryStatus.left - 1f && galleryStatusBadge.right <= galleryStatus.right + 1f)
        assertEquals("Open-player and open-gallery buttons must align for $palette", playerButton.top, galleryButton.top, 1f)
        assertEquals("Open-player and open-gallery button heights must match for $palette", playerButton.height, galleryButton.height, 1f)
        assertEquals("Open-player and open-gallery button widths must match for $palette", playerButton.width, galleryButton.width, 1f)
        assertEquals("Video and gallery cards must have matching widths for $palette", playerCard.width, galleryCard.width, 1f)
        assertTrue("Player button must remain inside its card for $palette", playerButton.left >= playerCard.left && playerButton.right <= playerCard.right && playerButton.bottom <= playerCard.bottom + 1f)
        assertTrue("Gallery button must remain inside its card for $palette", galleryButton.left >= galleryCard.left && galleryButton.right <= galleryCard.right && galleryButton.bottom <= galleryCard.bottom + 1f)
    }

    @Test
    fun redesignedAudioControlsStayPinnedCompactAndModeAwareAcrossThemes() {
        palettes.forEach { palette ->
            val appliedPresets = mutableListOf<AudioEqPreset>()
            val audioWrites = mutableListOf<Pair<String, Int>>()
            val initialAudioState = McuAudioSettings(isMcuReachable = true)
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette,
                autoDetectMediaSource = false,
                preferredMediaSource = MediaSourceType.RADIO,
                audioEqPreset = AudioEqPreset.STANDARD
            )
            renderMediaHub(
                settings = settings,
                viewportHeight = 252.dp,
                audioPresets = appliedPresets,
                audioState = initialAudioState,
                audioWrites = audioWrites
            )
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("media_audio_open_button").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("media_audio_toolbar").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_audio_back_button").assertIsDisplayed()
            val viewportBounds = composeTestRule.onNodeWithTag("media_hub_test_viewport")
                .fetchSemanticsNode().boundsInRoot
            val toolbarBounds = composeTestRule.onNodeWithTag("media_audio_toolbar")
                .fetchSemanticsNode().boundsInRoot
            assertTrue("Audio toolbar must remain inside the compressed route viewport for $palette", toolbarBounds.top >= viewportBounds.top && toolbarBounds.bottom <= viewportBounds.bottom)
            composeTestRule.onNodeWithTag("audio_master_volume_card").assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_master_volume_title").assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_master_volume_value").assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_master_mute_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_master_volume_control_row").assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_master_volume_down").assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_master_volume_slider").assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_master_volume_up").assertIsDisplayed()

            composeTestRule.onNodeWithTag("audio_master_mute_button").performClick()
            composeTestRule.onNodeWithTag("audio_master_volume_down").performClick()
            composeTestRule.onNodeWithTag("audio_master_volume_up").performClick()
            assertEquals(
                "Mute, volume-down and volume-up must retain their established MCU keys for $palette",
                listOf("SYS_MUTE" to 1, "SYS_VOL" to 9, "SYS_VOL" to 10),
                audioWrites.takeLast(3)
            )

            val backBounds = composeTestRule.onNodeWithTag("media_audio_back_button")
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "The back action must preserve a 48dp physical touch target for $palette; measured=$backBounds",
                backBounds.width >= with(composeTestRule.density) { 48.dp.toPx() } - 1f &&
                    backBounds.height >= with(composeTestRule.density) { 48.dp.toPx() } - 1f
            )

            val volumeBounds = composeTestRule.onNodeWithTag("audio_master_volume_card")
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "The single-row master-volume card should be compact for $palette",
                volumeBounds.height <= with(composeTestRule.density) { 90.dp.toPx() }
            )
            val masterRowBounds = composeTestRule.onNodeWithTag("audio_master_volume_control_row")
                .fetchSemanticsNode().boundsInRoot
            val titleBounds = composeTestRule.onNodeWithTag("audio_master_volume_title")
                .fetchSemanticsNode().boundsInRoot
            val valueBounds = composeTestRule.onNodeWithTag("audio_master_volume_value")
                .fetchSemanticsNode().boundsInRoot
            val muteBounds = composeTestRule.onNodeWithTag("audio_master_mute_button")
                .fetchSemanticsNode().boundsInRoot
            val volumeDownBounds = composeTestRule.onNodeWithTag("audio_master_volume_down")
                .fetchSemanticsNode().boundsInRoot
            val volumeUpBounds = composeTestRule.onNodeWithTag("audio_master_volume_up")
                .fetchSemanticsNode().boundsInRoot
            val sliderBounds = composeTestRule.onNodeWithTag("audio_master_volume_slider")
                .fetchSemanticsNode().boundsInRoot
            val minimumHorizontalInset = with(composeTestRule.density) { 12.dp.toPx() }
            val minimumPlusValueGap = with(composeTestRule.density) { 10.dp.toPx() }
            val minimumMuteValueGap = with(composeTestRule.density) { 12.dp.toPx() }
            assertTrue("Master volume title must remain on the far right in Arabic RTL for $palette", titleBounds.center.x > volumeDownBounds.center.x)
            assertTrue("The minus button must precede the slider in Arabic RTL for $palette", volumeDownBounds.center.x > sliderBounds.center.x)
            assertTrue("The slider must precede the plus button in Arabic RTL for $palette", sliderBounds.center.x > volumeUpBounds.center.x)
            assertTrue("The plus button must be separated from the value pill for $palette", volumeUpBounds.left - valueBounds.right >= minimumPlusValueGap)
            assertTrue("The value must sit between the plus and mute controls for $palette", valueBounds.center.x > muteBounds.center.x)
            assertTrue(
                "Mute must have at least 12 host dp of clear space from the numeric value frame for $palette; actual=${valueBounds.left - muteBounds.right}px",
                valueBounds.left - muteBounds.right >= minimumMuteValueGap
            )
            assertTrue(
                "Master volume title must have breathing room from the right card edge for $palette",
                volumeBounds.right - titleBounds.right >= minimumHorizontalInset
            )
            assertTrue(
                "Mute button must have breathing room from the left card edge for $palette",
                muteBounds.left - volumeBounds.left >= minimumHorizontalInset
            )
            val rowCenterY = masterRowBounds.center.y
            listOf(
                "title" to titleBounds,
                "minus" to volumeDownBounds,
                "slider" to sliderBounds,
                "plus" to volumeUpBounds,
                "value" to valueBounds,
                "mute" to muteBounds
            ).forEach { (control, bounds) ->
                assertTrue(
                    "The $control control must share the single master-volume row vertically for $palette",
                    kotlin.math.abs(bounds.center.y - rowCenterY) <= 2f
                )
            }
            assertTrue(
                "The compact slider must remain useful while no longer spanning almost the whole card for $palette",
                sliderBounds.width >= with(composeTestRule.density) { 150.dp.toPx() } &&
                    sliderBounds.width <= masterRowBounds.width * 0.75f
            )

            assertTagAbsent("audio_equalizer_card")
            assertTagAbsent("audio_balance_slider")
            assertTagAbsent("audio_fade_slider")
            composeTestRule.onNodeWithTag("audio_eq_preset_CUSTOM").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertEquals(AudioEqPreset.CUSTOM, appliedPresets.last())
            composeTestRule.onNodeWithTag("audio_equalizer_card").performScrollTo().assertIsDisplayed()

            composeTestRule.onNodeWithTag("audio_eq_preset_ROCK").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_eq_preset_CLASSICAL").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_eq_preset_JAZZ").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertEquals(AudioEqPreset.JAZZ, appliedPresets.last())
            assertTagAbsent("audio_equalizer_card")

            composeTestRule.onNodeWithTag("settings_section_audio-spatial").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("audio_balance_slider").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_fade_slider").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("settings_section_audio-spatial").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            assertTagAbsent("audio_balance_slider")
            assertTagAbsent("audio_fade_slider")

            composeTestRule.onNodeWithTag("audio_master_volume_card").performScrollTo()
            val pinnedToolbarBeforeScroll = composeTestRule.onNodeWithTag("media_audio_toolbar")
                .fetchSemanticsNode().boundsInRoot
            val masterCardTopBeforeScroll = composeTestRule.onNodeWithTag("audio_master_volume_card")
                .fetchSemanticsNode().boundsInRoot.top
            composeTestRule.onNodeWithTag("audio_advanced_toggle").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("audio_touch_beep_switch").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_audio_toolbar").assertIsDisplayed()
            composeTestRule.onNodeWithTag("media_audio_back_button").assertIsDisplayed()
            val pinnedToolbarAfterScroll = composeTestRule.onNodeWithTag("media_audio_toolbar")
                .fetchSemanticsNode().boundsInRoot
            assertEquals(
                "Audio title/back toolbar must remain fixed while the settings body scrolls for $palette",
                pinnedToolbarBeforeScroll.top,
                pinnedToolbarAfterScroll.top,
                1f
            )
            assertEquals(
                "Pinned toolbar height must not change while scrolling for $palette",
                pinnedToolbarBeforeScroll.height,
                pinnedToolbarAfterScroll.height,
                1f
            )
            val masterCardTopAfterScroll = composeTestRule.onNodeWithTag("audio_master_volume_card")
                .fetchSemanticsNode().boundsInRoot.top
            assertTrue(
                "The audio body must actually scroll beneath the fixed toolbar for $palette",
                masterCardTopAfterScroll < masterCardTopBeforeScroll
            )
            composeTestRule.onNodeWithTag("audio_enhancements_card").performScrollTo().assertIsDisplayed()
            val enhancementBounds = composeTestRule.onNodeWithTag("audio_enhancements_card")
                .fetchSemanticsNode().boundsInRoot
            composeTestRule.onNodeWithTag("audio_enhancements_header").assertIsDisplayed()
            composeTestRule.onNodeWithTag("audio_enhancements_title").assertIsDisplayed()
            assertTrue(
                "The intended Sound Enhancements section heading must remain visible for $palette",
                composeTestRule.onAllNodesWithText("تحسينات الصوت").fetchSemanticsNodes().isNotEmpty()
            )
            assertTrue(
                "The enhancement card must stay compact after restoring only its heading for $palette",
                enhancementBounds.height <= with(composeTestRule.density) { 100.dp.toPx() }
            )
            assertTrue(
                "The separate, empty Loudness title must remain absent",
                composeTestRule.onAllNodesWithText("خاصية Loudness").fetchSemanticsNodes().isEmpty()
            )
            val loudnessRowBounds = composeTestRule.onNodeWithTag(
                "audio_loudness_row",
                useUnmergedTree = true
            ).fetchSemanticsNode().boundsInRoot
            val loudnessSubtitleBounds = composeTestRule.onNodeWithText(
                "يعوّض انخفاض الجهير تلقائياً عند خفض مستوى الصوت.",
                useUnmergedTree = true
            ).fetchSemanticsNode().boundsInRoot
            val enhancementTitleBounds = composeTestRule.onNodeWithTag("audio_enhancements_title")
                .fetchSemanticsNode().boundsInRoot
            val textStartTolerance = with(composeTestRule.density) { 2.dp.toPx() }
            assertTrue(
                "In Arabic RTL, the Loudness description must start directly beneath the section title text, not beneath its leading icon; title=$enhancementTitleBounds, subtitle=$loudnessSubtitleBounds",
                kotlin.math.abs(enhancementTitleBounds.right - loudnessSubtitleBounds.right) <= textStartTolerance
            )
            assertTrue(
                "With its blank label omitted, the Loudness subtitle must be vertically centered in the switch row for $palette",
                kotlin.math.abs(loudnessSubtitleBounds.center.y - loudnessRowBounds.center.y) <= 2f
            )
            composeTestRule.onNodeWithTag("audio_loudness_switch").assertIsDisplayed().performClick()
            assertEquals(
                "Removing the Loudness title must not change its SYS_LOUD control path",
                "SYS_LOUD" to if (initialAudioState.isLoudness) 0 else 1,
                audioWrites.last()
            )

            composeTestRule.onNodeWithTag("media_audio_back_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("media_source_toolbar").assertIsDisplayed()
        }
    }


}
