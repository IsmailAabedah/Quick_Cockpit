package com.example.media

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class BluetoothPlaybackStatePolicyTest {

    @Test
    fun mediaSessionTransitionsDistinguishPlayingPausedAndStopped() {
        assertEquals(true, BluetoothPlaybackStatePolicy.mediaSessionPlaying(PlaybackState.STATE_PLAYING))
        assertEquals(true, BluetoothPlaybackStatePolicy.mediaSessionPlaying(PlaybackState.STATE_FAST_FORWARDING))
        assertEquals(true, BluetoothPlaybackStatePolicy.mediaSessionPlaying(PlaybackState.STATE_REWINDING))
        assertEquals(false, BluetoothPlaybackStatePolicy.mediaSessionPlaying(PlaybackState.STATE_PAUSED))
        assertEquals(false, BluetoothPlaybackStatePolicy.mediaSessionPlaying(PlaybackState.STATE_STOPPED))
        assertEquals(false, BluetoothPlaybackStatePolicy.mediaSessionPlaying(PlaybackState.STATE_ERROR))
        assertNull(BluetoothPlaybackStatePolicy.mediaSessionPlaying(PlaybackState.STATE_NONE))
        assertNull(BluetoothPlaybackStatePolicy.mediaSessionPlaying(PlaybackState.STATE_BUFFERING))
        assertNull(BluetoothPlaybackStatePolicy.mediaSessionPlaying(null))
    }

    @Test
    fun broadcastParserPreservesExplicitFalseAndRejectsMalformedValues() {
        assertEquals(true, BluetoothPlaybackStatePolicy.broadcastPlaying(true, null))
        assertEquals(false, BluetoothPlaybackStatePolicy.broadcastPlaying(false, true))
        assertEquals(true, BluetoothPlaybackStatePolicy.broadcastPlaying(null, true))
        assertNull(BluetoothPlaybackStatePolicy.broadcastPlaying("false", 1))
        assertNull(BluetoothPlaybackStatePolicy.broadcastPlaying(null, null))
    }

    @Test
    fun audioFallbackRequiresThreeConsecutiveMatchingSamples() {
        var samples = BluetoothPlaybackStatePolicy.SampleProgress()
        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, false)
        assertNull(samples.resolvedValue)
        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, false)
        assertNull(samples.resolvedValue)
        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, false)
        assertEquals(false, samples.resolvedValue)

        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, true)
        assertNull(samples.resolvedValue)
        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, true)
        assertNull(samples.resolvedValue)
        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, true)
        assertEquals(true, samples.resolvedValue)
    }

    @Test
    fun changingAudioSamplesRestartsTheStabilityWindow() {
        var samples = BluetoothPlaybackStatePolicy.SampleProgress()
        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, true)
        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, true)
        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, false)
        assertEquals(1, samples.consecutiveSamples)
        assertNull(samples.resolvedValue)
        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, false)
        samples = BluetoothPlaybackStatePolicy.advanceStableSample(samples, false)
        assertEquals(false, samples.resolvedValue)
    }

    @Test
    fun fallbackWaitsForAuthoritativeSignalsToAgeOut() {
        val now = 20_000L
        assertFalse(BluetoothPlaybackStatePolicy.canUseAudioManagerFallback(
            BluetoothPlaybackStatePolicy.SignalSource.MEDIA_SESSION, 18_000L, now
        ))
        assertFalse(BluetoothPlaybackStatePolicy.canUseAudioManagerFallback(
            BluetoothPlaybackStatePolicy.SignalSource.VENDOR_BROADCAST, 18_000L, now
        ))
        assertFalse(BluetoothPlaybackStatePolicy.canUseAudioManagerFallback(
            BluetoothPlaybackStatePolicy.SignalSource.COMMAND_ASSUMED, 18_000L, now
        ))
        assertTrue(BluetoothPlaybackStatePolicy.canUseAudioManagerFallback(
            BluetoothPlaybackStatePolicy.SignalSource.MEDIA_SESSION, 15_000L, now
        ))
        assertTrue(BluetoothPlaybackStatePolicy.canUseAudioManagerFallback(
            BluetoothPlaybackStatePolicy.SignalSource.UNKNOWN, 0L, now
        ))
        assertTrue(BluetoothPlaybackStatePolicy.canUseAudioManagerFallback(
            BluetoothPlaybackStatePolicy.SignalSource.AUDIO_MANAGER, now, now
        ))
    }

    @Test
    fun fallbackSourceIsScopedToKnownBluetoothLogicIds() {
        assertTrue(BluetoothPlaybackStatePolicy.isBluetoothLogicSource(3))
        assertTrue(BluetoothPlaybackStatePolicy.isBluetoothLogicSource(4099))
        assertFalse(BluetoothPlaybackStatePolicy.isBluetoothLogicSource(1))
        assertFalse(BluetoothPlaybackStatePolicy.isBluetoothLogicSource(0))
        assertFalse(BluetoothPlaybackStatePolicy.isBluetoothLogicSource(15))
    }
}
