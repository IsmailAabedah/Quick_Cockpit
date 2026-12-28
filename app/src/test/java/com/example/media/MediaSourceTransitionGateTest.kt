package com.example.media

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaSourceTransitionGateTest {
    @Test
    fun localAcquisitionAndSourceHandoffCannotInterleave() = runTest {
        val gate = MediaSourceTransitionGate()
        val events = mutableListOf<String>()
        val localEntered = CompletableDeferred<Unit>()
        val allowLocalToFinish = CompletableDeferred<Unit>()

        val localStart = launch(start = CoroutineStart.UNDISPATCHED) {
            gate.withLock {
                events += "local-start-enter"
                localEntered.complete(Unit)
                allowLocalToFinish.await()
                events += "local-start-exit"
            }
        }
        localEntered.await()

        val sourceHandoff = launch(start = CoroutineStart.UNDISPATCHED) {
            gate.withLock {
                events += "source-handoff"
            }
        }
        assertEquals(listOf("local-start-enter"), events)

        allowLocalToFinish.complete(Unit)
        localStart.join()
        sourceHandoff.join()

        assertEquals(
            listOf("local-start-enter", "local-start-exit", "source-handoff"),
            events
        )
    }
}
