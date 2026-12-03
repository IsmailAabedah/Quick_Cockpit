package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.QuickCockpitApplication
import com.example.data.ObdDiagnosticState
import com.example.data.TpmsHistoryEntity
import com.example.model.AppLanguage
import com.example.model.DoorOpenState
import com.example.model.EngineRunningState
import com.example.model.LauncherSettings
import com.example.model.PowerMode
import com.example.model.SeatbeltState
import com.example.model.TpmsWheelState
import com.example.model.VehicleState
import com.example.model.WheelPosition
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.QuickSpriteVehicleViewport
import com.example.ui.components.TpmsHistoryCard
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter

@Composable
fun VehicleDetailsScreen(
    vehicleState: VehicleState,
    tpmsHistory: List<TpmsHistoryEntity> = emptyList(),
    obdState: ObdDiagnosticState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onOpenFactoryCarSettings: () -> Unit,
    onDiscoverObd: () -> Unit,
    onConnectWifiObd: () -> Unit,
    onDisconnectObd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = settings.language
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val context = LocalContext.current
    val diagnostics = remember(context) {
        (context.applicationContext as? QuickCockpitApplication)?.diagnostics
    }
    var hoodPreviewOpen by remember { mutableStateOf(false) }
    var resetCameraToken by remember { mutableIntStateOf(0) }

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
        // Left: Pre-rendered WebP Saipa Quick Showroom + Interactive Controls + Quick Status Strip
        CockpitGlassCard(
            modifier = Modifier
                .weight(0.92f)
                .fillMaxHeight(),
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
                    badgeColor = CockpitColors.StatusGood
                )

                QuickSpriteVehicleViewport(
                    vehicleState = vehicleState,
                    animationIntensity = settings.animationIntensity,
                    hoodPreviewOpen = hoodPreviewOpen,
                    resetCameraToken = resetCameraToken,
                    language = lang,
                    diagnostics = diagnostics,
                    showHudOverlay = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                )

                // Quick live summary pills under 3D car
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val doorOpenCount = listOf(
                        vehicleState.doors.frontLeft,
                        vehicleState.doors.frontRight,
                        vehicleState.doors.rearLeft,
                        vehicleState.doors.rearRight,
                        vehicleState.doors.trunk
                    ).count { it == DoorOpenState.OPEN }
                    CockpitStatusPill(
                        label = if (doorOpenCount > 0) "${strings.doorOpenAlert}: $doorOpenCount" else strings.doorsAllClosed,
                        color = if (doorOpenCount > 0) CockpitColors.StatusWarning else CockpitColors.StatusGood,
                        modifier = Modifier.weight(1f)
                    )
                    val beltColor = when (vehicleState.driverSeatbelt.value) {
                        SeatbeltState.BUCKLED -> CockpitColors.StatusGood
                        SeatbeltState.UNBUCKLED -> CockpitColors.StatusCritical
                        else -> CockpitColors.StatusMuted
                    }
                    val beltShort = when (vehicleState.driverSeatbelt.value) {
                        SeatbeltState.BUCKLED -> strings.seatbeltBuckled
                        SeatbeltState.UNBUCKLED -> strings.seatbeltUnbuckled
                        else -> "—"
                    }
                    CockpitStatusPill(
                        label = beltShort,
                        color = beltColor,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Controls: Hood Preview & Reset Camera + Factory Car Settings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = hoodPreviewOpen,
                        onClick = { hoodPreviewOpen = !hoodPreviewOpen },
                        modifier = Modifier.testTag("hood_preview_toggle"),
                        label = {
                            Text(
                                text = when (lang) {
                                    AppLanguage.AR -> "معاينة الكبوت"
                                    AppLanguage.EN -> "Hood Preview"
                                    AppLanguage.FA -> "پیش‌نمایش کاپوت"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    )
                    IconButton(
                        onClick = { resetCameraToken++ },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .testTag("reset_camera_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = when (lang) {
                                AppLanguage.AR -> "إعادة زاوية الكاميرا"
                                AppLanguage.EN -> "Reset Camera View"
                                AppLanguage.FA -> "بازنشانی زاویه دوربین"
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenFactoryCarSettings,
                        modifier = Modifier.weight(1f).height(42.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(strings.carSettingsLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Right: Structured KPI Telemetry, Visual 2x2 TPMS, Lighting Matrix, OBD-II, CVT Guide
        LazyColumn(
            modifier = Modifier
                .weight(1.28f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            item {
                CockpitGlassCard(contentPadding = metrics.cardPadding) {
                    CockpitSectionHeader(
                        title = when (lang) {
                            AppLanguage.AR -> "منظومة الدفع والأمان"
                            AppLanguage.EN -> "Power & Drivetrain"
                            AppLanguage.FA -> "سیستم محرکه و ایمنی"
                        },
                        badge = "CAN"
                    )
                    Spacer(Modifier.height(6.dp))
                    val pwrLabel = when (vehicleState.powerMode.value) {
                        PowerMode.IGNITION_ON -> strings.ignitionOn
                        PowerMode.ACC -> strings.accOn
                        PowerMode.CRANKING -> strings.cranking
                        PowerMode.OFF -> strings.powerOff
                        else -> "--"
                    }
                    val engineLabel = when (vehicleState.engineRunning.value) {
                        EngineRunningState.RUNNING -> strings.engineRunning
                        EngineRunningState.STOPPED -> strings.engineStopped
                        else -> strings.engineUnknown
                    }
                    val beltText = when (vehicleState.driverSeatbelt.value) {
                        SeatbeltState.BUCKLED -> strings.seatbeltBuckled
                        SeatbeltState.UNBUCKLED -> strings.seatbeltUnbuckled
                        else -> "—"
                    }
                    val beltCol = when (vehicleState.driverSeatbelt.value) {
                        SeatbeltState.BUCKLED -> CockpitColors.StatusGood
                        SeatbeltState.UNBUCKLED -> CockpitColors.StatusCritical
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val gearText = "${vehicleState.gear.value?.name ?: "?"} ${vehicleState.sportStep?.let { "S$it" } ?: ""}".trim()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "وضع الطاقة"; AppLanguage.EN -> "Power"; AppLanguage.FA -> "سوئیچ" },
                                value = pwrLabel,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "المحرك"; AppLanguage.EN -> "Engine"; AppLanguage.FA -> "موتور" },
                                value = engineLabel,
                                valueColor = if (vehicleState.engineRunning.value == EngineRunningState.RUNNING) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TelemetryGridTile(
                                label = strings.seatbeltTitle,
                                value = beltText,
                                valueColor = beltCol,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "القير / CVT"; AppLanguage.EN -> "Gear / CVT"; AppLanguage.FA -> "گیربکس" },
                                value = "$gearText (${vehicleState.overallRatio.value?.toString() ?: "--"})",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "القفل المركزي"; AppLanguage.EN -> "Central Lock"; AppLanguage.FA -> "قفل مرکزی" },
                                value = when (vehicleState.centralLocked.value) {
                                    true -> strings.centralLocked
                                    false -> strings.centralUnlocked
                                    null -> strings.unavailable
                                },
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryGridTile(
                                label = when (lang) { AppLanguage.AR -> "الشتوي / الأطفال"; AppLanguage.EN -> "Winter / Child"; AppLanguage.FA -> "زمستانی / کودک" },
                                value = "${if (vehicleState.winterModeOn.value == true) onLabel else offLabel} • ${if (vehicleState.childLockOn.value == true) onLabel else offLabel}",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TelemetryGridTile(
                                label = "${strings.odometer} (ICM)",
                                value = vehicleState.odometerIcmKm.value?.let { NumeralFormatter.formatDigits(String.format("%.1f km", it), settings.numeralStyle) } ?: "--",
                                useMono = true,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryGridTile(
                                label = "${strings.odometer} (BCM)",
                                value = vehicleState.odometerBcmKm.value?.let { NumeralFormatter.formatDigits(String.format("%.1f km", it), settings.numeralStyle) } ?: "--",
                                useMono = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (vehicleState.odometerMismatch) {
                            Text(
                                text = when (lang) {
                                    AppLanguage.AR -> "تنبيه: يوجد اختلاف بين قراءة عداد BCM و ICM"
                                    AppLanguage.EN -> "Warning: BCM/ICM odometer discrepancy detected"
                                    AppLanguage.FA -> "هشدار: اختلاف بین کیلومترشمار BCM و ICM"
                                },
                                color = CockpitColors.StatusWarning,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            item {
                CockpitGlassCard(contentPadding = metrics.cardPadding) {
                    CockpitSectionHeader(title = strings.tpmsTitle, badge = if (vehicleState.tpms.systemConfigured) "4×TPMS" else null)
                    Spacer(Modifier.height(6.dp))
                    if (!vehicleState.tpms.systemConfigured && !vehicleState.tpms.hasAnyReadablePressure) {
                        Text(strings.tpmsUnconfigured, color = CockpitColors.StatusMuted, style = MaterialTheme.typography.bodyMedium)
                    } else {
                        val fl = vehicleState.tpms.wheels.firstOrNull { it.position == WheelPosition.FL }
                        val fr = vehicleState.tpms.wheels.firstOrNull { it.position == WheelPosition.FR }
                        val rl = vehicleState.tpms.wheels.firstOrNull { it.position == WheelPosition.RL }
                        val rr = vehicleState.tpms.wheels.firstOrNull { it.position == WheelPosition.RR }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                fl?.let { TpmsDetailCard(it, settings, strings, Modifier.weight(1f)) }
                                fr?.let { TpmsDetailCard(it, settings, strings, Modifier.weight(1f)) }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                rl?.let { TpmsDetailCard(it, settings, strings, Modifier.weight(1f)) }
                                rr?.let { TpmsDetailCard(it, settings, strings, Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }

            item {
                TpmsHistoryCard(
                    history = tpmsHistory,
                    settings = settings,
                    strings = strings,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                CockpitGlassCard(contentPadding = metrics.cardPadding) {
                    CockpitSectionHeader(
                        title = when (lang) {
                            AppLanguage.AR -> "مصفوفة الإنارة الخارجية"
                            AppLanguage.EN -> "Exterior Lighting Matrix"
                            AppLanguage.FA -> "ماتریس روشنایی بیرونی"
                        },
                        badge = "963"
                    )
                    Spacer(Modifier.height(6.dp))
                    val l = vehicleState.lights
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "النهاري DRL"; AppLanguage.EN -> "DRL"; AppLanguage.FA -> "دی‌لایت" },
                                active = l.drl,
                                onText = onLabel,
                                offText = offLabel,
                                modifier = Modifier.weight(1f)
                            )
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "ضوء الوضع"; AppLanguage.EN -> "Position"; AppLanguage.FA -> "چراغ کوچک" },
                                active = l.positionLamp,
                                onText = onLabel,
                                offText = offLabel,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "الضوء الواطي"; AppLanguage.EN -> "Low Beam"; AppLanguage.FA -> "نور پایین" },
                                active = l.lowBeam,
                                onText = onLabel,
                                offText = offLabel,
                                modifier = Modifier.weight(1f)
                            )
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "الضوء العالي"; AppLanguage.EN -> "High Beam"; AppLanguage.FA -> "نور بالا" },
                                active = l.highBeam,
                                onText = onLabel,
                                offText = offLabel,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "ضباب أمامي"; AppLanguage.EN -> "Front Fog"; AppLanguage.FA -> "مه‌شکن جلو" },
                                active = l.frontFog,
                                onText = onLabel,
                                offText = offLabel,
                                modifier = Modifier.weight(1f)
                            )
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "ضباب خلفي"; AppLanguage.EN -> "Rear Fog"; AppLanguage.FA -> "مه‌شکن عقب" },
                                active = l.rearFog,
                                onText = onLabel,
                                offText = offLabel,
                                modifier = Modifier.weight(1f)
                            )
                            LightMatrixCell(
                                label = when (lang) { AppLanguage.AR -> "مزيل الضباب"; AppLanguage.EN -> "Defroster"; AppLanguage.FA -> "گرم‌کن عقب" },
                                active = l.rearDefroster,
                                onText = onLabel,
                                offText = offLabel,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                CockpitGlassCard(contentPadding = metrics.cardPadding) {
                    CockpitSectionHeader(
                        title = strings.obdTitle,
                        badge = if (obdState.isConnected) strings.liveBadge else null,
                        badgeColor = CockpitColors.StatusGood
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = strings.obdStatusText(obdState.statusCode, obdState.statusDetail, lang),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onDiscoverObd) { Text(strings.discoverObdBtn, maxLines = 1) }
                        OutlinedButton(onClick = onConnectWifiObd) { Text(strings.connectWifiObdBtn, maxLines = 1) }
                        if (obdState.isConnected) {
                            OutlinedButton(onClick = onDisconnectObd) { Text(strings.disconnectBtn, maxLines = 1) }
                        }
                    }
                    obdState.discoveredAdapters.forEach { ep ->
                        Text("• $ep", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            item {
                CockpitGlassCard(contentPadding = metrics.cardPadding) {
                    CockpitSectionHeader(
                        title = when (lang) {
                            AppLanguage.AR -> "مرجع ناقل الحركة CVT والسلامة"
                            AppLanguage.EN -> "CVT Selector & Safety Reference"
                            AppLanguage.FA -> "راهنمای گیربکس CVT و ایمنی"
                        }
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when (lang) {
                            AppLanguage.AR -> "P: التوقف (ارفع فرامل اليد في المنحدرات) • R: الرجوع (توقف تماماً قبل التعشيق) • N: الحياد • D: القيادة • S: الوضع الرياضي (S1–S6). المشغل للقراءة والمراقبة فقط ولا يرسل أي أوامر تحكم إلى القير أو السيارة."
                            AppLanguage.EN -> "P: Park (engage handbrake on slopes) • R: Reverse (stop completely before shifting) • N: Neutral • D: Drive • S: Sport stepped ratio (S1–S6). This launcher is strictly read-only."
                            AppLanguage.FA -> "P: پارک (در شیب ترمز دستی بکشید) • R: دنده عقب (توقف کامل قبل از تعویض) • N: خلاص • D: حرکت • S: حالت اسپرت (S1–S6). لانچر فقط خواندنی است و هیچ فرمانی به خودرو ارسال نمی‌کند."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryGridTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    useMono: Boolean = false
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = if (useMono) DigitalSpeedFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TpmsDetailCard(
    wheel: TpmsWheelState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    modifier: Modifier = Modifier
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
    val col = when {
        wheel.sensorError || wheel.airLeakError || wheel.pressureStatus == 1 || wheel.pressureStatus == 4 -> CockpitColors.StatusCritical
        wheel.pressureStatus == 2 || wheel.pressureStatus == 3 || wheel.lowBattery || (wheel.isCached && wheel.pressureBar != null) -> CockpitColors.StatusWarning
        wheel.isReady -> CockpitColors.StatusGood
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(col.copy(alpha = 0.10f))
            .border(1.dp, col.copy(alpha = 0.45f), RoundedCornerShape(11.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(wheelLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(tempText, style = MaterialTheme.typography.labelMedium, color = col, maxLines = 1)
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
    onText: String,
    offText: String,
    modifier: Modifier = Modifier
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val color = if (active) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .border(
                1.dp,
                if (active) activeColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(if (active) onText else offText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}
