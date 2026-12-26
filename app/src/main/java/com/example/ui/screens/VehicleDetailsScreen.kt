package com.example.ui.screens

import com.example.ui.components.CockpitMetricSurface
import com.example.ui.components.CockpitInlineDataRow
import com.example.ui.components.CockpitInlineSeparator
import com.example.ui.components.animateScrollToItemCenteredWhenPossible

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.QuickCockpitApplication
import com.example.NotificationNavigationTarget
import com.example.model.AppLanguage
import com.example.model.DoorOpenState
import com.example.model.EngineRunningState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.PowerMode
import com.example.model.SeatbeltState
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.SpeedUnit
import com.example.model.TpmsWheelState
import com.example.model.VehicleState
import com.example.model.WheelPosition
import com.example.ui.components.CockpitFilterChip
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSecondaryButton
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.QuickSpriteVehicleViewport
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.theme.NumeralFormatter

@Composable
fun VehicleDetailsScreen(
    vehicleState: VehicleState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onOpenFactoryCarSettings: () -> Unit,
    notificationTarget: NotificationNavigationTarget? = null,
    onNotificationTargetConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    val semantic = LocalCockpitSemanticColors.current
    val compact = metrics.isCompactHeadUnit
    val context = LocalContext.current
    val diagnostics = remember(context) {
        (context.applicationContext as? QuickCockpitApplication)?.diagnostics
    }
    var hoodPreviewOpen by remember { mutableStateOf(false) }
    val notificationListState = rememberLazyListState()
    var focusedNotificationTarget by remember { mutableStateOf<NotificationNavigationTarget?>(null) }
    val notificationFocusKey = focusedNotificationTarget?.entityId
    val notificationWheelCodes = remember(focusedNotificationTarget?.subId) {
        focusedNotificationTarget?.subId.orEmpty().split(",").filter { it.isNotBlank() }.toSet()
    }
    LaunchedEffect(notificationTarget?.requestId) {
        val target = notificationTarget ?: return@LaunchedEffect
        focusedNotificationTarget = target
        val sectionIndex = NotificationTargetNavigationPolicy.vehicleDetailsSectionIndex(target.entityId)
        notificationListState.animateScrollToItemCenteredWhenPossible(sectionIndex)
        onNotificationTargetConsumed()
    }

    val onLabel = when (lang) {
        AppLanguage.AR -> "مفعّل"
        AppLanguage.EN -> "ON"
        AppLanguage.FA -> "روشن"
    }
    val offLabel = when (lang) {
        AppLanguage.AR -> "مطفأ"
        AppLanguage.EN -> "OFF"
        AppLanguage.FA -> "خاموش"
    }

    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        // Primary information column: first logical item (right in RTL, left in LTR).
        val canStatus = freshnessStatus(vehicleState.lastCanUpdateMs)
        val canBadge = signalStatusLabel(canStatus, lang)
        val canBadgeColor = signalStatusColor(canStatus)
        LazyColumn(
            modifier = Modifier
                .weight(1.28f)
                .fillMaxHeight()
                .testTag("vehicle_information_list"),
            state = notificationListState,
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            item {
                CockpitGlassCard(
                    modifier = Modifier.fillMaxWidth()
                        .testTag("vehicle_status_card")
                        .then(
                            if (notificationFocusKey in setOf("doors", "seatbelt", "transmission", "handbrake", "remote_key", "speed")) {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
                            } else Modifier
                        ),
                    contentPadding = metrics.cardPadding
                ) {
                    CockpitSectionHeader(
                        title = when (lang) {
                            AppLanguage.AR -> "حالة السيارة"
                            AppLanguage.EN -> "Vehicle Status"
                            AppLanguage.FA -> "وضعیت خودرو"
                        },
                        badge = canBadge,
                        badgeColor = canBadgeColor,
                        titleColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("vehicle_status_header")
                    )
                    Spacer(Modifier.height(6.dp))

                    val pwrLabel = displaySignalValue(
                        vehicleState.powerMode, strings.unavailable, signalStatusLabel(SignalStatus.STALE, lang)
                    ) {
                        when (it) {
                            PowerMode.IGNITION_ON -> strings.ignitionOn
                            PowerMode.ACC -> strings.accOn
                            PowerMode.CRANKING -> strings.cranking
                            PowerMode.OFF -> strings.powerOff
                            PowerMode.UNKNOWN -> strings.unavailable
                        }
                    }
                    val engineLabel = displaySignalValue(
                        vehicleState.engineRunning, strings.unavailable, signalStatusLabel(SignalStatus.STALE, lang)
                    ) {
                        when (it) {
                            EngineRunningState.RUNNING -> strings.engineRunning
                            EngineRunningState.STOPPED -> strings.engineStopped
                            EngineRunningState.UNKNOWN -> strings.engineUnknown
                        }
                    }
                    val gearLabel = displaySignalValue(
                        vehicleState.gear, strings.unavailable, signalStatusLabel(SignalStatus.STALE, lang)
                    ) {
                        when (it) {
                            GearPosition.P -> "P"
                            GearPosition.R -> "R"
                            GearPosition.N -> "N"
                            GearPosition.D -> "D"
                            GearPosition.S -> vehicleState.sportStep?.let { step -> "S$step" } ?: "S"
                            GearPosition.UNKNOWN -> strings.unavailable
                        }
                    }
                    val handbrakeLabel = displaySignalValue(
                        vehicleState.handbrakeEngaged, strings.unavailable, signalStatusLabel(SignalStatus.STALE, lang)
                    ) {
                        when (lang) {
                            AppLanguage.AR -> if (it) "مرفوعة" else "محررة"
                            AppLanguage.EN -> if (it) "Engaged" else "Released"
                            AppLanguage.FA -> if (it) "فعال" else "آزاد"
                        }
                    }
                    val centralLockLabel = displaySignalValue(
                        vehicleState.centralLocked, strings.unavailable, signalStatusLabel(SignalStatus.STALE, lang)
                    ) { if (it) strings.centralLocked else strings.centralUnlocked }
                    val winterLabel = displaySignalValue(
                        vehicleState.winterModeOn, strings.unavailable, signalStatusLabel(SignalStatus.STALE, lang)
                    ) {
                        when (lang) {
                            AppLanguage.AR -> if (it) onLabel else offLabel
                            AppLanguage.EN -> if (it) "On" else "Off"
                            AppLanguage.FA -> if (it) "روشن" else "خاموش"
                        }
                    }
                    val childLockLabel = displaySignalValue(
                        vehicleState.childLockOn, strings.unavailable, signalStatusLabel(SignalStatus.STALE, lang)
                    ) {
                        when (lang) {
                            AppLanguage.AR -> if (it) onLabel else offLabel
                            AppLanguage.EN -> if (it) "On" else "Off"
                            AppLanguage.FA -> if (it) "روشن" else "خاموش"
                        }
                    }
                    val brakePedalLabel = displaySignalValue(
                        vehicleState.brakePedalPressed, strings.unavailable, signalStatusLabel(SignalStatus.STALE, lang)
                    ) {
                        when (lang) {
                            AppLanguage.AR -> if (it) "مضغوطة" else "غير مضغوطة"
                            AppLanguage.EN -> if (it) "Pressed" else "Released"
                            AppLanguage.FA -> if (it) "فشرده" else "رها"
                        }
                    }

                    val speedSignal = vehicleState.speedKmh
                    val speedStatus = if (speedSignal.value == null) SignalStatus.UNAVAILABLE else speedSignal.status
                    val speedValue = if (speedStatus in setOf(SignalStatus.LIVE, SignalStatus.STALE)) {
                        NumeralFormatter.formatSpeed(speedSignal.value, settings.speedUnit, settings.numeralStyle)
                    } else {
                        strings.unavailable
                    }
                    val speedUnitLabel = if (settings.speedUnit == SpeedUnit.MPH) strings.speedUnitMph else strings.speedUnitKmh
                    val speedSourceLabel = when (speedSignal.source) {
                        "CAN" -> "CAN"
                        "GPS" -> "GPS"
                        "SIM" -> "SIM"
                        else -> null
                    }
                    val speedStatusLabel = signalStatusLabel(speedStatus, lang)
                    val speedSupportingItems = listOfNotNull(speedSourceLabel, speedStatusLabel)
                    val speedStatusColor = signalStatusColor(speedStatus)
                    val speedValueColor = when (speedStatus) {
                        SignalStatus.LIVE -> MaterialTheme.colorScheme.primary
                        SignalStatus.STALE -> semantic.warning
                        SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE -> semantic.muted
                    }

                    val useIcmOdometer = vehicleState.odometerIcmKm.value != null &&
                        vehicleState.odometerIcmKm.status in setOf(SignalStatus.LIVE, SignalStatus.STALE)
                    val odometerSignal = if (useIcmOdometer) vehicleState.odometerIcmKm else vehicleState.odometerBcmKm
                    val odometerSource = if (useIcmOdometer) "ICM" else "BCM"
                    val odometerValue = displaySignalValue(
                        odometerSignal, strings.unavailable, signalStatusLabel(SignalStatus.STALE, lang)
                    ) {
                        NumeralFormatter.formatDigits(String.format("%.1f km", it), settings.numeralStyle)
                    }
                    val odometerColor = when (odometerSignal.status) {
                        SignalStatus.STALE -> semantic.warning
                        SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE -> semantic.muted
                        SignalStatus.LIVE -> MaterialTheme.colorScheme.onSurface
                    }

                    val powerColor = when {
                        vehicleState.powerMode.status == SignalStatus.STALE -> semantic.warning
                        vehicleState.powerMode.status == SignalStatus.LIVE &&
                            vehicleState.powerMode.value == PowerMode.IGNITION_ON -> semantic.good
                        vehicleState.powerMode.status == SignalStatus.LIVE &&
                            vehicleState.powerMode.value == PowerMode.OFF -> semantic.muted
                        vehicleState.powerMode.status in setOf(SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE) -> semantic.muted
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    val engineColor = when {
                        vehicleState.engineRunning.status == SignalStatus.STALE -> semantic.warning
                        vehicleState.engineRunning.status == SignalStatus.LIVE &&
                            vehicleState.engineRunning.value == EngineRunningState.RUNNING -> semantic.good
                        vehicleState.engineRunning.status == SignalStatus.LIVE &&
                            vehicleState.engineRunning.value == EngineRunningState.STOPPED -> semantic.muted
                        else -> semantic.muted
                    }
                    val gearColor = when (vehicleState.gear.status) {
                        SignalStatus.LIVE -> MaterialTheme.colorScheme.primary
                        SignalStatus.STALE -> semantic.warning
                        SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE -> semantic.muted
                    }
                    val handbrakeColor = when {
                        vehicleState.handbrakeEngaged.status == SignalStatus.STALE -> semantic.warning
                        vehicleState.handbrakeEngaged.status == SignalStatus.LIVE &&
                            vehicleState.handbrakeEngaged.value == true -> semantic.warning
                        vehicleState.handbrakeEngaged.status == SignalStatus.LIVE &&
                            vehicleState.handbrakeEngaged.value == false -> semantic.good
                        else -> semantic.muted
                    }
                    val centralLockColor = when {
                        vehicleState.centralLocked.status == SignalStatus.STALE -> semantic.warning
                        vehicleState.centralLocked.status == SignalStatus.LIVE &&
                            vehicleState.centralLocked.value == true -> semantic.good
                        else -> semantic.muted
                    }
                    val childLockColor = when {
                        vehicleState.childLockOn.status == SignalStatus.STALE -> semantic.warning
                        vehicleState.childLockOn.status == SignalStatus.LIVE &&
                            vehicleState.childLockOn.value == true -> semantic.good
                        else -> semantic.muted
                    }
                    val winterColor = when {
                        vehicleState.winterModeOn.status == SignalStatus.STALE -> semantic.warning
                        vehicleState.winterModeOn.status == SignalStatus.LIVE &&
                            vehicleState.winterModeOn.value == true -> MaterialTheme.colorScheme.primary
                        else -> semantic.muted
                    }
                    val brakePedalColor = when (vehicleState.brakePedalPressed.status) {
                        SignalStatus.STALE -> semantic.warning
                        SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE -> semantic.muted
                        SignalStatus.LIVE -> MaterialTheme.colorScheme.onSurface
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TelemetryGridTile(
                                label = when (lang) {
                                    AppLanguage.AR -> "السرعة (${speedUnitLabel})"
                                    AppLanguage.EN -> "Speed (${speedUnitLabel})"
                                    AppLanguage.FA -> "سرعت (${speedUnitLabel})"
                                },
                                value = speedValue,
                                valueColor = speedValueColor,
                                supportingContent = {
                                    CockpitInlineDataRow(
                                        items = speedSupportingItems,
                                        modifier = Modifier.fillMaxWidth(),
                                        semanticsTag = "vehicle_status_speed_source",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = speedStatusColor,
                                        separatorHeight = 8.dp,
                                        itemGap = 5.dp
                                    )
                                },
                                emphasized = true,
                                labelTestTag = "vehicle_status_speed_label",
                                valueTestTag = "vehicle_status_speed_value",
                                supportingTestTag = "vehicle_status_speed_source",
                                modifier = Modifier.weight(1f).fillMaxHeight().testTag("vehicle_status_speed_tile")
                            )
                            TelemetryGridTile(
                                label = strings.odometer,
                                value = odometerValue,
                                valueColor = odometerColor,
                                supportingText = odometerSource,
                                supportingColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                useMono = true,
                                valueTestTag = "vehicle_status_odometer_value",
                                modifier = Modifier.weight(1f).fillMaxHeight().testTag("vehicle_status_odometer_tile")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "وضع التشغيل"; AppLanguage.EN -> "Power"; AppLanguage.FA -> "سوئیچ" },
                                value = pwrLabel,
                                valueColor = powerColor,
                                modifier = Modifier.weight(1f).testTag("vehicle_status_power_tile")
                            )
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "المحرك"; AppLanguage.EN -> "Engine"; AppLanguage.FA -> "موتور" },
                                value = engineLabel,
                                valueColor = engineColor,
                                modifier = Modifier.weight(1f).testTag("vehicle_status_engine_tile")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "ناقل الحركة"; AppLanguage.EN -> "Gear"; AppLanguage.FA -> "دنده" },
                                value = gearLabel,
                                valueColor = gearColor,
                                modifier = Modifier.weight(1f).testTag("vehicle_status_gear_tile")
                            )
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "فرامل اليد"; AppLanguage.EN -> "Handbrake"; AppLanguage.FA -> "ترمز دستی" },
                                value = handbrakeLabel,
                                valueColor = handbrakeColor,
                                modifier = Modifier.weight(1f).testTag("vehicle_status_handbrake_tile")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "القفل المركزي"; AppLanguage.EN -> "Central Lock"; AppLanguage.FA -> "قفل مرکزی" },
                                value = centralLockLabel,
                                valueColor = centralLockColor,
                                modifier = Modifier.weight(1f).testTag("vehicle_status_central_lock_tile")
                            )
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "قفل الأطفال"; AppLanguage.EN -> "Child Lock"; AppLanguage.FA -> "قفل کودک" },
                                value = childLockLabel,
                                valueColor = childLockColor,
                                modifier = Modifier.weight(1f).testTag("vehicle_status_child_lock_tile")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "الوضع الشتوي"; AppLanguage.EN -> "Winter Mode"; AppLanguage.FA -> "حالت زمستانی" },
                                value = winterLabel,
                                valueColor = winterColor,
                                modifier = Modifier.weight(1f).testTag("vehicle_status_winter_tile")
                            )
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "دواسة الفرامل"; AppLanguage.EN -> "Brake Pedal"; AppLanguage.FA -> "پدال ترمز" },
                                value = brakePedalLabel,
                                valueColor = brakePedalColor,
                                modifier = Modifier.weight(1f).testTag("vehicle_status_brake_pedal_tile")
                            )
                        }
                    }
                        if (vehicleState.odometerMismatch) {
                            val icmValue = vehicleState.odometerIcmKm.value?.let {
                                NumeralFormatter.formatDigits(String.format("%.1f km", it), settings.numeralStyle)
                            } ?: "--"
                            val bcmValue = vehicleState.odometerBcmKm.value?.let {
                                NumeralFormatter.formatDigits(String.format("%.1f km", it), settings.numeralStyle)
                            } ?: "--"
                            CockpitInlineDataRow(
                                items = listOf(
                                    when (lang) {
                                        AppLanguage.AR -> "اختلاف العدادين"
                                        AppLanguage.EN -> "Mismatch"
                                        AppLanguage.FA -> "اختلاف"
                                    },
                                    "ICM $icmValue",
                                    "BCM $bcmValue"
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                semanticsTag = "vehicle_odometer_mismatch",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.warning,
                                fontWeight = FontWeight.SemiBold,
                                separatorHeight = 10.dp,
                                itemGap = 5.dp
                            )
                        }
                }
            }

            item {
                val wheels = vehicleState.tpms.wheels
                val warningCount = wheels.count { it.hasWarning }
                val readyLiveCount = wheels.count { it.isReady && it.status == SignalStatus.LIVE }
                val tpmsBadge = when {
                    !vehicleState.tpms.systemConfigured && !vehicleState.tpms.hasAnyReadablePressure -> when (lang) {
                        AppLanguage.AR -> "غير مهيأ"
                        AppLanguage.EN -> "Not configured"
                        AppLanguage.FA -> "پیکربندی نشده"
                    }
                    warningCount > 0 -> when (lang) {
                        AppLanguage.AR -> "$warningCount تنبيه"
                        AppLanguage.EN -> "$warningCount alerts"
                        AppLanguage.FA -> "$warningCount هشدار"
                    }
                    readyLiveCount == 4 -> when (lang) {
                        AppLanguage.AR -> "مباشر"
                        AppLanguage.EN -> "Live"
                        AppLanguage.FA -> "زنده"
                    }
                    wheels.any { it.isCached || it.status == SignalStatus.STALE } -> when (lang) {
                        AppLanguage.AR -> "قراءات قديمة"
                        AppLanguage.EN -> "Stale readings"
                        AppLanguage.FA -> "داده قدیمی"
                    }
                    else -> when (lang) {
                        AppLanguage.AR -> "قيد التحديث"
                        AppLanguage.EN -> "Updating"
                        AppLanguage.FA -> "در حال به‌روزرسانی"
                    }
                }
                val tpmsBadgeColor = when {
                    warningCount > 0 -> semantic.warning
                    readyLiveCount == 4 -> semantic.good
                    else -> semantic.muted
                }
                CockpitGlassCard(
                    modifier = Modifier.fillMaxWidth()
                        .testTag("vehicle_tpms_card")
                        .then(
                            if (notificationFocusKey == "tpms") {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
                            } else Modifier
                        ),
                    contentPadding = metrics.cardPadding
                ) {
                    CockpitSectionHeader(
                        title = strings.tpmsTitle,
                        badge = tpmsBadge,
                        badgeColor = tpmsBadgeColor,
                        titleColor = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(4.dp))
                    if (!vehicleState.tpms.systemConfigured && !vehicleState.tpms.hasAnyReadablePressure) {
                        Text(strings.tpmsUnconfigured, color = semantic.muted, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        val tpmsSummary = when {
                            warningCount > 0 -> when (lang) {
                                AppLanguage.AR -> "بعض الإطارات تحتاج إلى فحص"
                                AppLanguage.EN -> "Check one or more tyres"
                                AppLanguage.FA -> "برخی تایرها را بررسی کنید"
                            }
                            readyLiveCount == 4 -> when (lang) {
                                AppLanguage.AR -> "ضغط وحرارة الإطارات الأربعة مباشرة"
                                AppLanguage.EN -> "Live pressure and temperature • 4 tyres"
                                AppLanguage.FA -> "فشار و دمای هر ۴ تایر به‌روز است"
                            }
                            else -> when (lang) {
                                AppLanguage.AR -> "قراءات متاحة: ${wheels.count { it.pressureBar != null }}/4"
                                AppLanguage.EN -> "Readings: ${wheels.count { it.pressureBar != null }}/4"
                                AppLanguage.FA -> "داده: ${wheels.count { it.pressureBar != null }}/۴"
                            }
                        }
                        Text(
                            tpmsSummary,
                            color = if (warningCount > 0) semantic.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(5.dp))
                        val fl = vehicleState.tpms.wheels.firstOrNull { it.position == WheelPosition.FL }
                        val fr = vehicleState.tpms.wheels.firstOrNull { it.position == WheelPosition.FR }
                        val rl = vehicleState.tpms.wheels.firstOrNull { it.position == WheelPosition.RL }
                        val rr = vehicleState.tpms.wheels.firstOrNull { it.position == WheelPosition.RR }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                fl?.let { TpmsDetailCard(it, settings, strings, Modifier.weight(1f), highlighted = it.position.name in notificationWheelCodes) }
                                fr?.let { TpmsDetailCard(it, settings, strings, Modifier.weight(1f), highlighted = it.position.name in notificationWheelCodes) }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rl?.let { TpmsDetailCard(it, settings, strings, Modifier.weight(1f), highlighted = it.position.name in notificationWheelCodes) }
                                rr?.let { TpmsDetailCard(it, settings, strings, Modifier.weight(1f), highlighted = it.position.name in notificationWheelCodes) }
                            }
                        }
                    }
                }
            }


            item {
                CockpitGlassCard(
                    modifier = Modifier.fillMaxWidth()
                        .testTag("vehicle_lighting_card")
                        .then(
                            if (notificationFocusKey == "lighting") {
                                Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
                            } else Modifier
                        ),
                    contentPadding = metrics.cardPadding
                ) {
                    val l = vehicleState.lights
                    CockpitSectionHeader(
                        title = when (lang) {
                            AppLanguage.AR -> "الإنارة الخارجية"
                            AppLanguage.EN -> "Exterior Lighting"
                            AppLanguage.FA -> "روشنایی بیرونی"
                        },
                        badge = signalStatusLabel(l.status, lang),
                        badgeColor = signalStatusColor(l.status),
                        titleColor = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(6.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "النهاري DRL"; AppLanguage.EN -> "DRL"; AppLanguage.FA -> "دی‌لایت" },
                                active = l.drl, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_drl")
                            )
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "ضوء الوضع"; AppLanguage.EN -> "Position"; AppLanguage.FA -> "چراغ کوچک" },
                                active = l.positionLamp, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_position")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "الضوء الواطي"; AppLanguage.EN -> "Low Beam"; AppLanguage.FA -> "نور پایین" },
                                active = l.lowBeam, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_low_beam")
                            )
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "الضوء العالي"; AppLanguage.EN -> "High Beam"; AppLanguage.FA -> "نور بالا" },
                                active = l.highBeam, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_high_beam")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "ضباب أمامي"; AppLanguage.EN -> "Front Fog"; AppLanguage.FA -> "مه‌شکن جلو" },
                                active = l.frontFog, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_front_fog")
                            )
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "ضباب خلفي"; AppLanguage.EN -> "Rear Fog"; AppLanguage.FA -> "مه‌شکن عقب" },
                                active = l.rearFog, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_rear_fog")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "مزيل الضباب"; AppLanguage.EN -> "Defroster"; AppLanguage.FA -> "گرم‌کن عقب" },
                                active = l.rearDefroster, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_defroster")
                            )
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "إشارة يسار"; AppLanguage.EN -> "Left Signal"; AppLanguage.FA -> "راهنمای چپ" },
                                active = l.leftIndicatorActive, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_left_indicator")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "إشارة يمين"; AppLanguage.EN -> "Right Signal"; AppLanguage.FA -> "راهنمای راست" },
                                active = l.rightIndicatorActive, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_right_indicator")
                            )
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "انتظار"; AppLanguage.EN -> "Hazards"; AppLanguage.FA -> "فلاشر" },
                                active = l.hazardActive, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_hazards")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "ضوء الفرامل"; AppLanguage.EN -> "Brake Lamp"; AppLanguage.FA -> "چراغ ترمز" },
                                active = l.brakeLamp, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_brake_lamp")
                            )
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "ضوء الرجوع"; AppLanguage.EN -> "Reverse Lamp"; AppLanguage.FA -> "چراغ دنده عقب" },
                                active = l.reverseLamp, signalStatus = l.status, onText = onLabel, offText = offLabel,
                                unknownText = strings.unavailable, staleText = signalStatusLabel(SignalStatus.STALE, lang),
                                modifier = Modifier.weight(1f).testTag("vehicle_light_reverse_lamp")
                            )
                        }
                    }
                }
            }
        }

        // Interactive showroom column: second logical item (left in RTL, right in LTR).
        CockpitGlassCard(
            modifier = Modifier
                .weight(0.92f)
                .fillMaxHeight()
                .testTag("vehicle_showroom_card"),
            accentColor = MaterialTheme.colorScheme.primary,
            contentPadding = if (compact) 8.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp)
            ) {
                CockpitSectionHeader(
                    title = when (lang) {
                        AppLanguage.AR -> "سايبا كويك أوتوماتيك"
                        AppLanguage.EN -> "Saipa Quick Automatic"
                        AppLanguage.FA -> "سايپا کوئیک اتوماتیک"
                    },
                    badge = "360° HD",
                    badgeColor = semantic.good,
                    titleColor = MaterialTheme.colorScheme.primary
                )

                QuickSpriteVehicleViewport(
                    vehicleState = vehicleState,
                    animationIntensity = settings.animationIntensity,
                    hoodPreviewOpen = hoodPreviewOpen,
                    language = lang,
                    diagnostics = diagnostics,
                    showHudOverlay = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.large)
                )

                // Quick live summary pills under 3D car
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val doorStates = listOf(
                        vehicleState.doors.frontLeft,
                        vehicleState.doors.frontRight,
                        vehicleState.doors.rearLeft,
                        vehicleState.doors.rearRight,
                        vehicleState.doors.trunk
                    )
                    val doorOpenCount = doorStates.count { it == DoorOpenState.OPEN }
                    val allDoorsKnown = doorStates.all { it != DoorOpenState.UNKNOWN }
                    val doorsStatus = vehicleState.doors.status
                    val doorSummary = when {
                        doorsStatus == SignalStatus.LIVE && doorOpenCount > 0 -> "${strings.doorOpenAlert}: $doorOpenCount"
                        doorsStatus == SignalStatus.STALE && doorOpenCount > 0 -> "${strings.doorOpenAlert}: $doorOpenCount (${signalStatusLabel(doorsStatus, lang)})"
                        doorsStatus == SignalStatus.LIVE && allDoorsKnown -> strings.doorsAllClosed
                        doorsStatus == SignalStatus.STALE && allDoorsKnown -> "${strings.doorsAllClosed} (${signalStatusLabel(doorsStatus, lang)})"
                        else -> strings.unavailable
                    }
                    val doorColor = when {
                        doorsStatus == SignalStatus.LIVE && doorOpenCount > 0 -> semantic.warning
                        doorsStatus == SignalStatus.STALE -> semantic.warning
                        doorsStatus == SignalStatus.LIVE && allDoorsKnown -> semantic.good
                        else -> semantic.muted
                    }
                    CockpitStatusPill(
                        label = doorSummary,
                        color = doorColor,
                        modifier = Modifier.weight(1f)
                            .then(
                                if (notificationFocusKey == "doors") {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                                        .padding(2.dp)
                                } else Modifier
                            )
                            .semantics(mergeDescendants = true) {}
                            .testTag("vehicle_doors_summary")
                    )
                    val beltValue = vehicleState.driverSeatbelt.value
                    val beltStatus = vehicleState.driverSeatbelt.status
                    val beltColor = when {
                        beltValue == SeatbeltState.UNBUCKLED && beltStatus in setOf(SignalStatus.LIVE, SignalStatus.STALE) -> semantic.critical
                        beltValue == SeatbeltState.BUCKLED && beltStatus == SignalStatus.LIVE -> semantic.good
                        beltStatus == SignalStatus.STALE -> semantic.warning
                        else -> semantic.muted
                    }
                    val beltStateText = displaySignalValue(
                        signal = vehicleState.driverSeatbelt,
                        unavailableText = strings.unavailable,
                        staleLabel = signalStatusLabel(SignalStatus.STALE, lang)
                    ) {
                        when (it) {
                            SeatbeltState.BUCKLED -> strings.seatbeltBuckled
                            SeatbeltState.UNBUCKLED -> strings.seatbeltUnbuckled
                            SeatbeltState.UNKNOWN -> strings.unavailable
                        }
                    }
                    CockpitStatusPill(
                        label = "${strings.seatbeltTitle}: $beltStateText",
                        color = beltColor,
                        modifier = Modifier.weight(1f)
                            .then(
                                if (notificationFocusKey == "seatbelt") {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
                                        .padding(2.dp)
                                } else Modifier
                            )
                            .semantics(mergeDescendants = true) {}
                            .testTag("vehicle_seatbelt_summary")
                    )
                }

                // Equal-width, equal-height actions: Hood Preview and Factory Car Settings.
                val controlHeight = if (compact) 38.dp else 40.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CockpitFilterChip(
                        label = when (lang) {
                            AppLanguage.AR -> "معاينة الكبوت"
                            AppLanguage.EN -> "Hood Preview"
                            AppLanguage.FA -> "پیش‌نمایش کاپوت"
                        },
                        selected = hoodPreviewOpen,
                        onClick = { hoodPreviewOpen = !hoodPreviewOpen },
                        compact = compact,
                        labelStyle = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f).height(controlHeight).testTag("hood_preview_toggle")
                    )
                    CockpitSecondaryButton(
                        onClick = onOpenFactoryCarSettings,
                        modifier = Modifier.weight(1f).height(controlHeight).testTag("vehicle_factory_settings_button"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(strings.carSettingsLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }


    }
}

