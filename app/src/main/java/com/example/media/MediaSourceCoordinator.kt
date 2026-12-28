package com.example.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import com.example.model.BtCallPhase
import com.example.model.BluetoothConnectionStatus
import com.example.model.MediaSourceType
import com.example.model.MediaState
import com.example.model.RadioState
import com.example.model.UsbTrackItem
import com.example.vehicle.LogicRepository
import com.example.vehicle.McuRepository
import com.example.vehicle.SystemStateRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

/**
 * Coordinates actual active audio source from Logic, MCU cross-check, USB, Bluetooth, and Radio
 * while preserving the active music source across leaving/returning to the launcher, recovering
 * dropped USB playback on return from factory USB UI, and stepping tracks directly.
 */
class MediaSourceCoordinator(
    private val logicRepository: LogicRepository,
    private val mcuRepository: McuRepository,
    private val systemStateRepository: SystemStateRepository,
    val usbMediaRepository: UsbMediaRepository,
    val bluetoothRepository: BluetoothRepository,
    val radioRepository: RadioRepository,
    private val scope: CoroutineScope,
    private val context: Context? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val usbLocalPlaybackController: UsbLocalPlaybackController? = null,
    private val usbLocalLibraryRepository: UsbLocalLibraryRepository? = null,
    private val sourceTransitionGate: MediaSourceTransitionGate = MediaSourceTransitionGate()
) {
    private val _mediaState = MutableStateFlow(MediaState())
    val mediaState: StateFlow<MediaState> = _mediaState.asStateFlow()
    private val localPlaybackState: StateFlow<UsbLocalPlaybackState> =
        usbLocalPlaybackController?.state ?: MutableStateFlow(UsbLocalPlaybackState())
    private val localLibraryState: StateFlow<UsbLocalLibraryState> =
        usbLocalLibraryRepository?.state ?: MutableStateFlow(UsbLocalLibraryState())

    private val _optimisticSource = MutableStateFlow<Pair<MediaSourceType, Long>?>(null)
    private var optimisticTimeoutJob: Job? = null
    private var resumeRecoveryJob: Job? = null
    private var lastObservedLogicSourceId: Int? = null

    @Volatile
    private var lastStickyMusicSource: MediaSourceType? = null
    @Volatile
    private var pausedMusicSource: MediaSourceType? = null
    @Volatile
    private var pausedWasPlaying: Boolean = false

    private val audioManager: AudioManager? by lazy {
        context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    fun start() {
        usbMediaRepository.start()
        usbLocalLibraryRepository?.start()
        bluetoothRepository.start()
        radioRepository.start()

        scope.launch {
            combine(
                logicRepository.state,
                mcuRepository.mcuSourceId,
                systemStateRepository.state,
                usbMediaRepository.state,
                combine(
                    bluetoothRepository.state,
                    radioRepository.state,
                    _optimisticSource,
                    localPlaybackState,
                    localLibraryState
                ) { bt, rad, opt, local, library ->
                    AudioSourceSnapshot(bt, rad, opt, local, library)
                }
            ) { logic, mcuSrc, broker, usb, (bt, rad, opt, local, library) ->
                if (lastObservedLogicSourceId != null && lastObservedLogicSourceId != logic.sourceId && opt != null) {
                    val observedSource = MediaSourceType.fromLogicId(logic.sourceId)
                    val changedToConcreteSource = observedSource != MediaSourceType.NONE &&
                        observedSource != MediaSourceType.UNKNOWN
                    if (changedToConcreteSource) {
                        _optimisticSource.value = null
                    }
                }
                lastObservedLogicSourceId = logic.sourceId

                val activeOpt = opt?.takeIf { (System.currentTimeMillis() - it.second) < 2_500L }?.first
                val resolvedSource = if (local.ownsLogicSource) MediaSourceType.USB_MUSIC else activeOpt ?: resolveActiveSource(
                    logicSourceId = logic.sourceId,
                    thirdSourceId = logic.thirdSourceId,
                    callPhase = broker.btCallPhase,
                    usb = usb,
                    bt = bt,
                    rad = rad
                )
                if (isPreservableMusicSource(resolvedSource)) {
                    if (resolvedSource != MediaSourceType.USB_MUSIC || usb.usbMounted) {
                        lastStickyMusicSource = resolvedSource
                    }
                }
                val (title, artist, album, playing) = when (resolvedSource) {
                    MediaSourceType.USB_MUSIC -> if (local.ownsLogicSource) {
                        val track = local.currentTrack
                        Quad(
                            track?.title?.ifBlank { track.name } ?: "",
                            track?.artist.orEmpty(),
                            track?.album.orEmpty(),
                            local.isPlaying
                        )
                    } else Quad(
                        usb.title.ifBlank { "" },
                        usb.artist,
                        usb.album,
                        usb.isPlaying
                    )
                    MediaSourceType.RADIO -> Quad(
                        rad.stationName.ifBlank { rad.formattedFrequency },
                        rad.radioText,
                        "",
                        rad.isPlaying
                    )
                    MediaSourceType.BLUETOOTH_MUSIC -> Quad("", "", "", bt.isPlaying)
                    MediaSourceType.PHONE_LINK -> Quad("", "", "", bt.isPlaying || bt.audioManagerMusicActive)
                    MediaSourceType.THIRD_PARTY -> Quad(
                        bt.btTrackTitle,
                        bt.btTrackArtist,
                        bt.btTrackAlbum,
                        bt.audioManagerMusicActive || bt.isPlaying
                    )
                    else -> Quad("", "", "", bt.audioManagerMusicActive)
                }

                // Both phone and media pages use the same central connection decision.
                val btConnectionStatus = broker.btConnectionStatus

                MediaState(
                    activeSource = resolvedSource,
                    rawLogicSourceId = logic.sourceId,
                    rawThirdSourceId = logic.thirdSourceId,
                    mcuSourceId = mcuSrc,
                    hasAudioFocus = if (local.ownsLogicSource) true else logic.focusState > 0,
                    isPlaying = playing,
                    title = title,
                    artist = artist,
                    album = album,
                    usbMounted = usb.usbMounted,
                    // Display fallback only; it is not proof of the factory queue disk.
                    usbMountPath = usb.mountPaths.firstOrNull() ?: "",
                    usbTracks = usb.tracks,
                    btConnected = btConnectionStatus == BluetoothConnectionStatus.CONNECTED,
                    btConnectionStatus = btConnectionStatus,
                    usbLocalPlaybackActive = local.ownsLogicSource,
                    usbLocalPlaybackPreparing = local.isPreparing,
                    usbLocalWantsPlayback = local.wantsPlayback,
                    usbLocalTrackPath = local.currentTrack?.path.orEmpty(),
                    usbLocalPositionMs = local.positionMs,
                    usbLocalDurationMs = local.durationMs,
                    usbLocalQueueCount = local.queue.size,
                    usbLocalQueueTracks = local.queue,
                    usbLocalQueueIndex = local.currentIndex,
                    usbLocalPlaybackError = local.error.orEmpty(),
                    usbLocalQueueMode = local.queueMode.name,
                    usbLocalTracks = library.tracks,
                    usbLocalLibraryReady = library.isReady,
                    usbLocalLibraryScanning = library.isScanning,
                    btDeviceName = "",
                    btControlAvailable = bt.btControlAvailable,
                    btControlProbeComplete = bt.btControlProbeComplete,
                    btPlaybackStateKnown = bt.playbackStateKnown,
                    btPlaybackStateAssumed = bt.playbackStateAssumed,
                    btMutedAssumed = bt.btMutedAssumed,
                    streamMusicVolume = bt.streamMusicVolume,
                    streamMusicMaxVolume = bt.streamMusicMaxVolume,
                    btCallPhase = broker.btCallPhase,
                    easyConnMirrorActive = bt.easyConnMirrorActive,
                    easyConnLinkActive = bt.easyConnLinkActive,
                    radio = rad,
                    updatedAtMs = System.currentTimeMillis()
                )
            }.collect {
                _mediaState.value = it
            }
        }
    }

    fun onLauncherPaused() {
        val cur = _mediaState.value
        if (isPreservableMusicSource(cur.activeSource)) {
            pausedMusicSource = cur.activeSource
            pausedWasPlaying = cur.isPlaying
            lastStickyMusicSource = cur.activeSource
        } else {
            pausedMusicSource = null
            pausedWasPlaying = false
        }
    }

    fun refreshOnResume() {
        resumeRecoveryJob?.cancel()
        resumeRecoveryJob = scope.launch(ioDispatcher) {
            refreshHardwareMediaSnapshots()
            recoverSourceAndUsbPlaybackAfterResume()

            // ZhongHong yzmusic / Logic often drops playback 100-350ms after Activity transition; re-check once
            delay(320L)
            refreshHardwareMediaSnapshots()
            recoverUsbPlaybackIfDropped()
        }
    }

    private fun refreshHardwareMediaSnapshots() {
        logicRepository.querySourceIdSync()
        logicRepository.refreshSnapshot()
        mcuRepository.readDomain3System()
        mcuRepository.readDomain1Radio()
        usbMediaRepository.queryCurrentSnapshot()
        usbMediaRepository.refreshMountAndLibrary()
        bluetoothRepository.refreshCoarseState()
        systemStateRepository.readSysBtCallProperty()
    }

    private fun recoverSourceAndUsbPlaybackAfterResume() {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) return
        val logic = logicRepository.state.value
        val callPhase = systemStateRepository.state.value.btCallPhase
        if (callPhase == BtCallPhase.OUTGOING_OR_ACTIVE || logic.thirdSourceId == 13) return

        val usb = usbMediaRepository.state.value
        val bt = bluetoothRepository.state.value
        val rad = radioRepository.state.value
        val preLeave = pausedMusicSource ?: lastStickyMusicSource

        val droppedToNoneOrIdle = isLogicSourceEligibleForFactoryUsbRecovery(logic.sourceId)

        if (preLeave != null && droppedToNoneOrIdle) {
            if (preLeave != MediaSourceType.USB_MUSIC || usb.usbMounted) {
                logicIdForSource(preLeave)?.let { logicRepository.setSourceId(it) }
                when (preLeave) {
                    MediaSourceType.RADIO -> {
                        radioRepository.activateRadioSource()
                        if (pausedWasPlaying && !rad.isPlaying) {
                            radioRepository.togglePlayPause(true)
                        }
                    }
                    MediaSourceType.USB_MUSIC -> {
                        usbMediaRepository.setMusicSource()
                    }
                    MediaSourceType.BLUETOOTH_MUSIC -> {
                        bluetoothRepository.acquireA2dpSource()
                    }
                    else -> {}
                }
            }
        }
        recoverUsbPlaybackIfDropped()
    }

    private fun recoverUsbPlaybackIfDropped() {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) return
        val logic = logicRepository.state.value
        val callPhase = systemStateRepository.state.value.btCallPhase
        if (callPhase == BtCallPhase.OUTGOING_OR_ACTIVE || logic.thirdSourceId == 13) return

        val usb = usbMediaRepository.state.value
        val bt = bluetoothRepository.state.value
        val rad = radioRepository.state.value
        val preLeave = pausedMusicSource ?: lastStickyMusicSource

        val usbShouldBePlaying = ((preLeave == MediaSourceType.USB_MUSIC && pausedWasPlaying) ||
            usbMediaRepository.shouldAutoResumeOnReturn()) &&
            !usbMediaRepository.userExplicitlyPaused

        val noCompetingAudio = (logic.sourceId == 1 || logic.sourceId == 4096 || logic.sourceId == -1 || logic.sourceId == 4099) &&
            !rad.isPlaying &&
            !(logic.sourceId == 3 || bt.isPlaying)

        if (usbShouldBePlaying && usb.usbMounted && noCompetingAudio && !usb.isPlaying) {
            if (logic.sourceId != 1) {
                logicRepository.setSourceId(1)
            }
            usbMediaRepository.setMusicSource()
            usbMediaRepository.play()
        }
    }

    fun selectUsbTrack(track: UsbTrackItem) {
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                selectFactoryUsbTrackNow(track)
            }
        }
    }

    /** Caller already holds sourceTransitionGate. */
    private fun selectFactoryUsbTrackNow(track: UsbTrackItem) {
        // The repository performs disk/identity/play-mode preflight first. Only if the
        // request is safe does this callback switch sources or silence another player.
        usbMediaRepository.selectTrack(track) {
            val target = MediaSourceType.USB_MUSIC
            lastStickyMusicSource = target
            pausedMusicSource = target
            pausedWasPlaying = true
            if (_mediaState.value.activeSource != MediaSourceType.USB_MUSIC) {
                if (radioRepository.state.value.isPlaying) {
                    radioRepository.togglePlayPause(false)
                }
                silenceCompetingAndroidApps(sendPauseKey = true)
                _optimisticSource.value = target to System.currentTimeMillis()
                optimisticTimeoutJob?.cancel()
                optimisticTimeoutJob = scope.launch(ioDispatcher) {
                    delay(2_500L)
                    _optimisticSource.value = null
                }
            }
            if (logicRepository.state.value.sourceId != 1) {
                logicRepository.setSourceId(1)
            }
        }
    }

    /**
     * A USB row tap explicitly starts the local folder-scoped queue. Opening the page or tab
     * remains browse-only and never acquires factory or local playback ownership.
     */
    fun refreshUsbLibrary() {
        usbLocalLibraryRepository?.refresh()
    }

    fun cycleUsbQueueMode() {
        usbLocalPlaybackController?.cycleQueueMode()
    }

    fun seekUsbPlayback(positionMs: Long) {
        usbLocalPlaybackController?.seekTo(positionMs)
    }

    fun selectUsbTrack(track: UsbTrackItem, visibleQueue: List<UsbTrackItem>) {
        val selectedIndex = visibleQueue.indexOfFirst {
            normalizeUsbTrackPath(it.path) == normalizeUsbTrackPath(track.path)
        }
        if (selectedIndex >= 0) {
            scope.launch(ioDispatcher) { startLocalUsbQueue(visibleQueue, selectedIndex) }
        }
    }

    fun playAllUsbTracks() {
        scope.launch(ioDispatcher) {
            val tracks = usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
            if (tracks.isNotEmpty()) startLocalUsbQueue(tracks, 0)
        }
    }

    fun playUsbFolder(folderPath: String) {
        val root = normalizeUsbTrackPath(folderPath)
        if (root.isBlank()) return
        scope.launch(ioDispatcher) {
            val tracks = usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
            val folderTracks = tracks.filter { track ->
                val parent = normalizeUsbTrackPath(resolveUsbTrackFolderPath(track))
                parent == root || parent.startsWith(root.trimEnd('/') + "/")
            }
            if (folderTracks.isNotEmpty()) startLocalUsbQueue(folderTracks, 0)
        }
    }

    fun toggleUsbLocalPlayback() = usbLocalPlaybackController?.togglePlayPause() ?: Unit
    fun nextUsbLocalTrack() = usbLocalPlaybackController?.next() ?: Unit
    fun previousUsbLocalTrack() = usbLocalPlaybackController?.previous() ?: Unit

    private suspend fun startLocalUsbQueue(queue: List<UsbTrackItem>, selectedIndex: Int) {
        if (queue.isEmpty() || selectedIndex !in queue.indices) return
        sourceTransitionGate.withLock {
            val localPlayer = usbLocalPlaybackController
            if (localPlayer == null) {
                queue.getOrNull(selectedIndex)?.let(::selectFactoryUsbTrackNow)
                return@withLock
            }
            val logic = logicRepository.state.value
            if (logic.thirdSourceId == 13 ||
                systemStateRepository.state.value.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE
            ) return@withLock

            // Hold this gate through file preflight, Logic ownership and prepareAsync.
            localPlayer.playQueueAndAwait(queue, selectedIndex) {
                if (radioRepository.state.value.isPlaying) radioRepository.togglePlayPause(false)
                if (bluetoothRepository.state.value.isPlaying) bluetoothRepository.pause()
                val current = _mediaState.value.activeSource
                if (current == MediaSourceType.THIRD_PARTY || current == MediaSourceType.VIDEO ||
                    runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)
                ) silenceCompetingAndroidApps(sendPauseKey = true)
            }
        }
    }

    fun onLogicMediaButton(event: LogicRepository.LogicMediaButtonEvent) {
        when (resolveLogicMediaButtonAction(event.keyCode)) {
            LogicMediaButtonAction.NEXT -> stepFromSteeringWheel(forward = true)
            LogicMediaButtonAction.PREVIOUS -> stepFromSteeringWheel(forward = false)
            LogicMediaButtonAction.PLAY_PAUSE -> toggleCurrentForLogicEvent()
            LogicMediaButtonAction.PLAY -> playCurrent()
            LogicMediaButtonAction.PAUSE -> pauseCurrent()
            LogicMediaButtonAction.IGNORE -> Unit
        }
    }

    /**
     * Explicit PLAY/PAUSE uses the live Logic source when it is concrete; combined MediaState can
     * lag a source callback. The event's extra/sourceId is intentionally not used because its
     * vendor meaning is unverified.
     */
    private fun resolveExplicitPlaybackSource(): MediaSourceType {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) return MediaSourceType.USB_MUSIC
        val logic = logicRepository.state.value
        return resolveLogicMediaButtonSource(
            logicSourceId = logic.sourceId,
            thirdSourceId = logic.thirdSourceId,
            callPhase = systemStateRepository.state.value.btCallPhase,
            fallbackSource = _mediaState.value.activeSource
        )
    }

    private fun toggleCurrentForLogicEvent() {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.togglePlayPause()
            return
        }
        when (resolveExplicitPlaybackSource()) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.playPause()
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(!radioRepository.state.value.isPlaying)
            MediaSourceType.BLUETOOTH_MUSIC -> bluetoothRepository.playPause()
            MediaSourceType.PHONE_LINK,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.VIDEO -> bluetoothRepository.dispatchNonBluetoothMediaButton(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            // Do not issue a generic media key during calls, AUX, voice or an unresolved idle route.
            else -> Unit
        }
    }

    private fun playCurrent() {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.play()
            return
        }
        when (resolveExplicitPlaybackSource()) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.play()
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(true)
            MediaSourceType.BLUETOOTH_MUSIC -> bluetoothRepository.play()
            MediaSourceType.PHONE_LINK,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.VIDEO -> bluetoothRepository.dispatchNonBluetoothMediaButton(KeyEvent.KEYCODE_MEDIA_PLAY)
            else -> Unit
        }
    }

    private fun pauseCurrent() {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.pause()
            return
        }
        when (resolveExplicitPlaybackSource()) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.pause()
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(false)
            MediaSourceType.BLUETOOTH_MUSIC -> bluetoothRepository.pause()
            MediaSourceType.PHONE_LINK,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.VIDEO -> bluetoothRepository.dispatchNonBluetoothMediaButton(KeyEvent.KEYCODE_MEDIA_PAUSE)
            else -> Unit
        }
    }

    /**
     * Route steering-wheel NEXT/PREVIOUS using the source known at callback time.
     *
     * LogicRepository updates its StateFlow synchronously inside the vendor callback; MediaState
     * is combine-derived and may briefly lag. Do not use event.sourceId because it is copied from
     * the vendor "extra" field whose source-ID meaning is unverified. Only Radio receives the
     * saved-preset behavior; non-radio sources keep the original generic transport calls.
     */
    private fun stepFromSteeringWheel(forward: Boolean) {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            if (forward) usbLocalPlaybackController.next() else usbLocalPlaybackController.previous()
            return
        }
        val logic = logicRepository.state.value
        val optimistic = _optimisticSource.value
        val callActive = logic.thirdSourceId == 13 ||
            systemStateRepository.state.value.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE
        val useRadioPresets = RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
            logicSourceId = logic.sourceId,
            previousLogicSourceId = lastObservedLogicSourceId,
            resolvedSource = _mediaState.value.activeSource,
            radioIsActive = radioRepository.state.value.isActive,
            optimisticSource = optimistic?.first,
            optimisticSourceAtMs = optimistic?.second,
            nowMs = System.currentTimeMillis(),
            callActive = callActive
        )

        if (useRadioPresets) {
            radioRepository.stepToSavedPreset(forward)
            return
        }

        val resolvedSource = _mediaState.value.activeSource
        if (RadioPresetNavigationPolicy.shouldWaitForGenericSourceResolution(resolvedSource, useRadioPresets)) {
            // Logic can report the new non-radio source before the combine-derived MediaState
            // catches up. Calling nextCurrent()/prevCurrent() against that stale Radio snapshot
            // would accidentally seek the tuner. Wait for the original generic owner to resolve;
            // if it does not within the short transition window, drop this one stale event safely.
            scope.launch(ioDispatcher) {
                val resolved = withTimeoutOrNull(500L) {
                    mediaState.first { it.activeSource != MediaSourceType.RADIO }
                } ?: return@launch
                // Re-check immediately before the existing dispatcher re-reads MediaState.
                if (resolved.activeSource == MediaSourceType.RADIO ||
                    _mediaState.value.activeSource == MediaSourceType.RADIO
                ) return@launch
                if (forward) nextCurrent() else prevCurrent()
            }
            return
        }

        // Preserve the existing non-radio transport route byte-for-byte.
        if (forward) nextCurrent() else prevCurrent()
    }


    /**
     * Open an OEM media screen only after the local USB engine has stopped and relinquished
     * audio focus. The factory screen is launched after the requested source transition.
     */
    fun runFactoryMediaAppAfterUsbHandoff(
        targetSource: MediaSourceType,
        launchFactoryApp: () -> Unit
    ) {
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                val localWasStopped = usbLocalPlaybackController
                    ?.stopForSourceSwitchAndAwait(releaseLogicSource = true) == true
                // Preserve legacy OEM launch behavior when our local engine was not the owner.
                // Only change Logic source when this transaction actually handed off local audio.
                if (localWasStopped || targetSource == MediaSourceType.VIDEO) {
                    // Video previously selected its Logic source before opening the OEM screen.
                    // Retain that behavior while leaving other factory shortcuts unchanged.
                    selectSourceNow(targetSource, triggerBtAcquire = false)
                    delay(250L)
                }
                if (targetSource == MediaSourceType.USB_MUSIC) {
                    // This is an intentional factory-app shortcut, not insertion autoplay.
                    usbMediaRepository.markUserRequestedFactoryPlayback()
                }
                withContext(Dispatchers.Main.immediate) {
                    launchFactoryApp()
                }
            }
        }
    }

    fun selectSource(
        target: MediaSourceType,
        triggerBtAcquire: Boolean = true
    ) {
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                val local = usbLocalPlaybackController
                if (target == MediaSourceType.USB_MUSIC && local?.state?.value?.ownsLogicSource == true) {
                    return@withLock
                }
                if (target != MediaSourceType.USB_MUSIC && local?.state?.value?.ownsLogicSource == true) {
                    local.stopForSourceSwitchAndAwait()
                }
                selectSourceNow(target, triggerBtAcquire)
            }
        }
    }

    private fun selectSourceNow(
        target: MediaSourceType,
        triggerBtAcquire: Boolean
    ) {
        val prev = _mediaState.value.activeSource
        if (target != MediaSourceType.USB_MUSIC) {
            usbMediaRepository.clearNavigationSession()
        }
        if (isPreservableMusicSource(target)) {
            lastStickyMusicSource = target
            pausedMusicSource = target
        }
        _optimisticSource.value = target to System.currentTimeMillis()
        optimisticTimeoutJob?.cancel()
        optimisticTimeoutJob = scope.launch(ioDispatcher) {
            delay(2_500L)
            _optimisticSource.value = null
        }

        // Pause competing internal or external Android playback so source switches genuinely take over
        if (target != MediaSourceType.USB_MUSIC && (prev == MediaSourceType.USB_MUSIC || usbMediaRepository.state.value.isPlaying)) {
            usbMediaRepository.pause()
        }
        if (target != MediaSourceType.RADIO && (prev == MediaSourceType.RADIO || radioRepository.state.value.isPlaying)) {
            radioRepository.togglePlayPause(false)
        }
        if (target == MediaSourceType.RADIO || target == MediaSourceType.USB_MUSIC ||
            target == MediaSourceType.BLUETOOTH_MUSIC || target == MediaSourceType.AUX
        ) {
            if (prev == MediaSourceType.THIRD_PARTY || prev == MediaSourceType.VIDEO ||
                runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)
            ) {
                silenceCompetingAndroidApps(sendPauseKey = target != MediaSourceType.BLUETOOTH_MUSIC)
            }
        }

        when (target) {
            MediaSourceType.RADIO -> {
                logicRepository.setSourceId(0)
                radioRepository.activateRadioSource()
                radioRepository.togglePlayPause(true)
            }
            MediaSourceType.USB_MUSIC -> {
                logicRepository.setSourceId(1)
                usbMediaRepository.setMusicSource()
                usbMediaRepository.play()
            }
            MediaSourceType.BLUETOOTH_MUSIC -> {
                if (triggerBtAcquire) {
                    bluetoothRepository.acquireA2dpSource(retryFailedAttempt = true)
                }
            }
            MediaSourceType.AUX -> logicRepository.setSourceId(11)
            MediaSourceType.PHONE_LINK -> logicRepository.setSourceId(12)
            MediaSourceType.VIDEO -> logicRepository.setSourceId(2)
            else -> {}
        }

        scope.launch(ioDispatcher) {
            delay(250L)
            logicRepository.refreshSnapshot()
            mcuRepository.readDomain3System()
            delay(450L)
            logicRepository.refreshSnapshot()
        }

    }

    private fun silenceCompetingAndroidApps(sendPauseKey: Boolean) {
        val am = audioManager ?: return
        scope.launch(Dispatchers.IO) {
            try {
                if (sendPauseKey) {
                    val t = SystemClock.uptimeMillis()
                    am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
                    delay(40L)
                    am.dispatchMediaKeyEvent(KeyEvent(t, t + 40L, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
                }
                val listener = AudioManager.OnAudioFocusChangeListener { }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        .setOnAudioFocusChangeListener(listener)
                        .build()
                    am.requestAudioFocus(req)
                    delay(120L)
                    am.abandonAudioFocusRequest(req)
                } else {
                    @Suppress("DEPRECATION")
                    am.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
                    delay(120L)
                    @Suppress("DEPRECATION")
                    am.abandonAudioFocus(listener)
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun playPauseCurrent() {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.togglePlayPause()
            return
        }
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.playPause()
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(!_mediaState.value.radio.isPlaying)
            MediaSourceType.BLUETOOTH_MUSIC -> bluetoothRepository.playPause()
            MediaSourceType.PHONE_LINK,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.NONE,
            MediaSourceType.UNKNOWN -> bluetoothRepository.playPauseLegacy()
            else -> bluetoothRepository.playPauseLegacy()
        }
    }

    fun stopCurrent() {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.pause()
            return
        }
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.pause()
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(false)
            MediaSourceType.BLUETOOTH_MUSIC -> bluetoothRepository.stopPlayback()
            else -> bluetoothRepository.stopPlaybackLegacy()
        }
    }

    fun setUsbNavigationFolder(folderPath: String?) {
        usbMediaRepository.setNavigationFolder(folderPath)
    }

    fun clearUsbNavigationSession() {
        usbMediaRepository.clearNavigationSession()
    }

    fun nextCurrent() {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.next()
            return
        }
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.next()
            MediaSourceType.RADIO -> radioRepository.seekNext()
            MediaSourceType.BLUETOOTH_MUSIC -> bluetoothRepository.next()
            else -> bluetoothRepository.nextLegacy()
        }
    }

    fun prevCurrent() {
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.previous()
            return
        }
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> usbMediaRepository.prev()
            MediaSourceType.RADIO -> radioRepository.seekPrev()
            MediaSourceType.BLUETOOTH_MUSIC -> bluetoothRepository.previous()
            else -> bluetoothRepository.previousLegacy()
        }
    }

    private fun dispatchBluetoothCommandAfterLocalHandoff(command: () -> Unit) {
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                val local = usbLocalPlaybackController
                val localWasStopped = local?.state?.value?.ownsLogicSource == true
                if (localWasStopped) {
                    local.stopForSourceSwitchAndAwait()
                }
                if (localWasStopped || _mediaState.value.activeSource != MediaSourceType.BLUETOOTH_MUSIC) {
                    selectSourceNow(MediaSourceType.BLUETOOTH_MUSIC, triggerBtAcquire = false)
                }
                command()
            }
        }
    }

    fun btPlayPause() = dispatchBluetoothCommandAfterLocalHandoff {
        bluetoothRepository.playPause()
    }

    fun btStop() = dispatchBluetoothCommandAfterLocalHandoff {
        bluetoothRepository.stopPlayback()
    }

    fun btNext() = dispatchBluetoothCommandAfterLocalHandoff {
        bluetoothRepository.next()
    }

    fun btPrev() = dispatchBluetoothCommandAfterLocalHandoff {
        bluetoothRepository.previous()
    }

    private fun isPreservableMusicSource(source: MediaSourceType): Boolean = when (source) {
        MediaSourceType.RADIO,
        MediaSourceType.USB_MUSIC,
        MediaSourceType.BLUETOOTH_MUSIC,
        MediaSourceType.AUX,
        MediaSourceType.PHONE_LINK -> true
        else -> false
    }

    private fun logicIdForSource(source: MediaSourceType): Int? = when (source) {
        MediaSourceType.RADIO -> 0
        MediaSourceType.USB_MUSIC -> 1
        MediaSourceType.VIDEO -> 2
        MediaSourceType.BLUETOOTH_MUSIC -> 3
        MediaSourceType.AUX -> 11
        MediaSourceType.PHONE_LINK -> 12
        else -> null
    }

    private fun resolveActiveSource(
        logicSourceId: Int,
        thirdSourceId: Int,
        callPhase: BtCallPhase,
        usb: UsbMediaRepository.UsbState,
        bt: BluetoothRepository.BtState,
        rad: RadioState
    ): MediaSourceType {
        if (callPhase == BtCallPhase.OUTGOING_OR_ACTIVE || thirdSourceId == 13) {
            return MediaSourceType.BT_CALL
        }
        val mapped = MediaSourceType.fromLogicId(logicSourceId)
        if (mapped != MediaSourceType.NONE &&
            mapped != MediaSourceType.UNKNOWN &&
            !(mapped == MediaSourceType.THIRD_PARTY && !bt.audioManagerMusicActive && !bt.isPlaying)
        ) {
            return mapped
        }
        if (usb.isPlaying && usb.usbMounted) return MediaSourceType.USB_MUSIC
        if (rad.isPlaying) return MediaSourceType.RADIO
        if (bt.isPlaying && !bt.audioManagerMusicActive) return MediaSourceType.BLUETOOTH_MUSIC
        if (mapped == MediaSourceType.THIRD_PARTY && bt.audioManagerMusicActive) return MediaSourceType.THIRD_PARTY

        val sticky = (pausedMusicSource ?: lastStickyMusicSource)
            ?.takeIf { it != MediaSourceType.USB_MUSIC || usb.usbMounted }
        if (sticky != null) return sticky
        return mapped
    }

    fun stop() {
        usbLocalPlaybackController?.stopForSourceSwitch()
        optimisticTimeoutJob?.cancel()
        resumeRecoveryJob?.cancel()
        usbMediaRepository.stop()
        usbLocalLibraryRepository?.stop()
        bluetoothRepository.stop()
    }

    private data class AudioSourceSnapshot(
        val bluetooth: BluetoothRepository.BtState,
        val radio: RadioState,
        val optimisticSource: Pair<MediaSourceType, Long>?,
        val localPlayback: UsbLocalPlaybackState,
        val localLibrary: UsbLocalLibraryState
    )
    private data class Quad(val a: String, val b: String, val c: String, val d: Boolean)
}
