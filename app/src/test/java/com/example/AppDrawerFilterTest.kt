package com.example

import com.example.model.AppCategory
import com.example.model.AppInfo
import com.example.ui.screens.filterAppsForDrawer
import org.junit.Assert.assertEquals
import org.junit.Test

class AppDrawerFilterTest {
    private val apps = listOf(
        AppInfo(
            packageName = "com.example.old",
            activityName = "OldActivity",
            label = "Older app",
            category = AppCategory.USER_APPS,
            isSystemApp = false,
            isFactoryZhongHong = false,
            lastLaunchedMs = 100L
        ),
        AppInfo(
            packageName = "com.example.new",
            activityName = "NewActivity",
            label = "Newest app",
            category = AppCategory.USER_APPS,
            isSystemApp = false,
            isFactoryZhongHong = false,
            lastLaunchedMs = 300L
        ),
        AppInfo(
            packageName = "com.example.never",
            activityName = "NeverActivity",
            label = "Never launched",
            category = AppCategory.USER_APPS,
            isSystemApp = false,
            isFactoryZhongHong = false,
            lastLaunchedMs = 0L
        ),
        AppInfo(
            packageName = "com.zhonghong.factory",
            activityName = "FactoryActivity",
            label = "Factory app",
            category = AppCategory.SYSTEM,
            isSystemApp = true,
            isFactoryZhongHong = true,
            lastLaunchedMs = 200L
        )
    )

    @Test
    fun recentFilterShowsOnlyLaunchedAppsInMostRecentOrder() {
        val result = filterAppsForDrawer(
            apps = apps,
            search = "",
            showFactoryApps = true,
            selectedFilter = "RECENT"
        )
        assertEquals(listOf("Newest app", "Factory app", "Older app"), result.map { it.label })
    }

    @Test
    fun recentFilterRespectsSearchAndFactoryVisibility() {
        val result = filterAppsForDrawer(
            apps = apps,
            search = "app",
            showFactoryApps = false,
            selectedFilter = "RECENT"
        )
        assertEquals(listOf("Newest app", "Older app"), result.map { it.label })
    }

    @Test
    fun favoritesAndCategoryFiltersRemainAvailable() {
        val favorite = apps[0].copy(isFavorite = true)
        val result = filterAppsForDrawer(
            apps = listOf(favorite, apps[1]),
            search = "",
            showFactoryApps = true,
            selectedFilter = "FAV"
        )
        assertEquals(listOf("Older app"), result.map { it.label })
    }
}
