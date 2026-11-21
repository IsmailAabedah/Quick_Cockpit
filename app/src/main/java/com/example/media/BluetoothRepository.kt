package com.example.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.model.AdapterHealth
import com.example.model.CapabilityConfidence
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.LogicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Bluetooth audio, call status, and EasyConnected integration repository.
 * Never touches /dev/goc_serial or unconfirmed BtCtrlManagerService binds.
 * Experimental A2DP acquire is isolated behind owner opt-in and captures previous source for rollback.
 */
class BluetoothRepository(
    private val context: Context,
    private val logicRepository: LogicRepository,
    private val diagnostics: DiagnosticCenter
) {
    data class BtState(
        val btConnected: Boolean = false,
        val btDeviceName: String = "",
        val experimentalAcquireActive: Boolean = false,
        val previousLogicSourceBeforeAcquire: Int? = null,
        val easyConnMirrorActive: Boolean = false,
        val easyConnLinkActive: Boolean = false,
        val easyConnTrackTitle: String = "",
        val easyConnTrackArtist: String = ""
    )

    private val _state = MutableStateFlow(BtState())
    val state: StateFlow<BtState> = _state.asStateFlow()

    private val audioManager: AudioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                "net.easyconn.bt.connected" -> {
                    _state.value = _state.value.copy(btConnected = true)
                }
                "net.easyconn.bt.closed" -> {
                    _state.value = _state.value.copy(btConnected = false)
                }
                "net.easyconn.mirror.in" -> {
                    _state.value = _state.value.copy(easyConnMirrorActive = true)
                }
                "net.easyconn.mirror.out" -> {
                    _state.value = _state.value.copy(easyConnMirrorActive = false)
                }
                "net.easyconn.link.in" -> {
                    _state.value = _state.value.copy(easyConnLinkActive = true)
                }
                "net.easyconn.link.out" -> {
                    _state.value = _state.value.copy(easyConnLinkActive = false)
                }
                "net.easyconn.music.status" -> {
                    val title = intent.getStringExtra("title") ?: intent.getStringExtra("music_name") ?: ""
                    val artist = intent.getStringExtra("artist") ?: ""
                    if (title.isNotBlank()) {
                        _state.value = _state.value.copy(easyConnTrackTitle = title, easyConnTrackArtist = artist)
                    }
                }
            }
        }
    }

    fun start() {
        val filter = IntentFilter().apply {
            addAction("net.easyconn.bt.connected")
            addAction("net.easyconn.bt.opened")
            addAction("net.easyconn.bt.closed")
            addAction("net.easyconn.mirror.in")
            addAction("net.easyconn.mirror.out")
            addAction("net.easyconn.link.in")
            addAction("net.easyconn.link.out")
            addAction("net.easyconn.music.status")
        }
        try {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (_: Throwable) {
        }
        refreshCoarseState()
        diagnostics.updateAdapter(
            id = "bluetooth_media",
            name = "Bluetooth Media & EasyConnected",
            activeRoute = "AudioManager MediaKey + Settings.System + SystemState",
            confidence = CapabilityConfidence.FIELD_CONFIRMED,
            health = AdapterHealth.ACTIVE,
            details = "GOC stack protected; no /dev/goc_serial access"
        )
    }

    fun stop() {
        if (_state.value.experimentalAcquireActive) {
            releaseExperimentalA2dp()
        }
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Throwable) {
        }
    }

    fun refreshCoarseState() {
        val sysConnected = try {
            Settings.System.getString(context.contentResolver, "bt_connected").equals("true", true) ||
                Settings.System.getInt(context.contentResolver, "bt_connected", 0) == 1
        } catch (_: Throwable) {
            false
        }
        if (sysConnected) {
            _state.value = _state.value.copy(btConnected = true)
        }
    }

    fun dispatchMediaKey(keyCode: Int): Boolean {
        return try {
            val now = SystemClock.uptimeMillis()
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
            audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
            true
        } catch (t: Throwable) {
            diagnostics.log("BluetoothRepository", "WARN", "MediaKey($keyCode) failed: ${t.message}")
            false
        }
    }

    fun playPause() = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
    fun next() = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)
    fun previous() = dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    /**
     * Opt-in experimental factory A2DP acquire with previous-source capture for rollback.
     * Avoids repeated broadcasts if already acquired or if Logic source 3 is active.
     */
    fun acquireExperimentalA2dp(enabledByOwner: Boolean): Boolean {
        if (!enabledByOwner) return false
        val currentLogic = logicRepository.state.value
        if (_state.value.experimentalAcquireActive || currentLogic.sourceId == 3) {
            return true
        }
        return try {
            val prev = currentLogic.sourceId
            val intent = Intent("net.easyconn.a2dp.acquire").apply {
                setPackage("com.zhonghong.bluetooth")
            }
            context.sendBroadcast(intent)
            _state.value = _state.value.copy(
                experimentalAcquireActive = true,
                previousLogicSourceBeforeAcquire = prev
            )
            diagnostics.log("BluetoothRepository", "INFO", "Experimental net.easyconn.a2dp.acquire sent (prev=$prev)")
            true
        } catch (t: Throwable) {
            diagnostics.log("BluetoothRepository", "WARN", "Experimental acquire failed: ${t.message}")
            false
        }
    }

    fun releaseExperimentalA2dp() {
        val prev = _state.value.previousLogicSourceBeforeAcquire
        _state.value = _state.value.copy(
            experimentalAcquireActive = false,
            previousLogicSourceBeforeAcquire = null
        )
        try {
            logicRepository.releaseSourceId(3)
            if (prev != null && prev != 4096 && prev != 3 && prev != 4099) {
                logicRepository.setSourceId(prev)
            }
            diagnostics.log("BluetoothRepository", "INFO", "Experimental A2DP released; restored prev=$prev")
        } catch (_: Throwable) {
        }
    }

    fun queryEasyConnectedStatus() {
        try {
            context.sendBroadcast(Intent("net.easyconn.connect.checkstatus"))
            context.sendBroadcast(Intent("net.easyconn.link.checkstatus"))
            context.sendBroadcast(Intent("net.easyconn.bt.checkstatus"))
        } catch (_: Throwable) {
        }
    }
}
