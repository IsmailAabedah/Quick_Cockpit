package com.example.ui.components

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.model.ThemePalette
import com.example.model.toAvailableThemePalette
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.vehicle.sprite.FloorLightingGlow
import com.example.vehicle.sprite.VehicleFrameLayout

private data class ShowroomPaletteColors(
    val ceilingTop: Color,
    val wallUpper: Color,
    val wallBase: Color,
    val wallBayTint: Color,
    val coveAccent: Color,
    val studioRimLight: Color,
    val baseboardShadow: Color,
    val floorHorizon: Color,
    val floorMid: Color,
    val floorForeground: Color,
    val floorJoint: Color,
    val floorSheen: Color,
    val softboxTint: Color,
    val secondaryTint: Color
)

/**
 * Grounded architectural automotive showroom studio backdrop.
 * Uses the exact same [VehicleFrameLayout.computeFittedFrameRect] geometry as [VehicleSpriteCanvasView]
 * so the studio back wall, baseboard corner occlusion, perspective showroom floor slabs, and
 * satin floor sheen align naturally with the car's 11.8° camera pitch and affine ground shadows
 * across all 8 [ThemePalette]s in both Day and Night modes.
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
        palette = themeSpec.effectivePalette.toAvailableThemePalette(),
        isDaylight = themeSpec.isDaylight,
        primary = primary,
        secondary = secondary
    )
    val frameRect = remember { RectF() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 4f || h <= 4f) return@Canvas

        VehicleFrameLayout.computeFittedFrameRect(
            vw = w,
            vh = h,
            frameWidth = 640,
            frameHeight = 400,
            out = frameRect
        )
        val fitW = frameRect.width()
        val fitH = frameRect.height()
        val fitLeft = frameRect.left
        val fitTop = frameRect.top

        val carCenterX = fitLeft + fitW * 0.50f
        // Horizon matches the 11.8° studio camera pitch behind the lower beltline
        val horizonY = (fitTop + fitH * 0.55f).coerceIn(h * 0.34f, h * 0.62f)
        // Exact 3D vehicle ground center (320, 291.2 in 640x400)
        val groundOriginY = (fitTop + fitH * 0.728f).coerceIn(horizonY + h * 0.06f, h * 0.88f)

        // 1. Architectural showroom back wall (top -> horizonY)
        drawRect(
            brush = Brush.verticalGradient(
                0.00f to stage.ceilingTop,
                0.48f to stage.wallUpper,
                1.00f to stage.wallBase,
                startY = 0f,
                endY = horizonY
            ),
            topLeft = Offset.Zero,
            size = Size(w, horizonY + 2f)
        )

        // 2. Subtle architectural bay panels / pilasters on the showroom back wall
        val panelCount = 5
        val panelSpacing = w / panelCount.toFloat()
        for (idx in 1 until panelCount) {
            val px = idx * panelSpacing
            drawLine(
                brush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.35f to stage.wallBayTint.copy(alpha = if (themeSpec.isDaylight) 0.18f else 0.24f),
                    0.92f to stage.wallBayTint.copy(alpha = if (themeSpec.isDaylight) 0.26f else 0.32f),
                    1.0f to Color.Transparent,
                    startY = 0f,
                    endY = horizonY
                ),
                start = Offset(px, 0f),
                end = Offset(px, horizonY),
                strokeWidth = 1.6f
            )
            // Soft highlight beside pilaster
            drawLine(
                color = stage.softboxTint.copy(alpha = if (themeSpec.isDaylight) 0.14f else 0.06f),
                start = Offset(px + 1.8f, horizonY * 0.12f),
                end = Offset(px + 1.8f, horizonY * 0.94f),
                strokeWidth = 1f
            )
        }

        // 3. Soft studio architectural wall backlight behind cabin (separates black roof cleanly)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.studioRimLight.copy(alpha = if (themeSpec.isDaylight) 0.48f else 0.56f),
                    stage.coveAccent.copy(alpha = if (themeSpec.isDaylight) 0.08f else 0.16f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, fitTop + fitH * 0.44f),
                radius = maxOf(fitW * 0.62f, h * 0.46f)
            ),
            topLeft = Offset.Zero,
            size = Size(w, horizonY)
        )

        // 4. Overhead architectural studio softbox ceiling wash
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.softboxTint.copy(alpha = if (themeSpec.isDaylight) 0.30f else 0.14f),
                    stage.secondaryTint.copy(alpha = if (themeSpec.isDaylight) 0.05f else 0.04f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, h * 0.04f),
                radius = w * 0.52f
            ),
            topLeft = Offset(carCenterX - w * 0.52f, -h * 0.16f),
            size = Size(w * 1.04f, h * 0.40f)
        )

        // 5. Recessed horizontal wall cove light accent just above baseboard
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    stage.coveAccent.copy(alpha = if (themeSpec.isDaylight) 0.07f else 0.16f),
                    stage.coveAccent.copy(alpha = if (themeSpec.isDaylight) 0.03f else 0.07f)
                ),
                startY = horizonY - fitH * 0.12f,
                endY = horizonY
            ),
            topLeft = Offset(0f, horizonY - fitH * 0.12f),
            size = Size(w, fitH * 0.12f)
        )

        // 6. Continuous grounded satin concrete / slate showroom floor (horizonY -> bottom)
        drawRect(
            brush = Brush.verticalGradient(
                0.00f to stage.floorHorizon,
                0.36f to stage.floorMid,
                1.00f to stage.floorForeground,
                startY = horizonY,
                endY = h
            ),
            topLeft = Offset(0f, horizonY),
            size = Size(w, h - horizonY)
        )

        // 7. Wall-to-floor architectural baseboard & corner ambient occlusion (grounds depth plane cleanly)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    stage.baseboardShadow.copy(alpha = if (themeSpec.isDaylight) 0.24f else 0.44f),
                    stage.baseboardShadow.copy(alpha = if (themeSpec.isDaylight) 0.08f else 0.16f),
                    Color.Transparent
                ),
                startY = horizonY,
                endY = horizonY + fitH * 0.07f
            ),
            topLeft = Offset(0f, horizonY),
            size = Size(w, fitH * 0.07f)
        )
        drawLine(
            color = stage.softboxTint.copy(alpha = if (themeSpec.isDaylight) 0.20f else 0.10f),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 1.2f
        )

        // 8. Subtle perspective architectural concrete floor slab seams (converging at vanishing point)
        val vanishY = horizonY - fitH * 0.30f
        val dyBot = (h - vanishY).coerceAtLeast(1f)
        val dyTop = (horizonY - vanishY).coerceAtLeast(1f)
        val tHorizon = dyTop / dyBot
        val seamAlpha = if (themeSpec.isDaylight) 0.11f else 0.14f
        val radialOffsets = floatArrayOf(-0.85f, -0.45f, -0.15f, 0.15f, 0.45f, 0.85f)
        for (offsetFactor in radialOffsets) {
            val botX = carCenterX + offsetFactor * w * 0.72f
            val topX = carCenterX + (botX - carCenterX) * tHorizon
            drawLine(
                brush = Brush.verticalGradient(
                    0.0f to stage.floorJoint.copy(alpha = seamAlpha * 0.45f),
                    0.5f to stage.floorJoint.copy(alpha = seamAlpha),
                    1.0f to stage.floorJoint.copy(alpha = seamAlpha * 0.35f),
                    startY = horizonY,
                    endY = h
                ),
                start = Offset(topX, horizonY),
                end = Offset(botX, h),
                strokeWidth = 1.1f
            )
        }
        val floorSpan = (h - horizonY).coerceAtLeast(1f)
        for (t in floatArrayOf(0.24f, 0.58f, 0.86f)) {
            val sy = horizonY + floorSpan * t
            drawLine(
                brush = Brush.horizontalGradient(
                    0.00f to Color.Transparent,
                    0.20f to stage.floorJoint.copy(alpha = seamAlpha * (0.55f + 0.45f * t)),
                    0.80f to stage.floorJoint.copy(alpha = seamAlpha * (0.55f + 0.45f * t)),
                    1.00f to Color.Transparent
                ),
                start = Offset(0f, sy),
                end = Offset(w, sy),
                strokeWidth = 1.0f
            )
        }

        // 9. Soft satin showroom floor light sheen centered beneath the car (no floating saucer ring)
        val floorSheenW = fitW * 1.05f
        val floorSheenH = fitH * 0.40f
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    stage.floorSheen.copy(alpha = if (themeSpec.isDaylight) 0.22f else 0.18f),
                    stage.coveAccent.copy(alpha = if (themeSpec.isDaylight) 0.05f else 0.09f),
                    Color.Transparent
                ),
                center = Offset(carCenterX, groundOriginY),
                radius = floorSheenW * 0.50f
            ),
            topLeft = Offset(carCenterX - floorSheenW * 0.50f, groundOriginY - floorSheenH * 0.46f),
            size = Size(floorSheenW, floorSheenH)
        )

        // Subtle ambient wall-floor tint when lamps are turned on (actual sharp pools come from ground_*.webp)
        if (floorGlow.headlightAlpha > 0.05f || floorGlow.rearAlpha > 0.05f) {
            val ambientTint = if (floorGlow.headlightAlpha >= floorGlow.rearAlpha) {
                Color(0xFFBAE6FD).copy(alpha = (0.06f * floorGlow.headlightAlpha).coerceIn(0f, 0.08f))
            } else {
                Color(0xFFFCA5A5).copy(alpha = (0.06f * floorGlow.rearAlpha).coerceIn(0f, 0.08f))
            }
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(ambientTint, Color.Transparent),
                    center = Offset(carCenterX, groundOriginY),
                    radius = fitW * 0.56f
                ),
                topLeft = Offset(carCenterX - fitW * 0.56f, groundOriginY - fitH * 0.25f),
                size = Size(fitW * 1.12f, fitH * 0.50f)
            )
        }

        // 10. Peripheral studio vignette framing the scene cleanly
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.Transparent,
                    Color.Black.copy(alpha = if (themeSpec.isDaylight) 0.12f else 0.34f)
                ),
                center = Offset(carCenterX, h * 0.50f),
                radius = maxOf(w, h) * 0.76f
            )
        )
    }
}

private fun resolveShowroomColors(
    palette: ThemePalette,
    isDaylight: Boolean,
    primary: Color,
    secondary: Color
): ShowroomPaletteColors {
    if (isDaylight) {
        return when (palette) {
            ThemePalette.OBSIDIAN_SPORT -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD5DCE6),
                wallUpper = Color(0xFFC8D1DE),
                wallBase = Color(0xFFBAC5D4),
                wallBayTint = Color(0xFF7D899B),
                coveAccent = Color(0xFFDC2626),
                studioRimLight = Color(0xFFEEF3FA),
                baseboardShadow = Color(0xFF28313E),
                floorHorizon = Color(0xFF939EAE),
                floorMid = Color(0xFF8390A2),
                floorForeground = Color(0xFF697689),
                floorJoint = Color(0xFF434E5E),
                floorSheen = Color(0xFFE2E8F0),
                softboxTint = Color(0xFFFFFFFF),
                secondaryTint = Color(0xFF0284C7)
            )
            ThemePalette.ROYAL_SAPPHIRE -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD6E2F2),
                wallUpper = Color(0xFFC5D5EB),
                wallBase = Color(0xFFB3C6E2),
                wallBayTint = Color(0xFF768FB4),
                coveAccent = Color(0xFF2563EB),
                studioRimLight = Color(0xFFF0F6FF),
                baseboardShadow = Color(0xFF1E3252),
                floorHorizon = Color(0xFF8CA3C4),
                floorMid = Color(0xFF7B93B6),
                floorForeground = Color(0xFF5F789D),
                floorJoint = Color(0xFF394F72),
                floorSheen = Color(0xFFE0ECFF),
                softboxTint = Color(0xFFF8FBFF),
                secondaryTint = Color(0xFFD97706)
            )
            ThemePalette.CHAMPAGNE_TITANIUM -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFE5DFD5),
                wallUpper = Color(0xFFD7CFC2),
                wallBase = Color(0xFFC8BEB0),
                wallBayTint = Color(0xFF938777),
                coveAccent = Color(0xFFB45309),
                studioRimLight = Color(0xFFF7F2EA),
                baseboardShadow = Color(0xFF3E352B),
                floorHorizon = Color(0xFFA09585),
                floorMid = Color(0xFF8F8373),
                floorForeground = Color(0xFF726758),
                floorJoint = Color(0xFF4C4338),
                floorSheen = Color(0xFFF3ECE0),
                softboxTint = Color(0xFFFFFCF7),
                secondaryTint = Color(0xFF475569)
            )
            ThemePalette.CARBON_AMBER -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFDADEE5),
                wallUpper = Color(0xFFCCD2DB),
                wallBase = Color(0xFFBDC4CF),
                wallBayTint = Color(0xFF818A97),
                coveAccent = Color(0xFFD97706),
                studioRimLight = Color(0xFFF1F4F8),
                baseboardShadow = Color(0xFF2A303A),
                floorHorizon = Color(0xFF969EAB),
                floorMid = Color(0xFF868F9D),
                floorForeground = Color(0xFF6B7482),
                floorJoint = Color(0xFF454C57),
                floorSheen = Color(0xFFECEFF4),
                softboxTint = Color(0xFFFFFDF7),
                secondaryTint = Color(0xFF0284C7)
            )
            ThemePalette.EMERALD_DRIVE -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD3E3DD),
                wallUpper = Color(0xFFC2D7CF),
                wallBase = Color(0xFFB0C9BF),
                wallBayTint = Color(0xFF749488),
                coveAccent = Color(0xFF059669),
                studioRimLight = Color(0xFFECF7F2),
                baseboardShadow = Color(0xFF1F3B31),
                floorHorizon = Color(0xFF8AA69B),
                floorMid = Color(0xFF79978B),
                floorForeground = Color(0xFF5D7B70),
                floorJoint = Color(0xFF395249),
                floorSheen = Color(0xFFE0F2EA),
                softboxTint = Color(0xFFF7FCFA),
                secondaryTint = Color(0xFF0D9488)
            )
            ThemePalette.CUSTOM_ACCENT -> ShowroomPaletteColors(
                ceilingTop = lerp(Color(0xFFD8E0EC), primary, 0.10f),
                wallUpper = lerp(Color(0xFFC9D3E2), primary, 0.14f),
                wallBase = lerp(Color(0xFFB9C6D8), primary, 0.16f),
                wallBayTint = lerp(Color(0xFF7E8BA0), primary, 0.18f),
                coveAccent = primary,
                studioRimLight = lerp(Color(0xFFEEF3FA), primary, 0.08f),
                baseboardShadow = Color(0xFF242D3C),
                floorHorizon = lerp(Color(0xFF92A0B4), primary, 0.14f),
                floorMid = lerp(Color(0xFF8190A5), primary, 0.15f),
                floorForeground = lerp(Color(0xFF65748A), primary, 0.16f),
                floorJoint = Color(0xFF3E4A5C),
                floorSheen = lerp(Color(0xFFE6ECF5), primary, 0.10f),
                softboxTint = Color(0xFFFFFFFF),
                secondaryTint = secondary
            )
            ThemePalette.MIDNIGHT_LUXURY -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFD9E3EF),
                wallUpper = Color(0xFFC9D6E6),
                wallBase = Color(0xFFB7C7DA),
                wallBayTint = Color(0xFF7B8FA7),
                coveAccent = Color(0xFF0284C7),
                studioRimLight = Color(0xFFF0F6FC),
                baseboardShadow = Color(0xFF233245),
                floorHorizon = Color(0xFF90A1B8),
                floorMid = Color(0xFF7F92AA),
                floorForeground = Color(0xFF63768F),
                floorJoint = Color(0xFF3E4E63),
                floorSheen = Color(0xFFE3ECF7),
                softboxTint = Color(0xFFFFFFFF),
                secondaryTint = Color(0xFFD97706)
            )
            ThemePalette.DAYLIGHT_SILVER -> ShowroomPaletteColors(
                ceilingTop = Color(0xFFE8EDF1),
                wallUpper = Color(0xFFDCE4E9),
                wallBase = Color(0xFFCFD9E0),
                wallBayTint = Color(0xFF9EAFB9),
                coveAccent = Color(0xFF4B8093),
                studioRimLight = Color(0xFFFBFDFE),
                baseboardShadow = Color(0xFF344752),
                floorHorizon = Color(0xFFA8B8C1),
                floorMid = Color(0xFF91A3AD),
                floorForeground = Color(0xFF788D99),
                floorJoint = Color(0xFF536873),
                floorSheen = Color(0xFFF1F5F7),
                softboxTint = Color(0xFFFFFFFF),
                secondaryTint = Color(0xFF718D9A)
            )
        }
    }

    // Night luxury showroom garage: clean dark architectural wall bays + grounded satin concrete floor
    return when (palette) {
        ThemePalette.OBSIDIAN_SPORT -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF0A0B10),
            wallUpper = Color(0xFF151621),
            wallBase = Color(0xFF201C26),
            wallBayTint = Color(0xFF362F42),
            coveAccent = Color(0xFFFF4D2D),
            studioRimLight = Color(0xFF3B3548),
            baseboardShadow = Color(0xFF030407),
            floorHorizon = Color(0xFF171822),
            floorMid = Color(0xFF101119),
            floorForeground = Color(0xFF07080D),
            floorJoint = Color(0xFF2E3244),
            floorSheen = Color(0xFF2C2F3F),
            softboxTint = Color(0xFFE2E8F0),
            secondaryTint = Color(0xFF38BDF8)
        )
        ThemePalette.ROYAL_SAPPHIRE -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF060B18),
            wallUpper = Color(0xFF101D38),
            wallBase = Color(0xFF1B2E54),
            wallBayTint = Color(0xFF2E4B85),
            coveAccent = Color(0xFF60A5FA),
            studioRimLight = Color(0xFF2B4982),
            baseboardShadow = Color(0xFF03060E),
            floorHorizon = Color(0xFF111F3D),
            floorMid = Color(0xFF0B152B),
            floorForeground = Color(0xFF050A17),
            floorJoint = Color(0xFF2A4273),
            floorSheen = Color(0xFF1E3463),
            softboxTint = Color(0xFFE0F2FE),
            secondaryTint = Color(0xFFFBBF24)
        )
        ThemePalette.CHAMPAGNE_TITANIUM -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF0D0B09),
            wallUpper = Color(0xFF1C1813),
            wallBase = Color(0xFF2B241C),
            wallBayTint = Color(0xFF4A3E30),
            coveAccent = Color(0xFFE5B975),
            studioRimLight = Color(0xFF473C2F),
            baseboardShadow = Color(0xFF050403),
            floorHorizon = Color(0xFF1C1813),
            floorMid = Color(0xFF13100D),
            floorForeground = Color(0xFF080705),
            floorJoint = Color(0xFF3E3429),
            floorSheen = Color(0xFF332B21),
            softboxTint = Color(0xFFFEF3C7),
            secondaryTint = Color(0xFF94A3B8)
        )
        ThemePalette.CARBON_AMBER -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF090B0E),
            wallUpper = Color(0xFF161B23),
            wallBase = Color(0xFF232935),
            wallBayTint = Color(0xFF394254),
            coveAccent = Color(0xFFF59E0B),
            studioRimLight = Color(0xFF384254),
            baseboardShadow = Color(0xFF040507),
            floorHorizon = Color(0xFF161B24),
            floorMid = Color(0xFF0F131A),
            floorForeground = Color(0xFF07090D),
            floorJoint = Color(0xFF2D3545),
            floorSheen = Color(0xFF28303E),
            softboxTint = Color(0xFFFEF3C7),
            secondaryTint = Color(0xFF38BDF8)
        )
        ThemePalette.EMERALD_DRIVE -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF05110E),
            wallUpper = Color(0xFF0C231D),
            wallBase = Color(0xFF14382F),
            wallBayTint = Color(0xFF225C4D),
            coveAccent = Color(0xFF10B981),
            studioRimLight = Color(0xFF21594B),
            baseboardShadow = Color(0xFF020806),
            floorHorizon = Color(0xFF0D2620),
            floorMid = Color(0xFF081A15),
            floorForeground = Color(0xFF040E0B),
            floorJoint = Color(0xFF1E4C40),
            floorSheen = Color(0xFF184036),
            softboxTint = Color(0xFFD1FAE5),
            secondaryTint = Color(0xFF34D399)
        )
        ThemePalette.CUSTOM_ACCENT -> ShowroomPaletteColors(
            ceilingTop = lerp(Color(0xFF080C14), primary, 0.08f),
            wallUpper = lerp(Color(0xFF131B29), primary, 0.14f),
            wallBase = lerp(Color(0xFF1D273A), primary, 0.18f),
            wallBayTint = lerp(Color(0xFF2D3B56), primary, 0.22f),
            coveAccent = primary,
            studioRimLight = lerp(Color(0xFF2E3D59), primary, 0.24f),
            baseboardShadow = Color(0xFF03050A),
            floorHorizon = lerp(Color(0xFF121A28), primary, 0.12f),
            floorMid = lerp(Color(0xFF0B101A), primary, 0.08f),
            floorForeground = Color(0xFF060910),
            floorJoint = lerp(Color(0xFF283347), primary, 0.18f),
            floorSheen = lerp(Color(0xFF222E44), primary, 0.18f),
            softboxTint = Color(0xFFF1F5F9),
            secondaryTint = secondary
        )
        ThemePalette.MIDNIGHT_LUXURY -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF070C16),
            wallUpper = Color(0xFF121E33),
            wallBase = Color(0xFF1B2B47),
            wallBayTint = Color(0xFF2D4670),
            coveAccent = Color(0xFF38BDF8),
            studioRimLight = Color(0xFF2B436B),
            baseboardShadow = Color(0xFF03060C),
            floorHorizon = Color(0xFF111D33),
            floorMid = Color(0xFF0B1424),
            floorForeground = Color(0xFF050A13),
            floorJoint = Color(0xFF253B61),
            floorSheen = Color(0xFF1D3052),
            softboxTint = Color(0xFFE0F2FE),
            secondaryTint = Color(0xFFF59E0B)
        )
        ThemePalette.DAYLIGHT_SILVER -> ShowroomPaletteColors(
            ceilingTop = Color(0xFF0B141A),
            wallUpper = Color(0xFF172630),
            wallBase = Color(0xFF243743),
            wallBayTint = Color(0xFF3A5260),
            coveAccent = Color(0xFF9BC8D9),
            studioRimLight = Color(0xFF47616E),
            baseboardShadow = Color(0xFF050B0F),
            floorHorizon = Color(0xFF182A34),
            floorMid = Color(0xFF10202A),
            floorForeground = Color(0xFF09141B),
            floorJoint = Color(0xFF354D59),
            floorSheen = Color(0xFF2A414D),
            softboxTint = Color(0xFFEAF2F6),
            secondaryTint = Color(0xFFD1DCE3)
        )
    }
}
