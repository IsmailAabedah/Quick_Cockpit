package com.example.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Local maintenance ledger and maintenance notification scheduler.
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

    private val factoryReminderAckPreferences = context.getSharedPreferences(FACTORY_ACK_PREFS, Context.MODE_PRIVATE)
    private val reminderMutex = Mutex()
    @Volatile private var reminderEvaluationJob: Job? = null

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "maintenance_reminders"
        private const val FACTORY_ACK_PREFS = "factory_maintenance_notification_ack"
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

    suspend fun seedAndRefresh(
        currentOdoKm: Double?,
        language: AppLanguage = AppLanguage.AR
    ) {
        reminderMutex.withLock {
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
            // Repair snapshots written by older builds before reminders are evaluated.
            reconcileLatestServiceSnapshotsLocked()
        }
        refreshFactoryReminders(currentOdoKm, language)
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

    private val pendingArchiveRestoreItemIds = linkedSetOf<Long>()

    suspend fun lockForArchiveRestore() {
        reminderMutex.lock()
    }

    fun unlockAfterArchiveRestore() {
        reminderMutex.unlock()
    }

    suspend fun <T> withArchiveRestoreLock(block: suspend () -> T): T =
        reminderMutex.withLock { block() }

    suspend fun prepareForArchiveRestore() {
        pendingArchiveRestoreItemIds += maintenanceDao.getAll().map { it.id }
    }

    private suspend fun reconcileLatestServiceSnapshotsLocked(): List<MaintenanceEntity> {
        val items = maintenanceDao.getAll()
        items.forEach { item ->
            val latest = historyDao.getLatestForItem(item.id) ?: return@forEach
            if (item.lastServiceDateMs != latest.servicedAtMs ||
                item.lastServiceOdoKm != latest.odometerKm
            ) {
                maintenanceDao.update(
                    item.copy(
                        lastServiceDateMs = latest.servicedAtMs,
                        lastServiceOdoKm = latest.odometerKm,
                        lastNotificationCycleKey = null
                    )
                )
            }
        }
        return maintenanceDao.getAll()
    }

    suspend fun reconcileAfterArchiveRestore(reconcileEvents: Boolean = true) {
        val consistentItems = reconcileLatestServiceSnapshotsLocked()
        val eventTargets = consistentItems.associate { maintenanceEventKey(it) to it.id.toString() }
        val eventTitles = consistentItems.associate { item ->
            maintenanceEventKey(item) to item.customTitle.ifBlank { item.titleKey }
        }
        val mutedEventKeys = consistentItems
            .filterNot { it.notificationsEnabled }
            .mapTo(mutableSetOf(), ::maintenanceEventKey)
        if (reconcileEvents) {
            notificationEvents.reconcileMaintenanceEventsLocked(
                validEventTargets = eventTargets,
                mutedEventKeys = mutedEventKeys,
                validEventTitles = eventTitles,
                nowMs = System.currentTimeMillis()
            )
        }
        (pendingArchiveRestoreItemIds + consistentItems.map { it.id })
            .distinct()
            .forEach(::cancelReminderNotification)
        pendingArchiveRestoreItemIds.clear()
    }
    suspend fun updateItem(item: MaintenanceEntity) {
        require(item.intervalKm == null || item.intervalKm > 0) { "Invalid kilometer interval" }
        require(item.intervalDays == null || item.intervalDays > 0) { "Invalid day interval" }
        reminderMutex.withLock {
            val previous = maintenanceDao.getById(item.id)
                ?: throw IllegalArgumentException("Maintenance item no longer exists")
            val scheduleChanged = previous.intervalKm != item.intervalKm ||
                previous.intervalDays != item.intervalDays
            val notificationSettingChanged = previous.notificationsEnabled != item.notificationsEnabled
            // The latest-service snapshot is derived from maintenance_history and is never
            // edited through the schedule form. Preserve the database's current row as the base
            // so a stale UI object cannot overwrite newer fields. Re-enabling a muted reminder
            // starts a fresh Android notification cycle because the previous notification was cancelled.
            val updated = previous.copy(
                intervalKm = item.intervalKm,
                intervalDays = item.intervalDays,
                notificationsEnabled = item.notificationsEnabled,
                notes = item.notes.trim().take(1000),
                lastNotificationCycleKey = if (scheduleChanged || notificationSettingChanged) {
                    null
                } else {
                    previous.lastNotificationCycleKey
                }
            )
            check(maintenanceDao.update(updated) > 0) { "Maintenance item no longer exists" }

            val updatedEventKey = maintenanceEventKey(updated)
            if (!updated.notificationsEnabled) {
                cancelReminderNotification(updated.id)
                notificationEvents.finishEvent(updatedEventKey, "CANCELLED")
            }
        }
    }

    suspend fun addCustomItem(title: String, intervalKm: Int?, intervalDays: Int?) {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty() && cleanTitle.length <= 80) { "Invalid maintenance title" }
        require(intervalKm == null || intervalKm > 0) { "Invalid kilometer interval" }
        require(intervalDays == null || intervalDays > 0) { "Invalid day interval" }
        reminderMutex.withLock {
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
        }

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
        require(item.intervalKm == null || item.intervalKm > 0) { "Invalid kilometer interval" }
        require(item.intervalDays == null || item.intervalDays > 0) { "Invalid day interval" }

        reminderMutex.withLock {
            val currentItem = maintenanceDao.getById(item.id)
                ?: throw IllegalArgumentException("Maintenance item no longer exists")
            val title = currentItem.customTitle.ifBlank {
                LocalizedStrings.get(AppLanguage.AR).maintNames[currentItem.titleKey] ?: currentItem.titleKey
            }
            var insertedRecordIsLatest = false
            var reminderStateChanged = false
            database.withTransaction {
                val previousServiceDate = currentItem.lastServiceDateMs
                val previousServiceOdo = currentItem.lastServiceOdoKm
                val scheduleChanged = currentItem.intervalKm != item.intervalKm ||
                    currentItem.intervalDays != item.intervalDays
                val insertedId = historyDao.insert(
                    MaintenanceHistoryEntity(
                        maintenanceItemId = currentItem.id,
                        titleSnapshot = title,
                        servicedAtMs = servicedAtMs,
                        odometerKm = odometerKm,
                        cost = cost,
                        workshop = workshop.trim().take(120),
                        notes = notes.trim().take(1000)
                    )
                )
                // Date then row id define the latest service. A backfilled older entry is still
                // archived but must not reset an active reminder or acknowledge factory service.
                val latest = historyDao.getLatestForItem(currentItem.id)
                    ?: throw IllegalStateException("Saved service record could not be read")
                insertedRecordIsLatest = latest.id == insertedId
                reminderStateChanged = scheduleChanged ||
                    previousServiceDate != latest.servicedAtMs ||
                    previousServiceOdo != latest.odometerKm ||
                    insertedRecordIsLatest
                check(
                    maintenanceDao.update(
                        currentItem.copy(
                            intervalKm = item.intervalKm,
                            intervalDays = item.intervalDays,
                            lastServiceDateMs = latest.servicedAtMs,
                            lastServiceOdoKm = latest.odometerKm,
                            lastNotificationCycleKey = if (reminderStateChanged) null else currentItem.lastNotificationCycleKey
                        )
                    ) > 0
                ) { "Maintenance item no longer exists" }
            }
            if (reminderStateChanged) {
                cancelReminderNotification(currentItem.id)
                notificationEvents.finishEvent(maintenanceEventKey(currentItem), "RESOLVED")
            }
            if (insertedRecordIsLatest && currentItem.customTitle.isBlank()) {
                FACTORY_KEYS.filter { it.second == currentItem.titleKey }.forEach { (systemKey, _) ->
                    val currentFactoryValue = runCatching {
                        Settings.System.getString(context.contentResolver, systemKey)
                    }.getOrNull()
                    if (!currentFactoryValue.isNullOrBlank()) {
                        factoryReminderAckPreferences.edit().putString(systemKey, currentFactoryValue).apply()
                    }
                }
            }
        }
    }

    suspend fun updateServiceRecord(
        entryId: Long,
        servicedAtMs: Long,
        odometerKm: Double?,
        cost: Double?,
        workshop: String,
        notes: String
    ) {
        require(entryId > 0L) { "Invalid service record id" }
        require(servicedAtMs > 0L) { "Invalid service date" }
        require(odometerKm == null || (odometerKm.isFinite() && odometerKm >= 0.0)) {
            "Invalid service odometer"
        }
        require(cost == null || (cost.isFinite() && cost >= 0.0)) { "Invalid service cost" }

        reminderMutex.withLock {
            var reminderStateChanged = false
            val item = database.withTransaction {
                val existing = historyDao.getById(entryId)
                    ?: throw IllegalArgumentException("Service record no longer exists")
                val currentItem = maintenanceDao.getById(existing.maintenanceItemId)
                    ?: throw IllegalStateException("Service record has no maintenance item")
                val oldServiceDate = currentItem.lastServiceDateMs
                val oldServiceOdo = currentItem.lastServiceOdoKm
                check(
                    historyDao.update(
                        existing.copy(
                            servicedAtMs = servicedAtMs,
                            odometerKm = odometerKm,
                            cost = cost,
                            workshop = workshop.trim().take(120),
                            notes = notes.trim().take(1000)
                        )
                    ) > 0
                ) { "Service record no longer exists" }
                val latest = historyDao.getLatestForItem(currentItem.id)
                reminderStateChanged = oldServiceDate != latest?.servicedAtMs ||
                    oldServiceOdo != latest?.odometerKm
                val updatedItem = currentItem.copy(
                    lastServiceDateMs = latest?.servicedAtMs,
                    lastServiceOdoKm = latest?.odometerKm,
                    lastNotificationCycleKey = if (reminderStateChanged) null else currentItem.lastNotificationCycleKey
                )
                check(maintenanceDao.update(updatedItem) > 0) { "Maintenance item no longer exists" }
                updatedItem
            }
            if (reminderStateChanged) {
                cancelReminderNotification(item.id)
                notificationEvents.finishEvent(maintenanceEventKey(item), "RESOLVED")
            }
        }
    }

    fun evaluateReminders(currentOdoKm: Double?, language: AppLanguage) {
        // Coalesce rapid CAN updates. The most recent odometer/settings snapshot wins.
        reminderEvaluationJob?.cancel()
        reminderEvaluationJob = scope.launch(ioDispatcher) {
            delay(200L)
            refreshFactoryReminders(currentOdoKm, language)
            reminderMutex.withLock {
                val nowMs = System.currentTimeMillis()
                val allItems = maintenanceDao.getAll()
                allItems.forEach { item ->
                    if (!item.notificationsEnabled) {
                        notificationEvents.finishEvent(maintenanceEventKey(item), "CANCELLED", nowMs)
                        cancelReminderNotification(item.id)
                        return@forEach
                    }

                    val hasKmAnchor = item.intervalKm != null &&
                        item.intervalKm > 0 && item.lastServiceOdoKm != null
                    val hasDateAnchor = item.intervalDays != null &&
                        item.intervalDays > 0 && (item.lastServiceDateMs ?: 0L) > 0L
                    val status = MaintenanceSchedulePolicy.evaluate(item, currentOdoKm, nowMs)
                    if (!status.hasKnownSchedule) {
                        val factoryStillDue = item.customTitle.isBlank() &&
                            isFactoryReminderDueForCenter(item.titleKey)
                        // A valid mileage schedule with a temporarily unavailable/stale odometer
                        // is unknown, not resolved. Keep its existing event and system reminder.
                        if (!hasKmAnchor && !hasDateAnchor) {
                            if (!factoryStillDue) {
                                notificationEvents.finishEvent(maintenanceEventKey(item), "CANCELLED", nowMs)
                                cancelReminderNotification(item.id)
                            }
                        }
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

                    notificationEvents.upsertMaintenanceReminder(
                        eventKey = maintenanceEventKey(item),
                        eventType = "MAINTENANCE_LEDGER_DUE",
                        title = item.customTitle.ifBlank { item.titleKey },
                        message = buildReminderBody(status, language),
                        source = "MAINTENANCE_LEDGER",
                        targetEntityId = item.id.toString(),
                        targetSubId = "maintenance_item",
                        nowMs = nowMs
                    )

                    val notificationKey = buildReminderNotificationKey(item, status, language)
                    if (item.lastNotificationCycleKey == notificationKey) return@forEach
                    if (!canPostNotifications()) return@forEach
                    if (postReminderNotification(item, status, language, nowMs)) {
                        maintenanceDao.update(item.copy(lastNotificationCycleKey = notificationKey))
                    }
                }
            }
        }
    }

    private fun buildReminderNotificationKey(
        item: MaintenanceEntity,
        status: MaintenanceScheduleStatus,
        language: AppLanguage
    ): String = buildString {
        append(item.lastServiceDateMs ?: 0L)
        append('|')
        append(item.lastServiceOdoKm ?: -1.0)
        append('|')
        append(item.intervalKm ?: -1)
        append('|')
        append(item.intervalDays ?: -1)
        append('|')
        append(if (status.isOverdue) "OVERDUE" else "DUE_SOON")
        append('|')
        append(status.kmRemaining?.let { kotlin.math.floor(it / 100.0).toInt() } ?: "-")
        append('|')
        append(status.daysRemaining ?: "-")
        append('|')
        append(language.name)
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
            .setOnlyAlertOnce(true)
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


}
