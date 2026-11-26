package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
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
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    var exportedText by remember { mutableStateOf<String?>(null) }
    var pepsAnomaly by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        // Simulation Mode Switch + Persistent Log Stats + Share TXT / ZIP / USB Flash / Clear
        CockpitGlassCard(
            modifier = Modifier.fillMaxWidth(),
            accentColor = if (settings.useSimulationMode) CockpitColors.StatusWarning else MaterialTheme.colorScheme.primary,
            highlighted = settings.useSimulationMode,
            contentPadding = if (compact) 8.dp else 10.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "وضع المحاكاة"
                                AppLanguage.EN -> "Simulation Mode"
                                AppLanguage.FA -> "حالت شبیه‌سازی"
                            },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "${logFileStats.first} ملف • ${logFileStats.second / 1024} كيلوبايت"
                                AppLanguage.EN -> "${logFileStats.first} files • ${logFileStats.second / 1024} KB"
                                AppLanguage.FA -> "${logFileStats.first} فایل • ${logFileStats.second / 1024} KB"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    Switch(
                        checked = settings.useSimulationMode,
                        onCheckedChange = onToggleSimulationMode,
                        modifier = Modifier.testTag("diag_sim_switch")
                    )
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val btnPad = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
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
                        contentPadding = btnPad,
                        modifier = Modifier.testTag("diag_export_zip_btn")
                    ) { Text(strings.exportZipShare, maxLines = 1) }
                    OutlinedButton(
                        onClick = onExportUsb,
                        contentPadding = btnPad,
                        modifier = Modifier.testTag("diag_export_usb_btn")
                    ) { Text(strings.exportToUsb, maxLines = 1) }
                    OutlinedButton(
                        onClick = { exportedText = onBuildExportText() },
                        contentPadding = btnPad,
                        modifier = Modifier.testTag("diag_export_btn")
                    ) { Text(strings.copyReport, maxLines = 1) }
                    OutlinedButton(onClick = onClearLogs, contentPadding = btnPad) { Text(strings.clearLogs, maxLines = 1) }
                }
            }
        }

        // Simulation Controls Panel (only visible when explicitly enabled)
        if (settings.useSimulationMode) {
            CockpitGlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentColor = CockpitColors.StatusWarning,
                highlighted = true,
                contentPadding = 8.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                            OutlinedButton(onClick = { onToggleSimDoor(d) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(d) }
                        }
                        OutlinedButton(onClick = onToggleSimSeatbelt, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(strings.seatbeltTitle) }
                        listOf("LOW", "HIGH", "FOG", "LEFT", "RIGHT", "HAZARD").forEach { l ->
                            OutlinedButton(onClick = { onToggleSimLight(l) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(l) }
                        }
                        OutlinedButton(
                            onClick = {
                                pepsAnomaly = !pepsAnomaly
                                onToggleSimRemoteKeyAnomaly(pepsAnomaly)
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text(if (pepsAnomaly) "PEPS OFF" else "PEPS ON") }
                    }
                }
            }
        }

        // Split: Left Adapter Health + Raw CAN, Right Persistent Sanitized Logs
        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
            CockpitGlassCard(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = metrics.cardPadding
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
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
                                .clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .border(1.dp, beltColor.copy(alpha = 0.45f), RoundedCornerShape(11.dp))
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
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                CockpitStatusPill(label = beltStateText, color = beltColor)
                            }
                            Text(
                                text = "CAN 564 [b4.bit4 len1]: $raw564Text • CAN 722 [b2.bit0 len2]: $raw722Text",
                                fontFamily = FontFamily.Monospace,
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
                        CockpitSectionHeader(
                            title = when (lang) {
                                AppLanguage.AR -> "صحة المحولات والمسارات"
                                AppLanguage.EN -> "Adapter Health & Active Routes"
                                AppLanguage.FA -> "وضعیت آداپتورها و مسیرها"
                            },
                            badge = "${adapters.size}"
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
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                                .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(9.dp))
                                .padding(8.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(a.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${a.health.name} (${a.confidence.name})", style = MaterialTheme.typography.labelMedium, color = color)
                            }
                            Text("${a.activeRoute} ${if (a.details.isNotBlank()) "• ${a.details}" else ""}", style = MaterialTheme.typography.labelMedium)
                            a.lastError?.let { err ->
                                Text(err, style = MaterialTheme.typography.labelMedium, color = CockpitColors.StatusCritical)
                            }
                        }
                    }
                    item {
                        CockpitSectionHeader(title = "CAN Frames", badge = "${rawFrames.size}")
                    }
                    items(rawFrames.take(25)) { f ->
                        Text(
                            text = "mod=${f.moduleType} id=0x${f.frameId.toString(16).uppercase(Locale.US)} (${f.frameId}) [${f.hexPayload}]",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            CockpitGlassCard(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = metrics.cardPadding
            ) {
                CockpitSectionHeader(
                    title = when (lang) {
                        AppLanguage.AR -> "سجلات التشخيص الآمنة"
                        AppLanguage.EN -> "Sanitized Diagnostic Logs"
                        AppLanguage.FA -> "گزارش‌های ایمن عیب‌یابی"
                    },
                    badge = "${logs.size}"
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(logs.takeLast(80).reversed()) { log ->
                        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(log.timestampMs))
                        Text(
                            text = "[$ts ${log.level}] ${log.component}: ${log.message}",
                            fontFamily = FontFamily.Monospace,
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
