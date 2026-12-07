package com.example.model

/**
 * Resolves recent independent connection evidence conservatively.
 *
 * A positive connection indication is never converted to DISCONNECTED by a single
 * contradictory or undocumented value. A stable, freshly polled broker result has priority;
 * conflicting current signals are represented as UNKNOWN until they agree or expire.
 */
object BluetoothConnectionPolicy {
    const val BROKER_MAX_AGE_MS = 8_000L
    const val SETTINGS_MAX_AGE_MS = 15_000L
    const val BROADCAST_MAX_AGE_MS = 8_000L

    fun resolve(
        brokerConnected: Boolean?,
        brokerUpdatedAtMs: Long,
        settingsConnected: Boolean?,
        settingsUpdatedAtMs: Long,
        broadcastConnected: Boolean?,
        broadcastUpdatedAtMs: Long,
        nowMs: Long
    ): BluetoothConnectionStatus {
        val broker = brokerConnected.takeIf {
            it != null && isFresh(brokerUpdatedAtMs, nowMs, BROKER_MAX_AGE_MS)
        }
        val settings = settingsConnected.takeIf {
            it != null && isFresh(settingsUpdatedAtMs, nowMs, SETTINGS_MAX_AGE_MS)
        }
        val broadcast = broadcastConnected.takeIf {
            it != null && isFresh(broadcastUpdatedAtMs, nowMs, BROADCAST_MAX_AGE_MS)
        }

        val hasPositiveEvidence = settings == true || broadcast == true
        val hasNegativeEvidence = settings == false || broadcast == false

        return when {
            broker == true && hasNegativeEvidence -> BluetoothConnectionStatus.UNKNOWN
            broker == true -> BluetoothConnectionStatus.CONNECTED
            broker == false && hasPositiveEvidence -> BluetoothConnectionStatus.UNKNOWN
            broker == false && hasNegativeEvidence -> BluetoothConnectionStatus.DISCONNECTED
            broker == false -> BluetoothConnectionStatus.UNKNOWN
            hasPositiveEvidence && hasNegativeEvidence -> BluetoothConnectionStatus.UNKNOWN
            hasPositiveEvidence -> BluetoothConnectionStatus.CONNECTED
            settings == false && broadcast == false -> BluetoothConnectionStatus.DISCONNECTED
            else -> BluetoothConnectionStatus.UNKNOWN
        }
    }

    private fun isFresh(timestampMs: Long, nowMs: Long, maxAgeMs: Long): Boolean {
        return timestampMs > 0L && nowMs >= timestampMs && nowMs - timestampMs <= maxAgeMs
    }
}
