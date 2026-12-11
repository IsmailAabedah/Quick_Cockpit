package com.example.data

import com.example.model.DataProviderMode
import com.example.model.SignalStatus
import com.example.model.VehicleState
import com.example.model.WheelPosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Records only fresh, live TPMS readings from the real vehicle.
 * Cached and simulated readings are deliberately excluded from the historical log.
 */
class TpmsHistoryRepository(
    private val dao: TpmsHistoryDao,
    private val vehicleState: StateFlow<VehicleState>,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis
) {
    companion object {
        const val RETENTION_DAYS = 90L
        private const val MAX_RECORDED_AGE_MS = 60_000L
        private const val RETENTION_MS = RETENTION_DAYS * 24L * 60L * 60L * 1000L
    }

    private var collectionJob: Job? = null
    @Volatile private var archiveRestorePaused: Boolean = false

    fun start() {
        if (archiveRestorePaused || collectionJob?.isActive == true) return

        collectionJob = scope.launch(Dispatchers.IO) {
            var lastRecorded = dao.getLatest()
            var lastSeenTpmsTimestamp = 0L

            vehicleState.collect { state ->
                if (state.providerMode != DataProviderMode.REAL) return@collect

                val tpms = state.tpms
                val sourceTimestamp = tpms.updatedAtMs
                if (sourceTimestamp <= 0L || sourceTimestamp == lastSeenTpmsTimestamp) return@collect
                lastSeenTpmsTimestamp = sourceTimestamp

                val now = clock()
                if (tpms.status != SignalStatus.LIVE ||
                    now - sourceTimestamp > MAX_RECORDED_AGE_MS ||
                    sourceTimestamp > now + 5_000L
                ) return@collect

                fun livePressure(position: WheelPosition): Double? {
                    val wheel = tpms.wheels.firstOrNull { it.position == position } ?: return null
                    return wheel.pressureBar?.takeIf {
                        wheel.isReady &&
                            !wheel.isCached &&
                            wheel.status == SignalStatus.LIVE &&
                            it.isFinite() &&
                            it in 0.5..5.0
                    }
                }

                val next = TpmsHistoryEntity(
                    recordedAtMs = sourceTimestamp,
                    odometerKm = state.odometerIcmKm.value?.takeIf { state.odometerIcmKm.isLive },
                    flPressureBar = livePressure(WheelPosition.FL),
                    frPressureBar = livePressure(WheelPosition.FR),
                    rlPressureBar = livePressure(WheelPosition.RL),
                    rrPressureBar = livePressure(WheelPosition.RR),
                    flTempC = tpms.fl.temperatureC.takeIf { tpms.fl.isReady && !tpms.fl.isCached && tpms.fl.status == SignalStatus.LIVE },
                    frTempC = tpms.fr.temperatureC.takeIf { tpms.fr.isReady && !tpms.fr.isCached && tpms.fr.status == SignalStatus.LIVE },
                    rlTempC = tpms.rl.temperatureC.takeIf { tpms.rl.isReady && !tpms.rl.isCached && tpms.rl.status == SignalStatus.LIVE },
                    rrTempC = tpms.rr.temperatureC.takeIf { tpms.rr.isReady && !tpms.rr.isCached && tpms.rr.status == SignalStatus.LIVE }
                )

                if (listOf(next.flPressureBar, next.frPressureBar, next.rlPressureBar, next.rrPressureBar).all { it == null }) {
                    return@collect
                }

                if (!TpmsHistoryPolicy.shouldRecord(lastRecorded, next)) return@collect

                dao.insert(next)
                lastRecorded = next
                dao.deleteOlderThan(now - RETENTION_MS)
            }
        }
    }

    suspend fun pauseForArchiveRestore() {
        archiveRestorePaused = true
        val current = collectionJob
        collectionJob = null
        current?.cancelAndJoin()
    }

    fun resumeAfterArchiveRestore() {
        archiveRestorePaused = false
        start()
    }

    fun stop() {
        archiveRestorePaused = false
        collectionJob?.cancel()
        collectionJob = null
    }
}
