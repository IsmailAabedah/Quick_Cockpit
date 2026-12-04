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
