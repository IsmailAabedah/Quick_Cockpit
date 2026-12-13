package com.example.ui.screens

import com.example.model.AppInfo

internal fun filterAppsForDrawer(
    apps: List<AppInfo>,
    search: String,
    selectedFilter: String
): List<AppInfo> {
    val filtered = apps.filter { app ->
        val matchesSearch = search.isBlank() ||
            app.label.contains(search, ignoreCase = true) ||
            app.packageName.contains(search, ignoreCase = true)
        val matchesFilter = when (selectedFilter) {
            "FAV" -> app.isFavorite
            else -> true
        }
        matchesSearch && matchesFilter
    }

    // Launch frequency is the primary signal. Last launch time keeps migrated records
    // (which predate launchCount) ahead of never-used apps until new counts accumulate.
    return filtered.sortedWith(
        compareByDescending<AppInfo> { it.launchCount }
            .thenByDescending { it.lastLaunchedMs }
            .thenBy { it.label.lowercase() }
    )
}
