package com.example.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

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
    @Test
    fun callAndReverseStatesBlockLocalPlayback() {
        assertTrue(isUsbPlaybackAllowedDuringVehicleState(callActive = false, inReverse = false))
        assertFalse(isUsbPlaybackAllowedDuringVehicleState(callActive = false, inReverse = null))
        assertFalse(isUsbPlaybackAllowedDuringVehicleState(callActive = true, inReverse = false))
        assertFalse(isUsbPlaybackAllowedDuringVehicleState(callActive = false, inReverse = true))
        assertFalse(isUsbPlaybackAllowedDuringVehicleState(callActive = true, inReverse = true))
    }

    @Test
    fun source15NeverLooksLikeAnIdleFactoryRecoveryTarget() {
        assertTrue(isLogicSourceEligibleForFactoryUsbRecovery(4096))
        assertTrue(isLogicSourceEligibleForFactoryUsbRecovery(-1))
        assertTrue(isLogicSourceEligibleForFactoryUsbRecovery(4099))
        assertFalse(isLogicSourceEligibleForFactoryUsbRecovery(15))
        assertFalse(isLogicSourceEligibleForFactoryUsbRecovery(0))
        assertFalse(isLogicSourceEligibleForFactoryUsbRecovery(1))
        assertFalse(isLogicSourceEligibleForFactoryUsbRecovery(3))
    }

    @Test
    fun canonicalFileMustRemainInsideTheMountedUsbRoot() {
        val root = createTempDir(prefix = "usb-root-")
        try {
            val inside = File(root, "music/song.mp3")
            inside.parentFile?.mkdirs()
            inside.writeBytes(byteArrayOf(1, 2, 3))
            val outside = File(root.parentFile, "outside-usb-song.mp3")
            outside.writeBytes(byteArrayOf(1, 2, 3))
            try {
                assertTrue(isCanonicalUsbFileInsideMounts(inside.absolutePath, listOf(root.absolutePath)))
                assertFalse(isCanonicalUsbFileInsideMounts(outside.absolutePath, listOf(root.absolutePath)))
                assertFalse(isCanonicalUsbFileInsideMounts(File(root, "../outside-usb-song.mp3").path, listOf(root.absolutePath)))
            } finally {
                outside.delete()
            }
        } finally {
            root.deleteRecursively()
        }
    }

}

