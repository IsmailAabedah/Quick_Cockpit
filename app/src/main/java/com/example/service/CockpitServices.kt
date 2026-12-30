package com.example.service

import com.example.QuickCockpitApplication

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import android.widget.Toast
import java.util.ArrayDeque
import java.util.concurrent.CopyOnWriteArraySet
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.media.UsbMediaRepository
import com.example.data.MaintenanceSchedulePolicy
import com.example.vehicle.CanSignalDecoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        // HOME intent remains primary startup; optional soft warm-up if configured
    }
}

class CockpitAccessibilityService : AccessibilityService() {
    private data class PendingNavigationSearch(
        val requestId: Long,
        val packageName: String,
        val query: String,
        var searchTriggerClicked: Boolean = false
    )

    private data class NavigationAccessibilityNodeRef(
        val node: AccessibilityNodeInfo,
        val descriptor: NavigationAccessibilityNodeDescriptor
    )

    private val floatingReturnWindowTracker = FloatingReturnExternalWindowTracker()
    private val navigationSearchHandler = Handler(Looper.getMainLooper())
    private var pendingNavigationSearch: PendingNavigationSearch? = null
    private var navigationSearchTimeout: Runnable? = null
    private var nextNavigationSearchRequestId = 1L
    private var lastNavigationSearchAttemptAtMs = 0L
    private var lastLoggedWindowEvent: String? = null

    companion object {
        @Volatile
        var instance: CockpitAccessibilityService? = null
            private set

        private val _connectionState = MutableStateFlow(false)
        val connectionState = _connectionState.asStateFlow()

        private const val NAVIGATION_SEARCH_TIMEOUT_MS = 9_000L
        private const val NAVIGATION_SEARCH_RETRY_GAP_MS = 180L
        private const val NAVIGATION_SEARCH_POST_OPEN_DELAY_MS = 260L
        private const val MAX_NAVIGATION_ACCESSIBILITY_NODES = 240

        /**
         * Checks the persisted Android accessibility setting, not just the current binding.
         * A service can be enabled but temporarily not connected while Android is starting it.
         */
        fun isEnabled(context: Context): Boolean {
            val enabledServices = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                ).orEmpty()
            }.getOrDefault("")

            val expected = ComponentName(context, CockpitAccessibilityService::class.java)
            return enabledServices.split(':').any { componentName ->
                ComponentName.unflattenFromString(componentName) == expected
            }
        }

        /** Records the live system binding; shared with the service callback and its tests. */
        internal fun markConnected(service: CockpitAccessibilityService) {
            instance = service
            _connectionState.value = true
        }

        /** Returns false when the system service is not currently connected or rejects Back. */
        fun performBack(): Boolean = runCatching {
            instance?.triggerBack() == true
        }.getOrDefault(false)

        fun resetFloatingReturnWindowTracking() {
            instance?.floatingReturnWindowTracker?.reset()
        }

        fun prepareNavigationSearch(packageName: String, query: String): Long? =
            instance?.prepareNavigationSearchInternal(packageName, query)

        fun cancelNavigationSearch(requestId: Long) {
            instance?.cancelNavigationSearchInternal(requestId)
        }

        private fun clearConnection(service: CockpitAccessibilityService) {
            if (instance === service) {
                instance = null
                _connectionState.value = false
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        markConnected(this)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        finishPendingNavigationSearch(NavigationAccessibilitySearchFailure.SERVICE_INTERRUPTED)
        clearConnection(this)
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        val observedPackage = event.packageName?.toString()?.takeIf { it.isNotBlank() }
        if (observedPackage != null && isNavigationSearchEvent(event.eventType)) {
            processPendingNavigationSearch(observedPackage)
        }
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val eventSignature = observedPackage?.let { "$it:${event.className}:${event.windowId}" }
        if (eventSignature != null && eventSignature != lastLoggedWindowEvent) {
            lastLoggedWindowEvent = eventSignature
            (application as? QuickCockpitApplication)?.diagnostics?.log(
                "FloatingReturnForeground",
                "INFO",
                "Window package=$observedPackage class=${event.className} windowId=${event.windowId}"
            )
        }
        // Same-package events can come from our non-focusable overlay or another app-owned
        // window. Only MainActivity lifecycle/focus/direct-input callbacks confirm foreground.
        // Keep same-package events out of both foreground ownership and external-window tracking.
        if (observedPackage != null && observedPackage != packageName) {
            // Package changes are used only for touch-window recovery. They never decide whether
            // MainActivity is foreground: IMEs and transient OEM windows can emit late events.
            if (
                floatingReturnWindowTracker.shouldRestoreAfterReturn(
                    currentPackageName = observedPackage,
                    launcherPackageName = packageName
                ) &&
                FloatingReturnController.state.value.shouldBeVisible
            ) {
                // Factory/camera windows can interrupt the overlay input channel without
                // updating the broker's Bluetooth call phase.
                sendBroadcast(
                    Intent(FloatingReturnService.ACTION_RESTORE_TOUCH_WINDOW).setPackage(packageName)
                )
            }
        }

        if (observedPackage != UsbMediaRepository.SERVICE_PKG) return

        val app = application as? QuickCockpitApplication ?: return
        if (!app.usbEjectGuardPolicy.shouldReturnAfterFactoryMusicWindow()) return

        app.diagnostics.log(
            "UsbEjectGuardService",
            "INFO",
            "Factory USB music window detected after USB mount; restoring launcher media tab"
        )
        try {
            startActivity(
                Intent(this, MainActivity::class.java).apply {
                    putExtra(MainActivity.EXTRA_OPEN_USB_MEDIA, true)
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                }
            )
        } catch (t: Throwable) {
            app.diagnostics.log(
                "UsbEjectGuardService",
                "WARN",
                "Accessibility USB media return failed: ${t.message}"
            )
        }
    }

    internal fun prepareNavigationSearchInternal(packageName: String, query: String): Long? {
        if (Looper.myLooper() != Looper.getMainLooper()) return null
        if (!isEnabled(applicationContext) ||
            !NavigationAccessibilitySearchPolicy.supportsSearchPackage(packageName)
        ) return null

        val safeQuery = query.trim().take(160)
        if (safeQuery.isBlank()) return null

        finishPendingNavigationSearch(null)
        val requestId = nextNavigationSearchRequestId++
        lastNavigationSearchAttemptAtMs = 0L
        pendingNavigationSearch = PendingNavigationSearch(
            requestId = requestId,
            packageName = packageName,
            query = safeQuery
        )
        val timeout = Runnable {
            if (pendingNavigationSearch?.requestId == requestId) {
                // If the user left the selected provider before automation completed, do not
                // surface a stale failure over the launcher. Report timeout only while its
                // window is still present and available for search interaction.
                val providerStillVisible = findNavigationSearchRoot(packageName) != null
                finishPendingNavigationSearch(
                    NavigationAccessibilitySearchFailure.TIMEOUT.takeIf { providerStillVisible }
                )
            }
        }
        navigationSearchTimeout = timeout
        navigationSearchHandler.postDelayed(timeout, NAVIGATION_SEARCH_TIMEOUT_MS)
        return requestId
    }

    internal fun cancelNavigationSearchInternal(requestId: Long) {
        if (pendingNavigationSearch?.requestId == requestId) {
            finishPendingNavigationSearch(null)
        }
    }

    private fun finishPendingNavigationSearch(
        failure: NavigationAccessibilitySearchFailure?
    ) {
        val pending = pendingNavigationSearch ?: return
        navigationSearchTimeout?.let(navigationSearchHandler::removeCallbacks)
        navigationSearchTimeout = null
        pendingNavigationSearch = null
        if (failure != null) {
            (application as? QuickCockpitApplication)?.diagnostics?.log(
                "NavigationSearchAccessibility",
                "WARN",
                "Search handoff failed: package=${pending.packageName}, reason=${failure.name}"
            )
            NavigationAccessibilitySearchEvents.publish(
                NavigationAccessibilitySearchEvent(
                    requestId = pending.requestId,
                    packageName = pending.packageName,
                    failure = failure
                )
            )
        }
    }

    private fun isNavigationSearchEvent(eventType: Int): Boolean =
        eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
            eventType == AccessibilityEvent.TYPE_VIEW_CLICKED ||
            eventType == AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED

    private fun processPendingNavigationSearch(observedPackage: String) {
        val pending = pendingNavigationSearch ?: return
        if (observedPackage != pending.packageName) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastNavigationSearchAttemptAtMs < NAVIGATION_SEARCH_RETRY_GAP_MS) return
        lastNavigationSearchAttemptAtMs = now

        val root = findNavigationSearchRoot(pending.packageName) ?: return
        val nodes = collectNavigationSearchNodes(root)
        val descriptors = nodes.map { it.descriptor }
        val inputIndex = NavigationAccessibilitySearchPolicy.findSearchInputIndex(descriptors)

        if (inputIndex != null) {
            val arguments = Bundle().apply {
                putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    pending.query
                )
            }
            val accepted = runCatching {
                nodes[inputIndex].node.performAction(
                    AccessibilityNodeInfo.ACTION_SET_TEXT,
                    arguments
                )
            }.getOrDefault(false)
            if (!accepted) {
                finishPendingNavigationSearch(
                    NavigationAccessibilitySearchFailure.TEXT_ENTRY_REJECTED
                )
                return
            }

            // Some provider versions search on text change; when a distinct, uniquely labelled
            // Search button is exposed, activate it. Never click a guessed icon or screen position.
            val submitIndex = NavigationAccessibilitySearchPolicy.findSearchTriggerIndex(
                descriptors,
                excludedIndex = inputIndex
            )
            if (submitIndex != null) {
                runCatching { nodes[submitIndex].node.performAction(AccessibilityNodeInfo.ACTION_CLICK) }
            }
            finishPendingNavigationSearch(null)
            return
        }

        if (!pending.searchTriggerClicked) {
            val triggerIndex = NavigationAccessibilitySearchPolicy.findSearchTriggerIndex(descriptors)
            if (triggerIndex != null) {
                val clicked = runCatching {
                    nodes[triggerIndex].node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }.getOrDefault(false)
                if (clicked) {
                    pending.searchTriggerClicked = true
                    val requestId = pending.requestId
                    navigationSearchHandler.postDelayed({
                        if (pendingNavigationSearch?.requestId == requestId) {
                            processPendingNavigationSearch(pending.packageName)
                        }
                    }, NAVIGATION_SEARCH_POST_OPEN_DELAY_MS)
                }
            }
        }
    }

    private fun findNavigationSearchRoot(targetPackage: String): AccessibilityNodeInfo? {
        val activeRoot = runCatching { rootInActiveWindow }.getOrNull()
        if (activeRoot?.packageName?.toString() == targetPackage) return activeRoot

        val visibleWindows = runCatching { windows }.getOrNull().orEmpty()
        visibleWindows.forEach { window ->
            val windowRoot = runCatching { window.root }.getOrNull()
            if (windowRoot?.packageName?.toString() == targetPackage) return windowRoot
        }
        return null
    }

    private fun collectNavigationSearchNodes(
        root: AccessibilityNodeInfo
    ): List<NavigationAccessibilityNodeRef> {
        val result = ArrayList<NavigationAccessibilityNodeRef>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        while (stack.isNotEmpty() && result.size < MAX_NAVIGATION_ACCESSIBILITY_NODES) {
            val node = stack.removeLast()
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()
            } else {
                null
            }
            result.add(
                NavigationAccessibilityNodeRef(
                    node = node,
                    descriptor = NavigationAccessibilityNodeDescriptor(
                        viewId = runCatching { node.viewIdResourceName }.getOrNull(),
                        text = node.text?.toString(),
                        contentDescription = node.contentDescription?.toString(),
                        hint = hint,
                        editable = node.isEditable,
                        clickable = node.isClickable,
                        visibleToUser = node.isVisibleToUser,
                        enabled = node.isEnabled
                    )
                )
            )
            for (index in 0 until node.childCount) {
                val child = runCatching { node.getChild(index) }.getOrNull() ?: continue
                stack.addLast(child)
            }
        }
        return result
    }

    override fun onInterrupt() {
        finishPendingNavigationSearch(NavigationAccessibilitySearchFailure.SERVICE_INTERRUPTED)
    }

    override fun onDestroy() {
        finishPendingNavigationSearch(NavigationAccessibilitySearchFailure.SERVICE_INTERRUPTED)
        clearConnection(this)
        super.onDestroy()
    }

    fun triggerHome() = performGlobalAction(GLOBAL_ACTION_HOME)
    fun triggerBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun triggerRecents() = performGlobalAction(GLOBAL_ACTION_RECENTS)
}

