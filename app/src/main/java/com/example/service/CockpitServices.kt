package com.example.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ImageView
import com.example.MainActivity
import com.example.R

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
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    fun triggerHome() = performGlobalAction(GLOBAL_ACTION_HOME)
    fun triggerBack() = performGlobalAction(GLOBAL_ACTION_BACK)
    fun triggerRecents() = performGlobalAction(GLOBAL_ACTION_RECENTS)
}

/**
 * Smart floating return-to-launcher button.
 * Only visible outside Quick Cockpit when owner enables it and SYSTEM_ALERT_WINDOW is granted;
 * automatically hides whenever Quick Cockpit is in the foreground, in reverse gear, or in a call.
 */
class FloatingReturnService : Service() {
    companion object {
        const val ACTION_SET_HIDDEN = "com.example.FLOATING_SET_HIDDEN"
        const val EXTRA_HIDDEN = "hidden"
    }

    private var windowManager: WindowManager? = null
    private var buttonView: ImageView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        val img = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher_round)
            alpha = 0.88f
            setPadding(8, 8, 8, 8)
            visibility = View.GONE // Starts hidden until explicitly shown outside launcher
            contentDescription = "العودة إلى واجهة Quick Cockpit"
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            106,
            106,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 16
            y = 110
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        img.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX - (event.rawX - downX).toInt()
                    params.y = startY + (event.rawY - downY).toInt()
                    try {
                        windowManager?.updateViewLayout(img, params)
                    } catch (_: Throwable) {
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (kotlin.math.abs(event.rawX - downX) < 12f && kotlin.math.abs(event.rawY - downY) < 12f) {
                        val homeIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        }
                        startActivity(homeIntent)
                    }
                    true
                }
                else -> false
            }
        }

        try {
            windowManager?.addView(img, params)
            buttonView = img
        } catch (_: Throwable) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SET_HIDDEN) {
            val hidden = intent.getBooleanExtra(EXTRA_HIDDEN, false)
            buttonView?.visibility = if (hidden) View.GONE else View.VISIBLE
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        try {
            buttonView?.let { windowManager?.removeView(it) }
        } catch (_: Throwable) {
        }
        buttonView = null
        super.onDestroy()
    }
}
