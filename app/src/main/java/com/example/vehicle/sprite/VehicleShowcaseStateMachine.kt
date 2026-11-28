package com.example.vehicle.sprite

import com.example.model.AnimationIntensity
import com.example.model.DoorOpenState
import com.example.model.GearPosition
import com.example.model.LightsState
import com.example.model.VehicleState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

data class PatchDrawCommand(
    val component: SpriteComponentId,
    val layer: SpriteLayerSpec,
    val alpha: Float
)

data class LampDrawCommand(
    val group: SpriteLampGroup,
    val layer: SpriteLayerSpec,
    val alpha: Float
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
    val orbitIndex: Int,
    val settledPoseDeg: Int?,
    val overlayFade: Float,
    val patches: List<PatchDrawCommand>,
    val lamps: List<LampDrawCommand>,
    val floorGlow: FloorLightingGlow
)

/**
 * Pure Kotlin deterministic state machine & render-plan solver for the Saipa Quick WebP sprite showcase.
 * Implements all rules in GUIDE_FOR_AI.md:
 * - Startup half-turn from orbit 15 (225°) ascending to parked pose (90°) in ~1.2s with ease-in-out
 * - Parked at 90°, optional gentle 90°<->45° showroom drift every 12s when completely idle
 * - Driving -> shortest angular orbit to 0° (speed tunes duration, never direction)
 * - Door/Bonnet/Boot events -> orbit to closest supported pose first, then 400ms eased open; 3s hold on close
 * - Dual-step non-overlapping cross-fade for step 1 & step 2 patches (zero ghosting)
 * - Hides brake3 whenever boot progress > 0; hides overlays during orbit & fades in over 150ms on settle
 */
