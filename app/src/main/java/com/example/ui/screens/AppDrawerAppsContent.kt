package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AppInfo
import com.example.ui.components.CockpitGlassCard
import com.example.ui.strings.AppDrawerLabels
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AppDrawerAppsContent(
    apps: List<AppInfo>,
    compact: Boolean,
    isGrid: Boolean,
    search: String,
    selectedFilter: String,
    strings: CockpitStrings,
    labels: AppDrawerLabels,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit,
    onToggleFavorite: (AppInfo) -> Unit,
    onTogglePinned: (AppInfo) -> Unit,
    onOpenOptions: (AppInfo) -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (apps.isEmpty()) {
        val emptyHint = when {
            search.isNotBlank() -> labels.noSearchResultsHint
            selectedFilter == "FAV" -> labels.noFavoriteAppsHint
            selectedFilter == "RECENT" -> labels.noRecentAppsHint
            else -> labels.noMatchingAppsHint
        }
        CockpitGlassCard(modifier = modifier.testTag("app_empty_state")) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(18.dp)
                ) {
                    Icon(
                        if (search.isNotBlank()) Icons.Filled.Search else Icons.Filled.Apps,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                    Text(
                        emptyHint,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    TextButton(onClick = onResetFilters) {
                        Text(strings.allApps)
                    }
                }
            }
        }
    } else if (isGrid) {
        AppDrawerGrid(
            apps = apps,
            compact = compact,
            strings = strings,
            labels = labels,
            loadAppIcon = loadAppIcon,
            onLaunchApp = onLaunchApp,
            onOpenOptions = onOpenOptions,
            modifier = modifier
        )
    } else {
        AppDrawerList(
            apps = apps,
            strings = strings,
            loadAppIcon = loadAppIcon,
            onLaunchApp = onLaunchApp,
            onToggleFavorite = onToggleFavorite,
            onTogglePinned = onTogglePinned,
            onOpenOptions = onOpenOptions,
            modifier = modifier
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppDrawerGrid(
    apps: List<AppInfo>,
    compact: Boolean,
    strings: CockpitStrings,
    labels: AppDrawerLabels,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit,
    onOpenOptions: (AppInfo) -> Unit,
    modifier: Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = if (compact) 94.dp else 112.dp),
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
    ) {
        items(apps, key = { "${it.packageName}/${it.activityName}" }) { app ->
            val iconBmp by produceState<Bitmap?>(null, app.packageName, app.activityName) {
                value = withContext(Dispatchers.IO) {
                    runCatching { loadAppIcon(app.packageName, app.activityName) }.getOrNull()
                }
            }
            CockpitGlassCard(
                modifier = Modifier.combinedClickable(
                    onClick = { onLaunchApp(app) },
                    onLongClick = { onOpenOptions(app) }
                ),
                highlighted = app.isPinnedToDashboard,
                contentPadding = if (compact) 7.dp else 9.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(32.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (app.isPinnedToDashboard) {
                            Icon(
                                Icons.Filled.PushPin,
                                contentDescription = strings.pinToHome,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        if (app.isFavorite) {
                            Icon(
                                Icons.Filled.Star,
                                contentDescription = strings.favoriteToggle,
                                tint = CockpitColors.StatusWarning,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                                .clickable { onOpenOptions(app) }
                                .semantics {
                                    contentDescription = labels.appOptionsLabel
                                    role = Role.Button
                                }
                                .testTag("app_grid_options_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    AppDrawerAppIcon(
                        app = app,
                        bitmap = iconBmp,
                        size = if (compact) 38.dp else 44.dp
                    )
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppDrawerList(
    apps: List<AppInfo>,
    strings: CockpitStrings,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit,
    onToggleFavorite: (AppInfo) -> Unit,
    onTogglePinned: (AppInfo) -> Unit,
    onOpenOptions: (AppInfo) -> Unit,
    modifier: Modifier
) {
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(apps, key = { "${it.packageName}/${it.activityName}" }) { app ->
            val iconBmp by produceState<Bitmap?>(null, app.packageName, app.activityName) {
                value = withContext(Dispatchers.IO) {
                    runCatching { loadAppIcon(app.packageName, app.activityName) }.getOrNull()
                }
            }
            CockpitGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { onLaunchApp(app) },
                        onLongClick = { onOpenOptions(app) }
                    ),
                highlighted = app.isPinnedToDashboard,
                contentPadding = 8.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppDrawerAppIcon(app = app, bitmap = iconBmp, size = 36.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            app.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            app.packageName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row {
                        IconButton(onClick = { onToggleFavorite(app) }, modifier = Modifier.size(44.dp)) {
                            Icon(
                                if (app.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = strings.favoriteToggle,
                                tint = if (app.isFavorite) CockpitColors.StatusWarning
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onTogglePinned(app) }, modifier = Modifier.size(44.dp)) {
                            Icon(
                                Icons.Filled.PushPin,
                                contentDescription = strings.pinToHome,
                                tint = if (app.isPinnedToDashboard) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppDrawerAppIcon(
    app: AppInfo,
    bitmap: Bitmap?,
    size: Dp
) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = app.label,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size).clip(RoundedCornerShape(10.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (app.isFactoryZhongHong) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = app.label.take(2).uppercase(),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
