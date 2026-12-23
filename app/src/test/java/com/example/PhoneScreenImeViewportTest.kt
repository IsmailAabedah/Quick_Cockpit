package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.media.PhoneDataStatus
import com.example.media.PhoneProbeSummary
import com.example.model.AppLanguage
import com.example.model.BluetoothConnectionStatus
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.ui.components.CockpitPageViewport
import com.example.ui.screens.PhoneScreen
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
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
    fun contactsAndHistorySearchStayAboveImeWithoutResizingThePhonePage() {
        val settings = fixtureSettings()
        var imeVisible by mutableStateOf(false)
        var hidePlatformKeyboard by mutableStateOf<(() -> Unit)?>(null)

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                val keyboardController = LocalSoftwareKeyboardController.current
                SideEffect { hidePlatformKeyboard = { keyboardController?.hide() } }
                BoxWithConstraints(Modifier.width(634.dp).fillMaxHeight()) {
                    val imeHeight = 150.dp
                    val visibleHeight = if (imeVisible) {
                        (maxHeight - imeHeight).coerceAtLeast(120.dp)
                    } else {
                        maxHeight
                    }
                    Box(Modifier.fillMaxWidth().height(visibleHeight)) {
                        CockpitPageViewport(
                            modifier = Modifier.fillMaxSize(),
                            preserveLayoutMetricsDuringIme = true,
                            imeBottomInsetOverride = if (imeVisible) imeHeight else 0.dp
                        ) {
                            PhoneScreenFixture(settings)
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val contacts = composeTestRule.onNodeWithTag("phone_contacts_search")
        contacts.assertIsDisplayed()
        contacts.performClick()
        contacts.assertIsFocused()
        composeTestRule.runOnIdle { hidePlatformKeyboard?.invoke() }
        composeTestRule.waitForIdle()
        contacts.assertIsFocused()

        val initialViewport = bounds("phone_screen_viewport")
        val initialToolbar = bounds("phone_toolbar_panel")
        val initialDialpad = bounds("phone_dialpad_panel", useUnmergedTree = true)
        val initialLibrary = bounds("phone_library_panel")
        val initialTabs = bounds("phone_library_tabs_row")
        val initialResults = bounds("phone_library_results_viewport", useUnmergedTree = true)
        val initialSearch = contacts.fetchSemanticsNode().boundsInRoot
        val initialSearchAnchor = bounds("phone_search_anchor")
        assertSameBounds("Contacts search matches its original reserved slot", initialSearchAnchor, initialSearch)

        composeTestRule.runOnIdle { imeVisible = true }
        composeTestRule.waitForIdle()

        contacts.assertIsDisplayed()
        contacts.assertIsFocused()
        contacts.performTextInput("Amir")
        contacts.assertTextContains("Amir")
        contacts.performTextClearance()
        contacts.performTextInput("سراج")
        contacts.assertTextContains("سراج")
        contacts.performTextClearance()
        contacts.performTextInput("دریا")
        contacts.assertTextContains("دریا")

        val resizedViewport = bounds("phone_screen_viewport")
        val resizedToolbar = bounds("phone_toolbar_panel")
        val resizedDialpad = bounds("phone_dialpad_panel", useUnmergedTree = true)
        val resizedLibrary = bounds("phone_library_panel")
        val resizedTabs = bounds("phone_library_tabs_row")
        val resizedResults = bounds("phone_library_results_viewport", useUnmergedTree = true)
        val resizedSearch = contacts.fetchSemanticsNode().boundsInRoot

        assertTrue(
            "The outer Phone viewport must shrink by the simulated keyboard height",
            initialViewport.height - resizedViewport.height > 100f
        )
        assertSameBounds("Phone toolbar", initialToolbar, resizedToolbar)
        assertSameBounds("Dial pad panel", initialDialpad, resizedDialpad)
        assertSameBounds("Contacts/library panel", initialLibrary, resizedLibrary)
        assertSameBounds("Library tabs", initialTabs, resizedTabs)
        assertSameBounds("Library results area", initialResults, resizedResults)
        assertEquals("Search field keeps its original horizontal position", initialSearch.left, resizedSearch.left, 1f)
        assertEquals("Search field keeps its original width", initialSearch.width, resizedSearch.width, 1f)
        assertEquals("Search field keeps its original height", initialSearch.height, resizedSearch.height, 1f)
        assertEquals("Search remains at the physical-left anchor in RTL", initialSearchAnchor.left, resizedSearch.left, 1f)
        assertSearchAboveIme(resizedViewport, resizedSearch)

        // Contacts and History share the same overlay geometry but retain separate queries.
        composeTestRule.onNodeWithTag("phone_tab_history").performClick()
        val history = composeTestRule.onNodeWithTag("phone_history_search")
        history.assertIsDisplayed()
        history.performClick()
        history.assertIsFocused()
        history.performTextInput("Call")
        history.assertTextContains("Call")
        val historyBounds = history.fetchSemanticsNode().boundsInRoot
        assertEquals("History search uses the same horizontal anchor", resizedSearch.left, historyBounds.left, 1f)
        assertEquals("History search uses the same width", resizedSearch.width, historyBounds.width, 1f)
        assertSearchAboveIme(resizedViewport, historyBounds)

        composeTestRule.onNodeWithTag("phone_tab_contacts").performClick()
        val restoredContacts = composeTestRule.onNodeWithTag("phone_contacts_search")
        restoredContacts.assertIsDisplayed()
        restoredContacts.performClick()
        restoredContacts.assertTextContains("دریا")

        composeTestRule.onNodeWithTag("phone_tab_history").performClick()
        val restoredHistory = composeTestRule.onNodeWithTag("phone_history_search")
        restoredHistory.assertIsDisplayed()
        restoredHistory.assertTextContains("Call")
        assertSearchAboveIme(resizedViewport, restoredHistory.fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun searchRemainsBetweenGlobalAlertAndImeWhenAlertAppearsDuringInput() {
        val settings = fixtureSettings()
        var imeVisible by mutableStateOf(false)
        var alertVisible by mutableStateOf(false)
        var hidePlatformKeyboard by mutableStateOf<(() -> Unit)?>(null)

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                val keyboardController = LocalSoftwareKeyboardController.current
                SideEffect { hidePlatformKeyboard = { keyboardController?.hide() } }
                BoxWithConstraints(Modifier.width(634.dp).fillMaxHeight()) {
                    Column(Modifier.fillMaxSize()) {
                        if (alertVisible) {
                            Box(
                                Modifier.fillMaxWidth().height(28.dp)
                                    .testTag("phone_test_vehicle_alert_banner")
                            )
                        }
                        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                            val imeHeight = 130.dp
                            val visibleHeight = if (imeVisible) {
                                (maxHeight - imeHeight).coerceAtLeast(100.dp)
                            } else {
                                maxHeight
                            }
                            Box(
                                Modifier.fillMaxWidth().height(visibleHeight)
                                    .testTag("phone_test_route_viewport")
                            ) {
                                CockpitPageViewport(
                                    modifier = Modifier.fillMaxSize(),
                                    preserveLayoutMetricsDuringIme = true,
                                    imeBottomInsetOverride = if (imeVisible) imeHeight else 0.dp
                                ) {
                                    PhoneScreenFixture(settings)
                                }
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val contacts = composeTestRule.onNodeWithTag("phone_contacts_search")
        contacts.assertIsDisplayed()
        contacts.performClick()
        contacts.assertIsFocused()
        composeTestRule.runOnIdle { hidePlatformKeyboard?.invoke() }
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { imeVisible = true }
        composeTestRule.waitForIdle()
        contacts.performTextInput("alert")
        contacts.assertTextContains("alert")

        // The live banner is a sibling above the route viewport. Showing it must
        // reduce the Phone reference height without taking over the IME layer.
        composeTestRule.runOnIdle { alertVisible = true }
        composeTestRule.waitForIdle()

        contacts.assertIsDisplayed()
        contacts.assertIsFocused()
        contacts.assertTextContains("alert")
        val alert = bounds("phone_test_vehicle_alert_banner")
        val route = bounds("phone_test_route_viewport")
        val contactSearchBounds = contacts.fetchSemanticsNode().boundsInRoot
        assertTrue("Alert remains above route viewport", alert.bottom <= route.top + 1f)
        assertTrue("Route starts below alert banner", route.top >= alert.bottom - 1f)
        assertTrue("Search stays below alert banner", contactSearchBounds.top >= route.top - 1f)
        assertSearchAboveIme(route, contactSearchBounds)

        composeTestRule.onNodeWithTag("phone_tab_history").performClick()
        val history = composeTestRule.onNodeWithTag("phone_history_search")
        history.assertIsDisplayed()
        history.performClick()
        history.assertIsFocused()
        history.performTextInput("history")
        history.assertTextContains("history")
        assertSearchAboveIme(route, history.fetchSemanticsNode().boundsInRoot)
    }

    private fun fixtureSettings() = LauncherSettings(
        language = AppLanguage.AR,
        palette = ThemePalette.MIDNIGHT_LUXURY
    )

    private fun bounds(tag: String, useUnmergedTree: Boolean = false): Rect =
        composeTestRule.onNodeWithTag(tag, useUnmergedTree = useUnmergedTree)
            .fetchSemanticsNode().boundsInRoot

    private fun assertSearchAboveIme(viewport: Rect, search: Rect) {
        val gap = viewport.bottom - search.bottom
        assertTrue(
            "Search must remain fully visible just above the keyboard; viewport=$viewport search=$search",
            gap >= -1f && gap <= 9f * composeTestRule.density
        )
    }

    private fun assertSameBounds(label: String, before: Rect, after: Rect) {
        assertEquals("$label left changed", before.left, after.left, 1f)
        assertEquals("$label top changed", before.top, after.top, 1f)
        assertEquals("$label right changed", before.right, after.right, 1f)
        assertEquals("$label bottom changed", before.bottom, after.bottom, 1f)
    }
}

@Composable
private fun PhoneScreenFixture(settings: LauncherSettings) {
    PhoneScreen(
        probeSummary = PhoneProbeSummary(
            phoneConnected = false,
            connectionStatus = BluetoothConnectionStatus.DISCONNECTED,
            phoneAddressAvailable = false,
            contactsStatus = PhoneDataStatus.DISCONNECTED,
            callLogStatus = PhoneDataStatus.DISCONNECTED
        ),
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
