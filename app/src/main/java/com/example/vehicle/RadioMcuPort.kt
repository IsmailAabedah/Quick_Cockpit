package com.example.vehicle

import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Radio-only access to the ZhongHong MCU.
 *
 * Keeping this narrow port separate from the general MCU repository lets radio navigation
 * verify the tuner read-back without coupling tests or callers to unrelated MCU domains.
 */
interface RadioMcuPort {
    val radioJson: StateFlow<JSONObject?>

    suspend fun sendRadioCommand(domain: Int, payload: JSONObject): Boolean

    /** Performs a synchronous Domain 1 read. Call only from a repository IO/worker dispatcher. */
    fun readDomain1Radio(): JSONObject?
}
