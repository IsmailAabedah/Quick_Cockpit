package com.example

import com.example.data.isZeroToHundredReady
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.SpeedSource
import com.example.model.VehicleState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZeroToHundredReadinessTest {
    @Test
    fun `fresh zero CAN speed enables preparation`() {
        val state = VehicleState(
            speedKmh = SignalValue(value = 0, status = SignalStatus.LIVE, updatedAtMs = 10_000L),
            speedSource = SpeedSource.CAN
        )
        assertTrue(isZeroToHundredReady(state, 10_500L))
    }

    @Test
    fun `stale zero CAN speed cannot enable preparation`() {
        val state = VehicleState(
            speedKmh = SignalValue(value = 0, status = SignalStatus.STALE, updatedAtMs = 10_000L),
            speedSource = SpeedSource.CAN
        )
        assertFalse(isZeroToHundredReady(state, 10_500L))
    }

    @Test
    fun `moving CAN speed cannot enable preparation`() {
        val state = VehicleState(
            speedKmh = SignalValue(value = 1, status = SignalStatus.LIVE, updatedAtMs = 10_000L),
            speedSource = SpeedSource.CAN
        )
        assertFalse(isZeroToHundredReady(state, 10_500L))
    }

    @Test
    fun `small stationary GPS drift is tolerated`() {
        val state = VehicleState(
            speedKmh = SignalValue(value = 2, status = SignalStatus.LIVE, updatedAtMs = 10_000L),
            speedSource = SpeedSource.GPS
        )
        assertTrue(isZeroToHundredReady(state, 10_500L))
    }

    @Test
    fun `stale or unavailable speed cannot enable preparation`() {
        val stale = VehicleState(
            speedKmh = SignalValue(value = 0, status = SignalStatus.LIVE, updatedAtMs = 1_000L),
            speedSource = SpeedSource.CAN
        )
        val unavailable = VehicleState(
            speedKmh = SignalValue(value = 0, status = SignalStatus.UNAVAILABLE, updatedAtMs = 10_000L),
            speedSource = SpeedSource.CAN
        )
        assertFalse(isZeroToHundredReady(stale, 10_000L))
        assertFalse(isZeroToHundredReady(unavailable, 10_500L))
    }

    @Test
    fun `unknown speed source cannot enable preparation`() {
        val state = VehicleState(
            speedKmh = SignalValue(value = 0, status = SignalStatus.LIVE, updatedAtMs = 10_000L),
            speedSource = SpeedSource.NONE
        )
        assertFalse(isZeroToHundredReady(state, 10_500L))
    }
}
