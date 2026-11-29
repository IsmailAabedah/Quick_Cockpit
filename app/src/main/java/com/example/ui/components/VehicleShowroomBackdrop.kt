package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import com.example.model.ThemePalette
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.vehicle.sprite.FloorLightingGlow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private data class ShowroomPaletteColors(
    val ceilingTop: Color,
    val wallUpper: Color,
    val horizonWall: Color,
    val coveWash: Color,
    val floorTop: Color,
    val floorBottom: Color,
    val turntableCenter: Color,
    val turntableEdge: Color,
    val wallRibColor: Color,
    val softboxCore: Color,
    val rimGlow: Color,
    val secondaryRim: Color,
    val turntableRing: Color,
    val contactShadowAlpha: Float,
    val floorSheenAlpha: Float
)

/**
 * Photorealistic automotive studio cyclorama & turntable backdrop.
 * Adapts to all 8 ThemePalettes and both Day/Night modes so the Pearl White / Gloss Black
 * Saipa Quick stands out with crisp silhouette separation, grounded contact shadows,
 * architectural depth, and live floor light reflections.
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

        val horizonY = h * 0.56f
        val carCenterX = w * 0.50f
        val carFloorY = h * 0.735f
        val carFootprintW = minOf(w * 0.78f, h * 1.26f)
        val carFootprintH = carFootprintW * 0.255f

        // 1. Curved studio cyclorama sweep (seamless ceiling -> wall -> curved cove -> showroom floor)
        drawRect(
            brush = Brush.verticalGradient(
                0.00f to stage.ceilingTop,
                0.28f to stage.wallUpper,
                0.52f to stage.horizonWall,
                0.56f to stage.coveWash,
                0.63f to stage.floorTop,
                1.00f to stage.floorBottom
            ),
            topLeft = Offset.Zero,
            size = Size(w, h)
        )

        // 2. Subtle architectural acoustic studio wall ribs receding left/right behind the vehicle
        val ribOffsets = floatArrayOf(-0.41f, -0.29f, -0.17f, 0.17f, 0.29f, 0.41f)
        for (relX in ribOffsets) {
            val rx = carCenterX + w * relX
            val distFactor = 1f - (abs(relX) / 0.5f).coerceIn(0f, 1f)
            val ribAlpha = (if (themeSpec.isDaylight) 0.11f else 0.18f) * (0.45f + 0.55f * distFactor)
            val ribW = maxOf(2f, w * 0.008f)
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.22f to stage.wallRibColor.copy(alpha = ribAlpha),
                    0.85f to stage.wallRibColor.copy(alpha = ribAlpha * 0.75f),
                    1.0f to Color.Transparent
                ),
                topLeft = Offset(rx - ribW * 0.5f, h * 0.04f),
                size = Size(ribW, horizonY - h * 0.05f)
            )
            // Subtle rim edge highlight along inner side of each rib
            val edgeX = if (relX < 0f) rx + ribW * 0.5f else rx - ribW * 0.5f
            drawLine(
                brush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.35f to stage.rimGlow.copy(alpha = ribAlpha * 0.55f),
                    1.0f to Color.Transparent
                ),
                start = Offset(edgeX, h * 0.07f),
                end = Offset(edgeX, horizonY - h * 0.02f),
                strokeWidth = 1f
            )
        }

        // 3. Atmospheric volumetric key-light halo behind the cabin silhouette
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.rimGlow.copy(alpha = if (themeSpec.isDaylight) 0.16f else 0.25f),
                    stage.secondaryRim.copy(alpha = if (themeSpec.isDaylight) 0.07f else 0.10f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, horizonY * 0.78f),
                radius = maxOf(w, h) * 0.60f
            )
        )

        // 4. Overhead automotive studio softbox canopy (trapezoidal ceiling diffuser rig)
        val canopyTopW = w * 0.56f
        val canopyBotW = w * 0.38f
        val canopyTopY = h * 0.015f
        val canopyBotY = h * 0.115f
        val canopyPath = Path().apply {
            moveTo(carCenterX - canopyTopW * 0.5f, canopyTopY)
            lineTo(carCenterX + canopyTopW * 0.5f, canopyTopY)
            lineTo(carCenterX + canopyBotW * 0.5f, canopyBotY)
            lineTo(carCenterX - canopyBotW * 0.5f, canopyBotY)
            close()
        }
        // Softbox ambient wash on upper ceiling
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.softboxCore.copy(alpha = if (themeSpec.isDaylight) 0.28f else 0.18f),
                    stage.rimGlow.copy(alpha = if (themeSpec.isDaylight) 0.08f else 0.07f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, canopyBotY * 0.65f),
                radius = w * 0.42f
            ),
            topLeft = Offset(carCenterX - w * 0.42f, -h * 0.06f),
            size = Size(w * 0.84f, h * 0.28f)
        )
        drawPath(
            path = canopyPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    stage.softboxCore.copy(alpha = if (themeSpec.isDaylight) 0.34f else 0.20f),
                    stage.softboxCore.copy(alpha = if (themeSpec.isDaylight) 0.12f else 0.06f)
                ),
                startY = canopyTopY,
                endY = canopyBotY
            )
        )
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    stage.softboxCore.copy(alpha = if (themeSpec.isDaylight) 0.55f else 0.35f),
                    Color.Transparent
                )
            ),
            start = Offset(carCenterX - canopyBotW * 0.52f, canopyBotY),
            end = Offset(carCenterX + canopyBotW * 0.52f, canopyBotY),
            strokeWidth = 1.6f
        )

        // 5. Recessed cyclorama cove LED band along horizonY (soft bloom + crisp hairline)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    stage.rimGlow.copy(alpha = if (themeSpec.isDaylight) 0.10f else 0.18f),
                    Color.Transparent
                ),
                startY = horizonY - h * 0.055f,
                endY = horizonY + h * 0.055f
            ),
            topLeft = Offset(0f, horizonY - h * 0.055f),
            size = Size(w, h * 0.11f)
        )
        drawLine(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    stage.turntableRing.copy(alpha = if (themeSpec.isDaylight) 0.26f else 0.40f),
                    stage.rimGlow.copy(alpha = if (themeSpec.isDaylight) 0.38f else 0.62f),
                    stage.turntableRing.copy(alpha = if (themeSpec.isDaylight) 0.26f else 0.40f),
                    Color.Transparent
                )
            ),
            start = Offset(w * 0.05f, horizonY),
            end = Offset(w * 0.95f, horizonY),
            strokeWidth = 1.6f
        )

        // 6. Polished epoxy showroom floor specular reflection band
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.softboxCore.copy(alpha = stage.floorSheenAlpha),
                    stage.rimGlow.copy(alpha = stage.floorSheenAlpha * 0.45f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, carFloorY + carFootprintH * 0.15f),
                radius = carFootprintW * 0.72f
            ),
            topLeft = Offset(carCenterX - carFootprintW * 0.72f, horizonY),
            size = Size(carFootprintW * 1.44f, (h - horizonY) * 0.95f)
        )

        // 7. Grounded 3D Automotive Turntable Platform (bevel drop shadow + brushed platter + LED rim + degree ticks)
        val outerRingW = carFootprintW * 1.14f
        val outerRingH = carFootprintH * 1.24f

        // Plinth outer drop shadow (gives real 3D height above floor)
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Black.copy(alpha = if (themeSpec.isDaylight) 0.26f else 0.52f),
                    Color.Black.copy(alpha = if (themeSpec.isDaylight) 0.10f else 0.22f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, carFloorY + outerRingH * 0.08f),
                radius = outerRingW * 0.56f
            ),
            topLeft = Offset(carCenterX - outerRingW * 0.55f, carFloorY - outerRingH * 0.45f),
            size = Size(outerRingW * 1.10f, outerRingH * 1.14f)
        )

        // Turntable platter deck fill
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.turntableCenter,
                    stage.turntableEdge
                ),
                center = Offset(carCenterX, carFloorY),
                radius = outerRingW * 0.52f
            ),
            topLeft = Offset(carCenterX - outerRingW * 0.5f, carFloorY - outerRingH * 0.5f),
            size = Size(outerRingW, outerRingH)
        )

        // Outer LED cove halo around turntable rim
        drawOval(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    stage.turntableRing.copy(alpha = 0.08f),
                    stage.rimGlow.copy(alpha = if (themeSpec.isDaylight) 0.28f else 0.45f),
                    stage.turntableRing.copy(alpha = 0.08f)
                )
            ),
            topLeft = Offset(carCenterX - outerRingW * 0.5f, carFloorY - outerRingH * 0.5f),
            size = Size(outerRingW, outerRingH),
            style = Stroke(width = 4.5f)
        )
        // Crisp brushed metallic turntable bevel ring
        drawOval(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    stage.turntableRing.copy(alpha = 0.16f),
                    stage.turntableRing.copy(alpha = if (themeSpec.isDaylight) 0.55f else 0.72f),
                    stage.turntableRing.copy(alpha = 0.16f)
                )
            ),
            topLeft = Offset(carCenterX - outerRingW * 0.5f, carFloorY - outerRingH * 0.5f),
            size = Size(outerRingW, outerRingH),
            style = Stroke(width = 1.6f)
        )

        // Inner platter groove + 360° cardinal/step ticks (subtle interactive rotation cues)
        val innerRingW = carFootprintW * 0.89f
        val innerRingH = carFootprintH * 0.90f
        drawOval(
            color = stage.rimGlow.copy(alpha = if (themeSpec.isDaylight) 0.15f else 0.22f),
            topLeft = Offset(carCenterX - innerRingW * 0.5f, carFloorY - innerRingH * 0.5f),
            size = Size(innerRingW, innerRingH),
            style = Stroke(width = 1.1f)
        )
        for (deg in 0 until 360 step 15) {
            val rad = deg * PI / 180.0
            val isCardinal = deg % 90 == 0
            val tickInnerScale = if (isCardinal) 0.945f else 0.972f
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val x1 = carCenterX + cosA * outerRingW * 0.5f * tickInnerScale
            val y1 = carFloorY + sinA * outerRingH * 0.5f * tickInnerScale
            val x2 = carCenterX + cosA * outerRingW * 0.5f * 0.996f
            val y2 = carFloorY + sinA * outerRingH * 0.5f * 0.996f
            val frontDepthAlpha = (0.35f + 0.65f * ((sinA + 1f) * 0.5f))
            drawLine(
                color = stage.turntableRing.copy(
                    alpha = (if (isCardinal) 0.45f else 0.22f) * frontDepthAlpha
                ),
                start = Offset(x1, y1),
                end = Offset(x2, y2),
                strokeWidth = if (isCardinal) 1.8f else 1.0f,
                cap = StrokeCap.Round
            )
        }

        // 8. Live floor light reflections synced with vehicle angle & lamps
        val angleRad = (floorGlow.facingAngleDeg * PI / 180.0)
        // 0° = front toward viewer-down, 90° = driver left
        val fwdDx = -sin(angleRad).toFloat()
        val fwdDy = cos(angleRad).toFloat() * 0.34f

        if (floorGlow.headlightAlpha > 0.01f || floorGlow.frontFogAlpha > 0.01f) {
            val headX = carCenterX + fwdDx * carFootprintW * 0.45f
            val headY = carFloorY + fwdDy * carFootprintW * 0.45f
            val beamCol = if (floorGlow.frontFogAlpha > 0.01f && floorGlow.headlightAlpha < 0.35f) {
                Color(0xFFFDE047)
            } else {
                Color(0xFFE0F2FE)
            }
            val headIntensity = maxOf(floorGlow.headlightAlpha, floorGlow.frontFogAlpha * 0.65f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        beamCol.copy(alpha = (0.32f * headIntensity).coerceIn(0f, 0.38f)),
                        Color.Transparent
                    ),
                    center = Offset(headX, headY),
                    radius = carFootprintW * 0.38f
                ),
                topLeft = Offset(headX - carFootprintW * 0.38f, headY - carFootprintH * 0.62f),
                size = Size(carFootprintW * 0.76f, carFootprintH * 1.24f)
            )
        }

        if (floorGlow.rearAlpha > 0.01f) {
            val rearX = carCenterX - fwdDx * carFootprintW * 0.43f
            val rearY = carFloorY - fwdDy * carFootprintW * 0.43f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFEF4444).copy(alpha = (0.30f * floorGlow.rearAlpha).coerceIn(0f, 0.34f)),
                        Color.Transparent
                    ),
                    center = Offset(rearX, rearY),
                    radius = carFootprintW * 0.29f
                ),
                topLeft = Offset(rearX - carFootprintW * 0.29f, rearY - carFootprintH * 0.50f),
                size = Size(carFootprintW * 0.58f, carFootprintH)
            )
        }

        val amberAlpha = maxOf(floorGlow.leftIndicatorAlpha, floorGlow.rightIndicatorAlpha)
        if (amberAlpha > 0.02f) {
            val sideSign = when {
                floorGlow.leftIndicatorAlpha > 0.02f && floorGlow.rightIndicatorAlpha > 0.02f -> 0f
                floorGlow.leftIndicatorAlpha > 0.02f -> 1f
                else -> -1f
            }
            val indX = carCenterX + sideSign * fwdDy * carFootprintW * 0.44f
            val indY = carFloorY + carFootprintH * 0.14f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF59E0B).copy(alpha = 0.24f * amberAlpha),
                        Color.Transparent
                    ),
                    center = Offset(indX, indY),
                    radius = carFootprintW * 0.28f
                ),
                topLeft = Offset(indX - carFootprintW * 0.28f, indY - carFootprintH * 0.45f),
                size = Size(carFootprintW * 0.56f, carFootprintH * 0.90f)
            )
        }

        // 9. Multi-stage ambient occlusion contact shadow scaled naturally with vehicle orientation
        val sideFactor = abs(sin(angleRad)).toFloat() // 1 at 90°/270° (wide side), 0 at 0°/180° (narrow front/rear)
        val shadowW = carFootprintW * (0.58f + 0.24f * sideFactor)
        val shadowH = carFootprintH * (0.64f - 0.10f * sideFactor)
        withTransform({
            translate(left = carCenterX, top = carFloorY + carFootprintH * 0.02f)
        }) {
            // Soft outer chassis penumbra
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = stage.contactShadowAlpha * 0.65f),
                        Color.Black.copy(alpha = stage.contactShadowAlpha * 0.22f),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = shadowW * 0.56f
                ),
                topLeft = Offset(-shadowW * 0.56f, -shadowH * 0.60f),
                size = Size(shadowW * 1.12f, shadowH * 1.20f)
            )
            // Tight underbody ambient-occlusion core
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = stage.contactShadowAlpha),
                        Color.Black.copy(alpha = stage.contactShadowAlpha * 0.45f),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = shadowW * 0.44f
                ),
                topLeft = Offset(-shadowW * 0.44f, -shadowH * 0.40f),
                size = Size(shadowW * 0.88f, shadowH * 0.80f)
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
    if (isDaylight) {
        // Architectural daylight studio concrete/plaster tuned per theme so Pearl White car pops cleanly
        return when (palette) {
            ThemePalette.OBSIDIAN_SPORT -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD6DCE5),
                wallUpper = Color(0xFFC9D0DC),
                horizonWall = Color(0xFFBAC3D1),
                coveWash = Color(0xFFAAB4C4),
                floorTop = Color(0xFF939EAE),
                floorBottom = Color(0xFF717D8E),
                turntableCenter = Color(0xFF9BA6B6),
                turntableEdge = Color(0xFF7D899B),
                wallRibColor = Color(0xFF8C97A8),
                softboxCore = Color(0xFFF8FAFC),
                rimGlow = Color(0xFFDC2626),
                secondaryRim = Color(0xFF0284C7),
                turntableRing = Color(0xFF475569),
                contactShadowAlpha = 0.52f,
                floorSheenAlpha = 0.22f
            )
            ThemePalette.ROYAL_SAPPHIRE -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD8E2F2),
                wallUpper = Color(0xFFC8D6EB),
                horizonWall = Color(0xFFB5C7E0),
                coveWash = Color(0xFFA2B8D6),
                floorTop = Color(0xFF8CA4C4),
                floorBottom = Color(0xFF6A83A6),
                turntableCenter = Color(0xFF95ACC9),
                turntableEdge = Color(0xFF748DAE),
                wallRibColor = Color(0xFF7D95B8),
                softboxCore = Color(0xFFF0F7FF),
                rimGlow = Color(0xFF2563EB),
                secondaryRim = Color(0xFFD97706),
                turntableRing = Color(0xFF1E40AF),
                contactShadowAlpha = 0.50f,
                floorSheenAlpha = 0.24f
            )
            ThemePalette.CHAMPAGNE_TITANIUM -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFE5DFD5),
                wallUpper = Color(0xFFD7CFC2),
                horizonWall = Color(0xFFC6BCAC),
                coveWash = Color(0xFFB5AA98),
                floorTop = Color(0xFFA09482),
                floorBottom = Color(0xFF7C7060),
                turntableCenter = Color(0xFFA99D8B),
                turntableEdge = Color(0xFF877B69),
                wallRibColor = Color(0xFF8F8372),
                softboxCore = Color(0xFFFFFAF2),
                rimGlow = Color(0xFFB45309),
                secondaryRim = Color(0xFF475569),
                turntableRing = Color(0xFF92400E),
                contactShadowAlpha = 0.52f,
                floorSheenAlpha = 0.22f
            )
            ThemePalette.CARBON_AMBER -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFDCE0E5),
                wallUpper = Color(0xFFCDD3DA),
                horizonWall = Color(0xFFBDC5CE),
                coveWash = Color(0xFFABB4C0),
                floorTop = Color(0xFF96A0AC),
                floorBottom = Color(0xFF737E8B),
                turntableCenter = Color(0xFF9EA8B4),
                turntableEdge = Color(0xFF7D8896),
                wallRibColor = Color(0xFF8993A0),
                softboxCore = Color(0xFFFFFBEB),
                rimGlow = Color(0xFFD97706),
                secondaryRim = Color(0xFF0284C7),
                turntableRing = Color(0xFFB45309),
                contactShadowAlpha = 0.52f,
                floorSheenAlpha = 0.23f
            )
            ThemePalette.EMERALD_DRIVE -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD5E4DF),
                wallUpper = Color(0xFFC4D8D1),
                horizonWall = Color(0xFFB1C9C1),
                coveWash = Color(0xFF9DBAB0),
                floorTop = Color(0xFF86A69B),
                floorBottom = Color(0xFF638579),
                turntableCenter = Color(0xFF90AFA4),
                turntableEdge = Color(0xFF6E8F84),
                wallRibColor = Color(0xFF78998E),
                softboxCore = Color(0xFFF2FBF7),
                rimGlow = Color(0xFF059669),
                secondaryRim = Color(0xFF0D9488),
                turntableRing = Color(0xFF047857),
                contactShadowAlpha = 0.50f,
                floorSheenAlpha = 0.22f
            )
            ThemePalette.CUSTOM_ACCENT -> {
                val baseWall = lerp(Color(0xFFC8D2DF), primary, 0.14f)
                val baseFloor = lerp(Color(0xFF8795A8), primary, 0.16f)
                ShowroomPaletteColors(
                    ceilingTop = lerp(Color(0xFFDCE4EE), primary, 0.10f),
                    wallUpper = baseWall,
                    horizonWall = lerp(Color(0xFFB8C4D4), primary, 0.18f),
                    coveWash = lerp(Color(0xFFA3B1C4), primary, 0.22f),
                    floorTop = baseFloor,
                    floorBottom = lerp(Color(0xFF677588), primary, 0.18f),
                    turntableCenter = lerp(Color(0xFF93A1B4), primary, 0.14f),
                    turntableEdge = lerp(Color(0xFF738194), primary, 0.18f),
                    wallRibColor = lerp(Color(0xFF8594A8), primary, 0.16f),
                    softboxCore = Color(0xFFF8FAFC),
                    rimGlow = primary,
                    secondaryRim = secondary,
                    turntableRing = primary,
                    contactShadowAlpha = 0.50f,
                    floorSheenAlpha = 0.22f
                )
            }
            ThemePalette.MIDNIGHT_LUXURY, ThemePalette.DAYLIGHT_SILVER -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFDCE5F0),
                wallUpper = Color(0xFFCCD8E6),
                horizonWall = Color(0xFFB9C8DA),
                coveWash = Color(0xFFA6B8CC),
                floorTop = Color(0xFF91A3B8),
                floorBottom = Color(0xFF6E8096),
                turntableCenter = Color(0xFF9BAEC2),
                turntableEdge = Color(0xFF7B8FA6),
                wallRibColor = Color(0xFF8498B0),
                softboxCore = Color(0xFFF8FBFF),
                rimGlow = Color(0xFF0284C7),
                secondaryRim = Color(0xFFD97706),
                turntableRing = Color(0xFF334155),
                contactShadowAlpha = 0.50f,
                floorSheenAlpha = 0.24f
            )
        }
    }

    // Night luxury showroom studios — mid-dark charcoal/navy cyclorama wall preserves black roof contrast
    return when (palette) {
        ThemePalette.OBSIDIAN_SPORT -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF090A10),
            wallUpper = Color(0xFF151621),
            horizonWall = Color(0xFF201A24),
            coveWash = Color(0xFF1B151D),
            floorTop = Color(0xFF13131B),
            floorBottom = Color(0xFF06070B),
            turntableCenter = Color(0xFF1D1D28),
            turntableEdge = Color(0xFF0E0F15),
            wallRibColor = Color(0xFF2B2838),
            softboxCore = Color(0xFFE2E8F0),
            rimGlow = Color(0xFFFF4D2D),
            secondaryRim = Color(0xFF38BDF8),
            turntableRing = Color(0xFFFF6B4A),
            contactShadowAlpha = 0.72f,
            floorSheenAlpha = 0.14f
        )
        ThemePalette.ROYAL_SAPPHIRE -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF050A18),
            wallUpper = Color(0xFF0F1B36),
            horizonWall = Color(0xFF18294F),
            coveWash = Color(0xFF122040),
            floorTop = Color(0xFF0B162F),
            floorBottom = Color(0xFF040814),
            turntableCenter = Color(0xFF142449),
            turntableEdge = Color(0xFF091228),
            wallRibColor = Color(0xFF213666),
            softboxCore = Color(0xFFE0F2FE),
            rimGlow = Color(0xFF60A5FA),
            secondaryRim = Color(0xFFFBBF24),
            turntableRing = Color(0xFF93C5FD),
            contactShadowAlpha = 0.70f,
            floorSheenAlpha = 0.16f
        )
        ThemePalette.CHAMPAGNE_TITANIUM -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF0D0B09),
            wallUpper = Color(0xFF1B1712),
            horizonWall = Color(0xFF28221A),
            coveWash = Color(0xFF211C15),
            floorTop = Color(0xFF16130E),
            floorBottom = Color(0xFF080705),
            turntableCenter = Color(0xFF231E17),
            turntableEdge = Color(0xFF110E0A),
            wallRibColor = Color(0xFF382F24),
            softboxCore = Color(0xFFFEF3C7),
            rimGlow = Color(0xFFE5B975),
            secondaryRim = Color(0xFF94A3B8),
            turntableRing = Color(0xFFE5B975),
            contactShadowAlpha = 0.72f,
            floorSheenAlpha = 0.15f
        )
        ThemePalette.CARBON_AMBER -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF080A0D),
            wallUpper = Color(0xFF14181F),
            horizonWall = Color(0xFF20252E),
            coveWash = Color(0xFF191D25),
            floorTop = Color(0xFF11151B),
            floorBottom = Color(0xFF06080B),
            turntableCenter = Color(0xFF1C212A),
            turntableEdge = Color(0xFF0D1016),
            wallRibColor = Color(0xFF2B323E),
            softboxCore = Color(0xFFFEF3C7),
            rimGlow = Color(0xFFF59E0B),
            secondaryRim = Color(0xFF38BDF8),
            turntableRing = Color(0xFFFBBF24),
            contactShadowAlpha = 0.72f,
            floorSheenAlpha = 0.14f
        )
        ThemePalette.EMERALD_DRIVE -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF04110E),
            wallUpper = Color(0xFF0B221C),
            horizonWall = Color(0xFF12352C),
            coveWash = Color(0xFF0D2922),
            floorTop = Color(0xFF091E19),
            floorBottom = Color(0xFF030D0A),
            turntableCenter = Color(0xFF102E26),
            turntableEdge = Color(0xFF071713),
            wallRibColor = Color(0xFF1B473C),
            softboxCore = Color(0xFFD1FAE5),
            rimGlow = Color(0xFF10B981),
            secondaryRim = Color(0xFF34D399),
            turntableRing = Color(0xFF34D399),
            contactShadowAlpha = 0.70f,
            floorSheenAlpha = 0.14f
        )
        ThemePalette.CUSTOM_ACCENT -> {
            val tintWall = lerp(Color(0xFF17202F), primary, 0.22f)
            val tintFloor = lerp(Color(0xFF0D1420), primary, 0.16f)
            ShowroomPaletteColors(
                ceilingTop = lerp(Color(0xFF070B13), primary, 0.10f),
                wallUpper = lerp(Color(0xFF111927), primary, 0.16f),
                horizonWall = tintWall,
                coveWash = lerp(Color(0xFF121C2C), primary, 0.24f),
                floorTop = tintFloor,
                floorBottom = Color(0xFF05080E),
                turntableCenter = lerp(Color(0xFF162133), primary, 0.20f),
                turntableEdge = Color(0xFF090F1A),
                wallRibColor = lerp(Color(0xFF223047), primary, 0.22f),
                softboxCore = Color(0xFFF1F5F9),
                rimGlow = primary,
                secondaryRim = secondary,
                turntableRing = primary,
                contactShadowAlpha = 0.70f,
                floorSheenAlpha = 0.15f
            )
        }
        ThemePalette.MIDNIGHT_LUXURY, ThemePalette.DAYLIGHT_SILVER -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF060B15),
            wallUpper = Color(0xFF101C30),
            horizonWall = Color(0xFF182844),
            coveWash = Color(0xFF122038),
            floorTop = Color(0xFF0C1628),
            floorBottom = Color(0xFF050912),
            turntableCenter = Color(0xFF14233C),
            turntableEdge = Color(0xFF08101E),
            wallRibColor = Color(0xFF203456),
            softboxCore = Color(0xFFE0F2FE),
            rimGlow = Color(0xFF38BDF8),
            secondaryRim = Color(0xFFF59E0B),
            turntableRing = Color(0xFF38BDF8),
            contactShadowAlpha = 0.70f,
            floorSheenAlpha = 0.15f
        )
    }
}
