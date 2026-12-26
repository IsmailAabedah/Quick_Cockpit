package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.model.GaugeStyle
import com.example.model.GearPosition
import com.example.model.NumeralStyle
import com.example.model.SpeedSource
import com.example.model.SpeedUnit
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.LocalCockpitDesignTokens
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun circularSpeedometerReadoutBackground(
    profile: CockpitDesignProfile
): Color = when (profile) {
    CockpitDesignProfile.MIDNIGHT_LUXURY -> Color.Transparent
    CockpitDesignProfile.OBSIDIAN_SPORT -> Color.Transparent
    CockpitDesignProfile.CHAMPAGNE_TITANIUM -> Color.Transparent
    CockpitDesignProfile.DAYLIGHT_SILVER -> Color.Transparent
}

@Composable
fun AdaptiveSpeedometer(
    gaugeStyle: GaugeStyle,
    speedKmh: Int?,
    speedUnit: SpeedUnit,
    speedSource: SpeedSource,
    numeralStyle: NumeralStyle,
    unitLabel: String,
    modifier: Modifier = Modifier,
    dashboardEmphasis: Boolean = false
) {
    when (gaugeStyle) {
        GaugeStyle.CIRCULAR -> CircularSpeedometer(
            speedKmh = speedKmh,
            speedUnit = speedUnit,
            speedSource = speedSource,
            numeralStyle = numeralStyle,
            unitLabel = unitLabel,
            modifier = modifier,
            dashboardEmphasis = dashboardEmphasis
        )
        GaugeStyle.SEGMENTED -> SegmentedDigitalSpeedometer(
            speedKmh = speedKmh,
            speedUnit = speedUnit,
            speedSource = speedSource,
            numeralStyle = numeralStyle,
            unitLabel = unitLabel,
            modifier = modifier
        )
        GaugeStyle.DIGITAL -> DigitalHudSpeedometer(
            speedKmh = speedKmh,
            speedUnit = speedUnit,
            speedSource = speedSource,
            numeralStyle = numeralStyle,
            unitLabel = unitLabel,
            modifier = modifier
        )
        GaugeStyle.MINIMALIST -> MinimalistRingSpeedometer(
            speedKmh = speedKmh,
            speedUnit = speedUnit,
            speedSource = speedSource,
            numeralStyle = numeralStyle,
            unitLabel = unitLabel,
            modifier = modifier
        )
    }
}

