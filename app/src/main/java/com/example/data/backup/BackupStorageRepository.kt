package com.example.data.backup

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

enum class BackupFileBrowserMode {
    SAVE_FILE,
    RESTORE_FILE,
    SELECT_AUTO_BACKUP_FOLDER
}

data class BackupLocation(
    val rootId: String,
    val relativePath: String
) {
    init {
        require(rootId.matches(Regex("[a-z][a-z0-9_]{1,31}"))) { "Invalid backup storage root" }
        require(relativePath.length <= 2048) { "Backup folder path is too long" }
        require(!relativePath.startsWith("/") && !relativePath.startsWith("\\")) {
            "Backup folder path must be relative"
        }
        require(relativePath.split('/', '\\').none { it == ".." || it == "." }) {
            "Backup folder path contains an invalid segment"
        }
    }
}

data class BackupStorageRoot(
    val id: String,
    val label: String,
    val directory: File,
    val isAppPrivate: Boolean
)

data class BackupStorageEntry(
    val file: File,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val modifiedAtMs: Long
)

/**
 * Storage access exclusively for backup/restore.
 *
 * This repository is intentionally independent from UsbMediaRepository: it does not inspect,
 * mount, eject, or change any media/audio state. USB roots are re-resolved by stable IDs each
 * time so an unplugged volume is reported as unavailable instead of silently switching targets.
 */
class BackupStorageRepository(context: Context) {
    private val appContext = context.applicationContext

    fun roots(): List<BackupStorageRoot> {
        val result = mutableListOf<BackupStorageRoot>()
        val sharedAccessGranted = Build.VERSION.SDK_INT <= 28 &&
            (appContext.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED)

        if (sharedAccessGranted) {
            val shared = Environment.getExternalStorageDirectory()
            addRoot(result, BackupStorageRoot("internal", "Internal storage", shared, false))

            val usb1 = File("/storage/udisk1")
            val usb2 = File("/storage/udisk2")
            if (isMountedStorageRoot(usb1)) {
                addRoot(result, BackupStorageRoot("usb1", "USB 1", usb1, false))
            }
            if (isMountedStorageRoot(usb2)) {
                addRoot(result, BackupStorageRoot("usb2", "USB 2", usb2, false))
            }
        }

        val privateRoot = File(appContext.filesDir, "backup_browser")
        if (!privateRoot.exists()) privateRoot.mkdirs()
        addRoot(result, BackupStorageRoot("app_private", "App-private storage", privateRoot, true))
        return result.distinctBy { runCatching { it.directory.canonicalPath }.getOrDefault(it.directory.absolutePath) }
    }

    private fun isMountedStorageRoot(directory: File): Boolean {
        val candidatePaths = listOfNotNull(
            directory.absolutePath,
            runCatching { directory.canonicalPath }.getOrNull()
        ).map { it.trimEnd(File.separatorChar) }.distinct()
        val platformState = runCatching {
            Environment.getExternalStorageState(directory)
        }.getOrNull()
        if (platformState == Environment.MEDIA_MOUNTED ||
            platformState == Environment.MEDIA_MOUNTED_READ_ONLY
        ) return true

        // Some Android 7 head-unit ROMs expose USB disks as mount points rather than
        // StorageManager volumes. Check both the visible path and its canonical target:
        // the visible /storage path may be a symlink to /mnt/media_rw/<volume-id>.
        return runCatching {
            File("/proc/mounts").useLines { lines ->
                lines.any { line ->
                    val fields = line.trim().split(Regex("\\s+"))
                    val mountTarget = fields.getOrNull(1)
                        ?.replace("\\040", " ")
                        ?.replace("\\011", "\t")
                        ?.replace("\\134", "\\")
                    candidatePaths.any { path ->
                        mountTarget == path || mountTarget?.startsWith(path + File.separator) == true
                    }
                }
            }
        }.getOrDefault(false)
    }

    private fun addRoot(target: MutableList<BackupStorageRoot>, root: BackupStorageRoot) {
        if (!root.directory.exists() || !root.directory.isDirectory) return
        val canonical = runCatching { root.directory.canonicalFile }.getOrNull() ?: return
        if (!canonical.isDirectory || !canonical.canRead()) return
        if (target.none { existing ->
                runCatching { existing.directory.canonicalPath == canonical.path }.getOrDefault(false)
            }) {
            target += root.copy(directory = canonical)
        }
    }

