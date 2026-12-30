package com.example.media

import com.example.model.UsbTrackItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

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
    fun bluetoothHandoffRequiresARecentAuthoritativeStoppedObservation() {
        assertTrue(canHandOffBluetoothToLocalUsb(
            bluetoothSourceActive = false,
            authoritativeStopped = false
        ))
        assertTrue(canHandOffBluetoothToLocalUsb(
            bluetoothSourceActive = true,
            authoritativeStopped = true
        ))
        assertFalse(canHandOffBluetoothToLocalUsb(
            bluetoothSourceActive = true,
            authoritativeStopped = false
        ))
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
    fun queueModeCycleIsDeterministic() {
        assertEquals(UsbLocalQueueMode.REPEAT_ALL, nextUsbQueueMode(UsbLocalQueueMode.ORDER))
        assertEquals(UsbLocalQueueMode.REPEAT_ONE, nextUsbQueueMode(UsbLocalQueueMode.REPEAT_ALL))
        assertEquals(UsbLocalQueueMode.SHUFFLE, nextUsbQueueMode(UsbLocalQueueMode.REPEAT_ONE))
        assertEquals(UsbLocalQueueMode.ORDER, nextUsbQueueMode(UsbLocalQueueMode.SHUFFLE))
    }

    @Test
    fun orderedQueueWrapsForManualNavigationAndOrderStopsOnNaturalCompletion() {
        assertEquals(0, resolveUsbQueueIndex(3, 2, UsbLocalQueueMode.ORDER, 1))
        assertEquals(2, resolveUsbQueueIndex(3, 0, UsbLocalQueueMode.ORDER, -1))
        assertFalse(shouldStopAfterUsbQueueCompletion(UsbLocalQueueMode.ORDER, 1, 3))
        assertTrue(shouldStopAfterUsbQueueCompletion(UsbLocalQueueMode.ORDER, 2, 3))
        assertFalse(shouldStopAfterUsbQueueCompletion(UsbLocalQueueMode.REPEAT_ALL, 2, 3))
    }

    @Test
    fun shuffleNeverReturnsCurrentIndexAndHandlesSingleTrack() {
        assertEquals(2, resolveUsbQueueIndex(4, 1, UsbLocalQueueMode.SHUFFLE, 1, randomCandidate = 1))
        assertEquals(1, resolveUsbQueueIndex(4, 2, UsbLocalQueueMode.SHUFFLE, -1, randomCandidate = 1))
        assertEquals(0, resolveUsbQueueIndex(1, 0, UsbLocalQueueMode.SHUFFLE, 1))
        assertEquals(null, resolveUsbQueueIndex(0, 0, UsbLocalQueueMode.SHUFFLE, 1))
    }

    @Test
    fun preparedPlayerStartsOnlyWhenUserIntentAndAudioFocusAllowIt() {
        assertTrue(shouldStartPreparedUsbTrack(desiredPlayback = true, focusBlocked = false))
        assertFalse(shouldStartPreparedUsbTrack(desiredPlayback = false, focusBlocked = false))
        assertFalse(shouldStartPreparedUsbTrack(desiredPlayback = true, focusBlocked = true))
    }

    @Test
    fun transientDuckOnlyAppliesToOwnedPlaybackThatIsNotFullyFocusBlocked() {
        assertTrue(shouldDuckUsbPlayback(true, true, false))
        assertFalse(shouldDuckUsbPlayback(false, true, false))
        assertFalse(shouldDuckUsbPlayback(true, false, false))
        assertFalse(shouldDuckUsbPlayback(true, true, true))
        assertEquals(0.20f, usbLocalPlaybackFocusVolume(true), 0f)
        assertEquals(1.0f, usbLocalPlaybackFocusVolume(false), 0f)
    }

    @Test
    fun source15CanOnlyBeClaimedFromAKnownDifferentSource() {
        assertTrue(canClaimUsbLocalPlaybackSource(previousSourceId = 1, alreadyLocalOwner = false))
        assertTrue(canClaimUsbLocalPlaybackSource(previousSourceId = 3, alreadyLocalOwner = false))
        assertFalse(canClaimUsbLocalPlaybackSource(previousSourceId = 15, alreadyLocalOwner = false))
        assertFalse(canClaimUsbLocalPlaybackSource(previousSourceId = null, alreadyLocalOwner = false))
        assertTrue(canClaimUsbLocalPlaybackSource(previousSourceId = 15, alreadyLocalOwner = true))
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
    fun failedLocalSourceReservationCanBeRolledBackWhenFocusWasNeverConfirmed() {
        assertTrue(shouldRollbackUsbLocalSourceReservation(previousSourceId = 1, currentSourceId = 15))
        assertTrue(shouldRollbackUsbLocalSourceReservation(previousSourceId = 3, currentSourceId = 15))
        assertFalse(shouldRollbackUsbLocalSourceReservation(previousSourceId = 15, currentSourceId = 15))
        assertFalse(shouldRollbackUsbLocalSourceReservation(previousSourceId = null, currentSourceId = 15))
        assertFalse(shouldRollbackUsbLocalSourceReservation(previousSourceId = 1, currentSourceId = 3))
    }

    @Test
    fun takeoverPreflightAllowsOnlyUnchangedSourceOrTheBluetoothAcquireTransition() {
        assertTrue(isUsbLocalTakeoverSourceStillExpected(1, 1))
        assertTrue(isUsbLocalTakeoverSourceStillExpected(0, 0))
        assertTrue(isUsbLocalTakeoverSourceStillExpected(3, 3))
        assertTrue(isUsbLocalTakeoverSourceStillExpected(4099, 4099))
        assertTrue(isUsbLocalTakeoverSourceStillExpected(4099, 3))
        assertFalse(isUsbLocalTakeoverSourceStillExpected(1, 0))
        assertFalse(isUsbLocalTakeoverSourceStillExpected(0, 3))
        assertFalse(isUsbLocalTakeoverSourceStillExpected(3, 0))
        assertFalse(isUsbLocalTakeoverSourceStillExpected(4099, 1))
        assertFalse(isUsbLocalTakeoverSourceStillExpected(3, 1))
        assertTrue(isUsbLocalTakeoverSourceStillExpected(3, 1, allowConfirmedBluetoothUsbBridge = true))
        assertTrue(isUsbLocalTakeoverSourceStillExpected(4099, 1, allowConfirmedBluetoothUsbBridge = true))
        assertFalse(isUsbLocalTakeoverSourceStillExpected(null, 1))
        assertFalse(isUsbLocalTakeoverSourceStillExpected(15, 15))
    }

    @Test
    fun inactiveSource15CanBeRemovedOnlyAfterADifferentDestinationHasFocus() {
        listOf(0, 1, 2, 3, 11, 12).forEach { destination ->
            assertTrue(shouldReleaseLocalUsbReservationAfterHandoff(true, destination, destination))
            assertTrue(isConfirmedLogicHandoffDestination(destination, true))
            assertFalse(isConfirmedLogicHandoffDestination(destination, false))
            assertFalse(isConfirmedLogicHandoffDestination(destination, null))
        }
        assertFalse(shouldReleaseLocalUsbReservationAfterHandoff(false, 0, 0))
        assertFalse(shouldReleaseLocalUsbReservationAfterHandoff(true, 15, 0))
        assertFalse(shouldReleaseLocalUsbReservationAfterHandoff(true, 0, 15))
        assertFalse(shouldReleaseLocalUsbReservationAfterHandoff(true, 3, 0))
        assertFalse(shouldReleaseLocalUsbReservationAfterHandoff(true, null, 0))
        assertFalse(shouldReleaseLocalUsbReservationAfterHandoff(true, 0, null))
        assertFalse(isConfirmedLogicHandoffDestination(13, true))
        assertFalse(isConfirmedLogicHandoffDestination(15, true))
        assertFalse(isConfirmedLogicHandoffDestination(4096, true))
        assertFalse(isConfirmedLogicHandoffDestination(4097, true))
    }

    @Test
    fun retainedSource15LeaseBlocksEveryLegacyFactoryUsbFallback() {
        assertTrue(shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(true))
        assertFalse(shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(false))
    }

    @Test
    fun backgroundMonitorDoesNotReclaimLogicWhileAnotherAndroidAppHasFocus() {
        assertTrue(shouldReassertLocalUsbLogicFocus(true, true, true))
        assertFalse(shouldReassertLocalUsbLogicFocus(true, false, true))
        assertFalse(shouldReassertLocalUsbLogicFocus(true, true, false))
        assertFalse(shouldReassertLocalUsbLogicFocus(false, true, true))
    }

    @Test
    fun localUsbUsesDuckableFocusAndDoesNotStealLogicPersistentSourceFocus() {
        assertEquals(
            android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK,
            localUsbAudioFocusGainHint()
        )
    }

    @Test
    fun factoryPauseIsReassertedOnlyWhileLocalSource15IsStillSelected() {
        assertTrue(
            shouldReassertFactoryUsbPauseDuringLocalOwnershipWait(
                logicSourceId = 15,
                factoryPlaybackStopped = false,
                vehicleAllowsPlayback = true,
                requestCurrent = true
            )
        )
        assertFalse(shouldReassertFactoryUsbPauseDuringLocalOwnershipWait(1, false, true, true))
        assertFalse(shouldReassertFactoryUsbPauseDuringLocalOwnershipWait(null, false, true, true))
        assertFalse(shouldReassertFactoryUsbPauseDuringLocalOwnershipWait(15, true, true, true))
        assertFalse(shouldReassertFactoryUsbPauseDuringLocalOwnershipWait(15, null, true, true))
        assertFalse(shouldReassertFactoryUsbPauseDuringLocalOwnershipWait(15, false, false, true))
        assertFalse(shouldReassertFactoryUsbPauseDuringLocalOwnershipWait(15, false, true, false))
    }

    @Test
    fun bluetoothUsbBridgeRequiresBothExclusiveFocusReadbacksAndFactoryStop() {
        assertTrue(isConfirmedBluetoothUsbBridge(1, false, true, true))
        assertFalse(isConfirmedBluetoothUsbBridge(1, true, true, true))
        assertFalse(isConfirmedBluetoothUsbBridge(1, null, true, true))
        assertFalse(isConfirmedBluetoothUsbBridge(1, false, false, true))
        assertFalse(isConfirmedBluetoothUsbBridge(1, false, true, false))
        assertFalse(isConfirmedBluetoothUsbBridge(3, false, true, true))
    }

    @Test
    fun usbPageEntryPrioritizesCurrentAndSuspendedSessionsBeforeNewAutoplay() {
        assertEquals(
            UsbPageOpenAction.ALREADY_OWNED,
            resolveUsbPageOpenAction(true, true, false, "/usb/Rock")
        )
        assertEquals(
            UsbPageOpenAction.RETAIN_EXISTING_LEASE,
            resolveUsbPageOpenAction(false, true, false, null)
        )
        assertEquals(
            UsbPageOpenAction.RESUME_SUSPENDED_SESSION,
            resolveUsbPageOpenAction(false, false, true, "/usb/Rock")
        )
    }

    @Test
    fun firstUsbPageEntryChoosesAllTracksOrTheSelectedFolder() {
        assertEquals(
            UsbPageOpenAction.PLAY_ALL_TRACKS,
            resolveUsbPageOpenAction(false, false, false, null)
        )
        assertEquals(
            UsbPageOpenAction.PLAY_SELECTED_FOLDER,
            resolveUsbPageOpenAction(false, false, false, "/usb/Rock")
        )
        val tracks = listOf(
            UsbTrackItem(1L, "/usb/one.mp3", "one.mp3", "/usb", "One", "", ""),
            UsbTrackItem(2L, "/usb/Jazz/two.mp3", "two.mp3", "/usb/Jazz", "Two", "", ""),
            UsbTrackItem(3L, "/usb/Rock/three.mp3", "three.mp3", "/usb/Rock", "Three", "", ""),
            UsbTrackItem(4L, "/usb/Rock/Live/four.mp3", "four.mp3", "/usb/Rock/Live", "Four", "", "")
        )

        assertEquals(listOf(1L, 2L, 3L, 4L), resolveUsbPageOpenQueue(tracks, null).map { it.id })
        assertEquals(listOf(3L, 4L), resolveUsbPageOpenQueue(tracks, "/usb/Rock").map { it.id })
        // If a remembered folder vanished with a replaced USB drive, fall back to All tracks.
        assertEquals(listOf(1L, 2L, 3L, 4L), resolveUsbPageOpenQueue(tracks, "/usb/Missing").map { it.id })
        assertTrue(resolveUsbPageOpenQueue(emptyList(), "/usb/Missing").isEmpty())
    }

    @Test
    fun resumePositionIsClampedToValidTrackBounds() {
        assertEquals(42_000L, resolveUsbResumePosition(42_000L, 60_000L))
        assertEquals(59_500L, resolveUsbResumePosition(70_000L, 60_000L))
        assertEquals(0L, resolveUsbResumePosition(-50L, 60_000L))
        assertEquals(2_000L, resolveUsbResumePosition(2_000L, 0L))
        assertEquals(0L, resolveUsbResumePosition(5_000L, 300L))
    }

    @Test
    fun detachedUsbInvalidatesTheSelectedTrackButAnEmptyQueueNeedsNoPath() {
        val root = Files.createTempDirectory("usb-detach-").toFile()
        try {
            val track = File(root, "song.mp3")
            track.writeBytes(byteArrayOf(1, 2, 3))
            assertTrue(isUsbLocalTrackStillMounted(track.absolutePath, listOf(root.absolutePath)))
            assertFalse(isUsbLocalTrackStillMounted(track.absolutePath, emptyList()))
            assertTrue(isUsbLocalTrackStillMounted(null, emptyList()))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun canonicalFileMustRemainInsideTheMountedUsbRoot() {
        val root = Files.createTempDirectory("usb-root-").toFile()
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


    @Test
    fun dashboardAndMediaHubShareTheSameFolderScopedQueueAndClearMissingFolderSelections() {
        val tracks = listOf(
            UsbTrackItem(1L, "/usb/one.mp3", "one.mp3", "/usb", "One", "", ""),
            UsbTrackItem(2L, "/usb/Jazz/two.mp3", "two.mp3", "/usb/Jazz", "Two", "", ""),
            UsbTrackItem(3L, "/usb/Rock/three.mp3", "three.mp3", "/usb/Rock", "Three", "", ""),
            UsbTrackItem(4L, "/usb/Rock/Live/four.mp3", "four.mp3", "/usb/Rock/Live", "Four", "", "")
        )

        val all = resolveUsbQueueScope(tracks, null)
        assertEquals(null, all.selectedFolderPath)
        assertEquals(listOf(1L, 2L, 3L, 4L), all.tracks.map { it.id })

        val selectedFolder = resolveUsbQueueScope(tracks, "/usb/Rock/")
        assertEquals("/usb/Rock", selectedFolder.selectedFolderPath)
        assertEquals(listOf(3L, 4L), selectedFolder.tracks.map { it.id })

        val missingFolder = resolveUsbQueueScope(tracks, "/usb/Removed")
        assertEquals(null, missingFolder.selectedFolderPath)
        assertEquals(listOf(1L, 2L, 3L, 4L), missingFolder.tracks.map { it.id })
    }

    @Test
    fun previousAndNextStayInsideTheSelectedFolderEvenWhenCurrentSongIsOutsideIt() {
        assertEquals(1, resolveUsbQueueStepIndex(3, 0, UsbLocalQueueMode.ORDER, 1))
        assertEquals(1, resolveUsbQueueStepIndex(3, 2, UsbLocalQueueMode.ORDER, -1))

        // The current song is not in the selected folder: enter at its first/last item.
        assertEquals(0, resolveUsbQueueStepIndex(3, -1, UsbLocalQueueMode.ORDER, 1))
        assertEquals(2, resolveUsbQueueStepIndex(3, -1, UsbLocalQueueMode.ORDER, -1))
        assertEquals(1, resolveUsbQueueStepIndex(3, -1, UsbLocalQueueMode.SHUFFLE, 1, randomCandidate = 1))
        assertEquals(0, resolveUsbQueueStepIndex(1, -1, UsbLocalQueueMode.ORDER, -1))
        assertEquals(null, resolveUsbQueueStepIndex(0, -1, UsbLocalQueueMode.ORDER, 1))
    }


}

