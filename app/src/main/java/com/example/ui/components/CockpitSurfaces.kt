package com.example.ui.components

import com.example.ui.touch.touchFeedbackClickable
import com.example.ui.touch.touchFeedbackSelectable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.alpha
import com.example.model.TpmsState
import com.example.model.TpmsWheelState
import com.example.ui.theme.CockpitCardGradientAxis
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.LocalCockpitDesignTokens
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.theme.cockpitInlineSeparatorColor

/**
 * Container-measured viewport class so layouts adapt cleanly between tight
 * 952x600 hdpi head units (~634x400 dp) and wider mdpi / tablet displays.
 */
@Immutable
data class CockpitViewportMetrics(
    val widthDp: Float = 952f,
    val heightDp: Float = 600f
) {
    val isCompactHeight: Boolean get() = heightDp < 460f
    val isUltraCompactHeight: Boolean get() = heightDp < 320f

    // CockpitPageViewport uses this factor for geometry while compensating fontScale,
    // so descendants retain a host-scale reference for physical layout thresholds.
    val compactLayoutScale: Float get() = (heightDp / 340f).coerceIn(0.88f, 1f)

    val isCompactWidth: Boolean get() = widthDp < 740f
    val isCompactHeadUnit: Boolean get() = isCompactHeight || isCompactWidth

    val outerPaddingH: Dp get() = if (isCompactHeadUnit) 6.dp else 10.dp
    val outerPaddingV: Dp get() = when {
        isUltraCompactHeight -> 3.dp
        isCompactHeight -> 4.dp
        else -> 8.dp
    }
    val sectionGap: Dp get() = when {
        isUltraCompactHeight -> 3.dp
        isCompactHeadUnit -> 6.dp
        else -> 10.dp
    }
    val cardPadding: Dp get() = when {
        isUltraCompactHeight -> 5.dp
        isCompactHeadUnit -> 8.dp
        else -> 10.dp
    }
    val topBarHeight: Dp get() = if (isCompactHeight) 44.dp else 50.dp
    val navRailWidth: Dp get() = when {
        isUltraCompactHeight -> 48.dp
        isCompactHeadUnit -> 54.dp
        else -> 64.dp
    }
}

val LocalCockpitMetrics = staticCompositionLocalOf { CockpitViewportMetrics() }

/**
 * Returns the pre-IME height used only for responsive geometry calculations.
 *
 * With adjustResize, the actual Compose constraints shrink when the keyboard opens.
 * Adding the IME bottom inset back here keeps density, breakpoints and fixed chrome
 * stable while the real constraints remain reduced so weighted content fits above
 * the keyboard. WindowInsets.ime reports on API 23+ when adjustResize and edge-to-edge
 * are configured; animation synchronization is available on API 30+.
 *
 * [imeBottomInsetOverride] is an explicit test seam for deterministic viewport
 * contraction tests. Production callers should leave it null.
 */
@Composable
fun cockpitViewportReferenceHeight(
    availableHeight: Dp,
    imeBottomInsetOverride: Dp? = null
): Dp {
    val imeBottomInset = imeBottomInsetOverride ?: with(LocalDensity.current) {
        WindowInsets.ime.getBottom(this).toDp()
    }
    return resolveImeStableViewportHeightDp(
        availableHeightDp = availableHeight.value,
        imeBottomInsetDp = imeBottomInset.value
    ).dp
}

internal fun resolveImeStableViewportHeightDp(
    availableHeightDp: Float,
    imeBottomInsetDp: Float
): Float = availableHeightDp + imeBottomInsetDp.coerceAtLeast(0f)

/**
 * Resolves the Activity-level keyboard inset for the Phone route.
 *
 * On older Android versions the reported IME inset can be approximate. When
 * adjustResize changes the Activity content height, that measured root delta is
 * the authoritative amount removed from the usable viewport. Do not derive this
 * value from the route viewport: the global vehicle-alert banner intentionally
 * reduces that child viewport and must remain independent of keyboard geometry.
 */
