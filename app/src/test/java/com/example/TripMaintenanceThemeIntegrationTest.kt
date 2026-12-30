package com.example

import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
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
import org.junit.Assert.assertSame
import org.junit.Assert.assertFalse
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
                            onNewTrip = {},
                            onArmZeroToHundred = {},
                            onCancelZeroToHundred = {},
                            onClearTrips = {},
                            onDeleteTrip = {},
                            onAddFuelLog = { liters, cost, odometer, fullTank, refillDateMs ->
                                val record = com.example.data.FuelLogEntity(
                                    id = nextId,
                                    timestampMs = refillDateMs,
                                    liters = liters,
                                    cost = cost,
                                    odometerKm = odometer,
                                    fullTank = fullTank,
                                    note = ""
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

    private fun setTripControlScreenContent(
        liveTripState: androidx.compose.runtime.MutableState<com.example.model.LiveTripMetrics>,
        operations: MutableList<String>
    ) {
        val settings = LauncherSettings(language = AppLanguage.AR)
        composeTestRule.activity.setContent {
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
                            liveTrip = liveTripState.value,
                            tripHistory = emptyList(),
                            tpmsHistory = emptyList(),
                            fuelLogs = emptyList(),
                            maintenanceItems = emptyList(),
                            maintenanceHistory = emptyList(),
                            notificationsPermissionGranted = true,
                            onRequestNotificationPermission = {},
                            factoryReminders = emptyList(),
                            zeroToHundredMs = null,
                            zeroToHundredState = com.example.data.ZeroToHundredState.IDLE,
                            settings = settings,
                            strings = com.example.ui.strings.LocalizedStrings.get(AppLanguage.AR),
                            onStartTrip = { operations += "start" },
                            onEndTrip = { operations += "end" },
                            onNewTrip = { operations += "new" },
                            onArmZeroToHundred = {},
                            onCancelZeroToHundred = {},
                            onClearTrips = {},
                            onDeleteTrip = {},
                            onAddFuelLog = { _, _, _, _, _ -> },
                            onDeleteFuelLog = {},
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

        // This fixture renders a static Trip & Maintenance screen. Let each semantics action
        // synchronize composition directly; do not wrap fetchSemanticsNodes() in waitUntil,
        // because a blocking semantics sync cannot be interrupted by the outer wall-clock timeout.
        composeTestRule.onNodeWithTag("tab_fuel").performClick()
        composeTestRule.onNodeWithTag("open_fuel_entry_form").performClick()

        // The former free-form note field is replaced by a compact date control. Today is
        // preselected, and the control stays within the same compact field row.
        val dateNode = composeTestRule.onNodeWithTag("fuel_entry_date")
        val todayDateText = com.example.ui.theme.NumeralFormatter.formatDate(
            System.currentTimeMillis(),
            com.example.model.CalendarType.GREGORIAN,
            AppLanguage.AR,
            com.example.model.NumeralStyle.WESTERN
        )
        dateNode.assertIsDisplayed()
        // Compose may include Unicode bidi controls around Arabic text in merged semantics.
        // Compare the visible label/date after removing those formatting-only characters.
        val displayedDateText = dateNode.fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .joinToString(separator = "") { it.text }
            .filterNot {
                it == '\u200E' || it == '\u200F' ||
                    it == '\u202A' || it == '\u202B' || it == '\u202C' ||
                    it == '\u202D' || it == '\u202E' ||
                    it == '\u2066' || it == '\u2067' || it == '\u2068' || it == '\u2069'
            }
        assertTrue("The date control must display its label", displayedDateText.contains("التاريخ"))
        assertTrue("The date control must default to today's date", displayedDateText.contains(todayDateText))
        assertEquals(
            1,
            composeTestRule.onAllNodes(hasTestTag("fuel_entry_date") and hasClickAction())
                .fetchSemanticsNodes().size
        )
        composeTestRule.onAllNodesWithTag("fuel_entry_note").assertCountEquals(0)

        // Save a partial refill with Arabic/Persian keyboard digits.
        composeTestRule.onNodeWithTag("fuel_entry_liters").performTextInput("۱۲٫۵")
        composeTestRule.onNodeWithTag("fuel_entry_liters").assertTextContains("۱۲٫۵")
        composeTestRule.onNodeWithTag("fuel_entry_odometer").performTextInput("٤٥٠٠٠")
        composeTestRule.onNodeWithTag("fuel_entry_odometer").assertTextContains("٤٥٠٠٠")
        composeTestRule.onNodeWithTag("fuel_entry_cost").performTextInput("۱٬۲۵۰")
        composeTestRule.onNodeWithTag("fuel_entry_cost").assertTextContains("۱٬۲۵۰")
        composeTestRule.onNodeWithTag("fuel_entry_full_tank").assertIsDisplayed()

        composeTestRule.onNodeWithTag("save_fuel_log_btn").performClick()
        assertEquals("The partial refill callback must save synchronously", 1, savedRecords.size)
        val partialLog = savedRecords.single()
        assertEquals(12.5, partialLog.liters, 0.001)
        assertEquals(45_000.0, partialLog.odometerKm, 0.001)
        assertEquals(1_250.0, partialLog.cost!!, 0.001)
        assertEquals(
            todayDateText,
            com.example.ui.theme.NumeralFormatter.formatDate(
                partialLog.timestampMs,
                com.example.model.CalendarType.GREGORIAN,
                AppLanguage.AR,
                com.example.model.NumeralStyle.WESTERN
            )
        )
        assertTrue(partialLog.fullTank.not())
        assertEquals("New entries no longer collect free-form notes", "", partialLog.note)
        composeTestRule.onNodeWithTag("fuel_log_type_icon_${partialLog.id}").assertIsDisplayed()
        assertFuelHistoryIconIsReadOnly(partialLog, savedRecords)

        // Save a full-tank entry. The previous partial entry is a stable, known odometer baseline.
        composeTestRule.onNodeWithTag("open_fuel_entry_form").performClick()
        composeTestRule.onNodeWithTag("fuel_entry_full_tank").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("fuel_entry_liters").performTextInput("35")
        composeTestRule.onNodeWithTag("fuel_entry_odometer").performTextClearance()
        composeTestRule.onNodeWithTag("fuel_entry_odometer").performTextInput("45010")
        composeTestRule.onNodeWithTag("fuel_entry_odometer").assertTextContains("45010")
        composeTestRule.onNodeWithTag("save_fuel_log_btn").performClick()
        assertEquals("The full-tank callback must save synchronously", 2, savedRecords.size)

        val fullLog = savedRecords.single { it.fullTank }
        assertEquals(35.0, fullLog.liters, 0.001)
        assertEquals(45_010.0, fullLog.odometerKm, 0.001)
        composeTestRule.onNodeWithTag("fuel_log_type_icon_${fullLog.id}").assertIsDisplayed()
        assertFuelHistoryIconIsReadOnly(fullLog, savedRecords)
    }

    private fun openTripMaintenanceRouteWithoutDashboardIdleWait(viewModel: CockpitViewModel) {
        val previousAutoAdvance = composeTestRule.mainClock.autoAdvance
        composeTestRule.mainClock.autoAdvance = false
        var transitionFinished = false
        try {
            composeTestRule.runOnUiThread {
                viewModel.dismissScreensaver()
                viewModel.navigateTo(CockpitRoute.TRIP_MAINTENANCE)
            }
            composeTestRule.mainClock.advanceTimeByFrame()
            assertFalse(
                "Screensaver state must be cleared before entering Trip & Maintenance",
                viewModel.screensaverVisible.value
            )
            assertEquals(CockpitRoute.TRIP_MAINTENANCE, viewModel.currentRoute.value)

            // Dashboard owns a continuous MediaCard animation. Finish only the finite
            // AnimatedContent exit (220ms in, 160ms out) before any semantics synchronization.
            composeTestRule.mainClock.advanceTimeBy(700L)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            transitionFinished = true
        } finally {
            if (!transitionFinished && viewModel.currentRoute.value == CockpitRoute.TRIP_MAINTENANCE) {
                composeTestRule.mainClock.advanceTimeBy(700L)
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            }
            composeTestRule.mainClock.autoAdvance = previousAutoAdvance
        }

        // The outgoing Dashboard is now disposed, so the route can safely reach Compose idle.
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tab_trips").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
    fun tripControlsFollowActiveTripStateAndDisableNewTripWhenInactive() {
        val liveTripState = androidx.compose.runtime.mutableStateOf(
            com.example.model.LiveTripMetrics(isActive = true)
        )
        val operations = mutableListOf<String>()
        setTripControlScreenContent(liveTripState, operations)

        composeTestRule.onNodeWithTag("trip_end_save_button")
            .assertIsDisplayed()
            .assertTextContains("إنهاء وحفظ")
            .performClick()
        composeTestRule.onNodeWithTag("trip_new_button")
            .assertIsDisplayed()
            .assertTextContains("رحلة جديدة")
            .performClick()
        assertEquals(listOf("end", "new"), operations)

        composeTestRule.runOnUiThread {
            liveTripState.value = com.example.model.LiveTripMetrics()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("trip_start_button")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.onNodeWithTag("trip_new_button").assertIsNotEnabled()
        assertEquals(listOf("end", "new", "start"), operations)
    }

    @Test
    fun tripFuelMaintenanceAndTpmsSurfacesRenderAcrossAllThemes() {
        val viewModel = ViewModelProvider(composeTestRule.activity)[CockpitViewModel::class.java]
        assertSame(composeTestRule.activity.application, viewModel.getApplication())
        val defaultSettings = LauncherSettings()

        try {
            openTripMaintenanceRouteWithoutDashboardIdleWait(viewModel)

            palettes.forEach { palette ->
                composeTestRule.runOnUiThread {
                    viewModel.updateSettings { it.copy(language = AppLanguage.AR, palette = palette) }
                }
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    // Advance only a bounded main-loop slice; never query semantics from this predicate.
                    Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                    viewModel.settings.value.palette == palette &&
                        viewModel.settings.value.language == AppLanguage.AR
                }
                composeTestRule.waitForIdle()

                val tabTags = listOf("tab_trips", "tab_fuel", "tab_maintenance", "tab_tpms")
                tabTags.forEachIndexed { index, tabTag ->
                    composeTestRule.onNodeWithTag(tabTag).performClick()
                    composeTestRule.waitForIdle()
                    val contentTag = tabContentTags[index]
                    composeTestRule.onNodeWithTag(contentTag).assertIsDisplayed()
                    when (index) {
                        0 -> {
                            composeTestRule.onAllNodesWithTag("trip_metric_tile").assertCountEquals(5)
                        }
                        1 -> {
                            composeTestRule.onNodeWithTag("fuel_analytics_tab").performClick()
                            composeTestRule.waitForIdle()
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
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
                viewModel.settings.value.palette == defaultSettings.palette &&
                    viewModel.settings.value.language == defaultSettings.language
            }
            if (viewModel.currentRoute.value != CockpitRoute.DASHBOARD) {
                composeTestRule.waitForIdle()
            }
        }
    }
}
