package com.example

import com.example.model.SignalStatus
import com.example.model.SpeedSource
import com.example.vehicle.VehicleStateEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GpsSpeedEvaluatorTest {

    @Test
    fun `stale GPS speed cannot replace a fresh zero CAN speed`() {
        val evaluator = VehicleStateEvaluator()
        val (speed, source) = evaluator.evaluateSpeed(
            canSpeedKmh = 0,
            canUpdatedAtMs = 10_000L,
            gpsSpeedKmh = 65,
            nowMs = 10_000L,
            gpsSpeedUpdatedAtMs = 5_999L
        )

        assertEquals(0, speed)
        assertEquals(SpeedSource.CAN, source)
    }

    @Test
    fun `stale GPS speed is rejected when CAN speed is unavailable`() {
        val evaluator = VehicleStateEvaluator()
        val (speed, source) = evaluator.evaluateSpeed(
            canSpeedKmh = null,
            canUpdatedAtMs = 0L,
            gpsSpeedKmh = 65,
            nowMs = 10_000L,
            gpsSpeedUpdatedAtMs = 5_999L
        )

        assertNull(speed)
        assertEquals(SpeedSource.NONE, source)
    }

    @Test
    fun `fresh GPS speed is used when CAN speed is stale and source remains GPS`() {
        val evaluator = VehicleStateEvaluator()
        val (speed, source) = evaluator.evaluateSpeed(
            canSpeedKmh = null,
            canUpdatedAtMs = 0L,
            gpsSpeedKmh = 65,
            nowMs = 10_000L,
            gpsSpeedUpdatedAtMs = 6_001L
        )

        assertEquals(65, speed)
        assertEquals(SpeedSource.GPS, source)
        assertEquals(SignalStatus.LIVE, evaluator.evaluateGpsFreshness(6_001L, 10_000L))
    }

    @Test
    fun `GPS fallback expires after four seconds and rejects future fixes`() {
        val evaluator = VehicleStateEvaluator()
        assertEquals(SignalStatus.LIVE, evaluator.evaluateGpsFreshness(6_000L, 10_000L))
        assertEquals(SignalStatus.STALE, evaluator.evaluateGpsFreshness(5_999L, 10_000L))
        assertEquals(SignalStatus.UNKNOWN, evaluator.evaluateGpsFreshness(10_001L, 10_000L))
    }
}
