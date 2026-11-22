package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.example.model.AppLanguage
import com.example.model.DiagnosticLogEntry
import com.example.model.LauncherSettings
import com.example.model.RawCanFrameDebug
import com.example.model.SeatbeltState
import com.example.model.VehicleState
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.vehicle.SimulationPreset
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    settings: LauncherSettings,
    vehicleState: VehicleState,
    adapters: List<AdapterDiagnosticInfo>,
    rawFrames: List<RawCanFrameDebug>,
    logs: List<DiagnosticLogEntry>,
    logFileStats: Pair<Int, Long>,
    strings: CockpitStrings,
    onToggleSimulationMode: (Boolean) -> Unit,
    onToggleInvertSeatbelt: (Boolean) -> Unit,
    onApplySimPreset: (SimulationPreset) -> Unit,
    onToggleSimDoor: (String) -> Unit,
    onToggleSimLight: (String) -> Unit,
    onToggleSimSeatbelt: () -> Unit,
    onToggleSimRemoteKeyAnomaly: (Boolean) -> Unit,
    onBuildExportText: () -> String,
    onShareZip: () -> Intent?,
    onExportUsb: () -> Unit,
    onClearLogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val lang = settings.language
    var exportedText by remember { mutableStateOf<String?>(null) }
    var pepsAnomaly by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Simulation Mode Switch + Persistent Log Stats + Share TXT / ZIP / USB Flash / Clear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Column {
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "وضع المحاكاة"
                            AppLanguage.EN -> "Simulation Mode"
                            AppLanguage.FA -> "حالت شبیه‌سازی"
                        },
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "${logFileStats.first} ملف • ${logFileStats.second / 1024} كيلوبايت"
                            AppLanguage.EN -> "${logFileStats.first} files • ${logFileStats.second / 1024} KB"
                            AppLanguage.FA -> "${logFileStats.first} فایل • ${logFileStats.second / 1024} KB"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.useSimulationMode,
                    onCheckedChange = onToggleSimulationMode,
                    modifier = Modifier.testTag("diag_sim_switch")
                )
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = {
                        val intent = onShareZip()
                        if (intent != null) {
                            try {
                                ctx.startActivity(Intent.createChooser(intent, strings.exportZipShare).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (_: Throwable) {
                            }
                        }
                    },
                    modifier = Modifier.testTag("diag_export_zip_btn")
                ) { Text(strings.exportZipShare) }
                OutlinedButton(
                    onClick = onExportUsb,
                    modifier = Modifier.testTag("diag_export_usb_btn")
                ) { Text(strings.exportToUsb) }
                OutlinedButton(
                    onClick = { exportedText = onBuildExportText() },
                    modifier = Modifier.testTag("diag_export_btn")
                ) { Text(strings.copyReport) }
                OutlinedButton(onClick = onClearLogs) { Text(strings.clearLogs) }
            }
        }

        // Simulation Controls Panel (only visible when explicitly enabled)
        if (settings.useSimulationMode) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CockpitColors.StatusWarning.copy(alpha = 0.12f))
                    .border(1.dp, CockpitColors.StatusWarning.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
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
                        OutlinedButton(onClick = { onToggleSimDoor(d) }) { Text(d) }
                    }
                    OutlinedButton(onClick = onToggleSimSeatbelt) { Text(strings.seatbeltTitle) }
                    listOf("LOW", "HIGH", "FOG", "LEFT", "RIGHT", "HAZARD").forEach { l ->
                        OutlinedButton(onClick = { onToggleSimLight(l) }) { Text(l) }
                    }
                    OutlinedButton(onClick = {
                        pepsAnomaly = !pepsAnomaly
                        onToggleSimRemoteKeyAnomaly(pepsAnomaly)
                    }) { Text(if (pepsAnomaly) "PEPS OFF" else "PEPS ON") }
                }
            }
        }

        // Split: Left Adapter Health + Raw CAN, Right Persistent Sanitized Logs
        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    val beltStateText = when (vehicleState.driverSeatbelt.value) {
                        SeatbeltState.BUCKLED -> strings.seatbeltBuckled
                        SeatbeltState.UNBUCKLED -> strings.seatbeltUnbuckled
                        else -> "—"
                    }
                    val beltColor = when (vehicleState.driverSeatbelt.value) {
                        SeatbeltState.BUCKLED -> CockpitColors.StatusGood
                        SeatbeltState.UNBUCKLED -> CockpitColors.StatusCritical
                        else -> CockpitColors.StatusMuted
                    }
                    val raw564Text = vehicleState.driverSeatbelt564Raw?.toString() ?: "null"
                    val raw722Text = vehicleState.driverSeatbelt722Raw?.toString() ?: "null"
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(10.dp)
                            .testTag("diag_seatbelt_raw_card"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.seatbeltRawDiagTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = beltStateText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = beltColor
                            )
                        }
                        Text(
                            text = "CAN 564 [b4.bit4 len1]: $raw564Text • CAN 722 [b2.bit0 len2]: $raw722Text",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strings.seatbeltPolarityInvert} (${if (settings.invertSeatbeltPolarity) "1=Buckled" else "0=Buckled"})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = settings.invertSeatbeltPolarity,
                                onCheckedChange = onToggleInvertSeatbelt,
                                modifier = Modifier.testTag("diag_seatbelt_invert_switch")
                            )
                        }
                    }
                }
                item {
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "صحة المحولات والمسارات"
                            AppLanguage.EN -> "Adapter Health & Active Routes"
                            AppLanguage.FA -> "وضعیت آداپتورها و مسیرها"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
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
                        Text("${a.activeRoute} ${if (a.details.isNotBlank()) "• ${a.details}" else ""}", style = MaterialTheme.typography.labelMedium)
                        a.lastError?.let { err ->
                            Text(err, style = MaterialTheme.typography.labelMedium, color = CockpitColors.StatusCritical)
                        }
                    }
                }
                item {
                    Text(
                        text = "CAN (${rawFrames.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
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
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "سجلات التشخيص الآمنة (${logs.size})"
                            AppLanguage.EN -> "Sanitized Diagnostic Logs (${logs.size})"
                            AppLanguage.FA -> "گزارش‌های ایمن عیب‌یابی (${logs.size})"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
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
            title = { Text(strings.navDiagnostics) },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    item { Text(report.take(2500), style = MaterialTheme.typography.labelMedium) }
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
                        ctx.startActivity(Intent.createChooser(share, strings.exportZipShare).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Throwable) {
                    }
                    exportedText = null
                }) { Text(strings.exportZipShare) }
            },
            dismissButton = {
                TextButton(onClick = { exportedText = null }) { Text(strings.cancel) }
            }
        )
    }
}
