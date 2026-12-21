package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaCardLabelPolicyTest {

    @Test
    fun usbArtistSubtitleThatRepeatsLiveBadgeIsRemovedButPlaybackBadgeRemains() {
        val labels = resolveUsbMediaCardLabels(
            artistSubtitle = "مباشر",
            liveBadge = "مباشر",
            isPlaying = true
        )

        assertEquals("", labels.artistSubtitle)
        assertEquals("مباشر", labels.playbackBadge)
    }

    @Test
    fun bidiFormattedUsbArtistSubtitleThatLooksLikeLiveBadgeIsRemoved() {
        val labels = resolveUsbMediaCardLabels(
            artistSubtitle = "\u200Fمباشر\u200E",
            liveBadge = "مباشر",
            isPlaying = true
        )

        assertEquals("", labels.artistSubtitle)
        assertEquals("مباشر", labels.playbackBadge)
    }

    @Test
    fun realArtistNameRemainsVisibleAlongsidePlaybackBadge() {
        val labels = resolveUsbMediaCardLabels(
            artistSubtitle = "أم كلثوم",
            liveBadge = "مباشر",
            isPlaying = true
        )

        assertEquals("أم كلثوم", labels.artistSubtitle)
        assertEquals("مباشر", labels.playbackBadge)
    }

    @Test
    fun missingArtistShowsOnlyPlaybackBadgeWhilePlaying() {
        val labels = resolveUsbMediaCardLabels(
            artistSubtitle = "",
            liveBadge = "مباشر",
            isPlaying = true
        )

        assertEquals("", labels.artistSubtitle)
        assertEquals("مباشر", labels.playbackBadge)
    }

    @Test
    fun pausedUsbTrackDoesNotShowPlaybackBadgeAndKeepsActualArtist() {
        val labels = resolveUsbMediaCardLabels(
            artistSubtitle = "أم كلثوم",
            liveBadge = "مباشر",
            isPlaying = false
        )

        assertEquals("أم كلثوم", labels.artistSubtitle)
        assertNull(labels.playbackBadge)
    }
}
