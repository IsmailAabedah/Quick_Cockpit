package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.example.model.ThemePalette
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.vehicle.sprite.FloorLightingGlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class ShowroomPaletteColors(
    val ceilingTop: Color,
    val horizonWall: Color,
    val floorTop: Color,
    val floorBottom: Color,
    val rimGlow: Color,
    val secondaryRim: Color,
    val turntableRing: Color,
    val shadowAlpha: Float
)

/**
 * Adaptive automotive showroom backdrop matched to each ThemePalette and Day/Night mode.
 * Designed so the Pearl White / Gloss Black Saipa Quick stands out crisply in both dark studios
 * and bright Daylight Silver mode.
 */
@Composable
fun VehicleShowroomBackdrop(
    floorGlow: FloorLightingGlow,
    modifier: Modifier = Modifier
) {
    val themeSpec = LocalCockpitThemeSpec.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    val stage = resolveShowroomColors(
        palette = themeSpec.effectivePalette,
        isDaylight = themeSpec.isDaylight,
        primary = primary,
        secondary = secondary
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas

        val horizonY = h * 0.59f
        val carCenterX = w * 0.50f
        val carFloorY = h * 0.72f
        val carFootprintW = minOf(w * 0.76f, h * 1.24f)
        val carFootprintH = carFootprintW * 0.25f

        // 1. Studio dome wall (above horizon)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(stage.ceilingTop, stage.horizonWall),
                startY = 0f,
                endY = horizonY
            ),
            topLeft = Offset.Zero,
            size = Size(w, horizonY + 2f)
        )

        // 2. Grounded showroom floor (below horizon)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(stage.floorTop, stage.floorBottom),
                startY = horizonY,
                endY = h
            ),
            topLeft = Offset(0f, horizonY),
            size = Size(w, h - horizonY)
        )

        // 3. Overhead architectural softbox & theme rim halo behind the vehicle
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.rimGlow.copy(alpha = if (themeSpec.isDaylight) 0.20f else 0.24f),
                    stage.secondaryRim.copy(alpha = if (themeSpec.isDaylight) 0.08f else 0.10f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, horizonY * 0.78f),
                radius = maxOf(w, h) * 0.58f
            )
        )

        // 4. Crisp architectural horizon light line
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    stage.turntableRing.copy(alpha = if (themeSpec.isDaylight) 0.42f else 0.48f),
                    stage.rimGlow.copy(alpha = if (themeSpec.isDaylight) 0.50f else 0.65f),
                    stage.turntableRing.copy(alpha = if (themeSpec.isDaylight) 0.42f else 0.48f),
                    Color.Transparent
                )
            ),
            start = Offset(w * 0.04f, horizonY),
            end = Offset(w * 0.96f, horizonY),
            strokeWidth = 2f
        )

        // 5. Sleek elliptical turntable rings on the showroom floor
        val outerRingW = carFootprintW * 1.12f
        val outerRingH = carFootprintH * 1.18f
        drawOval(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    stage.turntableRing.copy(alpha = 0.08f),
                    stage.turntableRing.copy(alpha = 0.44f),
                    stage.turntableRing.copy(alpha = 0.08f)
                )
            ),
            topLeft = Offset(carCenterX - outerRingW * 0.5f, carFloorY - outerRingH * 0.5f),
            size = Size(outerRingW, outerRingH),
            style = Stroke(width = 2.2f)
        )
        val innerRingW = carFootprintW * 0.86f
        val innerRingH = carFootprintH * 0.86f
        drawOval(
            color = stage.rimGlow.copy(alpha = if (themeSpec.isDaylight) 0.14f else 0.18f),
            topLeft = Offset(carCenterX - innerRingW * 0.5f, carFloorY - innerRingH * 0.5f),
            size = Size(innerRingW, innerRingH),
            style = Stroke(width = 1.2f)
        )

        // 6. Live floor light reflections synced with vehicle angle & lamps
        val angleRad = (floorGlow.facingAngleDeg * PI / 180.0)
        // Screen direction mapping consistent with 24-frame orbit: 0° = front toward viewer-down, 90° = front-left
        val fwdDx = -sin(angleRad).toFloat()
        val fwdDy = cos(angleRad).toFloat() * 0.34f

        if (floorGlow.headlightAlpha > 0.01f || floorGlow.frontFogAlpha > 0.01f) {
            val headX = carCenterX + fwdDx * carFootprintW * 0.44f
            val headY = carFloorY + fwdDy * carFootprintW * 0.44f
            val beamCol = if (floorGlow.frontFogAlpha > 0.01f && floorGlow.headlightAlpha < 0.35f) {
                Color(0xFFFDE047)
            } else {
                Color(0xFFE0F2FE)
            }
            val headIntensity = maxOf(floorGlow.headlightAlpha, floorGlow.frontFogAlpha * 0.65f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        beamCol.copy(alpha = (0.30f * headIntensity).coerceIn(0f, 0.36f)),
                        Color.Transparent
                    ),
                    center = Offset(headX, headY),
                    radius = carFootprintW * 0.36f
                ),
                topLeft = Offset(headX - carFootprintW * 0.36f, headY - carFootprintH * 0.60f),
                size = Size(carFootprintW * 0.72f, carFootprintH * 1.20f)
            )
        }

        if (floorGlow.rearAlpha > 0.01f) {
            val rearX = carCenterX - fwdDx * carFootprintW * 0.42f
            val rearY = carFloorY - fwdDy * carFootprintW * 0.42f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFEF4444).copy(alpha = (0.28f * floorGlow.rearAlpha).coerceIn(0f, 0.32f)),
                        Color.Transparent
                    ),
                    center = Offset(rearX, rearY),
                    radius = carFootprintW * 0.28f
                ),
                topLeft = Offset(rearX - carFootprintW * 0.28f, rearY - carFootprintH * 0.50f),
                size = Size(carFootprintW * 0.56f, carFootprintH)
            )
        }

        val amberAlpha = maxOf(floorGlow.leftIndicatorAlpha, floorGlow.rightIndicatorAlpha)
        if (amberAlpha > 0.02f) {
            val sideSign = when {
                floorGlow.leftIndicatorAlpha > 0.02f && floorGlow.rightIndicatorAlpha > 0.02f -> 0f
                floorGlow.leftIndicatorAlpha > 0.02f -> 1f
                else -> -1f
            }
            val indX = carCenterX + sideSign * fwdDy * carFootprintW * 0.45f
            val indY = carFloorY + carFootprintH * 0.14f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF59E0B).copy(alpha = 0.22f * amberAlpha),
                        Color.Transparent
                    ),
                    center = Offset(indX, indY),
                    radius = carFootprintW * 0.28f
                ),
                topLeft = Offset(indX - carFootprintW * 0.28f, indY - carFootprintH * 0.45f),
                size = Size(carFootprintW * 0.56f, carFootprintH * 0.90f)
            )
        }

        // 7. Soft contact shadow directly under the Saipa Quick chassis
        val shadowW = carFootprintW * 0.78f
        val shadowH = carFootprintH * 0.58f
        withTransform({
            translate(left = carCenterX, top = carFloorY)
        }) {
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = stage.shadowAlpha),
                        Color.Black.copy(alpha = stage.shadowAlpha * 0.42f),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = shadowW * 0.52f
                ),
                topLeft = Offset(-shadowW * 0.5f, -shadowH * 0.5f),
                size = Size(shadowW, shadowH)
            )
        }
    }
}

