package com.example.media

import com.example.model.UsbTrackItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.util.ArrayDeque

data class UsbLocalLibraryState(
    val tracks: List<UsbTrackItem> = emptyList(),
    val isScanning: Boolean = false,
    val isReady: Boolean = false,
    val scannedRoots: List<String> = emptyList(),
    val scanError: String? = null
)

/**
 * Independent, read-only file-system index for removable USB volumes.
 *
 * The OEM ContentProvider is used only as an optional ID3/UUID metadata source. The list of playable
 * files is discovered from the mounted file system, so an item missing from the factory playlist
 * can still be played by Quick Cockpit. The OEM service is never commanded by this repository.
 */
class UsbLocalLibraryRepository(
    private val factoryUsbRepository: UsbMediaRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val _state = MutableStateFlow(UsbLocalLibraryState())
    val state: StateFlow<UsbLocalLibraryState> = _state.asStateFlow()

    @Volatile private var started = false
    private var mountScanJob: Job? = null
    private var metadataJob: Job? = null
    private var refreshJob: Job? = null
    private val scanMutex = Mutex()

    fun start() {
        if (started) return
        started = true

        mountScanJob = scope.launch(ioDispatcher) {
            factoryUsbRepository.state
                .map { state -> state.mountPaths.distinct() }
                .distinctUntilChanged()
                .collectLatest { roots -> scanAndPublish(roots) }
        }

        metadataJob = scope.launch(ioDispatcher) {
            factoryUsbRepository.state
                .map { state -> state.tracks }
                .distinctUntilChanged()
                .collect { providerTracks ->
                    val latest = _state.value
                    if (latest.isReady && latest.tracks.isNotEmpty()) {
                        _state.value = latest.copy(
                            tracks = mergeUsbLocalTrackMetadata(latest.tracks, providerTracks)
                        )
                    }
                }
        }
    }

    /** Re-scan after storage permission is granted or when the user explicitly refreshes USB. */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch(ioDispatcher) {
            scanAndPublish(factoryUsbRepository.state.value.mountPaths.distinct())
        }
    }

    /** Refresh the currently mounted roots and return only after the local index is published. */
    suspend fun refreshAndAwait(): UsbLocalLibraryState {
        val roots = factoryUsbRepository.state.value.mountPaths.distinct()
        scanAndPublish(roots)
        return _state.value
    }

    private suspend fun scanAndPublish(roots: List<String>) = scanMutex.withLock {
        _state.value = UsbLocalLibraryState(
            isScanning = roots.isNotEmpty(),
            isReady = roots.isEmpty(),
            scannedRoots = roots
        )
        if (roots.isEmpty()) return@withLock

        val result: Result<List<UsbTrackItem>> = try {
            Result.success(scanUsbAudioFiles(roots, factoryUsbRepository.state.value.tracks))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            Result.failure(failure)
        }
        val latestMounts = factoryUsbRepository.state.value.mountPaths.distinct()
        if (latestMounts != roots) return@withLock
        val enrichedTracks = mergeUsbLocalTrackMetadata(
            result.getOrDefault(emptyList()),
            factoryUsbRepository.state.value.tracks
        )

        _state.value = UsbLocalLibraryState(
            tracks = enrichedTracks,
            isScanning = false,
            isReady = true,
            scannedRoots = roots,
            scanError = result.exceptionOrNull()?.message
        )
    }

    fun stop() {
        mountScanJob?.cancel()
        mountScanJob = null
        metadataJob?.cancel()
        metadataJob = null
        refreshJob?.cancel()
        refreshJob = null
        started = false
        _state.value = UsbLocalLibraryState()
    }
}

/**
 * Testable scanner used only by the local index. It deliberately avoids following links outside
 * a mounted root, tracks visited canonical directories to prevent cycles, and checks cancellation
 * while walking large USB volumes.
 */
