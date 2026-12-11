package com.example.data.backup

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.AppDatabase
import com.example.data.NavigationRepository
import com.example.data.PhoneFavoritesStore
import com.example.data.SettingsRepository
import com.example.media.PhoneFavorite
import com.example.media.PhoneNumberPolicy
import org.json.JSONArray
import org.json.JSONObject

class RoomTableBackupModule(
    private val database: AppDatabase,
    override val id: String,
    private val tableNames: List<String>,
    private val beforeRestoreAction: suspend (JSONObject) -> Unit = {},
    private val afterRestoreAction: suspend (JSONObject) -> Unit = {}
) : BackupModule {
    override val schemaVersion: Int = 1
    override val restoreGroup: BackupRestoreGroup = BackupRestoreGroup.ROOM

    init {
        require(tableNames.isNotEmpty())
        require(tableNames.all { it.matches(Regex("[a-z_]+")) })
    }

    override suspend fun exportPayload(createdAtMs: Long): JSONObject =
        exportTableData(createdAtMs, applyArchivePolicies = true)

    override suspend fun exportSafetyPayload(createdAtMs: Long): JSONObject =
        exportTableData(createdAtMs, applyArchivePolicies = false).put("safetySnapshot", true)

    private fun exportTableData(createdAtMs: Long, applyArchivePolicies: Boolean): JSONObject {
        val tables = JSONObject()
        val db = database.openHelper.readableDatabase
        tableNames.forEach { table ->
            val rows = JSONArray()
            db.query("SELECT * FROM $table").use { cursor ->
                while (cursor.moveToNext()) {
                    val row = cursorToJson(cursor)
                    if (applyArchivePolicies) applyArchivePolicy(table, row, createdAtMs)
                    rows.put(row)
                }
            }
            tables.put(table, rows)
        }
        return JSONObject().put("tables", tables)
    }

    override suspend fun validatePayload(payload: JSONObject) {
        val tables = payload.optJSONObject("tables")
            ?: throw BackupValidationException("Missing database tables for $id")
        val expected = tableNames.toSet()
        val actual = mutableSetOf<String>()
        val keys = tables.keys()
        while (keys.hasNext()) actual += keys.next()
        if (actual != expected) throw BackupValidationException("Unexpected table list in $id")

        val db = database.openHelper.readableDatabase
        val tablePrimaryKeys = HashMap<String, String?>()
        val rowIds = HashMap<String, MutableSet<String>>()
        tableNames.forEach { table ->
            val columns = readTableColumns(db, table)
            val primaryKey = columns.filterValues { it.primaryKey }.keys.firstOrNull()
            tablePrimaryKeys[table] = primaryKey
            val seen = HashSet<String>()
            rowIds[table] = seen
            val rows = tables.optJSONArray(table)
                ?: throw BackupValidationException("Missing table data: $table")
            if (rows.length() > MAX_ROWS_PER_TABLE) throw BackupValidationException("Too many records in $table")

            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index)
                    ?: throw BackupValidationException("Invalid row in $table")
                val rowKeys = mutableSetOf<String>()
                val rowKeyIterator = row.keys()
                while (rowKeyIterator.hasNext()) rowKeys += rowKeyIterator.next()
                if (!columns.keys.containsAll(rowKeys)) {
                    throw BackupValidationException("Unsupported column in $table")
                }
                columns.forEach { (column, schema) ->
                    if (column !in rowKeys && schema.notNull && schema.defaultValue == null && !schema.primaryKey) {
                        throw BackupValidationException("Required column missing: $table.$column")
                    }
                }
                rowKeys.forEach { column ->
                    val value = row.opt(column)
                    if (value is Number && !value.toDouble().isFinite()) {
                        throw BackupValidationException("Non-finite numeric value: $table.$column")
                    }
                }
                primaryKey?.let { pk ->
                    if (!row.has(pk) || row.isNull(pk)) {
                        throw BackupValidationException("Missing primary key in $table")
                    }
                    val key = row.get(pk).toString()
                    if (!seen.add(key)) throw BackupValidationException("Duplicate record id in $table")
                }
            }
        }

        if ("maintenance_items" in expected && "maintenance_history" in expected) {
            val itemIds = rowIds["maintenance_items"].orEmpty()
            val history = tables.optJSONArray("maintenance_history") ?: JSONArray()
            for (index in 0 until history.length()) {
                val row = history.getJSONObject(index)
                val itemId = row.opt("maintenanceItemId")?.toString()
                    ?: throw BackupValidationException("Maintenance history has no item id")
                if (itemId !in itemIds) {
                    throw BackupValidationException("Maintenance history references a missing item")
                }
            }
        }
    }

    override suspend fun beforeRestore(payload: JSONObject) {
        beforeRestoreAction(payload)
    }

    override suspend fun afterRestore(payload: JSONObject) {
        afterRestoreAction(payload)
    }

    override suspend fun restorePayload(payload: JSONObject) {
        val tables = payload.getJSONObject("tables")
        val db = database.openHelper.writableDatabase
        tableNames.asReversed().forEach { db.delete(it, null, null) }
        tableNames.forEach { table ->
            val rows = tables.getJSONArray(table)
            for (index in 0 until rows.length()) {
                val row = rows.getJSONObject(index)
                val values = ContentValues()
                val keys = row.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = row.opt(key)
                    when (value) {
                        null, JSONObject.NULL -> values.putNull(key)
                        is Boolean -> values.put(key, if (value) 1 else 0)
                        is Int -> values.put(key, value)
                        is Long -> values.put(key, value)
                        is Double -> values.put(key, value)
                        is Float -> values.put(key, value)
                        is Number -> values.put(key, value.toLong())
                        is String -> {
                            if (row.optString("${key}__encoding") == "base64") {
                                values.put(key, Base64.decode(value, Base64.NO_WRAP))
                            } else {
                                values.put(key, value)
                            }
                        }
                        else -> throw BackupValidationException("Unsupported value in $table.$key")
                    }
                }
                val result = db.insert(table, SQLiteDatabase.CONFLICT_ABORT, values)
                if (result < 0L) throw IllegalStateException("Could not restore $table")
            }
        }
    }

    override fun recordCount(payload: JSONObject): Int {
        val tables = payload.optJSONObject("tables") ?: return 0
        var count = 0
        tableNames.forEach { count += tables.optJSONArray(it)?.length() ?: 0 }
        return count
    }

    private fun cursorToJson(cursor: Cursor): JSONObject {
        val row = JSONObject()
        for (index in 0 until cursor.columnCount) {
            val name = cursor.getColumnName(index)
            when (cursor.getType(index)) {
                Cursor.FIELD_TYPE_NULL -> row.put(name, JSONObject.NULL)
                Cursor.FIELD_TYPE_INTEGER -> row.put(name, cursor.getLong(index))
                Cursor.FIELD_TYPE_FLOAT -> row.put(name, cursor.getDouble(index))
                Cursor.FIELD_TYPE_STRING -> row.put(name, cursor.getString(index))
                Cursor.FIELD_TYPE_BLOB -> throw BackupValidationException("BLOB columns are not supported in table archives")
                else -> throw BackupValidationException("Unknown database value type")
            }
        }
        return row
    }

    private fun applyArchivePolicy(table: String, row: JSONObject, createdAtMs: Long) {
        when (table) {
            "trips" -> {
                if (row.optInt("isActive", 0) != 0) {
                    row.put("isActive", 0)
                    row.put("isInterrupted", 1)
                    if (!row.has("endTimeMs") || row.isNull("endTimeMs")) {
                        row.put("endTimeMs", createdAtMs)
                    }
                } else if (!row.has("isInterrupted")) {
                    row.put("isInterrupted", 0)
                }
            }
            "maintenance_items" -> row.put("lastNotificationCycleKey", JSONObject.NULL)
            "notification_events" -> {
                if (row.optString("status") == "ACTIVE") {
                    row.put("status", "HISTORICAL")
                    val existing = row.optString("details")
                    val note = "Was active when the backup was created."
                    row.put("details", if (existing.isBlank()) note else "$existing\n$note")
                }
            }
        }
    }

    private data class ColumnSchema(
        val notNull: Boolean,
        val defaultValue: String?,
        val primaryKey: Boolean
    )

    private fun readTableColumns(
        db: SupportSQLiteDatabase,
        table: String
    ): Map<String, ColumnSchema> {
        val result = LinkedHashMap<String, ColumnSchema>()
        db.query("PRAGMA table_info($table)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            val notNullIndex = cursor.getColumnIndexOrThrow("notnull")
            val defaultIndex = cursor.getColumnIndexOrThrow("dflt_value")
            val pkIndex = cursor.getColumnIndexOrThrow("pk")
            while (cursor.moveToNext()) {
                result[cursor.getString(nameIndex)] = ColumnSchema(
                    notNull = cursor.getInt(notNullIndex) != 0,
                    defaultValue = if (cursor.isNull(defaultIndex)) null else cursor.getString(defaultIndex),
                    primaryKey = cursor.getInt(pkIndex) != 0
                )
            }
        }
        if (result.isEmpty()) throw BackupValidationException("Database table is missing: $table")
        return result
    }

    private companion object {
        const val MAX_ROWS_PER_TABLE = 200_000
    }
}

