package com.example.vehicle.sprite

import com.example.model.AnimationIntensity
import com.example.model.DoorOpenState
import com.example.model.LightsState
import com.example.model.VehicleState
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

data class GroundPoolDrawCommand(
    val key: GroundPoolKey,
    val assetPath: String,
    val matrix6: FloatArray,
    val alpha: Float
)

data class PatchDrawCommand(
    val component: SpriteComponentId,
    val step: Int,
    val layer: SpriteLayerSpec,
    val alpha: Float
)

data class LampDrawCommand(
    val key: SpriteLampKey,
    val layer: SpriteLayerSpec,
    val alpha: Float,
    val isBootMountedPatchLamp: Boolean = false
)

data class FrameCompositePlan(
    val orbitIndex: Int,
    val groundPools: List<GroundPoolDrawCommand>,
    val patches: List<PatchDrawCommand>,
    val lamps: List<LampDrawCommand>
)

data class FloorLightingGlow(
    val headlightAlpha: Float = 0f,
    val rearAlpha: Float = 0f,
    val frontFogAlpha: Float = 0f,
    val leftIndicatorAlpha: Float = 0f,
    val rightIndicatorAlpha: Float = 0f,
    val facingAngleDeg: Float = 90f
)

data class SpriteDrawPlan(
    val yawDeg: Float,
    val frameA: FrameCompositePlan,
    val frameB: FrameCompositePlan?,
    val blendFraction: Float,
    val motionDirectionSign: Int,
    val floorGlow: FloorLightingGlow
)

/**
 * Deterministic state machine & render-plan solver for Quick Pack 3 (v2 specification).
 * Implements `compose_reference.py` and `motion_reference.py` (Section 5-b):
 * - 48 orbit angles (every 7.5°) rendered as a crisp single flipbook frame k = round(y/7.5) mod 48 (blend=False).
 * - Explicit per-frame duration schedule (`fast_ms` cruise + smoothstep deceleration to max 70ms)
 *   replacing asymptotic springs so no frame ever hangs on stop and zero frames are skipped.
 * - Parked = 90°, Driving = 0°, suggested open-component angles with 3s post-close return hold.
 * - Lamps never force camera rotation and default to OFF unless their sensor is true right now.
 * - Boot-mounted lamps (`tail_boot`, `rev`, `brake3`) cross-fade smoothly onto `bootlamp_*` as trunk lifts.
 */