internal suspend fun scanUsbAudioFiles(
    mountPaths: List<String>,
    providerTracks: List<UsbTrackItem>
): List<UsbTrackItem> {
    val providerByPath = providerTracks.mapNotNull { track ->
        val canonical = runCatching { File(track.path).canonicalPath }.getOrNull() ?: return@mapNotNull null
        canonical to track
    }.toMap()

    val discovered = LinkedHashMap<String, UsbTrackItem>()
    val supportedExtensions = setOf(
        "mp3", "flac", "wav", "aac", "m4a", "ogg", "wma", "opus", "ape", "amr", "3gp"
    )

    for (mountPath in mountPaths.distinct()) {
        currentCoroutineContext().ensureActive()
        val root = runCatching { File(mountPath).canonicalFile }.getOrNull() ?: continue
        if (!root.isDirectory || !root.canRead()) continue
        val rootPath = root.path.trimEnd(File.separatorChar)
        val queue = ArrayDeque<File>()
        val visitedDirectories = HashSet<String>()
        queue.add(root)

        while (queue.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val directory = queue.removeFirst()
            val canonicalDirectory = runCatching { directory.canonicalFile }.getOrNull() ?: continue
            val canonicalDirectoryPath = canonicalDirectory.path
            if (!canonicalDirectory.isDirectory || !canonicalDirectory.canRead()) continue
            if (canonicalDirectoryPath != rootPath &&
                !canonicalDirectoryPath.startsWith(rootPath + File.separator)
            ) continue
            if (!visitedDirectories.add(canonicalDirectoryPath)) continue

            val children = runCatching { canonicalDirectory.listFiles() }.getOrNull() ?: continue
            for (child in children) {
                currentCoroutineContext().ensureActive()
                val canonicalChild = runCatching { child.canonicalFile }.getOrNull() ?: continue
                val childPath = canonicalChild.path
                if (!childPath.startsWith(rootPath + File.separator)) continue

                if (canonicalChild.isDirectory) {
                    if (canonicalChild.canRead()) queue.addLast(canonicalChild)
                    continue
                }
                if (!canonicalChild.isFile || !canonicalChild.canRead() || canonicalChild.length() <= 0L) continue
                if (canonicalChild.extension.lowercase() !in supportedExtensions) continue

                val provider = providerByPath[childPath]
                val name = canonicalChild.name
                discovered[childPath] = UsbTrackItem(
                    id = stableUsbPathId(childPath),
                    path = childPath,
                    name = name,
                    parentPath = canonicalChild.parentFile?.path.orEmpty(),
                    title = provider?.title?.takeIf { it.isNotBlank() }
                        ?: name.substringBeforeLast('.').ifBlank { name },
                    artist = provider?.artist.orEmpty(),
                    album = provider?.album.orEmpty(),
                    storageUuid = provider?.storageUuid.orEmpty()
                )
            }
        }
    }

    return discovered.values.sortedWith(Comparator(::compareUsbFactoryPlaylistTracks))
}

internal fun mergeUsbLocalTrackMetadata(
    localTracks: List<UsbTrackItem>,
    providerTracks: List<UsbTrackItem>
): List<UsbTrackItem> {
    if (localTracks.isEmpty() || providerTracks.isEmpty()) return localTracks
    val metadata = providerTracks.mapNotNull { track ->
        runCatching { File(track.path).canonicalPath }.getOrNull()?.let { it to track }
    }.toMap()
    return localTracks.map { local ->
        val provider = metadata[local.path] ?: return@map local
        local.copy(
            title = provider.title.takeIf { it.isNotBlank() } ?: local.title,
            artist = provider.artist,
            album = provider.album,
            storageUuid = provider.storageUuid
        )
    }
}

private fun stableUsbPathId(path: String): Long {
    var hash = 1_469_598_103_934_665_603L
    path.forEach { character ->
        hash = (hash xor character.code.toLong()) * 1_099_511_628_211L
    }
    return hash
}
