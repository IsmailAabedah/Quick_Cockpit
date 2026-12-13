package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.example.data.NotificationEventEntity
import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AlertType
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.ThemePalette
import com.example.model.VehicleState
import com.example.ui.components.CockpitGlassCard
import com.example.ui.components.CockpitPageViewport
import com.example.ui.components.CockpitViewportMetrics
import com.example.ui.components.LocalCockpitMetrics
import com.example.ui.components.VehicleAlertCenterHost
import com.example.ui.screens.NotificationCenterScreen
import com.example.ui.screens.NotificationFilter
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
class VehicleAlertCenterLayoutTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val palettes = listOf(
        ThemePalette.MIDNIGHT_LUXURY,
        ThemePalette.OBSIDIAN_SPORT,
        ThemePalette.CHAMPAGNE_TITANIUM,
        ThemePalette.DAYLIGHT_SILVER
    )

    @Test
    fun bannerUsesOneSeverityIconWithoutASeparateSeverityHeadingAcrossAllThemes() {
        val paletteState = mutableStateOf(palettes.first())
        val alertState = mutableStateOf(listOf(sampleAlert(AlertSeverity.CRITICAL)))

        composeTestRule.setContent {
            val settings = LauncherSettings(
                language = AppLanguage.AR,
                palette = paletteState.value
            )
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 260f,
                        heightDp = 300f
                    )
                ) {
                    Box(modifier = Modifier.size(width = 260.dp, height = 100.dp)) {
                        VehicleAlertCenterHost(
                            activeAlerts = alertState.value,
                            vehicleState = VehicleState(),
                            settings = settings,
                            strings = LocalizedStrings.get(AppLanguage.AR),
                            onOpenNotificationCenter = {}
                        )
                    }
                }
            }
        }

        palettes.forEach { palette ->
            composeTestRule.runOnUiThread { paletteState.value = palette }
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("vehicle_alert_global_banner").assertIsDisplayed()
            composeTestRule.onNodeWithTag(
                "vehicle_alert_severity_icon",
                useUnmergedTree = true
            ).assertIsDisplayed()
            composeTestRule.onNodeWithTag(
                "vehicle_alert_message",
                useUnmergedTree = true
            ).assertIsDisplayed()
            assertTrue(
                "Severity label text must not be rendered above the alert message.",
                composeTestRule.onAllNodesWithText("خطر عاجل", useUnmergedTree = true)
                    .fetchSemanticsNodes()
                    .isEmpty()
            )
        }
    }

    @Test
    fun longAlertMessageStaysOnOneLineAndEllipsizesWhenTheBannerIsNarrow() {
        val alert = sampleAlert(AlertSeverity.CRITICAL)
        // Robolectric's bundled fallback font does not shape Arabic glyphs with device-accurate
        // metrics. Use English here for a deterministic overflow-layout assertion; Arabic banner
        // rendering is covered by the all-themes presentation test above.
        val settings = LauncherSettings(language = AppLanguage.EN)

        composeTestRule.setContent {
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 96f,
                        heightDp = 300f
                    )
                ) {
                    Box(modifier = Modifier.size(width = 96.dp, height = 110.dp)) {
                        VehicleAlertCenterHost(
                            activeAlerts = listOf(alert),
                            vehicleState = VehicleState(),
                            settings = settings,
                            strings = LocalizedStrings.get(AppLanguage.EN),
                            onOpenNotificationCenter = {}
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("vehicle_alert_global_banner").assertIsDisplayed()
        val layoutResults = mutableListOf<TextLayoutResult>()
        composeTestRule.onNodeWithTag(
            "vehicle_alert_message",
            useUnmergedTree = true
        ).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            getLayout(layoutResults)
        }

        assertEquals("The banner message must expose one rendered text layout.", 1, layoutResults.size)
        assertEquals(
            "The global alert banner must always render exactly one line.",
            1,
            layoutResults.single().lineCount
        )
        val bannerLayout = layoutResults.single()
        assertTrue(
            "A long message in the narrow banner must be ellipsized. " +
                "size=${bannerLayout.size}, constraints=${bannerLayout.layoutInput.constraints}, " +
                "maxLines=${bannerLayout.layoutInput.maxLines}, " +
                "softWrap=${bannerLayout.layoutInput.softWrap}, " +
                "overflow=${bannerLayout.layoutInput.overflow}, " +
                "didOverflowWidth=${bannerLayout.didOverflowWidth}, " +
                "lineEnd=${bannerLayout.getLineEnd(0, visibleEnd = true)}/${bannerLayout.layoutInput.text.length}, " +
                "ellipsized=${bannerLayout.isLineEllipsized(0)}",
            bannerLayout.isLineEllipsized(0)
        )
    }

    @Test
    fun notificationCenterShowsTheCompleteAlertMessageWithoutEllipsizing() {
        val fullMessage =
            "Fasten the driver's seat belt before continuing the journey. Stop in a safe place first, " +
                "then secure it correctly and check the latch before moving again."
        val event = NotificationEventEntity(
            eventType = "DANGEROUS_SEATBELT_WHILE_MOVING",
            title = "DANGEROUS_SEATBELT_WHILE_MOVING",
            severity = "CRITICAL",
            message = fullMessage,
            createdAtMs = 1_000L,
            status = "ACTIVE",
            isRead = false,
            targetRoute = "VEHICLE_DETAILS",
            targetEntityId = "seatbelt"
        )
        // Use English text for reliable Robolectric line-break metrics; Arabic content is
        // independently verified below using the actual localized notification strings.
        val settings = LauncherSettings(language = AppLanguage.EN)

        composeTestRule.setContent {
            val listState = rememberLazyListState()
            QuickCockpitTheme(settings = settings) {
                Box(modifier = Modifier.requiredSize(width = 320.dp, height = 420.dp)) {
                    NotificationCenterScreen(
                        events = listOf(event),
                        filter = NotificationFilter.ALL,
                        onFilterChange = {},
                        listState = listState,
                        anchorEventId = null,
                        anchorScrollOffset = 0,
                        onScrollAnchorChange = { _, _ -> },
                        settings = settings,
                        strings = LocalizedStrings.get(AppLanguage.EN),
                        onOpenEvent = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag(
            "notification_event_title_${event.id}",
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "Seat belt is unfastened while moving",
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeTestRule.onNodeWithTag(
            "notification_event_message_${event.id}",
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(fullMessage, useUnmergedTree = true).assertIsDisplayed()

        val layoutResults = mutableListOf<TextLayoutResult>()
        composeTestRule.onNodeWithTag(
            "notification_event_message_${event.id}",
            useUnmergedTree = true
        ).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { getLayout ->
            getLayout(layoutResults)
        }

        assertEquals("The full event message must expose one text layout.", 1, layoutResults.size)
        val messageLayout = layoutResults.single()
        assertTrue(
            "Notification details must wrap fully without ellipsis. " +
                "size=${messageLayout.size}, constraints=${messageLayout.layoutInput.constraints}, " +
                "maxLines=${messageLayout.layoutInput.maxLines}, " +
                "softWrap=${messageLayout.layoutInput.softWrap}, " +
                "overflow=${messageLayout.layoutInput.overflow}, " +
                "lineCount=${messageLayout.lineCount}, " +
                "lastLineEnd=${messageLayout.getLineEnd(messageLayout.lineCount - 1, visibleEnd = true)}/${messageLayout.layoutInput.text.length}, " +
                "didOverflowWidth=${messageLayout.didOverflowWidth}, " +
                "didOverflowHeight=${messageLayout.didOverflowHeight}, " +
                "lastLineEllipsized=${messageLayout.isLineEllipsized(messageLayout.lineCount - 1)}",
            messageLayout.lineCount > 1 &&
                !messageLayout.isLineEllipsized(messageLayout.lineCount - 1) &&
                messageLayout.getLineEnd(
                    messageLayout.lineCount - 1,
                    visibleEnd = true
                ) == fullMessage.length
        )


    }
    @Test
    fun notificationCenterPreservesCompleteArabicTitleAndMessage() {
        val arabicFullMessage =
            "اربط حزام الأمان فور توقفك في مكان آمن، وتأكد من تثبيته بصورة صحيحة قبل استئناف القيادة."
        val event = NotificationEventEntity(
            eventType = "DANGEROUS_SEATBELT_WHILE_MOVING",
            title = "DANGEROUS_SEATBELT_WHILE_MOVING",
            severity = "CRITICAL",
            message = arabicFullMessage,
            createdAtMs = 1_000L,
            status = "ACTIVE",
            isRead = false,
            targetRoute = "VEHICLE_DETAILS",
            targetEntityId = "seatbelt"
        )
        val settings = LauncherSettings(language = AppLanguage.AR)

        composeTestRule.setContent {
            val listState = rememberLazyListState()
            QuickCockpitTheme(settings = settings) {
                Box(modifier = Modifier.requiredSize(width = 320.dp, height = 420.dp)) {
                    NotificationCenterScreen(
                        events = listOf(event),
                        filter = NotificationFilter.ALL,
                        onFilterChange = {},
                        listState = listState,
                        anchorEventId = null,
                        anchorScrollOffset = 0,
                        onScrollAnchorChange = { _, _ -> },
                        settings = settings,
                        strings = LocalizedStrings.get(AppLanguage.AR),
                        onOpenEvent = {},
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        composeTestRule.onNodeWithText(
            "حزام السائق غير مربوط أثناء الحركة",
            useUnmergedTree = true
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            arabicFullMessage,
            useUnmergedTree = true
        ).assertIsDisplayed()
    }

    @Test
    fun explicitCardPaddingIsClampedToTheUltraCompactViewportBudget() {
        val settings = LauncherSettings(language = AppLanguage.AR)

        composeTestRule.setContent {
            QuickCockpitTheme(settings = settings) {
                CompositionLocalProvider(
                    LocalCockpitMetrics provides CockpitViewportMetrics(
                        widthDp = 400f,
                        heightDp = 300f
                    )
                ) {
                    Box(modifier = Modifier.size(width = 200.dp, height = 100.dp)) {
                        CockpitGlassCard(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = 12.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .testTag("card_content_marker")
                            )
                        }
                    }
                }
            }
        }

        val markerTopDp = with(composeTestRule.density) {
            composeTestRule.onNodeWithTag("card_content_marker")
                .fetchSemanticsNode().boundsInRoot.top / density
        }
        assertTrue(
            "A card with explicit 12dp padding must respect the 5dp ultra-compact budget; " +
                "measured top inset was $markerTopDp dp.",
            markerTopDp in 3f..6f
        )
    }

    @Test
    fun routeReceivesItsRealRemainingHeightAndSwitchesToUltraCompactSpacing() {
        val alertState = mutableStateOf(emptyList<ActiveAlert>())
        val settings = LauncherSettings(language = AppLanguage.AR)

        composeTestRule.setContent {
            QuickCockpitTheme(settings = settings) {
                Column(modifier = Modifier.requiredSize(width = 400.dp, height = 400.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                    )
                    VehicleAlertCenterHost(
                        activeAlerts = alertState.value,
                        vehicleState = VehicleState(),
                        settings = settings,
                        strings = LocalizedStrings.get(AppLanguage.AR),
                        onOpenNotificationCenter = {}
                    )
                    CockpitPageViewport(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("cockpit_page_viewport")
                    ) {
                        val pageMetrics = LocalCockpitMetrics.current
                        Column(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .height(42.dp)
                                    .fillMaxWidth()
                                    .testTag("fixed_control_height")
                            )
                            androidx.compose.material3.Text(
                                text = "${pageMetrics.heightDp}|${pageMetrics.sectionGap.value}|${pageMetrics.cardPadding.value}",
                                modifier = Modifier.testTag("page_viewport_metrics")
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        val initialMetrics = viewportMetricsText()
        val initialPageHeight = pageViewportHeightDp()
        val initialControlHeightPx = controlHeightPx()
        assertTrue("The test fixture must begin with more than 320dp of route height; measured $initialPageHeight dp.", initialPageHeight > 320f)
        assertEquals(6f, initialMetrics.second, 0.01f)
        assertEquals(8f, initialMetrics.third, 0.01f)

        composeTestRule.runOnUiThread {
            alertState.value = listOf(sampleAlert(AlertSeverity.CRITICAL))
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000L) {
            val bannerNodes = composeTestRule.onAllNodesWithTag("vehicle_alert_global_banner")
                .fetchSemanticsNodes()
            bannerNodes.isNotEmpty() && bannerNodes.first().boundsInRoot.height > 0f
        }
        composeTestRule.waitForIdle()

        val alertMetrics = viewportMetricsText()
        val alertPageHeight = pageViewportHeightDp()
        val alertControlHeightPx = controlHeightPx()
        assertTrue("The banner must consume only its own measured height.", alertPageHeight < initialPageHeight)
        assertEquals(alertPageHeight, alertMetrics.first, 1.2f)
        assertTrue("Short route viewport (${alertMetrics.first}dp) must use ultra-compact spacing; got ${alertMetrics.second}dp.", alertMetrics.second <= 3f)
        assertTrue("Short route viewport (${alertMetrics.first}dp) must use reduced card padding; got ${alertMetrics.third}dp.", alertMetrics.third <= 5f)
        assertTrue(
            "Fixed dp-based controls must shrink in physical size when the alert reduces the route height.",
            alertControlHeightPx < initialControlHeightPx
        )
    }

    private fun controlHeightPx(): Float =
        composeTestRule.onNodeWithTag("fixed_control_height")
            .fetchSemanticsNode().boundsInRoot.height

    private fun viewportMetricsText(): Triple<Float, Float, Float> {
        val value = composeTestRule.onNodeWithTag("page_viewport_metrics")
            .fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString("") { it.text }
        val parts = value.split("|")
        return Triple(parts[0].toFloat(), parts[1].toFloat(), parts[2].toFloat())
    }

    private fun pageViewportHeightDp(): Float {
        val heightPx = composeTestRule.onNodeWithTag("cockpit_page_viewport")
            .fetchSemanticsNode().boundsInRoot.height
        return heightPx / composeTestRule.density.density
    }

    private fun sampleAlert(severity: AlertSeverity) = ActiveAlert(
        id = "alert_layout_sample",
        type = AlertType.DANGEROUS_SEATBELT_WHILE_MOVING,
        severity = severity,
        titleKey = AlertType.DANGEROUS_SEATBELT_WHILE_MOVING.name,
        message = AlertType.DANGEROUS_SEATBELT_WHILE_MOVING.name,
        triggeredAtMs = 1_000L
    )
}
