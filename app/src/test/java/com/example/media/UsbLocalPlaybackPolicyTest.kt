package com.example.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbLocalPlaybackPolicyTest {
    @Test
    fun ownershipRequiresEveryIndependentSignal() {
        assertTrue(isUsbLocalPlaybackOwnershipConfirmed(15, true, true, true))
        assertFalse(isUsbLocalPlaybackOwnershipConfirmed(null, true, true, true))
        assertFalse(isUsbLocalPlaybackOwnershipConfirmed(1, true, true, true))
        assertFalse(isUsbLocalPlaybackOwnershipConfirmed(15, false, true, true))
        assertFalse(isUsbLocalPlaybackOwnershipConfirmed(15, null, true, true))
        assertFalse(isUsbLocalPlaybackOwnershipConfirmed(15, true, false, true))
        assertFalse(isUsbLocalPlaybackOwnershipConfirmed(15, true, null, true))
        assertFalse(isUsbLocalPlaybackOwnershipConfirmed(15, true, true, false))
    }
}
