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
    val hasAudioFocus: Boolean = false,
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
    internal val hasLocalSourceReservation: Boolean get() = localSource15Reservation
    internal val hasSuspendedSession: Boolean
        get() = !localSource15Reservation &&
            !_state.value.ownsLogicSource &&
            _state.value.currentTrack != null &&
            _state.value.queue.isNotEmpty() &&
            _state.value.currentIndex in _state.value.queue.indices

    private val playerThread = HandlerThread("QuickCockpitUsbPlayer").apply { start() }
    private val playerDispatcher = Handler(playerThread.looper).asCoroutineDispatcher()

    private var player: MediaPlayer? = null
    private var fileInput: FileInputStream? = null
    private var ownershipMonitor: Job? = null
    @Volatile private var audioFocusHeld = false
    // Set only after this process successfully requested and read back Logic source 15.
    // The numeric source ID is shared with other third-party players and is not ownership alone.
    @Volatile private var localSource15Reservation = false
    private var handoffInProgress = false
    private var handoffResumePlayback = false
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
                    // A permanent Android focus loss is not permission to release Logic source 15.
                    // Doing so can resume the factory USB player while the new app owns focus.
                    audioFocusHeld = false
                    desiredPlayback = false
                    resumeAfterFocusGain = false
                    focusBlocked = true
                    duckedByFocus = false
                    if (localSource15Reservation) {
                        pauseOwnedPlayerLocked(wantsPlayback = false)
                        pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    audioFocusHeld = false
                    duckedByFocus = false
                    applyFocusVolumeLocked()
                    if (localSource15Reservation) {
                        focusBlocked = true
                        resumeAfterFocusGain = desiredPlayback && !handoffInProgress
                        pauseOwnedPlayerLocked(wantsPlayback = resumeAfterFocusGain)
                        // This is a Binder command to the factory USB service only, guarded by
                        // Logic source 15. It remains safe while calls/reverse have priority.
                        pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    if (shouldDuckUsbPlayback(
                            ownsLocalSession = localSource15Reservation,
                            wantsPlayback = desiredPlayback,
                            focusBlocked = focusBlocked || handoffInProgress
                        )
                    ) {
                        duckedByFocus = true
                        applyFocusVolumeLocked()
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    audioFocusHeld = true
                    focusBlocked = false
                    duckedByFocus = false
                    _state.value = _state.value.copy(hasAudioFocus = true)
                    applyFocusVolumeLocked()
                    if (resumeAfterFocusGain && !handoffInProgress) {
                        resumeOwnedPlayerIfSafeLocked()
                    }
                }
            }
        }
    }

    private suspend fun pauseOwnedPlayerLocked(wantsPlayback: Boolean) {
        val active = player
        val position = if (active != null && playerPrepared) {
            withContext(playerDispatcher) {
                runCatching {
                    if (active.isPlaying) active.pause()
                    active.currentPosition.toLong()
                }.getOrDefault(_state.value.positionMs)
            }
        } else {
            _state.value.positionMs
        }
        _state.value = _state.value.copy(
            isPlaying = false,
            isPreparing = _state.value.isPreparing && active != null,
            hasAudioFocus = audioFocusHeld,
            wantsPlayback = wantsPlayback,
            positionMs = position
        )
        if (localSource15Reservation) {
            UsbPlaybackForegroundService.update(appContext, isPlaying = false, language = languageProvider())
        }
    }

    private suspend fun resumeOwnedPlayerIfSafeLocked() {
        if (!localSource15Reservation || !_state.value.ownsLogicSource ||
            !desiredPlayback || handoffInProgress
        ) return
        if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse())) {
            resumeAfterFocusGain = true
            pauseOwnedPlayerLocked(wantsPlayback = true)
            pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
            return
        }
        if (!ensureLocalSource15Ownership()) {
            resumeAfterFocusGain = true
            focusBlocked = true
            pauseOwnedPlayerLocked(wantsPlayback = true)
            return
        }
        val active = player
        if (active != null && playerPrepared && !readPlayerIsPlaying(active)) {
            try {
                withContext(playerDispatcher) { active.start() }
            } catch (_: Throwable) {
                desiredPlayback = false
                resumeAfterFocusGain = false
                pauseOwnedPlayerLocked(wantsPlayback = false)
                publishError("media_start_failed")
                return
            }
        }
        resumeAfterFocusGain = false
        focusBlocked = false
        _state.value = _state.value.copy(
            isPlaying = active != null && playerPrepared,
            hasAudioFocus = audioFocusHeld,
            wantsPlayback = true
        )
        UsbPlaybackForegroundService.update(
            appContext,
            isPlaying = active != null && playerPrepared,
            language = languageProvider()
        )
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
        resumePositionMs: Long = 0L,
        allowBluetoothUsbBridge: () -> Boolean = { false },
        beforeTakeover: suspend () -> String? = { null }
    ) {
        commandMutex.withLock {
            if (requireExistingOwner && !_state.value.ownsLogicSource && !localSource15Reservation) {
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
            val sourceAtEntry = logicRepository.querySourceIdSync()
            if (localSource15Reservation && sourceAtEntry != 15) {
                val previousFocus = if (sourceAtEntry != null) {
                    logicRepository.queryHasFocusByIdSync(sourceAtEntry)
                } else null
                if (isConfirmedLogicHandoffDestination(sourceAtEntry, previousFocus)) {
                    if (!tryReleaseInactiveSource15(sourceAtEntry!!)) {
                        publishError("audio_ownership_lost")
                        return@withLock
                    }
                } else {
                    // A call (13), voice (14), idle/off, or unreadable Logic state is not a
                    // completed media handoff. Never reclaim source 15 over that owner.
                    if (_state.value.ownsLogicSource) {
                        desiredPlayback = _state.value.wantsPlayback
                        resumeAfterFocusGain = desiredPlayback
                        focusBlocked = true
                        pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback)
                    }
                    publishError("audio_ownership_lost")
                    return@withLock
                }
            }

            var previousSourceIdForRollback: Int? = null
            val wasLocalOwner = localSource15Reservation
            if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse())) {
                if (wasLocalOwner && logicRepository.querySourceIdSync() == 15) {
                    // Preserve the existing lease/queue; the reverse camera or call owns audio.
                    desiredPlayback = desiredPlayback || startPlayback
                    resumeAfterFocusGain = desiredPlayback
                    focusBlocked = true
                    if (_state.value.ownsLogicSource) {
                        pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback)
                    }
                    pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                } else {
                    publishError("playback_blocked_by_call_or_reverse")
                }
                return@withLock
            }

            // Always require a fresh stopped observation. On a new takeover the longer
            // stability window catches the OEM focus callback; for an existing lease it
            // prevents a factory restart from overlapping a replacement local track.
            if (wasLocalOwner) {
                if (logicRepository.querySourceIdSync() != 15) {
                    publishError("audio_ownership_lost")
                    return@withLock
                }
                // Explicitly selecting a new local track may take focus from another app,
                // but only after Android grants our duckable request.
                if (!audioFocusHeld && !requestAudioFocus()) {
                    pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback)
                    publishError("audio_focus_or_factory_conflict")
                    return@withLock
                }
                if (!ensureLocalSource15Ownership(shouldContinue)) {
                    pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback)
                    publishError("logic_ownership_not_confirmed")
                    return@withLock
                } else if (!pauseFactoryWhileLocalSourceSelected(
                        stableForMs = 150L,
                        timeoutMs = 900L,
                        shouldContinue = shouldContinue
                    )
                ) {
                    pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback)
                    publishError("factory_player_not_safely_paused")
                    return@withLock
                }
            } else {
                if (!factoryUsbRepository.pauseAndConfirmForLocalPlayback(
                        reissuePauseOnRestart = true,
                        shouldContinue = shouldContinue
                    )
                ) {
                    Log.w("QuickCockpitUsbPlayback", "Local USB takeover stopped: OEM factory player did not remain paused")
                    publishError("factory_player_not_safely_paused")
                    return@withLock
                }

                val previousSourceId = logicRepository.querySourceIdSync()
                if (!canClaimUsbLocalPlaybackSource(previousSourceId, alreadyLocalOwner = false)) {
                    val error = if (previousSourceId == 15) "logic_source_15_already_owned" else "logic_service_unavailable"
                    Log.w("QuickCockpitUsbPlayback", "Local USB source reservation rejected: previousSource=$previousSourceId")
                    publishError(error)
                    return@withLock
                }

                // Stop the previous app only after the selected file and factory USB player
                // have both been validated. Bluetooth acquire may legitimately change 4099 -> 3.
                val takeoverError = if (!shouldContinue()) "request_superseded" else beforeTakeover()
                if (takeoverError != null || !shouldContinue()) {
                    publishError(takeoverError ?: "request_superseded")
                    return@withLock
                }

                val sourceAfterPreflight = logicRepository.querySourceIdSync()
                if (!isUsbLocalTakeoverSourceStillExpected(
                        previousSourceId,
                        sourceAfterPreflight,
                        allowConfirmedBluetoothUsbBridge = allowBluetoothUsbBridge()
                    )
                ) {
                    Log.w(
                        "QuickCockpitUsbPlayback",
                        "Local USB takeover cancelled: Logic source changed during preflight (before=$previousSourceId after=$sourceAfterPreflight)"
                    )
                    publishError("request_superseded")
                    return@withLock
                }

                if (!logicRepository.setSourceIdSync(15)) {
                    // A failed read-back does not prove that this caller acquired the shared
                    // third-party slot. Never release somebody else's source.
                    Log.w("QuickCockpitUsbPlayback", "Logic did not confirm source-15 reservation")
                    abortLocalHandoff("logic_ownership_not_confirmed", releaseLogicSource = false)
                    return@withLock
                }
                localSource15Reservation = true
                previousSourceIdForRollback = sourceAfterPreflight
                if (!shouldContinue() || !awaitOwnership(shouldContinue)) {
                    val current = logicRepository.querySourceIdSync()
                    if (current == 15 &&
                        isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse())
                    ) {
                        rollbackSource15ReservationIfOurs(previousSourceIdForRollback)
                    } else if (current == 15) {
                        // A call/reverse interlock arrived after the request. Preserve source 15;
                        // do not let rollback resume the factory player's previous source.
                        pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                    }
                    abortLocalHandoff("logic_ownership_not_confirmed", releaseLogicSource = false)
                    return@withLock
                }
            }

            if (!shouldContinue()) {
                abortLocalHandoff("request_superseded", releaseLogicSource = false)
                return@withLock
            }
            if (!audioFocusHeld && !requestAudioFocus()) {
                pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                publishError("audio_focus_or_factory_conflict")
                return@withLock
            }
            if (!confirmOwnership()) {
                if (logicRepository.querySourceIdSync() == 15) {
                    // Do not release the active source when focus is merely unavailable. A new
                    // explicit Play can retry the duckable Android focus request.
                    focusBlocked = true
                    resumeAfterFocusGain = desiredPlayback || startPlayback
                    if (_state.value.ownsLogicSource) {
                        pauseOwnedPlayerLocked(wantsPlayback = resumeAfterFocusGain)
                    }
                    pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                } else {
                    abortLocalHandoff("audio_ownership_lost", releaseLogicSource = false)
                }
                publishError("audio_focus_or_factory_conflict")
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
                positionMs = resolveUsbResumePosition(resumePositionMs, 0L),
                queueMode = queueMode,
                hasAudioFocus = audioFocusHeld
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
                                val duration = withContext(playerDispatcher) {
                                    runCatching { prepared.duration.toLong() }.getOrDefault(0L)
                                }
                                val resumePosition = resolveUsbResumePosition(resumePositionMs, duration)
                                if (resumePosition > 0L) {
                                    runCatching {
                                        withContext(playerDispatcher) {
                                            prepared.seekTo(resumePosition.toInt())
                                        }
                                    }
                                }
                                if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) ||
                                    !confirmLogicSource15Ownership() ||
                                    (!audioFocusHeld && !requestAudioFocus())
                                ) {
                                    // Preparing a file is harmless during a call/reverse state,
                                    // but playback is not. Keep the queue and source lease paused.
                                    focusBlocked = true
                                    resumeAfterFocusGain = desiredPlayback
                                    _state.value = _state.value.copy(
                                        isPreparing = false,
                                        isPlaying = false,
                                        wantsPlayback = desiredPlayback,
                                        positionMs = resumePosition,
                                        durationMs = duration
                                    )
                                    pauseFactoryWhileLocalSourceSelected(
                                        stableForMs = 250L,
                                        timeoutMs = 1_000L
                                    )
                                    UsbPlaybackForegroundService.update(appContext, isPlaying = false, language = languageProvider())
                                    return@withLock
                                }
                                focusBlocked = false
                                try {
                                    val shouldStart = shouldStartPreparedUsbTrack(desiredPlayback, focusBlocked)
                                    if (shouldStart) withContext(playerDispatcher) { prepared.start() }
                                    consecutiveDecodeFailures = 0
                                    _state.value = _state.value.copy(
                                        isPreparing = false,
                                        isPlaying = shouldStart,
                                        wantsPlayback = desiredPlayback,
                                        positionMs = resumePosition,
                                        durationMs = duration,
                                        error = null
                                    )
                                    UsbPlaybackForegroundService.update(appContext, isPlaying = shouldStart, language = languageProvider())
                                } catch (_: Throwable) {
                                    stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = false)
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
                        desiredPlayback = false
                        resumeAfterFocusGain = false
                        // Capture the real MediaPlayer position before publishing Pause. A
                        // repository/UI snapshot may lag behind by several monitor intervals.
                        pauseOwnedPlayerLocked(wantsPlayback = false)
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
        scope.launch(ioDispatcher) { playAndAwait() }
    }

    /**
     * Idempotently resumes the current local track without reopening it. Used by the dashboard
     * USB source chip so a paused Media Hub session continues at the exact saved position.
     */
    internal suspend fun playAndAwait(): Boolean = commandMutex.withLock {
        if (!_state.value.ownsLogicSource || !localSource15Reservation) return@withLock false

        desiredPlayback = true
        if (_state.value.isPreparing) {
            _state.value = _state.value.copy(wantsPlayback = true)
            if (focusBlocked) resumeAfterFocusGain = true
            return@withLock true
        }

        val active = player ?: return@withLock false
        if (!playerPrepared) return@withLock false
        if (readPlayerIsPlaying(active)) {
            _state.value = _state.value.copy(
                isPlaying = true,
                wantsPlayback = true,
                hasAudioFocus = audioFocusHeld
            )
            UsbPlaybackForegroundService.update(appContext, isPlaying = true, language = languageProvider())
            return@withLock true
        }

        startPreparedTrackLocked(active)
        _state.value.wantsPlayback
    }

    fun pause() {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                if (!_state.value.ownsLogicSource && !localSource15Reservation) return@withLock
                desiredPlayback = false
                resumeAfterFocusGain = false
                // This captures currentPosition on the player's thread before either page can
                // dispose/recreate its UI or another source can suspend the local session.
                pauseOwnedPlayerLocked(wantsPlayback = false)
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
        desiredPlayback = true
        if (!audioFocusHeld && !requestAudioFocus()) {
            focusBlocked = true
            resumeAfterFocusGain = true
            pauseOwnedPlayerLocked(wantsPlayback = true)
            return
        }
        if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) ||
            !ensureLocalSource15Ownership()
        ) {
            focusBlocked = true
            resumeAfterFocusGain = true
            pauseOwnedPlayerLocked(wantsPlayback = true)
            return
        }
        focusBlocked = false
        try {
            withContext(playerDispatcher) {
                if (_state.value.durationMs > 0L && active.currentPosition >= _state.value.durationMs - 250L) {
                    active.seekTo(0)
                }
                active.start()
            }
            resumeAfterFocusGain = false
            _state.value = _state.value.copy(
                isPreparing = false,
                isPlaying = true,
                wantsPlayback = true,
                error = null
            )
            UsbPlaybackForegroundService.update(appContext, isPlaying = true, language = languageProvider())
        } catch (_: Throwable) {
            stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = false)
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
                if (!_state.value.ownsLogicSource || !localSource15Reservation) return@withLock
                desiredPlayback = true
                if (!audioFocusHeld && !requestAudioFocus()) {
                    focusBlocked = true
                    resumeAfterFocusGain = true
                    pauseOwnedPlayerLocked(wantsPlayback = true)
                    return@withLock
                }
                if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) ||
                    !confirmLogicSource15Ownership()
                ) {
                    focusBlocked = true
                    resumeAfterFocusGain = true
                    pauseOwnedPlayerLocked(wantsPlayback = true)
                    pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                    return@withLock
                }
                try {
                    withContext(playerDispatcher) {
                        active.seekTo(0)
                        active.start()
                    }
                    focusBlocked = false
                    resumeAfterFocusGain = false
                    _state.value = _state.value.copy(isPlaying = true, wantsPlayback = true, positionMs = 0L, error = null)
                    UsbPlaybackForegroundService.update(appContext, isPlaying = true, language = languageProvider())
                } catch (_: Throwable) {
                    stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = false)
                    publishError("media_restart_failed")
                }
            }
        }
    }

    /**
     * Quiesce the local and factory USB players while retaining source 15. The coordinator must
     * select and verify the destination Logic source before removing this inactive stack entry.
     */
    fun stopForSourceSwitch() {
        scope.launch(ioDispatcher) { stopForSourceSwitchAndAwait() }
    }

    suspend fun stopForSourceSwitchAndAwait(releaseLogicSource: Boolean = false): Boolean {
        return commandMutex.withLock {
            if (!localSource15Reservation) {
                if (releaseLogicSource && (_state.value.currentTrack != null || player != null)) {
                    handoffInProgress = false
                    handoffResumePlayback = false
                    stopPlayerLocked(
                        clearState = true,
                        stopForeground = true,
                        releaseLogicSource = false
                    )
                    return@withLock true
                }
                return@withLock false
            }

            val currentSource = logicRepository.querySourceIdSync()
            handoffResumePlayback = _state.value.ownsLogicSource &&
                (desiredPlayback || _state.value.wantsPlayback)
            handoffInProgress = true
            desiredPlayback = false
            resumeAfterFocusGain = false
            focusBlocked = true
            if (_state.value.ownsLogicSource) {
                // Always stop our own MediaPlayer. Only the factory USB Binder may be paused,
                // and only while Logic still reports source 15.
                pauseOwnedPlayerLocked(wantsPlayback = false)
            }

            val factoryStopped = when (currentSource) {
                15 -> pauseFactoryWhileLocalSourceSelected(
                    stableForMs = 300L,
                    timeoutMs = 1_200L
                )
                null -> false // Unknown Logic owner is not proof that factory USB is safely quiesced.
                else -> {
                    // Logic may already be in a call or an externally selected route. Do not
                    // send a factory USB PAUSE to that route; let the coordinator verify it.
                    true
                }
            }
            if (!factoryStopped) {
                handoffInProgress = false
                desiredPlayback = handoffResumePlayback
                resumeAfterFocusGain = handoffResumePlayback
                focusBlocked = !audioFocusHeld
                handoffResumePlayback = false
                if (audioFocusHeld && desiredPlayback && _state.value.ownsLogicSource) {
                    resumeOwnedPlayerIfSafeLocked()
                }
                return@withLock false
            }

            if (releaseLogicSource) {
                // Ordered application shutdown: stop MediaPlayer first. The guarded release
                // helper restores the previous source only after factory/Logic are rechecked.
                stopPlayerLocked(
                    clearState = true,
                    stopForeground = true,
                    releaseLogicSource = true
                )
                handoffInProgress = false
            }
            true
        }
    }

    /**
     * The destination has already become Logic's active focused source. Only now can source 15
     * be removed without invoking resumeLastSource() and reviving the previous factory player.
     */
    suspend fun completeSourceHandoffAfterDestinationSelected(destinationSourceId: Int): Boolean {
        return commandMutex.withLock {
            if (!localSource15Reservation) return@withLock true
            val completed = tryReleaseInactiveSource15(destinationSourceId, preserveSession = true)
            if (!completed) {
                // The destination may be selected before its focus callback is observable.
                // Keep the last track, queue, and position as a suspended session while the
                // source-15 monitor waits for a confirmed destination; never resume over it.
                val resumeOnReturn = handoffResumePlayback
                handoffInProgress = false
                handoffResumePlayback = false
                desiredPlayback = false
                resumeAfterFocusGain = false
                if (_state.value.ownsLogicSource || player != null) {
                    stopPlayerLocked(
                        clearState = false,
                        stopForeground = true,
                        releaseLogicSource = false
                    )
                    _state.value = _state.value.copy(
                        ownsLogicSource = false,
                        hasAudioFocus = false,
                        isPreparing = false,
                        isPlaying = false,
                        wantsPlayback = resumeOnReturn
                    )
                }
                if (localSource15Reservation) startOwnershipMonitorLocked()
            }
            completed
        }
    }

    /** Resume only if the target selection failed and Logic still identifies our source 15. */
    suspend fun resumeAfterFailedSourceHandoff() {
        commandMutex.withLock {
            if (!localSource15Reservation) {
                handoffInProgress = false
                handoffResumePlayback = false
                return@withLock
            }

            val current = logicRepository.querySourceIdSync()
            val shouldResume = handoffResumePlayback
            handoffResumePlayback = false
            handoffInProgress = false

            if (current != 15) {
                if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse())) {
                    // A call/reverse interlock may temporarily move Logic to source 13 or another
                    // third-source state. Preserve the resume intent until the vehicle releases it.
                    desiredPlayback = shouldResume
                    resumeAfterFocusGain = shouldResume
                    focusBlocked = true
                    if (_state.value.ownsLogicSource) {
                        pauseOwnedPlayerLocked(wantsPlayback = shouldResume)
                    }
                    return@withLock
                }
                desiredPlayback = false
                resumeAfterFocusGain = false
                return@withLock
            }

            desiredPlayback = shouldResume
            resumeAfterFocusGain = shouldResume
            if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse())) {
                focusBlocked = true
                pauseOwnedPlayerLocked(wantsPlayback = shouldResume)
                pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                return@withLock
            }
            if (shouldResume && !audioFocusHeld && !requestAudioFocus()) {
                focusBlocked = true
                pauseOwnedPlayerLocked(wantsPlayback = true)
                return@withLock
            }
            if (!ensureLocalSource15Ownership()) {
                focusBlocked = true
                pauseOwnedPlayerLocked(wantsPlayback = shouldResume)
                return@withLock
            }
            focusBlocked = false
            if (shouldResume && audioFocusHeld) resumeOwnedPlayerIfSafeLocked()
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
        // This is a targeted PAUSE to ZhongHong's USB service, never a generic media key.
        // It is safe during a call/reverse interlock only while Logic still reports source 15.
        if (!shouldContinue() || logicRepository.querySourceIdSync() != 15) return false

        // Do not treat a single "stopped" sample as a stable handoff: the factory
        // MediaCtrlManager may deliver its focus-resume callback after this observation.
        // Always send PAUSE and require a fresh continuous stopped window, reissuing PAUSE
        // every 300ms if the stock player restarts while source 15 is still selected.
        return factoryUsbRepository.pauseAndConfirmForLocalPlayback(
            stableForMs = stableForMs,
            minimumObservationMs = stableForMs,
            timeoutMs = timeoutMs,
            reissuePauseOnRestart = true,
            shouldContinue = {
                shouldContinue() && logicRepository.querySourceIdSync() == 15
            }
        )
    }

    private suspend fun confirmLogicSource15Ownership(): Boolean {
        val source = logicRepository.querySourceIdSync()
        val focus = logicRepository.queryHasFocusByIdSync(15)
        val factoryStopped = factoryUsbRepository.isFactoryPlaybackStoppedForLocal()
        val usbState = factoryUsbRepository.state.value
        val currentTrackPath = _state.value.currentTrack?.path
        val currentFileStillOnMountedUsb = isUsbLocalTrackStillMounted(
            currentTrackPath,
            usbState.mountPaths
        ) && (currentTrackPath == null ||
            runCatching { File(currentTrackPath).isFile && File(currentTrackPath).canRead() }.getOrDefault(false))
        return currentFileStillOnMountedUsb && isUsbLocalPlaybackOwnershipConfirmed(
            sourceId = source,
            hasSourceFocus = focus,
            factoryPlaybackStopped = factoryStopped,
            factoryServiceBound = usbState.serviceBound
        )
    }

    /**
     * Recover the app's established source-15 lease after Logic/Android transient focus loss.
     * The request is never issued unless this controller already owns the lease and source 15
     * is still current. The OEM USB player is then paused again because setSourceId can wake it.
     */
    private suspend fun ensureLocalSource15Ownership(
        shouldContinue: () -> Boolean = { true }
    ): Boolean {
        if (!localSource15Reservation || !shouldContinue() ||
            !isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) ||
            logicRepository.querySourceIdSync() != 15
        ) return false

        if (confirmLogicSource15Ownership()) return true

        // setSourceIdSync returns false when the focus read-back has not completed yet.
        // We still inspect the live source and bounded focus observations instead of treating
        // that first immediate return as proof that source 15 was not reacquired.
        logicRepository.setSourceIdSync(15)
        if (!shouldContinue() || logicRepository.querySourceIdSync() != 15) return false

        if (!pauseFactoryWhileLocalSourceSelected(
                stableForMs = 300L,
                timeoutMs = 1_200L,
                shouldContinue = shouldContinue
            )
        ) return false

        repeat(5) {
            if (!shouldContinue() ||
                !isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) ||
                logicRepository.querySourceIdSync() != 15
            ) return false
            if (confirmLogicSource15Ownership()) return true
            delay(100L)
        }
        return false
    }

    private suspend fun confirmOwnership(): Boolean =
        isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) &&
            confirmLogicSource15Ownership()

    private suspend fun tryReleaseInactiveSource15(
        destinationSourceId: Int,
        preserveSession: Boolean = false
    ): Boolean {
        val current = logicRepository.querySourceIdSync()
        val focus = logicRepository.queryHasFocusByIdSync(destinationSourceId)
        if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) ||
            !isConfirmedLogicHandoffDestination(destinationSourceId, focus) ||
            !shouldReleaseLocalUsbReservationAfterHandoff(
                ownsReservation = localSource15Reservation,
                currentSourceId = current,
                destinationSourceId = destinationSourceId
            )
        ) return false

        val resumeOnReturn = if (handoffInProgress) {
            handoffResumePlayback
        } else {
            desiredPlayback || _state.value.wantsPlayback
        }
        val canPreserveSession = preserveSession &&
            _state.value.currentTrack != null &&
            _state.value.queue.isNotEmpty() &&
            _state.value.currentIndex in _state.value.queue.indices
        if (canPreserveSession && _state.value.ownsLogicSource) {
            pauseOwnedPlayerLocked(wantsPlayback = resumeOnReturn)
        }

        if (!logicRepository.releaseSourceIdSync(15)) {
            Log.w("QuickCockpitUsbPlayback", "Could not remove the inactive source-15 entry after destination selection")
            return false
        }

        // releaseSourceIdSync proves that source 15 is no longer current. Mark the lease gone
        // before the second read-back so a racing source selection can never make us release it twice.
        localSource15Reservation = false
        handoffInProgress = false
        handoffResumePlayback = false
        resumeAfterFocusGain = false
        desiredPlayback = false

        val afterRelease = logicRepository.querySourceIdSync()
        if (afterRelease != destinationSourceId) {
            Log.w(
                "QuickCockpitUsbPlayback",
                "Source-15 cleanup read-back differed from destination (expected=$destinationSourceId actual=$afterRelease)"
            )
            stopPlayerLocked(clearState = true, stopForeground = true, releaseLogicSource = false)
            return false
        }

        // A source change suspends the queue rather than deleting it. The player and file
        // descriptor are released; the saved position is reopened on the next explicit USB
        // selection, so a removed/replaced flash drive is revalidated before playback.
        stopPlayerLocked(
            clearState = !canPreserveSession,
            stopForeground = true,
            releaseLogicSource = false
        )
        if (canPreserveSession) {
            _state.value = _state.value.copy(
                ownsLogicSource = false,
                hasAudioFocus = false,
                isPreparing = false,
                isPlaying = false,
                wantsPlayback = resumeOnReturn,
                error = null
            )
        }
        return true
    }

    private suspend fun requestAudioFocus(): Boolean {
        @Suppress("DEPRECATION")
        // Logic SourceHelper owns persistent STREAM_MUSIC focus for source 15. It ignores
        // LOSS_TRANSIENT_CAN_DUCK (-3), whereas a permanent GAIN here would revoke Logic focus.
        val result = audioManager.requestAudioFocus(
            focusListener,
            AudioManager.STREAM_MUSIC,
            localUsbAudioFocusGainHint()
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
            while (localSource15Reservation) {
                delay(350L)
                commandMutex.withLock {
                    if (!localSource15Reservation) return@withLock
                    if (handoffInProgress) return@withLock

                    val logicSource = logicRepository.querySourceIdSync()
                    if (logicSource == null) {
                        // Binder loss is an unknown state, not proof that another source owns
                        // audio. Pause locally and retain the lease until Logic reconnects.
                        if (_state.value.ownsLogicSource) {
                            resumeAfterFocusGain = desiredPlayback
                            focusBlocked = true
                            pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback)
                        }
                        return@withLock
                    }

                    if (logicSource != 15) {
                        val destinationFocus = logicRepository.queryHasFocusByIdSync(logicSource)
                        if (isConfirmedLogicHandoffDestination(logicSource, destinationFocus) &&
                            isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse())
                        ) {
                            // Another concrete source has won. It is now safe to remove our
                            // inactive source-15 entry; never send USB PAUSE to this new source.
                            if (_state.value.ownsLogicSource) {
                                pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback || _state.value.wantsPlayback)
                            }
                            tryReleaseInactiveSource15(logicSource, preserveSession = true)
                        } else if (_state.value.ownsLogicSource) {
                            // Source 13 is the call path; 14/idle/unknown states are not a
                            // completed media handoff. Keep the source-15 lease for restoration.
                            resumeAfterFocusGain = desiredPlayback
                            focusBlocked = true
                            pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback)
                        }
                        return@withLock
                    }

                    if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse())) {
                        // Calls and the reverse camera outrank music. Preserve the queue and
                        // source-15 lease, pause both USB engines, and resume only after the
                        // interlock clears and Logic/factory read-backs agree again.
                        if (_state.value.ownsLogicSource) {
                            resumeAfterFocusGain = desiredPlayback
                            focusBlocked = true
                            pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback)
                        }
                        pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                        return@withLock
                    }

                    val currentTrackPath = _state.value.currentTrack?.path
                    val mountedRoots = factoryUsbRepository.state.value.mountPaths
                    if (!isUsbLocalTrackStillMounted(currentTrackPath, mountedRoots)) {
                        // A USB eject can leave an open file descriptor readable briefly.
                        // Stop it explicitly and clear the stale path before accepting a new stick.
                        desiredPlayback = false
                        resumeAfterFocusGain = false
                        focusBlocked = true
                        pauseOwnedPlayerLocked(wantsPlayback = false)
                        stopPlayerLocked(
                            clearState = true,
                            stopForeground = true,
                            releaseLogicSource = false
                        )
                        publishError("selected_track_unavailable")
                        return@withLock
                    }

                    if (!shouldReassertLocalUsbLogicFocus(
                            ownsLocalLease = localSource15Reservation,
                            androidAudioFocusHeld = audioFocusHeld,
                            vehicleAllowsPlayback = true
                        )
                    ) {
                        // Another Android app currently owns permanent focus. Keep this local
                        // lease paused; background polling must not re-request Logic source 15.
                        if (_state.value.ownsLogicSource) {
                            resumeAfterFocusGain = desiredPlayback
                            focusBlocked = true
                            pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback)
                        }
                        pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                        return@withLock
                    }

                    if (!ensureLocalSource15Ownership()) {
                        // A Logic-focus gap or OEM auto-resume is not permission to release
                        // source 15. Retain the lease and keep both USB players silent.
                        if (_state.value.ownsLogicSource) {
                            resumeAfterFocusGain = desiredPlayback
                            focusBlocked = true
                            pauseOwnedPlayerLocked(wantsPlayback = desiredPlayback)
                        }
                        pauseFactoryWhileLocalSourceSelected(stableForMs = 250L, timeoutMs = 1_000L)
                        return@withLock
                    }

                    if (resumeAfterFocusGain && desiredPlayback && audioFocusHeld) {
                        resumeOwnedPlayerIfSafeLocked()
                    }

                    val active = player ?: return@withLock
                    if (!playerPrepared) return@withLock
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
                        hasAudioFocus = audioFocusHeld,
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
            UsbPlaybackForegroundService.stop(appContext)
        }
        val hadOwner = _state.value.ownsLogicSource
        if (clearState) _state.value = UsbLocalPlaybackState(queueMode = queueMode)
        // Keep our Android focus until the OEM player has been stably paused and Logic has
        // synchronously removed our source-15 entry. Only then may Android focus be abandoned.
        if (releaseLogicSource && (hadOwner || localSource15Reservation)) {
            releaseLogicSourceIfStillCurrent()
        }
        if (stopForeground) releaseAudioFocus()
        // An error may stop MediaPlayer while keeping source 15 as a safety lease. Keep
        // observing Logic so a real focused destination can later remove that inactive entry.
        if (clearState && localSource15Reservation && !handoffInProgress) {
            startOwnershipMonitorLocked()
        }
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
            UsbPlaybackForegroundService.stop(appContext)
            if (releaseLogicSource && localSource15Reservation) {
                releaseLogicSourceIfStillCurrent()
            }
            releaseAudioFocus()
        }
        publishError(errorCode)
        if (localSource15Reservation && !handoffInProgress) {
            startOwnershipMonitorLocked()
        }
    }

    private suspend fun rollbackSource15ReservationIfOurs(previousSourceId: Int?) {
        val currentSourceId = logicRepository.querySourceIdSync()
        if (!shouldRollbackUsbLocalSourceReservation(previousSourceId, currentSourceId)) return
        if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) ||
            logicRepository.queryHasFocusByIdSync(15) != true ||
            !pauseFactoryWhileLocalSourceSelected(stableForMs = 300L, timeoutMs = 1_200L) ||
            logicRepository.querySourceIdSync() != 15 ||
            logicRepository.queryHasFocusByIdSync(15) != true ||
            factoryUsbRepository.isFactoryPlaybackStoppedForLocal() != true
        ) {
            Log.w("QuickCockpitUsbPlayback", "Retaining source-15 lease because call/reverse, Logic focus, or factory-stop state is not confirmed")
            return
        }
        if (logicRepository.releaseSourceIdSync(15)) {
            localSource15Reservation = false
            // The Bluetooth fallback temporarily routed through factory USB (source 1).
            // Releasing our failed source-15 reservation can restore that route and wake the
            // OEM player, so re-confirm PAUSE only after source 1 is again the focused owner.
            if (previousSourceId == 1 &&
                logicRepository.querySourceIdSync() == 1 &&
                logicRepository.queryHasFocusByIdSync(1) == true
            ) {
                val factoryStopped = factoryUsbRepository.pauseAndConfirmForLocalPlayback(
                    stableForMs = 300L,
                    minimumObservationMs = 300L,
                    timeoutMs = 1_200L,
                    reissuePauseOnRestart = true,
                    shouldContinue = {
                        logicRepository.querySourceIdSync() == 1 &&
                            logicRepository.queryHasFocusByIdSync(1) == true
                    }
                )
                if (!factoryStopped) {
                    Log.w("QuickCockpitUsbPlayback", "Factory USB resumed after failed local takeover and could not be re-paused")
                }
            }
        } else {
            Log.w("QuickCockpitUsbPlayback", "Could not synchronously roll back source-15 reservation")
        }
    }

    /**
     * Orderly teardown may restore the previous Logic source, but only after our MediaPlayer
     * is stopped, the vehicle interlocks are clear, Logic still grants source-15 focus, and the
     * OEM USB Binder confirms stopped after a final repeated PAUSE.
     */
    private suspend fun releaseLogicSourceIfStillCurrent() {
        if (!localSource15Reservation) return

        val currentSource = logicRepository.querySourceIdSync()
        if (currentSource == null) {
            Log.w("QuickCockpitUsbPlayback", "Source 15 retained: Logic current source is unavailable during teardown")
            return
        }

        if (currentSource != 15) {
            // A destination may have been selected just before Activity/Application teardown.
            // Clean only our inactive stack entry when a concrete destination has focus and the
            // vehicle is not in a call/reverse state; otherwise retain the fail-closed lease.
            val destinationFocus = logicRepository.queryHasFocusByIdSync(currentSource)
            if (!isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) ||
                !isConfirmedLogicHandoffDestination(currentSource, destinationFocus)
            ) {
                Log.w("QuickCockpitUsbPlayback", "Inactive source-15 entry retained: destination is not safely confirmed")
                return
            }
            if (tryReleaseInactiveSource15(currentSource)) {
                Log.i("QuickCockpitUsbPlayback", "Removed inactive source-15 entry after confirmed destination during teardown")
            } else {
                Log.w("QuickCockpitUsbPlayback", "Inactive source-15 entry retained: final destination read-back failed")
            }
            return
        }

        // Active source 15 is released only while this process still owns Android focus, Logic
        // source focus is confirmed, and the factory USB engine has remained stopped after PAUSE.
        if (!audioFocusHeld ||
            !isUsbPlaybackAllowedDuringVehicleState(isCallActive(), isInReverse()) ||
            logicRepository.queryHasFocusByIdSync(15) != true ||
            !pauseFactoryWhileLocalSourceSelected(stableForMs = 350L, timeoutMs = 1_500L) ||
            logicRepository.querySourceIdSync() != 15 ||
            logicRepository.queryHasFocusByIdSync(15) != true ||
            factoryUsbRepository.isFactoryPlaybackStoppedForLocal() != true
        ) {
            Log.w("QuickCockpitUsbPlayback", "Source 15 retained: teardown could not prove safe factory/Logic ownership")
            return
        }
        if (logicRepository.releaseSourceIdSync(15)) {
            localSource15Reservation = false
        } else {
            Log.w("QuickCockpitUsbPlayback", "Could not synchronously release source 15 during orderly teardown")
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
