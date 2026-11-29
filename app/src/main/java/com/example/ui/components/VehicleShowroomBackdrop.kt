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
    val backdropUpper: Color,
    val backdropHorizon: Color,
    val floorNear: Color,
    val floorDeep: Color,
    val podiumTop: Color,
    val podiumEdge: Color,
    val podiumSeam: Color,
    val studioFillLight: Color,
    val accentTint: Color,
    val secondaryTint: Color,
    val softboxTint: Color,
    val ambientOcclusionAlpha: Float,
    val tireContactAlpha: Float,
    val floorBounceAlpha: Float
)

/**
 * Grounded luxury automotive studio cyclorama & concrete showroom backdrop.
 * Matches the exact 640x400 fitted sprite frame rectangle of [VehicleSpriteCanvasView]
 * so the horizon, studio floor plane, subtle sunken showroom plinth, and multi-pass
 * tire/underbody contact shadows anchor the Saipa Quick firmly to the ground at any angle
 * across all 8 ThemePalettes and both Day/Night modes.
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

        // Mirror VehicleSpriteCanvasView.computeFittedFrameRect() exactly so shadows & floor align with tires
        val spriteAspect = 640f / 400f
        val availW = w * 0.96f
        val availH = h * 0.94f
        val fitW: Float
        val fitH: Float
        if (availW / availH > spriteAspect) {
            fitH = availH
            fitW = fitH * spriteAspect
        } else {
            fitW = availW
            fitH = fitW / spriteAspect
        }
        val fitLeft = (w - fitW) * 0.5f
        val fitTop = (h - fitH) * 0.52f

        val carCenterX = fitLeft + fitW * 0.50f
        // Optical horizon matches the 3D render camera elevation (just behind lower beltline)
        val horizonY = (fitTop + fitH * 0.58f).coerceIn(h * 0.36f, h * 0.64f)
        // Tire-ground contact line measured directly from 640x400 orbit sprites (~y=314/400 = 0.785)
        val groundPlaneY = (fitTop + fitH * 0.775f).coerceIn(horizonY + h * 0.08f, h * 0.90f)
        val centerChassisY = fitTop + fitH * 0.52f

        // 1. Seamless studio infinity cyclorama (no harsh horizon edge — smooth curved wall-to-floor sweep)
        drawRect(
            brush = Brush.verticalGradient(
                0.00f to stage.ceilingTop,
                0.28f to stage.backdropUpper,
                0.54f to stage.backdropHorizon,
                0.68f to stage.floorNear,
                1.00f to stage.floorDeep
            ),
            topLeft = Offset.Zero,
            size = Size(w, h)
        )

        // 2. Soft architectural back-wall studio fill light behind cabin (separates black roof & pillars cleanly)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.studioFillLight.copy(alpha = if (themeSpec.isDaylight) 0.42f else 0.52f),
                    stage.accentTint.copy(alpha = if (themeSpec.isDaylight) 0.08f else 0.14f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, centerChassisY),
                radius = maxOf(fitW * 0.66f, h * 0.52f)
            )
        )

        // 3. Subtle overhead studio softbox skylight wash (soft natural top falloff, never harsh vector shapes)
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.softboxTint.copy(alpha = if (themeSpec.isDaylight) 0.34f else 0.16f),
                    stage.secondaryTint.copy(alpha = if (themeSpec.isDaylight) 0.06f else 0.05f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, h * 0.06f),
                radius = w * 0.52f
            ),
            topLeft = Offset(carCenterX - w * 0.52f, -h * 0.16f),
            size = Size(w * 1.04f, h * 0.44f)
        )

        // 4. Soft studio edge vignette framing the garage scene naturally
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.Transparent,
                    Color.Black.copy(alpha = if (themeSpec.isDaylight) 0.14f else 0.34f)
                ),
                center = Offset(carCenterX, h * 0.50f),
                radius = maxOf(w, h) * 0.74f
            )
        )

        // 5. Realistic satin showroom floor light pool under the vehicle (subtle bounce from overhead softbox)
        val floorPoolW = fitW * 1.08f
        val floorPoolH = fitH * 0.46f
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.softboxTint.copy(alpha = stage.floorBounceAlpha),
                    stage.accentTint.copy(alpha = stage.floorBounceAlpha * 0.38f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, groundPlaneY),
                radius = floorPoolW * 0.52f
            ),
            topLeft = Offset(carCenterX - floorPoolW * 0.5f, groundPlaneY - floorPoolH * 0.44f),
            size = Size(floorPoolW, floorPoolH)
        )

        // 6. Grounded architectural showroom floor plinth (matte-satin stone pad seated flush at tire contact plane)
        val angleRad = (floorGlow.facingAngleDeg * PI / 180.0)
        val sideFactor = abs(sin(angleRad)).toFloat() // 1 = side profile (90/270), 0 = front/rear (0/180)
        val plinthW = fitW * 0.92f
        val plinthH = fitH * 0.25f
        val plinthCenterY = groundPlaneY - fitH * 0.018f

        // Subtle dark bevel shadow under sunken turntable seam
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Black.copy(alpha = if (themeSpec.isDaylight) 0.16f else 0.38f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, plinthCenterY + plinthH * 0.04f),
                radius = plinthW * 0.53f
            ),
            topLeft = Offset(carCenterX - plinthW * 0.52f, plinthCenterY - plinthH * 0.47f),
            size = Size(plinthW * 1.04f, plinthH * 1.04f)
        )

        // Satin floor pad surface
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.podiumTop,
                    stage.podiumEdge
                ),
                center = Offset(carCenterX, plinthCenterY - plinthH * 0.08f),
                radius = plinthW * 0.52f
            ),
            topLeft = Offset(carCenterX - plinthW * 0.50f, plinthCenterY - plinthH * 0.50f),
            size = Size(plinthW, plinthH)
        )

        // Restraint metallic/stone hairline bevel around plinth perimeter (catches light mostly in front)
        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(
                    stage.podiumSeam.copy(alpha = if (themeSpec.isDaylight) 0.18f else 0.14f),
                    stage.podiumSeam.copy(alpha = if (themeSpec.isDaylight) 0.36f else 0.34f)
                ),
                startY = plinthCenterY - plinthH * 0.50f,
                endY = plinthCenterY + plinthH * 0.50f
            ),
            topLeft = Offset(carCenterX - plinthW * 0.50f, plinthCenterY - plinthH * 0.50f),
            size = Size(plinthW, plinthH),
            style = Stroke(width = 1.4f)
        )

        // 7. Live lamp floor projections synced with vehicle orientation & exterior lights
        val fwdDx = -sin(angleRad).toFloat()
        val fwdDy = cos(angleRad).toFloat() * 0.32f

        if (floorGlow.headlightAlpha > 0.01f || floorGlow.frontFogAlpha > 0.01f) {
            val headX = carCenterX + fwdDx * fitW * 0.40f
            val headY = plinthCenterY + fwdDy * fitW * 0.36f
            val beamCol = if (floorGlow.frontFogAlpha > 0.01f && floorGlow.headlightAlpha < 0.35f) {
                Color(0xFFFDE047)
            } else {
                Color(0xFFE0F2FE)
            }
            val headIntensity = maxOf(floorGlow.headlightAlpha, floorGlow.frontFogAlpha * 0.65f)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        beamCol.copy(alpha = (0.28f * headIntensity).coerceIn(0f, 0.34f)),
                        Color.Transparent
                    ),
                    center = Offset(headX, headY),
                    radius = fitW * 0.35f
                ),
                topLeft = Offset(headX - fitW * 0.35f, headY - plinthH * 0.55f),
                size = Size(fitW * 0.70f, plinthH * 1.10f)
            )
        }

        if (floorGlow.rearAlpha > 0.01f) {
            val rearX = carCenterX - fwdDx * fitW * 0.39f
            val rearY = plinthCenterY - fwdDy * fitW * 0.35f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFEF4444).copy(alpha = (0.26f * floorGlow.rearAlpha).coerceIn(0f, 0.32f)),
                        Color.Transparent
                    ),
                    center = Offset(rearX, rearY),
                    radius = fitW * 0.27f
                ),
                topLeft = Offset(rearX - fitW * 0.27f, rearY - plinthH * 0.45f),
                size = Size(fitW * 0.54f, plinthH * 0.90f)
            )
        }

        val amberAlpha = maxOf(floorGlow.leftIndicatorAlpha, floorGlow.rightIndicatorAlpha)
        if (amberAlpha > 0.02f) {
            val sideSign = when {
                floorGlow.leftIndicatorAlpha > 0.02f && floorGlow.rightIndicatorAlpha > 0.02f -> 0f
                floorGlow.leftIndicatorAlpha > 0.02f -> 1f
                else -> -1f
            }
            val indX = carCenterX + sideSign * fwdDy * fitW * 0.42f
            val indY = plinthCenterY + plinthH * 0.08f
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFF59E0B).copy(alpha = 0.22f * amberAlpha),
                        Color.Transparent
                    ),
                    center = Offset(indX, indY),
                    radius = fitW * 0.26f
                ),
                topLeft = Offset(indX - fitW * 0.26f, indY - plinthH * 0.42f),
                size = Size(fitW * 0.52f, plinthH * 0.84f)
            )
        }

        // 8. Heavy multi-pass tire & underbody contact shadow anchored right at groundPlaneY
        // Dynamic aspect scaling: compact square footprint at 0/180 deg, wide wheelbase footprint at 90/270 deg
        val bodyShadowW = fitW * (0.44f + 0.35f * sideFactor)
        val bodyShadowH = fitH * (0.145f - 0.025f * sideFactor)
        val shadowCenterY = groundPlaneY - fitH * 0.015f

        withTransform({
            translate(left = carCenterX, top = shadowCenterY)
        }) {
            // Soft outer floor shadow falloff
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = stage.ambientOcclusionAlpha * 0.72f),
                        Color.Black.copy(alpha = stage.ambientOcclusionAlpha * 0.26f),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = bodyShadowW * 0.62f
                ),
                topLeft = Offset(-bodyShadowW * 0.62f, -bodyShadowH * 0.72f),
                size = Size(bodyShadowW * 1.24f, bodyShadowH * 1.44f)
            )
            // Deep underbody chassis & tire-line occlusion core (eliminates floating illusion)
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = stage.tireContactAlpha),
                        Color.Black.copy(alpha = stage.tireContactAlpha * 0.60f),
                        Color.Transparent
                    ),
                    center = Offset.Zero,
                    radius = bodyShadowW * 0.47f
                ),
                topLeft = Offset(-bodyShadowW * 0.47f, -bodyShadowH * 0.42f),
                size = Size(bodyShadowW * 0.94f, bodyShadowH * 0.84f)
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
        // Architectural daylight gallery: cool/warm travertine & satin concrete with crisp contrast under white paint
        return when (palette) {
            ThemePalette.OBSIDIAN_SPORT -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD5DCE6),
                backdropUpper = Color(0xFFC7D0DC),
                backdropHorizon = Color(0xFFB8C2D1),
                floorNear = Color(0xFF9EA8B8),
                floorDeep = Color(0xFF7B8799),
                podiumTop = Color(0xFF96A1B2),
                podiumEdge = Color(0xFF818D9F),
                podiumSeam = Color(0xFFDC2626),
                studioFillLight = Color(0xFFE7ECF3),
                accentTint = Color(0xFFDC2626),
                secondaryTint = Color(0xFF0284C7),
                softboxTint = Color(0xFFFFFFFF),
                ambientOcclusionAlpha = 0.56f,
                tireContactAlpha = 0.78f,
                floorBounceAlpha = 0.22f
            )
            ThemePalette.ROYAL_SAPPHIRE -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD6E1F1),
                backdropUpper = Color(0xFFC5D4EA),
                backdropHorizon = Color(0xFFB3C5E0),
                floorNear = Color(0xFF96ACC9),
                floorDeep = Color(0xFF7289AA),
                podiumTop = Color(0xFF8FA5C4),
                podiumEdge = Color(0xFF7890B1),
                podiumSeam = Color(0xFF2563EB),
                studioFillLight = Color(0xFFEAF2FC),
                accentTint = Color(0xFF2563EB),
                secondaryTint = Color(0xFFD97706),
                softboxTint = Color(0xFFF8FBFF),
                ambientOcclusionAlpha = 0.56f,
                tireContactAlpha = 0.76f,
                floorBounceAlpha = 0.24f
            )
            ThemePalette.CHAMPAGNE_TITANIUM -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFE3DDD3),
                backdropUpper = Color(0xFFD5CDC0),
                backdropHorizon = Color(0xFFC4BAAB),
                floorNear = Color(0xFFA89D8D),
                floorDeep = Color(0xFF837868),
                podiumTop = Color(0xFFA09585),
                podiumEdge = Color(0xFF8A7F6E),
                podiumSeam = Color(0xFFB45309),
                studioFillLight = Color(0xFFF3EEE5),
                accentTint = Color(0xFFB45309),
                secondaryTint = Color(0xFF475569),
                softboxTint = Color(0xFFFFFCF7),
                ambientOcclusionAlpha = 0.58f,
                tireContactAlpha = 0.78f,
                floorBounceAlpha = 0.22f
            )
            ThemePalette.CARBON_AMBER -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFDADEE4),
                backdropUpper = Color(0xFFCBCFD7),
                backdropHorizon = Color(0xFFBCC2CC),
                floorNear = Color(0xFFA0A7B3),
                floorDeep = Color(0xFF7B8390),
                podiumTop = Color(0xFF989FAD),
                podiumEdge = Color(0xFF828A98),
                podiumSeam = Color(0xFFD97706),
                studioFillLight = Color(0xFFECEFF4),
                accentTint = Color(0xFFD97706),
                secondaryTint = Color(0xFF0284C7),
                softboxTint = Color(0xFFFFFDF7),
                ambientOcclusionAlpha = 0.56f,
                tireContactAlpha = 0.78f,
                floorBounceAlpha = 0.22f
            )
            ThemePalette.EMERALD_DRIVE -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD3E2DC),
                backdropUpper = Color(0xFFC2D6CE),
                backdropHorizon = Color(0xFFAFC7BE),
                floorNear = Color(0xFF92ACA2),
                floorDeep = Color(0xFF6C897E),
                podiumTop = Color(0xFF8BA59B),
                podiumEdge = Color(0xFF748F84),
                podiumSeam = Color(0xFF059669),
                studioFillLight = Color(0xFFE7F3EE),
                accentTint = Color(0xFF059669),
                secondaryTint = Color(0xFF0D9488),
                softboxTint = Color(0xFFF7FCFA),
                ambientOcclusionAlpha = 0.56f,
                tireContactAlpha = 0.76f,
                floorBounceAlpha = 0.22f
            )
            ThemePalette.CUSTOM_ACCENT -> ShowroomPaletteColors(
                ceilingTop = lerp(Color(0xFFD9E1EC), primary, 0.10f),
                backdropUpper = lerp(Color(0xFFC8D2E0), primary, 0.14f),
                backdropHorizon = lerp(Color(0xFFB7C3D4), primary, 0.16f),
                floorNear = lerp(Color(0xFF9AA8BA), primary, 0.14f),
                floorDeep = lerp(Color(0xFF738296), primary, 0.16f),
                podiumTop = lerp(Color(0xFF93A1B3), primary, 0.12f),
                podiumEdge = lerp(Color(0xFF7B8A9E), primary, 0.14f),
                podiumSeam = primary,
                studioFillLight = lerp(Color(0xFFE9EFF7), primary, 0.08f),
                accentTint = primary,
                secondaryTint = secondary,
                softboxTint = Color(0xFFFFFFFF),
                ambientOcclusionAlpha = 0.56f,
                tireContactAlpha = 0.76f,
                floorBounceAlpha = 0.22f
            )
            ThemePalette.MIDNIGHT_LUXURY, ThemePalette.DAYLIGHT_SILVER -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD9E2EE),
                backdropUpper = Color(0xFFC9D5E4),
                backdropHorizon = Color(0xFFB7C6D8),
                floorNear = Color(0xFF9BAAC0),
                floorDeep = Color(0xFF7688A0),
                podiumTop = Color(0xFF94A4BA),
                podiumEdge = Color(0xFF7D8FA7),
                podiumSeam = Color(0xFF0284C7),
                studioFillLight = Color(0xFFEAF1FA),
                accentTint = Color(0xFF0284C7),
                secondaryTint = Color(0xFFD97706),
                softboxTint = Color(0xFFFFFFFF),
                ambientOcclusionAlpha = 0.56f,
                tireContactAlpha = 0.76f,
                floorBounceAlpha = 0.24f
            )
        }
    }

    // Night studio cyclorama — architectural slate/graphite halo preserves black roof & tires while showcasing white paint
    return when (palette) {
        ThemePalette.OBSIDIAN_SPORT -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF0A0B11),
            backdropUpper = Color(0xFF161722),
            backdropHorizon = Color(0xFF211C26),
            floorNear = Color(0xFF14141D),
            floorDeep = Color(0xFF07080C),
            podiumTop = Color(0xFF191A24),
            podiumEdge = Color(0xFF0F1017),
            podiumSeam = Color(0xFFFF4D2D),
            studioFillLight = Color(0xFF332D3D),
            accentTint = Color(0xFFFF4D2D),
            secondaryTint = Color(0xFF38BDF8),
            softboxTint = Color(0xFFE2E8F0),
            ambientOcclusionAlpha = 0.72f,
            tireContactAlpha = 0.88f,
            floorBounceAlpha = 0.14f
        )
        ThemePalette.ROYAL_SAPPHIRE -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF060B18),
            backdropUpper = Color(0xFF101D38),
            backdropHorizon = Color(0xFF1A2D52),
            floorNear = Color(0xFF0D1833),
            floorDeep = Color(0xFF050A17),
            podiumTop = Color(0xFF122142),
            podiumEdge = Color(0xFF0A142B),
            podiumSeam = Color(0xFF60A5FA),
            studioFillLight = Color(0xFF264073),
            accentTint = Color(0xFF60A5FA),
            secondaryTint = Color(0xFFFBBF24),
            softboxTint = Color(0xFFE0F2FE),
            ambientOcclusionAlpha = 0.70f,
            tireContactAlpha = 0.86f,
            floorBounceAlpha = 0.16f
        )
        ThemePalette.CHAMPAGNE_TITANIUM -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF0D0B09),
            backdropUpper = Color(0xFF1C1813),
            backdropHorizon = Color(0xFF2B241C),
            floorNear = Color(0xFF171410),
            floorDeep = Color(0xFF090806),
            podiumTop = Color(0xFF201B15),
            podiumEdge = Color(0xFF120F0B),
            podiumSeam = Color(0xFFE5B975),
            studioFillLight = Color(0xFF40362B),
            accentTint = Color(0xFFE5B975),
            secondaryTint = Color(0xFF94A3B8),
            softboxTint = Color(0xFFFEF3C7),
            ambientOcclusionAlpha = 0.72f,
            tireContactAlpha = 0.88f,
            floorBounceAlpha = 0.15f
        )
        ThemePalette.CARBON_AMBER -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF090B0E),
            backdropUpper = Color(0xFF161A22),
            backdropHorizon = Color(0xFF232833),
            floorNear = Color(0xFF13171E),
            floorDeep = Color(0xFF07090C),
            podiumTop = Color(0xFF1A1F28),
            podiumEdge = Color(0xFF0E1117),
            podiumSeam = Color(0xFFF59E0B),
            studioFillLight = Color(0xFF333B4A),
            accentTint = Color(0xFFF59E0B),
            secondaryTint = Color(0xFF38BDF8),
            softboxTint = Color(0xFFFEF3C7),
            ambientOcclusionAlpha = 0.72f,
            tireContactAlpha = 0.88f,
            floorBounceAlpha = 0.14f
        )
        ThemePalette.EMERALD_DRIVE -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF05110E),
            backdropUpper = Color(0xFF0C231D),
            backdropHorizon = Color(0xFF14382F),
            floorNear = Color(0xFF0A201A),
            floorDeep = Color(0xFF040E0B),
            podiumTop = Color(0xFF0F2B24),
            podiumEdge = Color(0xFF071814),
            podiumSeam = Color(0xFF10B981),
            studioFillLight = Color(0xFF1E5245),
            accentTint = Color(0xFF10B981),
            secondaryTint = Color(0xFF34D399),
            softboxTint = Color(0xFFD1FAE5),
            ambientOcclusionAlpha = 0.70f,
            tireContactAlpha = 0.86f,
            floorBounceAlpha = 0.14f
        )
        ThemePalette.CUSTOM_ACCENT -> ShowroomPaletteColors(
            ceilingTop = lerp(Color(0xFF080C14), primary, 0.08f),
            backdropUpper = lerp(Color(0xFF131B29), primary, 0.14f),
            backdropHorizon = lerp(Color(0xFF1D273A), primary, 0.18f),
            floorNear = lerp(Color(0xFF0F1622), primary, 0.12f),
            floorDeep = Color(0xFF060910),
            podiumTop = lerp(Color(0xFF161F30), primary, 0.14f),
            podiumEdge = Color(0xFF0A0F19),
            podiumSeam = primary,
            studioFillLight = lerp(Color(0xFF2B3952), primary, 0.22f),
            accentTint = primary,
            secondaryTint = secondary,
            softboxTint = Color(0xFFF1F5F9),
            ambientOcclusionAlpha = 0.70f,
            tireContactAlpha = 0.86f,
            floorBounceAlpha = 0.15f
        )
        ThemePalette.MIDNIGHT_LUXURY, ThemePalette.DAYLIGHT_SILVER -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF070C16),
            backdropUpper = Color(0xFF121E33),
            backdropHorizon = Color(0xFF1B2B47),
            floorNear = Color(0xFF0E1729),
            floorDeep = Color(0xFF050A13),
            podiumTop = Color(0xFF142138),
            podiumEdge = Color(0xFF091120),
            podiumSeam = Color(0xFF38BDF8),
            studioFillLight = Color(0xFF283E63),
            accentTint = Color(0xFF38BDF8),
            secondaryTint = Color(0xFFF59E0B),
            softboxTint = Color(0xFFE0F2FE),
            ambientOcclusionAlpha = 0.70f,
            tireContactAlpha = 0.86f,
            floorBounceAlpha = 0.15f
        )
    }
}