internal fun resolveEffectiveImeBottomInsetDp(
    currentRootHeightDp: Float,
    preImeRootHeightDp: Float?,
    reportedImeBottomInsetDp: Float
): Float {
    val reportedInset = reportedImeBottomInsetDp.coerceAtLeast(0f)
    val rootResizeDelta = preImeRootHeightDp
        ?.let { (it - currentRootHeightDp).coerceAtLeast(0f) }
        ?: 0f
    return if (rootResizeDelta > 1f) rootResizeDelta else reportedInset
}

/**
 * Provides a route with metrics measured from its actual remaining viewport.
 * A nested route viewport may override only the width metric with the measured
 * full-shell width; its height always comes from this viewport's real constraints.
 */
@Composable
fun CockpitPageViewport(
    modifier: Modifier = Modifier,
    minimumLayoutScale: Float = 0.88f,
    widthMetricsOverrideDp: Float? = null,
    preserveLayoutMetricsDuringIme: Boolean = false,
    imeBottomInsetOverride: Dp? = null,
    content: @Composable BoxScope.() -> Unit
) {
    BoxWithConstraints(modifier) {
        // Keep the measured constraints untouched, but exclude the IME from the
        // responsive reference height when the active route is an IME-sensitive form.
        val referenceHeight = if (preserveLayoutMetricsDuringIme) {
            cockpitViewportReferenceHeight(maxHeight, imeBottomInsetOverride)
        } else {
            maxHeight
        }
        // Capture the real remaining viewport using the host density before
        // applying any compression to descendant dp-based geometry.
        val pageMetrics = remember(maxWidth, referenceHeight, widthMetricsOverrideDp) {
            CockpitViewportMetrics(
                widthDp = widthMetricsOverrideDp ?: maxWidth.value,
                heightDp = referenceHeight.value
            )
        }
        // Scale geometry continuously as the alert/top-bar stack consumes height.
        // Counter-scale fontScale so sp text remains the same physical size.
        val compactLayoutScale = remember(pageMetrics.heightDp, minimumLayoutScale) {
            pageMetrics.compactLayoutScale.coerceAtLeast(minimumLayoutScale.coerceIn(0.88f, 1f))
        }
        val hostDensity = LocalDensity.current
        val routeDensity = remember(hostDensity, compactLayoutScale) {
            Density(
                density = hostDensity.density * compactLayoutScale,
                fontScale = hostDensity.fontScale / compactLayoutScale
            )
        }
        CompositionLocalProvider(
            LocalCockpitMetrics provides pageMetrics,
            LocalDensity provides routeDensity
        ) {
            Box(modifier = Modifier.fillMaxSize(), content = content)
        }
    }
}

/**
 * True ONLY when at least one tire reports a low/high pressure alert, leak, sensor fault,
 * or low battery. Used to keep dashboard home themes completely free of TPMS clutter unless needed.
 */
fun TpmsState.hasLowOrAlertTire(): Boolean {
    return wheels.any { w -> w.isAlertingOnDashboard() }
}

fun TpmsWheelState.isAlertingOnDashboard(): Boolean {
    val hasPressureReading = isReady || isCached
    if (!hasPressureReading) return false
    val lowBarThreshold = pressureBar != null && pressureBar < 1.90
    val abnormalStatus = pressureStatus in 1..4
    return hasWarning || lowBarThreshold || abnormalStatus || airLeakError || sensorError || lowBattery
}

