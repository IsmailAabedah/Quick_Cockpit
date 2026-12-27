package com.example.media

import com.example.model.UsbTrackItem
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UsbLocalLibraryRepositoryTest {
    @Test
    fun scanDiscoversAudioRecursivelyAcrossMountsAndKeepsDuplicateNamesDistinct() = runBlocking {
        val firstRoot = Files.createTempDirectory("usb-first-").toFile()
        val secondRoot = Files.createTempDirectory("usb-second-").toFile()
        try {
            val firstSong = File(firstRoot, "Rock/Shared.mp3").apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(1, 2, 3))
            }
            val secondSong = File(secondRoot, "Jazz/Shared.mp3").apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(4, 5, 6))
            }
            File(firstRoot, "Rock/readme.txt").writeText("not audio")
            val tracks = scanUsbAudioFiles(
                listOf(firstRoot.absolutePath, secondRoot.absolutePath),
                providerTracks = emptyList()
            )
            assertEquals(2, tracks.size)
            assertEquals(2, tracks.map { it.path }.distinct().size)
            assertEquals(setOf(firstSong.canonicalPath, secondSong.canonicalPath), tracks.map { it.path }.toSet())
            assertTrue(tracks.all { it.title == "Shared" })
            assertTrue(tracks.all { it.artist.isEmpty() && it.album.isEmpty() })
        } finally {
            firstRoot.deleteRecursively()
            secondRoot.deleteRecursively()
        }
    }

    @Test
    fun providerMetadataEnrichesButDoesNotRemoveLocalFiles() = runBlocking {
        val root = Files.createTempDirectory("usb-metadata-").toFile()
        try {
            val song = File(root, "Songs/Track.mp3").apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(1, 2, 3))
            }
            val provider = UsbTrackItem(
                id = 91L,
                path = song.canonicalPath,
                name = song.name,
                parentPath = song.parentFile?.path.orEmpty(),
                title = "ID3 title",
                artist = "Artist",
                album = "Album",
                storageUuid = "test-volume"
            )
            val tracks = scanUsbAudioFiles(listOf(root.absolutePath), listOf(provider))
            assertEquals(1, tracks.size)
            assertEquals("ID3 title", tracks.single().title)
            assertEquals("Artist", tracks.single().artist)
            assertEquals("Album", tracks.single().album)
            assertEquals("test-volume", tracks.single().storageUuid)
        } finally {
            root.deleteRecursively()
        }
    }
}
