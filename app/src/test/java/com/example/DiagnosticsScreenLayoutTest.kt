package com.example

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import com.example.vehicle.SimulationPreset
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
class DiagnosticsScreenLayoutTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun simulationToggleDoesNotReduceTheOriginalDiagnosticsViewport() {
        val settings = mutableStateOf(LauncherSettings(language = AppLanguage.AR))
        composeDiagnostics(settings)

        composeTestRule.waitForIdle()
        val heightWhenDisabled = composeTestRule.onNodeWithTag("diag_content_area")
            .fetchSemanticsNode().boundsInRoot.height

        composeTestRule.onNodeWithTag("diag_sim_switch").performClick()
        composeTestRule.waitForIdle()

        val heightWhenEnabled = composeTestRule.onNodeWithTag("diag_content_area")
            .fetchSemanticsNode().boundsInRoot.height

        assertEquals(
            "Simulation mode must not steal vertical space from diagnostics " +
                "(disabled=${heightWhenDisabled}dp, enabled=${heightWhenEnabled}dp)",
            heightWhenDisabled,
            heightWhenEnabled,
            0.5f
        )
        composeTestRule.onNodeWithTag("diag_adapter_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diag_logs_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diag_open_sim_tools_btn").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("diag_sim_tools_dialog").assertCountEquals(0)
    }

    @Test
    fun simulationToolsAreOpenedOnDemandAndUseLiveSimulatedState() {
        val settings = mutableStateOf(
            LauncherSettings(language = AppLanguage.AR, useSimulationMode = true)
        )
        val vehicleState = mutableStateOf(VehicleState())
        val appliedPreset = mutableStateOf<SimulationPreset?>(null)
        val toggledDoor = mutableStateOf<String?>(null)
        composeDiagnostics(
            settings = settings,
            vehicleState = vehicleState,
            onPreset = { appliedPreset.value = it },
            onDoor = { toggledDoor.value = it },
            onRemoteKeyAnomaly = { active ->
                vehicleState.value = vehicleState.value.copy(remoteKeyLeftWarningActive = active)
            }
        )

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("diag_open_sim_tools_btn").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diag_sim_tools_dialog").assertDoesNotExist()

        composeTestRule.onNodeWithTag("diag_open_sim_tools_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("diag_sim_tools_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("diag_sim_preset_CITY_DRIVE_D").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(SimulationPreset.CITY_DRIVE_D, appliedPreset.value)

        composeTestRule.onNodeWithTag("diag_sim_door_FL").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("FL", toggledDoor.value)

        composeTestRule.onNodeWithTag("diag_sim_peps_anomaly")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("diag_sim_peps_anomaly")
            .assertIsSelected()

        composeTestRule.onNodeWithTag("diag_close_sim_tools_btn").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("diag_sim_tools_dialog").assertDoesNotExist()
    }

    @Test
    fun diagnosticsAndSimulationToolsRenderAcrossAllSupportedThemePalettes() {
        val palettes = listOf(
            ThemePalette.MIDNIGHT_LUXURY,
            ThemePalette.OBSIDIAN_SPORT,
            ThemePalette.CHAMPAGNE_TITANIUM,
            ThemePalette.DAYLIGHT_SILVER
        )

        palettes.forEach { palette ->
            val settings = mutableStateOf(
                LauncherSettings(
                    language = AppLanguage.AR,
                    useSimulationMode = true,
                    palette = palette
                )
            )
            val vehicleState = mutableStateOf(VehicleState())
            var selectedPreset: SimulationPreset? = null
            var toggledDoor: String? = null

            composeDiagnostics(
                settings = settings,
                vehicleState = vehicleState,
                onPreset = { selectedPreset = it },
                onDoor = { toggledDoor = it },
                onRemoteKeyAnomaly = { active ->
                    vehicleState.value = vehicleState.value.copy(remoteKeyLeftWarningActive = active)
                }
            )

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("diag_adapter_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("diag_logs_panel").assertIsDisplayed()
            composeTestRule.onNodeWithTag("diag_seatbelt_raw_card").assertIsDisplayed()
            composeTestRule.onNodeWithTag("diag_open_sim_tools_btn").assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("diag_sim_tools_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("diag_sim_preset_PARKED_READY")
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()
            assertEquals("Preset callback must remain functional for $palette", SimulationPreset.PARKED_READY, selectedPreset)

            composeTestRule.onNodeWithTag("diag_sim_door_FL")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            assertEquals("Door callback must remain functional for $palette", "FL", toggledDoor)

            composeTestRule.onNodeWithTag("diag_sim_peps_anomaly")
                .performScrollTo()
                .assertIsDisplayed()
                .performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("diag_sim_peps_anomaly").assertIsSelected()

            composeTestRule.onNodeWithTag("diag_close_sim_tools_btn").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("diag_sim_tools_dialog").assertDoesNotExist()
        }
    }

    @Test
    fun clearingDiagnosticLogsRequiresAnExplicitConfirmation() {
        val settings = mutableStateOf(LauncherSettings(language = AppLanguage.AR))
        var clearCalled = false
        composeDiagnostics(
            settings = settings,
            onClearLogs = { clearCalled = true }
        )

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("diag_manage_logs_button").performClick()
        composeTestRule.onNodeWithTag("diag_clear_logs_btn").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("diag_confirm_clear_logs_btn").assertIsDisplayed()
        assertFalse("Logs must not be cleared before confirmation", clearCalled)

        composeTestRule.onNodeWithTag("diag_confirm_clear_logs_btn").performClick()
        composeTestRule.waitForIdle()
        assertTrue("Confirming the action should clear logs", clearCalled)
    }

    private fun composeDiagnostics(
        settings: androidx.compose.runtime.MutableState<LauncherSettings>,
        vehicleState: androidx.compose.runtime.MutableState<VehicleState> = mutableStateOf(VehicleState()),
        onPreset: (SimulationPreset) -> Unit = {},
        onDoor: (String) -> Unit = {},
        onRemoteKeyAnomaly: (Boolean) -> Unit = {},
        onClearLogs: () -> Unit = {}
    ) {
        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings.value) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(widthDp = 634f, heightDp = 400f)
                ) {
                    DiagnosticsScreen(
                        settings = settings.value,
                        vehicleState = vehicleState.value,
                        adapters = emptyList(),
                        rawFrames = emptyList(),
                        logs = emptyList(),
                        logFileStats = 0 to 0L,
                        strings = LocalizedStrings.get(AppLanguage.AR),
                        onToggleSimulationMode = {
                            settings.value = settings.value.copy(useSimulationMode = it)
                        },
                        onToggleInvertSeatbelt = {},
                        onApplySimPreset = onPreset,
                        onToggleSimDoor = onDoor,
                        onToggleSimLight = {},
                        onToggleSimSeatbelt = {},
                        onToggleSimRemoteKeyAnomaly = onRemoteKeyAnomaly,
                        onBuildExportText = { "diagnostics" },
                        onShareZip = { null },
                        onExportUsb = {},
                        onClearLogs = onClearLogs
                    )
                }
            }
        }
    }
}