@Composable
fun CockpitAmbientBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val profile = LocalCockpitThemeSpec.current.designProfile
    val tokens = LocalCockpitDesignTokens.current
    val isDark = bg.luminance() < 0.35f

    Box(modifier = modifier.background(bg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (profile) {
                CockpitDesignProfile.MIDNIGHT_LUXURY -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(primary.copy(alpha = if (isDark) tokens.backdropPrimaryGlowAlphaDark else tokens.backdropPrimaryGlowAlphaLight), Color.Transparent),
                            center = Offset(size.width * 0.16f, size.height * 0.12f),
                            radius = size.maxDimension * 0.62f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondary.copy(alpha = if (isDark) tokens.backdropSecondaryGlowAlphaDark else tokens.backdropSecondaryGlowAlphaLight), Color.Transparent),
                            center = Offset(size.width * 0.88f, size.height * 0.86f),
                            radius = size.maxDimension * 0.55f
                        )
                    )
                    val gridAlpha = if (isDark) tokens.backdropGridAlphaDark else tokens.backdropGridAlphaLight
                    val stepX = size.width / 12f
                    val stepY = size.height / 8f
                    for (index in 1..11) {
                        val x = stepX * index
                        drawLine(primary.copy(alpha = gridAlpha), Offset(x, 0f), Offset(x, size.height), 0.7f)
                    }
                    for (index in 1..7) {
                        val y = stepY * index
                        drawLine(secondary.copy(alpha = gridAlpha * 0.75f), Offset(0f, y), Offset(size.width, y), 0.7f)
                    }
                }
                CockpitDesignProfile.OBSIDIAN_SPORT -> {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(primary.copy(alpha = tokens.backdropSportBandStartAlpha), Color.Transparent, primary.copy(alpha = tokens.backdropSportBandEndAlpha))
                        )
                    )
                    // Slanted technical lanes are the sport signature; the lines stay outside content bounds.
                    for (index in 0..4) {
                        val x = size.width * (0.70f + index * 0.075f)
                        drawLine(
                            color = primary.copy(alpha = if (index == 0) tokens.backdropSportMainLaneAlpha else tokens.backdropSportSecondaryLaneAlpha),
                            start = Offset(x, 0f),
                            end = Offset(x - size.height * 0.18f, size.height),
                            strokeWidth = if (index == 0) 1.7f else 0.8f
                        )
                    }
                }
                CockpitDesignProfile.CHAMPAGNE_TITANIUM -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondary.copy(alpha = if (isDark) tokens.backdropChampagneGlowAlphaDark else tokens.backdropChampagneGlowAlphaLight), Color.Transparent),
                            center = Offset(size.width * 0.52f, size.height * 0.02f),
                            radius = size.maxDimension * 0.76f
                        )
                    )
                    for (index in 1..5) {
                        val y = size.height * index / 6f
                        drawLine(
                            color = secondary.copy(alpha = if (isDark) tokens.backdropChampagneLineAlphaDark else tokens.backdropChampagneLineAlphaLight),
                            start = Offset(size.width * 0.08f, y),
                            end = Offset(size.width * 0.92f, y),
                            strokeWidth = 0.8f
                        )
                    }
                }
                CockpitDesignProfile.DAYLIGHT_SILVER -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) tokens.backdropSilverWhiteAlphaDark else tokens.backdropSilverWhiteAlphaLight),
                                primary.copy(alpha = if (isDark) tokens.backdropSilverPrimaryAlphaDark else tokens.backdropSilverPrimaryAlphaLight),
                                Color.Transparent
                            )
                        )
                    )
                    drawLine(
                        color = primary.copy(alpha = if (isDark) tokens.backdropSilverBaselineAlphaDark else tokens.backdropSilverBaselineAlphaLight),
                        start = Offset(0f, size.height * 0.94f),
                        end = Offset(size.width, size.height * 0.94f),
                        strokeWidth = 1f
                    )
                }
            }
        }
        content()
    }
}

