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
    fun source15RollbackRequiresOriginalOwnerAndFreshFocus() {
        assertTrue(shouldRollbackUsbLocalSourceReservation(1, 15, true))
        assertFalse(shouldRollbackUsbLocalSourceReservation(15, 15, true))
        assertFalse(shouldRollbackUsbLocalSourceReservation(null, 15, true))
        assertFalse(shouldRollbackUsbLocalSourceReservation(1, 1, true))
        assertFalse(shouldRollbackUsbLocalSourceReservation(1, 15, null))
        assertFalse(shouldRollbackUsbLocalSourceReservation(1, 15, false))
    }

    @Test
    fun localUsbRejectsUnknownOrUnpausedBluetooth() {
        assertFalse(canHandOffBluetoothToLocalUsb(true, false, false, false, false))
        assertFalse(canHandOffBluetoothToLocalUsb(true, true, true, true, true))
        assertTrue(canHandOffBluetoothToLocalUsb(true, true, false, false, false))
        assertTrue(canHandOffBluetoothToLocalUsb(false, false, false, false, false))
    }
}
