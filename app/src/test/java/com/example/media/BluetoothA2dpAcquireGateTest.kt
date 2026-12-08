package com.example.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothA2dpAcquireGateTest {

    @Test
    fun firstRequestStartsAndConcurrentDuplicateIsSuppressed() {
        val gate = BluetoothA2dpAcquireGate()

        val started = gate.begin(currentSourceId = 0, retryFailedAttempt = false)
        assertTrue(started is BluetoothA2dpAcquireGate.Decision.Started)
        assertEquals(
            BluetoothA2dpAcquireGate.Decision.InProgress,
            gate.begin(currentSourceId = 0, retryFailedAttempt = true)
        )
    }

    @Test
    fun failedAttemptBlocksBackgroundRetriesButAllowsExplicitSourceReselection() {
        val gate = BluetoothA2dpAcquireGate()
        val first = gate.begin(0, retryFailedAttempt = false) as BluetoothA2dpAcquireGate.Decision.Started

        gate.complete(first.token, succeeded = false)

        assertEquals(
            BluetoothA2dpAcquireGate.Decision.PreviousFailure,
            gate.begin(0, retryFailedAttempt = false)
        )

        val retry = gate.begin(0, retryFailedAttempt = true) as BluetoothA2dpAcquireGate.Decision.Started
        assertTrue(retry.retryingAfterFailure)
    }

    @Test
    fun sourceTransitionClearsFailureAndInvalidatesOlderAttempt() {
        val gate = BluetoothA2dpAcquireGate()
        gate.onSourceObserved(0)
        val first = gate.begin(0, retryFailedAttempt = false) as BluetoothA2dpAcquireGate.Decision.Started

        gate.onSourceObserved(1)
        gate.complete(first.token, succeeded = false)

        val next = gate.begin(1, retryFailedAttempt = false)
        assertTrue(next is BluetoothA2dpAcquireGate.Decision.Started)
    }

    @Test
    fun sourceThreeIsTheOnlyImmediateHandshakeSuccess() {
        val gate = BluetoothA2dpAcquireGate()
        val attempt = gate.begin(4099, retryFailedAttempt = false) as BluetoothA2dpAcquireGate.Decision.Started
        gate.complete(attempt.token, succeeded = false)

        assertEquals(
            BluetoothA2dpAcquireGate.Decision.PreviousFailure,
            gate.begin(4099, retryFailedAttempt = false)
        )
        assertEquals(
            BluetoothA2dpAcquireGate.Decision.AlreadyAcquired,
            gate.begin(3, retryFailedAttempt = false)
        )
    }

    @Test
    fun repeatedSameSourceObservationsDoNotClearPreviousFailure() {
        val gate = BluetoothA2dpAcquireGate()
        gate.onSourceObserved(0)

        val attempt = gate.begin(0, retryFailedAttempt = false) as BluetoothA2dpAcquireGate.Decision.Started
        gate.complete(attempt.token, succeeded = false)
        gate.onSourceObserved(0)

        assertEquals(
            BluetoothA2dpAcquireGate.Decision.PreviousFailure,
            gate.begin(0, retryFailedAttempt = false)
        )
    }

    @Test
    fun actualTransitionToAnotherSourceClearsFailure() {
        val gate = BluetoothA2dpAcquireGate()
        gate.onSourceObserved(4096)
        gate.onSourceObserved(0)

        val attempt = gate.begin(0, retryFailedAttempt = false) as BluetoothA2dpAcquireGate.Decision.Started
        gate.complete(attempt.token, succeeded = false)

        gate.onSourceObserved(1)
        assertTrue(gate.begin(1, retryFailedAttempt = false) is BluetoothA2dpAcquireGate.Decision.Started)
    }

    @Test
    fun resetClearsFailureAfterDisconnectOrRepositoryStop() {
        val gate = BluetoothA2dpAcquireGate()
        val attempt = gate.begin(0, retryFailedAttempt = false) as BluetoothA2dpAcquireGate.Decision.Started
        gate.complete(attempt.token, succeeded = false)

        gate.reset()

        assertTrue(gate.begin(0, retryFailedAttempt = false) is BluetoothA2dpAcquireGate.Decision.Started)
    }

    @Test
    fun failedAttemptDoesNotBecomeAStickyLockAfterExplicitRetrySucceeds() {
        val gate = BluetoothA2dpAcquireGate()
        val first = gate.begin(4099, retryFailedAttempt = false) as BluetoothA2dpAcquireGate.Decision.Started
        gate.complete(first.token, succeeded = false)

        val retry = gate.begin(4099, retryFailedAttempt = true) as BluetoothA2dpAcquireGate.Decision.Started
        gate.onSourceObserved(3)
        gate.complete(retry.token, succeeded = true)

        assertEquals(
            BluetoothA2dpAcquireGate.Decision.AlreadyAcquired,
            gate.begin(3, retryFailedAttempt = false)
        )
    }
}
