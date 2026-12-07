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
    activeSource: MediaSourceType
): MediaSourceType {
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


internal fun resolveUsbNavigationTarget(
    visibleTracks: List<IndexedUsbTrack>,
    currentTitle: String,
    currentArtist: String,
    forward: Boolean
): IndexedUsbTrack? {
    if (visibleTracks.isEmpty()) return null

    val normalizedTitle = normalizeUsbTrackKey(currentTitle)
    val normalizedArtist = normalizeUsbTrackKey(currentArtist)
    val matchingTracks = if (normalizedTitle.isBlank()) {
        emptyList()
    } else {
        visibleTracks.filter { entry ->
            val track = entry.track
            listOf(track.title, track.name, track.path.substringAfterLast('/'))
                .any { normalizeUsbTrackKey(it) == normalizedTitle }
        }
    }
    val currentTrack = if (matchingTracks.size > 1 && normalizedArtist.isNotBlank()) {
        matchingTracks.firstOrNull {
            normalizeUsbTrackKey(it.track.artist) == normalizedArtist
        } ?: matchingTracks.first()
    } else {
        matchingTracks.firstOrNull()
    }
    val currentPosition = currentTrack?.let(visibleTracks::indexOf) ?: -1
    val targetPosition = when {
        currentPosition < 0 -> if (forward) 0 else visibleTracks.lastIndex
        forward -> (currentPosition + 1) % visibleTracks.size
        else -> (currentPosition - 1 + visibleTracks.size) % visibleTracks.size
    }
    return visibleTracks[targetPosition]
}

private fun normalizeUsbTrackKey(value: String): String {
    return value.trim()
        .replace('\\', '/')
        .substringAfterLast('/')
        .lowercase()
        .replace(Regex("\\\\.(mp3|flac|wav|aac|m4a|ogg|wma|opus|ape)$"), "")
        .replace(Regex("\\\\s+"), " ")
}
