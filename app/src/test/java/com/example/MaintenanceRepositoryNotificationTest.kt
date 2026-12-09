package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.MaintenanceEntity
import com.example.data.MaintenanceRepository
import com.example.data.NotificationEventRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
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
class MaintenanceRepositoryNotificationTest {

    private lateinit var database: AppDatabase
    private lateinit var eventRepository: NotificationEventRepository
    private lateinit var maintenanceRepository: MaintenanceRepository
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        eventRepository = NotificationEventRepository(database)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        maintenanceRepository = MaintenanceRepository(context, database, eventRepository, scope)
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun backupFolderUriValidationSupportsApi23TreeUriShape() {
        assertTrue(
            MaintenanceRepository.isTreeFolderUri(
                Uri.parse("content://com.android.externalstorage.documents/tree/primary%3ADocuments")
            )
        )
        assertFalse(
            MaintenanceRepository.isTreeFolderUri(
                Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADocuments")
            )
        )
        assertFalse(
            MaintenanceRepository.isTreeFolderUri(
                Uri.parse("content://com.android.externalstorage.documents/tree/")
            )
        )
        assertFalse(
            MaintenanceRepository.isTreeFolderUri(
                Uri.parse("file:///storage/emulated/0/Documents")
            )
        )
    }

    @Test
    fun mutingMaintenanceItemImmediatelyCancelsItsCenterEvent() = runBlocking {
        val item = MaintenanceEntity(
            id = 42L,
            sortOrder = 1,
            titleKey = "custom_service",
            customTitle = "Oil service",
            intervalKm = 5_000,
            intervalDays = null,
            lastServiceOdoKm = 10_000.0,
            lastServiceDateMs = null,
            notificationsEnabled = true
        )
        database.maintenanceDao().insert(item)
        eventRepository.upsertMaintenanceReminder(
            eventKey = "maintenance:42",
            eventType = "MAINTENANCE_LEDGER_DUE",
            title = "Oil service",
            message = "Due soon",
            source = "MAINTENANCE_LEDGER",
            targetEntityId = "42",
            targetSubId = "maintenance_item",
            nowMs = 1_000L
        )

        maintenanceRepository.updateItem(item.copy(notificationsEnabled = false))

        val event = database.notificationEventDao().observeAll().first().single()
        assertEquals("CANCELLED", event.status)
        assertTrue(database.maintenanceDao().getById(42L)?.notificationsEnabled == false)
    }

    @Test
    fun restoringBackupRemovesGhostLedgerEventsAndPreservesFactoryOnlyEvents() = runBlocking {
        suspend fun add(
            key: String,
            target: String,
            subId: String = "maintenance_item",
            source: String = "MAINTENANCE_LEDGER",
            title: String = key
        ) {
            eventRepository.upsertMaintenanceReminder(
                eventKey = key,
                eventType = "MAINTENANCE_LEDGER_DUE",
                title = title,
                message = "Due",
                source = source,
                targetEntityId = target,
                targetSubId = subId,
                nowMs = 1_000L
            )
        }

        add("maintenance:1", "1") // Removed by restore.
        add("maintenance:3", "3", title = "Restored muted item") // Restored muted.
        add("maintenance:4", "4", title = "Restored enabled item") // Valid and enabled after restore.
        add("maintenance-catalog:retired_catalogue_row", "90")
        add(
            "maintenance-catalog:factory_oil",
            "CAR_ENGINE_OIL_CHANGE_REMAIN_TYPE",
            subId = "factory_reminder",
            source = "FACTORY_SETTINGS"
        )

        val restoredItems = JSONArray()
            .put(maintenanceItemJson(3L, "Restored muted item", notificationsEnabled = false))
            .put(maintenanceItemJson(4L, "Restored enabled item", notificationsEnabled = true))
        val backup = JSONObject()
            .put("format", "quick-cockpit-maintenance")
            .put("version", 1)
            .put("maintenanceItems", restoredItems)
            .put("maintenanceHistory", JSONArray())
            .toString()

        maintenanceRepository.restoreBackupJson(backup)

        val events = database.notificationEventDao().observeAll().first().associateBy { it.eventKey }
        assertEquals("CANCELLED", events.getValue("maintenance:1").status)
        assertEquals("CANCELLED", events.getValue("maintenance:3").status)
        assertEquals("ACTIVE", events.getValue("maintenance:4").status)
        assertEquals("CANCELLED", events.getValue("maintenance-catalog:retired_catalogue_row").status)
        assertEquals("ACTIVE", events.getValue("maintenance-catalog:factory_oil").status)

        val restored = database.maintenanceDao().getAll()
        assertEquals(setOf(3L, 4L), restored.map { it.id }.toSet())
        assertFalse(restored.first { it.id == 3L }.notificationsEnabled)
        assertTrue(restored.first { it.id == 4L }.notificationsEnabled)
    }

    private fun maintenanceItemJson(
        id: Long,
        title: String,
        notificationsEnabled: Boolean
    ): JSONObject = JSONObject()
        .put("id", id)
        .put("sortOrder", id.toInt())
        .put("titleKey", "custom_service")
        .put("customTitle", title)
        .put("intervalKm", 5_000)
        .put("intervalDays", JSONObject.NULL)
        .put("lastServiceOdoKm", JSONObject.NULL)
        .put("lastServiceDateMs", JSONObject.NULL)
        .put("notificationsEnabled", notificationsEnabled)
        .put("lastNotificationCycleKey", JSONObject.NULL)
        .put("notes", "")
}
