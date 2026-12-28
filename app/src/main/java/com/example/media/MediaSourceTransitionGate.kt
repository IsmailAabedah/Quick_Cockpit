package com.example.media

import kotlinx.coroutines.sync.Mutex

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
