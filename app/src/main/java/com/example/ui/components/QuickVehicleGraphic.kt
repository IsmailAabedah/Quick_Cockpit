package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.model.AnimationIntensity
import com.example.model.DoorOpenState
import com.example.model.TpmsWheelState
import com.example.model.VehicleState
import com.example.ui.theme.CockpitSemanticColors
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.touch.LocalTouchFeedbackController
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Immutable
private data class Vec3(val x: Float, val y: Float, val z: Float)

private data class ProjectedPoly(
    val points: List<Offset>,
    val fillColor: Color,
    val strokeColor: Color? = null,
    val strokeWidth: Float = 1.2f,
    val depth: Float
)

/**
 * Interactive 3D projected vector model of Saipa Quick Automatic Full Plus:
 * - True 3D orthonormal projection with subtle perspective & depth sorting (3989x1688x1524 proportions)
 * - Horizontal drag rotation (-85..+85 deg around sleek 3/4 stance) with smooth spring settle
 * - Pearl white body, glossy black roof & rails, stepped C-pillar window trim, lower crossover cladding
 * - 3D outward-swinging hinged doors (FL/FR/RL/RR) + hinged liftback trunk + live lamps & TPMS wheels
 */
@Composable
fun QuickVehicleGraphic(
    vehicleState: VehicleState,
    animationIntensity: AnimationIntensity,
    modifier: Modifier = Modifier,
    hintLabel: String? = null,
    onClick: (() -> Unit)? = null
) {
    val touchFeedbackController = LocalTouchFeedbackController.current

    val animDuration = when (animationIntensity) {
        AnimationIntensity.OFF -> 0
        AnimationIntensity.SUBTLE -> 220
        AnimationIntensity.NORMAL -> 320
    }

    var targetYawDeg by remember { mutableFloatStateOf(-14f) }
    val yawDeg by animateFloatAsState(
        targetValue = targetYawDeg,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "carYaw3d"
    )

    val flDoorFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.frontLeft == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "fl3d"
    )
    val frDoorFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.frontRight == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "fr3d"
    )
    val rlDoorFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.rearLeft == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "rl3d"
    )
    val rrDoorFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.rearRight == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "rr3d"
    )
    val trunkFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.trunk == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "trunk3d"
    )

    val blinkAlpha = if (animationIntensity != AnimationIntensity.OFF &&
        (vehicleState.lights.leftIndicatorActive || vehicleState.lights.rightIndicatorActive || vehicleState.lights.hazardActive)
    ) {
        val inf = rememberInfiniteTransition(label = "blink3d")
        inf.animateFloat(
            initialValue = 0.25f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
            label = "blinkVal3d"
        ).value
    } else 1.0f

    val accent = MaterialTheme.colorScheme.primary
    val semantic = LocalCockpitSemanticColors.current
    val lights = vehicleState.lights

    Box(
        modifier = modifier
            .semantics {
                contentDescription = "Saipa Quick Automatic Full Plus interactive 3D vehicle"
            }
            .pointerInput(onClick) {
                detectTapGestures(onTap = {
                    if (onClick != null) {
                        touchFeedbackController?.playClick()
                        onClick()
                    }
                })
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { targetYawDeg = -14f },
                    onDragCancel = { targetYawDeg = -14f },
                    onHorizontalDrag = { _, dragAmount ->
                        targetYawDeg = (targetYawDeg + dragAmount * 0.32f).coerceIn(-85f, 85f)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (w <= 8f || h <= 8f) return@Canvas

            val cx = w * 0.5f
            val cy = h * 0.52f
            val scale = minOf(w / 3.4f, h / 4.45f)

            val yawRad = yawDeg * (PI / 180.0)
            val cosY = cos(yawRad).toFloat()
            val sinY = sin(yawRad).toFloat()

            // Elevated 3/4 view angle so roof, hood, side doors, and wheels are all legible
            val elRad = 54.0 * (PI / 180.0)
            val cosEl = cos(elRad).toFloat()
            val sinEl = sin(elRad).toFloat()

            fun project(p: Vec3): Pair<Offset, Float> {
                val xr = p.x * cosY + p.z * sinY
                val zr = -p.x * sinY + p.z * cosY
                val yr = p.y - 0.65f
                val depth = yr * sinEl - zr * cosEl
                val up = yr * cosEl + zr * sinEl
                val persp = 1f / (1f - (depth * 0.085f).coerceIn(-0.35f, 0.35f))
                val sx = cx + xr * scale * persp
                val sy = cy - up * scale * persp
                return Offset(sx, sy) to depth
            }

            // Soft stage halo under chassis
            val shadowCenter = project(Vec3(0f, 0.04f, 0f)).first
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.22f), Color(0xFF000000).copy(alpha = 0.48f), Color.Transparent),
                    center = shadowCenter,
                    radius = scale * 2.15f
                ),
                center = shadowCenter,
                radius = scale * 2.15f
            )

            // Front headlight floor beams
            if (lights.highBeam || lights.lowBeam) {
                val beamLen = if (lights.highBeam) 1.35f else 0.90f
                val beamAlpha = if (lights.highBeam) 0.30f else 0.20f
                val beamCol = (if (lights.highBeam) Color(0xFF93C5FD) else Color(0xFFE0F2FE)).copy(alpha = beamAlpha)
                draw3DBeam(::project, -0.58f, 1.94f, beamLen, beamCol)
                draw3DBeam(::project, +0.58f, 1.94f, beamLen, beamCol)
            }

            val polys = ArrayList<ProjectedPoly>(72)

            fun addQuad(
                a: Vec3, b: Vec3, c: Vec3, d: Vec3,
                fill: Color,
                stroke: Color? = null,
                strokeWidth: Float = 1.1f,
                depthBias: Float = 0f
            ) {
                val pa = project(a)
                val pb = project(b)
                val pc = project(c)
                val pd = project(d)
                val avgDepth = (pa.second + pb.second + pc.second + pd.second) * 0.25f + depthBias
                polys.add(
                    ProjectedPoly(
                        points = listOf(pa.first, pb.first, pc.first, pd.first),
                        fillColor = fill,
                        strokeColor = stroke,
                        strokeWidth = strokeWidth,
                        depth = avgDepth
                    )
                )
            }

            // Palette tones tuned for glossy Pearl White / Midnight Black Saipa Quick Full Plus
            val pearlTop = Color(0xFFF8FAFC)
            val pearlLeft = if (sinY >= 0f) Color(0xFFE2E8F0) else Color(0xFFF1F5F9)
            val pearlRight = if (sinY <= 0f) Color(0xFFCBD5E1) else Color(0xFFF1F5F9)
            val pearlFront = Color(0xFFEAF0F6)
            val pearlRear = Color(0xFFDCE4EE)
            val trimDark = Color(0xFF141B29)
            val trimCladding = Color(0xFF1E293B)
            val glassTint = Color(0xFF0A1426)
            val roofBlack = Color(0xFF090D16)
            val railSilver = Color(0xFF94A3B8)
            val outlineEdge = Color(0xFF334155).copy(alpha = 0.55f)

            val wH = 0.84f    // Half width (~1688mm)
            val rH = 0.68f    // Roof half width
            val zF = 1.95f    // Front bumper
            val zHood = 1.05f // Base of windshield
            val zRoofF = 0.56f
            val zRoofR = -1.30f
            val zRear = -1.94f
            val yClad = 0.22f
            val ySill = 0.36f
            val yBelt = 0.88f
            val yRoof = 1.44f

            // Lower matte black crossover under-skirt / cladding hull
            addQuad(Vec3(-wH, yClad, zF - 0.10f), Vec3(wH, yClad, zF - 0.10f), Vec3(wH, ySill, zF - 0.05f), Vec3(-wH, ySill, zF - 0.05f), trimCladding)
            addQuad(Vec3(-wH, yClad, zRear + 0.08f), Vec3(wH, yClad, zRear + 0.08f), Vec3(wH, ySill, zRear + 0.03f), Vec3(-wH, ySill, zRear + 0.03f), trimCladding)
            addQuad(Vec3(-wH - 0.01f, yClad, zF - 0.12f), Vec3(-wH - 0.01f, ySill, zF - 0.12f), Vec3(-wH - 0.01f, ySill, zRear + 0.10f), Vec3(-wH - 0.01f, yClad, zRear + 0.10f), trimDark)
            addQuad(Vec3(wH + 0.01f, yClad, zF - 0.12f), Vec3(wH + 0.01f, ySill, zF - 0.12f), Vec3(wH + 0.01f, ySill, zRear + 0.10f), Vec3(wH + 0.01f, yClad, zRear + 0.10f), trimDark)

            // Main White Lower Body Flanks (Left, Right, Front fascia, Rear fascia)
            addQuad(
                Vec3(-wH, ySill, zF - 0.06f), Vec3(-wH, yBelt, zHood),
                Vec3(-wH, yBelt + 0.04f, zRear + 0.08f), Vec3(-wH, ySill, zRear + 0.04f),
                pearlLeft, outlineEdge
            )
            addQuad(
                Vec3(wH, ySill, zF - 0.06f), Vec3(wH, yBelt, zHood),
                Vec3(wH, yBelt + 0.04f, zRear + 0.08f), Vec3(wH, ySill, zRear + 0.04f),
                pearlRight, outlineEdge
            )
            // Front Bumper & Upper Grille Fascia
            addQuad(
                Vec3(-wH * 0.94f, ySill, zF), Vec3(wH * 0.94f, ySill, zF),
                Vec3(wH * 0.96f, yBelt - 0.14f, zF - 0.08f), Vec3(-wH * 0.96f, yBelt - 0.14f, zF - 0.08f),
                pearlFront, outlineEdge
            )
            // Dark Honeycomb Grille Insert
            addQuad(
                Vec3(-wH * 0.44f, ySill + 0.06f, zF + 0.01f), Vec3(wH * 0.44f, ySill + 0.06f, zF + 0.01f),
                Vec3(wH * 0.50f, yBelt - 0.24f, zF - 0.01f), Vec3(-wH * 0.50f, yBelt - 0.24f, zF - 0.01f),
                roofBlack
            )

            // Sculpted Hood Panel with central crease
            addQuad(
                Vec3(-wH * 0.95f, yBelt - 0.14f, zF - 0.08f), Vec3(0f, yBelt - 0.08f, zF - 0.04f),
                Vec3(0f, yBelt + 0.02f, zHood), Vec3(-wH * 0.96f, yBelt - 0.01f, zHood),
                pearlTop, outlineEdge
            )
            addQuad(
                Vec3(0f, yBelt - 0.08f, zF - 0.04f), Vec3(wH * 0.95f, yBelt - 0.14f, zF - 0.08f),
                Vec3(wH * 0.96f, yBelt - 0.01f, zHood), Vec3(0f, yBelt + 0.02f, zHood),
                Color(0xFFF1F5F9), outlineEdge
            )

            // Front Windshield
            addQuad(
                Vec3(-wH * 0.90f, yBelt, zHood), Vec3(wH * 0.90f, yBelt, zHood),
                Vec3(rH, yRoof, zRoofF), Vec3(-rH, yRoof, zRoofF),
                glassTint, Color(0xFF475569).copy(alpha = 0.6f)
            )

            // Left & Right Cabin Window Greenhouses + signature stepped Quick C-pillar accent
            addQuad(
                Vec3(-wH * 0.94f, yBelt, zHood - 0.04f), Vec3(-rH, yRoof, zRoofF),
                Vec3(-rH, yRoof, zRoofR), Vec3(-wH * 0.92f, yBelt + 0.05f, zRear + 0.26f),
                glassTint, roofBlack
            )
            addQuad(
                Vec3(wH * 0.94f, yBelt, zHood - 0.04f), Vec3(rH, yRoof, zRoofF),
                Vec3(rH, yRoof, zRoofR), Vec3(wH * 0.92f, yBelt + 0.05f, zRear + 0.26f),
                glassTint, roofBlack
            )

            // Glossy Black Floating Roof (Quick Full Plus signature)
            addQuad(
                Vec3(-rH, yRoof, zRoofF), Vec3(rH, yRoof, zRoofF),
                Vec3(rH * 0.95f, yRoof, zRoofR), Vec3(-rH * 0.95f, yRoof, zRoofR),
                roofBlack, Color(0xFF334155)
            )
            // Roof Side Rails (Silver-Grey brushed metallic bars)
            addQuad(
                Vec3(-rH * 0.88f, yRoof + 0.02f, zRoofF - 0.10f), Vec3(-rH * 0.80f, yRoof + 0.02f, zRoofF - 0.10f),
                Vec3(-rH * 0.78f, yRoof + 0.02f, zRoofR + 0.08f), Vec3(-rH * 0.86f, yRoof + 0.02f, zRoofR + 0.08f),
                railSilver, depthBias = 0.04f
            )
            addQuad(
                Vec3(rH * 0.80f, yRoof + 0.02f, zRoofF - 0.10f), Vec3(rH * 0.88f, yRoof + 0.02f, zRoofF - 0.10f),
                Vec3(rH * 0.86f, yRoof + 0.02f, zRoofR + 0.08f), Vec3(rH * 0.78f, yRoof + 0.02f, zRoofR + 0.08f),
                railSilver, depthBias = 0.04f
            )
            // Rear Roof Spoiler Lip
            addQuad(
                Vec3(-rH * 0.94f, yRoof + 0.01f, zRoofR + 0.04f), Vec3(rH * 0.94f, yRoof + 0.01f, zRoofR + 0.04f),
                Vec3(rH * 0.88f, yRoof - 0.02f, zRoofR - 0.16f), Vec3(-rH * 0.88f, yRoof - 0.02f, zRoofR - 0.16f),
                roofBlack, depthBias = 0.03f
            )

            // Hinged Rear Liftback Hatch (pivots upward when trunk is open)
            val trunkAngleRad = trunkFrac * (54.0 * PI / 180.0)
            val pivotY = yRoof - 0.02f
            val pivotZ = zRoofR - 0.08f
            fun rotTrunk(p: Vec3): Vec3 {
                val dy = p.y - pivotY
                val dz = p.z - pivotZ
                val c = cos(trunkAngleRad).toFloat()
                val s = sin(trunkAngleRad).toFloat()
                // Swings rear edge UP and OUTWARD (-Z, +Y)
                return Vec3(
                    p.x,
                    pivotY + (dy * c - dz * s),
                    pivotZ + (dy * s + dz * c)
                )
            }
            val hatchBorderCol = if (trunkFrac > 0.05f) semantic.warning else outlineEdge
            // Rear glass + lower hatch lid
            addQuad(
                rotTrunk(Vec3(-rH * 0.88f, yRoof - 0.03f, zRoofR - 0.10f)),
                rotTrunk(Vec3(rH * 0.88f, yRoof - 0.03f, zRoofR - 0.10f)),
                rotTrunk(Vec3(wH * 0.86f, yBelt + 0.06f, zRear + 0.12f)),
                rotTrunk(Vec3(-wH * 0.86f, yBelt + 0.06f, zRear + 0.12f)),
                glassTint, hatchBorderCol, strokeWidth = if (trunkFrac > 0.05f) 2.2f else 1.1f
            )
            addQuad(
                rotTrunk(Vec3(-wH * 0.92f, yBelt + 0.06f, zRear + 0.10f)),
                rotTrunk(Vec3(wH * 0.92f, yBelt + 0.06f, zRear + 0.10f)),
                rotTrunk(Vec3(wH * 0.90f, ySill + 0.06f, zRear)),
                rotTrunk(Vec3(-wH * 0.90f, ySill + 0.06f, zRear)),
                pearlRear, hatchBorderCol, strokeWidth = if (trunkFrac > 0.05f) 2.4f else 1.2f
            )

            // Black Folding Side Mirrors
            addQuad(
                Vec3(-wH, yBelt + 0.05f, zHood - 0.14f), Vec3(-wH - 0.22f, yBelt + 0.08f, zHood - 0.22f),
                Vec3(-wH - 0.22f, yBelt + 0.16f, zHood - 0.34f), Vec3(-wH, yBelt + 0.12f, zHood - 0.26f),
                roofBlack, depthBias = 0.08f
            )
            addQuad(
                Vec3(wH, yBelt + 0.05f, zHood - 0.14f), Vec3(wH + 0.22f, yBelt + 0.08f, zHood - 0.22f),
                Vec3(wH + 0.22f, yBelt + 0.16f, zHood - 0.34f), Vec3(wH, yBelt + 0.12f, zHood - 0.26f),
                roofBlack, depthBias = 0.08f
            )

            // Hinged 3D Side Doors (FL, FR, RL, RR swinging cleanly OUTWARD when open!)
            fun addDoorMesh(xEdge: Float, zHinge: Float, doorLen: Float, frac: Float, isLeft: Boolean) {
                if (frac < 0.02f) return
                val angle = frac * (50.0 * PI / 180.0)
                val sinA = sin(angle).toFloat()
                val cosA = cos(angle).toFloat()
                val signX = if (isLeft) -1f else 1f
                val tipX = xEdge + signX * doorLen * sinA
                val tipZ = zHinge - doorLen * cosA
                val tipRoofX = tipX - signX * 0.12f
                val hingeRoofX = xEdge - signX * 0.12f
                // Lower white door skin
                addQuad(
                    Vec3(xEdge, ySill + 0.04f, zHinge),
                    Vec3(tipX, ySill + 0.04f, tipZ),
                    Vec3(tipX, yBelt + 0.03f, tipZ),
                    Vec3(xEdge, yBelt + 0.03f, zHinge),
                    Color(0xFFF8FAFC),
                    semantic.warning,
                    strokeWidth = 2.4f,
                    depthBias = 0.16f
                )
                // Upper dark window frame
                addQuad(
                    Vec3(xEdge, yBelt + 0.03f, zHinge),
                    Vec3(tipX, yBelt + 0.03f, tipZ),
                    Vec3(tipRoofX, yRoof - 0.04f, tipZ + 0.08f),
                    Vec3(hingeRoofX, yRoof - 0.04f, zHinge - 0.06f),
                    glassTint.copy(alpha = 0.85f),
                    semantic.warning,
                    strokeWidth = 2.0f,
                    depthBias = 0.17f
                )
            }
            addDoorMesh(-wH, 0.72f, 0.82f, flDoorFrac, isLeft = true)
            addDoorMesh(wH, 0.72f, 0.82f, frDoorFrac, isLeft = false)
            addDoorMesh(-wH, -0.14f, 0.76f, rlDoorFrac, isLeft = true)
            addDoorMesh(wH, -0.14f, 0.76f, rrDoorFrac, isLeft = false)

            // Swept Front Headlamps & DRL Signatures
            val drlCol = if (lights.drl || lights.positionLamp) Color(0xFF38BDF8) else Color(0xFFCBD5E1)
            val headCol = when {
                lights.highBeam -> Color(0xFFE0F2FE)
                lights.lowBeam -> Color(0xFFBAE6FD)
                else -> Color(0xFF94A3B8)
            }
            addQuad(
                Vec3(-wH * 0.88f, yBelt - 0.15f, zF - 0.08f), Vec3(-wH * 0.50f, yBelt - 0.18f, zF - 0.02f),
                Vec3(-wH * 0.52f, yBelt - 0.10f, zF - 0.10f), Vec3(-wH * 0.90f, yBelt - 0.06f, zF - 0.18f),
                headCol, drlCol, strokeWidth = 2.0f, depthBias = 0.06f
            )
            addQuad(
                Vec3(wH * 0.50f, yBelt - 0.18f, zF - 0.02f), Vec3(wH * 0.88f, yBelt - 0.15f, zF - 0.08f),
                Vec3(wH * 0.90f, yBelt - 0.06f, zF - 0.18f), Vec3(wH * 0.52f, yBelt - 0.10f, zF - 0.10f),
                headCol, drlCol, strokeWidth = 2.0f, depthBias = 0.06f
            )

            // Two-Piece Rear Taillights, Brake & Reverse Lamps
            val tailCol = when {
                lights.brakeLamp || vehicleState.brakePedalPressed.value == true -> semantic.critical
                lights.positionLamp -> Color(0xFFEF4444).copy(alpha = 0.85f)
                else -> Color(0xFF7F1D1D)
            }
            addQuad(
                rotTrunk(Vec3(-wH * 0.88f, yBelt - 0.04f, zRear + 0.04f)),
                rotTrunk(Vec3(-wH * 0.48f, yBelt - 0.04f, zRear + 0.01f)),
                rotTrunk(Vec3(-wH * 0.52f, yBelt + 0.06f, zRear + 0.08f)),
                rotTrunk(Vec3(-wH * 0.88f, yBelt + 0.06f, zRear + 0.12f)),
                tailCol, Color(0xFFFCA5A5).copy(alpha = 0.4f), depthBias = 0.07f
            )
            addQuad(
                rotTrunk(Vec3(wH * 0.48f, yBelt - 0.04f, zRear + 0.01f)),
                rotTrunk(Vec3(wH * 0.88f, yBelt - 0.04f, zRear + 0.04f)),
                rotTrunk(Vec3(wH * 0.88f, yBelt + 0.06f, zRear + 0.12f)),
                rotTrunk(Vec3(wH * 0.52f, yBelt + 0.06f, zRear + 0.08f)),
                tailCol, Color(0xFFFCA5A5).copy(alpha = 0.4f), depthBias = 0.07f
            )
            if (lights.reverseLamp || vehicleState.isInReverse) {
                addQuad(
                    rotTrunk(Vec3(-wH * 0.42f, yBelt - 0.02f, zRear + 0.01f)),
                    rotTrunk(Vec3(wH * 0.42f, yBelt - 0.02f, zRear + 0.01f)),
                    rotTrunk(Vec3(wH * 0.40f, yBelt + 0.03f, zRear + 0.05f)),
                    rotTrunk(Vec3(-wH * 0.40f, yBelt + 0.03f, zRear + 0.05f)),
                    Color.White, depthBias = 0.08f
                )
            }

            // Sort polygons back-to-front using Painter's algorithm
            polys.sortBy { it.depth }
            for (poly in polys) {
                val path = Path().apply {
                    moveTo(poly.points[0].x, poly.points[0].y)
                    lineTo(poly.points[1].x, poly.points[1].y)
                    lineTo(poly.points[2].x, poly.points[2].y)
                    lineTo(poly.points[3].x, poly.points[3].y)
                    close()
                }
                drawPath(path, poly.fillColor)
                poly.strokeColor?.let { sc ->
                    drawPath(path, sc, style = Stroke(width = poly.strokeWidth))
                }
            }

            // 4 Projected Alloy Wheels + TPMS Corner Status Rings (placed by depth on outer fenders)
            draw3DWheel(::project, -wH - 0.06f, 0.30f, 1.21f, scale, vehicleState.tpms.fl, semantic)
            draw3DWheel(::project, wH + 0.06f, 0.30f, 1.21f, scale, vehicleState.tpms.fr, semantic)
            draw3DWheel(::project, -wH - 0.06f, 0.30f, -1.20f, scale, vehicleState.tpms.rl, semantic)
            draw3DWheel(::project, wH + 0.06f, 0.30f, -1.20f, scale, vehicleState.tpms.rr, semantic)

            // Front Fog Lamps & Indicators / Hazard Glows
            if (lights.frontFog) {
                val fL = project(Vec3(-wH * 0.72f, ySill + 0.02f, zF)).first
                val fR = project(Vec3(wH * 0.72f, ySill + 0.02f, zF)).first
                drawCircle(Color(0xFFFDE047).copy(alpha = 0.65f), scale * 0.08f, fL)
                drawCircle(Color(0xFFFDE047).copy(alpha = 0.65f), scale * 0.08f, fR)
            }
            val leftActive = lights.leftIndicatorActive || lights.hazardActive
            val rightActive = lights.rightIndicatorActive || lights.hazardActive
            if (leftActive) {
                val lf = project(Vec3(-wH * 0.90f, yBelt - 0.10f, zF - 0.14f)).first
                val lr = project(Vec3(-wH * 0.90f, yBelt + 0.02f, zRear + 0.06f)).first
                drawCircle(semantic.warning.copy(alpha = blinkAlpha), max(5f, scale * 0.07f), lf)
                drawCircle(semantic.warning.copy(alpha = blinkAlpha), max(5f, scale * 0.07f), lr)
            }
            if (rightActive) {
                val rf = project(Vec3(wH * 0.90f, yBelt - 0.10f, zF - 0.14f)).first
                val rr = project(Vec3(wH * 0.90f, yBelt + 0.02f, zRear + 0.06f)).first
                drawCircle(semantic.warning.copy(alpha = blinkAlpha), max(5f, scale * 0.07f), rf)
                drawCircle(semantic.warning.copy(alpha = blinkAlpha), max(5f, scale * 0.07f), rr)
            }
        }
    }
}

