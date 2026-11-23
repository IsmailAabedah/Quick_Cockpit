package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.QuickCockpitApplication
import com.example.data.ObdDiagnosticState
import com.example.model.AppLanguage
import com.example.model.EngineRunningState
import com.example.model.LauncherSettings
import com.example.model.PowerMode
import com.example.model.SeatbeltState
import com.example.model.VehicleState
import com.example.model.WheelPosition
import com.example.ui.components.QuickGlbVehicleViewport
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.NumeralFormatter
import com.example.vehicle.gl3d.GlGpuCapabilityProbe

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
    val lang = settings.language
    val context = LocalContext.current
    val diagnostics = remember(context) {
        (context.applicationContext as? QuickCockpitApplication)?.diagnostics
    }
    val gpuCaps by GlGpuCapabilityProbe.state.collectAsStateWithLifecycle()
    var hoodPreviewOpen by remember { mutableStateOf(false) }
    var forceCanvasFallback by remember { mutableStateOf(false) }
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

    Row(modifier = modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Left: True 3D Saipa Quick GLB Viewport + Interactive Controls + Factory Car Settings
        Column(
            modifier = Modifier
                .weight(0.90f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (lang) {
                        AppLanguage.AR -> "سايبا كويك أوتوماتيك فل بلس"
                        AppLanguage.EN -> "Saipa Quick Automatic Full Plus"
                        AppLanguage.FA -> "سايپا کوئیک اتوماتیک فول پلاس"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = if (forceCanvasFallback) "Canvas" else gpuCaps.shortBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (gpuCaps.usingFallbackCanvas || forceCanvasFallback) {
                            CockpitColors.StatusWarning
                        } else {
                            CockpitColors.StatusGood
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            QuickGlbVehicleViewport(
                vehicleState = vehicleState,
                animationIntensity = settings.animationIntensity,
                hoodPreviewOpen = hoodPreviewOpen,
                useFallbackCanvas = forceCanvasFallback,
                resetCameraToken = resetCameraToken,
                diagnostics = diagnostics,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
            )

            // Compact 3D viewport controls: Hood Preview (no fake CAN!), Reset View, 3D/Fallback toggle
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
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
                FilterChip(
                    selected = forceCanvasFallback,
                    onClick = { forceCanvasFallback = !forceCanvasFallback },
                    modifier = Modifier.testTag("render_mode_toggle"),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.ViewInAr,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            text = if (forceCanvasFallback) {
                                when (lang) {
                                    AppLanguage.AR -> "متجهي"
                                    AppLanguage.EN -> "Canvas"
                                    AppLanguage.FA -> "وکتور"
                                }
                            } else "GLB 3D",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { resetCameraToken++ },
                    modifier = Modifier
                        .size(48.dp)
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
            }

            OutlinedButton(onClick = onOpenFactoryCarSettings, modifier = Modifier.fillMaxWidth()) {
                Text(strings.carSettingsLabel)
            }
        }

        // Right: Telemetry, Seatbelt, Cache-Aware TPMS, Lights, OBD-II, CVT Reference
        LazyColumn(
            modifier = Modifier
                .weight(1.3f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                SectionCard(
                    when (lang) {
                        AppLanguage.AR -> "منظومة الدفع والأمان (قراءة CAN فقط)"
                        AppLanguage.EN -> "Power & Drivetrain (Read-Only CAN)"
                        AppLanguage.FA -> "سیستم محرکه و ایمنی (خواندن CAN)"
                    }
                ) {
                    val pwrLabel = when (vehicleState.powerMode.value) {
                        PowerMode.IGNITION_ON -> strings.ignitionOn
                        PowerMode.ACC -> strings.accOn
                        PowerMode.CRANKING -> strings.cranking
                        PowerMode.OFF -> strings.powerOff
                        else -> "--"
                    }
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "وضع الطاقة"
                            AppLanguage.EN -> "Power Mode"
                            AppLanguage.FA -> "وضعیت سوئیچ"
                        },
                        pwrLabel
                    )
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "حالة المحرك"
                            AppLanguage.EN -> "Engine State"
                            AppLanguage.FA -> "وضعیت موتور"
                        },
                        when (vehicleState.engineRunning.value) {
                            EngineRunningState.RUNNING -> strings.engineRunning
                            EngineRunningState.STOPPED -> strings.engineStopped
                            else -> strings.engineUnknown
                        }
                    )
                    InfoRow(
                        strings.seatbeltTitle,
                        when (vehicleState.driverSeatbelt.value) {
                            SeatbeltState.BUCKLED -> strings.seatbeltBuckled
                            SeatbeltState.UNBUCKLED -> strings.seatbeltUnbuckled
                            else -> "—"
                        },
                        valueColor = when (vehicleState.driverSeatbelt.value) {
                            SeatbeltState.BUCKLED -> CockpitColors.StatusGood
                            SeatbeltState.UNBUCKLED -> CockpitColors.StatusCritical
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "ناقل الحركة / سبورت"
                            AppLanguage.EN -> "Gear / Sport"
                            AppLanguage.FA -> "دنده / اسپرت"
                        },
                        "${vehicleState.gear.value?.name ?: "?"} ${vehicleState.sportStep?.let { "S$it" } ?: ""}".trim()
                    )
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "نسبة CVT الكلية"
                            AppLanguage.EN -> "Overall Ratio"
                            AppLanguage.FA -> "نسبت کلی CVT"
                        },
                        vehicleState.overallRatio.value?.toString() ?: "--"
                    )
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "الوضع الشتوي"
                            AppLanguage.EN -> "Winter Mode"
                            AppLanguage.FA -> "حالت زمستانی"
                        },
                        if (vehicleState.winterModeOn.value == true) onLabel else offLabel
                    )
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "القفل المركزي"
                            AppLanguage.EN -> "Central Lock"
                            AppLanguage.FA -> "قفل مرکزی"
                        },
                        when (vehicleState.centralLocked.value) {
                            true -> strings.centralLocked
                            false -> strings.centralUnlocked
                            null -> strings.unavailable
                        }
                    )
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "قفل الأطفال"
                            AppLanguage.EN -> "Child Lock"
                            AppLanguage.FA -> "قفل کودک"
                        },
                        if (vehicleState.childLockOn.value == true) onLabel else offLabel
                    )
                    InfoRow(
                        "${strings.odometer} (ICM)",
                        vehicleState.odometerIcmKm.value?.let { NumeralFormatter.formatDigits(String.format("%.1f km", it), settings.numeralStyle) } ?: "--"
                    )
                    InfoRow(
                        "${strings.odometer} (BCM)",
                        vehicleState.odometerBcmKm.value?.let { NumeralFormatter.formatDigits(String.format("%.1f km", it), settings.numeralStyle) } ?: "--"
                    )
                    if (vehicleState.odometerMismatch) {
                        Text(
                            text = when (lang) {
                                AppLanguage.AR -> "تنبيه: يوجد اختلاف بين قراءة عداد BCM و ICM"
                                AppLanguage.EN -> "Warning: BCM/ICM odometer discrepancy detected"
                                AppLanguage.FA -> "هشدار: اختلاف بین کیلومترشمار BCM و ICM"
                            },
                            color = CockpitColors.StatusWarning
                        )
                    }
                }
            }

            item {
                SectionCard(strings.tpmsTitle) {
                    if (!vehicleState.tpms.systemConfigured && !vehicleState.tpms.hasAnyReadablePressure) {
                        Text(strings.tpmsUnconfigured, color = CockpitColors.StatusMuted)
                    } else {
                        vehicleState.tpms.wheels.forEach { w ->
                            val wheelLabel = when (lang) {
                                AppLanguage.AR -> when (w.position) {
                                    WheelPosition.FL -> "الأمامي الأيسر"
                                    WheelPosition.FR -> "الأمامي الأيمن"
                                    WheelPosition.RL -> "الخلفي الأيسر"
                                    WheelPosition.RR -> "الخلفي الأيمن"
                                }
                                AppLanguage.FA -> when (w.position) {
                                    WheelPosition.FL -> "جلو چپ"
                                    WheelPosition.FR -> "جلو راست"
                                    WheelPosition.RL -> "عقب چپ"
                                    WheelPosition.RR -> "عقب راست"
                                }
                                AppLanguage.EN -> w.position.name
                            }
                            val p = when {
                                w.sensorError -> "--"
                                w.pressureBar != null -> NumeralFormatter.formatPressure(w.pressureBar, settings.pressureUnit, settings.numeralStyle)
                                else -> "--"
                            }
                            val t = if (w.temperatureC != null) {
                                NumeralFormatter.formatTemp(w.temperatureC.toDouble(), settings.useFahrenheit, settings.numeralStyle)
                            } else "--"
                            val statusText = strings.tpmsWheelConditionLabel(w)
                            val col = when {
                                w.sensorError || w.airLeakError || w.pressureStatus == 1 || w.pressureStatus == 4 -> CockpitColors.StatusCritical
                                w.pressureStatus == 2 || w.pressureStatus == 3 || w.lowBattery || (w.isCached && w.pressureBar != null) -> CockpitColors.StatusWarning
                                w.isReady -> CockpitColors.StatusGood
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            InfoRow(wheelLabel, "$p • $t • $statusText", col)
                        }
                    }
                }
            }

            item {
                SectionCard(
                    when (lang) {
                        AppLanguage.AR -> "الإنارة الخارجية (إطار CAN 963)"
                        AppLanguage.EN -> "Exterior Lighting Outputs (Frame 963)"
                        AppLanguage.FA -> "روشنایی بیرونی (فریم CAN 963)"
                    }
                ) {
                    val l = vehicleState.lights
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "النهاري DRL / الوضع"
                            AppLanguage.EN -> "DRL / Position"
                            AppLanguage.FA -> "دی‌لایت / کوچک"
                        },
                        "${if (l.drl) onLabel else offLabel} / ${if (l.positionLamp) onLabel else offLabel}"
                    )
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "الضوء الواطي / العالي"
                            AppLanguage.EN -> "Low / High Beam"
                            AppLanguage.FA -> "نور پایین / بالا"
                        },
                        "${if (l.lowBeam) onLabel else offLabel} / ${if (l.highBeam) onLabel else offLabel}"
                    )
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "كشاف الضباب أمامي / خلفي"
                            AppLanguage.EN -> "Front / Rear Fog"
                            AppLanguage.FA -> "مه‌شکن جلو / عقب"
                        },
                        "${if (l.frontFog) onLabel else offLabel} / ${if (l.rearFog) onLabel else offLabel}"
                    )
                    InfoRow(
                        when (lang) {
                            AppLanguage.AR -> "مزيل الضباب الخلفي"
                            AppLanguage.EN -> "Rear Defroster"
                            AppLanguage.FA -> "گرم‌کن شیشه عقب"
                        },
                        if (l.rearDefroster) onLabel else offLabel
                    )
                }
            }

            item {
                SectionCard(strings.obdTitle) {
                    Text(
                        text = strings.obdStatusText(obdState.statusCode, obdState.statusDetail, lang),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onDiscoverObd) { Text(strings.discoverObdBtn) }
                        OutlinedButton(onClick = onConnectWifiObd) { Text(strings.connectWifiObdBtn) }
                        if (obdState.isConnected) {
                            OutlinedButton(onClick = onDisconnectObd) { Text(strings.disconnectBtn) }
                        }
                    }
                    obdState.discoveredAdapters.forEach { ep ->
                        Text("• $ep", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            item {
                SectionCard(
                    when (lang) {
                        AppLanguage.AR -> "مرجع ناقل الحركة CVT والسلامة"
                        AppLanguage.EN -> "CVT Selector & Safety Reference"
                        AppLanguage.FA -> "راهنمای گیربکس CVT و ایمنی"
                    }
                ) {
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
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = valueColor)
    }
}
