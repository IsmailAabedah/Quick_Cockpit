package com.example.ui.strings

import com.example.model.AppLanguage

data class AppDrawerLabels(
    val noSearchResultsHint: String,
    val noFavoriteAppsHint: String,
    val noRecentAppsHint: String,
    val noMatchingAppsHint: String
)

fun appDrawerLabels(language: AppLanguage): AppDrawerLabels = when (language) {
    AppLanguage.AR -> AppDrawerLabels(
        noSearchResultsHint = "لا توجد نتائج.",
        noFavoriteAppsHint = "لا توجد تطبيقات مفضلة.",
        noRecentAppsHint = "لا توجد تطبيقات حديثة.",
        noMatchingAppsHint = "لا توجد تطبيقات هنا."
    )
    AppLanguage.EN -> AppDrawerLabels(
        noSearchResultsHint = "No results.",
        noFavoriteAppsHint = "No favorite apps.",
        noRecentAppsHint = "No recent apps.",
        noMatchingAppsHint = "No apps here."
    )
    AppLanguage.FA -> AppDrawerLabels(
        noSearchResultsHint = "نتیجه‌ای پیدا نشد.",
        noFavoriteAppsHint = "برنامه‌ای در علاقه‌مندی‌ها نیست.",
        noRecentAppsHint = "برنامه اخیری وجود ندارد.",
        noMatchingAppsHint = "برنامه‌ای در این بخش نیست."
    )
}
