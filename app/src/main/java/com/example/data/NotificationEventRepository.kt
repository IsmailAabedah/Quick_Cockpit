package com.example.data

import androidx.room.withTransaction
import com.example.model.ActiveAlert
import com.example.model.AlertType
import com.example.model.VehicleState
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Durable inbox for important launcher events.
 *
 * This repository is deliberately downstream from AlertEngine: it stores event history but never
 * controls live alert visibility, audio playback, or the vehicle alert dialog.
 */
class NotificationEventRepository(
    private val database: AppDatabase
) {
    private val dao = database.notificationEventDao()
    private val eventMutationMutex = Mutex()
    private var lastAcceptedVehicleSyncAtMs = 0L
    private var lastHistoryPruneAtMs = 0L

    val events = dao.observeAll()

    /**
     * Retains every active and unread event, plus the newest bounded set of read history rows.
     * Called once at startup and then throttled from normal event mutations.
     */
    suspend fun pruneHistory() = eventMutationMutex.withLock {
        database.withTransaction {
            dao.pruneReadHistory(MAX_RETAINED_READ_HISTORY)
            lastHistoryPruneAtMs = System.currentTimeMillis()
        }
    }

    private suspend fun pruneHistoryIfDue(nowMs: Long) {
        val isFirstPrune = lastHistoryPruneAtMs == 0L
        val intervalElapsed = nowMs >= lastHistoryPruneAtMs &&
            nowMs - lastHistoryPruneAtMs >= HISTORY_PRUNE_INTERVAL_MS
        if (isFirstPrune || intervalElapsed) {
            dao.pruneReadHistory(MAX_RETAINED_READ_HISTORY)
            lastHistoryPruneAtMs = nowMs
        }
    }

    suspend fun markRead(id: Long) = eventMutationMutex.withLock {
        dao.markRead(id)
    }

    suspend fun markReadByKey(eventKey: String) = eventMutationMutex.withLock {
        if (eventKey.isNotBlank()) dao.markReadByKey(eventKey)
    }

    suspend fun clearHistory() = eventMutationMutex.withLock {
        dao.clearHistory()
    }

    /**
     * Reconciles active ledger reminders after a maintenance restore.
     * Factory-only reminders are left intact because they are sourced from system settings,
     * not from a user-owned maintenance row.
     */
    suspend fun lockForArchiveRestore() {
        eventMutationMutex.lock()
    }

    fun unlockAfterArchiveRestore() {
        eventMutationMutex.unlock()
    }

    suspend fun <T> withArchiveRestoreLock(block: suspend () -> T): T {
        eventMutationMutex.lock()
        return try {
            block()
        } finally {
            eventMutationMutex.unlock()
        }
    }

    suspend fun reconcileMaintenanceEvents(
        validEventTargets: Map<String, String>,
        mutedEventKeys: Set<String>,
        validEventTitles: Map<String, String> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ) = eventMutationMutex.withLock {
        reconcileMaintenanceEventsLocked(
            validEventTargets = validEventTargets,
            mutedEventKeys = mutedEventKeys,
            validEventTitles = validEventTitles,
            nowMs = nowMs
        )
    }

    /**
     * Must be called only while the archive restore lock is held.
     */
    suspend fun reconcileMaintenanceEventsLocked(
        validEventTargets: Map<String, String>,
        mutedEventKeys: Set<String>,
        validEventTitles: Map<String, String> = emptyMap(),
        nowMs: Long = System.currentTimeMillis()
    ) {
        database.withTransaction {
            dao.getActiveByCategory("MAINTENANCE").forEach { existing ->
                val isLedgerReminderKey = existing.eventKey.startsWith("maintenance:") ||
                    existing.eventKey.startsWith("maintenance-catalog:")
                if (!isLedgerReminderKey || existing.targetSubId == "factory_reminder") {
                    return@forEach
                }

                val expectedTargetId = validEventTargets[existing.eventKey]
                val removedOrReassigned = expectedTargetId == null ||
                    existing.targetEntityId != expectedTargetId
                val muted = existing.eventKey in mutedEventKeys
                val identityChanged = validEventTitles[existing.eventKey]
                    ?.let { expectedTitle -> existing.title != expectedTitle }
                    ?: false
                if ((removedOrReassigned || muted || identityChanged) &&
                    nowMs >= existing.lastUpdatedAtMs
                ) {
                    dao.update(
                        existing.copy(
                            status = "CANCELLED",
                            resolvedAtMs = nowMs,
                            lastUpdatedAtMs = nowMs
                        )
                    )
                }
            }
        }
        pruneHistoryIfDue(nowMs)
    }

    suspend fun syncVehicleAlerts(
        alerts: List<ActiveAlert>,
        resolvableTypes: Set<AlertType>,
        cancelledTypes: Set<AlertType>,
        vehicle: VehicleState,
        nowMs: Long
    ) = eventMutationMutex.withLock {
        if (nowMs < lastAcceptedVehicleSyncAtMs) return@withLock
        lastAcceptedVehicleSyncAtMs = nowMs
        val incomingTypes = alerts.mapTo(mutableSetOf()) { it.type }
        val dangerousDoorEscalation = AlertType.DANGEROUS_DOOR_WHILE_MOVING in incomingTypes
        val dangerousTrunkEscalation = AlertType.DANGEROUS_TRUNK_WHILE_MOVING in incomingTypes
        val sideDoorTypes = setOf(
            AlertType.DOOR_FL_OPEN, AlertType.DOOR_FR_OPEN,
            AlertType.DOOR_RL_OPEN, AlertType.DOOR_RR_OPEN
        )
        val alertsForInbox = alerts.filterNot { alert ->
            alert.type == AlertType.ENGINE_RUNNING_DOOR_OPEN ||
                (dangerousDoorEscalation && alert.type in sideDoorTypes) ||
                (dangerousTrunkEscalation && alert.type == AlertType.TRUNK_OPEN)
        }
        val activeTypes = alertsForInbox.mapTo(mutableSetOf()) { it.type }
        database.withTransaction {
            alertsForInbox.forEach { alert ->
                val key = "vehicle:" + alert.type.name
                val target = targetFor(alert, vehicle)
                val latest = dao.findLatestByKey(key)
                val existing = latest?.takeIf { it.status == "ACTIVE" }
                if (existing == null) {
                    // A terminal event is a lifecycle fence. A stale snapshot must not resurrect
                    // an alert already resolved or cancelled by a newer producer/evaluation.
                    val terminalAt = latest?.let {
                        maxOf(it.lastUpdatedAtMs, it.resolvedAtMs ?: Long.MIN_VALUE)
                    }
                    if (latest == null || (latest.status != "ACTIVE" && nowMs > (terminalAt ?: Long.MIN_VALUE))) {
                        dao.insert(
                            NotificationEventEntity(
                                eventKey = key,
                                category = "VEHICLE",
                                eventType = alert.type.name,
                                title = alert.titleKey,
                                severity = if (alert.isExperimental) "WARNING" else alert.severity.name,
                                message = alert.message,
                                source = sourceFor(alert, vehicle),
                                createdAtMs = nowMs,
                                lastUpdatedAtMs = nowMs,
                                status = "ACTIVE",
                                isRead = false,
                                targetRoute = target.first,
                                targetEntityId = target.second,
                                targetSubId = target.third,
                                details = if (alert.isExperimental) {
                                    "EXPERIMENTAL: This is a heuristic reminder and is not definitive proof that the key is outside the vehicle."
                                } else ""
                            )
                        )
                    }
                } else if (nowMs >= existing.lastUpdatedAtMs) {
                    // Another vehicle producer (currently the independent factory-exit lights
                    // monitor) can write the same semantic event. Never let an older AlertEngine
                    // snapshot overwrite its message/source or move the event timestamp backwards.
                    val storedSeverity = if (alert.isExperimental) "WARNING" else alert.severity.name
                    val next = existing.copy(
                        severity = storedSeverity,
                        title = alert.titleKey,
                        message = alert.message,
                        source = sourceFor(alert, vehicle),
                        lastUpdatedAtMs = if (
                            existing.severity != storedSeverity ||
                            existing.message != alert.message ||
                            existing.targetSubId != target.third ||
                            nowMs - existing.lastUpdatedAtMs >= UPDATE_THROTTLE_MS
                        ) nowMs else existing.lastUpdatedAtMs,
                        targetRoute = target.first,
                        targetEntityId = target.second,
                        targetSubId = target.third,
                        details = if (alert.isExperimental) {
                            "EXPERIMENTAL: This is a heuristic reminder and is not definitive proof that the key is outside the vehicle."
                        } else ""
                    )
                    if (next != existing) dao.update(next)
                }
            }

            (resolvableTypes - activeTypes).forEach { type ->
                val key = "vehicle:" + type.name
                dao.findActiveByKey(key)?.let { existing ->
                    if (nowMs >= existing.lastUpdatedAtMs) {
                        dao.update(existing.copy(status = "RESOLVED", resolvedAtMs = nowMs, lastUpdatedAtMs = nowMs))
                    }
                }
            }

            (cancelledTypes - activeTypes).forEach { type ->
                val key = "vehicle:" + type.name
                dao.findActiveByKey(key)?.let { existing ->
                    if (nowMs >= existing.lastUpdatedAtMs) {
                        dao.update(existing.copy(status = "CANCELLED", resolvedAtMs = nowMs, lastUpdatedAtMs = nowMs))
                    }
                }
            }
        }
        pruneHistoryIfDue(nowMs)
    }

    suspend fun upsertVehicleReminder(
        eventKey: String,
        eventType: String,
        title: String,
        message: String,
        severity: String,
        source: String,
        targetEntityId: String,
        targetSubId: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ) = eventMutationMutex.withLock {
        // This producer is independent from AlertEngine's complete vehicle snapshot. Its own
        // event timestamps provide ordering; a concurrent snapshot must not suppress it.
        database.withTransaction {
            val latest = dao.findLatestByKey(eventKey)
            val existing = latest?.takeIf { it.status == "ACTIVE" }
            val latestIsTerminal = latest != null && latest.status != "ACTIVE"
            val terminalAt = latest?.let {
                maxOf(it.lastUpdatedAtMs, it.resolvedAtMs ?: Long.MIN_VALUE)
            }
            val isNewCycle = latest == null ||
                (latestIsTerminal && nowMs > (terminalAt ?: Long.MIN_VALUE))
            if (isNewCycle) {
                dao.insert(
                    NotificationEventEntity(
                        eventKey = eventKey,
                        category = "VEHICLE",
                        eventType = eventType,
                        title = title,
                        severity = severity,
                        message = message,
                        source = source,
                        createdAtMs = nowMs,
                        lastUpdatedAtMs = nowMs,
                        status = "ACTIVE",
                        isRead = false,
                        targetRoute = "VEHICLE_DETAILS",
                        targetEntityId = targetEntityId,
                        targetSubId = targetSubId
                    )
                )
            } else if (existing != null && nowMs >= existing.lastUpdatedAtMs) {
                val next = existing.copy(
                    category = "VEHICLE",
                    eventType = eventType,
                    title = title,
                    severity = severity,
                    message = message,
                    source = source,
                    lastUpdatedAtMs = nowMs,
                    targetRoute = "VEHICLE_DETAILS",
                    targetEntityId = targetEntityId,
                    targetSubId = targetSubId
                )
                if (next != existing) dao.update(next)
            }
        }
        pruneHistoryIfDue(nowMs)
    }

    suspend fun upsertMaintenanceReminder(
        eventKey: String,
        eventType: String,
        title: String,
        message: String,
        source: String,
        targetEntityId: String,
        targetSubId: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ) = eventMutationMutex.withLock {
        database.withTransaction {
            val latest = dao.findLatestByKey(eventKey)
            val existing = latest?.takeIf { it.status == "ACTIVE" }
            val latestIsTerminal = latest != null && latest.status != "ACTIVE"
            val terminalAt = latest?.let {
                maxOf(it.lastUpdatedAtMs, it.resolvedAtMs ?: Long.MIN_VALUE)
            }
            val isNewerThanTerminal = latestIsTerminal &&
                nowMs > (terminalAt ?: Long.MIN_VALUE)
            if (latest == null || isNewerThanTerminal) {
                dao.insert(
                    NotificationEventEntity(
                        eventKey = eventKey,
                        category = "MAINTENANCE",
                        eventType = eventType,
                        title = title,
                        severity = "INFO",
                        message = message,
                        source = source,
                        createdAtMs = nowMs,
                        lastUpdatedAtMs = nowMs,
                        status = "ACTIVE",
                        isRead = false,
                        targetRoute = "TRIP_MAINTENANCE",
                        targetEntityId = targetEntityId,
                        targetSubId = targetSubId
                    )
                )
            } else if (existing != null && nowMs >= existing.lastUpdatedAtMs) {
                val payloadChanged = existing.category != "MAINTENANCE" ||
                    existing.eventType != eventType ||
                    existing.severity != "INFO" ||
                    existing.title != title ||
                    existing.message != message ||
                    existing.source != source ||
                    existing.targetRoute != "TRIP_MAINTENANCE" ||
                    existing.targetEntityId != targetEntityId ||
                    existing.targetSubId != targetSubId
                val shouldRefreshTimestamp = payloadChanged ||
                    nowMs - existing.lastUpdatedAtMs >= UPDATE_THROTTLE_MS
                val next = existing.copy(
                    category = "MAINTENANCE",
                    eventType = eventType,
                    severity = "INFO",
                    title = title,
                    message = message,
                    source = source,
                    lastUpdatedAtMs = if (shouldRefreshTimestamp) nowMs else existing.lastUpdatedAtMs,
                    targetRoute = "TRIP_MAINTENANCE",
                    targetEntityId = targetEntityId,
                    targetSubId = targetSubId
                )
                if (next != existing) dao.update(next)
            }
        }
        pruneHistoryIfDue(nowMs)
    }

    suspend fun upsertSystemEvent(
        eventKey: String,
        eventType: String,
        title: String,
        message: String,
        severity: String = "WARNING",
        source: String,
        targetRoute: String,
        targetEntityId: String? = null,
        targetSubId: String? = null,
        nowMs: Long = System.currentTimeMillis()
    ) = eventMutationMutex.withLock {
        database.withTransaction {
            val latest = dao.findLatestByKey(eventKey)
            val existing = latest?.takeIf { it.status == "ACTIVE" }
            val latestIsTerminal = latest != null && latest.status != "ACTIVE"
            val terminalAt = latest?.let {
                maxOf(it.lastUpdatedAtMs, it.resolvedAtMs ?: Long.MIN_VALUE)
            }
            val isNewerThanTerminal = latestIsTerminal &&
                nowMs > (terminalAt ?: Long.MIN_VALUE)
            if (latest == null || isNewerThanTerminal) {
                dao.insert(
                    NotificationEventEntity(
                        eventKey = eventKey,
                        category = "SYSTEM",
                        eventType = eventType,
                        title = title,
                        severity = severity,
                        message = message,
                        source = source,
                        createdAtMs = nowMs,
                        lastUpdatedAtMs = nowMs,
                        status = "ACTIVE",
                        isRead = false,
                        targetRoute = targetRoute,
                        targetEntityId = targetEntityId,
                        targetSubId = targetSubId
                    )
                )
            } else if (existing != null && nowMs >= existing.lastUpdatedAtMs) {
                dao.update(
                    existing.copy(
                        category = "SYSTEM",
                        eventType = eventType,
                        title = title,
                        severity = severity,
                        message = message,
                        source = source,
                        lastUpdatedAtMs = nowMs,
                        targetRoute = targetRoute,
                        targetEntityId = targetEntityId,
                        targetSubId = targetSubId
                    )
                )
            }
        }
        pruneHistoryIfDue(nowMs)
    }

    suspend fun finishEvent(
        eventKey: String,
        status: String = "RESOLVED",
        nowMs: Long = System.currentTimeMillis()
    ) {
        require(status == "RESOLVED" || status == "CANCELLED") { "Unsupported terminal event status" }
        eventMutationMutex.withLock {
            if (eventKey.startsWith("vehicle:")) {
                lastAcceptedVehicleSyncAtMs = maxOf(lastAcceptedVehicleSyncAtMs, nowMs)
            }
            database.withTransaction {
                dao.findActiveByKey(eventKey)?.let { existing ->
                    if (nowMs >= existing.lastUpdatedAtMs) {
                        dao.update(existing.copy(status = status, resolvedAtMs = nowMs, lastUpdatedAtMs = nowMs))
                    }
                }
            }
        }
        pruneHistoryIfDue(nowMs)
    }

    private fun targetFor(alert: ActiveAlert, vehicle: VehicleState): Triple<String, String, String?> {
        val type = alert.type
        val route = when (type) {
            AlertType.OVERSPEED -> "DASHBOARD"
            AlertType.MAINTENANCE_DUE -> "TRIP_MAINTENANCE"
            else -> "VEHICLE_DETAILS"
        }
        val entity = when (type) {
            AlertType.DOOR_FL_OPEN,
            AlertType.DOOR_FR_OPEN,
            AlertType.DOOR_RL_OPEN,
            AlertType.DOOR_RR_OPEN,
            AlertType.TRUNK_OPEN,
            AlertType.DANGEROUS_DOOR_WHILE_MOVING,
            AlertType.DANGEROUS_TRUNK_WHILE_MOVING,
            AlertType.ENGINE_RUNNING_DOOR_OPEN -> "doors"
            AlertType.DRIVER_SEATBELT_UNBUCKLED,
            AlertType.DANGEROUS_SEATBELT_WHILE_MOVING -> "seatbelt"
            AlertType.TPMS_LOW_PRESSURE,
            AlertType.TPMS_HIGH_PRESSURE,
            AlertType.TPMS_HIGH_TEMP,
            AlertType.TPMS_SENSOR_ERROR,
            AlertType.TPMS_LEAK,
            AlertType.TPMS_LOW_BATTERY -> "tpms"
            AlertType.TRANSMISSION_WARNING -> "transmission"
            AlertType.HANDBRAKE_WHILE_MOVING -> "handbrake"
            AlertType.LIGHTS_LEFT_ON -> "lighting"
            AlertType.OVERSPEED -> "speed"
            AlertType.REMOTE_KEY_LEFT_EXPERIMENTAL -> "remote_key"
            AlertType.MAINTENANCE_DUE -> "maintenance"
        }
        val subId = when (type) {
            AlertType.DOOR_FL_OPEN -> "door_fl"
            AlertType.DOOR_FR_OPEN -> "door_fr"
            AlertType.DOOR_RL_OPEN -> "door_rl"
            AlertType.DOOR_RR_OPEN -> "door_rr"
            AlertType.TRUNK_OPEN -> "trunk"
            AlertType.TPMS_LOW_PRESSURE -> vehicle.tpms.wheels
                .filter { !it.isCached && it.isReady && it.pressureStatus in 1..2 }
                .joinToString(",") { it.position.name }
            AlertType.TPMS_HIGH_PRESSURE -> vehicle.tpms.wheels
                .filter { !it.isCached && it.isReady && it.pressureStatus in 3..4 }
                .joinToString(",") { it.position.name }
            AlertType.TPMS_HIGH_TEMP -> vehicle.tpms.wheels
                .filter { !it.isCached && it.isReady && it.tempStatus >= 3 }
                .joinToString(",") { it.position.name }
            AlertType.TPMS_LEAK -> vehicle.tpms.wheels
                .filter { !it.isCached && it.airLeakError }
                .joinToString(",") { it.position.name }
            AlertType.TPMS_SENSOR_ERROR -> vehicle.tpms.wheels
                .filter { !it.isCached && it.sensorError }
                .joinToString(",") { it.position.name }
            AlertType.TPMS_LOW_BATTERY -> vehicle.tpms.wheels
                .filter { !it.isCached && !it.sensorError && it.lowBattery }
                .joinToString(",") { it.position.name }
            else -> null
        }.takeIf { !it.isNullOrBlank() }
        return Triple(route, entity, subId)
    }

    private fun sourceFor(alert: ActiveAlert, vehicle: VehicleState): String =
        if (alert.isExperimental) "EXPERIMENTAL" else when (alert.type) {
            AlertType.OVERSPEED -> vehicle.speedKmh.source.ifBlank { "UNKNOWN" }
            AlertType.DOOR_FL_OPEN,
            AlertType.DOOR_FR_OPEN,
            AlertType.DOOR_RL_OPEN,
            AlertType.DOOR_RR_OPEN,
            AlertType.TRUNK_OPEN,
            AlertType.DANGEROUS_DOOR_WHILE_MOVING,
            AlertType.DANGEROUS_TRUNK_WHILE_MOVING,
            AlertType.ENGINE_RUNNING_DOOR_OPEN -> "CAN564"
            AlertType.TPMS_LOW_PRESSURE,
            AlertType.TPMS_HIGH_PRESSURE,
            AlertType.TPMS_HIGH_TEMP,
            AlertType.TPMS_LEAK,
            AlertType.TPMS_SENSOR_ERROR,
            AlertType.TPMS_LOW_BATTERY -> "CAN1042+1043"
            AlertType.TRANSMISSION_WARNING -> "CAN1218"
            AlertType.HANDBRAKE_WHILE_MOVING -> "CAN564+" + vehicle.speedKmh.source
            AlertType.DRIVER_SEATBELT_UNBUCKLED,
            AlertType.DANGEROUS_SEATBELT_WHILE_MOVING -> "CAN564+" + vehicle.speedKmh.source
            AlertType.LIGHTS_LEFT_ON -> "CAN963+577"
            AlertType.REMOTE_KEY_LEFT_EXPERIMENTAL -> "EXPERIMENTAL"
            AlertType.MAINTENANCE_DUE -> "LOCAL"
        }

    private companion object {
        const val UPDATE_THROTTLE_MS = 15_000L
        const val MAX_RETAINED_READ_HISTORY = 500
        const val HISTORY_PRUNE_INTERVAL_MS = 6 * 60 * 60 * 1_000L
    }
}
