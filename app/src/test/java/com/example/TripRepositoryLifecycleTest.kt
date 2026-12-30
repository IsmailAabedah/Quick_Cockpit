package com.example

import android.app.Application
import androidx.room.Room
import com.example.data.AppDatabase
import com.example.data.TripRepository
import com.example.model.ConnectivityState
import com.example.model.LauncherSettings
import com.example.model.PowerMode
import com.example.model.SignalStatus
import com.example.model.SignalValue
import com.example.model.VehicleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36])
class TripRepositoryLifecycleTest {

    private lateinit var database: AppDatabase
    private lateinit var repositoryScope: CoroutineScope
    private lateinit var repository: TripRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        repository = newRepository()
    }

    @After
    fun tearDown() {
        repositoryScope.cancel()
        database.close()
    }

    private fun newRepository() = TripRepository(
        tripDao = database.tripDao(),
        fuelLogDao = database.fuelLogDao(),
        scope = repositoryScope
    )

    private fun publishPower(mode: PowerMode, updatedAtMs: Long = System.currentTimeMillis()) {
        repository.onVehicleUpdate(
            state = VehicleState(
                powerMode = SignalValue(
                    value = mode,
                    status = SignalStatus.LIVE,
                    updatedAtMs = updatedAtMs,
                    source = "CAN577"
                )
            ),
            connectivity = ConnectivityState(),
            settings = LauncherSettings()
        )
    }

    @Test
    fun fuelLogPersistsTheSelectedRefillDateAndKeepsLegacyNoteEmpty() = runBlocking {
        val refillDateMs = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.DAY_OF_MONTH, -3)
            set(java.util.Calendar.HOUR_OF_DAY, 14)
            set(java.util.Calendar.MINUTE, 25)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        assertTrue(
            repository.addFuelLog(
                liters = 12.5,
                cost = 1_250.0,
                odometerKm = 45_000.0,
                fullTank = false,
                refillDateMs = refillDateMs
            )
        )

        val stored = database.fuelLogDao().observeAll().first().single()
        assertEquals(refillDateMs, stored.timestampMs)
        assertEquals(12.5, stored.liters, 0.001)
        assertEquals(45_000.0, stored.odometerKm, 0.001)
        assertFalse(stored.fullTank)
        assertEquals("", stored.note)
    }

    @Test
    fun liveIgnitionAutomaticallyStartsTheFirstTrip() = runBlocking {
        publishPower(PowerMode.IGNITION_ON)

        repository.tickOneSecond()

        val active = database.tripDao().getActiveTrip()
        assertNotNull(active)
        assertTrue(repository.liveTrip.value.isActive)
        assertEquals(active!!.id, repository.liveTrip.value.tripId)
        assertEquals(1, database.tripDao().observeAll().first().size)
    }

    @Test
    fun manualEndSavesTripAndSuppressesAutomaticRecreationWhilePowerRemainsOn() = runBlocking {
        publishPower(PowerMode.IGNITION_ON)
        repository.tickOneSecond()
        val originalId = database.tripDao().getActiveTrip()!!.id

        assertTrue(repository.endManualTrip())
        assertNull(database.tripDao().getActiveTrip())
        assertFalse(repository.liveTrip.value.isActive)

        repeat(3) { repository.tickOneSecond() }

        val history = database.tripDao().observeAll().first()
        assertEquals(1, history.size)
        assertEquals(originalId, history.single().id)
        assertFalse(history.single().isActive)
        assertNull(database.tripDao().getActiveTrip())
    }

    @Test
    fun aNewCrankingTransitionReleasesTheManualEndSuppression() = runBlocking {
        publishPower(PowerMode.IGNITION_ON)
        repository.tickOneSecond()
        assertTrue(repository.endManualTrip())

        publishPower(PowerMode.CRANKING)
        repository.tickOneSecond()

        val active = database.tripDao().getActiveTrip()
        assertNotNull(active)
        assertTrue(repository.liveTrip.value.isActive)
        assertEquals(2, database.tripDao().observeAll().first().size)
    }

    @Test
    fun repeatedSnapshotOfTheSameCrankingStateDoesNotImmediatelyRestartAfterManualEnd() = runBlocking {
        val crankingTimestamp = System.currentTimeMillis()
        publishPower(PowerMode.CRANKING, crankingTimestamp)
        repository.tickOneSecond()
        assertTrue(repository.endManualTrip())

        // Re-delivering the exact same frame timestamp is not evidence of a second start attempt.
        publishPower(PowerMode.CRANKING, crankingTimestamp)
        repository.tickOneSecond()

        assertNull(database.tripDao().getActiveTrip())
        assertEquals(1, database.tripDao().observeAll().first().size)
    }

    @Test
    fun freshOffThenOnReleasesSuppressionEvenWhenTheOffTickWasNotObserved() = runBlocking {
        publishPower(PowerMode.IGNITION_ON)
        repository.tickOneSecond()
        assertTrue(repository.endManualTrip())

        // Both vehicle updates can arrive between the repository's one-second ticks.
        publishPower(PowerMode.OFF)
        publishPower(PowerMode.IGNITION_ON)
        repository.tickOneSecond()

        assertNotNull(database.tripDao().getActiveTrip())
        assertEquals(2, database.tripDao().observeAll().first().size)
    }

    @Test
    fun manualStartImmediatelyCreatesAnActiveTripAndReleasesSuppression() = runBlocking {
        publishPower(PowerMode.IGNITION_ON)
        repository.tickOneSecond()
        assertTrue(repository.endManualTrip())

        assertTrue(repository.startManualTrip())

        val active = database.tripDao().getActiveTrip()
        assertNotNull(active)
        assertTrue(repository.liveTrip.value.isActive)
        assertEquals(active!!.id, repository.liveTrip.value.tripId)
        assertEquals(0.0, repository.liveTrip.value.distanceKm, 0.0)
    }

    @Test
    fun newTripArchivesTheActiveTripAndStartsASeparateZeroedTrip() = runBlocking {
        publishPower(PowerMode.IGNITION_ON)
        repository.tickOneSecond()
        val firstId = database.tripDao().getActiveTrip()!!.id

        assertTrue(repository.startNewTrip())

        val history = database.tripDao().observeAll().first()
        val active = database.tripDao().getActiveTrip()
        assertEquals(2, history.size)
        assertNotNull(active)
        assertTrue(history.any { it.id == firstId && !it.isActive && it.endTimeMs != null })
        assertTrue(active!!.id != firstId)
        assertTrue(repository.liveTrip.value.isActive)
        assertEquals(active.id, repository.liveTrip.value.tripId)
        assertEquals(0.0, repository.liveTrip.value.distanceKm, 0.0)
        assertEquals(0L, repository.liveTrip.value.ignitionElapsedSec)
        assertEquals(0L, repository.liveTrip.value.engineRunningSec)
        assertEquals(0, repository.liveTrip.value.maxSpeedKmh)
    }

    @Test
    fun newTripIsRejectedWhenThereIsNoActiveTripToReplace() = runBlocking {
        assertFalse(repository.startNewTrip())
        assertTrue(database.tripDao().observeAll().first().isEmpty())
    }

    @Test
    fun restartingTheApplicationProcessPreservesTheExistingAutomaticStartBehavior() = runBlocking {
        publishPower(PowerMode.IGNITION_ON)
        repository.tickOneSecond()
        assertTrue(repository.endManualTrip())

        val restartedRepository = newRepository()
        restartedRepository.onVehicleUpdate(
            state = VehicleState(
                powerMode = SignalValue(
                    value = PowerMode.IGNITION_ON,
                    status = SignalStatus.LIVE,
                    updatedAtMs = System.currentTimeMillis(),
                    source = "CAN577"
                )
            ),
            connectivity = ConnectivityState(),
            settings = LauncherSettings()
        )
        restartedRepository.tickOneSecond()

        assertNotNull(database.tripDao().getActiveTrip())
        assertEquals(2, database.tripDao().observeAll().first().size)
        assertTrue(restartedRepository.liveTrip.value.isActive)
    }
}
