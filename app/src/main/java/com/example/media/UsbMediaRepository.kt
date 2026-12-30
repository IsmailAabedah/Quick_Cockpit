package com.example.media

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import android.os.Environment
import android.os.storage.StorageManager
import androidx.core.content.ContextCompat
import com.example.model.AdapterHealth
import com.example.model.CapabilityConfidence
import com.example.model.UsbTrackItem
import com.example.vehicle.DiagnosticCenter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * USB music AIDL + content://com.zhonghong.media library repository.
 * Re-queries isPlaying() after state callbacks and clears stale metadata on unmount/detach.
 */
class UsbMediaRepository(
    private val context: Context,
    private val diagnostics: DiagnosticCenter,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val usbMountRoots: List<String> = USB_MOUNT_ROOTS
) {
    companion object {
        const val SERVICE_PKG = "com.zhonghong.yzmusic"
        const val SERVICE_CLS = "com.zhonghong.music.model.service.UsbMusicService"
        const val IFACE = "com.zhonghong.mediaaidl.usbmusic.IUsbMusicAidlInterface"
        const val LISTENER_DESC = USB_MUSIC_LISTENER_DESCRIPTOR

        const val TX_REGISTER = 1
        const val TX_UNREGISTER = 2
        const val TX_IS_PLAYING = 3
        const val TX_GET_TITLE = 4
        const val TX_GET_ALBUM = 5
        const val TX_GET_ARTIST = 6
        const val TX_SET_MUSIC_SOURCE = 7
        const val TX_NEXT = 8
        const val TX_PREV = 9
        const val TX_PLAY_PAUSE = 10
        const val TX_PLAY = 11
        const val TX_PAUSE = 12
        private val USB_MOUNT_ROOTS = listOf("/storage/udisk2", "/storage/udisk1")
        private const val TRACK_CHANGE_TIMEOUT_MS = 2_000L
        private const val TRACK_CHANGE_POLL_MS = 80L
    }

    data class UsbState(
        val serviceBound: Boolean = false,
        val usbMounted: Boolean = false,
        val mountPaths: List<String> = emptyList(),
        val activeQueueMountPath: String? = null,
        val isPlaying: Boolean = false,
        val title: String = "",
        val artist: String = "",
        val album: String = "",
        val tracks: List<UsbTrackItem> = emptyList()
    )

    private val _state = MutableStateFlow(UsbState())
    val state: StateFlow<UsbState> = _state.asStateFlow()

    @Volatile
    private var binder: IBinder? = null

    @Volatile
    private var listenerRegistered = false

    @Volatile
    var userExplicitlyPaused: Boolean = false
        private set

    @Volatile
    private var lastConfirmedPlayingAtMs: Long = 0L

    @Volatile
    private var lastServicePausedAtMs: Long = 0L

    private var trackSeekJob: Job? = null
    private val commandMutex = Mutex()
    @Volatile private var serviceBindRequested = false
    private val callbackStateLock = Any()
    private var serviceCallbackRevision = 0L
    @Volatile private var navigationFolderPath: String? = null
    @Volatile private var navigationSessionRevision: Long = 0L
    @Volatile private var mountedStorageUuids: Map<String, String> = emptyMap()

    private val listener = object : Binder() {
        init {
            attachInterface(null, LISTENER_DESC)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            return when (code) {
                1 -> { // onId3(title, album, artist)
                    data.enforceInterface(LISTENER_DESC)
                    val metadata = decodeUsbMusicId3Callback(
                        titleFromParcel = data.readString(),
                        albumFromParcel = data.readString(),
                        artistFromParcel = data.readString()
                    )
                    reply?.writeNoException()
                    synchronized(callbackStateLock) {
                        serviceCallbackRevision += 1L
                        val current = _state.value
                        val updated = current.copy(
                            title = metadata.title,
                            artist = metadata.artist,
                            album = metadata.album
                        )
                        _state.value = updated.copy(
                            activeQueueMountPath = resolveUsbActiveMountPath(
                                updated.mountPaths,
                                updated.tracks,
                                UsbPlaybackMetadata(updated.title, updated.artist, updated.album),
                                mountedStorageUuids
                            )
                        )
                    }
                    true
                }
                2 -> { // onPlayState(playing)
                    data.enforceInterface(LISTENER_DESC)
                    val playing = data.readInt() != 0
                    reply?.writeNoException()
                    synchronized(callbackStateLock) {
                        serviceCallbackRevision += 1L
                        val current = _state.value
                        // Keep the factory's observed playback state truthful even after an
                        // explicit user Pause. The pause override controls resume policy/timestamps,
                        // not whether we report the service's current isPlaying observation.
                        if (playing && !userExplicitlyPaused) {
                            lastConfirmedPlayingAtMs = System.currentTimeMillis()
                            lastServicePausedAtMs = 0L
                        } else if (!playing && current.isPlaying) {
                            lastServicePausedAtMs = System.currentTimeMillis()
                        }
                        _state.value = current.copy(isPlaying = playing)
                    }
                    // Re-query isPlaying() to avoid flicker during track changes
                    scope.launch(ioDispatcher) {
                        delay(150L)
                        commandMutex.withLock { binder?.takeIf { it.isBinderAlive }?.let(::queryCurrentSnapshotLocked) }
                    }
                    true
                }
                else -> super.onTransact(code, data, reply, flags)
            }
        }
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                UsbManager.ACTION_USB_DEVICE_DETACHED,
                Intent.ACTION_MEDIA_UNMOUNTED,
                Intent.ACTION_MEDIA_EJECT -> {
                    clearStaleMetadata()
                    refreshMountAndLibrary()
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                Intent.ACTION_MEDIA_MOUNTED -> {
                    scope.launch(ioDispatcher) {
                        delay(400L)
                        commandMutex.withLock {
                            refreshMountAndLibraryLocked()
                            binder?.takeIf { it.isBinderAlive }?.let(::queryCurrentSnapshotLocked)
                        }
                    }
                }
            }
        }
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            binder = service ?: return
            synchronized(callbackStateLock) {
                _state.value = _state.value.copy(serviceBound = true)
            }
            scope.launch(ioDispatcher) {
                commandMutex.withLock {
                    if (binder !== service || !service.isBinderAlive) return@withLock
                    registerListener(service)
                    queryCurrentSnapshotLocked(service)
                    refreshMountAndLibraryLocked()
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binder = null
            listenerRegistered = false
            synchronized(callbackStateLock) {
                serviceCallbackRevision += 1L
                _state.value = _state.value.copy(serviceBound = false)
            }
        }
    }

    fun start() {
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }
        try {
            ContextCompat.registerReceiver(context, usbReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
            ContextCompat.registerReceiver(
                context,
                usbReceiver,
                IntentFilter().apply {
                    addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                    addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
                },
                ContextCompat.RECEIVER_EXPORTED
            )
        } catch (_: Throwable) {
        }

        try {
            val ok = context.bindService(
                Intent().setComponent(ComponentName(SERVICE_PKG, SERVICE_CLS)),
                connection,
                Context.BIND_AUTO_CREATE
            )
            serviceBindRequested = ok
            diagnostics.updateAdapter(
                id = "usb_music",
                name = "USB Music Service",
                activeRoute = SERVICE_CLS,
                confidence = CapabilityConfidence.FIELD_CONFIRMED,
                health = if (ok) AdapterHealth.ACTIVE else AdapterHealth.UNAVAILABLE,
                lastError = if (ok) null else "bindService returned false"
            )
        } catch (t: Throwable) {
            diagnostics.updateAdapter(
                id = "usb_music",
                name = "USB Music Service",
                activeRoute = SERVICE_CLS,
                confidence = CapabilityConfidence.FIELD_CONFIRMED,
                health = AdapterHealth.UNAVAILABLE,
                lastError = t.message
            )
        }

        refreshMountAndLibrary()
    }

    /**
     * Wait until both the OEM USB Binder and a readable mounted USB root are ready.
     * The local library scans independently of the factory AIDL, so rows can appear before
     * onServiceConnected() has supplied the factory Binder.
     */
    suspend fun awaitLocalPlaybackReady(timeoutMs: Long = 4_000L): Boolean {
        val startedAtNanos = System.nanoTime()
        val timeoutNanos = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeoutMs.coerceAtLeast(0L))
        var nextRefreshAtNanos = 0L
        while (System.nanoTime() - startedAtNanos < timeoutNanos) {
            val snapshot = _state.value
            val service = binder?.takeIf { it.isBinderAlive }
            val hasMountedRoot = snapshot.mountPaths.any { path ->
                val root = File(path)
                root.isDirectory && root.canRead()
            }
            if (snapshot.serviceBound && service != null && hasMountedRoot) return true
            val nowNanos = System.nanoTime()
            if (!hasMountedRoot && nowNanos >= nextRefreshAtNanos) {
                refreshMountAndLibrary()
                nextRefreshAtNanos = nowNanos + 500_000_000L
            }
            delay(100L)
        }
        val snapshot = _state.value
        val serviceAlive = binder?.isBinderAlive == true
        diagnostics.log(
            "UsbMediaRepository",
            "WARN",
            "Local USB readiness timed out: serviceBound=${snapshot.serviceBound}, binderAlive=$serviceAlive, mountCount=${snapshot.mountPaths.size}"
        )
        return false
    }

    fun stop() {
        scope.launch(ioDispatcher) { stopAndAwait() }
    }

    /** Wait for a pending factory track operation and unregister the listener before unbinding. */
    suspend fun stopAndAwait() {
        trackSeekJob?.cancel()
        trackSeekJob?.join()
        try { context.unregisterReceiver(usbReceiver) } catch (_: Throwable) { }
        commandMutex.withLock {
            val service = binder?.takeIf { it.isBinderAlive }
            if (service != null && listenerRegistered) unregisterListener(service)
            if (serviceBindRequested) {
                try { context.unbindService(connection) } catch (_: Throwable) { }
            }
            serviceBindRequested = false
            binder = null
            listenerRegistered = false
            synchronized(callbackStateLock) {
                serviceCallbackRevision += 1L
                _state.value = _state.value.copy(serviceBound = false, isPlaying = false)
            }
        }
    }

    fun clearStaleMetadata() {
        userExplicitlyPaused = false
        trackSeekJob?.cancel()
        navigationFolderPath = null
        lastConfirmedPlayingAtMs = 0L
        lastServicePausedAtMs = 0L
        synchronized(callbackStateLock) {
            serviceCallbackRevision += 1L
            _state.value = _state.value.copy(
                isPlaying = false,
                title = "",
                artist = "",
                album = "",
                activeQueueMountPath = null
            )
        }
    }

    fun shouldAutoResumeOnReturn(
        recentPlayWindowMs: Long = 120_000L,
        transitionDropWindowMs: Long = 4_000L
    ): Boolean {
        if (userExplicitlyPaused) return false
        if (_state.value.isPlaying) return true
        val now = System.currentTimeMillis()
        val playedRecently = lastConfirmedPlayingAtMs > 0L && (now - lastConfirmedPlayingAtMs) <= recentPlayWindowMs
        if (!playedRecently) return false
        val stoppedAt = lastServicePausedAtMs
        return stoppedAt == 0L || (now - stoppedAt) <= transitionDropWindowMs
    }

    fun playPause() {
        userExplicitlyPaused = _state.value.isPlaying
        sendSimpleCommand(TX_PLAY_PAUSE)
    }

    fun play() {
        userExplicitlyPaused = false
        lastConfirmedPlayingAtMs = System.currentTimeMillis()
        sendSimpleCommand(TX_PLAY)
    }

    fun pause() {
        userExplicitlyPaused = true
        lastConfirmedPlayingAtMs = 0L
        lastServicePausedAtMs = 0L
        sendSimpleCommand(TX_PAUSE)
    }

    /** Clears the insertion-time pause intent for an explicit factory-player shortcut. */
    fun markUserRequestedFactoryPlayback() {
        userExplicitlyPaused = false
        lastServicePausedAtMs = 0L
    }

    fun setNavigationFolder(folderPath: String?) {
        val nextPath = folderPath?.trim()?.replace('\\', '/')?.trimEnd('/')?.takeIf { it.isNotBlank() }
        if (navigationFolderPath != nextPath) {
            trackSeekJob?.cancel()
            navigationSessionRevision += 1L
        }
        navigationFolderPath = nextPath
    }

    /** Cancel a pending list selection when the USB browser/source session ends. */
    fun clearNavigationSession() {
        navigationFolderPath = null
        navigationSessionRevision += 1L
        trackSeekJob?.cancel()
    }
    fun next() = navigate(forward = true)
    fun prev() = navigate(forward = false)

    private fun navigate(forward: Boolean) {
        userExplicitlyPaused = false
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                val b = binder?.takeIf { it.isBinderAlive } ?: run {
                    diagnostics.log("UsbMediaRepository", "WARN", "USB navigation skipped: service unavailable")
                    return@withLock
                }
                // The caller already selected USB when needed. Folder selection filters UI rows only.
                sendCommandAndRefreshLocked(b, if (forward) TX_NEXT else TX_PREV)
            }
        }
    }

    fun setMusicSource() = sendSimpleCommand(TX_SET_MUSIC_SOURCE)
    suspend fun setMusicSourceAndAwait(): Boolean = sendSimpleCommandAndAwait(TX_SET_MUSIC_SOURCE)
    /** Explicit source selection starts factory USB only after fresh stable PLAY readback. */
    suspend fun playAndAwait(): Boolean = commandMutex.withLock {
        val service = binder?.takeIf { it.isBinderAlive } ?: return@withLock false
        val oldUserPause = userExplicitlyPaused
        val oldPlayAt = lastConfirmedPlayingAtMs
        val oldPauseAt = lastServicePausedAtMs
        if (!transactSimpleSync(service, TX_PLAY)) return@withLock false
        val confirmed = awaitFactoryPlaybackStateLocked(service, true, stableForMs = 120L, timeoutMs = 1_800L)
        if (confirmed) {
            userExplicitlyPaused = false
            lastConfirmedPlayingAtMs = System.currentTimeMillis()
            lastServicePausedAtMs = 0L
        } else {
            userExplicitlyPaused = oldUserPause
            lastConfirmedPlayingAtMs = oldPlayAt
            lastServicePausedAtMs = oldPauseAt
        }
        confirmed
    }

    /** Source-transition pause preserves explicit user intent and resume timestamps. */
    suspend fun pauseAndAwait(): Boolean = commandMutex.withLock {
        val service = binder?.takeIf { it.isBinderAlive } ?: return@withLock false
        val oldUserPause = userExplicitlyPaused
        val oldPlayAt = lastConfirmedPlayingAtMs
        val oldPauseAt = lastServicePausedAtMs
        if (!transactSimpleSync(service, TX_PAUSE)) return@withLock false
        val confirmed = awaitFactoryPlaybackStateLocked(
            service, false, stableForMs = 300L, timeoutMs = 1_800L,
            reissueCommand = TX_PAUSE, reissueIntervalMs = 300L
        )
        userExplicitlyPaused = oldUserPause
        lastConfirmedPlayingAtMs = oldPlayAt
        lastServicePausedAtMs = oldPauseAt
        confirmed
    }

    /** Explicit user Pause is persisted only after the OEM player confirms that it has stopped. */
    suspend fun pauseByUserAndAwait(): Boolean = commandMutex.withLock {
        val service = binder?.takeIf { it.isBinderAlive } ?: return@withLock false
        val oldUserPause = userExplicitlyPaused
        val oldPlayAt = lastConfirmedPlayingAtMs
        val oldPauseAt = lastServicePausedAtMs
        if (!transactSimpleSync(service, TX_PAUSE)) return@withLock false
        val confirmed = awaitFactoryPlaybackStateLocked(service, false, stableForMs = 200L, timeoutMs = 1_500L)
        if (confirmed) {
            userExplicitlyPaused = true
            lastConfirmedPlayingAtMs = 0L
            lastServicePausedAtMs = System.currentTimeMillis()
        } else {
            userExplicitlyPaused = oldUserPause
            lastConfirmedPlayingAtMs = oldPlayAt
            lastServicePausedAtMs = oldPauseAt
        }
        confirmed
    }

    suspend fun playPauseAndAwait(): Boolean = commandMutex.withLock {
        val service = binder?.takeIf { it.isBinderAlive } ?: return@withLock false
        val playing = transactBoolean(service, TX_IS_PLAYING) ?: return@withLock false
        val targetPlaying = !playing
        if (!transactSimpleSync(service, if (targetPlaying) TX_PLAY else TX_PAUSE)) return@withLock false
        val confirmed = awaitFactoryPlaybackStateLocked(service, targetPlaying, stableForMs = 150L, timeoutMs = 1_500L)
        if (confirmed) {
            userExplicitlyPaused = !targetPlaying
            if (targetPlaying) {
                lastConfirmedPlayingAtMs = System.currentTimeMillis()
                lastServicePausedAtMs = 0L
            } else {
                lastConfirmedPlayingAtMs = 0L
                lastServicePausedAtMs = System.currentTimeMillis()
            }
        }
        confirmed
    }

    suspend fun nextAndAwait(): Boolean = navigateAndAwait(TX_NEXT)
    suspend fun previousAndAwait(): Boolean = navigateAndAwait(TX_PREV)

    private suspend fun navigateAndAwait(command: Int): Boolean = commandMutex.withLock {
        val service = binder?.takeIf { it.isBinderAlive } ?: return@withLock false
        if (!transactSimpleSync(service, command)) return@withLock false
        delay(150L)
        queryCurrentSnapshotLocked(service)
        true
    }

    fun selectTrack(requestedTrack: UsbTrackItem, onEnsureUsbSource: () -> Unit = {}) {
        trackSeekJob?.cancel()
        val navigationRevision = navigationSessionRevision
        trackSeekJob = scope.launch(ioDispatcher) {
            commandMutex.withLock {
                selectTrackLocked(
                    requestedTrack,
                    { onEnsureUsbSource(); true },
                    shouldContinue = { navigationRevision == navigationSessionRevision }
                )
            }
        }
    }

    suspend fun selectTrackAndAwait(
        requestedTrack: UsbTrackItem,
        onEnsureUsbSource: suspend () -> Boolean = { true },
        shouldContinue: () -> Boolean = { true }
    ): Boolean {
        trackSeekJob?.cancel()
        val navigationRevision = navigationSessionRevision
        return commandMutex.withLock {
            selectTrackLocked(requestedTrack, onEnsureUsbSource) {
                navigationRevision == navigationSessionRevision && shouldContinue()
            }
        }
    }
    private suspend fun selectTrackLocked(
        requestedTrack: UsbTrackItem,
        onEnsureUsbSource: suspend () -> Boolean,
        shouldContinue: () -> Boolean
    ): Boolean {
        val service = binder?.takeIf { it.isBinderAlive } ?: run {
            diagnostics.log("UsbMediaRepository", "WARN", "Track selection skipped: service unavailable")
            return false
        }
        if (!shouldContinue()) return false
        refreshMountAndLibraryLocked()
        queryCurrentSnapshotLocked(service)
        if (!shouldContinue() || binder !== service || !service.isBinderAlive) return false

        val snapshot = _state.value
        val activeMount = snapshot.activeQueueMountPath ?: run {
            diagnostics.log("UsbMediaRepository", "WARN", "Track selection rejected: active factory USB disk is unresolved")
            return false
        }
        val expectedUuid = mountedStorageUuids[normalizeUsbTrackPath(activeMount)]
        val queue = buildUsbFactoryPlaylist(snapshot.tracks, activeMount, expectedUuid)
        if (queue.isEmpty()) {
            diagnostics.log("UsbMediaRepository", "WARN", "Track selection rejected: active factory disk playlist is empty")
            return false
        }
        val targetIndex = resolveUsbTrackIdentityIndex(queue, requestedTrack) ?: run {
            diagnostics.log("UsbMediaRepository", "WARN", "Track selection rejected: tapped file is not on the active factory disk")
            return false
        }
        val targetTrack = queue[targetIndex]
        val targetMatch = resolveUsbPlaybackTrackIndex(
            queue,
            UsbPlaybackMetadata(targetTrack.title.ifBlank { targetTrack.name }, targetTrack.artist, targetTrack.album)
        )
        if (targetMatch !is UsbTrackResolution.Match || targetMatch.index != targetIndex) {
            diagnostics.log("UsbMediaRepository", "WARN", "Track selection rejected: target metadata is not unique on the active factory disk")
            return false
        }
        val plan = resolveUsbTrackSelectionPlan(
            orderedTracks = queue,
            currentMetadata = UsbPlaybackMetadata(snapshot.title, snapshot.artist, snapshot.album),
            targetIndex = targetIndex,
            playMode = UsbFactoryPlayMode.UNKNOWN
        )

        return when (plan) {
            UsbTrackSelectionPlan.AlreadyCurrent -> {
                if (!shouldContinue() || !onEnsureUsbSource() || !shouldContinue()) {
                    diagnostics.log("UsbMediaRepository", "WARN", "Track selection cancelled before source activation")
                    return false
                }
                if (!transactSimpleSync(service, TX_SET_MUSIC_SOURCE)) return false
                delay(120L)
                if (!shouldContinue() || binder !== service || !service.isBinderAlive) return false
                queryCurrentSnapshotLocked(service)
                if (!isRequestedTrackPlaying(queue, targetIndex, _state.value)) {
                    diagnostics.log("UsbMediaRepository", "WARN", "Current USB file could not be re-confirmed after source activation")
                    return false
                }
                if (!ensurePlaybackLocked(service, shouldContinue)) return false
                diagnostics.log("UsbMediaRepository", "INFO", "The requested USB file is already current and was confirmed")
                true
            }

            is UsbTrackSelectionPlan.Navigate -> {
                if (!shouldContinue() || !onEnsureUsbSource() || !shouldContinue()) {
                    diagnostics.log("UsbMediaRepository", "WARN", "Track selection cancelled before source activation")
                    return false
                }
                if (!transactSimpleSync(service, TX_SET_MUSIC_SOURCE)) return false
                delay(120L)
                if (!shouldContinue() || binder !== service || !service.isBinderAlive) return false
                queryCurrentSnapshotLocked(service)
                val activatedIndex = when (
                    val current = resolveUsbPlaybackTrackIndex(
                        queue,
                        UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album)
                    )
                ) {
                    is UsbTrackResolution.Match -> current.index
                    UsbTrackResolution.NotFound, UsbTrackResolution.Ambiguous -> -1
                }
                if (activatedIndex != plan.startIndex) {
                    diagnostics.log("UsbMediaRepository", "WARN", "Track selection aborted: current factory track changed during source activation")
                    return false
                }
                for (step in 1..plan.steps) {
                    if (!shouldContinue() || binder !== service || !service.isBinderAlive) return false
                    val expectedIndex = (plan.startIndex + if (plan.forward) step else -step + queue.size) % queue.size
                    val before = playbackMetadataKey(
                        UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album)
                    )
                    val tx = if (plan.forward) TX_NEXT else TX_PREV
                    if (!transactSimpleSync(service, tx)) return false
                    val observed = awaitTrackChangeLocked(service, before) ?: run {
                        diagnostics.log("UsbMediaRepository", "WARN", "Track selection stopped: factory did not confirm the next track")
                        return false
                    }
                    if (!shouldContinue()) return false
                    val observedIndex = when (
                        val current = resolveUsbPlaybackTrackIndex(
                            queue,
                            UsbPlaybackMetadata(observed.title, observed.artist, observed.album)
                        )
                    ) {
                        is UsbTrackResolution.Match -> current.index
                        UsbTrackResolution.NotFound, UsbTrackResolution.Ambiguous -> -1
                    }
                    if (observedIndex != expectedIndex) {
                        diagnostics.log("UsbMediaRepository", "WARN", "Track selection stopped: factory traversal differs from the verified ordered queue")
                        return false
                    }
                }
                if (!shouldContinue() || !isRequestedTrackPlaying(queue, targetIndex, _state.value)) {
                    diagnostics.log("UsbMediaRepository", "WARN", "Requested USB item was not confirmed after ordered traversal")
                    return false
                }
                if (!ensurePlaybackLocked(service, shouldContinue)) return false
                diagnostics.log("UsbMediaRepository", "INFO", "Requested USB library item confirmed by ordered factory traversal")
                true
            }

            UsbTrackSelectionPlan.CurrentTrackUnresolved -> {
                diagnostics.log("UsbMediaRepository", "WARN", "Track selection rejected: current factory track is missing or ambiguous")
                false
            }

            UsbTrackSelectionPlan.PlayModeUnavailable -> {
                diagnostics.log("UsbMediaRepository", "WARN", "Track selection rejected safely: factory play mode is not externally observable; NEXT/PREV traversal may be random")
                false
            }
        }
    }

    private fun isRequestedTrackPlaying(tracks: List<UsbTrackItem>, targetIndex: Int, playback: UsbState): Boolean =
        when (val m = resolveUsbPlaybackTrackIndex(tracks, UsbPlaybackMetadata(playback.title, playback.artist, playback.album))) {
            is UsbTrackResolution.Match -> m.index == targetIndex
            UsbTrackResolution.NotFound, UsbTrackResolution.Ambiguous -> false
        }

    private suspend fun ensurePlaybackLocked(
        service: IBinder,
        shouldContinue: () -> Boolean
    ): Boolean {
        if (!shouldContinue() || binder !== service || !service.isBinderAlive) return false
        val observedPlaying = transactBoolean(service, TX_IS_PLAYING) ?: return false
        val confirmed = if (observedPlaying) {
            queryCurrentSnapshotLocked(service)
            true
        } else {
            if (!transactSimpleSync(service, TX_PLAY)) return false
            awaitFactoryPlaybackStateLocked(
                service,
                wantPlaying = true,
                stableForMs = 120L,
                timeoutMs = 1_800L,
                shouldContinue = shouldContinue
            )
        }
        if (!confirmed || !shouldContinue()) return false
        userExplicitlyPaused = false
        lastConfirmedPlayingAtMs = System.currentTimeMillis()
        lastServicePausedAtMs = 0L
        queryCurrentSnapshotLocked(service)
        return true
    }
    private suspend fun sendCommandAndRefreshLocked(b: IBinder, tx: Int) {
        // Capture before the command: factory metadata may change immediately after transact().
        val previousKey = if (tx == TX_NEXT || tx == TX_PREV) {
            playbackMetadataKey(UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album))
        } else ""
        if (!transactSimpleSync(b, tx)) return
        if (tx == TX_NEXT || tx == TX_PREV) {
            if (awaitTrackChangeLocked(b, previousKey) == null) {
                diagnostics.log("UsbMediaRepository", "WARN", "USB transport command sent but the player did not confirm a track change")
            }
        } else {
            delay(150L)
            queryCurrentSnapshotLocked(b)
        }
    }
    private suspend fun awaitTrackChangeLocked(b: IBinder, previousKey: String): UsbState? {
        val deadline = System.currentTimeMillis() + TRACK_CHANGE_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            delay(TRACK_CHANGE_POLL_MS)
            queryCurrentSnapshotLocked(b)
            val current = _state.value
            val key = playbackMetadataKey(UsbPlaybackMetadata(current.title, current.artist, current.album))
            if (key.isNotBlank() && key != previousKey) return current
        }
        return null
    }

    fun refreshMountAndLibrary() {
        scope.launch(ioDispatcher) { commandMutex.withLock { refreshMountAndLibraryLocked() } }
    }

    private fun refreshMountAndLibraryLocked() {
        // This firmware exposes the physical USB stick as /storage/udisk2. Keep it first,
        // but never mistake mount-list order for the factory player's active queue disk.
        val mounts = queryMountedUsbPaths()
        val storageUuids = queryMountedStorageUuids(mounts)
        mountedStorageUuids = storageUuids
        val id3StorageUuids = queryId3StorageUuids()
        val tracks = queryMediaLibraryTracks(id3StorageUuids)
        synchronized(callbackStateLock) {
            val latest = _state.value
            _state.value = latest.copy(
                usbMounted = mounts.isNotEmpty() || tracks.isNotEmpty(),
                mountPaths = mounts,
                activeQueueMountPath = resolveUsbActiveMountPath(
                    mounts,
                    tracks,
                    UsbPlaybackMetadata(latest.title, latest.artist, latest.album),
                    storageUuids
                ),
                tracks = tracks
            )
        }
    }

    private fun queryMountedUsbPaths(): List<String> = usbMountRoots
        .map(::normalizeUsbTrackPath)
        .filter(String::isNotBlank)
        .distinct()
        .filter { path ->
        val directory = File(path)
        if (!directory.isDirectory || !directory.canRead()) {
            false
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val manager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            val volume = runCatching { manager?.getStorageVolume(directory) }.getOrNull()
            volume?.state?.let {
                it == Environment.MEDIA_MOUNTED || it == Environment.MEDIA_MOUNTED_READ_ONLY
            } ?: (directory.listFiles() != null)
        } else {
            directory.listFiles() != null
        }
    }

    private fun queryMountedStorageUuids(mounts: List<String>): Map<String, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return emptyMap()
        val manager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager ?: return emptyMap()
        return mounts.mapNotNull { path ->
            val volume = runCatching { manager.getStorageVolume(File(path)) }.getOrNull()
                ?: return@mapNotNull null
            val uuid = volume.uuid?.takeIf { it.isNotBlank() } ?: factoryFallbackStorageUuid(path)
            normalizeUsbTrackPath(path) to uuid
        }.toMap()
    }

    private fun queryId3StorageUuids(): Map<String, String> {
        if (!isProviderAvailable("com.zhonghong.media")) return emptyMap()
        return runCatching {
            val records = LinkedHashMap<String, String>()
            val uri = Uri.parse("content://com.zhonghong.media/id3")
            context.contentResolver.query(uri, arrayOf("path", "uuid"), null, null, null)?.use { cursor ->
                val pathIndex = cursor.getColumnIndex("path")
                val uuidIndex = cursor.getColumnIndex("uuid")
                if (pathIndex >= 0 && uuidIndex >= 0) {
                    while (cursor.moveToNext()) {
                        val path = cursor.getString(pathIndex).orEmpty()
                        val uuid = cursor.getString(uuidIndex).orEmpty()
                        if (path.isNotBlank() && uuid.isNotBlank()) {
                            records[normalizeUsbTrackPath(path)] = uuid
                        }
                    }
                }
            }
            records
        }.getOrDefault(emptyMap())
    }

    private fun sendSimpleCommand(txCode: Int) { scope.launch(ioDispatcher) { sendSimpleCommandAndAwait(txCode) } }
    private suspend fun sendSimpleCommandAndAwait(txCode: Int): Boolean = commandMutex.withLock {
        val service = binder?.takeIf { it.isBinderAlive } ?: return@withLock false
        if (!transactSimpleSync(service, txCode)) return@withLock false
        delay(150L)
        queryCurrentSnapshotLocked(service)
        true
    }
    fun queryCurrentSnapshot() {
        scope.launch(ioDispatcher) { commandMutex.withLock { binder?.takeIf { it.isBinderAlive }?.let(::queryCurrentSnapshotLocked) } }
    }

    /**
     * Quiesce the OEM player before handing USB audio to Quick Cockpit.
     *
     * The factory's focus callback can restart after a one-time PAUSE, so this requires
     * a stable, fresh false isPlaying observation instead of trusting the command response.
     * It deliberately does not change Logic source ownership or stop the OEM package.
     */
    suspend fun pauseAndConfirmForLocalPlayback(
        stableForMs: Long = 350L,
        minimumObservationMs: Long = 0L,
        timeoutMs: Long = 1_800L,
        reissuePauseOnRestart: Boolean = false,
        markUserExplicitlyPausedOnSuccess: Boolean = false,
        shouldContinue: () -> Boolean = { true }
    ): Boolean = commandMutex.withLock {
        val service = binder?.takeIf { it.isBinderAlive } ?: run {
            diagnostics.log("UsbMediaRepository", "WARN", "Local USB handoff aborted: OEM USB Binder is unavailable")
            return@withLock false
        }
        if (!shouldContinue()) {
            diagnostics.log("UsbMediaRepository", "WARN", "Local USB handoff aborted: request was superseded before OEM PAUSE")
            return@withLock false
        }
        if (!transactSimpleSync(service, TX_PAUSE)) {
            diagnostics.log("UsbMediaRepository", "WARN", "Local USB handoff aborted: OEM PAUSE transaction was rejected")
            return@withLock false
        }
        // This loop suspends between fresh Binder observations. Measure elapsed time with
        // a monotonic clock so wall-clock/NTP adjustments cannot shorten the factory-stop window.
        val startedAtNanos = System.nanoTime()
        val timeoutNanos = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(timeoutMs.coerceAtLeast(0L))
        val minimumObservationNanos = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(
            minimumObservationMs.coerceAtLeast(0L)
        )
        val stableForNanos = java.util.concurrent.TimeUnit.MILLISECONDS.toNanos(stableForMs.coerceAtLeast(0L))
        var lastPauseAtNanos = startedAtNanos
        var stoppedSinceNanos: Long? = null
        while (System.nanoTime() - startedAtNanos < timeoutNanos) {
            if (!shouldContinue() || binder !== service || !service.isBinderAlive) return@withLock false
            val playing = transactBoolean(service, TX_IS_PLAYING) ?: run {
                diagnostics.log("UsbMediaRepository", "WARN", "Local USB handoff aborted: OEM isPlaying read-back is unavailable")
                return@withLock false
            }
            val nowNanos = System.nanoTime()
            if (playing) {
                stoppedSinceNanos = null
                if (reissuePauseOnRestart && nowNanos - lastPauseAtNanos >= 300_000_000L) {
                    if (!transactSimpleSync(service, TX_PAUSE)) {
                        diagnostics.log("UsbMediaRepository", "WARN", "Local USB handoff aborted: OEM player restarted and repeated PAUSE was rejected")
                        return@withLock false
                    }
                    lastPauseAtNanos = nowNanos
                }
            } else {
                val stoppedSince = stoppedSinceNanos ?: nowNanos.also { stoppedSinceNanos = it }
                if (nowNanos - startedAtNanos >= minimumObservationNanos &&
                    nowNanos - stoppedSince >= stableForNanos
                ) {
                    val previousUserPause = userExplicitlyPaused
                    val previousPlayAt = lastConfirmedPlayingAtMs
                    val previousPauseAt = lastServicePausedAtMs
                    queryCurrentSnapshotLocked(service)
                    if (markUserExplicitlyPausedOnSuccess) {
                        userExplicitlyPaused = true
                        lastConfirmedPlayingAtMs = 0L
                        lastServicePausedAtMs = System.currentTimeMillis()
                    } else {
                        userExplicitlyPaused = previousUserPause
                        lastConfirmedPlayingAtMs = previousPlayAt
                        lastServicePausedAtMs = previousPauseAt
                    }
                    return@withLock true
                }
            }
            delay(100L)
        }
        diagnostics.log("UsbMediaRepository", "WARN", "Local USB handoff timed out: OEM player did not remain stopped for the required stability window")
        false
    }

    /**
     * Quiesces factory USB autoplay after insertion. Repeated PAUSE observations catch delayed
     * OEM focus-resume callbacks. The insertion policy is rechecked on every poll so an
     * intentional external app launch is never interrupted by this guard.
     */
    suspend fun suppressFactoryAutoplayAfterUsbInsertion(
        shouldContinue: () -> Boolean = { true }
    ): Boolean = pauseAndConfirmForLocalPlayback(
        stableForMs = 650L,
        minimumObservationMs = 650L,
        timeoutMs = 3_800L,
        reissuePauseOnRestart = true,
        markUserExplicitlyPausedOnSuccess = true,
        shouldContinue = shouldContinue
    )

    /** Null means the OEM Binder could not provide a fresh playback observation. */
    suspend fun isFactoryPlaybackStoppedForLocal(): Boolean? =
        commandMutex.withLock {
            val service = binder?.takeIf { it.isBinderAlive } ?: return@withLock null
            transactBoolean(service, TX_IS_PLAYING)?.not()
        }
    private suspend fun awaitFactoryPlaybackStateLocked(
        service: IBinder,
        wantPlaying: Boolean,
        stableForMs: Long,
        timeoutMs: Long,
        reissueCommand: Int? = null,
        reissueIntervalMs: Long = 300L,
        shouldContinue: () -> Boolean = { true }
    ): Boolean {
        // This loop advances with kotlinx.coroutines.delay(), so its clock must advance
        // independently of Android's/Robolectric's shadow SystemClock.
        val startedAtNanos = System.nanoTime()
        val timeoutNanos = timeoutMs * 1_000_000L
        val stableForNanos = stableForMs * 1_000_000L
        val reissueIntervalNanos = reissueIntervalMs * 1_000_000L
        var stableSinceNanos: Long? = null
        var lastReissueAtNanos = startedAtNanos

        while (System.nanoTime() - startedAtNanos < timeoutNanos) {
            if (!shouldContinue() || binder !== service || !service.isBinderAlive) return false
            val observed = transactBoolean(service, TX_IS_PLAYING) ?: return false
            val nowNanos = System.nanoTime()
            queryCurrentSnapshotLocked(service)
            if (observed == wantPlaying) {
                val stableSince = stableSinceNanos ?: nowNanos.also { stableSinceNanos = it }
                if (nowNanos - stableSince >= stableForNanos) return true
            } else {
                stableSinceNanos = null
                if (reissueCommand != null && nowNanos - lastReissueAtNanos >= reissueIntervalNanos) {
                    if (!transactSimpleSync(service, reissueCommand)) return false
                    lastReissueAtNanos = nowNanos
                }
            }
            delay(100L)
        }
        return false
    }

    private fun queryCurrentSnapshotLocked(b: IBinder) {
        if (!b.isBinderAlive) return
        val revisionAtReadStart = synchronized(callbackStateLock) { serviceCallbackRevision }
        val previous = _state.value
        val playing = transactBoolean(b, TX_IS_PLAYING) ?: previous.isPlaying
        val title = transactString(b, TX_GET_TITLE)
        val album = transactString(b, TX_GET_ALBUM)
        val artist = transactString(b, TX_GET_ARTIST)
        synchronized(callbackStateLock) {
            if (binder !== b || !b.isBinderAlive ||
                !isUsbMusicSnapshotCurrent(revisionAtReadStart, serviceCallbackRevision)
            ) return
            val current = _state.value
            // A stale factory snapshot may still report playback after the user requested Pause.
            // Preserve that observation in isPlaying, but never refresh resume timestamps while
            // the explicit-pause override is active.
            if (playing && !userExplicitlyPaused) {
                lastConfirmedPlayingAtMs = System.currentTimeMillis()
                lastServicePausedAtMs = 0L
            } else if (!playing && current.isPlaying) {
                lastServicePausedAtMs = System.currentTimeMillis()
            }
            val updated = current.copy(
                isPlaying = playing,
                title = title ?: current.title,
                album = album ?: current.album,
                artist = artist ?: current.artist
            )
            _state.value = updated.copy(
                activeQueueMountPath = resolveUsbActiveMountPath(
                    updated.mountPaths,
                    updated.tracks,
                    UsbPlaybackMetadata(updated.title, updated.artist, updated.album),
                    mountedStorageUuids
                )
            )
        }
    }

    private fun transactSimpleSync(b: IBinder, txCode: Int): Boolean {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(IFACE)
            val handled = b.transact(txCode, data, reply, 0)
            if (!handled) {
                diagnostics.log("UsbMediaRepository", "WARN", "tx=$txCode was not handled by USB music service")
                false
            } else { reply.readException(); true }
        } catch (t: Throwable) {
            diagnostics.log("UsbMediaRepository", "WARN", "tx=$txCode failed: ${t.message}")
            false
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun isProviderAvailable(authority: String): Boolean {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                pm.resolveContentProvider(authority, PackageManager.ComponentInfoFlags.of(0L))
            }.getOrNull() ?: runCatching {
                @Suppress("DEPRECATION")
                pm.resolveContentProvider(authority, 0)
            }.getOrNull()
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                pm.resolveContentProvider(authority, 0)
            }.getOrNull()
        }
        return info != null
    }

    private fun queryMediaLibraryTracks(id3StorageUuids: Map<String, String>): List<UsbTrackItem> {
        if (!isProviderAvailable("com.zhonghong.media")) return emptyList()
        val list = mutableListOf<UsbTrackItem>()
        return try {
            val uri = Uri.parse("content://com.zhonghong.media/audio")
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idxId = c.getColumnIndex("_id")
                val idxPath = c.getColumnIndex("path")
                val idxName = c.getColumnIndex("name")
                val idxParent = c.getColumnIndex("parent_path")
                val idxTitle = c.getColumnIndex("title")
                val idxAlbum = c.getColumnIndex("album")
                val idxArtist = c.getColumnIndex("artist")
                while (c.moveToNext()) {
                    val path = if (idxPath >= 0) c.getString(idxPath).orEmpty() else ""
                    if (path.isBlank()) continue
                    val name = if (idxName >= 0) c.getString(idxName).orEmpty() else ""
                    val title = (if (idxTitle >= 0) c.getString(idxTitle) else null)
                        ?.takeIf { it.isNotBlank() } ?: name
                    list.add(
                        UsbTrackItem(
                            id = if (idxId >= 0) c.getLong(idxId) else list.size.toLong(),
                            path = path,
                            name = name,
                            parentPath = if (idxParent >= 0) c.getString(idxParent).orEmpty() else "",
                            title = title,
                            artist = if (idxArtist >= 0) c.getString(idxArtist).orEmpty() else "",
                            album = if (idxAlbum >= 0) c.getString(idxAlbum).orEmpty() else "",
                            storageUuid = id3StorageUuids[normalizeUsbTrackPath(path)].orEmpty()
                        )
                    )
                }
            }
            list
        } catch (failure: Throwable) {
            diagnostics.log("UsbMediaRepository", "WARN", "Media library query failed: " + failure.message)
            emptyList()
        }
    }

    private fun registerListener(b: IBinder) {
        if (listenerRegistered) return
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(IFACE)
            data.writeStrongBinder(listener)
            if (!b.transact(TX_REGISTER, data, reply, 0)) {
                diagnostics.log("UsbMediaRepository", "WARN", "USB music service did not handle listener registration")
                return
            }
            reply.readException()
            listenerRegistered = true
        } catch (t: Throwable) {
            diagnostics.log("UsbMediaRepository", "WARN", "registerListener failed: ${t.message}")
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun unregisterListener(b: IBinder) {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(IFACE)
            data.writeStrongBinder(listener)
            if (b.transact(TX_UNREGISTER, data, reply, 0)) reply.readException()
        } catch (_: Throwable) {
        } finally {
            listenerRegistered = false
            data.recycle()
            reply.recycle()
        }
    }

    private fun transactBoolean(b: IBinder, tx: Int): Boolean? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(IFACE)
            if (!b.transact(tx, data, reply, 0)) return null
            reply.readException()
            reply.readInt() != 0
        } catch (_: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun transactString(b: IBinder, tx: Int): String? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(IFACE)
            if (!b.transact(tx, data, reply, 0)) return null
            reply.readException()
            reply.readString()
        } catch (_: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}
