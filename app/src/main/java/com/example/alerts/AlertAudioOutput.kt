package com.example.alerts

import com.example.model.AlertVoicePersona

/**
 * Audio boundary used by alert rules.
 *
 * AlertEngine depends only on this small contract so its rule tests can record requested
 * announcements without initializing Android MediaPlayer or TextToSpeech.
 */
interface AlertAudioOutput {
    fun playAlertClip(
        clip: ArabicAudioClip,
        volumePercent: Int,
        speechRate: Float,
        voicePersona: AlertVoicePersona
    )

    fun isPlaybackActive(): Boolean
}
