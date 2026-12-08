package com.example

import com.example.ui.screens.AudioControlPolicy
import org.junit.Assert.assertEquals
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
}