private fun resolveShowroomColors(
    palette: ThemePalette,
    isDaylight: Boolean,
    primary: Color,
    secondary: Color
): ShowroomPaletteColors {
    if (isDaylight || palette == ThemePalette.DAYLIGHT_SILVER) {
        val rim = if (palette == ThemePalette.CUSTOM_ACCENT) primary else Color(0xFF0284C7)
        return ShowroomPaletteColors(
            ceilingTop = Color(0xFFEAF0F7),
            horizonWall = Color(0xFFD6E0EC),
            floorTop = Color(0xFFBAC6D6),
            floorBottom = Color(0xFF94A3B8),
            rimGlow = rim,
            secondaryRim = Color(0xFF38BDF8),
            turntableRing = Color(0xFF475569),
            shadowAlpha = 0.48f
        )
    }
    return when (palette) {
        ThemePalette.OBSIDIAN_SPORT -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF08080C),
            horizonWall = Color(0xFF17131A),
            floorTop = Color(0xFF111117),
            floorBottom = Color(0xFF060609),
            rimGlow = Color(0xFFFF4D2D),
            secondaryRim = Color(0xFF38BDF8),
            turntableRing = Color(0xFFFF6B4A),
            shadowAlpha = 0.65f
        )
        ThemePalette.ROYAL_SAPPHIRE -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF040916),
            horizonWall = Color(0xFF0E1B3A),
            floorTop = Color(0xFF09132B),
            floorBottom = Color(0xFF040814),
            rimGlow = Color(0xFF60A5FA),
            secondaryRim = Color(0xFFFBBF24),
            turntableRing = Color(0xFF93C5FD),
            shadowAlpha = 0.64f
        )
        ThemePalette.CHAMPAGNE_TITANIUM -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF0B0A08),
            horizonWall = Color(0xFF1F1B14),
            floorTop = Color(0xFF15120D),
            floorBottom = Color(0xFF080705),
            rimGlow = Color(0xFFE5B975),
            secondaryRim = Color(0xFF94A3B8),
            turntableRing = Color(0xFFE5B975),
            shadowAlpha = 0.64f
        )
        ThemePalette.CARBON_AMBER -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF07080B),
            horizonWall = Color(0xFF181A20),
            floorTop = Color(0xFF101318),
            floorBottom = Color(0xFF06070A),
            rimGlow = Color(0xFFF59E0B),
            secondaryRim = Color(0xFF38BDF8),
            turntableRing = Color(0xFFFBBF24),
            shadowAlpha = 0.64f
        )
        ThemePalette.EMERALD_DRIVE -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF04110E),
            horizonWall = Color(0xFF0C2A22),
            floorTop = Color(0xFF081D18),
            floorBottom = Color(0xFF030D0A),
            rimGlow = Color(0xFF10B981),
            secondaryRim = Color(0xFF34D399),
            turntableRing = Color(0xFF34D399),
            shadowAlpha = 0.62f
        )
        ThemePalette.CUSTOM_ACCENT -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF070B13),
            horizonWall = Color(0xFF121C2C),
            floorTop = Color(0xFF0D1420),
            floorBottom = Color(0xFF05080E),
            rimGlow = primary,
            secondaryRim = secondary,
            turntableRing = primary,
            shadowAlpha = 0.62f
        )
        ThemePalette.MIDNIGHT_LUXURY, ThemePalette.DAYLIGHT_SILVER -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF060B14),
            horizonWall = Color(0xFF101D33),
            floorTop = Color(0xFF0B1526),
            floorBottom = Color(0xFF050912),
            rimGlow = Color(0xFF38BDF8),
            secondaryRim = Color(0xFFF59E0B),
            turntableRing = Color(0xFF38BDF8),
            shadowAlpha = 0.64f
        )
    }
}
