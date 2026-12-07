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
import com.example.ui.screens.buildUsbFolderOptions
import com.example.ui.screens.filterUsbTracksByFolder
import com.example.ui.screens.resolveUsbTrackFolderPath
import com.example.media.resolveUsbNavigationTargetIndex
import com.example.ui.screens.resolveMediaHubEntrySource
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
    fun usbFolderFilteringKeepsOriginalLibraryIndexesForPlaybackSelection() {
        val tracks = listOf(
            UsbTrackItem(11L, "/usb/Rock/one.mp3", "one.mp3", "/usb/Rock", "One", "", ""),
            UsbTrackItem(12L, "/usb/Jazz/two.mp3", "two.mp3", "/usb/Jazz", "Two", "", ""),
            UsbTrackItem(13L, "/usb/Rock/three.mp3", "three.mp3", "/usb/Rock", "Three", "", "")
        )

        assertEquals(
            listOf("/usb/Jazz", "/usb/Rock"),
            buildUsbFolderOptions(tracks)
        )
        val rockTracks = filterUsbTracksByFolder(tracks, "/usb/Rock")
        assertEquals(listOf(0, 2), rockTracks.map { it.index })
        assertEquals(listOf(11L, 13L), rockTracks.map { it.track.id })
        assertEquals(3, filterUsbTracksByFolder(tracks, null).size)
    }


    @Test
    fun usbFolderNavigationMovesWithinOriginalIndexesAndWrapsAtBothEnds() {
        val folderIndexes = listOf(0, 2, 4)

        assertEquals(4, resolveUsbNavigationTargetIndex(folderIndexes, 2, forward = true))
        assertEquals(0, resolveUsbNavigationTargetIndex(folderIndexes, 2, forward = false))
        assertEquals(0, resolveUsbNavigationTargetIndex(folderIndexes, 4, forward = true))
        assertEquals(4, resolveUsbNavigationTargetIndex(folderIndexes, 0, forward = false))
    }

    @Test
    fun usbFolderNavigationStartsAtTheCorrectEdgeWhenCurrentTrackIsOutsideFolder() {
        val folderIndexes = listOf(1, 3, 5)

        assertEquals(1, resolveUsbNavigationTargetIndex(folderIndexes, null, forward = true))
        assertEquals(5, resolveUsbNavigationTargetIndex(folderIndexes, null, forward = false))
        assertEquals(1, resolveUsbNavigationTargetIndex(folderIndexes, 4, forward = true))
        assertEquals(5, resolveUsbNavigationTargetIndex(folderIndexes, 4, forward = false))
        assertEquals(null, resolveUsbNavigationTargetIndex(emptyList(), null, forward = true))
    }

}
