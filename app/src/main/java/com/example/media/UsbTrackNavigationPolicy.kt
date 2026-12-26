package com.example.media

import com.example.model.UsbTrackItem
import java.util.Locale

internal data class UsbPlaybackMetadata(val title: String, val artist: String, val album: String)

internal sealed class UsbTrackResolution {
    data class Match(val index: Int) : UsbTrackResolution()
    object NotFound : UsbTrackResolution()
    object Ambiguous : UsbTrackResolution()
}

internal enum class UsbFactoryPlayMode { LOOP, RANDOM, SINGLE, ORDER, UNKNOWN }

internal sealed class UsbTrackSelectionPlan {
    object AlreadyCurrent : UsbTrackSelectionPlan()
    data class Navigate(val startIndex: Int, val targetIndex: Int, val forward: Boolean, val steps: Int) : UsbTrackSelectionPlan()
    object CurrentTrackUnresolved : UsbTrackSelectionPlan()
    object PlayModeUnavailable : UsbTrackSelectionPlan()
}

private val FACTORY_PERSIA_PATTERN = Regex("[ء-ی]")
private val FACTORY_PERSIA_LETTERS = listOf(
    '\u0621', '\u0627', '\u0622', '\u0623', '\u0628', '\u067e', '\u062a', '\u062b',
    '\u062c', '\u0686', '\u062d', '\u062e', '\u062f', '\u0630', '\u0631', '\u0632',
    '\u0698', '\u0633', '\u0634', '\u0635', '\u0636', '\u0637', '\u0638', '\u0639',
    '\u063a', '\u0641', '\u0642', '\u0643', '\u06a9', '\u06af', '\u0644', '\u0645',
    '\u0646', '\u0648', '\u0624', '\u0647', '\u064a', '\u06cc', '\u0649', '\u0626'
)
private val FACTORY_PERSIA_RANKS = FACTORY_PERSIA_LETTERS.withIndex().associate { it.value to it.index }

internal fun normalizeUsbTrackKey(raw: String): String =
    raw.trim().lowercase(Locale.ROOT).substringAfterLast('/')
        .replace(Regex("\\.(mp3|flac|wav|aac|m4a|ogg|wma|opus|ape)$"), "")
        .replace(Regex("\\s+"), " ")

internal fun normalizeUsbTrackPath(raw: String): String =
    raw.trim().replace('\\', '/').trimEnd('/')

internal fun resolveUsbTrackFolderPath(track: UsbTrackItem): String {
    val parent = normalizeUsbTrackPath(track.parentPath)
    if (parent.isNotBlank()) return parent
    val path = normalizeUsbTrackPath(track.path)
    val slash = path.lastIndexOf('/')
    return if (slash > 0) path.substring(0, slash) else ""
}

internal fun playbackMetadataKey(metadata: UsbPlaybackMetadata): String {
    val title = normalizeUsbTrackKey(metadata.title)
    val artist = normalizeUsbTrackKey(metadata.artist)
    val album = normalizeUsbTrackKey(metadata.album)
    if (title.isBlank() && artist.isBlank() && album.isBlank()) return ""
    return listOf(title, artist, album).joinToString("\u001f")
}

/** Literal port of the active factory PersiaAbsFileComparator audio-file branches. */
internal fun factoryPersiaSortKey(path: String): String = buildString {
    path.forEach { character ->
        val rank = FACTORY_PERSIA_RANKS[character] ?: return@forEach
        if (rank < 10) append('0')
        append(rank)
    }
}

internal fun compareUsbFactoryPlaylistTracks(left: UsbTrackItem, right: UsbTrackItem): Int {
    val leftPersian = FACTORY_PERSIA_PATTERN.containsMatchIn(left.path)
    val rightPersian = FACTORY_PERSIA_PATTERN.containsMatchIn(right.path)
    if (leftPersian && !rightPersian) return -1
    if (!leftPersian && rightPersian) return 1
    if (!leftPersian) return left.name.compareTo(right.name)
    return factoryPersiaSortKey(left.path).compareTo(factoryPersiaSortKey(right.path))
}

internal fun resolveUsbMountPathForTrack(path: String, mountPaths: List<String>): String? {
    val normalizedPath = normalizeUsbTrackPath(path)
    if (normalizedPath.isBlank()) return null
    return mountPaths.map(::normalizeUsbTrackPath)
        .filter { root ->
            root.isNotBlank() && (normalizedPath == root || normalizedPath.startsWith("$root/"))
        }
        .maxByOrNull { it.length }
}

/**
 * The audio table's _id is an integer primary key. Sort by it first to reconstruct scanner
 * insertion order, then apply the factory's stable Collections.sort comparator.
 */
internal fun buildUsbFactoryPlaylist(
    tracks: List<UsbTrackItem>,
    mountPath: String,
    expectedStorageUuid: String? = null
): List<UsbTrackItem> {
    val root = normalizeUsbTrackPath(mountPath)
    if (root.isBlank()) return emptyList()
    return tracks
        .filter { track ->
            resolveUsbMountPathForTrack(track.path, listOf(root)) == root &&
                (expectedStorageUuid.isNullOrBlank() ||
                    track.storageUuid.isBlank() ||
                    track.storageUuid == expectedStorageUuid)
        }
        .sortedBy { it.id }
        .sortedWith(Comparator { left, right -> compareUsbFactoryPlaylistTracks(left, right) })
}

internal fun factoryFallbackStorageUuid(mountPath: String): String =
    normalizeUsbTrackPath(mountPath).replace('/', '_') + "FFFF-FFFF"

