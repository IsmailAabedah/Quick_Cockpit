package com.example.vehicle.sprite

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import com.example.model.AnimationIntensity
import com.example.model.VehicleState
import kotlin.math.abs
import kotlin.math.roundToInt

object VehicleFrameLayout {
    fun computeFittedFrameRect(
        vw: Float,
        vh: Float,
        frameWidth: Int = 640,
        frameHeight: Int = 400,
        out: RectF
    ) {
        val aspect = frameWidth.toFloat() / frameHeight.toFloat().coerceAtLeast(1f)
        val availW = vw * 0.99f
        val availH = vh * 0.96f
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
        val top = (vh - fitH) * 0.50f
        out.set(left, top, left + fitW, top + fitH)
    }
}

/**
 * Draws an affine-projected ground light pool without restricting it to the vehicle sprite.
 *
 * The View/parent canvas supplies the outer viewport clip. The vehicle frame rectangle is
 * deliberately not applied here because projected light must remain visible beyond the sprite.
 */
internal object GroundPoolCanvasRenderer {
    fun draw(
        canvas: Canvas,
        bitmap: Bitmap,
        transform: Matrix,
        alpha: Int,
        paint: Paint
    ) {
        if (bitmap.isRecycled || alpha <= 0) return

        val saveCount = canvas.save()
        val previousAlpha = paint.alpha
        try {
            paint.alpha = alpha.coerceIn(0, 255)
            canvas.concat(transform)
            canvas.drawBitmap(bitmap, 0f, 0f, paint)
        } finally {
            paint.alpha = previousAlpha
            canvas.restoreToCount(saveCount)
        }
    }
}

