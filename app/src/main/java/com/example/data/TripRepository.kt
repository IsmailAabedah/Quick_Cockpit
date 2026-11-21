package com.example.data

import com.example.model.ConnectivityState
import com.example.model.EngineRunningState
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.PowerMode
import com.example.model.VehicleState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Manages automatic trip lifecycle (distinguishing ignition session vs engine-running runtime),
 * ODO delta distance, speed integration, parking GPS location, and fuel logs.
 */
class TripRepository(
    private val tripDao: TripDao,
    private val fuelLogDao: FuelLogDao,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    val tripHistory: Flow<List<TripEntity>> = tripDao.observeAll()
    val fuelLogs: Flow<List<FuelLogEntity>> = fuelLogDao.observeAll()

    private val _liveTrip = MutableStateFlow(LiveTripMetrics())
    val liveTrip: StateFlow<LiveTripMetrics> = _liveTrip.asStateFlow()

    private var activeTripEntity: TripEntity? = null
    private var integratedDistanceKm = 0.0
    private var lastTickMs = 0L
    private var maxSpeed = 0
    private var tempSum = 0.0
    private var tempSamples = 0
    private var maxTemp: Double? = null
    private var lastVehicleState = VehicleState()
    private var lastConnectivity = ConnectivityState()
    private var lastSettings = LauncherSettings()

    // 0-100 acceleration test state (only for parked/private tracks)
    private val _zeroToHundredMs = MutableStateFlow<Long?>(null)
    val zeroToHundredMs: StateFlow<Long?> = _zeroToHundredMs.asStateFlow()
    private var accelArmed = false
    private var accelStartMs = 0L

    fun start() {
        scope.launch(ioDispatcher) {
            // Reconcile any interrupted active trip across process restart without duplicating
            val existing = tripDao.getActiveTrip()
            if (existing != null) {
                activeTripEntity = existing
                integratedDistanceKm = existing.distanceKm
                maxSpeed = existing.maxSpeedKmh
                _liveTrip.value = LiveTripMetrics(
                    isActive = true,
                    tripId = existing.id,
                    startTimeMs = existing.startTimeMs,
                    ignitionElapsedSec = existing.ignitionDurationSec,
                    engineRunningSec = existing.engineRunningDurationSec,
                    distanceKm = existing.distanceKm,
                    averageSpeedKmh = existing.averageSpeedKmh,
                    maxSpeedKmh = existing.maxSpeedKmh,
                    startOdoKm = existing.startOdoKm,
                    currentOdoKm = existing.endOdoKm,
                    startLat = existing.startLat,
                    startLon = existing.startLon
                )
            }

            while (true) {
                delay(1_000L)
                tickOneSecond()
            }
        }
    }

    fun onVehicleUpdate(state: VehicleState, connectivity: ConnectivityState, settings: LauncherSettings) {
        lastVehicleState = state
        lastConnectivity = connectivity
        lastSettings = settings
        val speed = state.speedKmh.value ?: 0
        if (accelArmed) {
            if (speed >= 3 && accelStartMs == 0L) {
                accelStartMs = System.currentTimeMillis()
            } else if (speed >= 100 && accelStartMs > 0L) {
                _zeroToHundredMs.value = System.currentTimeMillis() - accelStartMs
                accelArmed = false
                accelStartMs = 0L
            }
        }
    }

    fun armZeroToHundredTest() {
        val speed = lastVehicleState.speedKmh.value ?: 0
        if (speed == 0) {
            _zeroToHundredMs.value = null
            accelStartMs = 0L
            accelArmed = true
        }
    }

    suspend fun startManualTrip() {
        val now = System.currentTimeMillis()
        if (activeTripEntity != null) endCurrentTrip()
        createNewTrip(now)
    }

    suspend fun endManualTrip() {
        endCurrentTrip()
    }

    suspend fun resetCurrentTrip() {
        endCurrentTrip()
        createNewTrip(System.currentTimeMillis())
    }

    suspend fun addFuelLog(liters: Double, cost: Double?, odometerKm: Double, fullTank: Boolean, note: String) {
        fuelLogDao.insert(
            FuelLogEntity(
                timestampMs = System.currentTimeMillis(),
                liters = liters,
                cost = cost,
                odometerKm = odometerKm,
                fullTank = fullTank,
                note = note
            )
        )
    }

    suspend fun deleteFuelLog(id: Long) = fuelLogDao.deleteById(id)

    suspend fun clearTrips() {
        activeTripEntity = null
        _liveTrip.value = LiveTripMetrics()
        tripDao.deleteAll()
    }

    private suspend fun tickOneSecond() {
        val now = System.currentTimeMillis()
        val power = lastVehicleState.powerMode.value ?: PowerMode.UNKNOWN
        val isPowerAlive = power == PowerMode.ACC || power == PowerMode.IGNITION_ON || power == PowerMode.CRANKING

        if (activeTripEntity == null && isPowerAlive) {
            createNewTrip(now)
        } else if (activeTripEntity != null && power == PowerMode.OFF) {
            // VehicleStateEvaluator already debounced PowerDistributionStatus == 0 for >= 2s
            endCurrentTrip()
            return
        }

        val trip = activeTripEntity ?: return
        val dtSec = if (lastTickMs > 0L) ((now - lastTickMs) / 1000L).coerceIn(1L, 5L) else 1L
        lastTickMs = now

        val speed = (lastVehicleState.speedKmh.value ?: 0).coerceAtLeast(0)
        if (speed > maxSpeed) maxSpeed = speed
        integratedDistanceKm += (speed * dtSec) / 3600.0

        val curOdo = lastVehicleState.odometerIcmKm.value
        val odoDelta = if (trip.startOdoKm != null && curOdo != null && curOdo >= trip.startOdoKm) {
            curOdo - trip.startOdoKm
        } else null

        val distance = odoDelta?.takeIf { it > 0.05 } ?: integratedDistanceKm
        val newIgnSec = trip.ignitionDurationSec + dtSec
        val newEngSec = if (lastVehicleState.engineRunning.value == EngineRunningState.RUNNING) {
            trip.engineRunningDurationSec + dtSec
        } else trip.engineRunningDurationSec

        val avgSpeed = if (newIgnSec > 0) (distance / (newIgnSec / 3600.0)) else 0.0

        val amb = lastVehicleState.ambientTempC.value
        if (amb != null) {
            tempSum += amb
            tempSamples++
            maxTemp = maxOf(maxTemp ?: amb, amb)
        }
        val avgTemp = if (tempSamples > 0) tempSum / tempSamples else trip.avgAmbientTempC

        val updated = trip.copy(
            ignitionDurationSec = newIgnSec,
            engineRunningDurationSec = newEngSec,
            distanceKm = distance,
            averageSpeedKmh = avgSpeed,
            maxSpeedKmh = maxSpeed,
            endOdoKm = curOdo ?: trip.endOdoKm,
            avgAmbientTempC = avgTemp,
            maxAmbientTempC = maxTemp,
            endLat = if (lastSettings.saveGpsTripLocations) lastConnectivity.gpsLatitude ?: trip.endLat else null,
            endLon = if (lastSettings.saveGpsTripLocations) lastConnectivity.gpsLongitude ?: trip.endLon else null
        )
        activeTripEntity = updated
        if (newIgnSec % 5L == 0L) {
            tripDao.update(updated)
        }
        _liveTrip.value = LiveTripMetrics(
            isActive = true,
            tripId = updated.id,
            startTimeMs = updated.startTimeMs,
            ignitionElapsedSec = updated.ignitionDurationSec,
            engineRunningSec = updated.engineRunningDurationSec,
            distanceKm = updated.distanceKm,
            averageSpeedKmh = updated.averageSpeedKmh,
            maxSpeedKmh = updated.maxSpeedKmh,
            startOdoKm = updated.startOdoKm,
            currentOdoKm = updated.endOdoKm,
            avgAmbientTempC = updated.avgAmbientTempC,
            maxAmbientTempC = updated.maxAmbientTempC,
            startLat = updated.startLat,
            startLon = updated.startLon,
            endLat = updated.endLat,
            endLon = updated.endLon
        )
    }

    private suspend fun createNewTrip(nowMs: Long) {
        lastTickMs = nowMs
        integratedDistanceKm = 0.0
        maxSpeed = 0
        tempSum = 0.0
        tempSamples = 0
        maxTemp = null
        val entity = TripEntity(
            startTimeMs = nowMs,
            endTimeMs = null,
            ignitionDurationSec = 0,
            engineRunningDurationSec = 0,
            distanceKm = 0.0,
            averageSpeedKmh = 0.0,
            maxSpeedKmh = 0,
            startOdoKm = lastVehicleState.odometerIcmKm.value,
            endOdoKm = lastVehicleState.odometerIcmKm.value,
            avgAmbientTempC = lastVehicleState.ambientTempC.value,
            maxAmbientTempC = lastVehicleState.ambientTempC.value,
            startLat = if (lastSettings.saveGpsTripLocations) lastConnectivity.gpsLatitude else null,
            startLon = if (lastSettings.saveGpsTripLocations) lastConnectivity.gpsLongitude else null,
            endLat = null,
            endLon = null,
            isActive = true
        )
        val id = tripDao.insert(entity)
        activeTripEntity = entity.copy(id = id)
    }

    private suspend fun endCurrentTrip() {
        val trip = activeTripEntity ?: return
        val closed = trip.copy(
            endTimeMs = System.currentTimeMillis(),
            isActive = false
        )
        tripDao.update(closed)
        activeTripEntity = null
        _liveTrip.value = _liveTrip.value.copy(isActive = false)
    }
}