@Composable
fun CockpitGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    accentColor: Color? = null,
    highlighted: Boolean = false,
    contentPadding: Dp = LocalCockpitMetrics.current.cardPadding,
    applyProfileMinimumContentPadding: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val surface = MaterialTheme.colorScheme.surface
    val surfaceAlt = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outlineVariant
    val profile = LocalCockpitThemeSpec.current.designProfile
    val isDark = surface.luminance() < 0.35f

    val tokens = LocalCockpitDesignTokens.current
    val viewportMetrics = LocalCockpitMetrics.current

    // Explicit per-screen card padding used to bypass the shared compact viewport
    // metrics. Once a global alert banner reduces the usable route height, clamp
    // every card (including cards with an explicit padding argument) to the
    // ultra-compact budget. Preserve smaller intentional values such as 0.dp.
    val viewportContentPadding = if (viewportMetrics.isUltraCompactHeight) {
        minOf(contentPadding, viewportMetrics.cardPadding)
    } else {
        contentPadding
    }
    val minimumProfilePadding = if (viewportMetrics.isUltraCompactHeight) 4.dp else 6.dp
    val effectiveContentPadding = if (
        applyProfileMinimumContentPadding && profile == CockpitDesignProfile.MIDNIGHT_LUXURY
    ) {
        maxOf(viewportContentPadding, minimumProfilePadding)
    } else viewportContentPadding
    val cardShape = shape ?: RoundedCornerShape(tokens.shapeMedium)
    val borderColor = when {
        highlighted && accentColor != null -> accentColor.copy(alpha = tokens.cardHighlightBorderAlpha)
        highlighted -> primary.copy(alpha = tokens.cardHighlightBorderAlpha)
        accentColor != null -> accentColor.copy(alpha = tokens.cardAccentBorderAlpha)
        profile == CockpitDesignProfile.CHAMPAGNE_TITANIUM -> secondary.copy(alpha = tokens.cardAccentBorderAlpha)
        profile == CockpitDesignProfile.OBSIDIAN_SPORT -> primary.copy(alpha = tokens.cardAccentBorderAlpha)
        else -> outline.copy(alpha = if (isDark) tokens.cardBorderAlphaDark else tokens.cardBorderAlphaLight)
    }
    val topGlow = (accentColor ?: primary).copy(
        alpha = if (highlighted) tokens.cardHighlightGlowAlpha
        else if (isDark) tokens.cardGlowAlphaDark else tokens.cardGlowAlphaLight
    )
    val gradientMiddle = if (tokens.cardGradientMiddleUsesSurfaceVariant) surfaceAlt else surface
    val gradientEnd = if (tokens.cardGradientEndUsesSurfaceVariant) surfaceAlt else surface
    val cardBrush = when (tokens.cardGradientAxis) {
        CockpitCardGradientAxis.HORIZONTAL -> Brush.horizontalGradient(
            colors = listOf(surface, surfaceAlt.copy(alpha = tokens.cardHorizontalMiddleAlpha), surface)
        )
        CockpitCardGradientAxis.VERTICAL -> Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to surface.copy(
                    alpha = if (isDark) tokens.cardGradientStartAlphaDark else tokens.cardGradientStartAlphaLight
                ),
                tokens.cardGradientMiddleStop to gradientMiddle.copy(
                    alpha = if (isDark) tokens.cardGradientMiddleAlphaDark else tokens.cardGradientMiddleAlphaLight
                ),
                1.0f to gradientEnd.copy(
                    alpha = if (isDark) tokens.cardGradientEndAlphaDark else tokens.cardGradientEndAlphaLight
                )
            )
        )
    }

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(cardBrush)
            .drawBehind {
                when (profile) {
                    CockpitDesignProfile.MIDNIGHT_LUXURY -> {
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = if (isDark) tokens.cardTopSheenAlphaDark else tokens.cardTopSheenAlphaLight), Color.Transparent)
                            ),
                            start = Offset(tokens.cardSheenInset.toPx(), tokens.cardSheenTopOffset.toPx()),
                            end = Offset(size.width - tokens.cardSheenInset.toPx(), tokens.cardSheenTopOffset.toPx()),
                            strokeWidth = tokens.cardSheenStroke.toPx()
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, secondary.copy(alpha = if (isDark) tokens.cardBottomLineAlphaDark else tokens.cardBottomLineAlphaLight), Color.Transparent)
                            ),
                            start = Offset(tokens.cardBottomLineInset.toPx(), size.height - tokens.cardBottomLineOffset.toPx()),
                            end = Offset(size.width - tokens.cardBottomLineInset.toPx(), size.height - tokens.cardBottomLineOffset.toPx()),
                            strokeWidth = tokens.cardBottomLineStroke.toPx()
                        )
                    }
                    CockpitDesignProfile.OBSIDIAN_SPORT -> {
                        drawLine(
                            color = primary.copy(alpha = if (highlighted) tokens.cardHighlightBorderAlpha else 0.48f),
                            start = Offset(0f, tokens.cardAccentStripeTopOffset.toPx()),
                            end = Offset(size.width * tokens.cardAccentStripeLength, tokens.cardAccentStripeTopOffset.toPx()),
                            strokeWidth = tokens.cardAccentStripeStroke.toPx()
                        )
                        drawLine(
                            color = secondary.copy(alpha = tokens.cardAccentSecondaryStripeAlpha),
                            start = Offset(size.width * tokens.cardSecondaryStripeStartFraction, size.height - tokens.cardSecondaryStripeBottomOffset.toPx()),
                            end = Offset(size.width - tokens.cardSecondaryStripeEndInset.toPx(), size.height - tokens.cardSecondaryStripeBottomOffset.toPx()),
                            strokeWidth = tokens.cardSecondaryStripeStroke.toPx()
                        )
                    }
                    CockpitDesignProfile.CHAMPAGNE_TITANIUM -> {
                        drawLine(
                            color = secondary.copy(alpha = if (isDark) tokens.cardTopSheenAlphaDark else tokens.cardTopSheenAlphaLight),
                            start = Offset(tokens.cardSheenInset.toPx(), tokens.cardSheenTopOffset.toPx()),
                            end = Offset(size.width - tokens.cardSheenInset.toPx(), tokens.cardSheenTopOffset.toPx()),
                            strokeWidth = tokens.cardSheenStroke.toPx()
                        )
                        drawLine(
                            color = primary.copy(alpha = tokens.cardBottomLineAlphaDark),
                            start = Offset(tokens.cardBottomLineInset.toPx(), size.height - tokens.cardBottomLineOffset.toPx()),
                            end = Offset(size.width - tokens.cardBottomLineInset.toPx(), size.height - tokens.cardBottomLineOffset.toPx()),
                            strokeWidth = tokens.cardBottomLineStroke.toPx()
                        )
                    }
                    CockpitDesignProfile.DAYLIGHT_SILVER -> {
                        drawLine(
                            color = outline.copy(alpha = if (isDark) tokens.cardBottomLineAlphaDark else tokens.cardBottomLineAlphaLight),
                            start = Offset(tokens.cardBottomLineInset.toPx(), size.height - tokens.cardBottomLineOffset.toPx()),
                            end = Offset(size.width - tokens.cardBottomLineInset.toPx(), size.height - tokens.cardBottomLineOffset.toPx()),
                            strokeWidth = tokens.cardBottomLineStroke.toPx()
                        )
                    }
                }
                if (highlighted || accentColor != null) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(topGlow, Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.48f
                        )
                    )
                }
                if (highlighted) {
                    val glow = accentColor ?: primary
                    drawLine(
                        color = glow.copy(alpha = tokens.cardHighlightStripeAlpha),
                        start = Offset(tokens.cardHighlightStripeStartInset.toPx(), tokens.cardHighlightStripeVerticalInset.toPx()),
                        end = Offset(tokens.cardHighlightStripeStartInset.toPx(), size.height - tokens.cardHighlightStripeVerticalInset.toPx()),
                        strokeWidth = tokens.cardHighlightStripeStroke.toPx()
                    )
                }
            }
            .border(tokens.cardBorderWidth, borderColor, cardShape)
            .padding(effectiveContentPadding),
        content = content
    )
}

