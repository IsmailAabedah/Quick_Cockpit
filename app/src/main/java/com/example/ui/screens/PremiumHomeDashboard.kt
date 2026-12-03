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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AirlineSeatReclineNormal
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.CockpitRoute
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.DashboardLayoutType
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.SeatbeltState
import com.example.model.SignalStatus
import com.example.model.SpeedUnit
import com.example.model.TpmsWheelState
import com.example.model.VehicleState
import com.example.ui.components.AdaptiveSpeedometer
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.GearSelectorStrip
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.MediaCard
import com.example.ui.components.QuickSpriteVehicleViewport
import com.example.ui.components.hasLowOrAlertTire
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import java.util.Locale

private val DEFAULT_HOME_MODULES = listOf("speed", "vehicle", "media", "navigation", "sensors", "trip")

@Composable
internal fun PremiumHomeDashboard(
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
    onNavigate: (CockpitRoute) -> Unit,
    layoutType: DashboardLayoutType = DashboardLayoutType.LUXURY_COCKPIT
) {
    val metrics = LocalCockpitMetrics.current
    val isCustom = settings.homeCustomLayoutEnabled && layoutType == DashboardLayoutType.LUXURY_COCKPIT
    // Each preset is a distinct composition, not just a different palette.
    val presetModules = when (layoutType) {
        DashboardLayoutType.SPORT_DIGITAL -> listOf("speed", "vehicle", "media", "navigation")
        DashboardLayoutType.LUXURY_COCKPIT -> listOf("speed", "vehicle", "media", "navigation_trip")
        DashboardLayoutType.CLASSIC_AUTOMOTIVE -> listOf("vehicle", "speed", "media", "navigation")
        DashboardLayoutType.MINIMAL_DRIVE -> listOf("speed", "navigation", "vehicle", "media")
        DashboardLayoutType.INFORMATION_TRIP -> listOf("navigation_trip", "vehicle", "media")
        DashboardLayoutType.WIDE_MEDIA -> listOf("media", "vehicle", "navigation")
    }
    val moduleOrder = remember(settings.homeModuleOrder, isCustom, settings, layoutType) {
        val raw = if (isCustom) settings.homeModuleOrder else presetModules.joinToString(",")
        val requested = raw.split(',').map { it.trim().lowercase() }
            .filter { it in DEFAULT_HOME_MODULES || (!isCustom && it == "navigation_trip") }
        val unique = requested.distinct()
        // Preset themes stay complete; only the custom editor controls per-module visibility.
        unique.ifEmpty { listOf("speed") }
    }
    val showApps = settings.homeShowPinnedApps && pinnedApps.isNotEmpty()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("premium_luxury_dashboard")
    ) {
        val columns = if (isCustom) {
            when {
                moduleOrder.size <= 1 -> 1
                moduleOrder.size <= 2 -> 2
                moduleOrder.size == 3 -> 3
                moduleOrder.size == 4 -> 2
                else -> 3
            }
        } else {
            when (layoutType) {
                DashboardLayoutType.LUXURY_COCKPIT,
                DashboardLayoutType.INFORMATION_TRIP,
                DashboardLayoutType.CLASSIC_AUTOMOTIVE,
                DashboardLayoutType.MINIMAL_DRIVE,
                DashboardLayoutType.WIDE_MEDIA -> 2
                DashboardLayoutType.SPORT_DIGITAL -> 3
            }
        }
        val doubleWidthModules = if (isCustom) emptySet() else when (layoutType) {
            DashboardLayoutType.SPORT_DIGITAL -> setOf("speed", "media")
            DashboardLayoutType.INFORMATION_TRIP -> setOf("navigation_trip")
            DashboardLayoutType.WIDE_MEDIA -> setOf("media")
            else -> emptySet()
        }
        val rowCount = when (layoutType) {
            DashboardLayoutType.SPORT_DIGITAL,
            DashboardLayoutType.INFORMATION_TRIP,
            DashboardLayoutType.WIDE_MEDIA -> 2
            else -> if (isCustom && moduleOrder.size == 5) 2 else (moduleOrder.size + columns - 1) / columns
        }
        val dockHeight = if (showApps) 43.dp else 0.dp
        val gridGaps = ((rowCount - 1).coerceAtLeast(0) * metrics.sectionGap.value).dp
        val availableGridHeight = (maxHeight - dockHeight - if (showApps) metrics.sectionGap else 0.dp)
            .coerceAtLeast(96.dp)
        val cellHeight = ((availableGridHeight - gridGaps) / rowCount.coerceAtLeast(1))
            .coerceAtLeast(88.dp)

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("premium_home_module_grid"),
                horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap),
                verticalArrangement = Arrangement.spacedBy(metrics.sectionGap),
                userScrollEnabled = rowCount > 2
            ) {
                items(
                    items = moduleOrder,
                    key = { it },
                    span = { module ->
                        val span = when {
                            module in doubleWidthModules -> 2
                            isCustom && moduleOrder.size == 5 && module == moduleOrder.last() -> 2
                            else -> 1
                        }
                        GridItemSpan(span)
                    }
                ) { module ->
                    HomeModuleTile(
                        module = module,
                        layoutType = layoutType,
                        vehicle = vehicle,
                        media = media,
                        trip = trip,
                        odoKm = odoKm,
                        preferredNavApp = preferredNavApp,
                        connectivity = connectivity,
                        settings = settings,
                        strings = strings,
                        unitLabel = unitLabel,
                        loadAppIcon = loadAppIcon,
                        onSelectMediaSource = onSelectMediaSource,
                        onPlayPause = onPlayPause,
                        onStop = onStop,
                        onNext = onNext,
                        onPrev = onPrev,
                        onOpenFactoryMedia = onOpenFactoryMedia,
                        onLaunchNav = onLaunchNav,
                        onNavigate = onNavigate,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(cellHeight)
                    )
                }
            }
            if (showApps) {
                PinnedAppsLuxuryDock(
                    pinnedApps = pinnedApps,
                    loadAppIcon = loadAppIcon,
                    onLaunchApp = onLaunchApp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(dockHeight)
                )
            }
        }
    }
}

