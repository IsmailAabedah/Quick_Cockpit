package com.example.media

/**
 * Session-scoped guard for the factory A2DP acquire handshake.
 *
 * A failed attempt blocks background/media-command retries for the same source session,
 * preserving the former one-shot behavior. An explicit Bluetooth source re-selection may
 * start a fresh handshake on each deliberate re-selection. A real Logic source transition
 * or Bluetooth disconnect clears the guard.
 */
internal class BluetoothA2dpAcquireGate {
    sealed class Decision {
        object AlreadyAcquired : Decision()
        object InProgress : Decision()
        object PreviousFailure : Decision()
        data class Started(
            val token: Long,
            val retryingAfterFailure: Boolean
        ) : Decision()
    }

    private var generation: Long = 0L
    private var inProgress: Boolean = false
    private var failedForCurrentSession: Boolean = false
    private var lastObservedSourceId: Int? = null

    @Synchronized
    fun begin(currentSourceId: Int, retryFailedAttempt: Boolean): Decision {
        if (currentSourceId == BLUETOOTH_SOURCE_WITH_FOCUS) {
            resetLocked()
            return Decision.AlreadyAcquired
        }

        if (inProgress) return Decision.InProgress
        if (failedForCurrentSession && !retryFailedAttempt) {
            return Decision.PreviousFailure
        }

        val isRetry = failedForCurrentSession
        if (retryFailedAttempt) failedForCurrentSession = false
        inProgress = true
        return Decision.Started(
            token = generation,
            retryingAfterFailure = isRetry
        )
    }

    @Synchronized
    fun complete(token: Long, succeeded: Boolean) {
        // A real source transition may reset the gate while the handshake is polling.
        // A completion from that older attempt must not re-lock the newly selected source.
        if (token != generation) return

        inProgress = false
        failedForCurrentSession = !succeeded
    }

    @Synchronized
    fun onSourceObserved(sourceId: Int) {
        val previousSourceId = lastObservedSourceId
        lastObservedSourceId = sourceId
        if (previousSourceId != null &&
            previousSourceId != sourceId &&
            sourceId in SESSION_RESET_SOURCE_IDS
        ) {
            resetLocked()
        }
    }

    @Synchronized
    fun reset() {
        resetLocked()
    }

    private fun resetLocked() {
        generation += 1L
        inProgress = false
        failedForCurrentSession = false
        lastObservedSourceId = null
    }

    private companion object {
        const val BLUETOOTH_SOURCE_WITH_FOCUS = 3
        val SESSION_RESET_SOURCE_IDS = setOf(0, 1, 2, 3, 11, 12)
    }
}
