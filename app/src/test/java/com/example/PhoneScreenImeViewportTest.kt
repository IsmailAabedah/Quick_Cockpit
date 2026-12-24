package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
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
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.cockpitViewportReferenceHeight
import com.example.ui.components.resolveEffectiveImeBottomInsetDp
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
    fun contactsAndHistorySearchStayAnchoredWhileImeOverlaysTheFixedPhonePage() {
        val settings = fixtureSettings()
        var imeVisible by mutableStateOf(false)
        var hidePlatformKeyboard by mutableStateOf<(() -> Unit)?>(null)

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                val keyboardController = LocalSoftwareKeyboardController.current
                SideEffect { hidePlatformKeyboard = { keyboardController?.hide() } }
                PhoneScreenActivityFixture(
                    settings = settings,
                    imeVisible = imeVisible
                )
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
        val initialRouteViewport = bounds("phone_test_route_viewport")
        val initialTopStrip = bounds("phone_test_top_status_strip")
        val initialNavRail = bounds("phone_test_nav_rail")
        val initialToolbar = unclippedBounds("phone_toolbar_panel")
        val initialDialpad = unclippedBounds("phone_dialpad_panel", useUnmergedTree = true)
        val initialLibrary = unclippedBounds("phone_library_panel")
        val initialTabs = unclippedBounds("phone_library_tabs_row")
        val initialResults = unclippedBounds("phone_library_results_viewport", useUnmergedTree = true)
        val initialSearch = contacts.fetchSemanticsNode().boundsInRoot
        assertTrue("The inline Contacts field starts with a usable height", initialSearch.height >= 40f)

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
        val resizedRouteViewport = bounds("phone_test_route_viewport")
        val resizedTopStrip = bounds("phone_test_top_status_strip")
        val resizedNavRail = bounds("phone_test_nav_rail")
        val resizedToolbar = unclippedBounds("phone_toolbar_panel")
        val resizedDialpad = unclippedBounds("phone_dialpad_panel", useUnmergedTree = true)
        val resizedLibrary = unclippedBounds("phone_library_panel")
        val resizedTabs = unclippedBounds("phone_library_tabs_row")
        val resizedResults = unclippedBounds("phone_library_results_viewport", useUnmergedTree = true)
        val resizedSearch = contacts.fetchSemanticsNode().boundsInRoot

        assertTrue(
            "The outer Phone viewport must shrink by the keyboard inset",
            initialViewport.height - resizedViewport.height > 100f
        )
        assertEquals("Route viewport keeps its left edge", initialRouteViewport.left, resizedRouteViewport.left, 1f)
        assertEquals("Route viewport keeps its top edge", initialRouteViewport.top, resizedRouteViewport.top, 1f)
        assertEquals("Route viewport keeps its width", initialRouteViewport.width, resizedRouteViewport.width, 1f)
        assertTrue("Only route viewport height is reduced by the keyboard", initialRouteViewport.height - resizedRouteViewport.height > 100f)
        assertSameBounds("Top status strip", initialTopStrip, resizedTopStrip)
        assertEquals("Navigation rail keeps its horizontal position", initialNavRail.left, resizedNavRail.left, 1f)
        assertEquals("Navigation rail keeps its top position", initialNavRail.top, resizedNavRail.top, 1f)
        assertEquals("Navigation rail keeps its width", initialNavRail.width, resizedNavRail.width, 1f)
        assertTrue(
            "Navigation rail follows the resized page shell rather than the fixed Phone page",
            initialNavRail.height - resizedNavRail.height > 100f
        )
        assertSameBounds("Phone toolbar", initialToolbar, resizedToolbar)
        assertSameBounds("Dial pad panel", initialDialpad, resizedDialpad)
        assertSameBounds("Contacts/library panel", initialLibrary, resizedLibrary)
        assertSameBounds("Library tabs", initialTabs, resizedTabs)
        assertSameBounds("Library results area", initialResults, resizedResults)
        assertTrue(
            "The dial pad retains its full pre-IME geometry beyond the clipped viewport",
            resizedDialpad.bottom > resizedViewport.bottom
        )
        assertSameBounds("Contacts search remains in its inline library slot", initialSearch, resizedSearch)
        assertTrue("Search remains below the library tabs", resizedSearch.top >= resizedTabs.bottom + 1f)
        assertTrue("Search retains its responsive height", resizedSearch.height >= 40f)
        assertSearchWithinVisibleRoute(resizedRouteViewport, resizedSearch)

        // Contacts and History share the same inline slot but retain separate queries.
        composeTestRule.onNodeWithTag("phone_tab_history").performClick()
        composeTestRule.waitForIdle()
        val history = composeTestRule.onNodeWithTag("phone_history_search")
        history.assertIsDisplayed()
        history.performClick()
        history.assertIsFocused()
        history.performTextInput("Call")
        history.assertTextContains("Call")
        val historyBounds = history.fetchSemanticsNode().boundsInRoot
        assertSameBounds("History search uses the same inline field slot", resizedSearch, historyBounds)
        assertSearchWithinVisibleRoute(resizedRouteViewport, historyBounds)

        composeTestRule.onNodeWithTag("phone_tab_contacts").performClick()
        val restoredContacts = composeTestRule.onNodeWithTag("phone_contacts_search")
        restoredContacts.assertIsDisplayed()
        restoredContacts.performClick()
        restoredContacts.assertTextContains("دریا")

        composeTestRule.onNodeWithTag("phone_tab_history").performClick()
        val restoredHistory = composeTestRule.onNodeWithTag("phone_history_search")
        restoredHistory.assertIsDisplayed()
        restoredHistory.assertTextContains("Call")
        assertSearchWithinVisibleRoute(
            resizedRouteViewport,
            restoredHistory.fetchSemanticsNode().boundsInRoot
        )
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
                PhoneScreenActivityFixture(
                    settings = settings,
                    imeVisible = imeVisible,
                    alertVisible = alertVisible
                )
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

        // The live alert is a sibling above the route viewport. It consumes route
        // height without moving the root shell or entering the Phone clipping layer.
        val routeBeforeAlert = bounds("phone_test_route_viewport")
        composeTestRule.runOnIdle { alertVisible = true }
        composeTestRule.waitForIdle()

        contacts.assertIsDisplayed()
        contacts.assertIsFocused()
        contacts.assertTextContains("alert")
        val alert = bounds("phone_test_vehicle_alert_banner")
        val route = bounds("phone_test_route_viewport")
        val tabs = bounds("phone_library_tabs_row")
        val contactSearchBounds = contacts.fetchSemanticsNode().boundsInRoot
        assertEquals("Alert is inserted at the route column top", routeBeforeAlert.top, alert.top, 1f)
        assertEquals("Alert keeps route left edge", routeBeforeAlert.left, route.left, 1f)
        assertEquals("Alert keeps route width", routeBeforeAlert.width, route.width, 1f)
        assertTrue("Route starts below the alert", route.top >= alert.bottom - 1f)
        assertTrue("Alert moves the route viewport down", route.top > routeBeforeAlert.top + 20f)
        assertEquals("Alert keeps the route bottom above the IME", routeBeforeAlert.bottom, route.bottom, 1f)
        assertTrue("Alert reserves height from the route column", routeBeforeAlert.height - route.height >= 20f)
        assertTrue("Alert remains above route viewport", alert.bottom <= route.top + 1f)
        assertTrue("Inline search stays below the library tabs", contactSearchBounds.top >= tabs.bottom + 1f)
        assertTrue("Alert compression does not collapse the search frame", contactSearchBounds.height >= 40f)
        assertSearchWithinVisibleRoute(route, contactSearchBounds)

        composeTestRule.onNodeWithTag("phone_tab_history").performClick()
        composeTestRule.waitForIdle()
        val history = composeTestRule.onNodeWithTag("phone_history_search")
        val historyBoundsBeforeFocus = history.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "History search must remain inside the visible route after the alert; route=$route, tabs=$tabs, search=$historyBoundsBeforeFocus",
            historyBoundsBeforeFocus.left >= route.left - 1f &&
                historyBoundsBeforeFocus.right <= route.right + 1f &&
                historyBoundsBeforeFocus.top >= route.top - 1f &&
                historyBoundsBeforeFocus.bottom <= route.bottom + 1f
        )
        history.assertIsDisplayed()
        history.performClick()
        history.assertIsFocused()
        history.performTextInput("history")
        history.assertTextContains("history")
        val historyBounds = history.fetchSemanticsNode().boundsInRoot
        assertTrue("History search keeps a usable height with alert and IME", historyBounds.height >= 40f)
        assertSearchWithinVisibleRoute(route, historyBounds)
    }

    private fun fixtureSettings() = LauncherSettings(
        language = AppLanguage.AR,
        palette = ThemePalette.MIDNIGHT_LUXURY
    )

    private fun bounds(tag: String, useUnmergedTree: Boolean = false): Rect =
        composeTestRule.onNodeWithTag(tag, useUnmergedTree = useUnmergedTree)
            .fetchSemanticsNode().boundsInRoot

    private fun unclippedBounds(tag: String, useUnmergedTree: Boolean = false): Rect {
        val node = composeTestRule.onNodeWithTag(tag, useUnmergedTree = useUnmergedTree)
            .fetchSemanticsNode()
        val position = node.positionInRoot
        val size = node.size
        return Rect(
            left = position.x,
            top = position.y,
            right = position.x + size.width.toFloat(),
            bottom = position.y + size.height.toFloat()
        )
    }

    private fun assertSearchWithinVisibleRoute(route: Rect, search: Rect) {
        assertTrue(
            "The complete inline search field must remain in the visible route; route=$route, search=$search",
            search.left >= route.left - 1f &&
                search.right <= route.right + 1f &&
                search.top >= route.top - 1f &&
                search.bottom <= route.bottom + 1f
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
private fun PhoneScreenActivityFixture(
    settings: LauncherSettings,
    imeVisible: Boolean,
    alertVisible: Boolean = false
) {
    // Mirrors CockpitRoot's layout ownership with a deterministic keyboard inset:
    // Scaffold -> root metrics -> top strip -> page shell/nav rail -> alert sibling ->
    // route viewport -> PhoneScreen. Insets passed to WindowInsets are physical pixels.
    val imeHeight = if (imeVisible) 150.dp else 0.dp
    val imeBottomInsetPx = with(LocalDensity.current) { imeHeight.roundToPx() }
    Scaffold(
        modifier = Modifier.width(634.dp).fillMaxHeight(),
        contentWindowInsets = WindowInsets(bottom = imeBottomInsetPx)
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            // Exercise the compatibility path: the Activity root is resized by the
            // keyboard, but the reported WindowInsets.ime value is deliberately zero.
            // This is the fallback path used if a legacy OEM reports an incomplete inset.
            var preImeRootHeightDp by remember { mutableStateOf<Float?>(null) }
            val effectiveImeBottomInsetDp = resolveEffectiveImeBottomInsetDp(
                currentRootHeightDp = maxHeight.value,
                preImeRootHeightDp = preImeRootHeightDp,
                reportedImeBottomInsetDp = 0f
            )
            SideEffect {
                if (effectiveImeBottomInsetDp <= 1f) preImeRootHeightDp = maxHeight.value
            }
            val effectiveImeBottomInset = effectiveImeBottomInsetDp.dp
            val referenceHeight = cockpitViewportReferenceHeight(
                availableHeight = maxHeight,
                imeBottomInsetOverride = effectiveImeBottomInset
            )
            val rootMetrics = remember(maxWidth, referenceHeight) {
                CockpitViewportMetrics(
                    widthDp = maxWidth.value,
                    heightDp = referenceHeight.value
                )
            }
            CompositionLocalProvider(LocalCockpitMetrics provides rootMetrics) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(
                        horizontal = rootMetrics.outerPaddingH,
                        vertical = rootMetrics.outerPaddingV
                    ),
                    verticalArrangement = Arrangement.spacedBy(rootMetrics.sectionGap)
                ) {
                    Box(
                        Modifier.fillMaxWidth()
                            .height(rootMetrics.topBarHeight)
                            .testTag("phone_test_top_status_strip")
                    )
                    BoxWithConstraints(
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        val pageShellReferenceHeight = cockpitViewportReferenceHeight(
                            availableHeight = maxHeight,
                            imeBottomInsetOverride = effectiveImeBottomInset
                        )
                        val pageShellMetrics = remember(maxWidth, pageShellReferenceHeight) {
                            CockpitViewportMetrics(
                                widthDp = maxWidth.value,
                                heightDp = pageShellReferenceHeight.value
                            )
                        }
                        CompositionLocalProvider(LocalCockpitMetrics provides pageShellMetrics) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(pageShellMetrics.sectionGap)
                            ) {
                                Box(
                                    Modifier.width(pageShellMetrics.navRailWidth).fillMaxHeight()
                                        .testTag("phone_test_nav_rail")
                                )
                                Column(
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                    verticalArrangement = Arrangement.spacedBy(rootMetrics.sectionGap)
                                ) {
                                    if (alertVisible) {
                                        CompositionLocalProvider(LocalCockpitMetrics provides rootMetrics) {
                                            Box(
                                                Modifier.fillMaxWidth().height(24.dp)
                                                    .testTag("phone_test_vehicle_alert_banner")
                                            )
                                        }
                                    }
                                    CockpitPageViewport(
                                        modifier = Modifier.weight(1f).fillMaxWidth()
                                            .testTag("phone_test_route_viewport"),
                                        widthMetricsOverrideDp = pageShellMetrics.widthDp,
                                        preserveLayoutMetricsDuringIme = true,
                                        imeBottomInsetOverride = effectiveImeBottomInset
                                    ) {
                                        PhoneScreenFixture(settings)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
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
