package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayPauseButtonVisualPolicyTest {

    @Test
    fun bluetoothButtonRemainsNeutralWhenLocallyAssumedPlaying() {
        assertEquals(
            PlayPauseButtonVisual.NEUTRAL,
            resolvePlayPauseButtonVisual(isPlaying = true, neutralForSource = true)
        )
    }

    @Test
    fun bluetoothButtonRemainsNeutralWhenLocallyAssumedPaused() {
        assertEquals(
            PlayPauseButtonVisual.NEUTRAL,
            resolvePlayPauseButtonVisual(isPlaying = false, neutralForSource = true)
        )
    }

    @Test
    fun otherMediaSourcesKeepStateDependentIcons() {
        assertEquals(
            PlayPauseButtonVisual.PAUSE,
            resolvePlayPauseButtonVisual(isPlaying = true, neutralForSource = false)
        )
        assertEquals(
            PlayPauseButtonVisual.PLAY,
            resolvePlayPauseButtonVisual(isPlaying = false, neutralForSource = false)
        )
    }
}
