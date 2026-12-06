package com.example.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.R
import com.example.model.AlertType
import com.example.model.AlertVoicePersona
import com.example.vehicle.DiagnosticCenter
import kotlinx.coroutines.CoroutineDispatcher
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
    DOORS_FL_FR(
        R.raw.alert_doors_fl_fr,
        R.raw.alert_male_doors_fl_fr,
        "انتبه، الأبواب الأمامية مفتوحة",
        "اِنْتَبِهْ، اَلْبَابَانِ الْأَمَامِيَّانِ مَفْتُوحَانِ."
    ),
    DOORS_FL_RL(
        R.raw.alert_doors_fl_rl,
        R.raw.alert_male_doors_fl_rl,
        "انتبه، الباب الأمامي الأيسر والباب الخلفي الأيسر مفتوحان",
        "اِنْتَبِهْ، اَلْبَابُ الْأَمَامِيُّ الْأَيْسَرُ وَالْبَابُ الْخَلْفِيُّ الْأَيْسَرُ مَفْتُوحَانِ."
    ),
    DOORS_FL_RR(
        R.raw.alert_doors_fl_rr,
        R.raw.alert_male_doors_fl_rr,
        "انتبه، الباب الأمامي الأيسر والباب الخلفي الأيمن مفتوحان",
        "اِنْتَبِهْ، اَلْبَابُ الْأَمَامِيُّ الْأَيْسَرُ وَالْبَابُ الْخَلْفِيُّ الْأَيْمَنُ مَفْتُوحَانِ."
    ),
    DOORS_FR_RL(
        R.raw.alert_doors_fr_rl,
        R.raw.alert_male_doors_fr_rl,
        "انتبه، الباب الأمامي الأيمن والباب الخلفي الأيسر مفتوحان",
        "اِنْتَبِهْ، اَلْبَابُ الْأَمَامِيُّ الْأَيْمَنُ وَالْبَابُ الْخَلْفِيُّ الْأَيْسَرُ مَفْتُوحَانِ."
    ),
    DOORS_FR_RR(
        R.raw.alert_doors_fr_rr,
        R.raw.alert_male_doors_fr_rr,
        "انتبه، الباب الأمامي الأيمن والباب الخلفي الأيمن مفتوحان",
        "اِنْتَبِهْ، اَلْبَابُ الْأَمَامِيُّ الْأَيْمَنُ وَالْبَابُ الْخَلْفِيُّ الْأَيْمَنُ مَفْتُوحَانِ."
    ),
    DOORS_RL_RR(
        R.raw.alert_doors_rl_rr,
        R.raw.alert_male_doors_rl_rr,
        "انتبه، البابان الخلفيان مفتوحان",
        "اِنْتَبِهْ، اَلْبَابَانِ الْخَلْفِيَّانِ مَفْتُوحَانِ."
    ),
    DOORS_FL_FR_RL(
        R.raw.alert_doors_fl_fr_rl,
        R.raw.alert_male_doors_fl_fr_rl,
        "انتبه، الأبواب المفتوحة هي الأمامي الأيسر والأمامي الأيمن والخلفي الأيسر",
        "اِنْتَبِهْ، اَلْأَبْوَابُ الْمَفْتُوحَةُ هِيَ الْأَمَامِيُّ الْأَيْسَرُ وَالْأَمَامِيُّ الْأَيْمَنُ وَالْخَلْفِيُّ الْأَيْسَرُ."
    ),
    DOORS_FL_FR_RR(
        R.raw.alert_doors_fl_fr_rr,
        R.raw.alert_male_doors_fl_fr_rr,
        "انتبه، الأبواب المفتوحة هي الأمامي الأيسر والأمامي الأيمن والخلفي الأيمن",
        "اِنْتَبِهْ، اَلْأَبْوَابُ الْمَفْتُوحَةُ هِيَ الْأَمَامِيُّ الْأَيْسَرُ وَالْأَمَامِيُّ الْأَيْمَنُ وَالْخَلْفِيُّ الْأَيْمَنُ."
    ),
    DOORS_FL_RL_RR(
        R.raw.alert_doors_fl_rl_rr,
        R.raw.alert_male_doors_fl_rl_rr,
        "انتبه، الأبواب المفتوحة هي الأمامي الأيسر والخلفيان",
        "اِنْتَبِهْ، اَلْأَبْوَابُ الْمَفْتُوحَةُ هِيَ الْأَمَامِيُّ الْأَيْسَرُ وَالْخَلْفِيَّانِ."
    ),
    DOORS_FR_RL_RR(
        R.raw.alert_doors_fr_rl_rr,
        R.raw.alert_male_doors_fr_rl_rr,
        "انتبه، الأبواب المفتوحة هي الأمامي الأيمن والخلفيان",
        "اِنْتَبِهْ، اَلْأَبْوَابُ الْمَفْتُوحَةُ هِيَ الْأَمَامِيُّ الْأَيْمَنُ وَالْخَلْفِيَّانِ."
    ),
    DOORS_ALL_FOUR(
        R.raw.alert_doors_all_four,
        R.raw.alert_male_doors_all_four,
        "انتبه، الأبواب الأربعة مفتوحة",
        "اِنْتَبِهْ، اَلْأَبْوَابُ الْأَرْبَعَةُ مَفْتُوحَةٌ."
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
    TPMS_HIGH_PRESSURE(
        R.raw.alert_tpms_high_pressure,
        R.raw.alert_male_tpms_high_pressure,
        "انتبه، ضغط إطار واحد أو أكثر مرتفع",
        "اِنْتَبِهْ، ضَغْطُ إِطَارٍ وَاحِدٍ أَوْ أَكْثَرَ مُرْتَفِعٌ."
    ),
    TPMS_HIGH_TEMP(
        R.raw.alert_tpms_high_temp,
        R.raw.alert_male_tpms_high_temp,
        "تحذير، درجة حرارة إطار واحد أو أكثر مرتفعة",
        "تَحْذِيرٌ، دَرَجَةُ حَرَارَةِ إِطَارٍ وَاحِدٍ أَوْ أَكْثَرَ مُرْتَفِعَةٌ."
    ),
    TPMS_LEAK(
        R.raw.alert_tpms_leak,
        R.raw.alert_male_tpms_leak,
        "تحذير، يوجد تسرب سريع للهواء من إطار واحد أو أكثر",
        "تَحْذِيرٌ، يُوجَدُ تَسَرُّبٌ سَرِيعٌ لِلْهَوَاءِ مِنْ إِطَارٍ وَاحِدٍ أَوْ أَكْثَرَ."
    ),
    TPMS_LOW_BATTERY(
        R.raw.alert_tpms_low_battery,
        R.raw.alert_male_tpms_low_battery,
        "انتبه، بطارية أحد حساسات ضغط الإطارات منخفضة",
        "اِنْتَبِهْ، بَطَّارِيَّةُ أَحَدِ حَسَّاسَاتِ ضَغْطِ الْإِطَارَاتِ مُنْخَفِضَةٌ."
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
    ),

    TRANSMISSION_WARNING(
        R.raw.alert_transmission_warning,
        R.raw.alert_male_transmission_warning,
        "تحذير، توجد إشارة تحذير في ناقل الحركة CVT",
        "تَحْذِيرٌ، تُوجَدُ إِشَارَةُ تَحْذِيرٍ فِي نَاقِلِ الْحَرَكَةِ سِي فِي تِي."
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
            AlertType.TPMS_LOW_PRESSURE -> TPMS_PRESSURE
            AlertType.TPMS_HIGH_PRESSURE -> TPMS_HIGH_PRESSURE
            AlertType.TPMS_HIGH_TEMP -> TPMS_HIGH_TEMP
            AlertType.TPMS_LEAK -> TPMS_LEAK
            AlertType.TPMS_SENSOR_ERROR -> TPMS_SENSOR
            AlertType.TPMS_LOW_BATTERY -> TPMS_LOW_BATTERY
            AlertType.TRANSMISSION_WARNING -> TRANSMISSION_WARNING
            AlertType.LIGHTS_LEFT_ON -> LIGHTS_ON
            AlertType.REMOTE_KEY_LEFT_EXPERIMENTAL -> REMOTE_KEY
            AlertType.DRIVER_SEATBELT_UNBUCKLED -> DRIVER_SEATBELT
            AlertType.DANGEROUS_DOOR_WHILE_MOVING -> DANGER_DOOR_MOVING
            AlertType.DANGEROUS_TRUNK_WHILE_MOVING -> DANGER_TRUNK_MOVING
            AlertType.DANGEROUS_SEATBELT_WHILE_MOVING -> DANGER_SEATBELT_MOVING
            AlertType.OVERSPEED -> OVERSPEED
            else -> null
        }

        fun forOpenDoors(openDoorCodes: Collection<String>): ArabicAudioClip? {
            val normalized = openDoorCodes.toSet()
            if (normalized.isEmpty()) return null
            if (normalized.size == 1) {
                return when (normalized.first()) {
                    "fl" -> DOOR_FL
                    "fr" -> DOOR_FR
                    "rl" -> DOOR_RL
                    "rr" -> DOOR_RR
                    else -> null
                }
            }
            val key = listOf("fl", "fr", "rl", "rr")
                .filter { it in normalized }
                .joinToString("_")
            return when (key) {
                "fl_fr" -> DOORS_FL_FR
                "fl_rl" -> DOORS_FL_RL
                "fl_rr" -> DOORS_FL_RR
                "fr_rl" -> DOORS_FR_RL
                "fr_rr" -> DOORS_FR_RR
                "rl_rr" -> DOORS_RL_RR
                "fl_fr_rl" -> DOORS_FL_FR_RL
                "fl_fr_rr" -> DOORS_FL_FR_RR
                "fl_rl_rr" -> DOORS_FL_RL_RR
                "fr_rl_rr" -> DOORS_FR_RL_RR
                "fl_fr_rl_rr" -> DOORS_ALL_FOUR
                else -> null
            }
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
    private val diagnostics: DiagnosticCenter? = null,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main
) : AlertAudioOutput {
    companion object {
        const val STREAM_NAVI = 10
        const val NAVI_STOP_GRACE_MS = 500L
    }

    private val audioManager: AudioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private val alertWakeLock: PowerManager.WakeLock by lazy {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "${context.packageName}:AlertAudio"
        ).apply { setReferenceCounted(false) }
    }

    @Volatile
    private var playbackRequested = false

    fun acquireProcessingWakeLock(timeoutMs: Long = 15_000L) {
        runCatching {
            if (alertWakeLock.isHeld) alertWakeLock.release()
            alertWakeLock.acquire(timeoutMs.coerceIn(1_000L, 60_000L))
        }
    }

    private fun releaseProcessingWakeLock() {
        runCatching {
            if (alertWakeLock.isHeld) alertWakeLock.release()
        }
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
    private var duckReleaseJob: Job? = null
    @Volatile
    private var playbackGeneration: Long = 0L
    @Volatile
    private var activeTtsUtteranceId: String? = null

    private var savedPreBoostAlertStream: Pair<Int, Int>? = null
    private var adjustedAlertStreamTarget: Pair<Int, Int>? = null

    @Volatile
    var isDuckingActive: Boolean = false
        private set
    @Volatile
    var isMusicStreamDucked: Boolean = false
        private set
    @Volatile
    var lastAlertStreamType: Int? = null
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

    /** Mirrors the factory Logic app's NAVI_VOICE start/stop notifications to the MCU. */
    var onNavigationVoiceStateChanged: ((Boolean) -> Unit)? = null
    var externalGpsMixVolumeProvider: (() -> Int?)? = null

    init {
        initTtsSafe()
    }

    override fun isPlaybackActive(): Boolean =
        playbackRequested ||
            activeTtsUtteranceId != null ||
            runCatching { activePlayer?.isPlaying == true }.getOrDefault(false) ||
            isDuckingActive

    private fun resolveAlertStreamType(): Int {
        val mcuGpsVol = runCatching { externalGpsMixVolumeProvider?.invoke() }.getOrNull()
        val naviSupported = runCatching {
            val maxNavi = audioManager.getStreamMaxVolume(STREAM_NAVI)
            val curNavi = audioManager.getStreamVolume(STREAM_NAVI)
            maxNavi > 0 && curNavi > 0 && (mcuGpsVol == null || mcuGpsVol > 2)
        }.getOrDefault(false)
        return if (naviSupported) STREAM_NAVI else AudioManager.STREAM_ALARM
    }

    private fun ensureAlertStreamAudible(streamType: Int, volFraction: Float) {
        if (streamType == AudioManager.STREAM_MUSIC || volFraction <= 0f) return
        runCatching {
            val maxVol = audioManager.getStreamMaxVolume(streamType)
            if (maxVol <= 0) return
            val curVol = audioManager.getStreamVolume(streamType)
            val desiredMin = kotlin.math.ceil(maxVol * 0.85).toInt().coerceIn(1, maxVol)
            if (curVol < desiredMin) {
                if (savedPreBoostAlertStream == null) {
                    savedPreBoostAlertStream = streamType to curVol
                }
                audioManager.setStreamVolume(streamType, desiredMin, 0)
                adjustedAlertStreamTarget = streamType to desiredMin
            }
        }
    }

    private fun restoreStreamVolumes() {
        // Restore only the temporary guidance-stream boost if it is still at our target.
        // STREAM_MUSIC belongs to the active source and is never rewritten by this alert engine.
        val prevAlert = savedPreBoostAlertStream
        val targetAlert = adjustedAlertStreamTarget
        savedPreBoostAlertStream = null
        adjustedAlertStreamTarget = null
        if (prevAlert != null) {
            runCatching {
                val cur = audioManager.getStreamVolume(prevAlert.first)
                if (targetAlert == null || (targetAlert.first == prevAlert.first && cur == targetAlert.second)) {
                    audioManager.setStreamVolume(prevAlert.first, prevAlert.second, 0)
                }
            }
        }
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
                            finishTtsUtterance(utteranceId)
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            finishTtsUtterance(utteranceId)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            finishTtsUtterance(utteranceId)
                        }

                        override fun onStop(utteranceId: String?, interrupted: Boolean) {
                            finishTtsUtterance(utteranceId)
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

    override fun playAlertClip(
        clip: ArabicAudioClip,
        volumePercent: Int,
        speechRate: Float,
        voicePersona: AlertVoicePersona
    ) {
        playClip(clip, volumePercent, speechRate, voicePersona)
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
        playbackRequested = true
        acquireProcessingWakeLock(30_000L)
        scope.launch(mainDispatcher) {
            val playbackToken = beginPlaybackSession()
            val vol = (volumePercent.coerceIn(0, 100) / 100f)
            val chosenStream = resolveAlertStreamType()
            lastAlertStreamType = chosenStream
            ensureAlertStreamAudible(chosenStream, vol)
            requestTransientDuckFocus(playbackToken, clampedRate, chosenStream)

            // Bundled Arabic speech uses the factory navigation stream. NAVI_VOICE is sent to
            // the MCU for this same session so hardware radio/USB/BT music uses its native mixer.
            if (playRawClipInternal(rawResId, vol, clampedRate, chosenStream, playbackToken)) {
                return@launch
            }

            // Keep fallback TTS on the same guidance stream as the bundled clips.
            val engine = tts
            if (systemArabicTtsAvailable && engine != null) {
                val utteranceId = UUID.randomUUID().toString()
                try {
                    engine.setSpeechRate((clampedRate * 1.22f).coerceIn(0.95f, 2.0f))
                    val params = Bundle().apply {
                        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol)
                        putString(TextToSpeech.Engine.KEY_PARAM_STREAM, chosenStream.toString())
                    }
                    activeTtsUtteranceId = utteranceId
                    if (engine.speak(clip.spokenTextAr, TextToSpeech.QUEUE_FLUSH, params, utteranceId) == TextToSpeech.SUCCESS) {
                        return@launch
                    }
                    activeTtsUtteranceId = null
                } catch (_: Throwable) {
                    activeTtsUtteranceId = null
                }
            }
            finishPlayback(playbackToken)
        }
    }

    fun playToneOnly(@Suppress("UNUSED_PARAMETER") clip: ArabicAudioClip, volumePercent: Int) {
        playbackRequested = true
        acquireProcessingWakeLock(15_000L)
        scope.launch(mainDispatcher) {
            val playbackToken = beginPlaybackSession()
            val vol = (volumePercent.coerceIn(0, 100) / 100f)
            val chosenStream = resolveAlertStreamType()
            lastAlertStreamType = chosenStream
            ensureAlertStreamAudible(chosenStream, vol)
            requestTransientDuckFocus(playbackToken, 1.0f, chosenStream)
            if (!playRawClipInternal(R.raw.alert_chime, vol, 1.0f, chosenStream, playbackToken)) {
                finishPlayback(playbackToken)
            }
        }
    }

    private fun playRawClipInternal(
        rawResId: Int,
        vol: Float,
        speechRate: Float,
        preferredStream: Int,
        playbackToken: Long
    ): Boolean {
        return try {
            val (mp, actualStream) = createGuidanceMediaPlayer(rawResId, preferredStream) ?: return false
            if (playbackToken != playbackGeneration) {
                runCatching { mp.release() }
                return false
            }
            if (actualStream != preferredStream) {
                lastAlertStreamType = actualStream
                ensureAlertStreamAudible(actualStream, vol)
            }
            activePlayer = mp
            mp.setVolume(vol, vol)
            mp.setOnCompletionListener { finishPlayback(playbackToken) }
            mp.setOnErrorListener { _, _, _ ->
                finishPlayback(playbackToken)
                true
            }
            val durationMs = runCatching { mp.duration.toLong() }.getOrDefault(0L)
            if (durationMs > 0L) {
                scheduleSafetyTimeout(playbackToken, speechRate, durationMs)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && abs(speechRate - 1.0f) > 0.01f) {
                runCatching {
                    val base = runCatching { mp.playbackParams }.getOrNull() ?: PlaybackParams()
                    mp.playbackParams = base.setSpeed(speechRate)
                }
            }
            mp.start()
            true
        } catch (_: Throwable) {
            if (playbackToken == playbackGeneration) stopCurrentPlayerOnly()
            false
        }
    }

    private fun createGuidanceMediaPlayer(rawResId: Int, preferredStream: Int): Pair<MediaPlayer, Int>? {
        val candidates = if (preferredStream == AudioManager.STREAM_ALARM) {
            listOf(AudioManager.STREAM_ALARM)
        } else {
            listOf(preferredStream, AudioManager.STREAM_ALARM)
        }
        for (streamType in candidates) {
            try {
                val afd = context.resources.openRawResourceFd(rawResId)
                if (afd != null) {
                    try {
                        val mp = MediaPlayer()
                        if (streamType == STREAM_NAVI || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                            @Suppress("DEPRECATION")
                            mp.setAudioStreamType(streamType)
                        } else {
                            mp.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_ALARM)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .setLegacyStreamType(streamType)
                                    .build()
                            )
                        }
                        mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                        mp.prepare()
                        return mp to streamType
                    } finally {
                        afd.close()
                    }
                }
            } catch (_: Throwable) {
                // Retry next stream candidate (e.g., STREAM_NAVI -> STREAM_ALARM)
            }
            try {
                val uri = Uri.parse("android.resource://${context.packageName}/$rawResId")
                val mp = MediaPlayer()
                if (streamType == STREAM_NAVI || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    @Suppress("DEPRECATION")
                    mp.setAudioStreamType(streamType)
                } else {
                    mp.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setLegacyStreamType(streamType)
                            .build()
                    )
                }
                mp.setDataSource(context, uri)
                mp.prepare()
                return mp to streamType
            } catch (_: Throwable) {
            }
        }
        return runCatching { MediaPlayer.create(context, rawResId) }
            .getOrNull()
            ?.let { it to AudioManager.STREAM_ALARM }
    }

    private fun beginPlaybackSession(): Long {
        // The factory MCU keeps NAVI_VOICE asserted for 500ms after an audio stop.
        // A new alert in that grace window cancels the pending release, avoiding a brief
        // music-volume jump between consecutive voice alerts.
        duckReleaseJob?.cancel()
        duckReleaseJob = null
        playbackGeneration += 1L
        val token = playbackGeneration
        stopCurrentPlayerOnly()
        return token
    }

    private fun finishTtsUtterance(utteranceId: String?) {
        if (utteranceId != null && utteranceId == activeTtsUtteranceId) {
            activeTtsUtteranceId = null
            finishPlayback(playbackGeneration)
        }
    }

    private fun scheduleSafetyTimeout(
        playbackToken: Long,
        speechRate: Float,
        clipDurationMs: Long = 0L
    ) {
        val baseMs = if (clipDurationMs > 0L) {
            (clipDurationMs / speechRate.coerceAtLeast(0.5f)).toLong() + 1_500L
        } else {
            (8_000L / speechRate.coerceAtLeast(0.5f)).toLong()
        }
        val safetyTimeoutMs = baseMs.coerceIn(3_000L, 12_000L)
        duckSafetyJob?.cancel()
        duckSafetyJob = scope.launch(mainDispatcher) {
            delay(safetyTimeoutMs)
            if (playbackToken == playbackGeneration && isDuckingActive) {
                // Stop playback as well as restoring the mixer; speech cannot continue unducked.
                finishPlayback(playbackToken)
            }
        }
    }

    private fun requestTransientDuckFocus(
        playbackToken: Long,
        speechRate: Float = 1.0f,
        streamType: Int = AudioManager.STREAM_ALARM
    ) {
        duckReleaseJob?.cancel()
        duckReleaseJob = null
        val shouldRequestFocus = !isDuckingActive
        if (shouldRequestFocus) {
            isDuckingActive = true
            onNavigationVoiceStateChanged?.invoke(true)
        }
        scheduleSafetyTimeout(playbackToken, speechRate)
        if (!shouldRequestFocus) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val usage = if (streamType == STREAM_NAVI) {
                    AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
                } else {
                    AudioAttributes.USAGE_ALARM
                }
                val attrs = AudioAttributes.Builder()
                    .setUsage(usage)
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
                    streamType,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        } catch (_: Throwable) {
        }
    }

    private fun finishPlayback(playbackToken: Long) {
        if (playbackToken != playbackGeneration) return
        // Invalidate old callbacks before stopping the player or TTS engine.
        playbackGeneration += 1L
        val releaseGeneration = playbackGeneration
        stopCurrentPlayerOnly()
        duckSafetyJob?.cancel()
        duckSafetyJob = null
        duckReleaseJob?.cancel()
        duckReleaseJob = scope.launch(mainDispatcher) {
            // Match ZhongHong MainLogic.naviStopTip(): allow 500ms before NAVI_VOICE=0.
            delay(NAVI_STOP_GRACE_MS)
            if (releaseGeneration == playbackGeneration) {
                duckReleaseJob = null
                abandonFocus()
            }
        }
    }

    private fun abandonFocus() {
        duckSafetyJob?.cancel()
        duckSafetyJob = null
        duckReleaseJob?.cancel()
        duckReleaseJob = null
        restoreStreamVolumes()
        if (isDuckingActive) {
            isDuckingActive = false
            onNavigationVoiceStateChanged?.invoke(false)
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
        playbackRequested = false
        releaseProcessingWakeLock()
    }

    private fun stopCurrentPlayerOnly() {
        // Clear identities first so stop callbacks from an earlier clip cannot finish a new one.
        activeTtsUtteranceId = null
        val player = activePlayer
        activePlayer = null
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        try {
            player?.stop()
        } catch (_: Throwable) {
        }
        try {
            player?.release()
        } catch (_: Throwable) {
        }
    }

    fun releasePlayerAndFocus() {
        playbackGeneration += 1L
        duckSafetyJob?.cancel()
        duckSafetyJob = null
        duckReleaseJob?.cancel()
        duckReleaseJob = null
        stopCurrentPlayerOnly()
        abandonFocus()
    }
}
