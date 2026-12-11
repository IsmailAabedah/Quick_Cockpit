package com.example.data.backup

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

internal class ArchiveCloseShieldOutputStream(output: OutputStream) : FilterOutputStream(output) {
    override fun close() {
        flush()
    }
}

internal object BackupArchiveCodec {
    const val FORMAT = "quick-cockpit-archive"
    const val FORMAT_VERSION = 1
    const val MAX_ARCHIVE_BYTES = 128L * 1024L * 1024L
    const val MAX_ENTRY_BYTES = 32L * 1024L * 1024L
    const val MAX_ENTRIES = 64

    data class WrittenArchive(
        val archiveId: String,
        val createdAtMs: Long,
        val infos: List<BackupModuleInfo>
    )

    fun write(
        output: OutputStream,
        appVersion: String,
        appVersionCode: Long,
        createdAtMs: Long,
        payloads: Map<String, Pair<Int, JSONObject>>
    ): WrittenArchive {
        require(payloads.size <= MAX_ENTRIES - 1) { "Too many archive modules" }
        val archiveId = UUID.randomUUID().toString()
        val totalBytes = payloads.values.sumOf { it.second.toString().toByteArray(Charsets.UTF_8).size.toLong() }
        require(totalBytes <= MAX_ARCHIVE_BYTES) { "Backup data exceeds the supported size" }

        val entries = LinkedHashMap<String, ByteArray>()
        val infos = mutableListOf<BackupModuleInfo>()
        payloads.toSortedMap().forEach { (id, versionAndPayload) ->
            require(id.matches(Regex("[a-z][a-z0-9_]{1,63}"))) { "Invalid module id" }
            val (schemaVersion, payload) = versionAndPayload
            require(schemaVersion > 0) { "Invalid module schema version" }
            val root = JSONObject()
                .put("moduleId", id)
                .put("schemaVersion", schemaVersion)
                .put("payload", payload)
            val bytes = root.toString().toByteArray(Charsets.UTF_8)
            require(bytes.size.toLong() <= MAX_ENTRY_BYTES) { "Backup module is too large: $id" }
            val entryName = "modules/$id.json"
            entries[entryName] = bytes
            infos += BackupModuleInfo(
                id = id,
                schemaVersion = schemaVersion,
                recordCount = countRecords(payload),
                sizeBytes = bytes.size.toLong(),
                sha256 = sha256(bytes)
            )
        }

        val modulesJson = JSONArray()
        infos.forEach { info ->
            modulesJson.put(
                JSONObject()
                    .put("id", info.id)
                    .put("schemaVersion", info.schemaVersion)
                    .put("entry", "modules/${info.id}.json")
                    .put("recordCount", info.recordCount)
                    .put("sizeBytes", info.sizeBytes)
                    .put("sha256", info.sha256)
            )
        }
        val manifest = JSONObject()
            .put("format", FORMAT)
            .put("formatVersion", FORMAT_VERSION)
            .put("archiveId", archiveId)
            .put("createdAtMs", createdAtMs)
            .put("appVersion", appVersion)
            .put("appVersionCode", appVersionCode)
            .put("modules", modulesJson)
        val manifestBytes = manifest.toString().toByteArray(Charsets.UTF_8)
        val totalWithManifest = entries.values.sumOf { it.size.toLong() } + manifestBytes.size
        require(totalWithManifest <= MAX_ARCHIVE_BYTES) { "Backup archive exceeds the supported size" }

        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            // Lower CPU usage on the in-car head unit; JSON remains usefully compressed.
            zip.setLevel(Deflater.BEST_SPEED)
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifestBytes)
            zip.closeEntry()
            zip.finish()
        }
        return WrittenArchive(archiveId, createdAtMs, infos)
    }

    fun read(input: InputStream): BackupArchive {
        val rawEntries = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
        var entryCount = 0
        ZipInputStream(BufferedInputStream(input)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ENTRIES) throw BackupValidationException("Archive contains too many files")
                if (entry.isDirectory) throw BackupValidationException("Directory entries are not allowed")
                val name = entry.name
                if (name.contains("..") || name.startsWith("/") || name.contains('\\')) {
                    throw BackupValidationException("Unsafe archive path")
                }
                if (name != "manifest.json" && !name.matches(Regex("modules/[a-z][a-z0-9_]{1,63}\\.json"))) {
                    throw BackupValidationException("Unexpected archive entry")
                }
                if (rawEntries.containsKey(name)) throw BackupValidationException("Duplicate archive entry")
                val bytes = readBounded(zip, MAX_ENTRY_BYTES)
                totalBytes += bytes.size
                if (totalBytes > MAX_ARCHIVE_BYTES) throw BackupValidationException("Archive is too large")
                rawEntries[name] = bytes
                zip.closeEntry()
            }
        }

        val manifestBytes = rawEntries["manifest.json"]
            ?: throw BackupValidationException("Archive manifest is missing")
        val manifest = try {
            JSONObject(String(manifestBytes, Charsets.UTF_8))
        } catch (_: Throwable) {
            throw BackupValidationException("Archive manifest is invalid")
        }
        if (manifest.optString("format") != FORMAT) throw BackupValidationException("Unsupported archive format")
        if (manifest.optInt("formatVersion", -1) != FORMAT_VERSION) {
            throw BackupValidationException("Unsupported archive version")
        }

        val moduleArray = manifest.optJSONArray("modules")
            ?: throw BackupValidationException("Archive module list is missing")
        if (moduleArray.length() !in 1..(MAX_ENTRIES - 1)) throw BackupValidationException("Invalid module count in manifest")

        val infos = mutableListOf<BackupModuleInfo>()
        val payloads = LinkedHashMap<String, JSONObject>()
        val unknownIds = mutableListOf<String>()
        val seenIds = HashSet<String>()
        val expectedEntries = HashSet<String>()

        for (index in 0 until moduleArray.length()) {
            val item = moduleArray.optJSONObject(index)
                ?: throw BackupValidationException("Invalid module manifest entry")
            val id = item.optString("id")
            if (!id.matches(Regex("[a-z][a-z0-9_]{1,63}")) || !seenIds.add(id)) {
                throw BackupValidationException("Invalid or duplicate module id")
            }
            val schemaVersion = item.optInt("schemaVersion", -1)
            val entryName = item.optString("entry")
            if (schemaVersion < 1 || entryName != "modules/$id.json") {
                throw BackupValidationException("Invalid module metadata: $id")
            }
            expectedEntries += entryName
            val bytes = rawEntries[entryName] ?: throw BackupValidationException("Module data is missing: $id")
            val expectedSize = item.optLong("sizeBytes", -1L)
            if (expectedSize != bytes.size.toLong()) throw BackupValidationException("Module size mismatch: $id")
            val expectedHash = item.optString("sha256")
            if (!expectedHash.matches(Regex("[a-f0-9]{64}")) || sha256(bytes) != expectedHash) {
                throw BackupValidationException("Module integrity check failed: $id")
            }
            val root = try {
                JSONObject(String(bytes, Charsets.UTF_8))
            } catch (_: Throwable) {
                throw BackupValidationException("Module JSON is invalid: $id")
            }
            if (root.optString("moduleId") != id ||
                root.optInt("schemaVersion", -1) != schemaVersion
            ) throw BackupValidationException("Module identity mismatch: $id")
            val payload = root.optJSONObject("payload")
                ?: throw BackupValidationException("Module payload is missing: $id")
            val recordCount = item.optInt("recordCount", -1)
            if (recordCount < 0) throw BackupValidationException("Invalid record count: $id")
            infos += BackupModuleInfo(id, schemaVersion, recordCount, bytes.size.toLong(), expectedHash)
            payloads[id] = payload
        }

        val actualModuleEntries = rawEntries.keys.filter { it.startsWith("modules/") }.toSet()
        if (actualModuleEntries != expectedEntries) throw BackupValidationException("Archive contains unlisted module files")

        val createdAtMs = manifest.optLong("createdAtMs", -1L)
        if (createdAtMs <= 0L) throw BackupValidationException("Invalid archive creation time")
        val archiveId = manifest.optString("archiveId")
        if (archiveId.isBlank() || archiveId.length > 80) throw BackupValidationException("Invalid archive id")

        return BackupArchive(
            createdAtMs = createdAtMs,
            appVersion = manifest.optString("appVersion", "unknown").take(80),
            appVersionCode = manifest.optLong("appVersionCode", 0L),
            archiveId = archiveId,
            modulePayloads = payloads,
            moduleInfos = infos,
            unknownModuleIds = unknownIds
        )
    }

    private fun readBounded(input: InputStream, maxBytes: Long): ByteArray {
        val buffer = ByteArray(8192)
        val output = ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > maxBytes) throw BackupValidationException("Archive entry exceeds the supported size")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun countRecords(payload: JSONObject): Int {
        payload.optJSONArray("records")?.let { return it.length() }
        payload.optJSONArray("entries")?.let { return it.length() }
        payload.optJSONObject("tables")?.let { tables ->
            var count = 0
            val keys = tables.keys()
            while (keys.hasNext()) count += tables.optJSONArray(keys.next())?.length() ?: 0
            return count
        }
        return 1
    }
}
