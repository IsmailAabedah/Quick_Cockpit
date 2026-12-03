package com.example

import com.example.data.calculateAverageSpeedKmh
import org.junit.Assert.assertEquals
import org.junit.Test

class TripAverageSpeedCalculatorTest {

    @Test
    fun `average speed is total distance divided by ignition-on time`() {
        val average = calculateAverageSpeedKmh(
            distanceKm = 36.0,
            ignitionElapsedSec = 1_800L
        )

        assertEquals(72.0, average, 0.001)
    }

    @Test
    fun `average speed includes stationary time while ignition remains on`() {
        val average = calculateAverageSpeedKmh(
            distanceKm = 15.0,
            ignitionElapsedSec = 3_600L
        )

        assertEquals(15.0, average, 0.001)
    }

    @Test
    fun `average speed is zero when elapsed ignition time is zero`() {
        assertEquals(0.0, calculateAverageSpeedKmh(12.0, 0L), 0.0)
    }

    @Test
    fun `average speed rejects invalid or negative distance`() {
        assertEquals(0.0, calculateAverageSpeedKmh(Double.NaN, 3_600L), 0.0)
        assertEquals(0.0, calculateAverageSpeedKmh(-1.0, 3_600L), 0.0)
    }
}
