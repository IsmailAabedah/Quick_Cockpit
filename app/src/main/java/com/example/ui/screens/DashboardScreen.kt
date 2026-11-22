package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AirlineSeatReclineNormal
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PhoneAndroid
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.CockpitRoute
import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AppInfo
import com.example.model.DashboardLayoutType
import com.example.model.EngineRunningState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.OdometerPreference
import com.example.model.SeatbeltState
import com.example.model.SpeedUnit
import com.example.model.TpmsWheelState
import com.example.model.VehicleState
import com.example.ui.components.CircularSpeedometer
import com.example.ui.components.GearSelectorStrip
import com.example.ui.components.MediaCard
import com.example.ui.components.QuickVehicleGraphic
import com.example.ui.components.SegmentedDigitalSpeedometer
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import kotlinx.coroutines.delay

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
    modifier: Modifier = Modifier
) {
    val activeLayout = previewLayout ?: settings.layout
    val unitLabel = if (settings.speedUnit == SpeedUnit.MPH) strings.speedUnitMph else strings.speedUnitKmh
    val odoKm = when (settings.odometerPreference) {
        OdometerPreference.BCM_ONLY -> vehicleState.odometerBcmKm.value
        OdometerPreference.ICM_ONLY -> vehicleState.odometerIcmKm.value
        OdometerPreference.AUTO_ICM_FIRST -> vehicleState.odometerIcmKm.value ?: vehicleState.odometerBcmKm.value
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (previewLayout != null) {
            val previewName = when (settings.language) {
                com.example.model.AppLanguage.AR -> when (previewLayout) {
                    DashboardLayoutType.LUXURY_COCKPIT -> "كوكبيت فاخرة"
                    DashboardLayoutType.SPORT_DIGITAL -> "رياضية رقمية"
                    DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "كلاسيكية متناظرة"
                    DashboardLayoutType.MINIMAL_DRIVE -> "قيادة هادئة"
                    DashboardLayoutType.INFORMATION_TRIP -> "المعلومات والرحلة"
                    DashboardLayoutType.WIDE_MEDIA -> "الوسائط والملاحة"
                }
                com.example.model.AppLanguage.FA -> when (previewLayout) {
                    DashboardLayoutType.LUXURY_COCKPIT -> "کاکپیت لوکس"
                    DashboardLayoutType.SPORT_DIGITAL -> "اسپرت دیجیتال"
                    DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "کلاسیک خودرویی"
                    DashboardLayoutType.MINIMAL_DRIVE -> "رانندگی خلوت"
                    DashboardLayoutType.INFORMATION_TRIP -> "اطلاعات سفر"
                    DashboardLayoutType.WIDE_MEDIA -> "رسانه و مسیریابی"
                }
                com.example.model.AppLanguage.EN -> previewLayout.name.replace('_', ' ')
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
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

        activeAlerts.firstOrNull()?.let { topAlert ->
            val bg = when (topAlert.severity) {
                AlertSeverity.CRITICAL -> CockpitColors.StatusCritical
                AlertSeverity.WARNING -> CockpitColors.StatusWarning
                AlertSeverity.INFO -> CockpitColors.StatusInfo
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(bg.copy(alpha = 0.2f))
                    .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Warning, contentDescription = null, tint = bg, modifier = Modifier.size(18.dp))
                Text(
                    text = topAlert.message,
                    style = MaterialTheme.typography.titleMedium,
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
                        color = bg
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeLayout) {
                DashboardLayoutType.SPORT_DIGITAL -> SportDigitalLayout(
                    vehicleState, mediaState, liveTrip, odoKm, settings, strings, unitLabel,
                    onSelectMediaSource, onPlayPause, onNext, onPrev, onOpenFactoryMedia, onNavigate
                )
                DashboardLayoutType.LUXURY_COCKPIT -> LuxuryCockpitLayout(
                    vehicleState, mediaState, odoKm, pinnedApps, settings, strings, unitLabel,
                    loadAppIcon, onSelectMediaSource, onPlayPause, onNext, onPrev, onOpenFactoryMedia, onLaunchApp, onNavigate
                )
                DashboardLayoutType.CLASSIC_AUTOMOTIVE -> ClassicAutomotiveLayout(
                    vehicleState, mediaState, liveTrip, odoKm, settings, strings, unitLabel,
                    onSelectMediaSource, onPlayPause, onNext, onPrev, onOpenFactoryMedia, onNavigate
                )
                DashboardLayoutType.MINIMAL_DRIVE -> MinimalDriveLayout(
                    vehicleState, mediaState, settings, strings, unitLabel,
                    onSelectMediaSource, onPlayPause, onNext, onPrev, onOpenFactoryMedia, onNavigate
                )
                DashboardLayoutType.INFORMATION_TRIP -> InformationTripLayout(
                    vehicleState, mediaState, liveTrip, odoKm, settings, strings, unitLabel,
                    onSelectMediaSource, onPlayPause, onNext, onPrev, onOpenFactoryMedia, onNavigate
                )
                DashboardLayoutType.WIDE_MEDIA -> WideMediaLayout(
                    vehicleState, mediaState, pinnedApps, settings, strings, unitLabel,
                    loadAppIcon, onSelectMediaSource, onPlayPause, onNext, onPrev, onOpenFactoryMedia,
                    onLaunchNav, onLaunchPhoneLink, onLaunchApp, onNavigate
                )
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
private fun SportDigitalLayout(
    vehicle: VehicleState,
    media: MediaState,
    trip: LiveTripMetrics,
    odoKm: Double?,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val (engLabel, engColor) = engineStatusLabel(vehicle, strings)
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Left Sport Cluster: Segmented Digital Speedometer + Gear + Engine & Seatbelt Bar
        Column(
            modifier = Modifier.weight(1.08f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SegmentedDigitalSpeedometer(
                speedKmh = vehicle.speedKmh.value,
                speedUnit = settings.speedUnit,
                speedSource = vehicle.speedSource,
                numeralStyle = settings.numeralStyle,
                unitLabel = unitLabel,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            GearSelectorStrip(
                gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                sportStep = vehicle.sportStep,
                numeralStyle = settings.numeralStyle,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        Icon(Icons.Filled.AirlineSeatReclineNormal, null, tint = beltColor, modifier = Modifier.size(18.dp))
                    }
                )
            }
        }

        // Right Sport Telemetry: Trip & Avg Speed cards + Rich Media Card
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile(
                    label = strings.odometer,
                    value = odoKm?.let { NumeralFormatter.formatDigits(String.format("%.0f", it), settings.numeralStyle) } ?: "--",
                    modifier = Modifier.weight(1f).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                )
                MetricTile(
                    label = strings.tripDistance,
                    value = NumeralFormatter.formatDigits(String.format("%.1f km", trip.distanceKm), settings.numeralStyle),
                    modifier = Modifier.weight(1f).clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
                )
                MetricTile(
                    label = strings.tripMaxSpeed,
                    value = NumeralFormatter.formatDigits("${trip.maxSpeedKmh}", settings.numeralStyle),
                    modifier = Modifier.weight(0.85f).clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
                )
            }
            TpmsCompactStrip(vehicle, settings, strings, Modifier.fillMaxWidth().clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) })
            if (settings.showMediaCard) {
                MediaCard(
                    mediaState = media,
                    strings = strings,
                    onSelectSource = onSelectMediaSource,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrev = onPrev,
                    onOpenFactory = onOpenFactoryMedia,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun LuxuryCockpitLayout(
    vehicle: VehicleState,
    media: MediaState,
    odoKm: Double?,
    pinnedApps: List<AppInfo>,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    loadAppIcon: (String, String) -> Bitmap?,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val (engLabel, engColor) = engineStatusLabel(vehicle, strings)
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Left Column: Circular Speedometer + Gear + Engine & Odometer Pill
        Column(
            modifier = Modifier
                .weight(1.02f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CircularSpeedometer(
                speedKmh = vehicle.speedKmh.value,
                speedUnit = settings.speedUnit,
                speedSource = vehicle.speedSource,
                numeralStyle = settings.numeralStyle,
                unitLabel = unitLabel,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            GearSelectorStrip(
                gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                sportStep = vehicle.sportStep,
                numeralStyle = settings.numeralStyle,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = engLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = engColor
                )
                Text(
                    text = odoKm?.let { NumeralFormatter.formatDigits(String.format("%.0f km", it), settings.numeralStyle) } ?: "--",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Center: Interactive 3D Rotatable Pearl-White & Black Saipa Quick Graphic (clean stage, zero text clutter)
        if (settings.showVehicleGraphic) {
            Box(
                modifier = Modifier
                    .weight(0.92f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(6.dp)
            ) {
                QuickVehicleGraphic(
                    vehicleState = vehicle,
                    animationIntensity = settings.animationIntensity,
                    hintLabel = null,
                    onClick = { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Right Column: Rich MediaCard + Vehicle Safety Status + Real-Icon Pinned Apps
        Column(
            modifier = Modifier.weight(1.12f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (settings.showMediaCard) {
                MediaCard(
                    mediaState = media,
                    strings = strings,
                    onSelectSource = onSelectMediaSource,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrev = onPrev,
                    onOpenFactory = onOpenFactoryMedia,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val locked = vehicle.centralLocked.value
                val doorOrBrakeText = when {
                    vehicle.handbrakeEngaged.value == true -> strings.handbrake
                    vehicle.doors.anyOpenIncludingTrunk -> strings.doorOpenAlert
                    else -> strings.doorsAllClosed
                }
                val doorOrBrakeColor = when {
                    vehicle.doors.anyOpenIncludingTrunk || vehicle.handbrakeEngaged.value == true -> CockpitColors.StatusWarning
                    else -> MaterialTheme.colorScheme.onSurface
                }
                MetricTile(
                    label = if (locked == true) strings.centralLocked else if (locked == false) strings.centralUnlocked else strings.unavailable,
                    value = doorOrBrakeText,
                    valueColor = doorOrBrakeColor,
                    modifier = Modifier.weight(1.12f).fillMaxHeight().clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                    leadingIcon = {
                        Icon(
                            if (locked == true) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = null,
                            tint = if (locked == true) CockpitColors.StatusGood else CockpitColors.StatusWarning,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
                MetricTile(
                    label = strings.seatbeltTitle,
                    value = beltLabel,
                    valueColor = beltColor,
                    modifier = Modifier.weight(0.88f).fillMaxHeight().clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.AirlineSeatReclineNormal,
                            contentDescription = null,
                            tint = beltColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }

            PinnedAppsDock(
                pinnedApps = pinnedApps,
                loadAppIcon = loadAppIcon,
                onLaunchApp = onLaunchApp
            )
        }
    }
}

@Composable
private fun ClassicAutomotiveLayout(
    vehicle: VehicleState,
    media: MediaState,
    trip: LiveTripMetrics,
    odoKm: Double?,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val (engLabel, engColor) = engineStatusLabel(vehicle, strings)
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Dial: Classic Analog Speedometer
        CircularSpeedometer(
            speedKmh = vehicle.speedKmh.value,
            speedUnit = settings.speedUnit,
            speedSource = vehicle.speedSource,
            numeralStyle = settings.numeralStyle,
            unitLabel = unitLabel,
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(8.dp)
        )

        // Center Twin-Tower Gauge: Gear + Engine + Seatbelt + Doors/Lock + Odo
        Column(
            modifier = Modifier
                .weight(0.82f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            GearSelectorStrip(
                gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                sportStep = vehicle.sportStep,
                numeralStyle = settings.numeralStyle
            )
            Text(
                text = engLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = engColor
            )
            Text(
                text = "${strings.seatbeltTitle}: $beltLabel",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = beltColor
            )
            Text(
                text = "${strings.odometer}: ${odoKm?.let { NumeralFormatter.formatDigits(String.format("%.0f km", it), settings.numeralStyle) } ?: "--"}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = if (vehicle.handbrakeEngaged.value == true) "⚠ ${strings.handbrake}" else if (vehicle.doors.anyOpenIncludingTrunk) "⚠ ${strings.doorOpenAlert}" else strings.doorsAllClosed,
                style = MaterialTheme.typography.labelMedium,
                color = if (vehicle.handbrakeEngaged.value == true || vehicle.doors.anyOpenIncludingTrunk) CockpitColors.StatusWarning else CockpitColors.StatusGood
            )
        }

        // Right Dial: Trip & Cache-Aware TPMS + Compact Media Control
        Column(
            modifier = Modifier.weight(1.1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.tripCurrent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = NumeralFormatter.formatDigits(String.format("%.1f km", trip.distanceKm), settings.numeralStyle),
                        fontFamily = DigitalSpeedFontFamily,
                        fontSize = 24.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TpmsCompactStrip(vehicle, settings, strings, Modifier.fillMaxWidth())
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
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(15_000L)
        }
    }
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Big clean time + quick safety strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = NumeralFormatter.formatTime(nowMs, settings.use24HourClock, settings.numeralStyle),
                fontFamily = DigitalSpeedFontFamily,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${strings.seatbeltTitle}: $beltLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = beltColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(beltColor.copy(alpha = 0.14f))
                        .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
                Text(
                    text = if (vehicle.centralLocked.value == true) strings.centralLocked else strings.centralUnlocked,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Giant distraction-free Speed + Gear
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = NumeralFormatter.formatSpeed(vehicle.speedKmh.value, settings.speedUnit, settings.numeralStyle),
                    fontFamily = DigitalSpeedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 90.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(text = unitLabel, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                modifier = Modifier.fillMaxWidth(0.84f)
            )
        }
    }
}

@Composable
private fun InformationTripLayout(
    vehicle: VehicleState,
    media: MediaState,
    trip: LiveTripMetrics,
    odoKm: Double?,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                value = odoKm?.let { NumeralFormatter.formatDigits(String.format("%.1f km", it), settings.numeralStyle) } ?: "--",
                modifier = Modifier.fillMaxWidth()
            )
            MetricTile(
                label = strings.tripCurrent,
                value = "${NumeralFormatter.formatDigits(String.format("%.1f km", trip.distanceKm), settings.numeralStyle)} • ${NumeralFormatter.formatDuration(trip.ignitionElapsedSec, settings.numeralStyle)}",
                modifier = Modifier.fillMaxWidth().clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile(
                    label = strings.tripAvgSpeed,
                    value = "${NumeralFormatter.formatDigits(String.format("%.0f", trip.averageSpeedKmh), settings.numeralStyle)} $unitLabel",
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

        Column(modifier = Modifier.weight(1.2f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                    .padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(strings.tpmsTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                TpmsGrid(vehicle, settings, strings)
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
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchNav: () -> Unit,
    onLaunchPhoneLink: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val (engLabel, engColor) = engineStatusLabel(vehicle, strings)
    val (beltLabel, beltColor) = seatbeltStatusLabel(vehicle, strings)

    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier.weight(1.45f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MediaCard(
                mediaState = media,
                strings = strings,
                onSelectSource = onSelectMediaSource,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrev = onPrev,
                onOpenFactory = onOpenFactoryMedia,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onLaunchNav,
                    modifier = Modifier.weight(1f).height(50.dp).testTag("wide_nav_button")
                ) {
                    Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.navigateNow)
                }
                OutlinedButton(
                    onClick = onLaunchPhoneLink,
                    modifier = Modifier.weight(1f).height(50.dp).testTag("wide_phonelink_button")
                ) {
                    Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.phoneLinkLaunch)
                }
            }
            PinnedAppsDock(
                pinnedApps = pinnedApps,
                loadAppIcon = loadAppIcon,
                onLaunchApp = onLaunchApp
            )
        }

        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Text(
                text = NumeralFormatter.formatSpeed(vehicle.speedKmh.value, settings.speedUnit, settings.numeralStyle),
                fontFamily = DigitalSpeedFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 56.sp,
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
                Text(engLabel, style = MaterialTheme.typography.labelMedium, color = engColor, fontWeight = FontWeight.Bold)
                Text(beltLabel, style = MaterialTheme.typography.labelMedium, color = beltColor, fontWeight = FontWeight.Bold)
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
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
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
                        modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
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
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        leadingIcon?.invoke()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TpmsCompactStrip(
    vehicle: VehicleState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    modifier: Modifier = Modifier
) {
    val tpms = vehicle.tpms
    if (!tpms.systemConfigured && !tpms.hasAnyReadablePressure) {
        Text(
            text = strings.tpmsUnconfigured,
            style = MaterialTheme.typography.labelMedium,
            color = CockpitColors.StatusMuted,
            modifier = modifier
        )
        return
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        tpms.wheels.forEach { w ->
            val color = when {
                w.sensorError || w.airLeakError || w.hasWarning -> CockpitColors.StatusCritical
                w.isCached -> CockpitColors.StatusWarning
                w.isReady -> CockpitColors.StatusGood
                else -> CockpitColors.StatusMuted
            }
            val valTxt = if (w.pressureBar != null) {
                NumeralFormatter.formatPressure(w.pressureBar, settings.pressureUnit, settings.numeralStyle)
            } else {
                "--"
            }
            Text(
                text = "${w.position.name}: $valTxt",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1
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
        com.example.model.AppLanguage.AR -> when (w.position) {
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
            .padding(horizontal = 8.dp, vertical = 6.dp),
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
        Text(
            text = if (w.temperatureC != null) NumeralFormatter.formatTemp(w.temperatureC.toDouble(), settings.useFahrenheit, settings.numeralStyle) else "--",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
