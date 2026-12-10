package com.example.service

import android.accessibilityservice.AccessibilityService
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.QuickCockpitApplication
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        // HOME intent remains primary startup; optional soft warm-up if configured
    }
}

class CockpitAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        var instance: CockpitAccessibilityService? = null
            private set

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

        /** Returns false when the system service is not currently connected. */
        fun performBack(): Boolean = instance?.triggerBack() == true
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (event.packageName?.toString() != UsbMediaRepository.SERVICE_PKG) return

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
    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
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
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isConnected = true
    }

    override fun onListenerDisconnected() {
        isConnected = false
        super.onListenerDisconnected()
    }
}

data class FloatingReturnPolicyState(
    val enabled: Boolean = false,
    val launcherForeground: Boolean = true,
    val hasWindowFocus: Boolean = true,
    val inReverse: Boolean = false,
    val inActiveCall: Boolean = false,
    val reverseExitGraceActive: Boolean = false
) {
    // Window focus can be taken by transient system UI (for example, the volume panel).
    // It must not control visibility once the launcher has actually moved to the background.
    val shouldBeVisible: Boolean
        get() = enabled && !launcherForeground && !inReverse && !inActiveCall && !reverseExitGraceActive
}

object FloatingReturnController {
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var reverseExitGraceJob: Job? = null
    @Volatile
    var reverseExitGraceMs: Long = 2_200L

    private val _state = MutableStateFlow(FloatingReturnPolicyState())
    val state = _state.asStateFlow()

    fun update(
        enabled: Boolean? = null,
        launcherForeground: Boolean? = null,
        hasWindowFocus: Boolean? = null,
        inReverse: Boolean? = null,
        inActiveCall: Boolean? = null
    ) {
        val prevReverse = _state.value.inReverse
        val nextReverse = inReverse ?: prevReverse
        var graceActive = _state.value.reverseExitGraceActive

        if (nextReverse) {
            reverseExitGraceJob?.cancel()
            graceActive = false
        } else if (prevReverse && !nextReverse) {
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
                launcherForeground = launcherForeground ?: cur.launcherForeground,
                hasWindowFocus = hasWindowFocus ?: cur.hasWindowFocus,
                inReverse = nextReverse,
                inActiveCall = inActiveCall ?: cur.inActiveCall,
                reverseExitGraceActive = if (nextReverse) false else graceActive
            )
        }
    }

    fun reset() {
        reverseExitGraceJob?.cancel()
        reverseExitGraceJob = null
        _state.value = FloatingReturnPolicyState()
    }
}

/**
 * Thin circular hold indicator drawn over the floating button while a long press is being
 * recognized. Progress is reset immediately when the gesture is cancelled or becomes a drag.
 */
