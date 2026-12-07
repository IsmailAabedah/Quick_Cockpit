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
import com.example.ui.screens.resolveUsbNavigationTarget
import com.example.ui.screens.IndexedUsbTrack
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
    fun usbFolderNavigationWrapsWithinSelectedFolderAndKeepsOriginalIndexes() {
        val tracks = listOf(
            IndexedUsbTrack(0, UsbTrackItem(1L, "/usb/Rock/one.mp3", "one.mp3", "/usb/Rock", "One", "A", "")),
            IndexedUsbTrack(2, UsbTrackItem(3L, "/usb/Rock/two.mp3", "two.mp3", "/usb/Rock", "Two", "A", "")),
            IndexedUsbTrack(4, UsbTrackItem(5L, "/usb/Rock/three.mp3", "three.mp3", "/usb/Rock", "Three", "A", ""))
        )

        assertEquals(
            4,
            resolveUsbNavigationTarget(tracks, "Two", "A", forward = true)?.index
        )
        assertEquals(
            0,
            resolveUsbNavigationTarget(tracks, "Two", "A", forward = false)?.index
        )
        assertEquals(
            0,
            resolveUsbNavigationTarget(tracks, "Three", "A", forward = true)?.index
        )
        assertEquals(
            4,
            resolveUsbNavigationTarget(tracks, "One", "A", forward = false)?.index
        )
    }

    @Test
    fun usbFolderNavigationStartsAtNearestLogicalBoundaryWhenCurrentTrackIsOutsideFolder() {
        val tracks = listOf(
            IndexedUsbTrack(1, UsbTrackItem(2L, "/usb/Rock/first.mp3", "first.mp3", "/usb/Rock", "First", "", "")),
            IndexedUsbTrack(3, UsbTrackItem(4L, "/usb/Rock/last.mp3", "last.mp3", "/usb/Rock", "Last", "", ""))
        )

        assertEquals(
            1,
            resolveUsbNavigationTarget(tracks, "Jazz track", "", forward = true)?.index
        )
        assertEquals(
            3,
            resolveUsbNavigationTarget(tracks, "Jazz track", "", forward = false)?.index
        )
        assertEquals(null, resolveUsbNavigationTarget(emptyList(), "", "", forward = true))
    }

    @Test
    fun usbFolderNavigationUsesArtistToDisambiguateDuplicateTrackTitles() {
        val tracks = listOf(
            IndexedUsbTrack(0, UsbTrackItem(1L, "/usb/Rock/same-a.mp3", "same-a.mp3", "/usb/Rock", "Same", "Artist A", "")),
            IndexedUsbTrack(2, UsbTrackItem(3L, "/usb/Rock/next.mp3", "next.mp3", "/usb/Rock", "Next", "Artist B", "")),
            IndexedUsbTrack(4, UsbTrackItem(5L, "/usb/Rock/same-b.mp3", "same-b.mp3", "/usb/Rock", "Same", "Artist B", "")),
            IndexedUsbTrack(6, UsbTrackItem(7L, "/usb/Rock/final.mp3", "final.mp3", "/usb/Rock", "Final", "Artist C", ""))
        )

        assertEquals(
            6,
            resolveUsbNavigationTarget(tracks, "Same", "Artist B", forward = true)?.index
        )
    }

}
