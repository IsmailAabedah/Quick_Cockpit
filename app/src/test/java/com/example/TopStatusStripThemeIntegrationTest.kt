package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.LauncherSettings
import com.example.model.MediaState
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.TopStatusStrip
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
class TopStatusStripThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    @Test
    fun topStatusActionsKeepTheirRoutesAndBadgesAcrossAllFourThemes() {
        val initialSettings = LauncherSettings(
            language = AppLanguage.AR,
            palette = palettes.first(),
            topBarShowClock = true,
            topBarShowWifi = true,
            topBarShowBluetooth = true,
            topBarShowDiagnostics = true,
            topBarShowSettings = true,
            topBarShowFactoryExit = true
        )
        val settingsState = mutableStateOf(initialSettings)
        val routes = mutableListOf<CockpitRoute>()
        var notificationOpenCount = 0

        composeTestRule.setContent {
            val settings = settingsState.value
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 634f,
                        heightDp = 400f
                    )
                ) {
                    Box(modifier = Modifier.size(width = 634.dp, height = 54.dp)) {
                        TopStatusStrip(
                            currentRoute = CockpitRoute.DASHBOARD,
                            vehicleState = VehicleState(),
                            connectivity = ConnectivityState(
                                wifiEnabled = true,
                                wifiConnected = true,
                                bluetoothEnabled = true,
                                bluetoothConnected = true
                            ),
                            mediaState = MediaState(),
                            settings = settings,
                            strings = LocalizedStrings.get(AppLanguage.AR),
                            onToggleWifi = {},
                            onOpenWifiSettings = {},
                            onToggleBt = {},
                            onOpenBtSettings = {},
                            onNavigate = { routes += it },
                            onEmergencyExitLongPress = {},
                            onOpenNotifications = { notificationOpenCount++ },
                            unreadNotificationCount = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        palettes.forEach { palette ->
            composeTestRule.runOnUiThread {
                settingsState.value = initialSettings.copy(palette = palette)
                routes.clear()
                notificationOpenCount = 0
            }
            composeTestRule.waitForIdle()
            listOf(
                "top_status_strip",
                "top_wifi_button",
                "top_bt_button",
                "nav_diagnostics",
                "nav_settings",
                "nav_notification_center",
                "emergency_exit_rail_button"
            ).forEach { tag ->
                composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
            }

            composeTestRule.onNodeWithTag("nav_diagnostics").performClick()
            composeTestRule.onNodeWithTag("nav_settings").performClick()
            composeTestRule.onNodeWithTag("nav_notification_center").performClick()

            assertEquals(
                "Top status navigation callbacks must remain unchanged for $palette",
                listOf(CockpitRoute.DIAGNOSTICS, CockpitRoute.SETTINGS),
                routes
            )
            assertEquals(
                "Notification-center shortcut must remain active for $palette",
                1,
                notificationOpenCount
            )
        }
    }
}
