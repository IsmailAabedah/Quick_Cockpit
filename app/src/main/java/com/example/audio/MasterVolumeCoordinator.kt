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
 * Factory MainLogic uses Android STREAM_MUSIC as the starting value for physical master-volume
 * keys. Keep that value synchronized with MCU Domain 2 SYS_VOL, but do not depend on the factory
 * app's asynchronous volume receiver being the only writer.
 *
 * The slider changes and verifies STREAM_MUSIC first, then confirms SYS_VOL through the existing
 * allow-listed MCU transaction if the factory receiver has not already mirrored the same value.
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
        // Flags=0 avoids opening Android's volume UI. The factory receiver may mirror this value,
        // but the coordinator also performs a confirmed MCU reconciliation when needed.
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
                    // Factory MainLogic notifies the broker as part of its volume-key path.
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

            val previousStream = readStreamVolumeSafely() ?: return@withLock false
            if (previousStream == target) {
                // Android does not broadcast an unchanged stream value. Reconcile MCU explicitly
                // when its fresh read differs; this is also safe because the wheel's baseline
                // already equals the requested value.
                val confirmed = ensureMcuVolume(target)
                if (confirmed && readStreamVolumeSafely() == target) return@withLock true

                val actualMcu = readMcuVolumeSafely()
                restoreStreamBaseline(previousStream, maximum, actualMcu)
                onDiagnostic(
                    "WARN",
                    "No-op master-volume reconciliation to SYS_VOL=$target was not confirmed"
                )
                return@withLock false
            }

            // The factory steering-wheel path reads STREAM_MUSIC. It must be changed and verified
            // before any MCU write, otherwise the next wheel press can reuse the old baseline.
            try {
                stream.setVolume(target)
            } catch (failure: Exception) {
                onDiagnostic("WARN", "Unable to set STREAM_MUSIC master volume: ${failure.message}")
                return@withLock false
            }

            val appliedStream = readStreamVolumeSafely()
            if (appliedStream != target) {
                restoreStreamBaseline(previousStream, maximum, null)
                onDiagnostic(
                    "WARN",
                    "STREAM_MUSIC did not accept requested master volume=$target; actual=$appliedStream"
                )
                return@withLock false
            }

            // The OEM receiver may already have written this exact value to SYS_VOL. If not,
            // use the existing confirmed MCU write. Both paths write the same target, so an
            // asynchronous factory mirror cannot reinstate a stale, different value.
            val mcuConfirmed = ensureMcuVolume(target)
            if (mcuConfirmed && readStreamVolumeSafely() == target) return@withLock true

            // Never leave the wheel's Android baseline at a value that differs from the live MCU
            // after a failed transaction. Prefer the fresh MCU value; if that read is unavailable,
            // restore the pre-operation stream value.
            val actualMcu = readMcuVolumeSafely()
            restoreStreamBaseline(previousStream, maximum, actualMcu)
            onDiagnostic(
                "WARN",
                "Master-volume change was not confirmed by MCU SYS_VOL=$target; STREAM_MUSIC was reconciled to its prior confirmed baseline"
            )
            false
        }
    }

    /**
     * Called only after MCU restore confirms its snapshot. Align STREAM_MUSIC to restored SYS_VOL.
     * If the factory receiver does not mirror the stream change, the initial MCU snapshot is
     * already authoritative and is re-confirmed through the existing SYS_VOL write transaction.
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
            if (current != target) {
                try {
                    stream.setVolume(target)
                } catch (failure: Exception) {
                    onDiagnostic("WARN", "Unable to align STREAM_MUSIC after MCU restore: ${failure.message}")
                    return@withLock false
                }
                val applied = readStreamVolumeSafely()
                if (applied != target) {
                    restoreStreamBaseline(current, maximum, target)
                    onDiagnostic(
                        "WARN",
                        "Restored STREAM_MUSIC mismatch: expected=$target actual=$applied"
                    )
                    return@withLock false
                }
            }

            val mcuConfirmed = ensureMcuVolume(target)
            val streamConfirmed = readStreamVolumeSafely() == target
            if (mcuConfirmed && streamConfirmed) return@withLock true

            val actualMcu = readMcuVolumeSafely()
            restoreStreamBaseline(target, maximum, actualMcu)
            onDiagnostic(
                "WARN",
                "Restored master volume could not be confirmed across STREAM_MUSIC and MCU SYS_VOL"
            )
            false
        }
    }

    /**
     * Confirm an MCU value either because it is already present (the OEM receiver mirrored it)
     * or through the same allow-listed, read-back-verified transaction used elsewhere in audio.
     */
    private suspend fun ensureMcuVolume(expected: Int): Boolean {
        if (readMcuVolumeSafely() == expected) return true

        val writeConfirmed = try {
            mcu.writeMasterVolumeConfirmed(expected)
        } catch (failure: Exception) {
            onDiagnostic("WARN", "Confirmed MCU SYS_VOL write failed: ${failure.message}")
            false
        }
        if (writeConfirmed) return true

        // A transport can report an uncertain write even though the value reached the MCU.
        // Accept it only when a new Domain 2 read confirms the exact requested value.
        return readMcuVolumeSafely() == expected
    }

    private fun restoreStreamBaseline(
        previousStream: Int,
        maximum: Int,
        preferredMcuValue: Int?
    ) {
        val restoreValue = preferredMcuValue?.takeIf { it in 0..maximum }
            ?: previousStream.takeIf { it in 0..maximum }
            ?: return
        if (readStreamVolumeSafely() == restoreValue) return

        try {
            stream.setVolume(restoreValue)
        } catch (failure: Exception) {
            onDiagnostic("WARN", "Unable to restore STREAM_MUSIC baseline=$restoreValue: ${failure.message}")
            return
        }

        if (readStreamVolumeSafely() != restoreValue) {
            onDiagnostic("WARN", "STREAM_MUSIC baseline restore was not confirmed: expected=$restoreValue")
        }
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
