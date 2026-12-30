package com.example.media

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.view.KeyEvent
import java.io.FileDescriptor
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import androidx.core.content.ContextCompat
import com.example.model.AdapterHealth
import com.example.model.BluetoothConnectionStatus
import com.example.model.BtControlRoute
import com.example.model.CapabilityConfidence
import com.example.service.CockpitNotificationListenerService
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.LogicRepository
import com.example.vehicle.SystemStateRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume


/** Phone actions confirmed by the owner for the head unit's GOC serial interface. */
enum class PhoneSerialCommand(val wireCommand: String, val debounceKey: String) {
    ANSWER_INCOMING("AT#CE", "PHONE_ANSWER"),
    REJECT_INCOMING("AT#CF", "PHONE_REJECT"),
    END_CALL("AT#CG", "PHONE_END"),
    START_VOICE_ASSISTANT("AT#CI", "PHONE_ASSISTANT"),
    CANCEL_VOICE_ASSISTANT("AT#CJ", "PHONE_ASSISTANT"),
    MUTE_MICROPHONE("AT#CM0", "PHONE_MICROPHONE"),
    UNMUTE_MICROPHONE("AT#CM1", "PHONE_MICROPHONE"),
    AUDIO_TO_PHONE("AT#CN", "PHONE_AUDIO_ROUTE"),
    AUDIO_TO_CAR("AT#CP", "PHONE_AUDIO_ROUTE"),
    REDIAL_LAST("AT#CH", "PHONE_REDIAL"),
    START_PAIRING_MODE("AT#CA", "PHONE_PAIRING"),
    CANCEL_PAIRING_MODE("AT#CB", "PHONE_PAIRING"),
    START_DEVICE_SEARCH("AT#SD", "PHONE_DEVICE_SEARCH"),
    STOP_DEVICE_SEARCH("AT#ST", "PHONE_DEVICE_SEARCH")
}

enum class BluetoothMusicButton {
    PLAY_PAUSE, PLAY, PAUSE, STOP, NEXT, PREVIOUS, MUTE
}

/**
 * Commands confirmed for the head-unit Bluetooth music module.
 * This closed enum is the only source of serial command text used by the UI.
 * Navigation ducking (VC/VD) and all telephone commands are intentionally excluded.
 */
enum class BluetoothMusicCommand(val wireCommand: String, val button: BluetoothMusicButton) {
    TOGGLE_PLAY_PAUSE("AT#MA", BluetoothMusicButton.PLAY_PAUSE),
    PLAY("AT#MS", BluetoothMusicButton.PLAY),
    PAUSE("AT#MJ", BluetoothMusicButton.PAUSE),
    STOP("AT#MC", BluetoothMusicButton.STOP),
    NEXT("AT#MD", BluetoothMusicButton.NEXT),
    PREVIOUS("AT#ME", BluetoothMusicButton.PREVIOUS),
    MUTE("AT#VA", BluetoothMusicButton.MUTE),
    UNMUTE("AT#VB", BluetoothMusicButton.MUTE)
}

/**
 * Bluetooth audio, AVRCP/A2DP state, call status, and EasyConnected integration repository.
 * Bluetooth music commands are sent only through the head-unit's allow-listed serial protocol.
 * Legacy Android media-key routing remains isolated for non-Bluetooth/third-party media sources.
 * The factory A2DP broadcast and normal handshake remain unchanged; a failed handshake can be
 * retried only by a deliberate source re-selection, without changing Bluetooth serial commands.
 */
