package com.example.media

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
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
        val dispatcher = Dispatchers.Unconfined
        val queue = UsbAudioFocusEventDispatcher(this, dispatcher) { event ->
            if (event == 2) { entered.complete(Unit); release.await() }
            delivered += event
        }
        queue.dispatch(2) // AUDIOFOCUS_LOSS_TRANSIENT
        queue.dispatch(1) // AUDIOFOCUS_GAIN
        assertTrue(entered.isCompleted)
        assertTrue(entered.isCompleted)
        assertTrue("GAIN must wait for the earlier LOSS handler", delivered.isEmpty())
        release.complete(Unit)
        assertEquals(listOf(2, 1), delivered)
    }
}
