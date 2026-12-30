package com.example.media

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Delivers Android audio-focus callbacks in arrival order. Independent launches on Dispatchers.IO
 * can let a later GAIN acquire the player mutex before an earlier transient LOSS.
 */
internal class UsbAudioFocusEventDispatcher(
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher,
    private val onFailure: (Throwable) -> Unit = {},
    private val handle: suspend (Int) -> Unit
) {
    private val events = Channel<Int>(Channel.UNLIMITED)
    init {
        scope.launch(dispatcher) {
            for (event in events) {
                try {
                    handle(event)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Throwable) {
                    onFailure(failure)
                }
            }
        }
    }
    fun dispatch(change: Int) { events.trySend(change) }
}
