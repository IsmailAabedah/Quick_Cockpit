package com.example.media

import android.os.SystemClock
import com.example.data.RadioFavoriteDao
import com.example.data.RadioFavoriteEntity
import com.example.model.AdapterHealth
import com.example.model.CapabilityConfidence
import com.example.model.RadioState
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.LogicRepository
import com.example.vehicle.McuRepository
import com.example.vehicle.RadioMcuPort
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.Locale

/**
 * Radio-only MCU controller. Radio writes are serialized so a tune, directional seek and APS scan
 * cannot overlap. USB and Bluetooth remain owned by their existing independent repositories.
 */
enum class RadioPresetStepResult {
    PRESET_CONFIRMED,
    DIRECTIONAL_SEEK_CONFIRMED,
    NO_STATION_FOUND,
    SNAPSHOT_UNAVAILABLE,
    INVALID_TUNER_STATE,
    DATABASE_UNAVAILABLE,
    RADIO_BUSY,
    APS_COMPLETED,
    APS_NOT_COMPLETED,
    TUNE_NOT_CONFIRMED,
    FAILED
}

class RadioRepository(
    private val mcuRepository: RadioMcuPort,
    private val logicRepository: LogicRepository,
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val radioFavoriteDao: RadioFavoriteDao? = null,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() }
) {
    companion object {
        const val BAND_FM = 0
        const val BAND_AM = 3
        const val FM_MIN = 8750
        const val FM_MAX = 10800
        const val FM_STEP = 10
        const val AM_MIN = 522
        const val AM_MAX = 1620
        const val AM_STEP = 9
        private const val SEEK_TIMEOUT_MS = 7_000L
        private const val APS_TIMEOUT_MS = 30_000L
        private const val APS_START_TIMEOUT_MS = 2_500L
        private const val TUNE_CONFIRM_ATTEMPTS = 10
        private const val TUNE_CONFIRM_INTERVAL_MS = 160L

        fun encodeAmFrequency(freqKhz: Int): Int = (BAND_AM shl 14) or (freqKhz and 16383)
    }

    private val _state = MutableStateFlow(RadioState())
    val state: StateFlow<RadioState> = _state.asStateFlow()
    private val commandMutex = Mutex()

    @Volatile private var activeSeekCommand = false
    @Volatile private var activeApsBand: Int? = null
    @Volatile private var stopApsRequested = false

    fun start() {
        scope.launch(ioDispatcher) {
            mcuRepository.radioJson.collect { json ->
                if (json == null) {
                    diagnostics.updateAdapter(
                        id = "radio_mcu",
                        name = "MCU Radio Adapter",
                        activeRoute = "MCU Domain 1/4",
                        confidence = CapabilityConfidence.FIELD_CONFIRMED,
                        health = AdapterHealth.UNAVAILABLE,
                        lastError = "MCU radio snapshot null"
                    )
                    return@collect
                }
                updateFromSnapshot(json)
                val band = activeApsBand
                if (band != null && RadioSnapshotParser.parse(json).isAutoScanning) {
                    persistDiscoveredStation(json, band)
                }
                val current = _state.value
                diagnostics.updateAdapter(
                    id = "radio_mcu",
                    name = "MCU Radio Adapter",
                    activeRoute = "MCU Domain 1/4",
                    confidence = CapabilityConfidence.FIELD_CONFIRMED,
                    health = AdapterHealth.ACTIVE,
                    details = "Band=${current.band}, freq=${current.frequencyRaw}, seek=${current.isSeeking}, APS=${current.isAutoScanning}"
                )
            }
        }
    }

    private fun updateFromSnapshot(json: JSONObject) {
        val parsed = RadioSnapshotParser.parse(json)
        val seekActive = activeSeekCommand
        val apsActive = activeApsBand != null
        _state.value = parsed.copy(
            isSeeking = parsed.isSeeking || seekActive,
            isAutoScanning = parsed.isAutoScanning || apsActive,
            isScanning = parsed.isSeeking || parsed.isAutoScanning || seekActive || apsActive
        )
    }

    fun activateRadioSource() {
        logicRepository.setSourceId(0)
        scope.launch(ioDispatcher) {
            delay(350L)
            mcuRepository.readDomain1Radio()
        }
    }

    fun tuneFm(freq10Khz: Int) = tuneBandFrequency(BAND_FM, freq10Khz)

    fun tuneAm(freqKhz: Int) = tuneBandFrequency(BAND_AM, freqKhz)

    fun tuneBandFrequency(band: Int, frequencyRaw: Int) {
        scope.launch(ioDispatcher) {
            commandMutex.withLock { tuneBandFrequencyLocked(band, frequencyRaw) }
        }
    }

    fun switchBand(toAm: Boolean) {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                val current = _state.value
                val targetBand = if (toAm) BAND_AM else BAND_FM
                if (current.band == targetBand) return@withLock
                val targetFrequency = if (toAm) 999 else current.frequencyRaw.takeIf { it in FM_MIN..FM_MAX } ?: 9800
                tuneBandFrequencyLocked(targetBand, targetFrequency)
            }
        }
    }

    private suspend fun tuneBandFrequencyLocked(band: Int, frequencyRaw: Int): Boolean {
        if (band != BAND_FM && band != BAND_AM) {
            diagnostics.log("RadioRepository", "WARN", "Tune rejected: unsupported band=$band")
            return false
        }
        if (frequencyRaw !in validRange(band)) {
            diagnostics.log("RadioRepository", "WARN", "Tune rejected: out-of-range frequency band=$band freq=$frequencyRaw")
            return false
        }

        val current = _state.value
        if (current.band == band && current.frequencyRaw == frequencyRaw) {
            val fresh = mcuRepository.readDomain1Radio()
            if (fresh != null) {
                updateFromSnapshot(fresh)
                val actual = RadioSnapshotParser.parse(fresh)
                if (actual.band == band && actual.frequencyRaw == frequencyRaw) return true
            }
        }

        val encoded = if (band == BAND_AM) encodeAmFrequency(frequencyRaw) else frequencyRaw
        val accepted = mcuRepository.sendRadioCommand(
            McuRepository.DOMAIN_RADIO,
            JSONObject().put("freq", encoded)
        )
        if (!accepted) {
            diagnostics.log("RadioRepository", "WARN", "Tune command rejected for band=$band freq=$frequencyRaw")
            return false
        }

        // A successful Binder transaction only proves that the MCU accepted the command.
        // Confirm the actual tuner state using fresh Domain 1 reads; a non-null but stale snapshot
        // is not evidence that the requested station was selected.
        repeat(TUNE_CONFIRM_ATTEMPTS) {
            delay(TUNE_CONFIRM_INTERVAL_MS)
            val json = mcuRepository.readDomain1Radio() ?: return@repeat
            updateFromSnapshot(json)
            val actual = RadioSnapshotParser.parse(json)
            if (actual.band == band && actual.frequencyRaw == frequencyRaw) {
                diagnostics.log("RadioRepository", "INFO", "Tune confirmed band=$band freq=$frequencyRaw")
                return true
            }
        }

        val actual = _state.value
        diagnostics.log(
            "RadioRepository",
            "WARN",
            "Tune not confirmed: requested=$band/$frequencyRaw actual=${actual.band}/${actual.frequencyRaw}"
        )
        return false
    }

    fun seekNext() = requestDirectionalSeek(forward = true)
    fun seekPrev() = requestDirectionalSeek(forward = false)

    private fun requestDirectionalSeek(forward: Boolean) {
        scope.launch(ioDispatcher) {
            commandMutex.withLock { directionalSeekLocked(forward) }
        }
    }

    /**
     * Shared dashboard/steering-wheel station navigation.
     *
     * A fresh Domain 1 snapshot selects the current band/frequency. Saved presets are preferred.
     * When no different preset is available, all callers perform one directional RF seek. The
     * Dashboard/Android caller may opt into its legacy empty-list seek + APS population fallback;
     * steering-wheel callers leave that flag false so a key press never starts a full-band scan.
     * All radio commands remain serialized with manual tuning and APS by commandMutex.
     */
    fun stepToSavedPreset(
        forward: Boolean,
        allowApsWhenNoSavedStations: Boolean = false
    ): Job = scope.launch(ioDispatcher) {
        val result = try {
            stepToSavedPresetNow(forward, allowApsWhenNoSavedStations)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            diagnostics.log(
                "RadioRepository",
                "ERROR",
                "Preset step failed: ${failure.javaClass.simpleName}: ${failure.message ?: "unknown"}"
            )
            RadioPresetStepResult.FAILED
        }
        diagnostics.log("RadioRepository", "INFO", "Radio preset step forward=$forward apsFallback=$allowApsWhenNoSavedStations result=$result")
    }

    /**
     * Execute one steering/dashboard station step under the radio command mutex.
     *
     * A fresh Domain 1 snapshot is mandatory before choosing a preset. If a valid preset exists,
     * tune it and require an exact band/frequency read-back. If no different preset exists (empty
     * list, or the only saved station is already tuned), perform one directional RF seek.
     *
     * Steering callers leave the APS fallback disabled so one key press never queues a full-band
     * scan. The Dashboard/Android caller opts into the legacy APS fallback only when the current
     * band's valid saved-station list is empty.
     */
    internal suspend fun stepToSavedPresetNow(
        forward: Boolean,
        allowApsWhenNoSavedStations: Boolean = false
    ): RadioPresetStepResult =
        commandMutex.withLock {
            val json = mcuRepository.readDomain1Radio()
            if (json == null) {
                diagnostics.log("RadioRepository", "WARN", "Preset step aborted: fresh Domain 1 snapshot unavailable")
                return@withLock RadioPresetStepResult.SNAPSHOT_UNAVAILABLE
            }

            updateFromSnapshot(json)
            val snapshot = RadioSnapshotParser.parse(json)
            if (snapshot.isAutoScanning || snapshot.isSeeking) {
                diagnostics.log(
                    "RadioRepository",
                    "INFO",
                    "Preset step deferred: tuner busy seeking=${snapshot.isSeeking} aps=${snapshot.isAutoScanning}"
                )
                return@withLock RadioPresetStepResult.RADIO_BUSY
            }

            val band = snapshot.band
            if ((band != BAND_FM && band != BAND_AM) || snapshot.frequencyRaw !in validRange(band)) {
                diagnostics.log(
                    "RadioRepository",
                    "WARN",
                    "Preset step aborted: invalid tuner state band=$band freq=${snapshot.frequencyRaw}"
                )
                return@withLock RadioPresetStepResult.INVALID_TUNER_STATE
            }

            val dao = radioFavoriteDao
            if (dao == null) {
                diagnostics.log("RadioRepository", "ERROR", "Preset step aborted: station database unavailable")
                return@withLock RadioPresetStepResult.DATABASE_UNAVAILABLE
            }
            val favorites = try {
                dao.getForBand(band)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                diagnostics.log(
                    "RadioRepository",
                    "ERROR",
                    "Preset database read failed: ${failure.javaClass.simpleName}: ${failure.message ?: "unknown"}"
                )
                return@withLock RadioPresetStepResult.DATABASE_UNAVAILABLE
            }

            val validFavorites = favorites.filter {
                it.band == band && RadioPresetNavigationPolicy.isValidStation(it)
            }
            val target = RadioPresetNavigationPolicy.nextStation(
                favorites = validFavorites,
                band = band,
                currentFrequency = snapshot.frequencyRaw,
                forward = forward
            )

            if (target != null) {
                return@withLock if (tuneBandFrequencyLocked(target.band, target.frequencyRaw)) {
                    RadioPresetStepResult.PRESET_CONFIRMED
                } else {
                    RadioPresetStepResult.TUNE_NOT_CONFIRMED
                }
            }

            // No different saved station exists. Both origins may perform one directional seek.
            // Only the explicit dashboard/Android transport path retains the former empty-list
            // seek + APS population behavior. A steering-wheel press never starts a full-band scan.
            val seekLocked = directionalSeekLocked(forward)
            if (validFavorites.isEmpty() && allowApsWhenNoSavedStations) {
                val restoreFrequency = if (seekLocked) {
                    _state.value.frequencyRaw.takeIf { it in validRange(band) }
                } else {
                    null
                }
                return@withLock if (runApsScanLocked(band, restoreFrequency)) {
                    RadioPresetStepResult.APS_COMPLETED
                } else {
                    RadioPresetStepResult.APS_NOT_COMPLETED
                }
            }

            if (seekLocked) {
                RadioPresetStepResult.DIRECTIONAL_SEEK_CONFIRMED
            } else {
                RadioPresetStepResult.NO_STATION_FOUND
            }
        }

    fun startAutoScan() {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                val band = _state.value.band
                val restore = _state.value.frequencyRaw.takeIf { it > 0 }
                runApsScanLocked(band, restore)
            }
        }
    }

    /** Sets a cancellation request; the scan loop sends stop_scan while holding the radio mutex. */
    fun stopAutoScan() {
        stopApsRequested = true
    }

    private suspend fun directionalSeekLocked(forward: Boolean): Boolean {
        if (_state.value.isAutoScanning || activeApsBand != null) return false
        val before = _state.value
        val initialFrequency = before.frequencyRaw
        val band = before.band
        activeSeekCommand = true
        _state.value = before.copy(isSeeking = true, isScanning = true)
        val key = if (forward) "RADIO_SREACH_R" else "RADIO_SREACH_L"
        val accepted = mcuRepository.sendRadioCommand(
            McuRepository.DOMAIN_HARD_KEY,
            JSONObject().put(key, 0)
        )
        if (!accepted) {
            activeSeekCommand = false
            updateFlagsFromCurrent()
            diagnostics.log("RadioRepository", "WARN", "Directional seek command rejected: $key")
            return false
        }

        var previousFrequency = -1
        var stableSamples = 0
        val startedAt = clockMs()
        try {
            while (clockMs() - startedAt < SEEK_TIMEOUT_MS) {
                delay(250L)
                val json = mcuRepository.readDomain1Radio() ?: continue
                val snapshot = RadioSnapshotParser.parse(json)
                updateFromSnapshot(json)
                val frequency = snapshot.frequencyRaw
                if (
                    snapshot.band == band &&
                    frequency in validRange(band) &&
                    frequency != initialFrequency &&
                    !snapshot.isSeeking
                ) {
                    if (frequency == previousFrequency) stableSamples++ else stableSamples = 1
                    previousFrequency = frequency
                    val signalReported = json.has("HAVESIG")
                    val signalLocked = snapshot.hasSignal || (!signalReported && stableSamples >= 3)
                    if (stableSamples >= 2 && signalLocked) {
                        diagnostics.log("RadioRepository", "INFO", "Directional seek locked band=$band freq=$frequency")
                        return true
                    }
                } else {
                    previousFrequency = -1
                    stableSamples = 0
                }
            }
            diagnostics.log("RadioRepository", "WARN", "Directional seek ended without confirmed signal lock")
            return false
        } finally {
            activeSeekCommand = false
            updateFlagsFromCurrent()
        }
    }

    private suspend fun runApsScanLocked(band: Int, restoreFrequency: Int?): Boolean {
        val dao = radioFavoriteDao
        if (activeApsBand != null || dao == null) {
            diagnostics.log("RadioRepository", "WARN", "APS unavailable: scan already active or station database missing")
            return false
        }

        activeApsBand = band
        stopApsRequested = false
        _state.value = _state.value.copy(isAutoScanning = true, isScanning = true)
        val accepted = mcuRepository.sendRadioCommand(
            McuRepository.DOMAIN_RADIO,
            JSONObject().put("aps", 0)
        )
        if (!accepted) {
            activeApsBand = null
            updateFlagsFromCurrent()
            diagnostics.log("RadioRepository", "WARN", "APS start command rejected")
            return false
        }

        val startedAt = clockMs()
        var scanConfirmed = false
        var scanCompleted = false
        var stopSent = false
        try {
            while (clockMs() - startedAt < APS_TIMEOUT_MS) {
                if (stopApsRequested) {
                    mcuRepository.sendRadioCommand(McuRepository.DOMAIN_RADIO, JSONObject().put("stop_scan", 0))
                    stopSent = true
                    break
                }

                delay(180L)
                val json = mcuRepository.readDomain1Radio() ?: continue
                val snapshot = RadioSnapshotParser.parse(json)
                updateFromSnapshot(json)
                if (snapshot.isAutoScanning) scanConfirmed = true
                if (scanConfirmed) persistDiscoveredStation(json, band)

                if (scanConfirmed && !snapshot.isAutoScanning && !snapshot.isSeeking) {
                    scanCompleted = true
                    break
                }
                if (!scanConfirmed && clockMs() - startedAt >= APS_START_TIMEOUT_MS) {
                    diagnostics.log("RadioRepository", "WARN", "APS command accepted but MCU did not confirm scan start")
                    break
                }
            }
        } finally {
            if (!scanCompleted && !stopSent) {
                mcuRepository.sendRadioCommand(McuRepository.DOMAIN_RADIO, JSONObject().put("stop_scan", 0))
            }
            for (attempt in 0 until 10) {
                delay(180L)
                val json = mcuRepository.readDomain1Radio()
                if (json != null) {
                    updateFromSnapshot(json)
                    if (!RadioSnapshotParser.parse(json).isAutoScanning) break
                }
            }
            activeApsBand = null
            stopApsRequested = false
            updateFlagsFromCurrent()
        }

        val saved = dao.getForBand(band)
        val selected = restoreFrequency?.takeIf { it in validRange(band) } ?: saved.firstOrNull()?.frequencyRaw
        if (selected != null) tuneBandFrequencyLocked(band, selected)
        diagnostics.log(
            "RadioRepository",
            if (scanCompleted) "INFO" else "WARN",
            "APS finished completed=$scanCompleted savedStations=${saved.size} band=$band"
        )
        return scanCompleted
    }

    private suspend fun persistDiscoveredStation(json: JSONObject, band: Int) {
        val dao = radioFavoriteDao ?: return
        val frequency = RadioSnapshotParser.legalFrequency(json, band) ?: return
        val label = if (band == BAND_AM) "$frequency kHz AM" else String.format(Locale.US, "%.1f FM", frequency / 100.0)
        val inserted = dao.insertIfAbsent(RadioFavoriteEntity(band = band, frequencyRaw = frequency, label = label))
        if (inserted > 0L) diagnostics.log("RadioRepository", "INFO", "APS discovered band=$band freq=$frequency")
    }

    private fun validRange(band: Int): IntRange =
        if (band == BAND_AM) AM_MIN..AM_MAX else FM_MIN..FM_MAX

    private fun updateFlagsFromCurrent() {
        val current = _state.value
        _state.value = current.copy(
            isSeeking = current.isSeeking && activeSeekCommand,
            isAutoScanning = current.isAutoScanning && activeApsBand != null,
            isScanning = (current.isSeeking && activeSeekCommand) || (current.isAutoScanning && activeApsBand != null)
        )
    }

    fun togglePlayPause(play: Boolean) {
        scope.launch(ioDispatcher) { togglePlayPauseAndAwait(play) }
    }

    /** An accepted MCU write is not proof that RADIO_PLAYSTATE changed. */
    suspend fun togglePlayPauseAndAwait(play: Boolean): Boolean = commandMutex.withLock {
        val initial = mcuRepository.readDomain1Radio() ?: return@withLock false
        updateFromSnapshot(initial)
        if (RadioSnapshotParser.parse(initial).isPlaying == play) return@withLock true
        val accepted = mcuRepository.sendRadioCommand(
            McuRepository.DOMAIN_RADIO,
            JSONObject().put("RADIO_PLAYSTATE", if (play) 0 else 1)
        )
        if (!accepted) return@withLock false

        val deadline = SystemClock.elapsedRealtime() + 1_800L
        var matches = 0
        while (SystemClock.elapsedRealtime() < deadline) {
            delay(120L)
            val snapshot = mcuRepository.readDomain1Radio()
            if (snapshot == null) {
                matches = 0
                continue
            }
            updateFromSnapshot(snapshot)
            if (RadioSnapshotParser.parse(snapshot).isPlaying == play) {
                matches += 1
                if (matches >= 2) return@withLock true
            } else {
                matches = 0
            }
        }
        diagnostics.log("RadioRepository", "WARN", "RADIO_PLAYSTATE readback did not confirm target=$play")
        false
    }

    suspend fun refreshAfterSourceSwitch(): Boolean = commandMutex.withLock {
        delay(120L)
        val snapshot = mcuRepository.readDomain1Radio() ?: return@withLock false
        updateFromSnapshot(snapshot)
        true
    }
}
