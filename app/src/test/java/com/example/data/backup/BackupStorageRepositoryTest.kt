package com.example.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class BackupStorageRepositoryTest {

    @Test
    fun appPrivateRootIsAvailableWithoutSharedStoragePermission() {
        val context = RuntimeEnvironment.getApplication()
        val repository = BackupStorageRepository(context)

        val root = repository.roots().firstOrNull { it.id == "app_private" }

        assertNotNull(root)
        val resolved = repository.resolveDirectory("app_private", "")
        assertEquals(root!!.directory.canonicalPath, resolved.canonicalPath)
        assertTrue(repository.probeWriteAccess(resolved))
    }

    @Test
    fun directoryListingIncludesOnlySupportedBackupFilesAndFolders() {
        val context = RuntimeEnvironment.getApplication()
        val repository = BackupStorageRepository(context)
        val root = repository.roots().first { it.id == "app_private" }
        val directory = File(root.directory, "listing-test").apply { mkdirs() }
        val archive = File(directory, "restore.qcbak").apply { writeText("archive") }
        val legacyZip = File(directory, "legacy.ZIP").apply { writeText("zip") }
        val legacyJson = File(directory, "legacy.json").apply { writeText("{}") }
        val ignored = File(directory, "notes.txt").apply { writeText("ignore") }
        val hidden = File(directory, ".hidden.qcbak").apply { writeText("ignore") }
        File(directory, "nested").mkdirs()

        try {
            val entries = repository.listEntries("app_private", "listing-test")
            assertEquals(
                listOf("nested", "legacy.json", "legacy.ZIP", "restore.qcbak"),
                entries.map { it.file.name }
            )
            assertTrue(entries.first().isDirectory)
            assertFalse(entries.last().isDirectory)
            assertTrue(ignored.exists())
            assertTrue(hidden.exists())
            assertTrue(archive.exists())
            assertTrue(legacyZip.exists())
            assertTrue(legacyJson.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun manualBackupNameIsSanitizedAndNeverOverwritesAnExistingFile() {
        val context = RuntimeEnvironment.getApplication()
        val repository = BackupStorageRepository(context)
        val root = repository.roots().first { it.id == "app_private" }

        val destination = repository.createManualBackupFile(
            root.directory,
            "  Family:/Backup?.qcbak  "
        )
        assertEquals("Family__Backup_.qcbak", destination.name)
        assertFalse(destination.exists())

        assertTrue(destination.createNewFile())
        val duplicate = runCatching {
            repository.createManualBackupFile(root.directory, destination.name)
        }.exceptionOrNull()
        assertNotNull(duplicate)
        destination.delete()
    }

    @Test
    fun createsVerifiedChildFolderAndListsIt() {
        val context = RuntimeEnvironment.getApplication()
        val repository = BackupStorageRepository(context)
        val root = repository.roots().first { it.id == "app_private" }
        val parent = File(root.directory, "folder-create-test").apply { mkdirs() }

        try {
            val created = repository.createDirectory("app_private", "folder-create-test", "نسخ السيارة")
            assertTrue(created.isDirectory)
            assertEquals(parent.canonicalFile, created.canonicalFile.parentFile)
            assertTrue(repository.listEntries("app_private", "folder-create-test").any {
                it.isDirectory && it.file.name == "نسخ السيارة"
            })
            assertTrue(repository.probeWriteAccess(created))
        } finally {
            parent.deleteRecursively()
        }
    }

    @Test
    fun rejectsDuplicateTraversalAndUnsafeFolderNamesWithoutCreatingOutsideRoot() {
        val context = RuntimeEnvironment.getApplication()
        val repository = BackupStorageRepository(context)
        val root = repository.roots().first { it.id == "app_private" }
        val parent = File(root.directory, "folder-create-guards").apply { mkdirs() }

        try {
            val created = repository.createDirectory("app_private", "folder-create-guards", "Backups")
            assertNotNull(runCatching {
                repository.createDirectory("app_private", "folder-create-guards", "Backups")
            }.exceptionOrNull())

            listOf("", ".", "..", ".hidden", "../outside", "nested/folder", "nested\\\\folder").forEach { invalidName ->
                assertNotNull(
                    "Folder name should be rejected: '$invalidName'",
                    runCatching {
                        repository.createDirectory("app_private", "folder-create-guards", invalidName)
                    }.exceptionOrNull()
                )
            }
            assertTrue(created.isDirectory)
            assertFalse(File(root.directory, "outside").exists())
        } finally {
            parent.deleteRecursively()
        }
    }


    @Test
    fun backupDestinationPersistsAStableRootAndRelativePathAndDetectsMissingFolders() {
        val context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("quick_cockpit_backup_settings", android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        val store = BackupSettingsStore(context)

        val availableLocation = BackupLocation("app_private", "")
        store.setDestination(availableLocation)

        assertEquals(availableLocation, store.destinationLocation())
        assertTrue(store.hasConfiguredDestination())
        assertTrue(store.isDestinationAvailable())

        val missingLocation = BackupLocation("app_private", "not-created")
        store.setDestination(missingLocation)

        assertEquals(missingLocation, BackupSettingsStore(context).destinationLocation())
        assertFalse(store.isDestinationAvailable())
    }

    @Test
    fun backupLocationRejectsAbsoluteAndTraversalPaths() {
        assertNotNull(runCatching { BackupLocation("usb1", "../private") }.exceptionOrNull())
        assertNotNull(runCatching { BackupLocation("usb1", "/storage/emulated/0") }.exceptionOrNull())
        assertNotNull(runCatching { BackupLocation("../usb1", "folder") }.exceptionOrNull())
        assertEquals(BackupLocation("usb1", "Backups/Car"), BackupLocation("usb1", "Backups/Car"))
    }

    @Test
    fun canonicalContainmentRejectsSiblingDirectoriesAndAcceptsDescendants() {
        val parent = Files.createTempDirectory("qcb-root-").toFile()
        val nested = File(parent, "folder").apply { mkdirs() }
        val sibling = File(parent.parentFile, parent.name + "-outside").apply { mkdirs() }
        try {
            assertTrue(BackupStorageRepository.isPathWithin(parent, nested))
            assertFalse(BackupStorageRepository.isPathWithin(parent, sibling))
            assertFalse(
                BackupStorageRepository.isPathWithin(
                    parent,
                    File(parent, "../outside")
                )
            )
        } finally {
            parent.deleteRecursively()
            sibling.deleteRecursively()
        }
    }
}
