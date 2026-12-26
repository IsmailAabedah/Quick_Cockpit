package com.example.media

import com.example.model.UsbTrackItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbTrackNavigationPolicyTest {
    private val rock = UsbTrackItem(
        11L, "/storage/udisk1/Music/Rock/one.mp3", "one.mp3",
        "/storage/udisk1/Music/Rock", "Intro", "Artist A", "Album A"
    )
    private val jazz = UsbTrackItem(
        12L, "/storage/udisk1/Music/Jazz/intro.mp3", "intro.mp3",
        "/storage/udisk1/Music/Jazz", "Intro", "Artist B", "Album B"
    )

    @Test fun playbackMetadataDisambiguatesRepeatedTitlesByArtistAndAlbum() {
        assertEquals(
            UsbTrackResolution.Match(1),
            resolveUsbPlaybackTrackIndex(listOf(rock, jazz), UsbPlaybackMetadata("Intro", "Artist B", "Album B"))
        )
    }

    @Test fun albumCanDisambiguateWhenArtistMetadataIsMissing() {
        assertEquals(
            UsbTrackResolution.Match(1),
            resolveUsbPlaybackTrackIndex(listOf(rock, jazz), UsbPlaybackMetadata("Intro", "", "Album B"))
        )
    }

    @Test fun indistinguishableRowsAreReportedAmbiguousRatherThanFirstMatch() {
        assertEquals(
            UsbTrackResolution.Ambiguous,
            resolveUsbPlaybackTrackIndex(listOf(rock, jazz), UsbPlaybackMetadata("Intro", "", ""))
        )
    }

    @Test fun mismatchingKnownArtistDoesNotFallBackToAnUnrelatedTitleMatch() {
        assertEquals(
            UsbTrackResolution.NotFound,
            resolveUsbPlaybackTrackIndex(listOf(rock, jazz), UsbPlaybackMetadata("Intro", "Other Artist", ""))
        )
    }

    @Test fun tappedTrackIdentitySurvivesProviderRowReordering() {
        val reordered = listOf(jazz, rock)
        assertEquals(1, resolveUsbTrackIdentityIndex(reordered, rock))
        assertEquals(0, resolveUsbTrackIdentityIndex(reordered, jazz))
    }

    @Test fun removedPathIsRejectedInsteadOfUsingOldIndex() {
        assertNull(resolveUsbTrackIdentityIndex(listOf(rock), rock.copy(path = "/storage/udisk1/Music/Rock/removed.mp3")))
    }

    @Test fun folderResolutionUsesParentThenPathFallback() {
        assertEquals("/storage/udisk1/Music/Rock", resolveUsbTrackFolderPath(rock))
        assertEquals("/storage/udisk1/Music/Jazz", resolveUsbTrackFolderPath(jazz.copy(parentPath = "")))
    }

    @Test fun playbackMetadataMatchesOnlyTheRequestedUniqueLibraryItem() {
        val result = resolveUsbPlaybackTrackIndex(
            listOf(rock, jazz), UsbPlaybackMetadata("intro.mp3", "Artist B", "Album B")
        )
        assertTrue(result is UsbTrackResolution.Match && result.index == 1)
        assertFalse(result is UsbTrackResolution.Match && result.index == 0)
    }

    @Test fun emptyAndNormalizedMetadataKeysAreStable() {
        assertEquals("", playbackMetadataKey(UsbPlaybackMetadata("", "", "")))
        assertEquals(
            playbackMetadataKey(UsbPlaybackMetadata("Intro.mp3", "Artist B", "Album B")),
            playbackMetadataKey(UsbPlaybackMetadata("intro", "artist b", "album b"))
        )
        assertEquals(
            normalizeUsbTrackPath("/storage/udisk1/Music/Jazz/"),
            normalizeUsbTrackPath("\\storage\\udisk1\\Music\\Jazz")
        )
    }

    @Test fun factoryPersianComparatorUsesTheManufacturerLetterRanks() {
        val beh = factoryTrack(2, "/storage/udisk2/Music/ب.mp3", "ب.mp3")
        val peh = factoryTrack(1, "/storage/udisk2/Music/پ.mp3", "پ.mp3")
        assertTrue(compareUsbFactoryPlaylistTracks(beh, peh) < 0)
        assertEquals("04", factoryPersiaSortKey("/storage/udisk2/ب.mp3"))
        assertEquals("05", factoryPersiaSortKey("/storage/udisk2/پ.mp3"))
    }

    @Test fun factoryComparatorPutsPersianPathsBeforeNonPersianPaths() {
        val latin = factoryTrack(1, "/storage/udisk2/Music/Alpha.mp3", "Alpha.mp3")
        val arabic = factoryTrack(2, "/storage/udisk2/Music/أغنية.mp3", "أغنية.mp3")
        assertTrue(compareUsbFactoryPlaylistTracks(arabic, latin) < 0)
    }

    @Test fun factoryComparatorUsesCaseSensitiveFileNameComparisonForNonPersianPaths() {
        val lower = factoryTrack(1, "/storage/udisk2/music/a.mp3", "a.mp3")
        val upper = factoryTrack(2, "/storage/udisk2/music/A.mp3", "A.mp3")
        assertTrue(compareUsbFactoryPlaylistTracks(upper, lower) < 0)
    }

    @Test fun factoryPersianComparisonUsesTheWholePathAndDropsUnmappedCharacters() {
        val first = factoryTrack(1, "/storage/udisk2/أ-folder/z.mp3", "z.mp3")
        val second = factoryTrack(2, "/storage/udisk2/أ-folder/a.mp3", "a.mp3")
        assertEquals(0, compareUsbFactoryPlaylistTracks(first, second))
    }

    @Test fun factoryPlaylistScopesToTheSelectedDriveAndKeepsStableIdOrderForComparatorTies() {
        val laterId = factoryTrack(20, "/storage/udisk2/أ/a.mp3", "a.mp3")
        val earlierId = factoryTrack(10, "/storage/udisk2/أ/b.mp3", "b.mp3")
        val otherDrive = factoryTrack(1, "/storage/udisk1/أ/c.mp3", "c.mp3")
        val queue = buildUsbFactoryPlaylist(listOf(laterId, otherDrive, earlierId), "/storage/udisk2")
        assertEquals(listOf(10L, 20L), queue.map { it.id })
        assertTrue(queue.all {
            resolveUsbMountPathForTrack(it.path, listOf("/storage/udisk2")) == "/storage/udisk2"
        })
    }

    @Test fun factoryPlaylistRejectsRowsWithAConflictingDiskUuid() {
        val valid = factoryTrack(1, "/storage/udisk2/Music/a.mp3", "a.mp3").copy(storageUuid = "UUID-2")
        val stale = factoryTrack(2, "/storage/udisk2/Music/b.mp3", "b.mp3").copy(storageUuid = "UUID-OLD")
        assertEquals(listOf(valid), buildUsbFactoryPlaylist(listOf(valid, stale), "/storage/udisk2", "UUID-2"))
    }

    @Test fun factoryFallbackUuidMatchesTheManufacturerPathRule() {
        assertEquals("_storage_udisk2FFFF-FFFF", factoryFallbackStorageUuid("/storage/udisk2"))
    }

    @Test fun udisk20IsNotTreatedAsAChildOfUdisk2() {
        assertNull(resolveUsbMountPathForTrack("/storage/udisk20/song.mp3", listOf("/storage/udisk2")))
    }

    @Test fun activeDiskCanBeResolvedFromUniqueCurrentMetadataAcrossTwoMountedDrives() {
        val firstDrive = factoryTrack(1, "/storage/udisk1/Music/one.mp3", "one.mp3")
            .copy(title = "Now Playing", artist = "Artist 1", album = "Album 1", storageUuid = "UUID-1")
        val secondDrive = factoryTrack(2, "/storage/udisk2/Music/two.mp3", "two.mp3")
            .copy(title = "Now Playing", artist = "Artist 2", album = "Album 2", storageUuid = "UUID-2")
        assertEquals(
            "/storage/udisk2",
            resolveUsbActiveMountPath(
                listOf("/storage/udisk1", "/storage/udisk2"),
                listOf(firstDrive, secondDrive),
                UsbPlaybackMetadata("Now Playing", "Artist 2", "Album 2"),
                mapOf("/storage/udisk1" to "UUID-1", "/storage/udisk2" to "UUID-2")
            )
        )
    }

    @Test fun activeDiskRemainsUnknownWhenMatchingMetadataSpansBothDrives() {
        val firstDrive = factoryTrack(1, "/storage/udisk1/Music/one.mp3", "one.mp3")
            .copy(title = "Same", artist = "Artist", album = "Album", storageUuid = "UUID-1")
        val secondDrive = factoryTrack(2, "/storage/udisk2/Music/two.mp3", "two.mp3")
            .copy(title = "Same", artist = "Artist", album = "Album", storageUuid = "UUID-2")
        assertNull(
            resolveUsbActiveMountPath(
                listOf("/storage/udisk1", "/storage/udisk2"),
                listOf(firstDrive, secondDrive),
                UsbPlaybackMetadata("Same", "Artist", "Album"),
                mapOf("/storage/udisk1" to "UUID-1", "/storage/udisk2" to "UUID-2")
            )
        )
    }

    @Test fun activeDiskRejectsAnId3UuidThatDoesNotMatchItsMountedVolume() {
        val stale = factoryTrack(1, "/storage/udisk2/Music/one.mp3", "one.mp3")
            .copy(title = "Now Playing", artist = "Artist", album = "Album", storageUuid = "OLD-UUID")
        assertNull(
            resolveUsbActiveMountPath(
                listOf("/storage/udisk1", "/storage/udisk2"),
                listOf(stale),
                UsbPlaybackMetadata("Now Playing", "Artist", "Album"),
                mapOf("/storage/udisk2" to "CURRENT-UUID", "/storage/udisk1" to "UUID-1")
            )
        )
    }

    @Test fun oneMountedDriveUsesTheObservedUdisk2RootEvenWithoutCurrentMetadata() {
        assertEquals(
            "/storage/udisk2",
            resolveUsbActiveMountPath(listOf("/storage/udisk2"), emptyList(), UsbPlaybackMetadata("", "", ""))
        )
    }

    @Test fun manualFactoryNextPreviousPlanIsCyclicForLoopSingleAndOrder() {
        val queue = listOf(
            rock,
            jazz,
            rock.copy(id = 13L, path = "/storage/udisk1/Music/third.mp3", name = "third.mp3", title = "third")
        )
        listOf(UsbFactoryPlayMode.LOOP, UsbFactoryPlayMode.SINGLE, UsbFactoryPlayMode.ORDER).forEach { mode ->
            val plan = resolveUsbTrackSelectionPlan(
                queue,
                UsbPlaybackMetadata("Intro", "Artist A", "Album A"),
                targetIndex = 2,
                playMode = mode
            )
            assertEquals(UsbTrackSelectionPlan.Navigate(0, 2, forward = false, steps = 1), plan)
        }
    }

    @Test fun randomAndUnknownFactoryModesNeverProduceAGuessedSelectionPlan() {
        listOf(UsbFactoryPlayMode.RANDOM, UsbFactoryPlayMode.UNKNOWN).forEach { mode ->
            assertEquals(
                UsbTrackSelectionPlan.PlayModeUnavailable,
                resolveUsbTrackSelectionPlan(
                    listOf(rock, jazz),
                    UsbPlaybackMetadata("Intro", "Artist A", "Album A"),
                    targetIndex = 1,
                    playMode = mode
                )
            )
        }
    }

    @Test fun alreadyCurrentTrackDoesNotRequireFactoryPlayModeKnowledge() {
        assertEquals(
            UsbTrackSelectionPlan.AlreadyCurrent,
            resolveUsbTrackSelectionPlan(
                listOf(rock, jazz),
                UsbPlaybackMetadata("Intro", "Artist A", "Album A"),
                targetIndex = 0,
                playMode = UsbFactoryPlayMode.UNKNOWN
            )
        )
    }

    private fun factoryTrack(id: Long, path: String, name: String) = UsbTrackItem(
        id = id,
        path = path,
        name = name,
        parentPath = path.substringBeforeLast('/'),
        title = name.substringBeforeLast('.'),
        artist = "",
        album = ""
    )
}
