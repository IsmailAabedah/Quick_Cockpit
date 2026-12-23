package com.example

import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performScrollTo
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import java.util.concurrent.TimeUnit
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class TripMaintenanceThemeIntegrationTest {

    private fun fuelStatusLabel(language: AppLanguage, fullTank: Boolean): String =
        when (language) {
            AppLanguage.AR -> if (fullTank) "تعبئة كاملة" else "تعبئة جزئية"
            AppLanguage.EN -> if (fullTank) "Full tank" else "Partial refill"
            AppLanguage.FA -> if (fullTank) "باک کامل" else "سوخت‌گیری جزئی"
        }

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    private val tabContentTags = listOf(
        "tab_trips",
        "fuel_history_tab",
        "maintenance_schedule_header",
        "trip_tpms_history_card"
    )

    private fun setFuelHistoryScreenContent(savedRecords: MutableList<com.example.data.FuelLogEntity>) {
        var nextId = 1L
        composeTestRule.activity.setContent {
            // Mirror the immutable list snapshots emitted by the repository's StateFlow.
            val fuelLogsState = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<List<com.example.data.FuelLogEntity>>(emptyList())
            }
            val settings = LauncherSettings(language = AppLanguage.AR)
            com.example.ui.theme.QuickCockpitTheme(settings = settings) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.example.ui.components.LocalCockpitMetrics provides
                        com.example.ui.components.CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                ) {
                    androidx.compose.foundation.layout.Box(
                        modifier = androidx.compose.ui.Modifier.size(width = 634.dp, height = 400.dp)
                    ) {
                        com.example.ui.screens.TripAndMaintenanceScreen(
                            vehicleState = com.example.model.VehicleState(),
                            liveTrip = com.example.model.LiveTripMetrics(),
                            tripHistory = emptyList(),
                            tpmsHistory = emptyList(),
                            fuelLogs = fuelLogsState.value,
                            maintenanceItems = emptyList(),
                            maintenanceHistory = emptyList(),
                            notificationsPermissionGranted = true,
                            onRequestNotificationPermission = {},
                            factoryReminders = emptyList(),
                            zeroToHundredMs = null,
                            zeroToHundredState = com.example.data.ZeroToHundredState.IDLE,
                            settings = settings,
                            strings = com.example.ui.strings.LocalizedStrings.get(AppLanguage.AR),
                            onStartTrip = {},
                            onEndTrip = {},
                            onResetTrip = {},
                            onArmZeroToHundred = {},
                            onCancelZeroToHundred = {},
                            onClearTrips = {},
                            onDeleteTrip = {},
                            onAddFuelLog = { liters, cost, odometer, fullTank, note ->
                                val record = com.example.data.FuelLogEntity(
                                    id = nextId,
                                    timestampMs = System.currentTimeMillis() + nextId,
                                    liters = liters,
                                    cost = cost,
                                    odometerKm = odometer,
                                    fullTank = fullTank,
                                    note = note
                                )
                                nextId += 1L
                                fuelLogsState.value = fuelLogsState.value + record
                                savedRecords.add(record)
                            },
                            onDeleteFuelLog = { id ->
                                fuelLogsState.value = fuelLogsState.value.filterNot { it.id == id }
                                savedRecords.removeAll { it.id == id }
                            },
                            onUpdateMaintenance = {},
                            onToggleMaintenanceNotifications = {},
                            onRecordMaintenanceService = { _, _, _, _, _, _ -> },
                            onUpdateMaintenanceServiceRecord = { _, _, _, _, _, _ -> },
                            onAddCustomMaintenance = { _, _, _ -> }
                        )
                    }
                }
            }
        }
    }

    private fun assertFuelHistoryIconIsReadOnly(
        log: com.example.data.FuelLogEntity,
        savedRecords: List<com.example.data.FuelLogEntity>
    ) {
        val iconTag = "fuel_log_type_icon_${log.id}"
        val icon = composeTestRule.onNodeWithTag(iconTag)
        val label = fuelStatusLabel(AppLanguage.AR, fullTank = log.fullTank)
        val savedCountBeforeTouch = savedRecords.size
        val savedClassificationBeforeTouch = savedRecords.single { it.id == log.id }.fullTank

        icon.assertIsDisplayed()
        assertEquals(
            "The icon must describe the row's saved classification",
            label,
            icon.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        )
        assertTrue(
            "A fuel status icon must not expose a click action",
            composeTestRule.onAllNodes(hasTestTag(iconTag) and hasClickAction())
                .fetchSemanticsNodes()
                .isEmpty()
        )

        icon.performTouchInput { click() }
        composeTestRule.waitForIdle()

        assertEquals(
            "Touching a status icon must not add or remove a fuel record",
            savedCountBeforeTouch,
            savedRecords.size
        )
        assertEquals(
            "Touching a status icon must not change the saved classification",
            savedClassificationBeforeTouch,
            savedRecords.single { it.id == log.id }.fullTank
        )
        assertEquals(
            "The passive icon must continue to display the same state",
            label,
            icon.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()
        )
    }

    @Test
    @Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
    fun fuelEntrySavesBothClassificationsAndHistoryIconsRemainReadOnly() {
        val savedRecords = java.util.Collections.synchronizedList(
            mutableListOf<com.example.data.FuelLogEntity>()
        )
        setFuelHistoryScreenContent(savedRecords)

        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("tab_fuel").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("tab_fuel").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("open_fuel_entry_form").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("open_fuel_entry_form").performClick()

        // Save a partial refill with Arabic/Persian keyboard digits.
        composeTestRule.onNodeWithTag("fuel_entry_liters").performTextInput("۱۲٫۵")
        composeTestRule.onNodeWithTag("fuel_entry_liters").assertTextContains("۱۲٫۵")
        composeTestRule.onNodeWithTag("fuel_entry_odometer").performTextInput("٤٥٠٠٠")
        composeTestRule.onNodeWithTag("fuel_entry_odometer").assertTextContains("٤٥٠٠٠")
        composeTestRule.onNodeWithTag("fuel_entry_cost").performTextInput("۱٬۲۵۰")
        composeTestRule.onNodeWithTag("fuel_entry_cost").assertTextContains("۱٬۲۵۰")
        composeTestRule.onNodeWithTag("fuel_entry_full_tank").assertIsDisplayed()

        composeTestRule.onNodeWithTag("save_fuel_log_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) { savedRecords.size == 1 }
        val partialLog = savedRecords.single()
        assertEquals(12.5, partialLog.liters, 0.001)
        assertEquals(45_000.0, partialLog.odometerKm, 0.001)
        assertEquals(1_250.0, partialLog.cost!!, 0.001)
        assertTrue(partialLog.fullTank.not())
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("fuel_log_type_icon_${partialLog.id}")
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertFuelHistoryIconIsReadOnly(partialLog, savedRecords)

        // Save a full-tank entry. The previous partial entry is a stable, known odometer baseline.
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("open_fuel_entry_form").fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithTag("open_fuel_entry_form").performClick()
        composeTestRule.onNodeWithTag("fuel_entry_full_tank").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("fuel_entry_liters").performTextInput("35")
        composeTestRule.onNodeWithTag("fuel_entry_odometer").performTextClearance()
        composeTestRule.onNodeWithTag("fuel_entry_odometer").performTextInput("45010")
        composeTestRule.onNodeWithTag("fuel_entry_odometer").assertTextContains("45010")
        composeTestRule.onNodeWithTag("save_fuel_log_btn").performClick()
        composeTestRule.waitUntil(timeoutMillis = 10_000L) { savedRecords.size == 2 }

        val fullLog = savedRecords.single { it.fullTank }
        assertEquals(35.0, fullLog.liters, 0.001)
        assertEquals(45_010.0, fullLog.odometerKm, 0.001)
        composeTestRule.waitUntil(timeoutMillis = 10_000L) {
            composeTestRule.onAllNodesWithTag("fuel_log_type_icon_${fullLog.id}")
                .fetchSemanticsNodes().isNotEmpty()
        }
        assertFuelHistoryIconIsReadOnly(fullLog, savedRecords)
    }

    private fun advanceUiFrame() {
        // The real launcher contains repeating Compose animations. Advancing a bounded frame
        // keeps this integration test deterministic without waiting for infinite animations.
        composeTestRule.mainClock.advanceTimeBy(16L)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(16L, TimeUnit.MILLISECONDS)
    }

    private fun waitForUi(timeoutMillis: Long, condition: () -> Boolean) {
        composeTestRule.waitUntil(timeoutMillis = timeoutMillis) {
            advanceUiFrame()
            condition()
        }
    }

    @Test
    fun tripFuelMaintenanceAndTpmsSurfacesRenderAcrossAllThemes() {
        // Freeze automatic animation before the first Activity interaction; otherwise
        // waitForIdle/Looper.idle can keep draining a continuously scheduled frame forever.
        composeTestRule.mainClock.autoAdvance = false
        val viewModel = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        val defaultSettings = LauncherSettings()

        try {
            composeTestRule.runOnUiThread { viewModel.dismissScreensaver() }
            advanceUiFrame()
            composeTestRule.onNodeWithTag("nav_trip").performClick()
            waitForUi(timeoutMillis = 10_000L) {
                composeTestRule.onAllNodesWithTag("tab_trips").fetchSemanticsNodes().isNotEmpty()
            }

            palettes.forEach { palette ->
                composeTestRule.runOnUiThread {
                    viewModel.updateSettings { it.copy(language = AppLanguage.AR, palette = palette) }
                }
                waitForUi(timeoutMillis = 5_000L) {
                    viewModel.settings.value.palette == palette
                }

                val tabTags = listOf("tab_trips", "tab_fuel", "tab_maintenance", "tab_tpms")
                tabTags.forEachIndexed { index, tabTag ->
                    composeTestRule.onNodeWithTag(tabTag).performClick()
                    val contentTag = tabContentTags[index]
                    waitForUi(timeoutMillis = 5_000L) {
                        composeTestRule.onAllNodesWithTag(contentTag).fetchSemanticsNodes().isNotEmpty()
                    }
                    composeTestRule.onNodeWithTag(contentTag).assertIsDisplayed()
                    when (index) {
                        0 -> {
                            composeTestRule.onAllNodesWithTag("trip_metric_tile").assertCountEquals(5)
                        }
                        1 -> {
                            composeTestRule.onNodeWithTag("fuel_analytics_tab").performClick()
                            waitForUi(timeoutMillis = 5_000L) {
                                composeTestRule.onAllNodesWithTag("fuel_analytics_total_cost")
                                    .fetchSemanticsNodes().isNotEmpty()
                            }
                            listOf(
                                "fuel_analytics_total_cost",
                                "fuel_analytics_total_liters",
                                "fuel_analytics_avg_consumption",
                                "fuel_analytics_cost_per_km"
                            ).forEach { metricTag ->
                                composeTestRule.onNodeWithTag(metricTag)
                                    .performScrollTo()
                                    .assertIsDisplayed()
                            }
                        }
                    }
                }

                assertEquals(palette, viewModel.settings.value.palette)
            }
        } finally {
            composeTestRule.runOnUiThread { viewModel.updateSettings { defaultSettings } }
            waitForUi(timeoutMillis = 5_000L) {
                viewModel.settings.value.palette == defaultSettings.palette &&
                    viewModel.settings.value.language == defaultSettings.language
            }
        }
    }
}
