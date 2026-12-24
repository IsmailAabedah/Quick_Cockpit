package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.media.PhoneDataStatus
import com.example.media.PhoneProbeSummary
import com.example.model.AppLanguage
import com.example.model.BluetoothConnectionStatus
import com.example.model.DayNightMode
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.ui.components.CockpitModalHostState
import com.example.ui.components.CockpitModalOverlayHost
import com.example.ui.components.CockpitPageViewport
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.LocalCockpitModalHost
import com.example.ui.components.cockpitViewportReferenceHeight
import com.example.ui.components.resolveEffectiveImeBottomInsetDp
import com.example.ui.screens.PhoneScreen
import com.example.ui.screens.PhoneSearchSurfacePalette
import com.example.ui.screens.phoneSearchSurfacePalette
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

    private fun assertEditableText(fieldTag: String, expected: String) {
        val actual = composeTestRule.onNodeWithTag(fieldTag)
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text
        assertEquals("Editable text for '$fieldTag' must preserve the exact input", expected, actual)
    }

    @Test
    fun searchFieldAndFloatingPanelUseDistinctThemeSurfacesAcrossAllPalettes() {
        val palettes = listOf(
            ThemePalette.MIDNIGHT_LUXURY,
            ThemePalette.OBSIDIAN_SPORT,
            ThemePalette.CHAMPAGNE_TITANIUM,
            ThemePalette.DAYLIGHT_SILVER
        )

        palettes.forEach { palette ->
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette,
                dayNightMode = DayNightMode.DAY
            )
            var resolvedPalette by mutableStateOf<PhoneSearchSurfacePalette?>(null)
            var expectedFieldSurface by mutableStateOf<Color?>(null)
            var expectedPanelSurface by mutableStateOf<Color?>(null)

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    val searchSurfaces = phoneSearchSurfacePalette()
                    val fieldSurface = MaterialTheme.colorScheme.surface
                    val panelSurface = MaterialTheme.colorScheme.surfaceVariant
                    SideEffect {
                        resolvedPalette = searchSurfaces
                        expectedFieldSurface = fieldSurface
                        expectedPanelSurface = panelSurface
                    }
                    PhoneScreenActivityFixture(settings = settings, imeVisible = false)
                }
            }

            composeTestRule.waitForIdle()
            val surfaces = requireNotNull(resolvedPalette)
            assertEquals("Field fill must use surface for $palette", expectedFieldSurface, surfaces.field)
            assertEquals("The outer floating panel must use surfaceVariant for $palette", expectedPanelSurface, surfaces.panel)
            assertTrue(
                "The opaque field fill must differ from the area beyond its outline for $palette",
                surfaces.field != surfaces.panel
            )
        }
    }

    @Test
    fun veryShortImeViewportAlignsSearchPanelExactlyToOutlinedField() {
        val settings = fixtureSettings()
        var imeVisible by mutableStateOf(false)
        var hidePlatformKeyboard by mutableStateOf<(() -> Unit)?>(null)

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                val keyboardController = LocalSoftwareKeyboardController.current
                val hideKeyboard = remember(keyboardController) {
                    {
                        keyboardController?.hide()
                        Unit
                    }
                }
                SideEffect { hidePlatformKeyboard = hideKeyboard }
                PhoneScreenActivityFixture(
                    settings = settings,
                    imeVisible = imeVisible,
                    imeHeightDp = 250.dp
                )
            }
        }

        composeTestRule.waitForIdle()
        val editor = composeTestRule.onNodeWithTag("phone_search_editor")
        editor.assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        editor.assertIsFocused()

        composeTestRule.runOnIdle { hidePlatformKeyboard?.invoke() }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { imeVisible = true }
        composeTestRule.waitForIdle()

        val screen = unclippedBounds("phone_screen_viewport")
        val screenHeightDp = screen.height / composeTestRule.density.density
        assertTrue(
            "The fixture must exercise the actual very-short Phone branch (<124dp); height=$screenHeightDp dp",
            screenHeightDp < 124f
        )
        assertTrue(
            "The decorative search-panel title is omitted in this viewport",
            composeTestRule.onAllNodesWithTag("phone_search_panel_title").fetchSemanticsNodes().isEmpty()
        )

        editor.assertIsDisplayed()
        editor.assertIsFocused()
        val editorBounds = unclippedBounds("phone_search_editor")
        val panelBounds = unclippedBounds("phone_search_panel")
        assertSameBounds(
            "With no header or vertical chrome, the panel must have no side inset beyond the visible search outline",
            editorBounds,
            panelBounds
        )
        val minimumFieldHeightPx = with(composeTestRule.density) { (56.dp * 0.88f).toPx() - 1f }
        assertTrue(
            "The focused search editor keeps its native height in the very-short viewport",
            editorBounds.height >= minimumFieldHeightPx
        )
    }

    @Test
    fun contactsAndHistoryShareOneMovingEditorAndKeepLibraryActionsFixedAcrossIme() {
        val settings = fixtureSettings()
        var imeVisible by mutableStateOf(false)
        var hidePlatformKeyboard by mutableStateOf<(() -> Unit)?>(null)

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                val keyboardController = LocalSoftwareKeyboardController.current
                val hideKeyboard = remember(keyboardController) {
                    {
                        keyboardController?.hide()
                        Unit
                    }
                }
                SideEffect { hidePlatformKeyboard = hideKeyboard }
                PhoneScreenActivityFixture(settings = settings, imeVisible = imeVisible)
            }
        }

        composeTestRule.waitForIdle()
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
        val initialSearchEditor = unclippedBounds("phone_search_editor")
        val editorSemanticsId = composeTestRule.onNodeWithTag("phone_search_editor")
            .fetchSemanticsNode().id

        assertTrue(
            "The fixture begins in regular two-panel Phone layout",
            initialRouteViewport.height / composeTestRule.density.density >= 220f
        )
        assertEquals("Dial pad remains at the RTL right edge", initialViewport.right, initialDialpad.right, 1f)
        assertEquals("Library remains at the RTL left edge", initialViewport.left, initialLibrary.left, 1f)
        assertLibraryButtonMargins(
            initialLibrary,
            initialContactsTab,
            initialHistoryTab,
            initialFavoritesTab,
            initialRefresh
        )
        assertInlineSearchEditorGeometry(initialLibrary, initialTabs, initialSearchFrame, initialSearchEditor)
        assertEquals(
            "Exactly one search TextField exists before opening",
            1,
            composeTestRule.onAllNodesWithTag("phone_search_editor").fetchSemanticsNodes().size
        )

        val editor = composeTestRule.onNodeWithTag("phone_search_editor")
        editor.assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        editor.assertIsDisplayed()
        editor.assertIsFocused()
        composeTestRule.onNodeWithTag("phone_search_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("phone_search_scrim").assertIsDisplayed()
        assertEquals(
            "Opening search must not create a second editable field",
            1,
            composeTestRule.onAllNodesWithTag("phone_search_editor").fetchSemanticsNodes().size
        )
        assertEquals(
            "The same Compose TextField node remains mounted while it moves",
            editorSemanticsId,
            editor.fetchSemanticsNode().id
        )

        editor.performTextInput("Amir")
        assertEditableText("phone_search_editor", "Amir")
        composeTestRule.runOnIdle { hidePlatformKeyboard?.invoke() }
        composeTestRule.waitForIdle()

        // Opening search is an overlay state, not a page-layout mode: all library actions stay put.
        assertSameBounds("Library tab row while search opens", initialTabs, unclippedBounds("phone_library_tabs_row"))
        assertSameBounds("Contacts action while search opens", initialContactsTab, unclippedBounds("phone_tab_contacts"))
        assertSameBounds("History action while search opens", initialHistoryTab, unclippedBounds("phone_tab_history"))
        assertSameBounds("Favorites action while search opens", initialFavoritesTab, unclippedBounds("phone_tab_favorites"))
        assertSameBounds("Refresh action while search opens", initialRefresh, unclippedBounds("phone_refresh_data"))

        val panelBeforeIme = unclippedBounds("phone_search_panel")
        val editorBeforeIme = unclippedBounds("phone_search_editor")
        val screenBeforeIme = unclippedBounds("phone_screen_viewport")
        assertEditorInsidePanel(screenBeforeIme, panelBeforeIme, editorBeforeIme)

        composeTestRule.runOnIdle { imeVisible = true }
        composeTestRule.waitForIdle()

        editor.assertIsDisplayed()
        editor.assertIsFocused()
        editor.performTextInput(" سراج")
        assertEditableText("phone_search_editor", "Amir سراج")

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
        val resizedPanel = unclippedBounds("phone_search_panel")
        val resizedEditor = unclippedBounds("phone_search_editor")
        val resizedScreen = unclippedBounds("phone_screen_viewport")

        assertTrue("The Phone viewport contracts for the IME", initialViewport.height - resizedViewport.height > 100f)
        assertEquals("Route keeps its left edge", initialRouteViewport.left, resizedRouteViewport.left, 1f)
        assertEquals("Route keeps its top edge", initialRouteViewport.top, resizedRouteViewport.top, 1f)
        assertEquals("Route keeps its width", initialRouteViewport.width, resizedRouteViewport.width, 1f)
        assertTrue("Route height contracts for the IME", initialRouteViewport.height - resizedRouteViewport.height > 100f)
        assertSameBounds("Top status strip", initialTopStrip, resizedTopStrip)
        assertEquals("Navigation rail keeps horizontal position", initialNavRail.left, resizedNavRail.left, 1f)
        assertEquals("Navigation rail keeps top position", initialNavRail.top, resizedNavRail.top, 1f)
        assertEquals("Navigation rail keeps width", initialNavRail.width, resizedNavRail.width, 1f)
        assertTrue("Navigation rail follows the shorter page shell", initialNavRail.height - resizedNavRail.height > 100f)
        assertEquals("Phone content stays top-anchored", initialPhoneContent.top, resizedPhoneContent.top, 1f)
        assertEquals("Phone content starts at the route top", resizedViewport.top, resizedPhoneContent.top, 1f)
        assertEquals("Phone content adopts actual reduced height", resizedViewport.height, resizedPhoneContent.height, 2f)
        assertTrue("Phone content responds to the reduced viewport", initialPhoneContent.height - resizedPhoneContent.height > 100f)

        assertSameBounds("Phone toolbar", initialToolbar, resizedToolbar)
        assertSameBounds("Library tab row", initialTabs, resizedTabs)
        assertSameBounds("Contacts action", initialContactsTab, resizedContactsTab)
        assertSameBounds("History action", initialHistoryTab, resizedHistoryTab)
        assertSameBounds("Favorites action", initialFavoritesTab, resizedFavoritesTab)
        assertSameBounds("Refresh action", initialRefresh, resizedRefresh)
        assertEquals("Dial pad keeps width", initialDialpad.width, resizedDialpad.width, 1f)
        assertEquals("Library keeps width", initialLibrary.width, resizedLibrary.width, 1f)
        assertEquals("Library keeps its top position", initialLibrary.top, resizedLibrary.top, 1f)
        assertTrue("Dial pad stays inside the reduced Phone page", resizedDialpad.bottom <= resizedViewport.bottom + 1f)
        assertTrue("Library stays inside the reduced Phone page", resizedLibrary.bottom <= resizedViewport.bottom + 1f)
        assertLibraryButtonMargins(resizedLibrary, resizedContactsTab, resizedHistoryTab, resizedFavoritesTab, resizedRefresh)
        assertEditorInsidePanel(resizedScreen, resizedPanel, resizedEditor)
        assertEquals(
            "The same search field stays mounted after IME contraction",
            editorSemanticsId,
            editor.fetchSemanticsNode().id
        )
        assertEquals(
            "Exactly one search TextField exists while the IME is visible",
            1,
            composeTestRule.onAllNodesWithTag("phone_search_editor").fetchSemanticsNodes().size
        )
        assertTrue(
            "Search no longer registers a second Activity-level modal scrim",
            composeTestRule.onAllNodesWithTag("cockpit_modal_scrim").fetchSemanticsNodes().isEmpty()
        )

        composeTestRule.onNodeWithTag("phone_search_close").performClick()
        composeTestRule.waitForIdle()
        assertTrue(
            "Closing search removes only the Phone overlay",
            composeTestRule.onAllNodesWithTag("phone_search_panel").fetchSemanticsNodes().isEmpty() &&
                composeTestRule.onAllNodesWithTag("phone_search_scrim").fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.runOnIdle { imeVisible = false }
        composeTestRule.waitForIdle()
        val returnedEditor = unclippedBounds("phone_search_editor")
        assertSameBounds("The same field returns to its original inline slot", initialSearchEditor, returnedEditor)
        assertEquals("The query remains visible after closing", "Amir سراج", editor.fetchSemanticsNode()
            .config[SemanticsProperties.EditableText].text)

        composeTestRule.onNodeWithTag("phone_tab_history").performClick()
        editor.performClick()
        composeTestRule.waitForIdle()
        editor.assertIsDisplayed()
        editor.assertIsFocused()
        editor.performTextInput("Call")
        assertEditableText("phone_search_editor", "Call")
        editor.performImeAction()
        composeTestRule.waitForIdle()
        assertTrue(
            "IME Search returns the same field to its normal slot",
            composeTestRule.onAllNodesWithTag("phone_search_panel").fetchSemanticsNodes().isEmpty()
        )

        composeTestRule.onNodeWithTag("phone_tab_contacts").performClick()
        editor.performClick()
        composeTestRule.waitForIdle()
        editor.assertIsDisplayed()
        assertEditableText("phone_search_editor", "Amir سراج")
        composeTestRule.onNodeWithTag("phone_search_close").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun liveVehicleAlertShrinksOnlyRouteWhileSinglePhoneSearchEditorStaysInsideItsViewport() {
        val settings = fixtureSettings()
        var imeVisible by mutableStateOf(false)
        var alertVisible by mutableStateOf(false)
        var hidePlatformKeyboard by mutableStateOf<(() -> Unit)?>(null)

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                val keyboardController = LocalSoftwareKeyboardController.current
                val hideKeyboard = remember(keyboardController) {
                    {
                        keyboardController?.hide()
                        Unit
                    }
                }
                SideEffect { hidePlatformKeyboard = hideKeyboard }
                PhoneScreenActivityFixture(settings = settings, imeVisible = imeVisible, alertVisible = alertVisible)
            }
        }

        composeTestRule.waitForIdle()
        val editor = composeTestRule.onNodeWithTag("phone_search_editor")
        editor.assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        editor.assertIsFocused()
        composeTestRule.onNodeWithTag("phone_search_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("phone_search_scrim").assertIsDisplayed()
        editor.performTextInput("alert")
        assertEditableText("phone_search_editor", "alert")
        composeTestRule.runOnIdle { hidePlatformKeyboard?.invoke() }
        composeTestRule.waitForIdle()

        composeTestRule.runOnIdle { imeVisible = true }
        composeTestRule.waitForIdle()
        editor.assertIsFocused()
        assertEditableText("phone_search_editor", "alert")

        val routeBeforeAlert = bounds("phone_test_route_viewport")
        val phoneBeforeAlert = unclippedBounds("phone_screen_viewport")
        val hostBeforeAlert = unclippedBounds("phone_test_modal_host_viewport")
        val panelBeforeAlert = unclippedBounds("phone_search_panel")
        val editorBeforeAlert = unclippedBounds("phone_search_editor")
        assertEditorInsidePanel(phoneBeforeAlert, panelBeforeAlert, editorBeforeAlert)

        composeTestRule.runOnIdle { alertVisible = true }
        composeTestRule.waitForIdle()

        editor.assertIsDisplayed()
        editor.assertIsFocused()
        editor.performTextInput(" query")
        assertEditableText("phone_search_editor", "alert query")

        val alert = bounds("phone_test_vehicle_alert_banner")
        val route = bounds("phone_test_route_viewport")
        val phoneAfterAlert = unclippedBounds("phone_screen_viewport")
        val panelAfterAlert = unclippedBounds("phone_search_panel")
        val editorAfterAlert = unclippedBounds("phone_search_editor")
        assertEquals("Alert is inserted at route-column top", routeBeforeAlert.top, alert.top, 1f)
        assertEquals("Alert keeps route left edge", routeBeforeAlert.left, route.left, 1f)
        assertEquals("Alert keeps route width", routeBeforeAlert.width, route.width, 1f)
        assertTrue("Route starts below alert", route.top >= alert.bottom - 1f)
        assertTrue("Alert moves route viewport down", route.top > routeBeforeAlert.top + 20f)
        assertEquals("Alert does not change route bottom", routeBeforeAlert.bottom, route.bottom, 1f)
        assertTrue("Alert reserves real route height", routeBeforeAlert.height - route.height >= 20f)
        assertTrue("Alert remains above route viewport", alert.bottom <= route.top + 1f)
        assertTrue(
            "The route-owned Phone viewport follows the alert below it",
            phoneAfterAlert.top >= alert.bottom - 1f &&
                phoneAfterAlert.bottom <= route.bottom + 1f &&
                phoneAfterAlert.height < phoneBeforeAlert.height
        )
        assertEditorInsidePanel(phoneAfterAlert, panelAfterAlert, editorAfterAlert)
        assertEquals(
            "The Activity modal host remains independent of route-level alert insertion",
            hostBeforeAlert,
            unclippedBounds("phone_test_modal_host_viewport")
        )
        assertTrue(
            "The route search uses its own scrim, not the Activity modal host",
            composeTestRule.onAllNodesWithTag("cockpit_modal_scrim").fetchSemanticsNodes().isEmpty()
        )

        val library = unclippedBounds("phone_library_panel")
        val contacts = unclippedBounds("phone_tab_contacts")
        val history = unclippedBounds("phone_tab_history")
        val favorites = unclippedBounds("phone_tab_favorites")
        val refresh = unclippedBounds("phone_refresh_data")
        assertLibraryButtonMargins(library, contacts, history, favorites, refresh)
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
        assertTrue("Library actions retain top margin; inset=$topInset", topInset >= minimumInsetPx)
        assertTrue("Library actions retain bottom margin; inset=$bottomInset", bottomInset >= minimumInsetPx)
        assertTrue("Refresh is inset from border; inset=$leftInset", leftInset >= minimumInsetPx)
        assertTrue("Contacts is inset from border; inset=$rightInset", rightInset >= minimumInsetPx)
    }

    private fun assertInlineSearchEditorGeometry(library: Rect, tabs: Rect, frame: Rect, editor: Rect) {
        val minimumFrameHeightPx = with(composeTestRule.density) { (56.dp * 0.88f).toPx() - 1f }
        assertTrue("Inline search editor keeps full height; frame=$frame", frame.height >= minimumFrameHeightPx)
        assertTrue("Search editor stays below the fixed tab row; tabs=$tabs frame=$frame", frame.top >= tabs.bottom - 1f)
        assertTrue(
            "Search frame remains inside the library card",
            frame.left >= library.left - 1f && frame.right <= library.right + 1f &&
                frame.top >= library.top - 1f && frame.bottom <= library.bottom + 1f
        )
        assertTrue(
            "Search editor remains aligned inside its reserved inline slot; frame=$frame editor=$editor",
            editor.left >= frame.left - 1f && editor.right <= frame.right + 1f &&
                editor.top >= frame.top - 1f && editor.bottom <= frame.bottom + 1f
        )
    }

    private fun assertEditorInsidePanel(screen: Rect, panel: Rect, editor: Rect) {
        val minimumEditorHeightPx = with(composeTestRule.density) { (56.dp * 0.88f).toPx() - 1f }
        assertTrue(
            "The Phone-owned search panel stays inside the current route viewport; screen=$screen panel=$panel",
            panel.left >= screen.left - 1f && panel.right <= screen.right + 1f &&
                panel.top >= screen.top - 1f && panel.bottom <= screen.bottom + 1f
        )
        assertTrue(
            "The single focused editor stays fully inside its panel; panel=$panel editor=$editor",
            editor.left >= panel.left - 1f && editor.right <= panel.right + 1f &&
                editor.top >= panel.top - 1f && editor.bottom <= panel.bottom + 1f
        )
        assertTrue("The editor retains its native 56dp height; editor=$editor", editor.height >= minimumEditorHeightPx)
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
    alertVisible: Boolean = false,
    imeHeightDp: Dp = 150.dp
) {
    // Mirrors the Activity parent chain. The shared modal host remains at the Activity root
    // for other forms; Phone search is deliberately owned by the route viewport.
    val imeHeight = if (imeVisible) imeHeightDp else 0.dp
    val imeBottomInsetPx = with(LocalDensity.current) { imeHeight.roundToPx() }
    val modalHostState = remember { CockpitModalHostState() }

    CompositionLocalProvider(LocalCockpitModalHost provides modalHostState) {
        Box(Modifier.width(634.dp).fillMaxHeight()) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets(bottom = imeBottomInsetPx)
            ) { innerPadding ->
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize().padding(innerPadding)
                ) {
                    // Model adjustResize from the Activity root with no reported IME inset.
                    var preImeRootHeightDp by remember { mutableStateOf<Float?>(null) }
                    val effectiveImeInsetDp = resolveEffectiveImeBottomInsetDp(
                        currentRootHeightDp = maxHeight.value,
                        preImeRootHeightDp = preImeRootHeightDp,
                        reportedImeBottomInsetDp = 0f
                    )
                    SideEffect {
                        if (effectiveImeInsetDp <= 1f) preImeRootHeightDp = maxHeight.value
                    }
                    val effectiveImeInset = effectiveImeInsetDp.dp
                    val referenceHeight = cockpitViewportReferenceHeight(
                        availableHeight = maxHeight,
                        imeBottomInsetOverride = effectiveImeInset
                    )
                    val rootMetrics = remember(maxWidth, referenceHeight) {
                        CockpitViewportMetrics(maxWidth.value, referenceHeight.value)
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
                                Modifier.fillMaxWidth().height(rootMetrics.topBarHeight)
                                    .testTag("phone_test_top_status_strip")
                            )
                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                                val pageShellReferenceHeight = cockpitViewportReferenceHeight(
                                    availableHeight = maxHeight,
                                    imeBottomInsetOverride = effectiveImeInset
                                )
                                val pageShellMetrics = remember(maxWidth, pageShellReferenceHeight) {
                                    CockpitViewportMetrics(maxWidth.value, pageShellReferenceHeight.value)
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
                                                imeBottomInsetOverride = effectiveImeInset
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
            Box(Modifier.fillMaxSize().padding(bottom = imeHeight)) {
                Box(Modifier.fillMaxSize().testTag("phone_test_modal_host_viewport")) {
                    CockpitModalOverlayHost(modalHostState, Modifier.fillMaxSize())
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
