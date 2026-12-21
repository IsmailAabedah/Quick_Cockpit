package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.ThemePalette
import com.example.ui.components.MediaCard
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
class MediaCardPhoneMirrorActionTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    @Test
    fun phoneChipLaunchesScreenMirroringWithoutSelectingPhoneAudioSourceAcrossThemes() {
        // MediaCard has a continuous cover-art transition. Keep Compose's clock paused
        // during semantics actions, then dispose the card before restoring auto-advance.
        composeTestRule.mainClock.autoAdvance = false
        try {
            palettes.forEach { palette ->
                val launchedMirrorActions = mutableListOf<Int>()
                val selectedSources = mutableListOf<MediaSourceType>()
                val settings = LauncherSettings(
                    language = AppLanguage.AR,
                    palette = palette
                )

                composeTestRule.activity.setContent {
                    QuickCockpitTheme(settings = settings) {
                        Box(modifier = Modifier.size(width = 400.dp, height = 220.dp)) {
                            MediaCard(
                                mediaState = MediaState(activeSource = MediaSourceType.RADIO),
                                strings = LocalizedStrings.get(AppLanguage.AR),
                                onSelectSource = { selectedSources += it },
                                onPlayPause = {},
                                onNext = {},
                                onPrev = {},
                                onOpenFactory = {},
                                onLaunchPhoneLink = { launchedMirrorActions += 7 },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
                composeTestRule.mainClock.advanceTimeBy(16L)
                composeTestRule.onNodeWithText("انعكاس الهاتف").assertIsDisplayed()
                val mirrorChipBounds = composeTestRule.onNodeWithTag("media_source_phone_link")
                    .fetchSemanticsNode().boundsInRoot
                val mirrorLabelBounds = composeTestRule.onNodeWithText("انعكاس الهاتف")
                    .fetchSemanticsNode().boundsInRoot
                assertTrue(
                    "The complete Arabic mirroring label must fit inside its chip for $palette",
                    mirrorLabelBounds.left >= mirrorChipBounds.left - 1f &&
                        mirrorLabelBounds.right <= mirrorChipBounds.right + 1f
                )
                composeTestRule.onNodeWithTag("media_source_phone_link").performClick()

                assertEquals(
                    "The phone chip must launch the existing EasyConnected screen-mirroring flow for $palette",
                    listOf(7),
                    launchedMirrorActions
                )
                assertTrue(
                    "Launching screen mirroring must not change the active media source for $palette",
                    selectedSources.isEmpty()
                )

                composeTestRule.onNodeWithTag("media_source_radio").performClick()
                assertEquals(
                    "Ordinary source chips must retain their media-source callback for $palette",
                    listOf(MediaSourceType.RADIO),
                    selectedSources
                )
            }
        } finally {
            // Remove the infinitely animated card before allowing the test rule to idle.
            composeTestRule.activity.setContent { }
            composeTestRule.mainClock.advanceTimeBy(16L)
            composeTestRule.mainClock.autoAdvance = true
            composeTestRule.waitForIdle()
        }
    }
}
