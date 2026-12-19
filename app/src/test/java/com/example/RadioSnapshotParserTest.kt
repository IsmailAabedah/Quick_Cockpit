package com.example

import com.example.media.RadioSnapshotParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RadioSnapshotParserTest {
    @Test
    fun parsesStationRdsAndSignalFieldsFromRadioInfo() {
        val state = RadioSnapshotParser.parse(
            JSONObject()
                .put("freq", 9800)
                .put("getfreq", 9800)
                .put("RADIO_NAME", "Radio One")
                .put("RADIO_TEXT", "Now playing")
                .put("signlevel", 17)
                .put("HAVESIG", 1)
        )

        assertEquals("Radio One", state.stationName)
        assertEquals("Now playing", state.radioText)
        assertEquals(17, state.signalLevel)
        assertTrue(state.isSignalLevelAvailable)
        assertTrue(state.hasSignal)
        assertTrue(state.isActive)
        assertTrue(state.isAvailable)
    }

    @Test
    fun missingRdsFieldsRemainEmptyAndSignalDefaultsToZero() {
        val state = RadioSnapshotParser.parse(
            JSONObject()
                .put("freq", 9800)
                .put("getfreq", 9800)
        )

        assertEquals("", state.stationName)
        assertEquals("", state.radioText)
        assertEquals(0, state.signalLevel)
        assertFalse(state.isSignalLevelAvailable)
        assertFalse(state.hasSignal)
    }
}
