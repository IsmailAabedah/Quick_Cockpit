package com.example.model

enum class MediaSourceType(val logicSourceId: Int) {
    RADIO(0),
    USB_MUSIC(1),
    VIDEO(2),
    BLUETOOTH_MUSIC(3),
    AUX(11),
    PHONE_LINK(12),
    BT_CALL(13),
    VOICE(14),
    THIRD_PARTY(15),
    NONE(4096),
    UNKNOWN(-1);

    companion object {
        fun fromLogicId(id: Int): MediaSourceType = when (id) {
            0 -> RADIO
            1, 9 -> USB_MUSIC
            2, 10 -> VIDEO
            3, 4099 -> BLUETOOTH_MUSIC
            11 -> AUX
            12 -> PHONE_LINK
            13 -> BT_CALL
            14 -> VOICE
            4, 5, 6, 7, 8, 15 -> THIRD_PARTY
            4096 -> NONE
            else -> UNKNOWN
        }
    }
}

enum class BluetoothConnectionStatus {
    UNKNOWN,
    CONNECTED,
    DISCONNECTED
}

/**
 * Prefer the field-tested system broker. Use the bt_connected setting only as a fallback
 * when the broker has not produced a current value.
 */
fun resolveBluetoothConnectionStatus(
    brokerConnected: Boolean?,
    settingsStatus: BluetoothConnectionStatus
): BluetoothConnectionStatus = when (brokerConnected) {
    true -> BluetoothConnectionStatus.CONNECTED
    false -> BluetoothConnectionStatus.DISCONNECTED
    null -> settingsStatus
}

enum class BtCallPhase {
    UNKNOWN,
    IDLE,
    OUTGOING_OR_ACTIVE,
    ENDED
}

data class UsbTrackItem(
    val id: Long,
    val path: String,
    val name: String,
    val parentPath: String,
    val title: String,
    val artist: String,
    val album: String,
    val storageUuid: String = ""
)

data class RadioState(
    val isActive: Boolean = false,
    val band: Int = 0, // 0 = FM, 3 = AM
    val frequencyRaw: Int = 0, // e.g. 10510 = 105.10 MHz
    val stationName: String = "",
    val radioText: String = "",
    val signalLevel: Int = 0,
    val isSignalLevelAvailable: Boolean = false,
    val hasSignal: Boolean = false,
    val isScanning: Boolean = false,
    val isSeeking: Boolean = false,
    val isAutoScanning: Boolean = false,
    val isPlaying: Boolean = false,
    val isAvailable: Boolean = false,
    val isLoc: Boolean = false,
    val isStereoEnabled: Boolean = false,
    val isStereo: Boolean = false,
    val isRdsEnabled: Boolean = false,
    val afState: Int = 0,
    val taEnabled: Boolean = false,
    val pty: Int = 0,
    val hasTrafficProgramme: Boolean = false
) {
    val formattedFrequency: String
        get() = when {
            frequencyRaw <= 0 -> "--"
            band == 0 -> String.format(java.util.Locale.US, "%.1f FM", frequencyRaw / 100.0)
            else -> "$frequencyRaw kHz AM"
        }
}

data class MediaState(
    val activeSource: MediaSourceType = MediaSourceType.NONE,
    val rawLogicSourceId: Int = 4096,
    val rawThirdSourceId: Int = 4096,
    val mcuSourceId: Int? = null,
    val hasAudioFocus: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val usbMounted: Boolean = false,
    val usbMountPath: String = "",
    val usbTracks: List<UsbTrackItem> = emptyList(),
    val btConnected: Boolean = false,
    val btDeviceName: String = "",
    val btCallPhase: BtCallPhase = BtCallPhase.UNKNOWN,
    val easyConnMirrorActive: Boolean = false,
    val easyConnLinkActive: Boolean = false,
    val radio: RadioState = RadioState(),
    val updatedAtMs: Long = 0L,
    val btControlAvailable: Boolean = false,
    val btControlProbeComplete: Boolean = false,
    val btPlaybackStateKnown: Boolean = false,
    val btPlaybackStateAssumed: Boolean = false,
    val btMutedAssumed: Boolean? = null,
    val streamMusicVolume: Int = 0,
    val streamMusicMaxVolume: Int = 0,
    val btConnectionStatus: BluetoothConnectionStatus = BluetoothConnectionStatus.UNKNOWN,
    val usbLocalPlaybackActive: Boolean = false,
    val usbLocalPlaybackPreparing: Boolean = false,
    val usbLocalWantsPlayback: Boolean = false,
    val usbLocalTrackPath: String = "",
    val usbLocalPositionMs: Long = 0L,
    val usbLocalDurationMs: Long = 0L,
    val usbLocalQueueCount: Int = 0,
    val usbLocalQueueTracks: List<UsbTrackItem> = emptyList(),
    val usbLocalQueueIndex: Int = -1,
    val usbLocalPlaybackError: String = "",
    val usbLocalQueueMode: String = "REPEAT_ALL",
    val usbLocalTracks: List<UsbTrackItem> = emptyList(),
    val usbLocalLibraryReady: Boolean = false,
    val usbLocalLibraryScanning: Boolean = false,
    /** App-scoped browser selection; retained when MediaHub is removed from composition. */
    val usbSelectedFolderPath: String? = null
)

data class McuAudioSettings(
    val volume: Int = 10,
    val isMuted: Boolean = false,
    val isLoudness: Boolean = false,
    val isBeepEnabled: Boolean = true,
    val beepVolume: Int = 2,
    val bass: Int = 7,
    val mid: Int = 7,
    val treble: Int = 7,
    val balance: Int = 7,
    val fade: Int = 7,
    val gpsVolume: Int = 10,
    val ttsVolume: Int = 8,
    val btVolume: Int = 12,
    val screenBrightness: Int = 190,
    val isMcuReachable: Boolean = false,
    /** Increments on each confirmed Domain 2 read so controls can discard rejected optimistic values. */
    val stateRevision: Long = 0L
)
