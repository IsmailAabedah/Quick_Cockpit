package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.NotificationEventEntity
import com.example.data.NotificationEventRepository
import com.example.alerts.VehicleNotificationAlertPolicy
import com.example.model.ActiveAlert
import com.example.model.AlertSeverity
import com.example.model.AlertType
import com.example.model.VehicleState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationEventRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: NotificationEventRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NotificationEventRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun sameActiveEventKeyUpdatesOneRowAndPreservesReadState() = runBlocking {
        repository.upsertMaintenanceReminder(
            eventKey = "maintenance:oil",
            eventType = "MAINTENANCE_LEDGER_DUE",
            title = "maint_engine_oil_replace",
            message = "500 km remaining",
            source = "MAINTENANCE_LEDGER",
            targetEntityId = "7",
            targetSubId = "maintenance_item",
            nowMs = 1_000L
        )
        val first = database.notificationEventDao().observeAll().first().single()
        repository.markRead(first.id)

        repository.upsertMaintenanceReminder(
            eventKey = "maintenance:oil",
            eventType = "MAINTENANCE_LEDGER_DUE",
            title = "maint_engine_oil_replace",
            message = "300 km remaining",
            source = "MAINTENANCE_LEDGER",
            targetEntityId = "7",
            targetSubId = "maintenance_item",
            nowMs = 2_000L
        )

        val rows = database.notificationEventDao().observeAll().first()
        assertEquals(1, rows.size)
        assertEquals("300 km remaining", rows.single().message)
        assertTrue(rows.single().isRead)
        assertEquals(1_000L, rows.single().createdAtMs)
        assertEquals(2_000L, rows.single().lastUpdatedAtMs)
    }

    @Test
    fun staleReminderRefreshCannotRecreateResolvedEventAndLaterCycleCreatesNewRow() = runBlocking {
        repository.upsertMaintenanceReminder(
            eventKey = "maintenance:oil",
            eventType = "MAINTENANCE_LEDGER_DUE",
            title = "maint_engine_oil_replace",
            message = "Due soon",
            source = "MAINTENANCE_LEDGER",
            targetEntityId = "7",
            targetSubId = "maintenance_item",
            nowMs = 1_000L
        )
        repository.finishEvent("maintenance:oil", "RESOLVED", 3_000L)

        repository.upsertMaintenanceReminder(
            eventKey = "maintenance:oil",
            eventType = "MAINTENANCE_LEDGER_DUE",
            title = "maint_engine_oil_replace",
            message = "Stale evaluation",
            source = "MAINTENANCE_LEDGER",
            targetEntityId = "7",
            targetSubId = "maintenance_item",
            nowMs = 2_000L
        )
        var rows = database.notificationEventDao().observeAll().first()
        assertEquals(1, rows.size)
        assertEquals("RESOLVED", rows.single().status)
        assertFalse(rows.single().message == "Stale evaluation")

        repository.upsertMaintenanceReminder(
            eventKey = "maintenance:oil",
            eventType = "MAINTENANCE_LEDGER_DUE",
            title = "maint_engine_oil_replace",
            message = "A later service cycle",
            source = "MAINTENANCE_LEDGER",
            targetEntityId = "7",
            targetSubId = "maintenance_item",
            nowMs = 4_000L
        )
        rows = database.notificationEventDao().observeAll().first()
        assertEquals(2, rows.size)
        assertEquals("RESOLVED", rows.first { it.createdAtMs == 1_000L }.status)
        assertEquals("ACTIVE", rows.first { it.createdAtMs == 4_000L }.status)
    }

    @Test
    fun independentVehicleReminderIsNotDroppedByANewerAlertEngineSnapshot() = runBlocking {
        repository.syncVehicleAlerts(
            alerts = emptyList(),
            resolvableTypes = emptySet(),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 2_000L
        )

        // The separate factory-exit monitor may report a transition sampled just before the
        // most recent AlertEngine snapshot. Its event must still be accepted independently.
        repository.upsertVehicleReminder(
            eventKey = "vehicle:LIGHTS_LEFT_ON",
            eventType = "LIGHTS_LEFT_ON",
            title = "lights_on",
            message = "Exterior lights remain on",
            severity = "WARNING",
            source = "CAN577+963+564_FACTORY_EXIT",
            targetEntityId = "lighting",
            nowMs = 1_999L
        )

        val rows = database.notificationEventDao().observeAll().first()
        assertEquals(1, rows.size)
        assertEquals("vehicle:LIGHTS_LEFT_ON", rows.single().eventKey)
        assertEquals("ACTIVE", rows.single().status)
    }


    @Test
    fun vehicleAlertLifecycleCreatesUpdatesResolvesAndReactivates() = runBlocking {
        val firstAlert = ActiveAlert(
            id = "door_fl",
            type = AlertType.DOOR_FL_OPEN,
            severity = AlertSeverity.WARNING,
            titleKey = "door_fl",
            message = "Front-left door open",
            triggeredAtMs = 1_000L
        )
        repository.syncVehicleAlerts(
            alerts = listOf(firstAlert),
            resolvableTypes = emptySet(),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 1_000L
        )

        var rows = database.notificationEventDao().observeAll().first()
        assertEquals(1, rows.size)
        val firstEvent = rows.single()
        assertEquals("vehicle:DOOR_FL_OPEN", firstEvent.eventKey)
        assertEquals("ACTIVE", firstEvent.status)
        assertEquals("VEHICLE_DETAILS", firstEvent.targetRoute)
        assertEquals("doors", firstEvent.targetEntityId)
        repository.markRead(firstEvent.id)

        repository.syncVehicleAlerts(
            alerts = listOf(firstAlert.copy(message = "Front-left door remains open")),
            resolvableTypes = emptySet(),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 2_000L
        )
        rows = database.notificationEventDao().observeAll().first()
        assertEquals(1, rows.size)
        assertEquals("Front-left door remains open", rows.single().message)
        assertTrue(rows.single().isRead)
        assertEquals(1_000L, rows.single().createdAtMs)
        assertEquals(2_000L, rows.single().lastUpdatedAtMs)

        repository.syncVehicleAlerts(
            alerts = emptyList(),
            resolvableTypes = setOf(AlertType.DOOR_FL_OPEN),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 3_000L
        )
        rows = database.notificationEventDao().observeAll().first()
        assertEquals("RESOLVED", rows.single().status)
        assertEquals(3_000L, rows.single().resolvedAtMs)

        repository.syncVehicleAlerts(
            alerts = listOf(firstAlert.copy(message = "Door opened again", triggeredAtMs = 4_000L)),
            resolvableTypes = emptySet(),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 4_000L
        )
        rows = database.notificationEventDao().observeAll().first()
        assertEquals(2, rows.size)
        val active = rows.single { it.status == "ACTIVE" }
        assertEquals("Door opened again", active.message)
        assertFalse(active.isRead)
    }


    @Test
    fun staleVehicleSnapshotCannotRecreateAnEventAfterNewerTerminalState() = runBlocking {
        val alert = ActiveAlert(
            id = "door_fl",
            type = AlertType.DOOR_FL_OPEN,
            severity = AlertSeverity.WARNING,
            titleKey = "door_fl",
            message = "Front-left door open",
            triggeredAtMs = 1_000L
        )
        repository.syncVehicleAlerts(
            alerts = listOf(alert),
            resolvableTypes = emptySet(),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 1_000L
        )
        // Simulate a newer terminal state written by the independent persistence path,
        // without advancing this repository instance's AlertEngine snapshot watermark.
        val stored = database.notificationEventDao().observeAll().first().single()
        database.notificationEventDao().update(
            stored.copy(status = "RESOLVED", resolvedAtMs = 5_000L, lastUpdatedAtMs = 5_000L)
        )

        repository.syncVehicleAlerts(
            alerts = listOf(alert.copy(message = "Stale door-open snapshot", triggeredAtMs = 4_000L)),
            resolvableTypes = emptySet(),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 4_000L
        )
        var rows = database.notificationEventDao().observeAll().first()
        assertEquals(1, rows.size)
        assertEquals("RESOLVED", rows.single().status)
        assertEquals(1_000L, rows.single().createdAtMs)

        repository.syncVehicleAlerts(
            alerts = listOf(alert.copy(message = "Door opened in a new cycle", triggeredAtMs = 6_000L)),
            resolvableTypes = emptySet(),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 6_000L
        )
        rows = database.notificationEventDao().observeAll().first()
        assertEquals(2, rows.size)
        assertEquals(1, rows.count { it.status == "RESOLVED" })
        assertEquals("Door opened in a new cycle", rows.single { it.status == "ACTIVE" }.message)
    }

    @Test
    fun bannerAndInboxCountStayAlignedAcrossDangerousDoorEscalationAndResolution() = runBlocking {
        val ordinaryDoor = ActiveAlert(
            id = "front_door",
            type = AlertType.DOOR_FR_OPEN,
            severity = AlertSeverity.WARNING,
            titleKey = "front_door",
            message = "Front door open",
            triggeredAtMs = 1_000L
        )
        val dangerousDoor = ActiveAlert(
            id = "dangerous_door",
            type = AlertType.DANGEROUS_DOOR_WHILE_MOVING,
            severity = AlertSeverity.CRITICAL,
            titleKey = "dangerous_door",
            message = "Door open while moving",
            triggeredAtMs = 1_000L
        )

        val movingAlerts = listOf(ordinaryDoor, dangerousDoor)
        assertEquals(1, VehicleNotificationAlertPolicy.countForBanner(movingAlerts))
        repository.syncVehicleAlerts(
            alerts = movingAlerts,
            resolvableTypes = emptySet(),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 1_000L
        )
        var rows = database.notificationEventDao().observeAll().first()
        assertEquals(1, rows.count { it.status == "ACTIVE" })
        assertEquals(AlertType.DANGEROUS_DOOR_WHILE_MOVING.name, rows.single().eventType)

        // When speed falls, the dangerous combined alert resolves and the still-open door
        // becomes the one active inbox event. The banner must continue to show one, not two.
        val stoppedAlerts = listOf(ordinaryDoor.copy(triggeredAtMs = 2_000L))
        assertEquals(1, VehicleNotificationAlertPolicy.countForBanner(stoppedAlerts))
        repository.syncVehicleAlerts(
            alerts = stoppedAlerts,
            resolvableTypes = setOf(AlertType.DANGEROUS_DOOR_WHILE_MOVING),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 2_000L
        )
        rows = database.notificationEventDao().observeAll().first()
        assertEquals(1, rows.count { it.status == "ACTIVE" })
        assertEquals(AlertType.DOOR_FR_OPEN.name, rows.single { it.status == "ACTIVE" }.eventType)
        assertEquals(1, rows.count { it.status == "RESOLVED" })

        // Closing the door removes the final active count and resolves its inbox record.
        assertEquals(0, VehicleNotificationAlertPolicy.countForBanner(emptyList()))
        repository.syncVehicleAlerts(
            alerts = emptyList(),
            resolvableTypes = setOf(AlertType.DOOR_FR_OPEN),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 3_000L
        )
        rows = database.notificationEventDao().observeAll().first()
        assertEquals(0, rows.count { it.status == "ACTIVE" })
        assertEquals(2, rows.count { it.status == "RESOLVED" })
    }

    @Test
    fun cancelledVehicleAlertCanStartANewLifecycle() = runBlocking {
        val alert = ActiveAlert(
            id = "seatbelt",
            type = AlertType.DRIVER_SEATBELT_UNBUCKLED,
            severity = AlertSeverity.WARNING,
            titleKey = "seatbelt",
            message = "Fasten seatbelt",
            triggeredAtMs = 1_000L
        )
        repository.syncVehicleAlerts(
            alerts = listOf(alert),
            resolvableTypes = emptySet(),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 1_000L
        )
        repository.syncVehicleAlerts(
            alerts = emptyList(),
            resolvableTypes = emptySet(),
            cancelledTypes = setOf(AlertType.DRIVER_SEATBELT_UNBUCKLED),
            vehicle = VehicleState(),
            nowMs = 2_000L
        )
        repository.syncVehicleAlerts(
            alerts = listOf(alert.copy(triggeredAtMs = 3_000L)),
            resolvableTypes = emptySet(),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 3_000L
        )

        val rows = database.notificationEventDao().observeAll().first()
        assertEquals(2, rows.size)
        assertEquals(1, rows.count { it.status == "CANCELLED" })
        assertEquals(1, rows.count { it.status == "ACTIVE" })
    }

    @Test
    fun olderAlertEngineSnapshotCannotResolveNewerIndependentLightsReminder() = runBlocking {
        repository.upsertVehicleReminder(
            eventKey = "vehicle:LIGHTS_LEFT_ON",
            eventType = "LIGHTS_LEFT_ON",
            title = "lights_on",
            message = "Exterior lights remain on",
            severity = "WARNING",
            source = "CAN577+963+564_FACTORY_EXIT",
            targetEntityId = "lighting",
            targetSubId = "lighting",
            nowMs = 5_000L
        )

        repository.syncVehicleAlerts(
            alerts = emptyList(),
            resolvableTypes = setOf(AlertType.LIGHTS_LEFT_ON),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 4_000L
        )

        val event = database.notificationEventDao().observeAll().first().single()
        assertEquals("ACTIVE", event.status)
        assertEquals(5_000L, event.lastUpdatedAtMs)
        assertEquals("CAN577+963+564_FACTORY_EXIT", event.source)
    }

    @Test
    fun restoreReconciliationCancelsOrphanedReassignedAndMutedLedgerEventsOnly() = runBlocking {
        suspend fun add(
            key: String,
            target: String,
            subId: String = "maintenance_item",
            title: String = key
        ) {
            repository.upsertMaintenanceReminder(
                eventKey = key,
                eventType = "MAINTENANCE_LEDGER_DUE",
                title = title,
                message = "Due",
                source = "MAINTENANCE_LEDGER",
                targetEntityId = target,
                targetSubId = subId,
                nowMs = 1_000L
            )
        }
        add("maintenance:10", "10")
        add("maintenance:20", "20")
        add("maintenance:30", "30")
        add("maintenance:40", "40")
        add("maintenance:50", "50", title = "Old restored item title")
        add("maintenance-catalog:retired_item", "77")
        add("maintenance-catalog:factory_item", "CAR_ENGINE_OIL_CHANGE_REMAIN_TYPE", "factory_reminder")

        repository.reconcileMaintenanceEvents(
            validEventTargets = mapOf(
                "maintenance:20" to "21", // same key, but now points at a different restored row
                "maintenance:40" to "40",
                "maintenance:50" to "50"
            ),
            mutedEventKeys = setOf("maintenance:30"),
            validEventTitles = mapOf(
                "maintenance:40" to "maintenance:40",
                "maintenance:50" to "New restored item title"
            ),
            nowMs = 9_000L
        )

        val rows = database.notificationEventDao().observeAll().first().associateBy { it.eventKey }
        assertEquals("CANCELLED", rows.getValue("maintenance:10").status)
        assertEquals("CANCELLED", rows.getValue("maintenance:20").status)
        assertEquals("CANCELLED", rows.getValue("maintenance:30").status)
        assertEquals("CANCELLED", rows.getValue("maintenance:50").status)
        assertEquals("CANCELLED", rows.getValue("maintenance-catalog:retired_item").status)
        assertEquals("ACTIVE", rows.getValue("maintenance:40").status)
        assertEquals("ACTIVE", rows.getValue("maintenance-catalog:factory_item").status)
    }

    @Test
    fun unchangedMaintenanceReminderRefreshDoesNotWriteEveryEvaluation() = runBlocking {
        suspend fun upsert(message: String, nowMs: Long) {
            repository.upsertMaintenanceReminder(
                eventKey = "maintenance:throttle",
                eventType = "MAINTENANCE_LEDGER_DUE",
                title = "oil",
                message = message,
                source = "MAINTENANCE_LEDGER",
                targetEntityId = "11",
                targetSubId = "maintenance_item",
                nowMs = nowMs
            )
        }
        upsert("Due soon", 1_000L)
        upsert("Due soon", 2_000L)
        var event = database.notificationEventDao().observeAll().first().single()
        assertEquals(1_000L, event.lastUpdatedAtMs)

        upsert("Due in 200 km", 3_000L)
        event = database.notificationEventDao().observeAll().first().single()
        assertEquals("Due in 200 km", event.message)
        assertEquals(3_000L, event.lastUpdatedAtMs)
    }

    @Test
    fun historyRetentionKeepsAllActiveAndNewestFiveHundredTerminalRowsRegardlessOfReadState() = runBlocking {
        val dao = database.notificationEventDao()
        repeat(505) { index ->
            dao.insert(
                NotificationEventEntity(
                    eventKey = "legacy:$index",
                    category = "VEHICLE",
                    eventType = "LEGACY",
                    title = "Legacy event",
                    severity = "INFO",
                    message = "Historical event $index",
                    source = "TEST",
                    createdAtMs = index + 1L,
                    lastUpdatedAtMs = index + 1L,
                    status = "RESOLVED",
                    isRead = true
                )
            )
        }
        dao.insert(
            NotificationEventEntity(
                eventKey = "legacy:unread",
                category = "VEHICLE",
                eventType = "LEGACY",
                title = "Unread event",
                severity = "INFO",
                message = "Keep unread history",
                source = "TEST",
                createdAtMs = 10_000L,
                lastUpdatedAtMs = 10_000L,
                status = "RESOLVED",
                isRead = false
            )
        )
        dao.insert(
            NotificationEventEntity(
                eventKey = "vehicle:active",
                category = "VEHICLE",
                eventType = "DOOR_FL_OPEN",
                title = "Door open",
                severity = "WARNING",
                message = "Active door alert",
                source = "CAN564",
                createdAtMs = 10_000L,
                lastUpdatedAtMs = 10_000L,
                status = "ACTIVE",
                isRead = true
            )
        )

        repository.pruneHistory()

        val rows = dao.observeAll().first()
        assertEquals(501, rows.size)
        assertEquals(1, rows.count { it.status == "ACTIVE" })
        assertEquals(500, rows.count { it.status != "ACTIVE" })
        assertEquals(1, rows.count { it.status != "ACTIVE" && !it.isRead })
        assertEquals(499, rows.count { it.status != "ACTIVE" && it.isRead })
        assertFalse(rows.any { it.eventKey == "legacy:0" })
        assertTrue(rows.any { it.eventKey == "legacy:504" })
        assertTrue(rows.any { it.eventKey == "legacy:unread" })
        assertTrue(rows.any { it.eventKey == "vehicle:active" })
    }

    @Test
    fun clearingHistoryDoesNotRemoveActiveNotifications() = runBlocking {
        repository.upsertMaintenanceReminder(
            eventKey = "maintenance:oil",
            eventType = "MAINTENANCE_LEDGER_DUE",
            title = "maint_engine_oil_replace",
            message = "Still due",
            source = "MAINTENANCE_LEDGER",
            targetEntityId = "7",
            targetSubId = "maintenance_item",
            nowMs = 4_000L
        )
        repository.upsertMaintenanceReminder(
            eventKey = "maintenance:filter",
            eventType = "MAINTENANCE_LEDGER_DUE",
            title = "maint_oil_filter_replace",
            message = "Previously due",
            source = "MAINTENANCE_LEDGER",
            targetEntityId = "8",
            targetSubId = "maintenance_item",
            nowMs = 1_000L
        )
        repository.finishEvent("maintenance:filter", "RESOLVED", 2_000L)

        repository.clearHistory()

        val rows = database.notificationEventDao().observeAll().first()
        assertEquals(1, rows.size)
        assertEquals("maintenance:oil", rows.single().eventKey)
        assertEquals("ACTIVE", rows.single().status)
    }
}
