package com.example.audio

import android.media.AudioManager
import com.example.model.AudioControlPolicy
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Factory MainLogic owns the physical master-volume keys on this head unit.
 * Its VolumeReceiver mirrors Android STREAM_MUSIC changes into MCU Domain 2 SYS_VOL.
 *
 * Keep this feature on that same source path. Never intercept/replay steering-wheel keys,
 * and never use Bluetooth-call or navigation streams as the master-volume source.
 */
interface MasterVolumeStream {
    fun currentVolume(): Int
    fun maximumVolume(): Int
    fun setVolume(value: Int)
}

class AndroidMusicMasterVolumeStream(
    private val audioManager: AudioManager
) : MasterVolumeStream {
    override fun currentVolume(): Int =
        audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

    override fun maximumVolume(): Int =
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

    override fun setVolume(value: Int) {
        // Flags=0 avoids opening Android's volume UI; the factory receiver still observes
        // VOLUME_CHANGED_ACTION and mirrors the new value into MCU SYS_VOL.
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
    }
}

/** A narrow MCU boundary keeps the synchronization policy testable without Binder/hardware. */
interface MasterVolumeMcuPort {
    /** Fresh Domain 2 read; null means the MCU read is unavailable. */
    fun readMasterVolume(): Int?

    /** Existing allow-listed SYS_VOL write, including MCU read-back and rollback semantics. */
    suspend fun writeMasterVolumeConfirmed(value: Int): Boolean
}

class MasterVolumeCoordinator(
    private val stream: MasterVolumeStream,
    private val mcu: MasterVolumeMcuPort,
    private val brokerVolume: Flow<Int?>,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onDiagnostic: (level: String, message: String) -> Unit = { _, _ -> }
) {
    companion object {
        private const val FACTORY_MIRROR_SETTLE_MS = 220L
        private const val FACTORY_MIRROR_ATTEMPTS = 5
        private const val BROKER_EVENT_DEBOUNCE_MS = 600L
    }

    // Serialize slider requests, restore reconciliation and delayed broker refreshes. The MCU
    // repository separately serializes Domain 2 writes against EQ/mute/restore operations.
    private val operationMutex = Mutex()

    @Volatile
    private var brokerObserver: Job? = null

    @Synchronized
    fun start() {
        if (brokerObserver?.isActive == true) return
        brokerObserver = scope.launch(ioDispatcher) {
            brokerVolume
                .filterNotNull()
                .distinctUntilChanged()
                .collectLatest {
                    // Factory MainLogic notifies the broker just before its MCU SYS_VOL write.
                    // Debounce repeats, then read MCU. Broker data is a trigger, never the
                    // authoritative value copied back into launcher state.
                    delay(BROKER_EVENT_DEBOUNCE_MS)
                    operationMutex.withLock {
                        if (readMcuVolumeSafely() == null) {
                            onDiagnostic(
                                "WARN",
                                "Broker volume changed but MCU SYS_VOL read-back was unavailable"
                            )
                        }
                    }
                }
        }
    }

    suspend fun setMasterVolume(requested: Int): Boolean = withContext(ioDispatcher) {
        operationMutex.withLock {
            val target = AudioControlPolicy.clampMasterVolume(requested)
            val maximum = readStreamMaximumSafely() ?: return@withLock false
            if (target > maximum) {
                onDiagnostic(
                    "WARN",
                    "STREAM_MUSIC maximum=$maximum cannot represent requested master volume=$target"
                )
                return@withLock false
            }

            val currentStream = readStreamVolumeSafely() ?: return@withLock false
            if (currentStream == target) {
                // AudioManager does not broadcast an unchanged value. Only in this no-op
                // stream branch is a confirmed direct MCU write safe: the factory's source
                // stream already has the requested value and cannot overwrite it as stale.
                val currentMcu = readMcuVolumeSafely() ?: return@withLock false
                if (currentMcu == target) return@withLock true
                val reconciled = mcu.writeMasterVolumeConfirmed(target)
                if (!reconciled) {
                    onDiagnostic(
                        "WARN",
                        "No-op STREAM_MUSIC reconciliation to SYS_VOL=$target was not confirmed"
                    )
                }
                return@withLock reconciled
            }

            try {
                stream.setVolume(target)
            } catch (failure: Exception) {
                onDiagnostic("WARN", "Unable to set STREAM_MUSIC master volume: ${failure.message}")
                return@withLock false
            }

            val appliedStream = readStreamVolumeSafely()
            if (appliedStream != target) {
                onDiagnostic(
                    "WARN",
                    "STREAM_MUSIC did not accept requested master volume=$target; actual=$appliedStream"
                )
                return@withLock false
            }

            // Never fall back to a direct MCU write after a changed stream. A failed factory
            // mirror must remain a failed operation, not recreate the stale-source mismatch.
            awaitFactoryMcuMirror(target)
        }
    }

    /**
     * Called only after MCU restore confirms its snapshot. Align STREAM_MUSIC to restored
     * SYS_VOL so the next factory volume-key press starts from the value shown by the launcher.
     */
    suspend fun synchronizeStreamWithMcu(): Boolean = withContext(ioDispatcher) {
        operationMutex.withLock {
            val target = readMcuVolumeSafely() ?: return@withLock false
            val maximum = readStreamMaximumSafely() ?: return@withLock false
            if (target > maximum) {
                onDiagnostic("WARN", "Restored SYS_VOL=$target exceeds STREAM_MUSIC maximum=$maximum")
                return@withLock false
            }

            val current = readStreamVolumeSafely() ?: return@withLock false
            if (current == target) return@withLock true

            try {
                stream.setVolume(target)
            } catch (failure: Exception) {
                onDiagnostic("WARN", "Unable to align STREAM_MUSIC after MCU restore: ${failure.message}")
                return@withLock false
            }

            val applied = readStreamVolumeSafely()
            if (applied != target) {
                onDiagnostic("WARN", "Restored STREAM_MUSIC mismatch: expected=$target actual=$applied")
                return@withLock false
            }
            awaitFactoryMcuMirror(target)
        }
    }

    private suspend fun awaitFactoryMcuMirror(expected: Int): Boolean {
        repeat(FACTORY_MIRROR_ATTEMPTS) {
            delay(FACTORY_MIRROR_SETTLE_MS)
            if (readMcuVolumeSafely() == expected) return true
        }
        onDiagnostic("WARN", "Factory did not confirm MCU SYS_VOL=$expected after STREAM_MUSIC change")
        return false
    }

    private fun readMcuVolumeSafely(): Int? = try {
        mcu.readMasterVolume()?.let(AudioControlPolicy::clampMasterVolume)
    } catch (failure: Exception) {
        onDiagnostic("WARN", "Fresh MCU SYS_VOL read failed: ${failure.message}")
        null
    }

    private fun readStreamVolumeSafely(): Int? = try {
        stream.currentVolume().takeIf { it >= 0 }
    } catch (failure: Exception) {
        onDiagnostic("WARN", "Unable to read STREAM_MUSIC volume: ${failure.message}")
        null
    }

    private fun readStreamMaximumSafely(): Int? = try {
        stream.maximumVolume().takeIf { it >= 0 }
    } catch (failure: Exception) {
        onDiagnostic("WARN", "Unable to read STREAM_MUSIC maximum: ${failure.message}")
        null
    }
}
