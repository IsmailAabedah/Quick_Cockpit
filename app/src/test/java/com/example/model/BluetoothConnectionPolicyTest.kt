package com.example.model

import org.junit.Assert.assertEquals
import org.junit.Test

class BluetoothConnectionPolicyTest {
    private val now = 100_000L

    private fun resolve(
        broker: Boolean? = null,
        brokerAge: Long = 0L,
        setting: Boolean? = null,
        settingAge: Long = 0L,
        broadcast: Boolean? = null,
        broadcastAge: Long = 0L
    ) = BluetoothConnectionPolicy.resolve(
        brokerConnected = broker,
        brokerUpdatedAtMs = if (broker == null) 0L else now - brokerAge,
        settingsConnected = setting,
        settingsUpdatedAtMs = if (setting == null) 0L else now - settingAge,
        broadcastConnected = broadcast,
        broadcastUpdatedAtMs = if (broadcast == null) 0L else now - broadcastAge,
        nowMs = now
    )

    @Test
    fun freshBrokerConnectedWithNoContradictionIsConnected() {
        assertEquals(
            BluetoothConnectionStatus.CONNECTED,
            resolve(broker = true, brokerAge = 500L)
        )
    }

    @Test
    fun freshBrokerConnectedConflictingWithDisconnectEvidenceIsUnknownNotDisconnected() {
        assertEquals(
            BluetoothConnectionStatus.UNKNOWN,
            resolve(broker = true, brokerAge = 500L, setting = false, settingAge = 500L)
        )
    }

    @Test
    fun freshBrokerDisconnectedConflictingWithPositiveSettingIsUnknown() {
        assertEquals(
            BluetoothConnectionStatus.UNKNOWN,
            resolve(broker = false, brokerAge = 500L, setting = true, settingAge = 500L)
        )
    }

    @Test
    fun freshBrokerDisconnectedWithoutIndependentNegativeEvidenceRemainsUnknown() {
        assertEquals(
            BluetoothConnectionStatus.UNKNOWN,
            resolve(broker = false, brokerAge = 500L, setting = true, settingAge = 20_000L)
        )
    }

    @Test
    fun brokerAndIndependentFreshNegativeSettingConfirmDisconnection() {
        assertEquals(
            BluetoothConnectionStatus.DISCONNECTED,
            resolve(broker = false, brokerAge = 500L, setting = false, settingAge = 500L)
        )
    }

    @Test
    fun brokerAndIndependentFreshCloseBroadcastConfirmDisconnection() {
        assertEquals(
            BluetoothConnectionStatus.DISCONNECTED,
            resolve(broker = false, brokerAge = 500L, broadcast = false, broadcastAge = 500L)
        )
    }

    @Test
    fun staleBrokerCannotOverrideFreshSettingDisconnectionEvidence() {
        assertEquals(
            BluetoothConnectionStatus.UNKNOWN,
            resolve(broker = true, brokerAge = 20_000L, setting = false, settingAge = 500L)
        )
    }

    @Test
    fun matchingPositiveSettingsAndBroadcastEvidenceIsConnected() {
        assertEquals(
            BluetoothConnectionStatus.CONNECTED,
            resolve(setting = true, settingAge = 500L, broadcast = true, broadcastAge = 500L)
        )
    }

    @Test
    fun contradictorySettingsAndBroadcastEvidenceIsUnknown() {
        assertEquals(
            BluetoothConnectionStatus.UNKNOWN,
            resolve(setting = true, settingAge = 500L, broadcast = false, broadcastAge = 500L)
        )
    }

    @Test
    fun aSingleNegativeSettingWithoutBrokerConfirmationIsNotEnoughToShowDisconnected() {
        assertEquals(
            BluetoothConnectionStatus.UNKNOWN,
            resolve(setting = false, settingAge = 500L)
        )
    }

    @Test
    fun expiredEvidenceResolvesToUnknown() {
        assertEquals(
            BluetoothConnectionStatus.UNKNOWN,
            resolve(
                broker = true,
                brokerAge = 20_000L,
                setting = false,
                settingAge = 20_000L,
                broadcast = true,
                broadcastAge = 20_000L
            )
        )
    }
}
