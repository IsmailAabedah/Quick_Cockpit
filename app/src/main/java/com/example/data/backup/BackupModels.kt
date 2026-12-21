package com.example.data.backup

import org.json.JSONObject
import org.json.JSONArray
import java.math.BigDecimal

enum class BackupRestoreGroup { ROOM, SETTINGS, LOCAL_STORE }

interface BackupModule {
    val id: String
    val schemaVersion: Int
    val restoreGroup: BackupRestoreGroup
    suspend fun exportPayload(createdAtMs: Long): JSONObject
    suspend fun exportSafetyPayload(createdAtMs: Long): JSONObject = exportPayload(createdAtMs)
    suspend fun validatePayload(payload: JSONObject)
    suspend fun restorePayload(payload: JSONObject)
    suspend fun beforeRestore(payload: JSONObject) {}
    suspend fun afterRestore(payload: JSONObject) {}
    fun recordCount(payload: JSONObject): Int
    fun verifyPayload(expected: JSONObject, actual: JSONObject): Boolean = BackupJsonEquality.areEqual(expected, actual)
}

data class BackupModuleInfo(
    val id: String,
    val schemaVersion: Int,
    val recordCount: Int,
    val sizeBytes: Long,
    val sha256: String
)

data class BackupArchive(
    val createdAtMs: Long,
    val appVersion: String,
    val appVersionCode: Long,
    val archiveId: String,
    val modulePayloads: Map<String, JSONObject>,
    val moduleInfos: List<BackupModuleInfo>,
    val unknownModuleIds: List<String>
)

data class BackupPreview(
    val archiveId: String,
    val createdAtMs: Long,
    val appVersion: String,
    val moduleInfos: List<BackupModuleInfo>,
    val unknownModuleIds: List<String>,
    val warnings: List<String>
)

data class BackupResult(
    val success: Boolean,
    val archiveId: String? = null,
    val moduleCount: Int = 0,
    val recordCount: Int = 0,
    val error: String? = null
)

data class RestoreResult(
    val success: Boolean,
    val restoredModuleIds: List<String> = emptyList(),
    val restoredRecordCount: Int = 0,
    val warnings: List<String> = emptyList(),
    val error: String? = null,
    val rollbackSucceeded: Boolean? = null
)

class BackupValidationException(message: String) : IllegalArgumentException(message)

class BackupModuleRegistry(modules: List<BackupModule>) {
    private val modulesById: Map<String, BackupModule>

    init {
        require(modules.map { it.id }.distinct().size == modules.size) {
            "Duplicate backup module id"
        }
        require(modules.all { it.id.matches(Regex("[a-z][a-z0-9_]{1,63}")) }) {
            "Invalid backup module id"
        }
        modulesById = modules.associateBy { it.id }
    }

    fun all(): List<BackupModule> = modulesById.values.sortedBy { it.id }

    fun get(id: String): BackupModule? = modulesById[id]

    fun require(id: String): BackupModule =
        modulesById[id] ?: throw BackupValidationException("Unknown backup module: $id")

    fun ids(): Set<String> = modulesById.keys
}

enum class BackupOperation {
    CREATE_BACKUP,
    CHECK_RESTORE_FILE,
    RESTORE_BACKUP,
    CONFIGURE_DESTINATION
}

enum class BackupMessageKind {
    SUCCESS,
    ERROR,
    WARNING,
    INFO
}

data class BackupUiState(
    val availableModuleIds: List<String> = emptyList(),
    val isBusy: Boolean = false,
    val message: String? = null,
    val preview: BackupPreview? = null,
    val autoBackupEnabled: Boolean = false,
    val hasDestination: Boolean = false,
    val retentionCount: Int = 10,
    val lastBackupAtMs: Long = 0L,
    val destinationAvailable: Boolean = false,
    val operation: BackupOperation? = null,
    val messageKind: BackupMessageKind? = null,
    val destinationLabel: String? = null
)

internal object BackupJsonEquality {
    fun areEqual(left: Any?, right: Any?): Boolean {
        if (left === right) return true
        if (left == null || right == null) return false
        if (left === JSONObject.NULL || right === JSONObject.NULL) {
            return left === JSONObject.NULL && right === JSONObject.NULL
        }
        if (left is JSONObject && right is JSONObject) {
            val leftKeys = keys(left)
            val rightKeys = keys(right)
            if (leftKeys != rightKeys) return false
            return leftKeys.all { key -> areEqual(left.opt(key), right.opt(key)) }
        }
        if (left is JSONArray && right is JSONArray) {
            if (left.length() != right.length()) return false
            return (0 until left.length()).all { index ->
                areEqual(left.opt(index), right.opt(index))
            }
        }
        if (left is Number && right is Number) {
            return runCatching {
                BigDecimal(left.toString()).compareTo(BigDecimal(right.toString())) == 0
            }.getOrElse { left.toDouble() == right.toDouble() }
        }
        return left == right
    }

    private fun keys(value: JSONObject): Set<String> {
        val result = linkedSetOf<String>()
        val iterator = value.keys()
        while (iterator.hasNext()) result += iterator.next()
        return result
    }
}