private fun freshnessStatus(updatedAtMs: Long): SignalStatus {
    if (updatedAtMs <= 0L) return SignalStatus.UNKNOWN
    val ageMs = System.currentTimeMillis() - updatedAtMs
    return when {
        ageMs < 0L -> SignalStatus.UNKNOWN
        ageMs <= 5_000L -> SignalStatus.LIVE
        ageMs <= 15_000L -> SignalStatus.STALE
        else -> SignalStatus.UNAVAILABLE
    }
}

private fun signalStatusLabel(status: SignalStatus, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (status) {
        SignalStatus.LIVE -> "مباشر"
        SignalStatus.STALE -> "متأخر"
        SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE -> "غير متاح"
    }
    AppLanguage.EN -> when (status) {
        SignalStatus.LIVE -> "Live"
        SignalStatus.STALE -> "Stale"
        SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE -> "Unavailable"
    }
    AppLanguage.FA -> when (status) {
        SignalStatus.LIVE -> "زنده"
        SignalStatus.STALE -> "قدیمی"
        SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE -> "نامشخص"
    }
}

@Composable
private fun signalStatusColor(status: SignalStatus): Color {
    val semantic = LocalCockpitSemanticColors.current
    return when (status) {
        SignalStatus.LIVE -> semantic.good
        SignalStatus.STALE -> semantic.warning
        SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE -> semantic.muted
    }
}

