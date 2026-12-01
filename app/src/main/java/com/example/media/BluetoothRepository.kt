package com.example.media

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.model.AdapterHealth
import com.example.model.CapabilityConfidence
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.LogicRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Bluetooth audio, AVRCP/A2DP state, call status, and EasyConnected integration repository.
 * Never touches /dev/goc_serial or unconfirmed BtCtrlManagerService binds.
 * Uses AudioManager.dispatchMediaKeyEvent with 50ms DOWN->UP interval and
 * on-demand `net.easyconn.a2dp.acquire` handshake when Logic sourceId != 3.
 */
class BluetoothRepository(
    private val context: Context,
    private val logicRepository: LogicRepository,
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    data class BtState(
        val btConnected: Boolean = false,
        val btDeviceName: String = "",
        val isPlaying: Boolean = false,
        val audioManagerMusicActive: Boolean = false,
        val btTrackTitle: String = "",
        val btTrackArtist: String = "",
        val btTrackAlbum: String = "",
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

    private val commandMutex = Mutex()
    private var a2dpProxy: BluetoothProfile? = null

    private val a2dpListener = object : BluetoothProfile.ServiceListener {
        @SuppressLint("MissingPermission")
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            a2dpProxy = proxy
            try {
                val devs = proxy?.connectedDevices.orEmpty()
                val first = devs.firstOrNull()
                if (first != null) {
                    val name = first.name ?: ""
                    _state.value = _state.value.copy(
                        btConnected = true,
                        btDeviceName = name.ifBlank { _state.value.btDeviceName }
                    )
                }
            } catch (_: Throwable) {
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            a2dpProxy = null
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                "net.easyconn.bt.connected", "net.easyconn.bt.opened", "com.zhonghong.bt.connected" -> {
                    val name = intent.getStringExtra("name") ?: intent.getStringExtra("device_name") ?: ""
                    _state.value = _state.value.copy(
                        btConnected = true,
                        btDeviceName = name.ifBlank { _state.value.btDeviceName }
                    )
                }
                "net.easyconn.bt.closed" -> {
                    _state.value = _state.value.copy(btConnected = false, isPlaying = false)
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
                    val playing = if (intent.hasExtra("playing")) {
                        intent.getBooleanExtra("playing", _state.value.isPlaying)
                    } else if (intent.hasExtra("isPlaying")) {
                        intent.getBooleanExtra("isPlaying", _state.value.isPlaying)
                    } else {
                        _state.value.isPlaying
                    }
                    _state.value = _state.value.copy(
                        easyConnTrackTitle = title.ifBlank { _state.value.easyConnTrackTitle },
                        easyConnTrackArtist = artist.ifBlank { _state.value.easyConnTrackArtist },
                        isPlaying = playing
                    )
                }
                "com.android.music.metachanged",
                "com.android.music.playstatechanged",
                "com.zhonghong.bluetooth.music",
                "com.zhonghong.bt.music.info" -> {
                    val title = intent.getStringExtra("track") ?: intent.getStringExtra("title") ?: ""
                    val artist = intent.getStringExtra("artist") ?: ""
                    val album = intent.getStringExtra("album") ?: ""
                    val hasPlayExtra = intent.hasExtra("playing")
                    val playing = if (hasPlayExtra) intent.getBooleanExtra("playing", false) else _state.value.isPlaying
                    _state.value = _state.value.copy(
                        btTrackTitle = title.ifBlank { _state.value.btTrackTitle },
                        btTrackArtist = artist.ifBlank { _state.value.btTrackArtist },
                        btTrackAlbum = album.ifBlank { _state.value.btTrackAlbum },
                        isPlaying = playing,
                        audioManagerMusicActive = runCatching { audioManager.isMusicActive }.getOrDefault(false)
                    )
                }
                "com.android.music.playbackcomplete" -> {
                    _state.value = _state.value.copy(isPlaying = false)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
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
            addAction("com.android.music.metachanged")
            addAction("com.android.music.playstatechanged")
            addAction("com.android.music.playbackcomplete")
            addAction("com.zhonghong.bluetooth.music")
            addAction("com.zhonghong.bt.music.info")
            addAction("com.zhonghong.bt.connected")
        }
        try {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (_: Throwable) {
        }
        try {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()?.getProfileProxy(context, a2dpListener, BluetoothProfile.A2DP)
        } catch (_: Throwable) {
        }
        refreshCoarseState()
        diagnostics.updateAdapter(
            id = "bluetooth_media",
            name = "Bluetooth Media & EasyConnected",
            activeRoute = "AudioManager MediaKey + A2DP + AVRCP + Settings.System",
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
            @Suppress("DEPRECATION")
            a2dpProxy?.let { BluetoothAdapter.getDefaultAdapter()?.closeProfileProxy(BluetoothProfile.A2DP, it) }
        } catch (_: Throwable) {
        }
        a2dpProxy = null
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Throwable) {
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshCoarseState() {
        val sysConnected = try {
            Settings.System.getString(context.contentResolver, "bt_connected").equals("true", true) ||
                Settings.System.getInt(context.contentResolver, "bt_connected", 0) == 1
        } catch (_: Throwable) {
            false
        }
        val sysName = try {
            Settings.System.getString(context.contentResolver, "bt_name")
                ?: Settings.System.getString(context.contentResolver, "bt_dev_name")
                ?: ""
        } catch (_: Throwable) {
            ""
        }
        val a2dpName = try {
            a2dpProxy?.connectedDevices?.firstOrNull()?.name ?: ""
        } catch (_: Throwable) {
            ""
        }
        val amPlaying = try {
            audioManager.isMusicActive
        } catch (_: Throwable) {
            false
        }
        val resolvedName = a2dpName.ifBlank { sysName }.ifBlank { _state.value.btDeviceName }
        val connected = sysConnected || a2dpName.isNotBlank() || _state.value.btConnected
        _state.value = _state.value.copy(
            btConnected = connected,
            btDeviceName = resolvedName,
            audioManagerMusicActive = amPlaying,
            isPlaying = if (amPlaying) true else _state.value.isPlaying
        )
    }

    private suspend fun ensureBtSourceWithHandshake(): Int? = withContext(ioDispatcher) {
        val current = logicRepository.querySourceIdSync() ?: logicRepository.state.value.sourceId
        if (current == 3) return@withContext 3

        try {
            logicRepository.setSourceId(3)
        } catch (_: Throwable) {
        }
        try {
            val intent = Intent("net.easyconn.a2dp.acquire").apply {
                setPackage("com.zhonghong.bluetooth")
            }
            context.sendBroadcast(intent)
            diagnostics.log("BluetoothRepository", "INFO", "Requested BT source=3 + net.easyconn.a2dp.acquire (prevSource=$current)")
        } catch (t: Throwable) {
            diagnostics.log("BluetoothRepository", "WARN", "Failed sending net.easyconn.a2dp.acquire: ${t.message}")
        }

        // Wait up to 1000ms for Logic getSourceId == 3
        repeat(10) {
            delay(100L)
            val polled = logicRepository.querySourceIdSync() ?: logicRepository.state.value.sourceId
            if (polled == 3) {
                diagnostics.log("BluetoothRepository", "INFO", "Logic source became 3 after ${(it + 1) * 100}ms")
                return@withContext 3
            }
        }
        val finalSrc = logicRepository.querySourceIdSync() ?: logicRepository.state.value.sourceId
        diagnostics.log("BluetoothRepository", "WARN", "Timeout waiting source=3 after acquire (source=$finalSrc)")
        finalSrc
    }

    fun acquireA2dpSource() {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                ensureBtSourceWithHandshake()
            }
        }
    }

    private data class MediaKeyDispatchResult(
        val manifestHandled: Boolean,
        val audioManagerDispatched: Boolean
    )

    private suspend fun sendMediaKeyUnified(
        keyCode: Int,
        dispatchViaAudioManagerWhenManifestEmpty: Boolean = true
    ): MediaKeyDispatchResult {
        val btPkg = "com.zhonghong.bluetooth"
        val resolvedComponents = runCatching {
            val query = Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(btPkg)
            val matches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.queryBroadcastReceivers(query, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.queryBroadcastReceivers(query, 0)
            }
            matches.mapNotNull { ri ->
                ri.activityInfo?.let { ComponentName(it.packageName, it.name) }
            }
        }.getOrDefault(emptyList())

        val targetPackages = buildList {
            add(btPkg)
            if (_state.value.easyConnLinkActive) add("net.easyconn")
        }

        val manifestHandled = resolvedComponents.isNotEmpty()
        val shouldDispatchAm = dispatchViaAudioManagerWhenManifestEmpty && !manifestHandled
        val downTime = SystemClock.uptimeMillis()
        val downEvent = KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, 0)

        try {
            resolvedComponents.forEach { comp ->
                context.sendBroadcast(
                    Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                        component = comp
                        addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        putExtra(Intent.EXTRA_KEY_EVENT, downEvent)
                    }
                )
            }
            targetPackages.forEach { pkg ->
                context.sendBroadcast(
                    Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                        setPackage(pkg)
                        addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        putExtra(Intent.EXTRA_KEY_EVENT, downEvent)
                    }
                )
            }
        } catch (t: Throwable) {
            diagnostics.log("BluetoothRepository", "WARN", "Scoped MEDIA_BUTTON DOWN($keyCode) failed: ${t.message}")
        }

        val amDownOk = if (shouldDispatchAm) {
            runCatching {
                audioManager.dispatchMediaKeyEvent(downEvent)
                true
            }.getOrElse { t ->
                diagnostics.log("BluetoothRepository", "WARN", "dispatchMediaKeyEvent DOWN($keyCode) failed: ${t.message}")
                false
            }
        } else {
            false
        }

        delay(50L)
        val upTime = maxOf(SystemClock.uptimeMillis(), downTime + 50L)
        val upEvent = KeyEvent(downTime, upTime, KeyEvent.ACTION_UP, keyCode, 0)

        try {
            resolvedComponents.forEach { comp ->
                context.sendBroadcast(
                    Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                        component = comp
                        addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        putExtra(Intent.EXTRA_KEY_EVENT, upEvent)
                    }
                )
            }
            targetPackages.forEach { pkg ->
                context.sendBroadcast(
                    Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                        setPackage(pkg)
                        addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        putExtra(Intent.EXTRA_KEY_EVENT, upEvent)
                    }
                )
            }
        } catch (t: Throwable) {
            diagnostics.log("BluetoothRepository", "WARN", "Scoped MEDIA_BUTTON UP($keyCode) failed: ${t.message}")
        }

        val amUpOk = if (shouldDispatchAm && amDownOk) {
            runCatching {
                audioManager.dispatchMediaKeyEvent(upEvent)
                true
            }.getOrElse { t ->
                diagnostics.log("BluetoothRepository", "WARN", "dispatchMediaKeyEvent UP($keyCode) failed: ${t.message}")
                false
            }
        } else {
            false
        }

        return MediaKeyDispatchResult(
            manifestHandled = manifestHandled,
            audioManagerDispatched = amDownOk && amUpOk
        )
    }

    private fun tryActiveMediaSessionAction(action: (android.media.session.MediaController.TransportControls) -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return false
        return try {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return false
            val controllers = msm.getActiveSessions(null)
            var handled = false
            controllers.forEach { controller ->
                if (controller.packageName == context.packageName) return@forEach
                runCatching {
                    action(controller.transportControls)
                    handled = true
                }
            }
            handled
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    private fun dispatchMediaSessionForKey(keyCode: Int): Boolean {
        return tryActiveMediaSessionAction { controls ->
            when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> controls.skipToNext()
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> controls.skipToPrevious()
                KeyEvent.KEYCODE_MEDIA_STOP -> controls.stop()
                KeyEvent.KEYCODE_MEDIA_PAUSE -> controls.pause()
                KeyEvent.KEYCODE_MEDIA_PLAY -> controls.play()
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                    if (_state.value.isPlaying) controls.pause() else controls.play()
                }
            }
        }
    }

    fun dispatchMediaKey(keyCode: Int, withHandshake: Boolean = true): Boolean {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                if (withHandshake) {
                    ensureBtSourceWithHandshake()
                }
                val res = sendMediaKeyUnified(keyCode)
                if (!res.manifestHandled && !res.audioManagerDispatched) {
                    dispatchMediaSessionForKey(keyCode)
                }
            }
        }
        return true
    }

    fun playPause(): Boolean {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                ensureBtSourceWithHandshake()
                val amWasActive = runCatching { audioManager.isMusicActive }.getOrDefault(_state.value.audioManagerMusicActive)
                val wasPlaying = _state.value.isPlaying || amWasActive
                val res = sendMediaKeyUnified(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                if (res.manifestHandled || res.audioManagerDispatched) {
                    delay(140L)
                    val amNowActive = runCatching { audioManager.isMusicActive }.getOrDefault(amWasActive)
                    if (wasPlaying && amWasActive && amNowActive) {
                        diagnostics.log("BluetoothRepository", "INFO", "AudioManager stayed active after 85; sending PAUSE(127)")
                        sendMediaKeyUnified(KeyEvent.KEYCODE_MEDIA_PAUSE)
                        delay(80L)
                    }
                } else {
                    tryActiveMediaSessionAction { controls ->
                        if (wasPlaying) controls.pause() else controls.play()
                    }
                }
                val amFinal = runCatching { audioManager.isMusicActive }.getOrDefault(false)
                val nextPlaying = if (amFinal != amWasActive) amFinal else !wasPlaying
                _state.value = _state.value.copy(
                    audioManagerMusicActive = amFinal,
                    isPlaying = nextPlaying
                )
            }
        }
        return true
    }

    fun stopPlayback(): Boolean {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                ensureBtSourceWithHandshake()
                val stopRes = sendMediaKeyUnified(KeyEvent.KEYCODE_MEDIA_STOP)
                _state.value = _state.value.copy(
                    audioManagerMusicActive = false,
                    isPlaying = false
                )
                delay(45L)
                val pauseRes = sendMediaKeyUnified(KeyEvent.KEYCODE_MEDIA_PAUSE)
                if (!stopRes.manifestHandled && !stopRes.audioManagerDispatched && !pauseRes.audioManagerDispatched) {
                    tryActiveMediaSessionAction { controls ->
                        controls.stop()
                        controls.pause()
                    }
                }
            }
        }
        return true
    }

    fun next(): Boolean {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                ensureBtSourceWithHandshake()
                val res = sendMediaKeyUnified(KeyEvent.KEYCODE_MEDIA_NEXT)
                if (!res.manifestHandled && !res.audioManagerDispatched) {
                    tryActiveMediaSessionAction { it.skipToNext() }
                }
                val amActive = runCatching { audioManager.isMusicActive }.getOrDefault(false)
                _state.value = _state.value.copy(
                    audioManagerMusicActive = amActive,
                    isPlaying = if (amActive) true else _state.value.isPlaying
                )
            }
        }
        return true
    }

    fun previous(): Boolean {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                ensureBtSourceWithHandshake()
                val res = sendMediaKeyUnified(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                if (!res.manifestHandled && !res.audioManagerDispatched) {
                    tryActiveMediaSessionAction { it.skipToPrevious() }
                }
                val amActive = runCatching { audioManager.isMusicActive }.getOrDefault(false)
                _state.value = _state.value.copy(
                    audioManagerMusicActive = amActive,
                    isPlaying = if (amActive) true else _state.value.isPlaying
                )
            }
        }
        return true
    }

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
