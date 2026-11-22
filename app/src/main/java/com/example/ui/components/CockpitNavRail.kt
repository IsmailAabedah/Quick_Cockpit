package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.CockpitRoute
import com.example.ui.strings.CockpitStrings

@Composable
fun CockpitNavRail(
    currentRoute: CockpitRoute,
    strings: CockpitStrings,
    onNavigate: (CockpitRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        RailItem(Icons.Filled.Home, strings.navHome, currentRoute == CockpitRoute.DASHBOARD, "nav_home") {
            onNavigate(CockpitRoute.DASHBOARD)
        }
        RailItem(Icons.Filled.Apps, strings.navApps, currentRoute == CockpitRoute.APP_DRAWER, "nav_apps") {
            onNavigate(CockpitRoute.APP_DRAWER)
        }
        RailItem(Icons.Filled.LibraryMusic, strings.navMedia, currentRoute == CockpitRoute.MEDIA, "nav_media") {
            onNavigate(CockpitRoute.MEDIA)
        }
        RailItem(Icons.Filled.DirectionsCar, strings.navVehicle, currentRoute == CockpitRoute.VEHICLE_DETAILS, "nav_vehicle") {
            onNavigate(CockpitRoute.VEHICLE_DETAILS)
        }
        RailItem(Icons.Filled.Route, strings.navTrip, currentRoute == CockpitRoute.TRIP_MAINTENANCE, "nav_trip") {
            onNavigate(CockpitRoute.TRIP_MAINTENANCE)
        }
        RailItem(Icons.Filled.Phone, strings.navPhone, currentRoute == CockpitRoute.PHONE, "nav_phone") {
            onNavigate(CockpitRoute.PHONE)
        }
    }
}

@Composable
private fun RailItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                else Color.Transparent
            )
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}
