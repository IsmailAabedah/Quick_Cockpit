package com.example.media

import android.content.Context
import android.os.Binder
import android.os.Parcel
import androidx.test.core.app.ApplicationProvider
import com.example.vehicle.DiagnosticCenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class UsbMediaRepositoryPauseStateTest {
    @Test
    fun localPlaybackReadinessWaitsForBothTheFactoryBinderAndMountedVolume() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repository = UsbMediaRepository(context, DiagnosticCenter(), scope, Dispatchers.Unconfined)
        val root = Files.createTempDirectory("usb-ready-").toFile()
        try {
            val stateField = UsbMediaRepository::class.java.getDeclaredField("_state").apply {
                isAccessible = true
            }
            @Suppress("UNCHECKED_CAST")
            val state = stateField.get(repository) as MutableStateFlow<UsbMediaRepository.UsbState>
            state.value = UsbMediaRepository.UsbState(
                serviceBound = true,
                mountPaths = listOf(root.absolutePath)
            )

            // A readable volume and visible songs are not enough without the OEM AIDL Binder.
            assertFalse(repository.awaitLocalPlaybackReady(timeoutMs = 40L))

            UsbMediaRepository::class.java.getDeclaredField("binder").apply {
                isAccessible = true
            }.set(repository, Binder())
            assertTrue(repository.awaitLocalPlaybackReady(timeoutMs = 100L))

            // The Binder alone is not enough when service binding or volume state is lost.
            state.value = UsbMediaRepository.UsbState(
                serviceBound = false,
                mountPaths = listOf(root.absolutePath)
            )
            assertFalse(repository.awaitLocalPlaybackReady(timeoutMs = 40L))
        } finally {
            repository.stopAndAwait()
            root.deleteRecursively()
            scope.cancel()
        }
    }

    @Test
    fun sourceHandoffPausePreservesExplicitIntentAndInsertionGuardCommitsOnlyAfterConfirmation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val repository = UsbMediaRepository(context, DiagnosticCenter(), scope, Dispatchers.Unconfined)

        var playing = true
        var pauseAccepted = true
        var pauseCommands = 0
        var simulateFactoryAutoRestart = false
        val factoryBinder = object : Binder() {
            override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
                data.enforceInterface(UsbMediaRepository.IFACE)
                when (code) {
                    UsbMediaRepository.TX_IS_PLAYING -> {
                        reply?.writeNoException()
                        reply?.writeInt(if (playing) 1 else 0)
                        return true
                    }
                    UsbMediaRepository.TX_PAUSE -> {
                        if (!pauseAccepted) return false
                        pauseCommands += 1
                        // Model an OEM focus callback restarting playback once after PAUSE.
                        playing = simulateFactoryAutoRestart && pauseCommands == 1
                        reply?.writeNoException()
                        return true
                    }
                    UsbMediaRepository.TX_GET_TITLE,
                    UsbMediaRepository.TX_GET_ALBUM,
                    UsbMediaRepository.TX_GET_ARTIST -> {
                        reply?.writeNoException()
                        reply?.writeString("")
                        return true
                    }
                }
                return super.onTransact(code, data, reply, flags)
            }
        }
        UsbMediaRepository::class.java.getDeclaredField("binder")
            .apply { isAccessible = true }
            .set(repository, factoryBinder)

        try {
            assertTrue(repository.pauseAndConfirmForLocalPlayback(stableForMs = 0L))
            assertFalse(repository.userExplicitlyPaused)

            playing = true
            assertTrue(
                repository.pauseAndConfirmForLocalPlayback(
                    stableForMs = 80L,
                    minimumObservationMs = 80L,
                    timeoutMs = 900L
                )
            )

            playing = true
            assertTrue(
                repository.pauseAndConfirmForLocalPlayback(
                    stableForMs = 0L,
                    markUserExplicitlyPausedOnSuccess = true
                )
            )
            assertTrue(repository.userExplicitlyPaused)

            playing = true
            assertTrue(repository.pauseAndConfirmForLocalPlayback(stableForMs = 0L))
            assertTrue(repository.userExplicitlyPaused)

            playing = true
            simulateFactoryAutoRestart = true
            pauseCommands = 0
            assertTrue(
                repository.pauseAndConfirmForLocalPlayback(
                    stableForMs = 0L,
                    timeoutMs = 1_400L,
                    reissuePauseOnRestart = true
                )
            )
            assertTrue("The restarted factory player must receive another PAUSE", pauseCommands >= 2)

            simulateFactoryAutoRestart = false
            repository.clearStaleMetadata()
            playing = true
            pauseAccepted = false
            assertFalse(
                repository.pauseAndConfirmForLocalPlayback(
                    stableForMs = 0L,
                    markUserExplicitlyPausedOnSuccess = true
                )
            )
            assertFalse(repository.userExplicitlyPaused)
        } finally {
            repository.stopAndAwait()
            scope.cancel()
        }
    }
}
