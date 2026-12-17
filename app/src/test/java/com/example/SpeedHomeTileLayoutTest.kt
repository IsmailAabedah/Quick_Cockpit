package com.example

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.DashboardLayoutType
import com.example.model.GaugeStyle
import com.example.model.LauncherSettings
import com.example.model.SpeedSource
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.screens.SpeedHomeTile
import com.example.ui.screens.calculateSpeedGaugeOverlayWidthPx
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SpeedHomeTileLayoutTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    private val languages = listOf(AppLanguage.AR, AppLanguage.FA, AppLanguage.EN)

    private fun renderTile(
        palette: ThemePalette,
        language: AppLanguage,
        widthDp: Float = 240f,
        heightDp: Float = 180f,
        gaugeStyle: GaugeStyle = GaugeStyle.CIRCULAR
    ) {
        val settings = LauncherSettings(
            language = language,
            palette = palette,
            layout = DashboardLayoutType.LUXURY_COCKPIT,
            gaugeStyle = gaugeStyle
        )
        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = widthDp,
                        heightDp = heightDp
                    )
                ) {
                    Box(modifier = Modifier.size(width = widthDp.dp, height = heightDp.dp)) {
                        SpeedHomeTile(
                            vehicle = VehicleState(speedSource = SpeedSource.CAN),
                            settings = settings,
                            unitLabel = "كم/س",
                            strings = LocalizedStrings.get(language),
                            onNavigate = {},
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun bounds(tag: String) = composeTestRule.onNodeWithTag(
        tag,
        useUnmergedTree = true
    ).fetchSemanticsNode().boundsInRoot

    private fun hasTag(tag: String): Boolean = composeTestRule.onAllNodesWithTag(
        tag,
        useUnmergedTree = true
    ).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun circularGaugeUsesMeasuredHeaderTopAndClearCentreLaneAcrossThemesAndLanguages() {
        palettes.forEach { palette ->
            languages.forEach { language ->
                renderTile(palette, language)

                val tile = bounds("dashboard_speed_tile")
                val content = bounds("dashboard_speed_content_region")
                val title = bounds("dashboard_speed_header_title")
                val badge = bounds("dashboard_speed_header_badge")
                val gauge = bounds("dashboard_speed_gauge")
                val gearSurface = bounds("dashboard_speed_gear_surface")
                val dial = bounds("circular_speedometer_dial_canvas")

                assertTrue(
                    "A sufficiently wide tile must use the empty measured centre lane.",
                    hasTag("dashboard_speed_gauge_overlay_region") &&
                        !hasTag("dashboard_speed_gauge_stacked_region")
                )
                assertTrue(
                    "The viewport must begin at the header row top and end at the gearbox top.",
                    abs(gauge.top - content.top) <= 1.5f &&
                        abs(gauge.bottom - gearSurface.top) <= 1.5f
                )
                assertTrue(
                    "The dial must be centred between content top and gearbox top.",
                    abs(dial.center.y - (content.top + gearSurface.top) / 2f) <= 1.5f
                )

                val dialDiameter = minOf(dial.width, dial.height)
                val dialLeft = dial.center.x - dialDiameter / 2f
                val dialRight = dial.center.x + dialDiameter / 2f
                val dialTop = dial.center.y - dialDiameter / 2f
                val dialBottom = dial.center.y + dialDiameter / 2f
                val overlapsTitle =
                    dialLeft < title.right && dialRight > title.left &&
                        dialTop < title.bottom && dialBottom > title.top
                val overlapsBadge =
                    dialLeft < badge.right && dialRight > badge.left &&
                        dialTop < badge.bottom && dialBottom > badge.top

                assertTrue(
                    "The visible circle must not touch either measured header item.",
                    !overlapsTitle && !overlapsBadge
                )
                assertTrue(
                    "The header and gearbox must remain inside the real card content.",
                    title.top >= content.top - 1f &&
                        badge.top >= content.top - 1f &&
                        title.bottom <= gearSurface.top + 1f &&
                        badge.bottom <= gearSurface.top + 1f &&
                        gearSurface.bottom <= content.bottom + 1f &&
                        tile.width >= content.width
                )
                assertTrue(
                    "The circle must remain above the gearbox surface.",
                    dialTop >= content.top - 1f && dialBottom <= gearSurface.top + 1f
                )
            }
        }
    }

    @Test
    fun narrowCircularTileFallsBackBelowBothHeaderItemsWithoutOverlap() {
        renderTile(
            palette = ThemePalette.MIDNIGHT_LUXURY,
            language = AppLanguage.AR,
            widthDp = 150f,
            heightDp = 160f
        )

        val title = bounds("dashboard_speed_header_title")
        val badge = bounds("dashboard_speed_header_badge")
        val gauge = bounds("dashboard_speed_gauge")
        val gearSurface = bounds("dashboard_speed_gear_surface")
        assertTrue(
            "A narrow tile must stack the dial rather than overlap the side labels.",
            hasTag("dashboard_speed_gauge_stacked_region") &&
                !hasTag("dashboard_speed_gauge_overlay_region")
        )
        assertTrue(
            "The stacked dial must start after both header items and finish before the gearbox.",
            gauge.top >= maxOf(title.bottom, badge.bottom) - 1f &&
                gauge.bottom <= gearSurface.top + 1f &&
                gearSurface.height >= 24f
        )
    }

    @Test
    fun compressedCircularTileRecomputesBoundsWithoutOverlappingHeaderOrGearbox() {
        renderTile(
            palette = ThemePalette.MIDNIGHT_LUXURY,
            language = AppLanguage.AR,
            widthDp = 240f,
            heightDp = 96f
        )

        val content = bounds("dashboard_speed_content_region")
        val title = bounds("dashboard_speed_header_title")
        val badge = bounds("dashboard_speed_header_badge")
        val gauge = bounds("dashboard_speed_gauge")
        val gear = bounds("dashboard_speed_gear_surface")
        val dial = bounds("circular_speedometer_dial_canvas")
        assertTrue(
            "The compressed viewport must use its live measured constraints.",
            abs(gauge.top - content.top) <= 1.5f &&
                abs(gauge.bottom - gear.top) <= 1.5f &&
                abs(dial.center.y - (content.top + gear.top) / 2f) <= 1.5f
        )
        assertTrue(
            "Compressed header elements and gearbox must stay separated and contained.",
            title.bottom <= gear.top + 1f &&
                badge.bottom <= gear.top + 1f &&
                gear.bottom <= content.bottom + 1f &&
                gear.height >= 24f
        )
    }

    @Test
    fun nonCircularGaugeStylesKeepTheOriginalColumnLayoutAcrossThemes() {
        val styles = listOf(
            GaugeStyle.SEGMENTED,
            GaugeStyle.DIGITAL,
            GaugeStyle.MINIMALIST
        )
        palettes.forEach { palette ->
            styles.forEach { style ->
                renderTile(
                    palette = palette,
                    language = AppLanguage.AR,
                    gaugeStyle = style
                )
                val tile = bounds("dashboard_speed_tile")
                val header = bounds("dashboard_speed_section_header")
                val gauge = bounds("dashboard_speed_gauge")
                val gear = bounds("gear_selector_strip")
                assertTrue(
                    "Non-circular styles must not use the circular measured layout.",
                    !hasTag("dashboard_speed_content_region") &&
                        !hasTag("dashboard_speed_gauge_overlay_region") &&
                        !hasTag("dashboard_speed_gauge_stacked_region")
                )
                assertTrue(
                    "The original header → gauge → gearbox order must remain intact.",
                    header.top >= tile.top - 1f &&
                        gauge.top >= header.bottom - 1f &&
                        gauge.bottom <= gear.top + 1f &&
                        gear.bottom <= tile.bottom + 1f
                )
            }
        }
    }

    @Test
    fun centreLaneWidthRequiresSymmetricClearanceFromTheWidestHeaderSide() {
        assertEquals(
            124,
            calculateSpeedGaugeOverlayWidthPx(
                availableWidthPx = 240,
                leadingHeaderWidthPx = 50,
                trailingHeaderWidthPx = 32,
                sideClearancePx = 8,
                minimumGaugeWidthPx = 64
            )
        )
        assertNull(
            calculateSpeedGaugeOverlayWidthPx(
                availableWidthPx = 160,
                leadingHeaderWidthPx = 50,
                trailingHeaderWidthPx = 32,
                sideClearancePx = 8,
                minimumGaugeWidthPx = 64
            )
        )
    }
}
