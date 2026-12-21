package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.LauncherSettings
import com.example.model.MediaState
import com.example.model.NumeralStyle
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.TopStatusStrip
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
@Config(sdk = [25, 36], qualifiers = "land-hdpi-952x600")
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
            numeralStyle = NumeralStyle.ARABIC_INDIC,
            topBarShowClock = true,
            topBarShowAmbientTemp = true,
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
                            pendingNotificationCount = 4,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        palettes.forEach { palette ->
            composeTestRule.runOnUiThread {
                // Exercise the maximum supported scale on the final theme while keeping the
                // other themes at the normal scale.
                val elementScale = if (palette == ThemePalette.DAYLIGHT_SILVER) 1.15f else 1.0f
                settingsState.value = initialSettings.copy(
                    palette = palette,
                    topBarElementScale = elementScale
                )
                routes.clear()
                notificationOpenCount = 0
            }
            composeTestRule.waitForIdle()
            listOf(
                "top_status_strip",
                "top_clock_group",
                "top_clock_time",
                "top_clock_date",
                "top_clock_date_separator",
                "top_date_temp_separator",
                "top_ambient_temp",
                "top_exit_separator",
                "top_wifi_button",
                "top_bt_button",
                "nav_diagnostics",
                "nav_settings",
                "nav_notification_center",
                "emergency_exit_rail_button"
            ).forEach { tag ->
                composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
            }

            val stripBounds = composeTestRule.onNodeWithTag("top_status_strip")
                .fetchSemanticsNode().boundsInRoot
            val clockGroupBounds = composeTestRule.onNodeWithTag("top_clock_group")
                .fetchSemanticsNode().boundsInRoot
            val clockGlowBounds = composeTestRule.onNodeWithTag("top_clock_glow_region")
                .fetchSemanticsNode().boundsInRoot
            val clockTextBounds = composeTestRule.onNodeWithTag("top_clock_time")
                .fetchSemanticsNode().boundsInRoot
            val dateBounds = composeTestRule.onNodeWithTag("top_clock_date")
                .fetchSemanticsNode().boundsInRoot
            val clockTrailingInset = clockGroupBounds.right - clockGlowBounds.right
            assertEquals(
                "The full glow region must stay in the clock's original rightmost slot for $palette",
                0f,
                clockTrailingInset,
                1.1f
            )
            assertTrue(
                "The clock digits must remain larger than the date for $palette",
                clockTextBounds.height > dateBounds.height
            )
            assertTrue(
                "The clock glow region must fit inside the unchanged compact status strip for $palette",
                clockGlowBounds.height <= stripBounds.height - 4f &&
                    clockGlowBounds.top >= stripBounds.top &&
                    clockGlowBounds.bottom <= stripBounds.bottom
            )
            assertEquals(
                "The clock glow must be centered behind the unchanged time text for $palette",
                clockTextBounds.center.x,
                clockGlowBounds.center.x,
                0.75f
            )
            val expectedHorizontalInset = with(composeTestRule.density) { 5.dp.toPx() }
            assertEquals(
                "The glow must preserve the clock's original left content inset for $palette",
                expectedHorizontalInset,
                clockTextBounds.left - clockGlowBounds.left,
                1.1f
            )
            assertEquals(
                "The glow must preserve the clock's original right content inset for $palette",
                expectedHorizontalInset,
                clockGlowBounds.right - clockTextBounds.right,
                1.1f
            )

            val dateText = composeTestRule.onNodeWithTag("top_clock_date")
                .fetchSemanticsNode().config[SemanticsProperties.Text].first().text
            assertTrue("Top-bar date must contain Western digits", dateText.any { it in '0'..'9' })
            assertFalse(
                "Top-bar date must not contain Arabic-Indic or Persian numerals",
                dateText.any { it in '\u0660'..'\u0669' || it in '\u06F0'..'\u06F9' }
            )

            val clockX = nodeCenterX("top_clock_time")
            val dateX = nodeCenterX("top_clock_date")
            val clockDateDividerX = nodeCenterX("top_clock_date_separator")
            val dateTempDividerX = nodeCenterX("top_date_temp_separator")
            val tempX = nodeCenterX("top_ambient_temp")
            assertTrue("In RTL, date should sit left of the clock", dateX < clockX)
            assertTrue("Clock/date divider must sit between both readouts", dateX < clockDateDividerX && clockDateDividerX < clockX)
            assertTrue("Ambient temperature should sit immediately left of the date", tempX < dateTempDividerX && dateTempDividerX < dateX)

            listOf(
                "top_wifi_button" to "top_wifi_glyph",
                "top_bt_button" to "top_bt_glyph",
                "nav_diagnostics" to "nav_diagnostics_glyph",
                "nav_settings" to "nav_settings_glyph",
                "nav_notification_center" to "nav_notification_glyph",
                "emergency_exit_rail_button" to "emergency_exit_glyph"
            ).forEach { (containerTag, glyphTag) ->
                assertGlyphCentered(containerTag, glyphTag)
            }

            val notificationX = nodeCenterX("nav_notification_center")
            val exitDividerX = nodeCenterX("top_exit_separator")
            val exitX = nodeCenterX("emergency_exit_rail_button")
            assertTrue(
                "Exit divider must separate the exit touch target from the other toolbar controls",
                exitX < exitDividerX && exitDividerX < notificationX
            )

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

    private fun nodeCenterX(tag: String): Float =
        composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.center.x

    private fun assertGlyphCentered(containerTag: String, glyphTag: String) {
        val container = composeTestRule.onNodeWithTag(containerTag)
            .fetchSemanticsNode().boundsInRoot.center
        val glyph = composeTestRule.onNodeWithTag(glyphTag, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.center
        assertEquals("$glyphTag must be horizontally centered", container.x, glyph.x, 1.5f)
        assertEquals("$glyphTag must be vertically centered", container.y, glyph.y, 1.5f)
    }
}
