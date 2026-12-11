package com.example.data.backup

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.BufferedInputStream
import java.util.UUID

internal class LegacyBackupImporter(
    private val registry: BackupModuleRegistry
) {
    fun read(input: InputStream): BackupArchive {
        val buffered = if (input is BufferedInputStream) input else BufferedInputStream(input)
        buffered.mark(2)
        val signature = ByteArray(2)
        val signatureSize = buffered.read(signature)
        buffered.reset()
        if (signatureSize == 2 && signature[0] == 'P'.code.toByte() && signature[1] == 'K'.code.toByte()) {
            return BackupArchiveCodec.read(buffered)
        }
        val bytes = readBounded(buffered, MAX_LEGACY_BYTES)
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF").trim()
        val root = try {
            JSONObject(text)
        } catch (_: Throwable) {
            throw BackupValidationException("The selected file is not a supported Quick Cockpit backup")
        }
        return when (root.optString("format")) {
            "quick-cockpit-settings" -> readLegacySettings(root)
            "quick-cockpit-maintenance" -> readLegacyMaintenance(root)
            else -> throw BackupValidationException("Unsupported legacy backup format")
        }
    }

    private fun readLegacySettings(root: JSONObject): BackupArchive {
        if (root.optInt("version", -1) != 1) {
            throw BackupValidationException("Unsupported legacy settings backup version")
        }
        val entries = root.optJSONArray("entries")
            ?: throw BackupValidationException("Legacy settings entries are missing")
        val payload = JSONObject().put("entries", JSONArray(entries.toString()))
        return buildLegacyArchive(
            moduleId = "settings",
            payload = payload,
            createdAtMs = root.optLong("createdAt", System.currentTimeMillis()),
            appVersion = "legacy-settings"
        )
    }

    private fun readLegacyMaintenance(root: JSONObject): BackupArchive {
        if (root.optInt("version", -1) != 1) {
            throw BackupValidationException("Unsupported legacy maintenance backup version")
        }
        val sourceItems = root.optJSONArray("maintenanceItems")
            ?: throw BackupValidationException("Legacy maintenance items are missing")
        val sourceHistory = root.optJSONArray("maintenanceHistory")
            ?: throw BackupValidationException("Legacy maintenance history is missing")
        val items = JSONArray()
        for (index in 0 until sourceItems.length()) {
            val source = sourceItems.optJSONObject(index)
                ?: throw BackupValidationException("Invalid legacy maintenance item")
            val item = JSONObject(source.toString())
            item.put("lastNotificationCycleKey", JSONObject.NULL)
            if (!item.has("notes")) item.put("notes", "")
            if (!item.has("customTitle")) item.put("customTitle", "")
            if (!item.has("notificationsEnabled")) item.put("notificationsEnabled", true)
            items.put(item)
        }
        val history = JSONArray()
        for (index in 0 until sourceHistory.length()) {
            val source = sourceHistory.optJSONObject(index)
                ?: throw BackupValidationException("Invalid legacy maintenance history record")
            val item = JSONObject(source.toString())
            if (!item.has("workshop")) item.put("workshop", "")
            if (!item.has("notes")) item.put("notes", "")
            history.put(item)
        }
        val payload = JSONObject().put(
            "tables",
            JSONObject()
                .put("maintenance_items", items)
                .put("maintenance_history", history)
        )
        return buildLegacyArchive(
            moduleId = "maintenance",
            payload = payload,
            createdAtMs = root.optLong("createdAtMs", System.currentTimeMillis()),
            appVersion = "legacy-maintenance"
        )
    }

    private fun buildLegacyArchive(
        moduleId: String,
        payload: JSONObject,
        createdAtMs: Long,
        appVersion: String
    ): BackupArchive {
        val module = registry.get(moduleId)
            ?: throw BackupValidationException("This app cannot restore the legacy backup")
        val wrapper = JSONObject()
            .put("moduleId", moduleId)
            .put("schemaVersion", module.schemaVersion)
            .put("payload", payload)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val info = BackupModuleInfo(
            id = moduleId,
            schemaVersion = module.schemaVersion,
            recordCount = module.recordCount(payload),
            sizeBytes = wrapper.size.toLong(),
            sha256 = BackupArchiveCodec.sha256(wrapper)
        )
        return BackupArchive(
            createdAtMs = createdAtMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
            appVersion = appVersion,
            appVersionCode = 0L,
            archiveId = "legacy-" + UUID.randomUUID().toString(),
            modulePayloads = mapOf(moduleId to payload),
            moduleInfos = listOf(info),
            unknownModuleIds = emptyList()
        )
    }

    private fun readBounded(input: InputStream, limit: Long): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > limit) throw BackupValidationException("Legacy backup file is too large")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    companion object {
        private const val MAX_LEGACY_BYTES = 64L * 1024L * 1024L
    }
}
