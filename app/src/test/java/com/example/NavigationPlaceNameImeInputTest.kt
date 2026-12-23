package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.LauncherSettings
import com.example.model.SavedNavigationDestination
import com.example.ui.components.CockpitModalHostState
import com.example.ui.components.CockpitModalOverlayHost
import com.example.ui.components.CockpitPageViewport
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.cockpitViewportReferenceHeight
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.LocalCockpitModalHost
import com.example.ui.screens.NavigationScreen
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
@Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
class NavigationPlaceNameImeInputTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private fun assertEditableText(fieldTag: String, expected: String) {
        val actual = composeTestRule.onNodeWithTag(fieldTag)
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text
        assertEquals("Editable text must match the exact input", expected, actual)
    }

    @Test
    fun savePlaceNameRetainsExactSequentialInputWithStableRouteMetricsAcrossImeResize() {
        var language by mutableStateOf(AppLanguage.AR)
        var viewportHeight by mutableStateOf(400.dp)
        var imeBottomInset by mutableStateOf(0.dp)
        var observedRouteMetricsHeightDp = 0f
        var routeCompositionCount = 0
        val saveAttempts = mutableListOf<String>()
        val connectivity = ConnectivityState(
            gpsEnabled = true,
            gpsHasFix = true,
            gpsLatitude = 35.7001,
            gpsLongitude = 51.4001,
            gpsAccuracyM = 4.5f
        )

        composeTestRule.activity.setContent {
            val settings = LauncherSettings(language = language)
            QuickCockpitTheme(settings = settings) {
                val modalHost = remember { CockpitModalHostState() }
                BoxWithConstraints(
                    modifier = Modifier.width(634.dp).height(viewportHeight)
                ) {
                    // Model adjustResize: the actual window contracts, while the IME inset
                    // restores the reference height used for responsive geometry.
                    val rootReferenceHeight = cockpitViewportReferenceHeight(maxHeight, imeBottomInset)
                    val rootMetrics = remember(maxWidth, rootReferenceHeight) {
                        CockpitViewportMetrics(
                            widthDp = maxWidth.value,
                            heightDp = rootReferenceHeight.value
                        )
                    }
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides rootMetrics,
                        LocalCockpitModalHost provides modalHost
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            CockpitPageViewport(
                                modifier = Modifier.fillMaxSize(),
                                preserveLayoutMetricsDuringIme = true,
                                imeBottomInsetOverride = imeBottomInset
                            ) {
                                val routeMetrics = LocalCockpitMetrics.current
                                SideEffect {
                                    observedRouteMetricsHeightDp = routeMetrics.heightDp
                                    routeCompositionCount++
                                }
                                NavigationScreen(
                                    navApps = emptyList(),
                                    savedDestinations = emptyList(),
                                    connectivity = connectivity,
                                    hasGpsPermission = true,
                                    settings = settings,
                                    strings = LocalizedStrings.get(language),
                                    loadAppIcon = { _, _ -> null },
                                    onLaunchPreferredNav = {},
                                    onSelectPreferredNav = {},
                                    onOpenGpsSettings = {},
                                    onRequestGpsPermission = {},
                                    onLaunchSearch = { _, _, _ -> },
                                    onLaunchCurrentLocation = {},
                                    onLaunchSavedDestination = { _, _, _ -> },
                                    onSaveCurrentDestination = { name, _, _ ->
                                        saveAttempts += name
                                        saveAttempts.size % 2 == 0
                                    },
                                    onRenameSavedDestination = { _, _ -> true },
                                    onSetDestinationPinned = { _, _ -> true },
                                    onDeleteSavedDestination = {},
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            // The modal host is a root sibling of the route viewport, as in MainActivity.
                            CockpitModalOverlayHost(
                                state = modalHost,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()

        val samples = listOf(
            AppLanguage.AR to "سراج",
            AppLanguage.FA to "چراغ",
            AppLanguage.EN to "Garage"
        )

        samples.forEach { (sampleLanguage, expected) ->
            composeTestRule.runOnIdle {
                language = sampleLanguage
                viewportHeight = 400.dp
                imeBottomInset = 0.dp
            }
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("nav_save_current_location")
                .assertIsDisplayed()
                .performClick()

            val field = composeTestRule.onNodeWithTag("nav_save_place_name")
            field.assertIsDisplayed()
            field.performClick()
            field.performTextClearance()
            field.assertIsFocused()
            val referenceHeightBeforeImeDp = observedRouteMetricsHeightDp
            assertTrue("The Activity test window must expose enough height for IME contraction", referenceHeightBeforeImeDp > 220f)
            val routeCompositionsBeforeTyping = routeCompositionCount

            // Type the first part, then simulate the Activity viewport shrinking
            // while this exact editor remains focused, as it does when the IME opens.
            val initialPart = expected.substring(0, 2)
            initialPart.forEach { character ->
                field.performTextInput(character.toString())
                assertEquals("Keystrokes must not recompose the Navigation route owner", routeCompositionsBeforeTyping, routeCompositionCount)
            }
            assertEditableText("nav_save_place_name", initialPart)

            composeTestRule.runOnIdle {
                viewportHeight = 220.dp
                imeBottomInset = (referenceHeightBeforeImeDp - viewportHeight.value).coerceAtLeast(0f).dp
            }
            composeTestRule.waitForIdle()
            assertEquals(referenceHeightBeforeImeDp, observedRouteMetricsHeightDp, 0.1f)
            field.assertIsDisplayed()
            field.assertIsFocused()
            // Viewport contraction legitimately recomposes the route tree; capture that new
            // baseline so the following assertion isolates keystroke-driven recompositions.
            val routeCompositionsAfterImeResize = routeCompositionCount

            expected.drop(2).forEach { character ->
                field.performTextInput(character.toString())
                assertEquals("IME input must remain local to the hosted editor", routeCompositionsAfterImeResize, routeCompositionCount)
            }
            assertEditableText("nav_save_place_name", expected)

            composeTestRule.runOnIdle {
                viewportHeight = referenceHeightBeforeImeDp.dp
                imeBottomInset = 0.dp
            }
            composeTestRule.waitForIdle()
            field.assertIsFocused()
            assertEditableText("nav_save_place_name", expected)

            // The first save is deliberately rejected to force a route-owner error update.
            // The modal-local draft must survive that parent recomposition unchanged.
            composeTestRule.onNodeWithTag("nav_save_place_confirm")
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()
            assertEditableText("nav_save_place_name", expected)
            assertEquals(expected, saveAttempts.last())

            composeTestRule.onNodeWithTag("nav_save_place_confirm")
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()
            assertEquals(
                "The retried save must receive the exact sequentially entered text",
                expected,
                saveAttempts.last()
            )
            assertEquals(listOf(expected, expected), saveAttempts.takeLast(2))
        }
    }
    @Test
    fun renamePlaceNameUsesTheHostedModalDraftAndPassesExactText() {
        val language = AppLanguage.AR
        val settings = LauncherSettings(language = language)
        val original = SavedNavigationDestination(
            id = "place-to-rename",
            name = "المنزل",
            latitude = 35.7001,
            longitude = 51.4001,
            createdAtMs = 1L
        )
        val renameAttempts = mutableListOf<Pair<String, String>>()
        val connectivity = ConnectivityState(
            gpsEnabled = true,
            gpsHasFix = true,
            gpsLatitude = 35.7001,
            gpsLongitude = 51.4001,
            gpsAccuracyM = 4.5f
        )

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                val modalHost = remember { CockpitModalHostState() }
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 634f,
                        heightDp = 400f
                    ),
                    LocalCockpitModalHost provides modalHost
                ) {
                    Box(
                        Modifier.width(634.dp).height(400.dp)
                    ) {
                        NavigationScreen(
                            navApps = emptyList(),
                            savedDestinations = listOf(original),
                            connectivity = connectivity,
                            hasGpsPermission = true,
                            settings = settings,
                            strings = LocalizedStrings.get(language),
                            loadAppIcon = { _, _ -> null },
                            onLaunchPreferredNav = {},
                            onSelectPreferredNav = {},
                            onOpenGpsSettings = {},
                            onRequestGpsPermission = {},
                            onLaunchSearch = { _, _, _ -> },
                            onLaunchCurrentLocation = {},
                            onLaunchSavedDestination = { _, _, _ -> },
                            onSaveCurrentDestination = { _, _, _ -> true },
                            onRenameSavedDestination = { id, name ->
                                renameAttempts += id to name
                                true
                            },
                            onSetDestinationPinned = { _, _ -> true },
                            onDeleteSavedDestination = {},
                            modifier = Modifier.fillMaxSize()
                        )
                        CockpitModalOverlayHost(
                            state = modalHost,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_saved_destination_menu_${original.id}")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.onNodeWithTag("nav_saved_destination_edit_${original.id}")
            .performClick()

        val field = composeTestRule.onNodeWithTag("nav_rename_place_name")
        field.assertIsDisplayed()
        field.performClick()
        field.performTextClearance()
        field.performTextInput("موقع بديل")
        assertEditableText("nav_rename_place_name", "موقع بديل")

        composeTestRule.onNodeWithTag("nav_rename_place_confirm")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(original.id to "موقع بديل"), renameAttempts)
    }

}