class SettingsBackupModule(
    private val repository: SettingsRepository
) : BackupModule {
    override val id = "settings"
    override val schemaVersion = 1
    override val restoreGroup = BackupRestoreGroup.SETTINGS

    override suspend fun exportPayload(createdAtMs: Long): JSONObject {
        val root = JSONObject(repository.exportBackupJson())
        val source = root.optJSONArray("entries") ?: JSONArray()
        val entries = JSONArray()
        val excluded = setOf("write_seq", "custom_bg_uri", "saved_brightness", "saved_initial_brightness")
        for (index in 0 until source.length()) {
            val entry = source.optJSONObject(index) ?: continue
            val key = entry.optString("key")
            if (key.isBlank() || key.startsWith("migrated_") || key in excluded) continue
            entries.put(JSONObject(entry.toString()))
        }
        val requiredKeys = JSONArray()
        for (index in 0 until entries.length()) {
            requiredKeys.put(entries.getJSONObject(index).getString("key"))
        }
        return JSONObject()
            .put("entries", entries)
            .put("snapshotComplete", true)
            .put("requiredKeys", requiredKeys)
    }

    override suspend fun validatePayload(payload: JSONObject) {
        val entries = payload.optJSONArray("entries")
            ?: throw BackupValidationException("Settings entries are missing")
        if (entries.length() !in 1..300) throw BackupValidationException("Invalid settings entry count")
        val legacy = JSONObject()
            .put("format", "quick-cockpit-settings")
            .put("version", 1)
            .put("createdAt", System.currentTimeMillis())
            .put("entries", entries)
        try {
            if (payload.optBoolean("snapshotComplete", false)) {
                val required = payload.optJSONArray("requiredKeys")
                    ?: throw BackupValidationException("Complete settings archive has no key manifest")
                val requiredKeys = linkedSetOf<String>()
                for (index in 0 until required.length()) {
                    val key = required.optString(index)
                    if (key.isBlank() || !requiredKeys.add(key)) {
                        throw BackupValidationException("Invalid settings key manifest")
                    }
                }
                val entryKeys = linkedSetOf<String>()
                for (index in 0 until entries.length()) {
                    val entry = entries.optJSONObject(index)
                        ?: throw BackupValidationException("Invalid settings entry")
                    val key = entry.optString("key")
                    if (key.isBlank() || !entryKeys.add(key)) {
                        throw BackupValidationException("Duplicate settings key")
                    }
                }
                if (entryKeys != requiredKeys) {
                    throw BackupValidationException("Settings archive is incomplete")
                }
            }
            // Unknown keys from a newer app remain forward-compatible; known keys still
            // receive strict type/range validation in SettingsRepository.
            repository.validateBackupJson(legacy.toString())
        } catch (failure: Throwable) {
            throw BackupValidationException(failure.message ?: "Invalid settings data")
        }
    }

    override suspend fun exportSafetyPayload(createdAtMs: Long): JSONObject =
        exportPayload(createdAtMs).put("safetySnapshot", true)

    override suspend fun restorePayload(payload: JSONObject) {
        val legacy = JSONObject()
            .put("format", "quick-cockpit-settings")
            .put("version", 1)
            .put("createdAt", System.currentTimeMillis())
            .put("entries", payload.getJSONArray("entries"))
        repository.importBackupJson(
            legacy.toString(),
            forceDisableSimulation = !payload.optBoolean("safetySnapshot", false)
        )
    }

    override fun recordCount(payload: JSONObject): Int = payload.optJSONArray("entries")?.length() ?: 0

    override fun verifyPayload(expected: JSONObject, actual: JSONObject): Boolean {
        fun entriesByKey(payload: JSONObject): Map<String, String> {
            val entries = payload.optJSONArray("entries") ?: return emptyMap()
            return buildMap {
                for (index in 0 until entries.length()) {
                    val item = entries.optJSONObject(index) ?: continue
                    val key = item.optString("key")
                    if (key.isNotBlank()) {
                        val value = if (!payload.optBoolean("safetySnapshot", false) && key == "sim_mode") {
                            "false"
                        } else {
                            item.optString("type") + ":" + item.optString("value")
                        }
                        put(key, value)
                    }
                }
            }
        }
        val expectedValues = entriesByKey(expected)
        val actualValues = entriesByKey(actual)
        return expectedValues.all { (key, value) -> actualValues[key] == value }
    }
}