private fun <T> displaySignalValue(
    signal: SignalValue<T>,
    unavailableText: String,
    staleLabel: String,
    formatter: (T) -> String
): String {
    val value = signal.value ?: return unavailableText
    return when (signal.status) {
        SignalStatus.LIVE -> formatter(value)
        SignalStatus.STALE -> "${formatter(value)} ($staleLabel)"
        SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE -> unavailableText
    }
}

@Composable
private fun TelemetryGridTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    useMono: Boolean = false,
    supportingText: String? = null,
    supportingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    supportingContent: (@Composable () -> Unit)? = null,
    emphasized: Boolean = false,
    labelTestTag: String? = null,
    valueTestTag: String? = null,
    supportingTestTag: String? = null
) {
    CockpitMetricSurface(
        modifier = modifier,
        accentColor = if (emphasized) valueColor else null,
        contentPadding = if (emphasized) 6.dp else 7.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(if (supportingContent == null && supportingText.isNullOrBlank()) 1.dp else 2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = labelTestTag?.let { Modifier.testTag(it) } ?: Modifier
            )
            Text(
                text = value,
                fontFamily = if (useMono) DigitalSpeedFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = if (emphasized) 21.sp else MaterialTheme.typography.bodyMedium.fontSize,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = valueTestTag?.let { Modifier.testTag(it) } ?: Modifier
            )
            if (supportingContent != null) {
                supportingContent()
            } else if (!supportingText.isNullOrBlank()) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.labelSmall,
                    color = supportingColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = supportingTestTag?.let { Modifier.testTag(it) } ?: Modifier
                )
            }
        }
    }
}

