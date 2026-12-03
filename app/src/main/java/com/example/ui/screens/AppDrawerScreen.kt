package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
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
import com.example.model.AppCategory
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitSegmentedTab
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.CockpitColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class)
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
    val metrics = LocalCockpitMetrics.current
    val compact = metrics.isCompactHeadUnit
    var search by remember { mutableStateOf("") }
    var isGrid by remember { mutableStateOf(true) }
    var showFactoryApps by remember { mutableStateOf(true) }
    var selectedFilter by remember { mutableStateOf("ALL") }
    var actionTarget by remember { mutableStateOf<AppInfo?>(null) }
    var moreToolsExpanded by remember { mutableStateOf(false) }

    val filtered = remember(apps, search, showFactoryApps, selectedFilter) {
        filterAppsForDrawer(apps, search, showFactoryApps, selectedFilter)
    }

    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)) {
        // Compact Search Pill + OEM Filter + Grid/List Toggle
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
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(13.dp))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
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
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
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
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(11.dp))
                    .testTag("app_view_toggle")
            ) {
                Icon(
                    if (isGrid) Icons.Filled.List else Icons.Filled.GridView,
                    contentDescription = strings.navApps
                )
            }
        }

        // Category segmented tabs
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CockpitSegmentedTab(label = strings.allApps, selected = selectedFilter == "ALL", onClick = { selectedFilter = "ALL" })
            CockpitSegmentedTab(label = strings.favorites, selected = selectedFilter == "FAV", onClick = { selectedFilter = "FAV" })
            CockpitSegmentedTab(
                label = strings.recentApps,
                selected = selectedFilter == "RECENT",
                onClick = { selectedFilter = "RECENT" },
                modifier = Modifier.testTag("app_filter_recent"),
                leadingIcon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(14.dp)) }
            )
            AppCategory.entries.forEach { cat ->
                CockpitSegmentedTab(
                    label = localizedCategory(cat, language),
                    selected = selectedFilter == cat.name,
                    onClick = { selectedFilter = cat.name }
                )
            }
        }

        // Primary tools remain visible; less frequently used system actions live in an explicit menu.
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = onLaunchPhoneLink,
                label = { Text(strings.phoneLinkLaunch, maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.Apps, null, Modifier.size(15.dp)) }
            )
            AssistChip(
                onClick = onOpenFileManager,
                label = { Text(strings.fileManagerLabel, maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.FolderOpen, null, Modifier.size(15.dp)) }
            )
            AssistChip(
                onClick = onOpenBrowser,
                label = { Text(strings.browserLabel, maxLines = 1) },
                leadingIcon = { Icon(Icons.Filled.Language, null, Modifier.size(15.dp)) }
            )
            Box {
                AssistChip(
                    onClick = { moreToolsExpanded = true },
                    label = { Text(strings.moreToolsLabel, maxLines = 1) },
                    leadingIcon = { Icon(Icons.Filled.Build, null, Modifier.size(15.dp)) },
                    modifier = Modifier.testTag("app_more_tools_button")
                )
                DropdownMenu(
                    expanded = moreToolsExpanded,
                    onDismissRequest = { moreToolsExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(strings.carSettingsLabel, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Filled.Build, null) },
                        onClick = {
                            moreToolsExpanded = false
                            onOpenFactoryCarSettings()
                        },
                        modifier = Modifier.testTag("app_more_tools_car_settings")
                    )
                    DropdownMenuItem(
                        text = { Text(strings.androidSettingsLabel, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Filled.Settings, null) },
                        onClick = {
                            moreToolsExpanded = false
                            onOpenAndroidSettings()
                        },
                        modifier = Modifier.testTag("app_more_tools_android_settings")
                    )
                    DropdownMenuItem(
                        text = { Text(strings.installApkUsb, maxLines = 1) },
                        leadingIcon = { Icon(Icons.Filled.Apps, null) },
                        onClick = {
                            moreToolsExpanded = false
                            onPickApkToInstall()
                        },
                        modifier = Modifier.testTag("app_more_tools_install_apk")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            val emptyHint = when {
                search.isNotBlank() -> strings.noSearchResultsHint
                selectedFilter == "FAV" -> strings.noFavoriteAppsHint
                selectedFilter == "RECENT" -> strings.noRecentAppsHint
                else -> strings.noMatchingAppsHint
            }
            CockpitGlassCard(modifier = Modifier.weight(1f).fillMaxWidth().testTag("app_empty_state")) {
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
                        TextButton(
                            onClick = {
                                search = ""
                                selectedFilter = "ALL"
                                showFactoryApps = true
                            }
                        ) {
                            Text(strings.allApps)
                        }
                    }
                }
            }
        } else if (isGrid) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = if (compact) 94.dp else 112.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
            ) {
                items(filtered, key = { "${it.packageName}/${it.activityName}" }) { app ->
                    val iconBmp by produceState<Bitmap?>(null, app.packageName, app.activityName) {
                        value = withContext(Dispatchers.IO) {
                            runCatching { loadAppIcon(app.packageName, app.activityName) }.getOrNull()
                        }
                    }
                    CockpitGlassCard(
                        modifier = Modifier.combinedClickable(
                            onClick = { onLaunchApp(app) },
                            onLongClick = { actionTarget = app }
                        ),
                        highlighted = app.isPinnedToDashboard,
                        contentPadding = if (compact) 7.dp else 9.dp
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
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
                                            .clickable { actionTarget = app }
                                            .semantics {
                                                contentDescription = strings.appOptionsLabel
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
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { "${it.packageName}/${it.activityName}" }) { app ->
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
                                onLongClick = { actionTarget = app }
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
                                Text(app.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Row {
                                IconButton(onClick = { onToggleFavorite(app) }, modifier = Modifier.size(44.dp)) {
                                    Icon(
                                        if (app.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                        contentDescription = strings.favoriteToggle,
                                        tint = if (app.isFavorite) CockpitColors.StatusWarning else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onTogglePinned(app) }, modifier = Modifier.size(44.dp)) {
                                    Icon(
                                        Icons.Filled.PushPin,
                                        contentDescription = strings.pinToHome,
                                        tint = if (app.isPinnedToDashboard) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    actionTarget?.let { target ->
        AlertDialog(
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
                    }) { Text(if (target.isPinnedToDashboard) strings.unpinFromHome else strings.pinToHome) }
                    TextButton(onClick = {
                        onOpenAppInfo(target.packageName)
                        actionTarget = null
                    }) { Icon(Icons.Filled.Info, contentDescription = strings.appInfoLabel) }
                    if (!target.isSystemApp) {
                        TextButton(onClick = {
                            onRequestUninstall(target.packageName)
                            actionTarget = null
                        }) { Icon(Icons.Filled.Delete, contentDescription = strings.uninstallLabel) }
                    }
                }
            }
        )
    }
}

internal fun filterAppsForDrawer(
    apps: List<AppInfo>,
    search: String,
    showFactoryApps: Boolean,
    selectedFilter: String
): List<AppInfo> {
    val filtered = apps.filter { app ->
        val matchesSystem = showFactoryApps || !app.isFactoryZhongHong
        val matchesSearch = search.isBlank() ||
            app.label.contains(search, ignoreCase = true) ||
            app.packageName.contains(search, ignoreCase = true)
        val matchesFilter = when (selectedFilter) {
            "ALL" -> true
            "FAV" -> app.isFavorite
            "RECENT" -> app.lastLaunchedMs > 0L
            else -> app.category.name == selectedFilter
        }
        matchesSystem && matchesSearch && matchesFilter
    }
    return if (selectedFilter == "RECENT") {
        filtered.sortedWith(
            compareByDescending<AppInfo> { it.lastLaunchedMs }
                .thenBy { it.label.lowercase() }
        )
    } else filtered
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

private fun localizedCategory(cat: AppCategory, lang: AppLanguage): String = when (lang) {
    AppLanguage.AR -> when (cat) {
        AppCategory.NAVIGATION -> "الملاحة"
        AppCategory.MEDIA -> "الوسائط"
        AppCategory.PHONE -> "الهاتف"
        AppCategory.UTILITIES -> "الأدوات"
        AppCategory.SYSTEM -> "النظام"
        AppCategory.USER_APPS -> "تطبيقات المستخدم"
    }
    AppLanguage.EN -> when (cat) {
        AppCategory.NAVIGATION -> "Navigation"
        AppCategory.MEDIA -> "Media"
        AppCategory.PHONE -> "Phone"
        AppCategory.UTILITIES -> "Tools"
        AppCategory.SYSTEM -> "System"
        AppCategory.USER_APPS -> "User Apps"
    }
    AppLanguage.FA -> when (cat) {
        AppCategory.NAVIGATION -> "مسیریابی"
        AppCategory.MEDIA -> "رسانه"
        AppCategory.PHONE -> "تلفن"
        AppCategory.UTILITIES -> "ابزارها"
        AppCategory.SYSTEM -> "سیستم"
        AppCategory.USER_APPS -> "برنامه‌های کاربر"
    }
}
