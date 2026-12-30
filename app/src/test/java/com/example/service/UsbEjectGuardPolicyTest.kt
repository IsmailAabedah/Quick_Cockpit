package com.example.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbEjectGuardPolicyTest {

    @Test
    fun usbMountArmsReturnWhenLauncherIsCurrentlyVisible() {
        val policy = UsbEjectGuardPolicy()
        policy.onActivityResumed(1_000L)

        assertTrue(policy.onUsbMediaMounted(1_100L))
        assertTrue(policy.isUsbMediaReturnPending(1_100L))
        assertTrue(policy.shouldReturnAfterFactoryMusicWindow(1_200L))
    }

    @Test
    fun usbMountArmsReturnForRecentlyPausedLauncher() {
        val policy = UsbEjectGuardPolicy()
        policy.onActivityResumed(1_000L)
        policy.onActivityPaused(1_500L)

        assertTrue(policy.onUsbMediaMounted(2_000L))
        assertTrue(policy.shouldReturnAfterFactoryMusicWindow(2_100L))
    }

    @Test
    fun usbMountDoesNotStealFocusWhenLauncherWasNotRecentlyUsed() {
        val policy = UsbEjectGuardPolicy()
        policy.onActivityResumed(1_000L)
        policy.onActivityPaused(1_000L)

        assertFalse(policy.onUsbMediaMounted(5_000L))
        assertFalse(policy.isUsbMediaReturnPending(5_000L))
    }

    @Test
    fun intentionalExternalAppLaunchCancelsPendingUsbReturn() {
        val policy = UsbEjectGuardPolicy()
        policy.onActivityResumed(1_000L)
        assertTrue(policy.onUsbMediaMounted(1_100L))

        policy.onUserLaunchedExternalApp(1_200L)

        assertFalse(policy.isUsbMediaReturnPending(1_300L))
        assertFalse(policy.shouldReturnAfterFactoryMusicWindow(1_300L))
    }

    @Test
    fun repeatedFactoryWindowEventsAreThrottled() {
        val policy = UsbEjectGuardPolicy()
        policy.onActivityResumed(1_000L)
        assertTrue(policy.onUsbMediaMounted(1_100L))

        assertTrue(policy.shouldReturnAfterFactoryMusicWindow(1_200L))
        assertFalse(policy.shouldReturnAfterFactoryMusicWindow(1_300L))
        assertTrue(policy.shouldReturnAfterFactoryMusicWindow(1_800L))
    }

    @Test
    fun defaultUsbInsertionProtectionCoversTheDelayedFactoryStartupWindow() {
        val policy = UsbEjectGuardPolicy()
        policy.onActivityResumed(1_000L)
        assertTrue(policy.onUsbMediaMounted(1_100L))

        assertTrue(policy.isUsbMediaReturnPending(16_099L))
        assertFalse(policy.isUsbMediaReturnPending(16_101L))
    }

    @Test
    fun usbReturnWindowExpires() {
        val policy = UsbEjectGuardPolicy(usbInsertionReturnWindowMs = 1_000L)
        policy.onActivityResumed(1_000L)
        assertTrue(policy.onUsbMediaMounted(1_100L))

        assertTrue(policy.isUsbMediaReturnPending(2_100L))
        assertFalse(policy.isUsbMediaReturnPending(2_101L))
    }

    @Test
    fun recognizesUsbVolumePathsButNotInternalStorage() {
        assertTrue(isUsbMediaMountPath("/storage/udisk1"))
        assertTrue(isUsbMediaMountPath("/mnt/usb_storage"))
        assertFalse(isUsbMediaMountPath("/storage/emulated/0"))
        assertFalse(isUsbMediaMountPath(null))
    }
}
