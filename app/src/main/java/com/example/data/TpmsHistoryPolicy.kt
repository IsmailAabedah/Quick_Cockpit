package com.example.data

import kotlin.math.abs

/**
 * Controls history sampling so the log stays small while preserving meaningful pressure changes.
 * A normal sample is recorded every 15 minutes; a meaningful pressure change may be recorded
 * after a 2-minute guard interval.
 */
object TpmsHistoryPolicy {
    const val MIN_SAMPLE_INTERVAL_MS = 15 * 60 * 1000L
    const val CHANGE_SAMPLE_INTERVAL_MS = 2 * 60 * 1000L
    const val SIGNIFICANT_PRESSURE_CHANGE_BAR = 0.08

    fun shouldRecord(last: TpmsHistoryEntity?, next: TpmsHistoryEntity): Boolean {
        if (last == null) return true

        val elapsed = next.recordedAtMs - last.recordedAtMs
        if (elapsed <= 0L) return false
        if (elapsed >= MIN_SAMPLE_INTERVAL_MS) return true
        if (elapsed < CHANGE_SAMPLE_INTERVAL_MS) return false

        return listOf(
            last.flPressureBar to next.flPressureBar,
            last.frPressureBar to next.frPressureBar,
            last.rlPressureBar to next.rlPressureBar,
            last.rrPressureBar to next.rrPressureBar
        ).any { (before, after) ->
            before != null && after != null &&
                abs(after - before) >= SIGNIFICANT_PRESSURE_CHANGE_BAR
        }
    }
}
