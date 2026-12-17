package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.example.model.AppCategory
import com.example.model.AppDrawerStartTab
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.screens.AppDrawerScreen
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class AppDrawerFavoriteActionTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val app = AppInfo(
        packageName = "com.example.music",
        activityName = "com.example.music.MainActivity",
        label = "Music Player",
        category = AppCategory.MEDIA,
        isSystemApp = false,
        isFactoryZhongHong = false
    )

    @Test
    fun longPressActionLabelTracksFavoriteStateInGridAndListAcrossAllLocales() {
        val locales = listOf(
            Triple(
                AppLanguage.AR,
                "إضافة إلى المفضلة",
                "إزالة من المفضلة"
            ),
            Triple(
                AppLanguage.EN,
                "Add to favorites",
                "Remove from favorites"
            ),
            Triple(
                AppLanguage.FA,
                "افزودن به علاقه‌مندی‌ها",
                "حذف از علاقه‌مندی‌ها"
            )
        )

        locales.forEach { (language, addLabel, removeLabel) ->
            val currentApp = mutableStateOf(app.copy(isFavorite = false))
            val toggledFromStates = mutableListOf<Boolean>()

            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = LauncherSettings(language = language)) {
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
                                apps = listOf(currentApp.value),
                                language = language,
                                defaultStartTab = AppDrawerStartTab.ALL,
                                strings = LocalizedStrings.get(language),
                                loadAppIcon = { _, _ -> null },
                                onLaunchApp = {},
                                onToggleFavorite = { selected ->
                                    toggledFromStates += selected.isFavorite
                                    currentApp.value = selected.copy(
                                        isFavorite = !selected.isFavorite
                                    )
                                },
                                onOpenAppInfo = {},
                                onRequestUninstall = {},
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()

            // Grid: a non-favorite app must offer Add, then the refreshed favorite
            // app must offer Remove after the state changes and the dialog is reopened.
            openFavoriteAction()
            composeTestRule.onNodeWithTag("app_favorite_action_button")
                .assertTextEquals(addLabel)
                .performClick()
            composeTestRule.waitForIdle()
            assertTrue(currentApp.value.isFavorite)
            assertEquals(false, toggledFromStates.last())

            openFavoriteAction()
            composeTestRule.onNodeWithTag("app_favorite_action_button")
                .assertTextEquals(removeLabel)
                .performClick()
            composeTestRule.waitForIdle()
            assertFalse(currentApp.value.isFavorite)
            assertEquals(true, toggledFromStates.last())

            // List rows use the same long-press menu path and must show the same
            // state-aware action labels.
            composeTestRule.onNodeWithTag("app_view_toggle").performClick()
            composeTestRule.waitForIdle()

            openFavoriteAction()
            composeTestRule.onNodeWithTag("app_favorite_action_button")
                .assertTextEquals(addLabel)
                .performClick()
            composeTestRule.waitForIdle()
            assertTrue(currentApp.value.isFavorite)
            assertEquals(false, toggledFromStates.last())

            openFavoriteAction()
            composeTestRule.onNodeWithTag("app_favorite_action_button")
                .assertTextEquals(removeLabel)
                .performClick()
            composeTestRule.waitForIdle()
            assertFalse(currentApp.value.isFavorite)
            assertEquals(true, toggledFromStates.last())
        }
    }

    private fun openFavoriteAction() {
        composeTestRule.onNodeWithText(
            app.label,
            useUnmergedTree = true
        ).assertIsDisplayed().performTouchInput {
            down(center)
            advanceEventTime(1_000L)
            up()
        }
        composeTestRule.waitForIdle()
    }
}
