package com.example.ui.screens

import com.example.ui.touch.touchFeedbackClickable
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import com.example.CockpitRoute
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.DashboardLayoutType
import com.example.model.GearPosition
import com.example.model.GaugeStyle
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
import com.example.ui.components.CockpitIconContainer
import com.example.ui.components.CockpitMetricSurface
import com.example.ui.components.CockpitSeparator
import com.example.ui.components.CockpitSectionHeader
import com.example.ui.components.GearSelectorStrip
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.MediaCard
import com.example.ui.components.QuickSpriteVehicleViewport
import com.example.ui.components.hasLowOrAlertTire
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.theme.LocalCockpitDesignTokens
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.theme.NumeralFormatter
import java.util.Locale


/** Symmetric safe centre lane; null means the dial must stack below the header. */
internal fun calculateSpeedGaugeOverlayWidthPx(
    availableWidthPx: Int,
    leadingHeaderWidthPx: Int,
    trailingHeaderWidthPx: Int,
    sideClearancePx: Int,
    minimumGaugeWidthPx: Int
): Int? {
    val widestHeaderSide = maxOf(
        leadingHeaderWidthPx.coerceAtLeast(0),
        trailingHeaderWidthPx.coerceAtLeast(0)
    )
    val clearance = sideClearancePx.coerceAtLeast(0)
    val candidateWidth = availableWidthPx.coerceAtLeast(0) - widestHeaderSide * 2 - clearance * 2
    return candidateWidth.takeIf { it >= minimumGaugeWidthPx.coerceAtLeast(0) }
}

private enum class SpeedHomeTileSlot {
    Title,
    Badge,
    Gauge,
    Gear
}

private val DEFAULT_HOME_MODULES = listOf("speed", "vehicle", "media", "navigation", "sensors", "trip")

/**
 * Simulates LazyVerticalGrid's sequential span packing so tile height is
 * derived from the rows that will actually be laid out, not from item count.
 */
internal fun calculateHomeDashboardRowCount(
    modules: List<String>,
    columns: Int,
    spans: Map<String, Int>
): Int {
    val columnCount = columns.coerceAtLeast(1)
    var rows = 0
    var occupiedColumns = 0
    modules.forEach { module ->
        val span = (spans[module] ?: 1).coerceIn(1, columnCount)
        if (occupiedColumns + span > columnCount) {
            rows++
            occupiedColumns = 0
        }
        occupiedColumns += span
        if (occupiedColumns == columnCount) {
            rows++
            occupiedColumns = 0
        }
    }
    if (occupiedColumns > 0) rows++
    return rows.coerceAtLeast(1)
}

