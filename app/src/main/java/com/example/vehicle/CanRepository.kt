package com.example.vehicle

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import com.example.model.AdapterHealth
import com.example.model.CapabilityConfidence
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Read-only CAN Binder repository for com.zhonghong.can/.CanService.
 * Never calls execCmd/execExtraCmd and never accesses raw UART (/dev/ttyAMA*).
 */
class CanRepository(
    private val context: Context,
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        const val CAN_PACKAGE = "com.zhonghong.can"
        const val CAN_SERVICE_CLASS = "com.zhonghong.can.CanService"
        const val INTERFACE_DESCRIPTOR = "com.zhonghong.cancommon.ICanInterface"
        const val CALLBACK_DESCRIPTOR = "com.zhonghong.cancommon.ICanDataCallback"

        const val TRANSACTION_REGISTER_CALLBACK = 1
        const val TRANSACTION_UNREGISTER_CALLBACK = 2
        const val TRANSACTION_GET_ELEMENT_DATA_INFO = 5

        const val MODULE_CAR_SET = 1
        const val MODULE_TPMS = 2
        const val MODULE_CAR_STATUS = 3
        const val MODULE_AMBIENT_TEMP = 4
    }

    data class CanFrameSnapshot(
        val frames: Map<Int, ByteArray> = emptyMap(),
        val frameTimestampsMs: Map<Int, Long> = emptyMap()
    )

    private val _snapshot = MutableStateFlow(CanFrameSnapshot())
    val snapshot: StateFlow<CanFrameSnapshot> = _snapshot.asStateFlow()

    private val _isBound = MutableStateFlow(false)
    val isBound: StateFlow<Boolean> = _isBound.asStateFlow()

    @Volatile
    private var canBinder: IBinder? = null

    @Volatile
    private var callbackRegistered = false

    private var reconnectJob: Job? = null
    private var periodicPollJob: Job? = null
    private var backoffMs = 1500L

    private val canCallback = object : Binder() {
        init {
            attachInterface(null, CALLBACK_DESCRIPTOR)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == 1) {
                data.enforceInterface(CALLBACK_DESCRIPTOR)
                val moduleType = data.readInt()
                reply?.writeNoException()
                scope.launch(ioDispatcher) {
                    refreshModule(moduleType)
                }
                return true
            }
            return super.onTransact(code, data, reply, flags)
        }
    }

    private val deathRecipient = IBinder.DeathRecipient {
        diagnostics.log("CanRepository", "WARN", "CanService binder died; scheduling reconnect")
        invalidateConnection("Binder died")
        scheduleReconnect()
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service == null) return
            canBinder = service
            _isBound.value = true
            backoffMs = 1500L
            try {
                service.linkToDeath(deathRecipient, 0)
            } catch (_: Throwable) {
            }
            scope.launch(ioDispatcher) {
                registerCallbackInternal(service)
                refreshAllModules()
            }
            startPeriodicModulePoll()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            invalidateConnection("Service disconnected")
            scheduleReconnect()
        }
    }

    fun start() {
        bindServiceInternal()
    }

    fun stop() {
        reconnectJob?.cancel()
        periodicPollJob?.cancel()
        val binder = canBinder
        if (binder != null && callbackRegistered) {
            scope.launch(ioDispatcher) {
                unregisterCallbackInternal(binder)
            }
        }
        try {
            context.unbindService(connection)
        } catch (_: Throwable) {
        }
        invalidateConnection("Stopped")
    }

    fun refreshAllModules() {
        scope.launch(ioDispatcher) {
            listOf(MODULE_CAR_STATUS, MODULE_CAR_SET, MODULE_TPMS, MODULE_AMBIENT_TEMP).forEach {
                refreshModule(it)
            }
        }
    }

    fun refreshTpmsModule() {
        scope.launch(ioDispatcher) {
            refreshModule(MODULE_TPMS)
        }
    }

    private fun startPeriodicModulePoll() {
        periodicPollJob?.cancel()
        periodicPollJob = scope.launch(ioDispatcher) {
            while (true) {
                delay(12_000L)
                if (canBinder?.isBinderAlive == true) {
                    refreshModule(MODULE_TPMS)
                    refreshModule(MODULE_AMBIENT_TEMP)
                }
            }
        }
    }

    private fun bindServiceInternal() {
        try {
            val intent = Intent().apply {
                component = ComponentName(CAN_PACKAGE, CAN_SERVICE_CLASS)
            }
            val ok = context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            if (!ok) {
                diagnostics.updateAdapter(
                    id = "can_service",
                    name = "ZhongHong CAN Service",
                    activeRoute = CAN_SERVICE_CLASS,
                    confidence = CapabilityConfidence.FIELD_CONFIRMED,
                    health = AdapterHealth.UNAVAILABLE,
                    lastError = "bindService returned false"
                )
            }
        } catch (t: Throwable) {
            diagnostics.updateAdapter(
                id = "can_service",
                name = "ZhongHong CAN Service",
                activeRoute = CAN_SERVICE_CLASS,
                confidence = CapabilityConfidence.FIELD_CONFIRMED,
                health = AdapterHealth.UNAVAILABLE,
                lastError = t.message
            )
        }
    }

    private fun registerCallbackInternal(binder: IBinder) {
        if (callbackRegistered) return
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeStrongBinder(canCallback)
            binder.transact(TRANSACTION_REGISTER_CALLBACK, data, reply, 0)
            reply.readException()
            callbackRegistered = true
            diagnostics.updateAdapter(
                id = "can_service",
                name = "ZhongHong CAN Service",
                activeRoute = CAN_SERVICE_CLASS,
                confidence = CapabilityConfidence.FIELD_CONFIRMED,
                health = AdapterHealth.ACTIVE,
                details = "Bound + ICanDataCallback registered"
            )
        } catch (t: Throwable) {
            diagnostics.log("CanRepository", "ERROR", "registerCallback failed: ${t.message}")
            diagnostics.updateAdapter(
                id = "can_service",
                name = "ZhongHong CAN Service",
                activeRoute = CAN_SERVICE_CLASS,
                confidence = CapabilityConfidence.FIELD_CONFIRMED,
                health = AdapterHealth.DEGRADED,
                lastError = t.message
            )
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun unregisterCallbackInternal(binder: IBinder) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeStrongBinder(canCallback)
            binder.transact(TRANSACTION_UNREGISTER_CALLBACK, data, reply, 0)
            reply.readException()
        } catch (_: Throwable) {
        } finally {
            callbackRegistered = false
            data.recycle()
            reply.recycle()
        }
    }

    private fun refreshModule(moduleType: Int) {
        val binder = canBinder ?: return
        if (!binder.isBinderAlive) return
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeInt(moduleType)
            binder.transact(TRANSACTION_GET_ELEMENT_DATA_INFO, data, reply, 0)
            reply.readException()
            val parsed = CanSignalDecoder.parseElementDataParcel(reply)
            if (parsed.isNotEmpty()) {
                val now = System.currentTimeMillis()
                val cur = _snapshot.value
                val newFrames = cur.frames.toMutableMap()
                val newTimes = cur.frameTimestampsMs.toMutableMap()
                parsed.forEach { (id, bytes) ->
                    newFrames[id] = bytes
                    newTimes[id] = now
                    diagnostics.recordRawFrame(moduleType, id, bytes, now)
                }
                _snapshot.value = CanFrameSnapshot(newFrames, newTimes)
            }
        } catch (t: Throwable) {
            diagnostics.log("CanRepository", "WARN", "refreshModule($moduleType) error: ${t.message}")
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun invalidateConnection(reason: String) {
        periodicPollJob?.cancel()
        try {
            canBinder?.unlinkToDeath(deathRecipient, 0)
        } catch (_: Throwable) {
        }
        canBinder = null
        callbackRegistered = false
        _isBound.value = false
        diagnostics.updateAdapter(
            id = "can_service",
            name = "ZhongHong CAN Service",
            activeRoute = CAN_SERVICE_CLASS,
            confidence = CapabilityConfidence.FIELD_CONFIRMED,
            health = AdapterHealth.UNAVAILABLE,
            lastError = reason
        )
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch(ioDispatcher) {
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
            bindServiceInternal()
        }
    }
}
