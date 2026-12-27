package com.example.vehicle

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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * ZhongHong _logic_service repository (com.logic.common.aidl.ILogicInterface).
 * Registers Domain 1 (vehicle/power/reverse/illumination) and Domain 2 (media source/focus/buttons).
 * Never invokes closeSourceId; uses setSourceId / releaseSourceId safely.
 */
class LogicRepository(
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        const val SERVICE_NAME = "_logic_service"
        const val INTERFACE_DESCRIPTOR = "com.logic.common.aidl.ILogicInterface"
        const val CALLBACK_DESCRIPTOR = "com.logic.common.aidl.ILogicCallback"

        const val TX_REGISTER_CALLBACK = 1
        const val TX_UNREGISTER_CALLBACK = 2
        const val TX_SET_CMD = 3
        const val TX_GET_VALUE = 4
    }

    data class LogicState(
        val connected: Boolean = false,
        val accOn: Boolean? = null,
        val powerOn: Boolean? = null,
        val inReverse: Boolean? = null,
        val illuminationOn: Boolean? = null,
        val auxActive: Boolean? = null,
        val sourceId: Int = 4096,
        val previousSourceId: Int = 4096,
        val thirdSourceId: Int = 4096,
        val focusState: Int = 0,
        val inReverseUpdatedAtMs: Long = 0L
    )

    data class LogicMediaButtonEvent(val keyCode: Int, val sourceId: Int, val timestampMs: Long)
    data class LogicSourceChangedEvent(val newSourceId: Int, val extraCode: Int, val timestampMs: Long)

    private val _state = MutableStateFlow(LogicState())
    val state: StateFlow<LogicState> = _state.asStateFlow()

    private val _mediaButtons = MutableSharedFlow<LogicMediaButtonEvent>(extraBufferCapacity = 16)
    val mediaButtons: SharedFlow<LogicMediaButtonEvent> = _mediaButtons.asSharedFlow()

    private val _sourceChangedEvents = MutableSharedFlow<LogicSourceChangedEvent>(extraBufferCapacity = 16)
    val sourceChangedEvents: SharedFlow<LogicSourceChangedEvent> = _sourceChangedEvents.asSharedFlow()

    @Volatile
    private var logicBinder: IBinder? = null

    @Volatile
    private var registeredDomains = false

    private var reconnectJob: Job? = null

    private val callback = object : Binder() {
        init {
            attachInterface(null, CALLBACK_DESCRIPTOR)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == 1) {
                data.enforceInterface(CALLBACK_DESCRIPTOR)
                val event = data.readString() ?: ""
                val value = data.readString() ?: ""
                val extra = data.readString() ?: ""
                reply?.writeNoException()
                handleEvent(event, value, extra)
                return true
            }
            return super.onTransact(code, data, reply, flags)
        }
    }

    private val deathRecipient = IBinder.DeathRecipient {
        diagnostics.log("LogicRepository", "WARN", "_logic_service binder died")
        logicBinder = null
        registeredDomains = false
        _state.value = _state.value.copy(
            connected = false,
            inReverse = null,
            inReverseUpdatedAtMs = 0L
        )
        scheduleReconnect()
    }

    fun start() {
        scope.launch(ioDispatcher) { connectAndSnapshot() }
    }

    fun stop() {
        reconnectJob?.cancel()
        val binder = logicBinder
        if (binder != null && registeredDomains) {
            scope.launch(ioDispatcher) {
                unregisterDomain(binder, 1)
                unregisterDomain(binder, 2)
            }
        }
        try {
            binder?.unlinkToDeath(deathRecipient, 0)
        } catch (_: Throwable) {
        }
        logicBinder = null
        registeredDomains = false
        _state.value = _state.value.copy(
            connected = false,
            inReverse = null,
            inReverseUpdatedAtMs = 0L
        )
    }

    fun setSourceId(sourceId: Int) {
        scope.launch(ioDispatcher) {
            setCmd("setSourceId", sourceId.toString(), "")
            refreshSnapshot()
        }
    }

    fun releaseSourceId(sourceId: Int) {
        scope.launch(ioDispatcher) {
            setCmd("releaseSourceId", sourceId.toString(), "")
            refreshSnapshot()
        }
    }

    /**
     * Synchronously releases a source and reads the new active source back.
     * Must only be called on a worker/IO dispatcher when strict source transition ordering matters.
     */
    fun releaseSourceIdSync(sourceId: Int): Boolean {
        val binder = logicBinder ?: return false
        if (!binder.isBinderAlive) return false
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        val sent = try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeString("releaseSourceId")
            data.writeString(sourceId.toString())
            data.writeString("")
            if (!binder.transact(TX_SET_CMD, data, reply, 0)) return false
            reply.readException()
            true
        } catch (failure: Throwable) {
            diagnostics.log("LogicRepository", "WARN", "releaseSourceIdSync($sourceId) failed: " + (failure.message ?: "unknown"))
            false
        } finally {
            data.recycle()
            reply.recycle()
        }
        if (!sent || logicBinder !== binder || !binder.isBinderAlive) return false
        val observed = getValue("getSourceId", "").toIntOrNull() ?: return false
        _state.value = _state.value.copy(connected = true, sourceId = observed)
        return observed != sourceId
    }

    /**
     * Reserves a Logic source synchronously. Must only be called on an IO/worker dispatcher.
     * The caller must still verify the source-scoped focus and competing-player state.
     */
    fun setSourceIdSync(sourceId: Int): Boolean {
        val binder = logicBinder ?: return false
        if (!binder.isBinderAlive) return false
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        val sent = try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeString("setSourceId")
            data.writeString(sourceId.toString())
            data.writeString("")
            if (!binder.transact(TX_SET_CMD, data, reply, 0)) return false
            reply.readException()
            true
        } catch (failure: Throwable) {
            diagnostics.log("LogicRepository", "WARN", "setSourceIdSync($sourceId) failed: " + (failure.message ?: "unknown"))
            false
        } finally {
            data.recycle()
            reply.recycle()
        }
        if (!sent || logicBinder !== binder || !binder.isBinderAlive) return false
        val observed = getValue("getSourceId", "").toIntOrNull() ?: return false
        _state.value = _state.value.copy(connected = true, sourceId = observed)
        return observed == sourceId
    }

    /**
     * Reads Logic's source-scoped focus state. Unknown/malformed responses remain null.
     */
    fun queryHasFocusByIdSync(sourceId: Int): Boolean? {
        val binder = logicBinder ?: return null
        if (!binder.isBinderAlive) return null
        return when (getValue("hasFocusById", sourceId.toString()).trim().lowercase()) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }
    }

    /**
     * Fresh back-camera state query. Unknown values remain null so audio never starts while
     * reverse state cannot be established.
     */
    fun queryInReverseSync(): Boolean? {
        val binder = logicBinder ?: return null
        if (!binder.isBinderAlive) return null
        val reverse = when (getValue("isInBackState", "").trim().lowercase()) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }
        if (reverse != null && logicBinder === binder && binder.isBinderAlive) {
            _state.value = _state.value.copy(
                connected = true,
                inReverse = reverse,
                inReverseUpdatedAtMs = System.currentTimeMillis()
            )
        }
        return reverse
    }

    /**
     * Synchronously queries `getSourceId` from _logic_service (must be called off main/inside IO or worker).
     * Returns null if Logic binder is currently unavailable.
     */
    fun querySourceIdSync(): Int? {
        val binder = logicBinder ?: return null
        if (!binder.isBinderAlive) return null
        val src = getValue("getSourceId", "").toIntOrNull()
        if (src != null) {
            _state.value = _state.value.copy(connected = true, sourceId = src)
        }
        return src
    }

    fun refreshSnapshot() {
        scope.launch(ioDispatcher) {
            val binder = logicBinder ?: return@launch
            if (!binder.isBinderAlive) return@launch
            val src = getValue("getSourceId", "").toIntOrNull() ?: _state.value.sourceId
            val third = getValue("getThirdSourceId", "").toIntOrNull() ?: _state.value.thirdSourceId
            val focus = getValue("getFocusState", "").toIntOrNull() ?: _state.value.focusState
            val acc = getValue("isAccOn", "").toBooleanStrictOrNull()
            val pwr = getValue("isPowerOn", "").toBooleanStrictOrNull()
            val reverseRaw = getValue("isInBackState", "").trim()
            val rev = when {
                reverseRaw.equals("true", ignoreCase = true) -> true
                reverseRaw.equals("false", ignoreCase = true) -> false
                else -> null
            }
            val ill = getValue("isIllon", "").toBooleanStrictOrNull()
            val aux = getValue("isAuxState", "").toBooleanStrictOrNull()

            _state.value = _state.value.copy(
                connected = true,
                sourceId = src,
                thirdSourceId = third,
                focusState = focus,
                accOn = acc ?: _state.value.accOn,
                powerOn = pwr ?: _state.value.powerOn,
                inReverse = rev ?: _state.value.inReverse,
                inReverseUpdatedAtMs = if (rev != null) System.currentTimeMillis() else _state.value.inReverseUpdatedAtMs,
                illuminationOn = ill ?: _state.value.illuminationOn,
                auxActive = aux ?: _state.value.auxActive
            )
        }
    }

    private fun connectAndSnapshot() {
        val binder = BinderHelper.getSystemServiceBinder(SERVICE_NAME)
        if (binder == null || !binder.isBinderAlive) {
            diagnostics.updateAdapter(
                id = "logic_service",
                name = "ZhongHong Logic Service",
                activeRoute = SERVICE_NAME,
                confidence = CapabilityConfidence.FIELD_CONFIRMED,
                health = AdapterHealth.UNAVAILABLE,
                lastError = "ServiceManager returned null"
            )
            return
        }
        logicBinder = binder
        try {
            binder.linkToDeath(deathRecipient, 0)
        } catch (_: Throwable) {
        }
        if (!registeredDomains) {
            val d1 = registerDomain(binder, 1)
            val d2 = registerDomain(binder, 2)
            registeredDomains = d1 || d2
        }
        diagnostics.updateAdapter(
            id = "logic_service",
            name = "ZhongHong Logic Service",
            activeRoute = SERVICE_NAME,
            confidence = CapabilityConfidence.FIELD_CONFIRMED,
            health = if (registeredDomains) AdapterHealth.ACTIVE else AdapterHealth.DEGRADED,
            details = "Domains 1 & 2 registered=$registeredDomains"
        )
        refreshSnapshot()
    }

    private fun registerDomain(binder: IBinder, domain: Int): Boolean {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeInt(domain)
            data.writeStrongBinder(callback)
            binder.transact(TX_REGISTER_CALLBACK, data, reply, 0)
            reply.readException()
            true
        } catch (t: Throwable) {
            diagnostics.log("LogicRepository", "WARN", "registerDomain($domain) failed: ${t.message}")
            false
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun unregisterDomain(binder: IBinder, domain: Int) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeInt(domain)
            data.writeStrongBinder(callback)
            binder.transact(TX_UNREGISTER_CALLBACK, data, reply, 0)
            reply.readException()
        } catch (_: Throwable) {
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun getValue(key: String, extra: String): String {
        val binder = logicBinder ?: return ""
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeString(key)
            data.writeString(extra)
            binder.transact(TX_GET_VALUE, data, reply, 0)
            reply.readException()
            reply.readString() ?: ""
        } catch (_: Throwable) {
            ""
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun setCmd(cmd: String, value: String, extra: String) {
        val binder = logicBinder ?: return
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeString(cmd)
            data.writeString(value)
            data.writeString(extra)
            binder.transact(TX_SET_CMD, data, reply, 0)
            reply.readException()
        } catch (t: Throwable) {
            diagnostics.log("LogicRepository", "WARN", "setCmd($cmd) failed: ${t.message}")
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    internal fun handleEvent(event: String, value: String, extra: String) {
        val cur = _state.value
        when (event) {
            "onAccStateChanged" -> _state.value = cur.copy(accOn = value.equals("true", true))
            "onPowerStateChanged" -> _state.value = cur.copy(powerOn = value.equals("true", true))
            "onBackStateChanged" -> {
                val reverse = when {
                    value.trim().equals("true", ignoreCase = true) -> true
                    value.trim().equals("false", ignoreCase = true) -> false
                    else -> null
                }
                if (reverse != null) {
                    _state.value = cur.copy(
                        inReverse = reverse,
                        inReverseUpdatedAtMs = System.currentTimeMillis()
                    )
                }
            }
            "onIllStateChanged" -> _state.value = cur.copy(illuminationOn = value.equals("true", true))
            "onAuxStateChanged" -> _state.value = cur.copy(auxActive = value.equals("true", true))
            "onSourceChanged" -> {
                val newSrc = value.toIntOrNull() ?: cur.sourceId
                val extraCode = extra.toIntOrNull() ?: cur.sourceId
                _state.value = cur.copy(sourceId = newSrc, previousSourceId = extraCode)
                _sourceChangedEvents.tryEmit(
                    LogicSourceChangedEvent(
                        newSourceId = newSrc,
                        extraCode = extraCode,
                        timestampMs = System.currentTimeMillis()
                    )
                )
            }
            "onThirdSourceChanged" -> {
                val third = value.toIntOrNull() ?: cur.thirdSourceId
                _state.value = cur.copy(thirdSourceId = third)
            }
            "onFoucsStateChanged", "receiverFoucsStateChanged" -> {
                val focus = value.toIntOrNull() ?: cur.focusState
                _state.value = cur.copy(focusState = focus)
            }
            "onMediaButtonPressed" -> {
                val key = value.toIntOrNull()
                val src = extra.toIntOrNull() ?: cur.sourceId
                if (key != null) {
                    _mediaButtons.tryEmit(LogicMediaButtonEvent(key, src, System.currentTimeMillis()))
                }
            }
        }
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        reconnectJob = scope.launch(ioDispatcher) {
            delay(3_000L)
            connectAndSnapshot()
        }
    }
}
