package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.media.PhoneProbeSummary
import com.example.media.PhoneDataStatus
import com.example.model.AppLanguage
import com.example.model.BluetoothConnectionStatus
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.ui.components.CockpitPageViewport
import com.example.ui.screens.PhoneScreen
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
class PhoneScreenImeViewportTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun focusedContactsSearchKeepsItsFrameAnchoredDuringImeResize() {
        val settings = LauncherSettings(
            language = AppLanguage.AR,
            palette = ThemePalette.MIDNIGHT_LUXURY
        )
        val probe = PhoneProbeSummary(
            phoneConnected = false,
            connectionStatus = BluetoothConnectionStatus.DISCONNECTED,
            phoneAddressAvailable = false,
            contactsStatus = PhoneDataStatus.DISCONNECTED,
            callLogStatus = PhoneDataStatus.DISCONNECTED
        )
        var imeVisible by mutableStateOf(false)
        var hidePlatformKeyboard by mutableStateOf<(() -> Unit)?>(null)

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                val keyboardController = LocalSoftwareKeyboardController.current
                SideEffect {
                    hidePlatformKeyboard = { keyboardController?.hide() }
                }
                BoxWithConstraints(
                    Modifier.width(634.dp).fillMaxHeight()
                ) {
                    val simulatedImeHeight = 150.dp
                    val resizedViewportHeight = if (imeVisible) {
                        (maxHeight - simulatedImeHeight).coerceAtLeast(120.dp)
                    } else {
                        maxHeight
                    }
                    Box(
                        Modifier.fillMaxWidth().height(resizedViewportHeight)
                    ) {
                        CockpitPageViewport(
                            modifier = Modifier.fillMaxSize(),
                            preserveLayoutMetricsDuringIme = true,
                            imeBottomInsetOverride = if (imeVisible) simulatedImeHeight else 0.dp
                        ) {
                            PhoneScreen(
                                probeSummary = probe,
                                favorites = emptyList(),
                                settings = settings,
                                directControlAvailable = false,
                                directControlProbeComplete = false,
                                replaceLeadingPlusWith00 = false,
                                onPlusModeChange = {},
                                onOpenFactoryBtSettings = {},
                                onLaunchPhoneLink = {},
                                onDialNumber = { _, _ -> },
                                onCallCommand = {},
                                onAddFavorite = { _, _ -> },
                                onUpdateFavorite = { _, _, _ -> },
                                onDeleteFavorite = {},
                                onRefreshPhoneData = {},
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val search = composeTestRule.onNodeWithTag("phone_contacts_search")
        search.assertIsDisplayed()
        search.performClick()
        search.assertIsFocused()

        // Keep focus but dismiss Robolectric's own software keyboard. The height
        // change below is the one controlled IME-resize simulation, not a second
        // platform-window resize layered on top of it.
        composeTestRule.runOnIdle {
            hidePlatformKeyboard?.invoke()
        }
        composeTestRule.waitForIdle()
        search.assertIsFocused()

        val initialScreen = composeTestRule.onNodeWithTag("phone_screen_content")
            .fetchSemanticsNode().boundsInRoot
        val initialToolbar = composeTestRule.onNodeWithTag("phone_toolbar_panel")
            .fetchSemanticsNode().boundsInRoot
        val initialDialPanel = composeTestRule.onNodeWithTag("phone_dialpad_panel", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val initialLibraryPanel = composeTestRule.onNodeWithTag("phone_library_panel")
            .fetchSemanticsNode().boundsInRoot
        val initialTabs = composeTestRule.onNodeWithTag("phone_library_tabs_row")
            .fetchSemanticsNode().boundsInRoot
        val initialSearch = search.fetchSemanticsNode().boundsInRoot
        val initialResults = composeTestRule.onNodeWithTag(
            "phone_library_results_viewport",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot

        // Simulate adjustResize contracting the real viewport while the focused field
        // remains in the same Compose subtree. The explicit inset makes the test
        // deterministic on both API 25 and a modern platform.
        composeTestRule.runOnIdle {
            imeVisible = true
        }
        composeTestRule.waitForIdle()

        search.assertIsDisplayed()
        search.assertIsFocused()
        search.performTextInput("Amir")
        search.assertTextContains("Amir")

        val reducedScreen = composeTestRule.onNodeWithTag("phone_screen_content")
            .fetchSemanticsNode().boundsInRoot
        val resizedToolbar = composeTestRule.onNodeWithTag("phone_toolbar_panel")
            .fetchSemanticsNode().boundsInRoot
        val resizedDialPanel = composeTestRule.onNodeWithTag(
            "phone_dialpad_panel",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val resizedLibraryPanel = composeTestRule.onNodeWithTag("phone_library_panel")
            .fetchSemanticsNode().boundsInRoot
        val resizedTabs = composeTestRule.onNodeWithTag("phone_library_tabs_row")
            .fetchSemanticsNode().boundsInRoot
        val resizedSearch = search.fetchSemanticsNode().boundsInRoot
        val resizedResults = composeTestRule.onNodeWithTag(
            "phone_library_results_viewport",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot

        assertTrue(
            "The measured Phone viewport must contract by the simulated IME height",
            initialScreen.height - reducedScreen.height > 100f
        )
        assertTrue(
            "The root toolbar must not move or change size with the IME; initial=$initialToolbar resized=$resizedToolbar",
            kotlin.math.abs(initialToolbar.top - resizedToolbar.top) <= 1f &&
                kotlin.math.abs(initialToolbar.height - resizedToolbar.height) <= 1f
        )
        assertTrue(
            "Both content panels must remain anchored below the toolbar",
            kotlin.math.abs(initialDialPanel.top - resizedDialPanel.top) <= 1f &&
                kotlin.math.abs(initialLibraryPanel.top - resizedLibraryPanel.top) <= 1f
        )
        assertTrue(
            "Both panels must adapt their available body height without moving their top edge",
            initialDialPanel.height - resizedDialPanel.height > 100f &&
                initialLibraryPanel.height - resizedLibraryPanel.height > 100f
        )
        assertTrue(
            "The library tabs must keep their original position and height",
            kotlin.math.abs(initialTabs.top - resizedTabs.top) <= 1f &&
                kotlin.math.abs(initialTabs.height - resizedTabs.height) <= 1f
        )
        assertTrue(
            "The Contacts search frame must keep its original position and height",
            kotlin.math.abs(initialSearch.top - resizedSearch.top) <= 1f &&
                kotlin.math.abs(initialSearch.height - resizedSearch.height) <= 1f
        )
        assertTrue(
            "The library results viewport must use the reduced height without shifting the fixed search controls",
            resizedResults.height < initialResults.height - 40f &&
                kotlin.math.abs(initialResults.top - resizedResults.top) <= 1f &&
                resizedResults.bottom <= resizedLibraryPanel.bottom + 1f
        )
    }
}