class CockpitNotificationListenerService : NotificationListenerService() {
    companion object {
        @Volatile
        var isConnected: Boolean = false
            private set

        private val connectionObservers = CopyOnWriteArraySet<(Boolean) -> Unit>()

        fun componentName(context: Context): ComponentName =
            ComponentName(context.applicationContext, CockpitNotificationListenerService::class.java)

        fun isEnabled(context: Context): Boolean {
            if (isConnected) return true
            val enabled = runCatching {
                Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            }.getOrNull().orEmpty()
            if (enabled.isBlank()) return false
            val comp = componentName(context)
            return enabled.split(':').any { token ->
                val parsed = ComponentName.unflattenFromString(token)
                parsed == comp || token == comp.flattenToString() || token == comp.flattenToShortString()
            }
        }

        fun addConnectionObserver(observer: (Boolean) -> Unit) {
            connectionObservers.add(observer)
            runCatching { observer(isConnected) }
        }

        fun removeConnectionObserver(observer: (Boolean) -> Unit) {
            connectionObservers.remove(observer)
        }

        private fun publishConnectionState(connected: Boolean) {
            connectionObservers.forEach { observer ->
                runCatching { observer(connected) }
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
        publishConnectionState(true)
    }

    override fun onListenerDisconnected() {
        isConnected = false
        publishConnectionState(false)
        super.onListenerDisconnected()
    }
}

/**
 * Resolves launcher foreground only from evidence about the owning Activity.
 *
 * Activity.onPause()/onStop() are delayed background candidates. Activity start/resume,
 * focus regain, and user input dispatched by MainActivity positively confirm foreground.
 * Accessibility window-state
 * events expose the topmost package, not the owning Activity's lifecycle, so they are deliberately
 * excluded from this decision and remain exclusively in the external-window recovery tracker.
 */
internal class FloatingReturnForegroundArbiter(
    private val handler: Handler,
    private val backgroundDebounceMs: Long = 600L,
    private val onForegroundChanged: (Boolean) -> Unit
) {
    private var foreground = true
    private var pendingBackground: Runnable? = null
    private var pendingBackgroundGeneration = 0L

    val isForeground: Boolean
        get() = foreground

    fun reportLifecycleForeground(isForeground: Boolean) {
        if (isForeground) {
            confirmForeground(true)
            return
        }
        // Repeated onStop callbacks must not keep pushing the same deadline into the future.
        if (!foreground || pendingBackground != null) return

        val generation = ++pendingBackgroundGeneration
        val candidate = Runnable {
            if (generation == pendingBackgroundGeneration) {
                pendingBackground = null
                commitForeground(false)
            }
        }
        pendingBackground = candidate
        if (!handler.postDelayed(candidate, backgroundDebounceMs.coerceAtLeast(0L))) {
            pendingBackground = null
            commitForeground(false)
        }
    }

    /** A real touch/key event routed through MainActivity confirms the launcher is in use. */
    fun reportUserInteraction() {
        confirmForeground(true)
    }

    /** Losing focus is common for dialogs/system UI; only a true focus regain confirms foreground. */
    fun reportWindowFocus(hasFocus: Boolean) {
        if (hasFocus) confirmForeground(true)
    }

    fun reset() {
        cancelPendingBackground()
        foreground = true
    }

    private fun confirmForeground(value: Boolean) {
        cancelPendingBackground()
        commitForeground(value)
    }

    private fun cancelPendingBackground() {
        pendingBackground?.let(handler::removeCallbacks)
        pendingBackground = null
        pendingBackgroundGeneration++
    }

    private fun commitForeground(value: Boolean) {
        if (foreground == value) return
        foreground = value
        onForegroundChanged(value)
    }
}

/**
 * Tracks package-window transitions without inspecting window content. When control returns to
 * an external app that was recently covered by another app (such as the factory call UI), it
 * requests a fresh WindowManager input target for the floating return button.
 */
internal class FloatingReturnExternalWindowTracker {
    private var lastObservedPackage: String? = null
    private var pendingReturnPackage: String? = null

    fun reset() {
        lastObservedPackage = null
        pendingReturnPackage = null
    }

    fun shouldRestoreAfterReturn(currentPackageName: String, launcherPackageName: String): Boolean {
        val current = currentPackageName.trim().takeIf { it.isNotEmpty() } ?: return false
        val previous = lastObservedPackage

        if (current == launcherPackageName) {
            pendingReturnPackage = null
            lastObservedPackage = current
            return false
        }

        val shouldRestore = previous != null &&
            previous != current &&
            pendingReturnPackage == current
        if (shouldRestore) {
            pendingReturnPackage = null
        } else if (pendingReturnPackage == null &&
            previous != null &&
            previous != current &&
            previous != launcherPackageName &&
            previous != "android" &&
            previous != "com.android.systemui"
        ) {
            // Keep only the app being covered. Never remember the covering package: it could be
            // the factory dialer itself and would otherwise be mistaken for a return on entry.
            pendingReturnPackage = previous
        }

        lastObservedPackage = current
        return shouldRestore
    }
}

internal object FloatingReturnAppearance {
    const val IDLE_FILL_ALPHA = 92
    const val PRESSED_FILL_ALPHA = 214
    const val OUTER_RING_ALPHA = 232
    const val ACCENT_RING_ALPHA = 255

    fun fillAlpha(pressed: Boolean): Int =
        if (pressed) PRESSED_FILL_ALPHA else IDLE_FILL_ALPHA
}

internal fun shouldReattachFloatingReturnWindow(
    previous: FloatingReturnPolicyState?,
    current: FloatingReturnPolicyState
): Boolean = current.shouldBeVisible && previous?.shouldBeVisible == false

data class FloatingReturnPolicyState(
    val enabled: Boolean = false,
    val launcherForeground: Boolean = true,
    val hasWindowFocus: Boolean = true,
    val inReverse: Boolean = false,
    val inActiveCall: Boolean = false,
    val reverseExitGraceActive: Boolean = false,
    val reverseStateKnown: Boolean = false
) {
    // Window focus can be taken by transient system UI (for example, the volume panel).
    // It must not control visibility once the launcher has actually moved to the background.
    val shouldBeVisible: Boolean
        get() = enabled && !launcherForeground && reverseStateKnown &&
            !inReverse && !inActiveCall && !reverseExitGraceActive
}

object FloatingReturnController {
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var reverseExitGraceJob: Job? = null
    @Volatile
    var reverseExitGraceMs: Long = 2_200L

    private val _state = MutableStateFlow(FloatingReturnPolicyState())
    val state = _state.asStateFlow()
    private val foregroundArbiter = FloatingReturnForegroundArbiter(
        handler = Handler(Looper.getMainLooper()),
        backgroundDebounceMs = 600L
    ) { foreground ->
        _state.update { current ->
            if (current.launcherForeground == foreground) current
            else current.copy(launcherForeground = foreground)
        }
    }

    /** Activity start/resume and stop lifecycle callbacks are the primary foreground evidence. */
    fun reportLauncherLifecycleForeground(foreground: Boolean) {
        foregroundArbiter.reportLifecycleForeground(foreground)
    }

    /** Only called for direct input delivered to the launcher's own Activity window. */
    fun reportLauncherUserInteraction() {
        foregroundArbiter.reportUserInteraction()
    }

    /** A real Activity window-focus regain is positive foreground evidence; focus loss is not. */
    fun reportLauncherWindowFocus(hasFocus: Boolean) {
        foregroundArbiter.reportWindowFocus(hasFocus)
    }

    fun update(
        enabled: Boolean? = null,
        hasWindowFocus: Boolean? = null,
        inReverse: Boolean? = null,
        reverseStateKnown: Boolean? = null,
        inActiveCall: Boolean? = null
    ) {
        val current = _state.value
        val reverseKnown = reverseStateKnown ?: current.reverseStateKnown
        // Unknown telemetry is not equivalent to "not reversing". Preserve a prior positive
        // reverse state until a fresh, valid non-reverse observation arrives.
        val nextReverse = if (reverseKnown) inReverse ?: current.inReverse else current.inReverse
        val prevReverse = current.inReverse
        var graceActive = current.reverseExitGraceActive

        if (reverseKnown && nextReverse) {
            reverseExitGraceJob?.cancel()
            graceActive = false
        } else if (reverseKnown && prevReverse && !nextReverse) {
            graceActive = true
            reverseExitGraceJob?.cancel()
            val delayMs = reverseExitGraceMs
            reverseExitGraceJob = controllerScope.launch {
                delay(delayMs)
                _state.update { cur ->
                    if (!cur.inReverse) cur.copy(reverseExitGraceActive = false) else cur
                }
            }
        }

        _state.update { cur ->
            cur.copy(
                enabled = enabled ?: cur.enabled,
                hasWindowFocus = hasWindowFocus ?: cur.hasWindowFocus,
                inReverse = nextReverse,
                reverseStateKnown = reverseKnown,
                inActiveCall = inActiveCall ?: cur.inActiveCall,
                reverseExitGraceActive = if (nextReverse) false else graceActive
            )
        }
    }

    fun reset() {
        reverseExitGraceJob?.cancel()
        reverseExitGraceJob = null
        foregroundArbiter.reset()
        _state.value = FloatingReturnPolicyState()
    }
}

internal enum class FloatingReturnGestureOutcome {
    NONE,
    TAP,
    LONG_PRESS,
    DRAG
}

/**
 * Keeps gesture classification and its side effects separate and deterministic.
 * Long press is dispatched when its timeout expires; its ACTION_UP must not dispatch it again.
 */
internal fun dispatchFloatingReturnGestureOutcome(
    outcome: FloatingReturnGestureOutcome,
    onTap: () -> Unit,
    onDrag: () -> Unit
) {
    when (outcome) {
        FloatingReturnGestureOutcome.TAP -> onTap()
        FloatingReturnGestureOutcome.DRAG -> onDrag()
        FloatingReturnGestureOutcome.LONG_PRESS,
        FloatingReturnGestureOutcome.NONE -> Unit
    }
}

/**
 * Deterministic state machine for the floating button's one-finger gestures.
 * Movement is classified using Android's scaled touch slop; a long press and a drag can never
 * also complete as a tap.
 */
internal class FloatingReturnGestureTracker(
    private val touchSlopPx: Float
) {
    private var tracking = false
    private var dragging = false
    private var longPressTriggered = false
    private var downX = 0f
    private var downY = 0f

    val isDragging: Boolean
        get() = dragging

    fun begin(x: Float, y: Float) {
        tracking = true
        dragging = false
        longPressTriggered = false
        downX = x
        downY = y
    }

    fun move(x: Float, y: Float): Boolean {
        if (!tracking || longPressTriggered) return false
        if (!dragging) {
            val dx = x - downX
            val dy = y - downY
            val slop = touchSlopPx.coerceAtLeast(1f)
            if (dx * dx + dy * dy > slop * slop) dragging = true
        }
        return dragging
    }

    fun triggerLongPress(): Boolean {
        if (!tracking || dragging || longPressTriggered) return false
        longPressTriggered = true
        return true
    }

    fun finish(): FloatingReturnGestureOutcome {
        if (!tracking) return FloatingReturnGestureOutcome.NONE
        val outcome = when {
            dragging -> FloatingReturnGestureOutcome.DRAG
            longPressTriggered -> FloatingReturnGestureOutcome.LONG_PRESS
            else -> FloatingReturnGestureOutcome.TAP
        }
        reset()
        return outcome
    }

    fun cancel() {
        reset()
    }

    private fun reset() {
        tracking = false
        dragging = false
        longPressTriggered = false
    }
}

/**
 * Long-press timing must not depend on Android's animator-duration scale. Handler deadlines use
 * the system uptime clock and remain reliable even when visual animations are disabled.
 */
internal class FloatingReturnLongPressScheduler(
    private val handler: Handler,
    private val timeoutMs: Long
) {
    private var pendingCallback: Runnable? = null
    private var generation: Long = 0L

    fun schedule(onLongPress: () -> Unit) {
        cancel()
        val expectedGeneration = generation
        val callback = Runnable {
            if (generation != expectedGeneration) return@Runnable
            pendingCallback = null
            onLongPress()
        }
        pendingCallback = callback
        handler.postDelayed(callback, timeoutMs.coerceAtLeast(1L))
    }

    fun cancel() {
        generation += 1L
        pendingCallback?.let(handler::removeCallbacks)
        pendingCallback = null
    }
}

/** Keeps drag calculations in physical screen coordinates, independent of layout direction. */
internal data class FloatingReturnPosition(
    val x: Int,
    val y: Int
)

/** Keep the complete overlay inside the current screen while preserving its chosen position. */
internal fun clampFloatingReturnPosition(
    x: Int,
    y: Int,
    screenWidthPx: Int,
    screenHeightPx: Int,
    buttonSizePx: Int,
    marginPx: Int
): FloatingReturnPosition {
    val safeMargin = marginPx.coerceAtLeast(0)
    val maxX = (screenWidthPx - buttonSizePx - safeMargin).coerceAtLeast(0)
    val maxY = (screenHeightPx - buttonSizePx - safeMargin).coerceAtLeast(0)
    return FloatingReturnPosition(
        x = x.coerceIn(safeMargin.coerceAtMost(maxX), maxX),
        y = y.coerceIn(safeMargin.coerceAtMost(maxY), maxY)
    )
}

internal fun calculateFloatingReturnX(
    startX: Int,
    fingerDeltaX: Float,
    screenWidthPx: Int,
    buttonSizePx: Int,
    marginPx: Int = 0
): Int {
    val safeMargin = marginPx.coerceAtLeast(0)
    val maxX = (screenWidthPx - buttonSizePx - safeMargin).coerceAtLeast(0)
    return (startX + fingerDeltaX.toInt()).coerceIn(safeMargin.coerceAtMost(maxX), maxX)
}

internal fun calculateFloatingReturnPosition(
    startX: Int,
    startY: Int,
    fingerDeltaX: Float,
    fingerDeltaY: Float,
    screenWidthPx: Int,
    screenHeightPx: Int,
    buttonSizePx: Int,
    marginPx: Int
): FloatingReturnPosition = clampFloatingReturnPosition(
    x = startX + fingerDeltaX.toInt(),
    y = startY + fingerDeltaY.toInt(),
    screenWidthPx = screenWidthPx,
    screenHeightPx = screenHeightPx,
    buttonSizePx = buttonSizePx,
    marginPx = marginPx
)

/** Stores the last user-selected position independently from the general launcher settings. */
internal object FloatingReturnPositionStore {
    const val PREFERENCES_NAME = "quick_cockpit_floating_return_position"
    private const val POSITION_X_KEY = "x"
    private const val POSITION_Y_KEY = "y"

    fun save(context: Context, position: FloatingReturnPosition) {
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(POSITION_X_KEY, position.x)
            .putInt(POSITION_Y_KEY, position.y)
            .apply()
    }

    fun load(
        context: Context,
        defaultPosition: FloatingReturnPosition,
        screenWidthPx: Int,
        screenHeightPx: Int,
        buttonSizePx: Int,
        marginPx: Int
    ): FloatingReturnPosition {
        val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        return clampFloatingReturnPosition(
            x = preferences.getInt(POSITION_X_KEY, defaultPosition.x),
            y = preferences.getInt(POSITION_Y_KEY, defaultPosition.y),
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            buttonSizePx = buttonSizePx,
            marginPx = marginPx
        )
    }
}

/**
 * Smart floating navigation button.
 * It appears only after the launcher leaves the foreground and remains suppressed during
 * reverse gear, active calls, and the reverse-exit grace period. A tap performs Android Back;
 * a long press preserves the existing return-to-Quick-Cockpit action; dragging only repositions it.
 */
class FloatingReturnService : Service() {
    companion object {
        private const val TOUCH_RECOVERY_DEBOUNCE_MS = 180L
        @Volatile
        var isRunning: Boolean = false
            private set
        const val ACTION_RESTORE_TOUCH_WINDOW =
            "com.aistudio.quickcockpit.action.RESTORE_FLOATING_RETURN_TOUCH_WINDOW"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var overlayRecoveryJob: Job? = null
    private var initialAttachRetryJob: Job? = null
    private var windowRecoveryJob: Job? = null
    private var intentionalWindowDetach = false
    private var serviceDestroying = false
    private var restoreReceiverRegistered = false
    private var buttonBackgroundFill: GradientDrawable? = null
    private var displayWidthPx: Int = 0
    private var displayHeightPx: Int = 0
    private val restoreTouchWindowReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_RESTORE_TOUCH_WINDOW) {
                requestTouchWindowRecovery()
            }
        }
    }
    private val longPressScheduler = FloatingReturnLongPressScheduler(
        Handler(Looper.getMainLooper()),
        ViewConfiguration.getLongPressTimeout().toLong()
    )
    private var gestureTracker: FloatingReturnGestureTracker? = null
    private var activePointerId: Int = MotionEvent.INVALID_POINTER_ID
    private var gestureDownRawX = 0f
    private var gestureDownRawY = 0f
    private var gestureStartLayoutX = 0
    private var gestureStartLayoutY = 0
    private var windowManager: WindowManager? = null
    private var buttonView: ImageView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        isRunning = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val density = resources.displayMetrics.density
        val sizePx = (52f * density).toInt().coerceIn(72, 128)
        val padPx = (8f * density).toInt()
        // No artificial edge strip: the button may reach the edge while remaining fully visible.
        val marginPx = 0

