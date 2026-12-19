package com.example.media

import com.example.model.RadioState
import org.json.JSONObject

/**
 * Converts the vendor Domain 1 snapshot to stable launcher values. In the factory's RadioInfo
 * parcel, "freq" is the encoded band/frequency and "getfreq" is the displayed frequency.
 */
object RadioSnapshotParser {
    fun parse(json: JSONObject): RadioState {
        val encodedFrequency = json.optInt("freq", 0)
        val displayedFrequency = json.optInt("getfreq", 0)
        val encodedBand = (encodedFrequency ushr 14) and 0x3
        val isAm = encodedBand == 3 || displayedFrequency in 522..1620 ||
            (displayedFrequency == 0 && (encodedFrequency and 0x3fff) in 522..1620)
        val band = if (isAm) RadioRepository.BAND_AM else RadioRepository.BAND_FM
        val frequency = when {
            displayedFrequency > 0 -> displayedFrequency
            encodedFrequency > 0 -> encodedFrequency and 0x3fff
            else -> 0
        }
        val isOff = json.optString("_wrapper_status", "").equals("off", ignoreCase = true)
        val isSeeking = json.booleanValue("RADIO_SREACH_STATE")
        // In RadioInfo, "aps" is full-band APS; "scan" is a separate MCU scan indication.
        val isAutoScanning = json.booleanValue("aps")
        val rawSignalLevel = json.opt("signlevel")
        val parsedSignalLevel = when (rawSignalLevel) {
            is Number -> rawSignalLevel.toInt()
            is String -> rawSignalLevel.trim().toIntOrNull()
            else -> null
        }
        val playState = json.optInt("RADIO_PLAYSTATE", 0)

        return RadioState(
            isActive = !isOff && frequency > 0,
            band = band,
            frequencyRaw = frequency,
            stationName = json.optString("RADIO_NAME", ""),
            radioText = json.optString("RADIO_TEXT", ""),
            signalLevel = parsedSignalLevel ?: 0,
            isSignalLevelAvailable = parsedSignalLevel != null,
            hasSignal = json.booleanValue("HAVESIG"),
            isScanning = isSeeking || isAutoScanning,
            isSeeking = isSeeking,
            isAutoScanning = isAutoScanning,
            isPlaying = !isOff && playState == 0,
            isAvailable = true,
            isLoc = json.booleanValue("loc"),
            isStereoEnabled = json.booleanValue("st"),
            isStereo = json.booleanValue("stind"),
            isRdsEnabled = json.booleanValue("RDS_ON_OFF"),
            afState = json.optInt("AF", 0),
            taEnabled = json.booleanValue("TA_MODE"),
            pty = json.optInt("PTY", 0),
            hasTrafficProgramme = json.booleanValue("TP")
        )
    }

    fun legalFrequency(json: JSONObject, band: Int): Int? {
        if (!json.booleanValue("HAVESIG")) return null
        val raw = json.optInt("LAGEL_FREG", 0)
        if (raw <= 0) return null
        val decoded = raw and 0x3fff
        return listOf(raw, decoded).distinct().firstOrNull { frequency ->
            if (band == RadioRepository.BAND_AM) frequency in 522..1620
            else frequency in 8750..10800
        }
    }

    private fun JSONObject.booleanValue(key: String): Boolean = when (val value = opt(key)) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> value.equals("true", true) || value == "1"
        else -> false
    }
}
