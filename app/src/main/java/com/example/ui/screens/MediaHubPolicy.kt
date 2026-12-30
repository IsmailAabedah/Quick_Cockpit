package com.example.ui.screens

import com.example.model.GearPosition
import com.example.media.resolveUsbTrackFolderPath
import com.example.media.normalizeUsbTrackPath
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


internal fun tabIndexForSource(source: MediaSourceType): Int? = when (source) {
    MediaSourceType.RADIO -> 0
    MediaSourceType.USB_MUSIC -> 1
    MediaSourceType.BLUETOOTH_MUSIC,
    MediaSourceType.PHONE_LINK,
    MediaSourceType.BT_CALL -> 2
    MediaSourceType.AUX -> 3
    MediaSourceType.VIDEO -> 4
    else -> null
}

internal data class MediaHubTabSelection(
    val selectedTab: Int,
    val pendingRequestedTab: Int?
)

/**
 * A manually selected media tab stays visible until the requested source is actually settled.
 *
 * USB is special: Logic source 1 is only the factory USB bridge used while taking over from
 * Bluetooth. The local USB page is confirmed only after the app owns source 15 and MediaState
 * exposes that verified owner. Conversely, a destination source ID is not enough to release
 * another tab request while the local USB owner still controls the player.
 */
internal fun reconcileMediaHubTabSelection(
    currentSelectedTab: Int,
    pendingRequestedTab: Int?,
    activeSource: MediaSourceType,
    rawLogicSourceId: Int,
    usbLocalPlaybackActive: Boolean
): MediaHubTabSelection {
    if (pendingRequestedTab == null) {
        return MediaHubTabSelection(
            selectedTab = tabIndexForSource(activeSource) ?: currentSelectedTab,
            pendingRequestedTab = null
        )
    }

    val destinationConfirmed = when (pendingRequestedTab) {
        0 -> rawLogicSourceId == 0 &&
            !usbLocalPlaybackActive &&
            activeSource == MediaSourceType.RADIO
        1 -> rawLogicSourceId == 15 &&
            usbLocalPlaybackActive &&
            activeSource == MediaSourceType.USB_MUSIC
        2 -> rawLogicSourceId in setOf(3, 4099) &&
            !usbLocalPlaybackActive &&
            activeSource == MediaSourceType.BLUETOOTH_MUSIC
        3 -> rawLogicSourceId == 11 &&
            !usbLocalPlaybackActive &&
            activeSource == MediaSourceType.AUX
        else -> false
    }

    return if (destinationConfirmed) {
        MediaHubTabSelection(
            selectedTab = pendingRequestedTab,
            pendingRequestedTab = null
        )
    } else {
        MediaHubTabSelection(
            selectedTab = pendingRequestedTab,
            pendingRequestedTab = pendingRequestedTab
        )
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

internal fun buildUsbFolderOptions(
    tracks: List<com.example.model.UsbTrackItem>
): List<String> {
    val folders = LinkedHashSet<String>()
    tracks.forEach { track ->
        var current = normalizeUsbTrackPath(resolveUsbTrackFolderPath(track))
        while (current.isNotBlank()) {
            folders += current
            val leaf = current.substringAfterLast('/')
            if (leaf.matches(Regex("udisk\\d+|usb(?:[\\w-]+)?|usbotg", RegexOption.IGNORE_CASE))) break
            val parent = current.substringBeforeLast('/', "")
            if (parent.isBlank() || parent == current) break
            current = parent
        }
    }
    return folders.sortedBy { it.lowercase() }
}

internal fun filterUsbTracksByFolder(
    tracks: List<com.example.model.UsbTrackItem>,
    selectedFolderPath: String?
): List<IndexedUsbTrack> {
    val selectedRoot = selectedFolderPath?.let(::normalizeUsbTrackPath)
    return tracks.mapIndexedNotNull { index, track ->
        val folder = normalizeUsbTrackPath(resolveUsbTrackFolderPath(track))
        val isInTree = selectedRoot == null || folder == selectedRoot ||
            folder.startsWith(selectedRoot.trimEnd('/') + "/")
        if (isInTree) IndexedUsbTrack(index, track) else null
    }
}


