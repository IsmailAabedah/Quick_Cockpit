package com.example

import com.example.data.TripDistanceCalculator
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.SpeedSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripDistanceCalculatorTest {

    private fun speed(
        value: Int,
        timestamp: Long,
        status: SignalStatus = SignalStatus.LIVE,
        source: String = "CAN"
    ) = SignalValue(value, status, timestamp, source)

    private fun odo(
        value: Double,
        timestamp: Long,
        status: SignalStatus = SignalStatus.LIVE
    ) = SignalValue(value, status, timestamp, "ICM1219")

    @Test
    fun `fresh odometer is primary and counts small real increments`() {
        val calculator = TripDistanceCalculator()
        calculator.reset(startOdometerKm = 100.000, startOdometerUpdatedAtMs = 1_000L)

        val first = calculator.update(
            speed(100, 2_000L), SpeedSource.CAN,
            odo(100.001, 2_000L), elapsedSeconds = 1.0, nowMs = 2_000L
        )
        val second = calculator.update(
            speed(100, 3_000L), SpeedSource.CAN,
            odo(100.002, 3_000L), elapsedSeconds = 1.0, nowMs = 3_000L
        )

        assertEquals(0.001, first, 0.000001)
        assertEquals(0.002, second, 0.000001)
    }

    @Test
    fun `speed fallback continues from the last odometer distance after odometer dropout`() {
        val calculator = TripDistanceCalculator()
        calculator.reset(startOdometerKm = 100.0, startOdometerUpdatedAtMs = 1_000L)

        val odometerDistance = calculator.update(
            speed(36, 2_000L), SpeedSource.CAN,
            odo(100.100, 2_000L), elapsedSeconds = 1.0, nowMs = 2_000L
        )
        val afterDropout = calculator.update(
            speed(36, 8_000L), SpeedSource.CAN,
            odo(100.100, 2_000L, SignalStatus.STALE),
            elapsedSeconds = 1.0,
            nowMs = 8_000L
        )

        assertEquals(0.100, odometerDistance, 0.000001)
        assertEquals(0.110, afterDropout, 0.000001)
    }

    @Test
    fun `speed integration stops when speed becomes stale`() {
        val calculator = TripDistanceCalculator()
        calculator.reset()

        val first = calculator.update(
            speed(36, 1_000L), SpeedSource.CAN,
            SignalValue(), elapsedSeconds = 1.0, nowMs = 1_000L
        )
        val second = calculator.update(
            speed(36, 2_000L), SpeedSource.CAN,
            SignalValue(), elapsedSeconds = 1.0, nowMs = 2_000L
        )
        val stale = calculator.update(
            speed(36, 2_000L, SignalStatus.STALE), SpeedSource.CAN,
            SignalValue(), elapsedSeconds = 1.0, nowMs = 8_000L
        )

        assertEquals(0.01, first, 0.000001)
        assertEquals(0.02, second, 0.000001)
        assertEquals(second, stale, 0.000001)
    }

    @Test
    fun `GPS speed older than four seconds is not integrated`() {
        val calculator = TripDistanceCalculator()
        calculator.reset()

        val distance = calculator.update(
            speed(80, 1_000L, source = "GPS"), SpeedSource.GPS,
            SignalValue(), elapsedSeconds = 1.0, nowMs = 5_001L
        )

        assertEquals(0.0, distance, 0.000001)
    }

    @Test
    fun `odometer recovery anchors to fallback distance before counting new increments`() {
        val calculator = TripDistanceCalculator()
        calculator.reset()

        val fallback = calculator.update(
            speed(36, 1_000L), SpeedSource.CAN,
            SignalValue(), elapsedSeconds = 1.0, nowMs = 1_000L
        )
        val firstOdo = calculator.update(
            speed(36, 2_000L), SpeedSource.CAN,
            odo(500.000, 2_000L), elapsedSeconds = 1.0, nowMs = 2_000L
        )
        val nextOdo = calculator.update(
            speed(36, 3_000L), SpeedSource.CAN,
            odo(500.001, 3_000L), elapsedSeconds = 1.0, nowMs = 3_000L
        )

        assertEquals(0.01, fallback, 0.000001)
        assertEquals(0.01, firstOdo, 0.000001)
        assertEquals(0.011, nextOdo, 0.000001)
    }

    @Test
    fun `odometer rollback or implausible jump rebases without reducing or inflating distance`() {
        val calculator = TripDistanceCalculator()
        calculator.reset(startOdometerKm = 200.0, startOdometerUpdatedAtMs = 1_000L)

        val rollback = calculator.update(
            speed(0, 2_000L), SpeedSource.CAN,
            odo(199.0, 2_000L), elapsedSeconds = 1.0, nowMs = 2_000L
        )
        val afterRollback = calculator.update(
            speed(0, 3_000L), SpeedSource.CAN,
            odo(199.001, 3_000L), elapsedSeconds = 1.0, nowMs = 3_000L
        )
        val jump = calculator.update(
            speed(0, 4_000L), SpeedSource.CAN,
            odo(900.0, 4_000L), elapsedSeconds = 1.0, nowMs = 4_000L
        )

        assertEquals(0.0, rollback, 0.000001)
        assertEquals(0.001, afterRollback, 0.000001)
        assertEquals(afterRollback, jump, 0.000001)
        assertTrue(calculator.distanceKm >= afterRollback)
    }

    @Test
    fun `restored active trip preserves stored distance and rebases on first live odometer sample`() {
        val calculator = TripDistanceCalculator()
        calculator.reset(startOdometerKm = 35179.2, initialDistanceKm = 4.75)

        val resumed = calculator.update(
            speed(0, 10_000L), SpeedSource.CAN,
            odo(35180.0, 10_000L), elapsedSeconds = 1.0, nowMs = 10_000L
        )
        val next = calculator.update(
            speed(0, 11_000L), SpeedSource.CAN,
            odo(35180.001, 11_000L), elapsedSeconds = 1.0, nowMs = 11_000L
        )

        assertEquals(4.75, resumed, 0.000001)
        assertEquals(4.751, next, 0.000001)
    }
}
