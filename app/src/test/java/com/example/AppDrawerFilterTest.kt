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
            lastLaunchedMs = 100L,
            launchCount = 2L
        ),
        AppInfo(
            packageName = "com.example.new",
            activityName = "NewActivity",
            label = "Newest app",
            category = AppCategory.USER_APPS,
            isSystemApp = false,
            isFactoryZhongHong = false,
            lastLaunchedMs = 300L,
            launchCount = 5L
        ),
        AppInfo(
            packageName = "com.example.never",
            activityName = "NeverActivity",
            label = "Never launched",
            category = AppCategory.USER_APPS,
            isSystemApp = false,
            isFactoryZhongHong = false
        ),
        AppInfo(
            packageName = "com.zhonghong.factory",
            activityName = "FactoryActivity",
            label = "Factory app",
            category = AppCategory.SYSTEM,
            isSystemApp = true,
            isFactoryZhongHong = true,
            lastLaunchedMs = 200L,
            launchCount = 3L
        )
    )

    @Test
    fun allAppsAreSortedByLaunchFrequencyThenLastUse() {
        val result = filterAppsForDrawer(
            apps = apps,
            search = "",
            selectedFilter = "ALL"
        )
        assertEquals(
            listOf("Newest app", "Factory app", "Older app", "Never launched"),
            result.map { it.label }
        )
    }

    @Test
    fun searchKeepsPopularityOrderingAndMatchesLabelsOrPackages() {
        val byLabel = filterAppsForDrawer(apps, search = "app", selectedFilter = "ALL")
        assertEquals(
            listOf("Newest app", "Factory app", "Older app"),
            byLabel.map { it.label }
        )

        val byPackage = filterAppsForDrawer(apps, search = "com.example.old", selectedFilter = "ALL")
        assertEquals(listOf("Older app"), byPackage.map { it.label })

        val numberedApp = apps[0].copy(
            packageName = "com.example.map123",
            label = "Map 123"
        )
        val byLocalizedDigits = filterAppsForDrawer(
            apps = listOf(numberedApp),
            search = "۱۲۳",
            selectedFilter = "ALL"
        )
        assertEquals(listOf("Map 123"), byLocalizedDigits.map { it.label })
    }

    @Test
    fun favoritesFilterUsesTheSamePopularityOrderAndAllIncludesFactoryApps() {
        val favorites = listOf(
            apps[0].copy(isFavorite = true),
            apps[1].copy(isFavorite = true),
            apps[3].copy(isFavorite = true)
        )
        val result = filterAppsForDrawer(
            apps = favorites + apps[2],
            search = "",
            selectedFilter = "FAV"
        )
        assertEquals(
            listOf("Newest app", "Factory app", "Older app"),
            result.map { it.label }
        )

        val all = filterAppsForDrawer(apps, search = "", selectedFilter = "ALL")
        assertEquals(4, all.size)
        assertEquals("Factory app", all[1].label)
    }
}
