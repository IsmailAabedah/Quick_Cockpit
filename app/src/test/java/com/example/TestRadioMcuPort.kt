package com.example

import com.example.vehicle.McuRepository
import com.example.vehicle.RadioMcuPort
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

internal class TestRadioMcuPort : RadioMcuPort {
    private val _radioJson = MutableStateFlow(snapshot(playing = false))
    override val radioJson: StateFlow<JSONObject?> = _radioJson

    override suspend fun sendRadioCommand(domain: Int, payload: JSONObject): Boolean {
        if (domain != McuRepository.DOMAIN_RADIO || !payload.has("RADIO_PLAYSTATE")) return false
        val value = payload.optInt("RADIO_PLAYSTATE", -1)
        if (value !in 0..1) return false
        _radioJson.value = snapshot(playing = value == 0)
        return true
    }

    override fun readDomain1Radio(): JSONObject? = _radioJson.value

    private fun snapshot(playing: Boolean) = JSONObject()
        .put("freq", 9800)
        .put("getfreq", 9800)
        .put("RADIO_PLAYSTATE", if (playing) 0 else 1)
        .put("HAVESIG", true)
        .put("signlevel", 8)
}
