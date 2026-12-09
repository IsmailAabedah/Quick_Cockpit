package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.NotificationEventRepository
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

        // An out-of-order full snapshot must not close the independent event.
        repository.syncVehicleAlerts(
            alerts = emptyList(),
            resolvableTypes = setOf(com.example.model.AlertType.LIGHTS_LEFT_ON),
            cancelledTypes = emptySet(),
            vehicle = VehicleState(),
            nowMs = 1_998L
        )

        val rows = database.notificationEventDao().observeAll().first()
        assertEquals(1, rows.size)
        assertEquals("vehicle:LIGHTS_LEFT_ON", rows.single().eventKey)
        assertEquals("ACTIVE", rows.single().status)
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
