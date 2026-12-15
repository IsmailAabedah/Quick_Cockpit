package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.model.AppCategory
import com.example.model.AppInfo
import com.example.model.AppLanguage
import com.example.model.ConnectivityState
import com.example.model.DashboardLayoutType
import com.example.model.DayNightMode
import com.example.model.LauncherSettings
import com.example.model.MediaState
import com.example.model.MediaSourceType
import com.example.model.RadioState
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.SpeedSource
import com.example.model.GearPosition
import com.example.model.GaugeStyle
import com.example.model.EngineRunningState
import com.example.model.PowerMode
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.model.LiveTripMetrics
import com.example.ui.components.CockpitPageViewport
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SpeedHomeTile
import com.example.ui.screens.calculateHomeDashboardRowCount
import com.example.ui.strings.LocalizedStrings
import com.example.ui.theme.QuickCockpitTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.os.Looper
import android.view.ViewGroup

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "land-hdpi-952x600")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DashboardThemeIntegrationTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    private val layouts = listOf(
        DashboardLayoutType.LUXURY_COCKPIT,
        DashboardLayoutType.SPORT_DIGITAL,
        DashboardLayoutType.CLASSIC_AUTOMOTIVE,
        DashboardLayoutType.MINIMAL_DRIVE,
        DashboardLayoutType.INFORMATION_TRIP,
        DashboardLayoutType.WIDE_MEDIA
    )

    private fun navigationTag(layout: DashboardLayoutType): String = when (layout) {
        DashboardLayoutType.LUXURY_COCKPIT,
        DashboardLayoutType.SPORT_DIGITAL,
        DashboardLayoutType.INFORMATION_TRIP -> "theme_nav_card"
        DashboardLayoutType.CLASSIC_AUTOMOTIVE -> "classic_nav_button"
        DashboardLayoutType.MINIMAL_DRIVE -> "minimal_nav_button"
        DashboardLayoutType.WIDE_MEDIA -> "wide_nav_button"
    }

    private fun includesSpeedTile(layout: DashboardLayoutType): Boolean =
        layout !in setOf(DashboardLayoutType.INFORMATION_TRIP, DashboardLayoutType.WIDE_MEDIA)

    private fun assertNavigationTripVisualBalance() {
        val metricsBounds = composeTestRule.onNodeWithTag("dashboard_trip_metrics_row")
            .fetchSemanticsNode().boundsInRoot
        val mediaDeckBounds = composeTestRule.onNodeWithTag("media_transport_deck")
            .fetchSemanticsNode().boundsInRoot
        val navigationSectionBounds = composeTestRule.onNodeWithTag("dashboard_nav_section")
            .fetchSemanticsNode().boundsInRoot
        val navigationRowBounds = composeTestRule.onNodeWithTag("dashboard_nav_launch_row")
            .fetchSemanticsNode().boundsInRoot
        val dividerBounds = composeTestRule.onNodeWithTag("dashboard_nav_trip_divider")
            .fetchSemanticsNode().boundsInRoot
        val appLabelBounds = composeTestRule.onNodeWithTag(
            "dashboard_nav_app_label",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val subtitleBounds = composeTestRule.onNodeWithTag(
            "dashboard_nav_launch_subtitle",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot

        val alignmentTolerancePx = 4f * composeTestRule.density.density
        assertTrue(
            "Trip metric rectangles must align with the bottom edge of the music transport deck; " +
                "trip=$metricsBounds music=$mediaDeckBounds",
            kotlin.math.abs(metricsBounds.bottom - mediaDeckBounds.bottom) <= alignmentTolerancePx
        )

        val expectedDividerCenterY = (navigationSectionBounds.bottom + metricsBounds.top) / 2f
        assertTrue(
            "The navigation/trip divider must sit midway between the two sections; " +
                "navigation=$navigationSectionBounds divider=$dividerBounds trip=$metricsBounds",
            kotlin.math.abs(dividerBounds.center.y - expectedDividerCenterY) <= 3f
        )

        val navigationTextCenterY = (
            minOf(appLabelBounds.top, subtitleBounds.top) +
                maxOf(appLabelBounds.bottom, subtitleBounds.bottom)
            ) / 2f
        assertTrue(
            "Navigation app title and subtitle must remain vertically centered in their launch rectangle; " +
                "row=$navigationRowBounds label=$appLabelBounds subtitle=$subtitleBounds",
            kotlin.math.abs(navigationTextCenterY - navigationRowBounds.center.y) <= 3f
        )

        val appIconBounds = composeTestRule.onNodeWithTag(
            "dashboard_nav_app_icon",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val gpsIconBounds = composeTestRule.onNodeWithTag(
            "dashboard_nav_settings_icon",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val density = composeTestRule.density.density
        assertTrue(
            "Navigation app logo must retain a readable minimum size; icon=$appIconBounds",
            appIconBounds.width >= 16f * density && appIconBounds.height >= 16f * density
        )
        assertTrue(
            "GPS settings glyph must not collapse inside its control; icon=$gpsIconBounds",
            gpsIconBounds.width >= 13f * density && gpsIconBounds.height >= 13f * density
        )
        assertTrue(
            "Navigation launch row must retain enough height for its logo and two centered text lines; row=$navigationRowBounds",
            navigationRowBounds.height >= 26f * density
        )

        val metricCards = listOf(
            "dashboard_trip_distance_metric",
            "dashboard_trip_avg_speed_metric",
            "dashboard_trip_time_metric"
        ).map { tag ->
            composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)
                .fetchSemanticsNode().boundsInRoot
        }.sortedBy { it.left }
        val metricGaps = metricCards.zipWithNext { left, right -> right.left - left.right }
        assertTrue(
            "Trip metric rectangles must have a visible separation; cards=$metricCards gaps=$metricGaps",
            metricGaps.all { it >= 6f * density }
        )

        composeTestRule.onNodeWithText(
            "الموقع جاهز",
            useUnmergedTree = true
        ).assertIsDisplayed()
    }

    /**
     * Read the same remaining viewport used by CockpitPageViewport so card padding
     * and the fixed gearbox slot are converted with the route's scaled density.
     */
    private fun expectedSpeedTileGeometryMetrics(
        metricsOverride: CockpitViewportMetrics? = null
    ): Pair<CockpitViewportMetrics, Float> {
        val hostDensity = composeTestRule.density.density
        val viewportMetrics = metricsOverride ?: composeTestRule.onAllNodesWithTag(
            "dashboard_test_alert_page_viewport",
            useUnmergedTree = true
        ).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.let { bounds ->
            CockpitViewportMetrics(
                widthDp = bounds.width / hostDensity,
                heightDp = bounds.height / hostDensity
            )
        } ?: CockpitViewportMetrics(widthDp = 634.67f, heightDp = 400f)
        val routeDensity = hostDensity * viewportMetrics.compactLayoutScale
        return viewportMetrics to routeDensity
    }

    private fun expectedSpeedGearSurfaceHeightPx(
        metricsOverride: CockpitViewportMetrics? = null
    ): Float {
        val (_, routeDensity) = expectedSpeedTileGeometryMetrics(metricsOverride)
        return 32f * routeDensity
    }

    private fun expectedSpeedTileCardPaddingPx(
        palette: ThemePalette,
        metricsOverride: CockpitViewportMetrics? = null
    ): Float {
        val (metrics, routeDensity) = expectedSpeedTileGeometryMetrics(metricsOverride)
        val requestedPadding = when (palette) {
            ThemePalette.MIDNIGHT_LUXURY,
            ThemePalette.CHAMPAGNE_TITANIUM -> if (metrics.isCompactHeadUnit) 8.dp else 12.dp
            ThemePalette.OBSIDIAN_SPORT -> 5.dp
            ThemePalette.DAYLIGHT_SILVER -> 7.dp
            else -> metrics.cardPadding
        }
        val viewportPadding = if (metrics.isUltraCompactHeight) {
            minOf(requestedPadding, metrics.cardPadding)
        } else {
            requestedPadding
        }
        val minimumProfilePadding = if (metrics.isUltraCompactHeight) 4.dp else 6.dp
        val effectivePadding = if (palette == ThemePalette.MIDNIGHT_LUXURY) {
            maxOf(viewportPadding, minimumProfilePadding)
        } else {
            viewportPadding
        }
        return effectivePadding.value * routeDensity
    }

    private fun assertLegacySpeedTileLayout(
        palette: ThemePalette,
        layout: DashboardLayoutType
    ) {
        val tile = composeTestRule.onNodeWithTag(
            "dashboard_speed_tile",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val header = composeTestRule.onNodeWithTag(
            "dashboard_speed_section_header",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val gauge = composeTestRule.onNodeWithTag(
            "dashboard_speed_gauge",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val hasGearStrip = composeTestRule.onAllNodesWithTag(
            "gear_selector_strip",
            useUnmergedTree = true
        ).fetchSemanticsNodes().isNotEmpty()
        val hasCircularViewport = composeTestRule.onAllNodesWithTag(
            "dashboard_speed_content_region",
            useUnmergedTree = true
        ).fetchSemanticsNodes().isNotEmpty()
        val hasOverlaySlot = composeTestRule.onAllNodesWithTag(
            "dashboard_speed_gauge_overlay_region",
            useUnmergedTree = true
        ).fetchSemanticsNodes().isNotEmpty()
        val hasStackedSlot = composeTestRule.onAllNodesWithTag(
            "dashboard_speed_gauge_stacked_region",
            useUnmergedTree = true
        ).fetchSemanticsNodes().isNotEmpty()

        composeTestRule.onNodeWithTag("dashboard_speed_section_header").assertIsDisplayed()
        assertTrue(
            "Non-circular gauges must retain their original Column layout for $palette/$layout; " +
                "circularViewport=$hasCircularViewport overlay=$hasOverlaySlot stacked=$hasStackedSlot",
            !hasCircularViewport && !hasOverlaySlot && !hasStackedSlot
        )
        // The original non-circular GearSelectorStrip is a natural-height component,
        // not the fixed 32 dp slot introduced only for the circular layout. Its
        // semantics bounds are not a stable geometry anchor in this LazyGrid fixture.
        // Verify its presence, and assert the stable header/gauge/tile geometry instead.
        assertTrue(
            "The original header, gauge and gearbox must remain present and contained for $palette/$layout; " +
                "tile=$tile header=$header gauge=$gauge hasGearStrip=$hasGearStrip",
            hasGearStrip &&
                header.width > 0f &&
                header.height > 0f &&
                header.left >= tile.left - 1f &&
                header.right <= tile.right + 1f &&
                header.top >= tile.top - 1f &&
                gauge.width > 0f &&
                gauge.height > 0f &&
                gauge.left >= tile.left - 1f &&
                gauge.right <= tile.right + 1f &&
                gauge.top >= header.bottom - 1f &&
                gauge.bottom <= tile.bottom + 1f
        )
    }

    private fun assertSpeedTileGeometry(
        palette: ThemePalette,
        layout: DashboardLayoutType,
        requireOverlay: Boolean = false
    ) {
        val tile = composeTestRule.onNodeWithTag(
            "dashboard_speed_tile",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val content = composeTestRule.onNodeWithTag(
            "dashboard_speed_content_region",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val title = composeTestRule.onNodeWithTag(
            "dashboard_speed_header_title",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val badge = composeTestRule.onNodeWithTag(
            "dashboard_speed_header_badge",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val gauge = composeTestRule.onNodeWithTag(
            "dashboard_speed_gauge",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val overlayRegion = composeTestRule.onAllNodesWithTag(
            "dashboard_speed_gauge_overlay_region",
            useUnmergedTree = true
        ).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
        val stackedRegion = composeTestRule.onAllNodesWithTag(
            "dashboard_speed_gauge_stacked_region",
            useUnmergedTree = true
        ).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
        val gearStrip = composeTestRule.onNodeWithTag(
            "gear_selector_strip",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val gearSurface = composeTestRule.onNodeWithTag(
            "dashboard_speed_gear_surface",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val overlay = composeTestRule.onAllNodesWithTag(
            "dashboard_speed_gauge_overlay_region",
            useUnmergedTree = true
        ).fetchSemanticsNodes().isNotEmpty()
        val stacked = composeTestRule.onAllNodesWithTag(
            "dashboard_speed_gauge_stacked_region",
            useUnmergedTree = true
        ).fetchSemanticsNodes().isNotEmpty()

        assertTrue(
            "Speed gauge must choose exactly one layout mode for $palette/$layout",
            overlay.xor(stacked)
        )
        if (requireOverlay) {
            assertTrue("Normal width should use the empty header centre for $palette/$layout", overlay)
        }

        assertTrue(
            "Speed content must remain inside its card for $palette/$layout; tile=$tile content=$content",
            content.left >= tile.left - 1f &&
                content.right <= tile.right + 1f &&
                content.top >= tile.top - 1f &&
                content.bottom <= tile.bottom + 1f
        )
        assertTrue(
            "Header title and source badge must remain inside the card for $palette/$layout; " +
                "title=$title badge=$badge tile=$tile",
            title.left >= tile.left - 1f &&
                title.right <= tile.right + 1f &&
                badge.left >= tile.left - 1f &&
                badge.right <= tile.right + 1f
        )
        val expectedGearSurfaceHeightPx = expectedSpeedGearSurfaceHeightPx()
        val expectedCardPaddingPx = expectedSpeedTileCardPaddingPx(palette)
        val expectedGearSurfaceTop = tile.bottom - expectedCardPaddingPx - expectedGearSurfaceHeightPx
        val gearBoundaryTolerancePx = 1.5f * composeTestRule.density.density
        assertTrue(
            "The measured gearbox surface must match the fixed lower boundary for $palette/$layout; " +
                "surface=$gearSurface content=$content cardPadding=$expectedCardPaddingPx " +
                "gearHeight=$expectedGearSurfaceHeightPx expectedGearTop=$expectedGearSurfaceTop tile=$tile",
            gearSurface.width > 0f &&
                gearSurface.height > 0f &&
                gearSurface.left >= tile.left - 1f &&
                gearSurface.right <= tile.right + 1f &&
                kotlin.math.abs(gearSurface.top - expectedGearSurfaceTop) <= gearBoundaryTolerancePx &&
                kotlin.math.abs(gearSurface.height - expectedGearSurfaceHeightPx) <= gearBoundaryTolerancePx &&
                kotlin.math.abs(gearSurface.bottom - (tile.bottom - expectedCardPaddingPx)) <= gearBoundaryTolerancePx
        )
        assertTrue(
            "Gauge must remain inside tile and above the fixed gearbox boundary for $palette/$layout; " +
                "gauge=$gauge overlayRegion=$overlayRegion stackedRegion=$stackedRegion " +
                    "gearSurface=$gearSurface gearStrip=$gearStrip content=$content tile=$tile cardPadding=$expectedCardPaddingPx " +
                    "gearHeight=$expectedGearSurfaceHeightPx expectedGearTop=$expectedGearSurfaceTop",
            gauge.width > 0f &&
                gauge.height > 0f &&
                gauge.left >= tile.left - 1f &&
                gauge.right <= tile.right + 1f &&
                gauge.top >= tile.top - 1f &&
                gauge.bottom <= expectedGearSurfaceTop + 1f
        )

        val overlapsTitle =
            gauge.left < title.right && gauge.right > title.left &&
                gauge.top < title.bottom && gauge.bottom > title.top
        val overlapsBadge =
            gauge.left < badge.right && gauge.right > badge.left &&
                gauge.top < badge.bottom && gauge.bottom > badge.top
        assertTrue(
            "Gauge must not overlap title or source badge for $palette/$layout; " +
                "gauge=$gauge title=$title badge=$badge",
            !overlapsTitle && !overlapsBadge
        )

        if (overlay) {
            val expectedCenterY = (tile.top + expectedGearSurfaceTop) / 2f
            val tolerancePx = 1.5f * composeTestRule.density.density
            assertTrue(
                "Overlay gauge must end at the fixed gearbox boundary for $palette/$layout; " +
                    "gauge=$gauge tile=$tile expectedGearTop=$expectedGearSurfaceTop",
                kotlin.math.abs(gauge.bottom - expectedGearSurfaceTop) <= tolerancePx
            )
            assertTrue(
                "Overlay gauge must be centred from the outer tile top to gearbox surface top for $palette/$layout; " +
                    "gauge=$gauge overlayRegion=$overlayRegion gearSurface=$gearSurface gearStrip=$gearStrip " +
                        "tile=$tile expectedGearTop=$expectedGearSurfaceTop expectedCenterY=$expectedCenterY",
                kotlin.math.abs(gauge.center.y - expectedCenterY) <= tolerancePx
            )
        } else {
            assertTrue(
                "Stacked fallback must begin below both header sides for $palette/$layout; " +
                    "gauge=$gauge stackedRegion=$stackedRegion gearStrip=$gearStrip " +
                        "title=$title badge=$badge content=$content",
                gauge.top >= maxOf(title.bottom, badge.bottom) - 1f
            )
        }
    }

    @Test
    fun nonCircularGaugeStylesKeepTheOriginalHeaderGaugeAndGearOrder() {
        val vehicle = VehicleState(
            speedKmh = SignalValue(value = 48, status = SignalStatus.LIVE, source = "preview"),
            speedSource = SpeedSource.CAN,
            gear = SignalValue(value = GearPosition.D, status = SignalStatus.LIVE, source = "preview")
        )
        val settingsState = mutableStateOf(
            LauncherSettings(
                language = AppLanguage.AR,
                palette = ThemePalette.MIDNIGHT_LUXURY,
                gaugeStyle = GaugeStyle.SEGMENTED
            )
        )

        composeTestRule.activity.setContent {
            val settings = settingsState.value
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 240f,
                        heightDp = 180f
                    )
                ) {
                    Box(modifier = Modifier.size(width = 240.dp, height = 180.dp)) {
                        SpeedHomeTile(
                            vehicle = vehicle,
                            settings = settings,
                            unitLabel = "كم/س",
                            strings = LocalizedStrings.get(AppLanguage.AR),
                            onNavigate = {},
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        palettes.forEach { palette ->
            listOf(
                GaugeStyle.SEGMENTED,
                GaugeStyle.DIGITAL,
                GaugeStyle.MINIMALIST
            ).forEach { style ->
                composeTestRule.runOnUiThread {
                    settingsState.value = LauncherSettings(
                        language = AppLanguage.AR,
                        palette = palette,
                        gaugeStyle = style
                    )
                }
                composeTestRule.waitForIdle()

                val tile = composeTestRule.onNodeWithTag(
                    "dashboard_speed_tile",
                    useUnmergedTree = true
                ).fetchSemanticsNode().boundsInRoot
                val header = composeTestRule.onNodeWithTag(
                    "dashboard_speed_section_header",
                    useUnmergedTree = true
                ).fetchSemanticsNode().boundsInRoot
                val gauge = composeTestRule.onNodeWithTag(
                    "dashboard_speed_gauge",
                    useUnmergedTree = true
                ).fetchSemanticsNode().boundsInRoot
                val gear = composeTestRule.onNodeWithTag(
                    "gear_selector_strip",
                    useUnmergedTree = true
                ).fetchSemanticsNode().boundsInRoot

                assertTrue(
                    "Non-circular $style must not compose the circular measured viewport for $palette",
                    composeTestRule.onAllNodesWithTag(
                        "dashboard_speed_content_region",
                        useUnmergedTree = true
                    ).fetchSemanticsNodes().isEmpty()
                )
                assertTrue(
                    "Non-circular $style must keep the original header → gauge → gear order for $palette; " +
                        "tile=$tile header=$header gauge=$gauge gear=$gear",
                    header.width > 0f &&
                        header.height > 0f &&
                        gauge.width > 0f &&
                        gauge.height > 0f &&
                        gear.width > 0f &&
                        gear.height > 0f &&
                        header.left >= tile.left - 1f &&
                        header.right <= tile.right + 1f &&
                        header.top >= tile.top - 1f &&
                        gauge.left >= tile.left - 1f &&
                        gauge.right <= tile.right + 1f &&
                        gauge.top >= header.bottom - 1f &&
                        gauge.bottom <= gear.top + 1f &&
                        gear.top >= tile.top - 1f &&
                        gear.bottom <= tile.bottom + 1f
                )
            }
        }
    }

    @Test
    fun narrowSpeedTileUsesStackedGaugeWithoutHeaderOverlap() {
        val settings = LauncherSettings(
            language = AppLanguage.AR,
            layout = DashboardLayoutType.LUXURY_COCKPIT,
            gaugeStyle = GaugeStyle.CIRCULAR
        )
        composeTestRule.activity.setContent {
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 150f,
                        heightDp = 180f
                    )
                ) {
                    Box(modifier = Modifier.size(width = 150.dp, height = 180.dp)) {
                        SpeedHomeTile(
                            vehicle = VehicleState(),
                            settings = settings,
                            unitLabel = "كم/س",
                            strings = LocalizedStrings.get(AppLanguage.AR),
                            onNavigate = {},
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("dashboard_speed_gauge_stacked_region").assertIsDisplayed()
        val tile = composeTestRule.onNodeWithTag(
            "dashboard_speed_tile",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val title = composeTestRule.onNodeWithTag(
            "dashboard_speed_header_title",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val badge = composeTestRule.onNodeWithTag(
            "dashboard_speed_header_badge",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val gauge = composeTestRule.onNodeWithTag(
            "dashboard_speed_gauge",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        val content = composeTestRule.onNodeWithTag(
            "dashboard_speed_content_region",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        assertTrue(
            "A narrow tile's content region must remain horizontally inside its card; " +
                "tile=$tile content=$content",
            content.width > 0f &&
                content.left >= tile.left - 1f &&
                content.right <= tile.right + 1f
        )

        val overlapsTitle =
            gauge.left < title.right && gauge.right > title.left &&
                gauge.top < title.bottom && gauge.bottom > title.top
        val overlapsBadge =
            gauge.left < badge.right && gauge.right > badge.left &&
                gauge.top < badge.bottom && gauge.bottom > badge.top
        assertTrue(
            "A narrow tile must keep the gauge below both header labels; " +
                "gauge=$gauge title=$title badge=$badge",
            gauge.top >= maxOf(title.bottom, badge.bottom) - 1f &&
                !overlapsTitle && !overlapsBadge
        )
        composeTestRule.onNodeWithTag(
            "gear_selector_strip",
            useUnmergedTree = true
        ).assertIsDisplayed()
        val gearSurface = composeTestRule.onNodeWithTag(
            "dashboard_speed_gear_surface",
            useUnmergedTree = true
        ).fetchSemanticsNode().boundsInRoot
        // This fixture provides LocalCockpitMetrics directly and does not enter
        // CockpitPageViewport, so its dp geometry uses the unscaled host density.
        val hostDensity = composeTestRule.density.density
        val expectedGearSurfaceHeightPx = 32f * hostDensity
        val expectedCardPaddingPx = 5f * hostDensity
        val expectedGearSurfaceTop = tile.bottom - expectedCardPaddingPx - expectedGearSurfaceHeightPx
        val gearBoundaryTolerancePx = 1.5f * hostDensity
        assertTrue(
            "A narrow tile's measured gearbox surface must match its fixed lower slot; " +
                "content=$content surface=$gearSurface cardPadding=$expectedCardPaddingPx " +
                "gearHeight=$expectedGearSurfaceHeightPx expectedGearTop=$expectedGearSurfaceTop tile=$tile",
            gearSurface.width > 0f &&
                gearSurface.height > 0f &&
                kotlin.math.abs(gearSurface.top - expectedGearSurfaceTop) <= gearBoundaryTolerancePx &&
                kotlin.math.abs(gearSurface.height - expectedGearSurfaceHeightPx) <= gearBoundaryTolerancePx &&
                kotlin.math.abs(gearSurface.bottom - (tile.bottom - expectedCardPaddingPx)) <= gearBoundaryTolerancePx
        )
        assertTrue(
            "A narrow tile must keep the complete gauge above the actual gearbox surface and inside its card; " +
                "gauge=$gauge surface=$gearSurface tile=$tile",
            gauge.width > 0f &&
                gauge.height > 0f &&
                gauge.left >= tile.left - 1f &&
                gauge.right <= tile.right + 1f &&
                gauge.bottom <= gearSurface.top + 1f
        )
    }

    @Test
    fun gridRowBudgetAccountsForWideItemsAndProfileSpans() {
        assertEquals(
            2,
            calculateHomeDashboardRowCount(
                modules = listOf("speed", "vehicle", "media", "navigation_trip"),
                columns = 3,
                spans = mapOf("navigation_trip" to 3)
            )
        )
        assertEquals(
            2,
            calculateHomeDashboardRowCount(
                modules = listOf("speed", "vehicle", "media", "navigation"),
                columns = 3,
                spans = mapOf("speed" to 2, "media" to 2)
            )
        )
        assertEquals(
            2,
            calculateHomeDashboardRowCount(
                modules = listOf("navigation_trip", "vehicle", "media"),
                columns = 2,
                spans = mapOf("navigation_trip" to 2)
            )
        )
        assertEquals(
            3,
            calculateHomeDashboardRowCount(
                modules = listOf("speed", "vehicle", "media", "navigation_trip"),
                columns = 2,
                spans = mapOf("navigation_trip" to 2)
            )
        )
    }

    @Test
    fun sixDashboardPresetsRenderAcrossAllFourThemes() {
        val initial = LauncherSettings(
            language = AppLanguage.AR,
            dayNightMode = DayNightMode.DAY,
            layout = DashboardLayoutType.LUXURY_COCKPIT
        )
        val settingsState = mutableStateOf(initial)
        val previewState = mutableStateOf<DashboardLayoutType?>(null)
        var navigationLaunchCount = 0
        var navigationSettingsCount = 0
        val previewVehicle = VehicleState(
            speedKmh = SignalValue(value = 48, status = SignalStatus.LIVE, source = "preview"),
            speedSource = SpeedSource.CAN,
            gear = SignalValue(value = GearPosition.D, status = SignalStatus.LIVE, source = "preview"),
            odometerIcmKm = SignalValue(value = 53_342.0, status = SignalStatus.LIVE, source = "preview"),
            engineRunning = SignalValue(value = EngineRunningState.RUNNING, status = SignalStatus.LIVE, source = "preview"),
            powerMode = SignalValue(value = PowerMode.IGNITION_ON, status = SignalStatus.LIVE, source = "preview")
        )
        val previewMedia = MediaState(
            activeSource = MediaSourceType.RADIO,
            title = "",
            artist = "إذاعة تجريبية",
            radio = RadioState(
                isActive = true,
                band = 0,
                frequencyRaw = 10_320,
                stationName = "إذاعة تجريبية",
                hasSignal = true,
                isAvailable = true
            )
        )
        val previewTrip = LiveTripMetrics(
            isActive = true,
            ignitionElapsedSec = 1_350L,
            distanceKm = 12.6,
            averageSpeedKmh = 36.0,
            maxSpeedKmh = 72
        )

        composeTestRule.activity.setContent {
            val settings = settingsState.value
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 634.67f,
                        heightDp = 400f
                    )
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 634.67.dp, height = 400.dp)
                            .testTag("dashboard_theme_test_viewport")
                    ) {
                        Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            // Reserve the real top-strip and alert-banner budget before
                            // measuring the dashboard's own grid viewport.
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(32.dp)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .testTag("dashboard_test_reserved_topbar")
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(24.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f))
                                    .testTag("dashboard_test_reserved_alert")
                            )
                            DashboardScreen(
                                vehicleState = previewVehicle,
                                mediaState = previewMedia,
                                liveTrip = previewTrip,
                                settings = settings,
                                previewLayout = previewState.value,
                                strings = LocalizedStrings.get(AppLanguage.AR),
                                loadAppIcon = { _, _ -> null },
                                onApplyPreview = {},
                                onCancelPreview = {},
                                onSelectMediaSource = {},
                                onPlayPause = {},
                                onNext = {},
                                onPrev = {},
                                onOpenFactoryMedia = {},
                                onLaunchNav = { navigationLaunchCount++ },
                                onLaunchPhoneLink = {},
                                onNavigate = { navigationSettingsCount++ },
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                connectivity = ConnectivityState(
                                    gpsEnabled = true,
                                    gpsHasFix = true
                                )
                            )
                        }
                    }
                }
            }
        }

        palettes.forEach { palette ->
            composeTestRule.runOnUiThread {
                settingsState.value = initial.copy(palette = palette)
                previewState.value = DashboardLayoutType.SPORT_DIGITAL
            }
            composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                composeTestRule.onAllNodesWithTag("dashboard_layout_preview_banner")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeTestRule.onNodeWithTag("dashboard_layout_preview_banner").assertIsDisplayed()
            composeTestRule.runOnUiThread { previewState.value = null }
            composeTestRule.waitForIdle()

            layouts.forEach { layout ->
                composeTestRule.runOnUiThread {
                    settingsState.value = initial.copy(palette = palette, layout = layout)
                }
                composeTestRule.waitUntil(timeoutMillis = 5_000L) {
                    Shadows.shadowOf(Looper.getMainLooper()).idle()
                    settingsState.value.palette == palette &&
                        settingsState.value.layout == layout &&
                        composeTestRule.onAllNodesWithTag("premium_home_module_grid")
                            .fetchSemanticsNodes().isNotEmpty()
                }
                composeTestRule.waitForIdle()

                composeTestRule.onNodeWithTag("dashboard_theme_test_viewport").assertIsDisplayed()
                composeTestRule.onNodeWithTag("dashboard_home_viewport").assertIsDisplayed()
                composeTestRule.onNodeWithTag("premium_home_module_grid").assertIsDisplayed()
                if (layout == DashboardLayoutType.LUXURY_COCKPIT) {
                    val preview = Bitmap.createBitmap(952, 600, Bitmap.Config.ARGB_8888)
                    composeTestRule.runOnUiThread {
                        val contentRoot = composeTestRule.activity
                            .window.decorView
                            .findViewById<ViewGroup>(android.R.id.content)
                        val composeRoot = contentRoot.getChildAt(0)
                        check(composeRoot != null && composeRoot.width > 0 && composeRoot.height > 0) {
                            "Dashboard Compose root must be measured before preview capture"
                        }
                        val canvas = Canvas(preview)
                        canvas.scale(
                            952f / composeRoot.width.toFloat(),
                            600f / composeRoot.height.toFloat()
                        )
                        composeRoot.draw(canvas)
                    }
                    assertEquals("Preview width must match the 952px head-unit panel", 952, preview.width)
                    assertEquals("Preview height must match the 600px head-unit panel", 600, preview.height)
                    val distinctSampledPixels = mutableSetOf<Int>()
                    for (y in 0 until preview.height step 12) {
                        for (x in 0 until preview.width step 12) {
                            distinctSampledPixels.add(preview.getPixel(x, y))
                        }
                    }
                    assertTrue(
                        "Dashboard preview must contain rendered UI detail",
                        distinctSampledPixels.size > 8
                    )
                    preview.recycle()
                }
                composeTestRule.onNodeWithTag("dashboard_vehicle_tile").assertIsDisplayed()
                composeTestRule.onNodeWithTag("media_card").assertIsDisplayed()
                val mediaBounds = composeTestRule.onNodeWithTag(
                    "media_card",
                    useUnmergedTree = true
                ).fetchSemanticsNode().boundsInRoot
                listOf("media_source_radio", "media_source_phone_link").forEach { sourceTag ->
                    val sourceBounds = composeTestRule.onNodeWithTag(
                        sourceTag,
                        useUnmergedTree = true
                    ).fetchSemanticsNode().boundsInRoot
                    // Compose may expand clickable semantics to the minimum touch target.
                    // Check each endpoint's actual target center remains inside the card.
                    assertTrue(
                        "$sourceTag must remain inside the media card for $palette/$layout; source=$sourceBounds; card=$mediaBounds",
                        sourceBounds.width > 0f && sourceBounds.height > 0f &&
                            sourceBounds.center.x >= mediaBounds.left &&
                            sourceBounds.center.x <= mediaBounds.right &&
                            sourceBounds.center.y >= mediaBounds.top &&
                            sourceBounds.center.y <= mediaBounds.bottom
                    )
                }
                composeTestRule.onNodeWithTag(navigationTag(layout)).assertIsDisplayed()

                val expectedColumns = if (
                    palette == ThemePalette.MIDNIGHT_LUXURY &&
                    layout != DashboardLayoutType.SPORT_DIGITAL
                ) 2 else 3
                composeTestRule.onNodeWithTag("premium_home_grid_columns_$expectedColumns").assertIsDisplayed()
                composeTestRule.onNodeWithTag("premium_home_grid_rows_2").assertIsDisplayed()

                if (layout == DashboardLayoutType.LUXURY_COCKPIT ||
                    layout == DashboardLayoutType.INFORMATION_TRIP
                ) {
                    composeTestRule.onNodeWithTag("dashboard_nav_trip_tile").assertIsDisplayed()
                    composeTestRule.onNodeWithTag("dashboard_trip_metrics_row").assertIsDisplayed()
                    composeTestRule.onNodeWithTag("dashboard_nav_trip_divider").assertIsDisplayed()
                    if (layout == DashboardLayoutType.LUXURY_COCKPIT) {
                        assertNavigationTripVisualBalance()
                    }
                    composeTestRule.onNodeWithTag("dashboard_trip_distance_metric").assertIsDisplayed()
                    composeTestRule.onNodeWithTag("dashboard_trip_avg_speed_metric").assertIsDisplayed()
                    composeTestRule.onNodeWithTag("dashboard_trip_time_metric").assertIsDisplayed()
                    composeTestRule.onNodeWithTag("dashboard_nav_launch_subtitle", useUnmergedTree = true).assertIsDisplayed()
                    if (layout == DashboardLayoutType.LUXURY_COCKPIT) {
                        listOf(
                            "dashboard_trip_distance_metric",
                            "dashboard_trip_avg_speed_metric",
                            "dashboard_trip_time_metric"
                        ).forEach { metricTag ->
                            val metricBounds = composeTestRule.onNodeWithTag(
                                metricTag,
                                useUnmergedTree = true
                            ).fetchSemanticsNode().boundsInRoot
                            val labelBounds = composeTestRule.onNodeWithTag(
                                "${metricTag}_label",
                                useUnmergedTree = true
                            ).fetchSemanticsNode().boundsInRoot
                            val valueBounds = composeTestRule.onNodeWithTag(
                                "${metricTag}_value",
                                useUnmergedTree = true
                            ).fetchSemanticsNode().boundsInRoot
                            val suffixBounds = composeTestRule.onAllNodesWithTag(
                                "${metricTag}_suffix",
                                useUnmergedTree = true
                            ).fetchSemanticsNodes().firstOrNull()?.boundsInRoot

                            val valueGroupLeft = minOf(valueBounds.left, suffixBounds?.left ?: valueBounds.left)
                            val valueGroupRight = maxOf(valueBounds.right, suffixBounds?.right ?: valueBounds.right)
                            val textGroupTop = minOf(labelBounds.top, valueBounds.top, suffixBounds?.top ?: valueBounds.top)
                            val textGroupBottom = maxOf(labelBounds.bottom, valueBounds.bottom, suffixBounds?.bottom ?: valueBounds.bottom)

                            assertTrue(
                                "$metricTag label must be horizontally centered for $palette; label=$labelBounds metric=$metricBounds",
                                kotlin.math.abs(labelBounds.center.x - metricBounds.center.x) <= 2.5f
                            )
                            assertTrue(
                                "$metricTag value/suffix must be horizontally centered for $palette; value=$valueBounds suffix=$suffixBounds metric=$metricBounds",
                                kotlin.math.abs(((valueGroupLeft + valueGroupRight) / 2f) - metricBounds.center.x) <= 2.5f
                            )
                            val expectedOpticalShiftPx = if (palette == ThemePalette.MIDNIGHT_LUXURY) {
                                3f * composeTestRule.density.density
                            } else {
                                0f
                            }
                            val expectedTextGroupCenterY = metricBounds.center.y - expectedOpticalShiftPx
                            assertTrue(
                                "$metricTag visible text cluster must be optically centered for $palette; " +
                                    "label=$labelBounds value=$valueBounds metric=$metricBounds " +
                                    "expectedCenterY=$expectedTextGroupCenterY",
                                kotlin.math.abs(((textGroupTop + textGroupBottom) / 2f) - expectedTextGroupCenterY) <= 2.5f
                            )
                            if (palette == ThemePalette.MIDNIGHT_LUXURY) {
                                val safeInsetPx = 5f * composeTestRule.density.density
                                assertTrue(
                                    "$metricTag text must keep a safe vertical inset instead of touching the clipped metric edge; " +
                                        "textTop=$textGroupTop textBottom=$textGroupBottom metric=$metricBounds",
                                    textGroupTop >= metricBounds.top + safeInsetPx &&
                                        textGroupBottom <= metricBounds.bottom - safeInsetPx
                                )
                                assertTrue(
                                    "$metricTag Midnight metric must reserve at least 50dp for unclipped label/value content; metric=$metricBounds",
                                    metricBounds.height >= 50f * composeTestRule.density.density - 1f
                                )
                            }
                        }
                    }

                    if (layout == DashboardLayoutType.LUXURY_COCKPIT) {
                        val navigationBounds = composeTestRule.onNodeWithTag(
                            navigationTag(layout),
                            useUnmergedTree = true
                        ).fetchSemanticsNode().boundsInRoot
                        val vehicleBounds = composeTestRule.onNodeWithTag(
                            "dashboard_vehicle_tile",
                            useUnmergedTree = true
                        ).fetchSemanticsNode().boundsInRoot
                        if (palette == ThemePalette.MIDNIGHT_LUXURY) {
                            val speedBounds = composeTestRule.onNodeWithTag(
                                "dashboard_speed_tile",
                                useUnmergedTree = true
                            ).fetchSemanticsNode().boundsInRoot
                            val mediaBoundsForQuadrant = composeTestRule.onNodeWithTag(
                                "media_card",
                                useUnmergedTree = true
                            ).fetchSemanticsNode().boundsInRoot
                            assertTrue(
                                "Speed must occupy the upper-right quadrant in Arabic RTL",
                                speedBounds.center.x > vehicleBounds.center.x &&
                                    speedBounds.center.y < mediaBoundsForQuadrant.center.y
                            )
                            assertTrue(
                                "Vehicle status must occupy the upper-left quadrant",
                                vehicleBounds.center.x < speedBounds.center.x &&
                                    vehicleBounds.center.y < navigationBounds.center.y
                            )
                            assertTrue(
                                "Music must occupy the lower-right quadrant",
                                mediaBoundsForQuadrant.center.x > navigationBounds.center.x &&
                                    mediaBoundsForQuadrant.center.y > speedBounds.center.y
                            )
                            assertTrue(
                                "All four default-theme quadrants must have equal widths",
                                kotlin.math.abs(speedBounds.width - vehicleBounds.width) <= 1.5f &&
                                    kotlin.math.abs(mediaBoundsForQuadrant.width - navigationBounds.width) <= 1.5f &&
                                    kotlin.math.abs(speedBounds.width - mediaBoundsForQuadrant.width) <= 1.5f
                            )
                            assertTrue(
                                "All four default-theme quadrants must have equal heights. " +
                                    "speed=$speedBounds vehicle=$vehicleBounds media=$mediaBoundsForQuadrant navigation=$navigationBounds",
                                kotlin.math.abs(speedBounds.height - vehicleBounds.height) <= 1.5f &&
                                    kotlin.math.abs(mediaBoundsForQuadrant.height - navigationBounds.height) <= 1.5f &&
                                    kotlin.math.abs(speedBounds.height - mediaBoundsForQuadrant.height) <= 1.5f &&
                                    kotlin.math.abs(speedBounds.top - vehicleBounds.top) <= 1.5f &&
                                    kotlin.math.abs(mediaBoundsForQuadrant.top - navigationBounds.top) <= 1.5f
                            )
                        } else {
                            assertTrue(
                                "Combined navigation/trip card remains in the first row for $palette",
                                navigationBounds.top < vehicleBounds.top
                            )
                        }
                        composeTestRule.onNodeWithTag("dashboard_nav_launch_row").performClick()
                        composeTestRule.onNodeWithTag("dashboard_nav_settings_button").performClick()
                        assertEquals(palettes.indexOf(palette) + 1, navigationLaunchCount)
                        assertEquals(palettes.indexOf(palette) + 1, navigationSettingsCount)
                    }
                } else {
                    assertTrue(
                        composeTestRule.onAllNodesWithTag("dashboard_nav_trip_tile")
                            .fetchSemanticsNodes().isEmpty()
                    )
                }

                if (includesSpeedTile(layout)) {
                    composeTestRule.onNodeWithTag("dashboard_speed_tile").assertIsDisplayed()
                    assertSpeedTileGeometry(
                        palette = palette,
                        layout = layout,
                        requireOverlay = palette == ThemePalette.MIDNIGHT_LUXURY &&
                            layout == DashboardLayoutType.LUXURY_COCKPIT
                    )
                } else {
                    assertTrue(composeTestRule.onAllNodesWithTag("dashboard_speed_tile").fetchSemanticsNodes().isEmpty())
                }
                assertEquals(palette, settingsState.value.palette)
                assertEquals(layout, settingsState.value.layout)
            }
        }
    }

    @Test
    fun navigationTripTextAndMetricsStayInsideTheirCardsWithGlobalAlertAcrossThemes() {
        val navigationApp = AppInfo(
            packageName = "org.rajman.neshan.traffic.tehran.navigator",
            activityName = "org.rajman.neshan.ui.MainActivity",
            label = "Neshan",
            category = AppCategory.NAVIGATION,
            isSystemApp = false,
            isFactoryZhongHong = false,
            isNavigation = true
        )
        val vehicle = VehicleState(
            speedKmh = SignalValue(value = 48, status = SignalStatus.LIVE, source = "preview"),
            speedSource = SpeedSource.CAN,
            gear = SignalValue(value = GearPosition.D, status = SignalStatus.LIVE, source = "preview"),
            odometerIcmKm = SignalValue(value = 53_342.0, status = SignalStatus.LIVE, source = "preview"),
            engineRunning = SignalValue(value = EngineRunningState.RUNNING, status = SignalStatus.LIVE, source = "preview"),
            powerMode = SignalValue(value = PowerMode.IGNITION_ON, status = SignalStatus.LIVE, source = "preview")
        )
        val trip = LiveTripMetrics(
            isActive = true,
            ignitionElapsedSec = 1_350L,
            distanceKm = 12.6,
            averageSpeedKmh = 36.0,
            maxSpeedKmh = 72
        )

        palettes.forEach { palette ->
            val gaugeStyle = when (palette) {
                ThemePalette.MIDNIGHT_LUXURY -> GaugeStyle.CIRCULAR
                ThemePalette.OBSIDIAN_SPORT -> GaugeStyle.SEGMENTED
                ThemePalette.CHAMPAGNE_TITANIUM -> GaugeStyle.DIGITAL
                ThemePalette.DAYLIGHT_SILVER -> GaugeStyle.MINIMALIST
                else -> GaugeStyle.CIRCULAR
            }
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                dayNightMode = DayNightMode.DAY,
                layout = DashboardLayoutType.LUXURY_COCKPIT,
                palette = palette,
                gaugeStyle = gaugeStyle
            )
            var launchCount = 0
            composeTestRule.activity.setContent {
                QuickCockpitTheme(settings = settings) {
                    Box(
                        modifier = Modifier
                            .size(width = 634.67.dp, height = 400.dp)
                            .testTag("dashboard_alert_test_root")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Spacer(Modifier.fillMaxWidth().height(44.dp))
                            Spacer(
                                Modifier.fillMaxWidth()
                                    .height(32.dp)
                                    .testTag("dashboard_test_global_alert_banner")
                            )
                            CockpitPageViewport(
                                modifier = Modifier.weight(1f).fillMaxWidth().testTag("dashboard_test_alert_page_viewport")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Spacer(Modifier.width(54.dp).fillMaxHeight())
                                    DashboardScreen(
                                        vehicleState = vehicle,
                                        mediaState = MediaState(),
                                        liveTrip = trip,
                                        settings = settings,
                                        previewLayout = null,
                                        strings = LocalizedStrings.get(AppLanguage.AR),
                                        loadAppIcon = { _, _ -> null },
                                        onApplyPreview = {},
                                        onCancelPreview = {},
                                        onSelectMediaSource = {},
                                        onPlayPause = {},
                                        onNext = {},
                                        onPrev = {},
                                        onOpenFactoryMedia = {},
                                        onLaunchNav = { launchCount++ },
                                        onLaunchPhoneLink = {},
                                        onNavigate = {},
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        preferredNavApp = navigationApp,
                                        connectivity = ConnectivityState(
                                            gpsEnabled = true,
                                            gpsHasFix = true
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("dashboard_test_global_alert_banner").assertIsDisplayed()
            composeTestRule.onNodeWithTag("dashboard_nav_launch_row").assertIsDisplayed()
            composeTestRule.onNodeWithTag(
                "dashboard_nav_app_label",
                useUnmergedTree = true
            ).assertIsDisplayed()
            composeTestRule.onNodeWithTag(
                "dashboard_nav_launch_subtitle",
                useUnmergedTree = true
            ).assertIsDisplayed()
            composeTestRule.onNodeWithTag("dashboard_trip_metrics_row").assertIsDisplayed()
            composeTestRule.onNodeWithTag("dashboard_nav_trip_divider").assertIsDisplayed()
            assertNavigationTripVisualBalance()
            composeTestRule.onNodeWithTag("dashboard_nav_section").assertIsDisplayed()
            composeTestRule.onNodeWithTag(
                "gear_selector_strip",
                useUnmergedTree = true
            ).assertExists()
            if (gaugeStyle == GaugeStyle.CIRCULAR) {
                assertSpeedTileGeometry(
                    palette = palette,
                    layout = DashboardLayoutType.LUXURY_COCKPIT,
                    requireOverlay = true
                )
            } else {
                assertLegacySpeedTileLayout(
                    palette = palette,
                    layout = DashboardLayoutType.LUXURY_COCKPIT
                )
            }

            val pageBounds = composeTestRule.onNodeWithTag("dashboard_test_alert_page_viewport")
                .fetchSemanticsNode().boundsInRoot

            val navigationCardBounds = composeTestRule.onNodeWithTag("dashboard_nav_trip_tile")
                .fetchSemanticsNode().boundsInRoot
            val navigationRowBounds = composeTestRule.onNodeWithTag("dashboard_nav_launch_row")
                .fetchSemanticsNode().boundsInRoot
            listOf("dashboard_nav_app_label", "dashboard_nav_launch_subtitle").forEach { tag ->
                val bounds = composeTestRule.onNodeWithTag(
                    tag,
                    useUnmergedTree = true
                ).fetchSemanticsNode().boundsInRoot
                assertTrue(
                    "$tag must remain fully visible inside the navigation launch row for $palette",
                    bounds.top >= navigationRowBounds.top - 1f &&
                        bounds.bottom <= navigationRowBounds.bottom + 1f &&
                        bounds.top >= navigationCardBounds.top - 1f &&
                        bounds.bottom <= navigationCardBounds.bottom + 1f &&
                        bounds.top >= pageBounds.top - 1f &&
                        bounds.bottom <= pageBounds.bottom + 1f
                )
            }

            val metricsRowBounds = composeTestRule.onNodeWithTag("dashboard_trip_metrics_row")
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Trip metrics must remain below the navigation launch row for $palette",
                metricsRowBounds.top >= navigationRowBounds.bottom - 1f
            )
            assertTrue(
                "Trip metrics must remain inside the navigation card for $palette",
                metricsRowBounds.bottom <= navigationCardBounds.bottom + 1f
            )
            listOf(
                "dashboard_trip_distance_metric_label",
                "dashboard_trip_distance_metric_value",
                "dashboard_trip_avg_speed_metric_label",
                "dashboard_trip_avg_speed_metric_value",
                "dashboard_trip_time_metric_label",
                "dashboard_trip_time_metric_value"
            ).forEach { tag ->
                val bounds = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertTrue(
                    "$tag must remain fully visible inside the trip metric row for $palette",
                    bounds.top >= metricsRowBounds.top - 1f &&
                        bounds.bottom <= metricsRowBounds.bottom + 1f &&
                        bounds.top >= navigationCardBounds.top - 1f &&
                        bounds.bottom <= navigationCardBounds.bottom + 1f &&
                        bounds.top >= pageBounds.top - 1f &&
                        bounds.bottom <= pageBounds.bottom + 1f
                )
            }

            composeTestRule.onNodeWithTag("dashboard_nav_launch_row").performClick()
            assertTrue("Navigation launch action must remain active for $palette", launchCount > 0)
        }
    }

}