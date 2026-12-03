package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.example.model.AlertSeverity
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.DashboardLayoutType
import com.example.model.EngineRunningState
import com.example.model.GearPosition
import com.example.model.HomeDashboardModule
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
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.GearSelectorStrip
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.MediaCard
import com.example.ui.components.QuickSpriteVehicleViewport
import com.example.ui.components.hasLowOrAlertTire
import com.example.ui.components.isAlertingOnDashboard
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun DashboardScreen(
    vehicleState: VehicleState,
    mediaState: MediaState,
    liveTrip: LiveTripMetrics,
    activeAlerts: List<ActiveAlert>,
    pinnedApps: List<AppInfo>,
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
    onLaunchApp: (AppInfo) -> Unit,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier = Modifier,
    preferredNavApp: AppInfo? = null,
    connectivity: ConnectivityState = ConnectivityState(),
    onMediaStop: () -> Unit = {}
) {
    val activeLayout = previewLayout ?: settings.layout
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val unitLabel = if (settings.speedUnit == SpeedUnit.MPH) strings.speedUnitMph else strings.speedUnitKmh
    val odoKm = when (settings.odometerPreference) {
        OdometerPreference.BCM_ONLY -> vehicleState.odometerBcmKm.value
        OdometerPreference.ICM_ONLY -> vehicleState.odometerIcmKm.value
        OdometerPreference.AUTO_ICM_FIRST -> vehicleState.odometerIcmKm.value ?: vehicleState.odometerBcmKm.value
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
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
                    DashboardLayoutType.CUSTOM_LAYOUT -> "تخطيطي الخاص"
                }
                AppLanguage.FA -> when (previewLayout) {
                    DashboardLayoutType.LUXURY_COCKPIT -> "کاکپیت لوکس"
                    DashboardLayoutType.SPORT_DIGITAL -> "اسپرت دیجیتال"
                    DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "کلاسیک خودرویی"
                    DashboardLayoutType.MINIMAL_DRIVE -> "رانندگی خلوت"
                    DashboardLayoutType.INFORMATION_TRIP -> "اطلاعات سفر"
                    DashboardLayoutType.WIDE_MEDIA -> "رسانه و مسیریابی"
                    DashboardLayoutType.CUSTOM_LAYOUT -> "چیدمان دلخواه"
                }
                AppLanguage.EN -> if (previewLayout == DashboardLayoutType.CUSTOM_LAYOUT) "MY LAYOUT" else previewLayout.name.replace('_', ' ')
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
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
                    OutlinedButton(onClick = onCancelPreview) { Text(strings.cancelPreview) }
                    Button(onClick = { onApplyPreview(previewLayout) }) { Text(strings.applyLayout) }
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val topAlert = activeAlerts.firstOrNull()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = if (topAlert != null) 34.dp else 0.dp)
            ) {
            when (activeLayout) {
                DashboardLayoutType.SPORT_DIGITAL -> SportDigitalLayout(
                    vehicleState, mediaState, liveTrip, odoKm, preferredNavApp, connectivity, settings, strings, unitLabel,
                    loadAppIcon, onSelectMediaSource, onPlayPause, onMediaStop, onNext, onPrev, onOpenFactoryMedia, onLaunchNav, onNavigate
                )
                DashboardLayoutType.LUXURY_COCKPIT -> LuxuryCockpitLayout(
                    vehicleState, mediaState, liveTrip, odoKm, pinnedApps, preferredNavApp, connectivity, settings, strings, unitLabel,
                    loadAppIcon, onSelectMediaSource, onPlayPause, onMediaStop, onNext, onPrev, onOpenFactoryMedia, onLaunchNav, onLaunchApp, onNavigate
                )
                DashboardLayoutType.CLASSIC_AUTOMOTIVE -> ClassicAutomotiveLayout(
                    vehicleState, mediaState, liveTrip, odoKm, preferredNavApp, connectivity, settings, strings, unitLabel,
                    loadAppIcon, onSelectMediaSource, onPlayPause, onMediaStop, onNext, onPrev, onOpenFactoryMedia, onLaunchNav, onNavigate
                )
                DashboardLayoutType.MINIMAL_DRIVE -> MinimalDriveLayout(
                    vehicleState, mediaState, settings, strings, unitLabel,
                    onSelectMediaSource, onPlayPause, onMediaStop, onNext, onPrev, onOpenFactoryMedia, onLaunchNav, onNavigate
                )
                DashboardLayoutType.INFORMATION_TRIP -> InformationTripLayout(
                    vehicleState, mediaState, liveTrip, odoKm, preferredNavApp, connectivity, settings, strings, unitLabel,
                    loadAppIcon, onSelectMediaSource, onPlayPause, onMediaStop, onNext, onPrev, onOpenFactoryMedia, onLaunchNav, onNavigate
                )
                DashboardLayoutType.WIDE_MEDIA -> WideMediaLayout(
                    vehicleState, mediaState, pinnedApps, settings, strings, unitLabel,
                    loadAppIcon, onSelectMediaSource, onPlayPause, onMediaStop, onNext, onPrev, onOpenFactoryMedia,
                    onLaunchNav, onLaunchPhoneLink, onLaunchApp, onNavigate
                )
                DashboardLayoutType.CUSTOM_LAYOUT -> CustomDashboardLayout(
                    vehicle = vehicleState,
                    media = mediaState,
                    trip = liveTrip,
                    pinnedApps = pinnedApps,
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
                    onLaunchApp = onLaunchApp,
                    onNavigate = onNavigate
                )
            }
            }

            topAlert?.let { alert ->
                val alertColor = when (alert.severity) {
                    AlertSeverity.CRITICAL -> CockpitColors.StatusCritical
                    AlertSeverity.WARNING -> CockpitColors.StatusWarning
                    AlertSeverity.INFO -> CockpitColors.StatusInfo
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .testTag("dashboard_active_alert")
                        .clip(RoundedCornerShape(11.dp))
                        .background(alertColor.copy(alpha = 0.16f))
                        .border(1.dp, alertColor.copy(alpha = 0.48f), RoundedCornerShape(11.dp))
                        .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = null, tint = alertColor, modifier = Modifier.size(15.dp))
                    Text(
                        text = alert.message,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeAlerts.size > 1) {
                        Text(
                            text = "+${activeAlerts.size - 1}",
                            style = MaterialTheme.typography.labelMedium,
                            color = alertColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

private fun engineStatusLabel(vehicle: VehicleState, strings: CockpitStrings): Pair<String, Color> {
    return when (vehicle.engineRunning.value) {
        EngineRunningState.RUNNING -> strings.engineRunning to CockpitColors.StatusGood
        EngineRunningState.STOPPED -> strings.engineStopped to CockpitColors.StatusMuted
        else -> strings.engineUnknown to CockpitColors.StatusWarning
    }
}

private fun seatbeltStatusLabel(vehicle: VehicleState, strings: CockpitStrings): Pair<String, Color> {
    return when (vehicle.driverSeatbelt.value) {
        SeatbeltState.BUCKLED -> strings.seatbeltBuckled to CockpitColors.StatusGood
        SeatbeltState.UNBUCKLED -> strings.seatbeltUnbuckled to CockpitColors.StatusCritical
        else -> "—" to CockpitColors.StatusMuted
    }
}

@Composable
private fun LuxuryCockpitLayout(
    vehicle: VehicleState,
    media: MediaState,
    trip: LiveTripMetrics,
    odoKm: Double?,
    pinnedApps: List<AppInfo>,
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
    onLaunchApp: (AppInfo) -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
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
        hasTpmsAlert -> CockpitColors.StatusCritical
        tpmsReady -> CockpitColors.StatusGood
        tpmsCached -> CockpitColors.StatusWarning
        else -> CockpitColors.StatusMuted
    }
    val doorLabel = when {
        vehicle.handbrakeEngaged.value == true -> strings.handbrake
        vehicle.doors.anyOpenIncludingTrunk -> strings.doorOpenAlert
        vehicle.doors.status == SignalStatus.LIVE -> strings.doorsAllClosed
        else -> strings.unavailable
    }
    val doorColor = when {
        vehicle.handbrakeEngaged.value == true || vehicle.doors.anyOpenIncludingTrunk -> CockpitColors.StatusWarning
        vehicle.doors.status == SignalStatus.LIVE -> CockpitColors.StatusGood
        else -> CockpitColors.StatusMuted
    }

    Row(
        modifier = Modifier.fillMaxSize().testTag("premium_luxury_dashboard"),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        // Driver instrument cluster: keep the existing live speed source, selected gauge style and gear decoder.
        CockpitGlassCard(
            modifier = Modifier.weight(0.92f).fillMaxHeight(),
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                        .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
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
                modifier = Modifier.weight(1.40f).fillMaxHeight(),
                accentColor = if (hasTpmsAlert) CockpitColors.StatusCritical else primary,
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
                            .clip(RoundedCornerShape(12.dp))
                    )
                    if (hasTpmsAlert) {
                        TpmsAlertBanner(
                            vehicle = vehicle,
                            settings = settings,
                            strings = strings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                        )
                    }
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
                                modifier = Modifier.weight(1.08f).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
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
                                modifier = Modifier.weight(0.92f).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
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
                                modifier = Modifier.weight(0.90f).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                            )
                        }
                    }
                }
            }
        }

        // Right comfort zone: navigation, source switching + transport controls, trip glance and pinned apps.
        Column(
            modifier = Modifier.weight(1.12f).fillMaxHeight(),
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
                    modifier = Modifier.weight(1f).fillMaxWidth().clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) },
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                        .clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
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
                    Text(
                        text = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km  •  %.0f %s", trip.distanceKm, trip.averageSpeedKmh, unitLabel), settings.numeralStyle),
                        style = MaterialTheme.typography.labelLarge,
                        color = primary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (settings.homeShowPinnedApps) {
                PinnedAppsDock(
                    pinnedApps = pinnedApps,
                    loadAppIcon = loadAppIcon,
                    onLaunchApp = onLaunchApp
                )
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
                    modifier = Modifier.weight(1f).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                )
                MetricTile(
                    label = strings.seatbeltTitle,
                    value = beltLabel,
                    valueColor = beltColor,
                    modifier = Modifier.weight(0.9f).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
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
                    modifier = Modifier.weight(1f).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                )
                MetricTile(
                    label = strings.tripDistance,
                    value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", trip.distanceKm), settings.numeralStyle),
                    modifier = Modifier.weight(1f).clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
                )
                MetricTile(
                    label = strings.tripMaxSpeed,
                    value = NumeralFormatter.formatDigits("${trip.maxSpeedKmh}", settings.numeralStyle),
                    modifier = Modifier.weight(0.85f).clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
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

            if (hasTpmsAlert) {
                TpmsAlertBanner(
                    vehicle = vehicle,
                    settings = settings,
                    strings = strings,
                    modifier = Modifier.fillMaxWidth().clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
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
                .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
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
                    color = if (vehicle.handbrakeEngaged.value == true || vehicle.doors.anyOpenIncludingTrunk) CockpitColors.StatusWarning else CockpitColors.StatusGood,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                OutlinedButton(
                    onClick = onLaunchNav,
                    modifier = Modifier.fillMaxWidth().height(if (compact) 36.dp else 42.dp).testTag("classic_nav_button"),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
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
                modifier = Modifier.fillMaxWidth().clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) },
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

            if (hasTpmsAlert) {
                TpmsAlertBanner(
                    vehicle = vehicle,
                    settings = settings,
                    strings = strings,
                    modifier = Modifier.fillMaxWidth().clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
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
                        modifier = Modifier.clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                    )
                    if (hasTpmsAlert) {
                        CockpitStatusPill(
                            label = strings.tpmsTitle,
                            color = CockpitColors.StatusCritical,
                            modifier = Modifier.clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                        )
                    }
                    CockpitStatusPill(
                        label = strings.navigateNow,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onLaunchNav).testTag("minimal_nav_button"),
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
                modifier = Modifier.fillMaxWidth().clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
            )
            MetricTile(
                label = strings.tripCurrent,
                value = "${NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", trip.distanceKm), settings.numeralStyle)} • ${NumeralFormatter.formatDuration(trip.ignitionElapsedSec, settings.numeralStyle)}",
                modifier = Modifier.fillMaxWidth().clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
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
                    modifier = Modifier.weight(1f).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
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
                        .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                    accentColor = CockpitColors.StatusCritical,
                    highlighted = true,
                    contentPadding = if (compact) 8.dp else 10.dp
                ) {
                    CockpitSectionHeader(
                        title = strings.tpmsTitle,
                        badge = "!",
                        badgeColor = CockpitColors.StatusCritical
                    )
                    Spacer(Modifier.height(6.dp))
                    TpmsGrid(vehicle, settings, strings)
                }
            } else {
                CockpitGlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) },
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
                            leadingIcon = { Icon(Icons.Filled.Timer, null, tint = CockpitColors.StatusGood, modifier = Modifier.size(16.dp)) }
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
    pinnedApps: List<AppInfo>,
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
    onLaunchApp: (AppInfo) -> Unit,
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
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(strings.navigateNow, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onLaunchPhoneLink,
                    modifier = Modifier.weight(1f).height(if (compact) 40.dp else 48.dp).testTag("wide_phonelink_button"),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(strings.phoneLinkLaunch, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            PinnedAppsDock(
                pinnedApps = pinnedApps,
                loadAppIcon = loadAppIcon,
                onLaunchApp = onLaunchApp
            )
        }

        CockpitGlassCard(
            modifier = Modifier
                .weight(0.96f)
                .fillMaxHeight()
                .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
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
                if (hasTpmsAlert) {
                    TpmsAlertBanner(vehicle = vehicle, settings = settings, strings = strings, modifier = Modifier.fillMaxWidth())
                }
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
private fun CustomDashboardLayout(
    vehicle: VehicleState,
    media: MediaState,
    trip: LiveTripMetrics,
    pinnedApps: List<AppInfo>,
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
    onLaunchApp: (AppInfo) -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val metrics = LocalCockpitMetrics.current
    val modules = settings.homeModuleOrder.distinct().ifEmpty { HomeDashboardModule.entries.toList() }
    BoxWithConstraints(modifier = Modifier.fillMaxSize().testTag("custom_dashboard")) {
        val gap = metrics.sectionGap
        val rowCount = remember(modules) {
            var rows = 1
            var usedColumns = 0
            modules.forEach { module ->
                val span = if (module == HomeDashboardModule.VEHICLE || module == HomeDashboardModule.MEDIA) 2 else 1
                if (usedColumns + span > 3) {
                    rows++
                    usedColumns = 0
                }
                usedColumns += span
            }
            rows.coerceAtLeast(1)
        }
        val naturalCellHeight = (maxHeight - gap * (rowCount - 1)) / rowCount
        val cellHeight = naturalCellHeight.coerceAtLeast(104.dp)
        val gridNeedsScroll = naturalCellHeight < 104.dp || modules.size > 7
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
            userScrollEnabled = gridNeedsScroll
        ) {
            itemsIndexed(
                items = modules,
                key = { _, module -> module.name },
                span = { _, module ->
                    GridItemSpan(if (module == HomeDashboardModule.VEHICLE || module == HomeDashboardModule.MEDIA) 2 else 1)
                }
            ) { _, module ->
                when (module) {
                    HomeDashboardModule.SPEED -> CockpitGlassCard(
                        modifier = Modifier.fillMaxWidth().height(cellHeight).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                        accentColor = MaterialTheme.colorScheme.primary,
                        contentPadding = if (cellHeight < 116.dp) 6.dp else 8.dp
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CockpitSectionHeader(
                                title = when (settings.language) {
                                    AppLanguage.AR -> "السرعة"
                                    AppLanguage.FA -> "سرعت"
                                    AppLanguage.EN -> "SPEED"
                                },
                                badge = vehicle.speedSource.name
                            )
                            Text(
                                text = NumeralFormatter.formatSpeed(vehicle.speedKmh.value, settings.speedUnit, settings.numeralStyle),
                                fontFamily = DigitalSpeedFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = (cellHeight.value * 0.31f).coerceIn(27f, 43f).sp,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                Text(unitLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Box(
                                    modifier = Modifier.clip(RoundedCornerShape(7.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text(vehicle.gear.value?.name ?: "—", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    HomeDashboardModule.VEHICLE -> {
                        val context = LocalContext.current
                        val diagnostics = remember(context) {
                            (context.applicationContext as? QuickCockpitApplication)?.diagnostics
                        }
                        CockpitGlassCard(
                            modifier = Modifier.fillMaxWidth().height(cellHeight).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                            accentColor = MaterialTheme.colorScheme.primary,
                            contentPadding = 3.dp
                        ) {
                            QuickSpriteVehicleViewport(
                                vehicleState = vehicle,
                                animationIntensity = settings.animationIntensity,
                                language = settings.language,
                                diagnostics = diagnostics,
                                showHudOverlay = false,
                                onTap = { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }

                    HomeDashboardModule.SENSORS -> {
                        val belt = seatbeltStatusLabel(vehicle, strings)
                        val doorLabel = when {
                            vehicle.doors.anyOpenIncludingTrunk -> when (settings.language) {
                                AppLanguage.AR -> "مفتوحة"
                                AppLanguage.FA -> "باز"
                                AppLanguage.EN -> "Open"
                            }
                            vehicle.doors.status == SignalStatus.LIVE -> when (settings.language) {
                                AppLanguage.AR -> "مغلقة"
                                AppLanguage.FA -> "بسته"
                                AppLanguage.EN -> "Closed"
                            }
                            else -> "—"
                        }
                        val doorColor = when {
                            vehicle.doors.anyOpenIncludingTrunk -> CockpitColors.StatusWarning
                            vehicle.doors.status == SignalStatus.LIVE -> CockpitColors.StatusGood
                            else -> CockpitColors.StatusMuted
                        }
                        val tpmsAlert = vehicle.tpms.hasLowOrAlertTire()
                        val tpmsLive = vehicle.tpms.wheels.all { it.isReady && it.pressureBar != null && it.status == SignalStatus.LIVE }
                        val tpmsLabel = when {
                            tpmsAlert -> when (settings.language) {
                                AppLanguage.AR -> "تنبيه"
                                AppLanguage.FA -> "هشدار"
                                AppLanguage.EN -> "Alert"
                            }
                            tpmsLive -> when (settings.language) {
                                AppLanguage.AR -> "طبيعي"
                                AppLanguage.FA -> "عادی"
                                AppLanguage.EN -> "Normal"
                            }
                            else -> when (settings.language) {
                                AppLanguage.AR -> "غير جاهز"
                                AppLanguage.FA -> "آماده نیست"
                                AppLanguage.EN -> "Not ready"
                            }
                        }
                        val compactSensors = cellHeight < 116.dp
                        CockpitGlassCard(
                            modifier = Modifier.fillMaxWidth().height(cellHeight).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                            contentPadding = if (compactSensors) 6.dp else 8.dp
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(if (compactSensors) 3.dp else 5.dp)
                            ) {
                                CockpitSectionHeader(
                                    title = when (settings.language) {
                                        AppLanguage.AR -> "حساسات السيارة"
                                        AppLanguage.FA -> "حسگرهای خودرو"
                                        AppLanguage.EN -> "LIVE SENSORS"
                                    },
                                    badge = if (vehicle.handbrakeEngaged.value == true) strings.handbrake else null,
                                    badgeColor = CockpitColors.StatusWarning
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.Lock, null, tint = doorColor, modifier = Modifier.size(16.dp))
                                    Text(doorLabel, style = MaterialTheme.typography.labelMedium, fontSize = if (compactSensors) 10.sp else 12.sp, color = doorColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.AirlineSeatReclineNormal, null, tint = belt.second, modifier = Modifier.size(16.dp))
                                    Text(belt.first, style = MaterialTheme.typography.labelMedium, fontSize = if (compactSensors) 10.sp else 12.sp, color = belt.second, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(if (tpmsAlert) Icons.Filled.Warning else Icons.Filled.DirectionsCar, null, tint = if (tpmsAlert) CockpitColors.StatusCritical else CockpitColors.StatusGood, modifier = Modifier.size(16.dp))
                                    Text(tpmsLabel, style = MaterialTheme.typography.labelMedium, fontSize = if (compactSensors) 10.sp else 12.sp, color = if (tpmsAlert) CockpitColors.StatusCritical else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    HomeDashboardModule.MEDIA -> MediaCard(
                        mediaState = media,
                        strings = strings,
                        onSelectSource = onSelectMediaSource,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrev = onPrev,
                        onOpenFactory = onOpenFactoryMedia,
                        onStop = onStop,
                        modifier = Modifier.fillMaxWidth().height(cellHeight)
                    )

                    HomeDashboardModule.NAVIGATION -> CockpitGlassCard(
                        modifier = Modifier.fillMaxWidth().height(cellHeight).clickable { onLaunchNav() }.testTag("theme_nav_card"),
                        accentColor = if (connectivity.gpsHasFix) CockpitColors.StatusGood else MaterialTheme.colorScheme.primary,
                        contentPadding = if (cellHeight < 116.dp) 6.dp else 8.dp
                    ) {
                        val compactNav = cellHeight < 116.dp
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            CockpitSectionHeader(
                                title = when (settings.language) {
                                    AppLanguage.AR -> "الملاحة"
                                    AppLanguage.FA -> "مسیریابی"
                                    AppLanguage.EN -> "NAVIGATION"
                                },
                                badge = if (connectivity.gpsHasFix) "GPS" else null,
                                badgeColor = CockpitColors.StatusGood
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Filled.Navigation, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(if (compactNav) 19.dp else 25.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        preferredNavApp?.label ?: strings.navNavigation,
                                        style = if (compactNav) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        if (connectivity.gpsHasFix) strings.liveBadge else strings.unavailable,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (connectivity.gpsHasFix) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Button(
                                onClick = onLaunchNav,
                                modifier = Modifier.fillMaxWidth().height(if (compactNav) 28.dp else 34.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(strings.navigateNow, fontSize = if (compactNav) 10.sp else 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }

                    HomeDashboardModule.TRIP -> CockpitGlassCard(
                        modifier = Modifier.fillMaxWidth().height(cellHeight).clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) },
                        contentPadding = if (cellHeight < 116.dp) 6.dp else 8.dp
                    ) {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                            CockpitSectionHeader(title = strings.tripCurrent)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(strings.tripDistance, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    Text(
                                        NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", trip.distanceKm), settings.numeralStyle),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(strings.tripAvgSpeed, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    Text(
                                        "${NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", trip.averageSpeedKmh), settings.numeralStyle)} $unitLabel",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    HomeDashboardModule.PINNED_APPS -> CockpitGlassCard(
                        modifier = Modifier.fillMaxWidth().height(cellHeight),
                        contentPadding = 8.dp
                    ) {
                        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                            CockpitSectionHeader(
                                title = when (settings.language) {
                                    AppLanguage.AR -> "التطبيقات المفضلة"
                                    AppLanguage.FA -> "برنامه‌های منتخب"
                                    AppLanguage.EN -> "FAVORITES"
                                },
                                badge = "${pinnedApps.size}"
                            )
                            if (pinnedApps.isEmpty()) {
                                Text(
                                    text = when (settings.language) {
                                        AppLanguage.AR -> "ثبّت تطبيقاتك من صفحة التطبيقات"
                                        AppLanguage.FA -> "برنامه‌ها را از فهرست سنجاق کنید"
                                        AppLanguage.EN -> "Pin apps from the Apps screen"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    pinnedApps.take(4).forEach { app ->
                                        val icon = remember(app.packageName, app.activityName) {
                                            loadAppIcon(app.packageName, app.activityName)
                                        }
                                        Box(
                                            modifier = Modifier.size(if (cellHeight < 116.dp) 34.dp else 44.dp).clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                                .clickable { onLaunchApp(app) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (icon != null) {
                                                Image(icon.asImageBitmap(), app.label, contentScale = ContentScale.Fit, modifier = Modifier.size(if (cellHeight < 116.dp) 24.dp else 28.dp))
                                            } else {
                                                Text(app.label.take(1), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PinnedAppsDock(
    pinnedApps: List<AppInfo>,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit
) {
    if (pinnedApps.isEmpty()) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        pinnedApps.take(4).forEach { app ->
            val iconBmp = remember(app.packageName, app.activityName) {
                loadAppIcon(app.packageName, app.activityName)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(11.dp))
                    .clickable { onLaunchApp(app) }
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (iconBmp != null) {
                    Image(
                        bitmap = iconBmp.asImageBitmap(),
                        contentDescription = app.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = app.label.take(2).uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .border(1.dp, valueColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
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
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val compact = LocalCockpitMetrics.current.isCompactHeadUnit
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f)
                    )
                )
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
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

/**
 * Shown ONLY on Dashboard themes when a tire actually has a low/abnormal pressure or sensor/leak fault.
 */
@Composable
private fun TpmsAlertBanner(
    vehicle: VehicleState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    modifier: Modifier = Modifier
) {
    val alertingWheels = vehicle.tpms.wheels.filter { it.isAlertingOnDashboard() }
    if (alertingWheels.isEmpty()) return

    Row(
        modifier = modifier
            .testTag("dashboard_tpms_alert")
            .clip(RoundedCornerShape(10.dp))
            .background(CockpitColors.StatusCritical.copy(alpha = 0.16f))
            .border(1.dp, CockpitColors.StatusCritical.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Filled.Warning, contentDescription = strings.tpmsTitle, tint = CockpitColors.StatusCritical, modifier = Modifier.size(15.dp))
            Text(
                text = alertingWheels.joinToString(" • ") { w ->
                    val valTxt = w.pressureBar?.let {
                        NumeralFormatter.formatPressure(it, settings.pressureUnit, settings.numeralStyle)
                    } ?: strings.tpmsWheelConditionLabel(w)
                    "${w.position.name}: $valTxt"
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = CockpitColors.StatusCritical,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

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
    val bg = when {
        w.sensorError || w.airLeakError || (w.isReady && w.hasWarning) -> CockpitColors.StatusCritical.copy(alpha = 0.18f)
        w.isCached && w.pressureBar != null -> CockpitColors.StatusWarning.copy(alpha = 0.16f)
        w.isReady -> CockpitColors.StatusGood.copy(alpha = 0.14f)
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
        w.sensorError || w.airLeakError || w.pressureStatus == 1 || w.pressureStatus == 4 -> CockpitColors.StatusCritical
        w.pressureStatus == 2 || w.pressureStatus == 3 || w.lowBattery || (w.isCached && w.pressureBar != null) -> CockpitColors.StatusWarning
        w.isReady -> CockpitColors.StatusGood
        else -> CockpitColors.StatusMuted
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, condColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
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