@Composable
internal fun PremiumHomeDashboard(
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
    onLaunchPhoneLink: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit,
    layoutType: DashboardLayoutType = DashboardLayoutType.LUXURY_COCKPIT
) {
    val metrics = LocalCockpitMetrics.current
    val profile = LocalCockpitThemeSpec.current.designProfile
    val isCustom = settings.homeCustomLayoutEnabled && layoutType == DashboardLayoutType.LUXURY_COCKPIT
    // Preset order remains owned by the selected dashboard layout; theme profiles
    // only change the visual composition and never remove or reorder vehicle modules.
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
    // Compact compositions are profile-aware: Midnight keeps the exact 2×2 RTL quadrants,
    // while the other profiles bring the combined navigation/trip module forward.
    val displayModuleOrder = remember(moduleOrder, isCustom, layoutType, profile, metrics.isCompactHeadUnit) {
        if (isCustom || !metrics.isCompactHeadUnit || layoutType != DashboardLayoutType.LUXURY_COCKPIT) {
            moduleOrder
        } else {
            when (profile) {
                CockpitDesignProfile.MIDNIGHT_LUXURY -> moduleOrder
                CockpitDesignProfile.OBSIDIAN_SPORT,
                CockpitDesignProfile.CHAMPAGNE_TITANIUM,
                CockpitDesignProfile.DAYLIGHT_SILVER ->
                    listOf("media", "navigation_trip") +
                        moduleOrder.filter { it != "media" && it != "navigation_trip" }
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("premium_luxury_dashboard")
    ) {
        val columns = if (isCustom) {
            when {
                moduleOrder.size <= 1 -> 1
                metrics.isCompactHeadUnit -> 2
                moduleOrder.size <= 2 -> 2
                moduleOrder.size == 3 -> 3
                moduleOrder.size == 4 -> 2
                else -> 3
            }
        } else if (
            profile == CockpitDesignProfile.MIDNIGHT_LUXURY &&
            layoutType != DashboardLayoutType.SPORT_DIGITAL
        ) {
            // Midnight keeps the classic balanced two-lane luxury layout.
            2
        } else {
            // The remaining profiles use a three-lane canvas, but each has its
            // own span rhythm so the visual hierarchy is not just a color change.
            3
        }

        val profileSpans = if (isCustom) {
            emptyMap()
        } else if (
            metrics.isCompactHeadUnit &&
            layoutType == DashboardLayoutType.LUXURY_COCKPIT &&
            profile == CockpitDesignProfile.OBSIDIAN_SPORT
        ) {
            // Compact Sport gives the first-row navigation/trip card two lanes;
            // the vehicle tile fills the final lane pair on row two.
            mapOf("navigation_trip" to 2, "vehicle" to 2)
        } else {
            when (profile) {
                CockpitDesignProfile.MIDNIGHT_LUXURY -> when (layoutType) {
                    DashboardLayoutType.SPORT_DIGITAL -> mapOf("speed" to 2, "media" to 2)
                    DashboardLayoutType.INFORMATION_TRIP -> mapOf("navigation_trip" to 2)
                    DashboardLayoutType.WIDE_MEDIA -> mapOf("media" to 2)
                    else -> emptyMap()
                }
                CockpitDesignProfile.OBSIDIAN_SPORT -> when (layoutType) {
                    DashboardLayoutType.LUXURY_COCKPIT -> mapOf("navigation_trip" to 3)
                    DashboardLayoutType.SPORT_DIGITAL -> mapOf("speed" to 2, "media" to 2)
                    DashboardLayoutType.CLASSIC_AUTOMOTIVE -> mapOf("media" to 2)
                    DashboardLayoutType.MINIMAL_DRIVE -> mapOf("media" to 2)
                    DashboardLayoutType.INFORMATION_TRIP -> mapOf("navigation_trip" to 3)
                    DashboardLayoutType.WIDE_MEDIA -> mapOf("media" to 3)
                }
                CockpitDesignProfile.CHAMPAGNE_TITANIUM -> when (layoutType) {
                    // Warm, balanced 2:1 split: speed leads, then the trip module.
                    DashboardLayoutType.LUXURY_COCKPIT ->
                        mapOf("speed" to 2, "navigation_trip" to 2)
                    DashboardLayoutType.SPORT_DIGITAL ->
                        mapOf("vehicle" to 2, "media" to 2)
                    DashboardLayoutType.CLASSIC_AUTOMOTIVE ->
                        mapOf("vehicle" to 2, "navigation" to 2)
                    DashboardLayoutType.MINIMAL_DRIVE ->
                        mapOf("navigation" to 2, "vehicle" to 2)
                    DashboardLayoutType.INFORMATION_TRIP ->
                        mapOf("navigation_trip" to 2, "media" to 3)
                    DashboardLayoutType.WIDE_MEDIA ->
                        mapOf("media" to 2, "navigation" to 3)
                }
                CockpitDesignProfile.DAYLIGHT_SILVER -> when (layoutType) {
                    // Open, daylight hierarchy reverses the lead tile from Champagne.
                    DashboardLayoutType.LUXURY_COCKPIT ->
                        mapOf("vehicle" to 2, "navigation_trip" to 2)
                    DashboardLayoutType.SPORT_DIGITAL ->
                        mapOf("speed" to 2, "navigation" to 2)
                    DashboardLayoutType.CLASSIC_AUTOMOTIVE ->
                        mapOf("speed" to 2, "media" to 2)
                    DashboardLayoutType.MINIMAL_DRIVE ->
                        mapOf("speed" to 2, "media" to 2)
                    DashboardLayoutType.INFORMATION_TRIP ->
                        mapOf("navigation_trip" to 2, "media" to 3)
                    DashboardLayoutType.WIDE_MEDIA ->
                        mapOf("media" to 3, "navigation" to 2)
                }
            }
        }
        val moduleSpans = displayModuleOrder.associateWith { module ->
            profileSpans[module]
                ?: if (isCustom && displayModuleOrder.size == 5 && module == displayModuleOrder.last()) 2
                else 1
        }
        val rowCount = calculateHomeDashboardRowCount(displayModuleOrder, columns, moduleSpans)
        val gridGap = if (isCustom) {
            metrics.sectionGap
        } else {
            when (profile) {
                CockpitDesignProfile.MIDNIGHT_LUXURY -> metrics.sectionGap
                CockpitDesignProfile.OBSIDIAN_SPORT -> maxOf(4.dp, metrics.sectionGap * 0.80f)
                CockpitDesignProfile.CHAMPAGNE_TITANIUM -> metrics.sectionGap * 1.12f
                CockpitDesignProfile.DAYLIGHT_SILVER -> metrics.sectionGap * 0.92f
            }
        }
        val gridGaps = ((rowCount - 1).coerceAtLeast(0) * gridGap.value).dp
        val gridVerticalInsets = metrics.outerPaddingV * 2
        // The dashboard's maxHeight is the actual space left after the top bar and the
        // optional global alert banner. Reserve the visible outer gutters as well before
        // calculating cell height, so each theme keeps a clean edge and no tile is clipped.
        // Only use an internal scroll fallback when the remaining viewport is genuinely
        // too short to show readable controls; never lay tiles out beyond the viewport.
        val availableCellHeight = ((maxHeight - gridGaps - gridVerticalInsets) / rowCount.coerceAtLeast(1))
            .coerceAtLeast(0.dp)
        val navigationTripNeedsReadableHeight = metrics.isUltraCompactHeight &&
            "navigation_trip" in displayModuleOrder
        val minimumCompactCellHeight = when {
            navigationTripNeedsReadableHeight && metrics.isCompactHeadUnit -> 150.dp
            metrics.isCompactHeadUnit -> 108.dp
            else -> 132.dp
        }
        val scrollFallbackCellHeight = when {
            navigationTripNeedsReadableHeight && metrics.isCompactHeadUnit -> 150.dp
            metrics.isCompactHeadUnit -> 108.dp
            else -> 132.dp
        }
        val gridNeedsScroll = availableCellHeight < minimumCompactCellHeight
        val cellHeight = if (gridNeedsScroll) scrollFallbackCellHeight else availableCellHeight
        val useEqualMidnightQuadrants =
            !isCustom &&
                profile == CockpitDesignProfile.MIDNIGHT_LUXURY &&
                layoutType == DashboardLayoutType.LUXURY_COCKPIT &&
                displayModuleOrder.size == 4 &&
                columns == 2

        @Composable
        fun renderHomeModule(module: String, tileModifier: Modifier) {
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
                onLaunchPhoneLink = onLaunchPhoneLink,
                onNavigate = onNavigate,
                modifier = tileModifier
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(gridGap)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("premium_home_grid_columns_$columns")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("premium_home_grid_rows_$rowCount")
                ) {
                    if (useEqualMidnightQuadrants) {
                        // The default compact cockpit is a true 2×2 composition.
                        // Weighted rows keep all four panels equal and visible even
                        // when the global alert banner reduces the dashboard viewport.
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    horizontal = metrics.outerPaddingH,
                                    vertical = metrics.outerPaddingV
                                )
                                .testTag("premium_home_module_grid"),
                            verticalArrangement = Arrangement.spacedBy(gridGap)
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gridGap)
                            ) {
                                renderHomeModule(
                                    displayModuleOrder[0],
                                    Modifier.weight(1f).fillMaxHeight()
                                )
                                renderHomeModule(
                                    displayModuleOrder[1],
                                    Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(gridGap)
                            ) {
                                renderHomeModule(
                                    displayModuleOrder[2],
                                    Modifier.weight(1f).fillMaxHeight()
                                )
                                renderHomeModule(
                                    displayModuleOrder[3],
                                    Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        }
                    } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                horizontal = metrics.outerPaddingH,
                                vertical = metrics.outerPaddingV
                            )
                            .testTag("premium_home_module_grid"),
                        horizontalArrangement = Arrangement.spacedBy(gridGap),
                        verticalArrangement = Arrangement.spacedBy(gridGap),
                        userScrollEnabled = gridNeedsScroll
                    ) {
                        items(
                            items = displayModuleOrder,
                            key = { it },
                            span = { module -> GridItemSpan(moduleSpans[module] ?: 1) }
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
                                onLaunchPhoneLink = onLaunchPhoneLink,
                                onNavigate = onNavigate,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(cellHeight)
                            )
                        }
                    }
                    }
                }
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
    onLaunchPhoneLink: () -> Unit,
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
            onLaunchPhoneLink = onLaunchPhoneLink,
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
internal fun SpeedHomeTile(
    vehicle: VehicleState,
    settings: LauncherSettings,
    unitLabel: String,
    strings: CockpitStrings,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier
) {
    val metrics = LocalCockpitMetrics.current
    val profile = LocalCockpitThemeSpec.current.designProfile
    val legacyArrangement = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> Arrangement.SpaceBetween
        CockpitDesignProfile.OBSIDIAN_SPORT -> Arrangement.spacedBy(3.dp)
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> Arrangement.spacedBy(5.dp)
        CockpitDesignProfile.DAYLIGHT_SILVER -> Arrangement.SpaceBetween
    }
    val isCircularGauge = settings.gaugeStyle == GaugeStyle.CIRCULAR
    val legacyContentPadding = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> if (metrics.isCompactHeadUnit) 8.dp else 12.dp
        CockpitDesignProfile.OBSIDIAN_SPORT -> 5.dp
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> if (metrics.isCompactHeadUnit) 8.dp else 12.dp
        CockpitDesignProfile.DAYLIGHT_SILVER -> 7.dp
    }

    // Circular mode owns this effective padding so the card cannot add the same
    // profile minimum a second time and move the measured header-row origin.
    val viewportContentPadding = if (metrics.isUltraCompactHeight) {
        minOf(legacyContentPadding, metrics.cardPadding)
    } else {
        legacyContentPadding
    }
    val minimumProfilePadding = if (metrics.isUltraCompactHeight) 4.dp else 6.dp
    val circularContentPadding = if (profile == CockpitDesignProfile.MIDNIGHT_LUXURY) {
        maxOf(viewportContentPadding, minimumProfilePadding)
    } else {
        viewportContentPadding
    }
    val speedTitle = when (settings.language) {
        AppLanguage.AR -> "السرعة"
        AppLanguage.FA -> "سرعت"
        AppLanguage.EN -> "SPEED"
    }

    CockpitGlassCard(
        modifier = modifier.testTag("dashboard_speed_tile"),
        accentColor = MaterialTheme.colorScheme.primary,
        contentPadding = if (isCircularGauge) circularContentPadding else legacyContentPadding,
        applyProfileMinimumContentPadding = !isCircularGauge
    ) {
        if (!isCircularGauge) {
            // Keep every non-circular style on the original Column path unchanged.
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = legacyArrangement
            ) {
                CockpitSectionHeader(
                    title = speedTitle,
                    badge = vehicle.speedSource.name,
                    modifier = Modifier.testTag("dashboard_speed_section_header")
                )
                AdaptiveSpeedometer(
                    gaugeStyle = settings.gaugeStyle,
                    speedKmh = vehicle.speedKmh.value,
                    speedUnit = settings.speedUnit,
                    speedSource = vehicle.speedSource,
                    numeralStyle = settings.numeralStyle,
                    unitLabel = unitLabel,
                    dashboardEmphasis = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                        .padding(top = 2.dp, bottom = 6.dp)
                        .testTag("dashboard_speed_gauge")
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp)
                        .testTag("dashboard_speed_gear_surface")
                ) {
                    GearSelectorStrip(
                        gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                        sportStep = vehicle.sportStep,
                        numeralStyle = settings.numeralStyle,
                        modifier = Modifier.fillMaxSize().offset(y = 1.dp),
                        compact = true,
                        boldLabels = true,
                        fillHeight = true
                    )
                }
            }
        } else {
            /*
             * This is a weighted Column child. Its constraints are the actual
             * inner card viewport after uniform card padding and any page compression.
             */
            SubcomposeLayout(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("dashboard_speed_content_region")
            ) { constraints ->
                val contentWidth = constraints.maxWidth
                val contentHeight = constraints.maxHeight

                val requestedGearHeightPx = 32.dp.roundToPx()
                val minimumGearHeightPx = minOf(24.dp.roundToPx(), contentHeight)
                val headerMaxHeightPx = (contentHeight - minimumGearHeightPx).coerceAtLeast(0)

                val badge = subcompose(SpeedHomeTileSlot.Badge) {
                    SpeedHomeTileHeaderBadge(
                        badge = vehicle.speedSource.name,
                        badgeColor = MaterialTheme.colorScheme.primary
                    )
                }.first().measure(
                    Constraints(maxWidth = contentWidth, maxHeight = headerMaxHeightPx)
                )

                val headerGapPx = 8.dp.roundToPx()
                val titleMaxWidth = (contentWidth - badge.width - headerGapPx).coerceAtLeast(0)
                val titlePlaceable = subcompose(SpeedHomeTileSlot.Title) {
                    SpeedHomeTileHeaderTitle(title = speedTitle)
                }.first().measure(
                    Constraints(maxWidth = titleMaxWidth, maxHeight = headerMaxHeightPx)
                )
                val headerHeight = maxOf(titlePlaceable.height, badge.height)

                // Normally the gearbox wrapper stays 32 dp high. If the complete
                // measured header needs room, the wrapper can contract, but not
                // below the 24 dp reservation used to bound the header measurement.
                val gearSurfaceHeightPx = minOf(
                    requestedGearHeightPx,
                    (contentHeight - headerHeight).coerceAtLeast(0)
                )
                val gearSurface = subcompose(SpeedHomeTileSlot.Gear) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(gearSurfaceHeightPx.toDp())
                            .testTag("dashboard_speed_gear_surface")
                    ) {
                        GearSelectorStrip(
                            gear = vehicle.gear.value ?: GearPosition.UNKNOWN,
                            sportStep = vehicle.sportStep,
                            numeralStyle = settings.numeralStyle,
                            modifier = Modifier.fillMaxSize().offset(y = 1.dp),
                            compact = true,
                            boldLabels = true,
                            fillHeight = true
                        )
                    }
                }.first().measure(
                    Constraints.fixed(contentWidth, gearSurfaceHeightPx)
                )

                val gearTop = (contentHeight - gearSurface.height).coerceAtLeast(0)
                val gaugeGearClearancePx = minOf(
                    4.dp.roundToPx(),
                    (gearTop - headerHeight).coerceAtLeast(0)
                )
                val gaugeBottom = (gearTop - gaugeGearClearancePx).coerceAtLeast(0)
                val overlayGaugeWidth = calculateSpeedGaugeOverlayWidthPx(
                    availableWidthPx = contentWidth,
                    leadingHeaderWidthPx = titlePlaceable.width,
                    trailingHeaderWidthPx = badge.width,
                    sideClearancePx = 8.dp.roundToPx(),
                    minimumGaugeWidthPx = 64.dp.roundToPx()
                )
                val useHeaderCenterLane = overlayGaugeWidth != null

                val fallbackGapRequested = when (profile) {
                    CockpitDesignProfile.OBSIDIAN_SPORT -> 3.dp.roundToPx()
                    CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 5.dp.roundToPx()
                    CockpitDesignProfile.MIDNIGHT_LUXURY,
                    CockpitDesignProfile.DAYLIGHT_SILVER -> 0
                }
                val fallbackGap = minOf(
                    fallbackGapRequested,
                    ((gaugeBottom - headerHeight).coerceAtLeast(0)) / 2
                )
                val gaugeWidth = overlayGaugeWidth ?: contentWidth

                // Critical coordinate contract: y=0 is the top of the header row
                // inside the content inset. The circle never reaches the card edge.
                val gaugeTop = if (useHeaderCenterLane) 0 else headerHeight + fallbackGap
                val gaugeHeight = if (useHeaderCenterLane) {
                    gaugeBottom
                } else {
                    (gaugeBottom - headerHeight - fallbackGap * 2).coerceAtLeast(0)
                }
                val gauge = subcompose(SpeedHomeTileSlot.Gauge) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag(
                                if (useHeaderCenterLane) {
                                    "dashboard_speed_gauge_overlay_region"
                                } else {
                                    "dashboard_speed_gauge_stacked_region"
                                }
                            )
                    ) {
                        AdaptiveSpeedometer(
                            gaugeStyle = GaugeStyle.CIRCULAR,
                            speedKmh = vehicle.speedKmh.value,
                            speedUnit = settings.speedUnit,
                            speedSource = vehicle.speedSource,
                            numeralStyle = settings.numeralStyle,
                            unitLabel = unitLabel,
                            dashboardEmphasis = true,
                            modifier = Modifier
                                .fillMaxSize()
                                .touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
                                .testTag("dashboard_speed_gauge")
                        )
                    }
                }.first().measure(
                    Constraints.fixed(gaugeWidth, gaugeHeight)
                )

                layout(contentWidth, contentHeight) {
                    gauge.placeRelative(
                        x = (contentWidth - gaugeWidth) / 2,
                        y = gaugeTop
                    )
                    titlePlaceable.placeRelative(
                        x = 0,
                        y = ((headerHeight - titlePlaceable.height) / 2).coerceAtLeast(0)
                    )
                    badge.placeRelative(
                        x = contentWidth - badge.width,
                        y = ((headerHeight - badge.height) / 2).coerceAtLeast(0)
                    )
                    gearSurface.placeRelative(x = 0, y = gearTop)
                }
            }
        }
    }
}

