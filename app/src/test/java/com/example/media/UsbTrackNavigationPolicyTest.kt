package com.example.media

import com.example.model.UsbTrackItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbTrackNavigationPolicyTest {
    private val rock = UsbTrackItem(11L, "/storage/udisk1/Music/Rock/one.mp3", "one.mp3", "/storage/udisk1/Music/Rock", "Intro", "Artist A", "Album A")
    private val jazz = UsbTrackItem(12L, "/storage/udisk1/Music/Jazz/intro.mp3", "intro.mp3", "/storage/udisk1/Music/Jazz", "Intro", "Artist B", "Album B")

    @Test fun playbackMetadataDisambiguatesRepeatedTitlesByArtistAndAlbum() {
        assertEquals(UsbTrackResolution.Match(1), resolveUsbPlaybackTrackIndex(listOf(rock,jazz), UsbPlaybackMetadata("Intro","Artist B","Album B")))
    }
    @Test fun albumCanDisambiguateWhenArtistMetadataIsMissing() {
        assertEquals(UsbTrackResolution.Match(1), resolveUsbPlaybackTrackIndex(listOf(rock,jazz), UsbPlaybackMetadata("Intro","","Album B")))
    }
    @Test fun indistinguishableRowsAreReportedAmbiguousRatherThanFirstMatch() {
        assertEquals(UsbTrackResolution.Ambiguous, resolveUsbPlaybackTrackIndex(listOf(rock,jazz), UsbPlaybackMetadata("Intro","","")))
    }
    @Test fun mismatchingKnownArtistDoesNotFallBackToAnUnrelatedTitleMatch() {
        assertEquals(UsbTrackResolution.NotFound, resolveUsbPlaybackTrackIndex(listOf(rock,jazz), UsbPlaybackMetadata("Intro","Other Artist","")))
    }
    @Test fun tappedTrackIdentitySurvivesProviderRowReordering() {
        val reordered = listOf(jazz,rock)
        assertEquals(1, resolveUsbTrackIdentityIndex(reordered,rock))
        assertEquals(0, resolveUsbTrackIdentityIndex(reordered,jazz))
    }
    @Test fun removedPathIsRejectedInsteadOfUsingOldIndex() {
        assertEquals(null, resolveUsbTrackIdentityIndex(listOf(rock),rock.copy(path="/storage/udisk1/Music/Rock/removed.mp3")))
    }
    @Test fun folderResolutionUsesParentThenPathFallback() {
        assertEquals("/storage/udisk1/Music/Rock",resolveUsbTrackFolderPath(rock))
        assertEquals("/storage/udisk1/Music/Jazz",resolveUsbTrackFolderPath(jazz.copy(parentPath="")))
    }
    @Test fun playbackMetadataMatchesOnlyTheRequestedUniqueLibraryItem() {
        val result=resolveUsbPlaybackTrackIndex(listOf(rock,jazz),UsbPlaybackMetadata("intro.mp3","Artist B","Album B"))
        assertTrue(result is UsbTrackResolution.Match && result.index==1)
        assertFalse(result is UsbTrackResolution.Match && result.index==0)
    }
    @Test fun emptyAndNormalizedMetadataKeysAreStable() {
        assertEquals("",playbackMetadataKey(UsbPlaybackMetadata("","","")))
        assertEquals(playbackMetadataKey(UsbPlaybackMetadata("Intro.mp3","Artist B","Album B")),playbackMetadataKey(UsbPlaybackMetadata("intro","artist b","album b")))
        assertEquals(normalizeUsbTrackPath("/storage/udisk1/Music/Jazz/"),normalizeUsbTrackPath("\\storage\\udisk1\\Music\\Jazz"))
    }
}
