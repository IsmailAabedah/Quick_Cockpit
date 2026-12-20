package com.example.ui.screens

import com.example.model.AppInfo
import com.example.ui.theme.NumeralFormatter

internal fun filterAppsForDrawer(
    apps: List<AppInfo>,
    search: String,
    selectedFilter: String
): List<AppInfo> {
    val normalizedSearch = NumeralFormatter.normalizeInputDigits(search)
    val filtered = apps.filter { app ->
        val matchesSearch = normalizedSearch.isBlank() ||
            app.label.contains(normalizedSearch, ignoreCase = true) ||
            app.packageName.contains(normalizedSearch, ignoreCase = true)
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
