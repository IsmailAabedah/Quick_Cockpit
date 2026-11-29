package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GaugeStyle
import com.example.model.GearPosition
import com.example.model.NumeralStyle
import com.example.model.SpeedSource
import com.example.model.SpeedUnit
import com.example.ui.theme.CockpitColors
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
    val rawRatio = ((speedKmh ?: 0).coerceIn(0, 200)) / 200f
    val animatedRatio by animateFloatAsState(
        targetValue = rawRatio,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "speedNeedleRatio"
    )
    val formatted = NumeralFormatter.formatSpeed(speedKmh, speedUnit, numeralStyle)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val strokeWidth = minDim * 0.068f
            val dialRadius = (minDim - strokeWidth) / 2f
            val arcSize = Size(dialRadius * 2f, dialRadius * 2f)
            val topLeft = Offset(center.x - dialRadius, center.y - dialRadius)

            // Outer metallic bezel ring
            drawCircle(
                color = surfaceAlt.copy(alpha = 0.55f),
                radius = dialRadius + strokeWidth * 0.42f,
                center = center,
                style = Stroke(width = 2.5f)
            )

            // Background dial track (270 degrees starting 135f)
            drawArc(
                color = surfaceAlt.copy(alpha = 0.48f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Active speed arc
            if (animatedRatio > 0.005f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(primary, secondary, CockpitColors.StatusWarning, primary),
                        center = center
                    ),
                    startAngle = 135f,
                    sweepAngle = 270f * animatedRatio,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }

            // Radial tick marks (0..200 in steps of 10 km/h)
            val tickOuterR = dialRadius - strokeWidth * 0.82f
            for (step in 0..20) {
                val frac = step / 20f
                val angleDeg = 135f + 270f * frac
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
                drawLine(
                    color = tickColor,
                    start = startPt,
                    end = endPt,
                    strokeWidth = if (isMajor) 3.2f else 1.8f,
                    cap = StrokeCap.Round
                )
            }

            // Rotating analog speedometer needle
            val needleAngleDeg = 135f + 270f * animatedRatio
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
            val needleColor = if ((speedKmh ?: 0) >= 140) CockpitColors.StatusCritical else Color(0xFFFF5A36)
            drawPath(path = needlePath, color = needleColor)

            // Center boss cap behind digital readout pill
            drawCircle(
                color = primary.copy(alpha = 0.25f),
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
                .padding(top = 36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
                .padding(horizontal = 10.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = formatted,
                fontFamily = DigitalSpeedFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 36.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (speedSource == SpeedSource.GPS) "$unitLabel • GPS" else unitLabel,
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

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                )
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = formatted,
            fontFamily = DigitalSpeedFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 60.sp,
            color = primary
        )
        Text(
            text = if (speedSource == SpeedSource.GPS) "$unitLabel • GPS" else unitLabel,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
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
                        .size(width = 10.dp, height = 14.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(barColor)
                )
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

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f))
            .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = formatted,
            fontFamily = DigitalSpeedFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 62.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = if (speedSource == SpeedSource.GPS) "$unitLabel • GPS" else unitLabel,
            style = MaterialTheme.typography.titleMedium,
            color = primary,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animRatio.coerceAtLeast(0.03f))
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Brush.horizontalGradient(listOf(primary, secondary)))
            )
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
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val formatted = NumeralFormatter.formatSpeed(speedKmh, speedUnit, numeralStyle)
    val ratio = ((speedKmh ?: 0).coerceIn(0, 200)) / 200f
    val animRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
        label = "minimalRingRatio"
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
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
                fontSize = 44.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (speedSource == SpeedSource.GPS) "$unitLabel • GPS" else unitLabel,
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
    modifier: Modifier = Modifier
) {
    val items = listOf(GearPosition.P, GearPosition.R, GearPosition.N, GearPosition.D, GearPosition.S)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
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
                    .clip(RoundedCornerShape(8.dp))
                    .background(bg)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = fg
                )
            }
        }
        if (gear == GearPosition.UNKNOWN) {
            Text(
                text = "?",
                style = MaterialTheme.typography.labelMedium,
                color = CockpitColors.StatusWarning
            )
        }
    }
}