@Composable
fun CircularSpeedometer(
    speedKmh: Int?,
    speedUnit: SpeedUnit,
    speedSource: SpeedSource,
    numeralStyle: NumeralStyle,
    unitLabel: String,
    modifier: Modifier = Modifier,
    dashboardEmphasis: Boolean = false
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val surfaceAlt = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    val profile = LocalCockpitThemeSpec.current.designProfile
    val designTokens = LocalCockpitDesignTokens.current
    val semantic = LocalCockpitSemanticColors.current
    val dialStartAngle = designTokens.dialStartAngle
    val dialSweepAngle = designTokens.dialSweepAngle
    val strokeScale = designTokens.dialStrokeScale
    val trackCap = if (designTokens.dialTrackUsesButtCap) StrokeCap.Butt else StrokeCap.Round
    val rawRatio = ((speedKmh ?: 0).coerceIn(0, 200)) / 200f
    val animatedRatio by animateFloatAsState(
        targetValue = rawRatio,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "speedArcProgressRatio"
    )
    val formatted = NumeralFormatter.formatSpeed(speedKmh, speedUnit, numeralStyle)

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val dialDimension = minOf(maxWidth, maxHeight)
        val valueFontSize = (
            dialDimension.value * if (dashboardEmphasis) 0.27f else 0.235f
        ).coerceIn(20f, if (dashboardEmphasis) 42f else 35f).sp
        val valueOffset = (dialDimension * 0.13f).coerceIn(10.dp, 28.dp)
        val dialInset = if (dashboardEmphasis) 2.dp else 6.dp
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(dialInset)
                .testTag("circular_speedometer_dial_canvas")
        ) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val strokeWidth = minDim * strokeScale
            val dialRadius = (minDim - strokeWidth) / 2f
            val arcSize = Size(dialRadius * 2f, dialRadius * 2f)
            val topLeft = Offset(center.x - dialRadius, center.y - dialRadius)

            // Four restrained dial constructions; all use the same live speed source and scale.
            drawCircle(
                color = surfaceAlt.copy(alpha = designTokens.dialBezelAlpha),
                radius = dialRadius + strokeWidth * 0.42f,
                center = center,
                style = Stroke(width = designTokens.dialBezelStroke)
            )
            if (designTokens.dialInnerBezelStroke > 0f) {
                drawCircle(
                    color = secondary.copy(alpha = designTokens.dialInnerBezelAlpha),
                    radius = dialRadius - strokeWidth * 0.72f,
                    center = center,
                    style = Stroke(width = designTokens.dialInnerBezelStroke)
                )
            }

            drawArc(
                color = surfaceAlt.copy(alpha = designTokens.dialTrackAlpha),
                startAngle = dialStartAngle,
                sweepAngle = dialSweepAngle,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = trackCap)
            )

            // Active speed arc
            if (animatedRatio > 0.005f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(primary, secondary, semantic.warning, primary),
                        center = center
                    ),
                    startAngle = dialStartAngle,
                    sweepAngle = dialSweepAngle * animatedRatio,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = trackCap)
                )
            }

            // Radial tick marks (0..200 in steps of 10 km/h)
            val tickOuterR = dialRadius - strokeWidth * 0.82f
            for (step in 0..20) {
                val frac = step / 20f
                val angleDeg = dialStartAngle + dialSweepAngle * frac
                val rad = angleDeg * (PI / 180.0)
                val isMajor = step % 2 == 0
                val tickInnerR = if (isMajor) tickOuterR - minDim * 0.075f else tickOuterR - minDim * 0.042f
                val passed = frac <= animatedRatio + 0.005f
                val tickColor = when {
                    step >= 16 -> semantic.critical.copy(alpha = if (passed) 0.95f else 0.45f)
                    passed -> primary
                    isMajor -> onSurface.copy(alpha = 0.65f)
                    else -> onSurface.copy(alpha = 0.28f)
                }
                val startPt = Offset(
                    center.x + (tickInnerR * cos(rad)).toFloat(),
                    center.y + (tickInnerR * sin(rad)).toFloat()
                )
                val endPt = Offset(
                    center.x + (tickOuterR * cos(rad)).toFloat(),
                    center.y + (tickOuterR * sin(rad)).toFloat()
                )
                val tickStroke = if (isMajor) designTokens.dialMajorTickStroke else designTokens.dialMinorTickStroke
                drawLine(
                    color = tickColor,
                    start = startPt,
                    end = endPt,
                    strokeWidth = tickStroke,
                    cap = trackCap
                )
            }


        }

        // Keep Midnight's existing integrated readout; the other design families
        // render the digits directly over the dial without the conspicuous square panel.
        Column(
            modifier = Modifier
                .padding(top = valueOffset)
                .offset(y = (dialDimension * 0.02f).coerceIn(3.dp, 5.dp))
                .testTag("circular_speedometer_readout")
                .clip(MaterialTheme.shapes.small)
                .background(circularSpeedometerReadoutBackground(profile))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = formatted,
                modifier = Modifier.testTag("speedometer_value"),
                fontFamily = DigitalSpeedFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = valueFontSize,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            SpeedometerUnitLabel(
                unitLabel = unitLabel,
                speedSource = speedSource,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SegmentedDigitalSpeedometer(
    speedKmh: Int?,
    speedUnit: SpeedUnit,
    speedSource: SpeedSource,
    numeralStyle: NumeralStyle,
    unitLabel: String,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val semantic = LocalCockpitSemanticColors.current
    val formatted = NumeralFormatter.formatSpeed(speedKmh, speedUnit, numeralStyle)
    val bars = ((speedKmh ?: 0) / 10).coerceIn(0, 18)

    BoxWithConstraints(modifier = modifier) {
        val gaugeHeight = maxHeight
        val valueFontSize = minOf(maxWidth.value * 0.38f, gaugeHeight.value * 0.37f).coerceIn(16f, 54f).sp
        val unitFontSize = minOf(maxWidth.value * 0.10f, gaugeHeight.value * 0.20f).coerceIn(9f, 14f).sp
        val horizontalPad = (maxWidth * 0.055f).coerceIn(5.dp, 13.dp)
        val verticalPad = (gaugeHeight * 0.035f).coerceIn(2.dp, 7.dp)
        val barWidth = (maxWidth.value / 25f).coerceIn(3.5f, 8f).dp
        val barGap = (maxWidth.value / 100f).coerceIn(1f, 3f).dp
        val barHeight = (gaugeHeight * 0.07f).coerceIn(4.dp, 10.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("speedometer_visual_area")
                .clip(MaterialTheme.shapes.medium)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surface,
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        )
                    )
                )
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), MaterialTheme.shapes.medium)
                .padding(horizontal = horizontalPad, vertical = verticalPad),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = formatted,
                fontFamily = DigitalSpeedFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = valueFontSize,
                color = primary,
                maxLines = 1,
                softWrap = false
            )
            SpeedometerUnitLabel(
                unitLabel = unitLabel,
                speedSource = speedSource,
                style = MaterialTheme.typography.titleMedium,
                fontSize = unitFontSize,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height((gaugeHeight * 0.03f).coerceIn(2.dp, 5.dp)))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(barGap, Alignment.CenterHorizontally)
            ) {
                for (i in 1..18) {
                    val active = i <= bars
                    val barColor = when {
                        !active -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        i >= 14 -> semantic.critical
                        i >= 10 -> semantic.warning
                        else -> primary
                    }
                    Box(
                        modifier = Modifier
                            .size(width = barWidth, height = barHeight)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(barColor)
                    )
                }
            }
        }
    }
}