@Composable
private fun TpmsDetailCard(
    wheel: TpmsWheelState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val lang = settings.language
    val wheelLabel = when (lang) {
        AppLanguage.AR -> when (wheel.position) {
            WheelPosition.FL -> "أمامي أيسر"
            WheelPosition.FR -> "أمامي أيمن"
            WheelPosition.RL -> "خلفي أيسر"
            WheelPosition.RR -> "خلفي أيمن"
        }
        AppLanguage.FA -> when (wheel.position) {
            WheelPosition.FL -> "جلو چپ"
            WheelPosition.FR -> "جلو راست"
            WheelPosition.RL -> "عقب چپ"
            WheelPosition.RR -> "عقب راست"
        }
        AppLanguage.EN -> wheel.position.name
    }
    val pressureText = when {
        wheel.sensorError -> "--"
        wheel.pressureBar != null -> NumeralFormatter.formatPressure(wheel.pressureBar, settings.pressureUnit, settings.numeralStyle)
        else -> "--"
    }
    val tempText = wheel.temperatureC?.let {
        NumeralFormatter.formatTemp(it.toDouble(), settings.useFahrenheit, settings.numeralStyle)
    } ?: "--"
    val freshnessText = when {
        wheel.isCached -> strings.tpmsCachedBadge
        wheel.status == SignalStatus.LIVE -> signalStatusLabel(SignalStatus.LIVE, lang)
        wheel.status == SignalStatus.STALE -> signalStatusLabel(SignalStatus.STALE, lang)
        else -> strings.unavailable
    }
    val semantic = LocalCockpitSemanticColors.current
    val col = when {
        wheel.sensorError || wheel.airLeakError || wheel.pressureStatus == 1 || wheel.pressureStatus == 4 -> semantic.critical
        wheel.pressureStatus == 2 || wheel.pressureStatus == 3 || wheel.lowBattery -> semantic.warning
        wheel.isCached || wheel.status == SignalStatus.STALE -> semantic.warning
        wheel.isReady && wheel.status == SignalStatus.LIVE -> semantic.good
        else -> semantic.muted
    }

    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(col.copy(alpha = 0.10f))
            .border(
                if (highlighted) 2.dp else 1.dp,
                if (highlighted) MaterialTheme.colorScheme.primary else col.copy(alpha = 0.45f),
                MaterialTheme.shapes.small
            )
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                wheelLabel,
                modifier = Modifier.weight(0.8f, fill = false),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            CockpitInlineDataRow(
                items = listOf(tempText, freshnessText),
                modifier = Modifier.weight(1.2f),
                style = MaterialTheme.typography.labelMedium,
                color = col,
                maxLines = 1,
                separatorHeight = 8.dp,
                itemGap = 5.dp
            )
        }
        Text(
            text = pressureText,
            fontFamily = DigitalSpeedFontFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = col,
            maxLines = 1
        )
        Text(
            text = strings.tpmsWheelConditionLabel(wheel),
            style = MaterialTheme.typography.labelSmall,
            color = col,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LightMatrixCell(
    label: String,
    active: Boolean,
    signalStatus: SignalStatus,
    onText: String,
    offText: String,
    unknownText: String,
    staleText: String,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val semantic = LocalCockpitSemanticColors.current
    val isKnown = signalStatus == SignalStatus.LIVE || signalStatus == SignalStatus.STALE
    val color = when {
        !isKnown -> semantic.muted
        signalStatus == SignalStatus.STALE -> semantic.warning
        active -> activeColor
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val stateText = when (signalStatus) {
        SignalStatus.LIVE -> if (active) onText else offText
        SignalStatus.STALE -> "${if (active) onText else offText} ($staleText)"
        SignalStatus.UNKNOWN, SignalStatus.UNAVAILABLE -> unknownText
    }
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(
                when {
                    !isKnown -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                    active -> activeColor.copy(alpha = 0.15f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                }
            )
            .border(
                1.dp,
                when {
                    !isKnown -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    signalStatus == SignalStatus.STALE -> semantic.warning.copy(alpha = 0.45f)
                    active -> activeColor.copy(alpha = 0.55f)
                    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)
                },
                MaterialTheme.shapes.small
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            stateText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
