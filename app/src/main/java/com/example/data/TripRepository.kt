package com.example.data

import android.os.SystemClock
import com.example.model.ConnectivityState
import com.example.model.EngineRunningState
import com.example.model.GpsFreshnessPolicy
import com.example.model.LauncherSettings
import com.example.model.LiveTripMetrics
import com.example.model.PowerMode
import com.example.model.SignalStatus
import com.example.model.SignalValue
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Returns true only when the selected speed source is fresh and confirms a stationary vehicle.
 */
internal fun isZeroToHundredReady(state: VehicleState, nowMs: Long): Boolean {
    val signal = state.speedKmh
    val maxAgeMs = when (state.speedSource) {
        SpeedSource.GPS -> GpsFreshnessPolicy.MAX_AGE_MS
        SpeedSource.CAN -> 5_000L
        SpeedSource.NONE -> return false
    }
    val speed = signal.value ?: return false
    val ageMs = nowMs - signal.updatedAtMs
    if (signal.status != SignalStatus.LIVE || signal.updatedAtMs <= 0L || ageMs < 0L || ageMs > maxAgeMs) {
        return false
    }
    return if (state.speedSource == SpeedSource.GPS) speed <= 2 else speed == 0
}

enum class ZeroToHundredState {
    IDLE,
    ARMED,
    RUNNING
}

/**
 * Average speed across the ignition-on trip duration, including stationary time.
 */
internal fun calculateAverageSpeedKmh(distanceKm: Double, ignitionElapsedSec: Long): Double {
    if (!distanceKm.isFinite() || distanceKm <= 0.0 || ignitionElapsedSec <= 0L) return 0.0
    val average = distanceKm * 3_600.0 / ignitionElapsedSec
    return average.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
}

/**
 * Manages automatic trip lifecycle (distinguishing ignition session vs engine-running runtime),
 * ODO delta distance, speed integration, parking GPS location, and fuel logs.
 */
