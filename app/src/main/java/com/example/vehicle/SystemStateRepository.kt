package com.example.vehicle

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import com.example.model.AdapterHealth
import com.example.model.BtCallPhase
import com.example.model.CapabilityConfidence
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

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
    }

    data class BrokerState(
        val bound: Boolean = false,
        val acc: Boolean? = null,
        val power: Boolean? = null,
        val inReverse: Boolean? = null,
        val volume: Int? = null,
        val btConnected: Boolean? = null,
        val btInCall: Boolean? = null,
        val btCallPhase: BtCallPhase = BtCallPhase.UNKNOWN,
        val networkConnected: Boolean? = null,
        val headlampState: Boolean? = null,
        val service2Bound: Boolean = false,
        val btConnectedService1: Boolean? = null,
        val btConnectedService2: Boolean? = null
    )

    private val _state = MutableStateFlow(BrokerState())
    val state: StateFlow<BrokerState> = _state.asStateFlow()

    @Volatile
    private var binder1: IBinder? = null

    @Volatile
    private var binder2: IBinder? = null

    private var lastBtPhoneTimestampMs = 0L
    private var pendingFirstPairValue: Int? = null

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
                    updateBluetoothConnection(service1 = v)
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
                    _state.value = _state.value.copy(inReverse = v)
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
            updateBluetoothConnection(service1 = null, service2 = null)
            _state.value = _state.value.copy(bound = false)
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
            updateBluetoothConnection(service2 = null)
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
        readSysBtCallProperty()
    }

    fun stop() {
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
        updateBluetoothConnection(service1 = null, service2 = null)
    }

    /**
     * sys.btcall is "true" during call, "false" after call, or unset ("") meaning UNKNOWN.
     */
    fun readSysBtCallProperty(): BtCallPhase {
        val prop = BinderHelper.getSystemProperty("sys.btcall", "")
        val phase = when {
            prop.equals("true", true) -> BtCallPhase.OUTGOING_OR_ACTIVE
            prop.equals("false", true) -> BtCallPhase.IDLE
            else -> BtCallPhase.UNKNOWN
        }
        if (phase != BtCallPhase.UNKNOWN) {
            _state.value = _state.value.copy(
                btCallPhase = phase,
                btInCall = (phase == BtCallPhase.OUTGOING_OR_ACTIVE)
            )
        }
        return phase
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
        updateBluetoothConnection(service1 = bt)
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
        updateBluetoothConnection(service2 = bt)
    }

    private fun updateBluetoothConnection(
        service1: Boolean? = _state.value.btConnectedService1,
        service2: Boolean? = _state.value.btConnectedService2
    ) {
        _state.value = _state.value.copy(
            btConnectedService1 = service1,
            btConnectedService2 = service2,
            btConnected = service1 ?: service2
        )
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
