package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.GearPosition
import com.example.model.NumeralStyle
import com.example.model.SpeedSource
import com.example.model.SpeedUnit
import com.example.ui.theme.CockpitColors
import com.example.ui.theme.DigitalSpeedFontFamily
import com.example.ui.theme.NumeralFormatter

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
    val surfaceAlt = MaterialTheme.colorScheme.surfaceVariant
    val speedRatio = ((speedKmh ?: 0).coerceIn(0, 200)) / 200f
    val formatted = NumeralFormatter.formatSpeed(speedKmh, speedUnit, numeralStyle)

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            val strokeWidth = size.minDimension * 0.085f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

            drawArc(
                color = surfaceAlt.copy(alpha = 0.55f),
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(primary, CockpitColors.StatusWarning, primary)
                ),
                startAngle = 135f,
                sweepAngle = 270f * speedRatio,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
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
    val bars = ((speedKmh ?: 0) / 10).coerceIn(0, 16)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = formatted,
            fontFamily = DigitalSpeedFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 56.sp,
            color = primary
        )
        Text(
            text = if (speedSource == SpeedSource.GPS) "$unitLabel (GPS)" else unitLabel,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (i in 1..16) {
                val active = i <= bars
                val barColor = when {
                    !active -> MaterialTheme.colorScheme.surfaceVariant
                    i >= 13 -> CockpitColors.StatusCritical
                    i >= 10 -> CockpitColors.StatusWarning
                    else -> primary
                }
                Box(
                    modifier = Modifier
                        .size(width = 10.dp, height = 10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(barColor)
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
    modifier: Modifier = Modifier
) {
    val items = listOf(GearPosition.P, GearPosition.R, GearPosition.N, GearPosition.D, GearPosition.S)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
