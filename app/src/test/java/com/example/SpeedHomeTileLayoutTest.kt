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
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.SpeedSource
import com.example.model.SignalStatus
import com.example.model.SignalValue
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
import kotlin.math.roundToInt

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
        gaugeStyle: GaugeStyle = GaugeStyle.CIRCULAR,
        gearPosition: GearPosition? = null,
        sportStep: Int? = null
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
                            vehicle = VehicleState(
                                speedSource = SpeedSource.CAN,
                                gear = gearPosition?.let {
                                    SignalValue(value = it, status = SignalStatus.LIVE)
                                } ?: SignalValue(status = SignalStatus.UNKNOWN),
                                sportStep = sportStep
                            ),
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

    private fun assertBalancedGearStrip(includeUnknown: Boolean = true) {
        val density = composeTestRule.density.density
        val surface = bounds("dashboard_speed_gear_surface")
        val row = bounds("gear_selector_strip")
        val gearTags = listOf(
            "gear_selector_item_P",
            "gear_selector_item_R",
            "gear_selector_item_N",
            "gear_selector_item_D",
            "gear_selector_item_S"
        )
        val itemTags = if (includeUnknown) gearTags + "gear_selector_item_UNKNOWN" else gearTags
        val items = itemTags.map(::bounds)
        val sortedItems = items.sortedBy { it.left }
        val widths = sortedItems.map { it.width }
        val gaps = sortedItems.zipWithNext { left, right -> right.left - left.right }

        assertTrue(
            "The gearbox surface must preserve its 32dp height; surface=$surface",
            abs(surface.height - 32f * density) <= 1.5f
        )
        val expectedDownShiftPx = (1f * density).roundToInt().toFloat()
        assertTrue(
            "The home gearbox row must sit 1dp below the surface midpoint; row=$row surface=$surface " +
                "expectedDownShiftPx=$expectedDownShiftPx",
            abs((row.center.y - surface.center.y) - expectedDownShiftPx) <= 1f
        )
        assertTrue(
            "All five gear letters and the unavailable marker must have equal-width cells; widths=$widths",
            widths.maxOrNull()!! - widths.minOrNull()!! <= 1.5f
        )
        assertTrue(
            "The spacing between adjacent gear cells must be uniform; gaps=$gaps",
            gaps.maxOrNull()!! - gaps.minOrNull()!! <= 1.5f && gaps.all { it >= 3f * density }
        )
        assertTrue(
            "Every gear cell must share the same vertical centre; items=$items row=$row",
            items.all { abs(it.center.y - row.center.y) <= 1f }
        )
        assertTrue(
            "The 1dp visual offset must keep the row fully inside the fixed gearbox surface; row=$row surface=$surface",
            row.top >= surface.top - 1f && row.bottom <= surface.bottom + 1f
        )
        assertTrue(
            "Every gear cell must remain fully visible inside the fixed surface; items=$items surface=$surface",
            items.all { it.top >= surface.top - 1f && it.bottom <= surface.bottom + 1f }
        )
        val labels = if (includeUnknown) listOf("P", "R", "N", "D", "S", "UNKNOWN") else listOf("P", "R", "N", "D", "S")
        labels.forEach { gear ->
            assertTrue("The gear label for $gear must remain present.", hasTag("gear_selector_label_$gear"))
        }
    }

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
                val expectedClearancePx = 4f * composeTestRule.density.density
                assertBalancedGearStrip()

                assertTrue(
                    "A sufficiently wide tile must use the empty measured centre lane.",
                    hasTag("dashboard_speed_gauge_overlay_region") &&
                        !hasTag("dashboard_speed_gauge_stacked_region")
                )
                assertTrue(
                    "The viewport must begin at the header row top and end at the gearbox top.",
                    abs(gauge.top - content.top) <= 1.5f &&
                        abs(gauge.bottom - (gearSurface.top - expectedClearancePx)) <= 1.5f
                )
                assertTrue(
                    "The dial must be centred between content top and gearbox top.",
                    abs(dial.center.y - (content.top + gearSurface.top - expectedClearancePx) / 2f) <= 1.5f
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
                    dialTop >= content.top - 1f &&
                        dialBottom <= gearSurface.top - expectedClearancePx + 1f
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
        val expectedClearancePx = 4f * composeTestRule.density.density
        assertBalancedGearStrip()
        assertTrue(
            "A narrow tile must stack the dial rather than overlap the side labels.",
            hasTag("dashboard_speed_gauge_stacked_region") &&
                !hasTag("dashboard_speed_gauge_overlay_region")
        )
        assertTrue(
            "The stacked dial must start after both header items and finish before the gearbox.",
            gauge.top >= maxOf(title.bottom, badge.bottom) - 1f &&
                gauge.bottom <= gearSurface.top - expectedClearancePx + 1f &&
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
        val expectedClearancePx = 4f * composeTestRule.density.density
        assertBalancedGearStrip()
        assertTrue(
            "The compressed viewport must use its live measured constraints.",
            abs(gauge.top - content.top) <= 1.5f &&
                abs(gauge.bottom - (gear.top - expectedClearancePx)) <= 1.5f &&
                abs(dial.center.y - (content.top + gear.top - expectedClearancePx) / 2f) <= 1.5f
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
                val gaugeVisual = bounds("speedometer_visual_area")
                val gear = bounds("gear_selector_strip")
                val gearSurface = bounds("dashboard_speed_gear_surface")
                val density = composeTestRule.density.density
                val expectedDownShiftPx = (1f * density).roundToInt().toFloat()
                val expectedLiftPx = 2f * density
                val expectedMinimumClearancePx = 4f * density
                val expectedVisualCenterY = (header.bottom + gearSurface.top) / 2f - expectedLiftPx
                assertBalancedGearStrip()
                assertTrue(
                    "Non-circular styles must not use the circular measured layout.",
                    !hasTag("dashboard_speed_content_region") &&
                        !hasTag("dashboard_speed_gauge_overlay_region") &&
                        !hasTag("dashboard_speed_gauge_stacked_region")
                )
                assertTrue(
                    "Visible gauge content must be centred 2dp above the available midpoint and keep at least 4dp clearance; " +
                        "tile=$tile header=$header gauge=$gauge gaugeVisual=$gaugeVisual " +
                        "gear=$gear gearSurface=$gearSurface expectedCenterY=$expectedVisualCenterY " +
                        "minimumClearance=$expectedMinimumClearancePx",
                    header.top >= tile.top - 1f &&
                        gaugeVisual.top >= header.bottom - 1f &&
                        abs(gaugeVisual.center.y - expectedVisualCenterY) <= 1.5f &&
                        gearSurface.top - gaugeVisual.bottom >= expectedMinimumClearancePx - 1f &&
                        abs((gear.center.y - gearSurface.center.y) - expectedDownShiftPx) <= 1f &&
                        gear.bottom <= tile.bottom + 1f
                )
            }
        }
    }

    @Test
    fun selectedFiveGearStatesStayBalancedAcrossAllStylesAndThemes() {
        val styles = listOf(
            GaugeStyle.CIRCULAR,
            GaugeStyle.SEGMENTED,
            GaugeStyle.DIGITAL,
            GaugeStyle.MINIMALIST
        )
        palettes.forEach { palette ->
            styles.forEach { style ->
                renderTile(
                    palette = palette,
                    language = AppLanguage.AR,
                    gaugeStyle = style,
                    gearPosition = GearPosition.S,
                    sportStep = 3
                )
                assertBalancedGearStrip(includeUnknown = false)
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
