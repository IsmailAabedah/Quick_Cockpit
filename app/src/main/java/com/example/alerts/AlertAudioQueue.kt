package com.example.alerts

import com.example.model.AlertSeverity
import com.example.model.AlertVoicePersona
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class AlertAudioCandidate(
    val key: String,
    val signature: String,
    val severity: AlertSeverity,
    val clip: ArabicAudioClip,
    val volumePercent: Int,
    val speechRate: Float,
    val voicePersona: AlertVoicePersona,
    val repeatCooldownMs: Long = 0L,
    val coalesceDelayMs: Long = 0L
)

/**
 * Serializes spoken alerts, coalesces changing conditions, and drops queued alerts
 * as soon as their corresponding live condition disappears.
 *
 * All state updates are expected on the application's main scope.
 */
internal class AlertAudioQueue(
    private val audioOutput: AlertAudioOutput,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private data class Pending(
        val candidate: AlertAudioCandidate,
        val sequence: Long,
        val oneShot: Boolean,
        val readyAtMs: Long
    )

    private val activeSignatures = mutableMapOf<String, String>()
    private val lastPlayedSignatures = mutableMapOf<String, String>()
    private val lastPlayedAtMs = mutableMapOf<String, Long>()
    private val pending = linkedMapOf<String, Pending>()
    private val completedOneShots = mutableSetOf<String>()
    private var sequence = 0L
    private var worker: Job? = null
    private var currentEvaluationTimeMs: Long = clock()

    fun updateActive(candidates: List<AlertAudioCandidate>, nowMs: Long = clock()) {
        currentEvaluationTimeMs = nowMs
        val snapshot = candidates.associateBy { it.key }
        val removedKeys = activeSignatures.keys.filterNot(snapshot::containsKey)
        removedKeys.forEach { key ->
            activeSignatures.remove(key)
            lastPlayedSignatures.remove(key)
            lastPlayedAtMs.remove(key)
            pending[key]?.takeUnless { it.oneShot }?.let { pending.remove(key) }
        }

        candidates.forEach { candidate ->
            val previousSignature = activeSignatures.put(candidate.key, candidate.signature)
            val isNewState = previousSignature != candidate.signature
            val queued = pending[candidate.key]
            val lastSignature = lastPlayedSignatures[candidate.key]
            val lastPlayedAt = lastPlayedAtMs[candidate.key]
            val elapsedSinceLastPlay = lastPlayedAt?.let { currentEvaluationTimeMs - it }
            val withinRepeatCooldown = elapsedSinceLastPlay != null &&
                candidate.repeatCooldownMs > 0L &&
                elapsedSinceLastPlay < candidate.repeatCooldownMs
            val repeatDue = candidate.severity == AlertSeverity.CRITICAL &&
                elapsedSinceLastPlay != null &&
                candidate.repeatCooldownMs > 0L &&
                elapsedSinceLastPlay >= candidate.repeatCooldownMs

            val shouldQueue = when {
                isNewState -> !withinRepeatCooldown || repeatDue
                queued != null -> false
                else -> (lastSignature != candidate.signature || repeatDue) &&
                    (!withinRepeatCooldown || repeatDue)
            }
            if (shouldQueue) {
                pending[candidate.key] = Pending(
                    candidate,
                    ++sequence,
                    oneShot = false,
                    readyAtMs = clock() + candidate.coalesceDelayMs
                )
            }
        }

        discardStalePending()
        pump()
    }

    fun enqueueOneShot(candidate: AlertAudioCandidate) {
        if (candidate.key in completedOneShots || candidate.key in pending) return
        pending[candidate.key] = Pending(candidate, ++sequence, oneShot = true, readyAtMs = clock())
        pump()
    }

    private fun discardStalePending() {
        val staleKeys = pending.values
            .filter { !it.oneShot && activeSignatures[it.candidate.key] != it.candidate.signature }
            .map { it.candidate.key }
        staleKeys.forEach(pending::remove)
    }

    private fun nextPending(): Pending? {
        discardStalePending()
        return pending.values
            .filter { it.readyAtMs <= clock() }
            .minWithOrNull(
                compareBy<Pending> { it.candidate.severity.ordinal }.thenBy { it.sequence }
            )
    }

    private fun pump() {
        if (worker?.isActive == true) return
        worker = scope.launch {
            try {
                while (true) {
                    val next = nextPending()
                    if (next == null) {
                        val nextReadyAt = pending.values.minOfOrNull { it.readyAtMs } ?: break
                        val waitMs = (nextReadyAt - clock()).coerceAtLeast(1L).coerceAtMost(POLL_INTERVAL_MS)
                        delay(waitMs)
                        continue
                    }
                    if (audioOutput.isPlaybackActive()) {
                        delay(POLL_INTERVAL_MS)
                        continue
                    }

                    pending.remove(next.candidate.key)
                    if (!next.oneShot &&
                        activeSignatures[next.candidate.key] != next.candidate.signature
                    ) {
                        continue
                    }

                    if (next.oneShot) {
                        completedOneShots.add(next.candidate.key)
                    } else {
                        lastPlayedSignatures[next.candidate.key] = next.candidate.signature
                        lastPlayedAtMs[next.candidate.key] = currentEvaluationTimeMs
                    }

                    try {
                        audioOutput.playAlertClip(
                            clip = next.candidate.clip,
                            volumePercent = next.candidate.volumePercent,
                            speechRate = next.candidate.speechRate,
                            voicePersona = next.candidate.voicePersona
                        )
                    } catch (_: Throwable) {
                        // A failed clip must not block the remaining alert queue.
                    }

                    while (audioOutput.isPlaybackActive()) {
                        delay(POLL_INTERVAL_MS)
                    }
                }
            } finally {
                worker = null
                if (pending.isNotEmpty()) pump()
            }
        }
    }

    private companion object {
        const val POLL_INTERVAL_MS = 80L
    }
}
