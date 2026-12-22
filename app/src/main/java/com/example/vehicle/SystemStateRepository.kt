package com.example.vehicle

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.database.ContentObserver
import android.net.Uri
import android.os.Binder
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.model.AdapterHealth
import com.example.model.BluetoothConnectionPolicy
import com.example.model.BluetoothConnectionStatus
import com.example.model.BtCallPhase
import com.example.model.CapabilityConfidence
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Binds com.zhonghong.aidlserver/.service.SystemStateService (and optional SystemStateService2).
 * Does NOT call getTuidNumber() to avoid reading device identifiers.
 */
class SystemStateRepository(
    private val context: Context,
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        const val PKG = "com.zhonghong.aidlserver"
        const val SERVICE_1 = "com.zhonghong.aidlserver.service.SystemStateService"
        const val SERVICE_2 = "com.zhonghong.aidlserver.service.SystemStateService2"
        const val IFACE_1 = "com.zhonghong.aidlib.state.SystemStateInterface"
        const val CB_1 = "com.zhonghong.aidlib.state.SystemStateCallBack"
        const val IFACE_2 = "com.zhonghong.aidlib.state.SystemStateInterface2"

        const val TX_REG_1 = 1
        const val TX_UNREG_1 = 2
        const val TX_GET_NET_1 = 4
        const val TX_GET_BT_CONN_1 = 5
        const val TX_GET_BT_INCALL_1 = 6

        const val TX2_GET_BOOL = 8
        const val TX2_GET_INT = 9
        private const val BLUETOOTH_POLL_INTERVAL_MS = 2_500L
    }

    data class BrokerState(
        val bound: Boolean = false,
        val acc: Boolean? = null,
        val power: Boolean? = null,
        val inReverse: Boolean? = null,
        val volume: Int? = null,
        val btConnected: Boolean? = null,
        val btConnectionStatus: BluetoothConnectionStatus = BluetoothConnectionStatus.UNKNOWN,
        val btConnectionUpdatedAtMs: Long = 0L,
        val btInCall: Boolean? = null,
        val btCallPhase: BtCallPhase = BtCallPhase.UNKNOWN,
        val networkConnected: Boolean? = null,
        val headlampState: Boolean? = null,
        val service2Bound: Boolean = false,
        val btConnectedService1: Boolean? = null,
        val btConnectedService2: Boolean? = null,
        val inReverseUpdatedAtMs: Long = 0L
    )

    private val _state = MutableStateFlow(BrokerState())
    val state: StateFlow<BrokerState> = _state.asStateFlow()

    @Volatile
    private var binder1: IBinder? = null

    @Volatile
    private var binder2: IBinder? = null

    private var lastBtPhoneTimestampMs = 0L
    private var pendingFirstPairValue: Int? = null

    private val bluetoothLock = Any()
    private var service1BluetoothConnected: Boolean? = null
    private var service1BluetoothUpdatedAtMs = 0L
    private var service1FalseSamples = 0
    private var service2BluetoothConnected: Boolean? = null
    private var service2BluetoothUpdatedAtMs = 0L
    private var service2FalseSamples = 0
    private var settingsBluetoothConnected: Boolean? = null
    private var settingsBluetoothUpdatedAtMs = 0L
    private var broadcastBluetoothConnected: Boolean? = null
    private var broadcastBluetoothUpdatedAtMs = 0L
    private var settingsObserverRegistered = false
    private var connectionReceiverRegistered = false
    private var bluetoothPollingJob: Job? = null

    private val bluetoothSettingsObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            refreshSettingsBluetoothConnection()
        }
    }

    private val bluetoothConnectionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                "net.easyconn.bt.connected",
                "net.easyconn.bt.opened",
                "com.zhonghong.bt.connected" -> recordBroadcastBluetoothConnection(true)
                "net.easyconn.bt.closed" -> recordBroadcastBluetoothConnection(false)
            }
        }
    }

    private val callback1 = object : Binder() {
        init {
            attachInterface(null, CB_1)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            return when (code) {
                1 -> { // notifyHeadlampState(boolean)
                    data.enforceInterface(CB_1)
                    val v = data.readInt() != 0
                    reply?.writeNoException()
                    _state.value = _state.value.copy(headlampState = v)
                    true
                }
                2 -> { // notifyVOL(int)
                    data.enforceInterface(CB_1)
                    val v = data.readInt()
                    reply?.writeNoException()
                    _state.value = _state.value.copy(volume = v)
                    true
                }
                3 -> { // notifyBTPhoneState(int)
                    data.enforceInterface(CB_1)
                    val v = data.readInt()
                    reply?.writeNoException()
                    handleBtPhoneStateEvent(v, System.currentTimeMillis())
                    true
                }
                4 -> { // notifyACC(boolean)
                    data.enforceInterface(CB_1)
                    val v = data.readInt() != 0
                    reply?.writeNoException()
                    _state.value = _state.value.copy(acc = v)
                    true
                }
                5 -> { // notifyBTState(boolean)
                    data.enforceInterface(CB_1)
                    val v = data.readInt() != 0
                    reply?.writeNoException()
                    recordServiceBluetoothConnection(service = 1, connected = v)
                    true
                }
                6 -> { // notifyNetworkState(boolean)
                    data.enforceInterface(CB_1)
                    val v = data.readInt() != 0
                    reply?.writeNoException()
                    _state.value = _state.value.copy(networkConnected = v)
                    true
                }
                7 -> { // notifyBackState(boolean)
                    data.enforceInterface(CB_1)
                    val v = data.readInt() != 0
                    reply?.writeNoException()
                    _state.value = _state.value.copy(
                        inReverse = v,
                        inReverseUpdatedAtMs = System.currentTimeMillis()
                    )
                    true
                }
                8 -> { // notifyPowerState(boolean)
                    data.enforceInterface(CB_1)
                    val v = data.readInt() != 0
                    reply?.writeNoException()
                    _state.value = _state.value.copy(power = v)
                    true
                }
                else -> super.onTransact(code, data, reply, flags)
            }
        }
    }

    private val conn1 = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            binder1 = service ?: return
            _state.value = _state.value.copy(bound = true)
            scope.launch(ioDispatcher) {
                registerCallback1(service)
                snapshot1(service)
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binder1 = null
            clearServiceBluetoothConnection(service = 1)
            _state.value = _state.value.copy(
                bound = false,
                inReverse = null,
                inReverseUpdatedAtMs = 0L
            )
            // Refresh the secondary getter rather than trusting its old snapshot after the
            // primary broker disconnects.
            binder2?.let { secondary ->
                scope.launch(ioDispatcher) { snapshot2(secondary) }
            }
        }
    }

    private val conn2 = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            binder2 = service ?: return
            _state.value = _state.value.copy(service2Bound = true)
            scope.launch(ioDispatcher) { snapshot2(service) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binder2 = null
            clearServiceBluetoothConnection(service = 2)
            _state.value = _state.value.copy(service2Bound = false)
        }
    }

    fun start() {
        try {
            val ok1 = context.bindService(
                Intent().setComponent(ComponentName(PKG, SERVICE_1)),
                conn1,
                Context.BIND_AUTO_CREATE
            )
            if (!ok1) {
                diagnostics.updateAdapter(
                    id = "system_state_broker",
                    name = "SystemState Broker",
                    activeRoute = SERVICE_1,
                    confidence = CapabilityConfidence.FIELD_CONFIRMED,
                    health = AdapterHealth.UNAVAILABLE,
                    lastError = "bindService returned false"
                )
            }
            context.bindService(
                Intent().setComponent(ComponentName(PKG, SERVICE_2)),
                conn2,
                Context.BIND_AUTO_CREATE
            )
        } catch (t: Throwable) {
            diagnostics.log("SystemStateRepository", "WARN", "Bind error: ${t.message}")
        }
        startBluetoothConnectionMonitor()
        readSysBtCallProperty()
    }

    fun stop() {
        bluetoothPollingJob?.cancel()
        bluetoothPollingJob = null
        if (settingsObserverRegistered) {
            runCatching { context.contentResolver.unregisterContentObserver(bluetoothSettingsObserver) }
            settingsObserverRegistered = false
        }
        if (connectionReceiverRegistered) {
            runCatching { context.unregisterReceiver(bluetoothConnectionReceiver) }
            connectionReceiverRegistered = false
        }
        val b1 = binder1
        if (b1 != null) {
            scope.launch(ioDispatcher) { unregisterCallback1(b1) }
        }
        try {
            context.unbindService(conn1)
        } catch (_: Throwable) {
        }
        try {
            context.unbindService(conn2)
        } catch (_: Throwable) {
        }
        binder1 = null
        binder2 = null
        _state.value = _state.value.copy(
            bound = false,
            service2Bound = false,
            inReverse = null,
            inReverseUpdatedAtMs = 0L
        )
        synchronized(bluetoothLock) {
            service1BluetoothConnected = null
            service1BluetoothUpdatedAtMs = 0L
            service1FalseSamples = 0
            service2BluetoothConnected = null
            service2BluetoothUpdatedAtMs = 0L
            service2FalseSamples = 0
            settingsBluetoothConnected = null
            settingsBluetoothUpdatedAtMs = 0L
            broadcastBluetoothConnected = null
            broadcastBluetoothUpdatedAtMs = 0L
        }
        refreshBluetoothConnection()
    }

    /**
     * sys.btcall is "true" during call, "false" after call, or unset ("") meaning UNKNOWN.
     */
    /**
     * The head unit's sys.btcall value has no verified non-empty semantics.
     * Keep it UNKNOWN rather than manufacturing an idle or active call state.
     */
    fun readSysBtCallProperty(): BtCallPhase {
        BinderHelper.getSystemProperty("sys.btcall", "")
        return BtCallPhase.UNKNOWN
    }

    /**
     * Field-observed outgoing call sequence:
     * Paired same-ms values (0 then 2 at start, 7 then 3 at end). Act on the second value in a pair.
     */
    fun handleBtPhoneStateEvent(value: Int, nowMs: Long) {
        val dt = nowMs - lastBtPhoneTimestampMs
        lastBtPhoneTimestampMs = nowMs
        if (dt <= 80L && pendingFirstPairValue != null) {
            // Second value of the pair
            val phase = when (value) {
                2 -> BtCallPhase.OUTGOING_OR_ACTIVE
                3 -> BtCallPhase.ENDED
                else -> _state.value.btCallPhase
            }
            pendingFirstPairValue = null
            _state.value = _state.value.copy(
                btCallPhase = phase,
                btInCall = (phase == BtCallPhase.OUTGOING_OR_ACTIVE)
            )
        } else {
            pendingFirstPairValue = value
            if (value == 2) {
                _state.value = _state.value.copy(
                    btCallPhase = BtCallPhase.OUTGOING_OR_ACTIVE,
                    btInCall = true
                )
            } else if (value == 3) {
                _state.value = _state.value.copy(
                    btCallPhase = BtCallPhase.ENDED,
                    btInCall = false
                )
            }
        }
    }

    private fun registerCallback1(binder: IBinder) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(IFACE_1)
            data.writeStrongBinder(callback1)
            binder.transact(TX_REG_1, data, reply, 0)
            reply.readException()
            diagnostics.updateAdapter(
                id = "system_state_broker",
                name = "SystemState Broker",
                activeRoute = SERVICE_1,
                confidence = CapabilityConfidence.FIELD_CONFIRMED,
                health = AdapterHealth.ACTIVE,
                details = "Bound + callbacks active"
            )
        } catch (t: Throwable) {
            diagnostics.log("SystemStateRepository", "WARN", "registerCallback1 error: ${t.message}")
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun unregisterCallback1(binder: IBinder) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(IFACE_1)
            data.writeStrongBinder(callback1)
            binder.transact(TX_UNREG_1, data, reply, 0)
            reply.readException()
        } catch (_: Throwable) {
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun snapshot1(binder: IBinder) {
        val net = transactBoolGetter(binder, IFACE_1, TX_GET_NET_1)
        val bt = transactBoolGetter(binder, IFACE_1, TX_GET_BT_CONN_1)
        val inCall = transactBoolGetter(binder, IFACE_1, TX_GET_BT_INCALL_1)
        _state.value = _state.value.copy(
            networkConnected = net ?: _state.value.networkConnected,
            btInCall = inCall ?: _state.value.btInCall
        )
        bt?.let { recordServiceBluetoothConnection(service = 1, connected = it) }
    }

    private fun snapshot2(binder: IBinder) {
        val acc = getBoolInfo2(binder, 1000, 1001)
        val pwr = getBoolInfo2(binder, 1000, 1003)
        val vol = getIntInfo2(binder, 1000, 1004)
        val bt = getBoolInfo2(binder, 2000, 2001)
        _state.value = _state.value.copy(
            acc = acc ?: _state.value.acc,
            power = pwr ?: _state.value.power,
            volume = vol ?: _state.value.volume
        )
        bt?.let { recordServiceBluetoothConnection(service = 2, connected = it) }
    }

    /**
     * Re-poll the field-tested ZhongHong broker instead of trusting the one-time start snapshot.
     * Settings and EasyConnected broadcasts remain corroborating signals, not independent page state.
     */
    private fun startBluetoothConnectionMonitor() {
        if (!settingsObserverRegistered) {
            listOf("bt_connected", "key_bluetooth_state").forEach { key ->
                runCatching {
                    context.contentResolver.registerContentObserver(
                        Settings.System.getUriFor(key),
                        false,
                        bluetoothSettingsObserver
                    )
                }.onFailure { error ->
                    diagnostics.log(
                        "SystemStateRepository",
                        "WARN",
                        "Unable to observe Bluetooth setting $key: ${error.message}"
                    )
                }
            }
            settingsObserverRegistered = true
        }

        if (!connectionReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction("net.easyconn.bt.connected")
                addAction("net.easyconn.bt.opened")
                addAction("net.easyconn.bt.closed")
                addAction("com.zhonghong.bt.connected")
            }
            runCatching {
                ContextCompat.registerReceiver(
                    context,
                    bluetoothConnectionReceiver,
                    filter,
                    ContextCompat.RECEIVER_EXPORTED
                )
                connectionReceiverRegistered = true
            }.onFailure { error ->
                diagnostics.log(
                    "SystemStateRepository",
                    "WARN",
                    "Unable to register Bluetooth connection receiver: ${error.message}"
                )
            }
        }

        refreshSettingsBluetoothConnection()
        bluetoothPollingJob?.cancel()
        bluetoothPollingJob = scope.launch(ioDispatcher) {
            while (isActive) {
                binder1?.let { runCatching { snapshot1(it) } }
                binder2?.let { runCatching { snapshot2(it) } }
                refreshSettingsBluetoothConnection()
                refreshBluetoothConnection()
                delay(BLUETOOTH_POLL_INTERVAL_MS)
            }
        }
    }

    private fun refreshSettingsBluetoothConnection() {
        val rawConnected = runCatching {
            Settings.System.getString(context.contentResolver, "bt_connected")
        }.getOrNull()?.trim()?.lowercase(Locale.US)
        val keyBluetoothState = runCatching {
            Settings.System.getString(context.contentResolver, "key_bluetooth_state")?.toIntOrNull()
        }.getOrNull()
        val rawValue = when (rawConnected) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }
        // The observed value 2 is a positive connection signal. Other undocumented values
        // are deliberately not interpreted as a disconnection.
        val value = if (keyBluetoothState == 2) true else rawValue
        synchronized(bluetoothLock) {
            if (value == null) {
                settingsBluetoothConnected = null
                settingsBluetoothUpdatedAtMs = 0L
            } else if (settingsBluetoothConnected != value || settingsBluetoothUpdatedAtMs == 0L) {
                // Do not make an unchanged stale setting look fresh merely because it was polled.
                settingsBluetoothConnected = value
                settingsBluetoothUpdatedAtMs = System.currentTimeMillis()
            }
        }
        refreshBluetoothConnection()
    }

    private fun recordBroadcastBluetoothConnection(connected: Boolean) {
        synchronized(bluetoothLock) {
            broadcastBluetoothConnected = connected
            broadcastBluetoothUpdatedAtMs = System.currentTimeMillis()
        }
        refreshBluetoothConnection()
    }

    private fun recordServiceBluetoothConnection(service: Int, connected: Boolean) {
        synchronized(bluetoothLock) {
            val now = System.currentTimeMillis()
            if (service == 1) {
                service1BluetoothConnected = connected
                service1BluetoothUpdatedAtMs = now
                service1FalseSamples = if (connected) 0 else service1FalseSamples + 1
            } else {
                service2BluetoothConnected = connected
                service2BluetoothUpdatedAtMs = now
                service2FalseSamples = if (connected) 0 else service2FalseSamples + 1
            }
        }
        refreshBluetoothConnection()
    }

    private fun clearServiceBluetoothConnection(service: Int) {
        synchronized(bluetoothLock) {
            if (service == 1) {
                service1BluetoothConnected = null
                service1BluetoothUpdatedAtMs = 0L
                service1FalseSamples = 0
            } else {
                service2BluetoothConnected = null
                service2BluetoothUpdatedAtMs = 0L
                service2FalseSamples = 0
            }
        }
        refreshBluetoothConnection()
    }

    private fun refreshBluetoothConnection() {
        // Resolve and publish under the same lock. Otherwise two simultaneous callbacks
        // could publish their snapshots out of order and let an older result overwrite a newer one.
        synchronized(bluetoothLock) {
            val now = System.currentTimeMillis()
            val service1Fresh = service1BluetoothUpdatedAtMs > 0L &&
                now >= service1BluetoothUpdatedAtMs &&
                now - service1BluetoothUpdatedAtMs <= BluetoothConnectionPolicy.BROKER_MAX_AGE_MS
            val service2Fresh = service2BluetoothUpdatedAtMs > 0L &&
                now >= service2BluetoothUpdatedAtMs &&
                now - service2BluetoothUpdatedAtMs <= BluetoothConnectionPolicy.BROKER_MAX_AGE_MS

            // Service 1 is the field-confirmed authority. Service 2 is a fallback only
            // while Service 1 is unavailable or its last sample has expired.
            val primaryFresh = service1Fresh
            val brokerValue = if (primaryFresh) service1BluetoothConnected else service2BluetoothConnected
            val brokerTimestamp = if (primaryFresh) service1BluetoothUpdatedAtMs else service2BluetoothUpdatedAtMs
            val falseSamples = if (primaryFresh) service1FalseSamples else service2FalseSamples
            val brokerConnected = when (brokerValue) {
                true -> true
                false -> false.takeIf { falseSamples >= 2 }
                null -> null
            }

            val resolved = BluetoothConnectionPolicy.resolve(
                brokerConnected = brokerConnected,
                brokerUpdatedAtMs = brokerTimestamp,
                settingsConnected = settingsBluetoothConnected,
                settingsUpdatedAtMs = settingsBluetoothUpdatedAtMs,
                broadcastConnected = broadcastBluetoothConnected,
                broadcastUpdatedAtMs = broadcastBluetoothUpdatedAtMs,
                nowMs = now
            )
            val updatedAt = maxOf(
                brokerTimestamp,
                settingsBluetoothUpdatedAtMs,
                broadcastBluetoothUpdatedAtMs
            )
            _state.value = _state.value.copy(
                btConnected = when (resolved) {
                    BluetoothConnectionStatus.CONNECTED -> true
                    BluetoothConnectionStatus.DISCONNECTED -> false
                    BluetoothConnectionStatus.UNKNOWN -> null
                },
                btConnectionStatus = resolved,
                btConnectionUpdatedAtMs = updatedAt,
                btConnectedService1 = service1BluetoothConnected,
                btConnectedService2 = service2BluetoothConnected
            )
        }
    }

    private fun transactBoolGetter(binder: IBinder, iface: String, code: Int): Boolean? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(iface)
            binder.transact(code, data, reply, 0)
            reply.readException()
            reply.readInt() != 0
        } catch (_: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun getBoolInfo2(binder: IBinder, category: Int, type: Int): Boolean? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(IFACE_2)
            data.writeInt(category)
            data.writeInt(type)
            binder.transact(TX2_GET_BOOL, data, reply, 0)
            reply.readException()
            reply.readInt() != 0
        } catch (_: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun getIntInfo2(binder: IBinder, category: Int, type: Int): Int? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(IFACE_2)
            data.writeInt(category)
            data.writeInt(type)
            binder.transact(TX2_GET_INT, data, reply, 0)
            reply.readException()
            reply.readInt()
        } catch (_: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}
