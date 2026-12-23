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
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        const val SERVICE_PKG = "com.zhonghong.yzmusic"
        const val SERVICE_CLS = "com.zhonghong.music.model.service.UsbMusicService"
        const val IFACE = "com.zhonghong.mediaaidl.usbmusic.IUsbMusicAidlInterface"
        const val LISTENER_DESC = "com.zhonghong.mediaaidl.usbmusic.IUsbMusicDataChangeListener"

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
        private const val TRACK_CHANGE_TIMEOUT_MS = 2_000L
        private const val TRACK_CHANGE_POLL_MS = 80L
        private const val MAX_TRACK_NAVIGATION_STEPS = 400
    }

    data class UsbState(
        val serviceBound: Boolean = false,
        val usbMounted: Boolean = false,
        val mountPaths: List<String> = emptyList(),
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
    @Volatile private var navigationFolderPath: String? = null

    private val listener = object : Binder() {
        init {
            attachInterface(null, LISTENER_DESC)
        }

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            return when (code) {
                1 -> { // onId3(title, artist, album)
                    data.enforceInterface(LISTENER_DESC)
                    val t = data.readString() ?: ""
                    val a = data.readString() ?: ""
                    val al = data.readString() ?: ""
                    reply?.writeNoException()
                    _state.value = _state.value.copy(title = t, artist = a, album = al)
                    true
                }
                2 -> { // onPlayState(playing)
                    data.enforceInterface(LISTENER_DESC)
                    val playing = data.readInt() != 0
                    reply?.writeNoException()
                    if (playing) {
                        // A delayed "playing" callback can arrive after the user pressed Pause.
                        // Only explicit playback intent may clear the pause override.
                        if (!userExplicitlyPaused) {
                            lastConfirmedPlayingAtMs = System.currentTimeMillis()
                            lastServicePausedAtMs = 0L
                        }
                    } else if (_state.value.isPlaying) {
                        lastServicePausedAtMs = System.currentTimeMillis()
                    }
                    _state.value = _state.value.copy(isPlaying = playing)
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
            _state.value = _state.value.copy(serviceBound = true)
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
            _state.value = _state.value.copy(serviceBound = false)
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

    fun stop() {
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (_: Throwable) {
        }
        val b = binder
        if (b != null && listenerRegistered) {
            scope.launch(ioDispatcher) { commandMutex.withLock { unregisterListener(b) } }
        }
        try {
            context.unbindService(connection)
        } catch (_: Throwable) {
        }
        binder = null
        listenerRegistered = false
    }

    fun clearStaleMetadata() {
        userExplicitlyPaused = false
        trackSeekJob?.cancel()
        navigationFolderPath = null
        lastConfirmedPlayingAtMs = 0L
        lastServicePausedAtMs = 0L
        _state.value = _state.value.copy(
            isPlaying = false,
            title = "",
            artist = "",
            album = ""
        )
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

    fun setNavigationFolder(folderPath: String?) {
        val nextPath = folderPath?.trim()?.replace('\\', '/')?.trimEnd('/')?.takeIf { it.isNotBlank() }
        if (navigationFolderPath != nextPath) trackSeekJob?.cancel()
        navigationFolderPath = nextPath
    }

    /** Cancel a pending list selection when the USB browser/source session ends. */
    fun clearNavigationSession() {
        navigationFolderPath = null
        trackSeekJob?.cancel()
    }
    fun next(onEnsureUsbSource: () -> Unit = {}) = navigate(true, onEnsureUsbSource)
    fun prev(onEnsureUsbSource: () -> Unit = {}) = navigate(false, onEnsureUsbSource)

    private fun navigate(forward: Boolean, onEnsureUsbSource: () -> Unit) {
        userExplicitlyPaused = false
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                val b = binder?.takeIf { it.isBinderAlive } ?: run {
                    diagnostics.log("UsbMediaRepository", "WARN", "USB navigation skipped: service unavailable")
                    return@withLock
                }
                val folder = navigationFolderPath
                if (folder == null) sendCommandAndRefreshLocked(b, if (forward) TX_NEXT else TX_PREV)
                else navigateWithinFolderLocked(b, folder, forward, onEnsureUsbSource)
            }
        }
    }

    private suspend fun navigateWithinFolderLocked(b: IBinder, folderPath: String, forward: Boolean, onEnsureUsbSource: () -> Unit) {
        refreshMountAndLibraryLocked()
        val tracks = _state.value.tracks
        val folderKey = normalizeUsbTrackPath(folderPath)
        if (tracks.none { normalizeUsbTrackPath(resolveUsbTrackFolderPath(it)) == folderKey }) {
            diagnostics.log("UsbMediaRepository", "INFO", "Folder navigation skipped: folder no longer exists")
            return
        }
        onEnsureUsbSource()
        if (!transactSimpleSync(b, TX_SET_MUSIC_SOURCE)) return
        delay(120L)
        queryCurrentSnapshotLocked(b)
        val startKey = playbackMetadataKey(UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album))
        val tx = if (forward) TX_NEXT else TX_PREV
        repeat(tracks.size.coerceAtMost(MAX_TRACK_NAVIGATION_STEPS)) {
            if (navigationFolderPath != folderPath) {
                diagnostics.log("UsbMediaRepository", "INFO", "Folder navigation cancelled because the USB browser session ended")
                return
            }
            val before = playbackMetadataKey(UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album))
            if (!transactSimpleSync(b, tx)) return
            val current = awaitTrackChangeLocked(b, before) ?: run {
                diagnostics.log("UsbMediaRepository", "WARN", "Folder navigation stopped: no confirmed track change")
                return
            }
            when (val match = resolveUsbPlaybackTrackIndex(tracks, UsbPlaybackMetadata(current.title, current.artist, current.album))) {
                is UsbTrackResolution.Match -> if (normalizeUsbTrackPath(resolveUsbTrackFolderPath(tracks[match.index])) == folderKey) {
                    ensurePlaybackLocked(b); return
                }
                UsbTrackResolution.Ambiguous -> {
                    diagnostics.log("UsbMediaRepository", "WARN", "Folder navigation stopped: current metadata is ambiguous")
                    return
                }
                UsbTrackResolution.NotFound -> Unit
            }
            val now = playbackMetadataKey(UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album))
            if (startKey.isNotBlank() && now == startKey) {
                diagnostics.log("UsbMediaRepository", "INFO", "Folder navigation completed a player cycle without a folder match")
                return
            }
        }
        diagnostics.log("UsbMediaRepository", "WARN", "Folder navigation reached bounded scan limit")
    }

    fun setMusicSource() = sendSimpleCommand(TX_SET_MUSIC_SOURCE)

    fun selectTrack(requestedTrack: UsbTrackItem, onEnsureUsbSource: () -> Unit = {}) {
        userExplicitlyPaused = false
        trackSeekJob?.cancel()
        trackSeekJob = scope.launch(ioDispatcher) { commandMutex.withLock { selectTrackLocked(requestedTrack, onEnsureUsbSource) } }
    }

    private suspend fun selectTrackLocked(requestedTrack: UsbTrackItem, onEnsureUsbSource: () -> Unit) {
        onEnsureUsbSource()
        val b = binder?.takeIf { it.isBinderAlive } ?: run {
            diagnostics.log("UsbMediaRepository", "WARN", "Track selection skipped: USB service unavailable"); return
        }
        refreshMountAndLibraryLocked()
        val tracks = _state.value.tracks
        if (tracks.isEmpty()) {
            diagnostics.log("UsbMediaRepository", "WARN", "Track selection skipped: library is empty"); return
        }
        val targetIndex = resolveUsbTrackIdentityIndex(tracks, requestedTrack) ?: run {
            diagnostics.log("UsbMediaRepository", "WARN", "Track selection rejected: tapped path missing from refreshed library"); return
        }
        val currentLibraryTarget = tracks[targetIndex]
        val target = UsbPlaybackMetadata(currentLibraryTarget.title.ifBlank { currentLibraryTarget.name }, currentLibraryTarget.artist, currentLibraryTarget.album)
        val targetMatch = resolveUsbPlaybackTrackIndex(tracks, target)
        if (targetMatch !is UsbTrackResolution.Match || targetMatch.index != targetIndex) {
            diagnostics.log("UsbMediaRepository", "WARN", "Track selection rejected: metadata cannot uniquely identify tapped row"); return
        }
        if (!transactSimpleSync(b, TX_SET_MUSIC_SOURCE)) return
        delay(120L)
        queryCurrentSnapshotLocked(b)
        if (isRequestedTrackPlaying(tracks, targetIndex, _state.value)) { ensurePlaybackLocked(b); return }

        val currentIndex = when (val m = resolveUsbPlaybackTrackIndex(tracks, UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album))) {
            is UsbTrackResolution.Match -> m.index
            UsbTrackResolution.NotFound, UsbTrackResolution.Ambiguous -> -1
        }
        val preferred = if (currentIndex >= 0) {
            val nextDistance = (targetIndex - currentIndex + tracks.size) % tracks.size
            val prevDistance = (currentIndex - targetIndex + tracks.size) % tracks.size
            if (prevDistance < nextDistance) TX_PREV else TX_NEXT
        } else TX_NEXT
        val directions = listOf(preferred, if (preferred == TX_NEXT) TX_PREV else TX_NEXT)
        for ((directionIndex, tx) in directions.withIndex()) {
            val directionStartKey = playbackMetadataKey(UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album))
            var reachedBoundary = false
            for (step in 0 until tracks.size.coerceAtMost(MAX_TRACK_NAVIGATION_STEPS)) {
                val before = playbackMetadataKey(UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album))
                if (!transactSimpleSync(b, tx)) return
                val current = awaitTrackChangeLocked(b, before)
                if (current == null) {
                    // The vendor player may expose a linear queue whose provider order differs.
                    // Try the opposite direction once, from the last confirmed position.
                    if (directionIndex == 0) {
                        reachedBoundary = true
                        break
                    }
                    diagnostics.log("UsbMediaRepository", "WARN", "Track selection reached a player boundary without finding the requested item")
                    return
                }
                if (isRequestedTrackPlaying(tracks, targetIndex, current)) {
                    ensurePlaybackLocked(b)
                    diagnostics.log("UsbMediaRepository", "INFO", "Requested USB library item confirmed by playback metadata")
                    return
                }
                val now = playbackMetadataKey(UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album))
                if (directionStartKey.isNotBlank() && now == directionStartKey) {
                    diagnostics.log("UsbMediaRepository", "WARN", "Track selection completed a full player cycle without target")
                    return
                }
            }
            if (!reachedBoundary && directionIndex == 1) break
        }
        diagnostics.log("UsbMediaRepository", "WARN", "Track selection completed bounded forward/backward traversal without confirmation")
    }

    private fun isRequestedTrackPlaying(tracks: List<UsbTrackItem>, targetIndex: Int, playback: UsbState): Boolean =
        when (val m = resolveUsbPlaybackTrackIndex(tracks, UsbPlaybackMetadata(playback.title, playback.artist, playback.album))) {
            is UsbTrackResolution.Match -> m.index == targetIndex
            UsbTrackResolution.NotFound, UsbTrackResolution.Ambiguous -> false
        }

    private suspend fun ensurePlaybackLocked(b: IBinder) {
        if (!_state.value.isPlaying && transactSimpleSync(b, TX_PLAY)) { delay(150L); queryCurrentSnapshotLocked(b) }
    }
    private suspend fun sendCommandAndRefreshLocked(b: IBinder, tx: Int) {
        if (!transactSimpleSync(b, tx)) return
        if (tx == TX_NEXT || tx == TX_PREV) {
            val previousKey = playbackMetadataKey(UsbPlaybackMetadata(_state.value.title, _state.value.artist, _state.value.album))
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
        val mounts = listOf("/storage/udisk1", "/storage/udisk2").filter { path ->
            try { val f = File(path); f.exists() && f.canRead() && (f.listFiles()?.isNotEmpty() == true) } catch (_: Throwable) { false }
        }
        val tracks = queryMediaLibraryTracks()
        val previous = _state.value
        _state.value = previous.copy(usbMounted = mounts.isNotEmpty() || tracks.isNotEmpty(), mountPaths = mounts, tracks = tracks)
    }
    private fun sendSimpleCommand(txCode: Int) {
        scope.launch(ioDispatcher) {
            commandMutex.withLock {
                val b = binder?.takeIf { it.isBinderAlive } ?: return@withLock
                sendCommandAndRefreshLocked(b, txCode)
            }
        }
    }
    fun queryCurrentSnapshot() {
        scope.launch(ioDispatcher) { commandMutex.withLock { binder?.takeIf { it.isBinderAlive }?.let(::queryCurrentSnapshotLocked) } }
    }
    private fun queryCurrentSnapshotLocked(b: IBinder) {
        if (!b.isBinderAlive) return
        val previous = _state.value
        val playing = transactBoolean(b, TX_IS_PLAYING) ?: previous.isPlaying
        val title = transactString(b, TX_GET_TITLE) ?: previous.title
        val album = transactString(b, TX_GET_ALBUM) ?: previous.album
        val artist = transactString(b, TX_GET_ARTIST) ?: previous.artist
        if (playing) {
            // Snapshot reads may race a pause request and briefly return the previous "playing"
            // state. Do not let an observation clear the user's explicit pause intent.
            if (!userExplicitlyPaused) {
                lastConfirmedPlayingAtMs = System.currentTimeMillis()
                lastServicePausedAtMs = 0L
            }
        } else if (previous.isPlaying) {
            lastServicePausedAtMs = System.currentTimeMillis()
        }
        _state.value = previous.copy(isPlaying = playing, title = title, album = album, artist = artist)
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

    private fun queryMediaLibraryTracks(): List<UsbTrackItem> {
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
                while (c.moveToNext() && list.size < 400) {
                    val path = if (idxPath >= 0) c.getString(idxPath) ?: "" else ""
                    val name = if (idxName >= 0) c.getString(idxName) ?: "" else ""
                    val title = (if (idxTitle >= 0) c.getString(idxTitle) else null)
                        ?.takeIf { it.isNotBlank() } ?: name
                    list.add(
                        UsbTrackItem(
                            id = if (idxId >= 0) c.getLong(idxId) else list.size.toLong(),
                            path = path,
                            name = name,
                            parentPath = if (idxParent >= 0) c.getString(idxParent) ?: "" else "",
                            title = title,
                            artist = if (idxArtist >= 0) c.getString(idxArtist) ?: "" else "",
                            album = if (idxAlbum >= 0) c.getString(idxAlbum) ?: "" else ""
                        )
                    )
                }
            }
            list
        } catch (_: Throwable) {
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
            b.transact(TX_REGISTER, data, reply, 0)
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
            b.transact(TX_UNREGISTER, data, reply, 0)
            reply.readException()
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
