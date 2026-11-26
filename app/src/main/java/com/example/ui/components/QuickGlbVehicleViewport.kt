package com.example.ui.components

import android.view.View
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AnimationIntensity
import com.example.model.AppLanguage
import com.example.model.DoorOpenState
import com.example.model.VehicleState
import com.example.ui.theme.CockpitColors
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.gl3d.GlGpuCapabilityProbe
import com.example.vehicle.gl3d.GlbLightweightScene
import com.example.vehicle.gl3d.GlbModelParser
import com.example.vehicle.gl3d.QuickGlTextureView
import com.example.vehicle.gl3d.QuickGlbRenderer
import com.example.vehicle.gl3d.VehicleLightingUniforms
import com.example.vehicle.gl3d.VehiclePanelPose
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickGlbVehicleViewport(
    vehicleState: VehicleState,
    animationIntensity: AnimationIntensity,
    hoodPreviewOpen: Boolean = false,
    resetCameraToken: Int = 0,
    language: AppLanguage = AppLanguage.AR,
    diagnostics: DiagnosticCenter? = null,
    showHudOverlay: Boolean = true,
    onTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var scene by remember { mutableStateOf<GlbLightweightScene?>(GlbModelParser.peekLightweightCached()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var glError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (scene == null && loadError == null) {
            runCatching { GlbModelParser.loadLightweightFromAssets(context) }
                .onSuccess { loadedScene ->
                    scene = loadedScene
                    GlGpuCapabilityProbe.reportGlbLoaded(loadedScene.sourceAsset, diagnostics)
                    diagnostics?.log(
                        component = "VehicleGL3D",
                        level = "INFO",
                        message = "Optimized GLB scene: tris=${loadedScene.stats.rawTriangles}->${loadedScene.stats.optimizedTriangles}, verts=${loadedScene.stats.rawVertices}->${loadedScene.stats.optimizedVertices}, culled=${loadedScene.stats.hiddenCulledTriangles}"
                    )
                }
                .onFailure { t ->
                    val reason = t.message ?: t.javaClass.simpleName
                    loadError = reason
                    GlGpuCapabilityProbe.reportFallback("GLB load failed: $reason", diagnostics)
                }
        } else if (scene != null) {
            GlGpuCapabilityProbe.reportGlbLoaded(scene!!.sourceAsset, diagnostics)
        }
    }

    if (loadError != null || glError != null) {
        Box(modifier = modifier) {
            QuickVehicleGraphic(
                vehicleState = vehicleState,
                animationIntensity = animationIntensity,
                onClick = onTap,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("vehicle_canvas_fallback")
            )
            if (showHudOverlay) {
                VehicleViewportHudOverlay(
                    vehicleState = vehicleState,
                    language = language,
                    blinkAlpha = 1f,
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }
        }
        return
    }

    val loadedScene = scene
    if (loadedScene == null) {
        Box(
            modifier = modifier
                .background(Color(0xFF0C121D))
                .testTag("vehicle_glb_viewport"),
            contentAlignment = Alignment.Center
        ) {
            if (showHudOverlay) {
                VehicleViewportHudOverlay(
                    vehicleState = vehicleState,
                    language = language,
                    blinkAlpha = 1f,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(6.dp)
                )
            }
        }
        return
    }
    val animDuration = when (animationIntensity) {
        AnimationIntensity.OFF -> 0
        AnimationIntensity.SUBTLE -> 220
        AnimationIntensity.NORMAL -> 320
    }

    val flDoorFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.frontLeft == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "glb_fl"
    )
    val frDoorFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.frontRight == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "glb_fr"
    )
    val rlDoorFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.rearLeft == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "glb_rl"
    )
    val rrDoorFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.rearRight == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "glb_rr"
    )
    val trunkFrac by animateFloatAsState(
        targetValue = if (vehicleState.doors.trunk == DoorOpenState.OPEN) 1f else 0f,
        animationSpec = tween(animDuration), label = "glb_boot"
    )
    val hoodFrac by animateFloatAsState(
        targetValue = if (hoodPreviewOpen) 1f else 0f,
        animationSpec = tween(animDuration), label = "glb_bonnet_preview"
    )

    val blinkActive = vehicleState.lights.leftIndicatorActive ||
        vehicleState.lights.rightIndicatorActive ||
        vehicleState.lights.hazardActive
    val blinkWave = if (animationIntensity != AnimationIntensity.OFF && blinkActive) {
        val inf = rememberInfiniteTransition(label = "glb_blink")
        inf.animateFloat(
            initialValue = 0.08f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
            label = "glb_blink_wave"
        ).value
    } else if (blinkActive) 1.0f else 0.0f

    // Smart auto-focus angle so doors, trunk, headlights, brake & reverse are naturally visible
    val onlyPassengerDoorOpen =
        (vehicleState.doors.frontRight == DoorOpenState.OPEN || vehicleState.doors.rearRight == DoorOpenState.OPEN) &&
            vehicleState.doors.frontLeft != DoorOpenState.OPEN &&
            vehicleState.doors.rearLeft != DoorOpenState.OPEN
    val rearFocusNeeded = vehicleState.doors.trunk == DoorOpenState.OPEN ||
        vehicleState.isInReverse ||
        vehicleState.lights.reverseLamp

    val autoYawDeg = when {
        rearFocusNeeded -> -138f
        onlyPassengerDoorOpen -> 46f
        hoodPreviewOpen -> -34f
        else -> -46f
    }
    val autoPitchDeg = if (rearFocusNeeded) 24f else 22f

    var manualOrbitActive by remember { mutableStateOf(false) }
    var manualYawDeg by remember { mutableFloatStateOf(-46f) }
    var manualPitchDeg by remember { mutableFloatStateOf(22f) }

    LaunchedEffect(resetCameraToken) {
        if (resetCameraToken > 0) {
            manualOrbitActive = false
            manualYawDeg = autoYawDeg
            manualPitchDeg = autoPitchDeg
        }
    }

    val targetYawDeg = if (manualOrbitActive) manualYawDeg else autoYawDeg
    val targetPitchDeg = if (manualOrbitActive) manualPitchDeg else autoPitchDeg

    val smoothYaw by animateFloatAsState(
        targetValue = targetYawDeg,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
        label = "glb_yaw"
    )
    val smoothPitch by animateFloatAsState(
        targetValue = targetPitchDeg,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
        label = "glb_pitch"
    )

    var glTextureViewRef by remember { mutableStateOf<QuickGlTextureView?>(null) }

    val renderer = remember(loadedScene) {
        QuickGlbRenderer(
            scene = loadedScene,
            diagnostics = diagnostics,
            onGlError = { msg -> glError = msg }
        )
    }

    val isPanelMoving = (flDoorFrac > 0.001f && flDoorFrac < 0.999f) ||
        (frDoorFrac > 0.001f && frDoorFrac < 0.999f) ||
        (rlDoorFrac > 0.001f && rlDoorFrac < 0.999f) ||
        (rrDoorFrac > 0.001f && rrDoorFrac < 0.999f) ||
        (trunkFrac > 0.001f && trunkFrac < 0.999f) ||
        (hoodFrac > 0.001f && hoodFrac < 0.999f)
    val isCameraMoving = abs(smoothYaw - targetYawDeg) > 0.25f || abs(smoothPitch - targetPitchDeg) > 0.25f
    val shouldContinuousRender = (isPanelMoving || isCameraMoving) &&
        animationIntensity != AnimationIntensity.OFF

    val computedPose = VehiclePanelPose(
        frontLeftDoorFrac = flDoorFrac,
        frontRightDoorFrac = frDoorFrac,
        rearLeftDoorFrac = rlDoorFrac,
        rearRightDoorFrac = rrDoorFrac,
        hoodPreviewFrac = hoodFrac,
        trunkFrac = trunkFrac
    )
    val computedLights = VehicleLightingUniforms.fromVehicleState(vehicleState, blinkWave)
    var lastRenderSig by remember(renderer) { mutableStateOf<Int?>(null) }

    // SideEffect updates renderer volatiles synchronously without restarting coroutines every frame!
    SideEffect {
        renderer.targetPose = computedPose
        renderer.speedKmh = 0
        renderer.isReverse = vehicleState.isInReverse
        renderer.animationsEnabled = animationIntensity != AnimationIntensity.OFF
        renderer.targetLights = computedLights
        renderer.cameraYawDeg = smoothYaw
        renderer.cameraPitchDeg = smoothPitch
        val sig = arrayOf(
            computedPose,
            computedLights,
            smoothYaw,
            smoothPitch,
            shouldContinuousRender
        ).contentHashCode()
        if (lastRenderSig != sig) {
            lastRenderSig = sig
            glTextureViewRef?.let { tv ->
                tv.setContinuousRender(shouldContinuousRender)
                tv.requestRender()
            }
        }
    }

    DisposableEffect(lifecycleOwner, glTextureViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glTextureViewRef?.onResumeRender()
                Lifecycle.Event.ON_PAUSE -> glTextureViewRef?.onPauseRender()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glTextureViewRef?.onPauseRender()
        }
    }

    Box(
        modifier = modifier
            .testTag("vehicle_glb_viewport")
            .pointerInput(onTap) {
                if (onTap != null) {
                    detectTapGestures(onTap = { onTap() })
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        if (!manualOrbitActive) {
                            manualYawDeg = smoothYaw
                            manualPitchDeg = smoothPitch
                            manualOrbitActive = true
                        }
                    },
                    onDrag = { _, dragAmount ->
                        manualYawDeg += dragAmount.x * 0.45f
                        if (abs(manualYawDeg) > 3600f) manualYawDeg %= 360f
                        manualPitchDeg = (manualPitchDeg + dragAmount.y * 0.24f).coerceIn(6f, 56f)
                    }
                )
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                runCatching {
                    QuickGlTextureView(
                        context = ctx,
                        renderer = renderer,
                        onError = { msg ->
                            glError = msg
                            GlGpuCapabilityProbe.reportFallback("Texture GL error: $msg", diagnostics)
                        }
                    ).also { glTextureViewRef = it }
                }.getOrElse { t ->
                    val reason = t.message ?: t.javaClass.simpleName
                    glError = reason
                    GlGpuCapabilityProbe.reportFallback("TextureView init failed: $reason", diagnostics)
                    View(ctx)
                }
            },
            update = { view ->
                if (view is QuickGlTextureView) {
                    glTextureViewRef = view
                    view.setContinuousRender(shouldContinuousRender)
                    view.requestRender()
                }
            }
        )

        if (showHudOverlay) {
            VehicleViewportHudOverlay(
                vehicleState = vehicleState,
                language = language,
                blinkAlpha = blinkWave,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VehicleViewportHudOverlay(
    vehicleState: VehicleState,
    language: AppLanguage,
    blinkAlpha: Float,
    modifier: Modifier = Modifier
) {
    val lights = vehicleState.lights
    val doors = vehicleState.doors
    val brakeOn = lights.brakeLamp || vehicleState.brakePedalPressed.value == true
    val reverseOn = lights.reverseLamp || vehicleState.isInReverse
    val leftInd = lights.leftIndicatorActive || lights.hazardActive
    val rightInd = lights.rightIndicatorActive || lights.hazardActive

    Box(modifier = modifier.fillMaxSize()) {
        // Top-start active exterior lighting pills (only shown when active)
        FlowRow(
            modifier = Modifier.align(Alignment.TopStart),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (lights.highBeam) {
                HudPill(
                    text = when (language) {
                        AppLanguage.AR -> "عالي"
                        AppLanguage.EN -> "HIGH"
                        AppLanguage.FA -> "نور بالا"
                    },
                    bg = Color(0xFF1D4ED8).copy(alpha = 0.86f),
                    fg = Color.White
                )
            } else if (lights.lowBeam) {
                HudPill(
                    text = when (language) {
                        AppLanguage.AR -> "واطي"
                        AppLanguage.EN -> "LOW"
                        AppLanguage.FA -> "نور پایین"
                    },
                    bg = Color(0xFF0284C7).copy(alpha = 0.84f),
                    fg = Color.White
                )
            } else if (lights.drl || lights.positionLamp) {
                HudPill(
                    text = "DRL",
                    bg = Color(0xFF0369A1).copy(alpha = 0.78f),
                    fg = Color(0xFFE0F2FE)
                )
            }

            if (lights.hazardActive) {
                HudPill(
                    text = when (language) {
                        AppLanguage.AR -> "فلشر ◄►"
                        AppLanguage.EN -> "HAZARD ◄►"
                        AppLanguage.FA -> "فلاشر ◄►"
                    },
                    bg = CockpitColors.StatusWarning.copy(alpha = (0.35f + 0.6f * blinkAlpha).coerceIn(0f, 1f)),
                    fg = Color.Black
                )
            } else {
                if (leftInd) {
                    HudPill(
                        text = "◄",
                        bg = CockpitColors.StatusWarning.copy(alpha = (0.35f + 0.6f * blinkAlpha).coerceIn(0f, 1f)),
                        fg = Color.Black
                    )
                }
                if (rightInd) {
                    HudPill(
                        text = "►",
                        bg = CockpitColors.StatusWarning.copy(alpha = (0.35f + 0.6f * blinkAlpha).coerceIn(0f, 1f)),
                        fg = Color.Black
                    )
                }
            }

            if (brakeOn) {
                HudPill(
                    text = when (language) {
                        AppLanguage.AR -> "فرامل"
                        AppLanguage.EN -> "BRAKE"
                        AppLanguage.FA -> "ترمز"
                    },
                    bg = CockpitColors.StatusCritical.copy(alpha = 0.88f),
                    fg = Color.White
                )
            }

            if (reverseOn) {
                HudPill(
                    text = "R",
                    bg = Color(0xFFF8FAFC).copy(alpha = 0.90f),
                    fg = Color(0xFF0F172A)
                )
            }
        }

        // Bottom-start open doors / trunk chips (only shown when open)
        if (doors.anyOpenIncludingTrunk) {
            val openLabels = buildList {
                if (doors.frontLeft == DoorOpenState.OPEN) add(
                    when (language) { AppLanguage.AR -> "أمام يسار"; AppLanguage.EN -> "FL"; AppLanguage.FA -> "جلو چپ" }
                )
                if (doors.frontRight == DoorOpenState.OPEN) add(
                    when (language) { AppLanguage.AR -> "أمام يمين"; AppLanguage.EN -> "FR"; AppLanguage.FA -> "جلو راست" }
                )
                if (doors.rearLeft == DoorOpenState.OPEN) add(
                    when (language) { AppLanguage.AR -> "خلف يسار"; AppLanguage.EN -> "RL"; AppLanguage.FA -> "عقب چپ" }
                )
                if (doors.rearRight == DoorOpenState.OPEN) add(
                    when (language) { AppLanguage.AR -> "خلف يمين"; AppLanguage.EN -> "RR"; AppLanguage.FA -> "عقب راست" }
                )
                if (doors.trunk == DoorOpenState.OPEN) add(
                    when (language) { AppLanguage.AR -> "الصندوق"; AppLanguage.EN -> "TRUNK"; AppLanguage.FA -> "صندوق" }
                )
            }
            HudPill(
                text = openLabels.joinToString(" • "),
                bg = CockpitColors.StatusWarning.copy(alpha = 0.90f),
                fg = Color(0xFF111827),
                modifier = Modifier.align(Alignment.BottomStart)
            )
        }
    }
}

@Composable
private fun HudPill(
    text: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = fg,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}
