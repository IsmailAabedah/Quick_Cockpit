package com.example.ui.screens

import com.example.ui.touch.rememberTouchFeedbackInteractionSource

import com.example.ui.touch.touchFeedbackClickable
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AirlineSeatReclineNormal
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.CockpitRoute
import com.example.QuickCockpitApplication
import com.example.model.ActiveAlert
import com.example.model.sortActiveAlertsForDisplay
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.DashboardLayoutType
import com.example.model.EngineRunningState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.OdometerPreference
import com.example.model.SeatbeltState
import com.example.model.SignalStatus
import com.example.model.SpeedUnit
import com.example.model.TpmsWheelState
import com.example.model.VehicleState
import com.example.ui.components.AdaptiveSpeedometer
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitInlineDataRow
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.GearSelectorStrip
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.MediaCard
import com.example.ui.components.QuickSpriteVehicleViewport
import com.example.ui.components.hasLowOrAlertTire
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import kotlinx.coroutines.delay
import java.util.Locale

internal fun selectDashboardAlert(alerts: List<ActiveAlert>): ActiveAlert? =
    sortActiveAlertsForDisplay(alerts).firstOrNull()

@Composable
fun DashboardScreen(
    vehicleState: VehicleState,
    mediaState: MediaState,
    liveTrip: LiveTripMetrics,
    settings: LauncherSettings,
    previewLayout: DashboardLayoutType?,
    strings: CockpitStrings,
    loadAppIcon: (String, String) -> Bitmap?,
    onApplyPreview: (DashboardLayoutType) -> Unit,
    onCancelPreview: () -> Unit,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchNav: () -> Unit,
    onLaunchPhoneLink: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier = Modifier,
    preferredNavApp: AppInfo? = null,
    connectivity: ConnectivityState = ConnectivityState(),
    onMediaStop: () -> Unit = {}
) {
    val activeLayout = previewLayout ?: settings.layout
    val unitLabel = if (settings.speedUnit == SpeedUnit.MPH) strings.speedUnitMph else strings.speedUnitKmh
    val odoKm = when (settings.odometerPreference) {
        OdometerPreference.BCM_ONLY -> vehicleState.odometerBcmKm.value
        OdometerPreference.ICM_ONLY -> vehicleState.odometerIcmKm.value
        OdometerPreference.AUTO_ICM_FIRST -> vehicleState.odometerIcmKm.value ?: vehicleState.odometerBcmKm.value
    }

    // Consume the single canonical viewport measured by CockpitPageViewport.
    // Re-measuring here would use a descendant density and could classify the same
    // physical route height differently from every other screen.
    val dashboardMetrics = LocalCockpitMetrics.current
    Column(
        modifier = modifier.fillMaxSize().testTag("dashboard_home_viewport"),
        verticalArrangement = Arrangement.spacedBy(dashboardMetrics.sectionGap)
    ) {
                if (previewLayout != null) {
                    val previewName = when (settings.language) {
                        AppLanguage.AR -> when (previewLayout) {
                            DashboardLayoutType.LUXURY_COCKPIT -> "كوكبيت فاخرة"
                            DashboardLayoutType.SPORT_DIGITAL -> "رياضية رقمية"
                            DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "كلاسيكية متناظرة"
                            DashboardLayoutType.MINIMAL_DRIVE -> "قيادة هادئة"
                            DashboardLayoutType.INFORMATION_TRIP -> "المعلومات والرحلة"
                            DashboardLayoutType.WIDE_MEDIA -> "الوسائط والملاحة"
                        }
                        AppLanguage.FA -> when (previewLayout) {
                            DashboardLayoutType.LUXURY_COCKPIT -> "کاکپیت لوکس"
                            DashboardLayoutType.SPORT_DIGITAL -> "اسپرت دیجیتال"
                            DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "کلاسیک خودرویی"
                            DashboardLayoutType.MINIMAL_DRIVE -> "رانندگی خلوت"
                            DashboardLayoutType.INFORMATION_TRIP -> "اطلاعات سفر"
                            DashboardLayoutType.WIDE_MEDIA -> "رسانه و مسیریابی"
                        }
                        AppLanguage.EN -> previewLayout.name.replace('_', ' ')
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), MaterialTheme.shapes.small)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("dashboard_layout_preview_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${strings.previewLayout}: $previewName",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onCancelPreview, interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.cancelPreview) }
                            Button(onClick = { onApplyPreview(previewLayout) }, interactionSource = rememberTouchFeedbackInteractionSource()) { Text(strings.applyLayout) }
                        }
                    }
                }
        
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    PremiumHomeDashboard(
                        vehicle = vehicleState,
                        media = mediaState,
                        trip = liveTrip,
                        odoKm = odoKm,
                        preferredNavApp = preferredNavApp,
                        connectivity = connectivity,
                        settings = settings,
                        strings = strings,
                        unitLabel = unitLabel,
                        loadAppIcon = loadAppIcon,
                        onSelectMediaSource = onSelectMediaSource,
                        onPlayPause = onPlayPause,
                        onStop = onMediaStop,
                        onNext = onNext,
                        onPrev = onPrev,
                        onOpenFactoryMedia = onOpenFactoryMedia,
                        onLaunchNav = onLaunchNav,
                        onLaunchPhoneLink = onLaunchPhoneLink,
                        onNavigate = onNavigate,
                        layoutType = activeLayout
                    )
        
                }
    }
}

