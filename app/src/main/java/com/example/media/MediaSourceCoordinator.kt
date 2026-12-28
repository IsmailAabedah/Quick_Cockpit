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
import kotlinx.coroutines.CancellationException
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
    private val sourceIntentCounter = MediaSourceIntentCounter()

    private var repositoriesStarted = false
    @Volatile private var stateAggregationJob: Job? = null
    @Volatile private var stateAggregationFailure: String? = null
    @Volatile private var lastAggregatedLogicSourceId: Int? = null
    @Volatile private var lastPublishedLogicSourceId: Int? = null

    @Volatile
    private var lastStickyMusicSource: MediaSourceType? = null
    @Volatile
    private var pausedMusicSource: MediaSourceType? = null
    @Volatile
    private var pausedWasPlaying: Boolean = false

    private val audioManager: AudioManager? by lazy {
        context?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    @Synchronized
    fun start() {
        if (stateAggregationJob?.isActive == true) return
        if (!repositoriesStarted) {
            usbMediaRepository.start()
            usbLocalLibraryRepository?.start()
            bluetoothRepository.start()
            radioRepository.start()
            repositoriesStarted = true
        }

        stateAggregationFailure = null
        stateAggregationJob = scope.launch(ioDispatcher) {
            try {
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
                    lastAggregatedLogicSourceId = logic.sourceId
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
                }.collect { next ->
                    _mediaState.value = next
                    lastPublishedLogicSourceId = next.rawLogicSourceId
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                stateAggregationFailure = "${failure.javaClass.name}: ${failure.message ?: "no message"}"
                throw failure
            }
        }
    }

    internal fun usesLogicRepository(repository: LogicRepository): Boolean =
        logicRepository === repository

    internal fun stateAggregationDiagnostics(): String {
        val job = stateAggregationJob
        val scopeJob = scope.coroutineContext[kotlinx.coroutines.Job]
        return "collectorActive=${job?.isActive}, collectorCompleted=${job?.isCompleted}, " +
            "collectorCancelled=${job?.isCancelled}, scopeActive=${scopeJob?.isActive}, " +
            "lastAggregatedLogicSource=${lastAggregatedLogicSourceId}, " +
            "lastPublishedLogicSource=${lastPublishedLogicSourceId}, " +
            "failure=${stateAggregationFailure ?: "none"}"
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
            if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) return@withLock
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
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) return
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

    private suspend fun setLogicSourceIdAndAwait(sourceId: Int): Boolean {
        if (logicRepository.querySourceIdSync() == sourceId) return true
        if (logicRepository.setSourceIdSync(sourceId)) return true
        repeat(3) { delay(100L); if (logicRepository.querySourceIdSync() == sourceId) return true }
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
        val leaving = _mediaState.value.activeSource != MediaSourceType.USB_MUSIC
        val selected = usbMediaRepository.selectTrackAndAwait(
            requestedTrack = track,
            onEnsureUsbSource = {
                if (!shouldContinue()) return@selectTrackAndAwait false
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
                if (!shouldContinue() || !setLogicSourceIdAndAwait(1)) return@selectTrackAndAwait false
                shouldContinue()
            },
            shouldContinue = shouldContinue
        )
        if (!selected || !shouldContinue()) return false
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
     * A USB row tap explicitly starts the local folder-scoped queue. Opening the page or tab
     * remains browse-only and never acquires factory or local playback ownership.
     */
    fun refreshUsbLibrary() {
        usbLocalLibraryRepository?.refresh()
    }

    /** Keep the browser's folder-session lifecycle routed through the source coordinator API. */
    fun setUsbNavigationFolder(folderPath: String?) {
        usbMediaRepository.setNavigationFolder(folderPath)
    }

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
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) {
            val tracks = usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
            if (sourceIntentCounter.isCurrent(intent) && tracks.isNotEmpty()) startLocalUsbQueue(tracks, 0, intent)
        }
    }

    fun playUsbFolder(folderPath: String) {
        val intent = sourceIntentCounter.beginIntent()
        val root = normalizeUsbTrackPath(folderPath)
        if (root.isBlank()) return
        scope.launch(ioDispatcher) {
            val tracks = usbLocalLibraryRepository?.refreshAndAwait()?.tracks.orEmpty()
            if (!sourceIntentCounter.isCurrent(intent)) return@launch
            val folderTracks = tracks.filter { track ->
                val parent = normalizeUsbTrackPath(resolveUsbTrackFolderPath(track))
                parent == root || parent.startsWith(root.trimEnd('/') + "/")
            }
            if (folderTracks.isNotEmpty()) startLocalUsbQueue(folderTracks, 0, intent)
        }
    }

    fun toggleUsbLocalPlayback() = usbLocalPlaybackController?.togglePlayPause() ?: Unit
    fun nextUsbLocalTrack() = usbLocalPlaybackController?.next() ?: Unit
    fun previousUsbLocalTrack() = usbLocalPlaybackController?.previous() ?: Unit

    private suspend fun startLocalUsbQueue(queue: List<UsbTrackItem>, selectedIndex: Int, intent: Long) {
        if (queue.isEmpty() || selectedIndex !in queue.indices || !sourceIntentCounter.isCurrent(intent)) return
        sourceTransitionGate.withLock {
            if (!sourceIntentCounter.isCurrent(intent)) return@withLock
            val local = usbLocalPlaybackController
            if (local == null) {
                queue.getOrNull(selectedIndex)?.let { selectFactoryUsbTrackNow(it, intent) }
                return@withLock
            }
            val logic = logicRepository.state.value
            if (logic.thirdSourceId == 13 || systemStateRepository.state.value.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE) return@withLock
            local.playQueueAndAwait(
                queue,
                selectedIndex,
                shouldContinue = { sourceIntentCounter.isCurrent(intent) }
            ) {
                if (!sourceIntentCounter.isCurrent(intent)) return@playQueueAndAwait false
                if (radioRepository.state.value.isPlaying && !radioRepository.togglePlayPauseAndAwait(false))
                    return@playQueueAndAwait false
                if (!pauseBluetoothForSourceHandoffIfControllable(
                        requireAuthoritativeStoppedForLocalUsb = true,
                        shouldContinue = { sourceIntentCounter.isCurrent(intent) }
                    )
                ) return@playQueueAndAwait false
                val current = _mediaState.value.activeSource
                if ((current == MediaSourceType.THIRD_PARTY || current == MediaSourceType.VIDEO ||
                    runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)) &&
                    !silenceCompetingAndroidApps(sendPauseKey = true)
                ) return@playQueueAndAwait false
                sourceIntentCounter.isCurrent(intent)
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
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.play()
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
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.pause()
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
        val intent = sourceIntentCounter.beginIntent()
        scope.launch(ioDispatcher) {
            sourceTransitionGate.withLock {
                if (!sourceIntentCounter.isCurrent(intent)) return@withLock
                val localWasStopped = usbLocalPlaybackController
                    ?.stopForSourceSwitchAndAwait(releaseLogicSource = true) == true
                if (!sourceIntentCounter.isCurrent(intent)) return@withLock
                // Preserve legacy OEM launch behavior when our local engine was not the owner.
                // Only change Logic source when this transaction actually handed off local audio.
                if (localWasStopped || targetSource == MediaSourceType.VIDEO) {
                    // Video previously selected its Logic source before opening the OEM screen.
                    // Retain that behavior while leaving other factory shortcuts unchanged.
                    if (!selectSourceNow(targetSource, triggerBtAcquire = false) { sourceIntentCounter.isCurrent(intent) }) return@withLock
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
            if (target == MediaSourceType.USB_MUSIC && local?.state?.value?.ownsLogicSource == true) return@withLock true
            if (target != MediaSourceType.USB_MUSIC && local?.state?.value?.ownsLogicSource == true) {
                local.stopForSourceSwitchAndAwait()
            }
            if (!sourceIntentCounter.isCurrent(intent)) return@withLock false
            selectSourceNow(target, triggerBtAcquire) { sourceIntentCounter.isCurrent(intent) }
        }

    private suspend fun selectSourceNow(
        target: MediaSourceType,
        triggerBtAcquire: Boolean,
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
            if ((previous == MediaSourceType.THIRD_PARTY || previous == MediaSourceType.VIDEO ||
                runCatching { audioManager?.isMusicActive == true }.getOrDefault(false)) &&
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
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.togglePlayPause()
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
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.pause()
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
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.next()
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
        if (usbLocalPlaybackController?.state?.value?.ownsLogicSource == true) {
            usbLocalPlaybackController.previous()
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
                    usbLocalPlaybackController?.state?.value?.ownsLogicSource == true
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
                if (systemStateRepository.state.value.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE) return@withLock
                val local = usbLocalPlaybackController
                if (local?.state?.value?.ownsLogicSource == true) local.stopForSourceSwitchAndAwait()
                if (!sourceIntentCounter.isCurrent(intent)) return@withLock
                if (!selectSourceNow(MediaSourceType.BLUETOOTH_MUSIC, triggerBtAcquire = true) {
                        sourceIntentCounter.isCurrent(intent)
                    }
                ) return@withLock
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
        val collector = stateAggregationJob
        collector?.cancel()
        collector?.join()
        if (stateAggregationJob === collector) stateAggregationJob = null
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

    private data class AudioSourceSnapshot(
        val bluetooth: BluetoothRepository.BtState,
        val radio: RadioState,
        val optimisticSource: Pair<MediaSourceType, Long>?,
        val localPlayback: UsbLocalPlaybackState,
        val localLibrary: UsbLocalLibraryState
    )
    private data class Quad(val a: String, val b: String, val c: String, val d: Boolean)
}