        // TYPE_PHONE + FLAG_LAYOUT_IN_SCREEN use physical display coordinates on API 25.
        // App resource metrics can exclude system decorations; use the real display bounds instead.
        val realDisplaySize = Point()
        runCatching { windowManager?.defaultDisplay?.getRealSize(realDisplaySize) }
        displayWidthPx = realDisplaySize.x.takeIf { it > 0 }
            ?: resources.displayMetrics.widthPixels
        displayHeightPx = realDisplaySize.y.takeIf { it > 0 }
            ?: resources.displayMetrics.heightPixels
        displayWidthPx = displayWidthPx.coerceAtLeast(sizePx)
        displayHeightPx = displayHeightPx.coerceAtLeast(sizePx)

        val outerStrokePx = (3f * density).toInt().coerceAtLeast(3)
        val outerOutline = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.TRANSPARENT)
            setStroke(
                outerStrokePx,
                Color.argb(FloatingReturnAppearance.OUTER_RING_ALPHA, 5, 10, 20)
            )
        }
        val pillFill = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(FloatingReturnAppearance.IDLE_FILL_ALPHA, 16, 26, 46))
            setStroke(
                (2f * density).toInt().coerceAtLeast(2),
                Color.argb(FloatingReturnAppearance.ACCENT_RING_ALPHA, 56, 189, 248)
            )
        }
        buttonBackgroundFill = pillFill
        val pillBg = LayerDrawable(arrayOf(outerOutline, pillFill)).apply {
            setLayerInset(1, outerStrokePx, outerStrokePx, outerStrokePx, outerStrokePx)
        }

        gestureTracker = FloatingReturnGestureTracker(
            ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        )

        val img = ImageView(this).apply {
            setImageResource(R.drawable.ic_floating_back)
            background = pillBg
            alpha = 1f
            setPadding(padPx, padPx, padPx, padPx)
            // performClick() is retained for accessibility, but its platform click sound
            // would duplicate the app's centralized SoundPool acknowledgement.
            setSoundEffectsEnabled(false)
            elevation = 8f * density
            visibility = View.GONE // Starts hidden until controller confirms outside launcher
            contentDescription = "نقرة قصيرة: رجوع للخلف. ضغط مطوّل: العودة إلى Quick Cockpit."
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val defaultPosition = FloatingReturnPosition(
            x = displayWidthPx - sizePx,
            y = (displayHeightPx * 0.24f).toInt()
        )
        val initialPosition = FloatingReturnPositionStore.load(
            context = this,
            defaultPosition = defaultPosition,
            screenWidthPx = displayWidthPx,
            screenHeightPx = displayHeightPx,
            buttonSizePx = sizePx,
            marginPx = marginPx
        )

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            // TOP|LEFT keeps saved x/y in physical screen coordinates, regardless of RTL.
            gravity = Gravity.TOP or Gravity.LEFT
            x = initialPosition.x
            y = initialPosition.y
        }
        layoutParams = params

        img.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    cancelPendingLongPress()
                    activePointerId = event.getPointerId(0)
                    gestureDownRawX = event.rawX
                    gestureDownRawY = event.rawY
                    gestureStartLayoutX = params.x
                    gestureStartLayoutY = params.y
                    gestureTracker?.begin(gestureDownRawX, gestureDownRawY)
                    setButtonPressedAppearance(img, pressed = true)
                    scheduleLongPress(img)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val pointerIndex = event.findPointerIndex(activePointerId)
                    if (pointerIndex < 0) {
                        val wasDragging = gestureTracker?.isDragging == true
                        cancelTouchGesture(img)
                        if (wasDragging) persistButtonPosition(params)
                        return@setOnTouchListener true
                    }
                    // Only one finger is accepted. The offset keeps raw coordinates correct
                    // without relying on newer MotionEvent.getRawX(index) APIs.
                    val rawOffsetX = event.rawX - event.getX(0)
                    val rawOffsetY = event.rawY - event.getY(0)
                    val rawX = event.getX(pointerIndex) + rawOffsetX
                    val rawY = event.getY(pointerIndex) + rawOffsetY
                    val dragging = gestureTracker?.move(rawX, rawY) == true
                    if (dragging) {
                        cancelPendingLongPress()
                        img.scaleX = 1f
                        img.scaleY = 1f
                        val nextPosition = calculateFloatingReturnPosition(
                            startX = gestureStartLayoutX,
                            startY = gestureStartLayoutY,
                            fingerDeltaX = rawX - gestureDownRawX,
                            fingerDeltaY = rawY - gestureDownRawY,
                            screenWidthPx = displayWidthPx,
                            screenHeightPx = displayHeightPx,
                            buttonSizePx = sizePx,
                            marginPx = marginPx
                        )
                        params.x = nextPosition.x
                        params.y = nextPosition.y
                        updateButtonLayout(img, params)
                    }
                    true
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    // Multi-touch is intentionally ignored to prevent accidental navigation.
                    val wasDragging = gestureTracker?.isDragging == true
                    cancelTouchGesture(img)
                    if (wasDragging) persistButtonPosition(params)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    cancelPendingLongPress()
                    setButtonPressedAppearance(img, pressed = false)
                    restoreButtonScale(img)
                    dispatchFloatingReturnGestureOutcome(
                        outcome = gestureTracker?.finish() ?: FloatingReturnGestureOutcome.NONE,
                        onTap = { img.performClick() },
                        onDrag = { persistButtonPosition(params) }
                    )
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                    true
                }

                MotionEvent.ACTION_CANCEL,
                MotionEvent.ACTION_POINTER_UP -> {
                    val wasDragging = gestureTracker?.isDragging == true
                    cancelTouchGesture(img)
                    if (wasDragging) persistButtonPosition(params)
                    true
                }

                else -> true
            }
        }

        img.setOnClickListener {
            (applicationContext as? QuickCockpitApplication)?.touchFeedbackController?.playClick()
            performBackAction()
        }

        try {
            ContextCompat.registerReceiver(
                this,
                restoreTouchWindowReceiver,
                IntentFilter(ACTION_RESTORE_TOUCH_WINDOW),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            restoreReceiverRegistered = true
        } catch (failure: Throwable) {
            (application as? QuickCockpitApplication)?.diagnostics?.log(
                "FloatingReturnService",
                "WARN",
                "Unable to register floating-window recovery receiver: ${failure.message}"
            )
        }

        img.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit

            override fun onViewDetachedFromWindow(view: View) {
                if (view === buttonView && !intentionalWindowDetach && !serviceDestroying) {
                    scheduleWindowRecovery(img)
                }
            }
        })
        buttonView = img
        try {
            requireNotNull(windowManager) { "WindowManager service is unavailable" }.addView(img, params)
            observeController()
        } catch (failure: Throwable) {
            (application as? QuickCockpitApplication)?.diagnostics?.log(
                "FloatingReturnService",
                "WARN",
                "Initial floating window attach failed: ${failure.message}"
            )
            // Keep the service alive and retry the same initial window. The current visibility
            // policy is applied after attachment, so an initially hidden button remains hidden.
            scheduleInitialWindowAttachRetry(img)
            observeController()
        }
    }

    private fun scheduleInitialWindowAttachRetry(view: ImageView) {
        initialAttachRetryJob?.cancel()
        initialAttachRetryJob = serviceScope.launch {
            repeat(3) { attempt ->
                delay(250L * (attempt + 1))
                if (serviceDestroying || view !== buttonView) return@launch
                if (view.isAttachedToWindow) return@launch
                val manager = windowManager ?: return@launch
                val params = layoutParams ?: return@launch
                val result = runCatching {
                    manager.addView(view, params)
                    view.visibility = if (FloatingReturnController.state.value.shouldBeVisible) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
                }
                if (result.isSuccess) {
                    initialAttachRetryJob = null
                    (application as? QuickCockpitApplication)?.diagnostics?.log(
                        "FloatingReturnService",
                        "INFO",
                        "Initial floating window attached on retry ${attempt + 1}"
                    )
                    return@launch
                }
                if (attempt == 2) {
                    (application as? QuickCockpitApplication)?.diagnostics?.log(
                        "FloatingReturnService",
                        "ERROR",
                        "Initial floating window attach retries exhausted: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    private fun scheduleLongPress(view: ImageView) {
        longPressScheduler.schedule {
            if (gestureTracker?.triggerLongPress() == true) {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                returnToLauncher()
            }
        }
    }

    private fun cancelPendingLongPress() {
        longPressScheduler.cancel()
    }

    private fun cancelTouchGesture(view: ImageView) {
        cancelPendingLongPress()
        gestureTracker?.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        setButtonPressedAppearance(view, pressed = false)
        restoreButtonScale(view)
    }

    private fun setButtonPressedAppearance(view: View, pressed: Boolean) {
        buttonBackgroundFill?.setColor(
            Color.argb(FloatingReturnAppearance.fillAlpha(pressed), 16, 26, 46)
        )
        // Only the disk fill changes; the icon and both contrast rings remain fully opaque.
        view.alpha = 1f
        view.invalidate()
    }

    private fun restoreButtonScale(view: View) {
        view.scaleX = 1f
        view.scaleY = 1f
    }

    private fun updateButtonLayout(view: View, params: WindowManager.LayoutParams) {
        try {
            if (view.isAttachedToWindow) {
                windowManager?.updateViewLayout(view, params)
            }
        } catch (_: Throwable) {
            // The overlay can be removed by Android while a gesture is in progress.
        }
    }

    private fun performBackAction() {
        val wasConnected = CockpitAccessibilityService.connectionState.value
        if (!CockpitAccessibilityService.performBack()) {
            val reason = if (wasConnected) {
                "Accessibility service is connected but Android rejected GLOBAL_ACTION_BACK"
            } else {
                "Accessibility service is not connected; GLOBAL_ACTION_BACK cannot be sent"
            }
            (application as? QuickCockpitApplication)?.diagnostics?.log(
                "FloatingReturnService",
                "WARN",
                reason
            )
            val message = if (wasConnected) {
                "تعذر تنفيذ الرجوع بواسطة Android. تحقق من خدمة Quick Cockpit في إعدادات إمكانية الوصول."
            } else {
                "خدمة الرجوع غير متصلة. افتح إعدادات إمكانية الوصول وفعّل خدمة Quick Cockpit."
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun returnToLauncher() {
        try {
            val homeIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            startActivity(homeIntent)
        } catch (t: Throwable) {
            (application as? QuickCockpitApplication)?.diagnostics?.log(
                "FloatingReturnService",
                "ERROR",
                "Unable to return to launcher from long press: ${t.message}"
            )
            Toast.makeText(this, "تعذر فتح واجهة Quick Cockpit.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun persistButtonPosition(params: WindowManager.LayoutParams) {
        FloatingReturnPositionStore.save(
            this,
            FloatingReturnPosition(x = params.x, y = params.y)
        )
    }

    private fun observeController() {
        serviceScope.launch {
            var previousState: FloatingReturnPolicyState? = null
            FloatingReturnController.state.collect { nextState ->
                if (previousState?.shouldBeVisible == nextState.shouldBeVisible) {
                    previousState = nextState
                    return@collect
                }
                if (!nextState.shouldBeVisible) {
                    // Cancel retries immediately when any visibility/safety gate closes.
                    windowRecoveryJob?.cancel()
                    windowRecoveryJob = null
                    (application as? QuickCockpitApplication)?.diagnostics?.log(
                        "FloatingReturnService",
                        "INFO",
                        "Overlay hidden: enabled=${nextState.enabled}, foreground=${nextState.launcherForeground}, reverseKnown=${nextState.reverseStateKnown}, reverse=${nextState.inReverse}, call=${nextState.inActiveCall}, reverseGrace=${nextState.reverseExitGraceActive}"
                    )
                    buttonView?.let { view ->
                        val wasDragging = gestureTracker?.isDragging == true
                        if (wasDragging) layoutParams?.let(::persistButtonPosition)
                        cancelTouchGesture(view)
                        view.visibility = View.GONE
                    }
                } else {
                    val shouldRefreshWindow = shouldReattachFloatingReturnWindow(
                        previous = previousState,
                        current = nextState
                    )
                    // Foreground stabilization is owned by FloatingReturnController; do not
                    // introduce a second asymmetric delay when making the button visible.
                    if (shouldRefreshWindow || buttonView?.isAttachedToWindow != true) refreshTouchWindow()
                    buttonView?.visibility = View.VISIBLE
                }
                previousState = nextState
            }
        }
    }

    /** Debounced recovery after an external window (for example, factory call UI) is dismissed. */
    private fun requestTouchWindowRecovery() {
        // A visibility transition already schedules its own reattach. Refresh here only when the
        // overlay stayed visible (for call UI that did not update the broker's call phase).
        if (buttonView?.visibility != View.VISIBLE) return
        overlayRecoveryJob?.cancel()
        overlayRecoveryJob = serviceScope.launch {
            delay(TOUCH_RECOVERY_DEBOUNCE_MS)
            if (FloatingReturnController.state.value.shouldBeVisible) {
                refreshTouchWindow()
            }
        }
    }

    /**
     * Rebuild the WindowManager input channel when a system/factory window interrupts the old
     * overlay touch target. The same view and LayoutParams preserve its icon and dropped position.
     */
    private fun refreshTouchWindow() {
        val view = buttonView ?: return
        val manager = windowManager ?: return
        val params = layoutParams ?: return
        if (!FloatingReturnController.state.value.shouldBeVisible || serviceDestroying) return

        initialAttachRetryJob?.cancel()
        initialAttachRetryJob = null
        cancelTouchGesture(view)
        var restored = false
        intentionalWindowDetach = true
        try {
            if (view.isAttachedToWindow) manager.removeViewImmediate(view)
            manager.addView(view, params)
            view.visibility = View.VISIBLE
            restored = true
            windowRecoveryJob?.cancel()
            windowRecoveryJob = null
        } catch (failure: Throwable) {
            val fallback = runCatching {
                if (view.isAttachedToWindow) {
                    manager.updateViewLayout(view, params)
                } else {
                    manager.addView(view, params)
                }
                view.visibility = View.VISIBLE
            }
            restored = fallback.isSuccess
            if (!restored) {
                (application as? QuickCockpitApplication)?.diagnostics?.log(
                    "FloatingReturnService",
                    "WARN",
                    "Unable to restore floating button touch window: ${failure.message}; fallback=${fallback.exceptionOrNull()?.message}"
                )
            }
        } finally {
            intentionalWindowDetach = false
        }
        if (!restored && FloatingReturnController.state.value.shouldBeVisible) {
            scheduleWindowRecovery(view)
        }
    }

    /**
     * Vendor camera/call surfaces may remove the overlay window while the service and policy
     * remain alive. Recover the same view with the same LayoutParams; never create a second view,
     * and retry only a bounded number of times while the current policy still permits visibility.
     */
    private fun scheduleWindowRecovery(view: ImageView) {
        if (intentionalWindowDetach || serviceDestroying ||
            !FloatingReturnController.state.value.shouldBeVisible ||
            view !== buttonView
        ) return

        if (windowRecoveryJob?.isActive == true) return
        windowRecoveryJob = serviceScope.launch {
            delay(TOUCH_RECOVERY_DEBOUNCE_MS)
            val manager = windowManager ?: return@launch
            val params = layoutParams ?: return@launch
            repeat(3) { attempt ->
                if (serviceDestroying || view !== buttonView ||
                    !FloatingReturnController.state.value.shouldBeVisible
                ) return@launch

                // The OEM may detach the view, or leave it attached with a dead input channel.
                // Rebuild the same window in either case; intentional detach is guarded below.
                intentionalWindowDetach = true
                val result = try {
                    runCatching {
                        if (view.isAttachedToWindow) manager.removeViewImmediate(view)
                        manager.addView(view, params)
                        view.visibility = View.VISIBLE
                    }
                } finally {
                    intentionalWindowDetach = false
                }
                if (result.isSuccess) {
                    (application as? QuickCockpitApplication)?.diagnostics?.log(
                        "FloatingReturnService",
                        "INFO",
                        "Floating window input target restored (attempt ${attempt + 1})"
                    )
                    return@launch
                }
                if (attempt < 2) delay(250L * (attempt + 1))
                else {
                    (application as? QuickCockpitApplication)?.diagnostics?.log(
                        "FloatingReturnService",
                        "ERROR",
                        "Floating window recovery exhausted: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onDestroy() {
        serviceDestroying = true
        isRunning = false
        initialAttachRetryJob?.cancel()
        initialAttachRetryJob = null
        windowRecoveryJob?.cancel()
        windowRecoveryJob = null
        overlayRecoveryJob?.cancel()
        cancelPendingLongPress()
        gestureTracker?.cancel()
        if (restoreReceiverRegistered) {
            runCatching { unregisterReceiver(restoreTouchWindowReceiver) }
            restoreReceiverRegistered = false
        }
        serviceScope.cancel()
        intentionalWindowDetach = true
        try {
            buttonView?.let { windowManager?.removeView(it) }
        } catch (_: Throwable) {
        }
        buttonView = null
        buttonBackgroundFill = null
        layoutParams = null
        super.onDestroy()
    }
}

/**
 * Foreground service monitoring USB insertion/eject signals and ZhongHong source fallbacks.
 * A newly mounted USB volume returns the user to the launcher USB tab when the launcher was
 * recently in use; eject recovery remains limited to the existing launcher foreground policy.
 */
class UsbEjectGuardService : Service() {
    companion object {
        private const val CHANNEL_ID = "quick_cockpit_usb_guard"
        private const val NOTIFICATION_ID = 4099
        private const val FIRST_DELAY_MS = 500L
        private const val RETRY_DELTA_MS = 1_000L // total 1500ms after trigger
        private val USB_INSERTION_RETRY_DELAYS_MS = longArrayOf(250L, 400L, 500L)
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recoveryJob: Job? = null
    private var usbInsertionRecoveryJob: Job? = null
    private var usbInsertionAutoPauseJob: Job? = null
    private var mediaReceiverRegistered = false
    private var usbReceiverRegistered = false
    private var lightsExitReminderJob: Job? = null
    private var lightsExitReminderOverlay: LightsExitReminderOverlay? = null

    private val ejectReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                Intent.ACTION_MEDIA_MOUNTED -> onUsbMediaMountedSignal(intent.data?.path)
                Intent.ACTION_MEDIA_EJECT,
                Intent.ACTION_MEDIA_UNMOUNTED,
                Intent.ACTION_MEDIA_REMOVED,
                UsbManager.ACTION_USB_DEVICE_DETACHED -> onEjectSignalDetected(action)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundCompat()
        registerDynamicReceivers()
        observeLogicRadioFallback()
        observeVehicleAlerts()
        observeLightsExitReminder()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    private fun startForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "USB Guard",
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    setShowBadge(false)
                }
                nm?.createNotificationChannel(channel)
            }
            val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Notification.Builder(this, CHANNEL_ID)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }
            val notification = builder
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(getString(R.string.app_name))
                .setContentText("USB & Launcher Guard Active")
                .setOngoing(true)
                .build()
            startForeground(NOTIFICATION_ID, notification)
        } catch (_: Throwable) {
        }
    }

    private fun registerDynamicReceivers() {
        val mediaFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addDataScheme("file")
        }
        try {
            ContextCompat.registerReceiver(this, ejectReceiver, mediaFilter, ContextCompat.RECEIVER_EXPORTED)
            mediaReceiverRegistered = true
        } catch (_: Throwable) {
        }

        val usbFilter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        try {
            ContextCompat.registerReceiver(this, ejectReceiver, usbFilter, ContextCompat.RECEIVER_EXPORTED)
            usbReceiverRegistered = true
        } catch (_: Throwable) {
        }
    }

    private fun observeVehicleAlerts() {
        val app = application as? QuickCockpitApplication ?: return

        serviceScope.launch {
            var lastObservedPower: com.example.model.PowerMode? = null
            combine(
                app.vehicleCoordinator.vehicleState,
                app.settingsRepository.settingsState,
                app.mediaCoordinator.mediaState
            ) { vehicle, settings, media ->
                Triple(vehicle, settings, media.btCallPhase)
            }.collect { (vehicle, settings, btCallPhase) ->
                val nowMs = System.currentTimeMillis()
                val powerSignal = vehicle.powerMode
                val powerFresh = powerSignal.value != null &&
                    powerSignal.status == com.example.model.SignalStatus.LIVE &&
                    powerSignal.updatedAtMs > 0L &&
                    nowMs >= powerSignal.updatedAtMs &&
                    nowMs - powerSignal.updatedAtMs <= 5_000L
                val currentPower = if (powerFresh) powerSignal.value else null
                val previousPower = lastObservedPower

                val enteredAccessoryAfterIgnition = currentPower == com.example.model.PowerMode.ACC &&
                    (previousPower == com.example.model.PowerMode.IGNITION_ON ||
                        previousPower == com.example.model.PowerMode.CRANKING)
                val switchedFullyOff = currentPower == com.example.model.PowerMode.OFF &&
                    previousPower != null && previousPower != com.example.model.PowerMode.OFF

                if (powerFresh && (enteredAccessoryAfterIgnition || switchedFullyOff)) {
                    // Keep the CPU awake briefly so the final light-state refresh and voice alert can finish.
                    app.arabicAudioManager.acquireProcessingWakeLock(20_000L)
                    if (vehicle.providerMode == com.example.model.DataProviderMode.REAL) {
                        app.canRepository.refreshAllModules()
                    }
                    app.diagnostics.log(
                        "VehicleAlertMonitor",
                        "INFO",
                        "Power-down transition observed; requested final vehicle-state refresh"
                    )
                }

                if (powerFresh) lastObservedPower = currentPower
                app.alertEngine.evaluate(vehicle, settings, btCallPhase, nowMs)
            }
        }

        // Keep alert hysteresis and critical-repeat timing independent of Activity/ViewModel lifetime.
        serviceScope.launch {
            while (true) {
                delay(500L)
                if (app.alertEngine.hasPendingHysteresis() || app.alertEngine.activeAlerts.value.isNotEmpty()) {
                    app.alertEngine.evaluate(
                        app.vehicleCoordinator.vehicleState.value,
                        app.settingsRepository.settingsState.value,
                        app.mediaCoordinator.mediaState.value.btCallPhase
                    )
                }
            }
        }

        // Maintenance reminders run independently of the maintenance screen and Activity lifetime.
        serviceScope.launch {
            suspend fun evaluateMaintenanceReminders() {
                val vehicle = app.vehicleCoordinator.vehicleState.value
                val settings = app.settingsRepository.settingsState.value
                val odometer = MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
                    vehicle = vehicle,
                    settings = settings,
                    nowMs = System.currentTimeMillis()
                )
                app.maintenanceRepository.evaluateReminders(odometer, settings.language)
            }
            evaluateMaintenanceReminders()
            while (true) {
                delay(60_000L)
                evaluateMaintenanceReminders()
            }
        }
    }


    /**
     * Passive lights-left-on reminder that remains independent of MainActivity and the floating
     * return button. It consumes only timestamped Frame 577/963/564 snapshots.
     */
    private fun observeLightsExitReminder() {
        val app = application as? QuickCockpitApplication ?: return
        val overlay = LightsExitReminderOverlay(this)
        lightsExitReminderOverlay = overlay

        lightsExitReminderJob = serviceScope.launch {
            val policy = LightsExitReminderPolicy()
            var previousState = LightsExitReminderState()

            while (true) {
                val nowMs = System.currentTimeMillis()
                val snapshot = app.canRepository.snapshot.value
                val vehicle = app.vehicleCoordinator.vehicleState.value
                val settings = app.settingsRepository.settingsState.value

                val powerBytes = snapshot.frames[577]?.takeIf {
                    it.size >= CanSignalDecoder.FRAME_HEADER_BYTES + 8
                }
                val lightsBytes = snapshot.frames[963]?.takeIf {
                    it.size >= CanSignalDecoder.FRAME_HEADER_BYTES + 8
                }
                val doorBytes = snapshot.frames[564]?.takeIf {
                    it.size >= CanSignalDecoder.FRAME_HEADER_BYTES + 8
                }

                val powerFrame = powerBytes?.let {
                    runCatching { CanSignalDecoder.decodeFrame577(it) }.getOrNull()
                }
                val lightsFrame = lightsBytes?.let {
                    runCatching { CanSignalDecoder.decodeFrame963(it) }.getOrNull()
                }
                val doorFrame = doorBytes?.let {
                    runCatching { CanSignalDecoder.decodeFrame564(it) }.getOrNull()
                }

                val lightsUpdatedAtMs = snapshot.frameTimestampsMs[963] ?: 0L
                val powerUpdatedAtMs = snapshot.frameTimestampsMs[577] ?: 0L
                val exteriorLightsOn = lightsFrame?.let {
                    it.positionLamp || it.lowBeam || it.highBeam || it.frontFog || it.rearFog
                }
                val nextState = policy.update(
                    LightsExitReminderInput(
                        nowMs = nowMs,
                        enabled = settings.alertLightsLeftOnEnabled,
                        realVehicle = vehicle.providerMode == com.example.model.DataProviderMode.REAL,
                        powerDistributionStatus = powerFrame?.powerDistributionStatus,
                        powerFrameUpdatedAtMs = powerUpdatedAtMs,
                        exteriorLightsOn = exteriorLightsOn,
                        lightsFrameUpdatedAtMs = lightsUpdatedAtMs,
                        driverDoorOpen = doorFrame?.let {
                            it.doorFl == com.example.model.DoorOpenState.OPEN
                        },
                        // Field report confirms FLH_Actuator_Switch_Status: raw 1=locked.
                        // The existing decoder's legacy boolean is raw==0, so invert locally here
                        // without changing the shared CAN parser.
                        actuatorLocked = doorFrame?.flhActuatorLocked?.let { !it },
                        doorsFrameUpdatedAtMs = snapshot.frameTimestampsMs[564] ?: 0L
                    )
                )

                val wasConfirmed = previousState.level == LightsExitReminderLevel.CONFIRMED
                val isConfirmed = nextState.level == LightsExitReminderLevel.CONFIRMED
                val lightsFrameFresh = lightsUpdatedAtMs > 0L &&
                    nowMs >= lightsUpdatedAtMs && nowMs - lightsUpdatedAtMs <= 5_000L
                val powerFrameFresh = powerUpdatedAtMs > 0L &&
                    nowMs >= powerUpdatedAtMs && nowMs - powerUpdatedAtMs <= 5_000L
                val freshAllLightsOff = lightsFrameFresh && exteriorLightsOn == false
                val freshNewIgnition = powerFrameFresh &&
                    (powerFrame?.powerDistributionStatus?.let { it in 1..3 } == true)

                if (!wasConfirmed && isConfirmed) {
                    serviceScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            app.notificationEventRepository.upsertVehicleReminder(
                                eventKey = "vehicle:LIGHTS_LEFT_ON",
                                eventType = "LIGHTS_LEFT_ON",
                                title = "lights_on",
                                message = "تم تأكيد بقاء الإنارة الخارجية مضاءة بعد إطفاء السيارة.",
                                severity = "WARNING",
                                source = "CAN577+963+564_FACTORY_EXIT",
                                targetEntityId = "lighting",
                                nowMs = nowMs
                            )
                        }
                    }
                } else if (wasConfirmed && nextState.level == LightsExitReminderLevel.HIDDEN) {
                    // A hidden overlay is not proof that the lights are off. Keep the inbox event
                    // active when the source data is stale or unknown.
                    val terminalStatus = when {
                        !settings.alertLightsLeftOnEnabled -> "CANCELLED"
                        freshAllLightsOff -> "RESOLVED"
                        freshNewIgnition -> "CANCELLED"
                        else -> null
                    }
                    if (terminalStatus != null) {
                        serviceScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                app.notificationEventRepository.finishEvent(
                                    "vehicle:LIGHTS_LEFT_ON",
                                    terminalStatus,
                                    nowMs
                                )
                            }
                        }
                    }
                }

                val wasOverlayAttached = overlay.isAttached
                if (nextState != previousState || (nextState.isVisible && !wasOverlayAttached)) {
                    overlay.render(nextState)

                    if (nextState.isVisible && !wasOverlayAttached && overlay.isAttached) {
                        app.diagnostics.log(
                            "LightsExitReminder",
                            "INFO",
                            "Passive exit reminder attached at level " + nextState.level.name
                        )
                    } else if (!nextState.isVisible && previousState.isVisible) {
                        app.diagnostics.log(
                            "LightsExitReminder",
                            "INFO",
                            "Passive exit reminder cleared"
                        )
                    }
                    previousState = nextState
                }

                delay(500L)
            }
        }
    }

    private fun observeLogicRadioFallback() {
        val app = application as? QuickCockpitApplication ?: return
        serviceScope.launch {
            app.logicRepository.sourceChangedEvents.collect { evt ->
                if (evt.newSourceId == 0 && evt.extraCode == 4099) {
                    onEjectSignalDetected("Logic.onSourceChanged(0,4099)")
                }
            }
        }
    }

    private fun onUsbMediaMountedSignal(path: String?) {
        if (!isUsbMediaMountPath(path)) return
        val app = application as? QuickCockpitApplication ?: return
        val now = System.currentTimeMillis()
        if (!app.usbEjectGuardPolicy.onUsbMediaMounted(now)) {
            app.diagnostics.log(
                "UsbEjectGuardService",
                "INFO",
                "Ignored USB mount at $path because launcher was not the recent active app"
            )
            return
        }

        app.diagnostics.log(
            "UsbEjectGuardService",
            "INFO",
            "USB media mounted at $path; restoring launcher USB tab"
        )
        usbInsertionRecoveryJob?.cancel()
        usbInsertionAutoPauseJob?.cancel()
        usbInsertionRecoveryJob = serviceScope.launch {
            bringLauncherToFront(openUsbMedia = true)
            var firstAutoplaySuppressionAttempt = true

            fun observeFactoryAutoplay() {
                if (!app.usbMediaRepository.state.value.serviceBound ||
                    usbInsertionAutoPauseJob?.isActive == true
                ) return
                val forceInitialPause = firstAutoplaySuppressionAttempt
                firstAutoplaySuppressionAttempt = false
                usbInsertionAutoPauseJob = serviceScope.launch(Dispatchers.IO) {
                    if (!forceInitialPause) {
                        val factoryStopped = app.usbMediaRepository.isFactoryPlaybackStoppedForLocal()
                        if (factoryStopped == true || !app.usbEjectGuardPolicy.isUsbMediaReturnPending()) return@launch
                    } else if (!app.usbEjectGuardPolicy.isUsbMediaReturnPending()) {
                        return@launch
                    }

                    // Send PAUSE immediately on insertion even if the factory has not started yet.
                    // Subsequent polls only issue another PAUSE when AIDL reports playback.
                    delay(100L)
                    val stopped = app.usbMediaRepository.suppressFactoryAutoplayAfterUsbInsertion {
                        app.usbEjectGuardPolicy.isUsbMediaReturnPending()
                    }
                    val insertionStillPending = app.usbEjectGuardPolicy.isUsbMediaReturnPending()
                    if (stopped || insertionStillPending) {
                        app.diagnostics.log(
                            "UsbEjectGuardService",
                            if (stopped) "INFO" else "WARN",
                            if (stopped) "Factory USB auto-play paused after launcher recovery"
                            else "Factory USB auto-play could not be confirmed stopped after insertion"
                        )
                    }
                }
            }

            observeFactoryAutoplay()
            var retryIndex = 0
            while (app.usbEjectGuardPolicy.isUsbMediaReturnPending()) {
                val delayMs = if (retryIndex < USB_INSERTION_RETRY_DELAYS_MS.size) {
                    USB_INSERTION_RETRY_DELAYS_MS[retryIndex]
                } else {
                    500L
                }
                delay(delayMs)
                if (!app.usbEjectGuardPolicy.isUsbMediaReturnPending()) break
                if (!app.usbEjectGuardPolicy.isForeground) {
                    bringLauncherToFront(openUsbMedia = true)
                }
                observeFactoryAutoplay()
                retryIndex += 1
            }
        }
    }

    private fun onEjectSignalDetected(reason: String) {
        val app = application as? QuickCockpitApplication ?: return
        val now = System.currentTimeMillis()
        if (!app.usbEjectGuardPolicy.shouldRecoverOnUsbEject(now)) {
            app.diagnostics.log("UsbEjectGuardService", "INFO", "Ignored $reason (launcher not recent or external app active)")
            return
        }
        if (recoveryJob?.isActive == true) return
        app.diagnostics.log("UsbEjectGuardService", "INFO", "Armed launcher recovery for $reason")

        recoveryJob = serviceScope.launch {
            delay(FIRST_DELAY_MS)
            val t1 = System.currentTimeMillis()
            if (!app.usbEjectGuardPolicy.isForeground && app.usbEjectGuardPolicy.shouldRecoverOnUsbEject(t1)) {
                bringLauncherToFront()
            }
            delay(RETRY_DELTA_MS)
            val t2 = System.currentTimeMillis()
            if (!app.usbEjectGuardPolicy.isForeground && app.usbEjectGuardPolicy.shouldRecoverOnUsbEject(t2)) {
                bringLauncherToFront()
            }
        }
    }

    private fun bringLauncherToFront(openUsbMedia: Boolean = false) {
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                if (openUsbMedia) putExtra(MainActivity.EXTRA_OPEN_USB_MEDIA, true)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
            }
            startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    override fun onDestroy() {
        recoveryJob?.cancel()
        usbInsertionRecoveryJob?.cancel()
        usbInsertionAutoPauseJob?.cancel()
        lightsExitReminderJob?.cancel()
        lightsExitReminderOverlay?.hide()
        lightsExitReminderOverlay = null
        if (mediaReceiverRegistered || usbReceiverRegistered) {
            try {
                unregisterReceiver(ejectReceiver)
            } catch (_: Throwable) {
            }
        }
        serviceScope.cancel()
        super.onDestroy()
    }
}
