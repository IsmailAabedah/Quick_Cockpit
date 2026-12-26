package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.ThemePalette
import com.example.ui.components.MediaCard
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class MediaCardUsbHomePresentationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    @Test
    fun usbArtistIsHiddenAndLiveStatusOccupiesTheFullSecondRowAcrossThemesAndSizes() {
        composeTestRule.mainClock.autoAdvance = false
        try {
            palettes.forEach { palette ->
                listOf(300.dp to 180.dp, 180.dp to 130.dp).forEach { (width, height) ->
                    val settings = LauncherSettings(
                        language = AppLanguage.AR,
                        palette = palette
                    )
                    renderCard(
                        settings = settings,
                        mediaState = MediaState(
                            activeSource = MediaSourceType.USB_MUSIC,
                            isPlaying = true,
                            title = "أغنية الاختبار",
                            artist = "أم كلثوم",
                            usbMounted = true
                        ),
                        width = width,
                        height = height
                    )

                    composeTestRule.onNodeWithTag("media_card_title").assertIsDisplayed()
                    composeTestRule.onNodeWithTag("media_usb_status")
                        .assertIsDisplayed()
                        .assertTextEquals(LocalizedStrings.get(AppLanguage.AR).liveBadge)
                    assertArtistIsHidden()

                    val titleBounds = composeTestRule.onNodeWithTag("media_card_title")
                        .fetchSemanticsNode().boundsInRoot
                    val statusBounds = composeTestRule.onNodeWithTag("media_usb_status")
                        .fetchSemanticsNode().boundsInRoot
                    val metadataBounds = composeTestRule.onNodeWithTag("media_card_metadata")
                        .fetchSemanticsNode().boundsInRoot

                    assertTrue(
                        "USB playback status must be placed directly below the track title for $palette at $width x $height",
                        statusBounds.top >= titleBounds.bottom - 1f
                    )
                    assertTrue(
                        "USB playback status must use the full metadata-column width for $palette at $width x $height",
                        abs(statusBounds.width - metadataBounds.width) <= 1f
                    )
                }
            }
        } finally {
            disposeCardAndRestoreClock()
        }
    }

    @Test
    fun pausedAndUnavailableUsbStatesReplaceArtistMetadataInArabicEnglishAndPersian() {
        composeTestRule.mainClock.autoAdvance = false
        try {
            listOf(AppLanguage.AR, AppLanguage.EN, AppLanguage.FA).forEach { language ->
                val strings = LocalizedStrings.get(language)
                val settings = LauncherSettings(
                    language = language,
                    palette = ThemePalette.MIDNIGHT_LUXURY
                )
                renderCard(
                    settings = settings,
                    mediaState = MediaState(
                        activeSource = MediaSourceType.USB_MUSIC,
                        isPlaying = false,
                        title = "USB track",
                        artist = "أم كلثوم",
                        usbMounted = true
                    )
                )
                composeTestRule.onNodeWithTag("media_usb_status")
                    .assertIsDisplayed()
                    .assertTextEquals(strings.mediaNotPlaying)
                assertArtistIsHidden()

                renderCard(
                    settings = settings,
                    mediaState = MediaState(
                        activeSource = MediaSourceType.USB_MUSIC,
                        isPlaying = false,
                        title = "",
                        artist = "أم كلثوم",
                        usbMounted = false
                    )
                )
                composeTestRule.onNodeWithTag("media_usb_status")
                    .assertIsDisplayed()
                    .assertTextEquals(strings.unavailable)
                assertArtistIsHidden()
            }
        } finally {
            disposeCardAndRestoreClock()
        }
    }

    @Test
    fun bluetoothPausedFallbackShowsNotPlayingInsteadOfAStaleLiveBadge() {
        composeTestRule.mainClock.autoAdvance = false
        try {
            val strings = LocalizedStrings.get(AppLanguage.AR)
            renderCard(
                settings = LauncherSettings(language = AppLanguage.AR),
                mediaState = MediaState(
                    activeSource = MediaSourceType.BLUETOOTH_MUSIC,
                    isPlaying = false,
                    btConnected = true,
                    btPlaybackStateKnown = true,
                    btPlaybackStateAssumed = true
                )
            )

            composeTestRule.onNodeWithText("≈ " + strings.mediaNotPlaying).assertIsDisplayed()
            assertTrue(
                "A paused Bluetooth observation must not leave the live badge visible",
                composeTestRule.onAllNodesWithText(strings.liveBadge).fetchSemanticsNodes().isEmpty()
            )
            assertNoUsbStatusNode()
        } finally {
            disposeCardAndRestoreClock()
        }
    }

    @Test
    fun bluetoothArtistAndPlaybackBadgeRemainUnchanged() {
        composeTestRule.mainClock.autoAdvance = false
        try {
            val strings = LocalizedStrings.get(AppLanguage.AR)
            renderCard(
                settings = LauncherSettings(language = AppLanguage.AR),
                mediaState = MediaState(
                    activeSource = MediaSourceType.BLUETOOTH_MUSIC,
                    isPlaying = true,
                    title = "Bluetooth track",
                    artist = "أم كلثوم",
                    btConnected = true
                )
            )

            composeTestRule.onNodeWithText("أم كلثوم").assertIsDisplayed()
            composeTestRule.onNodeWithText(strings.liveBadge).assertIsDisplayed()
            assertNoUsbStatusNode()
        } finally {
            disposeCardAndRestoreClock()
        }
    }

    private fun assertArtistIsHidden() {
        assertTrue(
            "USB artist metadata must not be visible in the home media card",
            composeTestRule.onAllNodesWithText("أم كلثوم").fetchSemanticsNodes().isEmpty()
        )
    }

    private fun assertNoUsbStatusNode() {
        assertTrue(
            "Non-USB sources must not expose the home USB playback-status node",
            composeTestRule.onAllNodesWithTag("media_usb_status").fetchSemanticsNodes().isEmpty()
        )
    }

    private fun renderCard(
        settings: LauncherSettings,
        mediaState: MediaState,
        width: Dp = 300.dp,
        height: Dp = 180.dp
    ) {
        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                Box(modifier = Modifier.size(width = width, height = height)) {
                    MediaCard(
                        mediaState = mediaState,
                        strings = LocalizedStrings.get(settings.language),
                        onSelectSource = {},
                        onPlayPause = {},
                        onNext = {},
                        onPrev = {},
                        onOpenFactory = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(16L)
    }

    private fun disposeCardAndRestoreClock() {
        composeTestRule.activity.setContent { }
        composeTestRule.mainClock.advanceTimeBy(16L)
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
    }
}
