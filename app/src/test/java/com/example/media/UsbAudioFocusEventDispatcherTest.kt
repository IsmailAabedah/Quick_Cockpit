package com.example.media

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbAudioFocusEventDispatcherTest {
    @Test
    fun focusGainCannotOvertakeAnEarlierTransientLoss() {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val delivered = mutableListOf<Int>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val queue = UsbAudioFocusEventDispatcher(scope, Dispatchers.Unconfined) { event ->
                if (event == 2) {
                    entered.complete(Unit)
                    release.await()
                }
                delivered += event
            }

            queue.dispatch(2) // AUDIOFOCUS_LOSS_TRANSIENT
            queue.dispatch(1) // AUDIOFOCUS_GAIN

            assertTrue(entered.isCompleted)
            assertTrue("GAIN must wait for the earlier LOSS handler", delivered.isEmpty())

            release.complete(Unit)
            assertEquals(listOf(2, 1), delivered)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun failedFocusEventDoesNotStopFollowingEvents() {
        val errors = mutableListOf<Throwable>()
        val delivered = mutableListOf<Int>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val queue = UsbAudioFocusEventDispatcher(
                scope = scope,
                dispatcher = Dispatchers.Unconfined,
                onFailure = { errors += it }
            ) { event ->
                if (event == 2) error("simulated focus callback failure")
                delivered += event
            }

            queue.dispatch(2)
            queue.dispatch(1)

            assertEquals(listOf(1), delivered)
            assertEquals(1, errors.size)
            assertEquals("simulated focus callback failure", errors.single().message)
        } finally {
            scope.cancel()
        }
    }
}
