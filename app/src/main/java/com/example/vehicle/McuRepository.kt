package com.example.vehicle

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import com.example.model.AdapterHealth
import com.example.model.AudioEqPreset
import com.example.model.CapabilityConfidence
import com.example.model.McuAudioSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.nio.charset.StandardCharsets

/**
 * ZhongHong MCU service repository (`zhonghong.mcu`, `android.zhonghong.IMcuService`).
 * Implements the non-standard Parcel reply protocol (no readException(), trailing 4-byte int status,
 * NUL-trimmed UTF-8 outer JSON wrapper -> inner `result` JSON), allow-listed reversible writes
 * with read-back & restore, and Domain 4 steering-wheel hard-key listener.
 */
class McuRepository(
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        const val SERVICE_NAME = "zhonghong.mcu"
        const val INTERFACE_DESCRIPTOR = "android.zhonghong.IMcuService"
        const val LISTENER_DESCRIPTOR = "android.zhonghong.IDataChangedListener"

        const val TX_GET_TEST = 2
        const val TX_OBTAIN_INFO = 3
        const val TX_SEND_INFO = 4
        const val TX_REGIST_LISTENER = 5
        const val TX_UNREGIST_LISTENER = 6

        const val DOMAIN_RADIO = 1
        const val DOMAIN_SOUND = 2
        const val DOMAIN_SYSTEM_STATE = 3
        const val DOMAIN_HARD_KEY = 4

        val CONFIRMED_DOMAIN2_WRITE_KEYS = setOf(
            "SYS_VOL", "SYS_MUTE", "SYS_LOUD", "SYS_BEEP", "SYS_BEEPVOL",
            "bass", "SYS_MID", "treb", "audiobal", "audiofade",
            "SYS_GPSVOL", "SYS_TTSVOL", "SYS_BTVOL"
        )
    }

    data class HardKeyEvent(val rawCode: Int, val timestampMs: Long)

    private val _audioSettings = MutableStateFlow(McuAudioSettings())
    val audioSettings: StateFlow<McuAudioSettings> = _audioSettings.asStateFlow()

    private val _radioJson = MutableStateFlow<JSONObject?>(null)
    val radioJson: StateFlow<JSONObject?> = _radioJson.asStateFlow()

    private val _mcuSourceId = MutableStateFlow<Int?>(null)
    val mcuSourceId: StateFlow<Int?> = _mcuSourceId.asStateFlow()

    private val _hardKeyEvents = MutableSharedFlow<HardKeyEvent>(extraBufferCapacity = 16)
    val hardKeyEvents: SharedFlow<HardKeyEvent> = _hardKeyEvents.asSharedFlow()

    private var savedInitialSoundSnapshot: Map<String, Int>? = null

    // Drain queued commands only while work exists. A repository constructed for a short-lived
    // component or unit test must not create an idle coroutine that waits forever on a channel.
    private val navigationVoiceLock = Any()
    private val navigationVoiceCommands = java.util.ArrayDeque<Boolean>()
    private var navigationVoiceWorker: kotlinx.coroutines.Job? = null
    private var lastAppliedNavigationVoiceState: Boolean? = null

    private fun startNavigationVoiceWorkerIfNeeded(): kotlinx.coroutines.Job? {
        val current = navigationVoiceWorker
        if (current != null && !current.isCompleted) return null
        return scope.launch(ioDispatcher, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            drainNavigationVoiceCommands()
        }.also { navigationVoiceWorker = it }
    }

    private suspend fun drainNavigationVoiceCommands() {
        while (true) {
            val active: Boolean? = synchronized(navigationVoiceLock) {
                if (navigationVoiceCommands.isEmpty()) {
                    navigationVoiceWorker = null
                    null
                } else {
                    navigationVoiceCommands.removeFirst()
                }
            } ?: return

            if (lastAppliedNavigationVoiceState == active) continue

            val payload = JSONObject()
                .put("NAVI_VOICE", if (active) 1 else 0)
                .toString()
            var sent = false
            for (attempt in 0 until 3) {
                if (sendInfoRaw(DOMAIN_SYSTEM_STATE, payload)) {
                    sent = true
                    break
                }
                if (attempt < 2) delay(150L)
            }
            if (sent) {
                lastAppliedNavigationVoiceState = active
                diagnostics.log(
                    "McuRepository",
                    "INFO",
                    "Native NAVI_VOICE=" + (if (active) 1 else 0) + " command accepted"
                )
            } else {
                diagnostics.log(
                    "McuRepository",
                    "WARN",
                    "Native NAVI_VOICE=" + (if (active) 1 else 0) + " command failed after retries"
                )
            }
        }
    }

    @Volatile
    private var mcuBinder: IBinder? = null

    @Volatile
    private var domain4Registered = false

    private val dataChangedListener = object : Binder() {
        init {
            attachInterface(null, LISTENER_DESCRIPTOR)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == 2) {
                data.enforceInterface(LISTENER_DESCRIPTOR)
                val domain = data.readInt()
                val cmd = data.readInt()
                val arg = data.readInt()
                if (domain == DOMAIN_HARD_KEY) {
                    val remaining = mutableListOf<Int>()
                    while (data.dataAvail() >= 4 && remaining.size < 8) {
                        remaining.add(data.readInt())
                    }
                    val rawCode = when {
                        cmd == 3 && arg == 4 && remaining.size >= 4 -> remaining[3] and 0xFF
                        remaining.isNotEmpty() -> remaining.last() and 0xFF
                        arg > 0 -> arg and 0xFF
                        else -> 0
                    }
                    if (rawCode > 0) {
                        _hardKeyEvents.tryEmit(HardKeyEvent(rawCode, System.currentTimeMillis()))
                    }
                }
                reply?.writeNoException()
                return true
            }
            return super.onTransact(code, data, reply, flags)
        }
    }

    fun start() {
        scope.launch(ioDispatcher) {
            connectAndReadInitial()
        }
    }

    fun stop() {
        val binder = mcuBinder
        if (binder != null && domain4Registered) {
            scope.launch(ioDispatcher) {
                unregisterDomain4Listener(binder)
            }
        }
        mcuBinder = null
        domain4Registered = false
    }

    fun refreshAll() {
        scope.launch(ioDispatcher) {
            readDomain1Radio()
            readDomain2Sound()
            readDomain3System()
        }
    }

    private fun connectAndReadInitial() {
        val binder = BinderHelper.getSystemServiceBinder(SERVICE_NAME)
        if (binder == null || !binder.isBinderAlive) {
            diagnostics.updateAdapter(
                id = "mcu_service",
                name = "ZhongHong MCU Service",
                activeRoute = SERVICE_NAME,
                confidence = CapabilityConfidence.FIELD_CONFIRMED,
                health = AdapterHealth.UNAVAILABLE,
                lastError = "ServiceManager returned null"
            )
            return
        }
        mcuBinder = binder
        domain4Registered = registerDomain4Listener(binder)
        val soundOk = readDomain2Sound()
        readDomain1Radio()
        readDomain3System()

        diagnostics.updateAdapter(
            id = "mcu_service",
            name = "ZhongHong MCU Service",
            activeRoute = SERVICE_NAME,
            confidence = CapabilityConfidence.FIELD_CONFIRMED,
            health = if (soundOk) AdapterHealth.ACTIVE else AdapterHealth.DEGRADED,
            details = "Domain4 hard-key registered=$domain4Registered"
        )
    }

    private fun registerDomain4Listener(binder: IBinder): Boolean {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeInt(DOMAIN_HARD_KEY)
            data.writeStrongBinder(dataChangedListener)
            binder.transact(TX_REGIST_LISTENER, data, reply, 0)
            if (reply.dataAvail() >= 4) {
                val res = reply.readInt()
                res == 1
            } else true
        } catch (t: Throwable) {
            diagnostics.log("McuRepository", "WARN", "Domain4 register failed: ${t.message}")
            false
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun unregisterDomain4Listener(binder: IBinder) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeInt(DOMAIN_HARD_KEY)
            data.writeStrongBinder(dataChangedListener)
            binder.transact(TX_UNREGIST_LISTENER, data, reply, 0)
        } catch (_: Throwable) {
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    suspend fun writeConfirmedSoundKey(key: String, newValue: Int): Boolean {
        if (key !in CONFIRMED_DOMAIN2_WRITE_KEYS) {
            diagnostics.log("McuRepository", "WARN", "Blocked non-allowlisted MCU write: $key")
            return false
        }
        val prevJson = obtainAllJson(DOMAIN_SOUND)
        val prevVal = prevJson?.opt(key)?.let {
            when (it) {
                is Boolean -> if (it) 1 else 0
                is Number -> it.toInt()
                else -> null
            }
        }
        val json = JSONObject().put(key, newValue).toString()
        val accepted = sendInfoRaw(DOMAIN_SOUND, json)
        if (!accepted) return false

        delay(450L)
        val afterJson = obtainAllJson(DOMAIN_SOUND)
        val afterVal = afterJson?.opt(key)?.let {
            when (it) {
                is Boolean -> if (it) 1 else 0
                is Number -> it.toInt()
                else -> null
            }
        }
        if (afterVal != newValue) {
            diagnostics.log("McuRepository", "WARN", "Read-back mismatch for $key: expected=$newValue got=$afterVal; restoring")
            if (prevVal != null) {
                sendInfoRaw(DOMAIN_SOUND, JSONObject().put(key, prevVal).toString())
            }
            return false
        }
        readDomain2Sound()
        return true
    }

    suspend fun applyEqPreset(preset: AudioEqPreset): Boolean {
        val bassOk = writeConfirmedSoundKey("bass", preset.bass)
        val midOk = writeConfirmedSoundKey("SYS_MID", preset.mid)
        val trebOk = writeConfirmedSoundKey("treb", preset.treble)
        return bassOk || midOk || trebOk
    }

    suspend fun restoreInitialAudioSettings(): Boolean {
        val initial = savedInitialSoundSnapshot ?: return false
        var allOk = true
        initial.forEach { (k, v) ->
            if (!sendInfoRaw(DOMAIN_SOUND, JSONObject().put(k, v).toString())) {
                allOk = false
            }
        }
        delay(450L)
        readDomain2Sound()
        return allOk
    }

    /**
     * Queue the factory navigation-voice state command. This head unit reports
     * Build.PRODUCT=aosp_zh_dragon; ZhongHong ProductUtils maps it to NXP4330 ProductId 1.
     * MainLogic therefore uses SystemProxy.notifyNaviVoiceToMcu() directly on MCU Domain 3.
     * This native mixer path avoids rewriting user SYS_VOL or SYS_BTVOL levels.
     */
    fun setNavigationVoiceActive(active: Boolean) {
        val worker = synchronized(navigationVoiceLock) {
            navigationVoiceCommands.addLast(active)
            startNavigationVoiceWorkerIfNeeded()
        }
        worker?.start()
    }

    suspend fun sendRadioCommand(domain: Int, payload: JSONObject): Boolean {
        return sendInfoRaw(domain, payload.toString())
    }

    fun readDomain1Radio(): JSONObject? {
        val inner = obtainAllJson(DOMAIN_RADIO)
        _radioJson.value = inner
        return inner
    }

    fun readDomain2Sound(): Boolean {
        val inner = obtainAllJson(DOMAIN_SOUND) ?: return false
        val current = McuAudioSettings(
            volume = inner.optInt("SYS_VOL", _audioSettings.value.volume),
            isMuted = inner.optBoolean("SYS_MUTE", inner.optInt("SYS_MUTE", 0) == 1),
            isLoudness = inner.optBoolean("SYS_LOUD", inner.optInt("SYS_LOUD", 0) == 1),
            isBeepEnabled = inner.optBoolean("SYS_BEEP", inner.optInt("SYS_BEEP", 1) == 1),
            beepVolume = inner.optInt("SYS_BEEPVOL", _audioSettings.value.beepVolume),
            bass = inner.optInt("bass", _audioSettings.value.bass),
            mid = inner.optInt("SYS_MID", _audioSettings.value.mid),
            treble = inner.optInt("treb", _audioSettings.value.treble),
            balance = inner.optInt("audiobal", _audioSettings.value.balance),
            fade = inner.optInt("audiofade", _audioSettings.value.fade),
            gpsVolume = inner.optInt("SYS_GPSVOL", _audioSettings.value.gpsVolume),
            ttsVolume = inner.optInt("SYS_TTSVOL", _audioSettings.value.ttsVolume),
            btVolume = inner.optInt("SYS_BTVOL", _audioSettings.value.btVolume),
            screenBrightness = _audioSettings.value.screenBrightness,
            isMcuReachable = true
        )
        if (savedInitialSoundSnapshot == null) {
            savedInitialSoundSnapshot = mapOf(
                "SYS_VOL" to current.volume,
                "SYS_MUTE" to if (current.isMuted) 1 else 0,
                "SYS_LOUD" to if (current.isLoudness) 1 else 0,
                "SYS_BEEP" to if (current.isBeepEnabled) 1 else 0,
                "SYS_BEEPVOL" to current.beepVolume,
                "bass" to current.bass,
                "SYS_MID" to current.mid,
                "treb" to current.treble,
                "audiobal" to current.balance,
                "audiofade" to current.fade,
                "SYS_GPSVOL" to current.gpsVolume,
                "SYS_TTSVOL" to current.ttsVolume,
                "SYS_BTVOL" to current.btVolume
            )
        }
        _audioSettings.value = current
        return true
    }

    fun readDomain3System(): JSONObject? {
        val inner = obtainAllJson(DOMAIN_SYSTEM_STATE)
        if (inner != null && inner.has("MCU_SOURCE")) {
            _mcuSourceId.value = inner.optInt("MCU_SOURCE")
        }
        return inner
    }

    private fun obtainAllJson(domain: Int): JSONObject? {
        val binder = mcuBinder ?: return null
        if (!binder.isBinderAlive) return null
        val data = Parcel.obtain()
        val inParcel = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeInt(domain)
            data.writeInt(1) // cmd = 1
            inParcel.writeByteArray("{\"all\":0}".toByteArray(StandardCharsets.UTF_8))
            data.appendFrom(inParcel, 0, inParcel.dataSize())
            binder.transact(TX_OBTAIN_INFO, data, reply, 0)
            // Non-standard reply: NO readException()!
            parseObtainReplyParcel(reply)
        } catch (t: Throwable) {
            diagnostics.log("McuRepository", "WARN", "obtainAllJson($domain) error: ${t.message}")
            null
        } finally {
            data.recycle()
            inParcel.recycle()
            reply.recycle()
        }
    }

    private fun sendInfoRaw(domain: Int, json: String): Boolean {
        val binder = mcuBinder ?: return false
        if (!binder.isBinderAlive) return false
        val data = Parcel.obtain()
        val inParcel = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeInt(domain)
            data.writeInt(1)
            inParcel.writeByteArray(json.toByteArray(StandardCharsets.UTF_8))
            data.appendFrom(inParcel, 0, inParcel.dataSize())
            binder.transact(TX_SEND_INFO, data, reply, 0)
            if (reply.dataSize() >= 4) {
                reply.setDataPosition(reply.dataSize() - 4)
                reply.readInt() == 1
            } else {
                false
            }
        } catch (t: Throwable) {
            diagnostics.log("McuRepository", "WARN", "sendInfoRaw($domain) error: ${t.message}")
            false
        } finally {
            data.recycle()
            inParcel.recycle()
            reply.recycle()
        }
    }

    /**
     * Parses non-standard MCU reply Parcel and nested wrapper/result JSON.
     * Trailing 4 bytes = integer result (1 = success); preceding bytes contain int len, int type,
     * and byte[len] UTF-8 JSON (NUL-terminated).
     */
    fun parseObtainReplyParcel(reply: Parcel): JSONObject? {
        if (reply.dataSize() < 12) return null
        reply.setDataPosition(reply.dataSize() - 4)
        val statusInt = reply.readInt()
        if (statusInt != 1) return null

        reply.setDataPosition(0)
        val len = reply.readInt()
        if (len <= 0 || len > 262_144 || reply.dataAvail() < 8) return null
        val _type = reply.readInt()
        val jsonBytes = reply.createByteArray() ?: ByteArray(len).also {
            if (reply.dataAvail() >= len) reply.readByteArray(it)
        }
        return parseNestedMcuJson(jsonBytes)
    }

    fun parseNestedMcuJson(rawBytes: ByteArray): JSONObject? {
        val text = String(rawBytes, StandardCharsets.UTF_8).trimEnd('\u0000', ' ', '\n', '\r')
        if (text.isEmpty()) return null
        return try {
            val outer = JSONObject(text)
            val status = outer.optString("status", "")
            val resultStr = outer.optString("result", "")
            if (resultStr.isNotBlank()) {
                JSONObject(resultStr).apply {
                    if (status.isNotEmpty() && !has("_wrapper_status")) {
                        put("_wrapper_status", status)
                    }
                }
            } else if (status == "off") {
                JSONObject().put("_wrapper_status", "off")
            } else {
                outer
            }
        } catch (_: Throwable) {
            null
        }
    }
}
