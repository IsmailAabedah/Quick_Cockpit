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

    @Volatile
    private var navigationScopeIndexes: List<Int>? = null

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
                        userExplicitlyPaused = false
                        lastConfirmedPlayingAtMs = System.currentTimeMillis()
                        lastServicePausedAtMs = 0L
                    } else if (_state.value.isPlaying) {
                        lastServicePausedAtMs = System.currentTimeMillis()
                    }
                    _state.value = _state.value.copy(isPlaying = playing)
                    // Re-query isPlaying() to avoid flicker during track changes
                    scope.launch(ioDispatcher) {
                        delay(150L)
                        queryCurrentSnapshot()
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
                    scope.launch(ioDispatcher) { refreshMountAndLibrary() }
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                Intent.ACTION_MEDIA_MOUNTED -> {
                    scope.launch(ioDispatcher) {
                        delay(400L)
                        refreshMountAndLibrary()
                        queryCurrentSnapshot()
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
                registerListener(service)
                queryCurrentSnapshot()
                refreshMountAndLibrary()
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

        scope.launch(ioDispatcher) { refreshMountAndLibrary() }
    }

    fun stop() {
        try {
            context.unregisterReceiver(usbReceiver)
        } catch (_: Throwable) {
        }
        val b = binder
        if (b != null && listenerRegistered) {
            scope.launch(ioDispatcher) { unregisterListener(b) }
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
        navigationScopeIndexes = null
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

    fun setNavigationScope(originalTrackIndexes: List<Int>?) {
        navigationScopeIndexes = originalTrackIndexes?.distinct()?.toList()
    }

    fun next(onEnsureUsbSource: () -> Unit = {}) {
        userExplicitlyPaused = false
        val scope = navigationScopeIndexes
        if (scope == null) {
            sendSimpleCommand(TX_NEXT)
        } else {
            navigateWithinScope(scope, forward = true, onEnsureUsbSource = onEnsureUsbSource)
        }
    }

    fun prev(onEnsureUsbSource: () -> Unit = {}) {
        userExplicitlyPaused = false
        val scope = navigationScopeIndexes
        if (scope == null) {
            sendSimpleCommand(TX_PREV)
        } else {
            navigateWithinScope(scope, forward = false, onEnsureUsbSource = onEnsureUsbSource)
        }
    }

    private fun navigateWithinScope(
        originalTrackIndexes: List<Int>,
        forward: Boolean,
        onEnsureUsbSource: () -> Unit
    ) {
        val tracks = _state.value.tracks
        val validIndexes = originalTrackIndexes.filter { it in tracks.indices }.distinct()
        if (validIndexes.isEmpty()) {
            diagnostics.log("UsbMediaRepository", "INFO", "Scoped USB navigation skipped because the selected folder has no available tracks")
            return
        }

        val currentIndex = findMatchingTrackIndex(tracks, _state.value.title, _state.value.artist)
        val targetIndex = resolveUsbNavigationTargetIndex(
            originalTrackIndexes = validIndexes,
            currentTrackIndex = currentIndex,
            forward = forward
        ) ?: return
        val targetTrack = tracks.getOrNull(targetIndex) ?: return

        selectTrackAtIndex(
            targetIndex = targetIndex,
            targetTrack = targetTrack,
            onEnsureUsbSource = onEnsureUsbSource
        )
    }

    fun setMusicSource() {
        sendSimpleCommand(TX_SET_MUSIC_SOURCE)
    }

    /**
     * Switches directly to a tapped track inside UsbMusicService via shortest wrap-around
     * TX_NEXT / TX_PREV stepping without leaving the launcher for com.zhonghong.yzmusic.
     */
    fun selectTrackAtIndex(
        targetIndex: Int,
        targetTrack: UsbTrackItem,
        onEnsureUsbSource: () -> Unit = {}
    ) {
        userExplicitlyPaused = false
        trackSeekJob?.cancel()
        trackSeekJob = scope.launch(ioDispatcher) {
            onEnsureUsbSource()
            val b = binder
            if (b == null || !b.isBinderAlive) {
                diagnostics.log("UsbMediaRepository", "WARN", "selectTrackAtIndex(${targetTrack.title}): binder unavailable")
                return@launch
            }
            transactSimpleSync(b, TX_SET_MUSIC_SOURCE)
            delay(40L)
            queryCurrentSnapshot()

            val tracks = _state.value.tracks
            if (targetIndex !in tracks.indices) {
                transactSimpleSync(b, TX_PLAY)
                delay(120L)
                queryCurrentSnapshot()
                return@launch
            }

            var currentIdx = findMatchingTrackIndex(tracks, _state.value.title, _state.value.artist)
            if (currentIdx == null && _state.value.title.isBlank()) {
                transactSimpleSync(b, TX_PLAY)
                delay(160L)
                queryCurrentSnapshot()
                currentIdx = findMatchingTrackIndex(tracks, _state.value.title, _state.value.artist)
            }
            if (currentIdx == null && tracks.size > 1) {
                // Probe one step to discover active cursor when initial ID3 matches nothing
                transactSimpleSync(b, TX_NEXT)
                delay(120L)
                queryCurrentSnapshot()
                currentIdx = findMatchingTrackIndex(tracks, _state.value.title, _state.value.artist)
            }

            if (currentIdx != null) {
                if (currentIdx != targetIndex) {
                    val n = tracks.size
                    val forward = (targetIndex - currentIdx + n) % n
                    val backward = (currentIdx - targetIndex + n) % n
                    val useNext = forward <= backward
                    val steps = minOf(if (useNext) forward else backward, n)
                    val tx = if (useNext) TX_NEXT else TX_PREV
                    repeat(steps) {
                        transactSimpleSync(b, tx)
                        delay(55L)
                    }
                    delay(140L)
                    queryCurrentSnapshot()
                }
            } else {
                diagnostics.log("UsbMediaRepository", "INFO", "selectTrackAtIndex fallback play for '${targetTrack.title}'")
            }

            if (!_state.value.isPlaying) {
                transactSimpleSync(b, TX_PLAY)
                delay(120L)
                queryCurrentSnapshot()
            }
        }
    }

    private fun findMatchingTrackIndex(
        tracks: List<UsbTrackItem>,
        curTitle: String,
        curArtist: String
    ): Int? {
        val normTitle = normalizeTrackKey(curTitle)
        if (normTitle.isBlank()) return null
        val normArtist = normalizeTrackKey(curArtist)
        val candidates = tracks.indices.filter { idx ->
            val tr = tracks[idx]
            val t = normalizeTrackKey(tr.title)
            val n = normalizeTrackKey(tr.name)
            val file = normalizeTrackKey(tr.path.substringAfterLast('/'))
            t == normTitle || n == normTitle || file == normTitle
        }
        if (candidates.isEmpty()) return null
        if (candidates.size > 1 && normArtist.isNotBlank()) {
            candidates.firstOrNull { normalizeTrackKey(tracks[it].artist) == normArtist }?.let { return it }
        }
        return candidates.first()
    }

    private fun normalizeTrackKey(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace(Regex("\\.(mp3|flac|wav|aac|m4a|ogg|wma|opus|ape)$"), "")
            .replace(Regex("\\s+"), " ")
    }

    fun refreshMountAndLibrary() {
        val mounts = listOf("/storage/udisk1", "/storage/udisk2").filter { path ->
            try {
                val f = File(path)
                f.exists() && f.canRead() && (f.listFiles()?.isNotEmpty() == true)
            } catch (_: Throwable) {
                false
            }
        }
        val tracks = queryMediaLibraryTracks()
        val previous = _state.value
        if (previous.mountPaths != mounts || previous.tracks != tracks) {
            navigationScopeIndexes = null
        }
        _state.value = previous.copy(
            usbMounted = mounts.isNotEmpty() || tracks.isNotEmpty(),
            mountPaths = mounts,
            tracks = tracks
        )
    }

    private fun transactSimpleSync(b: IBinder, txCode: Int): Boolean {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(IFACE)
            b.transact(txCode, data, reply, 0)
            reply.readException()
            true
        } catch (t: Throwable) {
            diagnostics.log("UsbMediaRepository", "WARN", "tx=$txCode failed: ${t.message}")
            false
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun sendSimpleCommand(txCode: Int) {
        scope.launch(ioDispatcher) {
            val b = binder ?: return@launch
            if (!b.isBinderAlive) return@launch
            if (transactSimpleSync(b, txCode)) {
                delay(150L)
                queryCurrentSnapshot()
            }
        }
    }

    fun queryCurrentSnapshot() {
        val b = binder ?: return
        if (!b.isBinderAlive) return
        val playing = transactBoolean(b, TX_IS_PLAYING) ?: _state.value.isPlaying
        val title = transactString(b, TX_GET_TITLE) ?: ""
        val album = transactString(b, TX_GET_ALBUM) ?: ""
        val artist = transactString(b, TX_GET_ARTIST) ?: ""
        if (playing) {
            userExplicitlyPaused = false
            lastConfirmedPlayingAtMs = System.currentTimeMillis()
            lastServicePausedAtMs = 0L
        } else if (_state.value.isPlaying) {
            lastServicePausedAtMs = System.currentTimeMillis()
        }
        _state.value = _state.value.copy(
            isPlaying = playing,
            title = title,
            album = album,
            artist = artist
        )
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
            b.transact(tx, data, reply, 0)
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
            b.transact(tx, data, reply, 0)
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


internal fun resolveUsbNavigationTargetIndex(
    originalTrackIndexes: List<Int>,
    currentTrackIndex: Int?,
    forward: Boolean
): Int? {
    val indexes = originalTrackIndexes.distinct()
    if (indexes.isEmpty()) return null

    val currentPosition = currentTrackIndex?.let(indexes::indexOf) ?: -1
    val targetPosition = when {
        currentPosition < 0 -> if (forward) 0 else indexes.lastIndex
        forward -> (currentPosition + 1) % indexes.size
        else -> (currentPosition - 1 + indexes.size) % indexes.size
    }
    return indexes[targetPosition]
}
