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
    fun contactsAndHistorySearchDockAboveImeWithoutMovingLibraryActions() {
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
        val initialPhoneContent = unclippedBounds("phone_screen_content")
        val initialToolbar = unclippedBounds("phone_toolbar_panel")
        val initialDialpad = unclippedBounds("phone_dialpad_panel", useUnmergedTree = true)
        val initialLibrary = unclippedBounds("phone_library_panel")
        val initialTabs = unclippedBounds("phone_library_tabs_row")
        val initialContactsTab = unclippedBounds("phone_tab_contacts")
        val initialHistoryTab = unclippedBounds("phone_tab_history")
        val initialFavoritesTab = unclippedBounds("phone_tab_favorites")
        val initialRefresh = unclippedBounds("phone_refresh_data")
        val initialSearchFrame = unclippedBounds("phone_search_field_frame")
        val initialSearchInput = unclippedBounds("phone_contacts_search")
        assertTrue(
            "The uncompressed fixture begins in the regular two-panel route mode",
            initialRouteViewport.height / composeTestRule.density.density >= 220f
        )
        assertEquals("Initial dial pad remains at the RTL right edge", initialViewport.right, initialDialpad.right, 1f)
        assertEquals("Initial library remains at the RTL left edge", initialViewport.left, initialLibrary.left, 1f)
        assertSearchFrameGeometry(
            route = initialRouteViewport,
            tabs = initialTabs,
            frame = initialSearchFrame,
            input = initialSearchInput
        )
        assertSearchFrameInsideLibrary(initialLibrary, initialSearchFrame)
        assertLibraryButtonMargins(
            initialLibrary,
            initialContactsTab,
            initialHistoryTab,
            initialFavoritesTab,
            initialRefresh
        )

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
        val resizedPhoneContent = unclippedBounds("phone_screen_content")
        val resizedToolbar = unclippedBounds("phone_toolbar_panel")
        val resizedDialpad = unclippedBounds("phone_dialpad_panel", useUnmergedTree = true)
        val resizedLibrary = unclippedBounds("phone_library_panel")
        val resizedTabs = unclippedBounds("phone_library_tabs_row")
        val resizedContactsTab = unclippedBounds("phone_tab_contacts")
        val resizedHistoryTab = unclippedBounds("phone_tab_history")
        val resizedFavoritesTab = unclippedBounds("phone_tab_favorites")
        val resizedRefresh = unclippedBounds("phone_refresh_data")
        val resizedSearchFrame = unclippedBounds("phone_search_field_frame")
        val resizedSearchInput = unclippedBounds("phone_contacts_search")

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
            "Navigation rail follows the resized page shell",
            initialNavRail.height - resizedNavRail.height > 100f
        )
        assertEquals("Phone content remains top-anchored", initialPhoneContent.top, resizedPhoneContent.top, 1f)
        assertEquals("Phone content starts at the route top", resizedViewport.top, resizedPhoneContent.top, 1f)
        assertEquals(
            "Phone content adopts the actual reduced viewport height",
            resizedViewport.height,
            resizedPhoneContent.height,
            2f
        )
        assertTrue(
            "Phone page reflows to the keyboard-reduced height",
            initialPhoneContent.height - resizedPhoneContent.height > 100f
        )
        assertEquals("Toolbar remains at the top of the Phone page", resizedPhoneContent.top, resizedToolbar.top, 1f)
        assertEquals("Toolbar preserves its route width", resizedViewport.width, resizedToolbar.width, 1f)
        assertSameBounds("Phone toolbar remains in place while the keyboard opens", initialToolbar, resizedToolbar)
        assertSameBounds("Library tab row remains fixed while the keyboard opens", initialTabs, resizedTabs)
        assertSameBounds("Contacts action remains fixed while the keyboard opens", initialContactsTab, resizedContactsTab)
        assertSameBounds("History action remains fixed while the keyboard opens", initialHistoryTab, resizedHistoryTab)
        assertSameBounds("Favorites action remains fixed while the keyboard opens", initialFavoritesTab, resizedFavoritesTab)
        assertSameBounds("Refresh action remains fixed while the keyboard opens", initialRefresh, resizedRefresh)
        assertEquals("Dial pad remains in its normal RTL column", initialDialpad.left, resizedDialpad.left, 1f)
        assertEquals("Dial pad keeps its width while the keyboard opens", initialDialpad.width, resizedDialpad.width, 1f)
        assertEquals("Library remains in its normal RTL column", initialLibrary.left, resizedLibrary.left, 1f)
        assertEquals("Library keeps its width while the keyboard opens", initialLibrary.width, resizedLibrary.width, 1f)
        assertEquals("Library top edge does not move with the tab actions", initialLibrary.top, resizedLibrary.top, 1f)
        assertTrue("Dial panel remains within the resized Phone page", resizedDialpad.bottom <= resizedViewport.bottom + 1f)
        assertTrue("Library panel remains within the resized Phone page", resizedLibrary.bottom <= resizedViewport.bottom + 1f)
        assertSearchFrameGeometry(
            route = resizedRouteViewport,
            tabs = resizedTabs,
            frame = resizedSearchFrame,
            input = resizedSearchInput,
            imeVisible = true,
            tabButtons = listOf(resizedContactsTab, resizedHistoryTab, resizedFavoritesTab, resizedRefresh)
        )
        assertLibraryButtonMargins(
            resizedLibrary,
            resizedContactsTab,
            resizedHistoryTab,
            resizedFavoritesTab,
            resizedRefresh
        )

        // Contacts and History share the same inline slot but retain separate queries.
        composeTestRule.onNodeWithTag("phone_tab_history").performClick()
        composeTestRule.waitForIdle()
        val history = composeTestRule.onNodeWithTag("phone_history_search")
        history.assertIsDisplayed()
        history.performClick()
        history.assertIsFocused()
        history.performTextInput("Call")
        history.assertTextContains("Call")
        val historyFrameBounds = unclippedBounds("phone_search_field_frame")
        val historyInputBounds = unclippedBounds("phone_history_search")
        assertSameBounds("History search uses the same inline field frame", resizedSearchFrame, historyFrameBounds)
        assertSearchFrameGeometry(
            route = resizedRouteViewport,
            tabs = resizedTabs,
            frame = historyFrameBounds,
            input = historyInputBounds,
            imeVisible = true,
            tabButtons = listOf(resizedContactsTab, resizedHistoryTab, resizedFavoritesTab, resizedRefresh)
        )

        composeTestRule.onNodeWithTag("phone_tab_contacts").performClick()
        val restoredContacts = composeTestRule.onNodeWithTag("phone_contacts_search")
        restoredContacts.assertIsDisplayed()
        restoredContacts.performClick()
        restoredContacts.assertTextContains("دریا")

        composeTestRule.onNodeWithTag("phone_tab_history").performClick()
        val restoredHistory = composeTestRule.onNodeWithTag("phone_history_search")
        restoredHistory.assertIsDisplayed()
        restoredHistory.assertTextContains("Call")
        val restoredHistoryFrame = unclippedBounds("phone_search_field_frame")
        val restoredHistoryInput = unclippedBounds("phone_history_search")
        assertSearchFrameGeometry(
            route = resizedRouteViewport,
            tabs = resizedTabs,
            frame = restoredHistoryFrame,
            input = restoredHistoryInput,
            imeVisible = true,
            tabButtons = listOf(resizedContactsTab, resizedHistoryTab, resizedFavoritesTab, resizedRefresh)
        )

        composeTestRule.runOnIdle { imeVisible = false }
        composeTestRule.waitForIdle()
        val restoredToolbar = unclippedBounds("phone_toolbar_panel")
        val restoredTabs = unclippedBounds("phone_library_tabs_row")
        val restoredLibrary = unclippedBounds("phone_library_panel")
        val normalSearchFrame = unclippedBounds("phone_search_field_frame")
        val normalSearchInput = unclippedBounds("phone_history_search")
        assertSameBounds("Toolbar returns when the keyboard closes", initialToolbar, restoredToolbar)
        assertSameBounds("Library actions return to their original position", initialTabs, restoredTabs)
        assertSearchFrameInsideLibrary(restoredLibrary, normalSearchFrame)
        assertSearchFrameGeometry(
            route = initialRouteViewport,
            tabs = restoredTabs,
            frame = normalSearchFrame,
            input = normalSearchInput
        )
        restoredHistory.assertIsDisplayed()
        restoredHistory.assertTextContains("Call")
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
        val tabs = unclippedBounds("phone_library_tabs_row")
        val contactSearchFrame = unclippedBounds("phone_search_field_frame")
        val contactSearchInput = unclippedBounds("phone_contacts_search")
        assertEquals("Alert is inserted at the route column top", routeBeforeAlert.top, alert.top, 1f)
        assertEquals("Alert keeps route left edge", routeBeforeAlert.left, route.left, 1f)
        assertEquals("Alert keeps route width", routeBeforeAlert.width, route.width, 1f)
        assertTrue("Route starts below the alert", route.top >= alert.bottom - 1f)
        assertTrue("Alert moves the route viewport down", route.top > routeBeforeAlert.top + 20f)
        assertEquals("Alert keeps the route bottom above the IME", routeBeforeAlert.bottom, route.bottom, 1f)
        assertTrue("Alert reserves height from the route column", routeBeforeAlert.height - route.height >= 20f)
        assertTrue("Alert remains above route viewport", alert.bottom <= route.top + 1f)

        // IME-only contraction must not switch to the toolbar-free compact mode:
        // the action row stays in its normal column while only the search field docks.
        val toolbarBounds = unclippedBounds("phone_toolbar_panel")
        val dialPanelBounds = unclippedBounds("phone_dialpad_panel", useUnmergedTree = true)
        val libraryPanelBounds = unclippedBounds("phone_library_panel")
        val contactsTabBounds = unclippedBounds("phone_tab_contacts")
        val historyTabBounds = unclippedBounds("phone_tab_history")
        val favoritesTabBounds = unclippedBounds("phone_tab_favorites")
        val refreshBounds = unclippedBounds("phone_refresh_data")
        assertTrue("Phone toolbar remains visible while the keyboard is open", toolbarBounds.height > 1f)
        assertTrue("Dial pad retains its normal two-panel width while the keyboard is open", dialPanelBounds.width > 1f)
        assertTrue("Library retains its normal RTL column instead of replacing the toolbar", libraryPanelBounds.width < route.width - 1f)
        assertLibraryButtonMargins(
            libraryPanelBounds,
            contactsTabBounds,
            historyTabBounds,
            favoritesTabBounds,
            refreshBounds
        )
        assertSearchFrameGeometry(
            route = route,
            tabs = tabs,
            frame = contactSearchFrame,
            input = contactSearchInput,
            imeVisible = true,
            tabButtons = listOf(contactsTabBounds, historyTabBounds, favoritesTabBounds, refreshBounds)
        )

        composeTestRule.onNodeWithTag("phone_tab_history").performClick()
        composeTestRule.waitForIdle()
        val history = composeTestRule.onNodeWithTag("phone_history_search")
        val historyFrameBeforeFocus = unclippedBounds("phone_search_field_frame")
        val historyBoundsBeforeFocus = unclippedBounds("phone_history_search")
        assertSearchFrameGeometry(
            route = route,
            tabs = tabs,
            frame = historyFrameBeforeFocus,
            input = historyBoundsBeforeFocus,
            imeVisible = true,
            tabButtons = listOf(contactsTabBounds, historyTabBounds, favoritesTabBounds, refreshBounds)
        )
        history.assertIsDisplayed()
        history.performClick()
        history.assertIsFocused()
        history.performTextInput("history")
        history.assertTextContains("history")
        val historyFrameBounds = unclippedBounds("phone_search_field_frame")
        val historyInputBounds = unclippedBounds("phone_history_search")
        assertSearchFrameGeometry(
            route = route,
            tabs = tabs,
            frame = historyFrameBounds,
            input = historyInputBounds,
            imeVisible = true,
            tabButtons = listOf(contactsTabBounds, historyTabBounds, favoritesTabBounds, refreshBounds)
        )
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

    private fun assertLibraryButtonMargins(
        library: Rect,
        contacts: Rect,
        history: Rect,
        favorites: Rect,
        refresh: Rect
    ) {
        val minimumInsetPx = with(composeTestRule.density) { (8.dp * 0.88f).toPx() - 1f }
        val leftInset = refresh.left - library.left
        val rightInset = library.right - contacts.right
        val topInset = minOf(contacts.top, history.top, favorites.top, refresh.top) - library.top
        val bottomInset = library.bottom - maxOf(contacts.bottom, history.bottom, favorites.bottom, refresh.bottom)
        assertTrue(
            "All four library actions must keep a deliberate top margin from the card border; inset=$topInset",
            topInset >= minimumInsetPx
        )
        assertTrue(
            "All four library actions must retain a visible bottom margin inside the card; inset=$bottomInset",
            bottomInset >= minimumInsetPx
        )
        assertTrue(
            "The leftmost Refresh action must not touch the library border; inset=$leftInset",
            leftInset >= minimumInsetPx
        )
        assertTrue(
            "The rightmost Contacts action must not touch the library border; inset=$rightInset",
            rightInset >= minimumInsetPx
        )
    }

    private fun assertSearchFrameInsideLibrary(library: Rect, frame: Rect) {
        val leftInset = frame.left - library.left
        val rightInset = library.right - frame.right
        assertTrue(
            "The complete search frame must keep symmetric horizontal insets inside the library card; " +
                "library=$library frame=$frame",
            leftInset >= 4f && rightInset >= 4f &&
                kotlin.math.abs(leftInset - rightInset) <= 1.5f
        )
    }

    private fun assertSearchFrameGeometry(
        route: Rect,
        tabs: Rect,
        frame: Rect,
        input: Rect,
        imeVisible: Boolean = false,
        tabButtons: List<Rect> = emptyList()
    ) {
        val minimumFrameHeightPx = with(composeTestRule.density) {
            (56.dp * 0.88f).toPx() - 1f
        }
        assertTrue(
            "The complete 56dp visual search frame was constrained; frame=$frame, tabs=$tabs, route=$route",
            frame.height >= minimumFrameHeightPx
        )
        if (imeVisible) {
            assertTrue("IME geometry must include all four fixed tab actions", tabButtons.isNotEmpty())
            val firstTabButtonTop = tabButtons.minOf { it.top }
            assertTrue(
                "The complete search frame must finish before the first tab action; " +
                    "frame=$frame, firstButtonTop=$firstTabButtonTop",
                firstTabButtonTop >= frame.bottom
            )
            assertEquals("IME search starts at the top of the resized route", route.top, frame.top, 1f)
        } else {
            assertTrue(
                "The visual search frame must remain separated from the tabs; frame=$frame, tabs=$tabs",
                frame.top - tabs.bottom >= 5f
            )
        }
        assertTrue(
            "The editable field must occupy the visual frame; frame=$frame, input=$input",
            input.left >= frame.left - 1f &&
                input.right <= frame.right + 1f &&
                input.top >= frame.top - 1f &&
                input.bottom <= frame.bottom + 1f
        )
        assertSearchWithinVisibleRoute(route, frame)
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
    // Mirrors CockpitRoot with a deterministic root resize and a missing reported IME inset.
    // The route's real constraints shrink while its responsive metrics use the pre-IME height.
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
                                        PhoneScreenFixture(settings, imeVisible)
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
private fun PhoneScreenFixture(settings: LauncherSettings, imeVisible: Boolean) {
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
        imeVisible = imeVisible,
        modifier = Modifier.fillMaxSize()
    )
}