@Composable
fun DigitalHudSpeedometer(
    speedKmh: Int?,
    speedUnit: SpeedUnit,
    speedSource: SpeedSource,
    numeralStyle: NumeralStyle,
    unitLabel: String,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val formatted = NumeralFormatter.formatSpeed(speedKmh, speedUnit, numeralStyle)
    val ratio = ((speedKmh ?: 0).coerceIn(0, 200)) / 200f
    val animRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "hudSpeedRatio"
    )

    BoxWithConstraints(modifier = modifier) {
        val gaugeHeight = maxHeight
        val valueFontSize = minOf(maxWidth.value * 0.40f, gaugeHeight.value * 0.42f).coerceIn(16f, 56f).sp
        val unitFontSize = minOf(maxWidth.value * 0.10f, gaugeHeight.value * 0.21f).coerceIn(9f, 14f).sp
        val horizontalPad = (maxWidth * 0.055f).coerceIn(5.dp, 14.dp)
        val verticalPad = (gaugeHeight * 0.04f).coerceIn(2.dp, 8.dp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .testTag("speedometer_visual_area")
                .clip(MaterialTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
                .border(1.dp, primary.copy(alpha = 0.35f), MaterialTheme.shapes.medium)
                .padding(horizontal = horizontalPad, vertical = verticalPad),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = formatted,
                fontFamily = DigitalSpeedFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = valueFontSize,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            SpeedometerUnitLabel(
                unitLabel = unitLabel,
                speedSource = speedSource,
                style = MaterialTheme.typography.titleMedium,
                fontSize = unitFontSize,
                color = primary,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height((gaugeHeight * 0.04f).coerceIn(2.dp, 6.dp)))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((gaugeHeight * 0.05f).coerceIn(4.dp, 8.dp))
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animRatio.coerceAtLeast(0.03f))
                        .fillMaxHeight()
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(Brush.horizontalGradient(listOf(primary, secondary)))
                )
            }
        }
    }
}

