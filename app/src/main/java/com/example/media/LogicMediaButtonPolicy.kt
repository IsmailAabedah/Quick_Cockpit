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
 * Codes 89/90 are rewind/fast-forward, not track skips, so they remain ignored for USB/Bluetooth.
 * The Radio tuner has no track timeline; when Radio owns the source, map these two keys to the
 * equivalent previous/next station operation. Key 86 remains a no-op.
 */
internal fun resolveLogicMediaButtonAction(
    keyCode: Int,
    radioSourceActive: Boolean = false
): LogicMediaButtonAction = when (keyCode) {
    KeyEvent.KEYCODE_MEDIA_NEXT, 87 -> LogicMediaButtonAction.NEXT
    KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88 -> LogicMediaButtonAction.PREVIOUS
    // ZhongHong may report the radio seek keys as Android FF/RW (90/89).
    // Interpret them as station NEXT/PREVIOUS only while Radio owns the source.
    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ->
        if (radioSourceActive) LogicMediaButtonAction.NEXT else LogicMediaButtonAction.IGNORE
    KeyEvent.KEYCODE_MEDIA_REWIND ->
        if (radioSourceActive) LogicMediaButtonAction.PREVIOUS else LogicMediaButtonAction.IGNORE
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
