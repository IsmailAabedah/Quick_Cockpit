package com.example

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import com.example.model.AppLanguage
import com.example.model.DashboardLayoutType
import com.example.vehicle.SimulationPreset
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class CockpitUiRedesignTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun navigationHubOpensAndDisplaysLaunchControlsOn952x600() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_navigation").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_hub_launch_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_destination_search").assertIsDisplayed()
    }

    @Test
    fun navigationCompassAndSavedPlacesRemainReachableWithArabicLabelsOn952x600() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val originalLanguage = vm.settings.value.language
        val testDestinationName = "اختبار الملاحة"
        vm.savedNavigationDestinations.value
            .filter { it.name == testDestinationName }
            .forEach { vm.deleteNavigationDestination(it.id) }
        composeTestRule.runOnUiThread {
            vm.updateSettings { it.copy(language = AppLanguage.AR) }
            vm.saveNavigationDestination(testDestinationName, 35.6892, 51.3890)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            vm.settings.value.language == AppLanguage.AR &&
                vm.savedNavigationDestinations.value.any { it.name == testDestinationName }
        }
        val savedId = vm.savedNavigationDestinations.value.first { it.name == testDestinationName }.id

        composeTestRule.onNodeWithTag("nav_navigation").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_direction_compass").assertIsDisplayed()
        val ignitionUnit = if (vm.liveTrip.value.ignitionElapsedSec >= 3_600L) "س" else "د"
        composeTestRule.onNodeWithTag("nav_ignition_time_value").assertTextContains(ignitionUnit)
        composeTestRule.onNodeWithTag("nav_saved_destinations_panel")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_saved_destination_$savedId")
            .performScrollTo()
            .assertIsDisplayed()

        composeTestRule.runOnUiThread {
            vm.deleteNavigationDestination(savedId)
            vm.updateSettings { it.copy(language = originalLanguage) }
        }
    }

    @Test
    fun tpmsWarningDoesNotOverlayVehiclePreviewAcrossAllThemes() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]

        // Ensure normal tire pressures
        composeTestRule.runOnUiThread {
            vm.applySimulationPreset(SimulationPreset.CITY_DRIVE_D)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.vehicleState.value.tpms.wheels.none { it.hasWarning || it.pressureStatus in 1..4 }
        }
        composeTestRule.waitForIdle()

        // Verify ALL 6 dashboard layouts render without clipping primary nav/media controls and HIDE TPMS
        DashboardLayoutType.entries.forEach { layout ->
            val expectedNavTag = when (layout) {
                DashboardLayoutType.LUXURY_COCKPIT,
                DashboardLayoutType.SPORT_DIGITAL,
                DashboardLayoutType.INFORMATION_TRIP -> "theme_nav_card"
                DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "classic_nav_button"
                DashboardLayoutType.MINIMAL_DRIVE -> "minimal_nav_button"
                DashboardLayoutType.WIDE_MEDIA -> "wide_nav_button"
            }

            composeTestRule.runOnUiThread {
                vm.applyDashboardLayout(layout)
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                vm.settings.value.layout == layout &&
                    composeTestRule.onAllNodesWithTag(expectedNavTag).fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("nav_home").assertIsDisplayed()
            composeTestRule.onNodeWithTag("dashboard_tpms_alert").assertDoesNotExist()
            composeTestRule.onNodeWithTag("media_play_pause_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag(expectedNavTag).assertIsDisplayed()
        }

        // Low pressure still highlights the vehicle tile, but sensor pills stay off the 3D preview.
        composeTestRule.runOnUiThread {
            vm.applyDashboardLayout(DashboardLayoutType.LUXURY_COCKPIT)
            vm.applySimulationPreset(SimulationPreset.TPMS_LOW_WARNING)
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.settings.value.layout == DashboardLayoutType.LUXURY_COCKPIT &&
                vm.vehicleState.value.tpms.wheels.any { it.hasWarning || it.pressureStatus in 1..4 }
        }
        composeTestRule.onNodeWithTag("dashboard_tpms_alert").assertDoesNotExist()
        composeTestRule.onNodeWithTag("dashboard_nav_trip_tile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_trip_distance_metric").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_trip_avg_speed_metric").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_trip_time_metric").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_vehicle_tile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_source_radio").assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_source_usb_music").assertIsDisplayed()
    }

    @Test
    fun customHomeLayoutShowsOnlySelectedModulesOn952x600() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        composeTestRule.runOnUiThread {
            vm.updateSettings {
                it.copy(
                    layout = DashboardLayoutType.LUXURY_COCKPIT,
                    homeCustomLayoutEnabled = true,
                    homeModuleOrder = "speed,vehicle,media,navigation"
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.settings.value.homeCustomLayoutEnabled &&
                vm.settings.value.homeModuleOrder == "speed,vehicle,media,navigation"
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("premium_home_module_grid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_speed_tile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_vehicle_tile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_nav_tile").assertIsDisplayed()
        assertTrue(composeTestRule.onAllNodesWithTag("dashboard_sensors_tile").fetchSemanticsNodes().isEmpty())
        assertTrue(composeTestRule.onAllNodesWithTag("dashboard_trip_tile").fetchSemanticsNodes().isEmpty())
        composeTestRule.onNodeWithTag("media_play_pause_button").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            vm.updateSettings {
                it.copy(
                    homeCustomLayoutEnabled = false,
                    homeModuleOrder = "speed,vehicle,media,navigation,sensors,trip"
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            !vm.settings.value.homeCustomLayoutEnabled
        }
    }

    @Test
    fun allRedesignedScreensRenderCleanlyOnCompactHeadUnit() {
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nav_home").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_navigation").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_apps").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_media").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_vehicle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_trip").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_phone").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_vehicle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hood_preview_toggle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("reset_camera_btn").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_media").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_tab_iptv").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_trip").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_trips").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_fuel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_maintenance").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_fuel").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("save_fuel_log_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_analytics_total_cost").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_analytics_total_liters").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_analytics_avg_consumption").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_analytics_cost_per_km").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_phone").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_factory_dialer_btn").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_apps").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_view_toggle").assertIsDisplayed()
    }
}
