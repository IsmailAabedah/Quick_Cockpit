package com.example.vehicle.sprite

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import com.example.model.AnimationIntensity
import com.example.model.VehicleState
import kotlin.math.roundToInt

/**
 * Pure Canvas 2D View for rendering the Saipa Quick pre-rendered WebP sprite stack.
 * - Zero OpenGL, zero external rendering dependencies.
 * - Zero per-frame allocations inside onDraw().
 * - Paced smoothly (~30fps during orbit spins, ~60fps during crisp panel cross-fades),
 *   and completely stops invalidating when idle to minimize CPU load on Android 7.1.2 head units.
 */
class VehicleSpriteCanvasView(
    context: Context,
    private val manifest: VehicleSpriteManifest,
    private val cache: VehicleSpriteCache,
    playStartupSpin: Boolean,
    private val onFloorGlowChanged: ((FloorLightingGlow) -> Unit)? = null
) : View(context) {

    val stateMachine = VehicleShowcaseStateMachine(
        playStartupSpin = playStartupSpin,
        initialNowMs = SystemClock.uptimeMillis()
    )

    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val overlayPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fogPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dstFrameRect = RectF()
    private val layerDstRect = RectF()

    private var currentVehicleState = VehicleState()
    private var currentHoodPreviewOpen = false
    private var currentAnimationIntensity = AnimationIntensity.SUBTLE
    private var isPaused = false
    private var tickerScheduled = false
    private var lastDrawPlan: SpriteDrawPlan? = null
    private var lastFloorGlow: FloorLightingGlow? = null
    private var cachedFogWidth = -1f
    private var cachedFogShader: RadialGradient? = null

    private val invalidateCallback = {
        postInvalidateOnAnimation()
    }

    private val tickRunnable = Runnable {
        tickerScheduled = false
        if (!isPaused && isAttachedToWindow) {
            stateMachine.update(
                vehicleState = currentVehicleState,
                hoodPreviewOpen = currentHoodPreviewOpen,
                animationIntensity = currentAnimationIntensity,
                nowMs = SystemClock.uptimeMillis()
            )
            invalidate()
            scheduleNextTickIfNeeded()
        }
    }

    init {
        setWillNotDraw(false)
        // Software/regular view layer performs best for simple drawBitmap composition on legacy Mali/Adreno GPUs
        isFocusable = false
    }

    fun updateInputs(
        vehicleState: VehicleState,
        hoodPreviewOpen: Boolean,
        animationIntensity: AnimationIntensity
    ) {
        currentVehicleState = vehicleState
        currentHoodPreviewOpen = hoodPreviewOpen
        currentAnimationIntensity = animationIntensity
        stateMachine.update(
            vehicleState = vehicleState,
            hoodPreviewOpen = hoodPreviewOpen,
            animationIntensity = animationIntensity,
            nowMs = SystemClock.uptimeMillis()
        )
        invalidate()
        scheduleNextTickIfNeeded()
    }

    fun beginDrag() {
        stateMachine.beginDrag()
        invalidate()
        scheduleNextTickIfNeeded()
    }

    fun dragHorizontal(dxPx: Float) {
        val w = width.coerceAtLeast(1).toFloat()
        // Dragging full view width rotates ~240° intuitively
        val deltaDeg = -(dxPx / w) * 240f
        stateMachine.dragByAngleDelta(deltaDeg)
        invalidate()
    }

    fun endDrag() {
        stateMachine.endDrag(SystemClock.uptimeMillis())
        stateMachine.update(
            vehicleState = currentVehicleState,
            hoodPreviewOpen = currentHoodPreviewOpen,
            animationIntensity = currentAnimationIntensity,
            nowMs = SystemClock.uptimeMillis()
        )
        invalidate()
        scheduleNextTickIfNeeded()
    }

    fun resetCamera() {
        stateMachine.resetCamera(SystemClock.uptimeMillis())
        invalidate()
        scheduleNextTickIfNeeded()
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
        if (paused) {
            removeCallbacks(tickRunnable)
            tickerScheduled = false
        } else {
            stateMachine.update(
                vehicleState = currentVehicleState,
                hoodPreviewOpen = currentHoodPreviewOpen,
                animationIntensity = currentAnimationIntensity,
                nowMs = SystemClock.uptimeMillis()
            )
            invalidate()
            scheduleNextTickIfNeeded()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setPaused(false)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tickRunnable)
        tickerScheduled = false
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeFittedFrameRect(w.toFloat(), h.toFloat(), dstFrameRect)
        cachedFogWidth = -1f
        cachedFogShader = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 4f || vh <= 4f) return
        if (dstFrameRect.isEmpty) {
            computeFittedFrameRect(vw, vh, dstFrameRect)
        }

        val plan = stateMachine.buildDrawPlan(manifest)
        lastDrawPlan = plan
        if (plan.floorGlow != lastFloorGlow) {
            lastFloorGlow = plan.floorGlow
            onFloorGlowChanged?.invoke(plan.floorGlow)
        }

        val sx = dstFrameRect.width() / manifest.frameWidth.toFloat()
        val sy = dstFrameRect.height() / manifest.frameHeight.toFloat()

        // 1. Base orbit frame
        val baseBmp = cache.getOrbitFrameOrRequest(manifest, plan.orbitIndex, invalidateCallback)
        if (baseBmp != null && !baseBmp.isRecycled) {
            canvas.drawBitmap(baseBmp, null, dstFrameRect, framePaint)
        }

        // Prewarm adjacent orbit frames smoothly on background thread when animating
        if (stateMachine.isActivelyAnimating()) {
            cache.prewarmOrbitFrame(manifest, plan.orbitIndex + 1)
            cache.prewarmOrbitFrame(manifest, plan.orbitIndex - 1)
        }

        // 2. Active panel patches (door/bonnet/boot)
        val patches = plan.patches
        for (i in 0 until patches.size) {
            val p = patches[i]
            val bmp = cache.getOverlayOrRequest(p.layer.assetPath, invalidateCallback)
            if (bmp != null && !bmp.isRecycled) {
                overlayPaint.alpha = (p.alpha * 255f).roundToInt().coerceIn(0, 255)
                layerDstRect.set(
                    dstFrameRect.left + p.layer.x * sx,
                    dstFrameRect.top + p.layer.y * sy,
                    dstFrameRect.left + (p.layer.x + p.layer.w) * sx,
                    dstFrameRect.top + (p.layer.y + p.layer.h) * sy
                )
                canvas.drawBitmap(bmp, null, layerDstRect, overlayPaint)
            }
        }

        // 3. Optional subtle front fog glow under front bumper when settled on front poses
        val poseDeg = plan.settledPoseDeg
        if (poseDeg != null &&
            plan.overlayFade > 0.05f &&
            plan.floorGlow.frontFogAlpha > 0.05f &&
            (poseDeg == 0 || poseDeg == 45 || poseDeg == 315)
        ) {
            drawSubtleFrontFogGlow(canvas, poseDeg, plan.overlayFade * plan.floorGlow.frontFogAlpha, sx, sy)
        }

        // 4. Active lamps (SRC_OVER with Paint.alpha)
        val lamps = plan.lamps
        for (i in 0 until lamps.size) {
            val l = lamps[i]
            val bmp = cache.getOverlayOrRequest(l.layer.assetPath, invalidateCallback)
            if (bmp != null && !bmp.isRecycled) {
                overlayPaint.alpha = (l.alpha * 255f).roundToInt().coerceIn(0, 255)
                layerDstRect.set(
                    dstFrameRect.left + l.layer.x * sx,
                    dstFrameRect.top + l.layer.y * sy,
                    dstFrameRect.left + (l.layer.x + l.layer.w) * sx,
                    dstFrameRect.top + (l.layer.y + l.layer.h) * sy
                )
                canvas.drawBitmap(bmp, null, layerDstRect, overlayPaint)
            }
        }

        // Prewarm step1/step2/lamp assets for current settled pose so subsequent state toggles are instant
        if (poseDeg != null) {
            val poseSpec = manifest.poses[poseDeg]
            if (poseSpec != null) {
                for (c in SpriteComponentId.entries) {
                    if (stateMachine.panelProgressOf(c) > 0f) {
                        poseSpec.doors[c]?.let { (s1, s2) ->
                            cache.prewarmOverlay(s1.assetPath)
                            cache.prewarmOverlay(s2.assetPath)
                        }
                    }
                }
            }
        }
    }

    private fun drawSubtleFrontFogGlow(
        canvas: Canvas,
        poseDeg: Int,
        alpha: Float,
        sx: Float,
        sy: Float
    ) {
        val radius = 26f * sx
        if (cachedFogShader == null || cachedFogWidth != radius) {
            cachedFogWidth = radius
            cachedFogShader = RadialGradient(
                0f, 0f, radius,
                intArrayOf(Color.argb(190, 255, 224, 115), Color.argb(0, 255, 224, 115)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
            fogPaint.shader = cachedFogShader
        }
        fogPaint.alpha = (alpha * 185f).roundToInt().coerceIn(0, 255)

        val leftX: Float
        val rightX: Float
        val yPos: Float
        when (poseDeg) {
            0 -> {
                leftX = dstFrameRect.left + 392f * sx
                rightX = dstFrameRect.left + 248f * sx
                yPos = dstFrameRect.top + 286f * sy
            }
            45 -> {
                leftX = dstFrameRect.left + 240f * sx
                rightX = dstFrameRect.left + 128f * sx
                yPos = dstFrameRect.top + 278f * sy
            }
            else -> { // 315
                leftX = dstFrameRect.left + 512f * sx
                rightX = dstFrameRect.left + 400f * sx
                yPos = dstFrameRect.top + 278f * sy
            }
        }

        canvas.save()
        canvas.translate(leftX, yPos)
        canvas.drawCircle(0f, 0f, radius, fogPaint)
        canvas.restore()

        canvas.save()
        canvas.translate(rightX, yPos)
        canvas.drawCircle(0f, 0f, radius, fogPaint)
        canvas.restore()
    }

    private fun computeFittedFrameRect(vw: Float, vh: Float, out: RectF) {
        val aspect = manifest.frameWidth.toFloat() / manifest.frameHeight.toFloat()
        val availW = vw * 0.96f
        val availH = vh * 0.94f
        val fitW: Float
        val fitH: Float
        if (availW / availH > aspect) {
            fitH = availH
            fitW = fitH * aspect
        } else {
            fitW = availW
            fitH = fitW / aspect
        }
        val left = (vw - fitW) * 0.5f
        val top = (vh - fitH) * 0.52f
        out.set(left, top, left + fitW, top + fitH)
    }

    private fun scheduleNextTickIfNeeded() {
        if (isPaused || !isAttachedToWindow || tickerScheduled) return
        if (stateMachine.isActivelyAnimating()) {
            // GUIDE_FOR_AI §8: ~30fps cap during orbit transitions, ~60fps during crisp fades
            val delayMs = if (stateMachine.settledPoseDeg == null) 33L else 16L
            tickerScheduled = true
            postDelayed(tickRunnable, delayMs)
        } else {
            val wakeDelay = stateMachine.nextIdleWakeDelayMs(SystemClock.uptimeMillis())
            if (wakeDelay != null) {
                tickerScheduled = true
                postDelayed(tickRunnable, wakeDelay)
            }
        }
    }
}
