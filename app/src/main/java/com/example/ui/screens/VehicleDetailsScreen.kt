package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ObdDiagnosticState
import com.example.model.EngineRunningState
import com.example.model.LauncherSettings
import com.example.model.VehicleState
import com.example.ui.components.QuickVehicleGraphic
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.NumeralFormatter

@Composable
fun VehicleDetailsScreen(
    vehicleState: VehicleState,
    obdState: ObdDiagnosticState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onOpenFactoryCarSettings: () -> Unit,
    onDiscoverObd: () -> Unit,
    onConnectWifiObd: () -> Unit,
    onDisconnectObd: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Left: White/Black Saipa Quick Graphic + Doors/Lights legend
        Column(
            modifier = Modifier
                .weight(0.85f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Saipa Quick Automatic Full Plus", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            QuickVehicleGraphic(
                vehicleState = vehicleState,
                animationIntensity = settings.animationIntensity,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            OutlinedButton(onClick = onOpenFactoryCarSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Factory Car Settings (TPMS / Airbag)")
            }
        }

        // Right: Scrollable Telemetry, TPMS, OBD-II, CVT Info
        LazyColumn(
            modifier = Modifier
                .weight(1.3f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                SectionCard("Power & Drivetrain (Read-Only CAN)") {
                    InfoRow("Power Mode", vehicleState.powerMode.value?.name ?: "--")
                    InfoRow(
                        "Engine State",
                        when (vehicleState.engineRunning.value) {
                            EngineRunningState.RUNNING -> strings.engineRunning
                            EngineRunningState.STOPPED -> strings.engineStopped
                            else -> strings.unavailable
                        }
                    )
                    InfoRow("Gear / Sport", "${vehicleState.gear.value?.name ?: "?"} ${vehicleState.sportStep?.let { "S$it" } ?: ""}")
                    InfoRow("Overall Ratio", vehicleState.overallRatio.value?.toString() ?: "--")
                    InfoRow("Winter Mode", if (vehicleState.winterModeOn.value == true) "ON" else "OFF")
                    InfoRow("Central Lock", if (vehicleState.centralLocked.value == true) strings.centralLocked else strings.centralUnlocked)
                    InfoRow("Child Lock LED", if (vehicleState.childLockOn.value == true) "ON" else "OFF")
                    InfoRow("ICM Odometer", vehicleState.odometerIcmKm.value?.let { String.format("%.2f km", it) } ?: "--")
                    InfoRow("BCM Odometer", vehicleState.odometerBcmKm.value?.let { String.format("%.2f km", it) } ?: "--")
                    if (vehicleState.odometerMismatch) {
                        Text("Warning: BCM/ICM odometer discrepancy detected", color = CockpitColors.StatusWarning)
                    }
                }
            }

            item {
                SectionCard(strings.tpmsTitle) {
                    if (!vehicleState.tpms.systemConfigured) {
                        Text(strings.tpmsNotReady, color = CockpitColors.StatusMuted)
                    } else {
                        vehicleState.tpms.wheels.forEach { w ->
                            val p = if (w.isReady) NumeralFormatter.formatPressure(w.pressureBar, settings.pressureUnit, settings.numeralStyle) else "--"
                            val t = if (w.isReady && w.temperatureC != null) NumeralFormatter.formatTemp(w.temperatureC.toDouble(), settings.useFahrenheit, settings.numeralStyle) else "--"
                            val flag = when {
                                w.sensorError -> " [Sensor Error]"
                                w.airLeakError -> " [Leak]"
                                w.lowBattery -> " [Low Battery]"
                                else -> ""
                            }
                            InfoRow(w.position.name, "$p • $t$flag")
                        }
                    }
                }
            }

            item {
                SectionCard("Exterior Lighting Outputs (Frame 963)") {
                    val l = vehicleState.lights
                    InfoRow("DRL / Position", "${if (l.drl) "ON" else "OFF"} / ${if (l.positionLamp) "ON" else "OFF"}")
                    InfoRow("Low / High Beam", "${if (l.lowBeam) "ON" else "OFF"} / ${if (l.highBeam) "ON" else "OFF"}")
                    InfoRow("Front / Rear Fog", "${if (l.frontFog) "ON" else "OFF"} / ${if (l.rearFog) "ON" else "OFF"}")
                    InfoRow("Rear Defroster", if (l.rearDefroster) "ON" else "OFF")
                }
            }

            item {
                SectionCard(strings.obdTitle) {
                    Text(obdState.statusMessage, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onDiscoverObd) { Text("Discover") }
                        OutlinedButton(onClick = onConnectWifiObd) { Text("Wi-Fi ELM327") }
                        if (obdState.isConnected) {
                            OutlinedButton(onClick = onDisconnectObd) { Text("Disconnect") }
                        }
                    }
                    obdState.discoveredAdapters.forEach { ep ->
                        Text("• $ep", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            item {
                SectionCard("CVT Selector & Safety Reference") {
                    Text(
                        "P: Park (engage handbrake on slopes) • R: Reverse (stop completely before shifting) • N: Neutral • D: Drive • S: Sport stepped ratio (S1–S6). No electronic CVT adaptation or reset commands are executed by this launcher.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}