@Composable
private fun HomeModuleTile(
    module: String,
    layoutType: DashboardLayoutType,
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
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    when (module) {
        "speed" -> SpeedHomeTile(vehicle, settings, unitLabel, strings, onNavigate, modifier)
        "vehicle" -> VehicleHomeTile(vehicle, settings, strings, onNavigate, modifier)
        "media" -> MediaCard(
            mediaState = media,
            strings = strings,
            onSelectSource = onSelectMediaSource,
            onPlayPause = onPlayPause,
            onNext = onNext,
            onPrev = onPrev,
            onOpenFactory = onOpenFactoryMedia,
            onStop = onStop,
            modifier = modifier
        )
        "navigation" -> Box(
            modifier = modifier.testTag(
                when (layoutType) {
                    DashboardLayoutType.LUXURY_COCKPIT,
                    DashboardLayoutType.SPORT_DIGITAL,
                    DashboardLayoutType.INFORMATION_TRIP -> "theme_nav_card"
                    DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "classic_nav_button"
                    DashboardLayoutType.MINIMAL_DRIVE -> "minimal_nav_button"
                    DashboardLayoutType.WIDE_MEDIA -> "wide_nav_button"
                }
            )
        ) {
            NavigationHomeTile(
                preferredNavApp = preferredNavApp,
                connectivity = connectivity,
                settings = settings,
                loadAppIcon = loadAppIcon,
                onLaunchNav = onLaunchNav,
                onNavigate = onNavigate,
                modifier = Modifier.fillMaxSize()
            )
        }
        "sensors" -> SensorsHomeTile(vehicle, settings, strings, onNavigate, modifier)
        "trip" -> TripHomeTile(trip, odoKm, settings, strings, unitLabel, onNavigate, modifier)
        "navigation_trip" -> NavigationTripHomeTile(
            trip = trip,
            preferredNavApp = preferredNavApp,
            connectivity = connectivity,
            settings = settings,
            strings = strings,
            unitLabel = unitLabel,
            loadAppIcon = loadAppIcon,
            onLaunchNav = onLaunchNav,
            onNavigate = onNavigate,
            modifier = modifier
        )
    }
}

