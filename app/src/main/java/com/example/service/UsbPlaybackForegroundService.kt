package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.model.AppLanguage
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
        val language = intent?.getStringExtra(EXTRA_LANGUAGE)
            ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
            ?: AppLanguage.EN
        val appLanguageContext = localizedContext(language)
        ensureChannel(appLanguageContext, language)
        startForeground(
            NOTIFICATION_ID,
            buildNotification(intent?.action == ACTION_PAUSED, appLanguageContext, language)
        )
        return START_NOT_STICKY
    }

    private fun localizedContext(language: AppLanguage): Context {
        val locale = when (language) {
            AppLanguage.AR -> java.util.Locale("ar")
            AppLanguage.FA -> java.util.Locale("fa")
            AppLanguage.EN -> java.util.Locale("en")
        }
        @Suppress("DEPRECATION")
        val configuration = Configuration(resources.configuration).apply {
            this.locale = locale
            setLayoutDirection(locale)
        }
        return createConfigurationContext(configuration)
    }

    private fun ensureChannel(appLanguageContext: Context, language: AppLanguage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                channelId(language),
                appLanguageContext.getString(R.string.usb_playback_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = appLanguageContext.getString(R.string.usb_playback_channel_description)
                setSound(null, null)
                enableVibration(false)
            }
        )
    }

    private fun buildNotification(paused: Boolean, appLanguageContext: Context, language: AppLanguage) =
        NotificationCompat.Builder(this, channelId(language))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(appLanguageContext.getString(R.string.app_name))
            .setContentText(
                appLanguageContext.getString(
                    if (paused) R.string.usb_playback_notification_paused
                    else R.string.usb_playback_notification_playing
                )
            )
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
        private fun channelId(language: AppLanguage): String = CHANNEL_ID + "_" + language.name.lowercase(java.util.Locale.ROOT)
        private const val NOTIFICATION_ID = 1501
        private const val ACTION_PAUSED = "com.example.action.USB_PLAYBACK_PAUSED"
        private const val ACTION_STOP = "com.example.action.USB_PLAYBACK_STOP"
        private const val EXTRA_LANGUAGE = "com.example.extra.USB_PLAYBACK_LANGUAGE"

        fun start(context: Context, language: AppLanguage = AppLanguage.EN) = dispatch(context, null, language)

        fun update(context: Context, isPlaying: Boolean, language: AppLanguage = AppLanguage.EN) =
            dispatch(context, if (isPlaying) null else ACTION_PAUSED, language)

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, UsbPlaybackForegroundService::class.java)) }
        }

        private fun dispatch(context: Context, action: String?, language: AppLanguage? = null) {
            val intent = Intent(context, UsbPlaybackForegroundService::class.java)
            if (action != null) intent.action = action
            if (language != null) intent.putExtra(EXTRA_LANGUAGE, language.name)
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
