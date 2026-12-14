package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.TpmsHistoryEntity
import com.example.model.AppLanguage
import com.example.model.LauncherSettings
import com.example.model.WheelPosition
import com.example.ui.strings.CockpitStrings
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.theme.NumeralFormatter
import kotlin.math.abs

private data class TpmsHistoryPoint(val timestampMs: Long, val pressureBar: Double)

private data class TpmsWheelHistory(
    val position: WheelPosition,
    val label: String,
    val values: List<TpmsHistoryPoint>
)

@Composable
fun TpmsHistoryCard(
    history: List<TpmsHistoryEntity>,
    settings: LauncherSettings,
    strings: CockpitStrings,
    modifier: Modifier = Modifier
) {
    var selectedRangeDays by remember { mutableIntStateOf(7) }
    val cutoff = System.currentTimeMillis() - selectedRangeDays * 24L * 60L * 60L * 1000L
    val visibleHistory = remember(history, selectedRangeDays) {
        history.filter { it.recordedAtMs >= cutoff }.sortedBy { it.recordedAtMs }
    }
    val language = settings.language

    fun wheelLabel(position: WheelPosition): String = when (language) {
        AppLanguage.AR -> when (position) {
            WheelPosition.FL -> "أمامي أيسر"
            WheelPosition.FR -> "أمامي أيمن"
            WheelPosition.RL -> "خلفي أيسر"
            WheelPosition.RR -> "خلفي أيمن"
        }
        AppLanguage.FA -> when (position) {
            WheelPosition.FL -> "جلو چپ"
            WheelPosition.FR -> "جلو راست"
            WheelPosition.RL -> "عقب چپ"
            WheelPosition.RR -> "عقب راست"
        }
        AppLanguage.EN -> when (position) {
            WheelPosition.FL -> "Front left"
            WheelPosition.FR -> "Front right"
            WheelPosition.RL -> "Rear left"
            WheelPosition.RR -> "Rear right"
        }
    }

    val wheels = remember(visibleHistory, language) {
        listOf(
            WheelPosition.FL to visibleHistory.mapNotNull { row -> row.flPressureBar?.let { TpmsHistoryPoint(row.recordedAtMs, it) } },
            WheelPosition.FR to visibleHistory.mapNotNull { row -> row.frPressureBar?.let { TpmsHistoryPoint(row.recordedAtMs, it) } },
            WheelPosition.RL to visibleHistory.mapNotNull { row -> row.rlPressureBar?.let { TpmsHistoryPoint(row.recordedAtMs, it) } },
            WheelPosition.RR to visibleHistory.mapNotNull { row -> row.rrPressureBar?.let { TpmsHistoryPoint(row.recordedAtMs, it) } }
        ).map { (position, values) -> TpmsWheelHistory(position, wheelLabel(position), values) }
    }

    CockpitGlassCard(modifier = modifier, contentPadding = 12.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CockpitSectionHeader(
                title = strings.tpmsHistoryTitle,
                badge = "${visibleHistory.size} ${strings.tpmsHistorySamples}"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CockpitFilterChip(
                    label = strings.tpmsRange24h,
                    selected = selectedRangeDays == 1,
                    onClick = { selectedRangeDays = 1 },
                    compact = true
                )
                CockpitFilterChip(
                    label = strings.tpmsRange7d,
                    selected = selectedRangeDays == 7,
                    onClick = { selectedRangeDays = 7 },
                    compact = true
                )
                CockpitFilterChip(
                    label = strings.tpmsRange30d,
                    selected = selectedRangeDays == 30,
                    onClick = { selectedRangeDays = 30 },
                    compact = true
                )
            }

            if (visibleHistory.isEmpty()) {
                Text(
                    strings.tpmsHistoryEmpty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    wheels.chunked(2).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            row.forEach { wheel ->
                                TpmsWheelHistoryTile(
                                    wheel = wheel,
                                    settings = settings,
                                    strings = strings,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            Text(
                strings.tpmsHistoryNote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TpmsWheelHistoryTile(
    wheel: TpmsWheelHistory,
    settings: LauncherSettings,
    strings: CockpitStrings,
    modifier: Modifier = Modifier
) {
    val values = wheel.values
    val first = values.firstOrNull()?.pressureBar
    val latest = values.lastOrNull()?.pressureBar
    val delta = if (first != null && latest != null) latest - first else null
    val trendText = when {
        delta == null || values.size < 2 -> strings.tpmsTrendStable
        delta <= -0.15 -> strings.tpmsTrendDown
        delta >= 0.15 -> strings.tpmsTrendUp
        else -> strings.tpmsTrendStable
    }
    val semantic = LocalCockpitSemanticColors.current
    val trendColor = if (delta != null && abs(delta) >= 0.15) {
        semantic.warning
    } else {
        MaterialTheme.colorScheme.primary
    }
    val latestText = latest?.let {
        NumeralFormatter.formatPressure(it, settings.pressureUnit, settings.numeralStyle)
    } ?: "--"
    val deltaText = delta?.let {
        val prefix = if (it > 0) "+" else if (it < 0) "−" else ""
        prefix + NumeralFormatter.formatPressure(abs(it), settings.pressureUnit, settings.numeralStyle)
    } ?: "--"
    val minText = values.minOfOrNull { it.pressureBar }?.let {
        NumeralFormatter.formatPressure(it, settings.pressureUnit, settings.numeralStyle)
    } ?: "--"
    val maxText = values.maxOfOrNull { it.pressureBar }?.let {
        NumeralFormatter.formatPressure(it, settings.pressureUnit, settings.numeralStyle)
    } ?: "--"
    val lineColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f), MaterialTheme.shapes.small)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(wheel.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(latestText, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = lineColor, maxLines = 1)
        }

        if (values.size >= 2) {
            Canvas(modifier = Modifier.fillMaxWidth().height(42.dp)) {
                val minValue = values.minOf { it.pressureBar } - 0.04
                val maxValue = values.maxOf { it.pressureBar } + 0.04
                val span = (maxValue - minValue).coerceAtLeast(0.08)
                val path = Path()
                values.forEachIndexed { index, point ->
                    val x = size.width * index.toFloat() / (values.size - 1).toFloat()
                    val normalized = ((point.pressureBar - minValue) / span).toFloat().coerceIn(0f, 1f)
                    val y = size.height - normalized * size.height
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = lineColor, style = Stroke(width = 2.5f))
            }
        } else {
            Text(
                strings.tpmsHistoryNeedsReadings,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${strings.tpmsMinLabel}: $minText", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text("${strings.tpmsMaxLabel}: $maxText", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(trendText, style = MaterialTheme.typography.labelSmall, color = trendColor, maxLines = 1)
            Text(deltaText, style = MaterialTheme.typography.labelSmall, color = trendColor, maxLines = 1)
        }
    }
}
