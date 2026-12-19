package com.example.media

import com.example.data.RadioFavoriteDao
import com.example.data.RadioFavoriteEntity
import com.example.media.RadioPresetNavigationPolicy
import com.example.model.AdapterHealth
import com.example.model.CapabilityConfidence
import com.example.model.RadioState
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.LogicRepository
import com.example.vehicle.McuRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
class RadioRepository(
    private val mcuRepository: McuRepository,
    private val logicRepository: LogicRepository,
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val radioFavoriteDao: RadioFavoriteDao? = null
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
        val safeBand = if (band == BAND_AM) BAND_AM else BAND_FM
        val safeFrequency = if (safeBand == BAND_AM) {
            frequencyRaw.coerceIn(AM_MIN, AM_MAX)
        } else {
            frequencyRaw.coerceIn(FM_MIN, FM_MAX)
        }
        val encoded = if (safeBand == BAND_AM) encodeAmFrequency(safeFrequency) else safeFrequency
        val accepted = mcuRepository.sendRadioCommand(
            McuRepository.DOMAIN_RADIO,
            JSONObject().put("freq", encoded)
        )
        if (!accepted) {
            diagnostics.log("RadioRepository", "WARN", "Tune command rejected for band=$safeBand freq=$safeFrequency")
            return false
        }
        delay(350L)
        val json = mcuRepository.readDomain1Radio()
        if (json != null) updateFromSnapshot(json)
        return json != null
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
     * Saved stations are always preferred. Directional RF seek and APS are used only when the
     * current band's saved-station list is empty, matching the dashboard's existing fallback.
     * The full operation is serialized with manual tuning and APS by commandMutex.
     */
    fun stepToSavedPreset(forward: Boolean) {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                val band = _state.value.band
                val favorites = radioFavoriteDao?.getForBand(band).orEmpty()
                val target = RadioPresetNavigationPolicy.nextStation(
                    favorites = favorites,
                    band = band,
                    currentFrequency = _state.value.frequencyRaw,
                    forward = forward
                )

                if (target != null) {
                    tuneBandFrequencyLocked(target.band, target.frequencyRaw)
                    return@withLock
                }

                val locked = directionalSeekLocked(forward)
                val restoreFrequency = if (locked) {
                    _state.value.frequencyRaw.takeIf { it in validRange(band) }
                } else {
                    null
                }
                runApsScanLocked(band, restoreFrequency)
            }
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
        val startedAt = System.currentTimeMillis()
        try {
            while (System.currentTimeMillis() - startedAt < SEEK_TIMEOUT_MS) {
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

        val startedAt = System.currentTimeMillis()
        var scanConfirmed = false
        var scanCompleted = false
        var stopSent = false
        try {
            while (System.currentTimeMillis() - startedAt < APS_TIMEOUT_MS) {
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
                if (!scanConfirmed && System.currentTimeMillis() - startedAt >= APS_START_TIMEOUT_MS) {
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
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                val accepted = mcuRepository.sendRadioCommand(
                    McuRepository.DOMAIN_RADIO,
                    JSONObject().put("RADIO_PLAYSTATE", if (play) 0 else 1)
                )
                if (accepted) {
                    delay(350L)
                    mcuRepository.readDomain1Radio()
                }
            }
        }
    }
}
