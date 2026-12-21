package com.example

import com.example.model.AudioControlPolicy
import com.example.model.AudioEqPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioControlPolicyTest {
    @Test
    fun masterVolumeIsBoundedToTheVehicleHardwareScaleZeroThroughThirty() {
        assertEquals(0, AudioControlPolicy.clampMasterVolume(-8))
        assertEquals(0, AudioControlPolicy.clampMasterVolume(0))
        assertEquals(17, AudioControlPolicy.clampMasterVolume(17))
        assertEquals(30, AudioControlPolicy.clampMasterVolume(30))
        assertEquals(30, AudioControlPolicy.clampMasterVolume(40))
        assertEquals(30, AudioControlPolicy.MASTER_VOLUME_MAX)
    }

    @Test
    fun equalizerAndSpatialControlsUseSevenAsTheirNeutralCenter() {
        assertEquals(-7, AudioControlPolicy.centeredOffset(0))
        assertEquals(-1, AudioControlPolicy.centeredOffset(6))
        assertEquals(0, AudioControlPolicy.centeredOffset(7))
        assertEquals(1, AudioControlPolicy.centeredOffset(8))
        assertEquals(7, AudioControlPolicy.centeredOffset(14))
        assertEquals(-7, AudioControlPolicy.centeredOffset(-1))
        assertEquals(7, AudioControlPolicy.centeredOffset(30))
    }

    @Test
    fun equalizerInputValuesAreClampedToTheMcuRange() {
        assertEquals(0, AudioControlPolicy.clampCenteredValue(-3))
        assertEquals(7, AudioControlPolicy.clampCenteredValue(7))
        assertEquals(14, AudioControlPolicy.clampCenteredValue(20))
    }
    @Test
    fun loudnessBassReductionIsBoundedToSevenSteps() {
        assertEquals(0, AudioControlPolicy.clampLoudnessBassReduction(-3))
        assertEquals(0, AudioControlPolicy.clampLoudnessBassReduction(0))
        assertEquals(4, AudioControlPolicy.clampLoudnessBassReduction(4))
        assertEquals(7, AudioControlPolicy.clampLoudnessBassReduction(7))
        assertEquals(7, AudioControlPolicy.clampLoudnessBassReduction(20))
    }

    @Test
    fun repeatedBassReductionCalculationsNeverCompoundThePreviousResult() {
        val logicalBass = 11
        val firstApplication = AudioControlPolicy.effectiveBassForLoudness(
            logicalBass, 3, loudnessEnabled = true
        )
        val secondApplication = AudioControlPolicy.effectiveBassForLoudness(
            logicalBass, 3, loudnessEnabled = true
        )

        assertEquals(8, firstApplication)
        assertEquals(firstApplication, secondApplication)
    }

    @Test
    fun bassReductionOnlyChangesTheEffectiveBandWhileLoudnessIsEnabled() {
        assertEquals(11, AudioControlPolicy.effectiveBassForLoudness(11, 0, loudnessEnabled = true))
        assertEquals(11, AudioControlPolicy.effectiveBassForLoudness(11, 5, loudnessEnabled = false))
        assertEquals(8, AudioControlPolicy.effectiveBassForLoudness(11, 3, loudnessEnabled = true))
        assertEquals(4, AudioControlPolicy.effectiveBassForLoudness(11, 7, loudnessEnabled = true))
    }

    @Test
    fun missingLogicalBassCanBeRecoveredFromTheConfirmedEffectiveValue() {
        assertEquals(11, AudioControlPolicy.logicalBassFromEffectiveBass(8, 3, loudnessEnabled = true))
        assertEquals(8, AudioControlPolicy.logicalBassFromEffectiveBass(8, 3, loudnessEnabled = false))
        assertEquals(14, AudioControlPolicy.logicalBassFromEffectiveBass(14, 7, loudnessEnabled = true))
        assertEquals(0, AudioControlPolicy.logicalBassFromEffectiveBass(0, 7, loudnessEnabled = true))
    }

    @Test
    fun logicalBassTargetReconcilesWhenFactoryAudioChangesTheLiveBand() {
        assertEquals(11, AudioControlPolicy.resolveLogicalBassTarget(11, 8, 3, loudnessEnabled = true))
        assertEquals(12, AudioControlPolicy.resolveLogicalBassTarget(11, 12, 3, loudnessEnabled = true))
        assertEquals(9, AudioControlPolicy.resolveLogicalBassTarget(9, 9, 3, loudnessEnabled = false))
        assertEquals(8, AudioControlPolicy.resolveLogicalBassTarget(-1, 8, 3, loudnessEnabled = false))
    }

    @Test
    fun bassReductionRemainsInsideTheMcuEqualizerRange() {
        assertEquals(0, AudioControlPolicy.effectiveBassForLoudness(3, 7, loudnessEnabled = true))
        assertEquals(7, AudioControlPolicy.effectiveBassForLoudness(14, 7, loudnessEnabled = true))
        assertEquals(14, AudioControlPolicy.effectiveBassForLoudness(20, 0, loudnessEnabled = true))
        assertEquals(0, AudioControlPolicy.effectiveBassForLoudness(-3, 0, loudnessEnabled = true))
    }

    @Test
    fun builtInSoundProfilesUseDistinctValuesInsideTheConfirmedMcuRange() {
        val builtIn = AudioEqPreset.entries.filter { it != AudioEqPreset.CUSTOM }
        val curves = builtIn.map { Triple(it.bass, it.mid, it.treble) }

        assertTrue("Every preset band must stay in the MCU's 0..14 range", builtIn.all { preset ->
            preset.bass in 0..14 && preset.mid in 0..14 && preset.treble in 0..14
        })
        assertEquals("Built-in sound profiles must not be duplicate curves", builtIn.size, curves.distinct().size)
        assertEquals(7, AudioEqPreset.CUSTOM.bass)
        assertEquals(7, AudioEqPreset.CUSTOM.mid)
        assertEquals(7, AudioEqPreset.CUSTOM.treble)
    }


}
