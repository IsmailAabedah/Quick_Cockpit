package com.example.service

/**
 * Shutdown-only exterior-light reminder policy.
 *
 * The policy deliberately reads raw, timestamped CAN frames supplied by the caller. It does not
 * use Logic/BCM fallbacks, DRL, or stale values as proof that a lamp is still on.
 */
internal enum class LightsExitReminderLevel {
    HIDDEN,
    VERIFY,
    CONFIRMED
}

internal data class LightsExitReminderState(
    val level: LightsExitReminderLevel = LightsExitReminderLevel.HIDDEN,
    val driverDoorOpened: Boolean = false
) {
    val isVisible: Boolean
        get() = level != LightsExitReminderLevel.HIDDEN
}

internal data class LightsExitReminderInput(
    val nowMs: Long,
    val enabled: Boolean,
    val realVehicle: Boolean,
    val powerDistributionStatus: Int?,
    val powerFrameUpdatedAtMs: Long,
    val exteriorLightsOn: Boolean?,
    val lightsFrameUpdatedAtMs: Long,
    val driverDoorOpen: Boolean?,
    val actuatorLocked: Boolean?,
    val doorsFrameUpdatedAtMs: Long
)

internal class LightsExitReminderPolicy(
    private val liveDataMaxAgeMs: Long = 5_000L,
    private val recentLightsMaxAgeMs: Long = 15_000L,
    private val shutdownDebounceMs: Long = 2_000L,
    private val confirmationSamplesMs: Long = 1_500L,
    private val maxConsecutiveSampleGapMs: Long = 5_000L
) {
    private var hasSeenActivePower = false
    private var lastPowerFrameAtMs = 0L
    private var offCandidateSinceMs: Long? = null
    private var offCandidateFrameAtMs = 0L
    private var confirmedPowerOff = false
    private var dismissedForThisShutdown = false

    private var lastLightsFrameAtMs = 0L
    private var lastKnownLightsOn: Boolean? = null
    private var lastKnownLightsAtMs = 0L
    private var reminderLevel = LightsExitReminderLevel.HIDDEN
    private var driverDoorOpened = false

    private var offLightsFirstAtMs = 0L
    private var offLightsLastAtMs = 0L
    private var offLightsSampleCount = 0

    private var lastDoorFrameAtMs = 0L
    private var lockFirstAtMs = 0L
    private var lockLastAtMs = 0L
    private var lockSampleCount = 0

    fun update(input: LightsExitReminderInput): LightsExitReminderState {
        if (!input.enabled || !input.realVehicle) {
            reset()
            return currentState()
        }

        val powerFresh = isFresh(input.powerFrameUpdatedAtMs, input.nowMs) &&
            input.powerDistributionStatus != null
        if (powerFresh) {
            val rawPower = input.powerDistributionStatus!!
            if (input.powerFrameUpdatedAtMs > lastPowerFrameAtMs) {
                lastPowerFrameAtMs = input.powerFrameUpdatedAtMs
                when (rawPower) {
                    1, 2, 3 -> {
                        if (!hasSeenActivePower || confirmedPowerOff || offCandidateSinceMs != null) {
                            resetForNewIgnition()
                        }
                        hasSeenActivePower = true
                    }
                    0 -> {
                        if (hasSeenActivePower && !confirmedPowerOff) {
                            val candidateAt = offCandidateSinceMs
                            if (candidateAt == null) {
                                // First distinct, fresh OFF frame starts the shutdown window.
                                offCandidateSinceMs = input.powerFrameUpdatedAtMs
                                offCandidateFrameAtMs = input.powerFrameUpdatedAtMs
                            } else if (
                                input.powerFrameUpdatedAtMs > candidateAt &&
                                input.powerFrameUpdatedAtMs - candidateAt >= shutdownDebounceMs
                            ) {
                                // Require a second distinct OFF frame after the full debounce.
                                confirmedPowerOff = true
                            }
                        }
                    }
                    else -> {
                        if (!confirmedPowerOff) {
                            offCandidateSinceMs = null
                            offCandidateFrameAtMs = 0L
                        }
                    }
                }
            }

            if (rawPower != 0 && rawPower in 1..3) {
                hasSeenActivePower = true
            }
        } else if (!confirmedPowerOff) {
            // A stale or missing power frame cannot finish a shutdown debounce.
            offCandidateSinceMs = null
            offCandidateFrameAtMs = 0L
        }

        val lightsFresh = input.exteriorLightsOn != null &&
            isFresh(input.lightsFrameUpdatedAtMs, input.nowMs)
        if (lightsFresh && input.lightsFrameUpdatedAtMs > lastLightsFrameAtMs) {
            lastLightsFrameAtMs = input.lightsFrameUpdatedAtMs
            lastKnownLightsOn = input.exteriorLightsOn
            lastKnownLightsAtMs = input.lightsFrameUpdatedAtMs

            if (confirmedPowerOff && !dismissedForThisShutdown &&
                input.lightsFrameUpdatedAtMs >= offCandidateFrameAtMs
            ) {
                if (input.exteriorLightsOn == true) {
                    reminderLevel = LightsExitReminderLevel.CONFIRMED
                    resetOffLightsSamples()
                } else if (reminderLevel != LightsExitReminderLevel.HIDDEN) {
                    recordFreshAllOffFrame(input.lightsFrameUpdatedAtMs)
                }
            }
        }

        if (confirmedPowerOff && !dismissedForThisShutdown &&
            reminderLevel == LightsExitReminderLevel.HIDDEN &&
            lastKnownLightsOn == true &&
            lastKnownLightsAtMs > 0L &&
            input.nowMs >= lastKnownLightsAtMs &&
            input.nowMs - lastKnownLightsAtMs <= recentLightsMaxAgeMs
        ) {
            reminderLevel = if (lastKnownLightsAtMs >= offCandidateFrameAtMs) {
                LightsExitReminderLevel.CONFIRMED
            } else {
                LightsExitReminderLevel.VERIFY
            }
        }

        val doorsFresh = isFresh(input.doorsFrameUpdatedAtMs, input.nowMs)
        if (confirmedPowerOff && !dismissedForThisShutdown && doorsFresh &&
            input.driverDoorOpen != null && input.actuatorLocked != null &&
            input.doorsFrameUpdatedAtMs > lastDoorFrameAtMs
        ) {
            lastDoorFrameAtMs = input.doorsFrameUpdatedAtMs
            if (input.driverDoorOpen) {
                driverDoorOpened = true
            }

            if (driverDoorOpened && reminderLevel != LightsExitReminderLevel.HIDDEN) {
                if (input.actuatorLocked) {
                    recordLockedFrame(input.doorsFrameUpdatedAtMs)
                } else {
                    resetLockSamples()
                }
            }
        }

        return currentState()
    }

    private fun recordFreshAllOffFrame(timestampMs: Long) {
        if (offLightsLastAtMs == 0L ||
            timestampMs <= offLightsLastAtMs ||
            timestampMs - offLightsLastAtMs > maxConsecutiveSampleGapMs
        ) {
            offLightsFirstAtMs = timestampMs
            offLightsSampleCount = 1
        } else {
            offLightsSampleCount++
        }
        offLightsLastAtMs = timestampMs

        if (offLightsSampleCount >= 2 &&
            timestampMs - offLightsFirstAtMs >= confirmationSamplesMs
        ) {
            clearBecauseLampsAreOff()
        }
    }

    private fun recordLockedFrame(timestampMs: Long) {
        if (lockLastAtMs == 0L ||
            timestampMs <= lockLastAtMs ||
            timestampMs - lockLastAtMs > maxConsecutiveSampleGapMs
        ) {
            lockFirstAtMs = timestampMs
            lockSampleCount = 1
        } else {
            lockSampleCount++
        }
        lockLastAtMs = timestampMs

        if (lockSampleCount >= 2 &&
            timestampMs - lockFirstAtMs >= confirmationSamplesMs
        ) {
            dismissForThisShutdown()
        }
    }

    private fun clearBecauseLampsAreOff() {
        reminderLevel = LightsExitReminderLevel.HIDDEN
        driverDoorOpened = false
        resetOffLightsSamples()
        resetLockSamples()
    }

    private fun dismissForThisShutdown() {
        dismissedForThisShutdown = true
        reminderLevel = LightsExitReminderLevel.HIDDEN
        driverDoorOpened = false
        resetOffLightsSamples()
        resetLockSamples()
    }

    private fun resetForNewIgnition() {
        offCandidateSinceMs = null
        offCandidateFrameAtMs = 0L
        confirmedPowerOff = false
        dismissedForThisShutdown = false
        lastKnownLightsOn = null
        lastKnownLightsAtMs = 0L
        lastLightsFrameAtMs = 0L
        reminderLevel = LightsExitReminderLevel.HIDDEN
        driverDoorOpened = false
        lastDoorFrameAtMs = 0L
        resetOffLightsSamples()
        resetLockSamples()
    }

    private fun resetOffLightsSamples() {
        offLightsFirstAtMs = 0L
        offLightsLastAtMs = 0L
        offLightsSampleCount = 0
    }

    private fun resetLockSamples() {
        lockFirstAtMs = 0L
        lockLastAtMs = 0L
        lockSampleCount = 0
    }

    private fun isFresh(timestampMs: Long, nowMs: Long): Boolean =
        timestampMs > 0L && nowMs >= timestampMs && nowMs - timestampMs <= liveDataMaxAgeMs

    private fun currentState() = LightsExitReminderState(
        level = reminderLevel,
        driverDoorOpened = driverDoorOpened
    )

    private fun reset() {
        hasSeenActivePower = false
        lastPowerFrameAtMs = 0L
        offCandidateSinceMs = null
        offCandidateFrameAtMs = 0L
        confirmedPowerOff = false
        dismissedForThisShutdown = false
        lastLightsFrameAtMs = 0L
        lastKnownLightsOn = null
        lastKnownLightsAtMs = 0L
        reminderLevel = LightsExitReminderLevel.HIDDEN
        driverDoorOpened = false
        lastDoorFrameAtMs = 0L
        resetOffLightsSamples()
        resetLockSamples()
    }
}
