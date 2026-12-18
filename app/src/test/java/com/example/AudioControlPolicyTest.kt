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
