package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.DoorsState
import com.example.model.DoorOpenState
import com.example.model.LauncherSettings
import com.example.model.LightsState
import com.example.model.SeatbeltState
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.ThemePalette
import com.example.model.TpmsState
import com.example.model.TpmsWheelState
import com.example.model.VehicleState
import com.example.model.WheelPosition
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.screens.VehicleDetailsScreen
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
class VehicleDetailsThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun vehicleDetailsSeatbeltSummaryNamesTheBeltForBothStatesInEveryLanguage() {
        val languages = listOf(AppLanguage.AR, AppLanguage.EN, AppLanguage.FA)

        languages.forEach { language ->
            val strings = LocalizedStrings.get(language)
            val vehicleState = mutableStateOf(
                VehicleState(
                    driverSeatbelt = SignalValue(
                        value = SeatbeltState.BUCKLED,
                        status = SignalStatus.LIVE,
                        updatedAtMs = 100L
                    )
                )
            )
            val settings = LauncherSettings(language = language)

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 634.dp, height = 400.dp)
                                .testTag("vehicle_details_seatbelt_test_viewport")
                        ) {
                            VehicleDetailsScreen(
                                vehicleState = vehicleState.value,
                                settings = settings,
                                strings = strings,
                                onOpenFactoryCarSettings = {},
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("vehicle_seatbelt_summary")
                .assertIsDisplayed()
                .assertTextContains("${strings.seatbeltTitle}: ${strings.seatbeltBuckled}")

            composeTestRule.runOnIdle {
                vehicleState.value = vehicleState.value.copy(
                    driverSeatbelt = SignalValue(
                        value = SeatbeltState.UNBUCKLED,
                        status = SignalStatus.LIVE,
                        updatedAtMs = 200L
                    )
                )
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("vehicle_seatbelt_summary")
                .assertIsDisplayed()
                .assertTextContains("${strings.seatbeltTitle}: ${strings.seatbeltUnbuckled}")

            composeTestRule.runOnIdle {
                vehicleState.value = vehicleState.value.copy(
                    driverSeatbelt = SignalValue(
                        value = SeatbeltState.UNKNOWN,
                        status = SignalStatus.UNAVAILABLE,
                        updatedAtMs = 300L
                    )
                )
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("vehicle_seatbelt_summary")
                .assertIsDisplayed()
                .assertTextContains("${strings.seatbeltTitle}: ${strings.unavailable}")
        }
    }

    @Test
    fun vehicleDetailsSurfacesRenderAcrossAllFourThemesWithoutChangingLiveStatusPresentation() {
        val palettes = listOf(
            ThemePalette.MIDNIGHT_LUXURY,
            ThemePalette.OBSIDIAN_SPORT,
            ThemePalette.CHAMPAGNE_TITANIUM,
            ThemePalette.DAYLIGHT_SILVER
        )

        fun liveWheel(position: WheelPosition) = TpmsWheelState(
            position = position,
            pressureBar = 2.30,
            temperatureC = 25,
            systemConfigured = true,
            isReady = true,
            status = SignalStatus.LIVE,
            updatedAtMs = 100L
        )

        val vehicleState = VehicleState(
            doors = DoorsState(
                frontLeft = DoorOpenState.CLOSED,
                frontRight = DoorOpenState.CLOSED,
                rearLeft = DoorOpenState.CLOSED,
                rearRight = DoorOpenState.CLOSED,
                trunk = DoorOpenState.CLOSED,
                updatedAtMs = 100L,
                status = SignalStatus.LIVE
            ),
            driverSeatbelt = SignalValue(
                value = SeatbeltState.BUCKLED,
                status = SignalStatus.LIVE,
                updatedAtMs = 100L
            ),
            lights = LightsState(
                drl = true,
                positionLamp = true,
                lowBeam = true,
                status = SignalStatus.LIVE,
                updatedAtMs = 100L
            ),
            tpms = TpmsState(
                systemConfigured = true,
                fl = liveWheel(WheelPosition.FL),
                fr = liveWheel(WheelPosition.FR),
                rl = liveWheel(WheelPosition.RL),
                rr = liveWheel(WheelPosition.RR),
                updatedAtMs = 100L,
                status = SignalStatus.LIVE
            )
        )

        palettes.forEach { palette ->
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette
            )
            val notificationTarget = mutableStateOf<NotificationNavigationTarget?>(null)

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                    ) {
                        // Match the target head-unit viewport instead of relying on Robolectric's
                        // unconstrained decor size; viewport metrics alone do not constrain layout.
                        Box(
                            modifier = Modifier
                                .size(width = 634.dp, height = 400.dp)
                                .testTag("vehicle_details_test_viewport")
                        ) {
                            VehicleDetailsScreen(
                                vehicleState = vehicleState,
                                settings = settings,
                                strings = LocalizedStrings.get(AppLanguage.AR),
                                onOpenFactoryCarSettings = {},
                                notificationTarget = notificationTarget.value,
                                onNotificationTargetConsumed = { notificationTarget.value = null },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("vehicle_details_test_viewport").assertIsDisplayed()
            composeTestRule.onNodeWithTag("vehicle_information_list")
                .assertIsDisplayed()
                .performScrollToIndex(0)
            composeTestRule.waitForIdle()
            // LazyColumn item descendants are checked in the unmerged semantics tree;
            // this keeps the assertions attached to the actual tagged card/content nodes.
            composeTestRule.onNodeWithTag("vehicle_status_card", useUnmergedTree = true).assertExists()
            composeTestRule.onNodeWithTag("vehicle_status_header", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithTag("vehicle_status_power_tile", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithTag("vehicle_status_engine_tile", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithTag("vehicle_doors_summary").assertIsDisplayed()
            composeTestRule.onNodeWithTag("vehicle_seatbelt_summary").assertIsDisplayed()
            composeTestRule.onNodeWithTag("hood_preview_toggle").assertIsDisplayed().performClick()
            composeTestRule.onNodeWithTag("vehicle_factory_settings_button").assertIsDisplayed()
            assertEquals(
                "Removed camera reset action must not be present",
                0,
                composeTestRule.onAllNodesWithTag("reset_camera_btn").fetchSemanticsNodes().size
            )
            // Measure rendered bounds so a wrap-content chip cannot silently become narrower.
            val hoodActionWidth = composeTestRule.onNodeWithTag("hood_preview_toggle")
                .fetchSemanticsNode().boundsInRoot.width
            val factorySettingsWidth = composeTestRule.onNodeWithTag("vehicle_factory_settings_button")
                .fetchSemanticsNode().boundsInRoot.width
            assertEquals(
                "Vehicle showroom actions should split the available row width equally in $palette",
                hoodActionWidth,
                factorySettingsWidth,
                1f
            )

            composeTestRule.runOnIdle {
                notificationTarget.value = NotificationNavigationTarget(
                    requestId = 1L,
                    route = CockpitRoute.VEHICLE_DETAILS,
                    entityId = "tpms",
                    subId = null
                )
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("vehicle_tpms_card", useUnmergedTree = true).assertIsDisplayed()
            val vehicleListBounds = composeTestRule.onNodeWithTag("vehicle_information_list")
                .fetchSemanticsNode().boundsInRoot
            val tpmsCardBounds = composeTestRule.onNodeWithTag("vehicle_tpms_card", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            assertEquals(
                "A TPMS card that fits in the scroll viewport should be centred after notification navigation in $palette",
                (vehicleListBounds.top + vehicleListBounds.bottom) / 2f,
                (tpmsCardBounds.top + tpmsCardBounds.bottom) / 2f,
                4f
            )

            composeTestRule.runOnIdle {
                notificationTarget.value = NotificationNavigationTarget(
                    requestId = 2L,
                    route = CockpitRoute.VEHICLE_DETAILS,
                    entityId = "lighting",
                    subId = null
                )
            }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("vehicle_lighting_card", useUnmergedTree = true).assertIsDisplayed()
        }
    }
}
