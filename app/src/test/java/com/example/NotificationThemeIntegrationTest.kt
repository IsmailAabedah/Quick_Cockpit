package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.NotificationEventEntity
import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AlertType
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.VehicleAlertCenterHost
import com.example.ui.screens.NotificationCenterScreen
import com.example.ui.screens.NotificationFilter
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class NotificationThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun emptyNotificationStateIsCenteredInTheRemainingPageAreaAcrossAllThemes() {
        val palettes = listOf(
            ThemePalette.MIDNIGHT_LUXURY,
            ThemePalette.OBSIDIAN_SPORT,
            ThemePalette.CHAMPAGNE_TITANIUM,
            ThemePalette.DAYLIGHT_SILVER
        )

        palettes.forEach { palette ->
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette
            )

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(
                            widthDp = 634f,
                            heightDp = 400f
                        )
                    ) {
                        Box(modifier = Modifier.size(width = 634.dp, height = 400.dp)) {
                            NotificationCenterScreen(
                                events = emptyList(),
                                filter = NotificationFilter.ALL,
                                onFilterChange = {},
                                listState = rememberLazyListState(),
                                anchorEventId = null,
                                anchorScrollOffset = 0,
                                onScrollAnchorChange = { _, _ -> },
                                settings = settings,
                                strings = LocalizedStrings.get(AppLanguage.AR),
                                onOpenEvent = {},
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("notification_filter_all").assertIsDisplayed()
            composeTestRule.onNodeWithTag("notification_event_list").assertIsDisplayed()
            composeTestRule.onNodeWithTag("notification_empty_state").assertIsDisplayed()
            composeTestRule.onNodeWithTag("notification_empty_state_viewport").assertIsDisplayed()
            composeTestRule.onNodeWithText("لا توجد إشعارات قيد المتابعة").assertIsDisplayed()

            val listBounds = composeTestRule.onNodeWithTag("notification_event_list")
                .fetchSemanticsNode().boundsInRoot
            val emptyStateBounds = composeTestRule.onNodeWithTag("notification_empty_state")
                .fetchSemanticsNode().boundsInRoot

            assertEquals(
                "Empty state must be horizontally centered in the list area for $palette",
                (listBounds.left + listBounds.right) / 2f,
                (emptyStateBounds.left + emptyStateBounds.right) / 2f,
                1f
            )
            assertEquals(
                "Empty state must be vertically centered in the list area for $palette",
                (listBounds.top + listBounds.bottom) / 2f,
                (emptyStateBounds.top + emptyStateBounds.bottom) / 2f,
                1f
            )
        }
    }

    @Test
    fun globalAlertBannerIsHiddenOnlyOnTheNotificationCenterRoute() {
        val ordinaryRoutes = CockpitRoute.values().filter {
            it != CockpitRoute.NOTIFICATION_CENTER
        }
        ordinaryRoutes.forEach { route ->
            assertTrue(
                "An active alert banner must remain visible on $route",
                shouldShowGlobalVehicleAlertBanner(
                    hasActiveAlerts = true,
                    currentRoute = route
                )
            )
        }
        assertFalse(
            "The complete notification center must not have a duplicate global banner",
            shouldShowGlobalVehicleAlertBanner(
                hasActiveAlerts = true,
                currentRoute = CockpitRoute.NOTIFICATION_CENTER
            )
        )
        assertFalse(
            "No banner should be created when there are no active alerts",
            shouldShowGlobalVehicleAlertBanner(
                hasActiveAlerts = false,
                currentRoute = CockpitRoute.DASHBOARD
            )
        )
    }

    @Test
    fun alertBannerAndNotificationCardsRemainUsableAcrossAllFourThemes() {
        val palettes = listOf(
            ThemePalette.MIDNIGHT_LUXURY,
            ThemePalette.OBSIDIAN_SPORT,
            ThemePalette.CHAMPAGNE_TITANIUM,
            ThemePalette.DAYLIGHT_SILVER
        )
        val activeAlert = ActiveAlert(
            id = "theme_test_door_alert",
            type = AlertType.DOOR_FR_OPEN,
            severity = AlertSeverity.WARNING,
            titleKey = "front_door",
            message = "Front door open",
            triggeredAtMs = 10L
        )
        val activeAlerts = listOf(activeAlert)
        val events = listOf(
            NotificationEventEntity(
                id = 101L,
                eventKey = "theme-test:101",
                category = "VEHICLE",
                eventType = "DOOR_OPEN",
                title = "Front door open",
                severity = "WARNING",
                message = "Front door is open",
                createdAtMs = 10L,
                lastUpdatedAtMs = 10L,
                status = "ACTIVE",
                isRead = false
            ),
            NotificationEventEntity(
                id = 102L,
                eventKey = "theme-test:102",
                category = "SYSTEM",
                eventType = "SYSTEM_INFO",
                title = "System information",
                severity = "INFO",
                message = "System information is available",
                createdAtMs = 20L,
                lastUpdatedAtMs = 20L,
                status = "ACTIVE",
                isRead = true
            )
        )

        palettes.forEach { palette ->
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette
            )
            var alertOpenCount = 0
            var openedEventId: Long? = null
            val currentRoute = mutableStateOf(CockpitRoute.DASHBOARD)

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                    ) {
                        Box(modifier = Modifier.size(width = 634.dp, height = 400.dp)) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (shouldShowGlobalVehicleAlertBanner(
                                        hasActiveAlerts = activeAlerts.isNotEmpty(),
                                        currentRoute = currentRoute.value
                                    )
                                ) {
                                    VehicleAlertCenterHost(
                                        activeAlerts = activeAlerts,
                                        vehicleState = VehicleState(),
                                        settings = settings,
                                        strings = LocalizedStrings.get(AppLanguage.AR),
                                        onOpenNotificationCenter = {
                                            alertOpenCount++
                                            currentRoute.value = CockpitRoute.NOTIFICATION_CENTER
                                        }
                                    )
                                }
                                if (currentRoute.value == CockpitRoute.NOTIFICATION_CENTER) {
                                    NotificationCenterScreen(
                                        events = events,
                                        filter = NotificationFilter.ALL,
                                        onFilterChange = {},
                                        listState = rememberLazyListState(),
                                        anchorEventId = null,
                                        anchorScrollOffset = 0,
                                        onScrollAnchorChange = { _, _ -> },
                                        settings = settings,
                                        strings = LocalizedStrings.get(AppLanguage.AR),
                                        onOpenEvent = { openedEventId = it.id },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("vehicle_alert_global_banner").assertIsDisplayed()
            assertTrue(
                "The notification center must not be composed before opening it",
                composeTestRule.onAllNodesWithTag("notification_filter_all")
                    .fetchSemanticsNodes().isEmpty()
            )

            composeTestRule.onNodeWithTag("vehicle_alert_global_banner").performClick()
            assertEquals("Alert banner must still open notifications for $palette", 1, alertOpenCount)
            composeTestRule.waitForIdle()

            assertFalse(
                "The global alert banner must disappear after entering the notification center",
                composeTestRule.onAllNodesWithTag("vehicle_alert_global_banner")
                    .fetchSemanticsNodes().isNotEmpty()
            )
            listOf(
                "notification_filter_all",
                "notification_filter_active",
                "notification_filter_unread",
                "notification_filter_maintenance",
                "notification_filter_history"
            ).forEach { filterTag ->
                composeTestRule.onNodeWithTag(filterTag).assertIsDisplayed()
            }

            composeTestRule.onNodeWithTag("notification_event_list").assertIsDisplayed()
            composeTestRule.onNodeWithTag("notification_event_101")
                .assertIsDisplayed()
                .performClick()
            assertEquals("Notification card click must be preserved for $palette", 101L, openedEventId)
        }
    }
}
