package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class MediaCardLabelPolicyTest {

    @Test
    fun mountedPlayingUsbAlwaysShowsLiveStatus() {
        assertEquals(
            "مباشر",
            resolveUsbMediaCardStatus(
                isMounted = true,
                isPlaying = true,
                liveBadge = "مباشر",
                notPlayingLabel = "متوقف مؤقتاً",
                unavailableLabel = "غير متاح"
            )
        )
    }

    @Test
    fun mountedPausedUsbShowsNotPlayingStatusEvenWhenArtistMetadataExists() {
        // Artist ID3 data is deliberately absent from the status policy.
        assertEquals(
            "متوقف مؤقتاً",
            resolveUsbMediaCardStatus(
                isMounted = true,
                isPlaying = false,
                liveBadge = "مباشر",
                notPlayingLabel = "متوقف مؤقتاً",
                unavailableLabel = "غير متاح"
            )
        )
    }

    @Test
    fun unmountedUsbShowsUnavailableInsteadOfStalePlaybackState() {
        assertEquals(
            "غير متاح",
            resolveUsbMediaCardStatus(
                isMounted = false,
                isPlaying = false,
                liveBadge = "مباشر",
                notPlayingLabel = "متوقف مؤقتاً",
                unavailableLabel = "غير متاح"
            )
        )
    }

    @Test
    fun unmountedUsbTakesPriorityOverAnOutdatedPlayingFlag() {
        assertEquals(
            "غير متاح",
            resolveUsbMediaCardStatus(
                isMounted = false,
                isPlaying = true,
                liveBadge = "مباشر",
                notPlayingLabel = "متوقف مؤقتاً",
                unavailableLabel = "غير متاح"
            )
        )
    }

    @Test
    fun statusUsesTheLocalizedLabelsWithoutInventingFallbackText() {
        assertEquals(
            "LIVE",
            resolveUsbMediaCardStatus(
                isMounted = true,
                isPlaying = true,
                liveBadge = "LIVE",
                notPlayingLabel = "Paused",
                unavailableLabel = "N/A"
            )
        )
        assertEquals(
            "Paused",
            resolveUsbMediaCardStatus(
                isMounted = true,
                isPlaying = false,
                liveBadge = "LIVE",
                notPlayingLabel = "Paused",
                unavailableLabel = "N/A"
            )
        )
        assertEquals(
            "N/A",
            resolveUsbMediaCardStatus(
                isMounted = false,
                isPlaying = false,
                liveBadge = "LIVE",
                notPlayingLabel = "Paused",
                unavailableLabel = "N/A"
            )
        )
    }
}
