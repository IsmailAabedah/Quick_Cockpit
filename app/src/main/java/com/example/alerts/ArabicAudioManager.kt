package com.example.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.R
import com.example.model.AlertType
import com.example.model.AlertVoicePersona
import com.example.vehicle.DiagnosticCenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

enum class ArabicTtsStatus {
    INITIALIZING,
    READY_ARABIC,
    FALLBACK_TONE_ONLY
}

enum class ArabicAudioClip(
    val rawResId: Int,
    val maleRawResId: Int,
    val labelAr: String,
    val spokenTextAr: String = labelAr
) {
    GREETING_ISMAIL(
        R.raw.alert_greeting_ismail,
        R.raw.alert_male_greeting_ismail,
        "مرحباً بك، أتمنى لك قيادة آمنة",
        "مَرْحَبًا بِكَ! أَتَمَنَّى لَكَ قِيَادَةً آمِنَةً."
    ),
    DOOR_FL(
        R.raw.alert_door_fl,
        R.raw.alert_male_door_fl,
        "انتبه، الباب الأمامي الأيسر مفتوح",
        "اِنْتَبِهْ، اَلْبَابُ الْأَمَامِيُّ الْأَيْسَرُ مَفْتُوحٌ."
    ),
    DOOR_FR(
        R.raw.alert_door_fr,
        R.raw.alert_male_door_fr,
        "انتبه، الباب الأمامي الأيمن مفتوح",
        "اِنْتَبِهْ، اَلْبَابُ الْأَمَامِيُّ الْأَيْمَنُ مَفْتُوحٌ."
    ),
    DOOR_RL(
        R.raw.alert_door_rl,
        R.raw.alert_male_door_rl,
        "انتبه، الباب الخلفي الأيسر مفتوح",
        "اِنْتَبِهْ، اَلْبَابُ الْخَلْفِيُّ الْأَيْسَرُ مَفْتُوحٌ."
    ),
    DOOR_RR(
        R.raw.alert_door_rr,
        R.raw.alert_male_door_rr,
        "انتبه، الباب الخلفي الأيمن مفتوح",
        "اِنْتَبِهْ، اَلْبَابُ الْخَلْفِيُّ الْأَيْمَنُ مَفْتُوحٌ."
    ),
    TRUNK_OPEN(
        R.raw.alert_trunk_open,
        R.raw.alert_male_trunk_open,
        "انتبه، صندوق الأمتعة مفتوح",
        "اِنْتَبِهْ، صُنْدُوقُ الْأَمْتِعَةِ مَفْتُوحٌ."
    ),
    HANDBRAKE(
        R.raw.alert_handbrake,
        R.raw.alert_male_handbrake,
        "انتبه، فرامل اليد مفعّلة أثناء القيادة",
        "اِنْتَبِهْ، فَرَامِلُ الْيَدِ مُفَعَّلَةٌ أَثْنَاءَ الْقِيَادَةِ."
    ),
    TPMS_PRESSURE(
        R.raw.alert_tpms_pressure,
        R.raw.alert_male_tpms_pressure,
        "انتبه، ضغط أحد الإطارات غير طبيعي",
        "اِنْتَبِهْ، ضَغْطُ أَحَدِ الْإِطَارَاتِ غَيْرُ طَبِيعِيٍّ."
    ),
    TPMS_SENSOR(
        R.raw.alert_tpms_sensor,
        R.raw.alert_male_tpms_sensor,
        "انتبه، يوجد تنبيه في حساس ضغط الإطارات",
        "اِنْتَبِهْ، يُوجَدُ تَنْبِيهٌ فِي حَسَّاسِ ضَغْطِ الْإِطَارَاتِ."
    ),
    LIGHTS_ON(
        R.raw.alert_lights_on,
        R.raw.alert_male_lights_on,
        "انتبه، الأضواء الخارجية ما زالت تعمل",
        "اِنْتَبِهْ، اَلْأَضْوَاءُ الْخَارِجِيَّةُ مَا زَالَتْ تَعْمَلُ."
    ),
    REMOTE_KEY(
        R.raw.alert_remote_key,
        R.raw.alert_male_remote_key,
        "تنبيه، السيارة في وضع التشغيل والمفتاح خارجها",
        "تَنْبِيهٌ، اَلسَّيَّارَةُ فِي وَضْعِ التَّشْغِيلِ وَالْمِفْتَاحُ خَارِجَهَا."
    ),
    DRIVER_SEATBELT(
        R.raw.alert_driver_seatbelt,
        R.raw.alert_male_driver_seatbelt,
        "يرجى ربط حزام أمان السائق",
        "يُرْجَى رَبْطُ حِزَامِ أَمَانِ السَّائِقِ."
    ),
    DANGER_DOOR_MOVING(
        R.raw.alert_danger_door_moving,
        R.raw.alert_male_danger_door_moving,
        "تحذير، أحد الأبواب مفتوح أثناء التحرك",
        "تَحْذِيرٌ! أَحَدُ الْأَبْوَابِ مَفْتُوحٌ أَثْنَاءَ التَّحَرُّكِ."
    ),
    DANGER_TRUNK_MOVING(
        R.raw.alert_danger_trunk_moving,
        R.raw.alert_male_danger_trunk_moving,
        "تحذير، صندوق الأمتعة مفتوح أثناء التحرك",
        "تَحْذِيرٌ! صُنْدُوقُ الْأَمْتِعَةِ مَفْتُوحٌ أَثْنَاءَ التَّحَرُّكِ."
    ),
    DANGER_SEATBELT_MOVING(
        R.raw.alert_danger_seatbelt_moving,
        R.raw.alert_male_danger_seatbelt_moving,
        "تحذير، يرجى ربط حزام الأمان أثناء القيادة",
        "تَحْذِيرٌ! يُرْجَى رَبْطُ حِزَامِ الْأَمَانِ أَثْنَاءَ الْقِيَادَةِ."
    ),
    OVERSPEED(
        R.raw.alert_overspeed,
        R.raw.alert_male_overspeed,
        "تنبيه، تم تجاوز السرعة المحددة",
        "تَنْبِيهٌ، تَمَّ تَجَاوُزُ السُّرْعَةِ الْمُحَدَّدَةِ."
    );

    fun rawResIdFor(persona: AlertVoicePersona): Int = when (persona) {
        AlertVoicePersona.NEURAL_FEMALE -> rawResId
        AlertVoicePersona.NEURAL_MALE -> maleRawResId
    }

    companion object {
        fun forAlertType(type: AlertType): ArabicAudioClip? = when (type) {
            AlertType.DOOR_FL_OPEN -> DOOR_FL
            AlertType.DOOR_FR_OPEN -> DOOR_FR
            AlertType.DOOR_RL_OPEN -> DOOR_RL
            AlertType.DOOR_RR_OPEN -> DOOR_RR
            AlertType.TRUNK_OPEN -> TRUNK_OPEN
            AlertType.HANDBRAKE_WHILE_MOVING -> HANDBRAKE
            AlertType.TPMS_LOW_PRESSURE, AlertType.TPMS_HIGH_PRESSURE, AlertType.TPMS_LEAK, AlertType.TPMS_HIGH_TEMP -> TPMS_PRESSURE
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
    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { }
    private var duckSafetyJob: Job? = null

    @Volatile
    var isDuckingActive: Boolean = false
        private set
    @Volatile
    var lastPlayedSpeechRate: Float = 1.08f
        private set
    @Volatile
    var lastPlayedRawResId: Int? = null
        private set
    @Volatile
    var lastPlayedPersona: AlertVoicePersona? = null
        private set

    var onExternalSourceDuckChanged: ((Boolean) -> Unit)? = null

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
                    engine.setSpeechRate((lastPlayedSpeechRate * 1.22f).coerceIn(0.95f, 2.0f))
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

    fun playClip(
        clip: ArabicAudioClip,
        volumePercent: Int,
        speechRate: Float = 1.08f,
        voicePersona: AlertVoicePersona = AlertVoicePersona.NEURAL_FEMALE
    ) {
        playClipCalls++
        val clampedRate = speechRate.coerceIn(0.85f, 1.45f)
        val rawResId = clip.rawResIdFor(voicePersona)
        lastPlayedSpeechRate = clampedRate
        lastPlayedPersona = voicePersona
        lastPlayedRawResId = rawResId
        scope.launch(Dispatchers.Main) {
            stopCurrentPlayerOnly()
            val vol = (volumePercent.coerceIn(0, 100) / 100f)
            requestTransientDuckFocus(clampedRate)

            // Play the pre-bundled natural AI neural Arabic spoken clip first so every alert speaks
            // with crisp, human-like intonation offline without depending on device TTS packs.
            if (playRawClipInternal(rawResId, vol, clampedRate)) {
                return@launch
            }

            // Secondary fallback to Android Arabic TTS only if raw playback fails
            val engine = tts
            if (systemArabicTtsAvailable && engine != null) {
                try {
                    engine.setSpeechRate((clampedRate * 1.22f).coerceIn(0.95f, 2.0f))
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
            stopCurrentPlayerOnly()
            val vol = (volumePercent.coerceIn(0, 100) / 100f)
            requestTransientDuckFocus(1.0f)
            if (!playRawClipInternal(R.raw.alert_chime, vol, 1.0f)) {
                abandonFocus()
            }
        }
    }

    private fun playRawClipInternal(rawResId: Int, vol: Float, speechRate: Float): Boolean {
        return try {
            val mp = createGuidanceMediaPlayer(rawResId) ?: return false
            activePlayer = mp
            mp.setVolume(vol, vol)
            mp.setOnCompletionListener { releasePlayerAndFocus() }
            mp.setOnErrorListener { _, _, _ ->
                releasePlayerAndFocus()
                true
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && abs(speechRate - 1.0f) > 0.01f) {
                runCatching {
                    val base = runCatching { mp.playbackParams }.getOrNull() ?: PlaybackParams()
                    mp.playbackParams = base.setSpeed(speechRate)
                }
            }
            if (!runCatching { mp.isPlaying }.getOrDefault(false)) {
                mp.start()
            }
            true
        } catch (_: Throwable) {
            releasePlayerAndFocus()
            false
        }
    }

    private fun createGuidanceMediaPlayer(rawResId: Int): MediaPlayer? {
        return try {
            val afd = context.resources.openRawResourceFd(rawResId)
            if (afd != null) {
                try {
                    val mp = MediaPlayer()
                    mp.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    mp.prepare()
                    mp
                } finally {
                    afd.close()
                }
            } else {
                MediaPlayer.create(context, rawResId)
            }
        } catch (_: Throwable) {
            runCatching { MediaPlayer.create(context, rawResId) }.getOrNull()
        }
    }

    private fun requestTransientDuckFocus(speechRate: Float = 1.0f) {
        if (!isDuckingActive) {
            isDuckingActive = true
            onExternalSourceDuckChanged?.invoke(true)
        }
        val safetyTimeoutMs = (8_000L / speechRate.coerceAtLeast(0.5f)).toLong().coerceIn(5_000L, 12_000L)
        duckSafetyJob?.cancel()
        duckSafetyJob = scope.launch(Dispatchers.Main) {
            delay(safetyTimeoutMs)
            if (isDuckingActive) {
                abandonFocus()
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                activeFocusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (_: Throwable) {
        }
    }

    private fun abandonFocus() {
        duckSafetyJob?.cancel()
        duckSafetyJob = null
        if (isDuckingActive) {
            isDuckingActive = false
            onExternalSourceDuckChanged?.invoke(false)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                activeFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
                activeFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(focusChangeListener)
            }
        } catch (_: Throwable) {
        }
    }

    private fun stopCurrentPlayerOnly() {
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
    }

    fun releasePlayerAndFocus() {
        stopCurrentPlayerOnly()
        abandonFocus()
    }
}
