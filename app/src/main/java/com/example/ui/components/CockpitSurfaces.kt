package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.TpmsState
import com.example.model.TpmsWheelState
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.LocalCockpitThemeSpec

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
    val isCompactWidth: Boolean get() = widthDp < 740f
    val isCompactHeadUnit: Boolean get() = isCompactHeight || isCompactWidth

    val outerPaddingH: Dp get() = if (isCompactHeadUnit) 6.dp else 10.dp
    val outerPaddingV: Dp get() = if (isCompactHeight) 4.dp else 8.dp
    val sectionGap: Dp get() = if (isCompactHeadUnit) 6.dp else 10.dp
    val cardPadding: Dp get() = if (isCompactHeadUnit) 8.dp else 12.dp
    val topBarHeight: Dp get() = if (isCompactHeight) 44.dp else 50.dp
    val navRailWidth: Dp get() = if (isCompactWidth) 54.dp else 64.dp
}

val LocalCockpitMetrics = staticCompositionLocalOf { CockpitViewportMetrics() }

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
    val isDark = bg.luminance() < 0.35f

    Box(modifier = modifier.background(bg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (profile) {
                CockpitDesignProfile.MIDNIGHT_LUXURY -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(primary.copy(alpha = if (isDark) 0.14f else 0.09f), Color.Transparent),
                            center = Offset(size.width * 0.16f, size.height * 0.12f),
                            radius = size.maxDimension * 0.62f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondary.copy(alpha = if (isDark) 0.08f else 0.045f), Color.Transparent),
                            center = Offset(size.width * 0.88f, size.height * 0.86f),
                            radius = size.maxDimension * 0.55f
                        )
                    )
                    val gridAlpha = if (isDark) 0.028f else 0.024f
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
                            colors = listOf(primary.copy(alpha = 0.065f), Color.Transparent, primary.copy(alpha = 0.035f))
                        )
                    )
                    // Slanted technical lanes are the sport signature; the lines stay outside content bounds.
                    for (index in 0..4) {
                        val x = size.width * (0.70f + index * 0.075f)
                        drawLine(
                            color = primary.copy(alpha = if (index == 0) 0.12f else 0.045f),
                            start = Offset(x, 0f),
                            end = Offset(x - size.height * 0.18f, size.height),
                            strokeWidth = if (index == 0) 1.7f else 0.8f
                        )
                    }
                }
                CockpitDesignProfile.CHAMPAGNE_TITANIUM -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(secondary.copy(alpha = if (isDark) 0.11f else 0.07f), Color.Transparent),
                            center = Offset(size.width * 0.52f, size.height * 0.02f),
                            radius = size.maxDimension * 0.76f
                        )
                    )
                    for (index in 1..5) {
                        val y = size.height * index / 6f
                        drawLine(
                            color = secondary.copy(alpha = if (isDark) 0.035f else 0.055f),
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
                                Color.White.copy(alpha = if (isDark) 0.035f else 0.32f),
                                primary.copy(alpha = if (isDark) 0.025f else 0.018f),
                                Color.Transparent
                            )
                        )
                    )
                    drawLine(
                        color = primary.copy(alpha = if (isDark) 0.06f else 0.045f),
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
    contentPadding: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val surface = MaterialTheme.colorScheme.surface
    val surfaceAlt = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outlineVariant
    val profile = LocalCockpitThemeSpec.current.designProfile
    val isDark = surface.luminance() < 0.35f

    val cardShape = shape ?: when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> RoundedCornerShape(18.dp)
        CockpitDesignProfile.OBSIDIAN_SPORT -> RoundedCornerShape(7.dp)
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> RoundedCornerShape(12.dp)
        CockpitDesignProfile.DAYLIGHT_SILVER -> RoundedCornerShape(10.dp)
    }
    val borderColor = when {
        highlighted && accentColor != null -> accentColor.copy(alpha = 0.78f)
        highlighted -> primary.copy(alpha = 0.70f)
        accentColor != null -> accentColor.copy(alpha = 0.40f)
        profile == CockpitDesignProfile.CHAMPAGNE_TITANIUM -> secondary.copy(alpha = 0.42f)
        profile == CockpitDesignProfile.OBSIDIAN_SPORT -> primary.copy(alpha = 0.36f)
        else -> outline.copy(alpha = if (isDark) 0.60f else 0.72f)
    }
    val topGlow = (accentColor ?: primary).copy(
        alpha = if (highlighted) 0.16f else when (profile) {
            CockpitDesignProfile.MIDNIGHT_LUXURY -> if (isDark) 0.055f else 0.035f
            CockpitDesignProfile.OBSIDIAN_SPORT -> 0.025f
            CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 0.045f
            CockpitDesignProfile.DAYLIGHT_SILVER -> 0.012f
        }
    )
    val cardBrush = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to surface.copy(alpha = if (isDark) 0.98f else 0.995f),
                0.56f to surface.copy(alpha = if (isDark) 0.94f else 0.985f),
                1.0f to surfaceAlt.copy(alpha = if (isDark) 0.58f else 0.34f)
            )
        )
        CockpitDesignProfile.OBSIDIAN_SPORT -> Brush.horizontalGradient(
            colors = listOf(surface, surfaceAlt.copy(alpha = 0.78f), surface)
        )
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> Brush.verticalGradient(
            colors = listOf(surface.copy(alpha = 0.99f), surfaceAlt.copy(alpha = 0.60f), surface)
        )
        CockpitDesignProfile.DAYLIGHT_SILVER -> Brush.verticalGradient(
            colors = listOf(surface, surface.copy(alpha = 0.985f), surfaceAlt.copy(alpha = 0.28f))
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
                                colors = listOf(Color.Transparent, Color.White.copy(alpha = if (isDark) 0.14f else 0.50f), Color.Transparent)
                            ),
                            start = Offset(16f, 1.5f),
                            end = Offset(size.width - 16f, 1.5f),
                            strokeWidth = 1.5f
                        )
                    }
                    CockpitDesignProfile.OBSIDIAN_SPORT -> {
                        drawLine(
                            color = primary.copy(alpha = if (highlighted) 0.8f else 0.48f),
                            start = Offset(0f, 12f),
                            end = Offset(size.width * 0.20f, 12f),
                            strokeWidth = 3f
                        )
                        drawLine(
                            color = secondary.copy(alpha = 0.22f),
                            start = Offset(size.width * 0.78f, size.height - 1f),
                            end = Offset(size.width - 8f, size.height - 1f),
                            strokeWidth = 1.2f
                        )
                    }
                    CockpitDesignProfile.CHAMPAGNE_TITANIUM -> {
                        drawLine(
                            color = secondary.copy(alpha = 0.32f),
                            start = Offset(12f, 1f),
                            end = Offset(size.width - 12f, 1f),
                            strokeWidth = 1.2f
                        )
                        drawLine(
                            color = primary.copy(alpha = 0.16f),
                            start = Offset(16f, size.height - 1f),
                            end = Offset(size.width - 16f, size.height - 1f),
                            strokeWidth = 1f
                        )
                    }
                    CockpitDesignProfile.DAYLIGHT_SILVER -> {
                        drawLine(
                            color = outline.copy(alpha = if (isDark) 0.16f else 0.30f),
                            start = Offset(10f, size.height - 1f),
                            end = Offset(size.width - 10f, size.height - 1f),
                            strokeWidth = 1f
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
                        color = glow.copy(alpha = 0.56f),
                        start = Offset(1.5f, 14f),
                        end = Offset(1.5f, size.height - 14f),
                        strokeWidth = 1.8f
                    )
                }
            }
            .border(1.dp, borderColor, cardShape)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun CockpitSectionHeader(
    title: String,
    badge: String? = null,
    badgeColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val profile = LocalCockpitThemeSpec.current.designProfile
    val markerWidth = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> 3.dp
        CockpitDesignProfile.OBSIDIAN_SPORT -> 5.dp
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 2.dp
        CockpitDesignProfile.DAYLIGHT_SILVER -> 2.dp
    }
    val markerHeight = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> 14.dp
        CockpitDesignProfile.OBSIDIAN_SPORT -> 10.dp
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 18.dp
        CockpitDesignProfile.DAYLIGHT_SILVER -> 16.dp
    }
    val markerShape = if (profile == CockpitDesignProfile.OBSIDIAN_SPORT) {
        RoundedCornerShape(1.dp)
    } else {
        RoundedCornerShape(2.dp)
    }
    val badgeShape = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> RoundedCornerShape(8.dp)
        CockpitDesignProfile.OBSIDIAN_SPORT -> RoundedCornerShape(3.dp)
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> RoundedCornerShape(6.dp)
        CockpitDesignProfile.DAYLIGHT_SILVER -> RoundedCornerShape(5.dp)
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(markerWidth)
                    .height(markerHeight)
                    .clip(markerShape)
                    .background(badgeColor)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (profile == CockpitDesignProfile.CHAMPAGNE_TITANIUM) FontWeight.SemiBold else FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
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
                    .background(badgeColor.copy(alpha = 0.14f))
                    .border(1.dp, badgeColor.copy(alpha = 0.35f), badgeShape)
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
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val primary = MaterialTheme.colorScheme.primary
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(shape)
            .background(
                if (selected) primary.copy(alpha = 0.20f)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
            )
            .border(
                width = 1.dp,
                color = if (selected) primary.copy(alpha = 0.82f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CockpitStatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: (@Composable () -> Unit)? = null
) {
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.42f), shape)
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
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