@Composable
private fun engineStatusLabel(vehicle: VehicleState, strings: CockpitStrings): Pair<String, Color> {
    val semantic = LocalCockpitSemanticColors.current
    return when (vehicle.engineRunning.value) {
        EngineRunningState.RUNNING -> strings.engineRunning to semantic.good
        EngineRunningState.STOPPED -> strings.engineStopped to semantic.muted
        else -> strings.engineUnknown to semantic.warning
    }
}

@Composable
private fun seatbeltStatusLabel(vehicle: VehicleState, strings: CockpitStrings): Pair<String, Color> {
    val semantic = LocalCockpitSemanticColors.current
    return when (vehicle.driverSeatbelt.value) {
        SeatbeltState.BUCKLED -> strings.seatbeltBuckled to semantic.good
        SeatbeltState.UNBUCKLED -> strings.seatbeltUnbuckled to semantic.critical
        else -> "—" to semantic.muted
    }
}

@Composable
private fun LuxuryCockpitLayout(
    vehicle: VehicleState,
    media: MediaState,
    trip: LiveTripMetrics,
    odoKm: Double?,
    preferredNavApp: AppInfo?,
    connectivity: ConnectivityState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    loadAppIcon: (String, String) -> Bitmap?,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchNav: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val semantic = LocalCockpitSemanticColors.current
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    val (engineLabel, engineColor) = engineStatusLabel(vehicle, strings)
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)
    val hasTpmsAlert = vehicle.tpms.hasLowOrAlertTire()
    val tpmsReady = vehicle.tpms.wheels.all {
        it.isReady && it.pressureBar != null && it.status == SignalStatus.LIVE
    }
    val tpmsCached = vehicle.tpms.wheels.all { it.isCached && it.pressureBar != null }
    val tpmsValue = when {
        hasTpmsAlert -> when (settings.language) {
            AppLanguage.AR -> "تنبيه"
            AppLanguage.FA -> "هشدار"
            AppLanguage.EN -> "Warning"
        }
        tpmsReady -> strings.tpmsStatusNormal
        tpmsCached -> strings.tpmsCachedBadge
        else -> strings.tpmsNotReady
    }
    val tpmsColor = when {
        hasTpmsAlert -> semantic.critical
        tpmsReady -> semantic.good
        tpmsCached -> semantic.warning
        else -> semantic.muted
    }
    val doorLabel = when {
        vehicle.handbrakeEngaged.value == true -> strings.handbrake
        vehicle.doors.anyOpenIncludingTrunk -> strings.doorOpenAlert
        vehicle.doors.status == SignalStatus.LIVE -> strings.doorsAllClosed
        else -> strings.unavailable
    }
    val doorColor = when {
        vehicle.handbrakeEngaged.value == true || vehicle.doors.anyOpenIncludingTrunk -> semantic.warning
        vehicle.doors.status == SignalStatus.LIVE -> semantic.good
        else -> semantic.muted
    }

    Row(
        modifier = Modifier.fillMaxSize().testTag("premium_luxury_dashboard"),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        // Driver instrument cluster: keep the existing live speed source, selected gauge style and gear decoder.
        CockpitGlassCard(
            modifier = Modifier.weight(0.88f).fillMaxHeight(),
            accentColor = primary,
            contentPadding = if (compact) 7.dp else 10.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)
            ) {
                CockpitSectionHeader(
                    title = when (settings.language) {
                        AppLanguage.AR -> "عداد السرعة"
                        AppLanguage.FA -> "سرعت‌سنج"
                        AppLanguage.EN -> "Speed"
                    },
                    badge = vehicle.speedSource.name
                )
                AdaptiveSpeedometer(
                    gaugeStyle = settings.gaugeStyle,
                    speedKmh = vehicle.speedKmh.value,
                    speedUnit = settings.speedUnit,
                    speedSource = vehicle.speedSource,
                    numeralStyle = settings.numeralStyle,
                    unitLabel = unitLabel,
                    modifier = Modifier.weight(1f).fillMaxWidth().testTag("dashboard_speed_gauge")
                )
                GearSelectorStrip(
                    gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                    sportStep = vehicle.sportStep,
                    numeralStyle = settings.numeralStyle,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                        .touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = engineLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = engineColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = odoKm?.let { NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f km", it), settings.numeralStyle) } ?: "--",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        // Centerpiece: the existing interactive 3D Quick model remains the live visual source for doors and lamps.
        if (settings.showVehicleGraphic) {
            val context = LocalContext.current
            val diagnostics = remember(context) {
                (context.applicationContext as? QuickCockpitApplication)?.diagnostics
            }
            CockpitGlassCard(
                modifier = Modifier.weight(1.18f).fillMaxHeight(),
                accentColor = if (hasTpmsAlert) semantic.critical else primary,
                highlighted = hasTpmsAlert,
                contentPadding = if (compact) 6.dp else 8.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)
                ) {
                    CockpitSectionHeader(
                        title = when (settings.language) {
                            AppLanguage.AR -> "حالة السيارة"
                            AppLanguage.FA -> "وضعیت خودرو"
                            AppLanguage.EN -> "Vehicle status"
                        },
                        badge = engineLabel,
                        badgeColor = engineColor
                    )
                    QuickSpriteVehicleViewport(
                        vehicleState = vehicle,
                        animationIntensity = settings.animationIntensity,
                        language = settings.language,
                        diagnostics = diagnostics,
                        showHudOverlay = true,
                        onTap = { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                    )
                    if (settings.homeShowSensors) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            CompactVehicleStatusChip(
                                icon = {
                                    Icon(
                                        when (vehicle.centralLocked.value) {
                                            true -> Icons.Filled.Lock
                                            false -> Icons.Filled.LockOpen
                                            null -> Icons.Filled.DirectionsCar
                                        },
                                        contentDescription = null,
                                        tint = doorColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = when (settings.language) {
                                    AppLanguage.AR -> "الأبواب"
                                    AppLanguage.FA -> "درها"
                                    AppLanguage.EN -> "Doors"
                                },
                                subLabel = doorLabel,
                                valueColor = doorColor,
                                modifier = Modifier.weight(1.08f).touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                            )
                            CompactVehicleStatusChip(
                                icon = {
                                    Icon(
                                        Icons.Filled.AirlineSeatReclineNormal,
                                        contentDescription = null,
                                        tint = beltColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = strings.seatbeltTitle,
                                subLabel = beltLabel,
                                valueColor = beltColor,
                                modifier = Modifier.weight(0.92f).touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                            )
                            CompactVehicleStatusChip(
                                icon = {
                                    Icon(
                                        if (hasTpmsAlert) Icons.Filled.Warning else Icons.Filled.DirectionsCar,
                                        contentDescription = null,
                                        tint = tpmsColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = "TPMS",
                                subLabel = tpmsValue,
                                valueColor = tpmsColor,
                                modifier = Modifier.weight(0.90f).touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                            )
                        }
                    }
                }
            }
        }

        // Right comfort zone: navigation, source switching + transport controls, trip glance and pinned apps.
        Column(
            modifier = Modifier.weight(1.04f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            if (settings.homeShowNavShortcut) {
                ThemeNavQuickCard(
                    preferredNavApp = preferredNavApp,
                    gpsHasFix = connectivity.gpsHasFix,
                    gpsEnabled = connectivity.gpsEnabled,
                    strings = strings,
                    loadAppIcon = loadAppIcon,
                    onLaunchNav = onLaunchNav,
                    onOpenNavHub = { onNavigate(CockpitRoute.NAVIGATION) }
                )
            }

            if (settings.showMediaCard) {
                MediaCard(
                    mediaState = media,
                    strings = strings,
                    onSelectSource = onSelectMediaSource,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrev = onPrev,
                    onOpenFactory = onOpenFactoryMedia,
                    onStop = onStop,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            } else if (settings.showTripCard) {
                CockpitGlassCard(
                    modifier = Modifier.weight(1f).fillMaxWidth().touchFeedbackClickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) },
                    contentPadding = if (compact) 8.dp else 10.dp
                ) {
                    CockpitSectionHeader(
                        title = strings.tripCurrent,
                        badge = when (settings.language) {
                            AppLanguage.AR -> "ملخص"
                            AppLanguage.FA -> "خلاصه"
                            AppLanguage.EN -> "Summary"
                        }
                    )
                    Spacer(Modifier.weight(1f))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MetricTile(
                            label = strings.tripDistance,
                            value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", trip.distanceKm), settings.numeralStyle),
                            modifier = Modifier.weight(1f)
                        )
                        MetricTile(
                            label = strings.tripAvgSpeed,
                            value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", trip.averageSpeedKmh), settings.numeralStyle),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (settings.showMediaCard && settings.showTripCard) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (compact) 34.dp else 38.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f), MaterialTheme.shapes.small)
                        .touchFeedbackClickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.tripCurrent,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    CockpitInlineDataRow(
                        items = listOf(
                            NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", trip.distanceKm), settings.numeralStyle),
                            NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f %s", trip.averageSpeedKmh, unitLabel), settings.numeralStyle)
                        ),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        color = primary,
                        fontWeight = FontWeight.Bold,
                        separatorHeight = 11.dp,
                        itemGap = 5.dp
                    )
                }
            }

        }
    }
}
@Composable
private fun SportDigitalLayout(
    vehicle: VehicleState,
    media: MediaState,
    trip: LiveTripMetrics,
    odoKm: Double?,
    preferredNavApp: AppInfo?,
    connectivity: ConnectivityState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    loadAppIcon: (String, String) -> Bitmap?,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchNav: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val (engLabel, engColor) = engineStatusLabel(vehicle, strings)
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)
    val hasTpmsAlert = vehicle.tpms.hasLowOrAlertTire()

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        // Left Sport Cluster: Segmented Digital Speedometer + Gear + Engine & Seatbelt Bar
        Column(
            modifier = Modifier.weight(1.06f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            AdaptiveSpeedometer(
                gaugeStyle = settings.gaugeStyle,
                speedKmh = vehicle.speedKmh.value,
                speedUnit = settings.speedUnit,
                speedSource = vehicle.speedSource,
                numeralStyle = settings.numeralStyle,
                unitLabel = unitLabel,
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("dashboard_speed_gauge")
            )
            GearSelectorStrip(
                gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                sportStep = vehicle.sportStep,
                numeralStyle = settings.numeralStyle,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
            ) {
                MetricTile(
                    label = engLabel,
                    value = if (vehicle.handbrakeEngaged.value == true) strings.handbrake else if (vehicle.doors.anyOpenIncludingTrunk) strings.doorOpenAlert else strings.doorsAllClosed,
                    valueColor = engColor,
                    modifier = Modifier.weight(1f).touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                )
                MetricTile(
                    label = strings.seatbeltTitle,
                    value = beltLabel,
                    valueColor = beltColor,
                    modifier = Modifier.weight(0.9f).touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                    leadingIcon = {
                        Icon(Icons.Filled.AirlineSeatReclineNormal, null, tint = beltColor, modifier = Modifier.size(16.dp))
                    }
                )
            }
        }

        // Right Sport Telemetry: Trip & Speed KPIs + Nav Card + Conditional TPMS Alert + Media
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricTile(
                    label = strings.odometer,
                    value = odoKm?.let { NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", it), settings.numeralStyle) } ?: "--",
                    modifier = Modifier.weight(1f).touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                )
                MetricTile(
                    label = strings.tripDistance,
                    value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", trip.distanceKm), settings.numeralStyle),
                    modifier = Modifier.weight(1f).touchFeedbackClickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
                )
                MetricTile(
                    label = strings.tripMaxSpeed,
                    value = NumeralFormatter.formatDigits("${trip.maxSpeedKmh}", settings.numeralStyle),
                    modifier = Modifier.weight(0.85f).touchFeedbackClickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
                )
            }

            ThemeNavQuickCard(
                preferredNavApp = preferredNavApp,
                gpsHasFix = connectivity.gpsHasFix,
                gpsEnabled = connectivity.gpsEnabled,
                strings = strings,
                loadAppIcon = loadAppIcon,
                onLaunchNav = onLaunchNav,
                onOpenNavHub = { onNavigate(CockpitRoute.NAVIGATION) }
            )


            if (settings.showMediaCard) {
                MediaCard(
                    mediaState = media,
                    strings = strings,
                    onSelectSource = onSelectMediaSource,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrev = onPrev,
                    onOpenFactory = onOpenFactoryMedia,
                    onStop = onStop,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ClassicAutomotiveLayout(
    vehicle: VehicleState,
    media: MediaState,
    trip: LiveTripMetrics,
    odoKm: Double?,
    preferredNavApp: AppInfo?,
    connectivity: ConnectivityState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    loadAppIcon: (String, String) -> Bitmap?,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchNav: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val semantic = LocalCockpitSemanticColors.current
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val (engLabel, engColor) = engineStatusLabel(vehicle, strings)
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)
    val hasTpmsAlert = vehicle.tpms.hasLowOrAlertTire()

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Dial: Classic Analog Speedometer
        CockpitGlassCard(
            modifier = Modifier.weight(0.95f).fillMaxHeight(),
            contentPadding = if (compact) 6.dp else 10.dp
        ) {
            AdaptiveSpeedometer(
                gaugeStyle = settings.gaugeStyle,
                speedKmh = vehicle.speedKmh.value,
                speedUnit = settings.speedUnit,
                speedSource = vehicle.speedSource,
                numeralStyle = settings.numeralStyle,
                unitLabel = unitLabel,
                modifier = Modifier.fillMaxSize().testTag("dashboard_speed_gauge")
            )
        }

        // Center Twin-Tower Gauge: Gear + Engine + Seatbelt + Doors/Lock + Nav Shortcut
        CockpitGlassCard(
            modifier = Modifier
                .weight(0.92f)
                .fillMaxHeight()
                .touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
            contentPadding = if (compact) 6.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                GearSelectorStrip(
                    gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                    sportStep = vehicle.sportStep,
                    numeralStyle = settings.numeralStyle
                )
                CockpitStatusPill(label = engLabel, color = engColor)
                Text(
                    text = "${strings.seatbeltTitle}: $beltLabel",
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = beltColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${strings.odometer}: ${odoKm?.let { NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f km", it), settings.numeralStyle) } ?: "--"}",
                    style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (vehicle.handbrakeEngaged.value == true) strings.handbrake else if (vehicle.doors.anyOpenIncludingTrunk) strings.doorOpenAlert else strings.doorsAllClosed,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (vehicle.handbrakeEngaged.value == true || vehicle.doors.anyOpenIncludingTrunk) semantic.warning else semantic.good,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                OutlinedButton(
                    onClick = onLaunchNav,
                    modifier = Modifier.fillMaxWidth().height(if (compact) 36.dp else 42.dp).testTag("classic_nav_button"),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Icon(Icons.Filled.Navigation, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(preferredNavApp?.label ?: strings.navigateNow, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Right Dial: Trip Hero + Conditional TPMS Alert + Media Control
        Column(
            modifier = Modifier.weight(1.08f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            CockpitGlassCard(
                modifier = Modifier.fillMaxWidth().touchFeedbackClickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) },
                accentColor = MaterialTheme.colorScheme.primary,
                contentPadding = if (compact) 8.dp else 10.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(strings.tripCurrent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "${strings.tripAvgSpeed}: ${NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", trip.averageSpeedKmh), settings.numeralStyle)} $unitLabel",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", trip.distanceKm), settings.numeralStyle),
                        fontFamily = DigitalSpeedFontFamily,
                        fontSize = if (compact) 22.sp else 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }


            if (settings.showMediaCard) {
                MediaCard(
                    mediaState = media,
                    strings = strings,
                    onSelectSource = onSelectMediaSource,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrev = onPrev,
                    onOpenFactory = onOpenFactoryMedia,
                    onStop = onStop,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MinimalDriveLayout(
    vehicle: VehicleState,
    media: MediaState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchNav: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }
    val semantic = LocalCockpitSemanticColors.current
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeight
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)
    val hasTpmsAlert = vehicle.tpms.hasLowOrAlertTire()

    CockpitGlassCard(
        modifier = Modifier.fillMaxSize(),
        contentPadding = if (compact) 7.dp else 14.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = NumeralFormatter.formatTime(nowMs, settings.use24HourClock, settings.numeralStyle),
                    fontFamily = DigitalSpeedFontFamily,
                    fontSize = if (compact) 20.sp else 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CockpitStatusPill(
                        label = beltLabel,
                        color = beltColor,
                        modifier = Modifier.touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                    )
                    if (hasTpmsAlert) {
                        CockpitStatusPill(
                            label = strings.tpmsTitle,
                            color = semantic.critical,
                            modifier = Modifier.touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                        )
                    }
                    CockpitStatusPill(
                        label = strings.navigateNow,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.touchFeedbackClickable(onClick = onLaunchNav).testTag("minimal_nav_button"),
                        icon = {
                            Icon(Icons.Filled.Navigation, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(13.dp))
                        }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = NumeralFormatter.formatSpeed(vehicle.speedKmh.value, settings.speedUnit, settings.numeralStyle),
                        fontFamily = DigitalSpeedFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 36.sp else 84.sp,
                        lineHeight = if (compact) 38.sp else 90.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = unitLabel,
                        style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                GearSelectorStrip(
                    gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                    sportStep = vehicle.sportStep,
                    numeralStyle = settings.numeralStyle
                )
            }

            if (settings.showMediaCard) {
                MediaCard(
                    mediaState = media,
                    strings = strings,
                    onSelectSource = onSelectMediaSource,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrev = onPrev,
                    onOpenFactory = onOpenFactoryMedia,
                    onStop = onStop,
                    modifier = Modifier.fillMaxWidth(if (compact) 0.98f else 0.86f)
                )
            }
        }
    }
}

@Composable
private fun InformationTripLayout(
    vehicle: VehicleState,
    media: MediaState,
    trip: LiveTripMetrics,
    odoKm: Double?,
    preferredNavApp: AppInfo?,
    connectivity: ConnectivityState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    loadAppIcon: (String, String) -> Bitmap?,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchNav: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val semantic = LocalCockpitSemanticColors.current
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)
    val hasTpmsAlert = vehicle.tpms.hasLowOrAlertTire()

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile(
                    label = unitLabel,
                    value = NumeralFormatter.formatSpeed(vehicle.speedKmh.value, settings.speedUnit, settings.numeralStyle),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = strings.navVehicle,
                    value = vehicle.gear.value?.name ?: "?",
                    modifier = Modifier.weight(0.75f)
                )
            }
            MetricTile(
                label = strings.odometer,
                value = odoKm?.let { NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", it), settings.numeralStyle) } ?: "--",
                modifier = Modifier.fillMaxWidth().touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
            )
            MetricTile(
                label = strings.tripCurrent,
                value = "",
                modifier = Modifier.fillMaxWidth().touchFeedbackClickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) },
                valueContent = {
                    CockpitInlineDataRow(
                        items = listOf(
                            NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", trip.distanceKm), settings.numeralStyle),
                            NumeralFormatter.formatDuration(trip.ignitionElapsedSec, settings.numeralStyle)
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = if (LocalCockpitMetrics.current.isCompactHeadUnit) 13.sp else 15.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        separatorHeight = 10.dp,
                        itemGap = 5.dp
                    )
                }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile(
                    label = strings.tripAvgSpeed,
                    value = "${NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", trip.averageSpeedKmh), settings.numeralStyle)} $unitLabel",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = strings.seatbeltTitle,
                    value = beltLabel,
                    valueColor = beltColor,
                    modifier = Modifier.weight(1f).touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                )
            }
        }

        Column(
            modifier = Modifier.weight(1.22f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            ThemeNavQuickCard(
                preferredNavApp = preferredNavApp,
                gpsHasFix = connectivity.gpsHasFix,
                gpsEnabled = connectivity.gpsEnabled,
                strings = strings,
                loadAppIcon = loadAppIcon,
                onLaunchNav = onLaunchNav,
                onOpenNavHub = { onNavigate(CockpitRoute.NAVIGATION) }
            )

            // Conditional TPMS Grid ONLY if tire pressure is low/alerting; otherwise rich Live Telemetry Matrix!
            if (hasTpmsAlert) {
                CockpitGlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                    accentColor = semantic.critical,
                    highlighted = true,
                    contentPadding = if (compact) 8.dp else 10.dp
                ) {
                    CockpitSectionHeader(
                        title = strings.tpmsTitle,
                        badge = "!",
                        badgeColor = semantic.critical
                    )
                    Spacer(Modifier.height(6.dp))
                    TpmsGrid(vehicle, settings, strings)
                }
            } else {
                CockpitGlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .touchFeedbackClickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) },
                    contentPadding = if (compact) 8.dp else 10.dp
                ) {
                    CockpitSectionHeader(
                        title = strings.tripCurrent,
                        badge = strings.navVehicle
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile(
                            label = strings.tripMaxSpeed,
                            value = "${NumeralFormatter.formatDigits("${trip.maxSpeedKmh}", settings.numeralStyle)} $unitLabel",
                            modifier = Modifier.weight(1f),
                            leadingIcon = { Icon(Icons.Filled.Speed, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)) }
                        )
                        MetricTile(
                            label = strings.tripEngineTime,
                            value = NumeralFormatter.formatDuration(trip.engineRunningSec, settings.numeralStyle),
                            modifier = Modifier.weight(1f),
                            leadingIcon = { Icon(Icons.Filled.Timer, null, tint = semantic.good, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
            }

            if (settings.showMediaCard) {
                MediaCard(
                    mediaState = media,
                    strings = strings,
                    onSelectSource = onSelectMediaSource,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrev = onPrev,
                    onOpenFactory = onOpenFactoryMedia,
                    onStop = onStop,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun WideMediaLayout(
    vehicle: VehicleState,
    media: MediaState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    loadAppIcon: (String, String) -> Bitmap?,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchNav: () -> Unit,
    onLaunchPhoneLink: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val (engLabel, engColor) = engineStatusLabel(vehicle, strings)
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)
    val hasTpmsAlert = vehicle.tpms.hasLowOrAlertTire()

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)) {
        Column(
            modifier = Modifier.weight(1.42f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            MediaCard(
                mediaState = media,
                strings = strings,
                onSelectSource = onSelectMediaSource,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrev = onPrev,
                onOpenFactory = onOpenFactoryMedia,
                onStop = onStop,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onLaunchNav,
                    modifier = Modifier.weight(1f).height(if (compact) 40.dp else 48.dp).testTag("wide_nav_button"),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(strings.navigateNow, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onLaunchPhoneLink,
                    modifier = Modifier.weight(1f).height(if (compact) 40.dp else 48.dp).testTag("wide_phonelink_button"),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                interactionSource = rememberTouchFeedbackInteractionSource()) {
                    Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(strings.phoneLinkLaunch, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        CockpitGlassCard(
            modifier = Modifier
                .weight(0.96f)
                .fillMaxHeight()
                .touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
            contentPadding = if (compact) 8.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                Text(
                    text = NumeralFormatter.formatSpeed(vehicle.speedKmh.value, settings.speedUnit, settings.numeralStyle),
                    fontFamily = DigitalSpeedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 48.sp else 58.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(text = unitLabel, style = MaterialTheme.typography.bodyMedium)
                GearSelectorStrip(
                    gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                    sportStep = vehicle.sportStep,
                    numeralStyle = settings.numeralStyle
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CockpitStatusPill(label = engLabel, color = engColor)
                    CockpitStatusPill(label = beltLabel, color = beltColor)
                }
            }
        }
    }
}

@Composable
private fun CompactVehicleStatusChip(
    icon: @Composable () -> Unit,
    label: String,
    subLabel: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .border(1.dp, valueColor.copy(alpha = 0.35f), MaterialTheme.shapes.small)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        icon()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelMedium,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    leadingIcon: (@Composable () -> Unit)? = null,
    valueContent: (@Composable () -> Unit)? = null
) {
    val compact = LocalCockpitMetrics.current.isCompactHeadUnit
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
                    )
                )
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), MaterialTheme.shapes.small)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (leadingIcon != null) leadingIcon()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontSize = if (compact) 10.sp else 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (valueContent != null) {
                valueContent()
            } else {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = if (compact) 13.sp else 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Shown ONLY on Dashboard themes when a tire actually has a low/abnormal pressure or sensor/leak fault.
 */
@Composable
private fun TpmsGrid(vehicle: VehicleState, settings: LauncherSettings, strings: CockpitStrings) {
    val wheels = vehicle.tpms.wheels
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TpmsCell(wheels[0], settings, strings, Modifier.weight(1f))
            TpmsCell(wheels[1], settings, strings, Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TpmsCell(wheels[2], settings, strings, Modifier.weight(1f))
            TpmsCell(wheels[3], settings, strings, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TpmsCell(w: TpmsWheelState, settings: LauncherSettings, strings: CockpitStrings, modifier: Modifier) {
    val semantic = LocalCockpitSemanticColors.current
    val bg = when {
        w.sensorError || w.airLeakError || (w.isReady && w.hasWarning) -> semantic.critical.copy(alpha = 0.18f)
        w.isCached && w.pressureBar != null -> semantic.warning.copy(alpha = 0.16f)
        w.isReady -> semantic.good.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val wheelTitle = when (settings.language) {
        AppLanguage.AR -> when (w.position) {
            com.example.model.WheelPosition.FL -> "أ.يسار"
            com.example.model.WheelPosition.FR -> "أ.يمين"
            com.example.model.WheelPosition.RL -> "خ.يسار"
            com.example.model.WheelPosition.RR -> "خ.يمين"
        }
        else -> w.position.name
    }
    val condLabel = strings.tpmsWheelConditionLabel(w)
    val condColor = when {
        w.sensorError || w.airLeakError || w.pressureStatus == 1 || w.pressureStatus == 4 -> semantic.critical
        w.pressureStatus == 2 || w.pressureStatus == 3 || w.lowBattery || (w.isCached && w.pressureBar != null) -> semantic.warning
        w.isReady -> semantic.good
        else -> semantic.muted
    }
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(bg)
            .border(1.dp, condColor.copy(alpha = 0.35f), MaterialTheme.shapes.small)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(wheelTitle, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(condLabel, style = MaterialTheme.typography.labelMedium, color = condColor)
        }
        Text(
            text = when {
                w.sensorError -> "--"
                w.pressureBar != null -> NumeralFormatter.formatPressure(w.pressureBar, settings.pressureUnit, settings.numeralStyle)
                else -> "--"
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}
