package com.example.data.backup

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class BackupArchiveCodecTest {

    @Test
    fun archiveRoundTripsModuleMetadataAndPayload() {
        val payload = JSONObject().put(
            "entries",
            JSONArray()
                .put(JSONObject().put("key", "language").put("type", "string").put("value", "AR"))
                .put(JSONObject().put("key", "use_24h").put("type", "boolean").put("value", "true"))
        )
        val output = ByteArrayOutputStream()

        val written = BackupArchiveCodec.write(
            output = output,
            appVersion = "1.0.0",
            appVersionCode = 1L,
            createdAtMs = 1_800_000_000_000L,
            payloads = mapOf("settings" to (1 to payload))
        )

        val read = BackupArchiveCodec.read(ByteArrayInputStream(output.toByteArray()))

        assertEquals(written.archiveId, read.archiveId)
        assertEquals(1, read.moduleInfos.size)
        assertEquals("settings", read.moduleInfos.single().id)
        assertEquals(2, read.moduleInfos.single().recordCount)
        assertTrue(BackupJsonEquality.areEqual(payload, read.modulePayloads.getValue("settings")))
        assertEquals(1_800_000_000_000L, read.createdAtMs)
    }

    @Test
    fun rejectsArchiveWithoutManifest() {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("modules/settings.json"))
            zip.write("""{"moduleId":"settings","schemaVersion":1,"payload":{"entries":[]}}""".toByteArray())
            zip.closeEntry()
        }

        val failure = runCatching {
            BackupArchiveCodec.read(ByteArrayInputStream(output.toByteArray()))
        }.exceptionOrNull()

        assertNotNull(failure)
        assertTrue(failure is BackupValidationException)
    }

    @Test
    fun rejectsNonZipInput() {
        val failure = runCatching {
            BackupArchiveCodec.read(ByteArrayInputStream("not a backup".toByteArray()))
        }.exceptionOrNull()

        assertNotNull(failure)
    }

    @Test
    fun rejectsUnsafeArchiveEntryNames() {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("../manifest.json"))
            zip.write("{}".toByteArray())
            zip.closeEntry()
        }

        val failure = runCatching {
            BackupArchiveCodec.read(ByteArrayInputStream(output.toByteArray()))
        }.exceptionOrNull()

        assertNotNull(failure)
        assertTrue(failure is BackupValidationException)
    }

    @Test
    fun jsonEqualityIgnoresObjectKeyOrderButPreservesArrayOrder() {
        val left = JSONObject()
            .put("outer", JSONObject().put("z", 1).put("a", 2))
            .put("items", JSONArray().put("first").put("second"))
        val right = JSONObject()
            .put("items", JSONArray().put("first").put("second"))
            .put("outer", JSONObject().put("a", 2L).put("z", 1L))

        assertTrue(BackupJsonEquality.areEqual(left, right))
        assertTrue(
            !BackupJsonEquality.areEqual(
                JSONArray().put("first").put("second"),
                JSONArray().put("second").put("first")
            )
        )
    }

    @Test
    fun rejectsArchiveWithNoModules() {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(
                JSONObject()
                    .put("format", BackupArchiveCodec.FORMAT)
                    .put("formatVersion", BackupArchiveCodec.FORMAT_VERSION)
                    .put("archiveId", "empty")
                    .put("createdAtMs", 1_800_000_000_000L)
                    .put("appVersion", "1")
                    .put("appVersionCode", 1)
                    .put("modules", JSONArray())
                    .toString()
                    .toByteArray()
            )
            zip.closeEntry()
        }
        val failure = runCatching {
            BackupArchiveCodec.read(ByteArrayInputStream(output.toByteArray()))
        }.exceptionOrNull()
        assertTrue(failure is BackupValidationException)
    }

    @Test
    fun recordCountSupportsTablesAndEntries() {
        val tablePayload = JSONObject().put(
            "tables",
            JSONObject()
                .put("trips", JSONArray().put(JSONObject()).put(JSONObject()))
                .put("fuel_logs", JSONArray().put(JSONObject()))
        )
        val settingsPayload = JSONObject().put("entries", JSONArray().put(JSONObject()))

        assertEquals(3, BackupArchiveCodec.countRecords(tablePayload))
        assertEquals(1, BackupArchiveCodec.countRecords(settingsPayload))
    }
}
