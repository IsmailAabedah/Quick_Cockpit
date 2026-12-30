package com.example.media

import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.atomic.AtomicLong

/**
 * Serializes local USB acquisition with factory-app launches and launcher source handoffs.
 * Hold the gate across the complete suspendable transaction, not a fire-and-forget request.
 */
class MediaSourceTransitionGate {
    private val mutex = Mutex()

    suspend fun <T> withLock(block: suspend () -> T): T {
        mutex.lock()
        try {
            return block()
        } finally {
            mutex.unlock()
        }
    }
}


/** Invalidates slow pre-gate work when the user makes a newer source/playback request. */
internal class MediaSourceIntentCounter {
    private val sequence = AtomicLong(0L)
    fun beginIntent(): Long = sequence.incrementAndGet()
    fun currentIntent(): Long = sequence.get()
    fun isCurrent(intent: Long): Boolean = sequence.get() == intent
}
