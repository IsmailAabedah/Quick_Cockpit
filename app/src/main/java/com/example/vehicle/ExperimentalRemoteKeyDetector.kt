package com.example.vehicle

import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.EngineRunningState
import com.example.model.PepsCandidateSnapshot
import com.example.model.SignalStatus

/**
 * Precautionary remote-key reminder based on fresh door-cycle and PEPS candidate signals.
 *
 * PEPS fields are heuristic indicators, not a definitive key-outside signal. The detector fails
 * closed whenever the door or PEPS snapshots are stale, and only arms after a fresh open/close
 * cycle has completed while the engine is confirmed running.
 */
class ExperimentalRemoteKeyDetector {

    private companion object {
        const val SIGNAL_FRESHNESS_WINDOW_MS = 5_000L
        const val DOOR_CYCLE_VALIDITY_MS = 60_000L
    }

    private var doorWasOpenedWhileRunning = false
    private var doorCycleCompletedAtMs: Long? = null
    private var anomalySinceMs: Long? = null
    private var lastSnapshot: PepsCandidateSnapshot? = null

    fun evaluate(
        enabled: Boolean,
        sensitivitySeconds: Int,
        engineState: EngineRunningState,
        doors: DoorsState,
        peps: PepsCandidateSnapshot,
        nowMs: Long,
        onDiagnosticTransition: (String) -> Unit
    ): Boolean {
        logPepsTransitions(peps, onDiagnosticTransition)

        if (!enabled || engineState != EngineRunningState.RUNNING) {
            resetDetectionState()
            return false
        }

        if (doors.status != SignalStatus.LIVE || !isFresh(doors.updatedAtMs, nowMs)) {
            resetDetectionState()
            return false
        }

        // Capture the live open/close cycle even when PEPS has not yet produced a fresh frame.
        val allSideDoorsClosed =
            doors.frontLeft == DoorOpenState.CLOSED &&
                doors.frontRight == DoorOpenState.CLOSED &&
                doors.rearLeft == DoorOpenState.CLOSED &&
                doors.rearRight == DoorOpenState.CLOSED

        if (doors.anySideDoorOpen) {
            doorWasOpenedWhileRunning = true
            doorCycleCompletedAtMs = null
            anomalySinceMs = null
        } else if (allSideDoorsClosed && doorWasOpenedWhileRunning) {
            // Consume the open event exactly once; an old door cycle cannot arm later alerts.
            doorCycleCompletedAtMs = nowMs
            doorWasOpenedWhileRunning = false
            anomalySinceMs = null
        }

        // Never use cached/stale PEPS bits for the decision or its persistence timer.
        if (!isFresh(peps.updatedAtMs, nowMs)) {
            anomalySinceMs = null
            return false
        }

        val cycleCompletedAt = doorCycleCompletedAtMs
        val hasRecentDoorCycle = cycleCompletedAt != null &&
            (nowMs - cycleCompletedAt) in 0..DOOR_CYCLE_VALIDITY_MS

        // Candidate bits are only a heuristic; no single PEPS bit proves the key is outside.
        val candidateAnomaly = hasRecentDoorCycle &&
            (peps.pepsIcmAlarm != 0 || peps.pepsIcmInd != 0 || peps.keyInCarAlarmSignal != 0) &&
            peps.pkeRkeLuggageUnlock == 0

        if (!candidateAnomaly) {
            anomalySinceMs = null
            return false
        }

        val start = anomalySinceMs ?: nowMs.also { anomalySinceMs = it }
        val requiredDurationMs = sensitivitySeconds.coerceIn(1, 30) * 1_000L
        return nowMs - start >= requiredDurationMs
    }

    private fun isFresh(updatedAtMs: Long, nowMs: Long): Boolean =
        updatedAtMs > 0L &&
            nowMs >= updatedAtMs &&
            nowMs - updatedAtMs <= SIGNAL_FRESHNESS_WINDOW_MS

    private fun resetDetectionState() {
        doorWasOpenedWhileRunning = false
        doorCycleCompletedAtMs = null
        anomalySinceMs = null
    }

    private fun logPepsTransitions(
        current: PepsCandidateSnapshot,
        onDiagnosticTransition: (String) -> Unit
    ) {
        val prev = lastSnapshot
        if (prev != null) {
            if (prev.pepsIcmInd != current.pepsIcmInd ||
                prev.pepsIcmAlarm != current.pepsIcmAlarm ||
                prev.antiTheftIndication != current.antiTheftIndication ||
                prev.keyPositionStatus != current.keyPositionStatus ||
                prev.keyInCarAlarmSignal != current.keyInCarAlarmSignal
            ) {
                onDiagnosticTransition(
                    "PEPS transition: ind=${current.pepsIcmInd}, alarm=${current.pepsIcmAlarm}, " +
                        "antiTheft=${current.antiTheftIndication}, keyPos=${current.keyPositionStatus}, keyInCar=${current.keyInCarAlarmSignal}"
                )
            }
        }
        lastSnapshot = current
    }
}
