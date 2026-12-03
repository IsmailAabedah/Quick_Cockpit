package com.example

import com.example.model.GpsFreshnessPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsFreshnessPolicyTest {

    @Test
    fun `a GPS fix remains live for four seconds and expires immediately afterwards`() {
        val timestamp = 10_000L
        assertTrue(GpsFreshnessPolicy.isFresh(timestamp, 10_000L))
        assertTrue(GpsFreshnessPolicy.isFresh(timestamp, 14_000L))
        assertFalse(GpsFreshnessPolicy.isFresh(timestamp, 14_001L))
        assertFalse(GpsFreshnessPolicy.isFresh(0L, 10_000L))
        assertFalse(GpsFreshnessPolicy.isFresh(10_001L, 10_000L))
    }

    @Test
    fun `GPS position is allowed a longer freshness window than dynamic speed signals`() {
        val timestamp = 10_000L
        assertTrue(GpsFreshnessPolicy.isFresh(timestamp, 25_000L, GpsFreshnessPolicy.LOCATION_MAX_AGE_MS))
        assertFalse(GpsFreshnessPolicy.isFresh(timestamp, 25_001L, GpsFreshnessPolicy.LOCATION_MAX_AGE_MS))
        assertFalse(GpsFreshnessPolicy.isFresh(timestamp, 14_001L))
    }

    @Test
    fun `monotonic location timestamp is converted without making cached fixes look new`() {
        assertEquals(
            18_000L,
            GpsFreshnessPolicy.toWallClockTimestampMs(
                elapsedRealtimeNanos = 98_000_000_000L,
                locationTimeMs = 1L,
                nowWallClockMs = 20_000L,
                nowElapsedRealtimeMs = 100_000L,
                maxAgeMs = GpsFreshnessPolicy.LOCATION_MAX_AGE_MS
            )
        )
        assertEquals(
            null,
            GpsFreshnessPolicy.toWallClockTimestampMs(
                elapsedRealtimeNanos = 95_000_000_000L,
                locationTimeMs = 19_999L,
                nowWallClockMs = 20_000L,
                nowElapsedRealtimeMs = 100_000L
            )
        )
    }

    @Test
    fun `position timestamp conversion accepts a fix older than dynamic signal freshness`() {
        val accepted = GpsFreshnessPolicy.toWallClockTimestampMs(
            elapsedRealtimeNanos = 92_000_000_000L,
            locationTimeMs = 1L,
            nowWallClockMs = 20_000L,
            nowElapsedRealtimeMs = 100_000L,
            maxAgeMs = GpsFreshnessPolicy.LOCATION_MAX_AGE_MS
        )
        val rejectedForMotion = GpsFreshnessPolicy.toWallClockTimestampMs(
            elapsedRealtimeNanos = 92_000_000_000L,
            locationTimeMs = 1L,
            nowWallClockMs = 20_000L,
            nowElapsedRealtimeMs = 100_000L
        )
        assertEquals(12_000L, accepted)
        assertEquals(null, rejectedForMotion)
    }

    @Test
    fun `wall clock fallback accepts only a recent and non-future location time`() {
        assertEquals(
            16_000L,
            GpsFreshnessPolicy.toWallClockTimestampMs(
                elapsedRealtimeNanos = 0L,
                locationTimeMs = 16_000L,
                nowWallClockMs = 20_000L,
                nowElapsedRealtimeMs = 100_000L
            )
        )
        assertEquals(
            null,
            GpsFreshnessPolicy.toWallClockTimestampMs(
                elapsedRealtimeNanos = 0L,
                locationTimeMs = 15_999L,
                nowWallClockMs = 20_000L,
                nowElapsedRealtimeMs = 100_000L
            )
        )
    }
}
