package com.example.media

import android.view.KeyEvent
import com.example.model.BtCallPhase
import com.example.model.MediaSourceType

/** Supported meanings of media-button codes emitted by the ZhongHong Logic service. */
internal enum class LogicMediaButtonAction {
    NEXT, PREVIOUS, PLAY_PAUSE, PLAY, PAUSE, IGNORE
}

/**
 * Key meanings verified against the factory MediaCtrlManager.
 * Codes 89/90 are rewind/fast-forward, not track skips; the exported USB AIDL has no matching
 * operations, so they are ignored rather than aliased to NEXT/PREVIOUS. Key 86 is a no-op.
 */
internal fun resolveLogicMediaButtonAction(keyCode: Int): LogicMediaButtonAction = when (keyCode) {
    KeyEvent.KEYCODE_MEDIA_NEXT, 87 -> LogicMediaButtonAction.NEXT
    KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88 -> LogicMediaButtonAction.PREVIOUS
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
