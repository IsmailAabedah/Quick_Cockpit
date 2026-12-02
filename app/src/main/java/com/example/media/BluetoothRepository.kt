package com.example.media

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.model.AdapterHealth
import com.example.model.BtControlRoute
import com.example.model.CapabilityConfidence
import com.example.service.CockpitNotificationListenerService
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.LogicRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Bluetooth audio, AVRCP/A2DP state, call status, and EasyConnected integration repository.
 * Never touches /dev/goc_serial, never sends ACTION_MEDIA_BUTTON broadcasts, never runs `input keyevent`
 * or Instrumentation. Supports user-tested per-button routing (A1 80ms, A2 250ms, B MediaController)
 * and one-shot `net.easyconn.a2dp.acquire` handshake polling up to 3s when Logic sourceId != 3.
 */
class BluetoothRepository(
    private val context: Context,
    private val logicRepository: LogicRepository,
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        const val ZHONGHONG_BT_PACKAGE = "com.zhonghong.bluetooth"
        const val A1_HOLD_MS = 80L
        const val A2_HOLD_MS = 250L
        private const val HANDSHAKE_POLL_INTERVAL_MS = 200L
        private const val HANDSHAKE_MAX_POLLS = 15 // 15 * 200ms = 3,000ms
    }

    data class BtButtonRoutes(
        val playPause: BtControlRoute = BtControlRoute.A1_80MS,
        val next: BtControlRoute = BtControlRoute.A1_80MS,
        val prev: BtControlRoute = BtControlRoute.A1_80MS
    )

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
    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

    private val commandMutex = Mutex()
    private var a2dpProxy: BluetoothProfile? = null
    private var logicObserverJob: Job? = null

    @Volatile
    private var configuredRoutes = BtButtonRoutes()

    @Volatile
    private var acquireSentForCurrentSession: Boolean = false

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
                    acquireSentForCurrentSession = false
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

    fun updateConfiguredRoutes(
        playPause: BtControlRoute,
        next: BtControlRoute,
        prev: BtControlRoute
    ) {
        configuredRoutes = BtButtonRoutes(
            playPause = playPause,
            next = next,
            prev = prev
        )
    }

    fun isRouteBAvailable(): Boolean = findActiveBtController() != null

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
        logicObserverJob?.cancel()
        logicObserverJob = scope.launch {
            logicRepository.state.collect { st ->
                val sid = st.sourceId
                if (sid == 3 || sid == 0 || sid == 1 || sid == 2 || sid == 11 || sid == 12) {
                    acquireSentForCurrentSession = false
                }
            }
        }
        refreshCoarseState()
        diagnostics.updateAdapter(
            id = "bluetooth_media",
            name = "Bluetooth Media & EasyConnected",
            activeRoute = "AudioManager.dispatchMediaKeyEvent / MediaSession + Single A2DP Acquire",
            confidence = CapabilityConfidence.FIELD_CONFIRMED,
            health = AdapterHealth.ACTIVE,
            details = "No MEDIA_BUTTON broadcasts; GOC stack protected"
        )
    }

    fun stop() {
        logicObserverJob?.cancel()
        logicObserverJob = null
        acquireSentForCurrentSession = false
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

    /**
     * Logic source 3 = BT with focus, 4099 = BT without focus.
     * If current source != 3, sends `net.easyconn.a2dp.acquire` ONCE only (never repeated on each tap)
     * and polls getSourceId() every 200ms for up to 3,000ms waiting for 3.
     */
    private suspend fun ensureBtSourceWithHandshake(): Int? = withContext(ioDispatcher) {
        val current = logicRepository.querySourceIdSync() ?: logicRepository.state.value.sourceId
        if (current == 3) {
            acquireSentForCurrentSession = false
            return@withContext 3
        }
        if (acquireSentForCurrentSession) {
            return@withContext current
        }

        acquireSentForCurrentSession = true
        try {
            val intent = Intent("net.easyconn.a2dp.acquire").apply {
                setPackage(ZHONGHONG_BT_PACKAGE)
            }
            context.sendBroadcast(intent)
            diagnostics.log("BluetoothRepository", "INFO", "Sent one-shot net.easyconn.a2dp.acquire (prevSource=$current)")
        } catch (t: Throwable) {
            diagnostics.log("BluetoothRepository", "WARN", "Failed sending net.easyconn.a2dp.acquire: ${t.message}")
        }

        repeat(HANDSHAKE_MAX_POLLS) { step ->
            delay(HANDSHAKE_POLL_INTERVAL_MS)
            val polled = logicRepository.querySourceIdSync() ?: logicRepository.state.value.sourceId
            if (polled == 3) {
                acquireSentForCurrentSession = false
                diagnostics.log("BluetoothRepository", "INFO", "Logic source became 3 after ${(step + 1) * HANDSHAKE_POLL_INTERVAL_MS}ms")
                return@withContext 3
            }
        }
        val finalSrc = logicRepository.querySourceIdSync() ?: logicRepository.state.value.sourceId
        diagnostics.log("BluetoothRepository", "WARN", "Timeout waiting source=3 after 3000ms (source=$finalSrc)")
        finalSrc
    }

    fun acquireA2dpSource() {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                ensureBtSourceWithHandshake()
            }
        }
    }

    private fun findActiveBtController(): MediaController? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return null
        if (!CockpitNotificationListenerService.isEnabled(context)) return null
        return try {
            val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return null
            val comp = CockpitNotificationListenerService.componentName(context)
            msm.getActiveSessions(comp).firstOrNull { controller ->
                controller.packageName == ZHONGHONG_BT_PACKAGE
            }
        } catch (_: SecurityException) {
            null
        } catch (_: Throwable) {
            null
        }
    }

    private fun dispatchMediaSessionForController(
        keyCode: Int,
        controller: MediaController
    ): Boolean {
        val controls = controller.transportControls
        return try {
            val dispatched = when (keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT, 87, 90 -> {
                    controls.skipToNext()
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88, 89 -> {
                    controls.skipToPrevious()
                    true
                }
                KeyEvent.KEYCODE_MEDIA_STOP, 86 -> {
                    controls.stop()
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PAUSE, 127 -> {
                    controls.pause()
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY, 126 -> {
                    controls.play()
                    true
                }
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 85 -> {
                    val pbState = controller.playbackState?.state
                    val isCurrentlyPlaying = pbState == PlaybackState.STATE_PLAYING ||
                        pbState == PlaybackState.STATE_BUFFERING ||
                        (pbState == null && _state.value.isPlaying)
                    if (isCurrentlyPlaying) controls.pause() else controls.play()
                    true
                }
                else -> false
            }
            if (dispatched) {
                diagnostics.log("BluetoothRepository", "INFO", "Dispatched Route B MediaController key=$keyCode pkg=${controller.packageName}")
            }
            dispatched
        } catch (t: Throwable) {
            diagnostics.log("BluetoothRepository", "WARN", "MediaController transportControls($keyCode) failed: ${t.message}")
            false
        }
    }

    private suspend fun dispatchAudioManagerMediaKeyOnMain(code: Int, holdMs: Long) {
        suspendCancellableCoroutine<Unit> { cont ->
            val dispatchRunnable = Runnable {
                try {
                    val t = SystemClock.uptimeMillis()
                    audioManager.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
                    val upRunnable = Runnable {
                        try {
                            val t2 = SystemClock.uptimeMillis()
                            audioManager.dispatchMediaKeyEvent(KeyEvent(t, t2, KeyEvent.ACTION_UP, code, 0))
                        } catch (tUp: Throwable) {
                            diagnostics.log("BluetoothRepository", "WARN", "dispatchMediaKeyEvent UP($code) failed: ${tUp.message}")
                        } finally {
                            if (cont.isActive) cont.resume(Unit)
                        }
                    }
                    mainHandler.postDelayed(upRunnable, holdMs)
                    cont.invokeOnCancellation { mainHandler.removeCallbacks(upRunnable) }
                } catch (tDown: Throwable) {
                    diagnostics.log("BluetoothRepository", "WARN", "dispatchMediaKeyEvent DOWN($code) failed: ${tDown.message}")
                    if (cont.isActive) cont.resume(Unit)
                }
            }

            if (Looper.myLooper() == Looper.getMainLooper()) {
                dispatchRunnable.run()
            } else {
                mainHandler.post(dispatchRunnable)
                cont.invokeOnCancellation { mainHandler.removeCallbacks(dispatchRunnable) }
            }
        }
    }

    /**
     * Dispatches strictly via ONE candidate route per press — never two routes together.
     */
    private suspend fun dispatchSingleRoute(
        keyCode: Int,
        route: BtControlRoute,
        allowFallbackToA1IfRouteBUnavailable: Boolean
    ): Boolean {
        return when (route) {
            BtControlRoute.A1_80MS -> {
                dispatchAudioManagerMediaKeyOnMain(keyCode, A1_HOLD_MS)
                true
            }
            BtControlRoute.A2_250MS -> {
                dispatchAudioManagerMediaKeyOnMain(keyCode, A2_HOLD_MS)
                true
            }
            BtControlRoute.B_MEDIA_SESSION -> {
                val controller = findActiveBtController()
                if (controller != null) {
                    dispatchMediaSessionForController(keyCode, controller)
                } else if (allowFallbackToA1IfRouteBUnavailable) {
                    dispatchAudioManagerMediaKeyOnMain(keyCode, A1_HOLD_MS)
                    true
                } else {
                    diagnostics.log("BluetoothRepository", "WARN", "Route B unavailable for test key=$keyCode")
                    false
                }
            }
        }
    }

    private fun routeForKey(keyCode: Int): BtControlRoute = when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_NEXT, 87, 90 -> configuredRoutes.next
        KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88, 89 -> configuredRoutes.prev
        else -> configuredRoutes.playPause
    }

    /**
     * Triggered strictly by the Settings manual BT button tester for an explicit candidate route.
     */
    fun testBtControlRoute(keyCode: Int, route: BtControlRoute) {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                ensureBtSourceWithHandshake()
                dispatchSingleRoute(
                    keyCode = keyCode,
                    route = route,
                    allowFallbackToA1IfRouteBUnavailable = false
                )
            }
        }
    }

    fun dispatchMediaKey(keyCode: Int, withHandshake: Boolean = true): Boolean {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                if (withHandshake) {
                    ensureBtSourceWithHandshake()
                }
                dispatchSingleRoute(
                    keyCode = keyCode,
                    route = routeForKey(keyCode),
                    allowFallbackToA1IfRouteBUnavailable = true
                )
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
                dispatchSingleRoute(
                    keyCode = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    route = configuredRoutes.playPause,
                    allowFallbackToA1IfRouteBUnavailable = true
                )
                val amNowActive = runCatching { audioManager.isMusicActive }.getOrDefault(amWasActive)
                val nextPlaying = if (amNowActive != amWasActive) amNowActive else !wasPlaying
                _state.value = _state.value.copy(
                    audioManagerMusicActive = amNowActive,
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
                dispatchSingleRoute(
                    keyCode = KeyEvent.KEYCODE_MEDIA_STOP,
                    route = configuredRoutes.playPause,
                    allowFallbackToA1IfRouteBUnavailable = true
                )
                _state.value = _state.value.copy(
                    audioManagerMusicActive = false,
                    isPlaying = false
                )
            }
        }
        return true
    }

    fun next(): Boolean {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                ensureBtSourceWithHandshake()
                dispatchSingleRoute(
                    keyCode = KeyEvent.KEYCODE_MEDIA_NEXT,
                    route = configuredRoutes.next,
                    allowFallbackToA1IfRouteBUnavailable = true
                )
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
                dispatchSingleRoute(
                    keyCode = KeyEvent.KEYCODE_MEDIA_PREVIOUS,
                    route = configuredRoutes.prev,
                    allowFallbackToA1IfRouteBUnavailable = true
                )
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
                setPackage(ZHONGHONG_BT_PACKAGE)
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
