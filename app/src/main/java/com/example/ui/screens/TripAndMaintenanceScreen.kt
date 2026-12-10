package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.NotificationNavigationTarget
import com.example.data.FuelLogEntity
import com.example.data.FuelAnalyticsCalculator
import com.example.data.FuelConsumptionReading
import com.example.data.MaintenanceEntity
import com.example.data.MaintenanceHistoryEntity
import com.example.data.MaintenanceBackupStatus
import com.example.data.MaintenanceSchedulePolicy
import com.example.data.TpmsHistoryEntity
import com.example.data.TripEntity
import com.example.data.ZeroToHundredState
import com.example.data.isZeroToHundredReady
import com.example.model.AppLanguage
import com.example.model.FactoryMaintenanceReminder
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.OdometerPreference
import com.example.model.VehicleState
import com.example.ui.components.CockpitAnimatedContent
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitSegmentedTab
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.TpmsHistoryCard
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import java.util.Locale
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.delay

@Composable
fun TripAndMaintenanceScreen(
    vehicleState: VehicleState,
    liveTrip: LiveTripMetrics,
    tripHistory: List<TripEntity>,
    tpmsHistory: List<TpmsHistoryEntity>,
    fuelLogs: List<FuelLogEntity>,
    maintenanceItems: List<MaintenanceEntity>,
    maintenanceHistory: List<MaintenanceHistoryEntity>,
    maintenanceBackupStatus: MaintenanceBackupStatus,
    notificationsPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    factoryReminders: List<FactoryMaintenanceReminder>,
    zeroToHundredMs: Long?,
    zeroToHundredState: ZeroToHundredState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onStartTrip: () -> Unit,
    onEndTrip: () -> Unit,
    onResetTrip: () -> Unit,
    onArmZeroToHundred: () -> Unit,
    onCancelZeroToHundred: () -> Unit,
    onClearTrips: () -> Unit,
    onAddFuelLog: (Double, Double?, Double, Boolean, String) -> Unit,
    onUpdateFuelLogFullTank: (Long, Boolean) -> Unit,
    onDeleteFuelLog: (Long) -> Unit,
    onUpdateMaintenance: (MaintenanceEntity) -> Unit,
    onToggleMaintenanceNotifications: (MaintenanceEntity) -> Unit,
    onRecordMaintenanceService: (MaintenanceEntity, Long, Double?, Double?, String, String) -> Unit,
    onAddCustomMaintenance: (String, Int?, Int?) -> Unit,
    onCreateMaintenanceBackup: () -> Unit,
    onSyncMaintenanceBackup: () -> Unit,
    onRestoreMaintenanceBackup: () -> Unit,
    notificationTarget: NotificationNavigationTarget? = null,
    onNotificationTargetConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Trips, 1=Fuel, 2=Maintenance, 3=TPMS history
    LaunchedEffect(notificationTarget?.requestId) {
        if (notificationTarget != null) selectedTab = 2
    }
    val metrics = LocalCockpitMetrics.current

    val currentOdoKm = MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
        vehicle = vehicleState,
        settings = settings
    )

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CockpitSegmentedTab(
                label = strings.tripCurrent,
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                leadingIcon = { Icon(Icons.Filled.Route, null, Modifier.size(16.dp)) },
                modifier = Modifier.weight(1f).testTag("tab_trips")
            )
            CockpitSegmentedTab(
                label = strings.fuelLogTitle,
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                leadingIcon = { Icon(Icons.Filled.LocalGasStation, null, Modifier.size(16.dp)) },
                modifier = Modifier.weight(1f).testTag("tab_fuel")
            )
            CockpitSegmentedTab(
                label = strings.maintenanceTitle,
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                leadingIcon = { Icon(Icons.Filled.Build, null, Modifier.size(16.dp)) },
                modifier = Modifier.weight(1f).testTag("tab_maintenance")
            )
            CockpitSegmentedTab(
                label = strings.tpmsTitle,
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                modifier = Modifier.weight(1f).testTag("tab_tpms")
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            CockpitAnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.fillMaxSize()
            ) { tab ->
                when (tab) {
                0 -> TripsTab(
                    vehicleState = vehicleState,
                    liveTrip = liveTrip,
                    tripHistory = tripHistory,
                    zeroToHundredMs = zeroToHundredMs,
                    zeroToHundredState = zeroToHundredState,
                    settings = settings,
                    strings = strings,
                    onStartTrip = onStartTrip,
                    onEndTrip = onEndTrip,
                    onResetTrip = onResetTrip,
                    onArmZeroToHundred = onArmZeroToHundred,
                    onCancelZeroToHundred = onCancelZeroToHundred,
                    onClearTrips = onClearTrips
                )
                1 -> FuelLogTab(
                    currentOdoKm = currentOdoKm,
                    fuelLogs = fuelLogs,
                    settings = settings,
                    strings = strings,
                    onAddFuelLog = onAddFuelLog,
                    onUpdateFuelLogFullTank = onUpdateFuelLogFullTank,
                    onDeleteFuelLog = onDeleteFuelLog
                )
                2 -> MaintenanceTab(
                    currentOdoKm = currentOdoKm,
                    items = maintenanceItems,
                    factoryReminders = factoryReminders,
                    history = maintenanceHistory,
                    backupStatus = maintenanceBackupStatus,
                    notificationsPermissionGranted = notificationsPermissionGranted,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    settings = settings,
                    strings = strings,
                    onUpdateItem = onUpdateMaintenance,
                    onToggleNotifications = onToggleMaintenanceNotifications,
                    onRecordService = onRecordMaintenanceService,
                    onAddCustomItem = onAddCustomMaintenance,
                    onCreateBackup = onCreateMaintenanceBackup,
                    onSyncBackup = onSyncMaintenanceBackup,
                    onRestoreBackup = onRestoreMaintenanceBackup,
                    notificationTarget = notificationTarget,
                    onNotificationTargetConsumed = onNotificationTargetConsumed
                )
                else -> TpmsHistoryTab(
                    history = tpmsHistory,
                    settings = settings,
                    strings = strings
                )
                }
            }
        }
    }
}

@Composable
private fun TpmsHistoryTab(
    history: List<TpmsHistoryEntity>,
    settings: LauncherSettings,
    strings: CockpitStrings
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
    ) {
        TpmsHistoryCard(
            history = history,
            settings = settings,
            strings = strings,
            modifier = Modifier.fillMaxWidth().testTag("trip_tpms_history_card")
        )
    }
}

