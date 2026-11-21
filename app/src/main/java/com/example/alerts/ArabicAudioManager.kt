package com.example.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import com.example.R
import com.example.model.AlertType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

enum class ArabicAudioClip(val rawResId: Int, val labelAr: String) {
    GREETING_ISMAIL(R.raw.alert_greeting_ismail, "مرحباً إسماعيل"),
    DOOR_FL(R.raw.alert_door_fl, "انتبه، الباب الأمامي الأيسر مفتوح"),
    DOOR_FR(R.raw.alert_door_fr, "انتبه، الباب الأمامي الأيمن مفتوح"),
    DOOR_RL(R.raw.alert_door_rl, "انتبه، الباب الخلفي الأيسر مفتوح"),
    DOOR_RR(R.raw.alert_door_rr, "انتبه، الباب الخلفي الأيمن مفتوح"),
    TRUNK_OPEN(R.raw.alert_trunk_open, "انتبه، الصندوق مفتوح"),
    HANDBRAKE(R.raw.alert_handbrake, "انتبه، فرامل اليد مفعّلة"),
    TPMS_PRESSURE(R.raw.alert_tpms_pressure, "انتبه، ضغط أحد الإطارات منخفض"),
    TPMS_SENSOR(R.raw.alert_tpms_sensor, "انتبه، يوجد خلل في حساس ضغط الإطارات"),
    LIGHTS_ON(R.raw.alert_lights_on, "انتبه، الأضواء ما زالت تعمل"),
    REMOTE_KEY(R.raw.alert_remote_key, "تنبيه، السيارة قد تكون في وضع التشغيل والريموت خارجها");

    companion object {
        fun forAlertType(type: AlertType): ArabicAudioClip? = when (type) {
            AlertType.DOOR_FL_OPEN -> DOOR_FL
            AlertType.DOOR_FR_OPEN -> DOOR_FR
            AlertType.DOOR_RL_OPEN -> DOOR_RL
            AlertType.DOOR_RR_OPEN -> DOOR_RR
            AlertType.TRUNK_OPEN -> TRUNK_OPEN
            AlertType.HANDBRAKE_WHILE_MOVING -> HANDBRAKE
            AlertType.TPMS_LOW_PRESSURE, AlertType.TPMS_HIGH_PRESSURE, AlertType.TPMS_LEAK -> TPMS_PRESSURE
            AlertType.TPMS_SENSOR_ERROR, AlertType.TPMS_LOW_BATTERY -> TPMS_SENSOR
            AlertType.LIGHTS_LEFT_ON -> LIGHTS_ON
            AlertType.REMOTE_KEY_LEFT_EXPERIMENTAL -> REMOTE_KEY
            else -> null
        }
    }
}

/**
 * Plays local bundled Arabic alert recordings with transient audio-focus ducking.
 * Never permanently steals audio focus or leaves media muted.
 */
class ArabicAudioManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val audioManager: AudioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private var activePlayer: MediaPlayer? = null
    private var activeFocusRequest: AudioFocusRequest? = null

    fun playClip(clip: ArabicAudioClip, volumePercent: Int) {
        scope.launch(Dispatchers.Main) {
            releasePlayerAndFocus()
            val vol = (volumePercent.coerceIn(0, 100) / 100f)
            requestTransientDuckFocus()
            try {
                val mp = MediaPlayer.create(context, clip.rawResId)
                if (mp == null) {
                    abandonFocus()
                    return@launch
                }
                activePlayer = mp
                mp.setVolume(vol, vol)
                mp.setOnCompletionListener {
                    releasePlayerAndFocus()
                }
                mp.setOnErrorListener { _, _, _ ->
                    releasePlayerAndFocus()
                    true
                }
                mp.start()
            } catch (_: Throwable) {
                releasePlayerAndFocus()
            }
        }
    }

    private fun requestTransientDuckFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .build()
                activeFocusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (_: Throwable) {
        }
    }

    private fun abandonFocus() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                activeFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        } catch (_: Throwable) {
        }
    }

    fun releasePlayerAndFocus() {
        try {
            activePlayer?.stop()
        } catch (_: Throwable) {
        }
        try {
            activePlayer?.release()
        } catch (_: Throwable) {
        }
        activePlayer = null
        abandonFocus()
    }
}