@Composable
fun MinimalistRingSpeedometer(
    speedKmh: Int?,
    speedUnit: SpeedUnit,
    speedSource: SpeedSource,
    numeralStyle: NumeralStyle,
    unitLabel: String,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val designTokens = LocalCockpitDesignTokens.current
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = designTokens.dialTrackAlpha)
    val formatted = NumeralFormatter.formatSpeed(speedKmh, speedUnit, numeralStyle)
    val ratio = ((speedKmh ?: 0).coerceIn(0, 200)) / 200f
    val animRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
        label = "minimalRingRatio"
    )

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val dialDimension = minOf(maxWidth, maxHeight)
        val valueFontSize = (dialDimension.value * 0.27f).coerceIn(23f, 42f).sp
        Box(
            modifier = Modifier.fillMaxSize().testTag("speedometer_visual_area"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val stroke = minDim * 0.04f
            val r = (minDim - stroke) / 2f
            val tl = Offset(center.x - r, center.y - r)
            val sz = Size(r * 2f, r * 2f)

            drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = tl,
                size = sz,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (animRatio > 0.005f) {
                drawArc(
                    color = primary,
                    startAngle = 140f,
                    sweepAngle = 260f * animRatio,
                    useCenter = false,
                    topLeft = tl,
                    size = sz,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = formatted,
                fontFamily = DigitalSpeedFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = valueFontSize,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            SpeedometerUnitLabel(
                unitLabel = unitLabel,
                speedSource = speedSource,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        }
    }
}

@Composable
fun GearSelectorStrip(
    gear: GearPosition,
    sportStep: Int?,
    numeralStyle: NumeralStyle,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    boldLabels: Boolean = false,
    fillHeight: Boolean = false
) {
    val semantic = LocalCockpitSemanticColors.current
    val items = listOf(GearPosition.P, GearPosition.R, GearPosition.N, GearPosition.D, GearPosition.S)
    CockpitMetricSurface(
        modifier = modifier,
        contentPadding = if (compact) 4.dp else 7.dp
    ) {
    Row(
        modifier = (if (fillHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
            .testTag("gear_selector_strip"),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { g ->
            val selected = gear == g
            val bg = when {
                !selected -> Color.Transparent
                g == GearPosition.R -> semantic.critical
                g == GearPosition.S -> semantic.warning
                g == GearPosition.D -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.secondary
            }
            val fg = when {
                !selected -> MaterialTheme.colorScheme.onSurfaceVariant
                g == GearPosition.R -> semantic.onCritical
                g == GearPosition.S -> semantic.onWarning
                g == GearPosition.D -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onSecondary
            }
            val label = if (g == GearPosition.S && selected && sportStep != null) {
                "S${NumeralFormatter.formatDigits(sportStep.toString(), numeralStyle)}"
            } else {
                g.name
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                    .testTag("gear_selector_item_" + g.name)
                    .clip(MaterialTheme.shapes.small)
                    .background(bg)
                    .padding(horizontal = 2.dp, vertical = if (compact) 2.dp else 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    modifier = Modifier.testTag("gear_selector_label_" + g.name),
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = when {
                        boldLabels && compact -> 11.sp
                        boldLabels -> 12.sp
                        compact -> 10.sp
                        else -> 11.sp
                    },
                    maxLines = 1,
                    softWrap = false,
                    fontWeight = if (boldLabels || selected) FontWeight.Bold else FontWeight.Medium,
                    color = fg
                )
            }
        }
        if (gear == GearPosition.UNKNOWN) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                    .testTag("gear_selector_item_UNKNOWN")
                    .clip(MaterialTheme.shapes.small)
                    .background(semantic.warning.copy(alpha = 0.18f))
                    .padding(vertical = if (compact) 2.dp else 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "?",
                    modifier = Modifier.testTag("gear_selector_label_UNKNOWN"),
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = when {
                        boldLabels && compact -> 11.sp
                        boldLabels -> 12.sp
                        compact -> 10.sp
                        else -> 11.sp
                    },
                    fontWeight = if (boldLabels) FontWeight.Bold else FontWeight.Medium,
                    color = semantic.warning
                )
            }
        }
    }
    }
}

@Composable
private fun SpeedometerUnitLabel(
    unitLabel: String,
    speedSource: SpeedSource,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null
) {
    Row(
        modifier = modifier.testTag("speedometer_unit_label"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = unitLabel,
            style = style,
            fontSize = fontSize,
            color = color,
            fontWeight = fontWeight,
            maxLines = 1,
            softWrap = false
        )
        if (speedSource == SpeedSource.GPS) {
            CockpitInlineSeparator(height = 10.dp)
            Text(
                text = "GPS",
                style = style,
                fontSize = fontSize,
                color = color,
                fontWeight = fontWeight,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

