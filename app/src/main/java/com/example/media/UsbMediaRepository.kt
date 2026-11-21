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
        _state.value = _state.value.copy(
            isPlaying = false,
            title = "",
            artist = "",
            album = ""
        )
    }

    fun playPause() = sendSimpleCommand(TX_PLAY_PAUSE)
    fun play() = sendSimpleCommand(TX_PLAY)
    fun pause() = sendSimpleCommand(TX_PAUSE)
    fun next() = sendSimpleCommand(TX_NEXT)
    fun prev() = sendSimpleCommand(TX_PREV)
    fun setMusicSource() = sendSimpleCommand(TX_SET_MUSIC_SOURCE)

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
        _state.value = _state.value.copy(
            usbMounted = mounts.isNotEmpty() || tracks.isNotEmpty(),
            mountPaths = mounts,
            tracks = tracks
        )
    }

    private fun sendSimpleCommand(txCode: Int) {
        scope.launch(ioDispatcher) {
            val b = binder ?: return@launch
            if (!b.isBinderAlive) return@launch
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(IFACE)
                b.transact(txCode, data, reply, 0)
                reply.readException()
                delay(150L)
                queryCurrentSnapshot()
            } catch (t: Throwable) {
                diagnostics.log("UsbMediaRepository", "WARN", "tx=$txCode failed: ${t.message}")
            } finally {
                data.recycle()
                reply.recycle()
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
        _state.value = _state.value.copy(
            isPlaying = playing,
            title = title,
            album = album,
            artist = artist
        )
    }

    private fun isProviderAvailable(authority: String): Boolean {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveContentProvider(authority, PackageManager.ComponentInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveContentProvider(authority, 0)
            }
            info != null
        } catch (_: Throwable) {
            false
        }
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