    fun resolveDirectory(rootId: String, relativePath: String): File {
        val root = roots().firstOrNull { it.id == rootId }
            ?: throw IllegalStateException("The selected storage volume is unavailable")
        val canonicalRoot = root.directory.canonicalFile
        var resolved = canonicalRoot
        val normalized = relativePath.replace('\\', '/')
        if (normalized.isNotBlank()) {
            val segments = normalized.split('/')
            if (segments.any { it.isBlank() || it == "." || it == ".." }) {
                throw SecurityException("Invalid backup folder path")
            }
            segments.forEach { segment -> resolved = File(resolved, segment) }
        }
        val canonicalTarget = resolved.canonicalFile
        if (!isPathWithin(canonicalRoot, canonicalTarget) || !canonicalTarget.isDirectory) {
            throw SecurityException("The selected folder is outside its storage root or is unavailable")
        }
        if (!canonicalTarget.canRead()) throw IllegalStateException("The selected folder cannot be read")
        return canonicalTarget
    }

    fun locationFor(rootId: String, directory: File): BackupLocation {
        val root = roots().firstOrNull { it.id == rootId }
            ?: throw IllegalStateException("The selected storage volume is unavailable")
        val canonicalRoot = root.directory.canonicalFile
        val canonicalDirectory = directory.canonicalFile
        if (!canonicalDirectory.isDirectory || !isPathWithin(canonicalRoot, canonicalDirectory)) {
            throw SecurityException("The selected folder is outside its storage root")
        }
        val rootPath = canonicalRoot.path.trimEnd(File.separatorChar)
        val relative = if (canonicalDirectory.path == rootPath) {
            ""
        } else {
            canonicalDirectory.path.removePrefix(rootPath + File.separator).replace(File.separatorChar, '/')
        }
        return BackupLocation(rootId = root.id, relativePath = relative)
    }

    fun listEntries(rootId: String, relativePath: String): List<BackupStorageEntry> {
        val directory = resolveDirectory(rootId, relativePath)
        val canonicalRoot = roots().first { it.id == rootId }.directory.canonicalFile
        val children = directory.listFiles()
            ?: throw IllegalStateException("The selected folder cannot be listed")
        return children.asSequence()
            .filter { child ->
                !child.name.startsWith(".") &&
                    !(child.isDirectory && child.name in setOf("Android", "LOST.DIR", "System Volume Information", "\$RECYCLE.BIN")) &&
                    runCatching { child.canonicalFile }.getOrNull()?.let { canonicalChild ->
                        canonicalChild.path == child.absoluteFile.path &&
                            isPathWithin(canonicalRoot, canonicalChild)
                    } == true &&
                    (child.isDirectory || (child.isFile && isSupportedBackupFile(child)))
            }
            .map { child ->
                BackupStorageEntry(
                    file = child,
                    isDirectory = child.isDirectory,
                    sizeBytes = if (child.isFile) child.length() else 0L,
                    modifiedAtMs = child.lastModified()
                )
            }
            .sortedWith(compareBy<BackupStorageEntry> { !it.isDirectory }.thenBy { it.file.name.lowercase() })
            .toList()
    }

    fun probeWriteAccess(directory: File): Boolean {
        return runCatching {
            val canonical = directory.canonicalFile
            if (!canonical.isDirectory || !canonical.canWrite()) return@runCatching false
            val probe = File.createTempFile("qcb-probe-", ".tmp", canonical)
            var verified = false
            try {
                val expected = "quick-cockpit-storage-probe".toByteArray(Charsets.UTF_8)
                FileOutputStream(probe).use { output ->
                    output.write(expected)
                    output.fd.sync()
                }
                val actual = FileInputStream(probe).use { it.readBytes() }
                verified = actual.contentEquals(expected)
            } finally {
                val removed = !probe.exists() || probe.delete()
                if (!removed) verified = false
            }
            verified
        }.getOrDefault(false)
    }

