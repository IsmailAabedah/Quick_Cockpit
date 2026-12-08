package com.example.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightsExitReminderPolicyTest {

    private fun input(
        now: Long,
        power: Int = 2,
        powerAt: Long = now,
        lightsOn: Boolean? = null,
        lightsAt: Long = 0L,
        driverDoorOpen: Boolean? = null,
        actuatorLocked: Boolean? = null,
        doorsAt: Long = 0L,
        enabled: Boolean = true,
        realVehicle: Boolean = true
    ) = LightsExitReminderInput(
        nowMs = now,
        enabled = enabled,
        realVehicle = realVehicle,
        powerDistributionStatus = power,
        powerFrameUpdatedAtMs = powerAt,
        exteriorLightsOn = lightsOn,
        lightsFrameUpdatedAtMs = lightsAt,
        driverDoorOpen = driverDoorOpen,
        actuatorLocked = actuatorLocked,
        doorsFrameUpdatedAtMs = doorsAt
    )

    private fun startWithLightsOn(policy: LightsExitReminderPolicy) {
        policy.update(input(now = 1_000L, power = 2, lightsOn = true, lightsAt = 1_000L))
    }

    @Test
    fun sameOffPowerFrameDoesNotCompleteShutdownDebounce() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)

        assertEquals(
            LightsExitReminderLevel.HIDDEN,
            policy.update(input(now = 2_000L, power = 0, lightsOn = false, lightsAt = 2_000L)).level
        )
        assertEquals(
            LightsExitReminderLevel.HIDDEN,
            policy.update(input(now = 3_900L, power = 0, powerAt = 2_000L, lightsOn = false, lightsAt = 2_000L)).level
        )
    }

    @Test
    fun stalePowerFrameCannotCompleteShutdownDebounce() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)

        policy.update(input(now = 2_000L, power = 0, powerAt = 2_000L, lightsOn = true, lightsAt = 1_000L))
        val afterStaleGap = policy.update(
            input(now = 8_000L, power = 0, powerAt = 2_000L, lightsOn = true, lightsAt = 1_000L)
        )
        assertEquals(LightsExitReminderLevel.HIDDEN, afterStaleGap.level)

        val freshFirstOffSample = policy.update(
            input(now = 10_000L, power = 0, powerAt = 10_000L, lightsOn = true, lightsAt = 1_000L)
        )
        assertEquals(LightsExitReminderLevel.HIDDEN, freshFirstOffSample.level)

        val freshSecondOffSample = policy.update(
            input(now = 12_000L, power = 0, powerAt = 12_000L, lightsOn = true, lightsAt = 1_000L)
        )
        assertEquals(LightsExitReminderLevel.VERIFY, freshSecondOffSample.level)
    }

    @Test
    fun oneOffFrameCannotConfirmShutdownEvenAfterTwoSecondsWithoutASecondSample() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)

        policy.update(input(now = 2_000L, power = 0, powerAt = 2_000L, lightsOn = true, lightsAt = 1_000L))
        val unchanged = policy.update(
            input(now = 4_000L, power = 0, powerAt = 2_000L, lightsOn = true, lightsAt = 1_000L)
        )
        assertEquals(LightsExitReminderLevel.HIDDEN, unchanged.level)

        val secondDistinctFrame = policy.update(
            input(now = 4_100L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 4_000L)
        )
        assertEquals(LightsExitReminderLevel.CONFIRMED, secondDistinctFrame.level)
    }

    @Test
    fun recentPreShutdownLampReadingProducesCautiousVerifyMessage() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)
        policy.update(input(now = 2_000L, power = 0, lightsOn = true, lightsAt = 1_000L))

        val state = policy.update(
            input(now = 4_000L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 1_000L)
        )

        assertEquals(LightsExitReminderLevel.VERIFY, state.level)
        assertTrue(state.isVisible)
    }

    @Test
    fun freshPostShutdownExteriorLampReadingProducesConfirmedReminder() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)
        policy.update(input(now = 2_000L, power = 0, lightsOn = true, lightsAt = 1_000L))

        val state = policy.update(
            input(now = 4_000L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 4_000L)
        )

        assertEquals(LightsExitReminderLevel.CONFIRMED, state.level)
    }

    @Test
    fun staleLampReadingOlderThanFifteenSecondsCannotTriggerReminder() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)
        policy.update(input(now = 20_000L, power = 0, powerAt = 20_000L, lightsOn = true, lightsAt = 1_000L))

        val state = policy.update(
            input(now = 22_000L, power = 0, powerAt = 22_000L, lightsOn = true, lightsAt = 1_000L)
        )

        assertEquals(LightsExitReminderLevel.HIDDEN, state.level)
    }

    @Test
    fun freshAllOffFramesClearReminderOnlyAfterTwoDistinctSamples() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)
        policy.update(input(now = 2_000L, power = 0, lightsOn = true, lightsAt = 1_000L))
        assertEquals(
            LightsExitReminderLevel.CONFIRMED,
            policy.update(input(now = 4_000L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 4_000L)).level
        )

        assertEquals(
            LightsExitReminderLevel.CONFIRMED,
            policy.update(input(now = 6_000L, power = 0, powerAt = 6_000L, lightsOn = false, lightsAt = 6_000L)).level
        )
        val cleared = policy.update(
            input(now = 8_000L, power = 0, powerAt = 8_000L, lightsOn = false, lightsAt = 8_000L)
        )
        assertEquals(LightsExitReminderLevel.HIDDEN, cleared.level)
    }

    @Test
    fun lampsTurningOffAndThenOnAgainCanRaiseReminderDuringSameShutdown() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)
        policy.update(input(now = 2_000L, power = 0, lightsOn = true, lightsAt = 1_000L))
        policy.update(input(now = 4_000L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 4_000L))

        policy.update(input(now = 6_000L, power = 0, powerAt = 6_000L, lightsOn = false, lightsAt = 6_000L))
        assertEquals(
            LightsExitReminderLevel.HIDDEN,
            policy.update(input(now = 8_000L, power = 0, powerAt = 8_000L, lightsOn = false, lightsAt = 8_000L)).level
        )

        assertEquals(
            LightsExitReminderLevel.CONFIRMED,
            policy.update(input(now = 10_000L, power = 0, powerAt = 8_000L, lightsOn = true, lightsAt = 10_000L)).level
        )
    }

    @Test
    fun doorLockClearsReminderOnlyAfterDriverDoorWasOpened() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)
        policy.update(input(now = 2_000L, power = 0, lightsOn = true, lightsAt = 1_000L))
        policy.update(input(now = 4_000L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 4_000L))

        val afterDoorOpen = policy.update(
            input(now = 6_000L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 4_000L,
                driverDoorOpen = true, actuatorLocked = false, doorsAt = 6_000L)
        )
        assertTrue(afterDoorOpen.driverDoorOpened)
        assertTrue(afterDoorOpen.isVisible)

        policy.update(
            input(now = 8_000L, power = 0, powerAt = 6_000L, lightsOn = true, lightsAt = 4_000L,
                driverDoorOpen = false, actuatorLocked = true, doorsAt = 8_000L)
        )
        val locked = policy.update(
            input(now = 10_000L, power = 0, powerAt = 8_000L, lightsOn = true, lightsAt = 4_000L,
                driverDoorOpen = false, actuatorLocked = true, doorsAt = 10_000L)
        )
        assertEquals(LightsExitReminderLevel.HIDDEN, locked.level)
    }

    @Test
    fun previouslyLockedCarDoesNotDismissBeforeDriverDoorOpens() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)
        policy.update(input(now = 2_000L, power = 0, lightsOn = true, lightsAt = 1_000L))
        policy.update(input(now = 4_000L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 4_000L))

        policy.update(
            input(now = 6_000L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 4_000L,
                driverDoorOpen = false, actuatorLocked = true, doorsAt = 6_000L)
        )
        val stillVisible = policy.update(
            input(now = 8_000L, power = 0, powerAt = 6_000L, lightsOn = true, lightsAt = 4_000L,
                driverDoorOpen = false, actuatorLocked = true, doorsAt = 8_000L)
        )
        assertEquals(LightsExitReminderLevel.CONFIRMED, stillVisible.level)
    }

    @Test
    fun returningToAccessoryClearsReminder() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)
        policy.update(input(now = 2_000L, power = 0, lightsOn = true, lightsAt = 1_000L))
        policy.update(input(now = 4_000L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 4_000L))

        val cleared = policy.update(
            input(now = 6_000L, power = 1, powerAt = 6_000L, lightsOn = true, lightsAt = 6_000L)
        )

        assertEquals(LightsExitReminderLevel.HIDDEN, cleared.level)
    }

    @Test
    fun simulatedVehicleAndDisabledSettingNeverShowReminder() {
        val policy = LightsExitReminderPolicy()
        startWithLightsOn(policy)

        assertFalse(
            policy.update(
                input(now = 2_000L, power = 0, lightsOn = true, lightsAt = 1_000L, realVehicle = false)
            ).isVisible
        )
        assertFalse(
            policy.update(
                input(now = 4_000L, power = 0, powerAt = 4_000L, lightsOn = true, lightsAt = 4_000L,
                    enabled = false)
            ).isVisible
        )
    }
}
