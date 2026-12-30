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
    // Separate from UsbMediaRepository's short-lived factory navigation session. This selection
    // belongs to the launcher and must survive leaving the Media Hub composition.
    private val selectedUsbFolderPathState = MutableStateFlow<String?>(null)

    private val _optimisticSource = MutableStateFlow<Pair<MediaSourceType, Long>?>(null)
    private var optimisticTimeoutJob: Job? = null
    private var resumeRecoveryJob: Job? = null
    private var lastObservedLogicSourceId: Int? = null
    private val sourceIntentCounter = MediaSourceIntentCounter()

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
                    combine(localLibraryState, selectedUsbFolderPathState) { library, selectedFolderPath ->
                        UsbLibraryFolderSnapshot(library, selectedFolderPath)
                    }
                ) { bt, rad, opt, local, libraryAndFolder ->
                    AudioSourceSnapshot(
                        bt,
                        rad,
                        opt,
                        local,
                        libraryAndFolder.library,
                        libraryAndFolder.selectedFolderPath
                    )
                }
            ) { logic, mcuSrc, broker, usb, (bt, rad, opt, local, library, selectedFolderPath) ->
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
                    hasAudioFocus = if (local.ownsLogicSource) local.hasAudioFocus else logic.focusState > 0,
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
                    usbSelectedFolderPath = selectedFolderPath,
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
        val intent = sourceIntentCounter.beginIntent()
        resumeRecoveryJob?.cancel()
        resumeRecoveryJob = scope.launch(ioDispatcher) {
            refreshHardwareMediaSnapshots()
            if (!sourceIntentCounter.isCurrent(intent)) return@launch
            recoverSourceAndUsbPlaybackAfterResume(intent)
            delay(320L)
            if (!sourceIntentCounter.isCurrent(intent)) return@launch
            refreshHardwareMediaSnapshots()
            if (!sourceIntentCounter.isCurrent(intent)) return@launch
            recoverUsbPlaybackIfDropped(intent)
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

    private suspend fun recoverSourceAndUsbPlaybackAfterResume(intent: Long) {
        val shouldContinue = { sourceIntentCounter.isCurrent(intent) }
        sourceTransitionGate.withLock {
            if (!shouldContinue()) return@withLock
            if (shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(usbLocalPlaybackController?.hasLocalSourceReservation == true)) return@withLock
            val logicSource = logicRepository.querySourceIdSync() ?: return@withLock
            if (!shouldContinue()) return@withLock
            if (systemStateRepository.state.value.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE ||
                logicRepository.state.value.thirdSourceId == 13
            ) return@withLock

            val usb = usbMediaRepository.state.value
            val previous = pausedMusicSource ?: lastStickyMusicSource
            var factoryUsbSourceActivated = false
            if (previous != null && isLogicSourceEligibleForFactoryUsbRecovery(logicSource) &&
                (previous != MediaSourceType.USB_MUSIC || usb.usbMounted)
            ) {
                val ready = when (previous) {
                    MediaSourceType.BLUETOOTH_MUSIC ->
                        bluetoothRepository.acquireA2dpSourceAndAwait(shouldContinue = shouldContinue) == 3
                    else -> logicIdForSource(previous)?.let { setLogicSourceIdAndAwait(it) } ?: true
                }
                if (!ready || !shouldContinue()) return@withLock
                when (previous) {
                    MediaSourceType.RADIO -> {
                        radioRepository.refreshAfterSourceSwitch()
                        if (!shouldContinue()) return@withLock
                        if (pausedWasPlaying && !radioRepository.state.value.isPlaying &&
                            !radioRepository.togglePlayPauseAndAwait(true)
                        ) return@withLock
                    }
                    MediaSourceType.USB_MUSIC -> {
                        if (!usbMediaRepository.setMusicSourceAndAwait()) return@withLock
                        factoryUsbSourceActivated = true
                    }
                    else -> Unit
                }
            }
            if (!shouldContinue()) return@withLock
            recoverUsbPlaybackIfDroppedLocked(
                factoryUsbSourceAlreadySelected = factoryUsbSourceActivated,
                shouldContinue = shouldContinue
            )
        }
    }

    private suspend fun recoverUsbPlaybackIfDropped(intent: Long) {
        val shouldContinue = { sourceIntentCounter.isCurrent(intent) }
        sourceTransitionGate.withLock {
            if (!shouldContinue()) return@withLock
            recoverUsbPlaybackIfDroppedLocked(shouldContinue = shouldContinue)
        }
    }

    private suspend fun recoverUsbPlaybackIfDroppedLocked(
        factoryUsbSourceAlreadySelected: Boolean = false,
        shouldContinue: () -> Boolean = { true }
    ) {
        if (!shouldContinue()) return
        if (usbLocalPlaybackController?.hasLocalSourceReservation == true) return
        val sourceId = logicRepository.querySourceIdSync() ?: return
        if (!shouldContinue()) return
        if (systemStateRepository.state.value.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE ||
            logicRepository.state.value.thirdSourceId == 13
        ) return

        val usb = usbMediaRepository.state.value
        val bt = bluetoothRepository.state.value
        val radio = radioRepository.state.value
        val previous = pausedMusicSource ?: lastStickyMusicSource
        val shouldResume = ((previous == MediaSourceType.USB_MUSIC && pausedWasPlaying) ||
            usbMediaRepository.shouldAutoResumeOnReturn()) && !usbMediaRepository.userExplicitlyPaused
        val sourceIsIdle = sourceId in setOf(1, 4096, -1, 4099) &&
            !radio.isPlaying && !(sourceId == 3 || bt.isPlaying)

        if (shouldResume && usb.usbMounted && sourceIsIdle && !usb.isPlaying) {
            if (!shouldContinue()) return
            if (sourceId != 1 && !setLogicSourceIdAndAwait(1)) return
            if (!shouldContinue()) return
            if (!factoryUsbSourceAlreadySelected && !usbMediaRepository.setMusicSourceAndAwait()) return
            if (!shouldContinue()) return
            usbMediaRepository.playAndAwait()
        }
    }

    private suspend fun pauseBluetoothForSourceHandoffIfControllable(
        requireAuthoritativeStoppedForLocalUsb: Boolean = false,
        shouldContinue: () -> Boolean = { true }
    ): Boolean {
        if (!shouldContinue()) return false
        val sourceId = logicRepository.querySourceIdSync()
        val bluetoothSourceActive = sourceId == 3 || sourceId == 4099 ||
            _mediaState.value.activeSource == MediaSourceType.BLUETOOTH_MUSIC
        if (!bluetoothSourceActive) return true

        val state = bluetoothRepository.state.value
        if (!requireAuthoritativeStoppedForLocalUsb) {
            if (state.isPlaying && state.btControlProbeComplete && state.btControlAvailable) {
                return bluetoothRepository.sendMusicCommandAndAwait(
                    BluetoothMusicCommand.PAUSE,
                    shouldContinue = shouldContinue
                ) && shouldContinue()
            }
            // Normal source handoffs remain governed by Logic's acknowledged source transition.
            return true
        }

        // A previous authoritative PAUSED/STOPPED observation is sufficient only while fresh.
        if (bluetoothRepository.hasFreshAuthoritativeStoppedPlayback()) return true
        if (!state.btControlProbeComplete || !state.btControlAvailable) return false

        // A serial-write acknowledgement is not playback confirmation. Wait for a newer,
        // non-assumed MediaSession/vendor stopped observation before taking source 15.
        if (!bluetoothRepository.pauseAndAwaitAuthoritativeStopped(shouldContinue)) return false
        if (!shouldContinue()) return false
        return canHandOffBluetoothToLocalUsb(
            bluetoothSourceActive = true,
            authoritativeStopped = bluetoothRepository.hasFreshAuthoritativeStoppedPlayback()
        )
    }

    /**
     * General source selection preserves the established factory contract: the acknowledged
     * source ID is sufficient for ordinary routes. Source-scoped focus is required separately
     * by finishLocalUsbSourceHandoff before the source-15 lease is removed.
     */
    private suspend fun setLogicSourceIdAndAwait(sourceId: Int): Boolean {
        if (logicRepository.querySourceIdSync() == sourceId) return true
        if (logicRepository.setSourceIdSync(sourceId)) return true
        repeat(3) {
            delay(100L)
            if (logicRepository.querySourceIdSync() == sourceId) return true
        }
        return false
    }
    fun selectUsbTrack(track: UsbTrackItem) {
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) { selectUsbTrackWithIntent(track, intent) }
    }

    internal suspend fun selectUsbTrackAndAwait(track: UsbTrackItem): Boolean {
        val intent = sourceIntentCounter.beginIntent()
        return selectUsbTrackWithIntent(track, intent)
    }

    private suspend fun selectUsbTrackWithIntent(track: UsbTrackItem, intent: Long): Boolean =
        sourceTransitionGate.withLock {
            if (!sourceIntentCounter.isCurrent(intent)) false
            else selectFactoryUsbTrackNow(track, intent)
        }

    /** Caller already holds sourceTransitionGate. */
    private suspend fun selectFactoryUsbTrackNow(track: UsbTrackItem, intent: Long? = null): Boolean {
        val shouldContinue = { intent == null || sourceIntentCounter.isCurrent(intent) }
        val local = usbLocalPlaybackController
        val hasLocalLease = local?.hasLocalSourceReservation == true
        if (hasLocalLease) {
            if (isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = true) ||
                local?.stopForSourceSwitchAndAwait() != true
            ) return false
        }
        val leaving = _mediaState.value.activeSource != MediaSourceType.USB_MUSIC
        val selected = usbMediaRepository.selectTrackAndAwait(
            requestedTrack = track,
            onEnsureUsbSource = {
                if (!shouldContinue() ||
                    isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = hasLocalLease)
                ) return@selectTrackAndAwait false
                val leaving = _mediaState.value.activeSource != MediaSourceType.USB_MUSIC
                if (leaving && radioRepository.state.value.isPlaying &&
                    !radioRepository.togglePlayPauseAndAwait(false)
                ) return@selectTrackAndAwait false
                if (leaving && !pauseBluetoothForSourceHandoffIfControllable(
                        shouldContinue = shouldContinue
                    )
                ) return@selectTrackAndAwait false
                val current = _mediaState.value.activeSource
                if (((current == MediaSourceType.THIRD_PARTY || current == MediaSourceType.VIDEO) ||
                    runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)) &&
                    !silenceCompetingAndroidApps(sendPauseKey = true)
                ) return@selectTrackAndAwait false
                if (!shouldContinue() ||
                    isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = hasLocalLease) ||
                    !setLogicSourceIdAndAwait(1)
                ) return@selectTrackAndAwait false
                shouldContinue() &&
                    !isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = hasLocalLease)
            },
            shouldContinue = shouldContinue
        )
        if (hasLocalLease) {
            val completed = local?.let {
                finishLocalUsbSourceHandoff(it, MediaSourceType.USB_MUSIC, selected)
            } == true
            if (!selected || !completed) return false
        } else if (!selected || !shouldContinue()) {
            return false
        }
        lastStickyMusicSource = MediaSourceType.USB_MUSIC
        pausedMusicSource = MediaSourceType.USB_MUSIC
        pausedWasPlaying = true
        if (leaving) {
            val optimistic = MediaSourceType.USB_MUSIC to System.currentTimeMillis()
            _optimisticSource.value = optimistic
            optimisticTimeoutJob?.cancel()
            optimisticTimeoutJob = scope.launch(ioDispatcher) {
                delay(2_500L)
                if (_optimisticSource.value == optimistic) _optimisticSource.value = null
            }
        }
        return true
    }

    /**
     * Opening the USB page explicitly requests local playback. A live local owner is left
     * untouched; a suspended session resumes at its saved position; otherwise start the first
     * track of the selected folder or the full mounted library when no folder is selected.
     */
    fun openUsbPage(selectedFolderPath: String?) {
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) {
            val local = usbLocalPlaybackController ?: return@launch
            val initial = local.state.value
            val initialAction = resolveUsbPageOpenAction(
                ownsLocalSource = initial.ownsLogicSource,
                hasLocalSourceReservation = local.hasLocalSourceReservation,
                hasSuspendedSession = local.hasSuspendedSession,
                selectedFolderPath = selectedFolderPath
            )
            val scannedTracks = when (initialAction) {
                UsbPageOpenAction.PLAY_SELECTED_FOLDER,
                UsbPageOpenAction.PLAY_ALL_TRACKS ->
                    usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
                else -> null
            }
            if (!sourceIntentCounter.isCurrent(intent)) return@launch

            sourceTransitionGate.withLock {
                if (!sourceIntentCounter.isCurrent(intent)) return@withLock
                val snapshot = local.state.value
                when (resolveUsbPageOpenAction(
                    ownsLocalSource = snapshot.ownsLogicSource,
                    hasLocalSourceReservation = local.hasLocalSourceReservation,
                    hasSuspendedSession = local.hasSuspendedSession,
                    selectedFolderPath = selectedFolderPath
                )) {
                    UsbPageOpenAction.ALREADY_OWNED,
                    UsbPageOpenAction.RETAIN_EXISTING_LEASE -> Unit

                    UsbPageOpenAction.RESUME_SUSPENDED_SESSION -> {
                        startLocalUsbQueueLocked(
                            queue = snapshot.queue,
                            selectedIndex = snapshot.currentIndex,
                            intent = intent,
                            startPlayback = snapshot.wantsPlayback,
                            resumePositionMs = snapshot.positionMs
                        )
                    }

                    UsbPageOpenAction.PLAY_SELECTED_FOLDER,
                    UsbPageOpenAction.PLAY_ALL_TRACKS -> {
                        val tracks = scannedTracks
                            ?: usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
                        if (!sourceIntentCounter.isCurrent(intent)) return@withLock
                        val queue = resolveUsbPageOpenQueue(tracks, selectedFolderPath)
                        if (queue.isNotEmpty()) {
                            startLocalUsbQueueLocked(
                                queue = queue,
                                selectedIndex = 0,
                                intent = intent,
                                startPlayback = true,
                                resumePositionMs = 0L
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * The dashboard USB chip is an explicit Play/Resume request for the app-owned local player,
     * not a request to activate the OEM factory source-1 playlist. Reuse an existing session
     * (including a paused one) before choosing the first track of the selected folder/All tracks.
     */
    fun selectUsbFromDashboard() {
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) {
            val local = usbLocalPlaybackController ?: return@launch
            val needsLibrary = !local.hasLocalSourceReservation && !local.hasSuspendedSession
            val scannedTracks = if (needsLibrary) {
                usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
            } else {
                null
            }
            if (!sourceIntentCounter.isCurrent(intent)) return@launch

            sourceTransitionGate.withLock {
                if (!sourceIntentCounter.isCurrent(intent) ||
                    isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = true)
                ) return@withLock

                var snapshot = local.state.value
                if (local.hasLocalSourceReservation && snapshot.ownsLogicSource) {
                    // Idempotent: if already playing this does not restart the decoder; if paused
                    // it resumes the same MediaPlayer at its freshly captured position.
                    if (local.playAndAwait()) return@withLock
                    snapshot = local.state.value
                }

                if (!local.hasLocalSourceReservation && local.hasSuspendedSession &&
                    snapshot.queue.isNotEmpty() && snapshot.currentIndex in snapshot.queue.indices
                ) {
                    startLocalUsbQueueLocked(
                        queue = snapshot.queue,
                        selectedIndex = snapshot.currentIndex,
                        intent = intent,
                        startPlayback = true,
                        resumePositionMs = snapshot.positionMs
                    )
                    return@withLock
                }

                val tracks = scannedTracks
                    ?: usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
                if (!sourceIntentCounter.isCurrent(intent)) return@withLock
                val queueScope = resolveUsbQueueScope(tracks, selectedUsbFolderPathState.value)
                if (queueScope.selectedFolderPath != selectedUsbFolderPathState.value) {
                    setUsbNavigationFolder(queueScope.selectedFolderPath)
                }
                if (queueScope.tracks.isEmpty()) return@withLock

                val canResumeCurrentTrack = snapshot.currentTrack != null &&
                    snapshot.queue.isNotEmpty() &&
                    snapshot.currentIndex in snapshot.queue.indices &&
                    (local.hasLocalSourceReservation || local.hasSuspendedSession)
                startLocalUsbQueueLocked(
                    queue = if (canResumeCurrentTrack) snapshot.queue else queueScope.tracks,
                    selectedIndex = if (canResumeCurrentTrack) snapshot.currentIndex else 0,
                    intent = intent,
                    startPlayback = true,
                    resumePositionMs = if (canResumeCurrentTrack) snapshot.positionMs else 0L,
                    requireExistingOwner = local.hasLocalSourceReservation
                )
            }
        }
    }

    fun refreshUsbLibrary() {
        usbLocalLibraryRepository?.refresh()
    }

    /**
     * Persist the browser's selected folder at application scope for dashboard transport too.
     * The factory repository keeps a separate short-lived session used only while browsing its
     * own playlist; disposing that browser must not erase this launcher-owned choice.
     */
    fun setUsbNavigationFolder(folderPath: String?) {
        val normalized = folderPath?.let(::normalizeUsbTrackPath)?.takeIf { it.isNotBlank() }
        selectedUsbFolderPathState.value = normalized
        usbMediaRepository.setNavigationFolder(normalized)
    }

    /** Cancel only the OEM browser's transient track-selection session; keep the folder choice. */
    fun clearUsbNavigationSession() {
        usbMediaRepository.clearNavigationSession()
    }

    fun cycleUsbQueueMode() {
        usbLocalPlaybackController?.cycleQueueMode()
    }

    fun seekUsbPlayback(positionMs: Long) {
        usbLocalPlaybackController?.seekTo(positionMs)
    }

    fun selectUsbTrack(track: UsbTrackItem, visibleQueue: List<UsbTrackItem>) {
        val intent = sourceIntentCounter.beginIntent()
        val index = visibleQueue.indexOfFirst {
            normalizeUsbTrackPath(it.path) == normalizeUsbTrackPath(track.path)
        }
        if (index >= 0) scope.launch(ioDispatcher) { startLocalUsbQueue(visibleQueue, index, intent) }
    }

    fun playAllUsbTracks() {
        // "All tracks" is an explicit change of the shared queue scope, not only a one-shot
        // queue override. Dashboard Next/Previous must follow this same choice.
        setUsbNavigationFolder(null)
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) {
            val tracks = usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
            if (sourceIntentCounter.isCurrent(intent) && tracks.isNotEmpty()) startLocalUsbQueue(tracks, 0, intent)
        }
    }

    fun playUsbFolder(folderPath: String) {
        val root = normalizeUsbTrackPath(folderPath)
        if (root.isBlank()) return
        setUsbNavigationFolder(root)
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) {
            val tracks = usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
            if (!sourceIntentCounter.isCurrent(intent)) return@launch
            val queueScope = resolveUsbQueueScope(tracks, root)
            if (queueScope.selectedFolderPath != root) {
                setUsbNavigationFolder(queueScope.selectedFolderPath)
            }
            if (queueScope.tracks.isNotEmpty()) {
                startLocalUsbQueue(queueScope.tracks, 0, intent)
            }
        }
    }

    fun toggleUsbLocalPlayback() = usbLocalPlaybackController?.togglePlayPause() ?: Unit
    fun nextUsbLocalTrack() = stepUsbLocalQueue(forward = true)
    fun previousUsbLocalTrack() = stepUsbLocalQueue(forward = false)

    /**
     * Dashboard and Media Hub use one current-library queue resolver. A selected folder scopes
     * both directions; with All tracks selected, the exact same operation uses the full index.
     */
    private fun stepUsbLocalQueue(forward: Boolean) {
        // Observe, but do not replace, the current source intent. This lets a NEXT/PREV press
        // made during Dashboard USB acquisition run after that acquisition completes, while a
        // genuinely newer source selection still invalidates this transport operation.
        val intent = sourceIntentCounter.currentIntent()
        scope.launch(ioDispatcher) {
            val local = usbLocalPlaybackController ?: return@launch
            val library = localLibraryState.value
            val tracks = if (library.isReady && !library.isScanning) {
                library.tracks
            } else {
                usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
            }
            if (!sourceIntentCounter.isCurrent(intent)) return@launch

            sourceTransitionGate.withLock {
                if (!sourceIntentCounter.isCurrent(intent) ||
                    !local.hasLocalSourceReservation ||
                    !local.state.value.ownsLogicSource ||
                    isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = true)
                ) return@withLock

                val snapshot = local.state.value
                val selectedFolder = selectedUsbFolderPathState.value
                val queueScope = resolveUsbQueueScope(tracks, selectedFolder)
                if (queueScope.selectedFolderPath != selectedFolder) {
                    // A USB replacement can invalidate a prior folder; normalize the app-wide
                    // selection to All tracks so the Dashboard and Media Hub stay in agreement.
                    setUsbNavigationFolder(queueScope.selectedFolderPath)
                }
                val queue = queueScope.tracks
                if (queue.isEmpty()) return@withLock

                val currentPath = snapshot.currentTrack?.path?.let(::normalizeUsbTrackPath).orEmpty()
                val currentIndex = if (currentPath.isBlank()) -1 else {
                    queue.indexOfFirst { normalizeUsbTrackPath(it.path) == currentPath }
                }.let { if (it < 0) -1 else it }
                val delta = if (forward) 1 else -1
                val randomCandidate = if (snapshot.queueMode == UsbLocalQueueMode.SHUFFLE && queue.size > 1) {
                    if (currentIndex < 0) {
                        kotlin.random.Random.nextInt(queue.size)
                    } else {
                        kotlin.random.Random.nextInt(queue.size - 1)
                    }
                } else {
                    0
                }
                val targetIndex = resolveUsbQueueStepIndex(
                    queueSize = queue.size,
                    currentIndex = currentIndex,
                    mode = snapshot.queueMode,
                    delta = delta,
                    randomCandidate = randomCandidate
                ) ?: return@withLock

                local.playQueueAndAwait(
                    requestedQueue = queue,
                    requestedIndex = targetIndex,
                    startPlayback = true,
                    requireExistingOwner = true,
                    shouldContinue = {
                        sourceIntentCounter.isCurrent(intent) &&
                            local.hasLocalSourceReservation &&
                            logicRepository.querySourceIdSync() == 15 &&
                            !isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = true)
                    }
                )
            }
        }
    }

    private suspend fun startLocalUsbQueue(
        queue: List<UsbTrackItem>,
        selectedIndex: Int,
        intent: Long,
        startPlayback: Boolean = true,
        resumePositionMs: Long = 0L
    ) {
        if (queue.isEmpty() || selectedIndex !in queue.indices || !sourceIntentCounter.isCurrent(intent)) return
        sourceTransitionGate.withLock {
            startLocalUsbQueueLocked(
                queue = queue,
                selectedIndex = selectedIndex,
                intent = intent,
                startPlayback = startPlayback,
                resumePositionMs = resumePositionMs
            )
        }
    }

    private suspend fun startLocalUsbQueueLocked(
        queue: List<UsbTrackItem>,
        selectedIndex: Int,
        intent: Long,
        startPlayback: Boolean,
        resumePositionMs: Long,
        requireExistingOwner: Boolean = false
    ) {
        if (queue.isEmpty() || selectedIndex !in queue.indices || !sourceIntentCounter.isCurrent(intent)) return
        val local = usbLocalPlaybackController
        if (local == null) {
            queue.getOrNull(selectedIndex)?.let { selectFactoryUsbTrackNow(it, intent) }
            return
        }
        var bluetoothUsbBridgeConfirmed = false
        local.playQueueAndAwait(
            requestedQueue = queue,
            requestedIndex = selectedIndex,
            startPlayback = startPlayback,
            requireExistingOwner = requireExistingOwner,
            shouldContinue = { sourceIntentCounter.isCurrent(intent) },
            resumePositionMs = resumePositionMs,
            allowBluetoothUsbBridge = { bluetoothUsbBridgeConfirmed }
        ) {
            val preparation = prepareLocalUsbTakeover(intent)
            bluetoothUsbBridgeConfirmed = preparation.bluetoothUsbBridgeConfirmed
            preparation.errorCode
        }
    }

    /**
     * First try the authoritative Bluetooth STOPPED read-back. If the OEM does not publish a
     * post-PAUSE observation, move Logic to the already-supported factory USB source (1), verify
     * that source owns focus, and prove its player stopped before taking local source 15.
     * This is a real source handoff, not an assumed Bluetooth state or a generic media-key guess.
     */
    private suspend fun prepareLocalUsbTakeover(intent: Long): LocalUsbTakeoverPreparation {
        val shouldContinue = { sourceIntentCounter.isCurrent(intent) }
        if (!shouldContinue()) return LocalUsbTakeoverPreparation("request_superseded")
        if (isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = true)) {
            return LocalUsbTakeoverPreparation("playback_blocked_by_call_or_reverse")
        }
        if (radioRepository.state.value.isPlaying &&
            !radioRepository.togglePlayPauseAndAwait(false)
        ) {
            return LocalUsbTakeoverPreparation("radio_pause_unconfirmed")
        }

        var bluetoothUsbBridgeConfirmed = false
        if (!pauseBluetoothForSourceHandoffIfControllable(
                requireAuthoritativeStoppedForLocalUsb = true,
                shouldContinue = shouldContinue
            )
        ) {
            val confirmedPriorBluetoothSourceId = logicRepository.querySourceIdSync()
                ?.takeIf { it == 3 || it == 4099 }
                ?: return LocalUsbTakeoverPreparation("bluetooth_handoff_unconfirmed")
            if (!shouldContinue() || !setLogicSourceIdAndAwait(1)) {
                return LocalUsbTakeoverPreparation("bluetooth_handoff_unconfirmed")
            }
            var bridgeSourceSelected = false
            for (attempt in 0 until 8) {
                if (!shouldContinue()) return LocalUsbTakeoverPreparation("request_superseded")
                val currentSource = logicRepository.querySourceIdSync()
                val usbHasFocus = logicRepository.queryHasFocusByIdSync(1)
                val bluetoothHasFocus =
                    logicRepository.queryHasFocusByIdSync(confirmedPriorBluetoothSourceId)
                if (currentSource == 1 && usbHasFocus == true && bluetoothHasFocus == false) {
                    bridgeSourceSelected = true
                    break
                }
                delay(100L)
            }
            if (!bridgeSourceSelected) {
                return LocalUsbTakeoverPreparation("bluetooth_handoff_unconfirmed")
            }
            if (!usbMediaRepository.pauseAndConfirmForLocalPlayback(
                    stableForMs = 350L,
                    minimumObservationMs = 350L,
                    timeoutMs = 1_800L,
                    reissuePauseOnRestart = true,
                    shouldContinue = shouldContinue
                )
            ) {
                return LocalUsbTakeoverPreparation("factory_player_not_safely_paused")
            }
            val bridgeConfirmed = isConfirmedBluetoothUsbBridge(
                currentSourceId = logicRepository.querySourceIdSync(),
                bluetoothSourceHasFocus = logicRepository.queryHasFocusByIdSync(confirmedPriorBluetoothSourceId),
                usbSourceHasFocus = logicRepository.queryHasFocusByIdSync(1),
                factoryPlaybackStopped = usbMediaRepository.isFactoryPlaybackStoppedForLocal()
            )
            if (!bridgeConfirmed) {
                return LocalUsbTakeoverPreparation("bluetooth_handoff_unconfirmed")
            }
            bluetoothUsbBridgeConfirmed = true
        }

        val current = _mediaState.value.activeSource
        if (!bluetoothUsbBridgeConfirmed &&
            (current == MediaSourceType.THIRD_PARTY || current == MediaSourceType.VIDEO ||
                runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)) &&
            !silenceCompetingAndroidApps(sendPauseKey = true)
        ) {
            return LocalUsbTakeoverPreparation("competing_audio_focus_unavailable")
        }
        return LocalUsbTakeoverPreparation(
            errorCode = null,
            bluetoothUsbBridgeConfirmed = bluetoothUsbBridgeConfirmed
        )
    }

    /** Resume only a retained USB queue; new page entries use openUsbPage(). */
    fun resumeUsbLocalPlayback() {
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                val local = usbLocalPlaybackController ?: return@withLock
                if (!sourceIntentCounter.isCurrent(intent) || !local.hasSuspendedSession) return@withLock
                val snapshot = local.state.value
                startLocalUsbQueueLocked(
                    queue = snapshot.queue,
                    selectedIndex = snapshot.currentIndex,
                    intent = intent,
                    startPlayback = snapshot.wantsPlayback,
                    resumePositionMs = snapshot.positionMs
                )
            }
        }
    }

    fun onLogicMediaButton(event: LogicRepository.LogicMediaButtonEvent) {
        val radioRouteConfirmed = when (event.keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT,
            KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
            KeyEvent.KEYCODE_MEDIA_REWIND -> shouldUseRadioPresetsForSteeringNow()
            else -> false
        }
        when (resolveLogicMediaButtonAction(event.keyCode, radioRouteConfirmed)) {
            LogicMediaButtonAction.NEXT -> stepFromSteeringWheel(
                forward = true,
                radioRouteConfirmed = radioRouteConfirmed
            )
            LogicMediaButtonAction.PREVIOUS -> stepFromSteeringWheel(
                forward = false,
                radioRouteConfirmed = radioRouteConfirmed
            )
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
        val local = usbLocalPlaybackController
        if (shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(local?.hasLocalSourceReservation == true)) {
            local?.let { if (it.state.value.ownsLogicSource) it.togglePlayPause() }
            return
        }
        when (resolveExplicitPlaybackSource()) {
            MediaSourceType.USB_MUSIC -> dispatchFactoryUsbCommand { usbMediaRepository.playPauseAndAwait() }
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(!radioRepository.state.value.isPlaying)
            MediaSourceType.BLUETOOTH_MUSIC -> btPlayPause()
            MediaSourceType.PHONE_LINK,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.VIDEO -> bluetoothRepository.dispatchNonBluetoothMediaButton(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            // Do not issue a generic media key during calls, AUX, voice or an unresolved idle route.
            else -> Unit
        }
    }

    private fun playCurrent() {
        val local = usbLocalPlaybackController
        if (shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(local?.hasLocalSourceReservation == true)) {
            local?.let { if (it.state.value.ownsLogicSource) it.play() }
            return
        }
        when (resolveExplicitPlaybackSource()) {
            MediaSourceType.USB_MUSIC -> dispatchFactoryUsbCommand { usbMediaRepository.playAndAwait() }
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(true)
            MediaSourceType.BLUETOOTH_MUSIC -> dispatchBluetoothCommandAfterLocalHandoff {
                bluetoothRepository.sendMusicCommandAndAwait(BluetoothMusicCommand.PLAY)
            }
            MediaSourceType.PHONE_LINK,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.VIDEO -> bluetoothRepository.dispatchNonBluetoothMediaButton(KeyEvent.KEYCODE_MEDIA_PLAY)
            else -> Unit
        }
    }

    private fun pauseCurrent() {
        val local = usbLocalPlaybackController
        if (shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(local?.hasLocalSourceReservation == true)) {
            local?.let { if (it.state.value.ownsLogicSource) it.pause() }
            return
        }
        when (resolveExplicitPlaybackSource()) {
            MediaSourceType.USB_MUSIC -> dispatchFactoryUsbCommand { usbMediaRepository.pauseByUserAndAwait() }
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(false)
            MediaSourceType.BLUETOOTH_MUSIC -> dispatchBluetoothCommandAfterLocalHandoff {
                bluetoothRepository.sendMusicCommandAndAwait(BluetoothMusicCommand.PAUSE)
            }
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
    /**
     * Resolve Radio ownership once for this callback so the 89/90 compatibility mapping and
     * the subsequent station command use the same source decision.
     */
    private fun shouldUseRadioPresetsForSteeringNow(): Boolean {
        val local = usbLocalPlaybackController
        if (shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(local?.hasLocalSourceReservation == true)) {
            return false
        }
        val logic = logicRepository.state.value
        val optimistic = _optimisticSource.value
        val callActive = logic.thirdSourceId == 13 ||
            systemStateRepository.state.value.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE
        return RadioPresetNavigationPolicy.shouldUseRadioPresetsForSteering(
            logicSourceId = logic.sourceId,
            previousLogicSourceId = lastObservedLogicSourceId,
            resolvedSource = _mediaState.value.activeSource,
            radioIsActive = radioRepository.state.value.isActive,
            optimisticSource = optimistic?.first,
            optimisticSourceAtMs = optimistic?.second,
            nowMs = System.currentTimeMillis(),
            callActive = callActive
        )
    }

    private fun stepFromSteeringWheel(
        forward: Boolean,
        radioRouteConfirmed: Boolean? = null
    ) {
        val local = usbLocalPlaybackController
        if (shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(local?.hasLocalSourceReservation == true)) {
            if (local?.state?.value?.ownsLogicSource == true) {
                stepUsbLocalQueue(forward)
            }
            return
        }
        val useRadioPresets = radioRouteConfirmed ?: shouldUseRadioPresetsForSteeringNow()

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


    private fun isVehiclePlaybackInterlocked(
        failClosedOnUnknownReverse: Boolean = false
    ): Boolean {
        val callActive = systemStateRepository.state.value.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE ||
            logicRepository.state.value.thirdSourceId == 13
        val reverse = logicRepository.queryInReverseSync()
        return callActive || reverse == true || (failClosedOnUnknownReverse && reverse == null)
    }

    /**
     * Finalize a local USB handoff only after a concrete destination owns Logic focus. If the
     * source is still 15, restore the prior local session; if a different source has won but
     * cannot yet prove focus, keep source 15 paused and let its monitor reconcile later.
     */
    private suspend fun finishLocalUsbSourceHandoff(
        local: UsbLocalPlaybackController,
        target: MediaSourceType,
        selectionSucceeded: Boolean
    ): Boolean {
        val destinationId = logicIdForSource(target) ?: run {
            local.resumeAfterFailedSourceHandoff()
            return false
        }
        if (isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = true)) {
            // The transition was pre-empted by a call/reverse state. Keep the local lease and
            // resume intent; do not finalize or abandon the queue while vehicle priority is active.
            local.resumeAfterFailedSourceHandoff()
            return false
        }
        val current = logicRepository.querySourceIdSync()
        if (current == 15) {
            local.resumeAfterFailedSourceHandoff()
            return false
        }

        val destinationFocus = logicRepository.queryHasFocusByIdSync(destinationId)
        if (current == destinationId &&
            isConfirmedLogicHandoffDestination(destinationId, destinationFocus)
        ) {
            val cleanupSucceeded = local.completeSourceHandoffAfterDestinationSelected(destinationId)
            return selectionSucceeded && cleanupSucceeded
        }

        // A concrete source may have changed before its focus callback was delivered. Stop the
        // local player now; its monitor removes source 15 only after the destination is confirmed.
        local.completeSourceHandoffAfterDestinationSelected(destinationId)
        return false
    }

    /**
     * Open an OEM media screen only after the local USB engine has stopped and the requested
     * destination has already taken Logic focus. Never release an active source-15 entry first.
     */
    fun runFactoryMediaAppAfterUsbHandoff(
        targetSource: MediaSourceType,
        launchFactoryApp: () -> Unit
    ) {
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                if (!sourceIntentCounter.isCurrent(intent)) return@withLock
                val local = usbLocalPlaybackController
                val hasLocalLease = local?.hasLocalSourceReservation == true
                if (isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = hasLocalLease)) return@withLock
                if (hasLocalLease && logicIdForSource(targetSource) == null) return@withLock

                val localWasStopped = if (hasLocalLease) {
                    local?.stopForSourceSwitchAndAwait() == true
                } else false
                if (hasLocalLease && !localWasStopped) return@withLock
                if (!sourceIntentCounter.isCurrent(intent)) {
                    if (localWasStopped) local?.resumeAfterFailedSourceHandoff()
                    return@withLock
                }

                if (localWasStopped || targetSource == MediaSourceType.VIDEO) {
                    val selected = selectSourceNow(targetSource, triggerBtAcquire = false) {
                        sourceIntentCounter.isCurrent(intent) &&
                            !isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = hasLocalLease)
                    }
                    if (localWasStopped) {
                        val completed = local?.let {
                            finishLocalUsbSourceHandoff(it, targetSource, selected)
                        } == true
                        if (!completed) return@withLock
                    } else if (!selected) {
                        return@withLock
                    }
                    if (!selected) return@withLock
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

    fun selectSource(target: MediaSourceType, triggerBtAcquire: Boolean = true) {
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) { selectSourceWithIntent(target, triggerBtAcquire, intent) }
    }

    internal suspend fun selectSourceAndAwait(target: MediaSourceType, triggerBtAcquire: Boolean = true): Boolean {
        val intent = sourceIntentCounter.beginIntent()
        return selectSourceWithIntent(target, triggerBtAcquire, intent)
    }

    private suspend fun selectSourceWithIntent(target: MediaSourceType, triggerBtAcquire: Boolean, intent: Long): Boolean =
        sourceTransitionGate.withLock {
            if (!sourceIntentCounter.isCurrent(intent)) return@withLock false
            val local = usbLocalPlaybackController
            if (target == MediaSourceType.USB_MUSIC && local != null &&
                local.hasLocalSourceReservation && local.state.value.ownsLogicSource
            ) return@withLock true
            if (target == MediaSourceType.USB_MUSIC && local != null && local.hasSuspendedSession) {
                val snapshot = local.state.value
                startLocalUsbQueueLocked(
                    queue = snapshot.queue,
                    selectedIndex = snapshot.currentIndex,
                    intent = intent,
                    startPlayback = snapshot.wantsPlayback,
                    resumePositionMs = snapshot.positionMs
                )
                return@withLock local.state.value.ownsLogicSource
            }
            val hasLocalLease = target != MediaSourceType.USB_MUSIC &&
                local?.hasLocalSourceReservation == true
            if (isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = hasLocalLease ||
                    (target == MediaSourceType.USB_MUSIC && local?.hasLocalSourceReservation == true))
            ) return@withLock false
            if (target == MediaSourceType.USB_MUSIC &&
                shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(local?.hasLocalSourceReservation == true)
            ) {
                // A retained lease may have no live MediaPlayer after an eject/error. Do not
                // fall through to factory USB autoplay; the dedicated factory-app/track paths
                // perform an explicit target-first handoff when that is what the user requested.
                return@withLock local?.state?.value?.ownsLogicSource == true
            }

            if (hasLocalLease) {
                if (isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = true) ||
                    logicIdForSource(target) == null
                ) return@withLock false
                if (local?.stopForSourceSwitchAndAwait() != true) return@withLock false
            }

            if (!sourceIntentCounter.isCurrent(intent)) {
                if (hasLocalLease) local?.resumeAfterFailedSourceHandoff()
                return@withLock false
            }

            val selected = selectSourceNow(
                target = target,
                triggerBtAcquire = triggerBtAcquire,
                ensureBluetoothPlayback = target == MediaSourceType.BLUETOOTH_MUSIC
            ) {
                sourceIntentCounter.isCurrent(intent) &&
                    !isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = hasLocalLease)
            }
            if (hasLocalLease) {
                val completed = local?.let {
                    finishLocalUsbSourceHandoff(it, target, selected)
                } == true
                return@withLock selected && completed
            }
            selected
        }

    private suspend fun selectSourceNow(
        target: MediaSourceType,
        triggerBtAcquire: Boolean,
        ensureBluetoothPlayback: Boolean = false,
        shouldContinue: () -> Boolean = { true }
    ): Boolean {
        if (!shouldContinue()) return false
        val previous = _mediaState.value.activeSource
        if (target != MediaSourceType.USB_MUSIC) usbMediaRepository.clearNavigationSession()
        _optimisticSource.value = target to System.currentTimeMillis()
        optimisticTimeoutJob?.cancel()
        optimisticTimeoutJob = scope.launch(ioDispatcher) { delay(2_500L); _optimisticSource.value = null }
        suspend fun abortTransition(): Boolean { _optimisticSource.value = null; return false }
        if (target != MediaSourceType.USB_MUSIC &&
            (previous == MediaSourceType.USB_MUSIC || usbMediaRepository.state.value.isPlaying) &&
            !usbMediaRepository.pauseAndAwait()) return abortTransition()
        if (!shouldContinue()) return abortTransition()
        if (target != MediaSourceType.RADIO &&
            (previous == MediaSourceType.RADIO || radioRepository.state.value.isPlaying) &&
            !radioRepository.togglePlayPauseAndAwait(false)) return abortTransition()
        if (!shouldContinue()) return abortTransition()
        if (target != MediaSourceType.BLUETOOTH_MUSIC &&
            previous == MediaSourceType.BLUETOOTH_MUSIC &&
            !pauseBluetoothForSourceHandoffIfControllable(shouldContinue = shouldContinue)
        ) return abortTransition()
        if (target == MediaSourceType.RADIO || target == MediaSourceType.USB_MUSIC ||
            target == MediaSourceType.BLUETOOTH_MUSIC || target == MediaSourceType.AUX
        ) {
            // AudioManager.isMusicActive is global and also reports the Bluetooth stream itself.
            // Do not classify the destination Bluetooth route as a competing third-party player.
            val liveLogicSourceId = if (target == MediaSourceType.BLUETOOTH_MUSIC) {
                logicRepository.querySourceIdSync()
            } else {
                null
            }
            val bluetoothTargetAlreadySelected =
                BluetoothTransportSourcePolicy.isBluetoothTargetAlreadySelected(
                    target = target,
                    previous = previous,
                    logicSourceId = liveLogicSourceId
                )
            val competingAudioActive = !bluetoothTargetAlreadySelected &&
                runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)
            if (BluetoothTransportSourcePolicy.requiresCompetingAppSilence(
                    target = target,
                    previous = previous,
                    bluetoothTargetAlreadySelected = bluetoothTargetAlreadySelected,
                    audioManagerMusicActive = competingAudioActive
                ) &&
                !silenceCompetingAndroidApps(sendPauseKey = target != MediaSourceType.BLUETOOTH_MUSIC)
            ) return abortTransition()
        }
        if (!shouldContinue()) return abortTransition()
        when (target) {
            MediaSourceType.RADIO -> {
                if (!setLogicSourceIdAndAwait(0)) return abortTransition()
                radioRepository.refreshAfterSourceSwitch()
                if (!radioRepository.togglePlayPauseAndAwait(true)) return abortTransition()
            }
            MediaSourceType.USB_MUSIC -> {
                if (!setLogicSourceIdAndAwait(1)) return abortTransition()
                if (!usbMediaRepository.setMusicSourceAndAwait()) return abortTransition()
                if (!usbMediaRepository.playAndAwait()) return abortTransition()
            }
            MediaSourceType.BLUETOOTH_MUSIC -> {
                if (triggerBtAcquire && bluetoothRepository.acquireA2dpSourceAndAwait(
                        retryFailedAttempt = true,
                        shouldContinue = shouldContinue
                    ) != 3
                ) return abortTransition()
                if (!shouldContinue()) return abortTransition()
                if (ensureBluetoothPlayback) {
                    // PLAY is idempotent; unlike TOGGLE_PLAY_PAUSE it cannot pause a song that
                    // is already playing. Wait for the one-time serial-port readiness probe.
                    bluetoothRepository.playAfterSourceSelection(
                        shouldContinue = shouldContinue
                    )
                }
            }
            MediaSourceType.AUX -> if (!setLogicSourceIdAndAwait(11)) return abortTransition()
            MediaSourceType.PHONE_LINK -> if (!setLogicSourceIdAndAwait(12)) return abortTransition()
            MediaSourceType.VIDEO -> if (!setLogicSourceIdAndAwait(2)) return abortTransition()
            else -> Unit
        }
        if (!shouldContinue()) return abortTransition()
        if (isPreservableMusicSource(target)) { lastStickyMusicSource = target; pausedMusicSource = target }
        scope.launch(ioDispatcher) {
            delay(250L)
            logicRepository.refreshSnapshot()
            mcuRepository.readDomain3System()
            delay(450L)
            logicRepository.refreshSnapshot()
        }
        return true
    }
    private suspend fun silenceCompetingAndroidApps(sendPauseKey: Boolean): Boolean {
        val manager = audioManager ?: return false
        return withContext(Dispatchers.IO) {
            try {
                if (sendPauseKey) {
                    val t = SystemClock.uptimeMillis()
                    manager.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
                    delay(40L)
                    manager.dispatchMediaKeyEvent(KeyEvent(t, t + 40L, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE, 0))
                }
                val listener = AudioManager.OnAudioFocusChangeListener { }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setOnAudioFocusChangeListener(listener).build()
                    val granted = manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    if (granted) try { delay(120L) } finally { manager.abandonAudioFocusRequest(request) }
                    granted
                } else {
                    @Suppress("DEPRECATION")
                    val granted = manager.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) ==
                        AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    if (granted) try { delay(120L) } finally {
                        @Suppress("DEPRECATION")
                        manager.abandonAudioFocus(listener)
                    }
                    granted
                }
            } catch (_: Throwable) { false }
        }
    }
    fun playPauseCurrent() {
        val local = usbLocalPlaybackController
        if (shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(local?.hasLocalSourceReservation == true)) {
            local?.let { if (it.state.value.ownsLogicSource) it.togglePlayPause() }
            return
        }
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> dispatchFactoryUsbCommand { usbMediaRepository.playPauseAndAwait() }
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(!_mediaState.value.radio.isPlaying)
            MediaSourceType.BLUETOOTH_MUSIC -> btPlayPause()
            MediaSourceType.PHONE_LINK,
            MediaSourceType.THIRD_PARTY,
            MediaSourceType.NONE,
            MediaSourceType.UNKNOWN -> bluetoothRepository.playPauseLegacy()
            else -> bluetoothRepository.playPauseLegacy()
        }
    }

    fun stopCurrent() {
        val local = usbLocalPlaybackController
        if (shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(local?.hasLocalSourceReservation == true)) {
            local?.let { if (it.state.value.ownsLogicSource) it.pause() }
            return
        }
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> dispatchFactoryUsbCommand { usbMediaRepository.pauseByUserAndAwait() }
            MediaSourceType.RADIO -> radioRepository.togglePlayPause(false)
            MediaSourceType.BLUETOOTH_MUSIC -> btStop()
            else -> bluetoothRepository.stopPlaybackLegacy()
        }
    }

    fun nextCurrent() {
        val local = usbLocalPlaybackController
        if (shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(local?.hasLocalSourceReservation == true)) {
            if (local?.state?.value?.ownsLogicSource == true) stepUsbLocalQueue(forward = true)
            return
        }
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> dispatchFactoryUsbCommand { usbMediaRepository.nextAndAwait() }
            MediaSourceType.RADIO -> radioRepository.seekNext()
            MediaSourceType.BLUETOOTH_MUSIC -> btNext()
            else -> bluetoothRepository.nextLegacy()
        }
    }

    fun prevCurrent() {
        val local = usbLocalPlaybackController
        if (shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(local?.hasLocalSourceReservation == true)) {
            if (local?.state?.value?.ownsLogicSource == true) stepUsbLocalQueue(forward = false)
            return
        }
        when (_mediaState.value.activeSource) {
            MediaSourceType.USB_MUSIC -> dispatchFactoryUsbCommand { usbMediaRepository.previousAndAwait() }
            MediaSourceType.RADIO -> radioRepository.seekPrev()
            MediaSourceType.BLUETOOTH_MUSIC -> btPrev()
            else -> bluetoothRepository.previousLegacy()
        }
    }


    private fun dispatchFactoryUsbCommand(command: suspend () -> Boolean) {
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                if (!sourceIntentCounter.isCurrent(intent) ||
                    logicRepository.querySourceIdSync() != 1 ||
                    usbLocalPlaybackController?.hasLocalSourceReservation == true
                ) return@withLock
                command()
            }
        }
    }

    private fun dispatchBluetoothCommandAfterLocalHandoff(command: suspend () -> Boolean) {
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                if (!sourceIntentCounter.isCurrent(intent)) return@withLock
                val local = usbLocalPlaybackController
                val hasLocalLease = local?.hasLocalSourceReservation == true
                if (isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = hasLocalLease)) return@withLock
                if (hasLocalLease && local?.stopForSourceSwitchAndAwait() != true) return@withLock
                if (!sourceIntentCounter.isCurrent(intent)) {
                    if (hasLocalLease) local?.resumeAfterFailedSourceHandoff()
                    return@withLock
                }

                // A normal transport tap is not a request to re-select Bluetooth. When
                // Logic already confirms source 3, repeating the source-selection preamble can
                // steal and immediately abandon audio focus from the very Bluetooth player we
                // are trying to control. The repository still verifies source 3 before writing.
                val canDispatchOnCurrentBluetoothSource =
                    BluetoothTransportSourcePolicy.canDispatchDirectly(
                        logicSourceId = logicRepository.querySourceIdSync(),
                        hasLocalUsbLease = hasLocalLease
                    )
                val selected = if (canDispatchOnCurrentBluetoothSource) {
                    true
                } else {
                    selectSourceNow(MediaSourceType.BLUETOOTH_MUSIC, triggerBtAcquire = true) {
                        sourceIntentCounter.isCurrent(intent) &&
                            !isVehiclePlaybackInterlocked(failClosedOnUnknownReverse = hasLocalLease)
                    }
                }
                if (hasLocalLease) {
                    val completed = local?.let {
                        finishLocalUsbSourceHandoff(it, MediaSourceType.BLUETOOTH_MUSIC, selected)
                    } == true
                    if (!selected || !completed) return@withLock
                } else if (!selected) {
                    return@withLock
                }

                if (!sourceIntentCounter.isCurrent(intent)) return@withLock
                command()
            }
        }
    }

    fun btPlayPause() = dispatchBluetoothCommandAfterLocalHandoff {
        bluetoothRepository.sendMusicCommandAndAwait(BluetoothMusicCommand.TOGGLE_PLAY_PAUSE)
    }
    fun btStop() = dispatchBluetoothCommandAfterLocalHandoff {
        bluetoothRepository.sendMusicCommandAndAwait(BluetoothMusicCommand.STOP)
    }
    fun btNext() = dispatchBluetoothCommandAfterLocalHandoff {
        bluetoothRepository.sendMusicCommandAndAwait(BluetoothMusicCommand.NEXT)
    }
    fun btPrev() = dispatchBluetoothCommandAfterLocalHandoff {
        bluetoothRepository.sendMusicCommandAndAwait(BluetoothMusicCommand.PREVIOUS)
    }
    fun btMute() = dispatchBluetoothCommandAfterLocalHandoff {
        val command = if (bluetoothRepository.state.value.btMutedAssumed == true) BluetoothMusicCommand.UNMUTE else BluetoothMusicCommand.MUTE
        bluetoothRepository.sendMusicCommandAndAwait(command)
    }
    fun sendBtMusicCommand(command: BluetoothMusicCommand) =
        dispatchBluetoothCommandAfterLocalHandoff { bluetoothRepository.sendMusicCommandAndAwait(command) }
    fun testBtControlRoute(keyCode: Int) {
        val command = when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_NEXT, 87 -> BluetoothMusicCommand.NEXT
            KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88 -> BluetoothMusicCommand.PREVIOUS
            KeyEvent.KEYCODE_MEDIA_STOP, 86 -> BluetoothMusicCommand.STOP
            else -> BluetoothMusicCommand.TOGGLE_PLAY_PAUSE
        }
        sendBtMusicCommand(command)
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
        scope.launch(ioDispatcher) { stopAndAwait() }
    }

    suspend fun stopAndAwait() {
        sourceIntentCounter.beginIntent()
        optimisticTimeoutJob?.cancel()
        resumeRecoveryJob?.cancel()
        resumeRecoveryJob?.join()
        sourceTransitionGate.withLock {
            usbLocalPlaybackController?.stopForSourceSwitchAndAwait(releaseLogicSource = true)
            usbMediaRepository.stopAndAwait()
            usbLocalLibraryRepository?.stop()
            bluetoothRepository.stop()
        }
    }

    private data class LocalUsbTakeoverPreparation(
        val errorCode: String?,
        val bluetoothUsbBridgeConfirmed: Boolean = false
    )

    private data class UsbLibraryFolderSnapshot(
        val library: UsbLocalLibraryState,
        val selectedFolderPath: String?
    )

    private data class AudioSourceSnapshot(
        val bluetooth: BluetoothRepository.BtState,
        val radio: RadioState,
        val optimisticSource: Pair<MediaSourceType, Long>?,
        val localPlayback: UsbLocalPlaybackState,
        val localLibrary: UsbLocalLibraryState,
        val selectedUsbFolderPath: String?
    )
    private data class Quad(val a: String, val b: String, val c: String, val d: Boolean)
}
