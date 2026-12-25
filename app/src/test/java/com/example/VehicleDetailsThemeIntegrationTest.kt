package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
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
import com.example.model.SpeedUnit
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
import org.junit.Assert.assertTrue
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
            speedKmh = SignalValue(value = 57, status = SignalStatus.LIVE, updatedAtMs = 100L, source = "CAN"),
            odometerIcmKm = SignalValue(value = 53342.4, status = SignalStatus.LIVE, updatedAtMs = 100L, source = "ICM1219"),
            odometerBcmKm = SignalValue(value = 53342.1, status = SignalStatus.LIVE, updatedAtMs = 100L, source = "BCM800"),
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
            composeTestRule.onNodeWithTag("vehicle_status_speed_tile", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithTag("vehicle_status_odometer_tile", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithTag("vehicle_status_speed_value", useUnmergedTree = true).assertTextContains("57")
            assertTrue(normalizedSemanticsText("vehicle_status_speed_source").contains("CAN"))
            assertTrue(normalizedSemanticsText("vehicle_status_odometer_value").contains("53342.4"))

            val balancedStatusRows = listOf(
                "vehicle_status_speed_tile" to "vehicle_status_odometer_tile",
                "vehicle_status_power_tile" to "vehicle_status_engine_tile",
                "vehicle_status_gear_tile" to "vehicle_status_handbrake_tile",
                "vehicle_status_central_lock_tile" to "vehicle_status_child_lock_tile",
                "vehicle_status_winter_tile" to "vehicle_status_brake_pedal_tile"
            )
            balancedStatusRows.forEach { (firstTag, secondTag) ->
                val firstBounds = composeTestRule.onNodeWithTag(firstTag, useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                val secondBounds = composeTestRule.onNodeWithTag(secondTag, useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                assertEquals("Paired status cells should share a top edge in $palette: $firstTag/$secondTag",
                    firstBounds.top, secondBounds.top, 1f)
                assertEquals("Paired status cells should share width in $palette: $firstTag/$secondTag",
                    firstBounds.width, secondBounds.width, 1f)
                assertEquals("Paired status cells should share height in $palette: $firstTag/$secondTag",
                    firstBounds.height, secondBounds.height, 1f)
                assertEquals("Paired status cells should share a bottom edge in $palette: $firstTag/$secondTag",
                    firstBounds.bottom, secondBounds.bottom, 1f)
            }
            assertEquals(
                "The non-working A/C sensor must not be visible in Vehicle Details",
                0,
                composeTestRule.onAllNodesWithText("المكيّف", useUnmergedTree = true).fetchSemanticsNodes().size
            )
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
            val lightingPairs = listOf(
                "vehicle_light_drl" to "vehicle_light_position",
                "vehicle_light_low_beam" to "vehicle_light_high_beam",
                "vehicle_light_front_fog" to "vehicle_light_rear_fog",
                "vehicle_light_defroster" to "vehicle_light_left_indicator",
                "vehicle_light_right_indicator" to "vehicle_light_hazards",
                "vehicle_light_brake_lamp" to "vehicle_light_reverse_lamp"
            )
            lightingPairs.forEach { (firstTag, secondTag) ->
                val firstBounds = composeTestRule.onNodeWithTag(firstTag, useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                val secondBounds = composeTestRule.onNodeWithTag(secondTag, useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                assertEquals("Lighting cells should share a top edge in $palette: $firstTag/$secondTag",
                    firstBounds.top, secondBounds.top, 1f)
                assertEquals("Lighting cells should have equal column widths in $palette: $firstTag/$secondTag",
                    firstBounds.width, secondBounds.width, 1f)
            }
        }
    }

    @Test
    fun vehicleDetailsColumnsMirrorForArabicPersianAndEnglish() {
        listOf(AppLanguage.AR, AppLanguage.FA, AppLanguage.EN).forEach { language ->
            val settings = LauncherSettings(language = language)
            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                    ) {
                        Box(Modifier.size(width = 634.dp, height = 400.dp)) {
                            VehicleDetailsScreen(
                                vehicleState = VehicleState(),
                                settings = settings,
                                strings = LocalizedStrings.get(language),
                                onOpenFactoryCarSettings = {},
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
            composeTestRule.waitForIdle()
            val information = composeTestRule.onNodeWithTag("vehicle_information_list")
                .fetchSemanticsNode().boundsInRoot
            val showroom = composeTestRule.onNodeWithTag("vehicle_showroom_card", useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
            if (language == AppLanguage.EN) {
                assertTrue("Information should be first from the left in English LTR", information.center.x < showroom.center.x)
            } else {
                assertTrue("Information should be first from the right in Arabic/Persian RTL", information.center.x > showroom.center.x)
            }
        }
    }

    @Test
    fun vehicleSpeedTilePreservesSourceAndDoesNotShowUnavailableCachedValues() {
        val strings = LocalizedStrings.get(AppLanguage.AR)
        val state = mutableStateOf(
            VehicleState(
                speedKmh = SignalValue(value = 63, status = SignalStatus.LIVE, updatedAtMs = 100L, source = "GPS")
            )
        )
        val settings = LauncherSettings(language = AppLanguage.AR, speedUnit = SpeedUnit.MPH)

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                ) {
                    Box(Modifier.size(width = 634.dp, height = 400.dp)) {
                        VehicleDetailsScreen(
                            vehicleState = state.value,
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
        assertTrue(
            normalizedSemanticsText("vehicle_status_speed_label")
                .contains(normalizeFormatCharacters(strings.speedUnitMph))
        )
        composeTestRule.onNodeWithTag("vehicle_status_speed_value", useUnmergedTree = true).assertTextContains("39")
        assertTrue(normalizedSemanticsText("vehicle_status_speed_source").contains("GPS"))
        assertTrue(normalizedSemanticsText("vehicle_status_speed_source").contains("مباشر"))

        composeTestRule.runOnIdle {
            state.value = state.value.copy(
                speedKmh = SignalValue(value = 63, status = SignalStatus.STALE, updatedAtMs = 100L, source = "GPS")
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vehicle_status_speed_value", useUnmergedTree = true).assertTextContains("39")
        assertTrue(normalizedSemanticsText("vehicle_status_speed_source").contains("متأخر"))

        composeTestRule.runOnIdle {
            state.value = state.value.copy(
                speedKmh = SignalValue(value = 63, status = SignalStatus.UNAVAILABLE, updatedAtMs = 100L, source = "GPS")
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("vehicle_status_speed_value", useUnmergedTree = true).assertTextContains(strings.unavailable)
    }

    private fun normalizedSemanticsText(testTag: String): String {
        val text = composeTestRule.onNodeWithTag(testTag, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString(separator = "") { it.text }
        return normalizeFormatCharacters(text)
    }

    private fun normalizeFormatCharacters(value: String): String =
        value.filterNot { Character.getType(it) == Character.FORMAT.toInt() }
}
