package com.example.vehicle

import com.example.model.DoorOpenState
import com.example.model.DoorsState
import com.example.model.EngineRunningState
import com.example.model.PepsCandidateSnapshot

/**
 * Experimental detector for remote key/fob taken outside while engine remains running.
 * Disabled by default; requires confirmed engine-running state, door cycle, and stable PEPS
 * candidate anomaly duration before raising an experimental alert.
 */
class ExperimentalRemoteKeyDetector {

    private var doorWasOpenedWhileRunning = false
    private var lastDoorClosedAtMs = 0L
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
            doorWasOpenedWhileRunning = false
            anomalySinceMs = null
            return false
        }

        if (doors.anySideDoorOpen) {
            doorWasOpenedWhileRunning = true
        } else if (doorWasOpenedWhileRunning &&
            doors.frontLeft == DoorOpenState.CLOSED &&
            doors.frontRight == DoorOpenState.CLOSED
        ) {
            if (lastDoorClosedAtMs == 0L) lastDoorClosedAtMs = nowMs
        }

        // Heuristic candidate signals (never treat a single raw bit alone as confirmed key-outside)
        val candidateAnomaly =
            (peps.pepsIcmAlarm != 0 || peps.pepsIcmInd != 0 || peps.keyInCarAlarmSignal != 0) &&
                peps.pkeRkeLuggageUnlock == 0 &&
                (doorWasOpenedWhileRunning || (nowMs - lastDoorClosedAtMs in 1..60_000L))

        return if (candidateAnomaly) {
            val start = anomalySinceMs ?: nowMs.also { anomalySinceMs = it }
            (nowMs - start) >= sensitivitySeconds * 1000L
        } else {
            anomalySinceMs = null
            false
        }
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
