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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppInfo
import com.example.model.ConnectivityState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.SpeedUnit
import com.example.model.VehicleState
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import java.util.Locale

@Composable
fun NavigationScreen(
    navApps: List<AppInfo>,
    connectivity: ConnectivityState,
    vehicleState: VehicleState,
    liveTrip: LiveTripMetrics,
    settings: LauncherSettings,
    strings: CockpitStrings,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchPreferredNav: () -> Unit,
    onSelectPreferredNav: (String) -> Unit,
    onLaunchNavApp: (AppInfo) -> Unit,
    onLaunchPhoneLink: () -> Unit,
    onOpenGpsSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    val preferredApp = remember(navApps, settings.preferredNavPackage) {
        navApps.firstOrNull { it.packageName == settings.preferredNavPackage } ?: navApps.firstOrNull()
    }
    val preferredIcon = remember(preferredApp?.packageName, preferredApp?.activityName) {
        preferredApp?.let { loadAppIcon(it.packageName, it.activityName) }
    }
    val unitLabel = if (settings.speedUnit == SpeedUnit.MPH) strings.speedUnitMph else strings.speedUnitKmh
    val gpsColor = when {
        connectivity.gpsHasFix -> CockpitColors.StatusGood
        connectivity.gpsEnabled -> CockpitColors.StatusWarning
        else -> CockpitColors.StatusMuted
    }
    val gpsStatusText = when {
        connectivity.gpsHasFix -> strings.navGpsActiveFix
        connectivity.gpsEnabled -> strings.navGpsSearching
        else -> strings.navGpsOff
    }

    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        // Left Stage: Preferred Navigation Hero Launch Card + Live GPS & Driving Context
        Column(
            modifier = Modifier.weight(1.05f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(metrics.sectionGap)
        ) {
            CockpitGlassCard(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                accentColor = primary,
                highlighted = true,
                contentPadding = if (compact) 10.dp else 14.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    CockpitSectionHeader(
                        title = strings.navHubTitle,
                        badge = gpsStatusText,
                        badgeColor = gpsColor
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        primary.copy(alpha = 0.16f),
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    )
                                )
                            )
                            .border(1.dp, primary.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onLaunchPreferredNav)
                            .padding(if (compact) 10.dp else 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (preferredIcon != null) {
                            Image(
                                bitmap = preferredIcon.asImageBitmap(),
                                contentDescription = preferredApp?.label ?: strings.navigateNow,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(if (compact) 46.dp else 54.dp).clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 46.dp else 54.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(primary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Navigation, null, tint = primary, modifier = Modifier.size(28.dp))
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.navPreferredAppLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = preferredApp?.label ?: strings.navigateNow,
                                style = MaterialTheme.typography.headlineMedium,
                                fontSize = if (compact) 17.sp else 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val coordsText = if (connectivity.gpsLatitude != null && connectivity.gpsLongitude != null) {
                                String.format(Locale.US, "%.4f, %.4f", connectivity.gpsLatitude, connectivity.gpsLongitude)
                            } else {
                                weatherOrCityPlaceholder(settings.weatherCityLabel, connectivity.gpsHasFix, strings)
                            }
                            Text(
                                text = coordsText,
                                style = MaterialTheme.typography.labelMedium,
                                color = primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Live Driving Context Row (Real Speed, Gear, Trip Distance)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NavTelemetryChip(
                            label = unitLabel,
                            value = NumeralFormatter.formatSpeed(vehicleState.speedKmh.value, settings.speedUnit, settings.numeralStyle),
                            modifier = Modifier.weight(1f)
                        )
                        NavTelemetryChip(
                            label = strings.navVehicle,
                            value = (vehicleState.gear.value ?: GearPosition.UNKNOWN).name,
                            modifier = Modifier.weight(0.75f)
                        )
                        NavTelemetryChip(
                            label = strings.tripDistance,
                            value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f km", liveTrip.distanceKm), settings.numeralStyle),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onLaunchPreferredNav,
                            modifier = Modifier
                                .weight(1.25f)
                                .height(48.dp)
                                .testTag("nav_hub_launch_btn")
                        ) {
                            Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.navStartGuidance, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onLaunchPhoneLink,
                            modifier = Modifier.weight(0.95f).height(48.dp)
                        ) {
                            Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.phoneLinkLaunch, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(
                            onClick = onOpenGpsSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        ) {
                            Icon(
                                if (connectivity.gpsEnabled) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                                contentDescription = "GPS",
                                tint = gpsColor
                            )
                        }
                    }
                }
            }
        }

        // Right Stage: Installed Navigation Applications & Default Selection
        CockpitGlassCard(
            modifier = Modifier.weight(1.0f).fillMaxHeight(),
            contentPadding = if (compact) 10.dp else 14.dp
        ) {
            CockpitSectionHeader(
                title = strings.navInstalledAppsLabel,
                badge = "${navApps.size}",
                badgeColor = primary
            )
            Spacer(Modifier.height(8.dp))

            if (navApps.isEmpty()) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(primary.copy(alpha = 0.14f))
                            .border(1.dp, primary.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Map, contentDescription = null, tint = primary, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = strings.toastNoNavApp,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = strings.navNoAppsHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onOpenGpsSettings, modifier = Modifier.height(48.dp)) {
                        Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.openSettingsActionLabel)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(navApps, key = { "${it.packageName}/${it.activityName}" }) { app ->
                        val isPreferred = app.packageName == preferredApp?.packageName
                        val iconBmp = remember(app.packageName, app.activityName) {
                            loadAppIcon(app.packageName, app.activityName)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isPreferred) primary.copy(alpha = 0.15f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                                )
                                .border(
                                    1.dp,
                                    if (isPreferred) primary.copy(alpha = 0.72f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onLaunchNavApp(app) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (iconBmp != null) {
                                Image(
                                    bitmap = iconBmp.asImageBitmap(),
                                    contentDescription = app.label,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(38.dp).clip(RoundedCornerShape(9.dp))
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(primary.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Explore, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (isPreferred) {
                                CockpitStatusPill(
                                    label = strings.navDefaultActive,
                                    color = CockpitColors.StatusGood,
                                    icon = {
                                        Icon(Icons.Filled.CheckCircle, null, tint = CockpitColors.StatusGood, modifier = Modifier.size(14.dp))
                                    }
                                )
                            } else {
                                OutlinedButton(
                                    onClick = { onSelectPreferredNav(app.packageName) },
                                    modifier = Modifier.height(38.dp),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                                ) {
                                    Icon(Icons.Filled.Star, null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.navSetDefault, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact embedded Navigation launch widget used inside Dashboard home themes.
 * Clicking directly opens the user's preferred navigation app; trailing hub badge opens the Navigation Hub.
 */
@Composable
fun ThemeNavQuickCard(
    preferredNavApp: AppInfo?,
    gpsHasFix: Boolean,
    gpsEnabled: Boolean,
    strings: CockpitStrings,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchNav: () -> Unit,
    onOpenNavHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    val iconBmp = remember(preferredNavApp?.packageName, preferredNavApp?.activityName) {
        preferredNavApp?.let { loadAppIcon(it.packageName, it.activityName) }
    }
    val gpsColor = when {
        gpsHasFix -> CockpitColors.StatusGood
        gpsEnabled -> CockpitColors.StatusWarning
        else -> CockpitColors.StatusMuted
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.20f),
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
            .border(1.dp, primary.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .clickable(onClick = onLaunchNav)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 6.dp else 8.dp)
            .testTag("theme_nav_card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (iconBmp != null) {
            Image(
                bitmap = iconBmp.asImageBitmap(),
                contentDescription = preferredNavApp?.label ?: strings.navigateNow,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(if (compact) 30.dp else 34.dp).clip(RoundedCornerShape(8.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(if (compact) 30.dp else 34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(primary.copy(alpha = 0.20f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Navigation, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = preferredNavApp?.label ?: strings.navigateNow,
                style = MaterialTheme.typography.titleMedium,
                fontSize = if (compact) 12.sp else 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(gpsColor))
                Text(
                    text = if (gpsHasFix) strings.navGpsActiveFix else strings.navStartGuidance,
                    style = MaterialTheme.typography.labelMedium,
                    fontSize = if (compact) 10.sp else 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        IconButton(
            onClick = onOpenNavHub,
            modifier = Modifier
                .size(if (compact) 36.dp else 40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .testTag("theme_nav_hub_btn")
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = strings.navNavigation,
                tint = primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun NavTelemetryChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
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
            fontFamily = DigitalSpeedFontFamily,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

private fun weatherOrCityPlaceholder(city: String, gpsFix: Boolean, strings: CockpitStrings): String {
    return if (gpsFix) strings.navGpsActiveFix else city.ifBlank { strings.navStartGuidance }
}
