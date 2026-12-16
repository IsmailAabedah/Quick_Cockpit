package com.example.ui.touch

import com.example.model.LauncherSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchFeedbackPolicyTest {

    @Test
    fun defaultsEnableSubtleTouchFeedback() {
        val settings = LauncherSettings()

        assertTrue(settings.touchFeedbackEnabled)
        assertEquals(35, settings.touchFeedbackVolumePercent)
    }

    @Test
    fun disabledOrMutedFeedbackNeverPlays() {
        assertFalse(shouldPlay(enabled = false, volume = 35))
        assertFalse(shouldPlay(enabled = true, volume = 0))
    }

    @Test
    fun safetyAndPriorityAudioStatesSuppressTouchSound() {
        assertFalse(shouldPlay(suppressed = true))
        assertFalse(shouldPlay(priorityAudio = true))
    }

    @Test
    fun rapidEventsAreThrottledButNormalClicksRemainAvailable() {
        assertFalse(
            TouchFeedbackPolicy.shouldPlay(
                enabled = true,
                volumePercent = 35,
                suppressedByUi = false,
                priorityAudioActive = false,
                nowMs = 1_059L,
                lastPlaybackAtMs = 1_000L
            )
        )
        assertTrue(
            TouchFeedbackPolicy.shouldPlay(
                enabled = true,
                volumePercent = 35,
                suppressedByUi = false,
                priorityAudioActive = false,
                nowMs = 1_060L,
                lastPlaybackAtMs = 1_000L
            )
        )
    }

    private fun shouldPlay(
        enabled: Boolean = true,
        volume: Int = 35,
        suppressed: Boolean = false,
        priorityAudio: Boolean = false
    ): Boolean = TouchFeedbackPolicy.shouldPlay(
        enabled = enabled,
        volumePercent = volume,
        suppressedByUi = suppressed,
        priorityAudioActive = priorityAudio,
        nowMs = 10_000L,
        lastPlaybackAtMs = 0L
    )
}