    fun createManualBackupFile(directory: File, requestedName: String): File {
        val canonicalDirectory = directory.canonicalFile
        if (!canonicalDirectory.isDirectory || !canonicalDirectory.canRead()) {
            throw IllegalStateException("The selected folder is unavailable")
        }
        if (!probeWriteAccess(canonicalDirectory)) {
            throw IllegalStateException("The selected folder is not writable")
        }
        val safeName = sanitizeBackupFileName(requestedName)
        val destination = File(canonicalDirectory, safeName)
        if (!isPathWithin(canonicalDirectory, destination.canonicalFile) ||
            destination.exists() || destination.isDirectory
        ) {
            throw IllegalStateException("A file with this name already exists")
        }
        return destination
    }

    /**
     * Creates one child folder under an already-resolved backup directory.
     *
     * The requested name is treated as a single path segment, never as a relative path.
     * The resulting directory is re-resolved through the selected storage root and write-
     * verified before it is returned to the browser.
     */
    fun createDirectory(rootId: String, parentRelativePath: String, requestedName: String): File {
        val name = requestedName.trim()
        require(name.isNotEmpty()) { "Folder name cannot be empty" }
        require(name.length <= 64) { "Folder name is too long" }
        require(name != "." && name != ".." && !name.startsWith(".")) {
            "Folder name is not allowed"
        }
        require(name.none { it == '/' || it == '\\\\' || it.code < 0x20 || it.code == 0x7f }) {
            "Folder name must be a single path segment"
        }
        require(name.trimEnd('.', ' ') == name) { "Folder name cannot end with a dot or space" }

        val parent = resolveDirectory(rootId, parentRelativePath)
        if (!probeWriteAccess(parent)) {
            throw IllegalStateException("The selected folder is not writable")
        }

        val canonicalParent = parent.canonicalFile
        val target = File(canonicalParent, name)
        if (!isPathWithin(canonicalParent, target.canonicalFile) || target.exists()) {
            throw IllegalStateException("A folder with this name already exists or the path is unsafe")
        }
        if (!target.mkdir()) {
            throw IllegalStateException("Could not create the new folder")
        }

        val verified = runCatching {
            val canonicalTarget = target.canonicalFile
            canonicalTarget.isDirectory &&
                canonicalTarget.parentFile == canonicalParent &&
                isPathWithin(canonicalParent, canonicalTarget) &&
                locationFor(rootId, canonicalTarget).relativePath.isNotEmpty() &&
                probeWriteAccess(canonicalTarget)
        }.getOrDefault(false)

        if (!verified) {
            val removed = !target.exists() || target.delete()
            if (!removed) {
                throw IllegalStateException("The new folder could not be verified or safely removed")
            }
            throw IllegalStateException("The new folder failed its read/write verification")
        }
        return target.canonicalFile
    }

    fun isAppPrivateRoot(rootId: String): Boolean =
        roots().firstOrNull { it.id == rootId }?.isAppPrivate == true

    companion object {
        internal fun isPathWithin(root: File, candidate: File): Boolean {
            val rootPath = runCatching { root.canonicalPath }.getOrNull() ?: return false
            val candidatePath = runCatching { candidate.canonicalPath }.getOrNull() ?: return false
            return candidatePath == rootPath || candidatePath.startsWith(rootPath.trimEnd(File.separatorChar) + File.separator)
        }

        internal fun sanitizeBackupFileName(value: String): String {
            var name = value.trim()
                .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
                .replace(Regex("\\s+"), " ")
                .trim('.', ' ')
                .take(100)
            if (name.isBlank()) name = "QuickCockpit-Backup"
            while (name.endsWith(".qcbak", ignoreCase = true)) {
                name = name.dropLast(6)
            }
            val extension = name.substringAfterLast('.', "")
            if (extension.equals("zip", true) || extension.equals("json", true)) {
                name = name.dropLast(extension.length + 1)
            }
            name = name.trim('.', ' ').ifBlank { "QuickCockpit-Backup" }
            return name + ".qcbak"
        }

        internal fun isSupportedBackupFile(file: File): Boolean =
            file.isFile && file.name.substringAfterLast('.', "").lowercase() in setOf("qcbak", "zip", "json")
    }
}
