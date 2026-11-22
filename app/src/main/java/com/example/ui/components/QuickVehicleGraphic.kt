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
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.model.AnimationIntensity
import com.example.model.DoorOpenState
import com.example.model.TpmsWheelState
import com.example.model.VehicleState
import com.example.ui.theme.CockpitColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interactive pseudo-3D layered graphic for Saipa Quick Automatic Full Plus:
 * - Horizontal drag rotation (-55..+55 deg) with spring return to center
 * - White body with signature bi-tone black roof, rails, cladding & side depth shading
 * - Animated FL/FR/RL/RR doors swinging OUTWARD from their front hinges + trunk lift
 * - Live exterior lamps (DRL, position, low/high beam, fog, brake, reverse, blinking indicators/hazard)
 * - Cache-aware corner TPMS rings (green=OK, amber=cached/warning, red=fault/alert)
 */
@Composable
fun QuickVehicleGraphic(
    vehicleState: VehicleState,
    animationIntensity: AnimationIntensity,
    modifier: Modifier = Modifier,
    hintLabel: String? = null,
    onClick: (() -> Unit)? = null
) {
    val animDuration = when (animationIntensity) {
        AnimationIntensity.OFF -> 0
        AnimationIntensity.SUBTLE -> 220
        AnimationIntensity.NORMAL -> 320
    }

    var targetYawDeg by remember { mutableFloatStateOf(0f) }
    val yawDeg by animateFloatAsState(
        targetValue = targetYawDeg,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "carYawDeg"
    )

    // Since doors are drawn downward (+Y) from their front hinge:
    // Left doors swing OUTWARD with positive clockwise angle (+44 / +38),
    // Right doors swing OUTWARD with negative counter-clockwise angle (-44 / -38).
    val flAngle by animateFloatAsState(
        targetValue = if (vehicleState.doors.frontLeft == DoorOpenState.OPEN) 44f else 0f,
        animationSpec = tween(animDuration), label = "flDoor"
    )
    val frAngle by animateFloatAsState(
        targetValue = if (vehicleState.doors.frontRight == DoorOpenState.OPEN) -44f else 0f,
        animationSpec = tween(animDuration), label = "frDoor"
    )
    val rlAngle by animateFloatAsState(
        targetValue = if (vehicleState.doors.rearLeft == DoorOpenState.OPEN) 38f else 0f,
        animationSpec = tween(animDuration), label = "rlDoor"
    )
    val rrAngle by animateFloatAsState(
        targetValue = if (vehicleState.doors.rearRight == DoorOpenState.OPEN) -38f else 0f,
        animationSpec = tween(animDuration), label = "rrDoor"
    )
    val trunkOpenFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.trunk == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "trunk"
    )

    val blinkAlpha = if (animationIntensity != AnimationIntensity.OFF &&
        (vehicleState.lights.leftIndicatorActive || vehicleState.lights.rightIndicatorActive || vehicleState.lights.hazardActive)
    ) {
        val inf = rememberInfiniteTransition(label = "blink")
        inf.animateFloat(
            initialValue = 0.25f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
            label = "blinkVal"
        ).value
    } else 1.0f

    val accent = MaterialTheme.colorScheme.primary
    val lights = vehicleState.lights

    Box(
        modifier = modifier
            .semantics {
                contentDescription = "Saipa Quick Automatic Full Plus interactive 3D status graphic"
            }
            .pointerInput(onClick) {
                detectTapGestures(onTap = { onClick?.invoke() })
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = { targetYawDeg = 0f },
                    onDragCancel = { targetYawDeg = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        targetYawDeg = (targetYawDeg + dragAmount * 0.28f).coerceIn(-55f, 55f)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            val yawRad = yawDeg * (PI / 180.0)
            val cosY = cos(yawRad).toFloat().coerceAtLeast(0.45f)
            val sinY = sin(yawRad).toFloat()

            val baseBodyW = (w * 0.44f).coerceAtMost(h * 0.46f)
            val bodyW = baseBodyW * (0.65f + 0.35f * cosY)
            val bodyH = (h * 0.66f).coerceAtMost(w * 0.72f)
            val depthShiftX = sinY * (baseBodyW * 0.26f)
            val left = cx - bodyW / 2f
            val top = cy - bodyH / 2f

            // Floor halo & dynamic shadow shifted slightly by pseudo-3D yaw
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(cx - depthShiftX * 0.4f, cy),
                    radius = bodyH * 0.74f
                ),
                topLeft = Offset(cx - bodyW * 0.90f - depthShiftX * 0.35f, cy - bodyH * 0.66f),
                size = Size(bodyW * 1.80f, bodyH * 1.32f)
            )

            // Front headlamp beams (low / high / fog / DRL)
            if (lights.highBeam || lights.lowBeam) {
                val beamLen = if (lights.highBeam) bodyH * 0.30f else bodyH * 0.20f
                val beamColor = if (lights.highBeam) Color(0xFF93C5FD) else Color(0xFFE0F2FE)
                val alpha = if (lights.highBeam) 0.34f else 0.22f
                drawHeadlightBeam(Offset(left + bodyW * 0.16f, top), beamLen, bodyW * 0.26f, beamColor.copy(alpha = alpha))
                drawHeadlightBeam(Offset(left + bodyW * 0.84f, top), beamLen, bodyW * 0.26f, beamColor.copy(alpha = alpha))
            }
            if (lights.frontFog) {
                drawCircle(Color(0xFFFDE047).copy(alpha = 0.35f), radius = bodyW * 0.14f, center = Offset(left + bodyW * 0.14f, top + bodyH * 0.04f))
                drawCircle(Color(0xFFFDE047).copy(alpha = 0.35f), radius = bodyW * 0.14f, center = Offset(left + bodyW * 0.86f, top + bodyH * 0.04f))
            }

            // 4 Wheels + TPMS indicators (parallax shifted underneath arch)
            val wheelW = bodyW * 0.14f
            val wheelH = bodyH * 0.16f
            drawWheelMarker(Offset(left - wheelW * 0.55f - depthShiftX * 0.15f, top + bodyH * 0.16f), Size(wheelW, wheelH), vehicleState.tpms.fl)
            drawWheelMarker(Offset(left + bodyW - wheelW * 0.45f - depthShiftX * 0.15f, top + bodyH * 0.16f), Size(wheelW, wheelH), vehicleState.tpms.fr)
            drawWheelMarker(Offset(left - wheelW * 0.55f - depthShiftX * 0.15f, top + bodyH * 0.68f), Size(wheelW, wheelH), vehicleState.tpms.rl)
            drawWheelMarker(Offset(left + bodyW - wheelW * 0.45f - depthShiftX * 0.15f, top + bodyH * 0.68f), Size(wheelW, wheelH), vehicleState.tpms.rr)

            // 3D Extruded Flank / Cladding Depth when dragged horizontally
            if (kotlin.math.abs(depthShiftX) > 1.5f) {
                val sideX = if (depthShiftX > 0f) left - depthShiftX else left + depthShiftX.let { -it * 0.1f }
                drawRoundRect(
                    color = Color(0xFF334155),
                    topLeft = Offset(sideX.coerceAtMost(left - 2f), top + 2f),
                    size = Size(bodyW + kotlin.math.abs(depthShiftX), bodyH - 4f),
                    cornerRadius = CornerRadius(bodyW * 0.24f, bodyW * 0.24f)
                )
            }

            // Dark lower cladding trim around body
            drawRoundRect(
                color = Color(0xFF1E293B),
                topLeft = Offset(left - 2.5f, top - 2.5f),
                size = Size(bodyW + 5f, bodyH + 5f),
                cornerRadius = CornerRadius(bodyW * 0.24f, bodyW * 0.24f)
            )

            // Main Saipa Quick White Body with lighting gradient reacting to 3D angle
            val lightBias = (0.5f - sinY * 0.25f).coerceIn(0.2f, 0.8f)
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        if (lightBias < 0.5f) Color(0xFFFFFFFF) else Color(0xFFE2E8F0),
                        Color(0xFFF8FAFC),
                        if (lightBias >= 0.5f) Color(0xFFE2E8F0) else Color(0xFFCBD5E1)
                    ),
                    startX = left,
                    endX = left + bodyW
                ),
                topLeft = Offset(left, top),
                size = Size(bodyW, bodyH),
                cornerRadius = CornerRadius(bodyW * 0.22f, bodyW * 0.22f)
            )

            // Upper greenhouse layer shifts slightly with depthShiftX for true 3D height feel
            val roofOffsetX = depthShiftX * 0.35f

            // Front Windshield
            drawRoundRect(
                color = Color(0xFF0F172A),
                topLeft = Offset(left + bodyW * 0.13f + roofOffsetX, top + bodyH * 0.22f),
                size = Size(bodyW * 0.74f, bodyH * 0.16f),
                cornerRadius = CornerRadius(bodyW * 0.10f, bodyW * 0.10f)
            )
            // Signature Black Roof (Saipa Quick Full Plus bi-tone)
            drawRoundRect(
                color = Color(0xFF090D16),
                topLeft = Offset(left + bodyW * 0.15f + roofOffsetX, top + bodyH * 0.35f),
                size = Size(bodyW * 0.70f, bodyH * 0.37f),
                cornerRadius = CornerRadius(bodyW * 0.07f, bodyW * 0.07f)
            )
            // Roof rails
            drawLine(
                color = Color(0xFF64748B),
                start = Offset(left + bodyW * 0.19f + roofOffsetX, top + bodyH * 0.36f),
                end = Offset(left + bodyW * 0.19f + roofOffsetX, top + bodyH * 0.71f),
                strokeWidth = 3f
            )
            drawLine(
                color = Color(0xFF64748B),
                start = Offset(left + bodyW * 0.81f + roofOffsetX, top + bodyH * 0.36f),
                end = Offset(left + bodyW * 0.81f + roofOffsetX, top + bodyH * 0.71f),
                strokeWidth = 3f
            )
            // Rear Window
            drawRoundRect(
                color = Color(0xFF0F172A),
                topLeft = Offset(left + bodyW * 0.17f + roofOffsetX, top + bodyH * 0.73f),
                size = Size(bodyW * 0.66f, bodyH * 0.13f),
                cornerRadius = CornerRadius(bodyW * 0.08f, bodyW * 0.08f)
            )

            // Side Mirrors (black)
            drawRoundRect(
                color = Color(0xFF0F172A),
                topLeft = Offset(left - bodyW * 0.10f, top + bodyH * 0.28f),
                size = Size(bodyW * 0.12f, bodyH * 0.05f),
                cornerRadius = CornerRadius(4f, 4f)
            )
            drawRoundRect(
                color = Color(0xFF0F172A),
                topLeft = Offset(left + bodyW - bodyW * 0.02f, top + bodyH * 0.28f),
                size = Size(bodyW * 0.12f, bodyH * 0.05f),
                cornerRadius = CornerRadius(4f, 4f)
            )

            // Animated Side Doors (ALL 4 swing OUTWARD cleanly!)
            val doorLen = bodyH * 0.21f
            drawSideDoor(
                hinge = Offset(left, top + bodyH * 0.31f),
                length = doorLen,
                angleDeg = flAngle,
                isOpen = vehicleState.doors.frontLeft == DoorOpenState.OPEN,
                isLeft = true
            )
            drawSideDoor(
                hinge = Offset(left + bodyW, top + bodyH * 0.31f),
                length = doorLen,
                angleDeg = frAngle,
                isOpen = vehicleState.doors.frontRight == DoorOpenState.OPEN,
                isLeft = false
            )
            drawSideDoor(
                hinge = Offset(left, top + bodyH * 0.55f),
                length = doorLen * 0.92f,
                angleDeg = rlAngle,
                isOpen = vehicleState.doors.rearLeft == DoorOpenState.OPEN,
                isLeft = true
            )
            drawSideDoor(
                hinge = Offset(left + bodyW, top + bodyH * 0.55f),
                length = doorLen * 0.92f,
                angleDeg = rrAngle,
                isOpen = vehicleState.doors.rearRight == DoorOpenState.OPEN,
                isLeft = false
            )

            // Animated Trunk Lid indicator (lifts outward at rear)
            if (trunkOpenFrac > 0.02f) {
                val trunkShift = bodyH * 0.10f * trunkOpenFrac
                drawRoundRect(
                    color = CockpitColors.StatusWarning.copy(alpha = 0.90f),
                    topLeft = Offset(left + bodyW * 0.18f, top + bodyH - 3f + trunkShift * 0.45f),
                    size = Size(bodyW * 0.64f, 6f + trunkShift * 0.55f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }

            // Front DRL / Headlamps
            val drlColor = if (lights.drl || lights.positionLamp) Color(0xFF38BDF8) else Color(0xFF94A3B8)
            drawRoundRect(drlColor, Offset(left + bodyW * 0.10f, top + 3f), Size(bodyW * 0.19f, 5f), CornerRadius(3f, 3f))
            drawRoundRect(drlColor, Offset(left + bodyW * 0.71f, top + 3f), Size(bodyW * 0.19f, 5f), CornerRadius(3f, 3f))

            // Rear Tail / Brake / Reverse lamps
            val tailColor = when {
                lights.brakeLamp || vehicleState.brakePedalPressed.value == true -> CockpitColors.StatusCritical
                lights.positionLamp -> Color(0xFFEF4444).copy(alpha = 0.72f)
                else -> Color(0xFF7F1D1D)
            }
            drawRoundRect(tailColor, Offset(left + bodyW * 0.10f, top + bodyH - 7f), Size(bodyW * 0.22f, 5f), CornerRadius(3f, 3f))
            drawRoundRect(tailColor, Offset(left + bodyW * 0.68f, top + bodyH - 7f), Size(bodyW * 0.22f, 5f), CornerRadius(3f, 3f))

            if (lights.reverseLamp || vehicleState.isInReverse) {
                drawRoundRect(Color.White, Offset(left + bodyW * 0.34f, top + bodyH - 6f), Size(bodyW * 0.32f, 4f), CornerRadius(2f, 2f))
            }

            // Indicators & Hazard
            val leftActive = lights.leftIndicatorActive || lights.hazardActive
            val rightActive = lights.rightIndicatorActive || lights.hazardActive
            if (leftActive) {
                drawCircle(CockpitColors.StatusWarning.copy(alpha = blinkAlpha), 6f, Offset(left + 4f, top + 10f))
                drawCircle(CockpitColors.StatusWarning.copy(alpha = blinkAlpha), 6f, Offset(left + 4f, top + bodyH - 10f))
            }
            if (rightActive) {
                drawCircle(CockpitColors.StatusWarning.copy(alpha = blinkAlpha), 6f, Offset(left + bodyW - 4f, top + 10f))
                drawCircle(CockpitColors.StatusWarning.copy(alpha = blinkAlpha), 6f, Offset(left + bodyW - 4f, top + bodyH - 10f))
            }
        }

        if (!hintLabel.isNullOrBlank()) {
            Text(
                text = hintLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .padding(horizontal = 6.dp, vertical = 1.dp)
            )
        }
    }
}

