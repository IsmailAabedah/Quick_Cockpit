package com.example.data

import java.util.Calendar

internal enum class FuelOdometerOrderIssue {
    LOWER_THAN_PREVIOUS_ENTRY,
    HIGHER_THAN_NEXT_ENTRY
}

/**
 * Date-only fuel entry policy.
 *
 * The date picker changes the local calendar date while keeping the current time-of-day so
 * timestamp-based history/analytics retain their existing ordering semantics. The fuel UI
 * presents the date only because the user does not enter a refill time.
 */
internal object FuelLogEntryPolicy {

    fun withSelectedLocalDate(
        timestampMs: Long,
        year: Int,
        monthZeroBased: Int,
        dayOfMonth: Int
    ): Long {
        val calendar = Calendar.getInstance().apply { timeInMillis = timestampMs }
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val second = calendar.get(Calendar.SECOND)

        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.set(Calendar.YEAR, year)
        calendar.set(Calendar.MONTH, monthZeroBased)
        calendar.set(Calendar.DAY_OF_MONTH, dayOfMonth)
        calendar.set(Calendar.HOUR_OF_DAY, hour)
        calendar.set(Calendar.MINUTE, minute)
        calendar.set(Calendar.SECOND, second)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    /**
     * Backdated refills are checked against their chronological neighbours, not simply the
     * newest row. This lets an older refill be inserted when its odometer belongs between
     * the preceding and following readings.
     */
    fun odometerOrderIssue(
        logs: List<FuelLogEntity>,
        timestampMs: Long,
        odometerKm: Double,
        toleranceKm: Double = 0.5
    ): FuelOdometerOrderIssue? {
        if (!odometerKm.isFinite() || !toleranceKm.isFinite() || toleranceKm < 0.0) return null

        val chronological = logs
            .filter { it.timestampMs > 0L && it.odometerKm.isFinite() && it.odometerKm >= 0.0 }
            .sortedWith(compareBy<FuelLogEntity> { it.timestampMs }.thenBy { it.id })
        val previous = chronological.lastOrNull { it.timestampMs <= timestampMs }
        if (previous != null && odometerKm + toleranceKm < previous.odometerKm) {
            return FuelOdometerOrderIssue.LOWER_THAN_PREVIOUS_ENTRY
        }

        val next = chronological.firstOrNull { it.timestampMs > timestampMs }
        if (next != null && odometerKm - toleranceKm > next.odometerKm) {
            return FuelOdometerOrderIssue.HIGHER_THAN_NEXT_ENTRY
        }
        return null
    }
}
