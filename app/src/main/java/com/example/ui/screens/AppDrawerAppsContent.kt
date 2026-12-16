package com.example.ui.screens

import com.example.ui.touch.rememberTouchFeedbackInteractionSource
import com.example.ui.touch.touchFeedbackCombinedClickable



import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AppInfo
import com.example.ui.components.CockpitGlassCard
import com.example.ui.strings.AppDrawerLabels
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.LocalCockpitSemanticColors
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
    onOpenOptions: (AppInfo) -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (apps.isEmpty()) {
        val emptyHint = when {
            search.isNotBlank() -> labels.noSearchResultsHint
            selectedFilter == "FAV" -> labels.noFavoriteAppsHint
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
                    TextButton(onClick = onResetFilters, interactionSource = rememberTouchFeedbackInteractionSource()) {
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
            loadAppIcon = loadAppIcon,
            onLaunchApp = onLaunchApp,
            onOpenOptions = onOpenOptions,
            modifier = modifier
        )
    } else {
        AppDrawerList(
            apps = apps,
            compact = compact,
            strings = strings,
            loadAppIcon = loadAppIcon,
            onLaunchApp = onLaunchApp,
            onToggleFavorite = onToggleFavorite,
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
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit,
    onOpenOptions: (AppInfo) -> Unit,
    modifier: Modifier
) {
    val semantic = LocalCockpitSemanticColors.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 92.dp),
        modifier = modifier.testTag("app_grid"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 9.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
    ) {
        items(apps, key = { "${it.packageName}/${it.activityName}" }) { app ->
            val iconBmp by produceState<Bitmap?>(null, app.packageName, app.activityName) {
                value = withContext(Dispatchers.IO) {
                    runCatching { loadAppIcon(app.packageName, app.activityName) }.getOrNull()
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 78.dp)
                    .touchFeedbackCombinedClickable(
                        onClick = { onLaunchApp(app) },
                        onLongClick = { onOpenOptions(app) }
                    )
                    .testTag("app_grid_item")
                    .padding(vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 50.dp else 54.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)),
                    contentAlignment = Alignment.Center
                ) {
                    AppDrawerAppIcon(
                        app = app,
                        bitmap = iconBmp,
                        size = if (compact) 42.dp else 46.dp
                    )
                    if (app.isFavorite) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = strings.favoriteToggle,
                            tint = semantic.warning,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(14.dp)
                        )
                    }
                }
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppDrawerList(
    apps: List<AppInfo>,
    compact: Boolean,
    strings: CockpitStrings,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit,
    onToggleFavorite: (AppInfo) -> Unit,
    onOpenOptions: (AppInfo) -> Unit,
    modifier: Modifier
) {
    val semantic = LocalCockpitSemanticColors.current
    LazyColumn(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        items(apps, key = { "${it.packageName}/${it.activityName}" }) { app ->
            val iconBmp by produceState<Bitmap?>(null, app.packageName, app.activityName) {
                value = withContext(Dispatchers.IO) {
                    runCatching { loadAppIcon(app.packageName, app.activityName) }.getOrNull()
                }
            }
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .touchFeedbackCombinedClickable(
                            onClick = { onLaunchApp(app) },
                            onLongClick = { onOpenOptions(app) }
                        )
                        .testTag("app_list_item")
                        .padding(horizontal = 6.dp, vertical = if (compact) 4.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AppDrawerAppIcon(app = app, bitmap = iconBmp, size = 38.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            app.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            app.packageName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { onToggleFavorite(app) },
                        modifier = Modifier.size(38.dp).testTag("app_list_favorite"),
                    interactionSource = rememberTouchFeedbackInteractionSource()) {
                        Icon(
                            if (app.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = strings.favoriteToggle,
                            tint = if (app.isFavorite) semantic.warning
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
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
            modifier = Modifier.size(size).clip(MaterialTheme.shapes.extraSmall)
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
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
