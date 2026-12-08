package com.example.data

import com.example.model.LauncherSettings
import com.example.model.OdometerPreference
import com.example.model.SignalStatus
import com.example.model.VehicleState
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Evaluates the owner's configured service intervals without assuming factory intervals.
 * A service is considered due soon within 500 km or 30 calendar days.
 */
data class MaintenanceScheduleStatus(
    val kmRemaining: Int?,
    val daysRemaining: Int?,
    val isOverdue: Boolean,
    val isDueSoon: Boolean,
    val hasKnownSchedule: Boolean
)

object MaintenanceSchedulePolicy {
    const val DUE_SOON_KM = 500
    const val DUE_SOON_DAYS = 30
    const val ODOMETER_MAX_AGE_MS = 5_000L
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    /**
     * Uses the exact odometer preference selected by the owner and rejects stale readings.
     */
    fun resolveCurrentOdometerKm(
        vehicle: VehicleState,
        settings: LauncherSettings,
        nowMs: Long = System.currentTimeMillis()
    ): Double? {
        val signal = when (settings.odometerPreference) {
            OdometerPreference.BCM_ONLY -> vehicle.odometerBcmKm
            OdometerPreference.ICM_ONLY -> vehicle.odometerIcmKm
            OdometerPreference.AUTO_ICM_FIRST ->
                if (isFreshOdometer(vehicle.odometerIcmKm, nowMs)) {
                    vehicle.odometerIcmKm
                } else {
                    vehicle.odometerBcmKm
                }
        }
        if (!isFreshOdometer(signal, nowMs)) return null
        return signal.value?.takeIf { it.isFinite() && it >= 0.0 }
    }

    private fun isFreshOdometer(
        signal: com.example.model.SignalValue<Double>,
        nowMs: Long
    ): Boolean {
        val value = signal.value ?: return false
        val age = nowMs - signal.updatedAtMs
        return signal.status == SignalStatus.LIVE &&
            value.isFinite() &&
            value >= 0.0 &&
            signal.updatedAtMs > 0L &&
            age >= 0L &&
            age <= ODOMETER_MAX_AGE_MS
    }

    fun evaluate(
        item: MaintenanceEntity,
        currentOdoKm: Double?,
        nowMs: Long = System.currentTimeMillis()
    ): MaintenanceScheduleStatus {
        val kmRemaining = if (
            item.intervalKm != null &&
            item.intervalKm > 0 &&
            item.lastServiceOdoKm != null &&
            currentOdoKm != null &&
            currentOdoKm.isFinite() &&
            currentOdoKm >= 0.0
        ) {
            (item.lastServiceOdoKm + item.intervalKm - currentOdoKm).toInt()
        } else {
            null
        }

        val daysRemaining = if (
            item.intervalDays != null &&
            item.intervalDays > 0 &&
            item.lastServiceDateMs != null &&
            item.lastServiceDateMs > 0L
        ) {
            val remainingMs = item.lastServiceDateMs + item.intervalDays.toLong() * DAY_MS - nowMs
            if (remainingMs >= 0L) {
                ceil(remainingMs.toDouble() / DAY_MS).toInt()
            } else {
                floor(remainingMs.toDouble() / DAY_MS).toInt()
            }
        } else {
            null
        }

        val overdue = (kmRemaining != null && kmRemaining <= 0) ||
            (daysRemaining != null && daysRemaining <= 0)
        val dueSoon = overdue ||
            (kmRemaining != null && kmRemaining <= DUE_SOON_KM) ||
            (daysRemaining != null && daysRemaining <= DUE_SOON_DAYS)

        return MaintenanceScheduleStatus(
            kmRemaining = kmRemaining,
            daysRemaining = daysRemaining,
            isOverdue = overdue,
            isDueSoon = dueSoon,
            hasKnownSchedule = kmRemaining != null || daysRemaining != null
        )
    }
}
