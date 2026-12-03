package com.example.data

import android.os.SystemClock
import com.example.model.ConnectivityState
import com.example.model.EngineRunningState
import com.example.model.GpsFreshnessPolicy
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.PowerMode
import com.example.model.SignalStatus
import com.example.model.SpeedSource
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
 * Calculates average trip speed over the same elapsed duration shown by the live trip counter.
 * Ignition time remains a lower-bound fallback when the wall clock is behind or unavailable.
 */
internal fun calculateTripElapsedSeconds(
    ignitionElapsedSec: Long,
    tripStartTimeMs: Long,
    nowMs: Long
): Long {
    val elapsedFromStartSec = if (tripStartTimeMs > 0L && nowMs >= tripStartTimeMs) {
        (nowMs - tripStartTimeMs) / 1_000L
    } else {
        0L
    }
    return maxOf(ignitionElapsedSec.coerceAtLeast(0L), elapsedFromStartSec)
}

internal fun calculateAverageSpeedKmh(distanceKm: Double, elapsedSeconds: Long): Double {
    if (!distanceKm.isFinite() || distanceKm <= 0.0 || elapsedSeconds <= 0L) return 0.0
    val average = distanceKm * 3_600.0 / elapsedSeconds
    return average.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
}

internal fun calculateTripAverageSpeedKmh(
    distanceKm: Double,
    ignitionElapsedSec: Long,
    tripStartTimeMs: Long,
    nowMs: Long
): Double {
    val elapsedSeconds = calculateTripElapsedSeconds(ignitionElapsedSec, tripStartTimeMs, nowMs)
    return calculateAverageSpeedKmh(distanceKm, elapsedSeconds)
}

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
    private val distanceCalculator = TripDistanceCalculator()
    private var lastTickElapsedMs = 0L
    private var lastPersistElapsedMs = 0L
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
                distanceCalculator.reset(
                    startOdometerKm = existing.endOdoKm,
                    initialDistanceKm = existing.distanceKm
                )
                lastTickElapsedMs = SystemClock.elapsedRealtime()
                lastPersistElapsedMs = lastTickElapsedMs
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
        val nowMs = System.currentTimeMillis()
        val speed = freshSpeedKmh(nowMs)
        if (accelArmed && speed != null) {
            if (speed >= 3 && accelStartMs == 0L) {
                accelStartMs = nowMs
            } else if (speed >= 100 && accelStartMs > 0L) {
                _zeroToHundredMs.value = nowMs - accelStartMs
                accelArmed = false
                accelStartMs = 0L
            }
        }
    }

    fun armZeroToHundredTest() {
        val speed = freshSpeedKmh(System.currentTimeMillis())
        if (speed == 0) {
            _zeroToHundredMs.value = null
            accelStartMs = 0L
            accelArmed = true
        }
    }

    private fun freshSpeedKmh(nowMs: Long): Int? {
        val signal = lastVehicleState.speedKmh
        return signal.value?.takeIf {
            signal.status == SignalStatus.LIVE &&
                signal.updatedAtMs > 0L &&
                nowMs >= signal.updatedAtMs &&
                nowMs - signal.updatedAtMs <= if (lastVehicleState.speedSource == SpeedSource.GPS) {
                    GpsFreshnessPolicy.MAX_AGE_MS
                } else {
                    5_000L
                }
        }
    }

    private fun freshOdometerKm(nowMs: Long): Double? {
        val signal = lastVehicleState.odometerIcmKm
        return signal.value?.takeIf {
            it.isFinite() && it >= 0.0 &&
                signal.status == SignalStatus.LIVE &&
                signal.updatedAtMs > 0L &&
                nowMs >= signal.updatedAtMs &&
                nowMs - signal.updatedAtMs <= 5_000L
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
        distanceCalculator.reset()
        lastTickElapsedMs = 0L
        lastPersistElapsedMs = 0L
        _liveTrip.value = LiveTripMetrics()
        tripDao.deleteAll()
    }

    private suspend fun tickOneSecond() {
        val now = System.currentTimeMillis()
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val powerSignal = lastVehicleState.powerMode
        val powerFresh = powerSignal.value != null &&
            powerSignal.status == SignalStatus.LIVE &&
            powerSignal.updatedAtMs > 0L &&
            now >= powerSignal.updatedAtMs &&
            now - powerSignal.updatedAtMs <= 5_000L
        val power = if (powerFresh) powerSignal.value ?: PowerMode.UNKNOWN else PowerMode.UNKNOWN
        val isPowerAlive = power == PowerMode.ACC || power == PowerMode.IGNITION_ON || power == PowerMode.CRANKING

        if (activeTripEntity == null && powerFresh && isPowerAlive) {
            createNewTrip(now)
        } else if (activeTripEntity != null && powerFresh && power == PowerMode.OFF) {
            // Power OFF is acted on only while the power signal itself is fresh.
            endCurrentTrip()
            return
        }

        val trip = activeTripEntity ?: return
        val dtSec = if (lastTickElapsedMs > 0L) {
            ((nowElapsedMs - lastTickElapsedMs) / 1_000L).coerceIn(0L, 2L)
        } else {
            1L
        }
        lastTickElapsedMs = nowElapsedMs
        if (dtSec <= 0L) return

        val speed = freshSpeedKmh(now)
        if (speed != null && speed > maxSpeed) maxSpeed = speed

        val distance = distanceCalculator.update(
            speed = lastVehicleState.speedKmh,
            speedSource = lastVehicleState.speedSource,
            odometer = lastVehicleState.odometerIcmKm,
            elapsedSeconds = dtSec.toDouble(),
            nowMs = now
        )
        val curOdo = freshOdometerKm(now)
        val newIgnSec = trip.ignitionDurationSec + if (powerFresh && isPowerAlive) dtSec else 0L
        val engineSignal = lastVehicleState.engineRunning
        val engineFresh = engineSignal.value != null &&
            engineSignal.status == SignalStatus.LIVE &&
            engineSignal.updatedAtMs > 0L &&
            now >= engineSignal.updatedAtMs &&
            now - engineSignal.updatedAtMs <= 5_000L
        val newEngSec = if (engineFresh && engineSignal.value == EngineRunningState.RUNNING) {
            trip.engineRunningDurationSec + dtSec
        } else trip.engineRunningDurationSec

        val avgSpeed = calculateTripAverageSpeedKmh(
            distanceKm = distance,
            ignitionElapsedSec = newIgnSec,
            tripStartTimeMs = trip.startTimeMs,
            nowMs = now
        )

        val ambientSignal = lastVehicleState.ambientTempC
        val amb = ambientSignal.value?.takeIf {
            ambientSignal.status == SignalStatus.LIVE &&
                ambientSignal.updatedAtMs > 0L &&
                now >= ambientSignal.updatedAtMs &&
                now - ambientSignal.updatedAtMs <= 5_000L
        }
        if (amb != null) {
            tempSum += amb
            tempSamples++
            maxTemp = maxOf(maxTemp ?: amb, amb)
        }
        val avgTemp = if (tempSamples > 0) tempSum / tempSamples else trip.avgAmbientTempC
        val gpsLocationFresh = lastConnectivity.gpsHasFix &&
            GpsFreshnessPolicy.isFresh(lastConnectivity.gpsLocationUpdatedAtMs, now)

        val updated = trip.copy(
            ignitionDurationSec = newIgnSec,
            engineRunningDurationSec = newEngSec,
            distanceKm = distance,
            averageSpeedKmh = avgSpeed,
            maxSpeedKmh = maxSpeed,
            endOdoKm = curOdo ?: trip.endOdoKm,
            avgAmbientTempC = avgTemp,
            maxAmbientTempC = maxTemp,
            endLat = if (lastSettings.saveGpsTripLocations && gpsLocationFresh) lastConnectivity.gpsLatitude else if (lastSettings.saveGpsTripLocations) trip.endLat else null,
            endLon = if (lastSettings.saveGpsTripLocations && gpsLocationFresh) lastConnectivity.gpsLongitude else if (lastSettings.saveGpsTripLocations) trip.endLon else null
        )
        activeTripEntity = updated
        if (newIgnSec % 5L == 0L || nowElapsedMs - lastPersistElapsedMs >= 5_000L) {
            tripDao.update(updated)
            lastPersistElapsedMs = nowElapsedMs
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
        val nowElapsedMs = SystemClock.elapsedRealtime()
        lastTickElapsedMs = nowElapsedMs
        lastPersistElapsedMs = nowElapsedMs
        maxSpeed = 0
        tempSum = 0.0
        tempSamples = 0
        maxTemp = null

        val startOdoKm = freshOdometerKm(nowMs)
        val odoSignal = lastVehicleState.odometerIcmKm
        distanceCalculator.reset(
            startOdometerKm = startOdoKm,
            startOdometerUpdatedAtMs = if (startOdoKm != null) odoSignal.updatedAtMs else 0L
        )
        val ambient = lastVehicleState.ambientTempC
        val startAmbient = ambient.value?.takeIf {
            ambient.status == SignalStatus.LIVE &&
                ambient.updatedAtMs > 0L &&
                nowMs >= ambient.updatedAtMs &&
                nowMs - ambient.updatedAtMs <= 5_000L
        }
        val gpsLocationFresh = lastConnectivity.gpsHasFix &&
            GpsFreshnessPolicy.isFresh(lastConnectivity.gpsLocationUpdatedAtMs, nowMs)

        val entity = TripEntity(
            startTimeMs = nowMs,
            endTimeMs = null,
            ignitionDurationSec = 0,
            engineRunningDurationSec = 0,
            distanceKm = 0.0,
            averageSpeedKmh = 0.0,
            maxSpeedKmh = 0,
            startOdoKm = startOdoKm,
            endOdoKm = startOdoKm,
            avgAmbientTempC = startAmbient,
            maxAmbientTempC = startAmbient,
            startLat = if (lastSettings.saveGpsTripLocations && gpsLocationFresh) lastConnectivity.gpsLatitude else null,
            startLon = if (lastSettings.saveGpsTripLocations && gpsLocationFresh) lastConnectivity.gpsLongitude else null,
            endLat = null,
            endLon = null,
            isActive = true
        )
        val id = tripDao.insert(entity)
        activeTripEntity = entity.copy(id = id)
    }

    private suspend fun endCurrentTrip() {
        val trip = activeTripEntity ?: return
        val endedAtMs = System.currentTimeMillis()
        val finalElapsedSeconds = calculateTripElapsedSeconds(
            ignitionElapsedSec = trip.ignitionDurationSec,
            tripStartTimeMs = trip.startTimeMs,
            nowMs = endedAtMs
        )
        val finalAverageSpeedKmh = calculateAverageSpeedKmh(
            distanceKm = trip.distanceKm,
            elapsedSeconds = finalElapsedSeconds
        )
        val closed = trip.copy(
            endTimeMs = endedAtMs,
            ignitionDurationSec = finalElapsedSeconds,
            averageSpeedKmh = finalAverageSpeedKmh,
            isActive = false
        )
        tripDao.update(closed)
        activeTripEntity = null
        _liveTrip.value = _liveTrip.value.copy(
            isActive = false,
            ignitionElapsedSec = finalElapsedSeconds,
            averageSpeedKmh = finalAverageSpeedKmh
        )
    }
}
