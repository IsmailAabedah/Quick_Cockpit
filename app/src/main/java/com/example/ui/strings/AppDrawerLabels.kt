package com.example.ui.strings

import com.example.model.AppLanguage

data class AppDrawerLabels(
    val recentApps: String,
    val moreToolsLabel: String,
    val appOptionsLabel: String,
    val noSearchResultsHint: String,
    val noFavoriteAppsHint: String,
    val noRecentAppsHint: String,
    val noMatchingAppsHint: String
)

fun appDrawerLabels(language: AppLanguage): AppDrawerLabels = when (language) {
    AppLanguage.AR -> AppDrawerLabels(
        recentApps = "الأخيرة",
        moreToolsLabel = "أدوات أخرى",
        appOptionsLabel = "خيارات التطبيق",
        noSearchResultsHint = "لا توجد تطبيقات تطابق عبارة البحث.",
        noFavoriteAppsHint = "لم تضف أي تطبيق إلى المفضلة بعد.",
        noRecentAppsHint = "ستظهر التطبيقات هنا بعد تشغيلها.",
        noMatchingAppsHint = "لا توجد تطبيقات ضمن هذا التصنيف."
    )
    AppLanguage.EN -> AppDrawerLabels(
        recentApps = "Recent",
        moreToolsLabel = "More tools",
        appOptionsLabel = "App options",
        noSearchResultsHint = "No apps match your search.",
        noFavoriteAppsHint = "You have not added any favorite apps yet.",
        noRecentAppsHint = "Apps will appear here after you launch them.",
        noMatchingAppsHint = "There are no apps in this category."
    )
    AppLanguage.FA -> AppDrawerLabels(
        recentApps = "اخیر",
        moreToolsLabel = "ابزارهای بیشتر",
        appOptionsLabel = "گزینه‌های برنامه",
        noSearchResultsHint = "برنامه‌ای با عبارت جست‌وجوشده پیدا نشد.",
        noFavoriteAppsHint = "هنوز برنامه‌ای به علاقه‌مندی‌ها اضافه نکرده‌اید.",
        noRecentAppsHint = "برنامه‌ها پس از نخستین اجرا در این بخش نمایش داده می‌شوند.",
        noMatchingAppsHint = "برنامه‌ای در این دسته‌بندی وجود ندارد."
    )
}
