package com.example.ui.components

/**
 * Resolves the one status line shown beneath the track title in the home USB media card.
 * Artist metadata is intentionally not an input: it must never displace or replace playback state.
 */
internal fun resolveUsbMediaCardStatus(
    isMounted: Boolean,
    isPlaying: Boolean,
    liveBadge: String,
    notPlayingLabel: String,
    unavailableLabel: String
): String = when {
    !isMounted -> unavailableLabel
    isPlaying -> liveBadge
    else -> notPlayingLabel
}
