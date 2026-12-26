package com.example.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothMusicCommandTest {

    @Test
    fun commandWireValuesMatchOnlyTheApprovedBluetoothMusicAllowlist() {
        assertEquals(
            listOf(
                "AT#MA",
                "AT#MS",
                "AT#MJ",
                "AT#MC",
                "AT#MD",
                "AT#ME",
                "AT#VA",
                "AT#VB"
            ),
            BluetoothMusicCommand.values().map { it.wireCommand }
        )
        assertFalse(BluetoothMusicCommand.values().any {
            it.wireCommand == "AT#VC" || it.wireCommand == "AT#VD"
        })
    }

    @Test
    fun explicitPlayAndPauseHaveDedicatedFactoryCommands() {
        assertEquals("AT#MS", BluetoothMusicCommand.PLAY.wireCommand)
        assertEquals("AT#MJ", BluetoothMusicCommand.PAUSE.wireCommand)
        assertTrue(BluetoothMusicCommand.PLAY.wireCommand != BluetoothMusicCommand.TOGGLE_PLAY_PAUSE.wireCommand)
        assertTrue(BluetoothMusicCommand.PAUSE.wireCommand != BluetoothMusicCommand.TOGGLE_PLAY_PAUSE.wireCommand)
    }

    @Test
    fun muteAndUnmuteShareOneDebounceButton() {
        assertEquals(
            BluetoothMusicCommand.MUTE.button,
            BluetoothMusicCommand.UNMUTE.button
        )
    }

    @Test
    fun nextAndPreviousHaveDistinctCommands() {
        assertTrue(BluetoothMusicCommand.NEXT.wireCommand != BluetoothMusicCommand.PREVIOUS.wireCommand)
        assertEquals("AT#MD", BluetoothMusicCommand.NEXT.wireCommand)
        assertEquals("AT#ME", BluetoothMusicCommand.PREVIOUS.wireCommand)
    }
}