@Composable
private fun SpeedHomeTile(
    vehicle: VehicleState,
    settings: LauncherSettings,
    unitLabel: String,
    strings: CockpitStrings,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier
) {
    val metrics = LocalCockpitMetrics.current
    CockpitGlassCard(
        modifier = modifier.testTag("dashboard_speed_tile"),
        accentColor = MaterialTheme.colorScheme.primary,
        contentPadding = if (metrics.isCompactHeadUnit) 8.dp else 12.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            CockpitSectionHeader(
                title = when (settings.language) {
                    AppLanguage.AR -> "السرعة"
                    AppLanguage.FA -> "سرعت"
                    AppLanguage.EN -> "SPEED"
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
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = 1.16f
                        scaleY = 1.16f
                    }
                    .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                    .testTag("dashboard_speed_gauge")
            )
            GearSelectorStrip(
                gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                sportStep = vehicle.sportStep,
                numeralStyle = settings.numeralStyle,
                modifier = Modifier.fillMaxWidth(),
                compact = true
            )
        }
    }
}

@Composable
private fun VehicleHomeTile(
    vehicle: VehicleState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val diagnostics = remember(context) {
        (context.applicationContext as? com.example.QuickCockpitApplication)?.diagnostics
    }
    val hasTpmsAlert = vehicle.tpms.hasLowOrAlertTire()
    CockpitGlassCard(
        modifier = modifier.testTag("dashboard_vehicle_tile"),
        accentColor = if (hasTpmsAlert) CockpitColors.StatusCritical else MaterialTheme.colorScheme.primary,
        highlighted = hasTpmsAlert,
        contentPadding = 6.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
            ) {
                CockpitSectionHeader(
                    title = when (settings.language) {
                        AppLanguage.AR -> "حالة السيارة"
                        AppLanguage.FA -> "وضعیت خودرو"
                        AppLanguage.EN -> "VEHICLE"
                    },
                badge = when (vehicle.engineRunning.value) {
                    com.example.model.EngineRunningState.RUNNING -> when (settings.language) {
                        AppLanguage.AR -> "يعمل"
                        AppLanguage.FA -> "روشن"
                        AppLanguage.EN -> "RUNNING"
                    }
                    com.example.model.EngineRunningState.STOPPED -> when (settings.language) {
                        AppLanguage.AR -> "متوقف"
                        AppLanguage.FA -> "خاموش"
                        AppLanguage.EN -> "STOPPED"
                    }
                    else -> "—"
                },
                    badgeColor = when (vehicle.engineRunning.value) {
                        com.example.model.EngineRunningState.RUNNING -> CockpitColors.StatusGood
                        com.example.model.EngineRunningState.STOPPED -> CockpitColors.StatusMuted
                        else -> CockpitColors.StatusWarning
                    }
                )
            }
            QuickSpriteVehicleViewport(
                vehicleState = vehicle,
                animationIntensity = settings.animationIntensity,
                language = settings.language,
                diagnostics = diagnostics,
                showHudOverlay = true,
                showSensorSummary = false,
                visualScale = 1.12f,
                onTap = { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
            )
        }
    }
}

