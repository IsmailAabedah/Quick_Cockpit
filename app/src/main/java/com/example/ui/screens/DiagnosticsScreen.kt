package com.example.ui.screens

import com.example.ui.touch.rememberTouchFeedbackInteractionSource
import com.example.ui.touch.rememberTouchFeedbackCheckedChange

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.model.AdapterDiagnosticInfo
import com.example.model.AdapterHealth
import com.example.model.AppLanguage
import com.example.model.DiagnosticLogEntry
import com.example.model.DoorOpenState
import com.example.model.LauncherSettings
import com.example.model.RawCanFrameDebug
import com.example.model.SeatbeltState
import com.example.model.VehicleState
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitInlineDataRow
import com.example.ui.components.CockpitInlineSeparator
import com.example.ui.components.CockpitMetricSurface
import com.example.ui.components.CockpitSecondaryButton
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.LocalCockpitSemanticColors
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
    val semantic = LocalCockpitSemanticColors.current
    val ctx = LocalContext.current
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit

    var exportedText by remember { mutableStateOf<String?>(null) }
    var showSimulationTools by remember { mutableStateOf(false) }
    var showLogActions by remember { mutableStateOf(false) }
    var confirmClearLogs by remember { mutableStateOf(false) }
    var selectedPreset by remember(settings.useSimulationMode) { mutableStateOf<SimulationPreset?>(null) }

    LaunchedEffect(settings.useSimulationMode) {
        if (!settings.useSimulationMode) showSimulationTools = false
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        SimulationModeToolbar(
            enabled = settings.useSimulationMode,
            language = lang,
            compact = compact,
            onEnabledChange = onToggleSimulationMode,
            onOpenTools = { showSimulationTools = true }
        )

        // The diagnostics viewport has a stable parent and height. Opening simulation mode
        // only adds a button to the toolbar; it never inserts content above this area.
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("diag_content_area"),
            horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            CockpitGlassCard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("diag_adapter_panel"),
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
                            else -> strings.unavailable
                        }
                        val beltColor = when (vehicleState.driverSeatbelt.value) {
                            SeatbeltState.BUCKLED -> semantic.good
                            SeatbeltState.UNBUCKLED -> semantic.critical
                            else -> semantic.muted
                        }
                        val raw564Text = vehicleState.driverSeatbelt564Raw?.toString() ?: "—"
                        val raw722Text = vehicleState.driverSeatbelt722Raw?.toString() ?: "—"

                        CockpitMetricSurface(
                            modifier = Modifier.fillMaxWidth().testTag("diag_seatbelt_raw_card"),
                            accentColor = beltColor,
                            contentPadding = if (compact) 8.dp else 10.dp
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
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
                                        onCheckedChange = rememberTouchFeedbackCheckedChange(onToggleInvertSeatbelt),
                                        modifier = Modifier.testTag("diag_seatbelt_invert_switch")
                                    )
                                }
                            }
                        }
                    }
                    item {
                        CockpitSectionHeader(
                            title = localized(
                                lang,
                                "صحة المحولات والمسارات",
                                "Adapter Health & Active Routes",
                                "سلامت آداپتورها و مسیرهای فعال"
                            ),
                            badge = adapters.size.toString()
                        )
                    }
                    items(adapters, key = { it.id }) { adapter ->
                        val color = when (adapter.health) {
                            AdapterHealth.ACTIVE -> semantic.good
                            AdapterHealth.SIMULATED,
                            AdapterHealth.DEGRADED -> semantic.warning
                            AdapterHealth.CIRCUIT_OPEN,
                            AdapterHealth.UNAVAILABLE -> semantic.critical
                        }
                        CockpitMetricSurface(
                            modifier = Modifier.fillMaxWidth(),
                            accentColor = color,
                            contentPadding = 8.dp
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        adapter.name,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    CockpitInlineDataRow(
                                        items = listOf(
                                            adapterHealthLabel(adapter.health, lang),
                                            adapter.confidence.name
                                        ),
                                        modifier = Modifier.weight(0.9f),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = color,
                                        separatorHeight = 8.dp,
                                        itemGap = 4.dp
                                    )
                                }
                                CockpitInlineDataRow(
                                    items = listOfNotNull(
                                        adapter.activeRoute.takeIf { it.isNotBlank() },
                                        adapter.details.takeIf { it.isNotBlank() }
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    separatorHeight = 8.dp,
                                    itemGap = 5.dp
                                )
                                adapter.lastError?.let { error ->
                                    Text(
                                        error,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = semantic.critical
                                    )
                                }
                            }
                        }
                    }
                    item {
                        CockpitSectionHeader(
                            title = localized(lang, "إطارات CAN", "CAN Frames", "فریم‌های CAN"),
                            badge = rawFrames.size.toString()
                        )
                    }
                    items(
                        rawFrames.take(25),
                        key = { "${it.moduleType}-${it.frameId}-${it.timestampMs}" }
                    ) { frame ->
                        Text(
                            text = "mod=${frame.moduleType} id=0x${frame.frameId.toString(16).uppercase(Locale.US)} (${frame.frameId}) [${frame.hexPayload}]",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (adapters.isEmpty() && rawFrames.isEmpty()) {
                        item {
                            Text(
                                localized(lang, "لا توجد بيانات محولات أو إطارات CAN حالياً.", "No adapter or CAN frame data is available.", "در حال حاضر داده‌ای از آداپتورها یا فریم‌های CAN موجود نیست."),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            CockpitGlassCard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("diag_logs_panel"),
                contentPadding = metrics.cardPadding
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        CockpitSectionHeader(
                            title = localized(
                                lang,
                                "سجلات التشخيص",
                                "Diagnostic Logs",
                                "گزارش‌های عیب‌یابی"
                            ),
                            badge = logs.size.toString()
                        )
                        CockpitInlineDataRow(
                            items = logStatsItems(logFileStats, lang),
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            separatorHeight = 8.dp,
                            itemGap = 5.dp
                        )
                    }
                    Box {
                        TextButton(
                            onClick = { showLogActions = true },
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 3.dp),
                            modifier = Modifier.testTag("diag_manage_logs_button"),
                        interactionSource = rememberTouchFeedbackInteractionSource()) {
                            Text(
                                localized(lang, "إدارة", "Manage", "مدیریت"),
                                maxLines = 1
                            )
                        }
                        DropdownMenu(
                            expanded = showLogActions,
                            onDismissRequest = { showLogActions = false }
                        ) {
                            DropdownMenuItem(
                                modifier = Modifier.testTag("diag_export_zip_btn"),
                                text = { Text(strings.exportZipShare) },
                                onClick = {
                                    showLogActions = false
                                    val intent = onShareZip()
                                    if (intent != null) {
                                        runCatching {
                                            ctx.startActivity(
                                                Intent.createChooser(intent, strings.exportZipShare)
                                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                },
                            interactionSource = rememberTouchFeedbackInteractionSource())
                            DropdownMenuItem(
                                modifier = Modifier.testTag("diag_export_usb_btn"),
                                text = { Text(strings.exportToUsb) },
                                onClick = {
                                    showLogActions = false
                                    onExportUsb()
                                },
                            interactionSource = rememberTouchFeedbackInteractionSource())
                            DropdownMenuItem(
                                modifier = Modifier.testTag("diag_export_btn"),
                                text = { Text(strings.copyReport) },
                                onClick = {
                                    showLogActions = false
                                    exportedText = onBuildExportText()
                                },
                            interactionSource = rememberTouchFeedbackInteractionSource())
                            DropdownMenuItem(
                                modifier = Modifier.testTag("diag_clear_logs_btn"),
                                text = { Text(strings.clearLogs) },
                                onClick = {
                                    showLogActions = false
                                    confirmClearLogs = true
                                },
                            interactionSource = rememberTouchFeedbackInteractionSource())
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(logs.takeLast(80).reversed()) { log ->
                        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US)
                            .format(Date(log.timestampMs))
                        Text(
                            text = "[$timestamp ${log.level}] ${log.component}: ${log.message}",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.labelMedium,
                            color = when (log.level) {
                                "ERROR" -> semantic.critical
                                "WARN" -> semantic.warning
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    if (logs.isEmpty()) {
                        item {
                            Text(
                                localized(lang, "لا توجد سجلات تشخيص بعد.", "No diagnostic logs yet.", "هنوز گزارش عیب‌یابی ثبت نشده است."),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (settings.useSimulationMode && showSimulationTools) {
        SimulationToolsDialog(
            language = lang,
            compact = compact,
            vehicleState = vehicleState,
            strings = strings,
            selectedPreset = selectedPreset,
            onDismiss = { showSimulationTools = false },
            onApplyPreset = {
                selectedPreset = it
                onApplySimPreset(it)
            },
            onToggleDoor = {
                selectedPreset = null
                onToggleSimDoor(it)
            },
            onToggleLight = {
                selectedPreset = null
                onToggleSimLight(it)
            },
            onToggleSeatbelt = {
                selectedPreset = null
                onToggleSimSeatbelt()
            },
            onToggleRemoteKeyAnomaly = { active ->
                selectedPreset = null
                onToggleSimRemoteKeyAnomaly(active)
            }
        )
    }

    if (confirmClearLogs) {
        AlertDialog(
            onDismissRequest = { confirmClearLogs = false },
            title = {
                Text(localized(lang, "مسح سجلات التشخيص؟", "Clear diagnostic logs?", "گزارش‌های عیب‌یابی پاک شوند؟"))
            },
            text = {
                Text(
                    localized(
                        lang,
                        "سيؤدي ذلك إلى حذف السجلات الحالية. لا يمكن التراجع عن هذه العملية.",
                        "This will delete the current diagnostic logs. This action cannot be undone.",
                        "گزارش‌های فعلی حذف می‌شوند و این عملیات قابل بازگشت نیست."
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearLogs = false
                        onClearLogs()
                    },
                    modifier = Modifier.testTag("diag_confirm_clear_logs_btn"),
                interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.clearLogs) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearLogs = false }, interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.cancel) }
            }
        )
    }

    exportedText?.let { report ->
        AlertDialog(
            onDismissRequest = { exportedText = null },
            title = { Text(strings.navDiagnostics) },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    item {
                        Text(
                            report.take(2500),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        runCatching {
                            val outputDir = File(ctx.cacheDir, "diagnostics").apply { mkdirs() }
                            val file = File(outputDir, "quick_cockpit_diag.txt").apply { writeText(report) }
                            val uri = FileProvider.getUriForFile(
                                ctx,
                                "${ctx.packageName}.fileprovider",
                                file
                            )
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            ctx.startActivity(
                                Intent.createChooser(share, strings.exportZipShare)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        exportedText = null
                    },
                interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.exportZipShare) }
            },
            dismissButton = {
                TextButton(onClick = { exportedText = null }, interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun SimulationModeToolbar(
    enabled: Boolean,
    language: AppLanguage,
    compact: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onOpenTools: () -> Unit
) {
    val semantic = LocalCockpitSemanticColors.current
    CockpitGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("diag_simulation_toolbar"),
        accentColor = if (enabled) semantic.warning else MaterialTheme.colorScheme.primary,
        highlighted = enabled,
        contentPadding = if (compact) 7.dp else 9.dp
    ) {
        Row(
            // Reserve the same vertical measurement in both modes; the status pill
            // must not push the diagnostics panels down when simulation is enabled.
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.height(30.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        localized(language, "وضع المحاكاة", "Simulation Mode", "حالت شبیه‌سازی"),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    if (enabled) {
                        CockpitStatusPill(
                            label = localized(language, "بيانات افتراضية", "SIMULATED", "داده شبیه‌سازی"),
                            color = semantic.warning
                        )
                    }
                }
                Text(
                    text = if (enabled) {
                        localized(
                            language,
                            "البيانات المعروضة افتراضية وليست قراءة حقيقية من السيارة",
                            "Displayed values are simulated, not live vehicle readings",
                            "داده‌های نمایش‌داده‌شده شبیه‌سازی هستند، نه داده واقعی خودرو"
                        )
                    } else {
                        localized(language, "المحاكاة متوقفة", "Simulation is off", "شبیه‌سازی خاموش است")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (enabled) semantic.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Keep the toolbar's measured height identical in both modes.
            // The action is visible but disabled until simulation is explicitly enabled.
            CockpitSecondaryButton(
                enabled = enabled,
                highlighted = enabled,
                onClick = onOpenTools,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(36.dp).testTag("diag_open_sim_tools_btn")
            ) {
                Text(
                    localized(language, "أدوات الاختبار", "Test Tools", "ابزار آزمون"),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            Switch(
                checked = enabled,
                onCheckedChange = rememberTouchFeedbackCheckedChange(onEnabledChange),
                modifier = Modifier.testTag("diag_sim_switch")
            )
        }
    }
}

@Composable
private fun SimulationToolsDialog(
    language: AppLanguage,
    compact: Boolean,
    vehicleState: VehicleState,
    strings: CockpitStrings,
    selectedPreset: SimulationPreset?,
    onDismiss: () -> Unit,
    onApplyPreset: (SimulationPreset) -> Unit,
    onToggleDoor: (String) -> Unit,
    onToggleLight: (String) -> Unit,
    onToggleSeatbelt: () -> Unit,
    onToggleRemoteKeyAnomaly: (Boolean) -> Unit
) {
    val semantic = LocalCockpitSemanticColors.current
    val doorRows = listOf(
        listOf(
            DoorSimulationControl("FL", localized(language, "أمامي يسار", "Front left", "جلو چپ"), vehicleState.doors.frontLeft),
            DoorSimulationControl("FR", localized(language, "أمامي يمين", "Front right", "جلو راست"), vehicleState.doors.frontRight)
        ),
        listOf(
            DoorSimulationControl("RL", localized(language, "خلفي يسار", "Rear left", "عقب چپ"), vehicleState.doors.rearLeft),
            DoorSimulationControl("RR", localized(language, "خلفي يمين", "Rear right", "عقب راست"), vehicleState.doors.rearRight)
        ),
        listOf(
            DoorSimulationControl("TRUNK", localized(language, "الصندوق الخلفي", "Trunk", "صندوق عقب"), vehicleState.doors.trunk)
        )
    )
    val lightRows = listOf(
        listOf(
            LightSimulationControl("LOW", localized(language, "الضوء المنخفض", "Low beam", "نور پایین"), vehicleState.lights.lowBeam),
            LightSimulationControl("HIGH", localized(language, "الضوء العالي", "High beam", "نور بالا"), vehicleState.lights.highBeam)
        ),
        listOf(
            LightSimulationControl("FOG", localized(language, "مصابيح الضباب", "Fog lights", "مه‌شکن"), vehicleState.lights.frontFog),
            LightSimulationControl("LEFT", localized(language, "الإشارة اليسرى", "Left indicator", "راهنمای چپ"), vehicleState.lights.leftIndicatorActive)
        ),
        listOf(
            LightSimulationControl("RIGHT", localized(language, "الإشارة اليمنى", "Right indicator", "راهنمای راست"), vehicleState.lights.rightIndicatorActive),
            LightSimulationControl("HAZARD", localized(language, "أضواء التحذير", "Hazard lights", "فلاشر"), vehicleState.lights.hazardActive)
        )
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CockpitGlassCard(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.92f)
                .testTag("diag_sim_tools_dialog"),
            accentColor = semantic.warning,
            highlighted = true,
            contentPadding = if (compact) 9.dp else 14.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        localized(language, "أدوات المحاكاة والاختبار", "Simulation & Test Tools", "ابزار شبیه‌سازی و آزمون"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        localized(language, "غيّر الحالات لمعاينة سلوك الواجهة والتنبيهات", "Change states to preview UI and alert behavior", "برای بررسی رابط و هشدارها، وضعیت‌ها را تغییر دهید"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 3.dp),
                    modifier = Modifier.testTag("diag_close_sim_tools_btn"),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(localized(language, "إغلاق", "Close", "بستن"))
                }
            }
            Spacer(Modifier.height(5.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp)
            ) {
                SimulationSectionTitle(
                    localized(language, "السيناريوهات الجاهزة", "Preset scenarios", "سناریوهای آماده")
                )
                SimulationPreset.entries.chunked(2).forEachIndexed { index, presets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        presets.forEach { preset ->
                            FilterChip(
                                selected = selectedPreset == preset,
                                shape = MaterialTheme.shapes.small,
                                onClick = { onApplyPreset(preset) },
                                label = {
                                    Text(
                                        presetLabel(preset, language),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("diag_sim_preset_${preset.name}"),
                            interactionSource = rememberTouchFeedbackInteractionSource())
                        }
                        if (presets.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                SimulationSectionTitle(
                    localized(language, "الأبواب وحزام الأمان", "Doors & seatbelt", "درها و کمربند ایمنی")
                )
                doorRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        row.forEach { door ->
                            FilterChip(
                                selected = door.state == DoorOpenState.OPEN,
                                shape = MaterialTheme.shapes.small,
                                onClick = { onToggleDoor(door.key) },
                                label = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(door.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        CockpitInlineSeparator(height = 9.dp)
                                        Text(doorStateLabel(door.state, language), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("diag_sim_door_${door.key}"),
                            interactionSource = rememberTouchFeedbackInteractionSource())
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                FilterChip(
                    selected = vehicleState.driverSeatbelt.value == SeatbeltState.UNBUCKLED,
                    shape = MaterialTheme.shapes.small,
                    onClick = onToggleSeatbelt,
                    label = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(strings.seatbeltTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            CockpitInlineSeparator(height = 9.dp)
                            Text(
                                when (vehicleState.driverSeatbelt.value) {
                                    SeatbeltState.BUCKLED -> strings.seatbeltBuckled
                                    SeatbeltState.UNBUCKLED -> strings.seatbeltUnbuckled
                                    else -> strings.unavailable
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("diag_sim_seatbelt"),
                interactionSource = rememberTouchFeedbackInteractionSource())

                SimulationSectionTitle(
                    localized(language, "الأنوار ومفتاح السيارة", "Lights & remote key", "چراغ‌ها و کلید خودرو")
                )
                lightRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        row.forEach { light ->
                            FilterChip(
                                selected = light.active,
                                shape = MaterialTheme.shapes.small,
                                onClick = { onToggleLight(light.key) },
                                label = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(light.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        CockpitInlineSeparator(height = 9.dp)
                                        Text(
                                            if (light.active) localized(language, "مفعّل", "On", "روشن")
                                            else localized(language, "متوقف", "Off", "خاموش"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("diag_sim_light_${light.key}"),
                            interactionSource = rememberTouchFeedbackInteractionSource())
                        }
                    }
                }
                FilterChip(
                    selected = vehicleState.remoteKeyLeftWarningActive,
                    shape = MaterialTheme.shapes.small,
                    onClick = { onToggleRemoteKeyAnomaly(!vehicleState.remoteKeyLeftWarningActive) },
                    label = {
                        Text(
                            localized(
                                language,
                                if (vehicleState.remoteKeyLeftWarningActive) "محاكاة خلل المفتاح: نشطة" else "محاكاة خلل المفتاح: متوقفة",
                                if (vehicleState.remoteKeyLeftWarningActive) "Remote key anomaly: active" else "Remote key anomaly: off",
                                if (vehicleState.remoteKeyLeftWarningActive) "شبیه‌سازی ایراد کلید: فعال" else "شبیه‌سازی ایراد کلید: خاموش"
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("diag_sim_peps_anomaly"),
                interactionSource = rememberTouchFeedbackInteractionSource())
                Text(
                    localized(
                        language,
                        "الحالات الحالية المعروضة في الأزرار مأخوذة من بيانات المحاكاة نفسها.",
                        "Control labels reflect the current simulated vehicle state.",
                        "وضعیت فعلی نمایش‌داده‌شده روی دکمه‌ها از داده‌های خود شبیه‌سازی گرفته می‌شود."
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SimulationSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(top = 2.dp)
    )
}

private data class DoorSimulationControl(
    val key: String,
    val label: String,
    val state: DoorOpenState
)

private data class LightSimulationControl(
    val key: String,
    val label: String,
    val active: Boolean
)

private fun doorStateLabel(state: DoorOpenState, language: AppLanguage): String = when (state) {
    DoorOpenState.OPEN -> localized(language, "مفتوح", "Open", "باز")
    DoorOpenState.CLOSED -> localized(language, "مغلق", "Closed", "بسته")
    DoorOpenState.UNKNOWN -> localized(language, "غير معروف", "Unknown", "نامشخص")
}

private fun presetLabel(preset: SimulationPreset, language: AppLanguage): String = when (preset) {
    SimulationPreset.PARKED_READY -> localized(language, "متوقفة وجاهزة", "Parked & ready", "پارک و آماده")
    SimulationPreset.CITY_DRIVE_D -> localized(language, "قيادة مدينة D", "City drive · D", "رانندگی شهری · D")
    SimulationPreset.SPORT_DRIVE_S3 -> localized(language, "قيادة رياضية S3", "Sport drive · S3", "رانندگی اسپرت · S3")
    SimulationPreset.DOOR_AND_TRUNK_OPEN -> localized(language, "أبواب وصندوق مفتوح", "Doors & trunk open", "درها و صندوق باز")
    SimulationPreset.TPMS_LOW_WARNING -> localized(language, "تحذير ضغط الإطارات", "Low tyre pressure", "هشدار فشار تایر")
    SimulationPreset.REVERSE_GEAR -> localized(language, "الرجوع للخلف", "Reverse gear", "دنده عقب")
    SimulationPreset.CRANKING_TO_RUN -> localized(language, "تشغيل المحرك", "Cranking to run", "استارت تا روشن")
}

private fun adapterHealthLabel(health: AdapterHealth, language: AppLanguage): String = when (health) {
    AdapterHealth.ACTIVE -> localized(language, "نشط", "Active", "فعال")
    AdapterHealth.SIMULATED -> localized(language, "محاكاة", "Simulated", "شبیه‌سازی")
    AdapterHealth.DEGRADED -> localized(language, "متدهور", "Degraded", "مختل")
    AdapterHealth.CIRCUIT_OPEN -> localized(language, "الدائرة مفتوحة", "Circuit open", "مدار باز")
    AdapterHealth.UNAVAILABLE -> localized(language, "غير متاح", "Unavailable", "در دسترس نیست")
}

private fun logStatsItems(stats: Pair<Int, Long>, language: AppLanguage): List<String> {
    val sizeKb = stats.second / 1024
    return when (language) {
        AppLanguage.AR -> listOf("${stats.first} ملف", "${sizeKb} كيلوبايت")
        AppLanguage.EN -> listOf("${stats.first} files", "${sizeKb} KB")
        AppLanguage.FA -> listOf("${stats.first} فایل", "${sizeKb} کیلوبایت")
    }
}

private fun localized(
    language: AppLanguage,
    arabic: String,
    english: String,
    persian: String
): String = when (language) {
    AppLanguage.AR -> arabic
    AppLanguage.EN -> english
    AppLanguage.FA -> persian
}