@Composable
private fun TripsTab(
    vehicleState: VehicleState,
    liveTrip: LiveTripMetrics,
    tripHistory: List<TripEntity>,
    zeroToHundredMs: Long?,
    zeroToHundredState: ZeroToHundredState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onStartTrip: () -> Unit,
    onEndTrip: () -> Unit,
    onResetTrip: () -> Unit,
    onArmZeroToHundred: () -> Unit,
    onCancelZeroToHundred: () -> Unit,
    onClearTrips: () -> Unit
) {
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        CockpitGlassCard(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            accentColor = primary,
            highlighted = liveTrip.isActive,
            contentPadding = if (compact) 10.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
            ) {
                CockpitSectionHeader(
                    title = strings.tripCurrent,
                    badge = if (liveTrip.isActive) strings.liveBadge else null,
                    badgeColor = CockpitColors.StatusGood
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TripMetricTile(
                        label = strings.tripDistance,
                        value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", liveTrip.distanceKm), settings.numeralStyle),
                        modifier = Modifier.weight(1f)
                    )
                    TripMetricTile(
                        label = strings.tripAvgSpeed,
                        value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", liveTrip.averageSpeedKmh), settings.numeralStyle),
                        modifier = Modifier.weight(1f)
                    )
                    TripMetricTile(
                        label = strings.tripMaxSpeed,
                        value = NumeralFormatter.formatDigits("${liveTrip.maxSpeedKmh}", settings.numeralStyle),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TripMetricTile(
                        label = strings.tripIgnitionTime,
                        value = NumeralFormatter.formatDuration(liveTrip.ignitionElapsedSec, settings.numeralStyle),
                        modifier = Modifier.weight(1f)
                    )
                    TripMetricTile(
                        label = strings.tripEngineTime,
                        value = NumeralFormatter.formatDuration(liveTrip.engineRunningSec, settings.numeralStyle),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!liveTrip.isActive) {
                        Button(onClick = onStartTrip, modifier = Modifier.weight(1f).height(42.dp)) { Text(strings.startTripBtn, maxLines = 1) }
                    } else {
                        OutlinedButton(onClick = onEndTrip, modifier = Modifier.weight(1f).height(42.dp)) { Text(strings.endTripBtn, maxLines = 1) }
                    }
                    OutlinedButton(onClick = onResetTrip, modifier = Modifier.weight(1f).height(42.dp)) { Text(strings.resetTripBtn, maxLines = 1) }
                }

                val isStopped = isZeroToHundredReady(vehicleState, System.currentTimeMillis())
                val isAccelerationTestActive = zeroToHundredState != ZeroToHundredState.IDLE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(11.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.zeroToHundredTitle, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = zeroToHundredMs?.let {
                                NumeralFormatter.formatDigits(String.format(Locale.US, "%.2f s", it / 1000.0), settings.numeralStyle)
                            } ?: when (zeroToHundredState) {
                                ZeroToHundredState.ARMED -> when (lang) {
                                    AppLanguage.AR -> "تم التجهيز؛ ابدأ التسارع"
                                    AppLanguage.EN -> "Armed — accelerate to start"
                                    AppLanguage.FA -> "آماده است؛ شتاب بگیرید"
                                }
                                ZeroToHundredState.RUNNING -> when (lang) {
                                    AppLanguage.AR -> "جارٍ قياس التسارع إلى 100..."
                                    AppLanguage.EN -> "Measuring acceleration to 100..."
                                    AppLanguage.FA -> "اندازه‌گیری شتاب تا ۱۰۰..."
                                }
                                ZeroToHundredState.IDLE -> if (isStopped) {
                                    when (lang) {
                                        AppLanguage.AR -> "السيارة متوقفة وجاهزة للتجهيز"
                                        AppLanguage.EN -> "Stopped — ready to arm"
                                        AppLanguage.FA -> "خودرو متوقف و آماده‌سازی ممکن است"
                                    }
                                } else {
                                    when (lang) {
                                        AppLanguage.AR -> "توقف تماماً للتجهيز"
                                        AppLanguage.EN -> "Stop completely to prepare"
                                        AppLanguage.FA -> "برای آماده‌سازی کاملاً متوقف شوید"
                                    }
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    OutlinedButton(
                        onClick = if (isAccelerationTestActive) onCancelZeroToHundred else onArmZeroToHundred,
                        enabled = isAccelerationTestActive || isStopped,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Timer, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isAccelerationTestActive) {
                                when (lang) {
                                    AppLanguage.AR -> "إلغاء"
                                    AppLanguage.EN -> "Cancel"
                                    AppLanguage.FA -> "لغو"
                                }
                            } else strings.armZeroToHundredBtn,
                            maxLines = 1
                        )
                    }
                }

                val parkedTrip = tripHistory.firstOrNull { it.endLat != null && it.endLon != null }
                if (parkedTrip != null) {
                    val gpsPrefix = when (lang) {
                        AppLanguage.AR -> "آخر موقع ركن GPS"
                        AppLanguage.EN -> "Last Parking GPS"
                        AppLanguage.FA -> "آخرین موقعیت پارک GPS"
                    }
                    Text(
                        text = "$gpsPrefix: ${String.format(Locale.US, "%.5f, %.5f", parkedTrip.endLat, parkedTrip.endLon)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        CockpitGlassCard(
            modifier = Modifier.weight(1.08f).fillMaxHeight(),
            contentPadding = if (compact) 10.dp else 12.dp
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                CockpitSectionHeader(title = strings.tripHistory, badge = "${tripHistory.size}", modifier = Modifier.weight(1f))
                if (tripHistory.isNotEmpty()) {
                    TextButton(onClick = { showClearHistoryDialog = true }) { Text(strings.clearHistoryBtn) }
                }
            }
            Spacer(Modifier.height(6.dp))
            if (tripHistory.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(strings.unavailable, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(tripHistory, key = { it.id }) { trip ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = NumeralFormatter.formatDate(trip.startTimeMs, settings.calendarType, settings.language, settings.numeralStyle),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when (settings.language) {
                                        AppLanguage.AR -> "إشعال: ${NumeralFormatter.formatDuration(trip.ignitionDurationSec, settings.numeralStyle)} • محرك: ${NumeralFormatter.formatDuration(trip.engineRunningDurationSec, settings.numeralStyle)}"
                                        AppLanguage.EN -> "Ign: ${NumeralFormatter.formatDuration(trip.ignitionDurationSec, settings.numeralStyle)} • Engine: ${NumeralFormatter.formatDuration(trip.engineRunningDurationSec, settings.numeralStyle)}"
                                        AppLanguage.FA -> "سوئیچ: ${NumeralFormatter.formatDuration(trip.ignitionDurationSec, settings.numeralStyle)} • موتور: ${NumeralFormatter.formatDuration(trip.engineRunningDurationSec, settings.numeralStyle)}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", trip.distanceKm), settings.numeralStyle),
                                    fontWeight = FontWeight.Bold,
                                    color = primary
                                )
                                Text(
                                    text = "${strings.tripMaxSpeed}: ${NumeralFormatter.formatDigits("${trip.maxSpeedKmh}", settings.numeralStyle)}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            title = {
                Text(when (lang) {
                    AppLanguage.AR -> "حذف سجل الرحلات؟"
                    AppLanguage.EN -> "Clear trip history?"
                    AppLanguage.FA -> "حذف تاریخچه سفرها؟"
                })
            },
            text = {
                Text(when (lang) {
                    AppLanguage.AR -> "سيتم حذف جميع الرحلات المحفوظة نهائياً."
                    AppLanguage.EN -> "All saved trips will be permanently deleted."
                    AppLanguage.FA -> "همه سفرهای ذخیره‌شده برای همیشه حذف می‌شوند."
                })
            },
            confirmButton = {
                TextButton(onClick = {
                    onClearTrips()
                    showClearHistoryDialog = false
                }) { Text(strings.clearHistoryBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }) { Text(strings.cancelPreview) }
            }
        )
    }

}

@Composable
private fun TripMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            value,
            fontFamily = DigitalSpeedFontFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FuelLogTab(
    currentOdoKm: Double?,
    fuelLogs: List<FuelLogEntity>,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onAddFuelLog: (Double, Double?, Double, Boolean, String) -> Unit,
    onUpdateFuelLogFullTank: (Long, Boolean) -> Unit,
    onDeleteFuelLog: (Long) -> Unit
) {
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    var selectedPane by remember { mutableIntStateOf(0) } // 0=history, 1=analytics
    var showAddForm by remember { mutableStateOf(false) }
    var litersText by remember { mutableStateOf("") }
    var costText by remember { mutableStateOf("") }
    var odoText by remember {
        mutableStateOf(currentOdoKm?.let { String.format(Locale.US, "%.0f", it) } ?: "")
    }
    var fullTank by remember { mutableStateOf(false) }
    var fuelFormError by remember { mutableStateOf<String?>(null) }
    var noteText by remember { mutableStateOf("") }
    var selectedPeriod by remember { mutableIntStateOf(0) }
    var pendingFuelDeleteId by remember { mutableStateOf<Long?>(null) }

    // Keep the live odometer as an initial suggestion, but never overwrite text while the
    // driver is editing the field as fresh CAN/vehicle samples arrive.
    LaunchedEffect(currentOdoKm) {
        if (odoText.isBlank() && currentOdoKm != null) {
            odoText = String.format(Locale.US, "%.0f", currentOdoKm)
        }
    }

    val sortedFuelLogs = remember(fuelLogs) {
        fuelLogs.sortedWith(compareByDescending<FuelLogEntity> { it.timestampMs }.thenByDescending { it.id })
    }
    val periodDays = when (selectedPeriod) {
        0 -> 30
        1 -> 90
        else -> null
    }
    val analytics = remember(fuelLogs, selectedPeriod) {
        FuelAnalyticsCalculator.summarize(fuelLogs, periodDays)
    }
    val formattedCount = NumeralFormatter.formatDigits(fuelLogs.size.toString(), settings.numeralStyle)

    val litersLabel = when (lang) {
        AppLanguage.AR -> "الكمية • لتر"
        AppLanguage.EN -> "Fuel • L"
        AppLanguage.FA -> "مقدار • لیتر"
    }
    val odoLabel = when (lang) {
        AppLanguage.AR -> "قراءة العداد • كم"
        AppLanguage.EN -> "Odometer • km"
        AppLanguage.FA -> "کیلومترشمار • km"
    }
    val costLabel = when (lang) {
        AppLanguage.AR -> "التكلفة"
        AppLanguage.EN -> "Cost"
        AppLanguage.FA -> "هزینه"
    }
    val noteLabel = when (lang) {
        AppLanguage.AR -> "ملاحظة (اختياري)"
        AppLanguage.EN -> "Note (optional)"
        AppLanguage.FA -> "یادداشت (اختیاری)"
    }
    val fullLabel = when (lang) {
        AppLanguage.AR -> "تعبئة كاملة"
        AppLanguage.EN -> "Full tank"
        AppLanguage.FA -> "باک کامل"
    }
    val partialLabel = when (lang) {
        AppLanguage.AR -> "تعبئة جزئية"
        AppLanguage.EN -> "Partial refill"
        AppLanguage.FA -> "سوخت‌گیری جزئی"
    }
    val toggleFillTypeDescription = when (lang) {
        AppLanguage.AR -> "تغيير نوع التعبئة"
        AppLanguage.EN -> "Change refill type"
        AppLanguage.FA -> "تغییر نوع سوخت‌گیری"
    }
    val deleteEntryDescription = when (lang) {
        AppLanguage.AR -> "حذف سجل التعبئة"
        AppLanguage.EN -> "Delete fuel entry"
        AppLanguage.FA -> "حذف ثبت سوخت‌گیری"
    }
    val saveLabel = when (lang) {
        AppLanguage.AR -> "حفظ التعبئة"
        AppLanguage.EN -> "Save refill"
        AppLanguage.FA -> "ذخیره سوخت‌گیری"
    }
    val historyLabel = when (lang) {
        AppLanguage.AR -> "السجل"
        AppLanguage.EN -> "History"
        AppLanguage.FA -> "سوابق"
    }
    val analyticsLabel = when (lang) {
        AppLanguage.AR -> "الإحصائيات"
        AppLanguage.EN -> "Statistics"
        AppLanguage.FA -> "آمار"
    }
    val addLabel = when (lang) {
        AppLanguage.AR -> "إضافة تعبئة"
        AppLanguage.EN -> "Add refill"
        AppLanguage.FA -> "ثبت سوخت‌گیری"
    }
    val backToHistoryLabel = when (lang) {
        AppLanguage.AR -> "العودة إلى السجل"
        AppLanguage.EN -> "Back to history"
        AppLanguage.FA -> "بازگشت به سوابق"
    }
    val newestFirstLabel = when (lang) {
        AppLanguage.AR -> "الأحدث أولاً"
        AppLanguage.EN -> "Newest first"
        AppLanguage.FA -> "جدیدترین"
    }
    val emptyHistoryTitle = when (lang) {
        AppLanguage.AR -> "لا توجد تعبئات مسجلة بعد"
        AppLanguage.EN -> "No refills recorded yet"
        AppLanguage.FA -> "هنوز سوخت‌گیری ثبت نشده است"
    }
    val emptyHistoryDescription = when (lang) {
        AppLanguage.AR -> "أضف تعبئة لبدء متابعة الاستهلاك."
        AppLanguage.EN -> "Add a refill to start tracking consumption."
        AppLanguage.FA -> "برای پیگیری مصرف، یک سوخت‌گیری ثبت کنید."
    }
    val historyTitle = when (lang) {
        AppLanguage.AR -> "سجل التعبئة"
        AppLanguage.EN -> "Refill history"
        AppLanguage.FA -> "تاریخچه سوخت‌گیری"
    }
    val analyticsTitle = when (lang) {
        AppLanguage.AR -> "إحصائيات الوقود والتكلفة"
        AppLanguage.EN -> "Fuel & running cost"
        AppLanguage.FA -> "آمار سوخت و هزینه"
    }
    val totalCostLabel = when (lang) {
        AppLanguage.AR -> "إجمالي التكلفة"
        AppLanguage.EN -> "Total cost"
        AppLanguage.FA -> "هزینه کل"
    }
    val totalLitersLabel = when (lang) {
        AppLanguage.AR -> "إجمالي الوقود"
        AppLanguage.EN -> "Total fuel"
        AppLanguage.FA -> "مجموع سوخت"
    }
    val measuredAvgLabel = when (lang) {
        AppLanguage.AR -> "استهلاك مقاس • لتر/100 كم"
        AppLanguage.EN -> "Measured • L/100 km"
        AppLanguage.FA -> "مصرف اندازه‌گیری‌شده"
    }
    val estimatedAvgLabel = when (lang) {
        AppLanguage.AR -> "استهلاك تقديري • لتر/100 كم"
        AppLanguage.EN -> "Estimated • L/100 km"
        AppLanguage.FA -> "مصرف تخمینی"
    }
    val avgLabel = when (lang) {
        AppLanguage.AR -> "الاستهلاك • لتر/100 كم"
        AppLanguage.EN -> "Consumption • L/100 km"
        AppLanguage.FA -> "مصرف • لیتر/۱۰۰کم"
    }
    val costPerKmLabel = when (lang) {
        AppLanguage.AR -> "تكلفة الكيلومتر"
        AppLanguage.EN -> "Cost per km"
        AppLanguage.FA -> "هزینه هر کیلومتر"
    }
    val trendTitle = when (lang) {
        AppLanguage.AR -> "اتجاه الاستهلاك"
        AppLanguage.EN -> "Consumption trend"
        AppLanguage.FA -> "روند مصرف"
    }
    val trendIncreaseLabel = when (lang) {
        AppLanguage.AR -> "الاستهلاك أعلى من المعتاد؛ راجع القراءة التالية."
        AppLanguage.EN -> "Consumption is above average; check the next reading."
        AppLanguage.FA -> "مصرف از حد معمول بیشتر است؛ داده بعدی را بررسی کنید."
    }
    val trendNeedsData = when (lang) {
        AppLanguage.AR -> "يلزم مزيد من القراءات لعرض الاتجاه."
        AppLanguage.EN -> "More readings are needed for a trend."
        AppLanguage.FA -> "برای نمایش روند، داده بیشتری ثبت کنید."
    }
    val noAnalytics = when (lang) {
        AppLanguage.AR -> "سجّل تعبئتين كاملتين لقياس الاستهلاك."
        AppLanguage.EN -> "Log at least two full refills to measure consumption."
        AppLanguage.FA -> "برای سنجش مصرف، دو سوخت‌گیری کامل ثبت کنید."
    }
    val unavailableValue = "—"

    fun formatValue(value: Double?, suffix: String = ""): String =
        value?.let {
            NumeralFormatter.formatDigits(
                String.format(Locale.US, "%.1f", it),
                settings.numeralStyle
            ) + suffix
        } ?: unavailableValue

    CockpitGlassCard(
        modifier = Modifier.fillMaxSize(),
        contentPadding = metrics.cardPadding
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (metrics.isCompactHeadUnit) 6.dp else 9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    CockpitSectionHeader(
                        title = when {
                            showAddForm -> strings.addFuelLog
                            selectedPane == 0 -> historyTitle
                            else -> analyticsTitle
                        },
                        badge = formattedCount
                    )
                    Text(
                        text = when {
                            showAddForm -> when (lang) {
                                AppLanguage.AR -> "أدخل بيانات التعبئة؛ التاريخ والوقت تلقائيان."
                                AppLanguage.EN -> "Enter refill details; date and time are automatic."
                                AppLanguage.FA -> "اطلاعات سوخت‌گیری را وارد کنید؛ تاریخ و زمان خودکار است."
                            }
                            selectedPane == 0 -> newestFirstLabel
                            else -> when (lang) {
                                AppLanguage.AR -> "اختر الفترة لمراجعة متوسط الاستهلاك"
                                AppLanguage.EN -> "Choose a period to review consumption"
                                AppLanguage.FA -> "برای بررسی مصرف، بازه را انتخاب کنید"
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (showAddForm) {
                    OutlinedButton(
                        onClick = {
                            showAddForm = false
                            fuelFormError = null
                        },
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                        modifier = Modifier.height(40.dp).testTag("fuel_entry_back_btn")
                    ) {
                        Text(backToHistoryLabel, maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = {
                            showAddForm = true
                            fuelFormError = null
                        },
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 2.dp),
                        modifier = Modifier.height(40.dp).testTag("open_fuel_entry_form")
                    ) {
                        Icon(Icons.Filled.Add, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(addLabel, maxLines = 1)
                    }
                }
            }

            if (!showAddForm) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    CockpitSegmentedTab(
                        label = historyLabel,
                        selected = selectedPane == 0,
                        onClick = { selectedPane = 0 },
                        modifier = Modifier.weight(1f).testTag("fuel_history_tab")
                    )
                    CockpitSegmentedTab(
                        label = analyticsLabel,
                        selected = selectedPane == 1,
                        onClick = { selectedPane = 1 },
                        modifier = Modifier.weight(1f).testTag("fuel_analytics_tab")
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (showAddForm) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "يُحفظ تاريخ ووقت التعبئة تلقائياً."
                                AppLanguage.EN -> "Refill date and time are saved automatically."
                                AppLanguage.FA -> "تاریخ و زمان سوخت‌گیری خودکار ذخیره می‌شود."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactFuelField(
                                value = litersText,
                                onValueChange = { litersText = it; fuelFormError = null },
                                hint = litersLabel,
                                modifier = Modifier.weight(1f)
                            )
                            CompactFuelField(
                                value = odoText,
                                onValueChange = { odoText = it; fuelFormError = null },
                                hint = odoLabel,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactFuelField(
                                value = costText,
                                onValueChange = { costText = it; fuelFormError = null },
                                hint = costLabel,
                                modifier = Modifier.weight(1f)
                            )
                            CompactFuelField(
                                value = noteText,
                                onValueChange = { noteText = it },
                                hint = noteLabel,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = fullTank,
                                    onCheckedChange = {
                                        fullTank = it
                                        fuelFormError = null
                                    }
                                )
                                Text(
                                    fullLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = {
                                    val liters = litersText.toDoubleOrNull()
                                    val odometer = odoText.toDoubleOrNull()
                                    val cost = costText.toDoubleOrNull()
                                    val latestOdo = sortedFuelLogs.firstOrNull()?.odometerKm
                                    val error = when {
                                        liters == null || !liters.isFinite() || liters <= 0.0 ->
                                            when (lang) {
                                                AppLanguage.AR -> "أدخل كمية وقود صحيحة."
                                                AppLanguage.EN -> "Enter a valid fuel quantity."
                                                AppLanguage.FA -> "مقدار سوخت معتبر وارد کنید."
                                            }
                                        liters > 41.0 ->
                                            when (lang) {
                                                AppLanguage.AR -> "لا يمكن أن تتجاوز التعبئة سعة الخزان (41 لتراً)."
                                                AppLanguage.EN -> "A refill cannot exceed the 41 L tank capacity."
                                                AppLanguage.FA -> "مقدار سوخت‌گیری نمی‌تواند از ظرفیت ۴۱ لیتر بیشتر باشد."
                                            }
                                        odometer == null || !odometer.isFinite() || odometer < 0.0 ->
                                            when (lang) {
                                                AppLanguage.AR -> "أدخل قراءة عداد صحيحة."
                                                AppLanguage.EN -> "Enter a valid odometer reading."
                                                AppLanguage.FA -> "عدد کیلومتر معتبر وارد کنید."
                                            }
                                        latestOdo != null && odometer + 0.5 < latestOdo ->
                                            when (lang) {
                                                AppLanguage.AR -> "قراءة العداد أقل من آخر سجل وقود؛ تحقق من الرقم."
                                                AppLanguage.EN -> "Odometer is lower than the latest fuel entry. Check it."
                                                AppLanguage.FA -> "عدد کیلومتر از آخرین ثبت سوخت کمتر است؛ بررسی کنید."
                                            }
                                        costText.isNotBlank() && (cost == null || !cost.isFinite() || cost < 0.0) ->
                                            when (lang) {
                                                AppLanguage.AR -> "أدخل تكلفة صحيحة أو اترك الحقل فارغاً."
                                                AppLanguage.EN -> "Enter a valid cost or leave it blank."
                                                AppLanguage.FA -> "هزینه معتبر وارد کنید یا خالی بگذارید."
                                            }
                                        else -> null
                                    }

                                    if (error != null) {
                                        fuelFormError = error
                                    } else {
                                        onAddFuelLog(liters!!, cost, odometer!!, fullTank, noteText.trim())
                                        litersText = ""
                                        costText = ""
                                        noteText = ""
                                        fullTank = false
                                        fuelFormError = null
                                        showAddForm = false
                                        selectedPane = 0
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                modifier = Modifier.height(40.dp).testTag("save_fuel_log_btn")
                            ) {
                                Icon(Icons.Filled.CheckCircle, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(saveLabel, maxLines = 1)
                            }
                        }

                        fuelFormError?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "سجّل كل تعبئة، حتى الجزئية. اختر «كاملة» عند امتلاء الخزان فقط؛ ويُقاس الاستهلاك بين تعبئتين كاملتين."
                                AppLanguage.EN -> "Log every refill, including partial ones. Mark it full only when the tank is full; accurate consumption is measured between full refills."
                                AppLanguage.FA -> "همه سوخت‌گیری‌ها، حتی جزئی، را ثبت کنید. گزینه «کامل» را فقط هنگام پر شدن باک فعال کنید؛ مصرف دقیق بین دو سوخت‌گیری کامل سنجیده می‌شود."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else if (selectedPane == 0) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                historyTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                formattedCount,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (sortedFuelLogs.isEmpty()) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth().testTag("fuel_history_empty_state"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.LocalGasStation,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                    Text(
                                        emptyHistoryTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        emptyHistoryDescription,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth().testTag("fuel_history_list"),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 4.dp)
                            ) {
                                items(sortedFuelLogs, key = { it.id }) { log ->
                                    FuelLogHistoryCard(
                                        log = log,
                                        settings = settings,
                                        fullLabel = fullLabel,
                                        partialLabel = partialLabel,
                                        toggleFillTypeDescription = toggleFillTypeDescription,
                                        deleteEntryDescription = deleteEntryDescription,
                                        onToggleFullTank = { onUpdateFuelLogFullTank(log.id, !log.fullTank) },
                                        onDelete = { pendingFuelDeleteId = log.id }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val range30 = when (lang) {
                                AppLanguage.AR -> "30 يوماً"
                                AppLanguage.EN -> "30 days"
                                AppLanguage.FA -> "۳۰ روز"
                            }
                            val range90 = when (lang) {
                                AppLanguage.AR -> "90 يوماً"
                                AppLanguage.EN -> "90 days"
                                AppLanguage.FA -> "۹۰ روز"
                            }
                            val rangeAll = when (lang) {
                                AppLanguage.AR -> "الكل"
                                AppLanguage.EN -> "All"
                                AppLanguage.FA -> "همه"
                            }
                            CockpitSegmentedTab(
                                label = range30,
                                selected = selectedPeriod == 0,
                                onClick = { selectedPeriod = 0 },
                                modifier = Modifier.weight(1f).testTag("fuel_period_30")
                            )
                            CockpitSegmentedTab(
                                label = range90,
                                selected = selectedPeriod == 1,
                                onClick = { selectedPeriod = 1 },
                                modifier = Modifier.weight(1f).testTag("fuel_period_90")
                            )
                            CockpitSegmentedTab(
                                label = rangeAll,
                                selected = selectedPeriod == 2,
                                onClick = { selectedPeriod = 2 },
                                modifier = Modifier.weight(0.75f).testTag("fuel_period_all")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            FuelAnalyticsMetric(
                                label = totalCostLabel,
                                value = analytics.totalCost?.let {
                                    NumeralFormatter.formatDigits(
                                        String.format(Locale.US, "%.0f", it),
                                        settings.numeralStyle
                                    )
                                } ?: unavailableValue,
                                tag = "fuel_analytics_total_cost",
                                modifier = Modifier.weight(1f)
                            )
                            FuelAnalyticsMetric(
                                label = totalLitersLabel,
                                value = if (analytics.entryCount > 0) formatValue(analytics.totalLiters, " L") else unavailableValue,
                                tag = "fuel_analytics_total_liters",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            FuelAnalyticsMetric(
                                label = when {
                                    analytics.measuredConsumptionLPer100Km != null -> measuredAvgLabel
                                    analytics.estimatedConsumptionLPer100Km != null -> estimatedAvgLabel
                                    else -> avgLabel
                                },
                                value = analytics.averageConsumptionLPer100Km?.let {
                                    NumeralFormatter.formatDigits(
                                        String.format(Locale.US, "%.1f", it),
                                        settings.numeralStyle
                                    )
                                } ?: unavailableValue,
                                tag = "fuel_analytics_avg_consumption",
                                modifier = Modifier.weight(1f)
                            )
                            FuelAnalyticsMetric(
                                label = costPerKmLabel,
                                value = analytics.costPerKm?.let {
                                    NumeralFormatter.formatDigits(
                                        String.format(Locale.US, "%.2f", it),
                                        settings.numeralStyle
                                    )
                                } ?: unavailableValue,
                                tag = "fuel_analytics_cost_per_km",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            CockpitSectionHeader(
                                title = trendTitle,
                                badge = when {
                                    analytics.measuredConsumptionLPer100Km != null -> when (lang) {
                                        AppLanguage.AR -> "مقاس"
                                        AppLanguage.EN -> "Measured"
                                        AppLanguage.FA -> "اندازه‌گیری"
                                    }
                                    analytics.estimatedConsumptionLPer100Km != null -> when (lang) {
                                        AppLanguage.AR -> "تقديري"
                                        AppLanguage.EN -> "Estimated"
                                        AppLanguage.FA -> "تخمینی"
                                    }
                                    else -> null
                                }
                            )
                            analytics.consumptionTrend.lastOrNull()?.let { latest ->
                                Text(
                                    text = NumeralFormatter.formatDigits(
                                        String.format(Locale.US, "%.1f", latest.consumptionLPer100Km),
                                        settings.numeralStyle
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (analytics.consumptionIncreaseDetected) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    }
                                )
                            }
                        }

                        if (analytics.consumptionTrend.isNotEmpty()) {
                            FuelConsumptionTrendChart(
                                readings = analytics.consumptionTrend,
                                increaseDetected = analytics.consumptionIncreaseDetected,
                                modifier = Modifier.fillMaxWidth().height(58.dp)
                            )
                        } else {
                            Text(
                                trendNeedsData,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (analytics.consumptionIncreaseDetected) {
                            Text(
                                trendIncreaseLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (analytics.entryCount == 0 || analytics.averageConsumptionLPer100Km == null) {
                            Text(
                                noAnalytics,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    pendingFuelDeleteId?.let { logId ->
        AlertDialog(
            onDismissRequest = { pendingFuelDeleteId = null },
            title = {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "حذف سجل التعبئة؟"
                        AppLanguage.EN -> "Delete fuel entry?"
                        AppLanguage.FA -> "حذف ثبت سوخت‌گیری؟"
                    }
                )
            },
            text = {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "سيُحذف هذا السجل من الإحصائيات نهائياً."
                        AppLanguage.EN -> "This entry will be permanently removed from your statistics."
                        AppLanguage.FA -> "این ثبت برای همیشه از آمار شما حذف می‌شود."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteFuelLog(logId)
                        pendingFuelDeleteId = null
                    }
                ) {
                    Text(
                        when (lang) {
                            AppLanguage.AR -> "حذف"
                            AppLanguage.EN -> "Delete"
                            AppLanguage.FA -> "حذف"
                        }
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFuelDeleteId = null }) {
                    Text(strings.cancelPreview)
                }
            }
        )
    }
}

@Composable
private fun FuelLogHistoryCard(
    log: FuelLogEntity,
    settings: LauncherSettings,
    fullLabel: String,
    partialLabel: String,
    toggleFillTypeDescription: String,
    deleteEntryDescription: String,
    onToggleFullTank: () -> Unit,
    onDelete: () -> Unit
) {
    val dateTime = NumeralFormatter.formatDate(
        log.timestampMs,
        settings.calendarType,
        settings.language,
        settings.numeralStyle
    ) + " • " + NumeralFormatter.formatTime(
        log.timestampMs,
        settings.use24HourClock,
        settings.numeralStyle
    )
    val litersValue = NumeralFormatter.formatDigits(
        String.format(Locale.US, "%.1f", log.liters),
        settings.numeralStyle
    )
    val odometerValue = NumeralFormatter.formatDigits(
        String.format(Locale.US, "%.0f", log.odometerKm),
        settings.numeralStyle
    )
    val costValue = log.cost?.let {
        NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", it), settings.numeralStyle)
    }
    val odometerLabel = when (settings.language) {
        AppLanguage.AR -> "العداد"
        AppLanguage.EN -> "ODO"
        AppLanguage.FA -> "کیلومترشمار"
    }
    val costLabel = when (settings.language) {
        AppLanguage.AR -> "التكلفة"
        AppLanguage.EN -> "Cost"
        AppLanguage.FA -> "هزینه"
    }
    val missingCostLabel = when (settings.language) {
        AppLanguage.AR -> "غير مسجلة"
        AppLanguage.EN -> "Not entered"
        AppLanguage.FA -> "ثبت نشده"
    }
    val noteText = log.note.trim()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f),
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = "$litersValue L",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                CockpitStatusPill(
                    label = if (log.fullTank) fullLabel else partialLabel,
                    color = if (log.fullTank) CockpitColors.StatusGood else MaterialTheme.colorScheme.secondary
                )
            }
            Text(
                text = dateTime,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(odometerLabel)
                    append(" ")
                    append(odometerValue)
                    append(" km")
                    append("  •  ")
                    append(costValue?.let { "$costLabel $it" } ?: "$costLabel: $missingCostLabel")
                    if (noteText.isNotEmpty()) {
                        append("  •  ")
                        append(noteText)
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onToggleFullTank,
                modifier = Modifier.size(38.dp).testTag("fuel_log_type_toggle_${log.id}")
            ) {
                Icon(
                    imageVector = if (log.fullTank) Icons.Filled.CheckCircle else Icons.Filled.LocalGasStation,
                    contentDescription = toggleFillTypeDescription,
                    tint = if (log.fullTank) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(38.dp).testTag("fuel_log_delete_${log.id}")
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = deleteEntryDescription,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun FuelConsumptionTrendChart(
    readings: List<FuelConsumptionReading>,
    increaseDetected: Boolean,
    modifier: Modifier = Modifier
) {
    val points = readings.takeLast(8)
    val graphColor = if (increaseDetected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val mutedColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(modifier = modifier) {
        if (points.isEmpty()) return@Canvas

        val values = points.map { it.consumptionLPer100Km }
        val minValue = (values.minOrNull() ?: 0.0).coerceAtLeast(0.0)
        val maxValue = values.maxOrNull() ?: minValue
        val lower = (minValue - 0.8).coerceAtLeast(0.0)
        val upper = maxOf(maxValue + 0.8, lower + 1.6)
        val verticalPadding = 6.dp.toPx()
        val usableHeight = (size.height - verticalPadding * 2).coerceAtLeast(1f)
        val usableWidth = size.width.coerceAtLeast(1f)

        val offsets = points.mapIndexed { index, reading ->
            val x = if (points.size == 1) usableWidth / 2f
                else usableWidth * index / (points.size - 1).toFloat()
            val fraction = ((reading.consumptionLPer100Km - lower) / (upper - lower)).toFloat()
            val y = size.height - verticalPadding - fraction.coerceIn(0f, 1f) * usableHeight
            Offset(x, y)
        }

        val baselineY = size.height - verticalPadding
        drawLine(
            color = mutedColor.copy(alpha = 0.55f),
            start = Offset(0f, baselineY),
            end = Offset(size.width, baselineY),
            strokeWidth = 1.dp.toPx()
        )
        offsets.zipWithNext().forEach { (start, end) ->
            drawLine(
                color = graphColor,
                start = start,
                end = end,
                strokeWidth = 2.5.dp.toPx()
            )
        }
        offsets.forEach { point ->
            drawCircle(color = graphColor, radius = 3.2.dp.toPx(), center = point)
        }
    }
}

@Composable
private fun FuelAnalyticsMetric(
    label: String,
    value: String,
    tag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .padding(horizontal = 7.dp, vertical = 5.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MaintenanceTab(
    currentOdoKm: Double?,
    items: List<MaintenanceEntity>,
    factoryReminders: List<FactoryMaintenanceReminder>,
    history: List<MaintenanceHistoryEntity>,
    backupStatus: MaintenanceBackupStatus,
    notificationsPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onUpdateItem: (MaintenanceEntity) -> Unit,
    onToggleNotifications: (MaintenanceEntity) -> Unit,
    onRecordService: (MaintenanceEntity, Long, Double?, Double?, String, String) -> Unit,
    onAddCustomItem: (String, Int?, Int?) -> Unit,
    onCreateBackup: () -> Unit,
    onSyncBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    notificationTarget: NotificationNavigationTarget? = null,
    onNotificationTargetConsumed: () -> Unit = {}
) {
    val lang = settings.language
    var editingItem by remember { mutableStateOf<MaintenanceEntity?>(null) }
    var historyItem by remember { mutableStateOf<MaintenanceEntity?>(null) }
    var serviceItem by remember { mutableStateOf<MaintenanceEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showRestoreConfirmation by remember { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var serviceDateText by remember { mutableStateOf("") }
    var serviceOdoText by remember { mutableStateOf("") }
    var serviceCostText by remember { mutableStateOf("") }
    var serviceWorkshopText by remember { mutableStateOf("") }
    var serviceNotesText by remember { mutableStateOf("") }
    var customTitleText by remember { mutableStateOf("") }
    var customIntervalKmText by remember { mutableStateOf("") }
    var customIntervalDaysText by remember { mutableStateOf("") }
    val maintenanceListState = rememberLazyListState()
    var focusedNotificationTarget by remember { mutableStateOf<NotificationNavigationTarget?>(null) }

    LaunchedEffect(notificationTarget?.requestId, items, factoryReminders) {
        val target = notificationTarget ?: return@LaunchedEffect
        focusedNotificationTarget = target
        when (target.subId) {
            "factory_reminder" -> maintenanceListState.animateScrollToItem(2)
            "maintenance_backup" -> maintenanceListState.animateScrollToItem(1)
            "maintenance_item" -> {
                // Room StateFlow starts with an empty list. Do not consume the deep link until
                // the persisted maintenance items have been delivered.
                if (items.isEmpty()) return@LaunchedEffect
                val itemIndex = items.indexOfFirst { it.id.toString() == target.entityId }
                maintenanceListState.animateScrollToItem(if (itemIndex >= 0) 3 + itemIndex else 0)
            }
            else -> maintenanceListState.animateScrollToItem(0)
        }
        onNotificationTargetConsumed()
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val scheduleStatuses = remember(items, currentOdoKm, nowMs) {
        items.associate { item ->
            item.id to MaintenanceSchedulePolicy.evaluate(item, currentOdoKm, nowMs)
        }
    }
    val dueCount = scheduleStatuses.values.count { it.isDueSoon }
    val dueLabel = when (lang) {
        AppLanguage.AR -> "قريب أو مستحق"
        AppLanguage.EN -> "due / soon"
        AppLanguage.FA -> "نزدیک / سررسید"
    }
    val noFactoryRemindersMsg = when (lang) {
        AppLanguage.AR -> "لا توجد تذكيرات مصنع مسجلة."
        AppLanguage.EN -> "No factory reminders are stored."
        AppLanguage.FA -> "یادآور کارخانه‌ای ثبت نشده است."
    }
    val editLabel = when (lang) {
        AppLanguage.AR -> "تعديل"
        AppLanguage.EN -> "Edit"
        AppLanguage.FA -> "ویرایش"
    }
    val saveLabel = when (lang) { AppLanguage.AR -> "حفظ"; AppLanguage.EN -> "Save"; AppLanguage.FA -> "ذخیره" }
    val backupStateText = when {
        backupStatus.errorMessage != null -> when (lang) {
            AppLanguage.AR -> "فشل الحفظ؛ تحقق من USB وصلاحية المجلد."
            AppLanguage.EN -> "Backup failed; check USB and folder access."
            AppLanguage.FA -> "ذخیره ناموفق؛ USB و مجوز پوشه را بررسی کنید."
        }
        backupStatus.isConfigured -> when (lang) {
            AppLanguage.AR -> "النسخ الخارجية مفعّلة • آخر 5 نسخ"
            AppLanguage.EN -> "External backups on • 5 latest kept"
            AppLanguage.FA -> "پشتیبان فعال • ۵ نسخه آخر"
        }
        else -> when (lang) {
            AppLanguage.AR -> "اختر مجلداً على USB أو المستندات للنسخ."
            AppLanguage.EN -> "Choose a USB or Documents folder."
            AppLanguage.FA -> "پوشه‌ای در USB یا اسناد انتخاب کنید."
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("maintenance_content_list"),
        state = maintenanceListState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 8.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                CockpitSectionHeader(
                    title = strings.maintenanceTitle,
                    modifier = Modifier.testTag("maintenance_schedule_header")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CockpitStatusPill(
                        label = "$dueCount $dueLabel",
                        color = if (dueCount > 0) CockpitColors.StatusWarning else CockpitColors.StatusGood,
                        modifier = Modifier.testTag("maintenance_due_status")
                    )
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { showAddDialog = true },
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 3.dp),
                        modifier = Modifier.testTag("maintenance_add_button")
                    ) {
                        Icon(Icons.Filled.Add, null, Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            when (lang) {
                                AppLanguage.AR -> "إضافة بند"
                                AppLanguage.EN -> "Add item"
                                AppLanguage.FA -> "افزودن مورد"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        item {
            CockpitGlassCard(
                contentPadding = 8.dp,
                modifier = Modifier.testTag("maintenance_backup_panel").then(
                    if (focusedNotificationTarget?.subId == "maintenance_backup") {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                    } else Modifier
                )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Backup,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                when (lang) {
                                    AppLanguage.AR -> "النسخ الاحتياطي"
                                    AppLanguage.EN -> "Maintenance backup"
                                    AppLanguage.FA -> "پشتیبان‌گیری سرویس"
                                },
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1
                            )
                            Text(
                                backupStateText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (backupStatus.errorMessage != null) CockpitColors.StatusCritical
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        backupStatus.lastSavedAtMs?.let { savedAt ->
                            Text(
                                when (lang) {
                                    AppLanguage.AR -> "آخر نسخة: ${NumeralFormatter.formatDate(savedAt, settings.calendarType, lang, settings.numeralStyle)}"
                                    AppLanguage.EN -> "Saved: ${NumeralFormatter.formatDate(savedAt, settings.calendarType, lang, settings.numeralStyle)}"
                                    AppLanguage.FA -> "آخرین ذخیره: ${NumeralFormatter.formatDate(savedAt, settings.calendarType, lang, settings.numeralStyle)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onCreateBackup,
                            modifier = Modifier.weight(1f).testTag("maintenance_backup_folder"),
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 3.dp)
                        ) {
                            Icon(Icons.Filled.Backup, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                when (lang) {
                                    AppLanguage.AR -> if (backupStatus.isConfigured) "تغيير المجلد" else "اختيار مجلد"
                                    AppLanguage.EN -> if (backupStatus.isConfigured) "Change folder" else "Choose folder"
                                    AppLanguage.FA -> if (backupStatus.isConfigured) "تغییر پوشه" else "انتخاب پوشه"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = onSyncBackup,
                            enabled = backupStatus.isConfigured,
                            modifier = Modifier.weight(1f).testTag("maintenance_backup_sync"),
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 3.dp)
                        ) {
                            Icon(Icons.Filled.Backup, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                when (lang) {
                                    AppLanguage.AR -> "تحديث"
                                    AppLanguage.EN -> "Sync"
                                    AppLanguage.FA -> "به‌روزرسانی"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { showRestoreConfirmation = true },
                            modifier = Modifier.weight(1f).testTag("maintenance_backup_restore"),
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 3.dp)
                        ) {
                            Icon(Icons.Filled.Restore, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                when (lang) {
                                    AppLanguage.AR -> "استعادة"
                                    AppLanguage.EN -> "Restore"
                                    AppLanguage.FA -> "بازیابی"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (!notificationsPermissionGranted) {
                        TextButton(
                            onClick = onRequestNotificationPermission,
                            contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp),
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.Filled.Notifications, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                when (lang) {
                                    AppLanguage.AR -> "تفعيل إشعارات الصيانة"
                                    AppLanguage.EN -> "Enable maintenance notifications"
                                    AppLanguage.FA -> "فعال‌سازی اعلان سرویس"
                                },
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }
        }

        item {
            CockpitGlassCard(
                contentPadding = 8.dp,
                modifier = Modifier.testTag("maintenance_factory_reminders")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CockpitSectionHeader(
                        title = strings.factoryRemindersTitle,
                        badge = "${factoryReminders.size}",
                        badgeColor = CockpitColors.StatusInfo
                    )
                    if (factoryReminders.isEmpty()) {
                        Text(
                            noFactoryRemindersMsg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        factoryReminders.forEachIndexed { index, reminder ->
                            val title = strings.maintNames[reminder.labelKey] ?: reminder.labelKey
                            val remainingColor = when {
                                reminder.remainingKm == null -> CockpitColors.StatusMuted
                                reminder.remainingKm <= 0 -> CockpitColors.StatusCritical
                                reminder.remainingKm <= MaintenanceSchedulePolicy.DUE_SOON_KM -> CockpitColors.StatusWarning
                                else -> CockpitColors.StatusGood
                            }
                            val remaining = reminder.remainingKm?.let {
                                when (lang) {
                                    AppLanguage.AR -> if (it <= 0) "متأخر ${kotlin.math.abs(it)} كم" else "متبقي $it كم"
                                    AppLanguage.EN -> if (it <= 0) "Overdue ${kotlin.math.abs(it)} km" else "$it km left"
                                    AppLanguage.FA -> if (it <= 0) "${kotlin.math.abs(it)} کیلومتر عقب‌افتاده" else "$it کیلومتر مانده"
                                }
                            } ?: strings.unavailable
                            Row(
                                modifier = Modifier.fillMaxWidth().then(
                                    if (focusedNotificationTarget?.let {
                                        it.subId == "factory_reminder" && it.entityId == reminder.key
                                    } == true) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(9.dp)).padding(4.dp)
                                    else Modifier
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        title,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        when (lang) {
                                            AppLanguage.AR -> "كل ${reminder.targetIntervalKm} كم • آخر صيانة: ${reminder.previousServiceOdoKm} كم"
                                            AppLanguage.EN -> "Every ${reminder.targetIntervalKm} km • Last: ${reminder.previousServiceOdoKm} km"
                                            AppLanguage.FA -> "هر ${reminder.targetIntervalKm} کیلومتر • آخرین: ${reminder.previousServiceOdoKm}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                CockpitStatusPill(label = remaining, color = remainingColor)
                            }
                            if (index < factoryReminders.lastIndex) {
                                androidx.compose.material3.HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f),
                                    thickness = 0.7.dp
                                )
                            }
                        }
                    }
                }
            }
        }

        items(items, key = { it.id }) { item ->
            val title = item.customTitle.ifBlank { strings.maintNames[item.titleKey] ?: item.titleKey }
            val schedule = scheduleStatuses[item.id] ?: MaintenanceSchedulePolicy.evaluate(item, currentOdoKm, nowMs)
            val kmRemaining = schedule.kmRemaining
            val daysRemaining = schedule.daysRemaining
            val statusColor = when {
                schedule.isOverdue -> CockpitColors.StatusCritical
                schedule.isDueSoon -> CockpitColors.StatusWarning
                schedule.hasKnownSchedule -> CockpitColors.StatusGood
                else -> CockpitColors.StatusMuted
            }
            val statusLabel = when {
                schedule.isOverdue -> when (lang) {
                    AppLanguage.AR -> "متأخر"
                    AppLanguage.EN -> "Overdue"
                    AppLanguage.FA -> "عقب‌افتاده"
                }
                schedule.isDueSoon -> when (lang) {
                    AppLanguage.AR -> "قريب"
                    AppLanguage.EN -> "Due soon"
                    AppLanguage.FA -> "نزدیک"
                }
                schedule.hasKnownSchedule -> when (lang) {
                    AppLanguage.AR -> "مجدول"
                    AppLanguage.EN -> "Scheduled"
                    AppLanguage.FA -> "برنامه‌ریزی‌شده"
                }
                else -> when (lang) {
                    AppLanguage.AR -> "غير مضبوط"
                    AppLanguage.EN -> "Not set"
                    AppLanguage.FA -> "تنظیم‌نشده"
                }
            }
            val recentCount = history.count { it.maintenanceItemId == item.id }
            val lastServiceDate = item.lastServiceDateMs?.let {
                NumeralFormatter.formatDate(it, settings.calendarType, lang, settings.numeralStyle)
            }
            val subtitle = when (lang) {
                AppLanguage.AR -> buildList {
                    if (item.intervalKm != null) add("كل ${item.intervalKm} كم")
                    if (item.intervalDays != null) add("كل ${item.intervalDays} يوم")
                    if (item.intervalKm == null && item.intervalDays == null) add("اضبط جدول الصيانة")
                    item.lastServiceOdoKm?.let { add("آخر عداد ${it.toInt()} كم") }
                    lastServiceDate?.let { add("آخر صيانة $it") }
                    kmRemaining?.let { add(if (it <= 0) "متأخر ${kotlin.math.abs(it)} كم" else "متبقي $it كم") }
                    daysRemaining?.let { add(if (it <= 0) "متأخر ${kotlin.math.abs(it)} يوم" else "متبقي $it يوم") }
                    item.notes.takeIf { it.isNotBlank() }?.let { add("ملاحظة: $it") }
                }.joinToString(" • ")
                AppLanguage.EN -> buildList {
                    if (item.intervalKm != null) add("Every ${item.intervalKm} km")
                    if (item.intervalDays != null) add("Every ${item.intervalDays} days")
                    if (item.intervalKm == null && item.intervalDays == null) add("Configure schedule")
                    item.lastServiceOdoKm?.let { add("Last ODO ${it.toInt()} km") }
                    lastServiceDate?.let { add("Last service $it") }
                    kmRemaining?.let { add(if (it <= 0) "Overdue ${kotlin.math.abs(it)} km" else "$it km left") }
                    daysRemaining?.let { add(if (it <= 0) "Overdue ${kotlin.math.abs(it)} days" else "$it days left") }
                    item.notes.takeIf { it.isNotBlank() }?.let { add("Note: $it") }
                }.joinToString(" • ")
                AppLanguage.FA -> buildList {
                    if (item.intervalKm != null) add("هر ${item.intervalKm} کیلومتر")
                    if (item.intervalDays != null) add("هر ${item.intervalDays} روز")
                    if (item.intervalKm == null && item.intervalDays == null) add("برنامه سرویس را تنظیم کنید")
                    item.lastServiceOdoKm?.let { add("آخرین کیلومتر ${it.toInt()}") }
                    lastServiceDate?.let { add("آخرین سرویس $it") }
                    kmRemaining?.let { add(if (it <= 0) "${kotlin.math.abs(it)} کیلومتر عقب‌افتاده" else "$it کیلومتر مانده") }
                    daysRemaining?.let { add(if (it <= 0) "${kotlin.math.abs(it)} روز عقب‌افتاده" else "$it روز مانده") }
                    item.notes.takeIf { it.isNotBlank() }?.let { add("یادداشت: $it") }
                }.joinToString(" • ")
            }
            CockpitGlassCard(
                modifier = Modifier.fillMaxWidth()
                    .testTag("maintenance_item_${item.id}")
                    .then(
                        if (focusedNotificationTarget?.let {
                            it.subId == "maintenance_item" && it.entityId == item.id.toString()
                        } == true) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                        else Modifier
                    ),
                accentColor = if (schedule.isDueSoon) statusColor else null,
                contentPadding = 7.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                "${item.sortOrder}. $title",
                                modifier = Modifier.weight(1f),
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            CockpitStatusPill(label = statusLabel, color = statusColor)
                        }
                        Text(
                            subtitle,
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        IconButton(
                            onClick = { onToggleNotifications(item) },
                            modifier = Modifier.size(32.dp).testTag("maintenance_notification_${item.id}")
                        ) {
                            Icon(
                                if (item.notificationsEnabled) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                                contentDescription = when (lang) {
                                    AppLanguage.AR -> if (item.notificationsEnabled) "إيقاف تنبيه هذا البند" else "تفعيل تنبيه هذا البند"
                                    AppLanguage.EN -> if (item.notificationsEnabled) "Mute this maintenance item" else "Enable this maintenance reminder"
                                    AppLanguage.FA -> if (item.notificationsEnabled) "خاموش کردن هشدار این مورد" else "فعال کردن هشدار این مورد"
                                },
                                tint = if (item.notificationsEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        IconButton(
                            onClick = { historyItem = item },
                            modifier = Modifier.size(32.dp).testTag("maintenance_history_${item.id}")
                        ) {
                            Icon(
                                Icons.Filled.History,
                                contentDescription = when (lang) {
                                    AppLanguage.AR -> "سجل الصيانة (${recentCount})"
                                    AppLanguage.EN -> "Service history (${recentCount})"
                                    AppLanguage.FA -> "سوابق سرویس (${recentCount})"
                                },
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        IconButton(
                            onClick = { editingItem = item },
                            modifier = Modifier.size(32.dp).testTag("maintenance_edit_${item.id}")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = editLabel, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                        }
                        Button(
                            onClick = {
                                serviceItem = item
                                serviceDateText = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                serviceOdoText = currentOdoKm?.toLong()?.toString() ?: ""
                                serviceCostText = ""
                                serviceWorkshopText = ""
                                serviceNotesText = ""
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("maintenance_record_${item.id}")
                        ) {
                            Icon(Icons.Filled.CheckCircle, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text(
                                when (lang) {
                                    AppLanguage.AR -> "تسجيل"
                                    AppLanguage.EN -> "Record"
                                    AppLanguage.FA -> "ثبت"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }

    editingItem?.let { target ->
        var intervalKmText by remember(target.id) { mutableStateOf(target.intervalKm?.toString() ?: "") }
        var intervalDaysText by remember(target.id) { mutableStateOf(target.intervalDays?.toString() ?: "") }
        var lastOdoText by remember(target.id) { mutableStateOf(target.lastServiceOdoKm?.toInt()?.toString() ?: "") }
        var notesText by remember(target.id) { mutableStateOf(target.notes) }
        val title = target.customTitle.ifBlank { strings.maintNames[target.titleKey] ?: target.titleKey }
        MaintenanceFormDialog(
            title = when (lang) {
                AppLanguage.AR -> "تعديل: $title"
                AppLanguage.EN -> "Edit: $title"
                AppLanguage.FA -> "ویرایش: $title"
            },
            onDismiss = { editingItem = null },
            confirmLabel = saveLabel,
            dismissLabel = strings.cancelPreview,
            onConfirm = {
                onUpdateItem(
                    target.copy(
                        intervalKm = intervalKmText.toIntOrNull()?.takeIf { it > 0 },
                        intervalDays = intervalDaysText.toIntOrNull()?.takeIf { it > 0 },
                        lastServiceOdoKm = lastOdoText.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 },
                        notes = notesText.trim()
                    )
                )
                editingItem = null
            }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = intervalKmText,
                    onValueChange = { intervalKmText = it.filter(Char::isDigit) },
                    modifier = Modifier.weight(1f).testTag("maintenance_edit_interval_km"),
                    label = { Text(when (lang) { AppLanguage.AR -> "الفاصل (كم)"; AppLanguage.EN -> "Interval (km)"; AppLanguage.FA -> "بازه (کیلومتر)" }, maxLines = 1) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = intervalDaysText,
                    onValueChange = { intervalDaysText = it.filter(Char::isDigit) },
                    modifier = Modifier.weight(1f).testTag("maintenance_edit_interval_days"),
                    label = { Text(when (lang) { AppLanguage.AR -> "الفاصل (أيام)"; AppLanguage.EN -> "Interval (days)"; AppLanguage.FA -> "بازه (روز)" }, maxLines = 1) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = lastOdoText,
                    onValueChange = { lastOdoText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    modifier = Modifier.weight(1f).testTag("maintenance_edit_last_odo"),
                    label = { Text(when (lang) { AppLanguage.AR -> "آخر عداد"; AppLanguage.EN -> "Last ODO"; AppLanguage.FA -> "کیلومتر قبلی" }, maxLines = 1) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall
                )
            }
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it.take(300) },
                modifier = Modifier.fillMaxWidth().testTag("maintenance_edit_notes"),
                label = { Text(when (lang) { AppLanguage.AR -> "ملاحظات / رقم القطعة"; AppLanguage.EN -> "Notes / Part number"; AppLanguage.FA -> "یادداشت / کد قطعه" }) },
                minLines = 1,
                maxLines = 2,
                textStyle = MaterialTheme.typography.bodySmall
            )
        }
    }

    serviceItem?.let { target ->
        val title = target.customTitle.ifBlank { strings.maintNames[target.titleKey] ?: target.titleKey }
        val parsedServiceDateMs = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
                .parse(serviceDateText.trim())?.time
        }.getOrNull()
        val serviceDateValid = parsedServiceDateMs != null &&
            parsedServiceDateMs > 0L &&
            parsedServiceDateMs <= System.currentTimeMillis()
        val odometerValid = serviceOdoText.isBlank() ||
            (serviceOdoText.toDoubleOrNull()?.let { it.isFinite() && it >= 0.0 } == true)
        val costValid = serviceCostText.isBlank() ||
            (serviceCostText.toDoubleOrNull()?.let { it.isFinite() && it >= 0.0 } == true)
        MaintenanceFormDialog(
            title = when (lang) {
                AppLanguage.AR -> "تسجيل صيانة: $title"
                AppLanguage.EN -> "Record service: $title"
                AppLanguage.FA -> "ثبت سرویس: $title"
            },
            onDismiss = { serviceItem = null },
            confirmLabel = when (lang) {
                AppLanguage.AR -> "حفظ السجل"
                AppLanguage.EN -> "Save record"
                AppLanguage.FA -> "ذخیره"
            },
            dismissLabel = strings.cancelPreview,
            confirmEnabled = serviceDateValid && odometerValid && costValid &&
                (target.intervalKm == null || serviceOdoText.isNotBlank()),
            onConfirm = {
                onRecordService(
                    target,
                    parsedServiceDateMs ?: System.currentTimeMillis(),
                    serviceOdoText.toDoubleOrNull(),
                    serviceCostText.toDoubleOrNull(),
                    serviceWorkshopText,
                    serviceNotesText
                )
                serviceItem = null
            }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = serviceDateText,
                    onValueChange = { serviceDateText = it.filter { ch -> ch.isDigit() || ch == '-' }.take(10) },
                    modifier = Modifier.weight(1.25f).testTag("maintenance_service_date"),
                    label = { Text(when (lang) {
                        AppLanguage.AR -> "التاريخ YYYY-MM-DD"
                        AppLanguage.EN -> "Date YYYY-MM-DD"
                        AppLanguage.FA -> "تاریخ YYYY-MM-DD"
                    }, maxLines = 1) },
                    singleLine = true,
                    isError = !serviceDateValid,
                    textStyle = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = serviceOdoText,
                    onValueChange = { serviceOdoText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    modifier = Modifier.weight(1f).testTag("maintenance_service_odo"),
                    label = { Text(when (lang) {
                        AppLanguage.AR -> "العداد كم"
                        AppLanguage.EN -> "Odometer"
                        AppLanguage.FA -> "کیلومتر"
                    }, maxLines = 1) },
                    singleLine = true,
                    isError = !odometerValid,
                    textStyle = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = serviceCostText,
                    onValueChange = { serviceCostText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    modifier = Modifier.weight(0.85f).testTag("maintenance_service_cost"),
                    label = { Text(when (lang) {
                        AppLanguage.AR -> "التكلفة"
                        AppLanguage.EN -> "Cost"
                        AppLanguage.FA -> "هزینه"
                    }, maxLines = 1) },
                    singleLine = true,
                    isError = !costValid,
                    textStyle = MaterialTheme.typography.bodySmall
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = serviceWorkshopText,
                    onValueChange = { serviceWorkshopText = it.take(120) },
                    modifier = Modifier.weight(1f).testTag("maintenance_service_workshop"),
                    label = { Text(when (lang) {
                        AppLanguage.AR -> "مركز الصيانة (اختياري)"
                        AppLanguage.EN -> "Workshop (optional)"
                        AppLanguage.FA -> "تعمیرگاه (اختیاری)"
                    }, maxLines = 1) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = serviceNotesText,
                    onValueChange = { serviceNotesText = it.take(300) },
                    modifier = Modifier.weight(1f).testTag("maintenance_service_notes"),
                    label = { Text(when (lang) {
                        AppLanguage.AR -> "ملاحظات (اختياري)"
                        AppLanguage.EN -> "Notes (optional)"
                        AppLanguage.FA -> "یادداشت (اختیاری)"
                    }, maxLines = 1) },
                    minLines = 1,
                    maxLines = 2,
                    textStyle = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    historyItem?.let { target ->
        val title = target.customTitle.ifBlank { strings.maintNames[target.titleKey] ?: target.titleKey }
        val entries = history.filter { it.maintenanceItemId == target.id }
        AlertDialog(
            onDismissRequest = { historyItem = null },
            title = { Text(when (lang) {
                AppLanguage.AR -> "أرشيف: $title"
                AppLanguage.EN -> "History: $title"
                AppLanguage.FA -> "سوابق: $title"
            }) },
            text = {
                if (entries.isEmpty()) {
                    Text(when (lang) {
                        AppLanguage.AR -> "لا توجد عمليات مسجلة لهذا البند بعد."
                        AppLanguage.EN -> "No service records for this item yet."
                        AppLanguage.FA -> "هنوز سابقه‌ای برای این مورد ثبت نشده است."
                    })
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        items(entries, key = { it.id }) { entry ->
                            Column {
                                Text(
                                    NumeralFormatter.formatDate(entry.servicedAtMs, settings.calendarType, lang, settings.numeralStyle),
                                    fontWeight = FontWeight.Bold
                                )
                                val details = buildList {
                                    entry.odometerKm?.let { add("${it.toInt()} كم") }
                                    entry.cost?.let { add("${it.toInt()}") }
                                    entry.workshop.takeIf { it.isNotBlank() }?.let { add(it) }
                                }
                                if (details.isNotEmpty()) {
                                    Text(details.joinToString(" • "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (entry.notes.isNotBlank()) {
                                    Text(entry.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { historyItem = null }) { Text(strings.cancelPreview) }
            }
        )
    }

    if (showAddDialog) {
        MaintenanceFormDialog(
            title = when (lang) {
                AppLanguage.AR -> "إضافة بند صيانة"
                AppLanguage.EN -> "Add maintenance item"
                AppLanguage.FA -> "افزودن مورد سرویس"
            },
            onDismiss = { showAddDialog = false },
            confirmLabel = saveLabel,
            dismissLabel = strings.cancelPreview,
            confirmEnabled = customTitleText.isNotBlank() &&
                (customIntervalKmText.isBlank() || (customIntervalKmText.toIntOrNull() ?: 0) > 0) &&
                (customIntervalDaysText.isBlank() || (customIntervalDaysText.toIntOrNull() ?: 0) > 0),
            onConfirm = {
                onAddCustomItem(
                    customTitleText.trim(),
                    customIntervalKmText.toIntOrNull(),
                    customIntervalDaysText.toIntOrNull()
                )
                customTitleText = ""
                customIntervalKmText = ""
                customIntervalDaysText = ""
                showAddDialog = false
            }
        ) {
            OutlinedTextField(
                value = customTitleText,
                onValueChange = { customTitleText = it.take(80) },
                modifier = Modifier.fillMaxWidth().testTag("maintenance_add_title"),
                label = { Text(when (lang) { AppLanguage.AR -> "اسم البند"; AppLanguage.EN -> "Item name"; AppLanguage.FA -> "نام مورد" }) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = customIntervalKmText,
                    onValueChange = { customIntervalKmText = it.filter(Char::isDigit) },
                    modifier = Modifier.weight(1f).testTag("maintenance_add_interval_km"),
                    label = { Text(when (lang) { AppLanguage.AR -> "الفاصل كم (اختياري)"; AppLanguage.EN -> "Interval km (optional)"; AppLanguage.FA -> "بازه کیلومتر (اختیاری)" }, maxLines = 1) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = customIntervalDaysText,
                    onValueChange = { customIntervalDaysText = it.filter(Char::isDigit) },
                    modifier = Modifier.weight(1f).testTag("maintenance_add_interval_days"),
                    label = { Text(when (lang) { AppLanguage.AR -> "الفاصل أيام (اختياري)"; AppLanguage.EN -> "Interval days (optional)"; AppLanguage.FA -> "بازه روز (اختیاری)" }, maxLines = 1) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    if (showRestoreConfirmation) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirmation = false },
            title = { Text(when (lang) { AppLanguage.AR -> "استعادة نسخة الصيانة؟"; AppLanguage.EN -> "Restore maintenance backup?"; AppLanguage.FA -> "بازیابی نسخه پشتیبان؟" }) },
            text = {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "ستُستبدل بنود الصيانة وسجلها بمحتوى النسخة المحددة. اختر ملف النسخة المحفوظ خارج التطبيق."
                        AppLanguage.EN -> "This replaces current maintenance items and history with the selected backup file."
                        AppLanguage.FA -> "بازیابی، موارد و سوابق فعلی را با فایل پشتیبان جایگزین می‌کند."
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showRestoreConfirmation = false
                    onRestoreBackup()
                }) { Text(when (lang) { AppLanguage.AR -> "اختيار ملف"; AppLanguage.EN -> "Choose file"; AppLanguage.FA -> "انتخاب فایل" }) }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirmation = false }) { Text(strings.cancelPreview) }
            }
        )
    }
}

@Composable
private fun MaintenanceFormDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    dismissLabel: String,
    confirmEnabled: Boolean = true,
    onConfirm: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().imePadding(),
            contentAlignment = Alignment.Center
        ) {
            val dialogMaxHeight = (maxHeight - 24.dp).coerceAtLeast(220.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 560.dp)
                    .heightIn(max = dialogMaxHeight)
                    .testTag("maintenance_form_dialog"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = dialogMaxHeight)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = content
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp)
                        ) { Text(dismissLabel) }
                        Button(
                            onClick = onConfirm,
                            enabled = confirmEnabled,
                            contentPadding = PaddingValues(horizontal = 15.dp, vertical = 5.dp)
                        ) { Text(confirmLabel, maxLines = 1) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactFuelField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier
) {
    val metrics = LocalCockpitMetrics.current
    val fieldHeight = if (metrics.isCompactHeadUnit) 36.dp else 42.dp
    Box(
        modifier = modifier
            .height(fieldHeight)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

