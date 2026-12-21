package com.example.ui.components

import java.lang.Character

internal data class UsbMediaCardLabels(
    val artistSubtitle: String,
    val playbackBadge: String?
)

/**
 * Keeps an actual artist subtitle, but removes a second copy of the localized playback
 * badge when USB ID3 metadata contains the same visible text.
 *
 * Unicode FORMAT characters are ignored only for comparison because ID3 metadata may
 * include invisible bidi marks/isolates. The playback-state badge remains independent.
 */
internal fun resolveUsbMediaCardLabels(
    artistSubtitle: String,
    liveBadge: String,
    isPlaying: Boolean
): UsbMediaCardLabels {
    fun comparableText(value: String): String = value.trim().filterNot { character ->
        Character.getType(character) == Character.FORMAT.toInt()
    }

    val normalizedArtist = comparableText(artistSubtitle)
    val normalizedBadge = comparableText(liveBadge)
    val isDuplicateBadge = normalizedArtist.isNotEmpty() && normalizedArtist == normalizedBadge

    return UsbMediaCardLabels(
        artistSubtitle = if (isDuplicateBadge) "" else artistSubtitle,
        playbackBadge = liveBadge.takeIf { isPlaying }
    )
}
