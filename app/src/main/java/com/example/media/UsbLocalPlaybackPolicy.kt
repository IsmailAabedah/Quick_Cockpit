package com.example.media

/**
 * The local player may run only when all independently sampled ownership signals agree.
 * Source 15 by itself is not proof that Quick Cockpit owns audio.
 */
internal fun isUsbLocalPlaybackOwnershipConfirmed(
    sourceId: Int?,
    hasSourceFocus: Boolean?,
    factoryPlaybackStopped: Boolean?,
    factoryServiceBound: Boolean
): Boolean =
    factoryServiceBound &&
        sourceId == 15 &&
        hasSourceFocus == true &&
        factoryPlaybackStopped == true
