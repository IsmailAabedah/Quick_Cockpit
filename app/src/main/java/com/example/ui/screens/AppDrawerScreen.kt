package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppCategory
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.ui.components.CockpitSegmentedTab
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.strings.AppDrawerLabels
import com.example.ui.strings.appDrawerLabels
import com.example.ui.strings.CockpitStrings

@Composable
fun AppDrawerScreen(
    apps: List<AppInfo>,
    language: AppLanguage,
    strings: CockpitStrings,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit,
    onToggleFavorite: (AppInfo) -> Unit,
    onTogglePinned: (AppInfo) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onRequestUninstall: (String) -> Unit,
    onOpenFileManager: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenAndroidSettings: () -> Unit,
    onOpenFactoryCarSettings: () -> Unit,
    onLaunchPhoneLink: () -> Unit,
    onPickApkToInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val compact = LocalCockpitMetrics.current.isCompactHeadUnit
    val drawerLabels = appDrawerLabels(language)
    var search by remember { mutableStateOf("") }
    var isGrid by remember { mutableStateOf(true) }
    var showFactoryApps by remember { mutableStateOf(true) }
    var selectedFilter by remember { mutableStateOf("ALL") }
    var actionTarget by remember { mutableStateOf<AppInfo?>(null) }

    val filtered = remember(apps, search, showFactoryApps, selectedFilter) {
        filterAppsForDrawer(apps, search, showFactoryApps, selectedFilter)
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        RoundedCornerShape(13.dp)
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (search.isEmpty()) {
                        Text(
                            text = strings.searchApps,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    BasicTextField(
                        value = search,
                        onValueChange = { search = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().testTag("app_search_input")
                    )
                }
            }
            FilterChip(
                selected = showFactoryApps,
                onClick = { showFactoryApps = !showFactoryApps },
                label = { Text(strings.openFactoryApp, maxLines = 1) }
            )
            IconButton(
                onClick = { isGrid = !isGrid },
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(11.dp)
                    )
                    .testTag("app_view_toggle")
            ) {
                Icon(
                    if (isGrid) Icons.Filled.List else Icons.Filled.GridView,
                    contentDescription = strings.navApps
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CockpitSegmentedTab(
                label = strings.allApps,
                selected = selectedFilter == "ALL",
                onClick = { selectedFilter = "ALL" }
            )
            CockpitSegmentedTab(
                label = strings.favorites,
                selected = selectedFilter == "FAV",
                onClick = { selectedFilter = "FAV" }
            )
            CockpitSegmentedTab(
                label = drawerLabels.recentApps,
                selected = selectedFilter == "RECENT",
                onClick = { selectedFilter = "RECENT" },
                modifier = Modifier.testTag("app_filter_recent"),
                leadingIcon = {
                    Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(14.dp))
                }
            )
            AppCategory.entries.forEach { category ->
                CockpitSegmentedTab(
                    label = localizedCategory(category, language),
                    selected = selectedFilter == category.name,
                    onClick = { selectedFilter = category.name }
                )
            }
        }

        AppDrawerToolsRow(
            strings = strings,
            labels = drawerLabels,
            onLaunchPhoneLink = onLaunchPhoneLink,
            onOpenFileManager = onOpenFileManager,
            onOpenBrowser = onOpenBrowser,
            onOpenFactoryCarSettings = onOpenFactoryCarSettings,
            onOpenAndroidSettings = onOpenAndroidSettings,
            onPickApkToInstall = onPickApkToInstall
        )

        AppDrawerAppsContent(
            apps = filtered,
            compact = compact,
            isGrid = isGrid,
            search = search,
            selectedFilter = selectedFilter,
            strings = strings,
            labels = drawerLabels,
            loadAppIcon = loadAppIcon,
            onLaunchApp = onLaunchApp,
            onToggleFavorite = onToggleFavorite,
            onTogglePinned = onTogglePinned,
            onOpenOptions = { actionTarget = it },
            onResetFilters = {
                search = ""
                selectedFilter = "ALL"
                showFactoryApps = true
            },
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
    }

    actionTarget?.let { target ->
        AlertDialog(
            modifier = Modifier.testTag("app_options_dialog"),
            onDismissRequest = { actionTarget = null },
            title = { Text(target.label) },
            text = { Text(target.packageName) },
            confirmButton = {
                TextButton(onClick = {
                    onToggleFavorite(target)
                    actionTarget = null
                }) {
                    Text(strings.favoriteToggle)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onTogglePinned(target)
                        actionTarget = null
                    }) {
                        Text(if (target.isPinnedToDashboard) strings.unpinFromHome else strings.pinToHome)
                    }
                    TextButton(onClick = {
                        onOpenAppInfo(target.packageName)
                        actionTarget = null
                    }) {
                        Icon(Icons.Filled.Info, contentDescription = strings.appInfoLabel)
                    }
                    if (!target.isSystemApp) {
                        TextButton(onClick = {
                            onRequestUninstall(target.packageName)
                            actionTarget = null
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = strings.uninstallLabel)
                        }
                    }
                }
            }
        )
    }
}
