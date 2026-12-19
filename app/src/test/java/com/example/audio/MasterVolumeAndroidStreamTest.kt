package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36])
class MasterVolumeAndroidStreamTest {

    @Test
    fun modifyAudioSettingsIsDeclaredAndGrantedAsANormalPermission() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requestedPermissions = packageInfo.requestedPermissions.orEmpty()

        assertTrue(
            "Master volume needs MODIFY_AUDIO_SETTINGS so the launcher can change the same global stream as the factory keys",
            requestedPermissions.contains(Manifest.permission.MODIFY_AUDIO_SETTINGS)
        )
        val platformPermission = context.packageManager.getPermissionInfo(
            Manifest.permission.MODIFY_AUDIO_SETTINGS,
            0
        )
        assertEquals(
            PermissionInfo.PROTECTION_NORMAL,
            platformPermission.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE
        )
    }

    @Test
    fun androidAdapterWritesAndReadsBackTheFactoryMusicStreamWithoutScaling() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val adapter = AndroidMusicMasterVolumeStream(audioManager)
        val original = adapter.currentVolume()
        val maximum = adapter.maximumVolume()

        assertTrue("STREAM_MUSIC must expose a usable volume range", maximum > 0)
        val target = if (original < maximum) original + 1 else original - 1

        try {
            adapter.setVolume(target)
            assertEquals(target, adapter.currentVolume())
            assertEquals(maximum, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
        } finally {
            adapter.setVolume(original)
        }
    }
}
