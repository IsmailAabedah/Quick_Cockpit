package com.example.media

import android.view.KeyEvent

/** Supported meanings of media-button codes emitted by the ZhongHong Logic service. */
internal enum class LogicMediaButtonAction {
    NEXT, PREVIOUS, PLAY_PAUSE, PLAY, PAUSE, IGNORE
}

/**
 * Key meanings verified against the factory MediaCtrlManager.
 * Rewind/fast-forward (89/90) and key 86 are deliberately ignored because the factory
 * USB handler does not map them to NEXT/PREVIOUS/STOP.
 */
internal fun resolveLogicMediaButtonAction(keyCode: Int): LogicMediaButtonAction = when (keyCode) {
    KeyEvent.KEYCODE_MEDIA_NEXT, 87 -> LogicMediaButtonAction.NEXT
    KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88 -> LogicMediaButtonAction.PREVIOUS
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> LogicMediaButtonAction.PLAY_PAUSE
    KeyEvent.KEYCODE_MEDIA_PLAY -> LogicMediaButtonAction.PLAY
    KeyEvent.KEYCODE_MEDIA_PAUSE -> LogicMediaButtonAction.PAUSE
    else -> LogicMediaButtonAction.IGNORE
}
