package com.example.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25, 36])
class MasterVolumeAndroidStreamTest {

    @Test
    fun modifyAudioSettingsIsDeclaredInTheMergedAppManifest() {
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
            // AudioManager posts volume callbacks to the main looper; drain them so they
            // cannot leak into the next Robolectric test or trigger teardown failures.
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @After
    fun drainAudioManagerCallbacksAfterEachTest() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }
}
