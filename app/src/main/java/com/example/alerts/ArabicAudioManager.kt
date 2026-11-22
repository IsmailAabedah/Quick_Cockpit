package com.example.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.R
import com.example.model.AlertType
import com.example.vehicle.DiagnosticCenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

enum class ArabicTtsStatus {
    INITIALIZING,
    READY_ARABIC,
    FALLBACK_TONE_ONLY
}

enum class ArabicAudioClip(
    val rawResId: Int,
    val labelAr: String,
    val spokenTextAr: String = labelAr
) {
    GREETING_ISMAIL(R.raw.alert_greeting_ismail, "مرحباً بك، أتمنى لك قيادة آمنة", "مرحباً بك، أتمنى لك قيادة آمنة"),
    DOOR_FL(R.raw.alert_door_fl, "انتبه، الباب الأمامي الأيسر مفتوح"),
    DOOR_FR(R.raw.alert_door_fr, "انتبه، الباب الأمامي الأيمن مفتوح"),
    DOOR_RL(R.raw.alert_door_rl, "انتبه، الباب الخلفي الأيسر مفتوح"),
    DOOR_RR(R.raw.alert_door_rr, "انتبه، الباب الخلفي الأيمن مفتوح"),
    TRUNK_OPEN(R.raw.alert_trunk_open, "انتبه، صندوق الأمتعة مفتوح"),
    HANDBRAKE(R.raw.alert_handbrake, "انتبه، فرامل اليد مفعّلة أثناء القيادة"),
    TPMS_PRESSURE(R.raw.alert_tpms_pressure, "انتبه، ضغط أحد الإطارات غير طبيعي"),
    TPMS_SENSOR(R.raw.alert_tpms_sensor, "انتبه، يوجد تنبيه في حساس ضغط الإطارات"),
    LIGHTS_ON(R.raw.alert_lights_on, "انتبه، الأضواء الخارجية ما زالت تعمل"),
    REMOTE_KEY(R.raw.alert_remote_key, "تنبيه، السيارة في وضع التشغيل والمفتاح خارجها"),
    DRIVER_SEATBELT(R.raw.alert_driver_seatbelt, "يرجى ربط حزام أمان السائق"),
    DANGER_DOOR_MOVING(R.raw.alert_danger_door_moving, "تحذير، أحد الأبواب مفتوح أثناء التحرك"),
    DANGER_TRUNK_MOVING(R.raw.alert_danger_trunk_moving, "تحذير، صندوق الأمتعة مفتوح أثناء التحرك"),
    DANGER_SEATBELT_MOVING(R.raw.alert_danger_seatbelt_moving, "تحذير، يرجى ربط حزام الأمان أثناء القيادة"),
    OVERSPEED(R.raw.alert_overspeed, "تنبيه، تم تجاوز السرعة المحددة");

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
            AlertType.DRIVER_SEATBELT_UNBUCKLED -> DRIVER_SEATBELT
            AlertType.DANGEROUS_DOOR_WHILE_MOVING -> DANGER_DOOR_MOVING
            AlertType.DANGEROUS_TRUNK_WHILE_MOVING -> DANGER_TRUNK_MOVING
            AlertType.DANGEROUS_SEATBELT_WHILE_MOVING -> DANGER_SEATBELT_MOVING
            AlertType.OVERSPEED -> OVERSPEED
            else -> null
        }
    }
}

/**
 * Provides genuine offline Arabic spoken alerts using bundled normalized Arabic speech clips
 * stored directly in res/raw/ so voice warnings always speak clearly on head units lacking an
 * Android Arabic TTS voice pack, with transient audio-focus ducking for music playback.
 */
class ArabicAudioManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val diagnostics: DiagnosticCenter? = null
) {
    private val audioManager: AudioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private val _ttsStatus = MutableStateFlow(ArabicTtsStatus.READY_ARABIC)
    val ttsStatus: StateFlow<ArabicTtsStatus> = _ttsStatus.asStateFlow()

    @Volatile
    private var tts: TextToSpeech? = null
    @Volatile
    var playClipCalls: Int = 0
        private set
    private var systemArabicTtsAvailable = false
    private var activePlayer: MediaPlayer? = null
    private var activeFocusRequest: AudioFocusRequest? = null

    init {
        initTtsSafe()
    }

    private fun initTtsSafe() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status != TextToSpeech.SUCCESS) {
                    systemArabicTtsAvailable = false
                    diagnostics?.log("ArabicAudioManager", "INFO", "Using bundled offline Arabic voice clips (system TTS status=$status)")
                    return@TextToSpeech
                }
                val engine = tts ?: return@TextToSpeech
                val arLocale = Locale("ar")
                val avail = try {
                    engine.isLanguageAvailable(arLocale)
                } catch (_: Throwable) {
                    TextToSpeech.LANG_NOT_SUPPORTED
                }
                if (avail >= TextToSpeech.LANG_AVAILABLE) {
                    engine.language = arLocale
                    engine.setSpeechRate(0.95f)
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) {
                            abandonFocus()
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            abandonFocus()
                        }
                        override fun onError(utteranceId: String?, errorCode: Int) {
                            abandonFocus()
                        }
                    })
                    systemArabicTtsAvailable = true
                    diagnostics?.log("ArabicAudioManager", "INFO", "Bundled offline Arabic voice + system Arabic TTS ready")
                } else {
                    systemArabicTtsAvailable = false
                    diagnostics?.log("ArabicAudioManager", "INFO", "System Arabic TTS unavailable (code=$avail); bundled offline Arabic voice clips active")
                }
                _ttsStatus.value = ArabicTtsStatus.READY_ARABIC
            }
        } catch (t: Throwable) {
            systemArabicTtsAvailable = false
            _ttsStatus.value = ArabicTtsStatus.READY_ARABIC
            diagnostics?.log("ArabicAudioManager", "INFO", "Using bundled offline Arabic voice clips (${t.message})")
        }
    }

    fun playClip(clip: ArabicAudioClip, volumePercent: Int) {
        playClipCalls++
        scope.launch(Dispatchers.Main) {
            releasePlayerAndFocus()
            val vol = (volumePercent.coerceIn(0, 100) / 100f)
            requestTransientDuckFocus()

            // Play the pre-bundled offline Arabic spoken clip first so every alert speaks genuine Arabic
            // deterministically without depending on device TTS voice downloads.
            if (playRawClipInternal(clip.rawResId, vol)) {
                return@launch
            }

            // Secondary fallback to Android Arabic TTS only if raw playback fails
            val engine = tts
            if (systemArabicTtsAvailable && engine != null) {
                try {
                    val params = Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol)
                    }
                    if (engine.speak(clip.spokenTextAr, TextToSpeech.QUEUE_FLUSH, params, UUID.randomUUID().toString()) == TextToSpeech.SUCCESS) {
                        return@launch
                    }
                } catch (_: Throwable) {
                }
            }
            abandonFocus()
        }
    }

    fun playToneOnly(@Suppress("UNUSED_PARAMETER") clip: ArabicAudioClip, volumePercent: Int) {
        scope.launch(Dispatchers.Main) {
            releasePlayerAndFocus()
            val vol = (volumePercent.coerceIn(0, 100) / 100f)
            requestTransientDuckFocus()
            if (!playRawClipInternal(R.raw.alert_chime, vol)) {
                abandonFocus()
            }
        }
    }

    private fun playRawClipInternal(rawResId: Int, vol: Float): Boolean {
        return try {
            val mp = MediaPlayer.create(context, rawResId) ?: return false
            activePlayer = mp
            mp.setVolume(vol, vol)
            mp.setOnCompletionListener { releasePlayerAndFocus() }
            mp.setOnErrorListener { _, _, _ ->
                releasePlayerAndFocus()
                true
            }
            mp.start()
            true
        } catch (_: Throwable) {
            releasePlayerAndFocus()
            false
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
            tts?.stop()
        } catch (_: Throwable) {
        }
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