class VehicleShowcaseStateMachine(
    playStartupSpin: Boolean = true,
    initialNowMs: Long = 0L
) {
    private class ActiveFrameSchedule(
        val startFrame: Int,
        val targetFrame: Int,
        val stepDir: Int,
        val durationsMs: FloatArray
    ) {
        var stepIndex: Int = 0
        var elapsedInStepMs: Float = 0f

        val totalSteps: Int get() = durationsMs.size
        val isFinished: Boolean get() = stepIndex >= durationsMs.size

        fun currentFrameIndex(): Int {
            val clampedStep = stepIndex.coerceIn(0, durationsMs.size)
            return ((startFrame + stepDir * clampedStep) % ORBIT_COUNT + ORBIT_COUNT) % ORBIT_COUNT
        }

        fun currentDwellMs(): Float {
            return durationsMs.getOrNull(stepIndex.coerceIn(0, (durationsMs.size - 1).coerceAtLeast(0))) ?: FAST_TURN_MS
        }

        fun pathFrames(): IntArray {
            val count = durationsMs.size
            return IntArray(count + 1) { idx ->
                ((startFrame + stepDir * idx) % ORBIT_COUNT + ORBIT_COUNT) % ORBIT_COUNT
            }
        }
    }

    var currentAngleDeg: Float = if (playStartupSpin) 225f else 90f
        private set

    var targetAngleDeg: Float = 90f
        private set

    var startupDone: Boolean = !playStartupSpin
        private set

    var manualOverride: Boolean = false
        private set

    private var motionDirectionSign: Int = 1
    private var lastTickMs: Long = initialNowMs
    private var activeSchedule: ActiveFrameSchedule? = if (playStartupSpin) {
        ActiveFrameSchedule(
            startFrame = STARTUP_START_FRAME,
            targetFrame = PARKED_FRAME,
            stepDir = 1,
            durationsMs = computeFrameScheduleDurations(
                frameCount = STARTUP_STEP_COUNT,
                fastMs = STARTUP_FAST_MS,
                slowMs = MAX_SLOW_DWELL_MS,
                decelFraction = DECEL_FRACTION
            )
        )
    } else null

    private var lastAnimationIntensity: AnimationIntensity = AnimationIntensity.SUBTLE
    private var lastOpenSet: Set<SpriteComponentId> = emptySet()
    private var lastOpenedComponent: SpriteComponentId? = null

    private var preOpenReturnAngleDeg: Float = 90f
    private var closeHoldUntilMs: Long = 0L
    private var closeHoldAngleDeg: Float = 90f
    private var manualDragEndMs: Long = 0L

    private val panelProgress = HashMap<SpriteComponentId, Float>().apply {
        SpriteComponentId.entries.forEach { put(it, 0f) }
    }
    private var blinkWave01: Float = 0f
    private var blinkCycleStartMs: Long = -1L

    private var latestVehicleState: VehicleState = VehicleState()
    private var latestHoodPreviewOpen: Boolean = false

    fun currentOrbitIndex(): Int = angleToFrameIndex(currentAngleDeg)

    fun activeSchedulePathFrames(): IntArray? = activeSchedule?.pathFrames()

    fun panelProgressOf(component: SpriteComponentId): Float = panelProgress[component] ?: 0f

    fun isMotionOrPanelAnimating(): Boolean {
        if (!startupDone) return true
        if (activeSchedule != null) return true
        val wantOpen = openComponentsFrom(latestVehicleState, latestHoodPreviewOpen)
        for (c in SpriteComponentId.entries) {
            val cur = panelProgress[c] ?: 0f
            val target = if (c in wantOpen) 1f else 0f
            if (abs(cur - target) > 0.002f) return true
        }
        return false
    }

    fun isActivelyAnimating(): Boolean {
        if (isMotionOrPanelAnimating()) return true
        val blinkActive = latestVehicleState.lights.leftIndicatorActive ||
            latestVehicleState.lights.rightIndicatorActive ||
            latestVehicleState.lights.hazardActive
        return blinkActive && lastAnimationIntensity != AnimationIntensity.OFF
    }

    fun nextIdleWakeDelayMs(nowMs: Long): Long? {
        if (isActivelyAnimating()) return null
        var bestDelay: Long? = null
        if (closeHoldUntilMs > nowMs) {
            bestDelay = (closeHoldUntilMs - nowMs).coerceAtLeast(16L)
        }
        if (manualOverride && manualDragEndMs > 0L) {
            val resumeAt = manualDragEndMs + MANUAL_RESUME_IDLE_MS
            val d = (resumeAt - nowMs).coerceAtLeast(50L)
            bestDelay = if (bestDelay == null) d else minOf(bestDelay, d)
        }
        return bestDelay
    }

    fun beginDrag() {
        manualOverride = true
        startupDone = true
        activeSchedule = null
        manualDragEndMs = 0L
    }

    fun dragByAngleDelta(deltaDeg: Float) {
        if (!manualOverride) beginDrag()
        if (abs(deltaDeg) > 0.01f) {
            motionDirectionSign = if (deltaDeg >= 0f) 1 else -1
        }
        currentAngleDeg = normalizeDeg(currentAngleDeg + deltaDeg)
        targetAngleDeg = currentAngleDeg
    }

    fun endDrag(nowMs: Long) {
        manualDragEndMs = nowMs
        // Settle cleanly on the displayed discrete frame without post-drag creep
        val snappedAngle = angleToFrameIndex(currentAngleDeg) * ORBIT_STEP_DEG
        currentAngleDeg = snappedAngle
        targetAngleDeg = snappedAngle
    }

    fun resetCamera(nowMs: Long) {
        manualOverride = false
        manualDragEndMs = 0L
        closeHoldUntilMs = 0L
        update(latestVehicleState, latestHoodPreviewOpen, lastAnimationIntensity, nowMs)
    }

    fun skipStartupForTest() {
        startupDone = true
        activeSchedule = null
        currentAngleDeg = 90f
        targetAngleDeg = 90f
    }

    fun update(
        vehicleState: VehicleState,
        hoodPreviewOpen: Boolean,
        animationIntensity: AnimationIntensity,
        nowMs: Long
    ) {
        latestVehicleState = vehicleState
        latestHoodPreviewOpen = hoodPreviewOpen
        lastAnimationIntensity = animationIntensity

        val dtMs = if (lastTickMs < 0L) 16L else (nowMs - lastTickMs).coerceIn(0L, 64L)
        lastTickMs = nowMs

        val openSet = openComponentsFrom(vehicleState, hoodPreviewOpen)
        val newlyOpened = openSet - lastOpenSet
        if (newlyOpened.isNotEmpty()) {
            if (lastOpenSet.isEmpty()) {
                preOpenReturnAngleDeg = if (manualOverride) {
                    currentAngleDeg
                } else {
                    val spd = vehicleState.speedKmh.value ?: 0
                    if (spd > 0) 0f else 90f
                }
            }
            lastOpenedComponent = newlyOpened.first()
            closeHoldUntilMs = 0L
            // Newly opened door/boot steers view smoothly unless user is actively dragging right now
            if (manualOverride && manualDragEndMs > 0L) {
                manualOverride = false
                manualDragEndMs = 0L
            }
        } else if (lastOpenSet.isNotEmpty() && openSet.isEmpty()) {
            closeHoldAngleDeg = currentAngleDeg
            closeHoldUntilMs = nowMs + CLOSE_HOLD_DURATION_MS
        }
        if (lastOpenedComponent != null && lastOpenedComponent !in openSet) {
            lastOpenedComponent = openSet.firstOrNull()
        }
        lastOpenSet = openSet

        val speedKmh = vehicleState.speedKmh.value ?: 0
        // Cancel 3s close hold immediately if car starts moving
        if (closeHoldUntilMs > 0L && speedKmh > 5) {
            closeHoldUntilMs = 0L
        }

        // Auto-resume from finished manual drag after idle window or driving movement
        if (manualOverride && manualDragEndMs > 0L) {
            if (speedKmh > 12 || nowMs - manualDragEndMs >= MANUAL_RESUME_IDLE_MS) {
                manualOverride = false
                manualDragEndMs = 0L
            }
        }

        // 1. Startup half-turn: 225° -> 90° (30 frames) via Section 5-b frame schedule
        if (!startupDone) {
            if (animationIntensity == AnimationIntensity.OFF) {
                startupDone = true
                activeSchedule = null
                currentAngleDeg = if (speedKmh > 0) 0f else 90f
                targetAngleDeg = currentAngleDeg
            } else {
                targetAngleDeg = 90f
                motionDirectionSign = 1
                if (dtMs > 0L) {
                    stepFrameSchedule(dtMs)
                }
                if (activeSchedule == null) {
                    startupDone = true
                    currentAngleDeg = 90f
                } else {
                    advancePanelsAndBlink(openSet, dtMs, animationIntensity, nowMs)
                    return
                }
            }
        }

        // 2. Compute target yaw (lights NEVER alter camera yaw!) and follow Section 5-b frame schedule
        if (!manualOverride) {
            targetAngleDeg = selectTargetAngleDeg(
                currentAngleDeg = currentAngleDeg,
                openComponents = openSet,
                lastOpenedComponent = lastOpenedComponent,
                speedKmh = speedKmh,
                closeHoldActive = closeHoldUntilMs > nowMs,
                closeHoldAngleDeg = closeHoldAngleDeg,
                preOpenReturnAngleDeg = preOpenReturnAngleDeg,
                justReleasedCloseHold = closeHoldUntilMs > 0L && closeHoldUntilMs <= nowMs
            )
            if (closeHoldUntilMs in 1L..nowMs) {
                closeHoldUntilMs = 0L
            }

            if (animationIntensity == AnimationIntensity.OFF) {
                activeSchedule = null
                currentAngleDeg = targetAngleDeg
            } else {
                val desiredTargetFrame = angleToFrameIndex(targetAngleDeg)
                val currentFrame = angleToFrameIndex(currentAngleDeg)
                val sched = activeSchedule
                if (sched == null || sched.targetFrame != desiredTargetFrame) {
                    val shortestSteps = shortestFrameDelta(currentFrame, desiredTargetFrame)
                    if (shortestSteps == 0) {
                        activeSchedule = null
                        currentAngleDeg = targetAngleDeg
                    } else {
                        val stepDir = if (shortestSteps >= 0) 1 else -1
                        val nFrames = abs(shortestSteps)
                        val preserveDwell = sched?.currentDwellMs()
                        motionDirectionSign = stepDir
                        activeSchedule = ActiveFrameSchedule(
                            startFrame = currentFrame,
                            targetFrame = desiredTargetFrame,
                            stepDir = stepDir,
                            durationsMs = computeFrameScheduleDurations(
                                frameCount = nFrames,
                                fastMs = FAST_TURN_MS,
                                slowMs = MAX_SLOW_DWELL_MS,
                                decelFraction = DECEL_FRACTION,
                                leadInMs = preserveDwell
                            )
                        )
                    }
                }
                if (dtMs > 0L && activeSchedule != null) {
                    stepFrameSchedule(dtMs)
                }
            }
        }

        // 3. Smooth progressive panel opening & blink modulation (always active at all angles!)
        advancePanelsAndBlink(openSet, dtMs, animationIntensity, nowMs)
    }

    private fun advancePanelsAndBlink(
        openSet: Set<SpriteComponentId>,
        dtMs: Long,
        animationIntensity: AnimationIntensity,
        nowMs: Long
    ) {
        val panelStep = if (animationIntensity == AnimationIntensity.OFF) 1f else dtMs / PANEL_ANIM_DURATION_MS.toFloat()
        for (comp in SpriteComponentId.entries) {
            val isOpen = comp in openSet
            val cur = panelProgress[comp] ?: 0f
            val next = if (isOpen) {
                (cur + panelStep).coerceAtMost(1f)
            } else {
                (cur - panelStep).coerceAtLeast(0f)
            }
            panelProgress[comp] = next
        }
        updateBlink(latestVehicleState.lights, animationIntensity, nowMs)
    }

    private fun stepFrameSchedule(dtMs: Long) {
        val sched = activeSchedule ?: return
        sched.elapsedInStepMs += dtMs.toFloat()

        // Rule 3 (Section 5-b): advance at most 1 frame per VSync tick during normal playback (dt <= 80ms)
        // so no frame is ever skipped; allow fast catch-up only on large discrete time jumps (> 80ms).
        if (dtMs <= 80L) {
            val dwell = sched.currentDwellMs()
            if (sched.elapsedInStepMs >= dwell) {
                sched.elapsedInStepMs = (sched.elapsedInStepMs - dwell).coerceIn(0f, dwell * 0.45f)
                sched.stepIndex += 1
            }
        } else {
            while (!sched.isFinished && sched.elapsedInStepMs >= sched.currentDwellMs()) {
                sched.elapsedInStepMs -= sched.currentDwellMs()
                sched.stepIndex += 1
            }
        }

        if (sched.isFinished) {
            currentAngleDeg = sched.targetFrame * ORBIT_STEP_DEG
            activeSchedule = null
        } else {
            currentAngleDeg = sched.currentFrameIndex() * ORBIT_STEP_DEG
        }
    }

    private fun updateBlink(lights: LightsState, intensity: AnimationIntensity, nowMs: Long) {
        val active = lights.leftIndicatorActive || lights.rightIndicatorActive || lights.hazardActive
        if (!active) {
            blinkWave01 = 0f
            blinkCycleStartMs = -1L
            return
        }
        if (intensity == AnimationIntensity.OFF) {
            blinkWave01 = 1f
            return
        }
        if (blinkCycleStartMs < 0L) blinkCycleStartMs = nowMs
        val phase = ((nowMs - blinkCycleStartMs) % BLINK_PERIOD_MS).toFloat()
        val half = BLINK_PERIOD_MS * 0.5f // 350ms ON, 350ms OFF
        blinkWave01 = when {
            phase < BLINK_FADE_MS -> phase / BLINK_FADE_MS
            phase < half - BLINK_FADE_MS -> 1f
            phase < half -> 1f - (phase - (half - BLINK_FADE_MS)) / BLINK_FADE_MS
            else -> 0f
        }.coerceIn(0f, 1f)
    }

    fun buildDrawPlan(manifest: VehicleSpriteManifest): SpriteDrawPlan {
        val count = manifest.orbitAssetPaths.size.coerceAtLeast(1)
        val stepDeg = manifest.orbitStepDeg.coerceAtLeast(1f)
        val kFloat = normalizeDeg(currentAngleDeg) / stepDeg
        val k = ((kFloat.roundToInt() % count) + count) % count

        val frameA = buildFrameCompositePlan(manifest, k)

        val lights = latestVehicleState.lights
        val brakeOn = lights.brakeLamp || latestVehicleState.brakePedalPressed.value == true
        val headGlow = when {
            lights.highBeam -> 1.0f
            lights.lowBeam -> 0.75f
            else -> 0.0f
        }
        val rearGlow = when {
            brakeOn -> 1.0f
            lights.positionLamp -> 0.45f
            else -> 0.0f
        }

        return SpriteDrawPlan(
            yawDeg = currentAngleDeg,
            frameA = frameA,
            frameB = null,
            blendFraction = 0f,
            motionDirectionSign = motionDirectionSign,
            floorGlow = FloorLightingGlow(
                headlightAlpha = headGlow,
                rearAlpha = rearGlow,
                frontFogAlpha = 0f,
                leftIndicatorAlpha = if (lights.leftIndicatorActive || lights.hazardActive) blinkWave01 else 0f,
                rightIndicatorAlpha = if (lights.rightIndicatorActive || lights.hazardActive) blinkWave01 else 0f,
                facingAngleDeg = currentAngleDeg
            )
        )
    }

    fun buildFrameCompositePlan(manifest: VehicleSpriteManifest, frameIndex: Int): FrameCompositePlan {
        val lights = latestVehicleState.lights
        val brakeOn = lights.brakeLamp || latestVehicleState.brakePedalPressed.value == true
        val reverseOn = lights.reverseLamp || latestVehicleState.isInReverse
        val leftIndOn = lights.leftIndicatorActive || lights.hazardActive
        val rightIndOn = lights.rightIndicatorActive || lights.hazardActive

        // 1) Ground light pools (exact compose_reference.py order & alphas)
        val groundPools = buildGroundCommands(
            manifest = manifest,
            frameIndex = frameIndex,
            lowBeam = lights.lowBeam,
            highBeam = lights.highBeam,
            tail = lights.positionLamp,
            brake = brakeOn,
            rev = reverseOn,
            indLAlpha = if (leftIndOn) blinkWave01 else 0f,
            indRAlpha = if (rightIndOn) blinkWave01 else 0f
        )

        // 2) Active patches (smooth 3-step cross-fade) + boot closed-state weight
        val framePatches = manifest.patchesByFrame[frameIndex].orEmpty()
        val patches = ArrayList<PatchDrawCommand>(8)
        var bootClosedWeight = 1f
        var bootSteps: List<Pair<Int, Float>> = emptyList()
        var bootMap: Map<Int, SpritePatchStepSpec>? = null

        for (comp in SpriteComponentId.entries) {
            val rawP = (panelProgress[comp] ?: 0f).coerceIn(0f, 1f)
            val easedP = if (rawP <= 0f) 0f else easeInOutCubic(rawP)
            val (steps, w0) = stepWeights(easedP)
            val compSteps = framePatches[comp]

            if (comp == SpriteComponentId.BOOT) {
                bootClosedWeight = w0
                bootSteps = steps
                bootMap = compSteps
            }

            if (compSteps == null || steps.isEmpty()) continue
            for ((stepNum, weight) in steps) {
                if (weight <= 0.002f) continue
                val spec = compSteps[stepNum] ?: continue
                patches.add(PatchDrawCommand(comp, stepNum, spec.layer, weight))
            }
        }

        // 3) Lamp glow layers (sensor-driven only!)
        val lampAlphas = computeLampAlphas(
            lights = lights,
            brakeOn = brakeOn,
            reverseOn = reverseOn,
            blinkAlpha = blinkWave01
        )
        val frameLayers = manifest.layersByFrame[frameIndex].orEmpty()
        val lamps = ArrayList<LampDrawCommand>(8)

        for (key in SpriteLampKey.entries) {
            val baseAlpha = lampAlphas[key] ?: 0f
            if (baseAlpha <= 0.002f) continue
            val layer = frameLayers[key] ?: continue
            val w = if (key.isBootMounted) bootClosedWeight else 1f
            val finalAlpha = (baseAlpha * w).coerceIn(0f, 1f)
            if (finalAlpha > 0.002f) {
                lamps.add(LampDrawCommand(key, layer, finalAlpha, isBootMountedPatchLamp = false))
            }
        }

        // Boot-mounted lamps travel with the raised tailgate via `patches[k].boot[step].lamps`
        if (bootMap != null && bootSteps.isNotEmpty()) {
            for ((stepNum, stepWeight) in bootSteps) {
                if (stepWeight <= 0.002f) continue
                val stepSpec = bootMap[stepNum] ?: continue
                for ((lampKey, lampLayer) in stepSpec.bootLamps) {
                    val baseAlpha = lampAlphas[lampKey] ?: 0f
                    val finalAlpha = (baseAlpha * stepWeight).coerceIn(0f, 1f)
                    if (finalAlpha > 0.002f) {
                        lamps.add(
                            LampDrawCommand(
                                key = lampKey,
                                layer = lampLayer,
                                alpha = finalAlpha,
                                isBootMountedPatchLamp = true
                            )
                        )
                    }
                }
            }
        }

        return FrameCompositePlan(
            orbitIndex = frameIndex,
            groundPools = groundPools,
            patches = patches,
            lamps = lamps
        )
    }

    private fun buildGroundCommands(
        manifest: VehicleSpriteManifest,
        frameIndex: Int,
        lowBeam: Boolean,
        highBeam: Boolean,
        tail: Boolean,
        brake: Boolean,
        rev: Boolean,
        indLAlpha: Float,
        indRAlpha: Float
    ): List<GroundPoolDrawCommand> {
        val matrix = manifest.ground.matrices.getOrNull(frameIndex) ?: return emptyList()
        val textures = manifest.ground.textures
        val out = ArrayList<GroundPoolDrawCommand>(6)

        fun addPool(key: GroundPoolKey, alpha: Float) {
            if (alpha <= 0.002f) return
            val path = textures[key] ?: return
            out.add(GroundPoolDrawCommand(key, path, matrix, alpha.coerceIn(0f, 1f)))
        }

        if (lowBeam || highBeam) addPool(GroundPoolKey.HEAD_LOW, 0.85f)
        if (highBeam) addPool(GroundPoolKey.HEAD_HIGH, 0.90f)
        if (brake) {
            addPool(GroundPoolKey.BRAKE, 0.90f)
        } else if (tail) {
            addPool(GroundPoolKey.TAIL, 0.55f)
        }
        if (rev) addPool(GroundPoolKey.REV, 0.80f)
        if (indLAlpha > 0.002f) addPool(GroundPoolKey.IND_L, 0.80f * indLAlpha)
        if (indRAlpha > 0.002f) addPool(GroundPoolKey.IND_R, 0.80f * indRAlpha)

        return out
    }

    companion object {
        const val ORBIT_COUNT = 48
        const val ORBIT_STEP_DEG = 7.5f
        const val STARTUP_START_FRAME = 30 // 225°
        const val PARKED_FRAME = 12        // 90°
        const val STARTUP_STEP_COUNT = 30  // 225° -> 450° (90°)
        const val STARTUP_FAST_MS = 30f
        const val FAST_TURN_MS = 16f
        const val MAX_SLOW_DWELL_MS = 70f
        const val DECEL_FRACTION = 0.35f

        const val STARTUP_DURATION_MS = 1200L
        const val PANEL_ANIM_DURATION_MS = 450L
        const val CLOSE_HOLD_DURATION_MS = 3000L
        const val MANUAL_RESUME_IDLE_MS = 10_000L
        const val BLINK_PERIOD_MS = 700L
        const val BLINK_FADE_MS = 90f

        private val SUGGESTED_COMPONENT_ANGLES: Map<SpriteComponentId, FloatArray> = mapOf(
            SpriteComponentId.DOOR_DSIDE_F to floatArrayOf(60f, 90f),
            SpriteComponentId.DOOR_DSIDE_R to floatArrayOf(90f, 120f),
            SpriteComponentId.DOOR_PSIDE_F to floatArrayOf(300f, 270f),
            SpriteComponentId.DOOR_PSIDE_R to floatArrayOf(270f, 240f),
            SpriteComponentId.BONNET to floatArrayOf(20f, 340f),
            SpriteComponentId.BOOT to floatArrayOf(150f, 210f)
        )

        /**
         * Exact Kotlin port of `motion_reference.py:schedule()`.
         * Returns explicit per-frame dwell durations (ms): constant `fastMs` cadence, followed by
         * smoothstep deceleration over the final `decelFraction` (35%) up to `slowMs` (max 70ms).
         */
        fun computeFrameScheduleDurations(
            frameCount: Int,
            fastMs: Float = FAST_TURN_MS,
            slowMs: Float = MAX_SLOW_DWELL_MS,
            decelFraction: Float = DECEL_FRACTION,
            leadInMs: Float? = null
        ): FloatArray {
            if (frameCount <= 0) return FloatArray(0)
            val nDec = maxOf(2, (frameCount * decelFraction).toInt())
            val decStart = frameCount - nDec
            return FloatArray(frameCount) { i ->
                val r = ((i - decStart).toFloat() / maxOf(1, nDec - 1).toFloat()).coerceIn(0f, 1f)
                val s = r * r * (3f - 2f * r) // smoothstep
                var d = fastMs + (slowMs - fastMs) * s
                if (leadInMs != null && leadInMs > fastMs && i < 2 && i < decStart) {
                    d = leadInMs + (d - leadInMs) * (i / 2f)
                }
                d
            }
        }

        fun angleToFrameIndex(deg: Float): Int {
            return ((normalizeDeg(deg) / ORBIT_STEP_DEG).roundToInt() % ORBIT_COUNT + ORBIT_COUNT) % ORBIT_COUNT
        }

        fun shortestFrameDelta(fromFrame: Int, toFrame: Int): Int {
            val f0 = ((fromFrame % ORBIT_COUNT) + ORBIT_COUNT) % ORBIT_COUNT
            val f1 = ((toFrame % ORBIT_COUNT) + ORBIT_COUNT) % ORBIT_COUNT
            var d = (f1 - f0 + ORBIT_COUNT) % ORBIT_COUNT
            if (d > ORBIT_COUNT / 2) d -= ORBIT_COUNT
            return d
        }

        /**
         * Exact Kotlin port of `compose_reference.py:step_weights(p)`.
         * Returns `(activeStepsWithWeights, closedStateWeight)`.
         */
        fun stepWeights(p: Float): Pair<List<Pair<Int, Float>>, Float> {
            if (p <= 0f) return emptyList<Pair<Int, Float>>() to 1f
            val t = p * 3f
            val j = floor(t).toInt()
            val f = t - j
            if (j >= 3) return listOf(3 to 1f) to 0f
            if (j == 0) return listOf(1 to f) to (1f - f)
            return listOf(j to (1f - f), (j + 1) to f) to 0f
        }

        /**
         * Exact Kotlin port of `compose_reference.py:lamp_alphas(L)`.
         */
        fun computeLampAlphas(
            lights: LightsState,
            brakeOn: Boolean,
            reverseOn: Boolean,
            blinkAlpha: Float
        ): Map<SpriteLampKey, Float> {
            val tailAlpha = when {
                brakeOn -> 1.0f
                lights.positionLamp -> 0.45f
                else -> 0.0f
            }
            val headAlpha = when {
                lights.highBeam -> 1.0f
                lights.lowBeam -> 0.75f
                else -> 0.0f
            }
            return mapOf(
                SpriteLampKey.HEAD to headAlpha,
                SpriteLampKey.IND_L to if (lights.leftIndicatorActive || lights.hazardActive) blinkAlpha else 0f,
                SpriteLampKey.IND_R to if (lights.rightIndicatorActive || lights.hazardActive) blinkAlpha else 0f,
                SpriteLampKey.TAIL_BODY to tailAlpha,
                SpriteLampKey.TAIL_BOOT to tailAlpha,
                SpriteLampKey.REV to if (reverseOn) 1.0f else 0.0f,
                SpriteLampKey.BRAKE3 to if (brakeOn) 1.0f else 0.0f
            )
        }

        fun openComponentsFrom(vehicleState: VehicleState, hoodPreviewOpen: Boolean): Set<SpriteComponentId> {
            val set = LinkedHashSet<SpriteComponentId>(4)
            if (vehicleState.doors.frontLeft == DoorOpenState.OPEN) set.add(SpriteComponentId.DOOR_DSIDE_F)
            if (vehicleState.doors.rearLeft == DoorOpenState.OPEN) set.add(SpriteComponentId.DOOR_DSIDE_R)
            if (vehicleState.doors.frontRight == DoorOpenState.OPEN) set.add(SpriteComponentId.DOOR_PSIDE_F)
            if (vehicleState.doors.rearRight == DoorOpenState.OPEN) set.add(SpriteComponentId.DOOR_PSIDE_R)
            if (hoodPreviewOpen) set.add(SpriteComponentId.BONNET)
            if (vehicleState.doors.trunk == DoorOpenState.OPEN) set.add(SpriteComponentId.BOOT)
            return set
        }

        fun selectTargetAngleDeg(
            currentAngleDeg: Float,
            openComponents: Set<SpriteComponentId>,
            lastOpenedComponent: SpriteComponentId?,
            speedKmh: Int,
            closeHoldActive: Boolean,
            closeHoldAngleDeg: Float,
            preOpenReturnAngleDeg: Float,
            justReleasedCloseHold: Boolean
        ): Float {
            if (openComponents.isNotEmpty()) {
                val priorityComp = when {
                    lastOpenedComponent != null && lastOpenedComponent in openComponents -> lastOpenedComponent
                    SpriteComponentId.BOOT in openComponents -> SpriteComponentId.BOOT
                    else -> openComponents.first()
                }
                val candidates = SUGGESTED_COMPONENT_ANGLES[priorityComp] ?: floatArrayOf(90f)
                return closestAngle(currentAngleDeg, candidates)
            }
            if (closeHoldActive) {
                return closeHoldAngleDeg
            }
            if (justReleasedCloseHold) {
                return if (speedKmh > 0) 0f else preOpenReturnAngleDeg
            }
            return if (speedKmh > 0) 0f else 90f
        }

        fun closestAngle(currentAngleDeg: Float, candidates: FloatArray): Float {
            var best = candidates.first()
            var bestDist = Float.MAX_VALUE
            for (angle in candidates) {
                val dist = abs(shortestAngleDelta(currentAngleDeg, angle))
                if (dist < bestDist) {
                    bestDist = dist
                    best = angle
                }
            }
            return best
        }

        fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
            return ((toDeg - fromDeg + 540f) % 360f + 360f) % 360f - 180f
        }

        fun normalizeDeg(deg: Float): Float {
            return ((deg % 360f) + 360f) % 360f
        }

        fun easeInOutCubic(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f
        }
    }
}
