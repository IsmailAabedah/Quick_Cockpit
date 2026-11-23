package com.example.ui.components

import android.opengl.GLSurfaceView
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AnimationIntensity
import com.example.model.DoorOpenState
import com.example.model.VehicleState
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.gl3d.GlGpuCapabilityProbe
import com.example.vehicle.gl3d.GlbModelParser
import com.example.vehicle.gl3d.GlbVehicleAsset
import com.example.vehicle.gl3d.QuickGlbRenderer
import com.example.vehicle.gl3d.SafeMsaaOrStandardEglConfigChooser
import com.example.vehicle.gl3d.VehicleLightingUniforms
import com.example.vehicle.gl3d.VehiclePanelPose
import kotlin.math.abs

@Composable
fun QuickGlbVehicleViewport(
    vehicleState: VehicleState,
    animationIntensity: AnimationIntensity,
    hoodPreviewOpen: Boolean,
    useFallbackCanvas: Boolean,
    resetCameraToken: Int,
    diagnostics: DiagnosticCenter?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var asset by remember { mutableStateOf<GlbVehicleAsset?>(GlbModelParser.peekCached()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var glError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        if (asset == null && loadError == null) {
            runCatching { GlbModelParser.loadFromAssets(context) }
                .onSuccess { loaded ->
                    asset = loaded
                    GlGpuCapabilityProbe.reportGlbLoaded(loaded, diagnostics)
                }
                .onFailure { t ->
                    val reason = t.message ?: t.javaClass.simpleName
                    loadError = reason
                    GlGpuCapabilityProbe.reportFallback("GLB load failed: $reason", diagnostics)
                }
        } else if (asset != null) {
            GlGpuCapabilityProbe.reportGlbLoaded(asset!!, diagnostics)
        }
    }

    // Should fallback cleanly whenever Canvas mode is forced, GLB missing/corrupt, or ES context failed
    if (useFallbackCanvas || loadError != null || glError != null || asset == null) {
        QuickVehicleGraphic(
            vehicleState = vehicleState,
            animationIntensity = animationIntensity,
            modifier = modifier.testTag("vehicle_canvas_fallback")
        )
        return
    }

    val loadedAsset = asset!!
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
            initialValue = 0.15f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
            label = "glb_blink_wave"
        ).value
    } else if (blinkActive) 1.0f else 0.0f

    var targetYawDeg by remember { mutableFloatStateOf(-34f) }
    var targetPitchDeg by remember { mutableFloatStateOf(16f) }
    LaunchedEffect(resetCameraToken) {
        if (resetCameraToken > 0) {
            targetYawDeg = -34f
            targetPitchDeg = 16f
        }
    }
    val smoothYaw by animateFloatAsState(
        targetValue = targetYawDeg,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "glb_yaw"
    )
    val smoothPitch by animateFloatAsState(
        targetValue = targetPitchDeg,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "glb_pitch"
    )

    var glSurfaceRef by remember { mutableStateOf<GLSurfaceView?>(null) }

    val renderer = remember(loadedAsset) {
        QuickGlbRenderer(
            asset = loadedAsset,
            diagnostics = diagnostics,
            onGlError = { msg -> glError = msg }
        )
    }

    val currentSpeed = vehicleState.speedKmh.value ?: 0
    val isPanelMoving = (flDoorFrac > 0.001f && flDoorFrac < 0.999f) ||
        (frDoorFrac > 0.001f && frDoorFrac < 0.999f) ||
        (rlDoorFrac > 0.001f && rlDoorFrac < 0.999f) ||
        (rrDoorFrac > 0.001f && rrDoorFrac < 0.999f) ||
        (trunkFrac > 0.001f && trunkFrac < 0.999f) ||
        (hoodFrac > 0.001f && hoodFrac < 0.999f)
    val shouldContinuousRender = (currentSpeed > 0 || isPanelMoving) && animationIntensity != AnimationIntensity.OFF

    // Push latest pose, lighting, speed, and camera whenever state changes
    LaunchedEffect(
        flDoorFrac, frDoorFrac, rlDoorFrac, rrDoorFrac, hoodFrac, trunkFrac,
        currentSpeed, vehicleState.isInReverse, animationIntensity,
        smoothYaw, smoothPitch, vehicleState.lights,
        vehicleState.brakePedalPressed.value, blinkWave,
        shouldContinuousRender, glSurfaceRef
    ) {
        renderer.targetPose = VehiclePanelPose(
            frontLeftDoorFrac = flDoorFrac,
            frontRightDoorFrac = frDoorFrac,
            rearLeftDoorFrac = rlDoorFrac,
            rearRightDoorFrac = rrDoorFrac,
            hoodPreviewFrac = hoodFrac,
            trunkFrac = trunkFrac
        )
        renderer.speedKmh = currentSpeed
        renderer.isReverse = vehicleState.isInReverse
        renderer.animationsEnabled = animationIntensity != AnimationIntensity.OFF
        renderer.targetLights = VehicleLightingUniforms.fromVehicleState(vehicleState, blinkWave)
        renderer.cameraYawDeg = smoothYaw
        renderer.cameraPitchDeg = smoothPitch
        glSurfaceRef?.let { view ->
            val desiredMode = if (shouldContinuousRender) {
                GLSurfaceView.RENDERMODE_CONTINUOUSLY
            } else {
                GLSurfaceView.RENDERMODE_WHEN_DIRTY
            }
            if (view.renderMode != desiredMode) {
                view.renderMode = desiredMode
            }
            view.requestRender()
        }
    }

    DisposableEffect(lifecycleOwner, glSurfaceRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glSurfaceRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> glSurfaceRef?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glSurfaceRef?.onPause()
            glSurfaceRef = null
        }
    }

    Box(
        modifier = modifier
            .testTag("vehicle_glb_viewport")
            .pointerInput(Unit) {
                detectDragGestures { _, dragAmount ->
                    targetYawDeg = (targetYawDeg + dragAmount.x * 0.42f)
                    if (abs(targetYawDeg) > 3600f) targetYawDeg %= 360f
                    targetPitchDeg = (targetPitchDeg + dragAmount.y * 0.22f).coerceIn(5f, 56f)
                }
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                runCatching {
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(2)
                        setEGLConfigChooser(SafeMsaaOrStandardEglConfigChooser())
                        preserveEGLContextOnPause = false
                        setRenderer(renderer)
                        renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                        glSurfaceRef = this
                    }
                }.getOrElse { t ->
                    val reason = t.message ?: t.javaClass.simpleName
                    glError = reason
                    GlGpuCapabilityProbe.reportFallback("GLSurfaceView init failed: $reason", diagnostics)
                    android.view.View(ctx)
                }
            },
            update = { view ->
                if (view is GLSurfaceView) {
                    glSurfaceRef = view
                    view.requestRender()
                }
            }
        )
    }
}
