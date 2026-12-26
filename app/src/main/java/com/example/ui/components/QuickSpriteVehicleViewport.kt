package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.model.SeatbeltState
import com.example.model.SignalStatus
import com.example.model.VehicleState
import com.example.ui.theme.LocalCockpitSemanticColors
import com.example.ui.theme.LocalCockpitThemeSpec
import com.example.ui.touch.LocalTouchFeedbackController
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.sprite.FloorLightingGlow
import com.example.vehicle.sprite.SpriteManifestParser
import com.example.vehicle.sprite.VehicleSpriteCache
import com.example.vehicle.sprite.VehicleSpriteCanvasView

private object VehicleStartupSessionGate {
    @Volatile
    var startupSpinPlayed: Boolean = false
}

/**
 * Interactive 60fps Canvas vehicle showcase for Saipa Quick Automatic Full Plus.
 * Replaces real-time OpenGL GLB rendering with pre-rendered transparent WebP sprite layers
 * over a theme- and day/night-adaptive showroom stage.
 */
@Composable
fun QuickSpriteVehicleViewport(
    vehicleState: VehicleState,
    animationIntensity: AnimationIntensity,
    hoodPreviewOpen: Boolean = false,
    resetCameraToken: Int = 0,
    language: AppLanguage = AppLanguage.AR,
    diagnostics: DiagnosticCenter? = null,
    showHudOverlay: Boolean = true,
    showSensorSummary: Boolean = false,
    visualScale: Float = 1f,
    onTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val touchFeedbackController = LocalTouchFeedbackController.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val manifest = remember(context) {
        runCatching { SpriteManifestParser.loadFromAssets(context) }
            .onFailure { t ->
                diagnostics?.log(
                    component = "VehicleSprite",
                    level = "ERROR",
                    message = "Failed to load sprite manifest: ${t.message}"
                )
            }
            .getOrNull()
    }

    if (manifest == null) {
        Box(modifier = modifier.testTag("vehicle_sprite_viewport")) {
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
                    showSensorSummary = showSensorSummary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                )
            }
        }
        return
    }

    val cache = remember(context) { VehicleSpriteCache.shared(context) }
    val isDaylight = LocalCockpitThemeSpec.current.isDaylight
    val shouldPlayStartupSpin = remember {
        if (!VehicleStartupSessionGate.startupSpinPlayed) {
            VehicleStartupSessionGate.startupSpinPlayed = true
            true
        } else {
            false
        }
    }

    var floorGlow by remember { mutableStateOf(FloorLightingGlow()) }
    var spriteViewRef by remember { mutableStateOf<VehicleSpriteCanvasView?>(null) }

    val blinkActive = vehicleState.lights.leftIndicatorActive ||
        vehicleState.lights.rightIndicatorActive ||
        vehicleState.lights.hazardActive
    val hudBlinkWave = if (animationIntensity != AnimationIntensity.OFF && blinkActive) {
        val inf = rememberInfiniteTransition(label = "hud_blink")
        inf.animateFloat(
            initialValue = 0.20f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(380), RepeatMode.Reverse),
            label = "hud_blink_wave"
        ).value
    } else if (blinkActive) 1.0f else 0.0f

    LaunchedEffect(resetCameraToken) {
        if (resetCameraToken > 0) {
            spriteViewRef?.resetCamera()
        }
    }

    DisposableEffect(lifecycleOwner, spriteViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> spriteViewRef?.setPaused(false)
                Lifecycle.Event.ON_PAUSE -> spriteViewRef?.setPaused(true)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            spriteViewRef?.setPaused(true)
        }
    }

    Box(
        modifier = modifier
            .testTag("vehicle_sprite_viewport")
            .pointerInput(onTap) {
                if (onTap != null) {
                    detectTapGestures(onTap = {
                        touchFeedbackController?.playClick()
                        onTap()
                    })
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { spriteViewRef?.beginDrag() },
                    onDragEnd = { spriteViewRef?.endDrag() },
                    onDragCancel = { spriteViewRef?.endDrag() },
                    onHorizontalDrag = { _, dragAmount ->
                        spriteViewRef?.dragHorizontal(dragAmount)
                    }
                )
            }
    ) {
        VehicleShowroomBackdrop(
            floorGlow = floorGlow,
            modifier = Modifier.fillMaxSize()
        )

        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val scale = visualScale.coerceIn(1f, 1.25f)
                    scaleX = scale
                    scaleY = scale
                },
            factory = { ctx ->
                VehicleSpriteCanvasView(
                    context = ctx,
                    manifest = manifest,
                    cache = cache,
                    playStartupSpin = shouldPlayStartupSpin,
                    onFloorGlowChanged = { nextGlow -> floorGlow = nextGlow }
                ).also { view ->
                    spriteViewRef = view
                    view.updateInputs(vehicleState, hoodPreviewOpen, animationIntensity, isDaylight)
                }
            },
            update = { view ->
                spriteViewRef = view
                view.updateInputs(vehicleState, hoodPreviewOpen, animationIntensity, isDaylight)
            }
        )

        if (showHudOverlay) {
            VehicleViewportHudOverlay(
                vehicleState = vehicleState,
                language = language,
                blinkAlpha = hudBlinkWave,
                showSensorSummary = showSensorSummary,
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
    showSensorSummary: Boolean,
    modifier: Modifier = Modifier
) {
    val semantic = LocalCockpitSemanticColors.current
    val lights = vehicleState.lights
    val doors = vehicleState.doors
    val brakeOn = lights.brakeLamp || vehicleState.brakePedalPressed.value == true
    val reverseOn = lights.reverseLamp || vehicleState.isInReverse
    val leftInd = lights.leftIndicatorActive || lights.hazardActive
    val rightInd = lights.rightIndicatorActive || lights.hazardActive

    Box(modifier = modifier.fillMaxSize()) {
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

            if (lights.frontFog) {
                HudPill(
                    text = when (language) {
                        AppLanguage.AR -> "ضباب"
                        AppLanguage.EN -> "FOG"
                        AppLanguage.FA -> "مه‌شکن"
                    },
                    bg = semantic.warning.copy(alpha = 0.90f),
                    fg = semantic.onWarning
                )
            }

            if (lights.hazardActive) {
                HudPill(
                    text = when (language) {
                        AppLanguage.AR -> "فلشر ◄►"
                        AppLanguage.EN -> "HAZARD ◄►"
                        AppLanguage.FA -> "فلاشر ◄►"
                    },
                    bg = semantic.warning.copy(alpha = (0.35f + 0.6f * blinkAlpha).coerceIn(0f, 1f)),
                    fg = semantic.onWarning
                )
            } else {
                if (leftInd) {
                    HudPill(
                        text = "◄",
                        bg = semantic.warning.copy(alpha = (0.35f + 0.6f * blinkAlpha).coerceIn(0f, 1f)),
                        fg = semantic.onWarning
                    )
                }
                if (rightInd) {
                    HudPill(
                        text = "►",
                        bg = semantic.warning.copy(alpha = (0.35f + 0.6f * blinkAlpha).coerceIn(0f, 1f)),
                        fg = semantic.onWarning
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
                    bg = semantic.critical.copy(alpha = 0.88f),
                    fg = semantic.onCritical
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

        if (showSensorSummary) {
            val (doorsColor, doorsFg) = when {
                doors.anyOpenIncludingTrunk -> semantic.warning to semantic.onWarning
                doors.status == SignalStatus.LIVE -> semantic.good to semantic.onGood
                else -> semantic.muted to Color.White
            }
            val (beltColor, beltFg) = when (vehicleState.driverSeatbelt.value) {
                SeatbeltState.BUCKLED -> semantic.good to semantic.onGood
                SeatbeltState.UNBUCKLED -> semantic.critical to semantic.onCritical
                else -> semantic.muted to Color.White
            }
            val tyresAlert = vehicleState.tpms.hasLowOrAlertTire()
            val tyresReady = vehicleState.tpms.wheels.all {
                it.isReady && it.pressureBar != null && it.status == SignalStatus.LIVE
            }
            val (tyresColor, tyresFg) = when {
                tyresAlert -> semantic.critical to semantic.onCritical
                tyresReady -> semantic.good to semantic.onGood
                else -> semantic.muted to Color.White
            }
            FlowRow(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HudPill(
                    text = when (language) {
                        AppLanguage.AR -> if (doors.anyOpenIncludingTrunk) "أبواب: مفتوحة" else if (doors.status == SignalStatus.LIVE) "أبواب: مغلقة" else "أبواب: —"
                        AppLanguage.EN -> if (doors.anyOpenIncludingTrunk) "Doors: open" else if (doors.status == SignalStatus.LIVE) "Doors: closed" else "Doors: —"
                        AppLanguage.FA -> if (doors.anyOpenIncludingTrunk) "درها: باز" else if (doors.status == SignalStatus.LIVE) "درها: بسته" else "درها: —"
                    },
                    bg = doorsColor.copy(alpha = 0.90f),
                    fg = doorsFg
                )
                HudPill(
                    text = when (language) {
                        AppLanguage.AR -> when (vehicleState.driverSeatbelt.value) {
                            SeatbeltState.BUCKLED -> "حزام: مثبت"
                            SeatbeltState.UNBUCKLED -> "حزام: غير مثبت"
                            else -> "حزام: —"
                        }
                        AppLanguage.EN -> when (vehicleState.driverSeatbelt.value) {
                            SeatbeltState.BUCKLED -> "Belt: fastened"
                            SeatbeltState.UNBUCKLED -> "Belt: unfastened"
                            else -> "Belt: —"
                        }
                        AppLanguage.FA -> when (vehicleState.driverSeatbelt.value) {
                            SeatbeltState.BUCKLED -> "کمربند: بسته"
                            SeatbeltState.UNBUCKLED -> "کمربند: باز"
                            else -> "کمربند: —"
                        }
                    },
                    bg = beltColor.copy(alpha = 0.90f),
                    fg = beltFg
                )
                HudPill(
                    text = when (language) {
                        AppLanguage.AR -> when {
                            tyresAlert -> "الإطارات: تنبيه"
                            tyresReady -> "الإطارات: سليمة"
                            else -> "الإطارات: —"
                        }
                        AppLanguage.EN -> when {
                            tyresAlert -> "Tyres: alert"
                            tyresReady -> "Tyres: OK"
                            else -> "Tyres: —"
                        }
                        AppLanguage.FA -> when {
                            tyresAlert -> "تایرها: هشدار"
                            tyresReady -> "تایرها: سالم"
                            else -> "تایرها: —"
                        }
                    },
                    bg = tyresColor.copy(alpha = 0.92f),
                    fg = tyresFg,
                    modifier = if (tyresAlert) Modifier.testTag("dashboard_tpms_alert") else Modifier
                )
            }
        }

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
                items = openLabels,
                bg = semantic.warning.copy(alpha = 0.92f),
                fg = semantic.onWarning,
                modifier = Modifier.align(Alignment.BottomStart).testTag("vehicle_hud_open_doors_pill")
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
            .clip(MaterialTheme.shapes.extraSmall)
            .background(bg)
            .border(0.5.dp, Color.White.copy(alpha = 0.25f), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun HudPill(
    items: List<String>,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.extraSmall)
            .background(bg)
            .border(0.5.dp, Color.White.copy(alpha = 0.25f), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (index in items.indices) {
            if (index > 0) CockpitInlineSeparator(height = 9.dp, color = fg.copy(alpha = 0.44f))
            Text(
                text = items[index],
                color = fg,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
