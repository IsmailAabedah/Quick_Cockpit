package com.example

import com.example.data.calculateTripAverageSpeedKmh
import com.example.data.calculateTripElapsedSeconds
import org.junit.Assert.assertEquals
import org.junit.Test

class TripAverageSpeedCalculatorTest {

    @Test
    fun `final trip duration includes elapsed time missed by stale ignition updates`() {
        val elapsed = calculateTripElapsedSeconds(
            ignitionElapsedSec = 900L,
            tripStartTimeMs = 1_000L,
            nowMs = 1_801_000L
        )

        assertEquals(1_800L, elapsed)
    }

    @Test
    fun `recorded ignition time remains a lower bound for trip duration`() {
        val elapsed = calculateTripElapsedSeconds(
            ignitionElapsedSec = 3_600L,
            tripStartTimeMs = 1_000L,
            nowMs = 1_801_000L
        )

        assertEquals(3_600L, elapsed)
    }

    @Test
    fun `average speed uses elapsed trip time when ignition counter lags`() {
        val average = calculateTripAverageSpeedKmh(
            distanceKm = 30.0,
            ignitionElapsedSec = 900L,
            tripStartTimeMs = 1_000L,
            nowMs = 1_801_000L
        )

        assertEquals(60.0, average, 0.001)
    }

    @Test
    fun `average speed keeps ignition elapsed as a lower bound`() {
        val average = calculateTripAverageSpeedKmh(
            distanceKm = 20.0,
            ignitionElapsedSec = 3_600L,
            tripStartTimeMs = 1_000L,
            nowMs = 1_801_000L
        )

        assertEquals(20.0, average, 0.001)
    }

    @Test
    fun `average speed is zero when no elapsed time is available`() {
        val average = calculateTripAverageSpeedKmh(
            distanceKm = 12.0,
            ignitionElapsedSec = 0L,
            tripStartTimeMs = 0L,
            nowMs = 5_000L
        )

        assertEquals(0.0, average, 0.0)
    }

    @Test
    fun `average speed rejects invalid or negative distance`() {
        assertEquals(
            0.0,
            calculateTripAverageSpeedKmh(Double.NaN, 3_600L, 1_000L, 3_601_000L),
            0.0
        )
        assertEquals(
            0.0,
            calculateTripAverageSpeedKmh(-1.0, 3_600L, 1_000L, 3_601_000L),
            0.0
        )
    }
}
