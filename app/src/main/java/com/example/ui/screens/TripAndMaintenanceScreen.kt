package com.example.ui.screens

import android.app.DatePickerDialog
import java.util.Calendar

import com.example.ui.touch.touchFeedbackClickable

import com.example.ui.touch.rememberTouchFeedbackInteractionSource

import com.example.ui.components.CockpitMetricSurface
import com.example.ui.components.CockpitInlineDataRow
import com.example.ui.components.animateScrollToItemCenteredWhenPossible

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DateRange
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NotificationNavigationTarget
import com.example.data.FuelLogEntity
import com.example.data.FuelLogEntryPolicy
import com.example.data.FuelOdometerOrderIssue
import com.example.data.FuelAnalyticsCalculator
import com.example.data.FuelConsumptionReading
import com.example.data.MaintenanceEntity
import com.example.data.MaintenanceHistoryEntity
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
import com.example.ui.components.CockpitImeAwareDialog
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitPrimaryButton
import com.example.ui.components.CockpitSecondaryButton
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitSegmentedTab
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.TpmsHistoryCard
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.LocalCockpitSemanticColors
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
    notificationsPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    factoryReminders: List<FactoryMaintenanceReminder>,
    zeroToHundredMs: Long?,
    zeroToHundredState: ZeroToHundredState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onStartTrip: () -> Unit,
    onEndTrip: () -> Unit,
    onNewTrip: () -> Unit,
    onArmZeroToHundred: () -> Unit,
    onCancelZeroToHundred: () -> Unit,
    onClearTrips: () -> Unit,
    onDeleteTrip: (Long) -> Unit,
    onAddFuelLog: (Double, Double?, Double, Boolean, Long) -> Unit,
    onDeleteFuelLog: (Long) -> Unit,
    onUpdateMaintenance: (MaintenanceEntity) -> Unit,
    onToggleMaintenanceNotifications: (MaintenanceEntity) -> Unit,
    onRecordMaintenanceService: (MaintenanceEntity, Long, Double?, Double?, String, String) -> Unit,
    onUpdateMaintenanceServiceRecord: (Long, Long, Double?, Double?, String, String) -> Unit,
    onAddCustomMaintenance: (String, Int?, Int?) -> Unit,
    notificationTarget: NotificationNavigationTarget? = null,
    onNotificationTargetConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0=Trips, 1=Fuel, 2=Maintenance, 3=TPMS history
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
                    onNewTrip = onNewTrip,
                    onArmZeroToHundred = onArmZeroToHundred,
                    onCancelZeroToHundred = onCancelZeroToHundred,
                    onClearTrips = onClearTrips,
                    onDeleteTrip = onDeleteTrip
                )
                1 -> FuelLogTab(
                    currentOdoKm = currentOdoKm,
                    fuelLogs = fuelLogs,
                    settings = settings,
                    strings = strings,
                    onAddFuelLog = onAddFuelLog,
                    onDeleteFuelLog = onDeleteFuelLog
                )
                2 -> MaintenanceTab(
                    currentOdoKm = currentOdoKm,
                    items = maintenanceItems,
                    factoryReminders = factoryReminders,
                    history = maintenanceHistory,
                    notificationsPermissionGranted = notificationsPermissionGranted,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                    settings = settings,
                    strings = strings,
                    onUpdateItem = onUpdateMaintenance,
                    onToggleNotifications = onToggleMaintenanceNotifications,
                    onRecordService = onRecordMaintenanceService,
                    onUpdateServiceRecord = onUpdateMaintenanceServiceRecord,
                    onAddCustomItem = onAddCustomMaintenance,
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
    onNewTrip: () -> Unit,
    onArmZeroToHundred: () -> Unit,
    onCancelZeroToHundred: () -> Unit,
    onClearTrips: () -> Unit,
    onDeleteTrip: (Long) -> Unit
) {
    val semantic = LocalCockpitSemanticColors.current
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var tripPendingDelete by remember { mutableStateOf<TripEntity?>(null) }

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
                    badgeColor = semantic.good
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
                        CockpitPrimaryButton(
                            text = strings.startTripBtn,
                            onClick = onStartTrip,
                            modifier = Modifier.weight(1f).height(40.dp).testTag("trip_start_button")
                        )
                    } else {
                        CockpitSecondaryButton(
                            onClick = onEndTrip,
                            highlighted = true,
                            modifier = Modifier.weight(1f).height(40.dp).testTag("trip_end_save_button")
                        ) {
                            Text(strings.endTripBtn, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    CockpitSecondaryButton(
                        onClick = onNewTrip,
                        enabled = liveTrip.isActive,
                        modifier = Modifier.weight(1f).height(40.dp).testTag("trip_new_button")
                    ) {
                        Text(strings.newTripBtn, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }

                val isStopped = isZeroToHundredReady(vehicleState, System.currentTimeMillis())
                val isAccelerationTestActive = zeroToHundredState != ZeroToHundredState.IDLE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), MaterialTheme.shapes.small)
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
                    CockpitSecondaryButton(
                        onClick = if (isAccelerationTestActive) onCancelZeroToHundred else onArmZeroToHundred,
                        enabled = isAccelerationTestActive || isStopped,
                        highlighted = isAccelerationTestActive,
                        modifier = Modifier.height(38.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Filled.Timer, null, Modifier.size(16.dp))
                        Text(
                            text = if (isAccelerationTestActive) {
                                when (lang) {
                                    AppLanguage.AR -> "إلغاء"
                                    AppLanguage.EN -> "Cancel"
                                    AppLanguage.FA -> "لغو"
                                }
                            } else strings.armZeroToHundredBtn,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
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
                    TextButton(onClick = { showClearHistoryDialog = true }, interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.clearHistoryBtn) }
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
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), MaterialTheme.shapes.small)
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
                                CockpitInlineDataRow(
                                    items = listOf(
                                        when (settings.language) {
                                            AppLanguage.AR -> "إشعال: ${NumeralFormatter.formatDuration(trip.ignitionDurationSec, settings.numeralStyle)}"
                                            AppLanguage.EN -> "Ign: ${NumeralFormatter.formatDuration(trip.ignitionDurationSec, settings.numeralStyle)}"
                                            AppLanguage.FA -> "سوئیچ: ${NumeralFormatter.formatDuration(trip.ignitionDurationSec, settings.numeralStyle)}"
                                        },
                                        when (settings.language) {
                                            AppLanguage.AR -> "محرك: ${NumeralFormatter.formatDuration(trip.engineRunningDurationSec, settings.numeralStyle)}"
                                            AppLanguage.EN -> "Engine: ${NumeralFormatter.formatDuration(trip.engineRunningDurationSec, settings.numeralStyle)}"
                                            AppLanguage.FA -> "موتور: ${NumeralFormatter.formatDuration(trip.engineRunningDurationSec, settings.numeralStyle)}"
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            if (!trip.isActive) {
                                IconButton(
                                    onClick = { tripPendingDelete = trip },
                                    modifier = Modifier.size(36.dp).testTag("trip_delete_${trip.id}"),
                                interactionSource = rememberTouchFeedbackInteractionSource()) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = when (lang) {
                                            AppLanguage.AR -> "حذف هذه الرحلة"
                                            AppLanguage.EN -> "Delete this trip"
                                            AppLanguage.FA -> "حذف این سفر"
                                        },
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    tripPendingDelete?.let { trip ->
        val tripDate = NumeralFormatter.formatDate(
            trip.startTimeMs,
            settings.calendarType,
            settings.language,
            settings.numeralStyle
        )
        val tripDistance = NumeralFormatter.formatDigits(
            String.format(Locale.US, "%.1f km", trip.distanceKm),
            settings.numeralStyle
        )
        AlertDialog(
            modifier = Modifier.testTag("trip_delete_dialog"),
            onDismissRequest = { tripPendingDelete = null },
            title = {
                Text(when (lang) {
                    AppLanguage.AR -> "حذف الرحلة؟"
                    AppLanguage.EN -> "Delete trip?"
                    AppLanguage.FA -> "حذف سفر؟"
                })
            },
            text = {
                Text(when (lang) {
                    AppLanguage.AR -> "هل تريد حذف رحلة $tripDate؟ المسافة المسجلة: $tripDistance. لا يمكن التراجع عن هذا الإجراء."
                    AppLanguage.EN -> "Delete the trip from $tripDate? Recorded distance: $tripDistance. This action cannot be undone."
                    AppLanguage.FA -> "سفر مورخ $tripDate حذف شود؟ مسافت ثبت‌شده: $tripDistance. این عملیات قابل بازگشت نیست."
                })
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val tripId = trip.id
                        tripPendingDelete = null
                        onDeleteTrip(tripId)
                    },
                    modifier = Modifier.testTag("trip_delete_confirm"),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(when (lang) {
                        AppLanguage.AR -> "حذف"
                        AppLanguage.EN -> "Delete"
                        AppLanguage.FA -> "حذف"
                    })
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { tripPendingDelete = null },
                    modifier = Modifier.testTag("trip_delete_cancel"),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(strings.cancelPreview)
                }
            }
        )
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
                }, interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.clearHistoryBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryDialog = false }, interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.cancelPreview) }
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
    CockpitMetricSurface(
        modifier = modifier.testTag("trip_metric_tile"),
        contentPadding = 6.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(1.dp)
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
}

