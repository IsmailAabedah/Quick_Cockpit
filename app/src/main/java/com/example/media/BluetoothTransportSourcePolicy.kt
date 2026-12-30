package com.example.media

import com.example.model.MediaSourceType

/**
 * Guards Bluetooth transport/source transitions against unnecessary audio-focus churn.
 *
 * Logic source 3 is the confirmed focused Bluetooth route. Source 4099 is still the Bluetooth
 * route, but without confirmed focus, so it must go through the existing A2DP recovery path.
 */
internal object BluetoothTransportSourcePolicy {

    fun canDispatchDirectly(
        logicSourceId: Int?,
        hasLocalUsbLease: Boolean
    ): Boolean = logicSourceId == BLUETOOTH_SOURCE_WITH_FOCUS && !hasLocalUsbLease

    fun isBluetoothTargetAlreadySelected(
        target: MediaSourceType,
        previous: MediaSourceType,
        logicSourceId: Int?
    ): Boolean {
        if (target != MediaSourceType.BLUETOOTH_MUSIC) return false
        return logicSourceId == BLUETOOTH_SOURCE_WITH_FOCUS ||
            logicSourceId == BLUETOOTH_SOURCE_WITHOUT_FOCUS ||
            (logicSourceId == null && previous == MediaSourceType.BLUETOOTH_MUSIC)
    }

    fun requiresCompetingAppSilence(
        target: MediaSourceType,
        previous: MediaSourceType,
        bluetoothTargetAlreadySelected: Boolean,
        audioManagerMusicActive: Boolean
    ): Boolean {
        val targetUsesFactoryMusicOwnership = target == MediaSourceType.RADIO ||
            target == MediaSourceType.USB_MUSIC ||
            target == MediaSourceType.BLUETOOTH_MUSIC ||
            target == MediaSourceType.AUX
        if (!targetUsesFactoryMusicOwnership || bluetoothTargetAlreadySelected) return false

        return previous == MediaSourceType.THIRD_PARTY ||
            previous == MediaSourceType.VIDEO ||
            audioManagerMusicActive
    }

    private const val BLUETOOTH_SOURCE_WITH_FOCUS = 3
    private const val BLUETOOTH_SOURCE_WITHOUT_FOCUS = 4099
}
