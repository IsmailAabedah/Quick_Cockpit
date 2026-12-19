package com.example.data.backup

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class BackupStorageManagerFileTest {

    @Test
    fun automaticFilesystemSnapshotsAreVerifiedAndRetentionTouchesOnlyManagedFiles() {
        val context = RuntimeEnvironment.getApplication()
        val folder = Files.createTempDirectory("qcb-auto-backup-").toFile()
        val archive = File(folder, "source.qcbak")
        val manualBackup = File(folder, "Family-backup.qcbak").apply { writeText("keep") }
        val stalePending = File(folder, "QuickCockpit-Auto-Backup-stale.pending").apply { writeText("stale") }
        val bytes = ByteArrayOutputStream()
        BackupArchiveCodec.write(
            output = bytes,
            appVersion = "1.0.0",
            appVersionCode = 1L,
            createdAtMs = 1_800_000_000_000L,
            payloads = mapOf("settings" to (1 to JSONObject()))
        )
        archive.writeBytes(bytes.toByteArray())

        try {
            val storage = BackupStorageManager(context)
            repeat(7) {
                val created = storage.storeSnapshot(folder, archive, retentionCount = 5)
                assertTrue(created.isFile)
                assertTrue(created.name.startsWith("QuickCockpit-Auto-Backup-"))
                assertTrue(created.name.endsWith(".qcbak"))
                Thread.sleep(3)
            }

            val retained = folder.listFiles()
                .orEmpty()
                .filter { it.isFile && it.name.startsWith("QuickCockpit-Auto-Backup-") && it.name.endsWith(".qcbak") }
            assertEquals(5, retained.size)
            assertTrue(manualBackup.exists())
            assertTrue(archive.exists())
            assertTrue(!stalePending.exists())
        } finally {
            folder.deleteRecursively()
        }
    }
}
