package com.example.media

import android.view.KeyEvent
import com.example.model.BtCallPhase
import com.example.model.MediaSourceType

/** Supported meanings of media-button codes emitted by the ZhongHong Logic service. */
internal enum class LogicMediaButtonAction {
    NEXT, PREVIOUS, PLAY_PAUSE, PLAY, PAUSE, IGNORE
}

/**
 * Key meanings verified against the factory source and the vehicle's Domain 2 callback capture.
 *
 * USB/Bluetooth use standard 87=NEXT and 88=PREVIOUS. In Radio, the head unit reports the same
 * physical steering buttons as vendor key codes 113=NEXT and 114=PREVIOUS. Those two values are
 * handled only while the live source policy confirms Radio. Codes 89/90 are FF/RW and stay ignored.
 * Key 86 remains a no-op in this launcher transport path.
 */
internal fun resolveLogicMediaButtonAction(
    keyCode: Int,
    radioSourceActive: Boolean = false
): LogicMediaButtonAction = when (keyCode) {
    KeyEvent.KEYCODE_MEDIA_NEXT, 87 -> LogicMediaButtonAction.NEXT
    KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88 -> LogicMediaButtonAction.PREVIOUS
    113 -> if (radioSourceActive) LogicMediaButtonAction.NEXT else LogicMediaButtonAction.IGNORE
    114 -> if (radioSourceActive) LogicMediaButtonAction.PREVIOUS else LogicMediaButtonAction.IGNORE
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> LogicMediaButtonAction.PLAY_PAUSE
    KeyEvent.KEYCODE_MEDIA_PLAY -> LogicMediaButtonAction.PLAY
    KeyEvent.KEYCODE_MEDIA_PAUSE -> LogicMediaButtonAction.PAUSE
    else -> LogicMediaButtonAction.IGNORE
}

/**
 * Resolve a Logic callback against the authoritative, synchronous Logic snapshot.
 * The callback's extra/sourceId field is intentionally excluded because its meaning is unverified.
 */
internal fun resolveLogicMediaButtonSource(
    logicSourceId: Int,
    thirdSourceId: Int,
    callPhase: BtCallPhase,
    fallbackSource: MediaSourceType
): MediaSourceType {
    if (thirdSourceId == 13 || callPhase == BtCallPhase.OUTGOING_OR_ACTIVE) {
        return MediaSourceType.BT_CALL
    }
    return when (val source = MediaSourceType.fromLogicId(logicSourceId)) {
        MediaSourceType.NONE, MediaSourceType.UNKNOWN -> fallbackSource
        else -> source
    }
}
