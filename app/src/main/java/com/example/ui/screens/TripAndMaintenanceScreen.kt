package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.Composable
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
import com.example.data.FuelLogEntity
import com.example.data.FuelAnalyticsCalculator
import com.example.data.FuelConsumptionReading
import com.example.data.MaintenanceEntity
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

@Composable
fun TripAndMaintenanceScreen(
    vehicleState: VehicleState,
    liveTrip: LiveTripMetrics,
    tripHistory: List<TripEntity>,
    tpmsHistory: List<TpmsHistoryEntity>,
    fuelLogs: List<FuelLogEntity>,
    maintenanceItems: List<MaintenanceEntity>,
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
    onMarkServiced: (MaintenanceEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Trips, 1=Fuel, 2=Maintenance, 3=TPMS history
    val metrics = LocalCockpitMetrics.current

    val currentOdoKm = when (settings.odometerPreference) {
        OdometerPreference.BCM_ONLY -> vehicleState.odometerBcmKm.value
        OdometerPreference.ICM_ONLY -> vehicleState.odometerIcmKm.value
        OdometerPreference.AUTO_ICM_FIRST -> vehicleState.odometerIcmKm.value ?: vehicleState.odometerBcmKm.value
    }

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
                    settings = settings,
                    strings = strings,
                    onUpdateItem = onUpdateMaintenance,
                    onMarkServiced = onMarkServiced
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
                                    text = "${strings.tripIgnitionTime}: ${NumeralFormatter.formatDuration(trip.ignitionDurationSec, settings.numeralStyle)} | ${strings.tripEngineTime}: ${NumeralFormatter.formatDuration(trip.engineRunningDurationSec, settings.numeralStyle)}",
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
    var litersText by remember { mutableStateOf("") }
    var costText by remember { mutableStateOf("") }
    var odoText by remember(currentOdoKm) {
        mutableStateOf(currentOdoKm?.let { String.format(Locale.US, "%.0f", it) } ?: "")
    }
    var fullTank by remember { mutableStateOf(false) }
    var fuelFormError by remember { mutableStateOf<String?>(null) }
    var noteText by remember { mutableStateOf("") }
    var selectedPeriod by remember { mutableIntStateOf(0) }
    var pendingFuelDeleteId by remember { mutableStateOf<Long?>(null) }

    val periodDays = when (selectedPeriod) {
        0 -> 30
        1 -> 90
        else -> null
    }
    val analytics = remember(fuelLogs, selectedPeriod) {
        FuelAnalyticsCalculator.summarize(fuelLogs, periodDays)
    }

    val litersLabel = when (lang) { AppLanguage.AR -> "اللتر"; AppLanguage.EN -> "Liters"; AppLanguage.FA -> "لیتر" }
    val odoLabel = when (lang) { AppLanguage.AR -> "العداد (كم)"; AppLanguage.EN -> "ODO km"; AppLanguage.FA -> "کیلومتر" }
    val costLabel = when (lang) { AppLanguage.AR -> "التكلفة"; AppLanguage.EN -> "Cost"; AppLanguage.FA -> "هزینه" }
    val noteLabel = when (lang) { AppLanguage.AR -> "ملاحظة"; AppLanguage.EN -> "Note"; AppLanguage.FA -> "یادداشت" }
    val fullLabel = when (lang) { AppLanguage.AR -> "وصل الخزان إلى الامتلاء"; AppLanguage.EN -> "Filled to full"; AppLanguage.FA -> "باک کاملاً پر شد" }
    val partialLabel = when (lang) { AppLanguage.AR -> "تعبئة جزئية"; AppLanguage.EN -> "Partial refill"; AppLanguage.FA -> "سوخت‌گیری جزئی" }
    val toggleFillTypeDescription = when (lang) { AppLanguage.AR -> "تغيير تصنيف التعبئة بين كاملة وجزئية"; AppLanguage.EN -> "Toggle between full and partial refill"; AppLanguage.FA -> "تغییر نوع سوخت‌گیری بین کامل و جزئی" }
    val measuredAvgLabel = when (lang) { AppLanguage.AR -> "استهلاك مقاس (لتر/100 كم)"; AppLanguage.EN -> "Measured (L/100 km)"; AppLanguage.FA -> "مصرف اندازه‌گیری‌شده" }
    val estimatedAvgLabel = when (lang) { AppLanguage.AR -> "استهلاك تقديري (لتر/100 كم)"; AppLanguage.EN -> "Estimated (L/100 km)"; AppLanguage.FA -> "مصرف تخمینی" }
    val trendTitle = when (lang) { AppLanguage.AR -> "اتجاه الاستهلاك بمرور الوقت"; AppLanguage.EN -> "Consumption trend"; AppLanguage.FA -> "روند مصرف در گذر زمان" }
    val trendIncreaseLabel = when (lang) { AppLanguage.AR -> "ارتفاع ملحوظ عن متوسط القراءات السابقة؛ راقب القراءة التالية وقارن ظروف القيادة."; AppLanguage.EN -> "Noticeable rise versus previous readings. Confirm with the next reading and compare driving conditions."; AppLanguage.FA -> "افزایش محسوس نسبت به میانگین قبلی؛ در ثبت بعدی و شرایط رانندگی بررسی کنید." }
    val trendNeedsData = when (lang) { AppLanguage.AR -> "تظهر المقارنة بعد توفر قراءتين على الأقل."; AppLanguage.EN -> "A trend appears after at least two readings."; AppLanguage.FA -> "پس از ثبت حداقل دو اندازه‌گیری، روند نمایش داده می‌شود." }
    val saveLabel = when (lang) { AppLanguage.AR -> "حفظ"; AppLanguage.EN -> "Save"; AppLanguage.FA -> "ذخیره" }
    val analyticsTitle = when (lang) {
        AppLanguage.AR -> "إحصائيات الوقود وتكلفة الاستخدام"
        AppLanguage.EN -> "Fuel & Running Cost"
        AppLanguage.FA -> "آمار سوخت و هزینه استفاده"
    }
    val totalCostLabel = when (lang) { AppLanguage.AR -> "إجمالي التكلفة"; AppLanguage.EN -> "Total cost"; AppLanguage.FA -> "هزینه کل" }
    val totalLitersLabel = when (lang) { AppLanguage.AR -> "إجمالي اللترات"; AppLanguage.EN -> "Fuel volume"; AppLanguage.FA -> "مجموع لیتر" }
    val avgLabel = when (lang) {
        AppLanguage.AR -> "الاستهلاك (لتر/100 كم)"
        AppLanguage.EN -> "Consumption L/100km"
        AppLanguage.FA -> "مصرف (لیتر/۱۰۰کم)"
    }
    val costPerKmLabel = when (lang) { AppLanguage.AR -> "تكلفة الكيلومتر"; AppLanguage.EN -> "Cost per km"; AppLanguage.FA -> "هزینه هر کیلومتر" }
    val range30 = when (lang) { AppLanguage.AR -> "30 يوماً"; AppLanguage.EN -> "30 days"; AppLanguage.FA -> "۳۰ روز" }
    val range90 = when (lang) { AppLanguage.AR -> "90 يوماً"; AppLanguage.EN -> "90 days"; AppLanguage.FA -> "۹۰ روز" }
    val rangeAll = when (lang) { AppLanguage.AR -> "الكل"; AppLanguage.EN -> "All"; AppLanguage.FA -> "همه" }
    val historyTitle = when (lang) { AppLanguage.AR -> "سجل التعبئة"; AppLanguage.EN -> "Refill history"; AppLanguage.FA -> "تاریخچه سوخت‌گیری" }
    val noAnalytics = when (lang) {
        AppLanguage.AR -> "أضف سجلات التعبئة لتظهر إحصائيات الاستهلاك والتكلفة"
        AppLanguage.EN -> "Add refills to build your fuel and cost statistics"
        AppLanguage.FA -> "برای نمایش آمار، سوخت‌گیری‌ها را ثبت کنید"
    }
    val unavailableValue = "—"

    fun formatValue(value: Double?, suffix: String = ""): String =
        value?.let { NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f", it), settings.numeralStyle) + suffix }
            ?: unavailableValue

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        CockpitGlassCard(
            modifier = Modifier.weight(0.98f).fillMaxHeight(),
            contentPadding = metrics.cardPadding
        ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (metrics.isCompactHeadUnit) 5.dp else 7.dp)
            ) {
                CockpitSectionHeader(title = strings.addFuelLog, badge = "41 L")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactFuelField(value = litersText, onValueChange = { litersText = it }, hint = litersLabel, modifier = Modifier.weight(1f))
                    CompactFuelField(value = odoText, onValueChange = { odoText = it }, hint = odoLabel, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CompactFuelField(value = costText, onValueChange = { costText = it }, hint = costLabel, modifier = Modifier.weight(1f))
                    CompactFuelField(value = noteText, onValueChange = { noteText = it }, hint = noteLabel, modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = fullTank, onCheckedChange = { fullTank = it; fuelFormError = null })
                        Text(fullLabel, maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val l = litersText.toDoubleOrNull()
                            val o = odoText.toDoubleOrNull()
                            val cost = costText.toDoubleOrNull()
                            val lastOdo = fuelLogs.maxByOrNull { it.timestampMs }?.odometerKm
                            val error = when {
                                l == null || !l.isFinite() || l <= 0.0 -> when (lang) { AppLanguage.AR -> "أدخل كمية وقود صحيحة."; AppLanguage.EN -> "Enter a valid fuel quantity."; AppLanguage.FA -> "مقدار سوخت معتبر وارد کنید." }
                                l > 41.0 -> when (lang) { AppLanguage.AR -> "كمية التعبئة الواحدة لا يمكن أن تتجاوز سعة الخزان (41 لتراً)."; AppLanguage.EN -> "One refill cannot exceed the 41 L tank capacity."; AppLanguage.FA -> "مقدار سوخت‌گیری نمی‌تواند از ظرفیت ۴۱ لیتر بیشتر باشد." }
                                o == null || !o.isFinite() || o < 0.0 -> when (lang) { AppLanguage.AR -> "أدخل قراءة عداد صحيحة."; AppLanguage.EN -> "Enter a valid odometer reading."; AppLanguage.FA -> "عدد کیلومتر معتبر وارد کنید." }
                                lastOdo != null && o + 0.5 < lastOdo -> when (lang) { AppLanguage.AR -> "قراءة العداد أقل من آخر سجل وقود؛ تحقق من الرقم."; AppLanguage.EN -> "Odometer is lower than the latest fuel entry. Check it."; AppLanguage.FA -> "عدد کیلومتر از آخرین ثبت سوخت کمتر است؛ بررسی کنید." }
                                costText.isNotBlank() && (cost == null || !cost.isFinite() || cost < 0.0) -> when (lang) { AppLanguage.AR -> "أدخل تكلفة صحيحة أو اترك الحقل فارغاً."; AppLanguage.EN -> "Enter a valid cost or leave it blank."; AppLanguage.FA -> "هزینه معتبر وارد کنید یا خالی بگذارید." }
                                else -> null
                            }
                            if (error != null) {
                                fuelFormError = error
                            } else {
                                onAddFuelLog(l!!, cost, o!!, fullTank, noteText.trim())
                                litersText = ""
                                costText = ""
                                noteText = ""
                                fullTank = false
                                fuelFormError = null
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(40.dp).testTag("save_fuel_log_btn")
                    ) {
                        Icon(Icons.Filled.LocalGasStation, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(saveLabel)
                    }
                }
                fuelFormError?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "سجّل كل تعبئة ولو كانت قليلة. فعّل خيار الامتلاء فقط عندما يصل الوقود إلى الامتلاء فعلاً؛ لا يشترط أن يكون الخزان فارغاً. القياس الأدق يكون بين تعبئتين كاملتين، أما التعبئات الجزئية فقد تعطي تقديراً مشروطاً بتقارب مستوى الوقود في بداية الفترة ونهايتها."
                        AppLanguage.EN -> "Log every refill, even small ones. Mark full only when the tank is actually full; it does not need to be empty first. Full-to-full gives the most accurate result. Partial-refill estimates assume a similar fuel level at the start and end."
                        AppLanguage.FA -> "هر بار سوخت‌گیری، حتی مقدار کم را ثبت کنید. فقط وقتی باک واقعاً پر شد گزینه پر را فعال کنید؛ لازم نیست باک خالی باشد. اندازه‌گیری دقیق‌تر بین دو باک پر انجام می‌شود و برآورد سوخت‌گیری جزئی به مشابه بودن سطح سوخت ابتدا و انتهای بازه وابسته است."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        CockpitGlassCard(
            modifier = Modifier.weight(1.02f).fillMaxHeight(),
            contentPadding = metrics.cardPadding
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                CockpitSectionHeader(title = analyticsTitle, badge = "${analytics.entryCount}")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    CockpitSegmentedTab(label = range30, selected = selectedPeriod == 0, onClick = { selectedPeriod = 0 }, modifier = Modifier.weight(1f))
                    CockpitSegmentedTab(label = range90, selected = selectedPeriod == 1, onClick = { selectedPeriod = 1 }, modifier = Modifier.weight(1f))
                    CockpitSegmentedTab(label = rangeAll, selected = selectedPeriod == 2, onClick = { selectedPeriod = 2 }, modifier = Modifier.weight(0.75f))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    FuelAnalyticsMetric(
                        label = totalCostLabel,
                        value = analytics.totalCost?.let { NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", it), settings.numeralStyle) } ?: unavailableValue,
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    FuelAnalyticsMetric(
                        label = when {
                            analytics.measuredConsumptionLPer100Km != null -> measuredAvgLabel
                            analytics.estimatedConsumptionLPer100Km != null -> estimatedAvgLabel
                            else -> avgLabel
                        },
                        value = analytics.averageConsumptionLPer100Km?.let { NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f", it), settings.numeralStyle) } ?: unavailableValue,
                        tag = "fuel_analytics_avg_consumption",
                        modifier = Modifier.weight(1f)
                    )
                    FuelAnalyticsMetric(
                        label = costPerKmLabel,
                        value = analytics.costPerKm?.let { NumeralFormatter.formatDigits(String.format(Locale.US, "%.2f", it), settings.numeralStyle) } ?: unavailableValue,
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
                            analytics.measuredConsumptionLPer100Km != null -> when (lang) { AppLanguage.AR -> "مقاس"; AppLanguage.EN -> "Measured"; AppLanguage.FA -> "اندازه‌گیری" }
                            analytics.estimatedConsumptionLPer100Km != null -> when (lang) { AppLanguage.AR -> "تقديري"; AppLanguage.EN -> "Estimated"; AppLanguage.FA -> "تخمینی" }
                            else -> null
                        }
                    )
                    analytics.consumptionTrend.lastOrNull()?.let { latest ->
                        Text(
                            text = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f", latest.consumptionLPer100Km), settings.numeralStyle),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (analytics.consumptionIncreaseDetected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (analytics.consumptionTrend.isNotEmpty()) {
                    FuelConsumptionTrendChart(
                        readings = analytics.consumptionTrend,
                        increaseDetected = analytics.consumptionIncreaseDetected,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    )
                } else {
                    Text(trendNeedsData, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (analytics.consumptionIncreaseDetected) {
                    Text(trendIncreaseLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                if (analytics.entryCount == 0) {
                    Text(noAnalytics, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    CockpitSectionHeader(title = historyTitle, badge = "${fuelLogs.size}")
                    Text(
                        text = when (lang) { AppLanguage.AR -> "الأحدث أولاً"; AppLanguage.EN -> "Newest first"; AppLanguage.FA -> "جدیدترین" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (fuelLogs.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(strings.unavailable, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(fuelLogs.sortedByDescending { it.timestampMs }, key = { it.id }) { log ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f L", log.liters), settings.numeralStyle)} @ ${NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f km", log.odometerKm), settings.numeralStyle)}",
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = (log.cost?.let { NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", it), settings.numeralStyle) } ?: unavailableValue) +
                                            " • " + NumeralFormatter.formatDate(log.timestampMs, settings.calendarType, settings.language, settings.numeralStyle) +
                                            " • " + (if (log.fullTank) fullLabel else partialLabel) +
                                            (if (log.note.isNotBlank()) " • ${log.note}" else ""),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onUpdateFuelLogFullTank(log.id, !log.fullTank) },
                                    modifier = Modifier.size(36.dp).testTag("fuel_log_type_toggle_${log.id}")
                                ) {
                                    Icon(
                                        imageVector = if (log.fullTank) Icons.Filled.CheckCircle else Icons.Filled.LocalGasStation,
                                        contentDescription = toggleFillTypeDescription,
                                        tint = if (log.fullTank) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                IconButton(onClick = { pendingFuelDeleteId = log.id }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Filled.Delete, contentDescription = strings.uninstallLabel, modifier = Modifier.size(17.dp))
                                }
                            }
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
                Text(when (lang) {
                    AppLanguage.AR -> "حذف سجل التعبئة؟"
                    AppLanguage.EN -> "Delete fuel entry?"
                    AppLanguage.FA -> "حذف ثبت سوخت‌گیری؟"
                })
            },
            text = {
                Text(when (lang) {
                    AppLanguage.AR -> "سيُحذف هذا السجل من الإحصائيات نهائياً."
                    AppLanguage.EN -> "This entry will be permanently removed from your statistics."
                    AppLanguage.FA -> "این ثبت برای همیشه از آمار شما حذف می‌شود."
                })
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteFuelLog(logId)
                    pendingFuelDeleteId = null
                }) {
                    Text(when (lang) { AppLanguage.AR -> "حذف"; AppLanguage.EN -> "Delete"; AppLanguage.FA -> "حذف" })
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFuelDeleteId = null }) { Text(strings.cancelPreview) }
            }
        )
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
    settings: LauncherSettings,
    strings: CockpitStrings,
    onUpdateItem: (MaintenanceEntity) -> Unit,
    onMarkServiced: (MaintenanceEntity) -> Unit
) {
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    var editingItem by remember { mutableStateOf<MaintenanceEntity?>(null) }

    val scheduleStatuses = remember(items, currentOdoKm) {
        val nowMs = System.currentTimeMillis()
        items.associate { item ->
            item.id to MaintenanceSchedulePolicy.evaluate(item, currentOdoKm, nowMs)
        }
    }
    val dueCount = scheduleStatuses.values.count { it.isDueSoon }
    val noFactoryRemindersMsg = when (lang) {
        AppLanguage.AR -> "لا توجد مفاتيح تذكير مصنعية مفعّلة في إعدادات النظام"
        AppLanguage.EN -> "No ZhongHong factory reminder keys populated in Settings.System."
        AppLanguage.FA -> "هیچ یادآور کارخانه‌ای در تنظیمات سیستم ثبت نشده است."
    }
    val editLabel = when (lang) { AppLanguage.AR -> "تعديل"; AppLanguage.EN -> "Edit"; AppLanguage.FA -> "ویرایش" }
    val saveLabel = when (lang) { AppLanguage.AR -> "حفظ"; AppLanguage.EN -> "Save"; AppLanguage.FA -> "ذخیره" }

    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            CockpitGlassCard(contentPadding = metrics.cardPadding) {
                CockpitSectionHeader(
                    title = strings.factoryRemindersTitle,
                    badge = "${factoryReminders.size}",
                    badgeColor = CockpitColors.StatusInfo
                )
                Spacer(Modifier.height(4.dp))
                if (factoryReminders.isEmpty()) {
                    Text(noFactoryRemindersMsg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    factoryReminders.forEach { r ->
                        val title = strings.maintNames[r.labelKey] ?: r.labelKey
                        val remStr = r.remainingKm?.let {
                            when (lang) {
                                AppLanguage.AR -> "متبقي $it كم"
                                AppLanguage.EN -> "$it km remaining"
                                AppLanguage.FA -> "$it کم مانده"
                            }
                        } ?: strings.unavailable
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(title, fontWeight = FontWeight.Medium)
                            Text("${r.targetIntervalKm} km • $remStr", color = CockpitColors.StatusInfo)
                        }
                    }
                }
            }
        }

        item {
            val dueLabel = when (lang) {
                AppLanguage.AR -> "تنبيه"
                AppLanguage.EN -> "alerts"
                AppLanguage.FA -> "هشدار"
            }
            CockpitSectionHeader(
                title = strings.maintenanceTitle,
                badge = "$dueCount $dueLabel",
                badgeColor = if (dueCount > 0) CockpitColors.StatusWarning else CockpitColors.StatusGood,
                modifier = Modifier.testTag("maintenance_schedule_header")
            )
        }

        items(items, key = { it.id }) { item ->
            val title = item.customTitle.ifBlank { strings.maintNames[item.titleKey] ?: item.titleKey }
            val schedule = scheduleStatuses[item.id] ?: MaintenanceSchedulePolicy.evaluate(item, currentOdoKm)
            val kmRemaining = schedule.kmRemaining
            val daysRemaining = schedule.daysRemaining
            val statusColor = when {
                schedule.isOverdue -> CockpitColors.StatusCritical
                schedule.isDueSoon -> CockpitColors.StatusWarning
                schedule.hasKnownSchedule -> CockpitColors.StatusGood
                else -> CockpitColors.StatusMuted
            }

            CockpitGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { editingItem = item },
                accentColor = if (schedule.isDueSoon) statusColor else null,
                contentPadding = 10.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${item.sortOrder}. $title", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val lastServiceDate = item.lastServiceDateMs?.let {
                            NumeralFormatter.formatDate(it, settings.calendarType, settings.language, settings.numeralStyle)
                        }
                        val subtitle = when (lang) {
                            AppLanguage.AR -> buildList {
                                if (item.intervalKm != null) add("كل ${item.intervalKm} كم")
                                if (item.intervalDays != null) add("كل ${item.intervalDays} يوم")
                                if (item.intervalKm == null && item.intervalDays == null) add("انقر لضبط جدول الصيانة")
                                item.lastServiceOdoKm?.let { add("آخر عداد: ${it.toInt()} كم") }
                                lastServiceDate?.let { add("آخر تاريخ: $it") }
                                kmRemaining?.let { add(if (it <= 0) "متأخر: ${kotlin.math.abs(it)} كم" else "متبقي: $it كم") }
                                daysRemaining?.let { add(if (it <= 0) "متأخر: ${kotlin.math.abs(it)} يوم" else "متبقي: $it يوم") }
                            }.joinToString(" • ")
                            AppLanguage.EN -> buildList {
                                if (item.intervalKm != null) add("Every ${item.intervalKm} km")
                                if (item.intervalDays != null) add("Every ${item.intervalDays} days")
                                if (item.intervalKm == null && item.intervalDays == null) add("Tap to configure schedule")
                                item.lastServiceOdoKm?.let { add("Last ODO: ${it.toInt()} km") }
                                lastServiceDate?.let { add("Last date: $it") }
                                kmRemaining?.let { add(if (it <= 0) "Overdue: ${kotlin.math.abs(it)} km" else "$it km left") }
                                daysRemaining?.let { add(if (it <= 0) "Overdue: ${kotlin.math.abs(it)} days" else "$it days left") }
                            }.joinToString(" • ")
                            AppLanguage.FA -> buildList {
                                if (item.intervalKm != null) add("هر ${item.intervalKm} کیلومتر")
                                if (item.intervalDays != null) add("هر ${item.intervalDays} روز")
                                if (item.intervalKm == null && item.intervalDays == null) add("برای تنظیم برنامه ضربه بزنید")
                                item.lastServiceOdoKm?.let { add("آخرین کیلومتر: ${it.toInt()}") }
                                lastServiceDate?.let { add("آخرین تاریخ: $it") }
                                kmRemaining?.let { add(if (it <= 0) "${kotlin.math.abs(it)} کیلومتر عقب‌افتاده" else "$it کیلومتر مانده") }
                                daysRemaining?.let { add(if (it <= 0) "${kotlin.math.abs(it)} روز عقب‌افتاده" else "$it روز مانده") }
                            }.joinToString(" • ")
                        }
                        Text(subtitle, style = MaterialTheme.typography.labelMedium, color = statusColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { editingItem = item }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) { Text(editLabel) }
                        Button(onClick = { onMarkServiced(item) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Icon(Icons.Filled.CheckCircle, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.markServiced, maxLines = 1)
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

        AlertDialog(
            onDismissRequest = { editingItem = null },
            title = { Text(title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = intervalKmText,
                        onValueChange = { intervalKmText = it },
                        label = {
                            Text(when (lang) { AppLanguage.AR -> "الفاصل (كم)"; AppLanguage.EN -> "Interval (km)"; AppLanguage.FA -> "بازه (کیلومتر)" })
                        },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = intervalDaysText,
                        onValueChange = { intervalDaysText = it },
                        label = {
                            Text(when (lang) { AppLanguage.AR -> "الفاصل (أيام)"; AppLanguage.EN -> "Interval (days)"; AppLanguage.FA -> "بازه (روز)" })
                        },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = lastOdoText,
                        onValueChange = { lastOdoText = it },
                        label = {
                            Text(when (lang) { AppLanguage.AR -> "عداد آخر صيانة (كم)"; AppLanguage.EN -> "Last Service ODO (km)"; AppLanguage.FA -> "کیلومتر آخرین سرویس" })
                        },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = {
                            Text(when (lang) { AppLanguage.AR -> "ملاحظات / رقم القطعة"; AppLanguage.EN -> "Notes / Part Number"; AppLanguage.FA -> "یادداشت / کد قطعه" })
                        },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateItem(
                        target.copy(
                            intervalKm = intervalKmText.toIntOrNull(),
                            intervalDays = intervalDaysText.toIntOrNull(),
                            lastServiceOdoKm = lastOdoText.toDoubleOrNull(),
                            notes = notesText.trim()
                        )
                    )
                    editingItem = null
                }) { Text(saveLabel) }
            },
            dismissButton = {
                TextButton(onClick = { editingItem = null }) { Text(strings.cancelPreview) }
            }
        )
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