private fun DrawScope.draw3DBeam(
    project: (Vec3) -> Pair<Offset, Float>,
    xCenter: Float,
    zFront: Float,
    beamLength: Float,
    color: Color
) {
    val p0 = project(Vec3(xCenter, 0.56f, zFront)).first
    val p1 = project(Vec3(xCenter - 0.34f, 0.04f, zFront + beamLength)).first
    val p2 = project(Vec3(xCenter + 0.34f, 0.04f, zFront + beamLength)).first
    val path = Path().apply {
        moveTo(p0.x, p0.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.draw3DWheel(
    project: (Vec3) -> Pair<Offset, Float>,
    xPos: Float,
    yPos: Float,
    zPos: Float,
    scale: Float,
    tpms: TpmsWheelState,
    semantic: CockpitSemanticColors
) {
    val (center, _) = project(Vec3(xPos, yPos, zPos))
    val ringColor = when {
        tpms.sensorError || tpms.airLeakError || tpms.pressureStatus == 1 || tpms.pressureStatus == 4 -> semantic.critical
        tpms.isReady && (tpms.pressureStatus == 2 || tpms.pressureStatus == 3 || tpms.lowBattery || tpms.tempStatus >= 3) -> semantic.warning
        tpms.isReady -> semantic.good
        tpms.isCached && tpms.pressureBar != null -> semantic.warning.copy(alpha = 0.78f)
        else -> semantic.muted
    }
    val w = max(12f, scale * 0.22f)
    val h = max(20f, scale * 0.36f)
    val left = center.x - w * 0.5f
    val top = center.y - h * 0.5f
    drawRoundRect(
        color = Color(0xFF0A0F1A),
        topLeft = Offset(left, top),
        size = androidx.compose.ui.geometry.Size(w, h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.35f, w * 0.35f)
    )
    drawRoundRect(
        color = Color(0xFF64748B).copy(alpha = 0.55f),
        topLeft = Offset(left + w * 0.22f, top + h * 0.18f),
        size = androidx.compose.ui.geometry.Size(w * 0.56f, h * 0.64f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.25f, w * 0.25f)
    )
    drawRoundRect(
        color = ringColor,
        topLeft = Offset(left, top),
        size = androidx.compose.ui.geometry.Size(w, h),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.35f, w * 0.35f),
        style = Stroke(width = 2.6f)
    )
}