class NavigationBackupModule(
    private val repository: NavigationRepository
) : BackupModule {
    override val id = "navigation"
    override val schemaVersion = 1
    override val restoreGroup = BackupRestoreGroup.LOCAL_STORE

    override suspend fun exportPayload(createdAtMs: Long): JSONObject =
        repository.exportBackupPayload()

    override suspend fun validatePayload(payload: JSONObject) {
        val records = payload.optJSONArray("records")
            ?: throw BackupValidationException("Navigation destinations are missing")
        if (records.length() > NavigationRepository.MAX_DESTINATIONS) {
            throw BackupValidationException("Too many saved destinations")
        }
        val ids = HashSet<String>()
        for (index in 0 until records.length()) {
            val item = records.optJSONObject(index)
                ?: throw BackupValidationException("Invalid navigation destination")
            val id = item.optString("id")
            val name = item.optString("name").trim()
            val lat = item.optDouble("latitude", Double.NaN)
            val lon = item.optDouble("longitude", Double.NaN)
            if (id.isBlank() || !ids.add(id) || name.isBlank() || name.length > 36 ||
                !lat.isFinite() || lat !in -90.0..90.0 ||
                !lon.isFinite() || lon !in -180.0..180.0
            ) throw BackupValidationException("Invalid navigation destination")
        }
    }

    override suspend fun restorePayload(payload: JSONObject) {
        repository.restoreBackupPayload(payload)
    }

    override fun recordCount(payload: JSONObject): Int = payload.optJSONArray("records")?.length() ?: 0
}

