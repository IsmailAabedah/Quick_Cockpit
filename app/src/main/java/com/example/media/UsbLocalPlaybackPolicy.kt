package com.example.media

import com.example.model.UsbTrackItem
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

/** A selected local track remains valid only while its canonical path is under a mounted USB root. */
internal fun isUsbLocalTrackStillMounted(
    trackPath: String?,
    mountPaths: List<String>
): Boolean = trackPath == null || isCanonicalUsbFileInsideMounts(trackPath, mountPaths)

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

/**
 * Resolve a dashboard/transport step inside the currently selected USB scope. If the current
 * song is outside a newly selected folder, Next enters at its first track and Previous at its
 * last track instead of escaping back into the old queue.
 */
internal fun resolveUsbQueueStepIndex(
    queueSize: Int,
    currentIndex: Int,
    mode: UsbLocalQueueMode,
    delta: Int,
    randomCandidate: Int = 0
): Int? {
    if (queueSize <= 0) return null
    if (currentIndex == -1) {
        if (queueSize == 1) return 0
        return if (mode == UsbLocalQueueMode.SHUFFLE) {
            randomCandidate.coerceIn(0, queueSize - 1)
        } else if (delta >= 0) {
            0
        } else {
            queueSize - 1
        }
    }
    return resolveUsbQueueIndex(queueSize, currentIndex, mode, delta, randomCandidate)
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


/**
 * A local takeover may see 4099 -> 3 when the existing Bluetooth pause handshake
 * explicitly acquires A2DP. Any other source change during preflight belongs to a newer owner.
 */
internal fun isUsbLocalTakeoverSourceStillExpected(
    previousSourceId: Int?,
    currentSourceId: Int?,
    allowConfirmedBluetoothUsbBridge: Boolean = false
): Boolean = when (previousSourceId) {
    null, 15 -> false
    4099 -> currentSourceId == 4099 || currentSourceId == 3 ||
        (allowConfirmedBluetoothUsbBridge && currentSourceId == 1)
    3 -> currentSourceId == 3 ||
        (allowConfirmedBluetoothUsbBridge && currentSourceId == 1)
    else -> currentSourceId == previousSourceId
}

internal fun isConfirmedBluetoothUsbBridge(
    currentSourceId: Int?,
    bluetoothSourceHasFocus: Boolean?,
    usbSourceHasFocus: Boolean?,
    factoryPlaybackStopped: Boolean?
): Boolean =
    currentSourceId == 1 &&
        bluetoothSourceHasFocus == false &&
        usbSourceHasFocus == true &&
        factoryPlaybackStopped == true

internal enum class UsbPageOpenAction {
    ALREADY_OWNED,
    RETAIN_EXISTING_LEASE,
    RESUME_SUSPENDED_SESSION,
    PLAY_SELECTED_FOLDER,
    PLAY_ALL_TRACKS
}

internal fun resolveUsbPageOpenAction(
    ownsLocalSource: Boolean,
    hasLocalSourceReservation: Boolean,
    hasSuspendedSession: Boolean,
    selectedFolderPath: String?
): UsbPageOpenAction = when {
    ownsLocalSource -> UsbPageOpenAction.ALREADY_OWNED
    hasLocalSourceReservation -> UsbPageOpenAction.RETAIN_EXISTING_LEASE
    hasSuspendedSession -> UsbPageOpenAction.RESUME_SUSPENDED_SESSION
    !selectedFolderPath.isNullOrBlank() -> UsbPageOpenAction.PLAY_SELECTED_FOLDER
    else -> UsbPageOpenAction.PLAY_ALL_TRACKS
}

internal data class UsbQueueScope(
    val selectedFolderPath: String?,
    val tracks: List<UsbTrackItem>
)

/**
 * The browser, dashboard transport and page-entry autoplay must resolve the same queue scope.
 * A missing folder on a replaced USB drive is normalized back to All tracks.
 */
internal fun resolveUsbQueueScope(
    tracks: List<UsbTrackItem>,
    selectedFolderPath: String?
): UsbQueueScope {
    val root = selectedFolderPath?.let(::normalizeUsbTrackPath)?.takeIf { it.isNotBlank() }
        ?: return UsbQueueScope(null, tracks)
    val folderTracks = tracks.filter { track ->
        val parent = normalizeUsbTrackPath(resolveUsbTrackFolderPath(track))
        parent == root || parent.startsWith(root.trimEnd('/') + "/")
    }
    return if (folderTracks.isEmpty()) {
        UsbQueueScope(null, tracks)
    } else {
        UsbQueueScope(root, folderTracks)
    }
}

/** The default page queue is the complete mounted library; a selected folder includes descendants. */
internal fun resolveUsbPageOpenQueue(
    tracks: List<UsbTrackItem>,
    selectedFolderPath: String?
): List<UsbTrackItem> = resolveUsbQueueScope(tracks, selectedFolderPath).tracks

/** Resume at the saved position, but avoid starting a decoder at its exact end boundary. */
internal fun resolveUsbResumePosition(positionMs: Long, durationMs: Long): Long {
    val position = positionMs.coerceAtLeast(0L)
    if (durationMs <= 0L) return position
    return position.coerceAtMost((durationMs - 500L).coerceAtLeast(0L))
}

/** Logic source 15 is removed only after a different destination is already selected. */
internal fun shouldReleaseLocalUsbReservationAfterHandoff(
    ownsReservation: Boolean,
    currentSourceId: Int?,
    destinationSourceId: Int?
): Boolean =
    ownsReservation &&
        destinationSourceId != null &&
        destinationSourceId in setOf(0, 1, 2, 3, 11, 12) &&
        currentSourceId == destinationSourceId

/** Only these source IDs represent confirmed non-call Logic destinations. */
internal fun isConfirmedLogicHandoffDestination(
    sourceId: Int?,
    hasFocus: Boolean?
): Boolean = sourceId != null && sourceId in setOf(0, 1, 2, 3, 11, 12) && hasFocus == true

/**
 * Logic SourceHelper keeps its persistent focus for AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK (-3).
 * A permanent GAIN from the local MediaPlayer would revoke Logic's hasFocusById(15).
 */
internal fun localUsbAudioFocusGainHint(): Int =
    android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK


/** Background recovery must not reclaim Logic while Android audio focus belongs to another app. */
internal fun shouldReassertLocalUsbLogicFocus(
    ownsLocalLease: Boolean,
    androidAudioFocusHeld: Boolean,
    vehicleAllowsPlayback: Boolean
): Boolean = ownsLocalLease && androidAudioFocusHeld && vehicleAllowsPlayback


/** A retained local source-15 lease blocks every legacy factory USB or generic media fallback. */
internal fun shouldBlockFactoryUsbFallbackWhileLocalLeaseExists(
    hasLocalSourceReservation: Boolean
): Boolean = hasLocalSourceReservation
