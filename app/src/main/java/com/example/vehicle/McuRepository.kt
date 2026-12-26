package com.example.vehicle

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import com.example.model.AdapterHealth
import com.example.model.AudioControlPolicy
import com.example.model.AudioEqPreset
import com.example.model.CapabilityConfidence
import com.example.model.McuAudioSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
) : RadioMcuPort {
    companion object {
        const val SERVICE_NAME = "zhonghong.mcu"
        const val INTERFACE_DESCRIPTOR = "android.zhonghong.IMcuService"

        const val TX_GET_TEST = 2
        const val TX_OBTAIN_INFO = 3
        const val TX_SEND_INFO = 4
        const val TX_REGISTER_DATA_CHANGED_LISTENER = 5
        const val DATA_CHANGED_LISTENER_DESCRIPTOR = "android.zhonghong.IDataChangedListener"
        const val TX_DATA_CHANGED = 2

        const val DOMAIN_RADIO = 1
        const val DOMAIN_SOUND = 2
        const val DOMAIN_SYSTEM_STATE = 3
        const val DOMAIN_HARD_KEY = 4 // Used by factory radio seek commands; not used for key-listener registration.

        val CONFIRMED_DOMAIN2_WRITE_KEYS = setOf(
            "SYS_VOL", "SYS_MUTE", "SYS_LOUD", "SYS_BEEP", "SYS_BEEPVOL",
            "bass", "SYS_MID", "treb", "audiobal", "audiofade",
            "SYS_GPSVOL", "SYS_TTSVOL", "SYS_BTVOL"
        )
    }

    private val _audioSettings = MutableStateFlow(McuAudioSettings())
    val audioSettings: StateFlow<McuAudioSettings> = _audioSettings.asStateFlow()

    // MCU Domain 2 is shared by volume, EQ, spatial balance, mute and restore commands.
    // Serialize read/write/read-back transactions so rapid slider changes cannot overlap
    // a preset's rollback or a full audio restore.
    private val audioCommandMutex = Mutex()

    private val _radioJson = MutableStateFlow<JSONObject?>(null)
    override val radioJson: StateFlow<JSONObject?> = _radioJson.asStateFlow()

    @Volatile
    private var radioDataListenerRegistered = false

    /** Radio-only Domain 1 listener using the same callback contract as the factory radio app. */
    private val radioDataChangedListener = object : Binder() {
        init {
            attachInterface(null, DATA_CHANGED_LISTENER_DESCRIPTOR)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            if (code == IBinder.INTERFACE_TRANSACTION) {
                reply?.writeString(DATA_CHANGED_LISTENER_DESCRIPTOR)
                return true
            }
            if (code != TX_DATA_CHANGED) return super.onTransact(code, data, reply, flags)
            return try {
                data.enforceInterface(DATA_CHANGED_LISTENER_DESCRIPTOR)
                val message = data.readInt()
                data.readInt() // vendor ext0
                data.readInt() // vendor ext1
                if (message == DOMAIN_RADIO && data.dataAvail() >= 12) {
                    val length = data.readInt()
                    val type = data.readInt()
                    if (type == 1 && length in 1..262_144 && data.dataAvail() >= length + 4) {
                        val bytes = ByteArray(length)
                        data.readByteArray(bytes)
                        parseNestedMcuJson(bytes)?.let { _radioJson.value = it }
                    }
                }
                true
            } catch (t: Throwable) {
                diagnostics.log("McuRepository", "WARN", "Radio Domain 1 callback parse failed: ${t.message}")
                true
            }
        }
    }

    private val _mcuSourceId = MutableStateFlow<Int?>(null)
    val mcuSourceId: StateFlow<Int?> = _mcuSourceId.asStateFlow()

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
            val active = synchronized(navigationVoiceLock) {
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

    fun start() {
        scope.launch(ioDispatcher) {
            connectAndReadInitial()
        }
    }

    fun stop() {
        mcuBinder = null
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
        registerRadioDataChangedListener(binder)
        val soundOk = readDomain2Sound()
        readDomain1Radio()
        readDomain3System()

        diagnostics.updateAdapter(
            id = "mcu_service",
            name = "ZhongHong MCU Service",
            activeRoute = SERVICE_NAME,
            confidence = CapabilityConfidence.FIELD_CONFIRMED,
            health = if (soundOk) AdapterHealth.ACTIVE else AdapterHealth.DEGRADED,
            details = if (soundOk) "Sound settings read successfully" else "Sound settings read failed"
        )
    }

    suspend fun writeConfirmedSoundKey(key: String, newValue: Int): Boolean =
        audioCommandMutex.withLock {
            writeConfirmedSoundKeyLocked(key, newValue)
        }

    /**
     * Caller must hold audioCommandMutex. Keep this as the single verified write transaction:
     * read current value, send one allow-listed key, wait for the MCU, read it back, and restore
     * the previous value if confirmation does not match.
     */
    private suspend fun writeConfirmedSoundKeyLocked(key: String, newValue: Int): Boolean {
        if (key !in CONFIRMED_DOMAIN2_WRITE_KEYS) {
            diagnostics.log("McuRepository", "WARN", "Blocked non-allowlisted MCU write: $key")
            return false
        }

        val safeValue = when (key) {
            "SYS_VOL" -> AudioControlPolicy.clampMasterVolume(newValue)
            "bass", "SYS_MID", "treb", "audiobal", "audiofade" ->
                AudioControlPolicy.clampCenteredValue(newValue)
            else -> newValue
        }

        val prevJson = obtainAllJson(DOMAIN_SOUND)
        val prevVal = prevJson?.opt(key)?.let { raw ->
            val value = when (raw) {
                is Boolean -> if (raw) 1 else 0
                is Number -> raw.toInt()
                else -> null
            }
            if (key == "SYS_VOL" && value != null) {
                AudioControlPolicy.clampMasterVolume(value)
            } else if (key in setOf("bass", "SYS_MID", "treb", "audiobal", "audiofade") && value != null) {
                AudioControlPolicy.clampCenteredValue(value)
            } else {
                value
            }
        }

        val json = JSONObject().put(key, safeValue).toString()
        val accepted = sendInfoRaw(DOMAIN_SOUND, json)
        if (!accepted) return false

        delay(450L)
        val afterJson = obtainAllJson(DOMAIN_SOUND)
        val afterVal = afterJson?.opt(key)?.let { raw ->
            when (raw) {
                is Boolean -> if (raw) 1 else 0
                is Number -> raw.toInt()
                else -> null
            }
        }
        if (afterVal != safeValue) {
            diagnostics.log(
                "McuRepository",
                "WARN",
                "Read-back mismatch for $key: expected=$safeValue got=$afterVal; restoring"
            )
            if (prevVal != null) {
                sendInfoRaw(DOMAIN_SOUND, JSONObject().put(key, prevVal).toString())
                delay(150L)
                readDomain2Sound()
            }
            return false
        }

        readDomain2Sound()
        return true
    }

    /**
     * Switches MCU Loudness and its compensating bass-band offset as one serialized operation.
     * Enabling writes the attenuated bass first so full-strength bass is never exposed after
     * Loudness turns on. Disabling turns Loudness off first, then restores the logical bass.
     * If the second write fails, the first is rolled back to the confirmed starting state.
     */
    suspend fun setLoudnessEnabled(enabled: Boolean, targetBass: Int): Boolean =
        audioCommandMutex.withLock {
            if (!readDomain2Sound()) return@withLock false

            val before = _audioSettings.value
            val safeBass = AudioControlPolicy.clampCenteredValue(targetBass)
            val bassChanged = before.bass != safeBass

            if (enabled) {
                if (bassChanged && !writeConfirmedSoundKeyLocked("bass", safeBass)) {
                    return@withLock false
                }
                if (!before.isLoudness && !writeConfirmedSoundKeyLocked("SYS_LOUD", 1)) {
                    if (bassChanged && !writeConfirmedSoundKeyLocked("bass", before.bass)) {
                        diagnostics.log(
                            "McuRepository",
                            "ERROR",
                            "Loudness enable failed and the previous bass value could not be restored"
                        )
                    }
                    return@withLock false
                }
            } else {
                if (before.isLoudness && !writeConfirmedSoundKeyLocked("SYS_LOUD", 0)) {
                    return@withLock false
                }
                if (bassChanged && !writeConfirmedSoundKeyLocked("bass", safeBass)) {
                    if (before.isLoudness && !writeConfirmedSoundKeyLocked("SYS_LOUD", 1)) {
                        diagnostics.log(
                            "McuRepository",
                            "ERROR",
                            "Loudness disable bass restore failed and the previous Loudness state could not be restored"
                        )
                    }
                    return@withLock false
                }
            }
            true
        }

    /**
     * Applies all three EQ bands as one logical operation. A preset is only considered
     * successful when every band is confirmed by MCU read-back. If a later band fails,
     * already-applied bands are rolled back to the values captured before the operation.
     */
    suspend fun applyEqPreset(
        preset: AudioEqPreset,
        loudnessBassReduction: Int = 0
    ): Boolean = audioCommandMutex.withLock {
        // Take a fresh, confirmed MCU snapshot before computing or touching any EQ band.
        if (!readDomain2Sound()) return@withLock false

        val before = _audioSettings.value
        val effectiveBass = AudioControlPolicy.effectiveBassForLoudness(
            baseBass = preset.bass,
            reduction = loudnessBassReduction,
            loudnessEnabled = before.isLoudness
        )
        val previousValues = mapOf(
            "bass" to before.bass,
            "SYS_MID" to before.mid,
            "treb" to before.treble
        )
        val targetValues = listOf(
            "bass" to effectiveBass,
            "SYS_MID" to preset.mid,
            "treb" to preset.treble
        )
        val appliedKeys = mutableListOf<String>()

        for ((key, targetValue) in targetValues) {
            if (writeConfirmedSoundKeyLocked(key, targetValue)) {
                appliedKeys += key
                continue
            }

            var rollbackSucceeded = true
            // Include the failing key: its attempted write may have reached the MCU even
            // though read-back failed, so explicitly restore every band touched by this attempt.
            for (rollbackKey in (appliedKeys + key).asReversed()) {
                val previousValue = previousValues[rollbackKey] ?: continue
                if (!writeConfirmedSoundKeyLocked(rollbackKey, previousValue)) {
                    rollbackSucceeded = false
                }
            }
            diagnostics.log(
                "McuRepository",
                if (rollbackSucceeded) "WARN" else "ERROR",
                "EQ preset $preset was not fully applied; rollback=${if (rollbackSucceeded) "confirmed" else "incomplete"}"
            )
            return@withLock false
        }

        true
    }

    suspend fun restoreInitialAudioSettings(): Boolean = audioCommandMutex.withLock {
        val initial = savedInitialSoundSnapshot ?: return@withLock false
        var allAccepted = true
        initial.forEach { (key, value) ->
            if (!sendInfoRaw(DOMAIN_SOUND, JSONObject().put(key, value).toString())) {
                allAccepted = false
            }
        }

        delay(450L)
        val afterRestore = obtainAllJson(DOMAIN_SOUND)
        fun readBackInt(key: String): Int? = afterRestore?.opt(key)?.let { raw ->
            when (raw) {
                is Boolean -> if (raw) 1 else 0
                is Number -> raw.toInt()
                else -> null
            }
        }
        val allVerified = afterRestore != null &&
            initial.all { (key, expected) ->
                val actual = readBackInt(key)
                when (key) {
                    "SYS_VOL" -> actual != null && AudioControlPolicy.clampMasterVolume(actual) == expected
                    "bass", "SYS_MID", "treb", "audiobal", "audiofade" ->
                        actual != null && AudioControlPolicy.clampCenteredValue(actual) == expected
                    else -> actual == expected
                }
            }

        if (!allAccepted || !allVerified) {
            diagnostics.log(
                "McuRepository",
                "WARN",
                "Audio restore was not fully confirmed; accepted=$allAccepted verified=$allVerified"
            )
        }
        readDomain2Sound()
        allAccepted && allVerified
    }

    /**
     * A STREAM_MUSIC change is mirrored by the factory receiver, which also clears MCU mute
     * when it was active. After restoring the factory audio snapshot and aligning STREAM_MUSIC,
     * reapply the snapshot's original mute state so Restore preserves all audio settings.
     */
    suspend fun restoreInitialMuteStateAfterMasterVolumeSync(): Boolean = audioCommandMutex.withLock {
        val initialMute = savedInitialSoundSnapshot?.get("SYS_MUTE") ?: return@withLock false
        writeConfirmedSoundKeyLocked("SYS_MUTE", initialMute)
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

    private fun registerRadioDataChangedListener(binder: IBinder) {
        if (radioDataListenerRegistered || !binder.isBinderAlive) return
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(INTERFACE_DESCRIPTOR)
            data.writeInt(DOMAIN_RADIO)
            data.writeStrongBinder(radioDataChangedListener)
            val transacted = binder.transact(TX_REGISTER_DATA_CHANGED_LISTENER, data, reply, 0)
            val registered = if (transacted && reply.dataSize() >= 4) {
                reply.setDataPosition(0)
                reply.readInt() == 1
            } else false
            radioDataListenerRegistered = registered
            diagnostics.log(
                "McuRepository",
                if (registered) "INFO" else "WARN",
                "Radio Domain 1 data listener registered=$registered; readback polling remains enabled"
            )
        } catch (t: Throwable) {
            radioDataListenerRegistered = false
            diagnostics.log("McuRepository", "WARN", "Radio Domain 1 listener registration failed: ${t.message}")
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    override suspend fun sendRadioCommand(domain: Int, payload: JSONObject): Boolean {
        return sendInfoRaw(domain, payload.toString())
    }

    override fun readDomain1Radio(): JSONObject? {
        val inner = obtainAllJson(DOMAIN_RADIO)
        _radioJson.value = inner
        return inner
    }

    fun readDomain2Sound(): Boolean {
        val inner = obtainAllJson(DOMAIN_SOUND) ?: return false
        val current = McuAudioSettings(
            volume = AudioControlPolicy.clampMasterVolume(
                inner.optInt("SYS_VOL", _audioSettings.value.volume)
            ),
            isMuted = inner.optBoolean("SYS_MUTE", inner.optInt("SYS_MUTE", 0) == 1),
            isLoudness = inner.optBoolean("SYS_LOUD", inner.optInt("SYS_LOUD", 0) == 1),
            isBeepEnabled = inner.optBoolean("SYS_BEEP", inner.optInt("SYS_BEEP", 1) == 1),
            beepVolume = inner.optInt("SYS_BEEPVOL", _audioSettings.value.beepVolume),
            bass = AudioControlPolicy.clampCenteredValue(
                inner.optInt("bass", _audioSettings.value.bass)
            ),
            mid = AudioControlPolicy.clampCenteredValue(
                inner.optInt("SYS_MID", _audioSettings.value.mid)
            ),
            treble = AudioControlPolicy.clampCenteredValue(
                inner.optInt("treb", _audioSettings.value.treble)
            ),
            balance = AudioControlPolicy.clampCenteredValue(
                inner.optInt("audiobal", _audioSettings.value.balance)
            ),
            fade = AudioControlPolicy.clampCenteredValue(
                inner.optInt("audiofade", _audioSettings.value.fade)
            ),
            gpsVolume = inner.optInt("SYS_GPSVOL", _audioSettings.value.gpsVolume),
            ttsVolume = inner.optInt("SYS_TTSVOL", _audioSettings.value.ttsVolume),
            btVolume = inner.optInt("SYS_BTVOL", _audioSettings.value.btVolume),
            screenBrightness = _audioSettings.value.screenBrightness,
            isMcuReachable = true,
            stateRevision = _audioSettings.value.stateRevision + 1L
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
