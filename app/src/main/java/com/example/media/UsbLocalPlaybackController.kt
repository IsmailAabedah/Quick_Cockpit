package com.example.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.model.AppLanguage
import com.example.model.UsbTrackItem
import com.example.service.UsbPlaybackForegroundService
import com.example.vehicle.LogicRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

enum class UsbLocalQueueMode {
    ORDER,
    REPEAT_ALL,
    REPEAT_ONE,
    SHUFFLE
}

data class UsbLocalPlaybackState(
    val ownsLogicSource: Boolean = false,
    val isPreparing: Boolean = false,
    val isPlaying: Boolean = false,
    val wantsPlayback: Boolean = false,
    val currentTrack: UsbTrackItem? = null,
    val queue: List<UsbTrackItem> = emptyList(),
    val currentIndex: Int = -1,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val queueMode: UsbLocalQueueMode = UsbLocalQueueMode.REPEAT_ALL,
    val error: String? = null
)

/**
 * Owns Quick Cockpit's local USB audio engine and its independent, folder-scoped queue.
 *
 * It never invokes factory NEXT/PREV/PLAY and never stops or unbinds the OEM service. Every
 * start and every monitor tick must prove source-15 focus while the bound OEM player is stopped.
 */
class UsbLocalPlaybackController(
    context: Context,
    private val logicRepository: LogicRepository,
    private val factoryUsbRepository: UsbMediaRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val isCallActive: () -> Boolean = { false },
    private val isInReverse: () -> Boolean? = { null },
    private val languageProvider: () -> AppLanguage = { AppLanguage.EN },
    private val sourceTransitionGate: MediaSourceTransitionGate = MediaSourceTransitionGate()
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val commandMutex = Mutex()
    private val _state = MutableStateFlow(UsbLocalPlaybackState())
    val state: StateFlow<UsbLocalPlaybackState> = _state.asStateFlow()

    private val playerThread = HandlerThread("QuickCockpitUsbPlayer").apply { start() }
    private val playerDispatcher = Handler(playerThread.looper).asCoroutineDispatcher()

    private var player: MediaPlayer? = null
    private var fileInput: FileInputStream? = null
    private var ownershipMonitor: Job? = null
    private var audioFocusHeld = false
    private var resumeAfterFocusGain = false
    private var desiredPlayback = false
    private var focusBlocked = false
    private var duckedByFocus = false
    private var playerPrepared = false
    private var consecutiveDecodeFailures = 0
    private var queueMode = UsbLocalQueueMode.REPEAT_ALL

    private val focusEventDispatcher = UsbAudioFocusEventDispatcher(
        scope = scope,
        dispatcher = ioDispatcher,
        onFailure = { failure ->
            Log.e(
                "QuickCockpitUsbPlayback",
                "Audio focus event failed",
                failure
            )
        }
    ) { change ->
        handleAudioFocusChange(change)
    }
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        focusEventDispatcher.dispatch(change)
    }

    private suspend fun handleAudioFocusChange(change: Int) {
        commandMutex.withLock {
            when (change) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    desiredPlayback = false
                    stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    duckedByFocus = false
                    applyFocusVolumeLocked()
                    if (_state.value.ownsLogicSource) {
                        focusBlocked = true
                        if (desiredPlayback) {
                            resumeAfterFocusGain = true
                            val active = player
                            if (active != null && playerPrepared && readPlayerIsPlaying(active)) {
                                runCatching { withContext(playerDispatcher) { active.pause() } }
                            }
                            _state.value = _state.value.copy(isPlaying = false, wantsPlayback = true)
                            UsbPlaybackForegroundService.update(appContext, isPlaying = false, language = languageProvider())
                        } else { resumeAfterFocusGain = false }
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    if (shouldDuckUsbPlayback(
                            ownsLocalSession = _state.value.ownsLogicSource,
                            wantsPlayback = desiredPlayback,
                            focusBlocked = focusBlocked
                        )
                    ) {
                        duckedByFocus = true
                        applyFocusVolumeLocked()
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    val shouldResume = resumeAfterFocusGain && _state.value.ownsLogicSource
                    resumeAfterFocusGain = false
                    focusBlocked = false
                    duckedByFocus = false
                    applyFocusVolumeLocked()
                    if (shouldResume) {
                        val active = player
                        if (!confirmOwnership()) {
                            stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                        } else if (active != null && playerPrepared && desiredPlayback) {
                            try {
                                withContext(playerDispatcher) { active.start() }
                                _state.value = _state.value.copy(isPlaying = true, wantsPlayback = true)
                                UsbPlaybackForegroundService.update(appContext, isPlaying = true, language = languageProvider())
                            } catch (_: Throwable) {
                                stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                                publishError("media_start_failed")
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Starts the selected row in a queue made from the currently visible browser rows.
     * File and mount validation happens before any competing source is paused.
     */
    fun playQueue(
        requestedQueue: List<UsbTrackItem>,
        requestedIndex: Int,
        resetFailureCount: Boolean = true,
        startPlayback: Boolean = true,
        beforeTakeover: suspend () -> Unit = {}
    ) {
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                playQueueAndAwait(
                    requestedQueue = requestedQueue,
                    requestedIndex = requestedIndex,
                    resetFailureCount = resetFailureCount,
                    startPlayback = startPlayback,
                    requireExistingOwner = false,
                    beforeTakeover = { beforeTakeover(); null }
                )
            }
        }
    }

    private fun playQueueForExistingOwner(
        requestedQueue: List<UsbTrackItem>,
        requestedIndex: Int,
        resetFailureCount: Boolean = true,
        startPlayback: Boolean = true
    ) {
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                playQueueAndAwait(
                    requestedQueue = requestedQueue,
                    requestedIndex = requestedIndex,
                    resetFailureCount = resetFailureCount,
                    startPlayback = startPlayback,
                    requireExistingOwner = true
                )
            }
        }
    }

    internal suspend fun playQueueAndAwait(
        requestedQueue: List<UsbTrackItem>,
        requestedIndex: Int,
        resetFailureCount: Boolean = true,
        startPlayback: Boolean = true,
        requireExistingOwner: Boolean = false,
        shouldContinue: () -> Boolean = { true },
        beforeTakeover: suspend () -> String? = { null }
    ) {
        commandMutex.withLock {
            if (requireExistingOwner && !_state.value.ownsLogicSource) {
                return@withLock
            }
            if (!shouldContinue()) return@withLock
            if (resetFailureCount) consecutiveDecodeFailures = 0
            if (!hasStoragePermission()) {
                publishError("permission_required")
                return@withLock
            }

            if (!factoryUsbRepository.awaitLocalPlaybackReady()) {
                val readiness = factoryUsbRepository.state.value
                val error = if (readiness.mountPaths.isEmpty()) {
                    "usb_volume_unavailable"
                } else {
                    "factory_service_unavailable"
                }
                Log.w(
                    "QuickCockpitUsbPlayback",
                    "Local USB start blocked by readiness gate: error=$error, serviceBound=${readiness.serviceBound}, mounts=${readiness.mountPaths.size}"
                )
                publishError(error)
                return@withLock
            }
            val usb = factoryUsbRepository.state.value
            if (!usb.serviceBound || usb.mountPaths.isEmpty()) {
                val error = if (usb.mountPaths.isEmpty()) "usb_volume_unavailable" else "factory_service_unavailable"
                Log.w("QuickCockpitUsbPlayback", "Local USB prerequisites changed before takeover: $error")
                publishError(error)
                return@withLock
            }

            val selectedTrack = requestedQueue.getOrNull(requestedIndex) ?: run {
                publishError("selected_track_unavailable")
                return@withLock
            }
            val canonicalQueue = requestedQueue.mapNotNull { track ->
                resolveReadableUsbFile(track, usb.mountPaths)?.let { canonical ->
                    track.copy(path = canonical.absolutePath)
                }
            }
            val selectedFile = resolveReadableUsbFile(selectedTrack, usb.mountPaths) ?: run {
                publishError("selected_track_unavailable")
                return@withLock
            }
            val selectedIndex = canonicalQueue.indexOfFirst {
                normalizeUsbTrackPath(it.path) == normalizeUsbTrackPath(selectedFile.absolutePath)
            }
            if (canonicalQueue.isEmpty() || selectedIndex < 0) {
                publishError("selected_track_unavailable")
                return@withLock
            }
            if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse())) {
                if (_state.value.ownsLogicSource) {
                    abortLocalHandoff("playback_blocked_by_call_or_reverse", releaseLogicSource = true)
                } else {
                    publishError("playback_blocked_by_call_or_reverse")
                }
                return@withLock
            }

            val wasLocalOwner = _state.value.ownsLogicSource
            if (wasLocalOwner && !confirmOwnership()) {
                abortLocalHandoff("audio_ownership_lost", releaseLogicSource = true)
                return@withLock
            }

            // On the initial takeover, pause and verify the OEM player. The factory focus
            // callback can restart it, so PAUSE alone is not sufficient. During an already
            // owned local session, a fresh ownership check is enough; repeating the full
            // pause/stability window here would add an avoidable gap between every track.
            if (wasLocalOwner) {
                if (!confirmOwnership()) {
                    abortLocalHandoff("factory_player_not_safely_paused", releaseLogicSource = true)
                    return@withLock
                }
            } else if (!factoryUsbRepository.pauseAndConfirmForLocalPlayback(
                    reissuePauseOnRestart = true,
                    shouldContinue = shouldContinue
                )
            ) {
                Log.w("QuickCockpitUsbPlayback", "Local USB takeover stopped: OEM factory player did not remain paused")
                publishError("factory_player_not_safely_paused")
                return@withLock
            }

            // Source 15 is requested explicitly only on the initial handoff. Track changes
            // within an already verified session retain the same source reservation.
            var previousSourceIdForRollback: Int? = null
            var sourceReservationConfirmed = false
            if (!wasLocalOwner) {
                val previousSourceId = logicRepository.querySourceIdSync()
                previousSourceIdForRollback = previousSourceId
                if (!canClaimUsbLocalPlaybackSource(previousSourceId, alreadyLocalOwner = false)) {
                    val error = if (previousSourceId == 15) "logic_source_15_already_owned" else "logic_service_unavailable"
                    Log.w("QuickCockpitUsbPlayback", "Local USB source reservation rejected: previousSource=$previousSourceId")
                    publishError(error)
                    return@withLock
                }
                // The chosen file and factory USB pause have both been verified. Only now
                // silence competing launcher audio, immediately before requesting source 15.
                val takeoverError = if (!shouldContinue()) {
                    "request_superseded"
                } else {
                    beforeTakeover()
                }
                if (takeoverError != null || !shouldContinue()) {
                    val error = takeoverError ?: "request_superseded"
                    Log.w("QuickCockpitUsbPlayback", "Local USB takeover preflight failed: $error")
                    publishError(error)
                    return@withLock
                }
                val reserved = logicRepository.setSourceIdSync(15)
                if (!reserved) {
                    // setSourceIdSync did not confirm this request acquired source 15.
                    // Do not release an unverified reservation: another OEM client may have
                    // changed the source concurrently after our read-back failed.
                    Log.w("QuickCockpitUsbPlayback", "Logic did not confirm source-15 reservation; leaving unverified source state untouched")
                    abortLocalHandoff("logic_ownership_not_confirmed", releaseLogicSource = false)
                    return@withLock
                }
                sourceReservationConfirmed = true
                if (!shouldContinue() || !awaitOwnership(shouldContinue)) {
                    rollbackSource15ReservationIfOurs(previousSourceIdForRollback)
                    sourceReservationConfirmed = false
                    abortLocalHandoff("logic_ownership_not_confirmed", releaseLogicSource = false)
                    return@withLock
                }
            }

            if (!shouldContinue() || (!audioFocusHeld && !requestAudioFocus()) || !confirmOwnership() || !shouldContinue()) {
                if (sourceReservationConfirmed) {
                    rollbackSource15ReservationIfOurs(previousSourceIdForRollback)
                    sourceReservationConfirmed = false
                }
                abortLocalHandoff(
                    if (!shouldContinue()) "request_superseded" else "audio_focus_or_factory_conflict",
                    releaseLogicSource = wasLocalOwner
                )
                return@withLock
            }

            stopPlayerLocked(clearState = false, stopForeground = false, releaseLogicSource = false)
            desiredPlayback = startPlayback
            if (focusBlocked) resumeAfterFocusGain = startPlayback
            playerPrepared = false
            val current = canonicalQueue[selectedIndex]
            _state.value = UsbLocalPlaybackState(
                ownsLogicSource = true,
                isPreparing = true,
                isPlaying = false,
                wantsPlayback = startPlayback,
                currentTrack = current,
                queue = canonicalQueue,
                currentIndex = selectedIndex,
                queueMode = queueMode
            )
            startOwnershipMonitorLocked()
            try {
                UsbPlaybackForegroundService.start(appContext, languageProvider())
                val opened = withContext(playerDispatcher) {
                    val stream = FileInputStream(File(current.path))
                    fileInput = stream
                    val mediaPlayer = MediaPlayer()
                    player = mediaPlayer
                    mediaPlayer.setWakeMode(appContext, PowerManager.PARTIAL_WAKE_LOCK)
                    mediaPlayer.setAudioStreamType(AudioManager.STREAM_MUSIC)
                    val initialVolume = usbLocalPlaybackFocusVolume(duckedByFocus)
                    mediaPlayer.setVolume(initialVolume, initialVolume)
                    mediaPlayer.setOnPreparedListener { prepared ->
                        scope.launch(ioDispatcher) {
                            commandMutex.withLock {
                                if (player !== prepared || !_state.value.ownsLogicSource) return@withLock
                                closeFileInput()
                                playerPrepared = true
                                if (!confirmOwnership()) {
                                    stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                                    return@withLock
                                }
                                try {
                                    val duration = withContext(playerDispatcher) {
                                        runCatching { prepared.duration.toLong() }.getOrDefault(0L)
                                    }
                                    val shouldStart = shouldStartPreparedUsbTrack(desiredPlayback, focusBlocked)
                                    if (shouldStart) withContext(playerDispatcher) { prepared.start() }
                                    consecutiveDecodeFailures = 0
                                    _state.value = _state.value.copy(
                                        isPreparing = false,
                                        isPlaying = shouldStart,
                                        wantsPlayback = desiredPlayback,
                                        positionMs = 0L,
                                        durationMs = duration,
                                        error = null
                                    )
                                    UsbPlaybackForegroundService.update(appContext, isPlaying = shouldStart, language = languageProvider())
                                } catch (_: Throwable) {
                                    stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                                    publishError("media_start_failed")
                                }
                            }
                        }
                    }
                    mediaPlayer.setOnCompletionListener {
                        handleTrackCompletion()
                    }
                    mediaPlayer.setOnErrorListener { failed, _, _ ->
                        handleMediaPlayerError(failed)
                        true
                    }
                    mediaPlayer.setDataSource(stream.fd)
                    mediaPlayer.prepareAsync()
                    mediaPlayer
                }
                if (player !== opened) {
                    stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                    publishError("media_prepare_cancelled")
                    return@withLock
                }
            } catch (_: Throwable) {
                handleMediaPlayerError(player)
            }
        }
    }

    fun togglePlayPause() {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                if (!_state.value.ownsLogicSource) return@withLock
                if (_state.value.isPreparing) {
                    desiredPlayback = !desiredPlayback
                    if (!desiredPlayback) {
                        resumeAfterFocusGain = false
                    } else if (focusBlocked) {
                        resumeAfterFocusGain = true
                    }
                    _state.value = _state.value.copy(isPlaying = false, wantsPlayback = desiredPlayback)
                    UsbPlaybackForegroundService.update(appContext, isPlaying = false, language = languageProvider())
                    return@withLock
                }
                val active = player ?: return@withLock
                if (readPlayerIsPlaying(active)) {
                    try {
                        withContext(playerDispatcher) { active.pause() }
                        desiredPlayback = false
                        resumeAfterFocusGain = false
                        _state.value = _state.value.copy(isPlaying = false, wantsPlayback = false)
                        UsbPlaybackForegroundService.update(appContext, isPlaying = false, language = languageProvider())
                    } catch (_: Throwable) {
                        stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                        publishError("media_pause_failed")
                    }
                } else {
                    startPreparedTrackLocked(active)
                }
            }
        }
    }

    fun play() {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                if (!_state.value.ownsLogicSource) return@withLock
                desiredPlayback = true
                if (focusBlocked) {
                    resumeAfterFocusGain = true
                    _state.value = _state.value.copy(isPlaying = false, wantsPlayback = true)
                    UsbPlaybackForegroundService.update(
                        appContext,
                        isPlaying = false,
                        language = languageProvider()
                    )
                    return@withLock
                }
                if (_state.value.isPreparing) {
                    _state.value = _state.value.copy(wantsPlayback = true)
                    return@withLock
                }
                val active = player ?: return@withLock
                startPreparedTrackLocked(active)
            }
        }
    }

    fun pause() {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                desiredPlayback = false
                resumeAfterFocusGain = false
                val active = player
                if (active != null && playerPrepared && readPlayerIsPlaying(active)) {
                    runCatching { withContext(playerDispatcher) { active.pause() } }
                }
                if (_state.value.ownsLogicSource) {
                    _state.value = _state.value.copy(isPlaying = false, wantsPlayback = false)
                    UsbPlaybackForegroundService.update(appContext, isPlaying = false, language = languageProvider())
                }
            }
        }
    }

    fun next() = moveInQueue(1)
    fun previous() = moveInQueue(-1)

    fun cycleQueueMode() {
        queueMode = nextUsbQueueMode(queueMode)
        _state.value = _state.value.copy(queueMode = queueMode)
    }

    fun seekTo(positionMs: Long) {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                val active = player ?: return@withLock
                val snapshot = _state.value
                if (!snapshot.ownsLogicSource || snapshot.isPreparing ||
                    snapshot.durationMs <= 0L || !confirmOwnership()
                ) return@withLock
                val target = positionMs.coerceIn(0L, snapshot.durationMs)
                runCatching { withContext(playerDispatcher) { active.seekTo(target.toInt()) } }
                _state.value = _state.value.copy(positionMs = target)
            }
        }
    }

    private suspend fun startPreparedTrackLocked(active: MediaPlayer) {
        if (focusBlocked) {
            desiredPlayback = true
            resumeAfterFocusGain = true
            _state.value = _state.value.copy(isPlaying = false, wantsPlayback = true)
            UsbPlaybackForegroundService.update(
                appContext,
                isPlaying = false,
                language = languageProvider()
            )
            return
        }
        if (!confirmOwnership()) {
            stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
            return
        }
        desiredPlayback = true
        try {
            withContext(playerDispatcher) {
                if (_state.value.durationMs > 0L && active.currentPosition >= _state.value.durationMs - 250L) {
                    active.seekTo(0)
                }
                active.start()
            }
            _state.value = _state.value.copy(
                isPreparing = false,
                isPlaying = true,
                wantsPlayback = true,
                error = null
            )
            UsbPlaybackForegroundService.update(appContext, isPlaying = true, language = languageProvider())
        } catch (_: Throwable) {
            stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
            publishError("media_start_failed")
        }
    }

    private fun handleMediaPlayerError(failed: MediaPlayer?) {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                if (failed != null && player !== failed) return@withLock
                val snapshot = _state.value
                val resumeAfterSkip = desiredPlayback
                val atOrderedEnd = queueMode == UsbLocalQueueMode.ORDER &&
                    snapshot.currentIndex >= snapshot.queue.lastIndex
                val nextIndex = if (atOrderedEnd) null else resolveUsbQueueIndex(
                    queueSize = snapshot.queue.size,
                    currentIndex = snapshot.currentIndex,
                    mode = queueMode,
                    delta = 1,
                    randomCandidate = if (queueMode == UsbLocalQueueMode.SHUFFLE && snapshot.queue.size > 1) {
                        kotlin.random.Random.nextInt(snapshot.queue.size - 1)
                    } else 0
                )
                consecutiveDecodeFailures += 1
                if (nextIndex != null && consecutiveDecodeFailures < snapshot.queue.size && confirmOwnership()) {
                    stopPlayerLocked(clearState = false, stopForeground = false, releaseLogicSource = false)
                    desiredPlayback = resumeAfterSkip
                    _state.value = _state.value.copy(
                        isPreparing = false,
                        isPlaying = false,
                        wantsPlayback = resumeAfterSkip,
                        error = "track_skipped_unsupported"
                    )
                    delay(120L)
                    playQueueForExistingOwner(
                        snapshot.queue,
                        nextIndex,
                        resetFailureCount = false,
                        startPlayback = resumeAfterSkip
                    )
                } else {
                    stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                    publishError("no_playable_tracks")
                }
            }
        }
    }

    private fun handleTrackCompletion() {
        when (queueMode) {
            UsbLocalQueueMode.REPEAT_ONE -> restartCompletedTrack()
            UsbLocalQueueMode.ORDER -> {
                val snapshot = _state.value
                if (!shouldStopAfterUsbQueueCompletion(
                        queueMode,
                        snapshot.currentIndex,
                        snapshot.queue.size
                    )
                ) {
                    moveInQueue(1)
                } else {
                    scope.launch(ioDispatcher) {
                        commandMutex.withLock {
                            desiredPlayback = false
                            _state.value = _state.value.copy(
                                isPlaying = false,
                                wantsPlayback = false,
                                positionMs = _state.value.durationMs
                            )
                            UsbPlaybackForegroundService.update(appContext, isPlaying = false, language = languageProvider())
                        }
                    }
                }
            }
            UsbLocalQueueMode.REPEAT_ALL,
            UsbLocalQueueMode.SHUFFLE -> moveInQueue(1)
        }
    }

    private fun restartCompletedTrack() {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                val active = player ?: return@withLock
                if (!_state.value.ownsLogicSource || !confirmOwnership()) {
                    stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                    return@withLock
                }
                try {
                    withContext(playerDispatcher) {
                        active.seekTo(0)
                        active.start()
                    }
                    desiredPlayback = true
                    _state.value = _state.value.copy(isPlaying = true, wantsPlayback = true, positionMs = 0L, error = null)
                    UsbPlaybackForegroundService.update(appContext, isPlaying = true, language = languageProvider())
                } catch (_: Throwable) {
                    stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                    publishError("media_restart_failed")
                }
            }
        }
    }

    /**
     * Stop before handing Logic to another launcher source. Source switching is then performed by
     * the existing coordinator; we intentionally do not release source 15 during that transition.
     */
    fun stopForSourceSwitch() {
        scope.launch(ioDispatcher) { stopForSourceSwitchAndAwait() }
    }

    suspend fun stopForSourceSwitchAndAwait(releaseLogicSource: Boolean = false): Boolean {
        return commandMutex.withLock {
            val hadLocalOwner = _state.value.ownsLogicSource
            stopPlayerLocked(
                clearState = true,
                stopForeground = true,
                releaseLogicSource = releaseLogicSource
            )
            hadLocalOwner
        }
    }

    private fun moveInQueue(delta: Int) {
        val snapshot = _state.value
        if (!snapshot.ownsLogicSource || snapshot.queue.isEmpty() ||
            snapshot.currentIndex !in snapshot.queue.indices
        ) return
        val nextIndex = resolveUsbQueueIndex(
            queueSize = snapshot.queue.size,
            currentIndex = snapshot.currentIndex,
            mode = queueMode,
            delta = delta,
            randomCandidate = if (queueMode == UsbLocalQueueMode.SHUFFLE && snapshot.queue.size > 1) {
                kotlin.random.Random.nextInt(snapshot.queue.size - 1)
            } else 0
        ) ?: return
        playQueueForExistingOwner(snapshot.queue, nextIndex)
    }

    /**
     * Requires continuous, fresh agreement from Logic source focus and the OEM player for
     * 1.2 seconds after source acquisition. A delayed factory focus-resume breaks the window.
     */
    private suspend fun awaitOwnership(shouldContinue: () -> Boolean): Boolean {
        // Source/focus/factory agreement is a safety window, not a wall-clock timestamp.
        // System.nanoTime remains monotonic if the device clock is adjusted during takeover.
        val startedAtNanos = System.nanoTime()
        val timeoutNanos = 3_500_000_000L
        val stableForNanos = 1_200_000_000L
        var stableSinceNanos: Long? = null
        while (System.nanoTime() - startedAtNanos < timeoutNanos) {
            if (!shouldContinue()) return false
            val nowNanos = System.nanoTime()
            if (confirmOwnership()) {
                val stableSince = stableSinceNanos ?: nowNanos.also { stableSinceNanos = it }
                if (nowNanos - stableSince >= stableForNanos) return shouldContinue()
            } else {
                stableSinceNanos = null
                if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse())) return false
                val logicSource = logicRepository.querySourceIdSync()
                if (logicSource != null && logicSource != 15) return false

                val factoryStopped = if (logicSource == 15) {
                    factoryUsbRepository.isFactoryPlaybackStoppedForLocal()
                } else {
                    null
                }
                if (shouldReassertFactoryUsbPauseDuringLocalOwnershipWait(
                        logicSourceId = logicSource,
                        factoryPlaybackStopped = factoryStopped,
                        vehicleAllowsPlayback = true,
                        requestCurrent = shouldContinue()
                    )
                ) {
                    // setSourceId(15) can itself wake the OEM player after the initial PAUSE
                    // handshake. Reassert PAUSE while source 15 is still ours, then restart
                    // the full 1.2-second stable ownership window on the next observation.
                    if (!pauseFactoryWhileLocalSourceSelected(
                            stableForMs = 300L,
                            timeoutMs = 1_000L,
                            shouldContinue = shouldContinue
                        )
                    ) return false
                }
            }
            delay(100L)
        }
        return false
    }

    /**
     * Quiesce the OEM USB player only while Logic still reports source 15. If the user or
     * factory has selected another source, never send PAUSE to that newly selected source.
     */
    private suspend fun pauseFactoryWhileLocalSourceSelected(
        stableForMs: Long,
        timeoutMs: Long,
        shouldContinue: () -> Boolean = { true }
    ): Boolean {
        if (!shouldContinue() ||
            !isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) ||
            logicRepository.querySourceIdSync() != 15
        ) return false

        return when (factoryUsbRepository.isFactoryPlaybackStoppedForLocal()) {
            true -> true
            false -> factoryUsbRepository.pauseAndConfirmForLocalPlayback(
                stableForMs = stableForMs,
                minimumObservationMs = stableForMs,
                timeoutMs = timeoutMs,
                reissuePauseOnRestart = true,
                shouldContinue = {
                    shouldContinue() &&
                        isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) &&
                        logicRepository.querySourceIdSync() == 15
                }
            )
            null -> false
        }
    }

    private suspend fun confirmOwnership(): Boolean {
        if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse())) return false
        val source = logicRepository.querySourceIdSync()
        val focus = logicRepository.queryHasFocusByIdSync(15)
        val factoryStopped = factoryUsbRepository.isFactoryPlaybackStoppedForLocal()
        val usbState = factoryUsbRepository.state.value
        val currentTrackPath = _state.value.currentTrack?.path
        val currentFileStillOnMountedUsb = currentTrackPath == null ||
            (isCanonicalUsbFileInsideMounts(currentTrackPath, usbState.mountPaths) &&
                runCatching { File(currentTrackPath).isFile && File(currentTrackPath).canRead() }.getOrDefault(false))
        return currentFileStillOnMountedUsb && isUsbLocalPlaybackOwnershipConfirmed(
            sourceId = source,
            hasSourceFocus = focus,
            factoryPlaybackStopped = factoryStopped,
            factoryServiceBound = usbState.serviceBound
        )
    }

    private suspend fun requestAudioFocus(): Boolean {
        @Suppress("DEPRECATION")
        val result = audioManager.requestAudioFocus(
            focusListener,
            AudioManager.STREAM_MUSIC,
            AudioManager.AUDIOFOCUS_GAIN
        )
        audioFocusHeld = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return audioFocusHeld
    }

    private fun releaseAudioFocus() {
        if (!audioFocusHeld) return
        @Suppress("DEPRECATION")
        audioManager.abandonAudioFocus(focusListener)
        audioFocusHeld = false
    }

    private suspend fun applyFocusVolumeLocked() {
        val active = player ?: return
        val volume = usbLocalPlaybackFocusVolume(duckedByFocus)
        runCatching {
            withContext(playerDispatcher) { active.setVolume(volume, volume) }
        }
    }

    private fun startOwnershipMonitorLocked() {
        ownershipMonitor?.cancel()
        ownershipMonitor = scope.launch(ioDispatcher) {
            while (_state.value.ownsLogicSource) {
                delay(350L)
                if (!confirmOwnership()) {
                    commandMutex.withLock {
                        if (_state.value.ownsLogicSource) {
                            // Quiet our own player first. Only then attempt to quiesce the OEM
                            // player if its fresh state says it has resumed.
                            player?.let { active ->
                                if (readPlayerIsPlaying(active)) {
                                    runCatching { withContext(playerDispatcher) { active.pause() } }
                                }
                            }
                            _state.value = _state.value.copy(
                                isPlaying = false,
                                isPreparing = false
                            )
                            // Do not pause the OEM player if Logic has already moved to a
                            // different source: that may be the user's newly selected playback.
                            pauseFactoryWhileLocalSourceSelected(
                                stableForMs = 150L,
                                timeoutMs = 900L
                            )
                            stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = true)
                            publishError("audio_ownership_lost")
                        }
                    }
                    break
                }
                commandMutex.withLock {
                    val active = player ?: return@withLock
                    val playing = readPlayerIsPlaying(active)
                    val position = if (playing) {
                        withContext(playerDispatcher) {
                            runCatching { active.currentPosition.toLong() }.getOrDefault(_state.value.positionMs)
                        }
                    } else {
                        _state.value.positionMs
                    }
                    val duration = if (_state.value.durationMs > 0L) _state.value.durationMs else {
                        withContext(playerDispatcher) {
                            runCatching { active.duration.toLong() }.getOrDefault(0L)
                        }
                    }
                    _state.value = _state.value.copy(
                        isPlaying = playing,
                        positionMs = position,
                        durationMs = duration
                    )
                }
            }
        }
    }

    private fun hasStoragePermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun resolveReadableUsbFile(track: UsbTrackItem, mountPaths: List<String>): File? {
        val file = runCatching { File(track.path).canonicalFile }.getOrNull() ?: return null
        if (!file.isFile || !file.canRead() || file.length() <= 0L) return null
        if (file.extension.lowercase() !in SUPPORTED_AUDIO_EXTENSIONS) return null
        val contained = mountPaths.any { rawRoot ->
            val root = runCatching { File(rawRoot).canonicalFile }.getOrNull() ?: return@any false
            file.path.startsWith(root.path.trimEnd(File.separatorChar) + File.separator)
        }
        return file.takeIf {
            contained && isCanonicalUsbFileInsideMounts(file.path, mountPaths)
        }
    }

    private suspend fun readPlayerIsPlaying(active: MediaPlayer): Boolean =
        withContext(playerDispatcher) {
            runCatching { active.isPlaying }.getOrDefault(false)
        }

    private suspend fun closeFileInput() {
        val input = fileInput
        fileInput = null
        withContext(NonCancellable + playerDispatcher) {
            runCatching { input?.close() }
        }
    }

    private suspend fun stopPlayerLocked(
        clearState: Boolean,
        stopForeground: Boolean,
        releaseLogicSource: Boolean
    ) {
        ownershipMonitor?.cancel()
        ownershipMonitor = null
        val old = player
        player = null
        withContext(NonCancellable + playerDispatcher) {
            if (old != null) {
                runCatching { old.setOnPreparedListener(null) }
                runCatching { old.setOnCompletionListener(null) }
                runCatching { old.setOnErrorListener(null) }
                runCatching { if (old.isPlaying) old.stop() }
                runCatching { old.reset() }
                runCatching { old.release() }
            }
            val input = fileInput
            fileInput = null
            runCatching { input?.close() }
        }
        desiredPlayback = false
        playerPrepared = false
        if (stopForeground) {
            resumeAfterFocusGain = false
            focusBlocked = false
            duckedByFocus = false
            releaseAudioFocus()
            UsbPlaybackForegroundService.stop(appContext)
        }
        val hadOwner = _state.value.ownsLogicSource
        if (clearState) _state.value = UsbLocalPlaybackState(queueMode = queueMode)
        if (releaseLogicSource && hadOwner) releaseLogicSourceIfStillCurrent()
    }

    /**
     * Fail closed when a replacement track cannot safely take over an active local session.
     * Stop our engine first, then make a best-effort PAUSE of a factory player that has resumed.
     */
    private suspend fun abortLocalHandoff(
        errorCode: String,
        releaseLogicSource: Boolean
    ) {
        val hadLocalOwner = _state.value.ownsLogicSource
        if (hadLocalOwner) {
            player?.let { active ->
                if (readPlayerIsPlaying(active)) {
                    runCatching { withContext(playerDispatcher) { active.pause() } }
                }
            }
            _state.value = _state.value.copy(isPlaying = false, isPreparing = false)
        }

        if (hadLocalOwner) {
            // Only quiesce the OEM player while Logic still identifies our local USB source.
            // A source change means another player may now be the user's intended owner.
            pauseFactoryWhileLocalSourceSelected(
                stableForMs = 150L,
                timeoutMs = 900L
            )
        }

        if (hadLocalOwner) {
            stopPlayerLocked(
                clearState = true,
                stopForeground = true,
                releaseLogicSource = releaseLogicSource
            )
        } else {
            resumeAfterFocusGain = false
            focusBlocked = false
            duckedByFocus = false
            releaseAudioFocus()
            UsbPlaybackForegroundService.stop(appContext)
            if (releaseLogicSource && logicRepository.querySourceIdSync() == 15) {
                releaseLogicSourceIfStillCurrent()
            }
        }
        publishError(errorCode)
    }

    private fun rollbackSource15ReservationIfOurs(previousSourceId: Int?) {
        val currentSourceId = logicRepository.querySourceIdSync()
        if (shouldRollbackUsbLocalSourceReservation(previousSourceId, currentSourceId)) {
            if (!logicRepository.releaseSourceIdSync(15)) {
                Log.w("QuickCockpitUsbPlayback", "Could not synchronously roll back failed source-15 reservation")
            }
        }
    }

    private fun releaseLogicSourceIfStillCurrent() {
        if (logicRepository.querySourceIdSync() == 15) {
            // This method is called only after this controller established local ownership.
            // Do not require focus to remain true: it must also clean up when focus was lost
            // immediately before shutdown. The source-ID read-back protects a newer selection.
            if (!logicRepository.releaseSourceIdSync(15)) {
                Log.w("QuickCockpitUsbPlayback", "Could not synchronously release our source-15 ownership")
            }
        }
    }

    private fun publishError(code: String) {
        _state.value = _state.value.copy(
            isPreparing = false,
            isPlaying = false,
            wantsPlayback = false,
            error = code
        )
    }

    private companion object {
        val SUPPORTED_AUDIO_EXTENSIONS = setOf(
            "mp3", "flac", "wav", "aac", "m4a", "ogg", "wma", "opus", "ape", "amr", "3gp"
        )
    }
}
