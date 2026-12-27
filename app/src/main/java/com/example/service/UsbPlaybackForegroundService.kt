package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Keeps Quick Cockpit's own MediaPlayer process important while USB music is active.
 * This private service does not bind to, stop, or control the ZhongHong factory player.
 */
class UsbPlaybackForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(true)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        ensureChannel()
        startForeground(NOTIFICATION_ID, buildNotification(intent?.action == ACTION_PAUSED))
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "USB music playback",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Quick Cockpit USB music playback status"
                    setSound(null, null)
                    enableVibration(false)
                }
            )
        }
    }

    private fun buildNotification(paused: Boolean) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(if (paused) "USB music paused" else "USB music playing")
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    NOTIFICATION_ID,
                    Intent(this, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    ),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    companion object {
        private const val CHANNEL_ID = "quick_cockpit_usb_playback"
        private const val NOTIFICATION_ID = 1501
        private const val ACTION_PAUSED = "com.example.action.USB_PLAYBACK_PAUSED"
        private const val ACTION_STOP = "com.example.action.USB_PLAYBACK_STOP"

        fun start(context: Context) = dispatch(context, null)

        fun update(context: Context, isPlaying: Boolean) =
            dispatch(context, if (isPlaying) null else ACTION_PAUSED)

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, UsbPlaybackForegroundService::class.java)) }
        }

        private fun dispatch(context: Context, action: String?) {
            val intent = Intent(context, UsbPlaybackForegroundService::class.java)
            if (action != null) intent.action = action
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}
