package com.example.media

import com.example.model.UsbTrackItem
import java.util.Locale

internal data class UsbPlaybackMetadata(val title: String, val artist: String, val album: String)
internal sealed class UsbTrackResolution {
    data class Match(val index: Int) : UsbTrackResolution()
    object NotFound : UsbTrackResolution()
    object Ambiguous : UsbTrackResolution()
}
internal fun normalizeUsbTrackKey(raw: String): String =
    raw.trim().lowercase(Locale.ROOT).substringAfterLast('/')
        .replace(Regex("\\.(mp3|flac|wav|aac|m4a|ogg|wma|opus|ape)$"), "")
        .replace(Regex("\\s+"), " ")
internal fun normalizeUsbTrackPath(raw: String): String =
    raw.trim().replace('\\', '/').trimEnd('/')
internal fun resolveUsbTrackFolderPath(track: UsbTrackItem): String {
    val parent = track.parentPath.trim().replace('\\', '/').trimEnd('/')
    if (parent.isNotBlank()) return parent
    val path = track.path.trim().replace('\\', '/').trimEnd('/')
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
internal fun resolveUsbPlaybackTrackIndex(tracks: List<UsbTrackItem>, metadata: UsbPlaybackMetadata): UsbTrackResolution {
    val title = normalizeUsbTrackKey(metadata.title)
    if (title.isBlank()) return UsbTrackResolution.NotFound
    var candidates = tracks.indices.filter { index ->
        val track = tracks[index]
        listOf(track.title, track.name, track.path.substringAfterLast('/'))
            .map(::normalizeUsbTrackKey).filter(String::isNotBlank).contains(title)
    }
    if (candidates.isEmpty()) return UsbTrackResolution.NotFound
    val artist = normalizeUsbTrackKey(metadata.artist)
    if (artist.isNotBlank()) {
        val matches = candidates.filter { normalizeUsbTrackKey(tracks[it].artist) == artist }
        candidates = when {
            matches.isNotEmpty() -> matches
            candidates.size == 1 && normalizeUsbTrackKey(tracks[candidates.single()].artist).isBlank() -> candidates
            else -> return UsbTrackResolution.NotFound
        }
    }
    val album = normalizeUsbTrackKey(metadata.album)
    if (album.isNotBlank()) {
        val matches = candidates.filter { normalizeUsbTrackKey(tracks[it].album) == album }
        candidates = when {
            matches.isNotEmpty() -> matches
            candidates.size == 1 && normalizeUsbTrackKey(tracks[candidates.single()].album).isBlank() -> candidates
            else -> return UsbTrackResolution.NotFound
        }
    }
    return when (candidates.size) {
        0 -> UsbTrackResolution.NotFound
        1 -> UsbTrackResolution.Match(candidates.single())
        else -> UsbTrackResolution.Ambiguous
    }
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
        tracks[i].id == requested.id && normalizeUsbTrackKey(tracks[i].name) == name &&
            normalizeUsbTrackPath(tracks[i].parentPath) == parent
    }.singleOrNull()
}
