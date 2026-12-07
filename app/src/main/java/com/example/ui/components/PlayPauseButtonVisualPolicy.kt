package com.example.ui.components

/**
 * Bluetooth playback state is not externally observable on this head unit.
 * Its transport button must therefore remain neutral, regardless of any
 * locally assumed or stale isPlaying value. Other media sources retain the
 * normal state-dependent Play/Pause icon.
 */
internal enum class PlayPauseButtonVisual {
    NEUTRAL,
    PLAY,
    PAUSE
}

internal fun resolvePlayPauseButtonVisual(
    isPlaying: Boolean,
    neutralForSource: Boolean
): PlayPauseButtonVisual = when {
    neutralForSource -> PlayPauseButtonVisual.NEUTRAL
    isPlaying -> PlayPauseButtonVisual.PAUSE
    else -> PlayPauseButtonVisual.PLAY
}
