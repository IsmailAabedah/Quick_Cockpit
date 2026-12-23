package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.unit.dp
import com.example.model.AppCategory
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.LauncherSettings
import com.example.model.SavedNavigationDestination
import com.example.model.ThemePalette
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.screens.NavigationScreen
import com.example.ui.screens.ThemeNavQuickCard
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class NavigationThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()


    private fun assertTagAbsent(tag: String) {
        val count = composeTestRule.onAllNodesWithTag(tag).fetchSemanticsNodes().size
        assertEquals("Expected no node with tag $tag", 0, count)
    }

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    private val navigationApp = AppInfo(
        packageName = "org.rajman.neshan.traffic.tehran.navigator",
        activityName = "org.rajman.neshan.ui.MainActivity",
        label = "Neshan",
        category = AppCategory.NAVIGATION,
        isSystemApp = false,
        isFactoryZhongHong = false,
        isNavigation = true
    )

    private val connectivity = ConnectivityState(
        gpsEnabled = true,
        gpsHasFix = true,
        gpsSpeedKmh = 35,
        gpsBearingDeg = 92f,
        gpsLatitude = 35.7001,
        gpsLongitude = 51.4001,
        gpsAccuracyM = 4.5f,
        networkAvailable = true
    )

    @Test
    fun navigationHubSurfacesRenderAcrossAllThemesAndKeepCoreActions() {
        palettes.forEach { palette ->
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette
            )
            val saved = SavedNavigationDestination(
                id = "home",
                name = "Home",
                latitude = 35.701,
                longitude = 51.401,
                createdAtMs = 1_000L
            )
            var preferredLaunchCount = 0
            var currentLocationLaunchCount = 0
            var savedDestinationLaunchCount = 0
            var selectedNavigationPackage = ""
            var searchedQuery = ""
            var searchedLatitude: Double? = null
            var searchedLongitude: Double? = null

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(
                            widthDp = 634f,
                            heightDp = 400f
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 634.dp, height = 400.dp)
                                .testTag("navigation_test_viewport")
                        ) {
                            NavigationScreen(
                                navApps = listOf(navigationApp),
                                savedDestinations = listOf(saved),
                                connectivity = connectivity,
                                hasGpsPermission = true,
                                settings = settings,
                                strings = LocalizedStrings.get(AppLanguage.AR),
                                loadAppIcon = { _, _ -> null },
                                onLaunchPreferredNav = { preferredLaunchCount++ },
                                onSelectPreferredNav = { selectedNavigationPackage = it },
                                onOpenGpsSettings = {},
                                onRequestGpsPermission = {},
                                onLaunchSearch = { query, latitude, longitude ->
                                    searchedQuery = query
                                    searchedLatitude = latitude
                                    searchedLongitude = longitude
                                },
                                onLaunchCurrentLocation = { currentLocationLaunchCount++ },
                                onLaunchSavedDestination = { _, _, _ -> savedDestinationLaunchCount++ },
                                onSaveCurrentDestination = { _, _, _ -> true },
                                onRenameSavedDestination = { _, _ -> true },
                                onSetDestinationPinned = { _, _ -> true },
                                onDeleteSavedDestination = {},
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("navigation_test_viewport").assertIsDisplayed()
            assertTagAbsent("nav_phone_link_button")
            assertTagAbsent("nav_gps_settings_button")
            composeTestRule.onNodeWithTag("nav_gps_location_card").assertIsDisplayed()
            composeTestRule.onNodeWithTag("nav_direction_compass").assertIsDisplayed()
            composeTestRule.onNodeWithTag("nav_preferred_app_selector")
                .assertIsDisplayed()
                .performClick()
            composeTestRule.onNodeWithTag("nav_app_choice_${navigationApp.packageName}")
                .assertIsDisplayed()
                .performClick()
            composeTestRule.onNodeWithTag("nav_hub_launch_btn")
                .assertIsDisplayed()
                .performClick()
            val nearbyCategories = listOf(
                "nav_category_fuel" to "پمپ بنزین",
                "nav_category_workshop" to "تعمیرگاه",
                "nav_category_parking" to "پارکینگ",
                "nav_category_food" to "رستوران",
                "nav_category_hospital" to "بیمارستان"
            )
            nearbyCategories.forEach { (tag, expectedQuery) ->
                composeTestRule.onNodeWithTag(tag).performClick()
                assertEquals("Nearby category $tag must preserve its search term", expectedQuery, searchedQuery)
                assertEquals("Nearby search must retain the current GPS latitude", 35.7001, searchedLatitude ?: Double.NaN, 0.000001)
                assertEquals("Nearby search must retain the current GPS longitude", 51.4001, searchedLongitude ?: Double.NaN, 0.000001)
            }
            composeTestRule.onNodeWithTag("nav_saved_destination_open_home").performClick()
            assertEquals("Saved destination launch must remain connected", 1, savedDestinationLaunchCount)
            composeTestRule.onNodeWithTag("nav_current_location_btn")
                .assertIsDisplayed()
                .performClick()
            composeTestRule.onNodeWithTag("nav_save_current_location").assertIsDisplayed()
            composeTestRule.onNodeWithTag("nav_save_current_location").performClick()
            composeTestRule.onNodeWithTag("nav_save_place_name").performTextClearance()
            composeTestRule.onNodeWithTag("nav_save_place_name").performTextInput("Workshop")
            composeTestRule.onNodeWithTag("nav_save_place_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("nav_save_place_name").assertTextContains("Workshop")
            composeTestRule.onNodeWithTag("nav_save_place_cancel").performClick()
            composeTestRule.onNodeWithTag("nav_saved_destination_menu_home").performClick()
            composeTestRule.onNodeWithTag("nav_saved_destination_pin_home").performClick()
            composeTestRule.onNodeWithTag("nav_saved_destination_menu_home").performClick()
            composeTestRule.onNodeWithTag("nav_saved_destination_edit_home").performClick()
            composeTestRule.onNodeWithTag("nav_rename_place_name").performTextClearance()
            composeTestRule.onNodeWithTag("nav_rename_place_name").performTextInput("House")
            composeTestRule.onNodeWithTag("nav_rename_place_confirm").performClick()
            composeTestRule.onNodeWithTag("nav_saved_destination_menu_home").performClick()
            composeTestRule.onNodeWithTag("nav_saved_destination_delete_home").performClick()
            composeTestRule.onNodeWithTag("nav_delete_confirmation_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("nav_delete_cancel").performClick()
            composeTestRule.onNodeWithTag("nav_destination_search").performTextClearance()
            composeTestRule.onNodeWithTag("nav_destination_search").performTextInput("pharmacy")
            composeTestRule.onNodeWithTag("nav_destination_search").performImeAction()
            assertEquals("Typed destination searches must not be forced into nearby mode", null, searchedLatitude)
            assertEquals("Typed destination searches must not be forced into nearby mode", null, searchedLongitude)
            composeTestRule.onNodeWithTag("nav_saved_destination_home").assertIsDisplayed()

            assertEquals("Preferred navigation launch must remain connected for $palette", 1, preferredLaunchCount)
            assertEquals("Preferred-app selection must remain connected for $palette", navigationApp.packageName, selectedNavigationPackage)
            assertEquals("Search text must be forwarded unchanged for $palette", "pharmacy", searchedQuery)
            assertEquals("Current-location guidance must remain connected for $palette", 1, currentLocationLaunchCount)
        }
    }


    @Test
    @Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
    fun gpsRecoveryActionMatchesPermissionAndProviderState() {
        var permissionRequests = 0
        var settingsRequests = 0
        val settings = LauncherSettings(language = AppLanguage.AR)

        fun render(hasPermission: Boolean, gpsEnabled: Boolean) {
            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(
                            widthDp = 634f,
                            heightDp = 400f
                        )
                    ) {
                        Box(Modifier.size(width = 634.dp, height = 400.dp)) {
                            NavigationScreen(
                                navApps = listOf(navigationApp),
                                savedDestinations = emptyList(),
                                connectivity = ConnectivityState(gpsEnabled = gpsEnabled),
                                hasGpsPermission = hasPermission,
                                settings = settings,
                                strings = LocalizedStrings.get(AppLanguage.AR),
                                loadAppIcon = { _, _ -> null },
                                onLaunchPreferredNav = {},
                                onSelectPreferredNav = {},
                                onOpenGpsSettings = { settingsRequests++ },
                                onRequestGpsPermission = { permissionRequests++ },
                                onLaunchSearch = { _, _, _ -> },
                                onLaunchCurrentLocation = {},
                                onLaunchSavedDestination = { _, _, _ -> },
                                onSaveCurrentDestination = { _, _, _ -> true },
                                onRenameSavedDestination = { _, _ -> true },
                                onSetDestinationPinned = { _, _ -> true },
                                onDeleteSavedDestination = {}
                            )
                        }
                    }
                }
            }
        }

        render(hasPermission = false, gpsEnabled = false)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_gps_settings_button")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, permissionRequests)
        assertEquals(0, settingsRequests)

        render(hasPermission = true, gpsEnabled = false)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_gps_settings_button")
            .assertIsDisplayed()
            .performClick()
        assertEquals(1, permissionRequests)
        assertEquals(1, settingsRequests)

        render(hasPermission = true, gpsEnabled = true)
        composeTestRule.waitForIdle()
        assertTagAbsent("nav_gps_settings_button")
    }

    @Test
    fun dashboardNavigationQuickCardKeepsSeparateLaunchAndHubActionsAcrossAllThemes() {
        palettes.forEach { palette ->
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette
            )
            var directLaunchCount = 0
            var hubOpenCount = 0

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(
                            widthDp = 634f,
                            heightDp = 400f
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 634.dp, height = 90.dp)
                                .testTag("navigation_quick_card_test_viewport")
                        ) {
                            ThemeNavQuickCard(
                                preferredNavApp = navigationApp,
                                gpsHasFix = true,
                                gpsEnabled = true,
                                strings = LocalizedStrings.get(AppLanguage.AR),
                                loadAppIcon = { _, _ -> null },
                                onLaunchNav = { directLaunchCount++ },
                                onOpenNavHub = { hubOpenCount++ },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("theme_nav_card")
                .assertIsDisplayed()
                .performClick()
            composeTestRule.onNodeWithTag("theme_nav_hub_btn")
                .assertIsDisplayed()
                .performClick()

            assertEquals("Quick card must launch the preferred navigation app for $palette", 1, directLaunchCount)
            assertEquals("Quick card hub action must stay separate for $palette", 1, hubOpenCount)
        }
    }
}
