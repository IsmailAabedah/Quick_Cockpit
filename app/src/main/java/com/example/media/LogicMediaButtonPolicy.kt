package com.example.media

import android.view.KeyEvent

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
