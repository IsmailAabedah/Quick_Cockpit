package com.example.media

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
import org.json.JSONObject

/**
 * Radio repository using MCU Domain 1 (FM tune/read-all) and Domain 4 (seek).
 * Supports read-after-write verification and factory radio UI fallback.
 */
class RadioRepository(
    private val mcuRepository: McuRepository,
    private val logicRepository: LogicRepository,
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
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

        fun encodeAmFrequency(freqKhz: Int): Int = (BAND_AM shl 14) or (freqKhz and 16383)
    }

    private val _state = MutableStateFlow(RadioState())
    val state: StateFlow<RadioState> = _state.asStateFlow()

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
                val wrapperStatus = json.optString("_wrapper_status", "")
                val isOff = wrapperStatus.equals("off", true)
                val freq = json.optInt("freq", json.optInt("getfreq", 0))
                val playState = json.optInt("RADIO_PLAYSTATE", 0)
                val band = if (freq in AM_MIN..AM_MAX) BAND_AM else BAND_FM
                _state.value = RadioState(
                    isActive = !isOff && freq > 0,
                    band = band,
                    frequencyRaw = freq,
                    stationName = json.optString("RADIO_NAME", ""),
                    radioText = json.optString("RADIO_TEXT", ""),
                    signalLevel = json.optInt("signlevel", 0),
                    hasSignal = json.optBoolean("HAVESIG", json.optInt("HAVESIG", 0) == 1),
                    isScanning = json.optBoolean("RADIO_SREACH_STATE", false),
                    isPlaying = !isOff && playState == 0,
                    isAvailable = true
                )
                diagnostics.updateAdapter(
                    id = "radio_mcu",
                    name = "MCU Radio Adapter",
                    activeRoute = "MCU Domain 1/4",
                    confidence = CapabilityConfidence.FIELD_CONFIRMED,
                    health = AdapterHealth.ACTIVE,
                    details = if (isOff) "Tuner off (standby)" else "Freq=$freq"
                )
            }
        }
    }

    fun activateRadioSource() {
        logicRepository.setSourceId(0)
        scope.launch(ioDispatcher) {
            delay(350L)
            mcuRepository.readDomain1Radio()
        }
    }

    fun tuneFm(freq10Khz: Int) {
        val clamped = freq10Khz.coerceIn(FM_MIN, FM_MAX)
        scope.launch(ioDispatcher) {
            val ok = mcuRepository.sendRadioCommand(McuRepository.DOMAIN_RADIO, JSONObject().put("freq", clamped))
            if (ok) {
                delay(400L)
                mcuRepository.readDomain1Radio()
            }
        }
    }

    fun tuneAmExperimental(freqKhz: Int) {
        val clamped = freqKhz.coerceIn(AM_MIN, AM_MAX)
        scope.launch(ioDispatcher) {
            val encoded = encodeAmFrequency(clamped)
            val ok = mcuRepository.sendRadioCommand(McuRepository.DOMAIN_RADIO, JSONObject().put("freq", encoded))
            if (ok) {
                delay(400L)
                mcuRepository.readDomain1Radio()
            }
        }
    }

    fun seekNext() {
        scope.launch(ioDispatcher) {
            val ok = mcuRepository.sendRadioCommand(McuRepository.DOMAIN_HARD_KEY, JSONObject().put("RADIO_SREACH_R", 0))
            if (ok) {
                delay(600L)
                mcuRepository.readDomain1Radio()
            }
        }
    }

    fun seekPrevExperimental() {
        scope.launch(ioDispatcher) {
            val ok = mcuRepository.sendRadioCommand(McuRepository.DOMAIN_HARD_KEY, JSONObject().put("RADIO_SREACH_L", 0))
            if (ok) {
                delay(600L)
                mcuRepository.readDomain1Radio()
            }
        }
    }

    fun togglePlayPause(play: Boolean) {
        scope.launch(ioDispatcher) {
            // Domain 1 RADIO_PLAYSTATE: 0=play, 1=pause
            mcuRepository.sendRadioCommand(
                McuRepository.DOMAIN_RADIO,
                JSONObject().put("RADIO_PLAYSTATE", if (play) 0 else 1)
            )
            delay(350L)
            mcuRepository.readDomain1Radio()
        }
    }

    fun toggleScanExperimental(start: Boolean) {
        scope.launch(ioDispatcher) {
            val key = if (start) "scan" else "stop_scan"
            mcuRepository.sendRadioCommand(McuRepository.DOMAIN_RADIO, JSONObject().put(key, 0))
            delay(500L)
            mcuRepository.readDomain1Radio()
        }
    }
}
