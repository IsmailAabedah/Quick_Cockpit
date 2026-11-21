package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
        // Preview banner when previewing a layout before applying
        if (previewLayout != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${strings.previewLayout}: ${previewLayout.name}",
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

        // Active highest-priority alert banner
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

        // Main layout area
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeLayout) {
                DashboardLayoutType.SPORT_DIGITAL -> SportDigitalLayout(
                    vehicleState, mediaState, liveTrip, odoKm, settings, strings, unitLabel,
                    onSelectMediaSource, onPlayPause, onNext, onPrev, onOpenFactoryMedia, onNavigate
                )
                DashboardLayoutType.LUXURY_COCKPIT -> LuxuryCockpitLayout(
                    vehicleState, mediaState, odoKm, pinnedApps, settings, strings, unitLabel,
                    onSelectMediaSource, onPlayPause, onNext, onPrev, onOpenFactoryMedia, onLaunchApp, onNavigate
                )
                DashboardLayoutType.CLASSIC_AUTOMOTIVE -> ClassicAutomotiveLayout(
                    vehicleState, liveTrip, odoKm, settings, strings, unitLabel, onNavigate
                )
                DashboardLayoutType.MINIMAL_DRIVE -> MinimalDriveLayout(
                    vehicleState, mediaState, settings, strings, unitLabel,
                    onSelectMediaSource, onPlayPause, onNext, onPrev, onOpenFactoryMedia
                )
                DashboardLayoutType.INFORMATION_TRIP -> InformationTripLayout(
                    vehicleState, liveTrip, odoKm, settings, strings, unitLabel, onNavigate
                )
                DashboardLayoutType.WIDE_MEDIA -> WideMediaLayout(
                    vehicleState, mediaState, settings, strings, unitLabel,
                    onSelectMediaSource, onPlayPause, onNext, onPrev, onOpenFactoryMedia, onLaunchNav, onLaunchPhoneLink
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
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Left: Large Segmented Digital Speed + Gear
        Column(
            modifier = Modifier.weight(1.1f).fillMaxHeight(),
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
        }

        // Right: Compact Trip + Engine/Odo + Media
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
                    value = odoKm?.let { NumeralFormatter.formatDigits(String.format("%.0f km", it), settings.numeralStyle) } ?: "--",
                    modifier = Modifier.weight(1f).clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                )
                MetricTile(
                    label = strings.tripDistance,
                    value = NumeralFormatter.formatDigits(String.format("%.1f km", trip.distanceKm), settings.numeralStyle),
                    modifier = Modifier.weight(1f).clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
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
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchApp: (AppInfo) -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Left Column: Circular Speed + Gear + Status Pills
        Column(
            modifier = Modifier.weight(1.05f).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                numeralStyle = settings.numeralStyle
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (vehicle.engineRunning.value == EngineRunningState.RUNNING) strings.engineRunning else strings.engineStopped,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (vehicle.engineRunning.value == EngineRunningState.RUNNING) CockpitColors.StatusGood else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = odoKm?.let { NumeralFormatter.formatDigits(String.format("%.0f km", it), settings.numeralStyle) } ?: "--",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Center: White/Black Saipa Quick 2D Graphic (doors, trunk, lights, TPMS)
        if (settings.showVehicleGraphic) {
            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                    .padding(6.dp)
            ) {
                QuickVehicleGraphic(
                    vehicleState = vehicle,
                    animationIntensity = settings.animationIntensity,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Right Column: Media Card + Quick Pinned Shortcuts
        Column(
            modifier = Modifier.weight(1.1f).fillMaxHeight(),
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
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Central lock / Handbrake / Pinned app strip
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val locked = vehicle.centralLocked.value
                MetricTile(
                    label = if (locked == true) strings.centralLocked else if (locked == false) strings.centralUnlocked else "--",
                    value = if (vehicle.handbrakeEngaged.value == true) strings.handbrake else if (vehicle.doors.anyOpenIncludingTrunk) strings.doorOpenAlert else strings.doorsAllClosed,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    leadingIcon = {
                        Icon(
                            if (locked == true) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = null,
                            tint = if (locked == true) CockpitColors.StatusGood else CockpitColors.StatusWarning,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }

            if (pinnedApps.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pinnedApps.take(3).forEach { app ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable { onLaunchApp(app) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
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
        }
    }
}

@Composable
private fun ClassicAutomotiveLayout(
    vehicle: VehicleState,
    trip: LiveTripMetrics,
    odoKm: Double?,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    onNavigate: (CockpitRoute) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left Dial: Speedometer
        CircularSpeedometer(
            speedKmh = vehicle.speedKmh.value,
            speedUnit = settings.speedUnit,
            speedSource = vehicle.speedSource,
            numeralStyle = settings.numeralStyle,
            unitLabel = unitLabel,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(8.dp)
        )

        // Center Tower: Gear + Engine + Doors + Brakes
        Column(
            modifier = Modifier
                .weight(0.85f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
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
                text = if (vehicle.engineRunning.value == EngineRunningState.RUNNING) strings.engineRunning else strings.engineStopped,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (vehicle.engineRunning.value == EngineRunningState.RUNNING) CockpitColors.StatusGood else CockpitColors.StatusMuted
            )
            Text(
                text = "${strings.odometer}: ${odoKm?.let { NumeralFormatter.formatDigits(String.format("%.0f km", it), settings.numeralStyle) } ?: "--"}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = if (vehicle.handbrakeEngaged.value == true) "⚠ ${strings.handbrake}" else strings.doorsAllClosed,
                style = MaterialTheme.typography.labelMedium,
                color = if (vehicle.handbrakeEngaged.value == true || vehicle.doors.anyOpenIncludingTrunk) CockpitColors.StatusWarning else CockpitColors.StatusGood
            )
        }

        // Right Dial: Trip & TPMS Summary
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(strings.tripCurrent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = NumeralFormatter.formatDigits(String.format("%.1f km", trip.distanceKm), settings.numeralStyle),
                fontFamily = DigitalSpeedFontFamily,
                fontSize = 30.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "${strings.tripEngineTime}: ${NumeralFormatter.formatDuration(trip.engineRunningSec, settings.numeralStyle)}",
                style = MaterialTheme.typography.bodyMedium
            )
            TpmsCompactBar(vehicle, settings, strings)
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
    onOpenFactoryMedia: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = NumeralFormatter.formatSpeed(vehicle.speedKmh.value, settings.speedUnit, settings.numeralStyle),
                    fontFamily = DigitalSpeedFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 84.sp,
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
                modifier = Modifier.fillMaxWidth(0.75f)
            )
        }
    }
}

@Composable
private fun InformationTripLayout(
    vehicle: VehicleState,
    trip: LiveTripMetrics,
    odoKm: Double?,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    onNavigate: (CockpitRoute) -> Unit
) {
    Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile(
                    label = unitLabel,
                    value = NumeralFormatter.formatSpeed(vehicle.speedKmh.value, settings.speedUnit, settings.numeralStyle),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Gear",
                    value = vehicle.gear.value?.name ?: "?",
                    modifier = Modifier.weight(0.7f)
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile(
                    label = strings.ambientTemp,
                    value = NumeralFormatter.formatTemp(vehicle.ambientTempC.value, settings.useFahrenheit, settings.numeralStyle),
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = if (vehicle.centralLocked.value == true) strings.centralLocked else strings.centralUnlocked,
                    value = if (vehicle.doors.anyOpenIncludingTrunk) strings.doorOpenAlert else strings.doorsAllClosed,
                    modifier = Modifier.weight(1f)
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
    onSelectMediaSource: (MediaSourceType) -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpenFactoryMedia: () -> Unit,
    onLaunchNav: () -> Unit,
    onLaunchPhoneLink: () -> Unit
) {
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
                    modifier = Modifier.weight(1f).height(52.dp).testTag("wide_nav_button")
                ) {
                    Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.navigateNow)
                }
                OutlinedButton(
                    onClick = onLaunchPhoneLink,
                    modifier = Modifier.weight(1f).height(52.dp).testTag("wide_phonelink_button")
                ) {
                    Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.phoneLinkLaunch)
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Text(
                text = NumeralFormatter.formatSpeed(vehicle.speedKmh.value, settings.speedUnit, settings.numeralStyle),
                fontFamily = DigitalSpeedFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 54.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(text = unitLabel, style = MaterialTheme.typography.bodyMedium)
            GearSelectorStrip(
                gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                sportStep = vehicle.sportStep,
                numeralStyle = settings.numeralStyle
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        leadingIcon?.invoke()
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TpmsCompactBar(vehicle: VehicleState, settings: LauncherSettings, strings: CockpitStrings) {
    if (!vehicle.tpms.systemConfigured) {
        Text(strings.tpmsNotReady, style = MaterialTheme.typography.labelMedium, color = CockpitColors.StatusMuted)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        vehicle.tpms.wheels.forEach { w ->
            val color = if (w.hasWarning) CockpitColors.StatusCritical else CockpitColors.StatusGood
            Text(
                text = "${w.position.name}:${if (w.isReady) NumeralFormatter.formatPressure(w.pressureBar, settings.pressureUnit, settings.numeralStyle) else "--"}",
                style = MaterialTheme.typography.labelMedium,
                color = color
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
        !w.isReady -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        w.hasWarning -> CockpitColors.StatusCritical.copy(alpha = 0.2f)
        else -> CockpitColors.StatusGood.copy(alpha = 0.14f)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(w.position.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        Text(
            text = if (w.isReady) NumeralFormatter.formatPressure(w.pressureBar, settings.pressureUnit, settings.numeralStyle) else strings.tpmsNotReady,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            text = if (w.isReady && w.temperatureC != null) NumeralFormatter.formatTemp(w.temperatureC.toDouble(), settings.useFahrenheit, settings.numeralStyle) else "--",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
