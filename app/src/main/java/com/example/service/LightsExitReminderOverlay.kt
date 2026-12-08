package com.example.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView

/**
 * Passive, touch-through reminder displayed over the factory clock after shutdown.
 * It never requests focus, intercepts touch, wakes the display, or plays audio.
 */
internal class LightsExitReminderOverlay(
    private val context: Context
) {
    companion object {
        private const val TAG = "LightsExitReminderOverlay"
    }

    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager

    private var card: TextView? = null
    private var attached = false

    fun render(state: LightsExitReminderState) {
        if (!state.isVisible) {
            hide()
            return
        }

        val text = when (state.level) {
            LightsExitReminderLevel.CONFIRMED -> {
                if (state.driverDoorOpened) {
                    "⚠  الأضواء ما زالت مشتعلة\nأطفئها قبل قفل السيارة"
                } else {
                    "⚠  الأضواء ما زالت مشتعلة\nأطفئها قبل مغادرة السيارة"
                }
            }
            LightsExitReminderLevel.VERIFY -> {
                if (state.driverDoorOpened) {
                    "⚠  تأكّد من إطفاء الأضواء\nقبل قفل السيارة"
                } else {
                    "⚠  تأكّد من إطفاء الأضواء\nقبل مغادرة السيارة"
                }
            }
            LightsExitReminderLevel.HIDDEN -> return
        }

        val existing = card
        if (attached && existing != null) {
            existing.text = text
            existing.contentDescription = text.replace("\n", " ")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            Log.w(TAG, "Overlay permission is not granted; exit reminder remains inactive")
            return
        }

        val density = context.resources.displayMetrics.density
        fun dp(value: Float): Int = (value * density).toInt().coerceAtLeast(1)

        val view = TextView(context).apply {
            this.text = text
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            textDirection = View.TEXT_DIRECTION_RTL
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            maxLines = 2
            setLineSpacing(dp(2f).toFloat(), 1f)
            setPadding(dp(18f), dp(12f), dp(18f), dp(12f))
            isClickable = false
            isFocusable = false
            contentDescription = text.replace("\n", " ")
            background = GradientDrawable().apply {
                setColor(Color.argb(238, 15, 23, 42))
                setStroke(dp(1.5f), Color.rgb(245, 190, 75))
                cornerRadius = dp(15f).toFloat()
            }
            elevation = dp(5f).toFloat()
        }

        val screenWidth = context.resources.displayMetrics.widthPixels
        val width = (screenWidth * 0.88f).toInt()
            .coerceAtMost(screenWidth - dp(24f))
            .coerceAtLeast(dp(260f))
        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_SYSTEM_ALERT
        }

        val params = WindowManager.LayoutParams(
            width,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(18f)
            windowAnimations = 0
        }

        try {
            windowManager?.addView(view, params)
            card = view
            attached = true
        } catch (first: Throwable) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                try {
                    @Suppress("DEPRECATION")
                    params.type = WindowManager.LayoutParams.TYPE_PHONE
                    windowManager?.addView(view, params)
                    card = view
                    attached = true
                    return
                } catch (fallback: Throwable) {
                    Log.w(TAG, "Could not attach system-alert or phone overlay", fallback)
                }
            } else {
                Log.w(TAG, "Could not attach application overlay", first)
            }
        }
    }

    fun hide() {
        val current = card
        if (current != null && attached) {
            try {
                windowManager?.removeView(current)
            } catch (_: Throwable) {
            }
        }
        card = null
        attached = false
    }
}
