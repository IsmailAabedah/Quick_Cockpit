package com.example.ui.screens

import com.example.model.AppCategory
import com.example.model.AppInfo
import com.example.model.AppLanguage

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

internal fun localizedCategory(cat: AppCategory, lang: AppLanguage): String = when (lang) {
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
