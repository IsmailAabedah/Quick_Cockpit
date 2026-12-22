package com.example.vehicle

import com.example.model.GearPosition
import com.example.model.SignalStatus
import com.example.model.SignalValue

/**
 * Resolves the reverse-camera suppression input from independently timestamped sources.
 *
 * Fresh positive CAN/Logic/SystemState signals always win (fail-safe). The un-timestamped
 * Settings.System fallback is weaker: a fresh, explicit non-reverse vehicle observation can
 * override it. Unknown is preserved instead of being silently converted to a live false value.
 */
internal object ReverseStatePolicy {
    const val MAX_SIGNAL_AGE_MS = 5_000L

    fun evaluate(
        nowMs: Long,
        canGear: GearPosition,
        canUpdatedAtMs: Long,
        logicConnected: Boolean,
        logicInReverse: Boolean?,
        logicUpdatedAtMs: Long,
        brokerBound: Boolean,
        brokerInReverse: Boolean?,
        brokerUpdatedAtMs: Long,
        settingsBackState: Boolean?
    ): SignalValue<Boolean> {
        val canFresh = canGear != GearPosition.UNKNOWN &&
            isFresh(nowMs, canUpdatedAtMs)
        val logicFresh = logicConnected && logicInReverse != null &&
            isFresh(nowMs, logicUpdatedAtMs)
        val brokerFresh = brokerBound && brokerInReverse != null &&
            isFresh(nowMs, brokerUpdatedAtMs)

        // Timestamped positive vehicle signals always win to preserve reverse-camera safety.
        val positiveSources = ArrayList<Pair<String, Long>>(3)
        if (canFresh && canGear == GearPosition.R) positiveSources.add("CAN1218" to canUpdatedAtMs)
        if (logicFresh && logicInReverse == true) positiveSources.add("Logic" to logicUpdatedAtMs)
        if (brokerFresh && brokerInReverse == true) positiveSources.add("SystemState" to brokerUpdatedAtMs)

        if (positiveSources.isNotEmpty()) {
            return SignalValue(
                value = true,
                status = SignalStatus.LIVE,
                updatedAtMs = positiveSources.maxOf { it.second },
                source = positiveSources.joinToString("+") { it.first }
            )
        }

        // A positive, timestamp-less settings fallback is weaker than a fresh, explicit
        // non-reverse gear/callback observation. This prevents a stale Settings.System value
        // left behind by a camera transition from keeping the overlay suppressed forever.
        val nonReverseSource = when {
            canFresh -> "CAN1218" to canUpdatedAtMs
            logicFresh && logicInReverse == false -> "Logic" to logicUpdatedAtMs
            brokerFresh && brokerInReverse == false -> "SystemState" to brokerUpdatedAtMs
            else -> null
        }

        return when {
            nonReverseSource != null -> SignalValue(
                value = false,
                status = SignalStatus.LIVE,
                updatedAtMs = nonReverseSource.second,
                source = nonReverseSource.first
            )
            settingsBackState == true -> SignalValue(
                value = true,
                status = SignalStatus.LIVE,
                updatedAtMs = nowMs,
                source = "back_state"
            )
            else -> SignalValue(status = SignalStatus.UNKNOWN)
        }
    }

    private fun isFresh(nowMs: Long, updatedAtMs: Long): Boolean {
        if (updatedAtMs <= 0L || updatedAtMs > nowMs) return false
        return nowMs - updatedAtMs <= MAX_SIGNAL_AGE_MS
    }
}