@Composable
private fun NavigationHomeTile(
    preferredNavApp: AppInfo?,
    connectivity: ConnectivityState,
    settings: LauncherSettings,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchNav: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier
) {
    val icon = remember(preferredNavApp?.packageName, preferredNavApp?.activityName) {
        preferredNavApp?.let { loadAppIcon(it.packageName, it.activityName) }
    }
    val title = when (settings.language) {
        AppLanguage.AR -> "الملاحة"
        AppLanguage.FA -> "مسیریابی"
        AppLanguage.EN -> "NAVIGATION"
    }
    CockpitGlassCard(
        modifier = modifier
            .clickable { onLaunchNav() }
            .testTag("dashboard_nav_tile"),
        accentColor = MaterialTheme.colorScheme.secondary,
        contentPadding = 9.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            CockpitSectionHeader(
                title = title,
                badge = if (connectivity.gpsHasFix) "GPS FIX" else if (connectivity.gpsEnabled) "GPS…" else "GPS OFF",
                badgeColor = if (connectivity.gpsHasFix) CockpitColors.StatusGood else CockpitColors.StatusWarning
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (icon != null) {
                    Image(
                        bitmap = icon.asImageBitmap(),
                        contentDescription = preferredNavApp?.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Navigation, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = preferredNavApp?.label ?: title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when (settings.language) {
                            AppLanguage.AR -> "ابدأ التوجيه"
                            AppLanguage.FA -> "شروع مسیریابی"
                            AppLanguage.EN -> "Start guidance"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = if (connectivity.gpsHasFix) {
                    when (settings.language) {
                        AppLanguage.AR -> "إشارة GPS مستقرة"
                        AppLanguage.FA -> "سیگنال GPS پایدار"
                        AppLanguage.EN -> "GPS signal ready"
                    }
                } else {
                    when (settings.language) {
                        AppLanguage.AR -> "افتح خيارات الملاحة"
                        AppLanguage.FA -> "تنظیمات مسیریابی"
                        AppLanguage.EN -> "Open navigation options"
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { onNavigate(CockpitRoute.NAVIGATION) }
            )
        }
    }
}

@Composable
private fun SensorsHomeTile(
    vehicle: VehicleState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier
) {
    val doorStatus = when {
        vehicle.doors.anyOpenIncludingTrunk -> strings.doorOpenAlert
        vehicle.doors.status == SignalStatus.LIVE -> strings.doorsAllClosed
        else -> strings.unavailable
    }
    val doorColor = when {
        vehicle.doors.anyOpenIncludingTrunk -> CockpitColors.StatusWarning
        vehicle.doors.status == SignalStatus.LIVE -> CockpitColors.StatusGood
        else -> CockpitColors.StatusMuted
    }
    val beltStatus = when (vehicle.driverSeatbelt.value) {
        SeatbeltState.BUCKLED -> strings.seatbeltBuckled
        SeatbeltState.UNBUCKLED -> strings.seatbeltUnbuckled
        else -> strings.unavailable
    }
    val beltColor = when (vehicle.driverSeatbelt.value) {
        SeatbeltState.BUCKLED -> CockpitColors.StatusGood
        SeatbeltState.UNBUCKLED -> CockpitColors.StatusCritical
        else -> CockpitColors.StatusMuted
    }
    val tpmsAlert = vehicle.tpms.hasLowOrAlertTire()
    val tpmsText = when {
        tpmsAlert -> when (settings.language) {
            AppLanguage.AR -> "تنبيه"
            AppLanguage.FA -> "هشدار"
            AppLanguage.EN -> "ALERT"
        }
        vehicle.tpms.wheels.all { it.isReady && it.pressureBar != null && it.status == SignalStatus.LIVE } ->
            strings.tpmsStatusNormal
        vehicle.tpms.wheels.all { it.isCached && it.pressureBar != null } -> strings.tpmsCachedBadge
        else -> strings.tpmsNotReady
    }
    val tpmsColor = when {
        tpmsAlert -> CockpitColors.StatusCritical
        vehicle.tpms.wheels.all { it.isReady && it.pressureBar != null && it.status == SignalStatus.LIVE } -> CockpitColors.StatusGood
        else -> CockpitColors.StatusMuted
    }

    CockpitGlassCard(
        modifier = modifier
            .clickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
            .testTag("dashboard_sensors_tile"),
        contentPadding = 9.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            CockpitSectionHeader(
                title = when (settings.language) {
                    AppLanguage.AR -> "حساسات السيارة"
                    AppLanguage.FA -> "حسگرهای خودرو"
                    AppLanguage.EN -> "LIVE SENSORS"
                },
                badge = if (tpmsAlert) "!" else null,
                badgeColor = if (tpmsAlert) CockpitColors.StatusCritical else MaterialTheme.colorScheme.primary
            )
            SensorStatusRow(
                icon = {
                    Icon(
                        when (vehicle.centralLocked.value) {
                            true -> Icons.Filled.Lock
                            false -> Icons.Filled.LockOpen
                            null -> Icons.Filled.DirectionsCar
                        },
                        null,
                        tint = doorColor,
                        modifier = Modifier.size(15.dp)
                    )
                },
                label = if (settings.language == AppLanguage.AR) "الأبواب" else "Doors",
                value = doorStatus,
                tint = doorColor
            )
            SensorStatusRow(
                icon = { Icon(Icons.Filled.AirlineSeatReclineNormal, null, tint = beltColor, modifier = Modifier.size(15.dp)) },
                label = strings.seatbeltTitle,
                value = beltStatus,
                tint = beltColor
            )
            SensorStatusRow(
                icon = { Icon(Icons.Filled.Speed, null, tint = tpmsColor, modifier = Modifier.size(15.dp)) },
                label = when (settings.language) {
                    AppLanguage.AR -> "ضغط الإطارات"
                    AppLanguage.FA -> "فشار تایر"
                    AppLanguage.EN -> "TYRE PRESSURE"
                },
                value = tpmsText,
                tint = tpmsColor
            )
        }
    }
}

@Composable
private fun SensorStatusRow(
    icon: @Composable () -> Unit,
    label: String,
    value: String,
    tint: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f))
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon()
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun currentTripElapsedSeconds(trip: LiveTripMetrics): Long {
    if (!trip.isActive || trip.startTimeMs <= 0L) return trip.ignitionElapsedSec
    val elapsedFromStart = ((System.currentTimeMillis() - trip.startTimeMs) / 1_000L).coerceAtLeast(0L)
    return maxOf(trip.ignitionElapsedSec, elapsedFromStart)
}

@Composable
private fun TripHomeTile(
    trip: LiveTripMetrics,
    odoKm: Double?,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier
) {
    val tripTimeValue = NumeralFormatter.formatDuration(currentTripElapsedSeconds(trip), settings.numeralStyle)
    CockpitGlassCard(
        modifier = modifier
            .clickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
            .testTag("dashboard_trip_tile"),
        accentColor = MaterialTheme.colorScheme.secondary,
        contentPadding = 9.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            CockpitSectionHeader(
                title = strings.tripCurrent,
                badge = when (settings.language) {
                    AppLanguage.AR -> "رحلة"
                    AppLanguage.FA -> "سفر"
                    AppLanguage.EN -> "TRIP"
                }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TripMetric(
                    label = strings.tripDistance,
                    value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f", trip.distanceKm), settings.numeralStyle),
                    suffix = "km",
                    modifier = Modifier.weight(1f)
                )
                TripMetric(
                    label = strings.tripAvgSpeed,
                    value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", trip.averageSpeedKmh), settings.numeralStyle),
                    suffix = unitLabel,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TripFooterMetric(
                    label = when (settings.language) {
                        AppLanguage.AR -> "عداد المركبة"
                        AppLanguage.FA -> "کارکرد خودرو"
                        AppLanguage.EN -> "ODOMETER"
                    },
                    value = NumeralFormatter.formatDigits(
                        odoKm?.let { String.format(Locale.US, "%.0f كم", it) } ?: "--",
                        settings.numeralStyle
                    ),
                    modifier = Modifier.weight(1f)
                )
                TripFooterMetric(
                    label = when (settings.language) {
                        AppLanguage.AR -> "مدة الإشعال"
                        AppLanguage.FA -> "مدت روشن بودن"
                        AppLanguage.EN -> "IGNITION TIME"
                    },
                    value = NumeralFormatter.formatDuration(trip.ignitionElapsedSec, settings.numeralStyle),
                    modifier = Modifier.weight(1f)
                )
                TripFooterMetric(
                    label = when (settings.language) {
                        AppLanguage.AR -> "وقت الرحلة"
                        AppLanguage.FA -> "مدت سفر"
                        AppLanguage.EN -> "TRIP TIME"
                    },
                    value = tripTimeValue,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun NavigationTripHomeTile(
    trip: LiveTripMetrics,
    preferredNavApp: AppInfo?,
    connectivity: ConnectivityState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchNav: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier
) {
    val compact = LocalCockpitMetrics.current.isCompactHeight
    val icon = remember(preferredNavApp?.packageName, preferredNavApp?.activityName) {
        preferredNavApp?.let { loadAppIcon(it.packageName, it.activityName) }
    }
    val tripTimeValue = NumeralFormatter.formatDuration(currentTripElapsedSeconds(trip), settings.numeralStyle)
    CockpitGlassCard(
        modifier = modifier.testTag("theme_nav_card"),
        accentColor = MaterialTheme.colorScheme.secondary,
        contentPadding = if (compact) 5.dp else 7.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize().testTag("dashboard_nav_trip_tile"),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            CockpitSectionHeader(
                title = when (settings.language) {
                    AppLanguage.AR -> "الملاحة والرحلة"
                    AppLanguage.FA -> "مسیریابی و سفر"
                    AppLanguage.EN -> "NAVIGATION & TRIP"
                },
                badge = if (connectivity.gpsHasFix) "GPS FIX" else if (connectivity.gpsEnabled) "GPS…" else "GPS OFF",
                badgeColor = if (connectivity.gpsHasFix) CockpitColors.StatusGood else CockpitColors.StatusWarning
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .clickable { onLaunchNav() }
                    .padding(horizontal = 2.dp, vertical = if (compact) 0.dp else 1.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val iconBoxSize = if (compact) 26.dp else 34.dp
                if (icon != null) {
                    Image(
                        bitmap = icon.asImageBitmap(),
                        contentDescription = preferredNavApp?.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(iconBoxSize).clip(RoundedCornerShape(9.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(iconBoxSize)
                            .clip(RoundedCornerShape(9.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Navigation,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(if (compact) 16.dp else 20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                    Text(
                        text = preferredNavApp?.label ?: when (settings.language) {
                            AppLanguage.AR -> "تطبيق الملاحة"
                            AppLanguage.FA -> "برنامه مسیریابی"
                            AppLanguage.EN -> "Navigation app"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontSize = if (compact) 12.sp else 14.sp,
                        lineHeight = if (compact) 15.sp else 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when (settings.language) {
                            AppLanguage.AR -> "اضغط لبدء التوجيه"
                            AppLanguage.FA -> "برای شروع مسیریابی لمس کنید"
                            AppLanguage.EN -> "Tap to start guidance"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = if (compact) 10.sp else 11.sp,
                        lineHeight = if (compact) 13.sp else 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(if (compact) 26.dp else 32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
                        .clickable { onNavigate(CockpitRoute.NAVIGATION) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.GpsFixed,
                        contentDescription = when (settings.language) {
                            AppLanguage.AR -> "إعدادات الملاحة"
                            AppLanguage.FA -> "تنظیمات مسیریابی"
                            AppLanguage.EN -> "Navigation settings"
                        },
                        tint = if (connectivity.gpsHasFix) CockpitColors.StatusGood else CockpitColors.StatusWarning,
                        modifier = Modifier.size(if (compact) 16.dp else 18.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.58f),
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.58f),
                                Color.Transparent
                            )
                        )
                    )
                    .testTag("dashboard_nav_trip_divider")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (compact) 3.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                CompactTripMetric(
                    label = strings.tripDistance,
                    value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f", trip.distanceKm), settings.numeralStyle),
                    suffix = "كم",
                    semanticTag = "dashboard_trip_distance_metric",
                    compact = compact,
                    modifier = Modifier.weight(1f)
                )
                CompactTripMetric(
                    label = strings.tripAvgSpeed,
                    value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", trip.averageSpeedKmh), settings.numeralStyle),
                    suffix = unitLabel,
                    semanticTag = "dashboard_trip_avg_speed_metric",
                    compact = compact,
                    modifier = Modifier.weight(1f)
                )
                CompactTripMetric(
                    label = when (settings.language) {
                        AppLanguage.AR -> "وقت الرحلة"
                        AppLanguage.FA -> "مدت سفر"
                        AppLanguage.EN -> "TRIP TIME"
                    },
                    value = tripTimeValue,
                    suffix = null,
                    semanticTag = "dashboard_trip_time_metric",
                    compact = compact,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CompactTripMetric(
    label: String,
    value: String,
    suffix: String?,
    semanticTag: String,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
            .padding(horizontal = 5.dp, vertical = if (compact) 2.dp else 3.dp)
            .testTag(semanticTag),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = if (compact) 9.sp else 10.sp,
            lineHeight = if (compact) 12.sp else 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                value,
                style = MaterialTheme.typography.titleSmall,
                fontSize = if (compact) 13.sp else 14.sp,
                lineHeight = if (compact) 16.sp else 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            if (suffix != null) {
                Text(
                    suffix,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = if (compact) 9.sp else 10.sp,
                    lineHeight = if (compact) 12.sp else 14.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TripFooterMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f))
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun TripMetric(
    label: String,
    value: String,
    suffix: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .padding(horizontal = 7.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.Center
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
            Text(suffix, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
    }
}

@Composable
private fun PinnedAppsLuxuryDock(
    pinnedApps: List<AppInfo>,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    CockpitGlassCard(modifier=modifier, contentPadding = 4.dp) {
        Row(
            modifier=Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            pinnedApps.take(5).forEach { app ->
                val icon = remember(app.packageName, app.activityName) { loadAppIcon(app.packageName, app.activityName) }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onLaunchApp(app) }
                        .padding(horizontal=4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (icon != null) {
                        Image(
                            bitmap = icon.asImageBitmap(),
                            contentDescription = app.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(25.dp).clip(RoundedCornerShape(6.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier.size(25.dp).clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha=.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(app.label.take(1), color=MaterialTheme.colorScheme.primary, fontWeight=FontWeight.Bold)
                        }
                    }
                    Text(
                        app.label,
                        style=MaterialTheme.typography.labelSmall,
                        maxLines=1,
                        overflow=TextOverflow.Ellipsis,
                        modifier=Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
