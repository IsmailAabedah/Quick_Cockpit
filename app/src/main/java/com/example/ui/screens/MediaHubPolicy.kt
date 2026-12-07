package com.example.ui.screens

import com.example.model.GearPosition
import com.example.model.MediaSourceType
import com.example.model.VehicleState

/**
 * Selects the source shown when the media hub is entered.
 * Auto-detection follows a real supported source; otherwise the user's saved preference wins.
 */
internal fun resolveMediaHubEntrySource(
    autoDetectMediaSource: Boolean,
    preferredMediaSource: MediaSourceType,
    activeSource: MediaSourceType,
    forceUsbMediaTab: Boolean = false
): MediaSourceType {
    if (forceUsbMediaTab) return MediaSourceType.USB_MUSIC
    if (!autoDetectMediaSource) return preferredMediaSource

    return when (activeSource) {
        MediaSourceType.RADIO,
        MediaSourceType.USB_MUSIC,
        MediaSourceType.BLUETOOTH_MUSIC,
        MediaSourceType.PHONE_LINK,
        MediaSourceType.BT_CALL,
        MediaSourceType.VIDEO,
        MediaSourceType.AUX -> activeSource
        else -> preferredMediaSource
    }
}

/**
 * Video and picture apps are only exposed while the car is positively confirmed stationary
 * in Park. Unknown or stale speed/gear signals fail closed.
 */
internal fun canOpenMediaVideo(vehicleState: VehicleState): Boolean {
    return !vehicleState.isInReverse &&
        vehicleState.speedKmh.isLive &&
        vehicleState.speedKmh.value == 0 &&
        vehicleState.gear.isLive &&
        vehicleState.gear.value == GearPosition.P
}


internal data class IndexedUsbTrack(
    val index: Int,
    val track: com.example.model.UsbTrackItem
)

internal fun resolveUsbTrackFolderPath(track: com.example.model.UsbTrackItem): String {
    val providerFolder = track.parentPath.trim().replace('\\', '/').trimEnd('/')
    if (providerFolder.isNotBlank()) return providerFolder

    val filePath = track.path.trim().replace('\\', '/').trimEnd('/')
    val separator = filePath.lastIndexOf('/')
    return if (separator > 0) filePath.substring(0, separator) else ""
}

internal fun buildUsbFolderOptions(
    tracks: List<com.example.model.UsbTrackItem>
): List<String> {
    return tracks
        .map(::resolveUsbTrackFolderPath)
        .distinct()
        .sortedBy { it.lowercase() }
}

internal fun filterUsbTracksByFolder(
    tracks: List<com.example.model.UsbTrackItem>,
    selectedFolderPath: String?
): List<IndexedUsbTrack> {
    return tracks.mapIndexedNotNull { index, track ->
        if (selectedFolderPath == null || resolveUsbTrackFolderPath(track) == selectedFolderPath) {
            IndexedUsbTrack(index, track)
        } else {
            null
        }
    }
}