/** Separate measured header items provide exact localized widths to the centre-lane guard. */
@Composable
private fun SpeedHomeTileHeaderTitle(title: String) {
    val tokens = LocalCockpitDesignTokens.current
    val markerShape = RoundedCornerShape(tokens.sectionMarkerRadius)
    Row(
        modifier = Modifier.testTag("dashboard_speed_header_title"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.sectionHeaderGap)
    ) {
        Box(
            modifier = Modifier
                .width(tokens.sectionMarkerWidth)
                .height(tokens.sectionMarkerHeight)
                .clip(markerShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = MaterialTheme.typography.titleMedium.fontWeight ?: FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SpeedHomeTileHeaderBadge(
    badge: String,
    badgeColor: Color
) {
    val tokens = LocalCockpitDesignTokens.current
    val badgeShape = RoundedCornerShape(tokens.headerBadgeRadius)
    Text(
        text = badge,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = badgeColor,
        maxLines = 1,
        modifier = Modifier
            .testTag("dashboard_speed_header_badge")
            .clip(badgeShape)
            .background(badgeColor.copy(alpha = tokens.headerBadgeFillAlpha))
            .border(
                tokens.cardBorderWidth,
                badgeColor.copy(alpha = tokens.headerBadgeBorderAlpha),
                badgeShape
            )
            .padding(horizontal = 7.dp, vertical = 2.dp)
    )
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
    val semantic = LocalCockpitSemanticColors.current
    val hasTpmsAlert = vehicle.tpms.hasLowOrAlertTire()
    val profile = LocalCockpitThemeSpec.current.designProfile
    CockpitGlassCard(
        modifier = modifier.testTag("dashboard_vehicle_tile"),
        accentColor = if (hasTpmsAlert) semantic.critical else MaterialTheme.colorScheme.primary,
        highlighted = hasTpmsAlert,
        contentPadding = when (profile) {
            CockpitDesignProfile.MIDNIGHT_LUXURY -> 6.dp
            CockpitDesignProfile.OBSIDIAN_SPORT -> 4.dp
            CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 8.dp
            CockpitDesignProfile.DAYLIGHT_SILVER -> 6.dp
        }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(
                when (profile) {
                    CockpitDesignProfile.MIDNIGHT_LUXURY -> 3.dp
                    CockpitDesignProfile.OBSIDIAN_SPORT -> 2.dp
                    CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 5.dp
                    CockpitDesignProfile.DAYLIGHT_SILVER -> 3.dp
                }
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.extraSmall)
                    .touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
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
                        com.example.model.EngineRunningState.RUNNING -> semantic.good
                        com.example.model.EngineRunningState.STOPPED -> semantic.muted
                        else -> semantic.warning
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
                visualScale = 1.0f,
                onTap = { onNavigate(CockpitRoute.VEHICLE_DETAILS) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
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
    val semantic = LocalCockpitSemanticColors.current
    val icon = remember(preferredNavApp?.packageName, preferredNavApp?.activityName) {
        preferredNavApp?.let { loadAppIcon(it.packageName, it.activityName) }
    }
    val profile = LocalCockpitThemeSpec.current.designProfile
    val title = when (settings.language) {
        AppLanguage.AR -> "الملاحة"
        AppLanguage.FA -> "مسیریابی"
        AppLanguage.EN -> "NAVIGATION"
    }
    CockpitGlassCard(
        modifier = modifier
            .touchFeedbackClickable { onLaunchNav() }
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
                badgeColor = if (connectivity.gpsHasFix) semantic.good else semantic.warning
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                CockpitIconContainer(
                    containerSize = when (profile) {
                        CockpitDesignProfile.MIDNIGHT_LUXURY -> 42.dp
                        CockpitDesignProfile.OBSIDIAN_SPORT -> 36.dp
                        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 42.dp
                        CockpitDesignProfile.DAYLIGHT_SILVER -> 38.dp
                    },
                    contentPadding = if (profile == CockpitDesignProfile.OBSIDIAN_SPORT) 2.dp else 4.dp
                ) {
                    if (icon != null) {
                        Image(
                            bitmap = icon.asImageBitmap(),
                            contentDescription = preferredNavApp?.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            Icons.Filled.Navigation,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxSize()
                        )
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
                modifier = Modifier.touchFeedbackClickable { onNavigate(CockpitRoute.NAVIGATION) }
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
    val semantic = LocalCockpitSemanticColors.current
    val doorStatus = when {
        vehicle.doors.anyOpenIncludingTrunk -> strings.doorOpenAlert
        vehicle.doors.status == SignalStatus.LIVE -> strings.doorsAllClosed
        else -> strings.unavailable
    }
    val doorColor = when {
        vehicle.doors.anyOpenIncludingTrunk -> semantic.warning
        vehicle.doors.status == SignalStatus.LIVE -> semantic.good
        else -> semantic.muted
    }
    val beltStatus = when (vehicle.driverSeatbelt.value) {
        SeatbeltState.BUCKLED -> strings.seatbeltBuckled
        SeatbeltState.UNBUCKLED -> strings.seatbeltUnbuckled
        else -> strings.unavailable
    }
    val beltColor = when (vehicle.driverSeatbelt.value) {
        SeatbeltState.BUCKLED -> semantic.good
        SeatbeltState.UNBUCKLED -> semantic.critical
        else -> semantic.muted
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
        tpmsAlert -> semantic.critical
        vehicle.tpms.wheels.all { it.isReady && it.pressureBar != null && it.status == SignalStatus.LIVE } -> semantic.good
        else -> semantic.muted
    }

    CockpitGlassCard(
        modifier = modifier
            .touchFeedbackClickable { onNavigate(CockpitRoute.VEHICLE_DETAILS) }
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
                badgeColor = if (tpmsAlert) semantic.critical else MaterialTheme.colorScheme.primary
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
            .clip(MaterialTheme.shapes.extraSmall)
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
            .touchFeedbackClickable { onNavigate(CockpitRoute.TRIP_MAINTENANCE) }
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
    // Compact controls only when the remaining route viewport is genuinely ultra-compact.
    val compact = LocalCockpitMetrics.current.isUltraCompactHeight
    val profile = LocalCockpitThemeSpec.current.designProfile
    val icon = remember(preferredNavApp?.packageName, preferredNavApp?.activityName) {
        preferredNavApp?.let { loadAppIcon(it.packageName, it.activityName) }
    }
    val tripTimeValue = NumeralFormatter.formatDuration(currentTripElapsedSeconds(trip), settings.numeralStyle)
    val tilePadding = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> if (compact) 6.dp else 8.dp
        CockpitDesignProfile.OBSIDIAN_SPORT -> if (compact) 3.dp else 4.dp
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> if (compact) 3.dp else 9.dp
        CockpitDesignProfile.DAYLIGHT_SILVER -> if (compact) 3.dp else 6.dp
    }
    val sectionSpacing = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> if (compact) 3.dp else 7.dp
        CockpitDesignProfile.OBSIDIAN_SPORT -> if (compact) 2.dp else 3.dp
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> if (compact) 2.dp else 8.dp
        CockpitDesignProfile.DAYLIGHT_SILVER -> if (compact) 2.dp else 6.dp
    }
    val navigationSurface = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY ->
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
        CockpitDesignProfile.OBSIDIAN_SPORT ->
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
        CockpitDesignProfile.CHAMPAGNE_TITANIUM ->
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
        CockpitDesignProfile.DAYLIGHT_SILVER ->
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.24f)
    }
    val navigationSettingsShape = if (profile == CockpitDesignProfile.MIDNIGHT_LUXURY) {
        MaterialTheme.shapes.small
    } else CircleShape
    val compactMetricNeedsTextRoom = compact && LocalCockpitMetrics.current.isUltraCompactHeight &&
        profile != CockpitDesignProfile.MIDNIGHT_LUXURY
    val metricRowHeight = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> if (compact) 52.dp else 44.dp
        CockpitDesignProfile.OBSIDIAN_SPORT -> when {
            compactMetricNeedsTextRoom -> 38.dp
            compact -> 32.dp
            else -> 40.dp
        }
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> when {
            compactMetricNeedsTextRoom -> 38.dp
            compact -> 32.dp
            else -> 46.dp
        }
        CockpitDesignProfile.DAYLIGHT_SILVER -> when {
            compactMetricNeedsTextRoom -> 38.dp
            compact -> 32.dp
            else -> 42.dp
        }
    }

    BoxWithConstraints(modifier = modifier.testTag("theme_nav_card")) {
        // The route viewport adjusts geometry density when the alert banner
        // reduces available height. Convert the measured tile back to host-scale dp
        // before selecting the fallback so normal navigation controls remain readable.
        val tileHeightAtHostScale = maxHeight * LocalCockpitMetrics.current.compactLayoutScale
        val ultraCompact = profile == CockpitDesignProfile.MIDNIGHT_LUXURY &&
            tileHeightAtHostScale < 132.dp
        CockpitGlassCard(
            modifier = Modifier.fillMaxSize(),
            accentColor = MaterialTheme.colorScheme.secondary,
            contentPadding = tilePadding
        ) {
            if (ultraCompact) {
                UltraCompactNavigationTripContent(
                    trip = trip,
                    tripTimeValue = tripTimeValue,
                    icon = icon,
                    preferredNavApp = preferredNavApp,
                    connectivity = connectivity,
                    settings = settings,
                    strings = strings,
                    unitLabel = unitLabel,
                    navigationSurface = navigationSurface,
                    navigationSettingsShape = navigationSettingsShape,
                    onLaunchNav = onLaunchNav,
                    onNavigate = onNavigate
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().testTag("dashboard_nav_trip_tile"),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    val semantic = LocalCockpitSemanticColors.current
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_nav_section"),
                        verticalArrangement = Arrangement.spacedBy(sectionSpacing)
                    ) {
                        CockpitSectionHeader(
                            title = when (settings.language) {
                                AppLanguage.AR -> "الملاحة والرحلة"
                                AppLanguage.FA -> "مسیریابی و سفر"
                                AppLanguage.EN -> "NAVIGATION & TRIP"
                            },
                            badge = navigationGpsStatusLabel(settings.language, connectivity),
                            badgeColor = if (connectivity.gpsHasFix) semantic.good else semantic.warning
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (compact) 40.dp else 44.dp)
                                .clip(if (profile == CockpitDesignProfile.MIDNIGHT_LUXURY) MaterialTheme.shapes.small else MaterialTheme.shapes.extraSmall)
                                .background(navigationSurface)
                                .touchFeedbackClickable { onLaunchNav() }
                                .padding(horizontal = if (profile == CockpitDesignProfile.OBSIDIAN_SPORT) 4.dp else 6.dp)
                                .testTag("dashboard_nav_launch_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
                        ) {
                            val iconBoxSize = when (profile) {
                                CockpitDesignProfile.MIDNIGHT_LUXURY -> if (compact) 30.dp else 34.dp
                                CockpitDesignProfile.OBSIDIAN_SPORT -> if (compact) 28.dp else 30.dp
                                CockpitDesignProfile.CHAMPAGNE_TITANIUM -> if (compact) 32.dp else 36.dp
                                CockpitDesignProfile.DAYLIGHT_SILVER -> if (compact) 30.dp else 32.dp
                            }
                            CockpitIconContainer(
                                containerSize = iconBoxSize,
                                contentPadding = if (compact) 2.dp else 3.dp
                            ) {
                                if (icon != null) {
                                    Image(
                                        bitmap = icon.asImageBitmap(),
                                        contentDescription = preferredNavApp?.label,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize().testTag("dashboard_nav_app_icon")
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.Navigation,
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.fillMaxSize().testTag("dashboard_nav_app_icon")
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
                                    fontSize = if (compact) 13.sp else 14.sp,
                                    lineHeight = if (compact) 15.sp else 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("dashboard_nav_app_label")
                                )
                                Text(
                                    text = when (settings.language) {
                                        AppLanguage.AR -> "اضغط لبدء التوجيه"
                                        AppLanguage.FA -> "برای شروع مسیریابی لمس کنید"
                                        AppLanguage.EN -> "Tap to start guidance"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 11.sp,
                                    lineHeight = if (compact) 13.sp else 15.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("dashboard_nav_launch_subtitle")
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 32.dp else 34.dp)
                                    .clip(navigationSettingsShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.64f), navigationSettingsShape)
                                    .touchFeedbackClickable { onNavigate(CockpitRoute.NAVIGATION) }
                                    .testTag("dashboard_nav_settings_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.GpsFixed,
                                    contentDescription = when (settings.language) {
                                        AppLanguage.AR -> "إعدادات الملاحة"
                                        AppLanguage.FA -> "تنظیمات مسیریابی"
                                        AppLanguage.EN -> "Navigation settings"
                                    },
                                    tint = if (connectivity.gpsHasFix) semantic.good else semantic.warning,
                                    modifier = Modifier.size(if (compact) 18.dp else 20.dp).testTag("dashboard_nav_settings_icon")
                                )
                            }
                        }
                    }
                    NavigationTripDivider(profile)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(metricRowHeight)
                            .testTag("dashboard_trip_metrics_row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactTripMetric(
                            label = strings.tripDistance,
                            value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.1f", trip.distanceKm), settings.numeralStyle),
                            suffix = "كم",
                            semanticTag = "dashboard_trip_distance_metric",
                            compact = compact,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                        CompactTripMetric(
                            label = strings.tripAvgSpeed,
                            value = NumeralFormatter.formatDigits(String.format(Locale.US, "%.0f", trip.averageSpeedKmh), settings.numeralStyle),
                            suffix = unitLabel,
                            semanticTag = "dashboard_trip_avg_speed_metric",
                            compact = compact,
                            modifier = Modifier.weight(1f).fillMaxHeight()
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
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

private fun navigationGpsStatusLabel(
    language: AppLanguage,
    connectivity: ConnectivityState
): String {
    return when (language) {
        AppLanguage.AR -> when {
            connectivity.gpsHasFix -> "الموقع جاهز"
            connectivity.gpsEnabled -> "جارٍ البحث"
            else -> "غير مفعّل"
        }
        AppLanguage.FA -> when {
            connectivity.gpsHasFix -> "موقعیت آماده"
            connectivity.gpsEnabled -> "در حال جست‌وجو"
            else -> "غیرفعال"
        }
        AppLanguage.EN -> when {
            connectivity.gpsHasFix -> "GPS FIX"
            connectivity.gpsEnabled -> "GPS…"
            else -> "GPS OFF"
        }
    }
}

@Composable
private fun NavigationTripDivider(profile: CockpitDesignProfile) {
    when (profile) {
        CockpitDesignProfile.CHAMPAGNE_TITANIUM,
        CockpitDesignProfile.DAYLIGHT_SILVER -> {
            CockpitSeparator(
                modifier = Modifier.testTag("dashboard_nav_trip_divider")
            )
        }
        CockpitDesignProfile.MIDNIGHT_LUXURY,
        CockpitDesignProfile.OBSIDIAN_SPORT -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .testTag("dashboard_nav_trip_divider")
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MaterialTheme.colorScheme.secondary.copy(
                                    alpha = if (profile == CockpitDesignProfile.OBSIDIAN_SPORT) 0.72f else 0.58f
                                ),
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                                MaterialTheme.colorScheme.secondary.copy(
                                    alpha = if (profile == CockpitDesignProfile.OBSIDIAN_SPORT) 0.72f else 0.58f
                                ),
                                Color.Transparent
                            )
                        )
                    )
            )
        }
    }
}

@Composable
private fun UltraCompactNavigationTripContent(
    trip: LiveTripMetrics,
    tripTimeValue: String,
    icon: Bitmap?,
    preferredNavApp: AppInfo?,
    connectivity: ConnectivityState,
    settings: LauncherSettings,
    strings: CockpitStrings,
    unitLabel: String,
    navigationSurface: Color,
    navigationSettingsShape: androidx.compose.ui.graphics.Shape,
    onLaunchNav: () -> Unit,
    onNavigate: (CockpitRoute) -> Unit
) {
    val semantic = LocalCockpitSemanticColors.current
    val profile = LocalCockpitThemeSpec.current.designProfile
    Column(
        modifier = Modifier.fillMaxSize().testTag("dashboard_nav_trip_tile"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dashboard_nav_section"),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(18.dp)
                    .testTag("dashboard_nav_trip_ultra_compact_content"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (settings.language) {
                        AppLanguage.AR -> "الملاحة والرحلة"
                        AppLanguage.FA -> "مسیریابی و سفر"
                        AppLanguage.EN -> "NAVIGATION & TRIP"
                    },
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = navigationGpsStatusLabel(settings.language, connectivity),
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (connectivity.gpsHasFix) semantic.good else semantic.warning,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(navigationSurface)
                    .touchFeedbackClickable { onLaunchNav() }
                    .padding(horizontal = 4.dp)
                    .testTag("dashboard_nav_launch_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (icon != null) {
                    Image(
                        bitmap = icon.asImageBitmap(),
                        contentDescription = preferredNavApp?.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(20.dp).testTag("dashboard_nav_app_icon")
                    )
                } else {
                    Icon(
                        Icons.Filled.Navigation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp).testTag("dashboard_nav_app_icon")
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = preferredNavApp?.label ?: when (settings.language) {
                            AppLanguage.AR -> "تطبيق الملاحة"
                            AppLanguage.FA -> "برنامه مسیریابی"
                            AppLanguage.EN -> "Navigation app"
                        },
                        fontSize = 10.sp,
                        modifier = Modifier.testTag("dashboard_nav_app_label"),
                        lineHeight = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                    Text(
                        text = when (settings.language) {
                            AppLanguage.AR -> "اضغط لبدء التوجيه"
                            AppLanguage.FA -> "برای شروع مسیریابی لمس کنید"
                            AppLanguage.EN -> "Tap to start guidance"
                        },
                        fontSize = 8.sp,
                        lineHeight = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                        modifier = Modifier.testTag("dashboard_nav_launch_subtitle")
                    )
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(navigationSettingsShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.64f),
                            navigationSettingsShape
                        )
                        .touchFeedbackClickable { onNavigate(CockpitRoute.NAVIGATION) }
                        .testTag("dashboard_nav_settings_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Filled.GpsFixed,
                        contentDescription = when (settings.language) {
                            AppLanguage.AR -> "إعدادات الملاحة"
                            AppLanguage.FA -> "تنظیمات مسیریابی"
                            AppLanguage.EN -> "Navigation settings"
                        },
                        tint = if (connectivity.gpsHasFix) semantic.good else semantic.warning,
                        modifier = Modifier.size(16.dp).testTag("dashboard_nav_settings_icon")
                    )
                }
            }
        }
        NavigationTripDivider(profile)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // Keep the compact fallback readable: three metrics still need enough
                // height for a centered label and value without touching clipped edges.
                .height(50.dp)
                .testTag("dashboard_trip_metrics_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CompactTripMetric(
                label = strings.tripDistance,
                value = NumeralFormatter.formatDigits(
                    String.format(Locale.US, "%.1f", trip.distanceKm),
                    settings.numeralStyle
                ),
                suffix = "كم",
                semanticTag = "dashboard_trip_distance_metric",
                compact = true,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
            CompactTripMetric(
                label = strings.tripAvgSpeed,
                value = NumeralFormatter.formatDigits(
                    String.format(Locale.US, "%.0f", trip.averageSpeedKmh),
                    settings.numeralStyle
                ),
                suffix = unitLabel,
                semanticTag = "dashboard_trip_avg_speed_metric",
                compact = true,
                modifier = Modifier.weight(1f).fillMaxHeight()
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
                compact = true,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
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
    ultraCompact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val profile = LocalCockpitThemeSpec.current.designProfile
    val alertReducedViewport = LocalCockpitMetrics.current.isUltraCompactHeight
    // Arabic glyphs in the default theme sit optically low inside their line boxes.
    // Lift the compact default-theme text cluster slightly so its visible ink, not
    // only its Compose layout bounds, reads as vertically centered in the metric panel.
    val opticalVerticalOffset = if (
        compact && !ultraCompact && profile == CockpitDesignProfile.MIDNIGHT_LUXURY
    ) (-3).dp else 0.dp
    CockpitMetricSurface(
        modifier = modifier.testTag(semanticTag),
        accentColor = when (profile) {
            CockpitDesignProfile.MIDNIGHT_LUXURY -> MaterialTheme.colorScheme.secondary
            CockpitDesignProfile.OBSIDIAN_SPORT -> MaterialTheme.colorScheme.primary
            CockpitDesignProfile.CHAMPAGNE_TITANIUM -> MaterialTheme.colorScheme.secondary
            CockpitDesignProfile.DAYLIGHT_SILVER -> MaterialTheme.colorScheme.primary
        },
        contentPadding = if (ultraCompact) 4.dp
            else if (compact && profile == CockpitDesignProfile.MIDNIGHT_LUXURY) 4.dp
            else if (compact && alertReducedViewport) 1.dp
            else if (compact) 2.dp else 4.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = opticalVerticalOffset)
                .padding(
                    horizontal = if (ultraCompact) 1.dp
                        else if (compact && profile == CockpitDesignProfile.MIDNIGHT_LUXURY) 3.dp
                        else if (compact) 2.dp else 4.dp,
                    vertical = if (compact && profile == CockpitDesignProfile.MIDNIGHT_LUXURY && !ultraCompact) 2.dp else 0.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                label,
                modifier = Modifier.testTag("${semanticTag}_label"),
                style = MaterialTheme.typography.labelSmall.copy(
                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                ),
                textAlign = TextAlign.Center,
                fontSize = if (ultraCompact) 7.sp else if (compact && profile == CockpitDesignProfile.MIDNIGHT_LUXURY) 9.sp else if (compact) 9.sp else 10.sp,
                lineHeight = if (ultraCompact) 8.sp else if (compact) 11.sp else 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)
            ) {
                Text(
                    value,
                    modifier = Modifier.testTag("${semanticTag}_value"),
                    style = MaterialTheme.typography.titleSmall.copy(
                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                    ),
                    fontSize = if (ultraCompact) 9.sp else if (compact && profile == CockpitDesignProfile.MIDNIGHT_LUXURY) 12.5.sp else if (compact) 12.5.sp else 14.sp,
                    lineHeight = if (ultraCompact) 11.sp else if (compact) 15.sp else 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
                if (suffix != null) {
                    Text(
                        suffix,
                        style = MaterialTheme.typography.labelSmall.copy(
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        fontSize = if (ultraCompact) 7.sp else if (compact) 8.5.sp else 10.sp,
                        lineHeight = if (ultraCompact) 8.sp else if (compact) 11.sp else 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.testTag("${semanticTag}_suffix")
                    )
                }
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
    val profile = LocalCockpitThemeSpec.current.designProfile
    CockpitMetricSurface(
        modifier = modifier,
        accentColor = MaterialTheme.colorScheme.secondary,
        contentPadding = 3.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 3.dp, vertical = if (profile == CockpitDesignProfile.MIDNIGHT_LUXURY) 2.dp else 0.dp),
            verticalArrangement = Arrangement.Center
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
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun TripMetric(
    label: String,
    value: String,
    suffix: String,
    modifier: Modifier = Modifier
) {
    val profile = LocalCockpitThemeSpec.current.designProfile
    CockpitMetricSurface(
        modifier = modifier,
        accentColor = MaterialTheme.colorScheme.secondary,
        contentPadding = 5.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = if (profile == CockpitDesignProfile.MIDNIGHT_LUXURY) 2.dp else 0.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    suffix,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
    }
}
