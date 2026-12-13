package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import com.example.model.AppCategory
import com.example.model.AppDrawerStartTab
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.cockpitSelectableSurfaceTargets
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.screens.AppDrawerScreen
import com.example.ui.screens.NavigationAppsSection
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class AppDrawerThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    private val musicApp = AppInfo(
        packageName = "com.example.music",
        activityName = "com.example.music.MainActivity",
        label = "Music Player",
        category = AppCategory.MEDIA,
        isSystemApp = false,
        isFactoryZhongHong = false,
        lastLaunchedMs = 1_000L,
        launchCount = 2L
    )

    @Test
    fun drawerHeaderAndCompactTilesRenderAcrossAllThemes() {
        palettes.forEach { palette ->
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = palette
            )
            var launchedPackage = ""
            var favoriteToggleCount = 0

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    CompositionLocalProvider(
                        LocalCockpitMetrics provides CockpitViewportMetrics(
                            widthDp = 634f,
                            heightDp = 400f
                        )
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 634.dp, height = 400.dp)
                                .testTag("app_drawer_test_viewport")
                        ) {
                            AppDrawerScreen(
                                apps = listOf(musicApp),
                                language = AppLanguage.AR,
                                defaultStartTab = AppDrawerStartTab.ALL,
                                strings = LocalizedStrings.get(AppLanguage.AR),
                                loadAppIcon = { _, _ -> null },
                                onLaunchApp = { launchedPackage = it.packageName },
                                onToggleFavorite = { favoriteToggleCount++ },
                                onOpenAppInfo = {},
                                onRequestUninstall = {},
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("app_drawer_test_viewport").assertIsDisplayed()
            composeTestRule.onNodeWithTag("app_search_input").assertIsDisplayed()
            composeTestRule.onNodeWithTag("app_filter_all").assertIsDisplayed().assertIsSelected()
            composeTestRule.onNodeWithTag("app_filter_favorites").assertIsDisplayed()
            composeTestRule.onNodeWithTag("app_view_toggle").assertIsDisplayed()
            composeTestRule.onNodeWithTag("app_search_filter_gap").assertIsDisplayed()
            composeTestRule.onNodeWithTag("app_filter_view_gap").assertIsDisplayed()

            val allFilterBounds = composeTestRule.onNodeWithTag("app_filter_all")
                .fetchSemanticsNode().boundsInRoot
            val favoritesFilterBounds = composeTestRule.onNodeWithTag("app_filter_favorites")
                .fetchSemanticsNode().boundsInRoot
            val viewToggleBounds = composeTestRule.onNodeWithTag("app_view_toggle")
                .fetchSemanticsNode().boundsInRoot
            val allLabelBounds = composeTestRule.onNodeWithTag(
                "app_filter_all_label",
                useUnmergedTree = true
            ).fetchSemanticsNode().boundsInRoot
            val favoritesLabelBounds = composeTestRule.onNodeWithTag(
                "app_filter_favorites_label",
                useUnmergedTree = true
            ).fetchSemanticsNode().boundsInRoot
            assertEquals(
                "All and Favorites filters must have identical widths for $palette",
                allFilterBounds.width,
                favoritesFilterBounds.width,
                0.5f
            )
            assertTrue(
                "Arabic filter chips should be compact and sized around the longer label for $palette",
                allFilterBounds.width <= with(composeTestRule.density) { 100.dp.toPx() }
            )
            assertEquals(
                "All label must be horizontally centered in its chip for $palette",
                allFilterBounds.center.x,
                allLabelBounds.center.x,
                0.5f
            )
            assertEquals(
                "All label must be vertically centered in its chip for $palette",
                allFilterBounds.center.y,
                allLabelBounds.center.y,
                0.5f
            )
            assertEquals(
                "Favorites label must be horizontally centered in its chip for $palette",
                favoritesFilterBounds.center.x,
                favoritesLabelBounds.center.x,
                0.5f
            )
            assertEquals(
                "Favorites label must be vertically centered in its chip for $palette",
                favoritesFilterBounds.center.y,
                favoritesLabelBounds.center.y,
                0.5f
            )
            val filterToViewGap = maxOf(favoritesFilterBounds.left, viewToggleBounds.left) -
                minOf(favoritesFilterBounds.right, viewToggleBounds.right)
            assertTrue(
                "Filters must sit close to, but not touch, the view toggle for $palette",
                filterToViewGap in with(composeTestRule.density) {
                    12.dp.toPx()..24.dp.toPx()
                }
            )
            assertEquals(0, composeTestRule.onAllNodesWithTag("app_filter_recent").fetchSemanticsNodes().size)
            assertEquals(0, composeTestRule.onAllNodesWithTag("app_more_tools_button").fetchSemanticsNodes().size)
            composeTestRule.onNodeWithTag("app_grid_item", useUnmergedTree = true).assertIsDisplayed()

            composeTestRule.onNodeWithTag("app_filter_favorites").performClick()
            composeTestRule.onNodeWithTag("app_empty_state").assertIsDisplayed()
            composeTestRule.onNodeWithTag("app_filter_all").performClick()
            composeTestRule.onNodeWithTag("app_search_input").performTextInput("Music")
            composeTestRule.onNodeWithTag("app_grid_item", useUnmergedTree = true).assertIsDisplayed()

            composeTestRule.onNodeWithTag("app_view_toggle").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("app_list_item", useUnmergedTree = true).assertIsDisplayed()
            composeTestRule.onNodeWithTag("app_list_favorite", useUnmergedTree = true).performClick()
            composeTestRule.onNodeWithTag("app_list_item", useUnmergedTree = true).performClick()

            assertEquals("App launch callback must remain connected for $palette", musicApp.packageName, launchedPackage)
            assertEquals("Favorite callback must remain connected for $palette", 1, favoriteToggleCount)

            composeTestRule.onNodeWithTag("app_search_input").performTextClearance()
            composeTestRule.onNodeWithTag("app_view_toggle").performClick()
            composeTestRule.waitForIdle()
        }
    }

    @Test
    fun filterLabelsFitAllLocalesAndUseEachThemesSelectedTreatment() {
        val languages = listOf(AppLanguage.AR, AppLanguage.EN, AppLanguage.FA)
        val settingsState = mutableStateOf(
            LauncherSettings(language = languages.first(), palette = palettes.first())
        )
        val languageState = mutableStateOf(languages.first())
        var expectedAllLabelWidthPx = 0
        var expectedFavoritesLabelWidthPx = 0
        var expectedChipWidthPx = 0f

        // Keep one Compose tree alive for all 12 combinations. Only theme/language
        // state changes between assertions, avoiding repeated Activity/content setup.
        composeTestRule.activity.setContent {
            val settings = settingsState.value
            val language = languageState.value
            val strings = LocalizedStrings.get(language)
            QuickCockpitTheme(settings = settings) {
                val textMeasurer = rememberTextMeasurer()
                val labelStyle = MaterialTheme.typography.labelLarge
                val allBoldWidth = textMeasurer.measure(
                    AnnotatedString(strings.allApps),
                    style = labelStyle.copy(fontWeight = FontWeight.Bold)
                ).size.width
                val allSemiBoldWidth = textMeasurer.measure(
                    AnnotatedString(strings.allApps),
                    style = labelStyle.copy(fontWeight = FontWeight.SemiBold)
                ).size.width
                val favoritesBoldWidth = textMeasurer.measure(
                    AnnotatedString(strings.favorites),
                    style = labelStyle.copy(fontWeight = FontWeight.Bold)
                ).size.width
                val favoritesSemiBoldWidth = textMeasurer.measure(
                    AnnotatedString(strings.favorites),
                    style = labelStyle.copy(fontWeight = FontWeight.SemiBold)
                ).size.width
                val requiredChipWidth = maxOf(
                    maxOf(allBoldWidth, allSemiBoldWidth),
                    maxOf(favoritesBoldWidth, favoritesSemiBoldWidth)
                )
                val measuredChipWidth = requiredChipWidth +
                    with(LocalDensity.current) { 36.dp.toPx() }
                SideEffect {
                    expectedAllLabelWidthPx = allBoldWidth
                    expectedFavoritesLabelWidthPx = favoritesSemiBoldWidth
                    expectedChipWidthPx = measuredChipWidth
                }

                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 634f,
                        heightDp = 400f
                    )
                ) {
                    Box(Modifier.size(width = 634.dp, height = 400.dp)) {
                        AppDrawerScreen(
                            apps = listOf(musicApp),
                            language = language,
                            defaultStartTab = AppDrawerStartTab.ALL,
                            strings = strings,
                            loadAppIcon = { _, _ -> null },
                            onLaunchApp = {},
                            onToggleFavorite = {},
                            onOpenAppInfo = {},
                            onRequestUninstall = {},
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        palettes.forEach { palette ->
            languages.forEach { language ->
                composeTestRule.runOnUiThread {
                    settingsState.value = LauncherSettings(language = language, palette = palette)
                    languageState.value = language
                }
                composeTestRule.waitForIdle()

                val allBounds = composeTestRule.onNodeWithTag("app_filter_all")
                    .fetchSemanticsNode().boundsInRoot
                val favoritesBounds = composeTestRule.onNodeWithTag("app_filter_favorites")
                    .fetchSemanticsNode().boundsInRoot
                val allLabelBounds = composeTestRule.onNodeWithTag(
                    "app_filter_all_label",
                    useUnmergedTree = true
                ).fetchSemanticsNode().boundsInRoot
                val favoritesLabelBounds = composeTestRule.onNodeWithTag(
                    "app_filter_favorites_label",
                    useUnmergedTree = true
                ).fetchSemanticsNode().boundsInRoot

                assertEquals("Filter widths must match for $palette / $language",
                    allBounds.width, favoritesBounds.width, 0.5f)
                assertTrue("Both labels must have enough measured space for $palette / $language",
                    allBounds.width >= expectedChipWidthPx - 1f)
                assertEquals("All label must use its full measured width for $palette / $language",
                    expectedAllLabelWidthPx.toFloat(), allLabelBounds.width, 1.5f)
                assertEquals("Favorites label must use its full measured width for $palette / $language",
                    expectedFavoritesLabelWidthPx.toFloat(), favoritesLabelBounds.width, 1.5f)
                assertEquals("All label center must match its chip for $palette / $language",
                    allBounds.center.x, allLabelBounds.center.x, 0.5f)
                assertEquals("All label vertical center must match its chip for $palette / $language",
                    allBounds.center.y, allLabelBounds.center.y, 0.5f)
                assertEquals("Favorites label center must match its chip for $palette / $language",
                    favoritesBounds.center.x, favoritesLabelBounds.center.x, 0.5f)
                assertEquals("Favorites label vertical center must match its chip for $palette / $language",
                    favoritesBounds.center.y, favoritesLabelBounds.center.y, 0.5f)

                composeTestRule.onNodeWithTag("app_filter_favorites")
                    .performClick().assertIsSelected()

                composeTestRule.onNodeWithTag("app_filter_all")
                    .performClick().assertIsSelected()
            }
        }
    }

    @Test
    fun selectableControlsShareThemeSelectedSurfacePolicy() {
        val accents = listOf(
            Color(0xFFB68A43),
            Color(0xFFE23A42),
            Color(0xFFB58B55),
            Color(0xFF477D91)
        )
        val idleBackgrounds = listOf(
            Color(0xFF243247),
            Color(0xFF192436),
            Color(0xFF302B25),
            Color(0xFFEAF0F7)
        )
        val idleBorders = listOf(
            Color(0xFF71839B),
            Color(0xFF475B7A),
            Color(0xFF8D806D),
            Color(0xFF94A3B8)
        )

        listOf(true, false).forEach { isDark ->
            accents.indices.forEach { themeIndex ->
                val idle = cockpitSelectableSurfaceTargets(
                    selected = false,
                    isDark = isDark,
                    accentColor = accents[themeIndex],
                    unselectedBackground = idleBackgrounds[themeIndex],
                    unselectedBorder = idleBorders[themeIndex]
                )
                val selected = cockpitSelectableSurfaceTargets(
                    selected = true,
                    isDark = isDark,
                    accentColor = accents[themeIndex],
                    unselectedBackground = idleBackgrounds[themeIndex],
                    unselectedBorder = idleBorders[themeIndex]
                )

                assertEquals(idleBackgrounds[themeIndex], idle.background)
                assertEquals(idleBorders[themeIndex], idle.border)
                assertEquals(
                    accents[themeIndex].copy(alpha = if (isDark) 0.22f else 0.14f),
                    selected.background
                )
                assertEquals(accents[themeIndex], selected.border)
            }
        }
    }

    @Test
    fun favoritesCanBeConfiguredAsTheInitialAppsPage() {
        val favoriteApp = musicApp.copy(label = "Favorite Player", isFavorite = true)
        val otherApp = musicApp.copy(
            packageName = "com.example.other",
            activityName = "com.example.other.MainActivity",
            label = "Other Player",
            lastLaunchedMs = 900L,
            isFavorite = false
        )
        val settings = LauncherSettings(language = AppLanguage.AR)

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 634f,
                        heightDp = 400f
                    )
                ) {
                    Box(Modifier.size(width = 634.dp, height = 400.dp)) {
                        AppDrawerScreen(
                            apps = listOf(otherApp, favoriteApp),
                            language = AppLanguage.AR,
                            defaultStartTab = AppDrawerStartTab.FAVORITES,
                            strings = LocalizedStrings.get(AppLanguage.AR),
                            loadAppIcon = { _, _ -> null },
                            onLaunchApp = {},
                            onToggleFavorite = {},
                            onOpenAppInfo = {},
                            onRequestUninstall = {},
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_filter_favorites").assertIsSelected()
        composeTestRule.onNodeWithText("Favorite Player").assertIsDisplayed()
        composeTestRule.onNodeWithText("Other Player").assertDoesNotExist()
    }
    @Test
    fun settingsExposeAllAndFavoritesAsTheOnlyDefaultAppsPageChoices() {
        var selectedSettings = LauncherSettings(language = AppLanguage.AR)

        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = selectedSettings) {
                Box(Modifier.size(width = 634.dp, height = 700.dp)) {
                    NavigationAppsSection(
                        settings = selectedSettings,
                        navApps = emptyList(),
                        hasOverlayPermission = true,
                        hasAccessibilityServiceConnected = true,
                        strings = LocalizedStrings.get(AppLanguage.AR),
                        onUpdateSettings = { transform ->
                            selectedSettings = transform(selectedSettings)
                        },
                        onSetFloatingReturn = {},
                        onRequestOverlayPermission = {},
                        onOpenAccessibilitySettings = {}
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_section_apps-drawer").performClick()
        composeTestRule.onNodeWithTag("settings_app_drawer_default_favorites").assertIsDisplayed().performClick()
        assertEquals(AppDrawerStartTab.FAVORITES, selectedSettings.appDrawerStartTab)

        composeTestRule.onNodeWithTag("settings_app_drawer_default_all").performClick()
        assertEquals(AppDrawerStartTab.ALL, selectedSettings.appDrawerStartTab)
    }

}
