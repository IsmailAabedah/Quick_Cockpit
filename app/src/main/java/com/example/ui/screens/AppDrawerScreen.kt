package com.example.ui.screens

import com.example.ui.theme.NumeralFormatter

import com.example.ui.touch.rememberTouchFeedbackInteractionSource

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.example.model.AppDrawerStartTab
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.ui.components.CockpitSelectableFilterChip
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.strings.appDrawerLabels
import com.example.ui.strings.CockpitStrings

@Composable
fun AppDrawerScreen(
    apps: List<AppInfo>,
    language: AppLanguage,
    defaultStartTab: AppDrawerStartTab,
    strings: CockpitStrings,
    loadAppIcon: (String, String) -> Bitmap?,
    onLaunchApp: (AppInfo) -> Unit,
    onToggleFavorite: (AppInfo) -> Unit,
    onOpenAppInfo: (String) -> Unit,
    onRequestUninstall: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val compact = LocalCockpitMetrics.current.isCompactHeadUnit
    val drawerLabels = appDrawerLabels(language)
    val filterLabelStyle = MaterialTheme.typography.labelLarge
    val filterTextMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val filterChipWidth = remember(
        strings.allApps,
        strings.favorites,
        filterLabelStyle,
        filterTextMeasurer,
        density
    ) {
        // Measure both labels at both weights used by the selected and idle states.
        // The chip then keeps 8dp of content inset on each side plus 10dp of visible
        // breathing room per side, avoiding the clipping caused by FilterChip's
        // internal content padding on long RTL labels.
        val widestLabelPx = listOf(strings.allApps, strings.favorites).maxOf { label ->
            maxOf(
                filterTextMeasurer.measure(
                    AnnotatedString(label),
                    style = filterLabelStyle.copy(fontWeight = FontWeight.Bold)
                ).size.width,
                filterTextMeasurer.measure(
                    AnnotatedString(label),
                    style = filterLabelStyle.copy(fontWeight = FontWeight.SemiBold)
                ).size.width
            )
        }
        with(density) {
            (widestLabelPx.toDp() + 36.dp).coerceAtLeast(72.dp)
        }
    }
    var search by rememberSaveable { mutableStateOf("") }
    var isGrid by remember { mutableStateOf(true) }
    var selectedFilter by remember(defaultStartTab) {
        mutableStateOf(
            when (defaultStartTab) {
                AppDrawerStartTab.ALL -> "ALL"
                AppDrawerStartTab.FAVORITES -> "FAV"
            }
        )
    }
    var actionTarget by remember { mutableStateOf<AppInfo?>(null) }

    val filtered = remember(apps, search, selectedFilter) {
        filterAppsForDrawer(apps, search, selectedFilter)
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
    ) {
        // One compact control row: search, the only two useful filters, and view mode.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(0.84f)
                    .height(40.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        MaterialTheme.shapes.medium
                    )
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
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
                        onValueChange = NumeralFormatter.normalizedInputCallback { search = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().testTag("app_search_input")
                    )
                }
            }
            // Keep the flexible breathing zone beside the shortened search field,
            // so the two filters stay grouped with the view switch at the far left.
            Box(
                modifier = Modifier
                    .weight(0.16f)
                    .height(40.dp)
                    .testTag("app_search_filter_gap")
            )
            CockpitSelectableFilterChip(
                text = strings.allApps,
                selected = selectedFilter == "ALL",
                onClick = { selectedFilter = "ALL" },
                modifier = Modifier
                    .width(filterChipWidth)
                    .testTag("app_filter_all"),
                labelTestTag = "app_filter_all_label"
            )
            CockpitSelectableFilterChip(
                text = strings.favorites,
                selected = selectedFilter == "FAV",
                onClick = { selectedFilter = "FAV" },
                modifier = Modifier
                    .width(filterChipWidth)
                    .testTag("app_filter_favorites"),
                labelTestTag = "app_filter_favorites_label"
            )
            // A short fixed gap prevents the filter chips from touching the view toggle.
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(40.dp)
                    .testTag("app_filter_view_gap")
            )
            IconButton(
                onClick = { isGrid = !isGrid },
                modifier = Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        MaterialTheme.shapes.small
                    )
                    .testTag("app_view_toggle"),
            interactionSource = rememberTouchFeedbackInteractionSource()) {
                Icon(
                    if (isGrid) Icons.AutoMirrored.Filled.List else Icons.Filled.GridView,
                    contentDescription = strings.navApps
                )
            }
        }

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
            onOpenOptions = { actionTarget = it },
            onResetFilters = {
                search = ""
                selectedFilter = "ALL"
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
                TextButton(
                    modifier = Modifier.testTag("app_favorite_action_button"),
                    onClick = {
                        onToggleFavorite(target)
                        actionTarget = null
                    },
                    interactionSource = rememberTouchFeedbackInteractionSource()
                ) {
                    Text(
                        if (target.isFavorite) strings.removeFromFavorites
                        else strings.addToFavorites
                    )
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onOpenAppInfo(target.packageName)
                        actionTarget = null
                    }, interactionSource = rememberTouchFeedbackInteractionSource()) {
                        Icon(Icons.Filled.Info, contentDescription = strings.appInfoLabel)
                    }
                    if (!target.isSystemApp) {
                        TextButton(onClick = {
                            onRequestUninstall(target.packageName)
                            actionTarget = null
                        }, interactionSource = rememberTouchFeedbackInteractionSource()) {
                            Icon(Icons.Filled.Delete, contentDescription = strings.uninstallLabel)
                        }
                    }
                }
            }
        )
    }
}
