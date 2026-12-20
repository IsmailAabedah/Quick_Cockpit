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
    val hasKnownSchedule: Boolean,
    val hasConfiguredSchedule: Boolean = false,
    val awaitingServiceRecord: Boolean = false,
    val awaitingServiceDate: Boolean = false,
    val awaitingServiceOdometer: Boolean = false,
    val awaitingCurrentOdometer: Boolean = false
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
        val intervalKm = item.intervalKm?.takeIf { it > 0 }
        val intervalDays = item.intervalDays?.takeIf { it > 0 }
        val hasConfiguredSchedule = intervalKm != null || intervalDays != null
        val serviceOdometerKm = item.lastServiceOdoKm?.takeIf { it.isFinite() && it >= 0.0 }
        val serviceDateMs = item.lastServiceDateMs?.takeIf { it > 0L }
        val currentOdometerKm = currentOdoKm?.takeIf { it.isFinite() && it >= 0.0 }

        // Configured intervals are not evidence that a service has taken place.
        // Keep missing baselines explicit so the UI does not label a saved interval "Not set".
        val awaitingServiceRecord = hasConfiguredSchedule &&
            serviceDateMs == null && serviceOdometerKm == null
        val awaitingServiceDate = intervalDays != null &&
            serviceDateMs == null && serviceOdometerKm != null
        val awaitingServiceOdometer = intervalKm != null &&
            serviceDateMs != null && serviceOdometerKm == null
        val awaitingCurrentOdometer = intervalKm != null &&
            serviceOdometerKm != null && currentOdometerKm == null

        val kmRemaining = if (
            intervalKm != null &&
            serviceOdometerKm != null &&
            currentOdometerKm != null
        ) {
            (serviceOdometerKm + intervalKm - currentOdometerKm).toInt()
        } else {
            null
        }

        val daysRemaining = if (
            intervalDays != null &&
            serviceDateMs != null
        ) {
            val remainingMs = serviceDateMs + intervalDays.toLong() * DAY_MS - nowMs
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
            hasKnownSchedule = kmRemaining != null || daysRemaining != null,
            hasConfiguredSchedule = hasConfiguredSchedule,
            awaitingServiceRecord = awaitingServiceRecord,
            awaitingServiceDate = awaitingServiceDate,
            awaitingServiceOdometer = awaitingServiceOdometer,
            awaitingCurrentOdometer = awaitingCurrentOdometer
        )
    }
}