private fun DrawScope.drawHeadlightBeam(origin: Offset, length: Float, spread: Float, color: Color) {
    val path = Path().apply {
        moveTo(origin.x, origin.y)
        lineTo(origin.x - spread, origin.y - length)
        lineTo(origin.x + spread, origin.y - length)
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawWheelMarker(topLeft: Offset, size: Size, tpms: TpmsWheelState) {
    val ringColor = when {
        tpms.sensorError || tpms.airLeakError || tpms.pressureStatus == 1 || tpms.pressureStatus == 4 -> CockpitColors.StatusCritical
        tpms.isReady && (tpms.pressureStatus == 2 || tpms.pressureStatus == 3 || tpms.lowBattery || tpms.tempStatus >= 3) -> CockpitColors.StatusWarning
        tpms.isReady -> CockpitColors.StatusGood
        tpms.isCached && tpms.pressureBar != null -> CockpitColors.StatusWarning.copy(alpha = 0.78f)
        else -> CockpitColors.StatusMuted
    }
    drawRoundRect(Color(0xFF0F172A), topLeft, size, CornerRadius(4f, 4f))
    drawRoundRect(ringColor, topLeft, size, CornerRadius(4f, 4f), style = Stroke(width = 2.5f))
}

private fun DrawScope.drawSideDoor(
    hinge: Offset,
    length: Float,
    angleDeg: Float,
    isOpen: Boolean,
    isLeft: Boolean
) {
    if (kotlin.math.abs(angleDeg) < 0.5f && !isOpen) return
    val color = if (isOpen) CockpitColors.StatusWarning else Color(0xFFE2E8F0)
    rotate(degrees = angleDeg, pivot = hinge) {
        val xOffset = if (isLeft) -5f else 0f
        drawRoundRect(
            color = color,
            topLeft = Offset(hinge.x + xOffset, hinge.y),
            size = Size(5.5f, length),
            cornerRadius = CornerRadius(3f, 3f)
        )
    }
}
