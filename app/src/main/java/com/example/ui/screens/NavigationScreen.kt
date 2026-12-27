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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.example.data.NavigationProviderSelectionPolicy
import com.example.model.AppInfo
import com.example.model.ConnectivityState
import com.example.model.LauncherSettings
import com.example.model.SavedNavigationDestination
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitImeAwareDialog
import com.example.ui.components.CockpitMetricSurface
import com.example.ui.components.CockpitPrimaryButton
import com.example.ui.components.CockpitSecondaryButton
import com.example.ui.components.CockpitStatusPill
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.strings.CockpitStrings
import com.example.ui.strings.NavigationUiStrings
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.theme.NumeralFormatter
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
    onOpenGpsSettings: () -> Unit,
    onRequestGpsPermission: () -> Unit,
    onLaunchSearch: (String, Double?, Double?) -> Unit,
    onLaunchCurrentLocation: () -> Unit,
    onLaunchSavedDestination: (Double, Double, String) -> Unit,
    onSaveCurrentDestination: (String, Double, Double) -> Boolean,
    onRenameSavedDestination: (String, String) -> Boolean,
    onSetDestinationPinned: (String, Boolean) -> Boolean,
    onDeleteSavedDestination: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalCockpitSemanticColors.current
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    val ui = NavigationUiStrings.forLanguage(settings.language)
    val primary = MaterialTheme.colorScheme.primary

    val locationReady = hasGpsPermission &&
        connectivity.gpsHasFix &&
        connectivity.gpsLatitude != null &&
        connectivity.gpsLongitude != null
    val gpsColor = when {
        locationReady -> semantic.good
        !hasGpsPermission -> semantic.warning
        !connectivity.gpsEnabled -> semantic.muted
        else -> semantic.warning
    }
    val gpsStatusText = when {
        !hasGpsPermission -> ui.locationPermissionNeeded
        !connectivity.gpsEnabled -> strings.navGpsOff
        locationReady -> strings.navGpsActiveFix
        else -> strings.navGpsSearching
    }

    val preferredApp = remember(navApps, settings.preferredNavPackage) {
        val selectedPackage = NavigationProviderSelectionPolicy.resolvePackage(
            availablePackages = navApps.map { it.packageName },
            preferredPackage = settings.preferredNavPackage
        )
        navApps.firstOrNull { it.packageName == selectedPackage }
    }
    val accuracyText = connectivity.gpsAccuracyM?.let {
        "${ui.locationAccuracy}: ±${NumeralFormatter.formatDigits(it.roundToInt().toString(), settings.numeralStyle)} ${ui.metersUnit}"
    } ?: "${ui.locationAccuracy}: —"
    val bearing = connectivity.gpsBearingDeg?.takeIf {
        it.isFinite() && it >= 0f && it < 360f && (connectivity.gpsSpeedKmh ?: 0) >= 5
    }
    val directionText = bearing?.let { degree ->
        "${headingName(degree, ui)}  ${NumeralFormatter.formatDigits(degree.roundToInt().toString(), settings.numeralStyle)}°"
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showSaveDialog by rememberSaveable { mutableStateOf(false) }
    var saveError by rememberSaveable { mutableStateOf("") }
    var editingDestinationId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingPlaceName by rememberSaveable { mutableStateOf("") }
    var editError by rememberSaveable { mutableStateOf("") }
    var deletingDestinationId by rememberSaveable { mutableStateOf<String?>(null) }
    var pinNotice by rememberSaveable { mutableStateOf("") }

    val orderedDestinations = remember(savedDestinations) {
        savedDestinations.sortedWith(
            compareByDescending<SavedNavigationDestination> { it.isPinned }
                .thenByDescending { it.createdAtMs }
        )
    }

    fun launchSearch(query: String, nearby: Boolean = false) {
        val clean = NumeralFormatter.normalizeInputDigits(query.trim())
        if (clean.isNotEmpty()) {
            onLaunchSearch(
                clean,
                connectivity.gpsLatitude.takeIf { nearby && locationReady },
                connectivity.gpsLongitude.takeIf { nearby && locationReady }
            )
        }
    }

    Row(
        modifier = modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(metrics.sectionGap)
    ) {
        // Primary area: destination search, useful nearby categories, and personal places.
        CockpitGlassCard(
            modifier = Modifier.weight(1.24f).fillMaxHeight(),
            contentPadding = if (compact) 8.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        ui.searchTitle,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${savedDestinations.size}/${NavigationSavedDestinationLimit}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(160) },
                    modifier = Modifier.fillMaxWidth().testTag("nav_destination_search"),
                    placeholder = {
                        Text(
                            ui.searchHint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { launchSearch(searchQuery) }),
                    trailingIcon = {
                        IconButton(
                            onClick = { launchSearch(searchQuery) },
                            enabled = searchQuery.isNotBlank(),
                            modifier = Modifier.testTag("nav_destination_search_submit"),
                            interactionSource = rememberTouchFeedbackInteractionSource()
                        ) {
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NearbyCategoryButton(
                        label = ui.nearbyFuel,
                        icon = { Icon(Icons.Filled.LocalGasStation, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f).testTag("nav_category_fuel"),
                        enabled = locationReady
                    ) { launchSearch("پمپ بنزین", nearby = true) }
                    NearbyCategoryButton(
                        label = ui.nearbyWorkshop,
                        icon = { Icon(Icons.Filled.Build, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f).testTag("nav_category_workshop"),
                        enabled = locationReady
                    ) { launchSearch("تعمیرگاه", nearby = true) }
                    NearbyCategoryButton(
                        label = ui.nearbyParking,
                        icon = { Icon(Icons.Filled.LocalParking, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f).testTag("nav_category_parking"),
                        enabled = locationReady
                    ) { launchSearch("پارکینگ", nearby = true) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    NearbyCategoryButton(
                        label = ui.nearbyFood,
                        icon = { Icon(Icons.Filled.Restaurant, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f).testTag("nav_category_food"),
                        enabled = locationReady
                    ) { launchSearch("رستوران", nearby = true) }
                    NearbyCategoryButton(
                        label = ui.nearbyHospital,
                        icon = { Icon(Icons.Filled.LocalHospital, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f).testTag("nav_category_hospital"),
                        enabled = locationReady
                    ) { launchSearch("بیمارستان", nearby = true) }
                    Spacer(Modifier.weight(1f))
                }

                Box(
                    modifier = Modifier.fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth().testTag("nav_saved_destinations_panel"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        ui.savedPlaces,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (orderedDestinations.any { it.isPinned }) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                Icons.Filled.PushPin,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                orderedDestinations.count { it.isPinned }.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = primary
                            )
                        }
                    }
                }

                if (pinNotice.isNotBlank()) {
                    Text(
                        pinNotice,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.testTag("nav_pin_notice")
                    )
                }

                if (orderedDestinations.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(if (compact) 68.dp else 82.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Filled.Explore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                                modifier = Modifier.size(25.dp)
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
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        orderedDestinations.forEach { destination ->
                            SavedDestinationRow(
                                destination = destination,
                                ui = ui,
                                onOpen = {
                                    onLaunchSavedDestination(
                                        destination.latitude,
                                        destination.longitude,
                                        destination.name
                                    )
                                },
                                onPin = {
                                    pinNotice = ""
                                    if (!onSetDestinationPinned(destination.id, !destination.isPinned)) {
                                        pinNotice = if (
                                            !destination.isPinned &&
                                            savedDestinations.count { it.isPinned } >= NavigationPinnedDestinationLimit
                                        ) ui.pinLimitReached else ui.pinFailed
                                    }
                                },
                                onEdit = {
                                    editingDestinationId = destination.id
                                    editingPlaceName = destination.name
                                    editError = ""
                                },
                                onDelete = { deletingDestinationId = destination.id }
                            )
                        }
                    }
                }
            }
        }

        // Secondary area: clean GPS state, selected map app, and three primary actions.
        CockpitGlassCard(
            modifier = Modifier.weight(0.96f).fillMaxHeight(),
            accentColor = gpsColor,
            highlighted = true,
            contentPadding = if (compact) 8.dp else 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 11.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        ui.currentPosition,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    CockpitStatusPill(label = gpsStatusText, color = gpsColor)
                }

                CockpitMetricSurface(
                    modifier = Modifier.fillMaxWidth().testTag("nav_gps_location_card"),
                    accentColor = gpsColor,
                    contentPadding = if (compact) 9.dp else 12.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                accuracyText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (directionText != null) {
                                Text(
                                    "${ui.directionOfTravel}: $directionText",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (bearing != null) {
                            NavigationDirectionArrow(
                                bearingDegrees = bearing,
                                ui = ui,
                                compact = compact,
                                modifier = Modifier.testTag("nav_direction_compass")
                            )
                        }
                    }
                }

                if (!hasGpsPermission || !connectivity.gpsEnabled) {
                    CockpitSecondaryButton(
                        onClick = {
                            if (hasGpsPermission) onOpenGpsSettings() else onRequestGpsPermission()
                        },
                        modifier = Modifier.fillMaxWidth()
                            .height(if (compact) 42.dp else 46.dp)
                            .testTag("nav_gps_settings_button")
                    ) {
                        Icon(
                            if (hasGpsPermission) Icons.Filled.GpsOff else Icons.Filled.GpsFixed,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            if (hasGpsPermission) ui.gpsEnableAction else ui.grantPermissionAction,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    ui.selectNavigationApp,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                NavigationAppSelector(
                    navApps = navApps,
                    selectedApp = preferredApp,
                    loadAppIcon = loadAppIcon,
                    compact = compact,
                    ui = ui,
                    emptyHint = strings.navNoAppsHint,
                    onSelect = onSelectPreferredNav
                )

                CockpitPrimaryButton(
                    text = strings.navStartGuidance,
                    icon = Icons.Filled.Navigation,
                    onClick = onLaunchPreferredNav,
                    modifier = Modifier.fillMaxWidth()
                        .height(if (compact) 44.dp else 48.dp)
                        .testTag("nav_hub_launch_btn"),
                    textStyle = MaterialTheme.typography.labelLarge
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    CockpitSecondaryButton(
                        onClick = onLaunchCurrentLocation,
                        enabled = locationReady,
                        modifier = Modifier.weight(1f)
                            .height(if (compact) 42.dp else 46.dp)
                            .testTag("nav_current_location_btn"),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 7.dp)
                    ) {
                        Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            ui.currentPosition,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    CockpitSecondaryButton(
                        onClick = { showSaveDialog = true },
                        enabled = locationReady && savedDestinations.size < NavigationSavedDestinationLimit,
                        modifier = Modifier.weight(1f)
                            .height(if (compact) 42.dp else 46.dp)
                            .testTag("nav_save_current_location"),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 7.dp)
                    ) {
                        Icon(Icons.Filled.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(
                            ui.saveCurrentPlace,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        NavigationPlaceNameDialog(
            title = ui.saveCurrentPlace,
            value = "",
            errorMessage = saveError,
            confirmLabel = ui.saveAction,
            dialogTag = "nav_save_place_dialog",
            fieldTag = "nav_save_place_name",
            confirmTag = "nav_save_place_confirm",
            fieldLabel = ui.placeName,
            cancelLabel = ui.cancelAction,
            onDraftEdited = {
                if (saveError.isNotBlank()) saveError = ""
            },
            onDismiss = {
                showSaveDialog = false
                saveError = ""
            },
            onConfirm = { placeName ->
                val latitude = connectivity.gpsLatitude
                val longitude = connectivity.gpsLongitude
                if (locationReady && latitude != null && longitude != null) {
                    val saved = onSaveCurrentDestination(placeName, latitude, longitude)
                    if (saved) {
                        saveError = ""
                        showSaveDialog = false
                    } else {
                        saveError = when {
                            savedDestinations.size >= NavigationSavedDestinationLimit -> ui.placeLimitReached
                            savedDestinations.any {
                                kotlin.math.abs(it.latitude - latitude) < 0.00008 &&
                                    kotlin.math.abs(it.longitude - longitude) < 0.00008
                            } -> ui.placeAlreadySaved
                            else -> ui.saveFailed
                        }
                    }
                } else {
                    saveError = ui.positionUnavailable
                }
            },
            canConfirm = locationReady
        )
    }

    val editingDestination = editingDestinationId?.let { id ->
        savedDestinations.firstOrNull { it.id == id }
    }
    if (editingDestination != null) {
        NavigationPlaceNameDialog(
            title = ui.renamePlace,
            value = editingPlaceName,
            errorMessage = editError,
            confirmLabel = ui.saveAction,
            dialogTag = "nav_rename_place_dialog",
            fieldTag = "nav_rename_place_name",
            confirmTag = "nav_rename_place_confirm",
            fieldLabel = ui.placeName,
            cancelLabel = ui.cancelAction,
            onDraftEdited = {
                if (editError.isNotBlank()) editError = ""
            },
            onDismiss = {
                editingDestinationId = null
                editError = ""
            },
            onConfirm = { placeName ->
                if (onRenameSavedDestination(editingDestination.id, placeName)) {
                    editingDestinationId = null
                    editError = ""
                } else {
                    editError = ui.renameFailed
                }
            },
            canConfirm = true
        )
    }

    val deletingDestination = deletingDestinationId?.let { id ->
        savedDestinations.firstOrNull { it.id == id }
    }
    if (deletingDestination != null) {
        CockpitImeAwareDialog(onDismissRequest = { deletingDestinationId = null }) {
            val tightViewport = maxHeight < 230.dp
            Surface(
                modifier = Modifier.fillMaxWidth(if (tightViewport) 0.94f else 0.90f)
                    .widthIn(max = 420.dp)
                    .heightIn(max = (maxHeight - 12.dp).coerceAtLeast(1.dp))
                    .testTag("nav_delete_confirmation_dialog"),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 14.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(if (tightViewport) 14.dp else 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        ui.confirmDeletePlace,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        deletingDestination.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        ui.confirmDeletePlaceMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = { deletingDestinationId = null },
                            modifier = Modifier.testTag("nav_delete_cancel"),
                            interactionSource = rememberTouchFeedbackInteractionSource()
                        ) { Text(ui.cancelAction) }
                        TextButton(
                            onClick = {
                                onDeleteSavedDestination(deletingDestination.id)
                                deletingDestinationId = null
                            },
                            modifier = Modifier.testTag("nav_delete_confirm"),
                            interactionSource = rememberTouchFeedbackInteractionSource()
                        ) { Text(ui.deleteAction, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }
}

private const val AppCatalogNeshanPackage = "org.rajman.neshan.traffic.tehran.navigator"
private const val NavigationSavedDestinationLimit = 16
private const val NavigationPinnedDestinationLimit = 4

@Composable
private fun NavigationPlaceNameDialog(
    title: String,
    value: String,
    errorMessage: String,
    confirmLabel: String,
    dialogTag: String,
    fieldTag: String,
    confirmTag: String,
    fieldLabel: String,
    cancelLabel: String,
    onDraftEdited: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    canConfirm: Boolean
) {
    CockpitImeAwareDialog(onDismissRequest = onDismiss) {
        // This modal is composed by the Activity-root overlay, not inline with NavigationScreen.
        // Keep per-keystroke state here so IME composing updates do not recompose the route owner.
        var draftName by rememberSaveable(value) { mutableStateOf(value) }
        val tightViewport = maxHeight < 230.dp
        val dialogMaxHeight = (maxHeight - if (tightViewport) 4.dp else 16.dp).coerceAtLeast(1.dp)
        val formScrollState = rememberScrollState()
        Surface(
            modifier = Modifier.fillMaxWidth(if (tightViewport) 0.94f else 0.90f)
                .widthIn(max = 460.dp)
                .heightIn(max = dialogMaxHeight)
                .testTag(dialogTag),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 14.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(max = dialogMaxHeight)
                    // Keep the editor's viewport tied to the resized modal bounds while the IME opens.
                    // This matches the stable Phone favorite form and prevents the scroll container
                    // from collapsing to its content height during the focused-field resize.
                    .fillMaxHeight()
                    .verticalScroll(formScrollState)
                    .padding(if (tightViewport) 10.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (tightViewport) 7.dp else 10.dp)
            ) {
                Text(
                    title,
                    style = if (tightViewport) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { newValue ->
                        draftName = newValue.take(36)
                        if (errorMessage.isNotBlank()) onDraftEdited()
                    },
                    label = { Text(fieldLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag(fieldTag)
                )
                if (errorMessage.isNotBlank()) {
                    Text(
                        errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag(dialogTag.replace("_dialog", "_cancel")),
                        interactionSource = rememberTouchFeedbackInteractionSource()
                    ) { Text(cancelLabel) }
                    TextButton(
                        onClick = { onConfirm(draftName.trim()) },
                        enabled = canConfirm && draftName.isNotBlank(),
                        modifier = Modifier.testTag(confirmTag),
                        interactionSource = rememberTouchFeedbackInteractionSource()
                    ) { Text(confirmLabel) }
                }
            }
        }
    }
}

@Composable
private fun NavigationAppSelector(
    navApps: List<AppInfo>,
    selectedApp: AppInfo?,
    loadAppIcon: (String, String) -> Bitmap?,
    compact: Boolean,
    ui: NavigationUiStrings,
    emptyHint: String,
    onSelect: (String) -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val selectedIcon = remember(selectedApp?.packageName, selectedApp?.activityName) {
        selectedApp?.let { loadAppIcon(it.packageName, it.activityName) }
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .height(if (compact) 44.dp else 48.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
                .touchFeedbackClickable(enabled = navApps.isNotEmpty(), onClick = { expanded = true })
                .padding(horizontal = 9.dp)
                .testTag("nav_preferred_app_selector"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (selectedIcon != null) {
                Image(
                    bitmap = selectedIcon.asImageBitmap(),
                    contentDescription = selectedApp?.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(25.dp).clip(MaterialTheme.shapes.extraSmall)
                )
            } else {
                Icon(Icons.Filled.Explore, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Text(
                selectedApp?.label ?: emptyHint,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 260.dp)
        ) {
            navApps.forEach { app ->
                val selected = app.packageName == selectedApp?.packageName
                val icon = remember(app.packageName, app.activityName) {
                    loadAppIcon(app.packageName, app.activityName)
                }
                DropdownMenuItem(
                    text = { Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = {
                        if (icon != null) {
                            Image(
                                bitmap = icon.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(24.dp)
                            )
                        } else Icon(Icons.Filled.Explore, contentDescription = null)
                    },
                    trailingIcon = {
                        if (selected) Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    },
                    onClick = {
                        onSelect(app.packageName)
                        expanded = false
                    },
                    modifier = Modifier.testTag("nav_app_choice_${app.packageName}")
                )
            }
        }
    }
}

@Composable
private fun SavedDestinationRow(
    destination: SavedNavigationDestination,
    ui: NavigationUiStrings,
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    var expanded by rememberSaveable(destination.id) { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier.fillMaxWidth()
            .testTag("nav_saved_destination_${destination.id}")
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (destination.isPinned) 0.58f else 0.34f))
            .border(
                1.dp,
                if (destination.isPinned) primary.copy(alpha = 0.42f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f),
                MaterialTheme.shapes.medium
            )
            .padding(start = 9.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (destination.isPinned) {
                Icon(Icons.Filled.PushPin, contentDescription = ui.unpinPlace, tint = primary, modifier = Modifier.size(12.dp))
            }
            Text(
                destination.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onOpen,
            modifier = Modifier.size(38.dp).testTag("nav_saved_destination_open_${destination.id}"),
            interactionSource = rememberTouchFeedbackInteractionSource()
        ) {
            Icon(Icons.Filled.Navigation, contentDescription = ui.openDestination, tint = primary, modifier = Modifier.size(19.dp))
        }
        Box {
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier.size(38.dp).testTag("nav_saved_destination_menu_${destination.id}"),
                interactionSource = rememberTouchFeedbackInteractionSource()
            ) {
                Icon(Icons.Filled.MoreVert, contentDescription = ui.destinationOptions, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(
                    text = { Text(if (destination.isPinned) ui.unpinPlace else ui.pinPlace) },
                    leadingIcon = { Icon(Icons.Filled.PushPin, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onPin()
                    },
                    modifier = Modifier.testTag("nav_saved_destination_pin_${destination.id}")
                )
                DropdownMenuItem(
                    text = { Text(ui.renamePlace) },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                    onClick = {
                        expanded = false
                        onEdit()
                    },
                    modifier = Modifier.testTag("nav_saved_destination_edit_${destination.id}")
                )
                DropdownMenuItem(
                    text = { Text(ui.deleteAction) },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                    onClick = {
                        expanded = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("nav_saved_destination_delete_${destination.id}")
                )
            }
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
        modifier = modifier.height(40.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.52f else 0.24f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (enabled) 0.42f else 0.18f),
                MaterialTheme.shapes.medium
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

private fun headingName(degrees: Float, ui: NavigationUiStrings): String {
    val directions = listOf(
        ui.north, ui.northEast, ui.east, ui.southEast,
        ui.south, ui.southWest, ui.west, ui.northWest
    )
    val index = (((degrees + 22.5f) / 45f).toInt()) % directions.size
    return directions[index]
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
        modifier = modifier.size(arrowSize)
            .clip(MaterialTheme.shapes.medium)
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
                MaterialTheme.shapes.medium
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bearingDegrees != null) {
            Icon(
                Icons.Filled.Navigation,
                contentDescription = ui.directionOfTravel,
                tint = primary,
                modifier = Modifier.size(if (compact) 19.dp else 21.dp).rotate(bearingDegrees)
            )
            Box(
                modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)
                    .size(4.dp).clip(CircleShape).background(semantic.good)
            )
        } else {
            Icon(Icons.Filled.GpsFixed, contentDescription = ui.directionUnavailable, tint = muted, modifier = Modifier.size(19.dp))
        }
    }
}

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
