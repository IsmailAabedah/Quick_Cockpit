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
