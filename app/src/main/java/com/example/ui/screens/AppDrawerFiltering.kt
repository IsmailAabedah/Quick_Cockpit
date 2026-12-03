package com.example.ui.screens

import com.example.model.AppInfo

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
