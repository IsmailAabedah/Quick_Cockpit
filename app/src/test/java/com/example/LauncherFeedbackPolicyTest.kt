package com.example

import com.example.ui.feedback.LauncherFeedbackKind
import com.example.ui.feedback.LauncherFeedbackPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LauncherFeedbackPolicyTest {

    @Test
    fun aBriefSuccessCannotReplaceAnActiveError() {
        assertFalse(
            LauncherFeedbackPolicy.shouldReplace(
                currentKind = LauncherFeedbackKind.ERROR,
                incomingKind = LauncherFeedbackKind.SUCCESS,
                currentAgeMs = 900L,
                currentDurationMs = 3_300L
            )
        )
    }

    @Test
    fun aHigherPriorityErrorCanReplaceAnActiveSuccess() {
        assertTrue(
            LauncherFeedbackPolicy.shouldReplace(
                currentKind = LauncherFeedbackKind.SUCCESS,
                incomingKind = LauncherFeedbackKind.ERROR,
                currentAgeMs = 500L,
                currentDurationMs = 2_100L
            )
        )
    }

    @Test
    fun anyNewMessageCanReplaceAnExpiredMessage() {
        assertTrue(
            LauncherFeedbackPolicy.shouldReplace(
                currentKind = LauncherFeedbackKind.ERROR,
                incomingKind = LauncherFeedbackKind.INFO,
                currentAgeMs = 3_400L,
                currentDurationMs = 3_300L
            )
        )
    }
}
