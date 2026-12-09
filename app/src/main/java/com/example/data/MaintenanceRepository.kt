package com.example.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.provider.DocumentsContract
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.room.withTransaction
import com.example.MainActivity
import com.example.R
import com.example.model.AppLanguage
import com.example.model.FactoryMaintenanceReminder
import com.example.ui.strings.LocalizedStrings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MaintenanceBackupStatus(
    val isConfigured: Boolean = false,
    val lastSavedAtMs: Long? = null,
    val errorMessage: String? = null
)

/**
 * Local maintenance ledger, notification scheduler, and portable off-device backup.
 * The selected backup URI is a user-chosen SAF tree (for example on USB or Documents).
 * Each successful write creates a dated snapshot; the latest five are retained so a failed
 * write cannot destroy the most recent good backup.
 */
class MaintenanceRepository(
    private val context: Context,
    private val database: AppDatabase,
    private val notificationEvents: NotificationEventRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val maintenanceDao = database.maintenanceDao()
    private val historyDao = database.maintenanceHistoryDao()
    val items: Flow<List<MaintenanceEntity>> = maintenanceDao.observeAll()
    val history: Flow<List<MaintenanceHistoryEntity>> = historyDao.observeAll()

    private val _factoryReminders = MutableStateFlow<List<FactoryMaintenanceReminder>>(emptyList())
    val factoryReminders: StateFlow<List<FactoryMaintenanceReminder>> = _factoryReminders.asStateFlow()

    private val backupPreferences = context.getSharedPreferences(BACKUP_PREFS, Context.MODE_PRIVATE)
    private val factoryReminderAckPreferences = context.getSharedPreferences(FACTORY_ACK_PREFS, Context.MODE_PRIVATE)
    private val backupMutex = Mutex()
    private val reminderMutex = Mutex()
    private val _backupStatus = MutableStateFlow(
        MaintenanceBackupStatus(
            isConfigured = !backupPreferences.getString(KEY_BACKUP_TREE_URI, null).isNullOrBlank(),
            lastSavedAtMs = backupPreferences.getLong(KEY_BACKUP_LAST_SAVED, 0L).takeIf { it > 0L }
        )
    )
    val backupStatus: StateFlow<MaintenanceBackupStatus> = _backupStatus.asStateFlow()

    companion object {
        /**
         * SAF tree URI validation kept API-23 compatible. DocumentsContract.isTreeUri()
         * is API 24+, while the app still supports API 23 devices.
         */
        internal fun isTreeFolderUri(uri: Uri): Boolean {
            if (uri.scheme != "content") return false
            val segments = uri.pathSegments
            return segments.size >= 2 &&
                segments[0] == "tree" &&
                segments[1].isNotBlank()
        }

        private const val BACKUP_PREFS = "maintenance_external_backup"
        private const val FACTORY_ACK_PREFS = "factory_maintenance_notification_ack"
        private const val KEY_BACKUP_TREE_URI = "destination_tree_uri"
        private const val KEY_BACKUP_LAST_SAVED = "last_saved_at_ms"
        private const val BACKUP_FILE_PREFIX = "QuickCockpit-Maintenance-Backup-"
        private const val BACKUP_MIME_TYPE = "application/json"
        private const val MAX_BACKUP_SNAPSHOTS = 5
        private const val BACKUP_FORMAT = "quick-cockpit-maintenance"
        private const val BACKUP_VERSION = 1
        private const val MAX_BACKUP_CHARS = 5_000_000
        private const val MAX_ITEMS = 200
        private const val MAX_HISTORY = 20_000
        private const val NOTIFICATION_CHANNEL_ID = "maintenance_reminders"
        private const val NOTIFICATION_ID_BASE = 40_000

        val DEFAULT_CATALOGUE_KEYS = listOf(
            "maint_coolant_inspect",
            "maint_engine_oil_level",
            "maint_tyres_wheels",
            "maint_washer_fluid",
            "maint_alternator_belt",
            "maint_engine_oil_replace",
            "maint_oil_filter_replace",
            "maint_timing_belt",
            "maint_spark_plugs",
            "maint_air_filter",
            "maint_fuel_line",
            "maint_battery",
            "maint_electrical",
            "maint_brake_hoses",
            "maint_parking_brake",
            "maint_brake_fluid",
            "maint_brake_pads_discs",
            "maint_suspension",
            "maint_brake_pedal",
            "maint_cabin_filter",
            "maint_trans_fluid_inspect",
            "maint_coolant_replace",
            "maint_ext_fuel_filter",
            "maint_tyre_replace",
            "maint_cvt_fluid_filter",
            "maint_int_fuel_filter"
        )

        val FACTORY_KEYS = listOf(
            "CAR_ENGINE_OIL_CHANGE_REMAIN_TYPE" to "maint_engine_oil_replace",
            "CAR_ENGINE_OIR_FILTER_CHANGE_REMAIN_TYPE" to "maint_oil_filter_replace",
            "CAR_ENGINE_AIR_FILTER_CHANGE_REMAIN_TYPE" to "maint_air_filter",
            "CAR_FUEL_FILTER_CHANGE_REMAIN_TYPE" to "maint_ext_fuel_filter"
        )

        fun parseFactoryMaintenanceValue(
            key: String,
            labelKey: String,
            rawValue: String?,
            currentOdoKm: Double?
        ): FactoryMaintenanceReminder? {
            if (rawValue.isNullOrBlank()) return null
            val parts = rawValue.trim().split("_")
            if (parts.size != 2) return null
            val interval = parts[0].toIntOrNull() ?: return null
            val prevOdo = parts[1].toIntOrNull() ?: return null
            if (interval <= 0 || prevOdo < 0) return null
            val remaining = currentOdoKm?.takeIf { it.isFinite() && it >= 0.0 }
                ?.let { interval - (it.toInt() - prevOdo) }
            return FactoryMaintenanceReminder(
                key = key,
                labelKey = labelKey,
                targetIntervalKm = interval,
                previousServiceOdoKm = prevOdo,
                remainingKm = remaining
            )
        }
    }

    init {
        createNotificationChannel()
    }

    fun seedAndRefresh(currentOdoKm: Double?) {
        scope.launch(ioDispatcher) {
            if (maintenanceDao.count() == 0) {
                val seeded = DEFAULT_CATALOGUE_KEYS.mapIndexed { idx, key ->
                    MaintenanceEntity(
                        sortOrder = idx + 1,
                        titleKey = key,
                        intervalKm = null,
                        intervalDays = null,
                        lastServiceOdoKm = null,
                        lastServiceDateMs = null
                    )
                }
                maintenanceDao.insertAll(seeded)
            }
            refreshFactoryReminders(currentOdoKm)
            writeAutoBackupIfConfigured()
        }
    }

    fun refreshFactoryReminders(currentOdoKm: Double?, language: AppLanguage = AppLanguage.AR) {
        val rawValues = FACTORY_KEYS.associate { (systemKey, _) ->
            systemKey to try {
                Settings.System.getString(context.contentResolver, systemKey)
            } catch (_: Throwable) {
                null
            }
        }
        val list = FACTORY_KEYS.mapNotNull { (systemKey, labelKey) ->
            parseFactoryMaintenanceValue(systemKey, labelKey, rawValues[systemKey], currentOdoKm)
        }
        _factoryReminders.value = list

        scope.launch(ioDispatcher) {
            reminderMutex.withLock {
                val nowMs = System.currentTimeMillis()
                val ownerItems = maintenanceDao.getAll()
            FACTORY_KEYS.forEach { (systemKey, labelKey) ->
                val rawValue = rawValues[systemKey]
                val reminder = list.firstOrNull { it.key == systemKey }
                val acknowledgedValue = factoryReminderAckPreferences.getString(systemKey, null)
                if (rawValue.isNullOrBlank() || reminder == null ||
                    (acknowledgedValue != null && acknowledgedValue != rawValue)
                ) {
                    factoryReminderAckPreferences.edit().remove(systemKey).apply()
                }
                val isAcknowledged = !rawValue.isNullOrBlank() && acknowledgedValue == rawValue

                val dueFactory = !isAcknowledged &&
                    reminder?.remainingKm?.let { it <= MaintenanceSchedulePolicy.DUE_SOON_KM } == true
                val matchingOwner = ownerItems.firstOrNull { item ->
                    item.customTitle.isBlank() && item.titleKey == labelKey
                }
                val dueOwner = matchingOwner?.takeIf { item ->
                    MaintenanceSchedulePolicy.evaluate(item, currentOdoKm, nowMs).let {
                        it.hasKnownSchedule && it.isDueSoon
                    }
                }

                when {
                    matchingOwner != null && !matchingOwner.notificationsEnabled -> {
                        // Per-item mute applies to all reminder channels mapped to this ledger row.
                        notificationEvents.finishEvent(
                            "maintenance-catalog:" + labelKey,
                            "CANCELLED",
                            nowMs
                        )
                        cancelReminderNotification(matchingOwner.id)
                    }
                    dueOwner != null -> {
                        val status = MaintenanceSchedulePolicy.evaluate(dueOwner, currentOdoKm, nowMs)
                        notificationEvents.upsertMaintenanceReminder(
                            eventKey = "maintenance-catalog:" + labelKey,
                            eventType = "MAINTENANCE_LEDGER_DUE",
                            title = labelKey,
                            message = buildReminderBody(status, language),
                            source = if (dueFactory) "FACTORY_SETTINGS+MAINTENANCE_LEDGER" else "MAINTENANCE_LEDGER",
                            targetEntityId = dueOwner.id.toString(),
                            targetSubId = "maintenance_item",
                            nowMs = nowMs
                        )
                    }
                    dueFactory -> {
                        val remaining = reminder?.remainingKm ?: return@forEach
                        val body = when (language) {
                            AppLanguage.AR -> if (remaining <= 0) {
                                "متأخرة " + kotlin.math.abs(remaining) + " كم"
                            } else {
                                "متبقي " + remaining + " كم على موعد الصيانة"
                            }
                            AppLanguage.EN -> if (remaining <= 0) {
                                "Overdue by " + kotlin.math.abs(remaining) + " km"
                            } else {
                                remaining.toString() + " km remaining until service"
                            }
                            AppLanguage.FA -> if (remaining <= 0) {
                                kotlin.math.abs(remaining).toString() + " کیلومتر از موعد سرویس گذشته است"
                            } else {
                                remaining.toString() + " کیلومتر تا سرویس باقی مانده است"
                            }
                        }
                        notificationEvents.upsertMaintenanceReminder(
                            eventKey = "maintenance-catalog:" + labelKey,
                            eventType = "FACTORY_MAINTENANCE_DUE",
                            title = labelKey,
                            message = body,
                            source = "FACTORY_SETTINGS",
                            targetEntityId = systemKey,
                            targetSubId = "factory_reminder",
                            nowMs = nowMs
                        )
                    }
                    reminder == null || (reminder.remainingKm != null && reminder.remainingKm > MaintenanceSchedulePolicy.DUE_SOON_KM) || isAcknowledged -> {
                        notificationEvents.finishEvent(
                            "maintenance-catalog:" + labelKey,
                            if (reminder == null) "CANCELLED" else "RESOLVED",
                            nowMs
                        )
                    }
                    // A reminder exists but its odometer value is unavailable. Keep its current event state.
                }
            }
            }
        }
    }

    suspend fun updateItem(item: MaintenanceEntity) {
        reminderMutex.withLock {
            val previous = maintenanceDao.getById(item.id)
            val scheduleChanged = previous != null && (
                previous.intervalKm != item.intervalKm ||
                    previous.intervalDays != item.intervalDays ||
                    previous.lastServiceOdoKm != item.lastServiceOdoKm ||
                    previous.lastServiceDateMs != item.lastServiceDateMs
                )
            val updated = if (scheduleChanged) item.copy(lastNotificationCycleKey = null) else item
            maintenanceDao.update(updated)

            val previousEventKey = previous?.let(::maintenanceEventKey)
            val updatedEventKey = maintenanceEventKey(updated)
            if (previousEventKey != null && previousEventKey != updatedEventKey) {
                notificationEvents.finishEvent(previousEventKey, "CANCELLED")
            }
            if (!updated.notificationsEnabled) {
                cancelReminderNotification(updated.id)
                notificationEvents.finishEvent(updatedEventKey, "CANCELLED")
            }
        }
        scheduleAutoBackup()
    }

    suspend fun addCustomItem(title: String, intervalKm: Int?, intervalDays: Int?) {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty() && cleanTitle.length <= 80) { "Invalid maintenance title" }
        require(intervalKm == null || intervalKm > 0) { "Invalid kilometer interval" }
        require(intervalDays == null || intervalDays > 0) { "Invalid day interval" }
        maintenanceDao.insert(
            MaintenanceEntity(
                sortOrder = maintenanceDao.nextSortOrder(),
                titleKey = "custom_service",
                customTitle = cleanTitle,
                intervalKm = intervalKm,
                intervalDays = intervalDays,
                lastServiceOdoKm = null,
                lastServiceDateMs = null
            )
        )
        scheduleAutoBackup()
    }

    suspend fun recordService(
        item: MaintenanceEntity,
        servicedAtMs: Long,
        odometerKm: Double?,
        cost: Double?,
        workshop: String,
        notes: String
    ) {
        require(servicedAtMs > 0L) { "Invalid service date" }
        require(odometerKm == null || (odometerKm.isFinite() && odometerKm >= 0.0)) {
            "Invalid service odometer"
        }
        require(cost == null || (cost.isFinite() && cost >= 0.0)) { "Invalid service cost" }
        val servicedAt = servicedAtMs
        val title = item.customTitle.ifBlank {
            LocalizedStrings.get(AppLanguage.AR).maintNames[item.titleKey] ?: item.titleKey
        }
        reminderMutex.withLock {
            database.withTransaction {
                maintenanceDao.update(
                    item.copy(
                        lastServiceOdoKm = odometerKm ?: item.lastServiceOdoKm,
                        lastServiceDateMs = servicedAt,
                        lastNotificationCycleKey = null
                    )
                )
                historyDao.insert(
                    MaintenanceHistoryEntity(
                        maintenanceItemId = item.id,
                        titleSnapshot = title,
                        servicedAtMs = servicedAt,
                        odometerKm = odometerKm,
                        cost = cost,
                        workshop = workshop.trim().take(120),
                        notes = notes.trim().take(1000)
                    )
                )
            }
            cancelReminderNotification(item.id)
            if (item.customTitle.isBlank()) {
                FACTORY_KEYS.filter { it.second == item.titleKey }.forEach { (systemKey, _) ->
                    val currentFactoryValue = runCatching {
                        Settings.System.getString(context.contentResolver, systemKey)
                    }.getOrNull()
                    if (!currentFactoryValue.isNullOrBlank()) {
                        factoryReminderAckPreferences.edit().putString(systemKey, currentFactoryValue).apply()
                    }
                }
            }
            notificationEvents.finishEvent(maintenanceEventKey(item), "RESOLVED")
        }
        scheduleAutoBackup()
    }

    fun evaluateReminders(currentOdoKm: Double?, language: AppLanguage) {
        refreshFactoryReminders(currentOdoKm, language)
        scope.launch(ioDispatcher) {
            reminderMutex.withLock {
                val nowMs = System.currentTimeMillis()
                val allItems = maintenanceDao.getAll()
                allItems.forEach { item ->
                    if (!item.notificationsEnabled) {
                        notificationEvents.finishEvent(maintenanceEventKey(item), "CANCELLED", nowMs)
                        cancelReminderNotification(item.id)
                        return@forEach
                    }
                    val status = MaintenanceSchedulePolicy.evaluate(item, currentOdoKm, nowMs)
                    if (!status.hasKnownSchedule) {
                        val factoryStillDue = item.customTitle.isBlank() &&
                            isFactoryReminderDueForCenter(item.titleKey)
                        if (!factoryStillDue && item.intervalKm == null && item.intervalDays == null) {
                            notificationEvents.finishEvent(maintenanceEventKey(item), "CANCELLED", nowMs)
                        }
                        cancelReminderNotification(item.id)
                        return@forEach
                    }
                    if (!status.isDueSoon) {
                        val factoryStillDue = item.customTitle.isBlank() &&
                            isFactoryReminderDueForCenter(item.titleKey)
                        if (!factoryStillDue) {
                            notificationEvents.finishEvent(maintenanceEventKey(item), "RESOLVED", nowMs)
                        }
                        cancelReminderNotification(item.id)
                        return@forEach
                    }
                    val title = item.customTitle.ifBlank { item.titleKey }
                    notificationEvents.upsertMaintenanceReminder(
                        eventKey = maintenanceEventKey(item),
                        eventType = "MAINTENANCE_LEDGER_DUE",
                        title = title,
                        message = buildReminderBody(status, language),
                        source = "MAINTENANCE_LEDGER",
                        targetEntityId = item.id.toString(),
                        targetSubId = "maintenance_item",
                        nowMs = nowMs
                    )
                    val cycleKey = buildString {
                        append(item.lastServiceDateMs ?: 0L)
                        append('|')
                        append(item.lastServiceOdoKm ?: -1.0)
                        append('|')
                        append(item.intervalKm ?: -1)
                        append('|')
                        append(item.intervalDays ?: -1)
                    }
                    if (item.lastNotificationCycleKey == cycleKey) return@forEach
                    if (!canPostNotifications()) return@forEach
                    if (postReminderNotification(item, status, language, nowMs)) {
                        maintenanceDao.update(item.copy(lastNotificationCycleKey = cycleKey))
                    }
                }
            }
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return false
        return runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(false)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Maintenance reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "تنبيهات مواعيد الصيانة الدورية"
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    private fun postReminderNotification(
        item: MaintenanceEntity,
        status: MaintenanceScheduleStatus,
        language: AppLanguage,
        nowMs: Long
    ): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        val title = item.customTitle.ifBlank {
            LocalizedStrings.get(language).maintNames[item.titleKey] ?: item.titleKey
        }
        val body = buildReminderBody(status, language)
        val id = notificationId(item.id)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_MAINTENANCE, true)
            putExtra(MainActivity.EXTRA_MAINTENANCE_ITEM_ID, item.id)
            putExtra(MainActivity.EXTRA_NOTIFICATION_EVENT_KEY, maintenanceEventKey(item))
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        val pendingIntent = PendingIntent.getActivity(context, id, launchIntent, pendingFlags)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, NOTIFICATION_CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val notification = builder
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(
                when (language) {
                    AppLanguage.AR -> if (status.isOverdue) "صيانة متأخرة: ${title}" else "موعد صيانة قريب: ${title}"
                    AppLanguage.EN -> if (status.isOverdue) "Overdue service: ${title}" else "Service due soon: ${title}"
                    AppLanguage.FA -> if (status.isOverdue) "سرویس عقب‌افتاده: ${title}" else "موعد سرویس نزدیک است: ${title}"
                }
            )
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setPriority(Notification.PRIORITY_DEFAULT)
            .setWhen(nowMs)
            .build()
        return try {
            manager.notify(id, notification)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun buildReminderBody(status: MaintenanceScheduleStatus, language: AppLanguage): String {
        val details = buildList {
            status.kmRemaining?.let {
                add(when (language) {
                    AppLanguage.AR -> if (it <= 0) "متأخرة ${kotlin.math.abs(it)} كم" else "متبقي ${it} كم"
                    AppLanguage.EN -> if (it <= 0) "Overdue by ${kotlin.math.abs(it)} km" else "${it} km remaining"
                    AppLanguage.FA -> if (it <= 0) "${kotlin.math.abs(it)} کیلومتر عقب‌افتاده" else "${it} کیلومتر مانده"
                })
            }
            status.daysRemaining?.let {
                add(when (language) {
                    AppLanguage.AR -> if (it <= 0) "متأخرة ${kotlin.math.abs(it)} يوم" else "متبقي ${it} يوم"
                    AppLanguage.EN -> if (it <= 0) "Overdue by ${kotlin.math.abs(it)} days" else "${it} days remaining"
                    AppLanguage.FA -> if (it <= 0) "${kotlin.math.abs(it)} روز عقب‌افتاده" else "${it} روز مانده"
                })
            }
        }
        return details.joinToString(" • ").ifBlank {
            when (language) {
                AppLanguage.AR -> "راجع دفتر الصيانة في اللانشر."
                AppLanguage.EN -> "Review the maintenance ledger in Quick Cockpit."
                AppLanguage.FA -> "دفتر سرویس Quick Cockpit را بررسی کنید."
            }
        }
    }

    private fun isFactoryReminderDueForCenter(labelKey: String): Boolean {
        val source = FACTORY_KEYS.firstOrNull { it.second == labelKey } ?: return false
        val (systemKey, _) = source
        val reminder = _factoryReminders.value.firstOrNull { it.key == systemKey } ?: return false
        val remaining = reminder.remainingKm ?: return false
        val currentRaw = runCatching {
            Settings.System.getString(context.contentResolver, systemKey)
        }.getOrNull()
        val acknowledgedRaw = factoryReminderAckPreferences.getString(systemKey, null)
        return remaining <= MaintenanceSchedulePolicy.DUE_SOON_KM &&
            !currentRaw.isNullOrBlank() &&
            currentRaw != acknowledgedRaw
    }

    private fun maintenanceEventKey(item: MaintenanceEntity): String =
        if (item.customTitle.isBlank()) "maintenance-catalog:" + item.titleKey
        else "maintenance:" + item.id

    private fun notificationId(itemId: Long): Int =
        (NOTIFICATION_ID_BASE.toLong() + itemId.coerceAtLeast(0L)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    private fun cancelReminderNotification(itemId: Long) {
        runCatching {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager)
                ?.cancel(notificationId(itemId))
        }
    }

    suspend fun syncAutoBackupNow() {
        require(!backupPreferences.getString(KEY_BACKUP_TREE_URI, null).isNullOrBlank()) {
            "Choose an external backup file first"
        }
        writeAutoBackupIfConfigured()
        _backupStatus.value.errorMessage?.let { throw IllegalStateException(it) }
    }

    suspend fun configureAutoBackup(uri: Uri) {
        require(isTreeFolderUri(uri)) {
            "Choose a folder using the system folder picker"
        }
        val treeDocumentId = DocumentsContract.getTreeDocumentId(uri)
        require(treeDocumentId.isNotBlank()) { "Invalid backup folder" }
        context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        backupPreferences.edit().putString(KEY_BACKUP_TREE_URI, uri.toString()).apply()
        _backupStatus.value = MaintenanceBackupStatus(isConfigured = true)
        writeAutoBackupIfConfigured()
        if (_backupStatus.value.errorMessage != null) {
            throw IllegalStateException(_backupStatus.value.errorMessage)
        }
    }

    suspend fun exportBackupJson(): String {
        val snapshot = database.withTransaction {
            maintenanceDao.getAll() to historyDao.getAll()
        }
        val itemArray = JSONArray()
        snapshot.first.forEach { item ->
            itemArray.put(
                JSONObject()
                    .put("id", item.id)
                    .put("sortOrder", item.sortOrder)
                    .put("titleKey", item.titleKey)
                    .put("customTitle", item.customTitle)
                    .put("intervalKm", item.intervalKm ?: JSONObject.NULL)
                    .put("intervalDays", item.intervalDays ?: JSONObject.NULL)
                    .put("lastServiceOdoKm", item.lastServiceOdoKm ?: JSONObject.NULL)
                    .put("lastServiceDateMs", item.lastServiceDateMs ?: JSONObject.NULL)
                    .put("notificationsEnabled", item.notificationsEnabled)
                    .put("lastNotificationCycleKey", item.lastNotificationCycleKey ?: JSONObject.NULL)
                    .put("notes", item.notes)
            )
        }
        val historyArray = JSONArray()
        snapshot.second.forEach { entry ->
            historyArray.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("maintenanceItemId", entry.maintenanceItemId)
                    .put("titleSnapshot", entry.titleSnapshot)
                    .put("servicedAtMs", entry.servicedAtMs)
                    .put("odometerKm", entry.odometerKm ?: JSONObject.NULL)
                    .put("cost", entry.cost ?: JSONObject.NULL)
                    .put("workshop", entry.workshop)
                    .put("notes", entry.notes)
            )
        }
        return JSONObject()
            .put("format", BACKUP_FORMAT)
            .put("version", BACKUP_VERSION)
            .put("createdAtMs", System.currentTimeMillis())
            .put("maintenanceItems", itemArray)
            .put("maintenanceHistory", historyArray)
            .toString(2)
    }

    suspend fun restoreBackupJson(rawJson: String) {
        require(rawJson.isNotBlank() && rawJson.length <= MAX_BACKUP_CHARS) { "Invalid maintenance backup size" }
        val root = JSONObject(rawJson)
        require(root.optString("format") == BACKUP_FORMAT) { "Not a Quick Cockpit maintenance backup" }
        require(root.optInt("version", -1) == BACKUP_VERSION) { "Unsupported maintenance backup version" }
        val itemArray = root.optJSONArray("maintenanceItems")
            ?: throw IllegalArgumentException("Missing maintenance items")
        val historyArray = root.optJSONArray("maintenanceHistory") ?: JSONArray()
        require(itemArray.length() in 1..MAX_ITEMS) { "Invalid maintenance item count" }
        require(historyArray.length() <= MAX_HISTORY) { "Maintenance archive is too large" }

        val restoredItems = mutableListOf<MaintenanceEntity>()
        for (i in 0 until itemArray.length()) {
            val obj = itemArray.optJSONObject(i) ?: throw IllegalArgumentException("Invalid maintenance item")
            val id = obj.optLong("id", -1L)
            val sortOrder = obj.optInt("sortOrder", -1)
            val titleKey = obj.optString("titleKey")
            val customTitle = obj.optString("customTitle")
            val intervalKm = obj.optNullableInt("intervalKm")
            val intervalDays = obj.optNullableInt("intervalDays")
            val lastOdo = obj.optNullableDouble("lastServiceOdoKm")
            val lastDate = obj.optNullableLong("lastServiceDateMs")
            require(id > 0L && sortOrder > 0 && titleKey.isNotBlank()) { "Invalid maintenance item fields" }
            require(intervalKm == null || intervalKm > 0) { "Invalid kilometer interval" }
            require(intervalDays == null || intervalDays > 0) { "Invalid day interval" }
            require(lastOdo == null || (lastOdo.isFinite() && lastOdo >= 0.0)) { "Invalid previous odometer" }
            require(customTitle.length <= 120 && obj.optString("notes").length <= 2000) { "Maintenance text is too long" }
            restoredItems += MaintenanceEntity(
                id = id,
                sortOrder = sortOrder,
                titleKey = titleKey.take(100),
                customTitle = customTitle,
                intervalKm = intervalKm,
                intervalDays = intervalDays,
                lastServiceOdoKm = lastOdo,
                lastServiceDateMs = lastDate,
                notificationsEnabled = obj.optBoolean("notificationsEnabled", true),
                lastNotificationCycleKey = obj.optNullableString("lastNotificationCycleKey"),
                notes = obj.optString("notes")
            )
        }
        require(restoredItems.map { it.id }.distinct().size == restoredItems.size) { "Duplicate maintenance item IDs" }
        val restoredEventKeys = restoredItems.map(::maintenanceEventKey)
        require(restoredEventKeys.distinct().size == restoredEventKeys.size) {
            "Duplicate maintenance reminder keys"
        }

        val itemIds = restoredItems.map { it.id }.toSet()
        val restoredHistory = mutableListOf<MaintenanceHistoryEntity>()
        for (i in 0 until historyArray.length()) {
            val obj = historyArray.optJSONObject(i) ?: throw IllegalArgumentException("Invalid maintenance history entry")
            val id = obj.optLong("id", -1L)
            val itemId = obj.optLong("maintenanceItemId", -1L)
            val servicedAt = obj.optLong("servicedAtMs", -1L)
            val odo = obj.optNullableDouble("odometerKm")
            val cost = obj.optNullableDouble("cost")
            require(id > 0L && itemId in itemIds && servicedAt > 0L) { "Invalid maintenance history fields" }
            require(odo == null || (odo.isFinite() && odo >= 0.0)) { "Invalid maintenance history odometer" }
            require(cost == null || (cost.isFinite() && cost >= 0.0)) { "Invalid maintenance history cost" }
            require(obj.optString("titleSnapshot").length <= 120) { "Invalid history title" }
            restoredHistory += MaintenanceHistoryEntity(
                id = id,
                maintenanceItemId = itemId,
                titleSnapshot = obj.optString("titleSnapshot"),
                servicedAtMs = servicedAt,
                odometerKm = odo,
                cost = cost,
                workshop = obj.optString("workshop").take(120),
                notes = obj.optString("notes").take(1000)
            )
        }
        require(restoredHistory.map { it.id }.distinct().size == restoredHistory.size) { "Duplicate history IDs" }

        reminderMutex.withLock {
            val previousItems = maintenanceDao.getAll()
            database.withTransaction {
                maintenanceDao.deleteAll()
                historyDao.deleteAll()
                maintenanceDao.insertAll(restoredItems)
                historyDao.insertAll(restoredHistory)
            }

            val eventTargets = restoredItems.associate { maintenanceEventKey(it) to it.id.toString() }
            val eventTitles = restoredItems.associate { item ->
                maintenanceEventKey(item) to item.customTitle.ifBlank { item.titleKey }
            }
            val mutedEventKeys = restoredItems
                .filterNot { it.notificationsEnabled }
                .mapTo(mutableSetOf(), ::maintenanceEventKey)
            notificationEvents.reconcileMaintenanceEvents(
                validEventTargets = eventTargets,
                mutedEventKeys = mutedEventKeys,
                validEventTitles = eventTitles,
                nowMs = System.currentTimeMillis()
            )
            // A restored ID can refer to a different row now. Remove stale OS notifications for
            // both the replaced and restored IDs; normal evaluation reposts only valid reminders.
            (previousItems + restoredItems).map { it.id }.distinct().forEach(::cancelReminderNotification)
        }

        refreshBackupStatusFromPreferences()
        scheduleAutoBackup()
    }

    private fun JSONObject.optNullableInt(key: String): Int? {
        val value = opt(key)
        if (value == null || value === JSONObject.NULL) return null
        return when (value) {
            is Number -> value.toInt()
            else -> value.toString().toIntOrNull()
        }
    }

    private fun JSONObject.optNullableLong(key: String): Long? {
        val value = opt(key)
        if (value == null || value === JSONObject.NULL) return null
        return when (value) {
            is Number -> value.toLong()
            else -> value.toString().toLongOrNull()
        }
    }

    private fun JSONObject.optNullableDouble(key: String): Double? {
        val value = opt(key)
        if (value == null || value === JSONObject.NULL) return null
        return when (value) {
            is Number -> value.toDouble()
            else -> value.toString().toDoubleOrNull()
        }
    }

    private fun JSONObject.optNullableString(key: String): String? {
        val value = opt(key)
        return if (value == null || value === JSONObject.NULL) null else value.toString()
    }

    private fun scheduleAutoBackup() {
        scope.launch(ioDispatcher) { writeAutoBackupIfConfigured() }
    }

    private suspend fun writeAutoBackupIfConfigured() {
        backupMutex.withLock {
            val treeUriString = backupPreferences.getString(KEY_BACKUP_TREE_URI, null)
            if (treeUriString.isNullOrBlank()) {
                _backupStatus.value = MaintenanceBackupStatus(isConfigured = false)
                return
            }
            try {
                val treeUri = Uri.parse(treeUriString)
                val treeDocumentId = DocumentsContract.getTreeDocumentId(treeUri)
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocumentId)
                val now = System.currentTimeMillis()
                val timeLabel = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).format(Date(now))
                val fileName = "$BACKUP_FILE_PREFIX$timeLabel.json"
                val backupUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    BACKUP_MIME_TYPE,
                    fileName
                ) ?: throw IllegalStateException("Cannot create backup in selected folder")

                try {
                    val json = exportBackupJson()
                    val output = context.contentResolver.openOutputStream(backupUri, "w")
                        ?: throw IllegalStateException("Backup snapshot is not writable")
                    output.bufferedWriter(Charsets.UTF_8).use { it.write(json) }
                } catch (writeFailure: Throwable) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, backupUri) }
                    throw writeFailure
                }

                pruneOldBackupSnapshots(treeUri, treeDocumentId)
                backupPreferences.edit().putLong(KEY_BACKUP_LAST_SAVED, now).apply()
                _backupStatus.value = MaintenanceBackupStatus(isConfigured = true, lastSavedAtMs = now)
                runCatching {
                    notificationEvents.finishEvent("system:maintenance-backup", "RESOLVED", now)
                }
            } catch (t: Throwable) {
                _backupStatus.value = MaintenanceBackupStatus(
                    isConfigured = true,
                    lastSavedAtMs = backupPreferences.getLong(KEY_BACKUP_LAST_SAVED, 0L).takeIf { it > 0L },
                    errorMessage = t.message ?: "Backup snapshot failed"
                )
                runCatching {
                    notificationEvents.upsertSystemEvent(
                        eventKey = "system:maintenance-backup",
                        eventType = "MAINTENANCE_BACKUP_FAILED",
                        title = "maintenance_backup_failed",
                        message = "تعذر إنشاء النسخة الاحتياطية. تحقق من وسيط التخزين وصلاحية المجلد ثم أعد المحاولة.",
                        severity = "WARNING",
                        source = "MAINTENANCE_BACKUP",
                        targetRoute = "TRIP_MAINTENANCE",
                        targetEntityId = "maintenance_backup",
                        targetSubId = "maintenance_backup"
                    )
                }
            }
        }
    }

    /**
     * Keeps a small rolling set of complete, dated snapshots. Older copies are deleted only
     * after the newly written snapshot has been closed successfully.
     */
    private fun pruneOldBackupSnapshots(treeUri: Uri, treeDocumentId: String) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocumentId)
        val snapshots = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (idIndex >= 0 && nameIndex >= 0) {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIndex) ?: continue
                    val name = cursor.getString(nameIndex) ?: continue
                    if (name.startsWith(BACKUP_FILE_PREFIX) && name.endsWith(".json")) {
                        snapshots += name to id
                    }
                }
            }
        }
        snapshots.sortedByDescending { it.first }
            .drop(MAX_BACKUP_SNAPSHOTS)
            .forEach { (_, documentId) ->
                val staleUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, staleUri) }
            }
    }

    private fun refreshBackupStatusFromPreferences() {
        _backupStatus.value = MaintenanceBackupStatus(
            isConfigured = !backupPreferences.getString(KEY_BACKUP_TREE_URI, null).isNullOrBlank(),
            lastSavedAtMs = backupPreferences.getLong(KEY_BACKUP_LAST_SAVED, 0L).takeIf { it > 0L }
        )
    }
}