private class FloatingHoldProgressDrawable(
    strokeWidthPx: Float,
    color: Int
) : Drawable() {
    private val boundsRect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = strokeWidthPx.coerceAtLeast(1f)
        this.color = color
    }

    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        if (progress <= 0f) return
        val bounds = bounds
        val inset = paint.strokeWidth / 2f + 2f
        boundsRect.set(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset
        )
        if (boundsRect.width() > 0f && boundsRect.height() > 0f) {
            canvas.drawArc(boundsRect, -90f, progress * 360f, false, paint)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Android graphics API")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

internal enum class FloatingReturnGestureOutcome {
    NONE,
    TAP,
    LONG_PRESS,
    DRAG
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
 * Smart floating navigation button.
 * It appears only after the launcher leaves the foreground and remains suppressed during
 * reverse gear, active calls, and the reverse-exit grace period. A tap performs Android Back;
 * a long press preserves the existing return-to-Quick-Cockpit action; dragging only repositions it.
 */
class FloatingReturnService : Service() {
    companion object {
        private const val SHOW_DEBOUNCE_MS = 500L
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var debounceJob: Job? = null
    private var snapAnimator: ValueAnimator? = null
    private var holdProgressAnimator: ValueAnimator? = null
    private var holdProgressDrawable: FloatingHoldProgressDrawable? = null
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val density = resources.displayMetrics.density
        val sizePx = (52f * density).toInt().coerceIn(72, 128)
        val padPx = (8f * density).toInt()
        val marginPx = (12f * density).toInt()

        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(225, 16, 26, 46))
            setStroke((1.5f * density).toInt().coerceAtLeast(1), Color.argb(210, 56, 189, 248))
        }

        gestureTracker = FloatingReturnGestureTracker(
            ViewConfiguration.get(this).scaledTouchSlop.toFloat()
        )

        val holdProgress = FloatingHoldProgressDrawable(
            strokeWidthPx = 2f * density,
            color = Color.WHITE
        )
        holdProgressDrawable = holdProgress

        val img = ImageView(this).apply {
            setImageDrawable(createFloatingNavigationGlyph(density))
            setForeground(holdProgress)
            background = pillBg
            alpha = 0.92f
            setPadding(padPx, padPx, padPx, padPx)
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

        val screenWidth = resources.displayMetrics.widthPixels.coerceAtLeast(sizePx + marginPx * 2)
        val screenHeight = resources.displayMetrics.heightPixels.coerceAtLeast(sizePx + marginPx * 2)

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - sizePx - marginPx
            y = (screenHeight * 0.24f).toInt().coerceIn(marginPx, screenHeight - sizePx - marginPx)
        }
        layoutParams = params

        img.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    cancelPendingLongPress()
                    snapAnimator?.cancel()
                    activePointerId = event.getPointerId(0)
                    gestureDownRawX = event.rawX
                    gestureDownRawY = event.rawY
                    gestureStartLayoutX = params.x
                    gestureStartLayoutY = params.y
                    gestureTracker?.begin(gestureDownRawX, gestureDownRawY)
                    img.animate().cancel()
                    img.alpha = 1f
                    img.scaleX = 0.96f
                    img.scaleY = 0.96f
                    scheduleLongPress(img)
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val pointerIndex = event.findPointerIndex(activePointerId)
                    if (pointerIndex < 0) {
                        val wasDragging = gestureTracker?.isDragging == true
                        cancelTouchGesture(img)
                        if (wasDragging) snapToNearestEdge(img, params, sizePx, marginPx)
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
                        val curW = resources.displayMetrics.widthPixels.coerceAtLeast(sizePx + marginPx * 2)
                        val curH = resources.displayMetrics.heightPixels.coerceAtLeast(sizePx + marginPx * 2)
                        params.x = (gestureStartLayoutX + (rawX - gestureDownRawX).toInt())
                            .coerceIn(0, curW - sizePx)
                        params.y = (gestureStartLayoutY + (rawY - gestureDownRawY).toInt())
                            .coerceIn(marginPx, curH - sizePx - marginPx)
                        updateButtonLayout(img, params)
                    }
                    true
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    // Multi-touch is intentionally ignored to prevent accidental navigation.
                    val wasDragging = gestureTracker?.isDragging == true
                    cancelTouchGesture(img)
                    if (wasDragging) snapToNearestEdge(img, params, sizePx, marginPx)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    cancelPendingLongPress()
                    img.alpha = 0.92f
                    restoreButtonScale(img)
                    when (gestureTracker?.finish() ?: FloatingReturnGestureOutcome.NONE) {
                        FloatingReturnGestureOutcome.TAP -> performBackAction()
                        FloatingReturnGestureOutcome.DRAG ->
                            snapToNearestEdge(img, params, sizePx, marginPx)
                        FloatingReturnGestureOutcome.LONG_PRESS,
                        FloatingReturnGestureOutcome.NONE -> Unit
                    }
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                    true
                }

                MotionEvent.ACTION_CANCEL,
                MotionEvent.ACTION_POINTER_UP -> {
                    val wasDragging = gestureTracker?.isDragging == true
                    cancelTouchGesture(img)
                    if (wasDragging) snapToNearestEdge(img, params, sizePx, marginPx)
                    true
                }

                else -> true
            }
        }

        try {
            windowManager?.addView(img, params)
            buttonView = img
            observeController()
        } catch (_: Throwable) {
            stopSelf()
        }
    }

    private fun createFloatingNavigationGlyph(density: Float): LayerDrawable {
        val backArrow = requireNotNull(
            ContextCompat.getDrawable(this, R.drawable.ic_floating_back)
        ).mutate()
        val homeBadgeBackground = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.rgb(25, 89, 145))
            setStroke((1.2f * density).toInt().coerceAtLeast(1), Color.WHITE)
        }
        val homeBadgeIcon = requireNotNull(
            ContextCompat.getDrawable(this, R.drawable.ic_floating_home_badge)
        ).mutate()

        val badgeSize = (18f * density).toInt().coerceAtLeast(16)
        val badgeIconSize = (10f * density).toInt().coerceAtLeast(9)
        val badgeInset = (1f * density).toInt().coerceAtLeast(1)
        val iconInset = badgeInset + (badgeSize - badgeIconSize) / 2

        return LayerDrawable(arrayOf(backArrow, homeBadgeBackground, homeBadgeIcon)).apply {
            setLayerSize(1, badgeSize, badgeSize)
            setLayerGravity(1, Gravity.BOTTOM or Gravity.END)
            setLayerInset(1, 0, 0, badgeInset, badgeInset)

            setLayerSize(2, badgeIconSize, badgeIconSize)
            setLayerGravity(2, Gravity.BOTTOM or Gravity.END)
            setLayerInset(2, 0, 0, iconInset, iconInset)
        }
    }

    private fun scheduleLongPress(view: ImageView) {
        cancelPendingLongPress()
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ViewConfiguration.getLongPressTimeout().toLong()
            interpolator = LinearInterpolator()
            addUpdateListener { animation ->
                holdProgressDrawable?.progress = animation.animatedValue as Float
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    // cancel() also dispatches onAnimationEnd; identity prevents a cancelled
                    // gesture from being mistaken for a completed long press.
                    if (holdProgressAnimator !== animation) return
                    holdProgressAnimator = null
                    holdProgressDrawable?.progress = 0f
                    if (gestureTracker?.triggerLongPress() == true) {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        view.animate().cancel()
                        view.animate()
                            .scaleX(0.90f)
                            .scaleY(0.90f)
                            .setDuration(110L)
                            .withEndAction {
                                view.animate().scaleX(1f).scaleY(1f).setDuration(100L).start()
                            }
                            .start()
                        returnToLauncher()
                    }
                }
            })
        }
        holdProgressAnimator = animator
        animator.start()
    }

    private fun cancelPendingLongPress() {
        val animator = holdProgressAnimator
        holdProgressAnimator = null
        animator?.cancel()
        holdProgressDrawable?.progress = 0f
    }

    private fun cancelTouchGesture(view: ImageView) {
        cancelPendingLongPress()
        gestureTracker?.cancel()
        activePointerId = MotionEvent.INVALID_POINTER_ID
        view.alpha = 0.92f
        restoreButtonScale(view)
    }

    private fun restoreButtonScale(view: View) {
        view.animate().cancel()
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
        if (!CockpitAccessibilityService.performBack()) {
            (application as? QuickCockpitApplication)?.diagnostics?.log(
                "FloatingReturnService",
                "WARN",
                "Back action unavailable: CockpitAccessibilityService is not connected"
            )
            Toast.makeText(
                this,
                "خدمة الرجوع غير متاحة. فعّل خدمة Quick Cockpit من إعدادات إمكانية الوصول.",
                Toast.LENGTH_LONG
            ).show()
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

    private fun snapToNearestEdge(
        view: View,
        params: WindowManager.LayoutParams,
        sizePx: Int,
        marginPx: Int
    ) {
        val screenWidth = resources.displayMetrics.widthPixels.coerceAtLeast(sizePx + marginPx * 2)
        val center = params.x + sizePx / 2
        val targetX = if (center < screenWidth / 2) marginPx else (screenWidth - sizePx - marginPx)
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                try {
                    if (view.isAttachedToWindow) {
                        windowManager?.updateViewLayout(view, params)
                    }
                } catch (_: Throwable) {
                }
            }
            start()
        }
    }

    private fun observeController() {
        serviceScope.launch {
            FloatingReturnController.state
                .map { it.shouldBeVisible }
                .distinctUntilChanged()
                .collect { allowShow ->
                    debounceJob?.cancel()
                    if (!allowShow) {
                        // Safety-critical hide transitions are immediate.
                        buttonView?.visibility = View.GONE
                    } else {
                        debounceJob = serviceScope.launch {
                            delay(SHOW_DEBOUNCE_MS)
                            buttonView?.visibility = if (FloatingReturnController.state.value.shouldBeVisible) {
                                View.VISIBLE
                            } else {
                                View.GONE
                            }
                        }
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onDestroy() {
        debounceJob?.cancel()
        cancelPendingLongPress()
        gestureTracker?.cancel()
        holdProgressDrawable?.progress = 0f
        holdProgressDrawable = null
        snapAnimator?.cancel()
        serviceScope.cancel()
        try {
            buttonView?.let { windowManager?.removeView(it) }
        } catch (_: Throwable) {
        }
        buttonView = null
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
        private val USB_INSERTION_RETRY_DELAYS_MS = longArrayOf(350L, 600L, 900L, 1_300L, 1_800L)
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recoveryJob: Job? = null
    private var usbInsertionRecoveryJob: Job? = null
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
        usbInsertionRecoveryJob = serviceScope.launch {
            bringLauncherToFront(openUsbMedia = true)
            for (delayMs in USB_INSERTION_RETRY_DELAYS_MS) {
                delay(delayMs)
                if (!app.usbEjectGuardPolicy.isUsbMediaReturnPending()) break
                if (!app.usbEjectGuardPolicy.isForeground) {
                    bringLauncherToFront(openUsbMedia = true)
                }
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
