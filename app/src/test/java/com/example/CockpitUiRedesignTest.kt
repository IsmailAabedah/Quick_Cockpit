package com.example

import android.os.Looper
import com.example.CockpitRoute
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.lifecycle.ViewModelProvider
import com.example.model.AppCategory
import com.example.model.AppInfo
import com.example.model.AppDrawerStartTab
import com.example.model.AppLanguage
import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AlertType
import com.example.model.DashboardLayoutType
import com.example.model.GaugeStyle
import com.example.model.LauncherSettings
import com.example.model.VehicleState
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.CockpitPageViewport
import com.example.ui.components.CockpitNavRail
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.VehicleAlertCenterHost
import com.example.ui.screens.AppDrawerScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.VehicleDetailsScreen
import com.example.ui.screens.selectDashboardAlert
import com.example.ui.strings.LocalizedStrings
import com.example.vehicle.SimulationPreset
import org.junit.Assert.assertTrue
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class CockpitUiRedesignTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun appGridLongPressOpensOptionsWithoutPerTileOverflowButton() {
        val testApp = AppInfo(
            packageName = "com.example.testapp",
            activityName = "com.example.testapp.MainActivity",
            label = "Test App",
            category = AppCategory.USER_APPS,
            isSystemApp = false,
            isFactoryZhongHong = false
        )

        composeTestRule.activity.setContent {
            MaterialTheme {
                AppDrawerScreen(
                    apps = listOf(testApp),
                    language = AppLanguage.AR,
                    defaultStartTab = AppDrawerStartTab.ALL,
                    strings = LocalizedStrings.get(AppLanguage.AR),
                    loadAppIcon = { _, _ -> null },
                    onLaunchApp = {},
                    onToggleFavorite = {},
                    onOpenAppInfo = {},
                    onRequestUninstall = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("app_grid_options_button").assertCountEquals(0)
        composeTestRule.onNodeWithTag("app_grid_item")
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.OnLongClick) { it() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_options_dialog").assertIsDisplayed()
    }

    @Test
    fun homeDashboardKeepsSpeedUnitVisibleWithoutPinnedAppDock() {
        composeTestRule.activity.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                ) {
                            DashboardScreen(
                                vehicleState = com.example.model.VehicleState(),
                                mediaState = com.example.model.MediaState(),
                                liveTrip = com.example.model.LiveTripMetrics(),
                                settings = com.example.model.LauncherSettings(
                                    layout = DashboardLayoutType.LUXURY_COCKPIT,
                                    homeCustomLayoutEnabled = false
                                ),
                                previewLayout = null,
                                strings = LocalizedStrings.get(AppLanguage.AR),
                                loadAppIcon = { _, _ -> null },
                                onApplyPreview = {},
                                onCancelPreview = {},
                                onSelectMediaSource = {},
                                onPlayPause = {},
                                onNext = {},
                                onPrev = {},
                                onOpenFactoryMedia = {},
                                onLaunchNav = {},
                                onLaunchPhoneLink = {},
                                onNavigate = {}
                            )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("premium_home_module_grid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_speed_tile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("speedometer_unit_label", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("premium_home_app_dock").assertCountEquals(0)
    }

    @Test
    fun defaultDashboardReservesGlobalAlertBannerSpaceWithoutClippingFourPanels() {
        val activeAlert = ActiveAlert(
            id = "dashboard_door_warning",
            type = AlertType.DOOR_FR_OPEN,
            severity = AlertSeverity.WARNING,
            titleKey = "front_door",
            message = "Front door open",
            triggeredAtMs = 10L
        )

        val alertState = mutableStateOf(listOf(activeAlert))
        composeTestRule.activity.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(widthDp = 634f, heightDp = 400f),
                    LocalLayoutDirection provides LayoutDirection.Rtl
                ) {
                    // Constrain the fixture to the head unit's 952x600 px / 634x400 dp viewport.
                    Box(modifier = Modifier.size(width = 634.dp, height = 400.dp)) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(Modifier.fillMaxWidth().height(44.dp))

                            BoxWithConstraints(
                                modifier = Modifier.weight(1f).fillMaxWidth().testTag("alert_page_shell")
                            ) {
                                val rootMetrics = LocalCockpitMetrics.current
                                val pageShellMetrics = CockpitViewportMetrics(
                                    widthDp = maxWidth.value,
                                    heightDp = maxHeight.value
                                )
                                CompositionLocalProvider(LocalCockpitMetrics provides pageShellMetrics) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.spacedBy(pageShellMetrics.sectionGap)
                                    ) {
                                        CockpitNavRail(
                                            currentRoute = CockpitRoute.DASHBOARD,
                                            strings = LocalizedStrings.get(AppLanguage.AR),
                                            onNavigate = {},
                                            modifier = Modifier.testTag("alert_nav_rail")
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                                .testTag("alert_content_column"),
                                            verticalArrangement = Arrangement.spacedBy(rootMetrics.sectionGap)
                                        ) {
                                            if (alertState.value.isNotEmpty()) {
                                                CompositionLocalProvider(LocalCockpitMetrics provides rootMetrics) {
                                                    VehicleAlertCenterHost(
                                                        activeAlerts = alertState.value,
                                                        vehicleState = VehicleState(),
                                                        settings = LauncherSettings(language = AppLanguage.AR),
                                                        strings = LocalizedStrings.get(AppLanguage.AR),
                                                        onOpenNotificationCenter = {}
                                                    )
                                                }
                                            }
                                            CockpitPageViewport(
                                                modifier = Modifier.weight(1f).fillMaxWidth()
                                                    .testTag("alert_route_viewport"),
                                                minimumLayoutScale = 1f,
                                                widthMetricsOverrideDp = pageShellMetrics.widthDp
                                            ) {
                                                DashboardScreen(
                                                    vehicleState = VehicleState(),
                                                    mediaState = com.example.model.MediaState(),
                                                    liveTrip = com.example.model.LiveTripMetrics(),
                                                    settings = LauncherSettings(
                                                        layout = DashboardLayoutType.LUXURY_COCKPIT,
                                                        gaugeStyle = GaugeStyle.CIRCULAR,
                                                        homeCustomLayoutEnabled = false,
                                                        showVehicleGraphic = true,
                                                        showMediaCard = true,
                                                        showTripCard = true,
                                                        homeShowNavShortcut = true
                                                    ),
                                                    previewLayout = null,
                                                    strings = LocalizedStrings.get(AppLanguage.AR),
                                                    loadAppIcon = { _, _ -> null },
                                                    onApplyPreview = {},
                                                    onCancelPreview = {},
                                                    onSelectMediaSource = {},
                                                    onPlayPause = {},
                                                    onNext = {},
                                                    onPrev = {},
                                                    onOpenFactoryMedia = {},
                                                    onLaunchNav = {},
                                                    onLaunchPhoneLink = {},
                                                    onNavigate = {}
                                                    )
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

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vehicle_alert_global_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_home_viewport").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_speed_tile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_vehicle_tile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_speed_gauge", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("gear_selector_strip", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_play_pause_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("dashboard_nav_trip_tile").assertIsDisplayed()

        val bannerBounds = composeTestRule.onNodeWithTag("vehicle_alert_global_banner")
            .fetchSemanticsNode().boundsInRoot
        val viewportBounds = composeTestRule.onNodeWithTag("dashboard_home_viewport")
            .fetchSemanticsNode().boundsInRoot
        val dashboardTop = viewportBounds.top
        assertTrue("Dashboard must begin below the reserved alert banner", dashboardTop >= bannerBounds.bottom)
        val navigationTileBounds = composeTestRule.onNodeWithTag("dashboard_nav_trip_tile", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val speedTileBounds = composeTestRule.onNodeWithTag("dashboard_speed_tile", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val speedGaugeBounds = composeTestRule.onNodeWithTag("dashboard_speed_gauge", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val speedGearBounds = composeTestRule.onNodeWithTag("gear_selector_strip", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Enlarged speedometer must remain between the tile header and gearbox strip; " +
                "tile=$speedTileBounds gauge=$speedGaugeBounds gear=$speedGearBounds",
            speedGaugeBounds.width > 0f &&
                speedGaugeBounds.height > 0f &&
                speedGaugeBounds.left >= speedTileBounds.left - 1f &&
                speedGaugeBounds.right <= speedTileBounds.right + 1f &&
                speedGaugeBounds.top >= speedTileBounds.top - 1f &&
                speedGaugeBounds.bottom <= speedGearBounds.top + 1f
        )
        assertTrue(
            "Gearbox strip must remain fully inside the speed tile after enlargement; " +
                "tile=$speedTileBounds gear=$speedGearBounds",
            speedGearBounds.top >= speedGaugeBounds.bottom - 1f &&
                speedGearBounds.bottom <= speedTileBounds.bottom + 1f
        )
        val speedContentBounds = composeTestRule.onNodeWithTag(
            "dashboard_speed_content_region",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val speedTitleBounds = composeTestRule.onNodeWithTag(
            "dashboard_speed_header_title",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val speedBadgeBounds = composeTestRule.onNodeWithTag(
            "dashboard_speed_header_badge",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val speedGearSurfaceBounds = composeTestRule.onNodeWithTag(
            "dashboard_speed_gear_surface",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val dialCanvasBounds = composeTestRule.onNodeWithTag(
            "circular_speedometer_dial_canvas",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val dialDiameter = minOf(dialCanvasBounds.width, dialCanvasBounds.height)
        val visibleDialLeft = dialCanvasBounds.center.x - dialDiameter / 2f
        val visibleDialRight = dialCanvasBounds.center.x + dialDiameter / 2f
        val visibleDialTop = dialCanvasBounds.center.y - dialDiameter / 2f
        val visibleDialBottom = dialCanvasBounds.center.y + dialDiameter / 2f
        val density = composeTestRule.activity.resources.displayMetrics.density
        val expectedGearClearancePx = 4f * density
        val expectedDialCenterY = (
            speedContentBounds.top + speedGearSurfaceBounds.top - expectedGearClearancePx
        ) / 2f

        assertTrue(
            "Circular gauge viewport must begin at the header-row top and stop 4dp above the gearbox; " +
                "gauge=$speedGaugeBounds content=$speedContentBounds gearSurface=$speedGearSurfaceBounds",
            kotlin.math.abs(speedGaugeBounds.top - speedContentBounds.top) <= 1.5f &&
                kotlin.math.abs(
                    speedGaugeBounds.bottom - (speedGearSurfaceBounds.top - expectedGearClearancePx)
                ) <= 1.5f
        )
        assertTrue(
            "The dial must be centred inside the reduced viewport and keep 4dp gearbox clearance; " +
                "dial=$dialCanvasBounds content=$speedContentBounds gearSurface=$speedGearSurfaceBounds",
            kotlin.math.abs(dialCanvasBounds.center.y - expectedDialCenterY) <= 1.5f * density &&
                visibleDialTop >= speedContentBounds.top - 1f &&
                visibleDialBottom <= speedGearSurfaceBounds.top - expectedGearClearancePx + 1f
        )
        val dialOverlapsTitle =
            visibleDialLeft < speedTitleBounds.right &&
                visibleDialRight > speedTitleBounds.left &&
                visibleDialTop < speedTitleBounds.bottom &&
                visibleDialBottom > speedTitleBounds.top
        val dialOverlapsBadge =
            visibleDialLeft < speedBadgeBounds.right &&
                visibleDialRight > speedBadgeBounds.left &&
                visibleDialTop < speedBadgeBounds.bottom &&
                visibleDialBottom > speedBadgeBounds.top
        assertTrue(
            "The visible circle must remain clear of the measured title and source badge; " +
                "dial=$dialCanvasBounds title=$speedTitleBounds badge=$speedBadgeBounds",
            !dialOverlapsTitle && !dialOverlapsBadge
        )
        assertTrue(
            "The gearbox wrapper must remain fully inside the padded speed content.",
            speedGearSurfaceBounds.top >= speedContentBounds.top &&
                speedGearSurfaceBounds.bottom <= speedContentBounds.bottom + 1f &&
                kotlin.math.abs(speedGearSurfaceBounds.height - 32f * density) <= 1.5f * density
        )
        val requiredTags = listOf(
            "dashboard_speed_tile",
            "dashboard_vehicle_tile",
            "media_play_pause_button",
            "dashboard_nav_trip_tile",
            "dashboard_trip_distance_metric",
            "dashboard_trip_avg_speed_metric",
            "dashboard_trip_time_metric"
        )
        requiredTags.forEach { tag ->
            val itemBounds = composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            val containerBounds = if (tag.startsWith("dashboard_trip_")) {
                navigationTileBounds
            } else {
                viewportBounds
            }
            assertTrue(
                "$tag must have non-zero visible bounds inside its container. item=$itemBounds container=$containerBounds viewport=$viewportBounds",
                itemBounds.width > 0f && itemBounds.height > 0f &&
                    itemBounds.left >= containerBounds.left - 1f &&
                    itemBounds.top >= containerBounds.top - 1f &&
                    itemBounds.right <= containerBounds.right + 1f &&
                    itemBounds.bottom <= containerBounds.bottom + 1f
            )
        }

        val shellBounds = composeTestRule.onNodeWithTag("alert_page_shell")
            .fetchSemanticsNode().boundsInRoot
        val contentColumnBounds = composeTestRule.onNodeWithTag("alert_content_column")
            .fetchSemanticsNode().boundsInRoot
        val railBoundsBeforeClear = composeTestRule.onNodeWithTag("alert_nav_rail")
            .fetchSemanticsNode().boundsInRoot
        val routeBoundsBeforeClear = composeTestRule.onNodeWithTag("alert_route_viewport")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "The alert banner must fill the route-content column without crossing over the RTL navigation rail; " +
                "banner=$bannerBounds content=$contentColumnBounds rail=$railBoundsBeforeClear",
            kotlin.math.abs(bannerBounds.left - contentColumnBounds.left) <= 1f &&
                kotlin.math.abs(bannerBounds.right - contentColumnBounds.right) <= 1f &&
                bannerBounds.right < railBoundsBeforeClear.left
        )
        assertTrue(
            "The navigation rail must retain the full page-shell height while the alert is visible; " +
                "shell=$shellBounds rail=$railBoundsBeforeClear",
            railBoundsBeforeClear.top <= shellBounds.top + 1f &&
                railBoundsBeforeClear.bottom >= shellBounds.bottom - 1f
        )

        composeTestRule.runOnUiThread { alertState.value = emptyList() }
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithTag("vehicle_alert_global_banner").assertCountEquals(0)
        val railBoundsAfterClear = composeTestRule.onNodeWithTag("alert_nav_rail")
            .fetchSemanticsNode().boundsInRoot
        val routeBoundsAfterClear = composeTestRule.onNodeWithTag("alert_route_viewport")
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Clearing an alert must not resize or shift the navigation rail; before=$railBoundsBeforeClear after=$railBoundsAfterClear",
            kotlin.math.abs(railBoundsBeforeClear.left - railBoundsAfterClear.left) <= 1f &&
                kotlin.math.abs(railBoundsBeforeClear.top - railBoundsAfterClear.top) <= 1f &&
                kotlin.math.abs(railBoundsBeforeClear.right - railBoundsAfterClear.right) <= 1f &&
                kotlin.math.abs(railBoundsBeforeClear.bottom - railBoundsAfterClear.bottom) <= 1f
        )
        assertTrue(
            "Clearing the banner must return the reserved height to the route viewport; " +
                "before=$routeBoundsBeforeClear after=$routeBoundsAfterClear",
            routeBoundsAfterClear.height > routeBoundsBeforeClear.height + 1f &&
                routeBoundsAfterClear.top < routeBoundsBeforeClear.top
        )
    }

    @Test
    fun globalAlertBannerOpensNotificationCenterWithoutFloatingDialog() {
        val critical = ActiveAlert(
            id = "moving_door",
            type = AlertType.DANGEROUS_DOOR_WHILE_MOVING,
            severity = AlertSeverity.CRITICAL,
            titleKey = "danger_door",
            message = "Door open while moving",
            triggeredAtMs = 10L
        )
        val warning = ActiveAlert(
            id = "front_door",
            type = AlertType.DOOR_FR_OPEN,
            severity = AlertSeverity.WARNING,
            titleKey = "front_door",
            message = "Front door open",
            triggeredAtMs = 5L
        )

        var notificationCenterOpened = false
        composeTestRule.activity.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                ) {
                    VehicleAlertCenterHost(
                        activeAlerts = listOf(
                            warning,
                            critical,
                            ActiveAlert(
                                id = "overspeed",
                                type = AlertType.OVERSPEED,
                                severity = AlertSeverity.WARNING,
                                titleKey = "overspeed",
                                message = "Overspeed",
                                triggeredAtMs = 8L
                            )
                        ),
                        vehicleState = VehicleState(),
                        settings = LauncherSettings(language = AppLanguage.AR),
                        strings = LocalizedStrings.get(AppLanguage.AR),
                        onOpenNotificationCenter = { notificationCenterOpened = true }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vehicle_alert_global_banner")
            .assertIsDisplayed()
            .assertTextContains("باب مفتوح أثناء حركة السيارة")
        // The banner is a single merged clickable semantics node, so assert the
        // rendered badge value through the banner's merged text rather than a child node.
        composeTestRule.onNodeWithTag("vehicle_alert_global_banner")
            .assertTextContains("2")
        composeTestRule.onNodeWithTag("vehicle_alert_global_banner").performClick()
        composeTestRule.waitForIdle()

        assertTrue(notificationCenterOpened)
        composeTestRule.onAllNodesWithTag("vehicle_alert_center_dialog").assertCountEquals(0)
    }

    @Test
    fun criticalDashboardAlertTakesPriorityOverEarlierWarnings() {
        val warning = ActiveAlert(
            id = "door",
            type = AlertType.DOOR_FL_OPEN,
            severity = AlertSeverity.WARNING,
            titleKey = "door",
            message = "Door open",
            triggeredAtMs = 100L
        )
        val critical = ActiveAlert(
            id = "danger",
            type = AlertType.DANGEROUS_DOOR_WHILE_MOVING,
            severity = AlertSeverity.CRITICAL,
            titleKey = "danger",
            message = "Dangerous door while moving",
            triggeredAtMs = 90L
        )

        assertTrue(selectDashboardAlert(listOf(warning, critical)) == critical)
    }

    @Test
    fun navigationHubOpensAndDisplaysLaunchControlsOn952x600() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_navigation").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_hub_launch_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_destination_search").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_gps_location_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_preferred_app_selector").assertIsDisplayed()
        composeTestRule.onNodeWithTag("nav_trip_distance_value").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_ignition_time_value").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nav_save_current_location").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("nav_phone_link_button").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("nav_direction_compass").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("nav_saved_destinations_panel").assertCountEquals(1)
    }

    @Test
    fun tpmsWarningDoesNotOverlayVehiclePreviewAcrossAllThemes() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        assertSame(composeTestRule.activity.application, vm.getApplication())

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

    @Test(timeout = 30_000L)
    fun customHomeLayoutShowsOnlySelectedModulesOn952x600() {
        // MainActivity's active MediaCard can keep an infinite cover rotation composed.
        // Freeze the Compose clock before synchronization and advance only finite UI frames.
        pauseComposeClockForContinuousAnimations()
        val vm = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        assertSame(composeTestRule.activity.application, vm.getApplication())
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
            advanceComposeFrameAndIdleMainLooper()
            vm.settings.value.homeCustomLayoutEnabled &&
                vm.settings.value.homeModuleOrder == "speed,vehicle,media,navigation" &&
                composeTestRule.onAllNodesWithTag("premium_home_module_grid")
                    .fetchSemanticsNodes().isNotEmpty()
        }
        advanceComposeAnimationsAndWait()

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
            advanceComposeFrameAndIdleMainLooper()
            !vm.settings.value.homeCustomLayoutEnabled &&
                vm.settings.value.homeModuleOrder == "speed,vehicle,media,navigation,sensors,trip"
        }
        advanceComposeAnimationsAndWait()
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
        composeTestRule.onNodeWithTag("vehicle_factory_settings_button").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("reset_camera_btn").assertCountEquals(0)

        composeTestRule.onNodeWithTag("nav_media").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_tab_video").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_trip").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_trips").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_fuel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_maintenance").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_tpms").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_fuel").performClick()
        composeTestRule.waitForIdle()

        // The redesigned fuel workspace opens on the refill history.
        // Entry controls are deliberately kept in a separate, uncluttered form.
        composeTestRule.onNodeWithTag("fuel_history_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_analytics_tab").assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_fuel_entry_form").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_history_empty_state").assertIsDisplayed()

        composeTestRule.onNodeWithTag("open_fuel_entry_form").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fuel_entry_back_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_fuel_log_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_history_list").assertDoesNotExist()

        composeTestRule.onNodeWithTag("fuel_entry_back_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fuel_history_tab").assertIsDisplayed()

        composeTestRule.onNodeWithTag("fuel_analytics_tab").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("fuel_analytics_total_cost").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_analytics_total_liters").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_analytics_avg_consumption").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("fuel_analytics_cost_per_km").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_maintenance").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("maintenance_schedule_header").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_tpms").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("trip_tpms_history_card").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_phone").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("phone_bt_settings").assertIsDisplayed()

        composeTestRule.onNodeWithTag("nav_apps").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_filter_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_filter_favorites").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_view_toggle").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("app_filter_recent").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("app_more_tools_button").assertCountEquals(0)

    }
    @Test
    fun audioControlCenterFitsCompactHeadUnitAndUsesTheVehicleZeroToThirtyScale() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_media").assertIsDisplayed().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("media_audio_open_button").fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("media_audio_open_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("audio_control_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_master_volume_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_master_volume_slider").assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_master_volume_down").assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_master_volume_up").assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_master_mute_button").assertIsDisplayed()
        val volumeRange = composeTestRule.onNodeWithTag("audio_master_volume_slider")
            .fetchSemanticsNode()
            .config[SemanticsProperties.ProgressBarRangeInfo]
            .range
        assertTrue(
            "The master slider must retain the vehicle's 0..30 range",
            volumeRange.start == 0f && volumeRange.endInclusive == 30f
        )
        assertTrue(
            "The compact two-row master card must not reintroduce the removed maximum footer",
            composeTestRule.onAllNodesWithTag("audio_master_volume_max_label")
                .fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.onNodeWithTag("audio_eq_presets_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_eq_preset_STANDARD").assertIsDisplayed()

        assertTrue(
            "The manual equalizer must stay hidden for a built-in profile",
            composeTestRule.onAllNodesWithTag("audio_equalizer_card")
                .fetchSemanticsNodes().isEmpty()
        )
        composeTestRule.onNodeWithTag("audio_eq_preset_CUSTOM").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.onAllNodesWithTag("audio_equalizer_card")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("audio_equalizer_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_eq_bass_slider").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_eq_mid_slider").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_eq_treble_slider").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("settings_section_audio-spatial")
            .performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audio_balance_slider").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("audio_fade_slider").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("audio_advanced_toggle").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("media_audio_back_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_tab_radio").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("audio_control_screen").assertCountEquals(0)
    }

    @Test
    fun radioTunerUsesVerticalSplitAndShowsRefinedControlsOnCompactHeadUnit() {
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("nav_media").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("media_tab_radio").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("radio_frequency_display").assertIsDisplayed()
        composeTestRule.onNodeWithTag("radio_tune_slider").assertIsDisplayed()
        composeTestRule.onNodeWithTag("radio_tune_decrease_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("radio_tune_increase_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("radio_seek_next_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("radio_save_favorite_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("radio_factory_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("radio_favorites_panel").assertIsDisplayed()
    }


    @Test
    fun vehicleDetailsShowsUnknownStatesHonestlyAndKeepsTheExistingShowroom() {
        composeTestRule.activity.setContent {
            MaterialTheme {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                ) {
                    VehicleDetailsScreen(
                        vehicleState = VehicleState(),
                        settings = LauncherSettings(language = AppLanguage.AR),
                        strings = LocalizedStrings.get(AppLanguage.AR),
                        onOpenFactoryCarSettings = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("vehicle_information_list").assertIsDisplayed()
        composeTestRule.onNodeWithTag("vehicle_status_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("vehicle_doors_summary")
            .assertIsDisplayed()
            .assertTextContains("غير متاح")
        composeTestRule.onNodeWithTag("vehicle_seatbelt_summary")
            .assertIsDisplayed()
            .assertTextContains("حزام الأمان: غير متاح")
        composeTestRule.onNodeWithTag("hood_preview_toggle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("vehicle_factory_settings_button").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("reset_camera_btn").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("vehicle_tpms_history_card").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("vehicle_obd_card").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("vehicle_cvt_reference").assertCountEquals(0)
    }

    /**
     * The real Dashboard contains an intentional infinite MediaCard transition. Robolectric
     * Compose tests must never call waitForIdle() while that animation is active.
     */
    private fun idleMainLooperBriefly() {
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.MILLISECONDS)
    }

    private fun advanceComposeFrameAndIdleMainLooper() {
        composeTestRule.mainClock.advanceTimeBy(16L)
        idleMainLooperBriefly()
    }

    private fun pauseComposeClockForContinuousAnimations() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.mainClock.advanceTimeBy(500L)
        idleMainLooperBriefly()
    }

    private fun advanceComposeAnimationsAndWait(durationMillis: Long = 500L) {
        composeTestRule.mainClock.advanceTimeBy(durationMillis)
        idleMainLooperBriefly()
    }

}
