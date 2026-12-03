package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppInfo
import com.example.model.ConnectivityState
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.SavedNavigationDestination
import com.example.model.SpeedUnit
import com.example.model.VehicleState
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.strings.CockpitStrings
import com.example.ui.strings.NavigationUiStrings
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.NumeralFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun NavigationScreen(
    navApps: List<AppInfo>,
    savedDestinations: List<SavedNavigationDestination>,
    connectivity: ConnectivityState,
    hasGpsPermission: Boolean,
    vehicleState: VehicleState,
    liveTrip: LiveTripMetrics,
    settings: LauncherSettings,
    strings: CockpitStrings,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchPreferredNav: () -> Unit,
    onSelectPreferredNav: (String) -> Unit,
    onLaunchPhoneLink: () -> Unit,
    onOpenGpsSettings: () -> Unit,
    onRequestGpsPermission: () -> Unit,
    onLaunchSearch: (String, Double?, Double?) -> Unit,
    onLaunchCurrentLocation: () -> Unit,
    onLaunchSavedDestination: (Double, Double, String) -> Unit,
    onSaveCurrentDestination: (String, Double, Double) -> Boolean,
    onDeleteSavedDestination: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val ui = NavigationUiStrings.forLanguage(settings.language)
    val primary = MaterialTheme.colorScheme.primary
    val locationReady = hasGpsPermission && connectivity.gpsHasFix &&
        connectivity.gpsLatitude != null && connectivity.gpsLongitude != null
    val gpsColor = when {
        locationReady -> CockpitColors.StatusGood
        !hasGpsPermission || connectivity.gpsEnabled -> CockpitColors.StatusWarning
        else -> CockpitColors.StatusMuted
    }
    val gpsStatusText = when {
        !hasGpsPermission -> ui.locationPermissionNeeded
        locationReady -> strings.navGpsActiveFix
        connectivity.gpsEnabled -> strings.navGpsSearching
        else -> strings.navGpsOff
    }
    val preferredApp = remember(navApps, settings.preferredNavPackage) {
        navApps.firstOrNull { it.packageName == settings.preferredNavPackage }
            ?: navApps.firstOrNull { it.packageName == "org.rajman.neshan.traffic.tehran.navigator" }
            ?: navApps.firstOrNull()
    }
    val locationText = if (locationReady) {
        String.format(Locale.US, "%.5f, %.5f", connectivity.gpsLatitude, connectivity.gpsLongitude)
    } else {
        ui.positionUnavailable
    }
    val accuracyText = connectivity.gpsAccuracyM?.let {
        "${ui.locationAccuracy}: ±${NumeralFormatter.formatDigits(it.roundToInt().toString(), settings.numeralStyle)} ${ui.metersUnit}"
    } ?: "${ui.locationAccuracy}: —"
    val bearing = connectivity.gpsBearingDeg?.takeIf { (connectivity.gpsSpeedKmh ?: 0) >= 5 }
    val directionText = bearing?.let { degree ->
        "${headingName(degree, ui)}  ${NumeralFormatter.formatDigits(degree.roundToInt().toString(), settings.numeralStyle)}°"
    } ?: ui.directionUnavailable
    val speedValue = vehicleState.speedKmh.value?.let {
        NumeralFormatter.formatSpeed(it, settings.speedUnit, settings.numeralStyle)
    } ?: "—"
    val speedLabel = if (settings.speedUnit == SpeedUnit.MPH) strings.speedUnitMph else strings.speedUnitKmh
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }
    var newPlaceName by rememberSaveable { mutableStateOf("") }
    var saveError by rememberSaveable { mutableStateOf("") }

    fun launchSearch(query: String) {
        val clean = query.trim()
        if (clean.isNotEmpty()) {
            onLaunchSearch(
                clean,
                connectivity.gpsLatitude.takeIf { locationReady },
                connectivity.gpsLongitude.takeIf { locationReady }
            )
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = {
                showSaveDialog = false
                saveError = ""
            },
            title = { Text(ui.saveCurrentPlace, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(locationText, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = newPlaceName,
                        onValueChange = {
                            newPlaceName = it.take(36)
                            saveError = ""
                        },
                        label = { Text(ui.placeName) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (saveError.isNotBlank()) {
                        Text(saveError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newPlaceName.isNotBlank() && locationReady,
                    onClick = {
                        val lat = connectivity.gpsLatitude
                        val lon = connectivity.gpsLongitude
                        if (lat != null && lon != null) {
                            val saved = onSaveCurrentDestination(newPlaceName.trim(), lat, lon)
                            if (saved) {
                                newPlaceName = ""
                                saveError = ""
                                showSaveDialog = false
                            } else {
                                saveError = when {
                                    savedDestinations.size >= 16 -> ui.placeLimitReached
                                    savedDestinations.any {
                                        kotlin.math.abs(it.latitude - lat) < 0.00008 &&
                                            kotlin.math.abs(it.longitude - lon) < 0.00008
                                    } -> ui.placeAlreadySaved
                                    else -> ui.positionUnavailable
                                }
                            }
                        } else {
                            saveError = ui.positionUnavailable
                        }
                    }
                ) { Text(ui.saveAction) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSaveDialog = false
                    saveError = ""
                }) { Text(ui.cancelAction) }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }

    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        // Live vehicle/GPS panel and navigation-app selector.
        CockpitGlassCard(
            modifier = Modifier.weight(0.98f).fillMaxHeight(),
            accentColor = primary,
            highlighted = true,
            contentPadding = if (compact) 9.dp else 13.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize()
                        .padding(bottom = if (compact) 48.dp else 60.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 9.dp)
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
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f))
                        .border(1.dp, gpsColor.copy(alpha = 0.42f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            locationText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (locationReady) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (compact) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    accuracyText,
                                    modifier = Modifier.weight(0.92f),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    if (bearing != null) "${ui.directionOfTravel}: $directionText" else ui.directionUnavailable,
                                    modifier = Modifier.weight(1.08f),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (bearing != null) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (bearing != null) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                accuracyText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                if (bearing != null) "${ui.directionOfTravel}: $directionText" else ui.directionUnavailable,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (bearing != null) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (bearing != null) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    NavigationDirectionArrow(
                        bearingDegrees = bearing,
                        ui = ui,
                        compact = compact,
                        modifier = Modifier.testTag("nav_direction_compass")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = onLaunchPreferredNav,
                        modifier = Modifier
                            .weight(1.15f)
                            .height(if (compact) 38.dp else 48.dp)
                            .testTag("nav_hub_launch_btn"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Navigation, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(strings.navStartGuidance, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onLaunchCurrentLocation,
                        enabled = locationReady,
                        modifier = Modifier
                            .weight(0.95f)
                            .height(if (compact) 38.dp else 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 7.dp)
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(ui.currentPosition, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NavigationMetric(
                        label = speedLabel,
                        value = speedValue,
                        modifier = Modifier.weight(1f)
                    )
                    NavigationMetric(
                        label = strings.navVehicle,
                        value = gearLabel(vehicleState.gear.value ?: GearPosition.UNKNOWN),
                        modifier = Modifier.weight(0.78f)
                    )
                    NavigationMetric(
                        label = strings.tripDistance,
                        value = NumeralFormatter.formatDigits(
                            String.format(Locale.US, "%.1f ${ui.kilometersUnit}", liveTrip.distanceKm),
                            settings.numeralStyle
                        ),
                        modifier = Modifier.weight(1.12f).testTag("nav_trip_distance_value")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                        .padding(horizontal = 8.dp, vertical = if (compact) 4.dp else 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        strings.tripAvgSpeed,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        NumeralFormatter.formatSpeed(liveTrip.averageSpeedKmh.roundToInt(), settings.speedUnit, settings.numeralStyle),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        strings.tripIgnitionTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        formatDuration(liveTrip.ignitionElapsedSec, ui, settings.numeralStyle),
                        modifier = Modifier.testTag("nav_ignition_time_value"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.navPreferredAppLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    if (navApps.isNotEmpty()) {
                        navApps.forEach { app ->
                            NavigationAppChoice(
                                app = app,
                                selected = app.packageName == preferredApp?.packageName,
                                icon = remember(app.packageName, app.activityName) {
                                    loadAppIcon(app.packageName, app.activityName)
                                },
                                onClick = { onSelectPreferredNav(app.packageName) },
                                compact = compact
                            )
                        }
                    } else {
                        Text(
                            text = strings.navNoAppsHint,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

            }
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(top = if (compact) 4.dp else 10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 5.dp, vertical = if (compact) 2.dp else 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showSaveDialog = true },
                        enabled = locationReady && savedDestinations.size < 16,
                        modifier = Modifier.weight(1f).height(if (compact) 36.dp else 40.dp)
                            .testTag("nav_save_current_location"),
                        shape = RoundedCornerShape(11.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(ui.saveCurrentPlace, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = onLaunchPhoneLink,
                        modifier = Modifier.size(if (compact) 36.dp else 40.dp)
                            .testTag("nav_phone_link_button"),
                        shape = RoundedCornerShape(11.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                    ) {
                        Icon(Icons.Filled.PhoneAndroid, contentDescription = null, modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        onClick = {
                            if (hasGpsPermission) onOpenGpsSettings() else onRequestGpsPermission()
                        },
                        modifier = Modifier
                            .size(if (compact) 38.dp else 40.dp)
                            .testTag("nav_gps_settings_button")
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f))
                    ) {
                        Icon(if (hasGpsPermission) Icons.Filled.GpsFixed else Icons.Filled.GpsOff, contentDescription = "GPS settings", tint = gpsColor)
                    }
                }
            }
        }

        // Search, nearby categories and on-device saved destinations.
        CockpitGlassCard(
            modifier = Modifier.weight(1.02f).fillMaxHeight(),
            contentPadding = if (compact) 10.dp else 13.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        ui.searchTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    CockpitStatusPill(
                        label = if (connectivity.networkAvailable) ui.onlineMode else ui.offlineMode,
                        color = if (connectivity.networkAvailable) CockpitColors.StatusGood else CockpitColors.StatusWarning
                    )
                }

                Text(
                    ui.offlineNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(160) },
                    modifier = Modifier.fillMaxWidth().testTag("nav_destination_search"),
                    placeholder = { Text(ui.searchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { launchSearch(searchQuery) }),
                    trailingIcon = {
                        IconButton(onClick = { launchSearch(searchQuery) }, enabled = searchQuery.isNotBlank()) {
                            Icon(Icons.Filled.Search, contentDescription = ui.searchAction, tint = primary)
                        }
                    }
                )

                Text(
                    ui.nearbyTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    NearbyCategoryButton(
                        label = ui.nearbyFuel,
                        icon = { Icon(Icons.Filled.LocalGasStation, null, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.weight(1f),
                        enabled = locationReady
                    ) { launchSearch("پمپ بنزین") }
                    NearbyCategoryButton(
                        label = ui.nearbyWorkshop,
                        icon = { Icon(Icons.Filled.Build, null, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.weight(1f),
                        enabled = locationReady
                    ) { launchSearch("تعمیرگاه") }
                    NearbyCategoryButton(
                        label = ui.nearbyParking,
                        icon = { Icon(Icons.Filled.LocalParking, null, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.weight(1f),
                        enabled = locationReady
                    ) { launchSearch("پارکینگ") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    NearbyCategoryButton(
                        label = ui.nearbyFood,
                        icon = { Icon(Icons.Filled.Restaurant, null, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.weight(1f),
                        enabled = locationReady
                    ) { launchSearch("رستوران") }
                    NearbyCategoryButton(
                        label = ui.nearbyHospital,
                        icon = { Icon(Icons.Filled.LocalHospital, null, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.weight(1f),
                        enabled = locationReady
                    ) { launchSearch("بیمارستان") }
                    Spacer(Modifier.weight(1f))
                }

                Row(
                    modifier = Modifier.testTag("nav_saved_destinations_panel"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        ui.savedPlaces,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${savedDestinations.size}/16",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (savedDestinations.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(if (compact) 68.dp else 86.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(
                                Icons.Filled.Explore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                ui.noSavedPlaces,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        savedDestinations.forEach { destination ->
                            SavedDestinationRow(
                                destination = destination,
                                onOpen = {
                                    onLaunchSavedDestination(
                                        destination.latitude,
                                        destination.longitude,
                                        destination.name
                                    )
                                },
                                onDelete = { onDeleteSavedDestination(destination.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationDirectionArrow(
    bearingDegrees: Float?,
    ui: NavigationUiStrings,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val arrowSize = if (compact) 36.dp else 40.dp

    Box(
        modifier = modifier
            .size(arrowSize)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        primary.copy(alpha = if (bearingDegrees != null) 0.20f else 0.08f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                    )
                )
            )
            .border(
                1.dp,
                primary.copy(alpha = if (bearingDegrees != null) 0.36f else 0.16f),
                RoundedCornerShape(12.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bearingDegrees != null) {
            Icon(
                Icons.Filled.Navigation,
                contentDescription = ui.directionOfTravel,
                tint = primary,
                modifier = Modifier
                    .size(if (compact) 19.dp else 21.dp)
                    .rotate(bearingDegrees)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(CockpitColors.StatusGood)
            )
        } else {
            Text(
                "—",
                color = muted,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
        }
    }
}

@Composable
private fun NavigationMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f))
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun NavigationAppChoice(
    app: AppInfo,
    selected: Boolean,
    icon: Bitmap?,
    onClick: () -> Unit,
    compact: Boolean
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) primary.copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
            )
            .border(
                1.dp,
                if (selected) primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = if (compact) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Image(
                bitmap = icon.asImageBitmap(),
                contentDescription = app.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(if (compact) 24.dp else 29.dp).clip(RoundedCornerShape(6.dp))
            )
        } else {
            Icon(Icons.Filled.Explore, null, tint = primary, modifier = Modifier.size(22.dp))
        }
        Text(
            app.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) {
            Icon(Icons.Filled.CheckCircle, null, tint = CockpitColors.StatusGood, modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
private fun NearbyCategoryButton(
    label: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.52f else 0.24f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (enabled) 0.42f else 0.18f),
                RoundedCornerShape(10.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        icon()
        Spacer(Modifier.width(3.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun SavedDestinationRow(
    destination: SavedNavigationDestination,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nav_saved_destination_${destination.id}")
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.43f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f), RoundedCornerShape(11.dp))
            .padding(start = 8.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                destination.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                String.format(Locale.US, "%.4f, %.4f", destination.latitude, destination.longitude),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        IconButton(onClick = onOpen, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Filled.Navigation, contentDescription = null, tint = primary, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(17.dp))
        }
    }
}

private fun gearLabel(gear: GearPosition): String = when (gear) {
    GearPosition.P -> "P"
    GearPosition.R -> "R"
    GearPosition.N -> "N"
    GearPosition.D -> "D"
    GearPosition.S -> "S"
    GearPosition.UNKNOWN -> "—"
}

private fun headingName(degrees: Float, ui: NavigationUiStrings): String {
    val directions = listOf(
        ui.north, ui.northEast, ui.east, ui.southEast,
        ui.south, ui.southWest, ui.west, ui.northWest
    )
    val index = (((degrees + 22.5f) / 45f).toInt()) % directions.size
    return directions[index]
}

private fun formatDuration(
    totalSeconds: Long,
    ui: NavigationUiStrings,
    numeralStyle: com.example.model.NumeralStyle
): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val minutes = (safe % 3600L) / 60L
    val value = if (hours > 0) {
        String.format(Locale.US, "%d:%02d", hours, minutes)
    } else {
        minutes.toString()
    }
    val unit = if (hours > 0) ui.hoursShort else ui.minutesShort
    return "${NumeralFormatter.formatDigits(value, numeralStyle)} $unit"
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
