package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.model.AdapterDiagnosticInfo
import com.example.model.AdapterHealth
import com.example.model.DiagnosticLogEntry
import com.example.model.LauncherSettings
import com.example.model.RawCanFrameDebug
import com.example.ui.theme.CockpitColors
import com.example.vehicle.SimulationPreset
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    settings: LauncherSettings,
    adapters: List<AdapterDiagnosticInfo>,
    rawFrames: List<RawCanFrameDebug>,
    logs: List<DiagnosticLogEntry>,
    onToggleSimulationMode: (Boolean) -> Unit,
    onApplySimPreset: (SimulationPreset) -> Unit,
    onToggleSimDoor: (String) -> Unit,
    onToggleSimLight: (String) -> Unit,
    onToggleSimRemoteKeyAnomaly: (Boolean) -> Unit,
    onBuildExportText: () -> String,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    var exportedText by remember { mutableStateOf<String?>(null) }
    var pepsAnomaly by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Mode switch + Export
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Simulation Mode", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                Switch(
                    checked = settings.useSimulationMode,
                    onCheckedChange = onToggleSimulationMode,
                    modifier = Modifier.testTag("diag_sim_switch")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { exportedText = onBuildExportText() },
                    modifier = Modifier.testTag("diag_export_btn")
                ) { Text("Export") }
                OutlinedButton(onClick = onClearLogs) { Text("Clear") }
            }
        }

        // Simulation Controls Panel (only visible when explicitly enabled)
        if (settings.useSimulationMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CockpitColors.StatusWarning.copy(alpha = 0.12f))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SimulationPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = false,
                            onClick = { onApplySimPreset(preset) },
                            label = { Text(preset.name.replace('_', ' ')) }
                        )
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("FL", "FR", "RL", "RR", "TRUNK").forEach { d ->
                        OutlinedButton(onClick = { onToggleSimDoor(d) }) { Text("Door $d") }
                    }
                    listOf("LOW", "HIGH", "FOG", "LEFT", "RIGHT", "HAZARD").forEach { l ->
                        OutlinedButton(onClick = { onToggleSimLight(l) }) { Text(l) }
                    }
                    OutlinedButton(onClick = {
                        pepsAnomaly = !pepsAnomaly
                        onToggleSimRemoteKeyAnomaly(pepsAnomaly)
                    }) { Text(if (pepsAnomaly) "Clear PEPS Key" else "Sim PEPS Key") }
                }
            }
        }

        // Split: Left Adapter Health + Raw CAN, Right Bounded Logs
        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item { Text("Adapter Health & Active Routes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                items(adapters, key = { it.id }) { a ->
                    val color = when (a.health) {
                        AdapterHealth.ACTIVE -> CockpitColors.StatusGood
                        AdapterHealth.SIMULATED -> CockpitColors.StatusWarning
                        AdapterHealth.DEGRADED -> CockpitColors.StatusWarning
                        AdapterHealth.CIRCUIT_OPEN, AdapterHealth.UNAVAILABLE -> CockpitColors.StatusCritical
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .padding(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(a.name, fontWeight = FontWeight.Bold)
                            Text("${a.health.name} (${a.confidence.name})", style = MaterialTheme.typography.labelMedium, color = color)
                        }
                        Text("Route: ${a.activeRoute} ${if (a.details.isNotBlank()) "• ${a.details}" else ""}", style = MaterialTheme.typography.labelMedium)
                        a.lastError?.let { err ->
                            Text("Error: $err", style = MaterialTheme.typography.labelMedium, color = CockpitColors.StatusCritical)
                        }
                    }
                }
                item { Text("Raw CAN Frames (${rawFrames.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                items(rawFrames.take(25)) { f ->
                    Text(
                        text = "mod=${f.moduleType} id=0x${f.frameId.toString(16).uppercase(Locale.US)} (${f.frameId}) [${f.hexPayload}]",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item { Text("Sanitized Diagnostic Logs (${logs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                items(logs.takeLast(80).reversed()) { log ->
                    val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(log.timestampMs))
                    Text(
                        text = "[$ts ${log.level}] ${log.component}: ${log.message}",
                        style = MaterialTheme.typography.labelMedium,
                        color = when (log.level) {
                            "ERROR" -> CockpitColors.StatusCritical
                            "WARN" -> CockpitColors.StatusWarning
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }

    exportedText?.let { report ->
        AlertDialog(
            onDismissRequest = { exportedText = null },
            title = { Text("Sanitized Diagnostics Report") },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    item { Text(report.take(2000), style = MaterialTheme.typography.labelMedium) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    try {
                        val outDir = File(ctx.cacheDir, "diagnostics").apply { mkdirs() }
                        val file = File(outDir, "quick_cockpit_diag.txt").apply { writeText(report) }
                        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        ctx.startActivity(Intent.createChooser(share, "Share Diagnostics").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Throwable) {
                    }
                    exportedText = null
                }) { Text("Share File") }
            },
            dismissButton = {
                TextButton(onClick = { exportedText = null }) { Text("Close") }
            }
        )
    }
}
