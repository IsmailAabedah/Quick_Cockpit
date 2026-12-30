package com.example.media

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSourceTransitionGateTest {
    @Test
    fun localAcquisitionAndSourceHandoffCannotInterleave() = runTest {
        val gate = MediaSourceTransitionGate()
        val events = mutableListOf<String>()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val local = launch(start = CoroutineStart.UNDISPATCHED) {
            gate.withLock {
                events += "local-enter"
                entered.complete(Unit)
                release.await()
                events += "local-exit"
            }
        }
        entered.await()
        val source = launch(start = CoroutineStart.UNDISPATCHED) {
            gate.withLock { events += "source" }
        }
        assertEquals(listOf("local-enter"), events)
        release.complete(Unit)
        local.join()
        source.join()
        assertEquals(listOf("local-enter", "local-exit", "source"), events)
    }

    @Test
    fun newIntentInvalidatesOlderUsbScan() {
        val intents = MediaSourceIntentCounter()
        val oldScan = intents.beginIntent()
        val newRadio = intents.beginIntent()
        assertFalse(intents.isCurrent(oldScan))
        assertTrue(intents.isCurrent(newRadio))
    }

    @Test
    fun source15RollbackRequiresAConfirmedPreviousOwnerAndOurReservationStillCurrent() {
        assertTrue(shouldRollbackUsbLocalSourceReservation(1, 15))
        assertTrue(shouldRollbackUsbLocalSourceReservation(3, 15))
        assertFalse(shouldRollbackUsbLocalSourceReservation(15, 15))
        assertFalse(shouldRollbackUsbLocalSourceReservation(null, 15))
        assertFalse(shouldRollbackUsbLocalSourceReservation(1, 1))
        assertFalse(shouldRollbackUsbLocalSourceReservation(1, 3))
    }

    @Test
    fun readingTheCurrentIntentDoesNotInvalidateAnInFlightSourceRequest() {
        val intents = MediaSourceIntentCounter()
        val usbSelection = intents.beginIntent()
        assertEquals(usbSelection, intents.currentIntent())
        assertTrue(intents.isCurrent(usbSelection))

        val transportIntent = intents.currentIntent()
        assertEquals(usbSelection, transportIntent)
        assertTrue(intents.isCurrent(transportIntent))

        val newerBluetoothSelection = intents.beginIntent()
        assertFalse(intents.isCurrent(transportIntent))
        assertTrue(intents.isCurrent(newerBluetoothSelection))
    }


}
