package com.example.service

import android.content.ComponentName
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class FloatingReturnGestureTest {

    @Test
    fun quickTapCompletesAsBackTapOnly() {
        val tracker = FloatingReturnGestureTracker(touchSlopPx = 8f)

        tracker.begin(100f, 100f)
        assertFalse(tracker.move(104f, 103f))

        assertEquals(FloatingReturnGestureOutcome.TAP, tracker.finish())
    }

    @Test
    fun longPressIsRecognizedOnceAndCannotAlsoCompleteAsTap() {
        val tracker = FloatingReturnGestureTracker(touchSlopPx = 8f)

        tracker.begin(100f, 100f)
        assertTrue(tracker.triggerLongPress())
        assertFalse(tracker.triggerLongPress())
        assertFalse(tracker.move(102f, 101f))

        assertEquals(FloatingReturnGestureOutcome.LONG_PRESS, tracker.finish())
    }

    @Test
    fun movementBeyondScaledTouchSlopIsDragAndCancelsLongPress() {
        val tracker = FloatingReturnGestureTracker(touchSlopPx = 8f)

        tracker.begin(100f, 100f)
        assertTrue(tracker.move(109f, 100f))
        assertFalse(tracker.triggerLongPress())

        assertEquals(FloatingReturnGestureOutcome.DRAG, tracker.finish())
    }

    @Test
    fun movementThresholdUsesRadialDistanceRatherThanOneAxisOnly() {
        val tracker = FloatingReturnGestureTracker(touchSlopPx = 8f)

        tracker.begin(0f, 0f)
        assertFalse(tracker.move(5f, 5f))
        assertTrue(tracker.move(6f, 6f))

        assertEquals(FloatingReturnGestureOutcome.DRAG, tracker.finish())
    }

    @Test
    fun cancelledGestureNeverTurnsIntoBackOrHomeAction() {
        val tracker = FloatingReturnGestureTracker(touchSlopPx = 8f)

        tracker.begin(100f, 100f)
        tracker.cancel()

        assertEquals(FloatingReturnGestureOutcome.NONE, tracker.finish())
    }

    @Test
    fun accessibilityEnabledCheckMatchesTheExactServiceComponent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingKey = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        val previousValue = Settings.Secure.getString(context.contentResolver, settingKey)
        val expected = ComponentName(context, CockpitAccessibilityService::class.java)
        val unrelated = ComponentName("com.example.other", "com.example.other.OtherService")

        try {
            Settings.Secure.putString(context.contentResolver, settingKey, null)
            assertFalse(CockpitAccessibilityService.isEnabled(context))

            Settings.Secure.putString(
                context.contentResolver,
                settingKey,
                unrelated.flattenToString()
            )
            assertFalse(CockpitAccessibilityService.isEnabled(context))

            Settings.Secure.putString(
                context.contentResolver,
                settingKey,
                listOf(unrelated.flattenToString(), expected.flattenToString()).joinToString(":")
            )
            assertTrue(CockpitAccessibilityService.isEnabled(context))
        } finally {
            Settings.Secure.putString(context.contentResolver, settingKey, previousValue)
        }
    }
}
