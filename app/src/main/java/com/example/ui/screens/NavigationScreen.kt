package com.example.ui.screens

import com.example.ui.touch.rememberTouchFeedbackInteractionSource

import com.example.ui.touch.touchFeedbackClickable
import com.example.ui.components.CockpitMetricSurface
import com.example.ui.components.CockpitImeAwareDialog

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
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
import com.example.model.LauncherSettings
import com.example.model.SavedNavigationDestination
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitPrimaryButton
import com.example.ui.components.CockpitSecondaryButton
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.strings.CockpitStrings
import com.example.ui.strings.NavigationUiStrings
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.theme.NumeralFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun NavigationScreen(
    navApps: List<AppInfo>,
    savedDestinations: List<SavedNavigationDestination>,
    connectivity: ConnectivityState,
    hasGpsPermission: Boolean,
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
    val semantic = LocalCockpitSemanticColors.current
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val ui = NavigationUiStrings.forLanguage(settings.language)
    val primary = MaterialTheme.colorScheme.primary
    val locationReady = hasGpsPermission && connectivity.gpsHasFix &&
        connectivity.gpsLatitude != null && connectivity.gpsLongitude != null
    val gpsColor = when {
        locationReady -> semantic.good
        !hasGpsPermission || connectivity.gpsEnabled -> semantic.warning
        else -> semantic.muted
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
        CockpitImeAwareDialog(
            onDismissRequest = {
                showSaveDialog = false
                saveError = ""
            }
        ) {
            val tightImeViewport = maxHeight < 230.dp
            val dialogMaxHeight = (maxHeight - if (tightImeViewport) 4.dp else 16.dp).coerceAtLeast(1.dp)
            val formScrollState = rememberScrollState()
            Surface(
                modifier = Modifier
                    .fillMaxWidth(if (tightImeViewport) 0.94f else 0.90f)
                    .widthIn(max = 460.dp)
                    .heightIn(max = dialogMaxHeight)
                    .testTag("nav_save_place_dialog"),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 14.dp
            ) {
                val formFields: @Composable () -> Unit = {
                    Text(
                        locationText,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = if (tightImeViewport) 1 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = newPlaceName,
                        onValueChange = {
                            newPlaceName = it.take(36)
                            saveError = ""
                        },
                        label = { Text(ui.placeName) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("nav_save_place_name")
                    )
                    if (saveError.isNotBlank()) {
                        Text(saveError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                val actionRow: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = {
                                showSaveDialog = false
                                saveError = ""
                            },
                            modifier = Modifier.testTag("nav_save_place_cancel"),
                            interactionSource = rememberTouchFeedbackInteractionSource()
                        ) { Text(ui.cancelAction) }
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
                                } else saveError = ui.positionUnavailable
                            },
                            interactionSource = rememberTouchFeedbackInteractionSource()
                        ) { Text(ui.saveAction) }
                    }
                }

                if (tightImeViewport) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = dialogMaxHeight)
                            .verticalScroll(formScrollState)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            ui.saveCurrentPlace,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        formFields()
                        actionRow()
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = dialogMaxHeight)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(ui.saveCurrentPlace, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(formScrollState),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            formFields()
                        }
                        actionRow()
                    }
                }
            }
        }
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
                        .padding(bottom = if (compact) 48.dp else 60.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
                ) {
                CockpitSectionHeader(
                    title = strings.navHubTitle,
                    badge = gpsStatusText,
                    badgeColor = gpsColor
                )

                CockpitMetricSurface(
                    modifier = Modifier.fillMaxWidth().testTag("nav_gps_location_card"),
                    accentColor = gpsColor,
                    contentPadding = if (compact) 8.dp else 12.dp
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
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
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CockpitPrimaryButton(
                        text = strings.navStartGuidance,
                        icon = Icons.Filled.Navigation,
                        onClick = onLaunchPreferredNav,
                        modifier = Modifier
                            .weight(1.15f)
                            .height(if (compact) 40.dp else 44.dp)
                            .testTag("nav_hub_launch_btn"),
                        textStyle = MaterialTheme.typography.labelLarge
                    )
                    CockpitSecondaryButton(
                        onClick = onLaunchCurrentLocation,
                        enabled = locationReady,
                        modifier = Modifier
                            .weight(0.95f)
                            .height(if (compact) 40.dp else 44.dp)
                            .testTag("nav_current_location_btn"),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(ui.currentPosition, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth().testTag("nav_preferred_app_selector"),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
                ) {
                    Text(
                        text = strings.navPreferredAppLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    if (navApps.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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

                    Spacer(Modifier.weight(1f))
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(top = if (compact) 4.dp else 10.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f),
                            MaterialTheme.shapes.medium
                        )
                        .padding(horizontal = 5.dp, vertical = if (compact) 2.dp else 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CockpitSecondaryButton(
                        onClick = { showSaveDialog = true },
                        enabled = locationReady && savedDestinations.size < 16,
                        modifier = Modifier.weight(1f).height(if (compact) 36.dp else 40.dp)
                            .testTag("nav_save_current_location"),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(ui.saveCurrentPlace, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    CockpitSecondaryButton(
                        onClick = onLaunchPhoneLink,
                        modifier = Modifier.size(if (compact) 36.dp else 40.dp)
                            .testTag("nav_phone_link_button"),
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
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f)),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                        color = if (connectivity.networkAvailable) semantic.good else semantic.warning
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
                    shape = MaterialTheme.shapes.small,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { launchSearch(searchQuery) }),
                    trailingIcon = {
                        IconButton(onClick = { launchSearch(searchQuery) }, enabled = searchQuery.isNotBlank(), interactionSource = rememberTouchFeedbackInteractionSource()) {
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
                        modifier = Modifier.weight(1.5f),
                        enabled = locationReady
                    ) { launchSearch("رستوران") }
                    NearbyCategoryButton(
                        label = ui.nearbyHospital,
                        icon = { Icon(Icons.Filled.LocalHospital, null, modifier = Modifier.size(15.dp)) },
                        modifier = Modifier.weight(1.5f),
                        enabled = locationReady
                    ) { launchSearch("بیمارستان") }
                }

                Box(
                    modifier = Modifier.fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f))
                )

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
    val semantic = LocalCockpitSemanticColors.current
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val arrowSize = if (compact) 36.dp else 40.dp

    Box(
        modifier = modifier
            .size(arrowSize)
            .clip(MaterialTheme.shapes.small)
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
                MaterialTheme.shapes.small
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
                    .background(semantic.good)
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
private fun NavigationAppChoice(
    app: AppInfo,
    selected: Boolean,
    icon: Bitmap?,
    onClick: () -> Unit,
    compact: Boolean
) {
    val semantic = LocalCockpitSemanticColors.current
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .background(
                if (selected) primary.copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
            )
            .border(
                1.dp,
                if (selected) primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
                MaterialTheme.shapes.small
            )
            .touchFeedbackClickable(onClick = onClick)
            .testTag("nav_app_choice_${app.packageName}")
            .padding(horizontal = 7.dp, vertical = if (compact) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Image(
                bitmap = icon.asImageBitmap(),
                contentDescription = app.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(if (compact) 24.dp else 29.dp).clip(MaterialTheme.shapes.extraSmall)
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
            Icon(Icons.Filled.CheckCircle, null, tint = semantic.good, modifier = Modifier.size(13.dp))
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
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.52f else 0.24f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (enabled) 0.42f else 0.18f),
                MaterialTheme.shapes.small
            )
            .touchFeedbackClickable(enabled = enabled, onClick = onClick)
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
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.43f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f), MaterialTheme.shapes.small)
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
        IconButton(onClick = onOpen, modifier = Modifier.size(34.dp), interactionSource = rememberTouchFeedbackInteractionSource()) {
            Icon(Icons.Filled.Navigation, contentDescription = null, tint = primary, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp), interactionSource = rememberTouchFeedbackInteractionSource()) {
            Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(17.dp))
        }
    }
}

private fun headingName(degrees: Float, ui: NavigationUiStrings): String {
    val directions = listOf(
        ui.north, ui.northEast, ui.east, ui.southEast,
        ui.south, ui.southWest, ui.west, ui.northWest
    )
    val index = (((degrees + 22.5f) / 45f).toInt()) % directions.size
    return directions[index]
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
    val semantic = LocalCockpitSemanticColors.current
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val primary = MaterialTheme.colorScheme.primary
    val iconBmp = remember(preferredNavApp?.packageName, preferredNavApp?.activityName) {
        preferredNavApp?.let { loadAppIcon(it.packageName, it.activityName) }
    }
    val gpsColor = when {
        gpsHasFix -> semantic.good
        gpsEnabled -> semantic.warning
        else -> semantic.muted
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.20f),
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
            .border(1.dp, primary.copy(alpha = 0.55f), MaterialTheme.shapes.medium)
            .touchFeedbackClickable(onClick = onLaunchNav)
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
                modifier = Modifier.size(if (compact) 30.dp else 34.dp).clip(MaterialTheme.shapes.extraSmall)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(if (compact) 30.dp else 34.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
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
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                .testTag("theme_nav_hub_btn"),
        interactionSource = rememberTouchFeedbackInteractionSource()) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = strings.navNavigation,
                tint = primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
