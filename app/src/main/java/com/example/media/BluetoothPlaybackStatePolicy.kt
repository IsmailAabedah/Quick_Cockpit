package com.example.media

import android.media.session.PlaybackState

/**
 * Pure policy for resolving Bluetooth playback observations.
 *
 * AudioManager is a global signal, not a Bluetooth-specific one. Its caller must scope it to
 * an active Bluetooth Logic source and a connected Bluetooth device.
 */
internal object BluetoothPlaybackStatePolicy {
    enum class SignalSource {
        UNKNOWN,
        MEDIA_SESSION,
        VENDOR_BROADCAST,
        AUDIO_MANAGER,
        COMMAND_ASSUMED
    }

    data class SampleProgress(
        val lastSample: Boolean? = null,
        val consecutiveSamples: Int = 0,
        val resolvedValue: Boolean? = null
    )

    const val AUDIO_FALLBACK_STABLE_SAMPLES = 3
    const val AUDIO_FALLBACK_INTERVAL_MS = 750L
    const val AUTHORITATIVE_SIGNAL_GRACE_MS = 4_500L

    fun isBluetoothLogicSource(sourceId: Int): Boolean = sourceId == 3 || sourceId == 4099

    /**
     * Null means the session has not supplied a definitive state (for example STATE_NONE
     * or STATE_BUFFERING); it must not be mistaken for PAUSED.
     */
    fun mediaSessionPlaying(state: Int?): Boolean? = when (state) {
        PlaybackState.STATE_PLAYING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING -> true

        PlaybackState.STATE_PAUSED,
        PlaybackState.STATE_STOPPED,
        PlaybackState.STATE_ERROR -> false

        else -> null
    }

    /**
     * Read only Boolean extras already consumed by the factory-broadcast path.
     * An explicit false is authoritative; malformed/missing values remain unknown.
     */
    fun broadcastPlaying(playing: Any?, isPlaying: Any?): Boolean? =
        (playing as? Boolean) ?: (isPlaying as? Boolean)

    fun advanceStableSample(
        previous: SampleProgress,
        sample: Boolean,
        requiredSamples: Int = AUDIO_FALLBACK_STABLE_SAMPLES
    ): SampleProgress {
        val count = if (previous.lastSample == sample) {
            previous.consecutiveSamples + 1
        } else {
            1
        }
        val stable = if (count >= requiredSamples.coerceAtLeast(1)) sample else null
        return SampleProgress(
            lastSample = sample,
            consecutiveSamples = count,
            resolvedValue = stable
        )
    }

    fun isAuthoritativeStoppedObservation(
        source: SignalSource,
        playbackStateKnown: Boolean,
        playbackStateAssumed: Boolean,
        isPlaying: Boolean,
        observationAgeMs: Long,
        maxAgeMs: Long = AUTHORITATIVE_SIGNAL_GRACE_MS
    ): Boolean {
        val authoritativeSource = source == SignalSource.MEDIA_SESSION ||
            source == SignalSource.VENDOR_BROADCAST
        return authoritativeSource && playbackStateKnown && !playbackStateAssumed &&
            !isPlaying && observationAgeMs in 0L..maxAgeMs
    }

    fun isFreshAuthoritativeStoppedObservation(
        source: SignalSource,
        playbackStateKnown: Boolean,
        playbackStateAssumed: Boolean,
        isPlaying: Boolean,
        observationAgeMs: Long,
        observationRevision: Long,
        revisionBeforePause: Long,
        maxAgeMs: Long = AUTHORITATIVE_SIGNAL_GRACE_MS
    ): Boolean = observationRevision > revisionBeforePause &&
        isAuthoritativeStoppedObservation(
            source = source,
            playbackStateKnown = playbackStateKnown,
            playbackStateAssumed = playbackStateAssumed,
            isPlaying = isPlaying,
            observationAgeMs = observationAgeMs,
            maxAgeMs = maxAgeMs
        )

    fun canUseAudioManagerFallback(
        source: SignalSource,
        lastSignalAtElapsedMs: Long,
        nowElapsedMs: Long,
        graceMs: Long = AUTHORITATIVE_SIGNAL_GRACE_MS
    ): Boolean = when (source) {
        SignalSource.UNKNOWN,
        SignalSource.AUDIO_MANAGER -> true

        SignalSource.MEDIA_SESSION,
        SignalSource.VENDOR_BROADCAST,
        SignalSource.COMMAND_ASSUMED ->
            lastSignalAtElapsedMs <= 0L ||
                nowElapsedMs - lastSignalAtElapsedMs >= graceMs
    }
}