/**
 * Pure Canvas 2D View for rendering the Quick Pack 3 (v2) pre-rendered WebP sprite stack.
 * Implements `compose_reference.py` draw order:
 *   0) Exact affine ground-plane chassis AO & 4-wheel tire contact shadows (ground.matrices[k])
 *   1) Physically affine-transformed ground light pools (ground.matrices[k], drawn UNDER orbit frame)
 *   2) Base orbit frame `orbit[k]`
 *   3) Opened door / bonnet / boot patches (`patches[k]`)
 *   4) Lamp glow layers (`layers[k]` + raised `bootlamp_*` tailgate lamps)
 *
 * Uses VSync-locked `postOnAnimation` and renders one crisp flipbook frame `k = round(y/7.5) mod 48`
 * at alpha 1.0 (`blend=False`) with exact synchronized fallback & ±8 directional background preloading.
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

    private val outerPenumbraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(
                Color.argb(95, 0, 0, 0),
                Color.argb(40, 0, 0, 0),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private val underbodyShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(
                Color.argb(200, 0, 0, 0),
                Color.argb(128, 0, 0, 0),
                Color.argb(38, 0, 0, 0),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.48f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private val tireShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            0f, 0f, 1f,
            intArrayOf(
                Color.argb(235, 0, 0, 0),
                Color.argb(145, 0, 0, 0),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private val dstFrameRect = RectF()
    private val layerDstRect = RectF()
    private val groundMatrix = Matrix()
    private val groundMatrixValues = FloatArray(9)

    private var hasInitializedInputs = false
    private var currentVehicleState = VehicleState()
    private var currentHoodPreviewOpen = false
    private var currentAnimationIntensity = AnimationIntensity.SUBTLE
    private var currentIsDaylight = false
    private var isPaused = false
    private var tickerScheduled = false
    private var choreoScheduled = false
    private var lastFrameNanos = -1L
    private var virtualVsyncNowMs = -1L
    private var lastTickUptimeMs = -1L
    private var clockStalledInTest = false
    private var lastDrawPlan: SpriteDrawPlan? = null
    private var lastReportedAmbientGlow: FloorLightingGlow? = null
    private var schedulePathPinsActive = false
    private var lastManualPrefetchFrame = -1
    private var lastManualPrefetchDirection = 0
    private var lastManualPrefetchVisualSignature = 0
    private var lastAutoOverlayPrefetchFrame = -1
    private var lastAutoOverlayPrefetchDirection = 0
    private var lastAutoOverlayPrefetchVisualSignature = 0

    private val invalidateCallback = {
        postInvalidateOnAnimation()
    }

    private val vsyncFrameCallback = Choreographer.FrameCallback { frameTimeNanos ->
        choreoScheduled = false
        if (!isPaused && isAttachedToWindow) {
            val sysNowMs = SystemClock.uptimeMillis()
            val dtFromChoreo = if (lastFrameNanos > 0L && frameTimeNanos > lastFrameNanos) {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000L).coerceIn(1L, 64L)
            } else {
                0L
            }
            lastFrameNanos = frameTimeNanos

            val nextNowMs = if (dtFromChoreo > 0L && virtualVsyncNowMs >= 0L) {
                virtualVsyncNowMs + dtFromChoreo
            } else {
                clockStalledInTest = lastTickUptimeMs >= 0L && sysNowMs <= lastTickUptimeMs
                sysNowMs
            }
            virtualVsyncNowMs = nextNowMs
            lastTickUptimeMs = sysNowMs

            stateMachine.update(
                vehicleState = currentVehicleState,
                hoodPreviewOpen = currentHoodPreviewOpen,
                animationIntensity = currentAnimationIntensity,
                nowMs = nextNowMs
            )
            syncSchedulePathPins()
            invalidate()
            scheduleNextTickIfNeeded()
        }
    }

    private val tickRunnable = Runnable {
        tickerScheduled = false
        if (!isPaused && isAttachedToWindow) {
            val nowMs = SystemClock.uptimeMillis()
            lastFrameNanos = -1L
            virtualVsyncNowMs = nowMs
            clockStalledInTest = lastTickUptimeMs >= 0L && nowMs <= lastTickUptimeMs
            lastTickUptimeMs = nowMs
            stateMachine.update(
                vehicleState = currentVehicleState,
                hoodPreviewOpen = currentHoodPreviewOpen,
                animationIntensity = currentAnimationIntensity,
                nowMs = nowMs
            )
            syncSchedulePathPins()
            invalidate()
            scheduleNextTickIfNeeded()
        }
    }

    init {
        setWillNotDraw(false)
        isFocusable = false
        cache.prewarmStartupFrames(
            manifest,
            initialOrbitIndex = if (playStartupSpin) {
                VehicleShowcaseStateMachine.STARTUP_START_FRAME
            } else {
                VehicleShowcaseStateMachine.PARKED_FRAME
            }
        )
        syncSchedulePathPins()
    }

    fun updateInputs(
        vehicleState: VehicleState,
        hoodPreviewOpen: Boolean,
        animationIntensity: AnimationIntensity,
        isDaylight: Boolean = currentIsDaylight
    ) {
        val daylightChanged = isDaylight != currentIsDaylight
        val spriteInputsChanged = !hasInitializedInputs ||
            hasSpriteRelevantInputsChanged(vehicleState) ||
            hoodPreviewOpen != currentHoodPreviewOpen ||
            animationIntensity != currentAnimationIntensity

        // Keep the latest full snapshot for subsequent animation ticks, but redraw the sprite
        // only when a field that actually affects the sprite has changed.
        currentVehicleState = vehicleState
        if (!spriteInputsChanged && !daylightChanged) return

        hasInitializedInputs = true
        currentHoodPreviewOpen = hoodPreviewOpen
        currentAnimationIntensity = animationIntensity
        currentIsDaylight = isDaylight

        if (spriteInputsChanged) {
            val nowMs = SystemClock.uptimeMillis()
            virtualVsyncNowMs = nowMs
            lastFrameNanos = -1L
            stateMachine.update(
                vehicleState = vehicleState,
                hoodPreviewOpen = hoodPreviewOpen,
                animationIntensity = animationIntensity,
                nowMs = nowMs
            )
            syncSchedulePathPins()
        }
        postInvalidateOnAnimation()
        scheduleNextTickIfNeeded()
    }

    fun beginDrag() {
        cancelScheduledTicks()
        stateMachine.beginDrag()
        lastManualPrefetchFrame = -1
        lastManualPrefetchDirection = 0
        lastManualPrefetchVisualSignature = 0
        syncSchedulePathPins()
        postInvalidateOnAnimation()
        scheduleNextTickIfNeeded()
    }

    fun dragHorizontal(dxPx: Float) {
        if (abs(dxPx) < 0.05f) return
        val w = width.coerceAtLeast(1).toFloat()
        val deltaDeg = -(dxPx / w) * 180f
        stateMachine.dragByAngleDelta(deltaDeg)
        postInvalidateOnAnimation()
    }

    fun endDrag() {
        val nowMs = SystemClock.uptimeMillis()
        virtualVsyncNowMs = nowMs
        lastFrameNanos = -1L
        stateMachine.endDrag(nowMs)
        stateMachine.update(
            vehicleState = currentVehicleState,
            hoodPreviewOpen = currentHoodPreviewOpen,
            animationIntensity = currentAnimationIntensity,
            nowMs = nowMs
        )
        syncSchedulePathPins()
        postInvalidateOnAnimation()
        scheduleNextTickIfNeeded()
    }

    fun resetCamera() {
        val nowMs = SystemClock.uptimeMillis()
        virtualVsyncNowMs = nowMs
        lastFrameNanos = -1L
        stateMachine.resetCamera(nowMs)
        syncSchedulePathPins()
        postInvalidateOnAnimation()
        scheduleNextTickIfNeeded()
    }

    fun setPaused(paused: Boolean) {
        isPaused = paused
        if (paused) {
            cancelScheduledTicks()
        } else {
            val nowMs = SystemClock.uptimeMillis()
            virtualVsyncNowMs = nowMs
            lastFrameNanos = -1L
            stateMachine.update(
                vehicleState = currentVehicleState,
                hoodPreviewOpen = currentHoodPreviewOpen,
                animationIntensity = currentAnimationIntensity,
                nowMs = nowMs
            )
            syncSchedulePathPins()
            postInvalidateOnAnimation()
            scheduleNextTickIfNeeded()
        }
    }

    private fun cancelScheduledTicks() {
        removeCallbacks(tickRunnable)
        tickerScheduled = false
        if (choreoScheduled) {
            Choreographer.getInstance().removeFrameCallback(vsyncFrameCallback)
            choreoScheduled = false
        }
        lastFrameNanos = -1L
    }

    private fun sameSpriteLights(a: com.example.model.LightsState, b: com.example.model.LightsState): Boolean {
        return a.drl == b.drl &&
            a.positionLamp == b.positionLamp &&
            a.lowBeam == b.lowBeam &&
            a.highBeam == b.highBeam &&
            a.frontFog == b.frontFog &&
            a.rearFog == b.rearFog &&
            a.leftIndicatorActive == b.leftIndicatorActive &&
            a.rightIndicatorActive == b.rightIndicatorActive &&
            a.hazardActive == b.hazardActive &&
            a.brakeLamp == b.brakeLamp &&
            a.reverseLamp == b.reverseLamp &&
            a.roofLamp == b.roofLamp &&
            a.rearDefroster == b.rearDefroster
    }

    private fun hasSpriteRelevantInputsChanged(next: VehicleState): Boolean {
        val previous = currentVehicleState
        return previous.speedKmh.value != next.speedKmh.value ||
            previous.doors.frontLeft != next.doors.frontLeft ||
            previous.doors.frontRight != next.doors.frontRight ||
            previous.doors.rearLeft != next.doors.rearLeft ||
            previous.doors.rearRight != next.doors.rearRight ||
            previous.doors.trunk != next.doors.trunk ||
            !sameSpriteLights(previous.lights, next.lights) ||
            previous.brakePedalPressed.value != next.brakePedalPressed.value ||
            previous.isInReverse != next.isInReverse
    }

    /**
     * Scheduled camera paths are fully pinned while rotation or panel animation is active.
     * Once the whole transition settles, keep the exact currently visible composite and release
     * all other temporary path allocations.
     */
    private fun syncSchedulePathPins() {
        val path = stateMachine.activeSchedulePathFrames()
        if (path != null && path.isNotEmpty()) {
            cache.pinSchedulePathFrames(manifest, path, stateMachine)
            schedulePathPinsActive = true
            return
        }

        if (!schedulePathPinsActive || stateMachine.isMotionOrPanelAnimating()) return
        releaseSchedulePathPins()
    }

    private fun releaseSchedulePathPins() {
        if (!schedulePathPinsActive) return
        val currentFrame = stateMachine.currentOrbitIndex()
        val currentPlan = stateMachine.buildFrameCompositePlan(manifest, currentFrame)
        val keepOrbit = setOfNotNull(manifest.orbitAssetPaths.getOrNull(currentFrame))
        val keepOverlays = HashSet<String>()
        currentPlan.groundPools.forEach { keepOverlays.add(it.assetPath) }
        currentPlan.patches.forEach { keepOverlays.add(it.layer.assetPath) }
        currentPlan.lamps.forEach { keepOverlays.add(it.layer.assetPath) }
        cache.releaseSchedulePathFrames(keepOrbit, keepOverlays)
        schedulePathPinsActive = false
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        setPaused(false)
    }

    override fun onDetachedFromWindow() {
        cancelScheduledTicks()
        releaseSchedulePathPins()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        VehicleFrameLayout.computeFittedFrameRect(
            vw = w.toFloat(),
            vh = h.toFloat(),
            frameWidth = manifest.frameWidth,
            frameHeight = manifest.frameHeight,
            out = dstFrameRect
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val vw = width.toFloat()
        val vh = height.toFloat()
        if (vw <= 4f || vh <= 4f) return
        if (dstFrameRect.isEmpty) {
            VehicleFrameLayout.computeFittedFrameRect(
                vw = vw,
                vh = vh,
                frameWidth = manifest.frameWidth,
                frameHeight = manifest.frameHeight,
                out = dstFrameRect
            )
        }

        val plan = stateMachine.buildDrawPlan(manifest)
        lastDrawPlan = plan

        // Quantize / omit per-frame yaw from backdrop callback so Compose NEVER recomposes during rotation
        val ambientGlow = FloorLightingGlow(
            headlightAlpha = (plan.floorGlow.headlightAlpha * 10f).roundToInt() / 10f,
            rearAlpha = (plan.floorGlow.rearAlpha * 10f).roundToInt() / 10f,
            frontFogAlpha = 0f,
            leftIndicatorAlpha = if (plan.floorGlow.leftIndicatorAlpha > 0.25f) 1f else 0f,
            rightIndicatorAlpha = if (plan.floorGlow.rightIndicatorAlpha > 0.25f) 1f else 0f,
            facingAngleDeg = 90f
        )
        if (ambientGlow != lastReportedAmbientGlow) {
            lastReportedAmbientGlow = ambientGlow
            onFloorGlowChanged?.let { cb -> post { cb(ambientGlow) } }
        }

        val sx = dstFrameRect.width() / manifest.frameWidth.toFloat()
        val sy = dstFrameRect.height() / manifest.frameHeight.toFloat()

        val desiredK = plan.frameA.orbitIndex
        val readyK = cache.resolveReadyOrbitIndex(manifest, desiredK, invalidateCallback)
        if (readyK != null) {
            val compositeFrame = if (readyK == desiredK) {
                plan.frameA
            } else {
                stateMachine.buildFrameCompositePlan(manifest, readyK)
            }
            val baseBmp = cache.acquireOrbitFrameForDisplay(manifest, readyK)
            cache.beginVisibleComposite(
                orbitAssetPath = manifest.orbitAssetPaths.getOrNull(compositeFrame.orbitIndex),
                orbitBitmap = baseBmp
            )
            drawFrameComposite(canvas, compositeFrame, baseBmp, sx, sy)
            cache.finishVisibleComposite()
        }

        // Automatic schedules already pin their complete route. Manual rotation uses a small
        // directional look-ahead, refreshed only when the displayed frame, direction, or active
        // overlay set changes. Indicator blinking alone never triggers orbit prefetch.
        var visualSignature = 17
        plan.frameA.groundPools.forEach { visualSignature = 31 * visualSignature + it.assetPath.hashCode() }
        plan.frameA.patches.forEach { visualSignature = 31 * visualSignature + it.layer.assetPath.hashCode() }
        plan.frameA.lamps.forEach { visualSignature = 31 * visualSignature + it.layer.assetPath.hashCode() }

        if (stateMachine.manualOverride) {
            if (desiredK != lastManualPrefetchFrame ||
                plan.motionDirectionSign != lastManualPrefetchDirection ||
                visualSignature != lastManualPrefetchVisualSignature
            ) {
                lastManualPrefetchFrame = desiredK
                lastManualPrefetchDirection = plan.motionDirectionSign
                lastManualPrefetchVisualSignature = visualSignature
                // Orbit sprites and dynamic overlays use separate prefetch paths. This keeps
                // orbit look-ahead cheap while still warming the exact future sensor layers.
                cache.prewarmDirectionalOrbitFrames(
                    manifest = manifest,
                    currentIndex = desiredK,
                    directionSign = plan.motionDirectionSign,
                    aheadCount = 4
                )
                cache.prewarmDirectionalOverlays(
                    manifest = manifest,
                    currentIndex = desiredK,
                    directionSign = plan.motionDirectionSign,
                    aheadCount = 4,
                    stateMachine = stateMachine
                )
            }
        } else if (stateMachine.isMotionOrPanelAnimating() &&
            (plan.frameA.groundPools.isNotEmpty() || plan.frameA.patches.isNotEmpty() || plan.frameA.lamps.isNotEmpty())
        ) {
            // Preserve smooth door/lamp transitions during automatic rotation without re-decoding
            // the already-pinned orbit route. Blink-only frames never enter this branch.
            if (desiredK != lastAutoOverlayPrefetchFrame ||
                plan.motionDirectionSign != lastAutoOverlayPrefetchDirection ||
                visualSignature != lastAutoOverlayPrefetchVisualSignature
            ) {
                lastAutoOverlayPrefetchFrame = desiredK
                lastAutoOverlayPrefetchDirection = plan.motionDirectionSign
                lastAutoOverlayPrefetchVisualSignature = visualSignature
                cache.prewarmDirectionalOverlays(
                    manifest = manifest,
                    currentIndex = desiredK,
                    directionSign = plan.motionDirectionSign,
                    aheadCount = 4,
                    stateMachine = stateMachine
                )
            }
        }
    }

    private fun computeGroundMatrix(orbitIndex: Int, sx: Float, sy: Float): Boolean {
        val m = manifest.ground.matrices.getOrNull(orbitIndex) ?: return false
        groundMatrixValues[0] = m[0]; groundMatrixValues[1] = m[1]; groundMatrixValues[2] = m[2]
        groundMatrixValues[3] = m[3]; groundMatrixValues[4] = m[4]; groundMatrixValues[5] = m[5]
        groundMatrixValues[6] = 0f; groundMatrixValues[7] = 0f; groundMatrixValues[8] = 1f
        groundMatrix.setValues(groundMatrixValues)
        groundMatrix.postScale(sx, sy)
        groundMatrix.postTranslate(dstFrameRect.left, dstFrameRect.top)
        return true
    }

    private fun drawFrameComposite(
        canvas: Canvas,
        frame: FrameCompositePlan,
        baseBmp: Bitmap?,
        sx: Float,
        sy: Float
    ) {
        val hasGroundMatrix = computeGroundMatrix(frame.orbitIndex, sx, sy)

        // 0. Physically grounded chassis AO + 4-wheel tire contact shadows transformed onto the 3D floor plane
        if (hasGroundMatrix) {
            val clipSave = canvas.save()
            canvas.clipRect(dstFrameRect)
            canvas.concat(groundMatrix)

            outerPenumbraPaint.alpha = if (currentIsDaylight) 140 else 185
            canvas.save()
            canvas.translate(128f, 288f)
            canvas.scale(52f, 88f)
            canvas.drawCircle(0f, 0f, 1f, outerPenumbraPaint)
            canvas.restore()

            underbodyShadowPaint.alpha = if (currentIsDaylight) 195 else 235
            canvas.save()
            canvas.translate(128f, 288f)
            canvas.scale(36f, 74f)
            canvas.drawCircle(0f, 0f, 1f, underbodyShadowPaint)
            canvas.restore()

            tireShadowPaint.alpha = if (currentIsDaylight) 215 else 245
            drawTireGroundPad(canvas, 102.5f, 243f)
            drawTireGroundPad(canvas, 153.5f, 243f)
            drawTireGroundPad(canvas, 102.5f, 333f)
            drawTireGroundPad(canvas, 153.5f, 333f)

            canvas.restoreToCount(clipSave)
        }

        // 1. Ground light pools (drawn BEFORE orbit frame via exact 2D affine matrix from manifest)
        if (hasGroundMatrix) {
            val pools = frame.groundPools
            for (i in 0 until pools.size) {
                val poolCmd = pools[i]
                val poolBmp = cache.getOverlayOrRequest(poolCmd.assetPath, invalidateCallback) ?: continue
                if (poolBmp.isRecycled) continue
                // Let the projected light extend beyond the vehicle sprite; the View canvas
                // still clips it to the actual viewport, preventing spill into other UI regions.
                GroundPoolCanvasRenderer.draw(
                    canvas = canvas,
                    bitmap = poolBmp,
                    transform = groundMatrix,
                    alpha = (poolCmd.alpha * 255f).roundToInt().coerceIn(0, 255),
                    paint = overlayPaint
                )
            }
        }

        // 2. Base orbit frame (closed body + baked ground shadow/reflection at crisp alpha 1.0)
        if (baseBmp != null && !baseBmp.isRecycled) {
            framePaint.alpha = 255
            canvas.drawBitmap(baseBmp, null, dstFrameRect, framePaint)
        }

        // 3. Opened component patches (door / bonnet / boot across 3 smooth steps)
        val patches = frame.patches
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

        // 4. Lamp glow layers (body lamps + bootlamp moving tailgate lamps)
        val lamps = frame.lamps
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
    }

    private fun drawTireGroundPad(canvas: Canvas, cx: Float, cy: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(11.5f, 19.5f)
        canvas.drawCircle(0f, 0f, 1f, tireShadowPaint)
        canvas.restore()
    }

    private fun scheduleNextTickIfNeeded() {
        if (isPaused || !isAttachedToWindow || tickerScheduled || choreoScheduled) return
        if (stateMachine.isMotionOrPanelAnimating()) {
            syncSchedulePathPins()
            // True Choreographer VSync frame timing (Section 5-b Rule 3)
            if (clockStalledInTest) {
                clockStalledInTest = false
                tickerScheduled = true
                postDelayed(tickRunnable, 16L)
            } else {
                choreoScheduled = true
                Choreographer.getInstance().postFrameCallback(vsyncFrameCallback)
            }
        } else if (stateMachine.isActivelyAnimating()) {
            // Continuous turn-signal/hazard soft fade paced cleanly at ~30fps
            tickerScheduled = true
            postDelayed(tickRunnable, 33L)
        } else {
            val wakeDelay = stateMachine.nextIdleWakeDelayMs(SystemClock.uptimeMillis())
            if (wakeDelay != null) {
                tickerScheduled = true
                postDelayed(tickRunnable, wakeDelay)
            }
        }
    }
}
