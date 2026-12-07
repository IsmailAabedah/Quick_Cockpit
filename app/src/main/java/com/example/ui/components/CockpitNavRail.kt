package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.CockpitRoute
import com.example.ui.strings.CockpitStrings

@Composable
fun CockpitNavRail(
    currentRoute: CockpitRoute,
    strings: CockpitStrings,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier = Modifier,
    showSettingsShortcut: Boolean = false
) {
    val metrics = LocalCockpitMetrics.current
    val showLabels = !metrics.isCompactHeight && !metrics.isCompactWidth
    val railWidth = if (showLabels) 72.dp else 54.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(railWidth)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                    )
                )
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f), RoundedCornerShape(16.dp))
            .padding(vertical = if (metrics.isCompactHeight) 3.dp else 6.dp, horizontal = 3.dp)
    ) {
        val useScrollFallback = maxHeight < 220.dp
        val colModifier = if (useScrollFallback) {
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxSize()
        }

        Column(
            modifier = colModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (metrics.isCompactHeight) 2.dp else 4.dp)
        ) {
            val itemModifier = if (useScrollFallback) Modifier.fillMaxWidth().height(34.dp) else Modifier.fillMaxWidth().weight(1f)
            RailItem(Icons.Filled.Home, strings.navHome, currentRoute == CockpitRoute.DASHBOARD, "nav_home", showLabels, metrics.isCompactHeight, itemModifier) {
                onNavigate(CockpitRoute.DASHBOARD)
            }
            RailItem(Icons.Filled.Explore, strings.navNavigation, currentRoute == CockpitRoute.NAVIGATION, "nav_navigation", showLabels, metrics.isCompactHeight, itemModifier) {
                onNavigate(CockpitRoute.NAVIGATION)
            }
            RailItem(Icons.Filled.Apps, strings.navApps, currentRoute == CockpitRoute.APP_DRAWER, "nav_apps", showLabels, metrics.isCompactHeight, itemModifier) {
                onNavigate(CockpitRoute.APP_DRAWER)
            }
            RailItem(Icons.Filled.LibraryMusic, strings.navMedia, currentRoute == CockpitRoute.MEDIA, "nav_media", showLabels, metrics.isCompactHeight, itemModifier) {
                onNavigate(CockpitRoute.MEDIA)
            }
            RailItem(Icons.Filled.DirectionsCar, strings.navVehicle, currentRoute == CockpitRoute.VEHICLE_DETAILS, "nav_vehicle", showLabels, metrics.isCompactHeight, itemModifier) {
                onNavigate(CockpitRoute.VEHICLE_DETAILS)
            }
            RailItem(Icons.Filled.Route, strings.navTrip, currentRoute == CockpitRoute.TRIP_MAINTENANCE, "nav_trip", showLabels, metrics.isCompactHeight, itemModifier) {
                onNavigate(CockpitRoute.TRIP_MAINTENANCE)
            }
            RailItem(Icons.Filled.Phone, strings.navPhone, currentRoute == CockpitRoute.PHONE, "nav_phone", showLabels, metrics.isCompactHeight, itemModifier) {
                onNavigate(CockpitRoute.PHONE)
            }
            if (showSettingsShortcut) {
                RailItem(Icons.Filled.Settings, strings.navSettings, currentRoute == CockpitRoute.SETTINGS, "nav_settings_rail", showLabels, metrics.isCompactHeight, itemModifier) {
                    onNavigate(CockpitRoute.SETTINGS)
                }
            }
        }
    }
}

@Composable
private fun RailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    showLabels: Boolean,
    compactHeight: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.24f),
                            primary.copy(alpha = 0.08f)
                        )
                    )
                } else {
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                }
            )
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) primary.copy(alpha = 0.55f) else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(vertical = 6.dp)
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(primary)
            )
        }
        if (showLabels) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = label,
                    fontSize = 9.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(if (compactHeight) 19.dp else 22.dp)
                )
            }
        }
    }
}
