package com.example.data

import com.example.model.GpsFreshnessPolicy
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.SpeedSource
import kotlin.math.max

/**
 * Monotonic trip-distance accumulator.
 *
 * A fresh ICM odometer reading is the preferred source. Speed integration is used only while
 * odometer data is unavailable, and never from a stale/future speed sample. When the odometer
 * returns after a gap, its baseline is reconciled to the distance already accumulated so the
 * distance cannot jump backwards or double-count the fallback interval.
 */
class TripDistanceCalculator(
    private val maxCanSpeedAgeMs: Long = 5_000L,
    private val maxGpsSpeedAgeMs: Long = GpsFreshnessPolicy.MAX_AGE_MS,
    private val maxOdometerAgeMs: Long = 5_000L,
    private val maxPlausibleOdometerSpeedKmh: Double = 300.0,
    private val odometerJumpAllowanceKm: Double = 0.02
) {
    var distanceKm: Double = 0.0
        private set

    private var speedIntegratedDistanceKm = 0.0
    private var odometerBaseKm: Double? = null
    private var odometerDistanceOffsetKm = 0.0
    private var lastOdometerKm: Double? = null
    private var lastOdometerUpdatedAtMs: Long = 0L

    fun reset(
        startOdometerKm: Double? = null,
        startOdometerUpdatedAtMs: Long = 0L,
        initialDistanceKm: Double = 0.0
    ) {
        val initial = initialDistanceKm.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        distanceKm = initial
        speedIntegratedDistanceKm = initial
        val validOdometer = startOdometerKm?.takeIf { it.isFinite() && it >= 0.0 }
        odometerBaseKm = validOdometer
        odometerDistanceOffsetKm = initial
        lastOdometerKm = validOdometer
        lastOdometerUpdatedAtMs = if (validOdometer != null && startOdometerUpdatedAtMs > 0L) {
            startOdometerUpdatedAtMs
        } else {
            0L
        }
    }

    fun update(
        speed: SignalValue<Int>,
        speedSource: SpeedSource,
        odometer: SignalValue<Double>,
        elapsedSeconds: Double,
        nowMs: Long
    ): Double {
        val dtSeconds = elapsedSeconds.takeIf { it.isFinite() }?.coerceIn(0.0, 2.0) ?: 0.0
        val odometerIsFresh = isFreshOdometer(odometer, nowMs)

        if (odometerIsFresh) {
            acceptOdometer(odometer.value!!, odometer.updatedAtMs)
        } else {
            val speedAgeLimit = if (speedSource == SpeedSource.GPS) maxGpsSpeedAgeMs else maxCanSpeedAgeMs
            if (dtSeconds > 0.0 &&
                speedSource != SpeedSource.NONE &&
                speed.value != null &&
                speed.status == SignalStatus.LIVE &&
                speed.updatedAtMs > 0L &&
                nowMs >= speed.updatedAtMs &&
                nowMs - speed.updatedAtMs <= speedAgeLimit &&
                speed.value in 0..300
            ) {
                speedIntegratedDistanceKm += speed.value * dtSeconds / 3600.0
                distanceKm = max(distanceKm, speedIntegratedDistanceKm)
            }
        }

        return distanceKm
    }

    private fun acceptOdometer(currentKm: Double, updatedAtMs: Long) {
        if (!currentKm.isFinite() || currentKm < 0.0) return
        if (lastOdometerUpdatedAtMs > 0L && updatedAtMs <= lastOdometerUpdatedAtMs) return

        val previousKm = lastOdometerKm
        val previousAtMs = lastOdometerUpdatedAtMs
        if (previousKm == null || previousAtMs <= 0L) {
            // Odometer became available after the trip started or after process restoration.
            // Anchor it at the already accumulated distance instead of adding the whole gap.
            odometerBaseKm = currentKm
            odometerDistanceOffsetKm = distanceKm
            lastOdometerKm = currentKm
            lastOdometerUpdatedAtMs = updatedAtMs
            speedIntegratedDistanceKm = max(speedIntegratedDistanceKm, distanceKm)
            return
        }

        val elapsedMs = updatedAtMs - previousAtMs
        val deltaKm = currentKm - previousKm
        val plausibleMaxKm = maxPlausibleOdometerSpeedKmh * (elapsedMs / 3_600_000.0) +
            odometerJumpAllowanceKm

        if (deltaKm < -0.002 || deltaKm > plausibleMaxKm) {
            // Odometer reset, wrap, corrupted sample, or implausible jump: rebase without
            // decreasing the trip distance or counting the discontinuity.
            odometerBaseKm = currentKm
            odometerDistanceOffsetKm = distanceKm
        } else if (deltaKm >= 0.0) {
            val baseKm = odometerBaseKm ?: previousKm
            val odoDistance = odometerDistanceOffsetKm + (currentKm - baseKm).coerceAtLeast(0.0)
            distanceKm = max(distanceKm, odoDistance)
        }

        lastOdometerKm = currentKm
        lastOdometerUpdatedAtMs = updatedAtMs
        // Keep the fallback accumulator on the same trip-distance baseline so a later odometer
        // dropout adds distance from the last accepted total instead of starting again at zero.
        speedIntegratedDistanceKm = max(speedIntegratedDistanceKm, distanceKm)
    }

    private fun isFreshOdometer(signal: SignalValue<Double>, nowMs: Long): Boolean {
        return signal.value != null &&
            signal.value.isFinite() &&
            signal.value >= 0.0 &&
            signal.status == SignalStatus.LIVE &&
            signal.updatedAtMs > 0L &&
            nowMs >= signal.updatedAtMs &&
            nowMs - signal.updatedAtMs <= maxOdometerAgeMs
    }

    companion object {
        fun isFreshSpeed(speed: SignalValue<Int>, source: SpeedSource, nowMs: Long): Boolean {
            val maxAgeMs = if (source == SpeedSource.GPS) {
                GpsFreshnessPolicy.MAX_AGE_MS
            } else {
                5_000L
            }
            return source != SpeedSource.NONE &&
                speed.value != null &&
                speed.status == SignalStatus.LIVE &&
                speed.updatedAtMs > 0L &&
                nowMs >= speed.updatedAtMs &&
                nowMs - speed.updatedAtMs <= maxAgeMs
        }
    }
}
