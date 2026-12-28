package com.example.media

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbAudioFocusEventDispatcherTest {
    @Test
    fun focusGainCannotOvertakeAnEarlierTransientLoss() = runTest {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val delivered = mutableListOf<Int>()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val queue = UsbAudioFocusEventDispatcher(this, dispatcher) { event ->
            if (event == 2) { entered.complete(Unit); release.await() }
            delivered += event
        }
        queue.dispatch(2) // AUDIOFOCUS_LOSS_TRANSIENT
        queue.dispatch(1) // AUDIOFOCUS_GAIN
        runCurrent()
        assertTrue(entered.isCompleted)
        assertTrue("GAIN must wait for the earlier LOSS handler", delivered.isEmpty())
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(2, 1), delivered)
    }
}
