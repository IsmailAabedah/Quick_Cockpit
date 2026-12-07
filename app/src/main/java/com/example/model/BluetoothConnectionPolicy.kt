package com.example.model

/**
 * Resolves connection evidence without allowing an old positive or negative setting to
 * indefinitely override fresh head-unit state. Conflicting fresh evidence is UNKNOWN,
 * never DISCONNECTED, so the UI does not falsely tell the driver that a connected phone
 * is disconnected.
 */
object BluetoothConnectionPolicy {
    const val BROKER_MAX_AGE_MS = 8_000L
    const val SETTINGS_MAX_AGE_MS = 15_000L
    const val BROADCAST_MAX_AGE_MS = 8_000L

    fun resolve(
        brokerConnected: Boolean?,
        brokerUpdatedAtMs: Long,
        brokerNegativeConfirmed: Boolean,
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

        // The live broker getter is the strongest positive signal. A stale Settings value
        // must never make a currently connected device appear disconnected.
        if (broker == true) return BluetoothConnectionStatus.CONNECTED

        val hasPositiveEvidence = settings == true || broadcast == true
        val hasNegativeEvidence =
            (broker == false && brokerNegativeConfirmed) ||
                settings == false ||
                broadcast == false

        return when {
            hasPositiveEvidence && hasNegativeEvidence -> BluetoothConnectionStatus.UNKNOWN
            hasPositiveEvidence -> BluetoothConnectionStatus.CONNECTED
            hasNegativeEvidence -> BluetoothConnectionStatus.DISCONNECTED
            else -> BluetoothConnectionStatus.UNKNOWN
        }
    }

    private fun isFresh(timestampMs: Long, nowMs: Long, maxAgeMs: Long): Boolean {
        if (timestampMs <= 0L || nowMs < timestampMs) return false
        return nowMs - timestampMs <= maxAgeMs
    }
}