@Composable
private fun FuelLogTab(
    currentOdoKm: Double?,
    fuelLogs: List<FuelLogEntity>,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onAddFuelLog: (Double, Double?, Double, Boolean, Long) -> Unit,
    onDeleteFuelLog: (Long) -> Unit
) {
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    val context = LocalContext.current
    var selectedPane by rememberSaveable { mutableIntStateOf(0) } // 0=history, 1=analytics
    var showAddForm by rememberSaveable { mutableStateOf(false) }
    var litersText by rememberSaveable { mutableStateOf("") }
    var costText by rememberSaveable { mutableStateOf("") }
    var odoText by rememberSaveable {
        mutableStateOf(currentOdoKm?.let { String.format(Locale.US, "%.0f", it) } ?: "")
    }
    var fullTank by rememberSaveable { mutableStateOf(false) }
    var fuelFormError by rememberSaveable { mutableStateOf<String?>(null) }
    var refillDateMs by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedPeriod by rememberSaveable { mutableIntStateOf(0) }
    var pendingFuelDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }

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
    val refillDateText = NumeralFormatter.formatDate(
        refillDateMs,
        settings.calendarType,
        settings.language,
        settings.numeralStyle
    )

    val litersLabel = when (lang) {
        AppLanguage.AR -> "الكمية (لتر)"
        AppLanguage.EN -> "Fuel (L)"
        AppLanguage.FA -> "مقدار (لیتر)"
    }
    val odoLabel = when (lang) {
        AppLanguage.AR -> "قراءة العداد (كم)"
        AppLanguage.EN -> "Odometer (km)"
        AppLanguage.FA -> "کیلومترشمار (km)"
    }
    val costLabel = when (lang) {
        AppLanguage.AR -> "التكلفة"
        AppLanguage.EN -> "Cost"
        AppLanguage.FA -> "هزینه"
    }
    val dateLabel = when (lang) {
        AppLanguage.AR -> "التاريخ"
        AppLanguage.EN -> "Date"
        AppLanguage.FA -> "تاریخ"
    }
    val datePickerTitle = when (lang) {
        AppLanguage.AR -> "تاريخ التعبئة"
        AppLanguage.EN -> "Refill date"
        AppLanguage.FA -> "تاریخ سوخت‌گیری"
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
        AppLanguage.AR -> "استهلاك مقاس (لتر/100 كم)"
        AppLanguage.EN -> "Measured (L/100 km)"
        AppLanguage.FA -> "مصرف اندازه‌گیری‌شده"
    }
    val estimatedAvgLabel = when (lang) {
        AppLanguage.AR -> "استهلاك تقديري (لتر/100 كم)"
        AppLanguage.EN -> "Estimated (L/100 km)"
        AppLanguage.FA -> "مصرف تخمینی"
    }
    val avgLabel = when (lang) {
        AppLanguage.AR -> "الاستهلاك (لتر/100 كم)"
        AppLanguage.EN -> "Consumption (L/100 km)"
        AppLanguage.FA -> "مصرف (لیتر/۱۰۰کم)"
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
                    if (!showAddForm && selectedPane == 0) {
                        Text(
                            newestFirstLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                if (showAddForm) {
                    OutlinedButton(
                        onClick = {
                            showAddForm = false
                            fuelFormError = null
                        },
                        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
                        modifier = Modifier.height(40.dp).testTag("fuel_entry_back_btn"),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
                        Text(backToHistoryLabel, maxLines = 1)
                    }
                } else {
                    Button(
                        onClick = {
                            refillDateMs = System.currentTimeMillis()
                            showAddForm = true
                            fuelFormError = null
                        },
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 2.dp),
                        modifier = Modifier.height(40.dp).testTag("open_fuel_entry_form"),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                    val fuelMetrics = LocalCockpitMetrics.current
                    val tightFuelViewport = fuelMetrics.heightDp < 230f
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(if (tightFuelViewport) 5.dp else 8.dp)
                    ) {
                        if (!tightFuelViewport) {
                            Text(
                                text = when (lang) {
                                    AppLanguage.AR -> "التاريخ الحالي محدد تلقائياً؛ اضغط عليه لتغييره عند تسجيل تعبئة سابقة."
                                    AppLanguage.EN -> "Today is selected by default. Tap the date to record an earlier refill."
                                    AppLanguage.FA -> "تاریخ امروز به‌طور پیش‌فرض انتخاب شده است؛ برای ثبت سوخت‌گیری قبلی آن را تغییر دهید."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CompactFuelField(
                                value = litersText,
                                onValueChange = { litersText = it; fuelFormError = null },
                                hint = litersLabel,
                                fieldTag = "fuel_entry_liters",
                                modifier = Modifier.weight(1f)
                            )
                            CompactFuelField(
                                value = odoText,
                                onValueChange = { odoText = it; fuelFormError = null },
                                hint = odoLabel,
                                fieldTag = "fuel_entry_odometer",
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
                                fieldTag = "fuel_entry_cost",
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(if (metrics.isCompactHeadUnit) 36.dp else 42.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                        MaterialTheme.shapes.small
                                    )
                                    .touchFeedbackClickable(role = Role.Button) {
                                        val selected = Calendar.getInstance().apply { timeInMillis = refillDateMs }
                                        val todayEnd = Calendar.getInstance().apply {
                                            set(Calendar.HOUR_OF_DAY, 23)
                                            set(Calendar.MINUTE, 59)
                                            set(Calendar.SECOND, 59)
                                            set(Calendar.MILLISECOND, 999)
                                        }.timeInMillis
                                        DatePickerDialog(
                                            context,
                                            { _, year, month, dayOfMonth ->
                                                refillDateMs = FuelLogEntryPolicy.withSelectedLocalDate(
                                                    timestampMs = refillDateMs,
                                                    year = year,
                                                    monthZeroBased = month,
                                                    dayOfMonth = dayOfMonth
                                                )
                                                fuelFormError = null
                                            },
                                            selected.get(Calendar.YEAR),
                                            selected.get(Calendar.MONTH),
                                            selected.get(Calendar.DAY_OF_MONTH)
                                        ).apply {
                                            setTitle(datePickerTitle)
                                            datePicker.calendarViewShown = false
                                            datePicker.spinnersShown = true
                                            datePicker.maxDate = todayEnd
                                        }.show()
                                    }
                                    .padding(horizontal = 10.dp)
                                    .testTag("fuel_entry_date"),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.DateRange,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "$dateLabel: $refillDateText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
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
                                    },
                                    modifier = Modifier.testTag("fuel_entry_full_tank"),
                                    interactionSource = rememberTouchFeedbackInteractionSource()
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
                                    val liters = NumeralFormatter.parseInputDouble(litersText)
                                    val odometer = NumeralFormatter.parseInputDouble(odoText)
                                    val cost = NumeralFormatter.parseInputDouble(costText)
                                    val odometerOrderIssue = odometer?.takeIf { it.isFinite() && it >= 0.0 }?.let {
                                        FuelLogEntryPolicy.odometerOrderIssue(fuelLogs, refillDateMs, it)
                                    }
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
                                        odometerOrderIssue == FuelOdometerOrderIssue.LOWER_THAN_PREVIOUS_ENTRY ->
                                            when (lang) {
                                                AppLanguage.AR -> "قراءة العداد أقل من سجل التعبئة السابق زمنياً. تحقق من التاريخ والقراءة."
                                                AppLanguage.EN -> "Odometer is below the previous refill for this date. Check the date and reading."
                                                AppLanguage.FA -> "عدد کیلومتر از ثبت قبلی کمتر است؛ تاریخ و عدد را بررسی کنید."
                                            }
                                        odometerOrderIssue == FuelOdometerOrderIssue.HIGHER_THAN_NEXT_ENTRY ->
                                            when (lang) {
                                                AppLanguage.AR -> "قراءة العداد أعلى من سجل التعبئة اللاحق زمنياً. تحقق من التاريخ والقراءة."
                                                AppLanguage.EN -> "Odometer is above the next refill for this date. Check the date and reading."
                                                AppLanguage.FA -> "عدد کیلومتر از ثبت بعدی بیشتر است؛ تاریخ و عدد را بررسی کنید."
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
                                        onAddFuelLog(liters!!, cost, odometer!!, fullTank, refillDateMs)
                                        litersText = ""
                                        costText = ""
                                        refillDateMs = System.currentTimeMillis()
                                        fullTank = false
                                        fuelFormError = null
                                        showAddForm = false
                                        selectedPane = 0
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                modifier = Modifier.height(40.dp).testTag("save_fuel_log_btn"),
                            interactionSource = rememberTouchFeedbackInteractionSource()) {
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

                        if (!tightFuelViewport) {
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
                    }
                } else if (selectedPane == 0) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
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
                                        deleteEntryDescription = deleteEntryDescription,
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
                    },
                interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                TextButton(onClick = { pendingFuelDeleteId = null }, interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Text(strings.cancelPreview)
                }
            }
        )
    }
}

@Composable
private fun FuelFillStatusIcon(
    isFullTank: Boolean,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val unit = size.minDimension
        val strokeWidth = unit * 0.085f
        val bodyLeft = size.width * 0.16f
        val bodyTop = size.height * 0.25f
        val bodyWidth = size.width * 0.54f
        val bodyHeight = size.height * 0.65f
        val bodyRight = bodyLeft + bodyWidth
        val bodyBottom = bodyTop + bodyHeight
        val inset = strokeWidth * 1.35f
        val innerLeft = bodyLeft + inset
        val innerRight = bodyRight - inset
        val innerTop = bodyTop + inset
        val innerBottom = bodyBottom - inset
        val innerHeight = (innerBottom - innerTop).coerceAtLeast(0f)
        val fillFraction = if (isFullTank) 0.86f else 0.42f
        val fillTop = innerBottom - innerHeight * fillFraction

        // Draw the fuel level first so the tank outline stays crisp in both states.
        drawRoundRect(
            color = tint,
            topLeft = Offset(innerLeft, fillTop),
            size = Size(innerRight - innerLeft, innerBottom - fillTop),
            cornerRadius = CornerRadius(unit * 0.035f)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyLeft, bodyTop),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(unit * 0.11f),
            style = Stroke(width = strokeWidth)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(bodyLeft + bodyWidth * 0.34f, size.height * 0.08f),
            size = Size(bodyWidth * 0.32f, bodyTop - size.height * 0.08f),
            cornerRadius = CornerRadius(strokeWidth * 0.7f),
            style = Stroke(width = strokeWidth)
        )

        val hose = Path().apply {
            moveTo(bodyRight, bodyTop + bodyHeight * 0.14f)
            lineTo(size.width * 0.84f, bodyTop + bodyHeight * 0.14f)
            lineTo(size.width * 0.84f, bodyTop + bodyHeight * 0.52f)
            lineTo(size.width * 0.94f, bodyTop + bodyHeight * 0.61f)
            lineTo(size.width * 0.94f, bodyBottom - bodyHeight * 0.08f)
        }
        drawPath(
            path = hose,
            color = tint,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun FuelLogHistoryCard(
    log: FuelLogEntity,
    settings: LauncherSettings,
    fullLabel: String,
    partialLabel: String,
    deleteEntryDescription: String,
    onDelete: () -> Unit
) {
    val semantic = LocalCockpitSemanticColors.current
    val dateText = NumeralFormatter.formatDate(
        log.timestampMs,
        settings.calendarType,
        settings.language,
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
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.48f),
                MaterialTheme.shapes.small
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
                    color = if (log.fullTank) semantic.good else MaterialTheme.colorScheme.secondary
                )
            }
            Text(
                text = dateText,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            CockpitInlineDataRow(
                items = buildList {
                    add("$odometerLabel $odometerValue km")
                    add(costValue?.let { "$costLabel $it" } ?: "$costLabel: $missingCostLabel")
                    noteText.takeIf { it.isNotEmpty() }?.let(::add)
                },
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                separatorHeight = 9.dp,
                itemGap = 5.dp
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier.size(38.dp),
                contentAlignment = Alignment.Center
            ) {
                FuelFillStatusIcon(
                    isFullTank = log.fullTank,
                    tint = if (log.fullTank) semantic.good else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .size(20.dp)
                        .testTag("fuel_log_type_icon_${log.id}")
                        .semantics {
                            contentDescription = if (log.fullTank) fullLabel else partialLabel
                        }
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(38.dp).testTag("fuel_log_delete_${log.id}"),
            interactionSource = rememberTouchFeedbackInteractionSource()) {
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
    CockpitMetricSurface(
        modifier = modifier.testTag(tag),
        contentPadding = 5.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.Center
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MaintenanceTab(
    currentOdoKm: Double?,
    items: List<MaintenanceEntity>,
    factoryReminders: List<FactoryMaintenanceReminder>,
    history: List<MaintenanceHistoryEntity>,
    notificationsPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onUpdateItem: (MaintenanceEntity) -> Unit,
    onToggleNotifications: (MaintenanceEntity) -> Unit,
    onRecordService: (MaintenanceEntity, Long, Double?, Double?, String, String) -> Unit,
    onUpdateServiceRecord: (Long, Long, Double?, Double?, String, String) -> Unit,
    onAddCustomItem: (String, Int?, Int?) -> Unit,
    notificationTarget: NotificationNavigationTarget? = null,
    onNotificationTargetConsumed: () -> Unit = {}
) {
    val semantic = LocalCockpitSemanticColors.current
    val lang = settings.language
    var editingItemId by rememberSaveable { mutableStateOf<Long?>(null) }
    var historyItemId by rememberSaveable { mutableStateOf<Long?>(null) }
    var serviceItemId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingHistoryEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editingItem = remember(editingItemId, items) { items.firstOrNull { it.id == editingItemId } }
    val historyItem = remember(historyItemId, items) { items.firstOrNull { it.id == historyItemId } }
    val serviceItem = remember(serviceItemId, items) { items.firstOrNull { it.id == serviceItemId } }
    val editingHistoryEntry = remember(editingHistoryEntryId, history) {
        history.firstOrNull { it.id == editingHistoryEntryId }
    }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var serviceDateText by rememberSaveable { mutableStateOf("") }
    var serviceOdoText by rememberSaveable { mutableStateOf("") }
    var serviceCostText by rememberSaveable { mutableStateOf("") }
    var serviceWorkshopText by rememberSaveable { mutableStateOf("") }
    var serviceNotesText by rememberSaveable { mutableStateOf("") }
    var serviceIntervalKmText by rememberSaveable { mutableStateOf("") }
    var serviceIntervalDaysText by rememberSaveable { mutableStateOf("") }
    // Editing-history identity is stored in editingHistoryEntryId above and resolved from current data.
    var customTitleText by rememberSaveable { mutableStateOf("") }
    var customIntervalKmText by rememberSaveable { mutableStateOf("") }
    var customIntervalDaysText by rememberSaveable { mutableStateOf("") }
    val maintenanceListState = rememberLazyListState()
    var focusedNotificationTarget by remember { mutableStateOf<NotificationNavigationTarget?>(null) }
    val notificationTargetItemIndex = remember(
        notificationTarget?.requestId,
        notificationTarget?.subId,
        notificationTarget?.entityId,
        items
    ) {
        if (notificationTarget?.subId == "maintenance_item") {
            items.indexOfFirst { it.id.toString() == notificationTarget.entityId }
        } else {
            null
        }
    }
    val waitingForMaintenanceItems = notificationTarget?.subId == "maintenance_item" && items.isEmpty()

    LaunchedEffect(notificationTarget?.requestId, notificationTargetItemIndex, waitingForMaintenanceItems) {
        val target = notificationTarget ?: return@LaunchedEffect
        focusedNotificationTarget = target

        // Room StateFlow starts empty. Keep the target pending until its item list is delivered.
        if (waitingForMaintenanceItems) return@LaunchedEffect

        val targetIndex = NotificationTargetNavigationPolicy.maintenanceListIndex(
            subId = target.subId,
            maintenanceItemIndex = notificationTargetItemIndex
        )
        maintenanceListState.animateScrollToItemCenteredWhenPossible(targetIndex)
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
                        color = if (dueCount > 0) semantic.warning else semantic.good,
                        modifier = Modifier.testTag("maintenance_due_status")
                    )
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { showAddDialog = true },
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 3.dp),
                        modifier = Modifier.testTag("maintenance_add_button"),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                modifier = Modifier.testTag("maintenance_factory_reminders")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    CockpitSectionHeader(
                        title = strings.factoryRemindersTitle,
                        badge = "${factoryReminders.size}",
                        badgeColor = semantic.info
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
                                reminder.remainingKm == null -> semantic.muted
                                reminder.remainingKm <= 0 -> semantic.critical
                                reminder.remainingKm <= MaintenanceSchedulePolicy.DUE_SOON_KM -> semantic.warning
                                else -> semantic.good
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
                                    } == true) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall).padding(4.dp)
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
                                    CockpitInlineDataRow(
                                        items = listOf(
                                            when (lang) {
                                                AppLanguage.AR -> "كل ${reminder.targetIntervalKm} كم"
                                                AppLanguage.EN -> "Every ${reminder.targetIntervalKm} km"
                                                AppLanguage.FA -> "هر ${reminder.targetIntervalKm} کیلومتر"
                                            },
                                            when (lang) {
                                                AppLanguage.AR -> "آخر صيانة: ${reminder.previousServiceOdoKm} كم"
                                                AppLanguage.EN -> "Last: ${reminder.previousServiceOdoKm} km"
                                                AppLanguage.FA -> "آخرین: ${reminder.previousServiceOdoKm}"
                                            }
                                        ),
                                        modifier = Modifier.fillMaxWidth(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        separatorHeight = 9.dp,
                                        itemGap = 5.dp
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
                schedule.isOverdue -> semantic.critical
                schedule.isDueSoon -> semantic.warning
                schedule.hasKnownSchedule -> semantic.good
                else -> semantic.muted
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
                schedule.awaitingServiceRecord -> when (lang) {
                    AppLanguage.AR -> "سجّل الصيانة"
                    AppLanguage.EN -> "Log service"
                    AppLanguage.FA -> "ثبت سرویس"
                }
                schedule.awaitingServiceDate -> when (lang) {
                    AppLanguage.AR -> "أدخل التاريخ"
                    AppLanguage.EN -> "Date needed"
                    AppLanguage.FA -> "تاریخ لازم"
                }
                schedule.awaitingServiceOdometer -> when (lang) {
                    AppLanguage.AR -> "عداد الخدمة"
                    AppLanguage.EN -> "Service ODO"
                    AppLanguage.FA -> "کیلومتر سرویس"
                }
                schedule.awaitingCurrentOdometer -> when (lang) {
                    AppLanguage.AR -> "العداد غير متاح"
                    AppLanguage.EN -> "ODO unavailable"
                    AppLanguage.FA -> "کیلومتر ناموجود"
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
            val listSeparator = if (lang == AppLanguage.EN) ", " else "، "
            val scheduleText = buildList {
                when (lang) {
                    AppLanguage.AR -> {
                        if (item.intervalKm != null) add("كل ${item.intervalKm} كم")
                        if (item.intervalDays != null) add("كل ${item.intervalDays} يوم")
                        if (item.intervalKm == null && item.intervalDays == null) add("اضبط جدول الصيانة")
                    }
                    AppLanguage.EN -> {
                        if (item.intervalKm != null) add("Every ${item.intervalKm} km")
                        if (item.intervalDays != null) add("Every ${item.intervalDays} days")
                        if (item.intervalKm == null && item.intervalDays == null) add("Configure schedule")
                    }
                    AppLanguage.FA -> {
                        if (item.intervalKm != null) add("هر ${item.intervalKm} کیلومتر")
                        if (item.intervalDays != null) add("هر ${item.intervalDays} روز")
                        if (item.intervalKm == null && item.intervalDays == null) add("برنامه سرویس را تنظیم کنید")
                    }
                }
            }.joinToString(listSeparator)
            val lastServiceText = buildList {
                when (lang) {
                    AppLanguage.AR -> item.lastServiceOdoKm?.let { add("آخر عداد ${it.toInt()} كم") }
                    AppLanguage.EN -> item.lastServiceOdoKm?.let { add("Last ODO ${it.toInt()} km") }
                    AppLanguage.FA -> item.lastServiceOdoKm?.let { add("آخرین کیلومتر ${it.toInt()}") }
                }
                lastServiceDate?.let { date ->
                    add(
                        when (lang) {
                            AppLanguage.AR -> "آخر صيانة $date"
                            AppLanguage.EN -> "Last service $date"
                            AppLanguage.FA -> "آخرین سرویس $date"
                        }
                    )
                }
            }.joinToString(listSeparator)
            val progressText = buildList {
                kmRemaining?.let {
                    add(
                        when (lang) {
                            AppLanguage.AR -> if (it <= 0) "متأخر ${kotlin.math.abs(it)} كم" else "متبقي $it كم"
                            AppLanguage.EN -> if (it <= 0) "Overdue ${kotlin.math.abs(it)} km" else "$it km left"
                            AppLanguage.FA -> if (it <= 0) "${kotlin.math.abs(it)} کیلومتر عقب‌افتاده" else "$it کیلومتر مانده"
                        }
                    )
                }
                daysRemaining?.let {
                    add(
                        when (lang) {
                            AppLanguage.AR -> if (it <= 0) "متأخر ${kotlin.math.abs(it)} يوم" else "متبقي $it يوم"
                            AppLanguage.EN -> if (it <= 0) "Overdue ${kotlin.math.abs(it)} days" else "$it days left"
                            AppLanguage.FA -> if (it <= 0) "${kotlin.math.abs(it)} روز عقب‌افتاده" else "${it} روز مانده"
                        }
                    )
                }
            }.joinToString(listSeparator)
            val guidanceAndNoteText = buildList {
                if (schedule.awaitingServiceRecord) add(
                    when (lang) {
                        AppLanguage.AR -> "سجّل آخر صيانة لبدء احتساب المواعيد"
                        AppLanguage.EN -> "Log the last service to start the countdown"
                        AppLanguage.FA -> "آخرین سرویس را ثبت کنید تا محاسبه شروع شود"
                    }
                )
                if (schedule.awaitingServiceDate) add(
                    when (lang) {
                        AppLanguage.AR -> "أدخل تاريخ آخر صيانة لاحتساب الفاصل بالأيام"
                        AppLanguage.EN -> "Add the last service date for the calendar interval"
                        AppLanguage.FA -> "برای بازه روزانه، تاریخ آخرین سرویس را وارد کنید"
                    }
                )
                if (schedule.awaitingServiceOdometer) add(
                    when (lang) {
                        AppLanguage.AR -> "أدخل عداد آخر صيانة لاحتساب فاصل الكيلومترات"
                        AppLanguage.EN -> "Add the last service odometer for the mileage interval"
                        AppLanguage.FA -> "برای بازه کیلومتری، کیلومتر آخرین سرویس را وارد کنید"
                    }
                )
                if (schedule.awaitingCurrentOdometer) add(
                    when (lang) {
                        AppLanguage.AR -> "قراءة العداد الحالية غير متاحة"
                        AppLanguage.EN -> "Current odometer reading is unavailable"
                        AppLanguage.FA -> "خواندن کیلومتر فعلی در دسترس نیست"
                    }
                )
                item.notes.takeIf { it.isNotBlank() }?.let {
                    add(
                        when (lang) {
                            AppLanguage.AR -> "ملاحظة: $it"
                            AppLanguage.EN -> "Note: $it"
                            AppLanguage.FA -> "یادداشت: $it"
                        }
                    )
                }
            }.joinToString(listSeparator)
            CockpitGlassCard(
                modifier = Modifier.fillMaxWidth()
                    .testTag("maintenance_item_${item.id}")
                    .then(
                        if (focusedNotificationTarget?.let {
                            it.subId == "maintenance_item" && it.entityId == item.id.toString()
                        } == true) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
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
                            CockpitStatusPill(
                                label = statusLabel,
                                color = statusColor,
                                modifier = Modifier.testTag("maintenance_status_${item.id}"),
                                labelTestTag = "maintenance_status_${item.id}_label"
                            )
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            CockpitInlineDataRow(
                                items = listOf(scheduleText, lastServiceText),
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                separatorHeight = 9.dp,
                                itemGap = 5.dp
                            )
                            CockpitInlineDataRow(
                                items = listOf(progressText),
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                separatorHeight = 9.dp,
                                itemGap = 5.dp
                            )
                            if (guidanceAndNoteText.isNotBlank()) {
                                Text(
                                    text = guidanceAndNoteText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        IconButton(
                            onClick = { onToggleNotifications(item) },
                            modifier = Modifier.size(32.dp).testTag("maintenance_notification_${item.id}"),
                        interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                            onClick = { historyItemId = item.id },
                            modifier = Modifier.size(32.dp).testTag("maintenance_history_${item.id}"),
                        interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                            onClick = { editingItemId = item.id },
                            modifier = Modifier.size(32.dp).testTag("maintenance_edit_${item.id}"),
                        interactionSource = rememberTouchFeedbackInteractionSource()) {
                            Icon(Icons.Filled.Edit, contentDescription = editLabel, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                        }
                        Button(
                            onClick = {
                                historyItemId = null
                                editingHistoryEntryId = null
                                serviceItemId = item.id
                                serviceDateText = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                                serviceOdoText = currentOdoKm?.toLong()?.toString() ?: ""
                                serviceCostText = ""
                                serviceWorkshopText = ""
                                serviceNotesText = ""
                                serviceIntervalKmText = item.intervalKm?.toString() ?: ""
                                serviceIntervalDaysText = item.intervalDays?.toString() ?: ""
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("maintenance_record_${item.id}"),
                        interactionSource = rememberTouchFeedbackInteractionSource()) {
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
        var notesText by remember(target.id) { mutableStateOf(target.notes) }
        var confirmClearIntervals by remember(target.id) { mutableStateOf(false) }
        val hasSavedIntervals = target.intervalKm != null || target.intervalDays != null
        val bothIntervalsBlank = intervalKmText.isBlank() && intervalDaysText.isBlank()
        val intervalKmValid = intervalKmText.isBlank() ||
            (NumeralFormatter.parseInputInt(intervalKmText)?.let { it > 0 } == true)
        val intervalDaysValid = intervalDaysText.isBlank() ||
            (NumeralFormatter.parseInputInt(intervalDaysText)?.let { it > 0 } == true)
        val canSaveSchedule = !confirmClearIntervals && intervalKmValid && intervalDaysValid &&
            (!bothIntervalsBlank || !hasSavedIntervals)
        val title = target.customTitle.ifBlank { strings.maintNames[target.titleKey] ?: target.titleKey }
        MaintenanceFormDialog(
            title = when (lang) {
                AppLanguage.AR -> "إعدادات جدول الصيانة: $title"
                AppLanguage.EN -> "Maintenance schedule: $title"
                AppLanguage.FA -> "تنظیم برنامه سرویس: $title"
            },
            onDismiss = { editingItemId = null },
            confirmLabel = saveLabel,
            dismissLabel = strings.cancelPreview,
            confirmEnabled = canSaveSchedule,
            onConfirm = {
                onUpdateItem(
                    target.copy(
                        intervalKm = NumeralFormatter.parseInputInt(intervalKmText)?.takeIf { it > 0 },
                        intervalDays = NumeralFormatter.parseInputInt(intervalDaysText)?.takeIf { it > 0 },
                        notes = notesText.trim()
                    )
                )
                editingItemId = null
            }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = intervalKmText,
                    onValueChange = { intervalKmText = it.filter(Char::isDigit) },
                    modifier = Modifier.weight(1f).testTag("maintenance_edit_interval_km"),
                    label = { Text(when (lang) { AppLanguage.AR -> "الفاصل (كم)"; AppLanguage.EN -> "Interval (km)"; AppLanguage.FA -> "بازه (کیلومتر)" }, maxLines = 1) },
                    singleLine = true,
                    isError = !intervalKmValid,
                    textStyle = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = intervalDaysText,
                    onValueChange = { intervalDaysText = it.filter(Char::isDigit) },
                    modifier = Modifier.weight(1f).testTag("maintenance_edit_interval_days"),
                    label = { Text(when (lang) { AppLanguage.AR -> "الفاصل (أيام)"; AppLanguage.EN -> "Interval (days)"; AppLanguage.FA -> "بازه (روز)" }, maxLines = 1) },
                    singleLine = true,
                    isError = !intervalDaysValid,
                    textStyle = MaterialTheme.typography.bodySmall
                )
            }
            if (hasSavedIntervals && bothIntervalsBlank && !confirmClearIntervals) {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "لا يمكن حفظ جدول بلا فواصل؛ استخدم «مسح الفواصل» لتأكيد تعطيله."
                        AppLanguage.EN -> "A schedule needs at least one interval. Use Clear intervals to confirm disabling it."
                        AppLanguage.FA -> "برنامه بدون بازه ذخیره نمی‌شود؛ برای غیرفعال‌سازی، پاک کردن بازه‌ها را تأیید کنید."
                    },
                    modifier = Modifier.testTag("maintenance_edit_empty_guard"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                when (lang) {
                    AppLanguage.AR -> "إعداد الفواصل لا يسجّل صيانة منفذة؛ استخدم «تسجيل» لإضافة خدمة تمت فعلاً."
                    AppLanguage.EN -> "Setting intervals does not log completed work; use Record for a service that was actually performed."
                    AppLanguage.FA -> "تنظیم بازه‌ها به معنی ثبت سرویس انجام‌شده نیست؛ برای سرویس واقعی از «ثبت» استفاده کنید."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            OutlinedTextField(
                value = notesText,
                onValueChange = { notesText = it.take(1000) },
                modifier = Modifier.fillMaxWidth().testTag("maintenance_edit_notes"),
                label = { Text(when (lang) { AppLanguage.AR -> "ملاحظات عامة"; AppLanguage.EN -> "General notes"; AppLanguage.FA -> "یادداشت عمومی" }) },
                minLines = 1,
                maxLines = 2,
                textStyle = MaterialTheme.typography.bodySmall
            )
            if (hasSavedIntervals) {
                if (confirmClearIntervals) {
                    Text(
                        when (lang) {
                            AppLanguage.AR -> "سيتم مسح فواصل التنبيه فقط، مع الاحتفاظ بسجل الصيانة والملاحظات."
                            AppLanguage.EN -> "Only reminder intervals will be cleared. Service history and notes will be kept."
                            AppLanguage.FA -> "فقط بازه‌های یادآوری پاک می‌شوند؛ سابقه سرویس و یادداشت‌ها باقی می‌مانند."
                        },
                        modifier = Modifier.testTag("maintenance_edit_clear_warning"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { confirmClearIntervals = false },
                            modifier = Modifier.testTag("maintenance_edit_clear_cancel"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            interactionSource = rememberTouchFeedbackInteractionSource()
                        ) {
                            Text(when (lang) {
                                AppLanguage.AR -> "إلغاء"
                                AppLanguage.EN -> "Cancel"
                                AppLanguage.FA -> "انصراف"
                            })
                        }
                        TextButton(
                            onClick = {
                                onUpdateItem(target.copy(
                                    intervalKm = null,
                                    intervalDays = null,
                                    notes = notesText.trim()
                                ))
                                editingItemId = null
                            },
                            modifier = Modifier.testTag("maintenance_edit_clear_confirm"),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            interactionSource = rememberTouchFeedbackInteractionSource()
                        ) {
                            Text(when (lang) {
                                AppLanguage.AR -> "تأكيد المسح"
                                AppLanguage.EN -> "Confirm clear"
                                AppLanguage.FA -> "تأیید پاک‌سازی"
                            })
                        }
                    }
                } else {
                    TextButton(
                        onClick = { confirmClearIntervals = true },
                        modifier = Modifier.align(Alignment.End)
                            .testTag("maintenance_edit_clear_schedule"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        interactionSource = rememberTouchFeedbackInteractionSource()
                    ) {
                        Text(when (lang) {
                            AppLanguage.AR -> "مسح الفواصل"
                            AppLanguage.EN -> "Clear intervals"
                            AppLanguage.FA -> "پاک کردن بازه‌ها"
                        })
                    }
                }
            }
        }
    }

    serviceItem?.let { target ->
        val editingEntry = editingHistoryEntry
        val title = target.customTitle.ifBlank { strings.maintNames[target.titleKey] ?: target.titleKey }
        val parsedServiceDateMs = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
                .parse(NumeralFormatter.normalizeInputDigits(serviceDateText.trim()))?.time
        }.getOrNull()
        val serviceDateValid = parsedServiceDateMs != null &&
            parsedServiceDateMs > 0L &&
            parsedServiceDateMs <= System.currentTimeMillis()
        val odometerValid = serviceOdoText.isBlank() ||
            (NumeralFormatter.parseInputDouble(serviceOdoText)?.let { it.isFinite() && it >= 0.0 } == true)
        val costValid = serviceCostText.isBlank() ||
            (NumeralFormatter.parseInputDouble(serviceCostText)?.let { it.isFinite() && it >= 0.0 } == true)
        val intervalKmValid = serviceIntervalKmText.isBlank() ||
            (NumeralFormatter.parseInputInt(serviceIntervalKmText)?.let { it > 0 } == true)
        val intervalDaysValid = serviceIntervalDaysText.isBlank() ||
            (NumeralFormatter.parseInputInt(serviceIntervalDaysText)?.let { it > 0 } == true)
        MaintenanceFormDialog(
            title = when {
                editingEntry != null -> when (lang) {
                    AppLanguage.AR -> "تعديل سجل الصيانة: $title"
                    AppLanguage.EN -> "Edit service record: $title"
                    AppLanguage.FA -> "ویرایش سابقه سرویس: $title"
                }
                else -> when (lang) {
                    AppLanguage.AR -> "تسجيل صيانة: $title"
                    AppLanguage.EN -> "Record service: $title"
                    AppLanguage.FA -> "ثبت سرویس: $title"
                }
            },
            onDismiss = {
                serviceItemId = null
                editingHistoryEntryId = null
            },
            confirmLabel = when (lang) {
                AppLanguage.AR -> if (editingEntry != null) "حفظ التعديلات" else "حفظ السجل"
                AppLanguage.EN -> if (editingEntry != null) "Save changes" else "Save record"
                AppLanguage.FA -> if (editingEntry != null) "ذخیره تغییرات" else "ذخیره"
            },
            dismissLabel = strings.cancelPreview,
            confirmEnabled = serviceDateValid && odometerValid && costValid &&
                (editingEntry != null || (intervalKmValid && intervalDaysValid)),
            onConfirm = {
                val savedDate = parsedServiceDateMs ?: System.currentTimeMillis()
                if (editingEntry != null) {
                    onUpdateServiceRecord(
                        editingEntry.id,
                        savedDate,
                        NumeralFormatter.parseInputDouble(serviceOdoText),
                        NumeralFormatter.parseInputDouble(serviceCostText),
                        serviceWorkshopText,
                        serviceNotesText
                    )
                } else {
                    onRecordService(
                        target.copy(
                            intervalKm = NumeralFormatter.parseInputInt(serviceIntervalKmText)?.takeIf { it > 0 },
                            intervalDays = NumeralFormatter.parseInputInt(serviceIntervalDaysText)?.takeIf { it > 0 }
                        ),
                        savedDate,
                        NumeralFormatter.parseInputDouble(serviceOdoText),
                        NumeralFormatter.parseInputDouble(serviceCostText),
                        serviceWorkshopText,
                        serviceNotesText
                    )
                }
                serviceItemId = null
                editingHistoryEntryId = null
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
                    onValueChange = { serviceOdoText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '\u066B' || ch == '\u066C' } },
                    modifier = Modifier.weight(1f).testTag("maintenance_service_odo"),
                    label = { Text(when (lang) {
                        AppLanguage.AR -> "العداد كم (اختياري)"
                        AppLanguage.EN -> "Odometer (optional)"
                        AppLanguage.FA -> "کیلومتر (اختیاری)"
                    }, maxLines = 1) },
                    singleLine = true,
                    isError = !odometerValid,
                    textStyle = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = serviceCostText,
                    onValueChange = { serviceCostText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == '\u066B' || ch == '\u066C' } },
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
            if (editingEntry == null) {
                Text(
                    when (lang) {
                        AppLanguage.AR -> "جدول الصيانة القادمة"
                        AppLanguage.EN -> "Next service schedule"
                        AppLanguage.FA -> "برنامه سرویس بعدی"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = serviceIntervalKmText,
                        onValueChange = { serviceIntervalKmText = it.filter(Char::isDigit) },
                        modifier = Modifier.weight(1f).testTag("maintenance_service_interval_km"),
                        label = { Text(when (lang) {
                            AppLanguage.AR -> "كل كم؟"
                            AppLanguage.EN -> "Every km"
                            AppLanguage.FA -> "هر چند کیلومتر؟"
                        }, maxLines = 1) },
                        singleLine = true,
                        isError = !intervalKmValid,
                        textStyle = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = serviceIntervalDaysText,
                        onValueChange = { serviceIntervalDaysText = it.filter(Char::isDigit) },
                        modifier = Modifier.weight(1f).testTag("maintenance_service_interval_days"),
                        label = { Text(when (lang) {
                            AppLanguage.AR -> "كل كم يوم؟"
                            AppLanguage.EN -> "Interval (days)"
                            AppLanguage.FA -> "هر چند روز؟"
                        }, maxLines = 1) },
                        singleLine = true,
                        isError = !intervalDaysValid,
                        textStyle = MaterialTheme.typography.bodySmall
                    )
                }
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
                    onValueChange = { serviceNotesText = it.take(1000) },
                    modifier = Modifier.weight(1f).testTag("maintenance_service_notes"),
                    label = { Text(when (lang) {
                        AppLanguage.AR -> "الأعمال والقطع المستبدلة / ملاحظات"
                        AppLanguage.EN -> "Work, replaced parts / notes"
                        AppLanguage.FA -> "کارهای انجام‌شده / قطعات تعویضی"
                    }, maxLines = 1) },
                    minLines = 1,
                    maxLines = 3,
                    textStyle = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    historyItem?.let { target ->
        val title = target.customTitle.ifBlank { strings.maintNames[target.titleKey] ?: target.titleKey }
        val entries = history.filter { it.maintenanceItemId == target.id }
        AlertDialog(
            onDismissRequest = { historyItemId = null },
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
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
                                        CockpitInlineDataRow(
                                            items = details,
                                            modifier = Modifier.fillMaxWidth(),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            separatorHeight = 10.dp,
                                            itemGap = 5.dp
                                        )
                                    }
                                    if (entry.notes.isNotBlank()) {
                                        Text(entry.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        historyItemId = null
                                        serviceItemId = target.id
                                        editingHistoryEntryId = entry.id
                                        serviceDateText = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(entry.servicedAtMs))
                                        serviceOdoText = entry.odometerKm?.toString() ?: ""
                                        serviceCostText = entry.cost?.toString() ?: ""
                                        serviceWorkshopText = entry.workshop
                                        serviceNotesText = entry.notes
                                    },
                                    modifier = Modifier.size(34.dp).testTag("maintenance_history_edit_${entry.id}"),
                                interactionSource = rememberTouchFeedbackInteractionSource()) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = when (lang) {
                                            AppLanguage.AR -> "تعديل هذه العملية"
                                            AppLanguage.EN -> "Edit this service record"
                                            AppLanguage.FA -> "ویرایش این سابقه"
                                        },
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { historyItemId = null }, interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.cancelPreview) }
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
                (customIntervalKmText.isBlank() || (NumeralFormatter.parseInputInt(customIntervalKmText) ?: 0) > 0) &&
                (customIntervalDaysText.isBlank() || (NumeralFormatter.parseInputInt(customIntervalDaysText) ?: 0) > 0),
            onConfirm = {
                onAddCustomItem(
                    customTitleText.trim(),
                    NumeralFormatter.parseInputInt(customIntervalKmText),
                    NumeralFormatter.parseInputInt(customIntervalDaysText)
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
    CockpitImeAwareDialog(onDismissRequest = onDismiss) {
        val tightImeViewport = maxHeight < 230.dp
        val dialogMaxHeight = (maxHeight - if (tightImeViewport) 4.dp else 20.dp).coerceAtLeast(1.dp)
        val formScrollState = rememberScrollState()
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (tightImeViewport) 0.96f else 0.94f)
                .widthIn(max = 560.dp)
                .heightIn(max = dialogMaxHeight)
                .testTag("maintenance_form_dialog"),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 16.dp
        ) {
            // Keep one composition tree while the IME changes the available height.
            // Reparenting a focused TextField between compact and regular branches drops focus,
            // which immediately hides the keyboard and restores the old viewport.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = dialogMaxHeight)
                    .fillMaxHeight()
                    .verticalScroll(formScrollState)
                    .padding(if (tightImeViewport) 10.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (tightImeViewport) 7.dp else 9.dp)
            ) {
                Text(
                    title,
                    style = if (tightImeViewport) MaterialTheme.typography.titleSmall
                        else MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = if (tightImeViewport) 1 else 2,
                    overflow = TextOverflow.Ellipsis
                )
                content()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(
                            horizontal = 12.dp,
                            vertical = if (tightImeViewport) 4.dp else 5.dp
                        ),
                        interactionSource = rememberTouchFeedbackInteractionSource()
                    ) { Text(dismissLabel) }
                    Button(
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        contentPadding = PaddingValues(
                            horizontal = if (tightImeViewport) 14.dp else 15.dp,
                            vertical = if (tightImeViewport) 4.dp else 5.dp
                        ),
                        interactionSource = rememberTouchFeedbackInteractionSource()
                    ) { Text(confirmLabel, maxLines = 1) }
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
    fieldTag: String,
    modifier: Modifier = Modifier
) {
    val metrics = LocalCockpitMetrics.current
    val fieldHeight = if (metrics.isCompactHeadUnit) 36.dp else 42.dp
    Box(
        modifier = modifier
            .height(fieldHeight)
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), MaterialTheme.shapes.small)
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
            modifier = Modifier.fillMaxWidth().testTag(fieldTag)
        )
    }
}

