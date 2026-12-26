package com.example.service

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class FloatingReturnGestureTest {

    @Test
    fun unknownReverseStateKeepsTheOverlayHiddenAndCannotClearAConfirmedReverse() {
        FloatingReturnController.reset()
        FloatingReturnController.update(
            enabled = true,
            inReverse = false,
            reverseStateKnown = false,
            inActiveCall = false
        )
        FloatingReturnController.reportLauncherLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600L, TimeUnit.MILLISECONDS)
        assertFalse(FloatingReturnController.state.value.shouldBeVisible)

        FloatingReturnController.update(inReverse = true, reverseStateKnown = true)
        FloatingReturnController.update(inReverse = false, reverseStateKnown = false)
        assertTrue(FloatingReturnController.state.value.inReverse)
        assertFalse(FloatingReturnController.state.value.shouldBeVisible)

        FloatingReturnController.update(inReverse = false, reverseStateKnown = true)
        assertTrue(FloatingReturnController.state.value.reverseExitGraceActive)
        assertFalse(FloatingReturnController.state.value.shouldBeVisible)
        FloatingReturnController.reset()
    }

    @Test
    fun quickTapCompletesAsBackTapOnly() {
        val tracker = FloatingReturnGestureTracker(touchSlopPx = 8f)

        tracker.begin(100f, 100f)
        assertFalse(tracker.move(104f, 103f))

        assertEquals(FloatingReturnGestureOutcome.TAP, tracker.finish())
    }

    @Test
    fun tapOutcomeDispatchesBackClickExactlyOnce() {
        var backClicks = 0
        var dragActions = 0

        dispatchFloatingReturnGestureOutcome(
            outcome = FloatingReturnGestureOutcome.TAP,
            onTap = { backClicks++ },
            onDrag = { dragActions++ }
        )

        assertEquals(1, backClicks)
        assertEquals(0, dragActions)
    }

    @Test
    fun longPressAndDragOutcomesNeverDispatchTheBackClick() {
        var backClicks = 0
        var dragActions = 0

        dispatchFloatingReturnGestureOutcome(
            outcome = FloatingReturnGestureOutcome.LONG_PRESS,
            onTap = { backClicks++ },
            onDrag = { dragActions++ }
        )
        dispatchFloatingReturnGestureOutcome(
            outcome = FloatingReturnGestureOutcome.DRAG,
            onTap = { backClicks++ },
            onDrag = { dragActions++ }
        )
        dispatchFloatingReturnGestureOutcome(
            outcome = FloatingReturnGestureOutcome.NONE,
            onTap = { backClicks++ },
            onDrag = { dragActions++ }
        )

        assertEquals(0, backClicks)
        assertEquals(1, dragActions)
    }

    @Test
    fun accessibilityConnectionStateTracksConnectAndUnbindLifecycle() {
        val controller = org.robolectric.Robolectric
            .buildService(CockpitAccessibilityService::class.java)
        val service = controller.create().get()

        try {
            assertFalse(CockpitAccessibilityService.connectionState.value)

            CockpitAccessibilityService.markConnected(service)
            assertTrue(CockpitAccessibilityService.connectionState.value)
            assertTrue(CockpitAccessibilityService.instance === service)

            service.onUnbind(android.content.Intent())
            assertFalse(CockpitAccessibilityService.connectionState.value)
            assertEquals(null, CockpitAccessibilityService.instance)
        } finally {
            controller.destroy()
        }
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
    fun quickTapBeforeLongPressDeadlineRemainsABackTap() {
        val tracker = FloatingReturnGestureTracker(touchSlopPx = 8f)
        val scheduler = FloatingReturnLongPressScheduler(
            Handler(Looper.getMainLooper()),
            timeoutMs = 500L
        )

        tracker.begin(100f, 100f)
        scheduler.schedule { tracker.triggerLongPress() }
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(250L, TimeUnit.MILLISECONDS)
        scheduler.cancel()

        assertEquals(FloatingReturnGestureOutcome.TAP, tracker.finish())
    }

    @Test
    fun holdingPastTheDeadlineCompletesOnlyTheLongPress() {
        val tracker = FloatingReturnGestureTracker(touchSlopPx = 8f)
        val scheduler = FloatingReturnLongPressScheduler(
            Handler(Looper.getMainLooper()),
            timeoutMs = 500L
        )
        var recognized = false

        tracker.begin(100f, 100f)
        scheduler.schedule { recognized = tracker.triggerLongPress() }
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(500L, TimeUnit.MILLISECONDS)
        scheduler.cancel()

        assertTrue(recognized)
        assertEquals(FloatingReturnGestureOutcome.LONG_PRESS, tracker.finish())
    }

    @Test
    fun draggingCancelsThePendingLongPressDeadline() {
        val tracker = FloatingReturnGestureTracker(touchSlopPx = 8f)
        val scheduler = FloatingReturnLongPressScheduler(
            Handler(Looper.getMainLooper()),
            timeoutMs = 500L
        )
        var longPressRecognized = false

        tracker.begin(100f, 100f)
        scheduler.schedule { longPressRecognized = tracker.triggerLongPress() }
        assertTrue(tracker.move(120f, 100f))
        scheduler.cancel()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600L, TimeUnit.MILLISECONDS)

        assertFalse(longPressRecognized)
        assertEquals(FloatingReturnGestureOutcome.DRAG, tracker.finish())
    }

    @Test
    fun longPressSchedulerWaitsForTheFullSystemTimeout() {
        val scheduler = FloatingReturnLongPressScheduler(
            Handler(Looper.getMainLooper()),
            timeoutMs = 500L
        )
        var triggered = 0

        scheduler.schedule { triggered++ }
        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        mainLooper.idleFor(499L, TimeUnit.MILLISECONDS)
        assertEquals(0, triggered)

        mainLooper.idleFor(1L, TimeUnit.MILLISECONDS)
        assertEquals(1, triggered)
        scheduler.cancel()
    }

    @Test
    fun cancelledLongPressNeverRunsItsPendingCallback() {
        val scheduler = FloatingReturnLongPressScheduler(
            Handler(Looper.getMainLooper()),
            timeoutMs = 500L
        )
        var triggered = false

        scheduler.schedule { triggered = true }
        scheduler.cancel()
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600L, TimeUnit.MILLISECONDS)

        assertFalse(triggered)
    }

    @Test
    fun reschedulingLongPressReplacesThePreviousCallback() {
        val scheduler = FloatingReturnLongPressScheduler(
            Handler(Looper.getMainLooper()),
            timeoutMs = 500L
        )
        var firstTriggered = false
        var secondTriggered = false

        scheduler.schedule { firstTriggered = true }
        scheduler.schedule { secondTriggered = true }
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(500L, TimeUnit.MILLISECONDS)

        assertFalse(firstTriggered)
        assertTrue(secondTriggered)
        scheduler.cancel()
    }

    @Test
    fun draggingUsesPhysicalLeftToRightCoordinatesAndClampsToScreen() {
        assertEquals(140, calculateFloatingReturnX(100, 40f, 500, 80))
        assertEquals(60, calculateFloatingReturnX(100, -40f, 500, 80))
        assertEquals(0, calculateFloatingReturnX(10, -50f, 500, 80))
        assertEquals(420, calculateFloatingReturnX(400, 80f, 500, 80))
    }

    @Test
    fun draggingKeepsTheDroppedPositionInsteadOfSnappingToEitherEdge() {
        val droppedPosition = calculateFloatingReturnPosition(
            startX = 90,
            startY = 110,
            fingerDeltaX = 126f,
            fingerDeltaY = 74f,
            screenWidthPx = 800,
            screenHeightPx = 480,
            buttonSizePx = 80,
            marginPx = 12
        )

        assertEquals(FloatingReturnPosition(x = 216, y = 184), droppedPosition)
    }

    @Test
    fun draggedPositionIsClampedOnlyToSafeScreenBounds() {
        assertEquals(
            FloatingReturnPosition(x = 12, y = 12),
            clampFloatingReturnPosition(
                x = -100,
                y = -80,
                screenWidthPx = 800,
                screenHeightPx = 480,
                buttonSizePx = 80,
                marginPx = 12
            )
        )
        assertEquals(
            FloatingReturnPosition(x = 708, y = 388),
            clampFloatingReturnPosition(
                x = 900,
                y = 900,
                screenWidthPx = 800,
                screenHeightPx = 480,
                buttonSizePx = 80,
                marginPx = 12
            )
        )
    }

    @Test
    fun droppedPositionPersistsAcrossServiceRecreationAndAdaptsToScreenSize() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences(
            FloatingReturnPositionStore.PREFERENCES_NAME,
            Context.MODE_PRIVATE
        ).edit().clear().commit()

        try {
            val droppedPosition = FloatingReturnPosition(x = 236, y = 174)
            FloatingReturnPositionStore.save(context, droppedPosition)

            val restoredOnSameScreen = FloatingReturnPositionStore.load(
                context = context,
                defaultPosition = FloatingReturnPosition(x = 700, y = 100),
                screenWidthPx = 800,
                screenHeightPx = 480,
                buttonSizePx = 80,
                marginPx = 12
            )
            assertEquals(droppedPosition, restoredOnSameScreen)

            val restoredAfterScreenResize = FloatingReturnPositionStore.load(
                context = context,
                defaultPosition = FloatingReturnPosition(x = 700, y = 100),
                screenWidthPx = 300,
                screenHeightPx = 200,
                buttonSizePx = 80,
                marginPx = 12
            )
            assertEquals(FloatingReturnPosition(x = 208, y = 108), restoredAfterScreenResize)
        } finally {
            context.getSharedPreferences(
                FloatingReturnPositionStore.PREFERENCES_NAME,
                Context.MODE_PRIVATE
            ).edit().clear().commit()
        }
    }

    @Test
    fun lifecycleBackgroundIsCommittedOnlyAfterTheStabilizationWindow() {
        var committedForeground = true
        val arbiter = FloatingReturnForegroundArbiter(
            handler = Handler(Looper.getMainLooper()),
            backgroundDebounceMs = 600L
        ) { committedForeground = it }

        arbiter.reportLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(599L, TimeUnit.MILLISECONDS)
        assertTrue(committedForeground)
        assertTrue(arbiter.isForeground)

        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
        assertFalse(committedForeground)
        assertFalse(arbiter.isForeground)
    }

    @Test
    fun repeatedLifecycleBackgroundSignalsDoNotRestartThePendingDeadline() {
        var committedForeground = true
        val arbiter = FloatingReturnForegroundArbiter(
            handler = Handler(Looper.getMainLooper()),
            backgroundDebounceMs = 600L
        ) { committedForeground = it }

        arbiter.reportLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(400L, TimeUnit.MILLISECONDS)
        arbiter.reportLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(199L, TimeUnit.MILLISECONDS)
        assertTrue(committedForeground)

        Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
        assertFalse(committedForeground)
    }

    @Test
    fun activityPauseStartsBackgroundCandidateAndResumeCancelsIt() {
        var committedForeground = true
        val arbiter = FloatingReturnForegroundArbiter(
            handler = Handler(Looper.getMainLooper()),
            backgroundDebounceMs = 600L
        ) { committedForeground = it }

        // Activity.onPause() and onStop() both report the same idempotent background candidate.
        arbiter.reportLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(400L, TimeUnit.MILLISECONDS)
        arbiter.reportLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(199L, TimeUnit.MILLISECONDS)
        assertTrue(committedForeground)

        // A quick resume cancels the candidate instead of leaving a stale visible overlay.
        arbiter.reportLifecycleForeground(true)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600L, TimeUnit.MILLISECONDS)
        assertTrue(committedForeground)

        // If the interruption is real and the Activity remains paused/stopped, it becomes background.
        arbiter.reportLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600L, TimeUnit.MILLISECONDS)
        assertFalse(committedForeground)
    }

    @Test
    fun directUserInteractionCancelsPendingBackgroundAndRestoresForeground() {
        var committedForeground = true
        val arbiter = FloatingReturnForegroundArbiter(
            handler = Handler(Looper.getMainLooper()),
            backgroundDebounceMs = 600L
        ) { committedForeground = it }

        arbiter.reportLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(400L, TimeUnit.MILLISECONDS)
        arbiter.reportUserInteraction()

        assertTrue(committedForeground)
        assertTrue(arbiter.isForeground)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600L, TimeUnit.MILLISECONDS)
        assertTrue(committedForeground)

        arbiter.reportLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600L, TimeUnit.MILLISECONDS)
        assertFalse(committedForeground)

        arbiter.reportUserInteraction()
        assertTrue(committedForeground)
    }

    @Test
    fun controllerDirectInteractionHidesAStaleVisibleOverlayImmediately() {
        FloatingReturnController.reset()
        FloatingReturnController.update(
            enabled = true,
            inReverse = false,
            reverseStateKnown = true,
            inActiveCall = false
        )
        FloatingReturnController.reportLauncherLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600L, TimeUnit.MILLISECONDS)
        assertTrue(FloatingReturnController.state.value.shouldBeVisible)

        FloatingReturnController.reportLauncherUserInteraction()

        assertTrue(FloatingReturnController.state.value.launcherForeground)
        assertFalse(FloatingReturnController.state.value.shouldBeVisible)
        FloatingReturnController.reset()
    }

    @Test
    fun accessibilityImeAndExternalAppWindowEventsCannotMarkTheResumedLauncherAsBackground() {
        FloatingReturnController.reset()
        FloatingReturnController.update(
            enabled = true,
            inReverse = false,
            reverseStateKnown = true,
            inActiveCall = false
        )
        val serviceController = org.robolectric.Robolectric
            .buildService(CockpitAccessibilityService::class.java)
        val service = serviceController.create().get()
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)

        try {
            event.packageName = "com.android.inputmethod.latin"
            event.className = "InputMethod"
            service.onAccessibilityEvent(event)

            event.packageName = "com.example.external"
            event.className = "ExternalActivity"
            service.onAccessibilityEvent(event)

            Shadows.shadowOf(Looper.getMainLooper()).idleFor(700L, TimeUnit.MILLISECONDS)

            assertTrue(FloatingReturnController.state.value.launcherForeground)
            assertFalse(FloatingReturnController.state.value.shouldBeVisible)
        } finally {
            event.recycle()
            serviceController.destroy()
            FloatingReturnController.reset()
        }
    }

    @Test
    fun accessibilityImeEventDoesNotCancelAnActualActivityStopCandidate() {
        FloatingReturnController.reset()
        FloatingReturnController.update(
            enabled = true,
            inReverse = false,
            reverseStateKnown = true,
            inActiveCall = false
        )
        FloatingReturnController.reportLauncherLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(300L, TimeUnit.MILLISECONDS)

        val serviceController = org.robolectric.Robolectric
            .buildService(CockpitAccessibilityService::class.java)
        val service = serviceController.create().get()
        val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED).apply {
            packageName = "com.android.inputmethod.latin"
            className = "InputMethod"
        }

        try {
            service.onAccessibilityEvent(event)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(299L, TimeUnit.MILLISECONDS)
            assertTrue(FloatingReturnController.state.value.launcherForeground)

            Shadows.shadowOf(Looper.getMainLooper()).idleFor(1L, TimeUnit.MILLISECONDS)
            assertFalse(FloatingReturnController.state.value.launcherForeground)
            assertTrue(FloatingReturnController.state.value.shouldBeVisible)
        } finally {
            event.recycle()
            serviceController.destroy()
            FloatingReturnController.reset()
        }
    }

    @Test
    fun windowFocusLossIsNotBackgroundEvidenceButFocusRegainConfirmsForeground() {
        var committedForeground = true
        val arbiter = FloatingReturnForegroundArbiter(
            handler = Handler(Looper.getMainLooper()),
            backgroundDebounceMs = 600L
        ) { committedForeground = it }

        arbiter.reportWindowFocus(false)
        assertTrue(committedForeground)

        arbiter.reportLifecycleForeground(false)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(600L, TimeUnit.MILLISECONDS)
        assertFalse(committedForeground)

        arbiter.reportWindowFocus(false)
        assertFalse(committedForeground)

        arbiter.reportWindowFocus(true)
        assertTrue(committedForeground)
    }

    @Test
    fun launcherLifecycleResetClearsAnInterruptedExternalReturnSequence() {
        val tracker = FloatingReturnExternalWindowTracker()

        assertFalse(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.factory", "com.quickcockpit"))
        tracker.reset()

        assertFalse(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
    }

    @Test
    fun callEndRestoresVisibilityAndRequestsTouchWindowReattachment() {
        val duringCall = FloatingReturnPolicyState(
            enabled = true,
            launcherForeground = false,
            reverseStateKnown = true,
            inActiveCall = true
        )
        val afterCall = duringCall.copy(inActiveCall = false)

        assertFalse(duringCall.shouldBeVisible)
        assertTrue(afterCall.shouldBeVisible)
        assertTrue(shouldReattachFloatingReturnWindow(duringCall, afterCall))
    }

    @Test
    fun returningToThePreviouslyActiveExternalAppRequestsTouchRecovery() {
        val tracker = FloatingReturnExternalWindowTracker()

        assertFalse(tracker.shouldRestoreAfterReturn("com.quickcockpit", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.factory.phone", "com.quickcockpit"))
        // A system-owned transition may sit between the factory UI and the original app.
        assertFalse(tracker.shouldRestoreAfterReturn("com.android.systemui", "com.quickcockpit"))
        assertTrue(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
    }

    @Test
    fun enteringPreviouslySeenFactoryPackageDoesNotLookLikeReturningToUnderlyingApp() {
        val tracker = FloatingReturnExternalWindowTracker()

        assertFalse(tracker.shouldRestoreAfterReturn("com.quickcockpit", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.factory.phone", "com.quickcockpit"))
        assertTrue(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
        // A subsequent move into the factory package is not a return to the app underneath.
        assertFalse(tracker.shouldRestoreAfterReturn("com.factory.phone", "com.quickcockpit"))
    }

    @Test
    fun initialSystemWindowEventsDoNotBecomeThePendingReturnTarget() {
        val tracker = FloatingReturnExternalWindowTracker()

        assertFalse(tracker.shouldRestoreAfterReturn("android", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.android.systemui", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.factory.phone", "com.quickcockpit"))
        assertTrue(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
    }

    @Test
    fun returningToLauncherClearsPendingExternalWindowRecovery() {
        val tracker = FloatingReturnExternalWindowTracker()

        assertFalse(tracker.shouldRestoreAfterReturn("com.quickcockpit", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.factory.phone", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.quickcockpit", "com.quickcockpit"))
        assertFalse(tracker.shouldRestoreAfterReturn("com.maps", "com.quickcockpit"))
    }

    @Test
    fun idleButtonDiskIsMoreTransparentWithoutFadingTheIconOrRings() {
        assertTrue(FloatingReturnAppearance.IDLE_FILL_ALPHA < FloatingReturnAppearance.PRESSED_FILL_ALPHA)
        assertTrue(FloatingReturnAppearance.IDLE_FILL_ALPHA >= 72)
        assertEquals(255, FloatingReturnAppearance.ACCENT_RING_ALPHA)
        assertTrue(FloatingReturnAppearance.OUTER_RING_ALPHA >= 220)
    }

    @Test
    fun verticalDragAtTheRightEdgeUsesTheFullPhysicalDisplayHeight() {
        val dropped = calculateFloatingReturnPosition(
            startX = 874,
            startY = 240,
            fingerDeltaX = 0f,
            fingerDeltaY = 280f,
            screenWidthPx = 952,
            screenHeightPx = 600,
            buttonSizePx = 78,
            marginPx = 0
        )

        assertEquals(FloatingReturnPosition(x = 874, y = 520), dropped)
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
