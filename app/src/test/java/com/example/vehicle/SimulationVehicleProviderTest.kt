package com.example.vehicle

import com.example.model.SignalStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Test

class SimulationVehicleProviderTest {

    @Test
    fun heartbeatRefreshesAllLiveSignalsUsedByVehicleAlerts() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val original = SimulationVehicleProvider(scope).state.value
            val refreshedAt = original.lastCanUpdateMs + 20_000L

            val refreshed = refreshLiveSimulationTimestamps(original, refreshedAt)

            assertEquals(refreshedAt, refreshed.driverSeatbelt.updatedAtMs)
            assertEquals(refreshedAt, refreshed.gear.updatedAtMs)
            assertEquals(refreshedAt, refreshed.speedKmh.updatedAtMs)
            assertEquals(refreshedAt, refreshed.powerMode.updatedAtMs)
            assertEquals(refreshedAt, refreshed.doors.updatedAtMs)
            assertEquals(refreshedAt, refreshed.lights.updatedAtMs)
            assertEquals(refreshedAt, refreshed.tpms.updatedAtMs)
            assertEquals(refreshedAt, refreshed.tpms.fl.updatedAtMs)
            assertEquals(refreshedAt, refreshed.pepsCandidates.updatedAtMs)
            assertEquals(refreshedAt, refreshed.lastCanUpdateMs)
        } finally {
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        }
    }

    @Test
    fun heartbeatDoesNotRefreshStaleOrUnknownSignals() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val original = SimulationVehicleProvider(scope).state.value
            val oldTimestamp = 100L
            val refreshedAt = original.lastCanUpdateMs + 20_000L
            val degraded = original.copy(
                driverSeatbelt = original.driverSeatbelt.copy(status = SignalStatus.STALE, updatedAtMs = oldTimestamp),
                gear = original.gear.copy(status = SignalStatus.UNKNOWN, updatedAtMs = oldTimestamp),
                doors = original.doors.copy(status = SignalStatus.STALE, updatedAtMs = oldTimestamp)
            )

            val refreshed = refreshLiveSimulationTimestamps(degraded, refreshedAt)

            assertEquals(oldTimestamp, refreshed.driverSeatbelt.updatedAtMs)
            assertEquals(oldTimestamp, refreshed.gear.updatedAtMs)
            assertEquals(oldTimestamp, refreshed.doors.updatedAtMs)
            assertEquals(refreshedAt, refreshed.speedKmh.updatedAtMs)
        } finally {
            scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        }
    }
}