@Composable
fun CockpitSectionHeader(
    title: String,
    badge: String? = null,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    titleColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val tokens = LocalCockpitDesignTokens.current
    val markerShape = RoundedCornerShape(tokens.sectionMarkerRadius)
    val badgeShape = RoundedCornerShape(tokens.headerBadgeRadius)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tokens.sectionHeaderGap),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(tokens.sectionMarkerWidth)
                    .height(tokens.sectionMarkerHeight)
                    .clip(markerShape)
                    .background(badgeColor)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = MaterialTheme.typography.titleMedium.fontWeight ?: FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (!badge.isNullOrBlank()) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = badgeColor,
                maxLines = 1,
                modifier = Modifier
                    .clip(badgeShape)
                    .background(badgeColor.copy(alpha = tokens.headerBadgeFillAlpha))
                    .border(tokens.cardBorderWidth, badgeColor.copy(alpha = tokens.headerBadgeBorderAlpha), badgeShape)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun CockpitSegmentedTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    compact: Boolean = false,
    expanded: Boolean = false,
    expandedHeight: Dp = 60.dp,
    expandedHorizontalPadding: Dp = 14.dp,
    expandedSpacing: Dp = 7.dp,
    verticalLayout: Boolean = false,
    expandedTextStyle: TextStyle? = null,
    compactTextStyle: TextStyle? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    val tokens = LocalCockpitDesignTokens.current
    val shape = RoundedCornerShape(tokens.controlCornerRadius)
    val containerHeight = when {
        expanded -> expandedHeight
        compact -> minOf(tokens.controlHeight, 35.dp)
        else -> tokens.controlHeight
    }
    val horizontalPad = when {
        expanded -> expandedHorizontalPadding
        compact -> 8.dp
        else -> tokens.controlHorizontalPadding
    }
    val resolvedTextStyle = when {
        expanded -> expandedTextStyle ?: MaterialTheme.typography.titleMedium
        compact -> compactTextStyle ?: MaterialTheme.typography.labelMedium
        else -> MaterialTheme.typography.labelLarge
    }
    val contentColor = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant
    val containerModifier = modifier
        .height(containerHeight)
        .clip(shape)
        .background(
            if (selected) primary.copy(alpha = tokens.controlSelectedFillAlpha)
            else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tokens.controlIdleFillAlpha)
        )
        .border(
            width = if (selected) 1.25.dp else tokens.cardBorderWidth,
            color = if (selected) primary.copy(alpha = tokens.controlSelectedBorderAlpha)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.controlIdleBorderAlpha),
            shape = shape
        )
        .touchFeedbackClickable(onClick = onClick)

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        if (verticalLayout) {
            Column(
                modifier = containerModifier.padding(horizontal = horizontalPad, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(expandedSpacing, Alignment.CenterVertically)
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                } else if (selected) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(primary)
                    )
                }
                Text(
                    text = label,
                    style = resolvedTextStyle,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Row(
                modifier = containerModifier.padding(horizontal = horizontalPad),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    space = if (expanded) expandedSpacing else if (compact) 4.dp else 6.dp,
                    alignment = Alignment.CenterHorizontally
                )
            ) {
                if (leadingIcon != null) {
                    leadingIcon()
                } else if (selected) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(primary)
                    )
                }
                Text(
                    text = label,
                    style = resolvedTextStyle,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = contentColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Unified primary cockpit action button aligned with [CockpitSegmentedTab] corner geometry,
 * vertical centering, and head-unit clarity.
 */
@Composable
fun CockpitPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    contentPadding: PaddingValues? = null,
    textStyle: TextStyle? = null
) {
    val tokens = LocalCockpitDesignTokens.current
    val shape = RoundedCornerShape(tokens.controlCornerRadius)
    val bg = if (enabled) accentColor else accentColor.copy(alpha = 0.36f)
    val fg = if (enabled) contentColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
    val resolvedPadding = contentPadding ?: PaddingValues(horizontal = tokens.controlHorizontalPadding, vertical = 4.dp)

    Row(
        modifier = modifier
            .defaultMinSize(minHeight = tokens.controlHeight)
            .clip(shape)
            .background(bg)
            .border(
                width = 1.dp,
                color = if (enabled) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = shape
            )
            .touchFeedbackClickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(resolvedPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = text,
            style = textStyle ?: MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = fg,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Unified secondary cockpit button matching the control radius, border rim, and surface
 * depth of [CockpitSegmentedTab] across every screen.
 */
@Composable
fun CockpitSecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable RowScope.() -> Unit
) {
    val tokens = LocalCockpitDesignTokens.current
    val shape = RoundedCornerShape(tokens.controlCornerRadius)
    val bg = when {
        highlighted -> accentColor.copy(alpha = tokens.controlSelectedFillAlpha)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tokens.controlIdleFillAlpha)
    }
    val border = when {
        highlighted -> accentColor.copy(alpha = tokens.controlSelectedBorderAlpha)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.controlIdleBorderAlpha.coerceAtLeast(0.64f))
    }
    val resolvedFg = contentColor ?: if (highlighted) accentColor else MaterialTheme.colorScheme.onSurface
    val resolvedPadding = contentPadding ?: PaddingValues(horizontal = tokens.controlHorizontalPadding, vertical = 4.dp)

    CompositionLocalProvider(LocalContentColor provides resolvedFg) {
        Row(
            modifier = modifier
                .defaultMinSize(minHeight = tokens.controlHeight)
                .clip(shape)
                .background(bg)
                .border(if (highlighted) 1.25.dp else tokens.cardBorderWidth, border, shape)
                .alpha(if (enabled) 1f else 0.48f)
                .touchFeedbackClickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(resolvedPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            content = content
        )
    }
}

/**
 * Unified filter/toggle chip replacing default M3 FilterChips so every selectable pill across
 * Media Hub, Phone, Vehicle Details, and TPMS History shares identical geometry & borders.
 */
@Composable
fun CockpitFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    leadingIcon: (@Composable () -> Unit)? = null,
    labelStyle: TextStyle? = null
) {
    val tokens = LocalCockpitDesignTokens.current
    val shape = RoundedCornerShape(tokens.controlCornerRadius)
    val targetHeight = if (compact) minOf(tokens.controlHeight, 34.dp) else tokens.controlHeight
    val bg = if (selected) {
        accentColor.copy(alpha = tokens.controlSelectedFillAlpha)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = tokens.controlIdleFillAlpha)
    }
    val border = if (selected) {
        accentColor.copy(alpha = tokens.controlSelectedBorderAlpha)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.controlIdleBorderAlpha)
    }
    val fg = if (selected) accentColor else MaterialTheme.colorScheme.onSurface

    CompositionLocalProvider(LocalContentColor provides fg) {
        Row(
            modifier = modifier
                .defaultMinSize(minHeight = targetHeight)
                .clip(shape)
                .background(bg)
                .border(if (selected) 1.25.dp else tokens.cardBorderWidth, border, shape)
                .touchFeedbackSelectable(selected = selected, onClick = onClick, role = Role.Tab)
                .padding(horizontal = if (compact) 9.dp else 11.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
        ) {
            if (leadingIcon != null) {
                leadingIcon()
            }
            Text(
                text = label,
                style = labelStyle ?: MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = fg,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


/** Profile-aware icon well for shared navigation, status and action glyphs. */
@Composable
fun CockpitIconContainer(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    containerSize: Dp? = null,
    contentPadding: Dp = 5.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalCockpitDesignTokens.current
    val primary = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(tokens.iconContainerRadius)
    Box(
        modifier = modifier
            .size(containerSize ?: tokens.iconContainerSize)
            .clip(shape)
            .background(primary.copy(alpha = if (highlighted) tokens.metricAccentAlpha else tokens.iconContainerFillAlpha))
            .border(
                tokens.cardBorderWidth,
                primary.copy(alpha = if (highlighted) tokens.cardHighlightBorderAlpha else tokens.iconContainerBorderAlpha),
                shape
            )
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** Consistent metric tile shell; the metric content remains owned by each screen. */
@Composable
fun CockpitMetricSurface(
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    contentPadding: Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val tokens = LocalCockpitDesignTokens.current
    val profile = LocalCockpitThemeSpec.current.designProfile
    val effectiveContentPadding = if (profile == CockpitDesignProfile.MIDNIGHT_LUXURY) {
        maxOf(contentPadding, tokens.metricPanelContentInset)
    } else contentPadding
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    val outline = MaterialTheme.colorScheme.outlineVariant
    val accent = accentColor ?: MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(tokens.metricPanelRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(surface.copy(alpha = tokens.metricPanelFillAlpha))
            .border(
                tokens.cardBorderWidth,
                outline.copy(alpha = tokens.metricPanelBorderAlpha),
                shape
            )
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = tokens.metricAccentAlpha),
                            Color.Transparent
                        )
                    )
                )
            }
            .padding(effectiveContentPadding),
        content = content
    )
}

/** Separator used by shared panels so profile contrast is controlled centrally. */
@Composable
fun CockpitSeparator(modifier: Modifier = Modifier) {
    val tokens = LocalCockpitDesignTokens.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(tokens.separatorThickness)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = tokens.separatorAlpha))
    )
}

