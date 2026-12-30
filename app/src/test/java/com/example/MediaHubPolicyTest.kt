package com.example

import com.example.model.BluetoothConnectionStatus
import com.example.model.GearPosition
import com.example.model.resolveBluetoothConnectionStatus
import com.example.model.MediaSourceType
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.VehicleState
import com.example.model.UsbTrackItem
import com.example.ui.screens.canOpenMediaVideo
import com.example.ui.screens.UsbTrackTapAction
import com.example.ui.screens.buildUsbFolderOptions
import com.example.ui.screens.filterUsbTracksByFolder
import com.example.ui.screens.resolveUsbTrackTapAction
import com.example.media.resolveUsbTrackFolderPath
import com.example.ui.screens.resolveMediaHubEntrySource
import com.example.ui.screens.reconcileMediaHubTabSelection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaHubPolicyTest {
    @Test
    fun bluetoothBrokerIsAuthoritativeOverTheSettingsFallback() {
        assertEquals(
            BluetoothConnectionStatus.CONNECTED,
            resolveBluetoothConnectionStatus(true, BluetoothConnectionStatus.DISCONNECTED)
        )
        assertEquals(
            BluetoothConnectionStatus.DISCONNECTED,
            resolveBluetoothConnectionStatus(false, BluetoothConnectionStatus.CONNECTED)
        )
    }

    @Test
    fun bluetoothSettingsAreUsedOnlyWhenBrokerHasNoValue() {
        assertEquals(
            BluetoothConnectionStatus.CONNECTED,
            resolveBluetoothConnectionStatus(null, BluetoothConnectionStatus.CONNECTED)
        )
        assertEquals(
            BluetoothConnectionStatus.DISCONNECTED,
            resolveBluetoothConnectionStatus(null, BluetoothConnectionStatus.DISCONNECTED)
        )
        assertEquals(
            BluetoothConnectionStatus.UNKNOWN,
            resolveBluetoothConnectionStatus(null, BluetoothConnectionStatus.UNKNOWN)
        )
    }

    @Test
    fun manualEntryUsesSavedPreferredSource() {
        assertEquals(
            MediaSourceType.USB_MUSIC,
            resolveMediaHubEntrySource(
                autoDetectMediaSource = false,
                preferredMediaSource = MediaSourceType.USB_MUSIC,
                activeSource = MediaSourceType.RADIO
            )
        )
    }

    @Test
    fun usbInsertionOverridesSavedPreferenceAndCurrentSourceForTheVisibleTab() {
        assertEquals(
            MediaSourceType.USB_MUSIC,
            resolveMediaHubEntrySource(
                autoDetectMediaSource = true,
                preferredMediaSource = MediaSourceType.RADIO,
                activeSource = MediaSourceType.BLUETOOTH_MUSIC,
                forceUsbMediaTab = true
            )
        )
    }

    @Test
    fun autoDetectionFollowsCurrentSupportedSource() {
        assertEquals(
            MediaSourceType.BLUETOOTH_MUSIC,
            resolveMediaHubEntrySource(
                autoDetectMediaSource = true,
                preferredMediaSource = MediaSourceType.RADIO,
                activeSource = MediaSourceType.BLUETOOTH_MUSIC
            )
        )
    }

    @Test
    fun autoDetectionFallsBackToPreferenceWhenSourceIsUnknown() {
        assertEquals(
            MediaSourceType.AUX,
            resolveMediaHubEntrySource(
                autoDetectMediaSource = true,
                preferredMediaSource = MediaSourceType.AUX,
                activeSource = MediaSourceType.NONE
            )
        )
    }

    @Test
    fun videoRequiresLiveZeroSpeedAndLiveParkGear() {
        val parked = VehicleState(
            speedKmh = SignalValue(0, SignalStatus.LIVE, 1L, "test"),
            gear = SignalValue(GearPosition.P, SignalStatus.LIVE, 1L, "test")
        )
        assertTrue(canOpenMediaVideo(parked))
    }

    @Test
    fun movingOrNonParkGearKeepsVideoLocked() {
        val moving = VehicleState(
            speedKmh = SignalValue(12, SignalStatus.LIVE, 1L, "test"),
            gear = SignalValue(GearPosition.D, SignalStatus.LIVE, 1L, "test")
        )
        val stationaryInDrive = VehicleState(
            speedKmh = SignalValue(0, SignalStatus.LIVE, 1L, "test"),
            gear = SignalValue(GearPosition.D, SignalStatus.LIVE, 1L, "test")
        )
        assertFalse(canOpenMediaVideo(moving))
        assertFalse(canOpenMediaVideo(stationaryInDrive))
    }

    @Test
    fun staleOrUnknownSignalsKeepVideoLocked() {
        val staleSpeed = VehicleState(
            speedKmh = SignalValue(0, SignalStatus.STALE, 1L, "test"),
            gear = SignalValue(GearPosition.P, SignalStatus.LIVE, 1L, "test")
        )
        val unknownGear = VehicleState(
            speedKmh = SignalValue(0, SignalStatus.LIVE, 1L, "test"),
            gear = SignalValue(GearPosition.P, SignalStatus.UNKNOWN, 1L, "test")
        )
        assertFalse(canOpenMediaVideo(staleSpeed))
        assertFalse(canOpenMediaVideo(unknownGear))
    }

    @Test
    fun reverseStateAlwaysKeepsVideoLocked() {
        val reverse = VehicleState(
            speedKmh = SignalValue(0, SignalStatus.LIVE, 1L, "test"),
            gear = SignalValue(GearPosition.P, SignalStatus.LIVE, 1L, "test"),
            isInReverse = true
        )
        assertFalse(canOpenMediaVideo(reverse))
    }

    @Test
    fun usbTrackTapOnlyDispatchesTheAlreadyPlayingTrackWhenFactoryModeIsUnknown() {
        assertEquals(
            UsbTrackTapAction.ACTIVATE_CURRENT,
            resolveUsbTrackTapAction(isCurrentTrack = true)
        )
        assertEquals(
            UsbTrackTapAction.DIRECT_SELECTION_UNAVAILABLE,
            resolveUsbTrackTapAction(isCurrentTrack = false)
        )
    }

    @Test
    fun usbFolderPathPrefersProviderDirectoryAndFallsBackToFilePath() {
        val fromProvider = UsbTrackItem(
            id = 1L,
            path = "/storage/udisk1/Music/Rock/one.mp3",
            name = "one.mp3",
            parentPath = "/storage/udisk1/Music/Rock/",
            title = "One",
            artist = "",
            album = ""
        )
        val fromPath = UsbTrackItem(
            id = 2L,
            path = "/storage/udisk1/Music/Jazz/two.mp3",
            name = "two.mp3",
            parentPath = "",
            title = "Two",
            artist = "",
            album = ""
        )

        assertEquals("/storage/udisk1/Music/Rock", resolveUsbTrackFolderPath(fromProvider))
        assertEquals("/storage/udisk1/Music/Jazz", resolveUsbTrackFolderPath(fromPath))
    }

    @Test
    fun usbFolderFilteringRetainsOriginalRowsForListPresentation() {
        val tracks = listOf(
            UsbTrackItem(11L, "/usb/Rock/one.mp3", "one.mp3", "/usb/Rock", "One", "", ""),
            UsbTrackItem(12L, "/usb/Jazz/two.mp3", "two.mp3", "/usb/Jazz", "Two", "", ""),
            UsbTrackItem(13L, "/usb/Rock/three.mp3", "three.mp3", "/usb/Rock", "Three", "", ""),
            UsbTrackItem(14L, "/usb/Rock/Live/four.mp3", "four.mp3", "/usb/Rock/Live", "Four", "", "")
        )

        assertEquals(
            listOf("/usb", "/usb/Jazz", "/usb/Rock", "/usb/Rock/Live"),
            buildUsbFolderOptions(tracks)
        )
        val rockTracks = filterUsbTracksByFolder(tracks, "/usb/Rock")
        assertEquals(listOf(0, 2, 3), rockTracks.map { it.index })
        assertEquals(listOf(11L, 13L, 14L), rockTracks.map { it.track.id })
        assertEquals(4, filterUsbTracksByFolder(tracks, null).size)
    }




    @Test
    fun usbTabRemainsSelectedAcrossBluetoothAndFactoryUsbBridgeUntilLocalOwnershipIsConfirmed() {
        val whileBluetoothIsStillCurrent = reconcileMediaHubTabSelection(
            currentSelectedTab = 1,
            pendingRequestedTab = 1,
            activeSource = MediaSourceType.BLUETOOTH_MUSIC,
            rawLogicSourceId = 3,
            usbLocalPlaybackActive = false
        )
        assertEquals(1, whileBluetoothIsStillCurrent.selectedTab)
        assertEquals(1, whileBluetoothIsStillCurrent.pendingRequestedTab)

        // Source 1 is the OEM USB bridge, not confirmation that local source 15 owns audio.
        val whileFactoryBridgeIsCurrent = reconcileMediaHubTabSelection(
            currentSelectedTab = 1,
            pendingRequestedTab = 1,
            activeSource = MediaSourceType.USB_MUSIC,
            rawLogicSourceId = 1,
            usbLocalPlaybackActive = false
        )
        assertEquals(1, whileFactoryBridgeIsCurrent.selectedTab)
        assertEquals(1, whileFactoryBridgeIsCurrent.pendingRequestedTab)

        val afterLocalOwnerIsConfirmed = reconcileMediaHubTabSelection(
            currentSelectedTab = 1,
            pendingRequestedTab = 1,
            activeSource = MediaSourceType.USB_MUSIC,
            rawLogicSourceId = 15,
            usbLocalPlaybackActive = true
        )
        assertEquals(1, afterLocalOwnerIsConfirmed.selectedTab)
        assertEquals(null, afterLocalOwnerIsConfirmed.pendingRequestedTab)
    }

    @Test
    fun usbTabRequestIsNotReleasedByBluetoothReadbackWhileLocalOwnerIsTearingDown() {
        val sourceChangedBeforeLocalLeaseRelease = reconcileMediaHubTabSelection(
            currentSelectedTab = 1,
            pendingRequestedTab = 1,
            activeSource = MediaSourceType.USB_MUSIC,
            rawLogicSourceId = 3,
            usbLocalPlaybackActive = true
        )
        assertEquals(1, sourceChangedBeforeLocalLeaseRelease.selectedTab)
        assertEquals(1, sourceChangedBeforeLocalLeaseRelease.pendingRequestedTab)
    }

    @Test
    fun bluetoothTabRequestWaitsForBluetoothToOwnTheRouteAndForLocalUsbToRelease() {
        val whileUsbStillOwnsPlayer = reconcileMediaHubTabSelection(
            currentSelectedTab = 2,
            pendingRequestedTab = 2,
            activeSource = MediaSourceType.USB_MUSIC,
            rawLogicSourceId = 3,
            usbLocalPlaybackActive = true
        )
        assertEquals(2, whileUsbStillOwnsPlayer.selectedTab)
        assertEquals(2, whileUsbStillOwnsPlayer.pendingRequestedTab)

        val whileOldUsbSnapshotRemains = reconcileMediaHubTabSelection(
            currentSelectedTab = 2,
            pendingRequestedTab = 2,
            activeSource = MediaSourceType.USB_MUSIC,
            rawLogicSourceId = 3,
            usbLocalPlaybackActive = false
        )
        assertEquals(2, whileOldUsbSnapshotRemains.selectedTab)
        assertEquals(2, whileOldUsbSnapshotRemains.pendingRequestedTab)

        val confirmedBluetooth = reconcileMediaHubTabSelection(
            currentSelectedTab = 2,
            pendingRequestedTab = 2,
            activeSource = MediaSourceType.BLUETOOTH_MUSIC,
            rawLogicSourceId = 4099,
            usbLocalPlaybackActive = false
        )
        assertEquals(2, confirmedBluetooth.selectedTab)
        assertEquals(null, confirmedBluetooth.pendingRequestedTab)
    }

    @Test
    fun radioAndAuxRequestsDoNotFollowThePreviousBluetoothSnapshot() {
        val radio = reconcileMediaHubTabSelection(
            currentSelectedTab = 0,
            pendingRequestedTab = 0,
            activeSource = MediaSourceType.BLUETOOTH_MUSIC,
            rawLogicSourceId = 3,
            usbLocalPlaybackActive = false
        )
        assertEquals(0, radio.selectedTab)
        assertEquals(0, radio.pendingRequestedTab)

        val aux = reconcileMediaHubTabSelection(
            currentSelectedTab = 3,
            pendingRequestedTab = 3,
            activeSource = MediaSourceType.BLUETOOTH_MUSIC,
            rawLogicSourceId = 3,
            usbLocalPlaybackActive = false
        )
        assertEquals(3, aux.selectedTab)
        assertEquals(3, aux.pendingRequestedTab)
    }

    @Test
    fun mediaHubResumesFollowingConfirmedExternalSourceAfterRequestCompletes() {
        val followingBluetooth = reconcileMediaHubTabSelection(
            currentSelectedTab = 1,
            pendingRequestedTab = null,
            activeSource = MediaSourceType.BLUETOOTH_MUSIC,
            rawLogicSourceId = 3,
            usbLocalPlaybackActive = false
        )
        assertEquals(2, followingBluetooth.selectedTab)
        assertEquals(null, followingBluetooth.pendingRequestedTab)

        val noSupportedSourceKeepsCurrentTab = reconcileMediaHubTabSelection(
            currentSelectedTab = 4,
            pendingRequestedTab = null,
            activeSource = MediaSourceType.NONE,
            rawLogicSourceId = 4096,
            usbLocalPlaybackActive = false
        )
        assertEquals(4, noSupportedSourceKeepsCurrentTab.selectedTab)
    }

}