class VehicleShowcaseStateMachine(
    playStartupSpin: Boolean = true,
    initialNowMs: Long = 0L
) {
    var currentAngleDeg: Float = if (playStartupSpin) 225f else 90f
        private set

    var startupDone: Boolean = !playStartupSpin
        private set

    var settledPoseDeg: Int? = if (playStartupSpin) null else 90
        private set

    var overlayFade: Float = if (playStartupSpin) 0f else 1f
        private set

    var manualOverride: Boolean = false
        private set

    private var startupStartMs: Long = -1L
    private var lastTickMs: Long = initialNowMs

    private var isOrbiting: Boolean = false
    private var orbitStartAngleDeg: Float = currentAngleDeg
    private var orbitTargetAngleDeg: Float = currentAngleDeg
    private var orbitStartMs: Long = 0L
    private var orbitDurationMs: Long = 0L

    private var lastAnimationIntensity: AnimationIntensity = AnimationIntensity.SUBTLE
    private var lastOpenSet: Set<SpriteComponentId> = emptySet()
    private var lastOpenedComponent: SpriteComponentId? = null

    private var closeHoldUntilMs: Long = 0L
    private var closeHoldPoseDeg: Int = 90

    private var parkedDriftActivePose: Int = 90
    private var parkedIdleSinceMs: Long = initialNowMs
    private var isGentleDriftPending: Boolean = false
    private var manualDragEndMs: Long = 0L

    private val panelProgress = HashMap<SpriteComponentId, Float>().apply {
        SpriteComponentId.entries.forEach { put(it, 0f) }
    }
    private var blinkWave01: Float = 0f
    private var blinkCycleStartMs: Long = -1L

    private var latestVehicleState: VehicleState = VehicleState()
    private var latestHoodPreviewOpen: Boolean = false

    fun panelProgressOf(component: SpriteComponentId): Float = panelProgress[component] ?: 0f

    fun isActivelyAnimating(): Boolean {
        if (!startupDone || isOrbiting) return true
        if (settledPoseDeg != null && overlayFade < 0.999f) return true
        val wantOpen = openComponentsFrom(latestVehicleState, latestHoodPreviewOpen)
        for (c in SpriteComponentId.entries) {
            val cur = panelProgress[c] ?: 0f
            val target = if (c in wantOpen && settledPoseDeg != null) 1f else 0f
            if (abs(cur - target) > 0.002f) return true
        }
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
        if (lastAnimationIntensity == AnimationIntensity.NORMAL &&
            !manualOverride &&
            canParkedDrift(latestVehicleState, latestHoodPreviewOpen)
        ) {
            val nextDriftAt = parkedIdleSinceMs + IDLE_DRIFT_INTERVAL_MS
            val d = (nextDriftAt - nowMs).coerceAtLeast(50L)
            bestDelay = if (bestDelay == null) d else minOf(bestDelay, d)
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
        isOrbiting = false
        settledPoseDeg = null
        overlayFade = 0f
        manualDragEndMs = 0L
    }

    fun dragByAngleDelta(deltaDeg: Float) {
        if (!manualOverride) beginDrag()
        currentAngleDeg = normalizeDeg(currentAngleDeg + deltaDeg)
    }

    fun endDrag(nowMs: Long) {
        manualDragEndMs = nowMs
        // Snap gently to nearest 15-degree step so display sits cleanly on an orbit frame
        val nearestOrbitAngle = ((currentAngleDeg / 15f).roundToInt() * 15f)
        currentAngleDeg = normalizeDeg(nearestOrbitAngle)
        val nearestSupported = matchSupportedPose(currentAngleDeg)
        settledPoseDeg = nearestSupported
        if (nearestSupported == null) {
            overlayFade = 0f
        }
    }

    fun resetCamera(nowMs: Long) {
        manualOverride = false
        manualDragEndMs = 0L
        closeHoldUntilMs = 0L
        parkedIdleSinceMs = nowMs
        parkedDriftActivePose = 90
        update(latestVehicleState, latestHoodPreviewOpen, lastAnimationIntensity, nowMs)
    }

    fun skipStartupForTest() {
        startupDone = true
        currentAngleDeg = 90f
        settledPoseDeg = 90
        overlayFade = 1f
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

        val dtMs = if (lastTickMs in 1 until nowMs) (nowMs - lastTickMs).coerceAtMost(80L) else 16L
        lastTickMs = nowMs

        val openSet = openComponentsFrom(vehicleState, hoodPreviewOpen)
        val newlyOpened = openSet - lastOpenSet
        if (newlyOpened.isNotEmpty()) {
            lastOpenedComponent = newlyOpened.first()
            closeHoldUntilMs = 0L
            // Urgent panel opening overrides idle manual scrub so driver sees the open door
            if (manualOverride && manualDragEndMs > 0L) {
                manualOverride = false
            }
        } else if (lastOpenSet.isNotEmpty() && openSet.isEmpty()) {
            // Closed all panels -> hold current pose ~3s before returning
            val holdPose = settledPoseDeg ?: closestSupportedPose(currentAngleDeg, SpriteManifestParser.SUPPORTED_POSES)
            closeHoldPoseDeg = holdPose
            closeHoldUntilMs = nowMs + CLOSE_HOLD_DURATION_MS
        }
        if (lastOpenedComponent != null && lastOpenedComponent !in openSet) {
            lastOpenedComponent = openSet.firstOrNull()
        }
        lastOpenSet = openSet

        val speedKmh = vehicleState.speedKmh.value ?: 0
        val reverseOn = vehicleState.isInReverse || vehicleState.lights.reverseLamp
        val gear = vehicleState.gear.value
        val handbrake = vehicleState.handbrakeEngaged.value == true
        val brakeLampIntent = vehicleState.lights.brakeLamp ||
            (vehicleState.brakePedalPressed.value == true && gear != GearPosition.P && !handbrake)

        // Cancel 3s close hold immediately if car begins moving or reverses
        if (closeHoldUntilMs > 0L && (speedKmh > 5 || reverseOn)) {
            closeHoldUntilMs = 0L
        }

        // Auto-resume from manual drag after idle timeout or urgent driving/reverse event
        if (manualOverride && manualDragEndMs > 0L) {
            if (reverseOn || nowMs - manualDragEndMs >= MANUAL_RESUME_IDLE_MS) {
                manualOverride = false
                manualDragEndMs = 0L
            }
        }

        // 1. Startup animation: 225° -> 450° (90°) ascending in 1200ms
        if (!startupDone) {
            if (animationIntensity == AnimationIntensity.OFF) {
                startupDone = true
                currentAngleDeg = if (speedKmh > 0) 0f else 90f
            } else {
                if (startupStartMs < 0L) startupStartMs = nowMs
                val rawT = ((nowMs - startupStartMs) / STARTUP_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                val eased = easeInOutCubic(rawT)
                currentAngleDeg = normalizeDeg(225f + eased * 225f)
                settledPoseDeg = null
                overlayFade = 0f
                if (rawT >= 1f) {
                    startupDone = true
                    currentAngleDeg = 90f
                    parkedIdleSinceMs = nowMs
                    parkedDriftActivePose = 90
                } else {
                    updateBlink(vehicleState.lights, animationIntensity, nowMs)
                    return
                }
            }
        }

        // 2. Determine target pose if not manually dragging
        if (!manualOverride) {
            if (!canParkedDrift(vehicleState, hoodPreviewOpen) || closeHoldUntilMs > nowMs) {
                parkedIdleSinceMs = nowMs
                parkedDriftActivePose = 90
                isGentleDriftPending = false
            } else if (animationIntensity == AnimationIntensity.NORMAL &&
                nowMs - parkedIdleSinceMs >= IDLE_DRIFT_INTERVAL_MS
            ) {
                parkedDriftActivePose = if (parkedDriftActivePose == 90) 45 else 90
                parkedIdleSinceMs = nowMs
                isGentleDriftPending = true
            }

            val targetPose = selectTargetPoseDeg(
                currentAngleDeg = currentAngleDeg,
                openComponents = openSet,
                lastOpenedComponent = lastOpenedComponent,
                reverseOn = reverseOn,
                brakePoseIntent = brakeLampIntent && speedKmh <= 5,
                speedKmh = speedKmh,
                closeHoldActive = closeHoldUntilMs > nowMs,
                closeHoldPoseDeg = closeHoldPoseDeg,
                parkedDriftPoseDeg = if (animationIntensity == AnimationIntensity.NORMAL) parkedDriftActivePose else 90
            )

            val desiredAngle = targetPose.toFloat()
            val remainingDelta = shortestAngleDelta(currentAngleDeg, desiredAngle)
            val needsNewOrbit = if (isOrbiting) {
                abs(shortestAngleDelta(orbitTargetAngleDeg, desiredAngle)) > 1f
            } else {
                abs(remainingDelta) > 1.5f
            }

            if (animationIntensity == AnimationIntensity.OFF) {
                isOrbiting = false
                isGentleDriftPending = false
                currentAngleDeg = desiredAngle
            } else if (needsNewOrbit) {
                isOrbiting = true
                orbitStartAngleDeg = currentAngleDeg
                orbitTargetAngleDeg = desiredAngle
                orbitStartMs = nowMs
                orbitDurationMs = computeOrbitDurationMs(
                    angleDeltaDeg = abs(remainingDelta),
                    speedKmh = speedKmh,
                    isGentleDrift = isGentleDriftPending
                )
                isGentleDriftPending = false
            }

            if (isOrbiting) {
                val rawT = if (orbitDurationMs <= 0L) 1f
                else ((nowMs - orbitStartMs) / orbitDurationMs.toFloat()).coerceIn(0f, 1f)
                val eased = easeInOutCubic(rawT)
                val shortest = shortestAngleDelta(orbitStartAngleDeg, orbitTargetAngleDeg)
                currentAngleDeg = normalizeDeg(orbitStartAngleDeg + shortest * eased)
                settledPoseDeg = null
                overlayFade = 0f
                if (rawT >= 1f) {
                    isOrbiting = false
                    currentAngleDeg = orbitTargetAngleDeg
                }
            }
        }

        // 3. Settled pose check & 150ms overlay fade-in
        val isDraggingNow = manualOverride && manualDragEndMs == 0L
        val matchedPose = if (!isOrbiting && !isDraggingNow) matchSupportedPose(currentAngleDeg) else null
        settledPoseDeg = matchedPose
        if (matchedPose != null) {
            overlayFade = if (animationIntensity == AnimationIntensity.OFF) {
                1f
            } else {
                (overlayFade + dtMs / OVERLAY_FADE_MS.toFloat()).coerceIn(0f, 1f)
            }
        } else {
            overlayFade = 0f
        }

        // 4. Panel opening / closing animations (350–450ms -> 400ms eased)
        val panelStep = if (animationIntensity == AnimationIntensity.OFF) 1f else dtMs / PANEL_ANIM_DURATION_MS.toFloat()
        for (comp in SpriteComponentId.entries) {
            val isOpen = comp in openSet
            val cur = panelProgress[comp] ?: 0f
            val next = when {
                isOpen && matchedPose != null -> (cur + panelStep).coerceAtMost(1f)
                !isOpen -> (cur - panelStep).coerceAtLeast(0f)
                else -> cur // Wait at 0 until orbit reaches supported pose before opening
            }
            panelProgress[comp] = next
        }

        // 5. Indicators / Hazard blink state
        updateBlink(vehicleState.lights, animationIntensity, nowMs)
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
        val half = BLINK_PERIOD_MS * 0.5f
        blinkWave01 = when {
            phase < 55f -> phase / 55f
            phase < half - 55f -> 1f
            phase < half -> 1f - (phase - (half - 55f)) / 55f
            else -> 0f
        }.coerceIn(0f, 1f)
    }

    fun buildDrawPlan(manifest: VehicleSpriteManifest): SpriteDrawPlan {
        val orbitCount = manifest.orbitAssetPaths.size.coerceAtLeast(1)
        val orbitIdx = ((currentAngleDeg / 15f).roundToInt() % orbitCount + orbitCount) % orbitCount
        val poseDeg = settledPoseDeg
        val poseSpec = poseDeg?.let { manifest.poses[it] }
        val fade = overlayFade.coerceIn(0f, 1f)

        val patches = if (poseSpec != null && fade > 0.005f) {
            buildPatchCommands(poseSpec, fade)
        } else {
            emptyList()
        }

        val bootProg = panelProgress[SpriteComponentId.BOOT] ?: 0f
        val lamps = if (poseSpec != null && fade > 0.005f) {
            buildLampCommands(
                poseSpec = poseSpec,
                lights = latestVehicleState.lights,
                isInReverse = latestVehicleState.isInReverse,
                brakePedalPressed = latestVehicleState.brakePedalPressed.value == true,
                bootProgress = bootProg,
                blinkAlpha = blinkWave01,
                overlayFade = fade
            )
        } else {
            emptyList()
        }

        val lights = latestVehicleState.lights
        val brakeOn = lights.brakeLamp || latestVehicleState.brakePedalPressed.value == true
        val headGlow = when {
            lights.highBeam -> 1.0f
            lights.lowBeam -> 0.55f
            lights.drl || lights.positionLamp -> 0.22f
            else -> 0.0f
        }
        val rearGlow = when {
            brakeOn -> 1.0f
            lights.positionLamp || lights.rearFog -> 0.45f
            else -> 0.0f
        }

        return SpriteDrawPlan(
            orbitIndex = orbitIdx,
            settledPoseDeg = poseDeg,
            overlayFade = fade,
            patches = patches,
            lamps = lamps,
            floorGlow = FloorLightingGlow(
                headlightAlpha = headGlow,
                rearAlpha = rearGlow,
                frontFogAlpha = if (lights.frontFog) 1f else 0f,
                leftIndicatorAlpha = if (lights.leftIndicatorActive || lights.hazardActive) blinkWave01 else 0f,
                rightIndicatorAlpha = if (lights.rightIndicatorActive || lights.hazardActive) blinkWave01 else 0f,
                facingAngleDeg = currentAngleDeg
            )
        )
    }

    private fun buildPatchCommands(poseSpec: SpritePoseSpec, fade: Float): List<PatchDrawCommand> {
        val out = ArrayList<PatchDrawCommand>(8)
        for (comp in SpriteComponentId.entries) {
            val rawP = (panelProgress[comp] ?: 0f).coerceIn(0f, 1f)
            if (rawP <= 0.005f) continue
            val pair = poseSpec.doors[comp] ?: continue
            val easedP = easeInOutCubic(rawP)
            when {
                easedP >= 0.995f -> {
                    out.add(PatchDrawCommand(comp, pair.second, fade))
                }
                easedP < 0.5f -> {
                    val alpha1 = (easedP / 0.5f).coerceIn(0f, 1f) * fade
                    if (alpha1 > 0.005f) {
                        out.add(PatchDrawCommand(comp, pair.first, alpha1))
                    }
                }
                else -> {
                    // GUIDE_FOR_AI §6: draw step1 with (1 - q) then step2 with q — NEVER step1 at 1.0 under step2
                    val q = ((easedP - 0.5f) / 0.5f).coerceIn(0f, 1f)
                    val alpha1 = (1f - q) * fade
                    val alpha2 = q * fade
                    if (alpha1 > 0.005f) out.add(PatchDrawCommand(comp, pair.first, alpha1))
                    if (alpha2 > 0.005f) out.add(PatchDrawCommand(comp, pair.second, alpha2))
                }
            }
        }
        return out
    }

    private fun buildLampCommands(
        poseSpec: SpritePoseSpec,
        lights: LightsState,
        isInReverse: Boolean,
        brakePedalPressed: Boolean,
        bootProgress: Float,
        blinkAlpha: Float,
        overlayFade: Float
    ): List<LampDrawCommand> {
        val out = ArrayList<LampDrawCommand>(6)
        val brakeOn = lights.brakeLamp || brakePedalPressed
        val reverseOn = lights.reverseLamp || isInReverse

        fun addIfPresent(group: SpriteLampGroup, alpha: Float) {
            val layer = poseSpec.lamps[group] ?: return
            val finalAlpha = (alpha * overlayFade).coerceIn(0f, 1f)
            if (finalAlpha > 0.005f) {
                out.add(LampDrawCommand(group, layer, finalAlpha))
            }
        }

        val headAlpha = when {
            lights.highBeam -> 1.0f
            lights.lowBeam -> 0.55f
            lights.drl || lights.positionLamp -> 0.24f
            else -> 0.0f
        }
        addIfPresent(SpriteLampGroup.HEAD, headAlpha)

        val rearAlpha = when {
            brakeOn -> 1.0f
            lights.positionLamp || lights.rearFog -> 0.45f
            else -> 0.0f
        }
        addIfPresent(SpriteLampGroup.REAR, rearAlpha)

        // GUIDE_FOR_AI §5: brake3 moves with trunk, so hide whenever boot opening > 0
        if (brakeOn && bootProgress <= 0.005f) {
            addIfPresent(SpriteLampGroup.BRAKE3, 1.0f)
        }

        if (reverseOn) {
            addIfPresent(SpriteLampGroup.REV, 1.0f)
        }

        if (lights.leftIndicatorActive || lights.hazardActive) {
            addIfPresent(SpriteLampGroup.IND_L, blinkAlpha)
        }
        if (lights.rightIndicatorActive || lights.hazardActive) {
            addIfPresent(SpriteLampGroup.IND_R, blinkAlpha)
        }

        return out
    }

    companion object {
        const val STARTUP_DURATION_MS = 1200L
        const val PANEL_ANIM_DURATION_MS = 400L
        const val OVERLAY_FADE_MS = 150L
        const val CLOSE_HOLD_DURATION_MS = 3000L
        const val IDLE_DRIFT_INTERVAL_MS = 12_000L
        const val MANUAL_RESUME_IDLE_MS = 10_000L
        const val BLINK_PERIOD_MS = 760L

        private val PREFERRED_POSES: Map<SpriteComponentId, IntArray> = mapOf(
            SpriteComponentId.DOOR_DSIDE_F to intArrayOf(90, 45),
            SpriteComponentId.DOOR_DSIDE_R to intArrayOf(90, 135),
            SpriteComponentId.DOOR_PSIDE_F to intArrayOf(270, 315),
            SpriteComponentId.DOOR_PSIDE_R to intArrayOf(270, 225),
            SpriteComponentId.BONNET to intArrayOf(45, 315, 0),
            SpriteComponentId.BOOT to intArrayOf(135, 225)
        )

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

        fun selectTargetPoseDeg(
            currentAngleDeg: Float,
            openComponents: Set<SpriteComponentId>,
            lastOpenedComponent: SpriteComponentId?,
            reverseOn: Boolean,
            brakePoseIntent: Boolean,
            speedKmh: Int,
            closeHoldActive: Boolean,
            closeHoldPoseDeg: Int,
            parkedDriftPoseDeg: Int
        ): Int {
            if (openComponents.isNotEmpty()) {
                val priorityComp = when {
                    lastOpenedComponent != null && lastOpenedComponent in openComponents -> lastOpenedComponent
                    SpriteComponentId.BOOT in openComponents -> SpriteComponentId.BOOT
                    else -> openComponents.first()
                }
                val candidates = PREFERRED_POSES[priorityComp] ?: SpriteManifestParser.SUPPORTED_POSES
                return closestSupportedPose(currentAngleDeg, candidates)
            }
            if (closeHoldActive) {
                return closeHoldPoseDeg
            }
            if (reverseOn || brakePoseIntent) {
                return closestSupportedPose(currentAngleDeg, intArrayOf(135, 225))
            }
            if (speedKmh > 0) {
                return 0
            }
            return parkedDriftPoseDeg
        }

        fun closestSupportedPose(currentAngleDeg: Float, candidates: IntArray): Int {
            var bestPose = candidates.first()
            var bestDist = Float.MAX_VALUE
            for (pose in candidates) {
                val dist = abs(shortestAngleDelta(currentAngleDeg, pose.toFloat()))
                if (dist < bestDist) {
                    bestDist = dist
                    bestPose = pose
                }
            }
            return bestPose
        }

        fun matchSupportedPose(angleDeg: Float): Int? {
            val norm = normalizeDeg(angleDeg)
            for (pose in SpriteManifestParser.SUPPORTED_POSES) {
                if (abs(shortestAngleDelta(norm, pose.toFloat())) <= 1.5f) {
                    return pose
                }
            }
            return null
        }

        fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
            return ((toDeg - fromDeg + 540f) % 360f + 360f) % 360f - 180f
        }

        fun normalizeDeg(deg: Float): Float {
            return ((deg % 360f) + 360f) % 360f
        }

        fun computeOrbitDurationMs(
            angleDeltaDeg: Float,
            speedKmh: Int,
            isGentleDrift: Boolean
        ): Long {
            if (isGentleDrift) return 1350L
            val scale = (angleDeltaDeg / 90f).coerceIn(0.60f, 1.35f)
            return if (speedKmh > 0) {
                val speedFactor = (speedKmh / 110f).coerceIn(0f, 1f)
                ((860f - speedFactor * 390f) * scale).roundToLong().coerceIn(380L, 1050L)
            } else {
                (680f * scale).roundToLong().coerceIn(420L, 980L)
            }
        }

        fun easeInOutCubic(t: Float): Float {
            val x = t.coerceIn(0f, 1f)
            return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f
        }

        private fun canParkedDrift(vehicleState: VehicleState, hoodPreviewOpen: Boolean): Boolean {
            val speed = vehicleState.speedKmh.value ?: 0
            if (speed > 0 || hoodPreviewOpen || vehicleState.doors.anyOpenIncludingTrunk) return false
            if (vehicleState.isInReverse || vehicleState.lights.reverseLamp || vehicleState.lights.brakeLamp) return false
            return true
        }
    }
}
