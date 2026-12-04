package com.example.data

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
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    fun evaluate(
        item: MaintenanceEntity,
        currentOdoKm: Double?,
        nowMs: Long = System.currentTimeMillis()
    ): MaintenanceScheduleStatus {
        val kmRemaining = if (
            item.intervalKm != null &&
            item.intervalKm > 0 &&
            item.lastServiceOdoKm != null &&
            currentOdoKm != null
        ) {
            (item.lastServiceOdoKm + item.intervalKm - currentOdoKm).toInt()
        } else {
            null
        }

        val daysRemaining = if (
            item.intervalDays != null &&
            item.intervalDays > 0 &&
            item.lastServiceDateMs != null
        ) {
            val remainingMs = item.lastServiceDateMs + item.intervalDays.toLong() * DAY_MS - nowMs
            if (remainingMs >= 0L) {
                kotlin.math.ceil(remainingMs.toDouble() / DAY_MS).toInt()
            } else {
                kotlin.math.floor(remainingMs.toDouble() / DAY_MS).toInt()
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