class TripRepository(
    private val tripDao: TripDao,
    private val fuelLogDao: FuelLogDao,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onTripDataChanged: (() -> Unit)? = null
) {
    val tripHistory: Flow<List<TripEntity>> = tripDao.observeAll()
    val fuelLogs: Flow<List<FuelLogEntity>> = fuelLogDao.observeAll()

    private val _liveTrip = MutableStateFlow(LiveTripMetrics())
    val liveTrip: StateFlow<LiveTripMetrics> = _liveTrip.asStateFlow()

    private var activeTripEntity: TripEntity? = null
    @Volatile private var archiveRestoreInProgress: Boolean = false
    private val archiveRestoreMutex = Mutex()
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

    // A manual end suppresses automatic recreation for this ignition session only.
    // The state is intentionally process-local: a fresh application process retains the
    // existing automatic-start behavior instead of risking a permanent stale lock.
    @Volatile
    private var manualEndSuppressed = false
    private val powerObservationLock = Any()
    private var lastObservedPowerMode: PowerMode? = null
    private var lastObservedPowerUpdatedAtMs = 0L
    private var powerOffObservedAfterManualEnd = false
    private var ignitionRestartPending = false

    // 0-100 acceleration test state (only for parked/private tracks)
    private val _zeroToHundredMs = MutableStateFlow<Long?>(null)
    val zeroToHundredMs: StateFlow<Long?> = _zeroToHundredMs.asStateFlow()
    private var accelArmed = false
    private var accelStartMs = 0L
    private val _zeroToHundredState = MutableStateFlow(ZeroToHundredState.IDLE)
    val zeroToHundredState: StateFlow<ZeroToHundredState> = _zeroToHundredState.asStateFlow()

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
        observePowerMode(state.powerMode, nowMs)
        val speed = freshSpeedKmh(nowMs)
        if (accelArmed && speed != null) {
            val startThreshold = if (lastVehicleState.speedSource == SpeedSource.GPS) 3 else 1
            val elapsedNowMs = SystemClock.elapsedRealtime()
            if (accelStartMs == 0L && speed >= startThreshold) {
                accelStartMs = elapsedNowMs
                _zeroToHundredState.value = ZeroToHundredState.RUNNING
            }
            if (speed >= 100 && accelStartMs > 0L) {
                _zeroToHundredMs.value = (elapsedNowMs - accelStartMs).coerceAtLeast(0L)
                accelArmed = false
                accelStartMs = 0L
                _zeroToHundredState.value = ZeroToHundredState.IDLE
            }
        }
    }

    fun armZeroToHundredTest() {
        if (!isZeroToHundredReady(lastVehicleState, System.currentTimeMillis())) return
        _zeroToHundredMs.value = null
        accelStartMs = 0L
        accelArmed = true
        _zeroToHundredState.value = ZeroToHundredState.ARMED
    }

    fun cancelZeroToHundredTest() {
        accelArmed = false
        accelStartMs = 0L
        _zeroToHundredState.value = ZeroToHundredState.IDLE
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

    suspend fun flushActiveTripForBackup() = archiveRestoreMutex.withLock {
        check(!archiveRestoreInProgress) { "Trip data is being restored" }
        activeTripEntity?.let { tripDao.update(it) }
    }

    suspend fun beginArchiveRestore() = archiveRestoreMutex.withLock {
        if (archiveRestoreInProgress) return@withLock
        archiveRestoreInProgress = true
        try {
            activeTripEntity?.let { tripDao.update(it) }
        } catch (failure: Throwable) {
            archiveRestoreInProgress = false
            throw failure
        }
    }

    suspend fun completeArchiveRestore(committed: Boolean) = archiveRestoreMutex.withLock {
        val existing = if (committed) null else tripDao.getActiveTrip()
        activeTripEntity = existing
        distanceCalculator.reset(
            startOdometerKm = existing?.endOdoKm,
            initialDistanceKm = existing?.distanceKm ?: 0.0
        )
        val elapsed = SystemClock.elapsedRealtime()
        lastTickElapsedMs = elapsed
        lastPersistElapsedMs = elapsed
        if (existing == null) {
            maxSpeed = 0
            tempSum = 0.0
            tempSamples = 0
            maxTemp = null
            _liveTrip.value = LiveTripMetrics()
        } else {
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
        if (committed) clearManualEndSuppression()
        archiveRestoreInProgress = false
    }

    suspend fun startManualTrip(): Boolean = archiveRestoreMutex.withLock {
        if (archiveRestoreInProgress) return@withLock false
        val now = System.currentTimeMillis()
        if (activeTripEntity != null || tripDao.getActiveTrip() != null) {
            if (!endCurrentTrip()) return@withLock false
        }
        val started = createNewTrip(now)
        if (started) clearManualEndSuppression()
        started
    }

    suspend fun endManualTrip(): Boolean = archiveRestoreMutex.withLock {
        if (archiveRestoreInProgress) return@withLock false
        val ended = endCurrentTrip()
        if (ended) suppressAutomaticRestartAfterManualEnd()
        ended
    }

    suspend fun startNewTrip(): Boolean = archiveRestoreMutex.withLock {
        if (archiveRestoreInProgress) return@withLock false
        if (activeTripEntity == null && tripDao.getActiveTrip() == null) {
            return@withLock false
        }
        if (!endCurrentTrip()) return@withLock false

        // Keep the logger suppressed if creating the replacement trip fails.
        suppressAutomaticRestartAfterManualEnd()
        val started = createNewTrip(System.currentTimeMillis())
        if (started) clearManualEndSuppression()
        started
    }

    suspend fun addFuelLog(
        liters: Double,
        cost: Double?,
        odometerKm: Double,
        fullTank: Boolean,
        refillDateMs: Long
    ): Boolean = archiveRestoreMutex.withLock {
        if (archiveRestoreInProgress || refillDateMs <= 0L) return@withLock false
        fuelLogDao.insert(
            FuelLogEntity(
                timestampMs = refillDateMs,
                liters = liters,
                cost = cost,
                odometerKm = odometerKm,
                fullTank = fullTank,
                // Retain the legacy column for existing database/backup compatibility;
                // new fuel entries no longer collect free-form notes.
                note = ""
            )
        ) > 0L
    }

    suspend fun deleteFuelLog(id: Long): Boolean = archiveRestoreMutex.withLock {
        if (archiveRestoreInProgress) return@withLock false
        fuelLogDao.deleteById(id) > 0
    }

    suspend fun clearTrips(): Boolean = archiveRestoreMutex.withLock {
        if (archiveRestoreInProgress) return@withLock false
        val deletedCount = tripDao.deleteAll()
        if (deletedCount <= 0) return@withLock false
        activeTripEntity = null
        distanceCalculator.reset()
        lastTickElapsedMs = 0L
        lastPersistElapsedMs = 0L
        _liveTrip.value = LiveTripMetrics()
        true
    }

    /**
     * Deletes one completed trip without disturbing the currently tracked trip.
     *
     * The DAO also enforces isActive = 0 so a stale UI action cannot remove a live trip.
     */
    suspend fun deleteTrip(id: Long): Boolean = archiveRestoreMutex.withLock {
        if (archiveRestoreInProgress || id <= 0L || activeTripEntity?.id == id) {
            return@withLock false
        }
        val deleted = tripDao.deleteCompletedById(id) > 0
        if (deleted) {
            runCatching { onTripDataChanged?.invoke() }
        }
        deleted
    }

    internal suspend fun tickOneSecond() {
        archiveRestoreMutex.withLock {
            if (archiveRestoreInProgress) return@withLock
        val now = System.currentTimeMillis()
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val powerSignal = lastVehicleState.powerMode
        val powerFresh = powerSignal.value != null &&
            powerSignal.status == SignalStatus.LIVE &&
            powerSignal.updatedAtMs > 0L &&
            now >= powerSignal.updatedAtMs &&
            now - powerSignal.updatedAtMs <= 5_000L
        val power = if (powerFresh) powerSignal.value ?: PowerMode.UNKNOWN else PowerMode.UNKNOWN
        val isPowerAlive = isPowerModeAlive(power)

        // OFF is a supporting re-arm signal, not a required event: the head unit may sleep
        // before the app can process it. A new CRANKING transition is handled below.
        if (powerFresh && power == PowerMode.OFF) {
            clearManualEndSuppression()
            if (activeTripEntity != null) endCurrentTrip()
            return@withLock
        }

        if (consumePendingIgnitionRestart()) clearManualEndSuppression()

        if (activeTripEntity == null && !manualEndSuppressed && powerFresh && isPowerAlive) {
            if (!createNewTrip(now)) return@withLock
        }

        val trip = activeTripEntity ?: return@withLock
        val dtSec = if (lastTickElapsedMs > 0L) {
            ((nowElapsedMs - lastTickElapsedMs) / 1_000L).coerceIn(0L, 2L)
        } else {
            1L
        }
        lastTickElapsedMs = nowElapsedMs
        if (dtSec <= 0L) return@withLock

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

        val avgSpeed = calculateAverageSpeedKmh(distance, newIgnSec)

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
    }

    private suspend fun createNewTrip(nowMs: Long): Boolean {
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
        if (id <= 0L) return false
        val created = entity.copy(id = id)
        activeTripEntity = created
        _liveTrip.value = LiveTripMetrics(
            isActive = true,
            tripId = created.id,
            startTimeMs = created.startTimeMs,
            startOdoKm = created.startOdoKm,
            currentOdoKm = created.endOdoKm,
            avgAmbientTempC = created.avgAmbientTempC,
            maxAmbientTempC = created.maxAmbientTempC,
            startLat = created.startLat,
            startLon = created.startLon
        )
        return true
    }

    private fun observePowerMode(signal: SignalValue<PowerMode>, nowMs: Long) {
        val mode = signal.value ?: return
        if (
            signal.status != SignalStatus.LIVE ||
            signal.updatedAtMs <= 0L ||
            nowMs < signal.updatedAtMs ||
            nowMs - signal.updatedAtMs > 5_000L
        ) return

        synchronized(powerObservationLock) {
            if (signal.updatedAtMs == lastObservedPowerUpdatedAtMs && mode == lastObservedPowerMode) {
                return
            }

            if (manualEndSuppressed) {
                when {
                    mode == PowerMode.OFF -> powerOffObservedAfterManualEnd = true
                    powerOffObservedAfterManualEnd && isPowerModeAlive(mode) -> ignitionRestartPending = true
                }

                // A CRANKING transition is positive evidence of a new ignition attempt.
                // Repeated snapshots of the same CRANKING frame do not release the manual lock.
                if (mode == PowerMode.CRANKING && lastObservedPowerMode != PowerMode.CRANKING) {
                    ignitionRestartPending = true
                }
            }

            lastObservedPowerMode = mode
            lastObservedPowerUpdatedAtMs = signal.updatedAtMs
        }
    }

    private fun consumePendingIgnitionRestart(): Boolean = synchronized(powerObservationLock) {
        val pending = ignitionRestartPending
        ignitionRestartPending = false
        if (pending) powerOffObservedAfterManualEnd = false
        pending
    }

    private fun suppressAutomaticRestartAfterManualEnd() {
        synchronized(powerObservationLock) {
            manualEndSuppressed = true
            ignitionRestartPending = false
            powerOffObservedAfterManualEnd = false
        }
    }

    private fun clearManualEndSuppression() {
        synchronized(powerObservationLock) {
            manualEndSuppressed = false
            ignitionRestartPending = false
            powerOffObservedAfterManualEnd = false
        }
    }

    private fun isPowerModeAlive(mode: PowerMode): Boolean =
        mode == PowerMode.ACC || mode == PowerMode.IGNITION_ON || mode == PowerMode.CRANKING

    private suspend fun endCurrentTrip(): Boolean {
        val trip = activeTripEntity ?: tripDao.getActiveTrip() ?: return false
        val closed = trip.copy(
            endTimeMs = System.currentTimeMillis(),
            isActive = false
        )
        if (tripDao.update(closed) <= 0) return false
        runCatching { onTripDataChanged?.invoke() }
        activeTripEntity = null
        _liveTrip.value = _liveTrip.value.copy(isActive = false)
        return true
    }
}
