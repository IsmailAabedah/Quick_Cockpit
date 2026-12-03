package com.example.model

/**
 * GPS fixes are treated as live only for a short, explicit window. Timestamps are epoch millis
 * so they can be compared with SignalValue.updatedAtMs and persisted/debugged consistently.
 */
object GpsFreshnessPolicy {
    const val MAX_AGE_MS: Long = 4_000L
    const val LOCATION_MAX_AGE_MS: Long = 15_000L

    fun isFresh(updatedAtMs: Long, nowMs: Long, maxAgeMs: Long = MAX_AGE_MS): Boolean {
        if (updatedAtMs <= 0L || maxAgeMs < 0L || nowMs < updatedAtMs) return false
        return nowMs - updatedAtMs <= maxAgeMs
    }

    /**
     * Convert Android's monotonic Location timestamp to wall-clock millis, rejecting cached fixes
     * that are already outside the live window. Fall back to Location.time only when the
     * monotonic timestamp is unavailable.
     */
    fun toWallClockTimestampMs(
        elapsedRealtimeNanos: Long,
        locationTimeMs: Long,
        nowWallClockMs: Long,
        nowElapsedRealtimeMs: Long,
        maxAgeMs: Long = MAX_AGE_MS
    ): Long? {
        if (elapsedRealtimeNanos > 0L) {
            val fixElapsedMs = elapsedRealtimeNanos / 1_000_000L
            if (nowElapsedRealtimeMs < fixElapsedMs) return null
            val ageMs = nowElapsedRealtimeMs - fixElapsedMs
            if (ageMs > maxAgeMs) return null
            return nowWallClockMs - ageMs
        }
        if (locationTimeMs <= 0L || nowWallClockMs < locationTimeMs) return null
        return locationTimeMs.takeIf { nowWallClockMs - it <= maxAgeMs }
    }
}