class BluetoothRepository(
    private val context: Context,
    private val logicRepository: LogicRepository,
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val systemStateRepository: SystemStateRepository? = null,
    private val requestA2dpAcquire: () -> Unit = {
        context.sendBroadcast(Intent("net.easyconn.a2dp.acquire").apply {
            setPackage(ZHONGHONG_BT_PACKAGE)
        })
    }
) {
    companion object {
        const val ZHONGHONG_BT_PACKAGE = "com.zhonghong.bluetooth"
        const val A1_HOLD_MS = 80L
        const val A2_HOLD_MS = 250L
        private const val HANDSHAKE_POLL_INTERVAL_MS = 200L
        private const val HANDSHAKE_MAX_POLLS = 15 // 15 * 200ms = 3,000ms
        private const val SERIAL_DEVICE_PATH = "/dev/goc_serial"
        private const val SERIAL_MIN_INTERVAL_MS = 200L
        private const val SERIAL_SAME_BUTTON_DEBOUNCE_MS = 400L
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
        val easyConnMirrorActive: Boolean = false,
        val easyConnLinkActive: Boolean = false,
        val easyConnTrackTitle: String = "",
        val easyConnTrackArtist: String = "",
        val btControlAvailable: Boolean = false,
        val btControlProbeComplete: Boolean = false,
        val playbackStateKnown: Boolean = false,
        val playbackStateAssumed: Boolean = false,
        val btMutedAssumed: Boolean? = null,
        val streamMusicVolume: Int = 0,
        val streamMusicMaxVolume: Int = 0,
        val btConnectionStatus: BluetoothConnectionStatus = BluetoothConnectionStatus.UNKNOWN
    )

    private val _state = MutableStateFlow(BtState())
    val state: StateFlow<BtState> = _state.asStateFlow()

    private val audioManager: AudioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
    private var systemStateObserverJob: Job? = null
    private var playbackMonitorJob: Job? = null

    private var mediaSessionManager: MediaSessionManager? = null
    private var mediaSessionListenerRegistered = false
    private var activeBtController: MediaController? = null
    @Volatile
    private var playbackSignalSource = BluetoothPlaybackStatePolicy.SignalSource.UNKNOWN
    @Volatile
    private var playbackSignalAtElapsedMs = 0L
    private val playbackObservationRevision = AtomicLong(0L)
    private var audioFallbackProgress = BluetoothPlaybackStatePolicy.SampleProgress()

    private val activeSessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            mainHandler.post { refreshActiveBtController(controllers) }
        }

    private var activeBtControllerCallback: MediaController.Callback? = null

    private val notificationListenerConnectionObserver: (Boolean) -> Unit = { connected ->
        mainHandler.post {
            if (connected) {
                registerMediaSessionObservation()
            } else {
                unregisterMediaSessionObservation()
            }
        }
    }

    private val commandMutex = Mutex()
    private val nonBluetoothMediaKeyMutex = Mutex()
    private val serialExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "quick-cockpit-bt-serial").apply { isDaemon = true }
    }
    private val serialDebounceLock = Any()
    private val lastButtonPressAtMs = mutableMapOf<String, Long>()
    @Volatile private var lastSerialCommandAtMs: Long = 0L
    private val serialProbeLock = Any()
    private var serialProbeQueued: Boolean = false
    private var logicObserverJob: Job? = null

    @Volatile
    private var configuredRoutes = BtButtonRoutes()

    private val a2dpAcquireGate = BluetoothA2dpAcquireGate()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                "android.media.VOLUME_CHANGED_ACTION" -> {
                    val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                    if (streamType == AudioManager.STREAM_MUSIC) {
                        refreshStreamMusicVolume()
                    }
                }
                "net.easyconn.bt.connected", "net.easyconn.bt.opened", "com.zhonghong.bt.connected" -> {
                    // This broadcast has no verified device-name payload. Re-read the system state
                    // instead of treating a one-way event as a durable connection snapshot.
                    refreshCoarseState()
                    mainHandler.post { refreshActiveBtController() }
                    if (_state.value.btControlProbeComplete && !_state.value.btControlAvailable) {
                        probeSerialAccess(force = true)
                    }
                }
                "net.easyconn.bt.closed" -> {
                    a2dpAcquireGate.reset()
                    resetPlaybackObservation()
                    _state.value = _state.value.copy(
                        btMutedAssumed = null,
                        btDeviceName = "",
                        btTrackTitle = "",
                        btTrackArtist = "",
                        btTrackAlbum = "",
                        easyConnTrackTitle = "",
                        easyConnTrackArtist = ""
                    )
                    mainHandler.post { setActiveBtController(null) }
                    refreshCoarseState()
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
                    _state.value = _state.value.copy(
                        easyConnTrackTitle = title.ifBlank { _state.value.easyConnTrackTitle },
                        easyConnTrackArtist = artist.ifBlank { _state.value.easyConnTrackArtist }
                    )
                    val playing = BluetoothPlaybackStatePolicy.broadcastPlaying(
                        intent.extras?.get("playing"),
                        intent.extras?.get("isPlaying")
                    )
                    if (playing != null) {
                        applyVendorPlaybackState(playing)
                    } else {
                        markPlaybackUnknownUnlessAuthoritativeIsFresh()
                    }
                }
                "com.android.music.metachanged",
                "com.android.music.playstatechanged",
                "com.zhonghong.bluetooth.music",
                "com.zhonghong.bt.music.info" -> {
                    val title = intent.getStringExtra("track") ?: intent.getStringExtra("title") ?: ""
                    val artist = intent.getStringExtra("artist") ?: ""
                    val album = intent.getStringExtra("album") ?: ""
                    _state.value = _state.value.copy(
                        btTrackTitle = title.ifBlank { _state.value.btTrackTitle },
                        btTrackArtist = artist.ifBlank { _state.value.btTrackArtist },
                        btTrackAlbum = album.ifBlank { _state.value.btTrackAlbum },
                        audioManagerMusicActive = runCatching { audioManager.isMusicActive }.getOrDefault(false)
                    )
                    val playing = BluetoothPlaybackStatePolicy.broadcastPlaying(
                        intent.extras?.get("playing"),
                        intent.extras?.get("isPlaying")
                    )
                    if (playing != null) {
                        applyVendorPlaybackState(playing)
                    } else if (action == "com.android.music.playstatechanged") {
                        val keys = intent.extras?.keySet()?.sorted()?.joinToString(",").orEmpty()
                        diagnostics.log(
                            "BluetoothRepository",
                            "INFO",
                            "Vendor playstatechanged had no Boolean playback extra; keys=" + keys
                        )
                        markPlaybackUnknownUnlessAuthoritativeIsFresh()
                    }
                }
                "com.android.music.playbackcomplete" -> {
                    applyVendorPlaybackState(false)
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
            addAction("android.media.VOLUME_CHANGED_ACTION")
        }
        try {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (_: Throwable) {
        }
        systemStateObserverJob?.cancel()
        systemStateObserverJob = systemStateRepository?.let { stateRepository ->
            scope.launch {
                stateRepository.state.collect { broker ->
                    applyConnectionStatus(broker.btConnectionStatus)
                }
            }
        }
        CockpitNotificationListenerService.addConnectionObserver(notificationListenerConnectionObserver)
        if (CockpitNotificationListenerService.isEnabled(context)) {
            registerMediaSessionObservation()
        }
        logicObserverJob?.cancel()
        logicObserverJob = scope.launch {
            logicRepository.state.collect { st ->
                a2dpAcquireGate.onSourceObserved(st.sourceId)
            }
        }
        startPlaybackMonitor()
        refreshCoarseState()
        probeSerialAccess()
        diagnostics.updateAdapter(
            id = "bluetooth_media",
            name = "Bluetooth Media & EasyConnected",
            activeRoute = "Allow-listed /dev/goc_serial AT# music commands + existing A2DP source selection",
            confidence = CapabilityConfidence.FIELD_CONFIRMED,
            health = AdapterHealth.ACTIVE,
            details = "Factory playback observation is read-only and depends on the OEM MediaSession/verified broadcasts being exposed. Serial commands remain one write per command, no reads or termios changes, and no VC/VD calls."
        )
    }

    fun stop() {
        logicObserverJob?.cancel()
        logicObserverJob = null
        playbackMonitorJob?.cancel()
        playbackMonitorJob = null
        CockpitNotificationListenerService.removeConnectionObserver(notificationListenerConnectionObserver)
        unregisterMediaSessionObservation()
        a2dpAcquireGate.reset()
        systemStateObserverJob?.cancel()
        systemStateObserverJob = null
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Throwable) {
        }
    }

    private fun startPlaybackMonitor() {
        if (playbackMonitorJob?.isActive == true) return
        playbackMonitorJob = scope.launch {
            while (isActive) {
                val logic = logicRepository.state.value
                val callActive =
                    systemStateRepository?.state?.value?.btCallPhase ==
                        com.example.model.BtCallPhase.OUTGOING_OR_ACTIVE ||
                        logic.thirdSourceId == 13
                val bluetoothSourceActive =
                    BluetoothPlaybackStatePolicy.isBluetoothLogicSource(logic.sourceId)
                if (bluetoothSourceActive && _state.value.btConnected && !callActive) {
                    val active = runCatching { audioManager.isMusicActive }.getOrDefault(false)
                    val now = SystemClock.elapsedRealtime()
                    _state.value = _state.value.copy(audioManagerMusicActive = active)
                    audioFallbackProgress = BluetoothPlaybackStatePolicy.advanceStableSample(
                        previous = audioFallbackProgress,
                        sample = active
                    )
                    val stableValue = audioFallbackProgress.resolvedValue
                    if (stableValue != null && BluetoothPlaybackStatePolicy.canUseAudioManagerFallback(
                            source = playbackSignalSource,
                            lastSignalAtElapsedMs = playbackSignalAtElapsedMs,
                            nowElapsedMs = now
                        )
                    ) {
                        val current = _state.value
                        if (!current.playbackStateKnown || current.isPlaying != stableValue) {
                            applyPlaybackObservation(
                                playing = stableValue,
                                source = BluetoothPlaybackStatePolicy.SignalSource.AUDIO_MANAGER,
                                assumed = true
                            )
                        }
                    }
                } else {
                    audioFallbackProgress = BluetoothPlaybackStatePolicy.SampleProgress()
                }
                delay(BluetoothPlaybackStatePolicy.AUDIO_FALLBACK_INTERVAL_MS)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerMediaSessionObservation() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return
        if (!CockpitNotificationListenerService.isEnabled(context)) return
        val manager = try {
            context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        } catch (_: Throwable) {
            null
        } ?: return
        mediaSessionManager = manager
        try {
            if (!mediaSessionListenerRegistered) {
                manager.addOnActiveSessionsChangedListener(
                    activeSessionsListener,
                    CockpitNotificationListenerService.componentName(context),
                    mainHandler
                )
                mediaSessionListenerRegistered = true
            }
            refreshActiveBtController()
        } catch (_: SecurityException) {
            diagnostics.log(
                "BluetoothRepository",
                "WARN",
                "MediaSession observation unavailable: notification-listener access was not granted"
            )
            unregisterMediaSessionObservation()
        } catch (failure: Throwable) {
            diagnostics.log(
                "BluetoothRepository",
                "WARN",
                "MediaSession observation could not be registered: " + (failure.message ?: "unknown error")
            )
            unregisterMediaSessionObservation()
        }
    }

    private fun unregisterMediaSessionObservation() {
        val manager = mediaSessionManager
        if (manager != null && mediaSessionListenerRegistered) {
            runCatching { manager.removeOnActiveSessionsChangedListener(activeSessionsListener) }
            mediaSessionListenerRegistered = false
        }
        detachActiveBtController()
        mediaSessionManager = null
        clearMediaSessionObservationIfOwned()
    }

    @SuppressLint("MissingPermission")
    private fun refreshActiveBtController(controllers: List<MediaController>? = null) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return
        val manager = mediaSessionManager ?: return
        val available = try {
            controllers ?: manager.getActiveSessions(
                CockpitNotificationListenerService.componentName(context)
            )
        } catch (_: SecurityException) {
            diagnostics.log(
                "BluetoothRepository",
                "WARN",
                "MediaSession list is unavailable because notification-listener access was lost"
            )
            unregisterMediaSessionObservation()
            return
        } catch (_: Throwable) {
            return
        }
        val next = available.firstOrNull { it.packageName == ZHONGHONG_BT_PACKAGE }
        setActiveBtController(next)
    }

    private fun setActiveBtController(controller: MediaController?) {
        val current = activeBtController
        if (current == null && controller == null) return
        if (current != null && controller != null && current.sessionToken == controller.sessionToken) {
            // Playback and metadata callbacks are already attached; do not re-apply a stale
            // snapshot merely because the active-session list changed for another package.
            return
        }
        detachActiveBtController()
        activeBtController = controller
        if (controller == null) {
            clearMediaSessionObservationIfOwned()
            return
        }
        try {
            val callback = createMediaControllerCallback(controller)
            activeBtControllerCallback = callback
            controller.registerCallback(callback, mainHandler)
            applyMediaSessionMetadata(controller.metadata)
            handleMediaSessionPlaybackState(controller.playbackState)
            diagnostics.log(
                "BluetoothRepository",
                "INFO",
                "Attached read-only playback observer to active factory Bluetooth MediaSession"
            )
        } catch (failure: Throwable) {
            activeBtController = null
            activeBtControllerCallback = null
            clearMediaSessionObservationIfOwned()
            diagnostics.log(
                "BluetoothRepository",
                "WARN",
                "Could not attach the factory Bluetooth MediaSession callback: " +
                    (failure.message ?: "unknown error")
            )
        }
    }

    private fun createMediaControllerCallback(controller: MediaController): MediaController.Callback {
        val expectedToken = controller.sessionToken
        return object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) {
                if (activeBtController?.sessionToken == expectedToken) {
                    handleMediaSessionPlaybackState(state)
                }
            }

            override fun onMetadataChanged(metadata: MediaMetadata?) {
                if (activeBtController?.sessionToken == expectedToken) {
                    applyMediaSessionMetadata(metadata)
                }
            }

            override fun onSessionDestroyed() {
                mainHandler.post {
                    if (activeBtController?.sessionToken == expectedToken) {
                        detachActiveBtController()
                        clearMediaSessionObservationIfOwned()
                        refreshActiveBtController()
                    }
                }
            }
        }
    }

    private fun detachActiveBtController() {
        val controller = activeBtController
        val callback = activeBtControllerCallback
        if (controller != null && callback != null) {
            runCatching { controller.unregisterCallback(callback) }
        }
        activeBtController = null
        activeBtControllerCallback = null
    }

    private fun applyMediaSessionMetadata(metadata: MediaMetadata?) {
        val current = _state.value
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
        _state.value = current.copy(
            btTrackTitle = title.ifBlank { current.btTrackTitle },
            btTrackArtist = artist.ifBlank { current.btTrackArtist },
            btTrackAlbum = album.ifBlank { current.btTrackAlbum }
        )
    }

    private fun handleMediaSessionPlaybackState(state: PlaybackState?) {
        val playing = BluetoothPlaybackStatePolicy.mediaSessionPlaying(state?.state)
        when {
            playing != null -> applyPlaybackObservation(
                playing = playing,
                source = BluetoothPlaybackStatePolicy.SignalSource.MEDIA_SESSION,
                assumed = false
            )
            state == null || state.state == PlaybackState.STATE_NONE ->
                clearMediaSessionObservationIfOwned()
        }
    }

    private fun applyPlaybackObservation(
        playing: Boolean,
        source: BluetoothPlaybackStatePolicy.SignalSource,
        assumed: Boolean
    ) {
        playbackSignalSource = source
        playbackSignalAtElapsedMs = SystemClock.elapsedRealtime()
        audioFallbackProgress = BluetoothPlaybackStatePolicy.SampleProgress()
        _state.value = _state.value.copy(
            isPlaying = playing,
            playbackStateKnown = true,
            playbackStateAssumed = assumed
        )
        playbackObservationRevision.incrementAndGet()
    }

    /** True only for a recent, non-assumed stopped state from MediaSession or the vendor. */
    fun hasFreshAuthoritativeStoppedPlayback(): Boolean {
        val snapshot = _state.value
        val observationAgeMs = SystemClock.elapsedRealtime() - playbackSignalAtElapsedMs
        return BluetoothPlaybackStatePolicy.isAuthoritativeStoppedObservation(
            source = playbackSignalSource,
            playbackStateKnown = snapshot.playbackStateKnown,
            playbackStateAssumed = snapshot.playbackStateAssumed,
            isPlaying = snapshot.isPlaying,
            observationAgeMs = observationAgeMs
        )
    }

    private fun applyVendorPlaybackState(playing: Boolean) {
        applyPlaybackObservation(
            playing = playing,
            source = BluetoothPlaybackStatePolicy.SignalSource.VENDOR_BROADCAST,
            assumed = false
        )
    }

    private fun hasFreshAuthoritativeObservation(): Boolean =
        (playbackSignalSource == BluetoothPlaybackStatePolicy.SignalSource.MEDIA_SESSION ||
            playbackSignalSource == BluetoothPlaybackStatePolicy.SignalSource.VENDOR_BROADCAST) &&
            playbackSignalAtElapsedMs > 0L &&
            SystemClock.elapsedRealtime() - playbackSignalAtElapsedMs <
                BluetoothPlaybackStatePolicy.AUTHORITATIVE_SIGNAL_GRACE_MS

    private fun markPlaybackUnknownUnlessAuthoritativeIsFresh() {
        if (hasFreshAuthoritativeObservation()) return
        playbackSignalSource = BluetoothPlaybackStatePolicy.SignalSource.UNKNOWN
        playbackSignalAtElapsedMs = 0L
        audioFallbackProgress = BluetoothPlaybackStatePolicy.SampleProgress()
        _state.value = _state.value.copy(
            isPlaying = false,
            playbackStateKnown = false,
            playbackStateAssumed = false
        )
    }

    private fun clearMediaSessionObservationIfOwned() {
        if (playbackSignalSource != BluetoothPlaybackStatePolicy.SignalSource.MEDIA_SESSION) return
        playbackSignalSource = BluetoothPlaybackStatePolicy.SignalSource.UNKNOWN
        playbackSignalAtElapsedMs = 0L
        audioFallbackProgress = BluetoothPlaybackStatePolicy.SampleProgress()
        _state.value = _state.value.copy(
            isPlaying = false,
            playbackStateKnown = false,
            playbackStateAssumed = false,
            btTrackTitle = "",
            btTrackArtist = "",
            btTrackAlbum = ""
        )
    }

    private fun resetPlaybackObservation() {
        playbackSignalSource = BluetoothPlaybackStatePolicy.SignalSource.UNKNOWN
        playbackSignalAtElapsedMs = 0L
        audioFallbackProgress = BluetoothPlaybackStatePolicy.SampleProgress()
        _state.value = _state.value.copy(
            isPlaying = false,
            playbackStateKnown = false,
            playbackStateAssumed = false
        )
    }

    fun refreshCoarseState() {
        val connectionStatus = systemStateRepository?.state?.value?.btConnectionStatus
            ?: _state.value.btConnectionStatus
        val amPlaying = runCatching { audioManager.isMusicActive }.getOrDefault(false)
        val streamVolume = runCatching {
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        }.getOrDefault(_state.value.streamMusicVolume)
        val streamMaxVolume = runCatching {
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        }.getOrDefault(_state.value.streamMusicMaxVolume)

        _state.value = _state.value.copy(
            btConnected = connectionStatus == BluetoothConnectionStatus.CONNECTED,
            btConnectionStatus = connectionStatus,
            // The factory's bt_connected key exposes connection state, not the remote device name.
            btDeviceName = "",
            audioManagerMusicActive = amPlaying,
            streamMusicVolume = streamVolume,
            streamMusicMaxVolume = streamMaxVolume
        )
    }

    private fun applyConnectionStatus(connectionStatus: BluetoothConnectionStatus) {
        val previous = _state.value.btConnectionStatus
        _state.value = _state.value.copy(
            btConnected = connectionStatus == BluetoothConnectionStatus.CONNECTED,
            btConnectionStatus = connectionStatus
        )
        if (connectionStatus == BluetoothConnectionStatus.DISCONNECTED &&
            previous != BluetoothConnectionStatus.DISCONNECTED
        ) {
            a2dpAcquireGate.reset()
            resetPlaybackObservation()
            mainHandler.post { setActiveBtController(null) }
            _state.value = _state.value.copy(
                btMutedAssumed = null,
                btDeviceName = "",
                btTrackTitle = "",
                btTrackArtist = "",
                btTrackAlbum = "",
                easyConnTrackTitle = "",
                easyConnTrackArtist = ""
            )
        } else if (connectionStatus == BluetoothConnectionStatus.CONNECTED &&
            previous != BluetoothConnectionStatus.CONNECTED
        ) {
            mainHandler.post { refreshActiveBtController() }
        }
    }
    fun refreshStreamMusicVolume() {
        val volume = runCatching {
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        }.getOrDefault(_state.value.streamMusicVolume)
        val max = runCatching {
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        }.getOrDefault(_state.value.streamMusicMaxVolume)
        _state.value = _state.value.copy(
            streamMusicVolume = volume.coerceAtLeast(0),
            streamMusicMaxVolume = max.coerceAtLeast(0)
        )
    }

    /** Changes only Android STREAM_MUSIC; does not send Bluetooth serial volume or ducking commands. */
    fun setStreamMusicVolume(level: Int) {
        runCatching {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                level.coerceIn(0, max.coerceAtLeast(0)),
                0
            )
        }
        refreshStreamMusicVolume()
    }

    /** Physical +/- controls use Android's normal media stream adjustment and system volume UI. */
    fun adjustStreamMusicVolume(raise: Boolean) {
        runCatching {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                AudioManager.FLAG_SHOW_UI
            )
        }
        refreshStreamMusicVolume()
    }

    /**
     * Logic source 3 = BT with focus, 4099 = BT without focus.
     * A normal attempt keeps the existing one-broadcast handshake and 3-second poll.
     * Only an explicit Bluetooth source re-selection may retry after a failed handshake
     * in the same source session; media-button commands retain the existing one-shot guard.
     */
    private suspend fun ensureBtSourceWithHandshake(
        retryFailedAttempt: Boolean = false,
        shouldContinue: () -> Boolean = { true }
    ): Int? = withContext(ioDispatcher) {
        if (!shouldContinue()) return@withContext null
        val current = logicRepository.querySourceIdSync() ?: return@withContext null
        when (val decision = a2dpAcquireGate.begin(current, retryFailedAttempt)) {
            BluetoothA2dpAcquireGate.Decision.AlreadyAcquired -> {
                return@withContext 3
            }
            BluetoothA2dpAcquireGate.Decision.InProgress -> {
                diagnostics.log("BluetoothRepository", "INFO", "Skipped duplicate A2DP acquire while handshake is in progress (source=$current)")
                return@withContext current
            }
            BluetoothA2dpAcquireGate.Decision.PreviousFailure -> {
                diagnostics.log("BluetoothRepository", "INFO", "Skipped background A2DP acquire after a failed attempt; waiting for explicit source re-selection (source=$current)")
                return@withContext current
            }
            is BluetoothA2dpAcquireGate.Decision.Started -> {
                if (decision.retryingAfterFailure) {
                    diagnostics.log("BluetoothRepository", "INFO", "Retrying A2DP acquire after explicit Bluetooth source re-selection (source=$current)")
                }

                var confirmed = false
                try {
                    try {
                        requestA2dpAcquire()
                        diagnostics.log("BluetoothRepository", "INFO", "Sent one-shot net.easyconn.a2dp.acquire (prevSource=$current)")
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (t: Throwable) {
                        diagnostics.log("BluetoothRepository", "WARN", "Failed sending net.easyconn.a2dp.acquire: ${t.message}")
                    }

                    repeat(HANDSHAKE_MAX_POLLS) { step ->
                        delay(HANDSHAKE_POLL_INTERVAL_MS)
                        if (!shouldContinue()) return@withContext null
                        val polled = logicRepository.querySourceIdSync() ?: return@withContext null
                        if (polled == 3) {
                            confirmed = true
                            diagnostics.log("BluetoothRepository", "INFO", "Logic source became 3 after ${(step + 1) * HANDSHAKE_POLL_INTERVAL_MS}ms")
                            return@withContext 3
                        }
                    }

                    if (!shouldContinue()) return@withContext null
                    // Never use a cached StateFlow value as a substitute for a failed live read.
                    val finalSrc = logicRepository.querySourceIdSync() ?: return@withContext null
                    confirmed = finalSrc == 3
                    if (confirmed) {
                        diagnostics.log("BluetoothRepository", "INFO", "Logic source became 3 at the end of the A2DP handshake")
                        3
                    } else {
                        diagnostics.log("BluetoothRepository", "WARN", "Timeout waiting source=3 after 3000ms (source=$finalSrc); a later explicit source selection may retry")
                        finalSrc
                    }
                } finally {
                    a2dpAcquireGate.complete(decision.token, confirmed)
                }
            }
        }
    }

    fun acquireA2dpSource(retryFailedAttempt: Boolean = false) {
        scope.launch(ioDispatcher) { commandMutex.withLock { ensureBtSourceWithHandshake(retryFailedAttempt) } }
    }
    suspend fun acquireA2dpSourceAndAwait(
        retryFailedAttempt: Boolean = false,
        shouldContinue: () -> Boolean = { true }
    ): Int? = commandMutex.withLock {
        ensureBtSourceWithHandshake(retryFailedAttempt, shouldContinue)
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
     * Settings test is intentionally mapped to the same allow-listed serial path as the live UI.
     * The legacy route parameter is ignored for backward compatibility with older call sites.
     */
    fun testBtControlRoute(keyCode: Int, @Suppress("UNUSED_PARAMETER") route: BtControlRoute) {
        val command = when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT, 87 -> BluetoothMusicCommand.NEXT
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88 -> BluetoothMusicCommand.PREVIOUS
            KeyEvent.KEYCODE_MEDIA_STOP, 86 -> BluetoothMusicCommand.STOP
            else -> BluetoothMusicCommand.TOGGLE_PLAY_PAUSE
        }
        sendMusicCommand(command)
    }

    fun playPause(): Boolean = sendMusicCommand(BluetoothMusicCommand.TOGGLE_PLAY_PAUSE)
    fun play(): Boolean = sendMusicCommand(BluetoothMusicCommand.PLAY)
    fun pause(): Boolean = sendMusicCommand(BluetoothMusicCommand.PAUSE)
    fun stopPlayback(): Boolean = sendMusicCommand(BluetoothMusicCommand.STOP)

    /** Dispatch an explicit media key to a non-Bluetooth owner without an A2DP handshake. */
    fun dispatchNonBluetoothMediaButton(keyCode: Int): Boolean {
        if (keyCode != KeyEvent.KEYCODE_MEDIA_PLAY &&
            keyCode != KeyEvent.KEYCODE_MEDIA_PAUSE &&
            keyCode != KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        ) return false
        scope.launch(ioDispatcher) {
            try {
                nonBluetoothMediaKeyMutex.withLock {
                    dispatchAudioManagerMediaKeyOnMain(keyCode, A1_HOLD_MS)
                }
            } catch (failure: Throwable) {
                diagnostics.log(
                    "BluetoothRepository",
                    "WARN",
                    "Non-Bluetooth media key dispatch failed: " + (failure.message ?: "unknown error")
                )
            }
        }
        return true
    }
    fun next(): Boolean = sendMusicCommand(BluetoothMusicCommand.NEXT)
    fun previous(): Boolean = sendMusicCommand(BluetoothMusicCommand.PREVIOUS)

    fun toggleMute(): Boolean {
        val nextCommand = if (_state.value.btMutedAssumed == true) {
            BluetoothMusicCommand.UNMUTE
        } else {
            BluetoothMusicCommand.MUTE
        }
        return sendMusicCommand(nextCommand)
    }

    /**
     * The only public serial-command entry point accepts the closed enum above.
     * It never reads from the serial descriptor and never sends VC/VD.
     */
    fun sendMusicCommand(command: BluetoothMusicCommand): Boolean {
        val current = _state.value
        if (!current.btControlProbeComplete || !current.btControlAvailable) return false
        val debounceKey = "MUSIC_${command.button.name}"
        if (!reserveSerialButton(debounceKey)) return false

        scope.launch(ioDispatcher) {
            try {
                val acquiredSource = commandMutex.withLock { ensureBtSourceWithHandshake() }
                if (acquiredSource != 3 || logicRepository.querySourceIdSync() != 3) {
                    diagnostics.log("BluetoothRepository", "WARN", "Bluetooth music command skipped: Logic source 3 was not confirmed")
                    return@launch
                }
                enqueueReservedSerialCommand(command.wireCommand) {
                    applyAssumedCommandState(command)
                    diagnostics.log(
                        "BluetoothRepository",
                        "INFO",
                        "Bluetooth music serial command sent: ${command.name}"
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                disableDirectSerialControls("Bluetooth music command queue failed")
                diagnostics.log("BluetoothRepository", "WARN", "Bluetooth music command queue failed: ${t.message}")
            }
        }
        return true
    }

    /** Wait for A2DP acquisition and the allow-listed serial write to finish. */
    suspend fun sendMusicCommandAndAwait(
        command: BluetoothMusicCommand,
        shouldContinue: () -> Boolean = { true },
        onCommandSent: (() -> Unit)? = null
    ): Boolean {
        val current = _state.value
        if (!current.btControlProbeComplete || !current.btControlAvailable) return false
        if (!PhoneNumberPolicy.isAllowedWireCommand(command.wireCommand)) return false
        if (!shouldContinue() || !reserveSerialButton("MUSIC_" + command.button.name)) return false
        return try {
            val acquiredSource = commandMutex.withLock {
                ensureBtSourceWithHandshake(shouldContinue = shouldContinue)
            }
            if (acquiredSource != 3 || !shouldContinue() || logicRepository.querySourceIdSync() != 3) return false
            val completion = CompletableDeferred<Boolean>()
            val queued = enqueueReservedSerialCommand(
                command.wireCommand,
                onSuccess = {
                    applyAssumedCommandState(command)
                    onCommandSent?.invoke()
                    diagnostics.log("BluetoothRepository", "INFO", "Bluetooth command sent: " + command.name)
                },
                onResult = { sent -> completion.complete(sent) }
            )
            if (!queued) return false
            // Keep the source gate until the serial worker reports completion, even on cancellation.
            withContext(NonCancellable) { completion.await() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            diagnostics.log("BluetoothRepository", "WARN", "Awaited BT command failed: " + (failure.message ?: "unknown"))
            false
        }
    }

    /**
     * After a deliberate Bluetooth source selection, wait briefly for the startup serial-port
     * probe before issuing the idempotent PLAY command. Do not substitute Android media keys or
     * pretend that an unavailable direct-control route started playback.
     */
    suspend fun playAfterSourceSelection(
        shouldContinue: () -> Boolean = { true },
        readinessTimeoutMs: Long = 1_800L
    ): Boolean {
        val deadline = SystemClock.elapsedRealtime() + readinessTimeoutMs.coerceAtLeast(0L)
        while (SystemClock.elapsedRealtime() <= deadline) {
            if (!shouldContinue()) return false
            val current = _state.value
            if (current.btControlProbeComplete) {
                if (!current.btControlAvailable) return false
                return sendMusicCommandAndAwait(
                    command = BluetoothMusicCommand.PLAY,
                    shouldContinue = shouldContinue
                )
            }
            delay(50L)
        }
        diagnostics.log(
            "BluetoothRepository",
            "WARN",
            "Bluetooth autoplay skipped: direct serial-control readiness probe did not finish"
        )
        return false
    }

    /**
     * PAUSE is not enough for a local USB takeover: COMMAND_ASSUMED only records that the serial
     * write was accepted. Wait for a newer authoritative MediaSession/vendor stopped observation.
     */
    suspend fun pauseAndAwaitAuthoritativeStopped(
        shouldContinue: () -> Boolean = { true },
        timeoutMs: Long = 2_200L
    ): Boolean {
        if (!shouldContinue()) return false
        // Capture before queuing PAUSE. A MediaSession/vendor STOPPED callback can arrive while
        // the serial worker is still completing the write; capturing in onCommandSent would move
        // the baseline past that callback and incorrectly time out a successful pause.
        val revisionBeforePause = playbackObservationRevision.get()
        val sent = sendMusicCommandAndAwait(
            command = BluetoothMusicCommand.PAUSE,
            shouldContinue = shouldContinue
        )
        if (!sent || !shouldContinue()) return false
        val baseline = revisionBeforePause

        val deadline = SystemClock.elapsedRealtime() + timeoutMs.coerceAtLeast(0L)
        while (SystemClock.elapsedRealtime() <= deadline) {
            if (!shouldContinue()) return false
            val snapshot = _state.value
            val revision = playbackObservationRevision.get()
            val observationAgeMs = SystemClock.elapsedRealtime() - playbackSignalAtElapsedMs
            if (BluetoothPlaybackStatePolicy.isFreshAuthoritativeStoppedObservation(
                    source = playbackSignalSource,
                    playbackStateKnown = snapshot.playbackStateKnown,
                    playbackStateAssumed = snapshot.playbackStateAssumed,
                    isPlaying = snapshot.isPlaying,
                    observationAgeMs = observationAgeMs,
                    observationRevision = revision,
                    revisionBeforePause = baseline
                )
            ) return true
            delay(50L)
        }
        diagnostics.log(
            "BluetoothRepository",
            "WARN",
            "Local USB handoff aborted: no fresh authoritative stopped Bluetooth observation after PAUSE"
        )
        return false
    }

    /** Queue one of the owner's explicitly approved telephone commands. */
    fun sendPhoneCommand(command: PhoneSerialCommand): Boolean {
        if (!isPhoneCurrentlyConnected()) return false
        return enqueueSerialCommand(command.debounceKey, command.wireCommand)
    }

    /** Validates and queues a dial command; phone digits are never logged or persisted. */
    fun dialPhoneNumber(number: String): Boolean {
        if (!isPhoneCurrentlyConnected()) return false
        val normalized = PhoneNumberPolicy.normalize(number) ?: return false
        return enqueueSerialCommand("PHONE_DIAL", "AT#CW$normalized")
    }

    /** Re-check the live system keys immediately before accepting any phone action. */
    private fun isPhoneCurrentlyConnected(): Boolean {
        if (systemStateRepository?.state?.value?.btConnectionStatus != BluetoothConnectionStatus.CONNECTED) {
            return false
        }
        val address = runCatching {
            android.provider.Settings.System.getString(context.contentResolver, "remote_phone_info")
        }.getOrNull()
        return PhoneNumberPolicy.extractBluetoothAddress(address) != null
    }

    private fun reserveSerialButton(buttonKey: String): Boolean {
        val pressTime = SystemClock.elapsedRealtime()
        synchronized(serialDebounceLock) {
            val previousPress = lastButtonPressAtMs[buttonKey] ?: Long.MIN_VALUE
            if (previousPress != Long.MIN_VALUE &&
                pressTime - previousPress < SERIAL_SAME_BUTTON_DEBOUNCE_MS
            ) return false
            lastButtonPressAtMs[buttonKey] = pressTime
        }
        return true
    }

    private fun enqueueSerialCommand(
        buttonKey: String,
        commandLine: String,
        onSuccess: (() -> Unit)? = null
    ): Boolean {
        val current = _state.value
        if (!current.btControlProbeComplete || !current.btControlAvailable) return false
        if (!PhoneNumberPolicy.isAllowedWireCommand(commandLine)) return false
        if (!reserveSerialButton(buttonKey)) return false
        return enqueueReservedSerialCommand(commandLine, onSuccess)
    }

    /** Must be called only after allowlist validation and button debounce have succeeded. */
    private fun enqueueReservedSerialCommand(
        commandLine: String,
        onSuccess: (() -> Unit)? = null,
        onResult: ((Boolean) -> Unit)? = null
    ): Boolean {
        if (!PhoneNumberPolicy.isAllowedWireCommand(commandLine)) return false
        return try {
            serialExecutor.execute {
                val waitMs = SERIAL_MIN_INTERVAL_MS -
                    (SystemClock.elapsedRealtime() - lastSerialCommandAtMs)
                if (waitMs > 0L) {
                    try {
                        Thread.sleep(waitMs)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        onResult?.invoke(false)
                        return@execute
                    }
                }

                val sent = try {
                    writeSerialCommand(commandLine)
                } catch (failure: Throwable) {
                    diagnostics.log("BluetoothRepository", "WARN", "Serial write threw: " + (failure.message ?: failure.javaClass.simpleName))
                    false
                }
                lastSerialCommandAtMs = SystemClock.elapsedRealtime()
                try {
                    if (sent) {
                        onSuccess?.invoke()
                    } else {
                        disableDirectSerialControls("Serial write failed")
                        diagnostics.log(
                            "BluetoothRepository",
                            "WARN",
                            "Direct serial access failed; phone and Bluetooth direct controls disabled"
                        )
                    }
                } finally {
                    onResult?.invoke(sent)
                }
            }
            true
        } catch (_: Throwable) {
            disableDirectSerialControls("Serial executor unavailable")
            onResult?.invoke(false)
            false
        }
    }

    private fun disableDirectSerialControls(@Suppress("UNUSED_PARAMETER") reason: String) {
        _state.value = _state.value.copy(
            btControlAvailable = false,
            btControlProbeComplete = true
        )
    }

    private fun applyAssumedCommandState(command: BluetoothMusicCommand) {
        val current = _state.value
        when (command) {
            BluetoothMusicCommand.TOGGLE_PLAY_PAUSE -> applyPlaybackObservation(
                playing = !current.isPlaying,
                source = BluetoothPlaybackStatePolicy.SignalSource.COMMAND_ASSUMED,
                assumed = true
            )
            BluetoothMusicCommand.PLAY,
            BluetoothMusicCommand.NEXT,
            BluetoothMusicCommand.PREVIOUS -> applyPlaybackObservation(
                playing = true,
                source = BluetoothPlaybackStatePolicy.SignalSource.COMMAND_ASSUMED,
                assumed = true
            )
            BluetoothMusicCommand.PAUSE,
            BluetoothMusicCommand.STOP -> applyPlaybackObservation(
                playing = false,
                source = BluetoothPlaybackStatePolicy.SignalSource.COMMAND_ASSUMED,
                assumed = true
            )
            BluetoothMusicCommand.MUTE -> _state.value = current.copy(btMutedAssumed = true)
            BluetoothMusicCommand.UNMUTE -> _state.value = current.copy(btMutedAssumed = false)
        }
    }

    private fun probeSerialAccess(force: Boolean = false) {
        val snapshot = _state.value
        if (!force && snapshot.btControlProbeComplete && snapshot.btControlAvailable) return
        synchronized(serialProbeLock) {
            if (serialProbeQueued) return
            serialProbeQueued = true
        }
        try {
            serialExecutor.execute {
                val available = openAndCloseSerialPort()
                _state.value = _state.value.copy(
                    btControlAvailable = available,
                    btControlProbeComplete = true
                )
                synchronized(serialProbeLock) { serialProbeQueued = false }
                diagnostics.log(
                    "BluetoothRepository",
                    if (available) "INFO" else "WARN",
                    if (available) {
                        "Bluetooth serial control port is available"
                    } else {
                        "Bluetooth serial control port is unavailable; direct controls disabled"
                    }
                )
            }
        } catch (_: Throwable) {
            synchronized(serialProbeLock) { serialProbeQueued = false }
            _state.value = _state.value.copy(
                btControlAvailable = false,
                btControlProbeComplete = true
            )
        }
    }

    private fun openAndCloseSerialPort(): Boolean {
        var fd: FileDescriptor? = null
        return try {
            fd = Os.open(
                SERIAL_DEVICE_PATH,
                OsConstants.O_WRONLY or OsConstants.O_NOCTTY or OsConstants.O_NONBLOCK,
                0
            )
            true
        } catch (_: Throwable) {
            false
        } finally {
            try {
                fd?.let { Os.close(it) }
            } catch (_: Throwable) {
            }
        }
    }

    private fun writeSerialCommand(command: String): Boolean {
        var fd: FileDescriptor? = null
        var writtenFully = false
        try {
            fd = Os.open(
                SERIAL_DEVICE_PATH,
                OsConstants.O_WRONLY or OsConstants.O_NOCTTY or OsConstants.O_NONBLOCK,
                0
            )
            val bytes = (command + "\r\n").toByteArray(StandardCharsets.US_ASCII)
            // Exactly one write call by protocol contract; partial writes are treated as failure.
            writtenFully = Os.write(fd, bytes, 0, bytes.size) == bytes.size
        } catch (_: Throwable) {
            writtenFully = false
        } finally {
            try {
                fd?.let { Os.close(it) }
            } catch (_: Throwable) {
            }
        }
        return writtenFully
    }

    /**
     * Legacy Android media-key routes are retained for PHONE_LINK and third-party sources.
     * These methods intentionally preserve their former AudioManager state bookkeeping.
     */
    /**
     * Legacy media-key routing for PHONE_LINK and third-party media sources only.
     * Bluetooth music and all phone-call controls use the allow-listed serial writer.
     */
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

    fun playPauseLegacy(): Boolean {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                ensureBtSourceWithHandshake()
                val amWasActive = runCatching { audioManager.isMusicActive }
                    .getOrDefault(_state.value.audioManagerMusicActive)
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

    fun stopPlaybackLegacy(): Boolean {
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

    fun nextLegacy(): Boolean {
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

    fun previousLegacy(): Boolean {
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

    fun queryEasyConnectedStatus() {
        try {
            context.sendBroadcast(Intent("net.easyconn.connect.checkstatus"))
            context.sendBroadcast(Intent("net.easyconn.link.checkstatus"))
            context.sendBroadcast(Intent("net.easyconn.bt.checkstatus"))
        } catch (_: Throwable) {
        }
    }
}
