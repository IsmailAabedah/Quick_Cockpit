package com.example.vehicle

import com.example.model.EngineRunningState
import com.example.model.GearPosition
import com.example.model.GpsFreshnessPolicy
import com.example.model.PowerMode
import com.example.model.SeatbeltState
import com.example.model.SignalStatus
import com.example.model.SpeedSource
import kotlin.math.abs

/**
 * Stateful signal validation, debounce, corroboration, and freshness evaluator.
 * Isolates temporal rules (shutdown debounce, indicator blink windows, GPS speed fallback,
 * engine-running corroboration, transmission self-check filter) for clean unit testing.
 */
class VehicleStateEvaluator(
    private val staleThresholdMs: Long = 5_000L,
    private val unavailableThresholdMs: Long = 15_000L,
    private val shutdownDebounceMs: Long = 2_000L,
    private val blinkWindowMs: Long = 1_200L,
    private val transWarningDebounceMs: Long = 3_000L,
    private val gpsFallbackDelayMs: Long = 5_000L
) {
    private var offCandidateSinceMs: Long? = null
    private var confirmedPowerMode: PowerMode = PowerMode.UNKNOWN

    private var lastValidGear: GearPosition = GearPosition.UNKNOWN
    private var lastValidGearAtMs: Long = 0L

    private var lastLeftBlinkMs: Long = 0L
    private var lastRightBlinkMs: Long = 0L
    private var lastHazardBlinkMs: Long = 0L

    private var transWarnSinceMs: Long? = null
    private var canZeroWhileGpsMovingSinceMs: Long? = null

    fun evaluateFreshness(updatedAtMs: Long, nowMs: Long): SignalStatus {
        if (updatedAtMs <= 0L) return SignalStatus.UNKNOWN
        val age = nowMs - updatedAtMs
        return when {
            age < 0L -> SignalStatus.UNKNOWN
            age <= staleThresholdMs -> SignalStatus.LIVE
            age <= unavailableThresholdMs -> SignalStatus.STALE
            else -> SignalStatus.UNAVAILABLE
        }
    }

    /**
     * Confirms OFF only when PowerDistributionStatus == 0 continuously for >= 2000ms.
     * Prevents ~0.8s cranking ACC drop from triggering shutdown.
     */
    fun evaluatePowerMode(rawPowerDist: Int, nowMs: Long): PowerMode {
        val candidate = CanSignalDecoder.decodePowerMode(rawPowerDist)
        if (candidate == PowerMode.OFF) {
            val start = offCandidateSinceMs ?: nowMs.also { offCandidateSinceMs = it }
            if (nowMs - start >= shutdownDebounceMs || confirmedPowerMode == PowerMode.UNKNOWN) {
                confirmedPowerMode = PowerMode.OFF
            }
        } else {
            offCandidateSinceMs = null
            if (candidate != PowerMode.UNKNOWN) {
                confirmedPowerMode = candidate
            }
        }
        return confirmedPowerMode
    }

    fun evaluateGpsFreshness(updatedAtMs: Long, nowMs: Long): SignalStatus {
        if (updatedAtMs <= 0L || nowMs < updatedAtMs) return SignalStatus.UNKNOWN
        val age = nowMs - updatedAtMs
        return when {
            GpsFreshnessPolicy.isFresh(updatedAtMs, nowMs) -> SignalStatus.LIVE
            age <= unavailableThresholdMs -> SignalStatus.STALE
            else -> SignalStatus.UNAVAILABLE
        }
    }

    /**
     * Field-confirmed engine-running corroboration:
     * Frame 963 byte 1 bit 6 is shared between DRL and Start_Stop_Green_LED_Output_Status.
     * Turning exterior headlights ON drops DRL to 0 on some BCM revisions; therefore, when
     * IGNITION_ON + antiTheftInd == 0 is corroborated with headlights ON, active speed > 0, or
     * CVT overallRatio > 0, engine must remain RUNNING instead of flipping to STOPPED/UNKNOWN.
     */
    fun evaluateEngineRunning(
        greenLed: Int?,
        antiTheftInd: Int?,
        powerMode: PowerMode,
        exteriorHeadlightsOn: Boolean = false,
        speedKmh: Int? = null,
        overallRatio: Int? = null
    ): EngineRunningState {
        if (powerMode == PowerMode.OFF || powerMode == PowerMode.ACC) {
            return EngineRunningState.STOPPED
        }
        if (powerMode == PowerMode.IGNITION_ON && ((speedKmh ?: 0) > 0 || (overallRatio ?: 0) > 0)) {
            return EngineRunningState.RUNNING
        }
        if (greenLed == 1 && antiTheftInd == 0) {
            return EngineRunningState.RUNNING
        }
        if (exteriorHeadlightsOn && powerMode == PowerMode.IGNITION_ON && antiTheftInd == 0) {
            return EngineRunningState.RUNNING
        }
        if (antiTheftInd == 1 && (speedKmh ?: 0) == 0 && (overallRatio ?: 0) == 0) {
            return EngineRunningState.STOPPED
        }
        return EngineRunningState.UNKNOWN
    }

    /**
     * Evaluates driver seatbelt from Frame 564 byte 4 bit 4 len 1 (and exposes Frame 722 byte 2 bit 0 len 2).
     * Strictly requires Frame 564 to have arrived (`null != 0` -> UNKNOWN -> displayed as "—").
     * Per specification: `0 = BUCKLED`, `1 = UNBUCKLED`, with configurable polarity inversion.
     */
    fun evaluateDriverSeatbelt(
        f564SwitchRaw: Int?,
        f722RecRaw: Int?,
        invertPolarity: Boolean = false
    ): SeatbeltState {
        if (f564SwitchRaw == null) {
            return SeatbeltState.UNKNOWN
        }
        val base = when {
            f564SwitchRaw == 0 -> SeatbeltState.BUCKLED
            f564SwitchRaw == 1 -> SeatbeltState.UNBUCKLED
            f722RecRaw == 2 -> SeatbeltState.BUCKLED
            f722RecRaw == 1 -> SeatbeltState.UNBUCKLED
            else -> SeatbeltState.UNKNOWN
        }
        if (!invertPolarity || base == SeatbeltState.UNKNOWN) return base
        return if (base == SeatbeltState.BUCKLED) SeatbeltState.UNBUCKLED else SeatbeltState.BUCKLED
    }

    /**
     * Preserves last valid gear briefly during transient shifter moves instead of mislabeling as D.
     */
    fun evaluateGear(decodedGear: GearPosition, nowMs: Long): GearPosition {
        return if (decodedGear != GearPosition.UNKNOWN) {
            lastValidGear = decodedGear
            lastValidGearAtMs = nowMs
            decodedGear
        } else if (nowMs - lastValidGearAtMs <= 1_500L && lastValidGear != GearPosition.UNKNOWN) {
            lastValidGear
        } else {
            GearPosition.UNKNOWN
        }
    }

    fun evaluateBlinkingIndicators(
        leftLamp: Boolean,
        rightLamp: Boolean,
        hazardLed: Boolean,
        nowMs: Long
    ): Triple<Boolean, Boolean, Boolean> {
        if (leftLamp) lastLeftBlinkMs = nowMs
        if (rightLamp) lastRightBlinkMs = nowMs
        if (hazardLed) lastHazardBlinkMs = nowMs

        val leftActive = (nowMs - lastLeftBlinkMs) <= blinkWindowMs && lastLeftBlinkMs > 0L
        val rightActive = (nowMs - lastRightBlinkMs) <= blinkWindowMs && lastRightBlinkMs > 0L
        val hazardActive = ((nowMs - lastHazardBlinkMs) <= blinkWindowMs && lastHazardBlinkMs > 0L) ||
            (leftActive && rightActive)

        return Triple(leftActive, rightActive, hazardActive)
    }

    fun evaluateTransmissionWarning(rawWarning: Boolean, nowMs: Long): Boolean {
        if (!rawWarning) {
            transWarnSinceMs = null
            return false
        }
        val start = transWarnSinceMs ?: nowMs.also { transWarnSinceMs = it }
        return (nowMs - start) >= transWarningDebounceMs
    }

    fun evaluateSpeed(
        canSpeedKmh: Int?,
        canUpdatedAtMs: Long,
        gpsSpeedKmh: Int?,
        nowMs: Long,
        gpsSpeedUpdatedAtMs: Long = nowMs
    ): Pair<Int?, SpeedSource> {
        val canStatus = evaluateFreshness(canUpdatedAtMs, nowMs)
        val canLive = canSpeedKmh != null && canStatus == SignalStatus.LIVE
        val gpsLive = gpsSpeedKmh != null &&
            evaluateGpsFreshness(gpsSpeedUpdatedAtMs, nowMs) == SignalStatus.LIVE

        if (canLive && (canSpeedKmh!! > 0 || !gpsLive || gpsSpeedKmh!! <= 10)) {
            canZeroWhileGpsMovingSinceMs = null
            return canSpeedKmh to SpeedSource.CAN
        }
        if (canLive && canSpeedKmh == 0 && gpsLive && gpsSpeedKmh!! > 10) {
            val since = canZeroWhileGpsMovingSinceMs ?: nowMs.also { canZeroWhileGpsMovingSinceMs = it }
            if (nowMs - since >= gpsFallbackDelayMs) {
                return gpsSpeedKmh to SpeedSource.GPS
            }
            return 0 to SpeedSource.CAN
        }
        if (!canLive && gpsLive) {
            canZeroWhileGpsMovingSinceMs = null
            return gpsSpeedKmh to SpeedSource.GPS
        }
        canZeroWhileGpsMovingSinceMs = null
        return null to SpeedSource.NONE
    }

    fun checkOdometerMismatch(icmKm: Double?, bcmKm: Double?, toleranceKm: Double = 5.0): Boolean {
        if (icmKm == null || bcmKm == null) return false
        return abs(icmKm - bcmKm) > toleranceKm
    }
}
