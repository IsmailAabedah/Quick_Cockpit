package com.example

import android.app.Application
import androidx.room.Room
import com.example.data.AppDatabase
import com.example.data.TripEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [25])
class TripDaoDeletionTest {

    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun deletingOneCompletedTripPreservesEveryOtherTripAndTheActiveTrip() = runBlocking {
        val dao = database.tripDao()
        val firstId = dao.insert(trip(startTimeMs = 1_000L))
        val secondId = dao.insert(trip(startTimeMs = 2_000L))
        val activeId = dao.insert(trip(startTimeMs = 3_000L, isActive = true))

        assertEquals(1, dao.deleteCompletedById(firstId))

        val remaining = readTrips()
        assertEquals(setOf(secondId, activeId), remaining.keys)
        assertEquals(1, remaining.values.count { it })
        assertTrue(remaining[activeId] == true)
        assertFalse(firstId in remaining)
    }

    @Test
    fun activeAndUnknownTripIdsCannotBeDeletedBySingleTripOperation() = runBlocking {
        val dao = database.tripDao()
        val activeId = dao.insert(trip(startTimeMs = 4_000L, isActive = true))

        assertEquals(0, dao.deleteCompletedById(activeId))
        assertEquals(0, dao.deleteCompletedById(-1L))
        assertEquals(mapOf(activeId to true), readTrips())
    }

    @Test
    fun deleteAllReturnsAffectedRowCountAndCanBeCalledRepeatedly() = runBlocking {
        val dao = database.tripDao()
        dao.insert(trip(startTimeMs = 10_000L))
        dao.insert(trip(startTimeMs = 20_000L, isActive = true))

        assertEquals(2, dao.deleteAll())
        assertEquals(0, dao.deleteAll())
        assertTrue(readTrips().isEmpty())
    }

    @Test
    fun updateReturnsAffectedRowCountForExistingTripOnly() = runBlocking {
        val dao = database.tripDao()
        val id = dao.insert(trip(startTimeMs = 30_000L))
        val existing = trip(startTimeMs = 30_000L).copy(id = id)

        assertEquals(1, dao.update(existing.copy(maxSpeedKmh = 75)))
        assertEquals(0, dao.update(existing.copy(id = -99L)))
    }

    private fun readTrips(): Map<Long, Boolean> {
        val cursor = database.openHelper.readableDatabase.query(
            "SELECT id, isActive FROM trips ORDER BY id"
        )
        return cursor.use { rows ->
            buildMap {
                while (rows.moveToNext()) {
                    put(rows.getLong(0), rows.getInt(1) != 0)
                }
            }
        }
    }

    private fun trip(
        startTimeMs: Long,
        isActive: Boolean = false
    ) = TripEntity(
        startTimeMs = startTimeMs,
        endTimeMs = if (isActive) null else startTimeMs + 60_000L,
        ignitionDurationSec = 120L,
        engineRunningDurationSec = 90L,
        distanceKm = 8.5,
        averageSpeedKmh = 25.5,
        maxSpeedKmh = 60,
        startOdoKm = 1_000.0,
        endOdoKm = 1_008.5,
        avgAmbientTempC = null,
        maxAmbientTempC = null,
        startLat = null,
        startLon = null,
        endLat = null,
        endLon = null,
        isActive = isActive
    )
}
