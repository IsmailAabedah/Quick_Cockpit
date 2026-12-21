package com.example.model

/**
 * Display and input constraints for the head-unit audio controls.
 * The factory master-volume scale is 0..30 (not Android STREAM_MUSIC).
 */
internal object AudioControlPolicy {
    const val MASTER_VOLUME_MIN = 0
    const val MASTER_VOLUME_MAX = 30
    const val EQUALIZER_MIN = 0
    const val EQUALIZER_MAX = 14
    const val EQUALIZER_CENTER = 7
    const val LOUDNESS_BASS_REDUCTION_MIN = 0
    const val LOUDNESS_BASS_REDUCTION_MAX = 7

    fun clampMasterVolume(value: Int): Int =
        value.coerceIn(MASTER_VOLUME_MIN, MASTER_VOLUME_MAX)

    fun clampLoudnessBassReduction(value: Int): Int =
        value.coerceIn(LOUDNESS_BASS_REDUCTION_MIN, LOUDNESS_BASS_REDUCTION_MAX)

    /**
     * The MCU exposes SYS_LOUD only as an on/off switch. This bounded offset uses the
     * already-confirmed bass EQ control to reduce excessive low-frequency output while
     * Loudness is enabled, without changing the user's logical EQ target.
     */
    fun effectiveBassForLoudness(baseBass: Int, reduction: Int, loudnessEnabled: Boolean): Int {
        val safeBase = clampCenteredValue(baseBass)
        val safeReduction = if (loudnessEnabled) clampLoudnessBassReduction(reduction) else 0
        return clampCenteredValue(safeBase - safeReduction)
    }

    /**
     * Recovers a logical bass target when older or imported preferences do not contain one.
     * Only add back attenuation when the MCU currently reports Loudness as enabled.
     */
    fun logicalBassFromEffectiveBass(effectiveBass: Int, reduction: Int, loudnessEnabled: Boolean): Int {
        val safeEffective = clampCenteredValue(effectiveBass)
        val safeReduction = if (loudnessEnabled) clampLoudnessBassReduction(reduction) else 0
        return clampCenteredValue(safeEffective + safeReduction)
    }

    /**
     * Reuses a saved logical target only while the live MCU bass still matches its expected
     * compensated value. A mismatch means an external/factory change or an incomplete prior
     * write; in either case the current confirmed MCU value becomes the new logical baseline.
     */
    fun resolveLogicalBassTarget(
        storedBase: Int,
        actualMcuBass: Int,
        reduction: Int,
        loudnessEnabled: Boolean
    ): Int {
        val safeActual = clampCenteredValue(actualMcuBass)
        if (storedBase in EQUALIZER_MIN..EQUALIZER_MAX) {
            val safeStored = clampCenteredValue(storedBase)
            val expected = effectiveBassForLoudness(safeStored, reduction, loudnessEnabled)
            return if (expected == safeActual) safeStored else safeActual
        }
        return logicalBassFromEffectiveBass(safeActual, reduction, loudnessEnabled)
    }

    fun centeredOffset(value: Int): Int =
        value.coerceIn(EQUALIZER_MIN, EQUALIZER_MAX) - EQUALIZER_CENTER

    fun clampCenteredValue(value: Int): Int =
        value.coerceIn(EQUALIZER_MIN, EQUALIZER_MAX)
}
