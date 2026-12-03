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
    val isDark = bg.luminance() < 0.35f

    Box(modifier = modifier.background(bg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val primaryAlpha = if (isDark) 0.14f else 0.08f
            val secondaryAlpha = if (isDark) 0.08f else 0.05f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = primaryAlpha), Color.Transparent),
                    center = Offset(size.width * 0.16f, size.height * 0.12f),
                    radius = size.maxDimension * 0.62f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(secondary.copy(alpha = secondaryAlpha), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.86f),
                    radius = size.maxDimension * 0.55f
                )
            )

            // A restrained instrument-panel grid adds depth without consuming layout space.
            val gridAlpha = if (isDark) 0.028f else 0.035f
            val stepX = size.width / 12f
            val stepY = size.height / 8f
            for (index in 1..11) {
                val x = stepX * index
                drawLine(
                    color = primary.copy(alpha = gridAlpha),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 0.7f
                )
            }
            for (index in 1..7) {
                val y = stepY * index
                drawLine(
                    color = secondary.copy(alpha = gridAlpha * 0.75f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 0.7f
                )
            }
        }
        content()
    }
}

@Composable
fun CockpitGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    accentColor: Color? = null,
    highlighted: Boolean = false,
    contentPadding: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val surface = MaterialTheme.colorScheme.surface
    val surfaceAlt = MaterialTheme.colorScheme.surfaceVariant
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outlineVariant
    val isDark = surface.luminance() < 0.35f

    val borderColor = when {
        highlighted && accentColor != null -> accentColor.copy(alpha = 0.75f)
        highlighted -> primary.copy(alpha = 0.65f)
        accentColor != null -> accentColor.copy(alpha = 0.38f)
        else -> outline.copy(alpha = if (isDark) 0.60f else 0.72f)
    }

    val topGlow = (accentColor ?: primary).copy(alpha = if (highlighted) 0.14f else if (isDark) 0.05f else 0.03f)

    Column(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to surface.copy(alpha = if (isDark) 0.98f else 0.99f),
                        0.56f to surface.copy(alpha = if (isDark) 0.94f else 0.98f),
                        1.0f to surfaceAlt.copy(alpha = if (isDark) 0.58f else 0.34f)
                    )
                )
            )
            .drawBehind {
                // Subtle luxury top-edge rim sheen
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (isDark) 0.14f else 0.55f),
                            Color.Transparent
                        )
                    ),
                    start = Offset(16f, 1.5f),
                    end = Offset(size.width - 16f, 1.5f),
                    strokeWidth = 1.5f
                )
                if (highlighted || accentColor != null) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(topGlow, Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.52f
                        )
                    )
                    if (highlighted) {
                        val glow = accentColor ?: primary
                        drawLine(
                            color = glow.copy(alpha = 0.52f),
                            start = Offset(1.5f, 14f),
                            end = Offset(1.5f, size.height - 14f),
                            strokeWidth = 1.8f
                        )
                    }
                }
                drawLine(
                    color = outline.copy(alpha = if (isDark) 0.20f else 0.42f),
                    start = Offset(18f, size.height - 1.5f),
                    end = Offset(size.width - 18f, size.height - 1.5f),
                    strokeWidth = 1f
                )
            }
            .border(1.dp, borderColor, shape)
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
                    .width(3.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(badgeColor)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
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
                    .clip(RoundedCornerShape(8.dp))
                    .background(badgeColor.copy(alpha = 0.14f))
                    .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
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
    val shape = RoundedCornerShape(11.dp)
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
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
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