class PhoneFavoritesBackupModule(
    private val store: PhoneFavoritesStore
) : BackupModule {
    override val id = "phone_favorites"
    override val schemaVersion = 1
    override val restoreGroup = BackupRestoreGroup.LOCAL_STORE

    override suspend fun exportPayload(createdAtMs: Long): JSONObject =
        store.exportBackupPayload()

    override suspend fun validatePayload(payload: JSONObject) {
        val records = payload.optJSONArray("records")
            ?: throw BackupValidationException("Phone favorites are missing")
        if (records.length() > 500) throw BackupValidationException("Too many phone favorites")
        val ids = HashSet<Long>()
        val numbers = HashSet<String>()
        for (index in 0 until records.length()) {
            val item = records.optJSONObject(index)
                ?: throw BackupValidationException("Invalid phone favorite")
            val id = item.optLong("id", Long.MIN_VALUE)
            val name = item.optString("name").trim()
            val number = PhoneNumberPolicy.normalize(item.optString("number"))
                ?: throw BackupValidationException("Invalid phone favorite number")
            if (id == Long.MIN_VALUE || !ids.add(id) || name.isBlank() || name.length > 64 ||
                !numbers.add(number)
            ) throw BackupValidationException("Invalid or duplicate phone favorite")
        }
    }

    override suspend fun restorePayload(payload: JSONObject) {
        store.restoreBackupPayload(payload)
    }

    override fun recordCount(payload: JSONObject): Int = payload.optJSONArray("records")?.length() ?: 0
}

object BackupModules {
    fun create(
        database: AppDatabase,
        settings: SettingsRepository,
        navigation: NavigationRepository,
        phoneFavorites: PhoneFavoritesStore,
        maintenanceRepository: com.example.data.MaintenanceRepository
    ): BackupModuleRegistry {
        val modules = listOf(
            SettingsBackupModule(settings),
            RoomTableBackupModule(database, "trips", listOf("trips")),
            RoomTableBackupModule(database, "fuel_logs", listOf("fuel_logs")),
            RoomTableBackupModule(
                database,
                "maintenance",
                listOf("maintenance_items", "maintenance_history"),
                beforeRestoreAction = { maintenanceRepository.prepareForArchiveRestore() },
                afterRestoreAction = { payload ->
                    maintenanceRepository.reconcileAfterArchiveRestore(
                        reconcileEvents = !payload.optBoolean("safetySnapshot", false)
                    )
                }
            ),
            RoomTableBackupModule(database, "notification_events", listOf("notification_events")),
            RoomTableBackupModule(database, "tpms_history", listOf("tpms_history")),
            RoomTableBackupModule(database, "radio_favorites", listOf("radio_favorites")),
            RoomTableBackupModule(database, "app_preferences", listOf("app_preferences")),
            RoomTableBackupModule(database, "custom_streams", listOf("custom_streams")),
            RoomTableBackupModule(database, "manual_contacts", listOf("manual_contacts")),
            NavigationBackupModule(navigation),
            PhoneFavoritesBackupModule(phoneFavorites)
        )
        return BackupModuleRegistry(modules)
    }
}
