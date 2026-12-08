package com.example.vehicle

import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.EngineRunningState
import com.example.model.PepsCandidateSnapshot
import com.example.model.SignalStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExperimentalRemoteKeyDetectorTest {

    @Test
    fun `alert requires a completed fresh door cycle and sustained PEPS anomaly`() {
        val detector = ExperimentalRemoteKeyDetector()

        assertFalse(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(10_000L, DoorOpenState.OPEN), peps(10_000L), 10_000L) {})
        assertFalse(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(11_000L), peps(11_000L), 11_000L) {})
        assertFalse(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(12_000L), peps(12_000L, true), 12_000L) {})
        assertTrue(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(20_000L), peps(20_000L, true), 20_000L) {})
    }

    @Test
    fun `stale PEPS data cannot start or continue an alert timer`() {
        val detector = ExperimentalRemoteKeyDetector()

        detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(10_000L, DoorOpenState.OPEN), peps(10_000L), 10_000L) {}
        detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(11_000L), peps(11_000L), 11_000L) {}

        assertFalse(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(17_000L), peps(11_000L, true), 17_000L) {})
        assertFalse(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(18_000L), peps(18_000L, true), 18_000L) {})
        assertTrue(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(26_000L), peps(26_000L, true), 26_000L) {})
    }

    @Test
    fun `completed door cycle expires and must not be reused`() {
        val detector = ExperimentalRemoteKeyDetector()

        detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(10_000L, DoorOpenState.OPEN), peps(10_000L), 10_000L) {}
        detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(11_000L), peps(11_000L), 11_000L) {}
        assertFalse(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(71_001L), peps(71_001L, true), 71_001L) {})

        detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(72_000L, DoorOpenState.OPEN), peps(72_000L), 72_000L) {}
        detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(73_000L), peps(73_000L), 73_000L) {}
        detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(73_000L), peps(73_000L, true), 73_000L) {}
        assertTrue(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(81_000L), peps(81_000L, true), 81_000L) {})
    }

    @Test
    fun `stale door data clears the pending door cycle`() {
        val detector = ExperimentalRemoteKeyDetector()

        detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(10_000L, DoorOpenState.OPEN), peps(10_000L), 10_000L) {}
        assertFalse(
            detector.evaluate(
                true, 8, EngineRunningState.RUNNING,
                doors(16_000L).copy(status = SignalStatus.STALE),
                peps(16_000L, true), 16_000L
            ) {}
        )
        detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(17_000L), peps(17_000L, true), 17_000L) {}
        assertFalse(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(25_000L), peps(25_000L, true), 25_000L) {})
    }

    @Test
    fun `unknown side door state does not complete the door cycle`() {
        val detector = ExperimentalRemoteKeyDetector()
        detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(10_000L, DoorOpenState.OPEN), peps(10_000L), 10_000L) {}

        val partiallyUnknown = doors(11_000L).copy(rearRight = DoorOpenState.UNKNOWN)
        assertFalse(detector.evaluate(true, 8, EngineRunningState.RUNNING, partiallyUnknown, peps(11_000L, true), 11_000L) {})
        assertFalse(detector.evaluate(true, 8, EngineRunningState.RUNNING, doors(19_000L), peps(19_000L, true), 19_000L) {})
    }

    private fun doors(timestamp: Long, frontLeft: DoorOpenState = DoorOpenState.CLOSED) = DoorsState(
        frontLeft = frontLeft,
        frontRight = DoorOpenState.CLOSED,
        rearLeft = DoorOpenState.CLOSED,
        rearRight = DoorOpenState.CLOSED,
        updatedAtMs = timestamp,
        status = SignalStatus.LIVE
    )

    private fun peps(timestamp: Long, anomaly: Boolean = false) = PepsCandidateSnapshot(
        pepsIcmInd = if (anomaly) 1 else 0,
        pkeRkeLuggageUnlock = 0,
        keyInCarAlarmSignal = if (anomaly) 1 else 0,
        updatedAtMs = timestamp
    )
}