/**
 * A compact visual divider between independent metadata values.
 *
 * The divider uses the active design profile's separator tokens, so it remains
 * consistent across all Cockpit themes without changing the displayed data.
 */
@Composable
fun CockpitInlineSeparator(
    modifier: Modifier = Modifier,
    height: Dp = 12.dp,
    testTag: String? = null,
    color: Color? = null
) {
    val tokens = LocalCockpitDesignTokens.current
    val themeSpec = LocalCockpitThemeSpec.current
    val separatorColor = color ?: cockpitInlineSeparatorColor(
        colorScheme = MaterialTheme.colorScheme,
        isDaylight = themeSpec.isDaylight,
        tokens = tokens
    )
    Box(
        modifier = modifier
            .width(tokens.inlineSeparatorThickness)
            .height(height)
            .background(separatorColor)
            .then(testTag?.let { Modifier.testTag(it) } ?: Modifier)
    )
}

/**
 * Displays independent, short metadata values in one measured row.
 *
 * Every value remains an ordinary Text node; separators are decorative and
 * excluded from accessibility text. Long values ellipsize within their share
 * of the available width instead of pushing sibling content off-screen.
 */
@Composable
fun CockpitInlineDataRow(
    items: List<String>,
    modifier: Modifier = Modifier,
    semanticsTag: String? = null,
    style: TextStyle = MaterialTheme.typography.labelSmall,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontWeight: FontWeight? = null,
    maxLines: Int = 1,
    textAlign: TextAlign = TextAlign.Start,
    separatorHeight: Dp = 12.dp,
    itemGap: Dp = 6.dp,
    separatorTestTag: String? = null
) {
    if (items.none { it.isNotBlank() }) return

    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {
            semanticsTag?.let { testTag = it }
        }.then(modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(itemGap)
    ) {
        var renderedCount = 0
        items.forEach { item ->
            if (item.isNotBlank()) {
                if (renderedCount > 0) {
                    CockpitInlineSeparator(
                        height = separatorHeight,
                        testTag = separatorTestTag
                    )
                }
                Text(
                    text = item,
                    modifier = Modifier.weight(1f, fill = false),
                    style = style,
                    color = color,
                    fontWeight = fontWeight,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = maxLines > 1,
                    textAlign = textAlign
                )
                renderedCount++
            }
        }
    }
}

@Composable
fun CockpitStatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null,
    labelTestTag: String? = null
) {
    val tokens = LocalCockpitDesignTokens.current
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = tokens.statusPillFillAlpha))
            .border(tokens.cardBorderWidth, color.copy(alpha = tokens.statusPillBorderAlpha), shape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            icon()
        } else {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Text(
            text = label,
            modifier = labelTestTag?.let { Modifier.testTag(it) } ?: Modifier,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}