package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.MaintenanceEntity
import com.example.data.MaintenanceHistoryEntity
import com.example.data.MaintenanceRepository
import com.example.data.NotificationEventRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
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
        // MaintenanceRepository may still be finishing a Room transaction on its IO dispatcher.
        // Cancel and join the scope before closing the in-memory database it owns.
        val scopeJob = scope.coroutineContext[Job]
        runBlocking { scopeJob?.cancelAndJoin() }
        database.close()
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
    fun startupReconcilesLegacyLatestServiceSnapshotFromHistory() = runBlocking {
        val item = MaintenanceEntity(
            id = 74L,
            sortOrder = 1,
            titleKey = "custom_service",
            customTitle = "Cabin filter",
            intervalKm = 8_000,
            intervalDays = null,
            lastServiceOdoKm = 10_000.0,
            lastServiceDateMs = 1_000L
        )
        database.maintenanceDao().insert(item)
        database.maintenanceHistoryDao().insert(
            MaintenanceHistoryEntity(
                maintenanceItemId = item.id,
                titleSnapshot = "Cabin filter",
                servicedAtMs = 2_000L,
                odometerKm = 18_500.0,
                cost = null
            )
        )

        maintenanceRepository.seedAndRefresh(currentOdoKm = null)

        val reconciled = database.maintenanceDao().getById(item.id)!!
        assertEquals(2_000L, reconciled.lastServiceDateMs)
        assertEquals(18_500.0, reconciled.lastServiceOdoKm!!, 0.0)
    }

    @Test
    fun reEnablingMaintenanceNotificationsResetsThePostedNotificationCycle() = runBlocking {
        val item = MaintenanceEntity(
            id = 43L,
            sortOrder = 1,
            titleKey = "custom_service",
            customTitle = "Oil service",
            intervalKm = 5_000,
            intervalDays = null,
            lastServiceOdoKm = 10_000.0,
            lastServiceDateMs = 1_000L,
            notificationsEnabled = true,
            lastNotificationCycleKey = "previously-posted-cycle"
        )
        database.maintenanceDao().insert(item)

        maintenanceRepository.updateItem(item.copy(notificationsEnabled = false))
        val muted = database.maintenanceDao().getById(item.id)!!
        assertFalse(muted.notificationsEnabled)
        assertTrue(muted.lastNotificationCycleKey == null)

        maintenanceRepository.updateItem(muted.copy(notificationsEnabled = true))
        val reEnabled = database.maintenanceDao().getById(item.id)!!
        assertTrue(reEnabled.notificationsEnabled)
        assertTrue(reEnabled.lastNotificationCycleKey == null)
    }

    @Test
    fun centralRestoreReconciliationRemovesGhostEventsAndPreservesFactoryOnlyEvents() = runBlocking {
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

        add("maintenance:1", "1")
        add("maintenance:3", "3", title = "Restored muted item")
        add("maintenance:4", "4", title = "Restored enabled item")
        add("maintenance-catalog:retired_catalogue_row", "90")
        add(
            "maintenance-catalog:factory_oil",
            "CAR_ENGINE_OIL_CHANGE_REMAIN_TYPE",
            subId = "factory_reminder",
            source = "FACTORY_SETTINGS"
        )

        maintenanceRepository.withArchiveRestoreLock {
            eventRepository.withArchiveRestoreLock {
                maintenanceRepository.prepareForArchiveRestore()
                database.maintenanceDao().deleteAll()
                database.maintenanceDao().insertAll(
                    listOf(
                        maintenanceItem(3L, "Restored muted item", notificationsEnabled = false),
                        maintenanceItem(4L, "Restored enabled item", notificationsEnabled = true)
                    )
                )
                maintenanceRepository.reconcileAfterArchiveRestore()
            }
        }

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

    @Test
    fun backfilledOlderServiceDoesNotReplaceTheLatestServiceSnapshot() = runBlocking {
        val item = MaintenanceEntity(
            id = 70L,
            sortOrder = 1,
            titleKey = "custom_service",
            customTitle = "CVT fluid",
            intervalKm = 20_000,
            intervalDays = null,
            lastServiceOdoKm = null,
            lastServiceDateMs = null
        )
        database.maintenanceDao().insert(item)

        maintenanceRepository.recordService(item, 2_000L, 45_000.0, 900.0, "Workshop B", "Latest service")
        maintenanceRepository.recordService(item, 1_000L, 40_000.0, 700.0, "Workshop A", "Backfilled service")

        val savedItem = database.maintenanceDao().getById(item.id)!!
        val records = database.maintenanceHistoryDao().getForItem(item.id)
        assertEquals(2, records.size)
        assertEquals(2_000L, savedItem.lastServiceDateMs)
        assertEquals(45_000.0, savedItem.lastServiceOdoKm!!, 0.0)
        assertEquals(1_000L, records.last().servicedAtMs)
    }

    @Test
    fun editingLatestRecordToAnOlderDateRebuildsSnapshotFromTheNextLatestRecord() = runBlocking {
        val item = MaintenanceEntity(
            id = 71L,
            sortOrder = 1,
            titleKey = "custom_service",
            customTitle = "Brake fluid",
            intervalKm = null,
            intervalDays = 365,
            lastServiceOdoKm = null,
            lastServiceDateMs = null
        )
        database.maintenanceDao().insert(item)
        maintenanceRepository.recordService(item, 1_000L, 20_000.0, 300.0, "First", "First record")
        maintenanceRepository.recordService(item, 2_000L, 25_000.0, 350.0, "Second", "Second record")
        val latestEntry = database.maintenanceHistoryDao().getForItem(item.id).first()

        maintenanceRepository.updateServiceRecord(
            entryId = latestEntry.id,
            servicedAtMs = 500L,
            odometerKm = 21_000.0,
            cost = 375.0,
            workshop = "Corrected workshop",
            notes = "Corrected historical record"
        )

        val savedItem = database.maintenanceDao().getById(item.id)!!
        val corrected = database.maintenanceHistoryDao().getById(latestEntry.id)!!
        assertEquals(1_000L, savedItem.lastServiceDateMs)
        assertEquals(20_000.0, savedItem.lastServiceOdoKm!!, 0.0)
        assertEquals(500L, corrected.servicedAtMs)
        assertEquals(375.0, corrected.cost!!, 0.0)
        assertEquals("Corrected workshop", corrected.workshop)
    }

    @Test
    fun latestServiceWithoutOdometerDoesNotReuseAnOlderOdometerReading() = runBlocking {
        val item = MaintenanceEntity(
            id = 72L,
            sortOrder = 1,
            titleKey = "custom_service",
            customTitle = "Engine oil",
            intervalKm = 5_000,
            intervalDays = null,
            lastServiceOdoKm = 30_000.0,
            lastServiceDateMs = 500L
        )
        database.maintenanceDao().insert(item)
        database.maintenanceHistoryDao().insert(
            MaintenanceHistoryEntity(
                maintenanceItemId = item.id,
                titleSnapshot = "Engine oil",
                servicedAtMs = 500L,
                odometerKm = 30_000.0,
                cost = null
            )
        )

        maintenanceRepository.recordService(item, 1_000L, null, null, "", "No odometer available")

        val savedItem = database.maintenanceDao().getById(item.id)!!
        val latest = database.maintenanceHistoryDao().getLatestForItem(item.id)!!
        assertEquals(1_000L, savedItem.lastServiceDateMs)
        assertTrue(savedItem.lastServiceOdoKm == null)
        assertTrue(latest.odometerKm == null)
    }

    @Test
    fun scheduleEditsCannotOverwriteHistoryDerivedLatestServiceSnapshot() = runBlocking {
        val item = MaintenanceEntity(
            id = 73L,
            sortOrder = 1,
            titleKey = "custom_service",
            customTitle = "Air filter",
            intervalKm = 10_000,
            intervalDays = null,
            lastServiceOdoKm = 22_000.0,
            lastServiceDateMs = 3_000L
        )
        database.maintenanceDao().insert(item)
        database.maintenanceHistoryDao().insert(
            MaintenanceHistoryEntity(
                maintenanceItemId = item.id,
                titleSnapshot = "Air filter",
                servicedAtMs = 3_000L,
                odometerKm = 22_000.0,
                cost = null
            )
        )

        maintenanceRepository.updateItem(
            item.copy(
                intervalKm = 12_000,
                lastServiceOdoKm = 1.0,
                lastServiceDateMs = 1L
            )
        )

        val savedItem = database.maintenanceDao().getById(item.id)!!
        assertEquals(12_000, savedItem.intervalKm)
        assertEquals(3_000L, savedItem.lastServiceDateMs)
        assertEquals(22_000.0, savedItem.lastServiceOdoKm!!, 0.0)
    }

    private fun maintenanceItem(
        id: Long,
        title: String,
        notificationsEnabled: Boolean
    ) = MaintenanceEntity(
        id = id,
        sortOrder = id.toInt(),
        titleKey = "custom_service",
        customTitle = title,
        intervalKm = 5_000,
        intervalDays = null,
        lastServiceOdoKm = null,
        lastServiceDateMs = null,
        notificationsEnabled = notificationsEnabled
    )
}
