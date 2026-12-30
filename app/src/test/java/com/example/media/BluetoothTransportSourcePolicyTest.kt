package com.example.media

import com.example.model.MediaSourceType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothTransportSourcePolicyTest {

    @Test
    fun onlyConfirmedFocusedBluetoothWithoutLocalUsbLeaseCanSkipSourceSelection() {
        assertTrue(BluetoothTransportSourcePolicy.canDispatchDirectly(3, hasLocalUsbLease = false))
        assertFalse(BluetoothTransportSourcePolicy.canDispatchDirectly(3, hasLocalUsbLease = true))
        assertFalse(BluetoothTransportSourcePolicy.canDispatchDirectly(4099, hasLocalUsbLease = false))
        assertFalse(BluetoothTransportSourcePolicy.canDispatchDirectly(1, hasLocalUsbLease = false))
        assertFalse(BluetoothTransportSourcePolicy.canDispatchDirectly(null, hasLocalUsbLease = false))
    }

    @Test
    fun bluetoothTargetRecognizesBothBluetoothLogicStatesButNotAnotherLiveSource() {
        assertTrue(
            BluetoothTransportSourcePolicy.isBluetoothTargetAlreadySelected(
                target = MediaSourceType.BLUETOOTH_MUSIC,
                previous = MediaSourceType.THIRD_PARTY,
                logicSourceId = 3
            )
        )
        assertTrue(
            BluetoothTransportSourcePolicy.isBluetoothTargetAlreadySelected(
                target = MediaSourceType.BLUETOOTH_MUSIC,
                previous = MediaSourceType.THIRD_PARTY,
                logicSourceId = 4099
            )
        )
        assertTrue(
            BluetoothTransportSourcePolicy.isBluetoothTargetAlreadySelected(
                target = MediaSourceType.BLUETOOTH_MUSIC,
                previous = MediaSourceType.BLUETOOTH_MUSIC,
                logicSourceId = null
            )
        )
        assertFalse(
            BluetoothTransportSourcePolicy.isBluetoothTargetAlreadySelected(
                target = MediaSourceType.BLUETOOTH_MUSIC,
                previous = MediaSourceType.BLUETOOTH_MUSIC,
                logicSourceId = 1
            )
        )
        assertFalse(
            BluetoothTransportSourcePolicy.isBluetoothTargetAlreadySelected(
                target = MediaSourceType.RADIO,
                previous = MediaSourceType.BLUETOOTH_MUSIC,
                logicSourceId = 3
            )
        )
    }

    @Test
    fun activeBluetoothOutputIsNotMistakenForCompetingAndroidPlayback() {
        val bluetoothAlreadySelected =
            BluetoothTransportSourcePolicy.isBluetoothTargetAlreadySelected(
                target = MediaSourceType.BLUETOOTH_MUSIC,
                previous = MediaSourceType.THIRD_PARTY,
                logicSourceId = 3
            )

        assertFalse(
            BluetoothTransportSourcePolicy.requiresCompetingAppSilence(
                target = MediaSourceType.BLUETOOTH_MUSIC,
                previous = MediaSourceType.THIRD_PARTY,
                bluetoothTargetAlreadySelected = bluetoothAlreadySelected,
                audioManagerMusicActive = true
            )
        )
    }

    @Test
    fun switchingFromAnotherSourceStillUsesCompetingPlaybackProtection() {
        val bluetoothAlreadySelected =
            BluetoothTransportSourcePolicy.isBluetoothTargetAlreadySelected(
                target = MediaSourceType.BLUETOOTH_MUSIC,
                previous = MediaSourceType.THIRD_PARTY,
                logicSourceId = 1
            )

        assertFalse(bluetoothAlreadySelected)
        assertTrue(
            BluetoothTransportSourcePolicy.requiresCompetingAppSilence(
                target = MediaSourceType.BLUETOOTH_MUSIC,
                previous = MediaSourceType.THIRD_PARTY,
                bluetoothTargetAlreadySelected = bluetoothAlreadySelected,
                audioManagerMusicActive = false
            )
        )
    }

    @Test
    fun globalMusicActivityStillProtectsOtherFactoryDestinations() {
        assertTrue(
            BluetoothTransportSourcePolicy.requiresCompetingAppSilence(
                target = MediaSourceType.RADIO,
                previous = MediaSourceType.BLUETOOTH_MUSIC,
                bluetoothTargetAlreadySelected = false,
                audioManagerMusicActive = true
            )
        )
    }
}