internal fun resolveUsbPlaybackTrackCandidates(
    tracks: List<UsbTrackItem>,
    metadata: UsbPlaybackMetadata
): List<Int> {
    val title = normalizeUsbTrackKey(metadata.title)
    if (title.isBlank()) return emptyList()
    var candidates = tracks.indices.filter { index ->
        val track = tracks[index]
        listOf(track.title, track.name, track.path.substringAfterLast('/'))
            .map(::normalizeUsbTrackKey).filter(String::isNotBlank).contains(title)
    }
    if (candidates.isEmpty()) return emptyList()

    val artist = normalizeUsbTrackKey(metadata.artist)
    if (artist.isNotBlank()) {
        val matches = candidates.filter { normalizeUsbTrackKey(tracks[it].artist) == artist }
        candidates = when {
            matches.isNotEmpty() -> matches
            candidates.size == 1 && normalizeUsbTrackKey(tracks[candidates.single()].artist).isBlank() -> candidates
            else -> return emptyList()
        }
    }

    val album = normalizeUsbTrackKey(metadata.album)
    if (album.isNotBlank()) {
        val matches = candidates.filter { normalizeUsbTrackKey(tracks[it].album) == album }
        candidates = when {
            matches.isNotEmpty() -> matches
            candidates.size == 1 && normalizeUsbTrackKey(tracks[candidates.single()].album).isBlank() -> candidates
            else -> return emptyList()
        }
    }
    return candidates
}

internal fun resolveUsbPlaybackTrackIndex(
    tracks: List<UsbTrackItem>,
    metadata: UsbPlaybackMetadata
): UsbTrackResolution {
    val candidates = resolveUsbPlaybackTrackCandidates(tracks, metadata)
    return when (candidates.size) {
        0 -> UsbTrackResolution.NotFound
        1 -> UsbTrackResolution.Match(candidates.single())
        else -> UsbTrackResolution.Ambiguous
    }
}

/**
 * With one mounted USB root, it is the only possible factory queue disk. With multiple roots,
 * current factory metadata must point to candidates on one root, and ID3 UUIDs must not conflict.
 */
internal fun resolveUsbActiveMountPath(
    mountPaths: List<String>,
    tracks: List<UsbTrackItem>,
    currentMetadata: UsbPlaybackMetadata,
    storageUuidsByMount: Map<String, String> = emptyMap()
): String? {
    val mounts = mountPaths.map(::normalizeUsbTrackPath).filter(String::isNotBlank).distinct()
    if (mounts.isEmpty()) return null
    if (mounts.size == 1) return mounts.single()

    val candidateMounts = resolveUsbPlaybackTrackCandidates(tracks, currentMetadata).mapNotNull { index ->
        val track = tracks[index]
        val mount = resolveUsbMountPathForTrack(track.path, mounts) ?: return@mapNotNull null
        val expectedUuid = storageUuidsByMount[mount]
        if (!expectedUuid.isNullOrBlank() && track.storageUuid.isNotBlank() && track.storageUuid != expectedUuid) {
            null
        } else {
            mount
        }
    }.distinct()
    return candidateMounts.singleOrNull()
}

internal fun resolveUsbTrackSelectionPlan(
    orderedTracks: List<UsbTrackItem>,
    currentMetadata: UsbPlaybackMetadata,
    targetIndex: Int,
    playMode: UsbFactoryPlayMode
): UsbTrackSelectionPlan {
    if (orderedTracks.isEmpty() || targetIndex !in orderedTracks.indices) {
        return UsbTrackSelectionPlan.CurrentTrackUnresolved
    }
    val currentIndex = when (val resolution = resolveUsbPlaybackTrackIndex(orderedTracks, currentMetadata)) {
        is UsbTrackResolution.Match -> resolution.index
        UsbTrackResolution.NotFound, UsbTrackResolution.Ambiguous -> return UsbTrackSelectionPlan.CurrentTrackUnresolved
    }
    if (currentIndex == targetIndex) return UsbTrackSelectionPlan.AlreadyCurrent
    if (playMode == UsbFactoryPlayMode.RANDOM || playMode == UsbFactoryPlayMode.UNKNOWN) {
        return UsbTrackSelectionPlan.PlayModeUnavailable
    }

    // Factory PlayListHelper cycles for manual NEXT/PREV in LOOP, SINGLE and ORDER.
    val nextDistance = (targetIndex - currentIndex + orderedTracks.size) % orderedTracks.size
    val previousDistance = (currentIndex - targetIndex + orderedTracks.size) % orderedTracks.size
    return UsbTrackSelectionPlan.Navigate(
        startIndex = currentIndex,
        targetIndex = targetIndex,
        forward = nextDistance <= previousDistance,
        steps = minOf(nextDistance, previousDistance)
    )
}

internal fun resolveUsbTrackIdentityIndex(tracks: List<UsbTrackItem>, requested: UsbTrackItem): Int? {
    val path = normalizeUsbTrackPath(requested.path)
    if (path.isNotBlank()) {
        val matches = tracks.indices.filter { normalizeUsbTrackPath(tracks[it].path) == path }
        if (matches.size == 1) return matches.single()
        if (matches.size > 1) return matches.filter {
            tracks[it].id == requested.id && normalizeUsbTrackKey(tracks[it].name) == normalizeUsbTrackKey(requested.name)
        }.singleOrNull()
        return null
    }
    val name = normalizeUsbTrackKey(requested.name)
    val parent = normalizeUsbTrackPath(requested.parentPath)
    return tracks.indices.filter { i ->
        tracks[i].id == requested.id &&
            normalizeUsbTrackKey(tracks[i].name) == name &&
            normalizeUsbTrackPath(tracks[i].parentPath) == parent
    }.singleOrNull()
}
