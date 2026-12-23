package com.example.alerts

import com.example.model.AlertSeverity
import com.example.model.AlertVoicePersona
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AlertAudioQueueTest {

    private class FakeAudioOutput : AlertAudioOutput {
        val played = mutableListOf<ArabicAudioClip>()
        var busy = false

        override fun playAlertClip(
            clip: ArabicAudioClip,
            volumePercent: Int,
            speechRate: Float,
            voicePersona: AlertVoicePersona
        ) {
            played += clip
            busy = true
        }

        override fun isPlaybackActive(): Boolean = busy
    }

    private fun candidate(
        key: String,
        signature: String = key,
        severity: AlertSeverity = AlertSeverity.WARNING,
        clip: ArabicAudioClip,
        repeatCooldownMs: Long = 0L,
        coalesceDelayMs: Long = 0L
    ) = AlertAudioCandidate(
        key = key,
        signature = signature,
        severity = severity,
        clip = clip,
        volumePercent = 85,
        speechRate = 1.08f,
        voicePersona = AlertVoicePersona.NEURAL_FEMALE,
        repeatCooldownMs = repeatCooldownMs,
        coalesceDelayMs = coalesceDelayMs
    )

    @Test
    fun criticalAlertsMoveAheadOfPendingWarningsWithoutInterruptingCurrentClip() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val audio = FakeAudioOutput()
        try {
            val queue = AlertAudioQueue(audio, scope)
            val door = candidate("door", clip = ArabicAudioClip.DOOR_FL)
            val overspeed = candidate("overspeed", clip = ArabicAudioClip.OVERSPEED)
            val transmission = candidate(
                "transmission",
                severity = AlertSeverity.CRITICAL,
                clip = ArabicAudioClip.TRANSMISSION_WARNING
            )

            queue.updateActive(listOf(door))
            assertEquals(listOf(ArabicAudioClip.DOOR_FL), audio.played)

            queue.updateActive(listOf(door, overspeed, transmission))
            assertEquals(1, audio.played.size)

            audio.busy = false
            delay(120)
            assertEquals(
                listOf(ArabicAudioClip.DOOR_FL, ArabicAudioClip.TRANSMISSION_WARNING),
                audio.played
            )

            audio.busy = false
            delay(120)
            assertEquals(
                listOf(
                    ArabicAudioClip.DOOR_FL,
                    ArabicAudioClip.TRANSMISSION_WARNING,
                    ArabicAudioClip.OVERSPEED
                ),
                audio.played
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun resolvedPendingAlertIsRemovedBeforePlayback() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val audio = FakeAudioOutput()
        try {
            val queue = AlertAudioQueue(audio, scope)
            val current = candidate("current", clip = ArabicAudioClip.DOOR_FL)
            val resolved = candidate("resolved", clip = ArabicAudioClip.DOOR_FR)

            queue.updateActive(listOf(current, resolved))
            assertEquals(listOf(ArabicAudioClip.DOOR_FL), audio.played)

            queue.updateActive(listOf(current))
            audio.busy = false
            delay(120)

            assertEquals(listOf(ArabicAudioClip.DOOR_FL), audio.played)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun changedDoorCombinationReplacesAnOlderPendingCombination() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val audio = FakeAudioOutput()
        try {
            val queue = AlertAudioQueue(audio, scope)
            val trunk = candidate("trunk", clip = ArabicAudioClip.TRUNK_OPEN)
            val firstCombination = candidate(
                key = "doors",
                signature = "fl_fr",
                clip = ArabicAudioClip.DOORS_FL_FR
            )
            val latestCombination = candidate(
                key = "doors",
                signature = "fl_rr",
                clip = ArabicAudioClip.DOORS_FL_RR
            )

            queue.updateActive(listOf(trunk))
            queue.updateActive(listOf(trunk, firstCombination))
            queue.updateActive(listOf(trunk, latestCombination))
            audio.busy = false
            delay(120)

            assertEquals(
                listOf(ArabicAudioClip.TRUNK_OPEN, ArabicAudioClip.DOORS_FL_RR),
                audio.played
            )
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun unchangedSnapshotDoesNotRepeatWarningAndCriticalRepeatsAfterCooldown() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val audio = FakeAudioOutput()
        var now = 10_000L
        try {
            val queue = AlertAudioQueue(audio, scope) { now }
            val critical = candidate(
                key = "transmission",
                severity = AlertSeverity.CRITICAL,
                clip = ArabicAudioClip.TRANSMISSION_WARNING,
                repeatCooldownMs = 5_000L
            )

            queue.updateActive(listOf(critical))
            assertEquals(1, audio.played.size)

            audio.busy = false
            delay(120)
            queue.updateActive(listOf(critical))
            assertEquals(1, audio.played.size)

            now += 5_000L
            queue.updateActive(listOf(critical))
            delay(120)
            assertEquals(2, audio.played.size)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun everyDoorCombinationSelectsItsDedicatedClip() {
        assertEquals(ArabicAudioClip.DOORS_FL_FR, ArabicAudioClip.forOpenDoors(listOf("fl", "fr")))
        assertEquals(ArabicAudioClip.DOORS_FL_RL, ArabicAudioClip.forOpenDoors(listOf("fl", "rl")))
        assertEquals(ArabicAudioClip.DOORS_FL_RR, ArabicAudioClip.forOpenDoors(listOf("fl", "rr")))
        assertEquals(ArabicAudioClip.DOORS_FR_RL, ArabicAudioClip.forOpenDoors(listOf("fr", "rl")))
        assertEquals(ArabicAudioClip.DOORS_FR_RR, ArabicAudioClip.forOpenDoors(listOf("fr", "rr")))
        assertEquals(ArabicAudioClip.DOORS_RL_RR, ArabicAudioClip.forOpenDoors(listOf("rl", "rr")))
        assertEquals(ArabicAudioClip.DOORS_FL_FR_RL, ArabicAudioClip.forOpenDoors(listOf("fl", "fr", "rl")))
        assertEquals(ArabicAudioClip.DOORS_FL_FR_RR, ArabicAudioClip.forOpenDoors(listOf("fl", "fr", "rr")))
        assertEquals(ArabicAudioClip.DOORS_FL_RL_RR, ArabicAudioClip.forOpenDoors(listOf("fl", "rl", "rr")))
        assertEquals(ArabicAudioClip.DOORS_FR_RL_RR, ArabicAudioClip.forOpenDoors(listOf("fr", "rl", "rr")))
        assertEquals(ArabicAudioClip.DOORS_ALL_FOUR, ArabicAudioClip.forOpenDoors(listOf("fl", "fr", "rl", "rr")))
        assertEquals(ArabicAudioClip.DOOR_FL, ArabicAudioClip.forOpenDoors(listOf("fl")))
    }

    @Test
    fun dedicatedTpmsAndTransmissionClipsAreSelected() {
        assertEquals(ArabicAudioClip.TPMS_HIGH_PRESSURE, ArabicAudioClip.forAlertType(com.example.model.AlertType.TPMS_HIGH_PRESSURE))
        assertEquals(ArabicAudioClip.TPMS_HIGH_TEMP, ArabicAudioClip.forAlertType(com.example.model.AlertType.TPMS_HIGH_TEMP))
        assertEquals(ArabicAudioClip.TPMS_LEAK, ArabicAudioClip.forAlertType(com.example.model.AlertType.TPMS_LEAK))
        assertEquals(ArabicAudioClip.TPMS_LOW_BATTERY, ArabicAudioClip.forAlertType(com.example.model.AlertType.TPMS_LOW_BATTERY))
        assertEquals(ArabicAudioClip.TRANSMISSION_WARNING, ArabicAudioClip.forAlertType(com.example.model.AlertType.TRANSMISSION_WARNING))
    }
    @Test
    fun rapidDoorChangesCoalesceToTheLatestCombinationBeforeSpeech() = runTest {
        val audio = FakeAudioOutput()
        val queue = AlertAudioQueue(audio, backgroundScope) { testScheduler.currentTime }
        val first = candidate(
            key = "doors",
            signature = "fl_fr",
            clip = ArabicAudioClip.DOORS_FL_FR,
            coalesceDelayMs = 300L
        )
        val latest = candidate(
            key = "doors",
            signature = "fl_rr",
            clip = ArabicAudioClip.DOORS_FL_RR,
            coalesceDelayMs = 300L
        )

        queue.updateActive(listOf(first))
        runCurrent()
        advanceTimeBy(100L)
        queue.updateActive(listOf(latest))
        runCurrent()
        advanceTimeBy(150L)
        assertEquals(emptyList<ArabicAudioClip>(), audio.played)

        advanceTimeBy(250L)
        runCurrent()
        assertEquals(listOf(ArabicAudioClip.DOORS_FL_RR), audio.played)
    }

    @Test
    fun changedCriticalSignatureDoesNotBypassTheSameConditionCooldown() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val audio = FakeAudioOutput()
        var now = 10_000L
        try {
            val queue = AlertAudioQueue(audio, scope) { now }
            val ordinaryBelt = candidate(
                key = "seatbelt",
                signature = "ordinary",
                severity = AlertSeverity.WARNING,
                clip = ArabicAudioClip.DRIVER_SEATBELT,
                repeatCooldownMs = 15_000L
            )
            val criticalBelt = candidate(
                key = "seatbelt",
                signature = "critical",
                severity = AlertSeverity.CRITICAL,
                clip = ArabicAudioClip.DANGER_SEATBELT_MOVING,
                repeatCooldownMs = 15_000L
            )

            queue.updateActive(listOf(ordinaryBelt))
            assertEquals(listOf(ArabicAudioClip.DRIVER_SEATBELT), audio.played)
            audio.busy = false

            now += 3_000L
            queue.updateActive(listOf(criticalBelt))
            delay(120L)
            assertEquals(listOf(ArabicAudioClip.DRIVER_SEATBELT), audio.played)

            now += 13_000L
            queue.updateActive(listOf(criticalBelt))
            delay(120L)
            assertEquals(
                listOf(ArabicAudioClip.DRIVER_SEATBELT, ArabicAudioClip.DANGER_SEATBELT_MOVING),
                audio.played
            )
        } finally {
            scope.cancel()
        }
    }

}
