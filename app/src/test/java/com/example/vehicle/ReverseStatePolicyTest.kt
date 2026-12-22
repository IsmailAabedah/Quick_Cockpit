package com.example.vehicle

import com.example.model.GearPosition
import com.example.model.SignalStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReverseStatePolicyTest {
    private val now = 100_000L

    private fun evaluate(
        canGear: GearPosition = GearPosition.UNKNOWN,
        canAt: Long = 0L,
        logic: Boolean? = null,
        logicAt: Long = 0L,
        logicConnected: Boolean = false,
        broker: Boolean? = null,
        brokerAt: Long = 0L,
        brokerBound: Boolean = false,
        setting: Boolean? = null
    ) = ReverseStatePolicy.evaluate(
        nowMs = now,
        canGear = canGear,
        canUpdatedAtMs = canAt,
        logicConnected = logicConnected,
        logicInReverse = logic,
        logicUpdatedAtMs = logicAt,
        brokerBound = brokerBound,
        brokerInReverse = broker,
        brokerUpdatedAtMs = brokerAt,
        settingsBackState = setting
    )

    @Test
    fun freshCanNonReverseOverridesStaleLogicReverseValue() {
        val state = evaluate(
            canGear = GearPosition.D,
            canAt = now - 500L,
            logic = true,
            logicAt = now - ReverseStatePolicy.MAX_SIGNAL_AGE_MS - 1L,
            logicConnected = true
        )

        assertEquals(false, state.value)
        assertEquals(SignalStatus.LIVE, state.status)
        assertEquals("CAN1218", state.source)
    }

    @Test
    fun anyFreshPositiveReverseSourceWinsOverFreshNonReverseEvidence() {
        val fromLogic = evaluate(
            canGear = GearPosition.D,
            canAt = now - 100L,
            logic = true,
            logicAt = now - 50L,
            logicConnected = true
        )
        assertEquals(true, fromLogic.value)
        assertTrue(fromLogic.source.contains("Logic"))

        val fromBroker = evaluate(
            canGear = GearPosition.P,
            canAt = now - 100L,
            broker = true,
            brokerAt = now - 50L,
            brokerBound = true
        )
        assertEquals(true, fromBroker.value)
        assertTrue(fromBroker.source.contains("SystemState"))
    }

    @Test
    fun freshBrokerNonReverseClearsAnExpiredLogicReverseValue() {
        val state = evaluate(
            logic = true,
            logicAt = now - ReverseStatePolicy.MAX_SIGNAL_AGE_MS - 1L,
            logicConnected = true,
            broker = false,
            brokerAt = now - 250L,
            brokerBound = true
        )

        assertEquals(false, state.value)
        assertEquals(SignalStatus.LIVE, state.status)
        assertEquals("SystemState", state.source)
    }

    @Test
    fun disconnectedOrExpiredPositiveSourcesDoNotRemainLatched() {
        val state = evaluate(
            logic = true,
            logicAt = now - 100L,
            logicConnected = false,
            broker = true,
            brokerAt = now - 100L,
            brokerBound = false
        )

        assertEquals(null, state.value)
        assertEquals(SignalStatus.UNKNOWN, state.status)
    }

    @Test
    fun reverseSourceExpiresAtFiveSecondsRatherThanRemainingLatched() {
        val atBoundary = evaluate(
            logic = true,
            logicAt = now - ReverseStatePolicy.MAX_SIGNAL_AGE_MS,
            logicConnected = true
        )
        val expired = evaluate(
            logic = true,
            logicAt = now - ReverseStatePolicy.MAX_SIGNAL_AGE_MS - 1L,
            logicConnected = true
        )

        assertEquals(true, atBoundary.value)
        assertEquals(SignalStatus.LIVE, atBoundary.status)
        assertEquals(null, expired.value)
        assertEquals(SignalStatus.UNKNOWN, expired.status)
    }

    @Test
    fun missingAndFutureDatedSignalsRemainUnknown() {
        val missing = evaluate()
        val future = evaluate(
            logic = false,
            logicAt = now + 1_000L,
            logicConnected = true
        )

        assertEquals(SignalStatus.UNKNOWN, missing.status)
        assertEquals(SignalStatus.UNKNOWN, future.status)
    }

    @Test
    fun settingsTrueIsFallbackButFreshVehicleNonReverseCanClearItsStaleValue() {
        val reverse = evaluate(setting = true)
        val notConfirmed = evaluate(
            logic = true,
            logicAt = now - ReverseStatePolicy.MAX_SIGNAL_AGE_MS - 1L,
            logicConnected = true,
            setting = false
        )
        val freshCanWinsOverStaleSettingsTrue = evaluate(
            canGear = GearPosition.D,
            canAt = now - 100L,
            setting = true
        )

        assertEquals(true, reverse.value)
        assertEquals(null, notConfirmed.value)
        assertEquals(SignalStatus.UNKNOWN, notConfirmed.status)
        assertEquals(false, freshCanWinsOverStaleSettingsTrue.value)
        assertEquals("CAN1218", freshCanWinsOverStaleSettingsTrue.source)
    }

    @Test
    fun freshCanReverseSignalAlwaysSuppressesTheOverlay() {
        val state = evaluate(
            canGear = GearPosition.R,
            canAt = now
        )

        assertEquals(true, state.value)
        assertEquals(SignalStatus.LIVE, state.status)
    }
}
