package com.example.media

/** Factory AIDL callback contract verified against the ZhongHong yzmusic Stub/Proxy. */
internal const val USB_MUSIC_LISTENER_DESCRIPTOR =
    "com.zhonghong.mediaaidl.usbmusic.IUsbMusicAidlListener"

internal data class UsbMusicId3Metadata(
    val title: String,
    val artist: String,
    val album: String
)

/** Factory IUsbMusicAidlListener.onId3 parcel order is title, album, artist. */
internal fun decodeUsbMusicId3Callback(
    titleFromParcel: String?,
    albumFromParcel: String?,
    artistFromParcel: String?
): UsbMusicId3Metadata = UsbMusicId3Metadata(
    title = titleFromParcel.orEmpty(),
    artist = artistFromParcel.orEmpty(),
    album = albumFromParcel.orEmpty()
)

/** Reject a multi-getter snapshot if a listener callback arrived during the read. */
internal fun isUsbMusicSnapshotCurrent(
    revisionAtReadStart: Long,
    currentCallbackRevision: Long
): Boolean = revisionAtReadStart == currentCallbackRevision
