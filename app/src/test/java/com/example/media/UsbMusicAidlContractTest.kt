package com.example.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbMusicAidlContractTest {
    @Test fun listenerDescriptorMatchesTheFactoryAidlStub() {
        assertEquals("com.zhonghong.mediaaidl.usbmusic.IUsbMusicAidlListener", USB_MUSIC_LISTENER_DESCRIPTOR)
        assertEquals(USB_MUSIC_LISTENER_DESCRIPTOR, UsbMediaRepository.LISTENER_DESC)
    }

    @Test fun factoryId3ParcelOrderIsTitleAlbumArtist() {
        val decoded = decodeUsbMusicId3Callback("Track title", "Album name", "Artist name")
        assertEquals("Track title", decoded.title)
        assertEquals("Artist name", decoded.artist)
        assertEquals("Album name", decoded.album)
    }

    @Test fun snapshotIsRejectedWhenAListenerCallbackArrivesDuringTheRead() {
        assertTrue(isUsbMusicSnapshotCurrent(7L, 7L))
        assertFalse(isUsbMusicSnapshotCurrent(7L, 8L))
    }
}
