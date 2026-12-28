package com.example.media

import java.io.File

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

/**
 * Resolve a file through canonical paths and require it to remain inside a mounted USB root.
 * This rejects traversal and symlinks that escape the removable volume.
 */
internal fun isCanonicalUsbFileInsideMounts(path: String, mountPaths: List<String>): Boolean {
    val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return false
    return mountPaths.any { rawRoot ->
        val root = runCatching { File(rawRoot).canonicalFile }.getOrNull() ?: return@any false
        file.path.startsWith(root.path.trimEnd(File.separatorChar) + File.separator)
    }
}

/**
 * Source 15 is never an idle fallback: it is an externally reserved source and must not trigger
 * automatic restoration of the factory USB player.
 */
internal fun isLogicSourceEligibleForFactoryUsbRecovery(sourceId: Int): Boolean =
    sourceId == 4096 || sourceId == -1 || sourceId == 4099

/** Local USB audio must yield immediately to a phone call or reverse-camera state. */
internal fun isUsbPlaybackAllowedDuringVehicleState(
    callActive: Boolean,
    inReverse: Boolean?
): Boolean = !callActive && inReverse == false

/** Cycles the app-owned queue mode without touching the factory player's private play mode. */
internal fun nextUsbQueueMode(current: UsbLocalQueueMode): UsbLocalQueueMode =
    when (current) {
        UsbLocalQueueMode.ORDER -> UsbLocalQueueMode.REPEAT_ALL
        UsbLocalQueueMode.REPEAT_ALL -> UsbLocalQueueMode.REPEAT_ONE
        UsbLocalQueueMode.REPEAT_ONE -> UsbLocalQueueMode.SHUFFLE
        UsbLocalQueueMode.SHUFFLE -> UsbLocalQueueMode.ORDER
    }

/** Resolves a manual queue step. Shuffle never returns the currently playing item when possible. */
internal fun resolveUsbQueueIndex(
    queueSize: Int,
    currentIndex: Int,
    mode: UsbLocalQueueMode,
    delta: Int,
    randomCandidate: Int = 0
): Int? {
    if (queueSize <= 0 || currentIndex !in 0 until queueSize) return null
    if (queueSize == 1) return 0
    if (mode == UsbLocalQueueMode.SHUFFLE) {
        val candidate = randomCandidate.coerceIn(0, queueSize - 2)
        return if (candidate >= currentIndex) candidate + 1 else candidate
    }
    return (currentIndex + delta + queueSize) % queueSize
}

/** Order mode ends naturally at its last item; the other modes continue/repeat. */
internal fun shouldStopAfterUsbQueueCompletion(
    mode: UsbLocalQueueMode,
    currentIndex: Int,
    queueSize: Int
): Boolean = mode == UsbLocalQueueMode.ORDER && queueSize > 0 && currentIndex >= queueSize - 1

internal fun shouldStartPreparedUsbTrack(desiredPlayback: Boolean, focusBlocked: Boolean): Boolean =
    desiredPlayback && !focusBlocked

internal fun shouldDuckUsbPlayback(
    ownsLocalSession: Boolean,
    wantsPlayback: Boolean,
    focusBlocked: Boolean
): Boolean = ownsLocalSession && wantsPlayback && !focusBlocked

/** MediaPlayer volume is linear; 0.20 yields to navigation prompts while keeping music audible. */
internal fun usbLocalPlaybackFocusVolume(duckedByFocus: Boolean): Float =
    if (duckedByFocus) 0.20f else 1.0f

/**
 * A non-local source-15 session must not be adopted by Quick Cockpit from the numeric source ID
 * alone. The local controller may continue an already established ownership session.
 */
internal fun canClaimUsbLocalPlaybackSource(
    previousSourceId: Int?,
    alreadyLocalOwner: Boolean
): Boolean = alreadyLocalOwner || (previousSourceId != null && previousSourceId != 15)


/** Roll back a source-15 reservation requested by this transaction while it is still current. */
internal fun shouldRollbackUsbLocalSourceReservation(
    previousSourceId: Int?,
    currentSourceId: Int?
): Boolean =
    previousSourceId != null &&
        previousSourceId != 15 &&
        currentSourceId == 15

/** Local USB requires a recent, authoritative stopped observation when Bluetooth owns the source. */
internal fun canHandOffBluetoothToLocalUsb(
    bluetoothSourceActive: Boolean,
    authoritativeStopped: Boolean
): Boolean = !bluetoothSourceActive || authoritativeStopped


/** Reassert OEM PAUSE only while the local request still owns source 15 and the factory resumed. */
internal fun shouldReassertFactoryUsbPauseDuringLocalOwnershipWait(
    logicSourceId: Int?,
    factoryPlaybackStopped: Boolean?,
    vehicleAllowsPlayback: Boolean,
    requestCurrent: Boolean
): Boolean =
    requestCurrent &&
        vehicleAllowsPlayback &&
        logicSourceId == 15 &&
        factoryPlaybackStopped == false
