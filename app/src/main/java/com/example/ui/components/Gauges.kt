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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GaugeStyle
import com.example.model.GearPosition
import com.example.model.NumeralStyle
import com.example.model.SpeedSource
import com.example.model.SpeedUnit
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.CockpitDesignProfile
import com.example.ui.theme.LocalCockpitDesignTokens
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AdaptiveSpeedometer(
    gaugeStyle: GaugeStyle,
    speedKmh: Int?,
    speedUnit: SpeedUnit,
    speedSource: SpeedSource,
    numeralStyle: NumeralStyle,
    unitLabel: String,
    modifier: Modifier = Modifier
) {
    when (gaugeStyle) {
        GaugeStyle.CIRCULAR -> CircularSpeedometer(
            speedKmh = speedKmh,
            speedUnit = speedUnit,
            speedSource = speedSource,
            numeralStyle = numeralStyle,
            unitLabel = unitLabel,
            modifier = modifier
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
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val surfaceAlt = MaterialTheme.colorScheme.surfaceVariant
    val onSurface = MaterialTheme.colorScheme.onSurface
    val profile = LocalCockpitThemeSpec.current.designProfile
    val designTokens = LocalCockpitDesignTokens.current
    val dialStartAngle = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> 135f
        CockpitDesignProfile.OBSIDIAN_SPORT -> 120f
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 138f
        CockpitDesignProfile.DAYLIGHT_SILVER -> 140f
    }
    val dialSweepAngle = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> 270f
        CockpitDesignProfile.OBSIDIAN_SPORT -> 300f
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 264f
        CockpitDesignProfile.DAYLIGHT_SILVER -> 260f
    }
    val strokeScale = when (profile) {
        CockpitDesignProfile.MIDNIGHT_LUXURY -> 0.068f
        CockpitDesignProfile.OBSIDIAN_SPORT -> 0.078f
        CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 0.056f
        CockpitDesignProfile.DAYLIGHT_SILVER -> 0.047f
    }
    val trackCap = if (profile == CockpitDesignProfile.OBSIDIAN_SPORT) StrokeCap.Butt else StrokeCap.Round
    val rawRatio = ((speedKmh ?: 0).coerceIn(0, 200)) / 200f
    val animatedRatio by animateFloatAsState(
        targetValue = rawRatio,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "speedNeedleRatio"
    )
    val formatted = NumeralFormatter.formatSpeed(speedKmh, speedUnit, numeralStyle)

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val dialDimension = minOf(maxWidth, maxHeight)
        val valueFontSize = (dialDimension.value * 0.235f).coerceIn(20f, 35f).sp
        val valueOffset = (dialDimension * 0.13f).coerceIn(10.dp, 28.dp)
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val strokeWidth = minDim * strokeScale
            val dialRadius = (minDim - strokeWidth) / 2f
            val arcSize = Size(dialRadius * 2f, dialRadius * 2f)
            val topLeft = Offset(center.x - dialRadius, center.y - dialRadius)

            // Four restrained dial constructions; all use the same live speed source and scale.
            val bezelWidth = when (profile) {
                CockpitDesignProfile.MIDNIGHT_LUXURY -> 2.5f
                CockpitDesignProfile.OBSIDIAN_SPORT -> 1.7f
                CockpitDesignProfile.CHAMPAGNE_TITANIUM -> 3.0f
                CockpitDesignProfile.DAYLIGHT_SILVER -> 1.2f
            }
            drawCircle(
                color = surfaceAlt.copy(alpha = if (profile == CockpitDesignProfile.DAYLIGHT_SILVER) 0.86f else 0.55f),
                radius = dialRadius + strokeWidth * 0.42f,
                center = center,
                style = Stroke(width = bezelWidth)
            )
            if (profile == CockpitDesignProfile.CHAMPAGNE_TITANIUM ||
                profile == CockpitDesignProfile.DAYLIGHT_SILVER
            ) {
                drawCircle(
                    color = secondary.copy(alpha = if (profile == CockpitDesignProfile.CHAMPAGNE_TITANIUM) 0.42f else 0.22f),
                    radius = dialRadius - strokeWidth * 0.72f,
                    center = center,
                    style = Stroke(width = if (profile == CockpitDesignProfile.CHAMPAGNE_TITANIUM) 1.6f else 0.9f)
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
                        colors = listOf(primary, secondary, CockpitColors.StatusWarning, primary),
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
                    step >= 16 -> CockpitColors.StatusCritical.copy(alpha = if (passed) 0.95f else 0.45f)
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
                val tickStroke = when (profile) {
                    CockpitDesignProfile.MIDNIGHT_LUXURY -> if (isMajor) 3.2f else 1.8f
                    CockpitDesignProfile.OBSIDIAN_SPORT -> if (isMajor) 4.0f else 2.4f
                    CockpitDesignProfile.CHAMPAGNE_TITANIUM -> if (isMajor) 2.3f else 1.2f
                    CockpitDesignProfile.DAYLIGHT_SILVER -> if (isMajor) 2.0f else 1.0f
                }
                drawLine(
                    color = tickColor,
                    start = startPt,
                    end = endPt,
                    strokeWidth = tickStroke,
                    cap = if (profile == CockpitDesignProfile.OBSIDIAN_SPORT) StrokeCap.Butt else StrokeCap.Round
                )
            }

            // Rotating analog speedometer needle
            val needleAngleDeg = dialStartAngle + dialSweepAngle * animatedRatio
            val needleRad = needleAngleDeg * (PI / 180.0)
            val perpRad = (needleAngleDeg + 90f) * (PI / 180.0)
            val tipLen = dialRadius - strokeWidth * 0.72f
            val tailLen = minDim * 0.09f
            val baseHalfWidth = minDim * 0.018f

            val tip = Offset(
                center.x + (tipLen * cos(needleRad)).toFloat(),
                center.y + (tipLen * sin(needleRad)).toFloat()
            )
            val tail = Offset(
                center.x - (tailLen * cos(needleRad)).toFloat(),
                center.y - (tailLen * sin(needleRad)).toFloat()
            )
            val sideL = Offset(
                center.x + (baseHalfWidth * cos(perpRad)).toFloat(),
                center.y + (baseHalfWidth * sin(perpRad)).toFloat()
            )
            val sideR = Offset(
                center.x - (baseHalfWidth * cos(perpRad)).toFloat(),
                center.y - (baseHalfWidth * sin(perpRad)).toFloat()
            )

            val needlePath = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(sideL.x, sideL.y)
                lineTo(tail.x, tail.y)
                lineTo(sideR.x, sideR.y)
                close()
            }
            val themeNeedleColor = when (profile) {
                CockpitDesignProfile.MIDNIGHT_LUXURY -> Color(0xFFFF5A36)
                CockpitDesignProfile.OBSIDIAN_SPORT -> primary
                CockpitDesignProfile.CHAMPAGNE_TITANIUM -> secondary
                CockpitDesignProfile.DAYLIGHT_SILVER -> primary
            }
            val needleColor = if ((speedKmh ?: 0) >= 140) CockpitColors.StatusCritical else themeNeedleColor
            drawPath(path = needlePath, color = needleColor)

            // Center boss cap behind digital readout pill
            drawCircle(
                color = primary.copy(alpha = designTokens.dialGlowAlpha),
                radius = minDim * 0.055f,
                center = center
            )
            drawCircle(
                color = needleColor,
                radius = minDim * 0.032f,
                center = center
            )
        }

        // Crisp center digital overlay pill below hub
        Column(
            modifier = Modifier
                .padding(top = valueOffset)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = formatted,
                fontFamily = DigitalSpeedFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = valueFontSize,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (speedSource == SpeedSource.GPS) "$unitLabel • GPS" else unitLabel,
                modifier = Modifier.testTag("speedometer_unit_label"),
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
            Text(
                text = if (speedSource == SpeedSource.GPS) "$unitLabel • GPS" else unitLabel,
                modifier = Modifier.testTag("speedometer_unit_label"),
                style = MaterialTheme.typography.titleMedium,
                fontSize = unitFontSize,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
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
                        i >= 14 -> CockpitColors.StatusCritical
                        i >= 10 -> CockpitColors.StatusWarning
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
            Text(
                text = if (speedSource == SpeedSource.GPS) "$unitLabel • GPS" else unitLabel,
                modifier = Modifier.testTag("speedometer_unit_label"),
                style = MaterialTheme.typography.titleMedium,
                fontSize = unitFontSize,
                color = primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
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
            Text(
                text = if (speedSource == SpeedSource.GPS) "$unitLabel • GPS" else unitLabel,
                modifier = Modifier.testTag("speedometer_unit_label"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun GearSelectorStrip(
    gear: GearPosition,
    sportStep: Int?,
    numeralStyle: NumeralStyle,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val items = listOf(GearPosition.P, GearPosition.R, GearPosition.N, GearPosition.D, GearPosition.S)
    Row(
        modifier = modifier
            .testTag("gear_selector_strip")
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), MaterialTheme.shapes.medium)
            .padding(horizontal = if (compact) 5.dp else 8.dp, vertical = if (compact) 3.dp else 6.dp),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { g ->
            val selected = gear == g
            val bg = when {
                !selected -> Color.Transparent
                g == GearPosition.R -> CockpitColors.StatusCritical
                g == GearPosition.S -> CockpitColors.StatusWarning
                g == GearPosition.D -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.secondary
            }
            val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            val label = if (g == GearPosition.S && selected && sportStep != null) {
                "S${NumeralFormatter.formatDigits(sportStep.toString(), numeralStyle)}"
            } else {
                g.name
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .background(bg)
                    .padding(horizontal = 2.dp, vertical = if (compact) 2.dp else 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = if (compact) 10.sp else 11.sp,
                    maxLines = 1,
                    softWrap = false,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = fg
                )
            }
        }
        if (gear == GearPosition.UNKNOWN) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .background(CockpitColors.StatusWarning.copy(alpha = 0.18f))
                    .padding(vertical = if (compact) 2.dp else 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "?",
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = if (compact) 10.sp else 11.sp,
                    color = CockpitColors.StatusWarning
                )
            }
        }
    }
}