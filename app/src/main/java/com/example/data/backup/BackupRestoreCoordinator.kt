package com.example.data.backup

import android.content.Context
import android.system.Os
import android.net.Uri
import androidx.room.withTransaction
import com.example.BuildConfig
import com.example.data.AppDatabase
import com.example.data.TripRepository
import com.example.data.MaintenanceRepository
import com.example.data.NotificationEventRepository
import com.example.data.TpmsHistoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID

class BackupRestoreCoordinator(
    private val context: Context,
    private val database: AppDatabase,
    private val registry: BackupModuleRegistry,
    private val tripRepository: TripRepository,
    private val maintenanceRepository: MaintenanceRepository,
    private val notificationEventRepository: NotificationEventRepository,
    private val tpmsHistoryRepository: TpmsHistoryRepository
) {
    private val operationMutex = Mutex()
    private val storageManager = BackupStorageManager(context)
    private val legacyImporter = LegacyBackupImporter(registry)
    private val journalDirectory = File(context.filesDir, "backup_restore")
    private val journalFile = File(journalDirectory, "restore_journal.json")

    fun availableModules(): List<BackupModule> = registry.all()

    suspend fun createBackup(
        destination: Uri,
        selectedModuleIds: Set<String> = registry.ids()
    ): BackupResult = operationMutex.withLock {
        runCatching {
            recoverPendingRestoreInternal()
            val modules = resolveSelectedModules(selectedModuleIds)
            val createdAt = System.currentTimeMillis()
            val payloads = capturePayloads(modules, createdAt)

            val tempFile = createArchiveFile(payloads, createdAt)
            try {
                validateArchiveFile(tempFile)
                try {
                    val output = context.contentResolver.openOutputStream(destination, "w")
                        ?: throw IllegalStateException("Backup destination is not writable")
                    output.use { sink ->
                        FileInputStream(tempFile).use { source -> source.copyTo(sink) }
                        sink.flush()
                    }

                    context.contentResolver.openInputStream(destination)?.use { input ->
                        val writtenArchive = BackupArchiveCodec.read(input)
                        validateKnownModules(writtenArchive)
                    } ?: throw IllegalStateException("Could not verify the written backup")
                } catch (failure: Throwable) {
                    runCatching {
                        android.provider.DocumentsContract.deleteDocument(context.contentResolver, destination)
                    }
                    throw failure
                }

                val count = payloads.entries.sumOf { (id, pair) ->
                    registry.require(id).recordCount(pair.second)
                }
                BackupResult(
                    success = true,
                    archiveId = FileInputStream(tempFile).use { BackupArchiveCodec.read(it).archiveId },
                    moduleCount = modules.size,
                    recordCount = count
                )
            } finally {
                tempFile.delete()
            }
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            BackupResult(success = false, error = error.message ?: "Backup failed")
        }
    }


    suspend fun createBackup(
        destination: File,
        selectedModuleIds: Set<String> = registry.ids()
    ): BackupResult = operationMutex.withLock {
        runCatching {
            recoverPendingRestoreInternal()
            val modules = resolveSelectedModules(selectedModuleIds)
            val createdAt = System.currentTimeMillis()
            val payloads = capturePayloads(modules, createdAt)
            val parent = destination.absoluteFile.parentFile
                ?: throw IllegalArgumentException("Invalid backup destination")
            val directory = parent.canonicalFile
            if (!directory.isDirectory ||
                !BackupStorageRepository(context).probeWriteAccess(directory)
            ) {
                throw IllegalStateException("Backup destination folder is unavailable or failed its write verification")
            }
            if (!destination.name.endsWith(".qcbak", ignoreCase = true) ||
                destination.exists() || destination.isDirectory
            ) {
                throw IllegalStateException("Backup file already exists or has an invalid name")
            }
            val finalFile = File(directory, destination.name)
            if (finalFile.exists() || finalFile.canonicalFile.parentFile != directory) {
                throw IllegalStateException("Backup destination is not safe")
            }

            val archiveFile = createArchiveFile(payloads, createdAt)
            val pendingFile = File(directory, "." + destination.name + "." + UUID.randomUUID() + ".pending")
            try {
                validateArchiveFile(archiveFile)
                FileOutputStream(pendingFile).use { output ->
                    FileInputStream(archiveFile).use { input -> input.copyTo(output) }
                    output.flush()
                    output.fd.sync()
                }
                validateArchiveFile(pendingFile)
                if (finalFile.exists() || !pendingFile.renameTo(finalFile)) {
                    throw IllegalStateException("Could not safely finalize the backup file")
                }
                try {
                    validateArchiveFile(finalFile)
                } catch (failure: Throwable) {
                    finalFile.delete()
                    throw failure
                }
                val archiveId = FileInputStream(finalFile).use { BackupArchiveCodec.read(it).archiveId }
                BackupResult(
                    success = true,
                    archiveId = archiveId,
                    moduleCount = modules.size,
                    recordCount = modules.sumOf { it.recordCount(payloads.getValue(it.id).second) }
                )
            } finally {
                archiveFile.delete()
                pendingFile.delete()
            }
        }.getOrElse { error ->
            if (error is CancellationException) throw error
            BackupResult(success = false, error = error.message ?: "Backup failed")
        }
    }

    suspend fun createAutomaticBackup(folderUri: Uri, retentionCount: Int): BackupResult = operationMutex.withLock {
        var tempFile: File? = null
        try {
            recoverPendingRestoreInternal()
            val modules = registry.all()
            val createdAt = System.currentTimeMillis()
            val payloads = capturePayloads(modules, createdAt)
            val archiveFile = createArchiveFile(payloads, createdAt)
            tempFile = archiveFile
            validateArchiveFile(archiveFile)
            val archiveId = FileInputStream(archiveFile).use { BackupArchiveCodec.read(it).archiveId }
            storageManager.storeSnapshot(folderUri, archiveFile, retentionCount)
            BackupResult(
                success = true,
                archiveId = archiveId,
                moduleCount = modules.size,
                recordCount = modules.sumOf { it.recordCount(payloads.getValue(it.id).second) }
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            BackupResult(success = false, error = failure.message ?: "Automatic backup failed")
        } finally {
            tempFile?.delete()
        }
    }

    suspend fun createAutomaticBackup(folder: File, retentionCount: Int): BackupResult = operationMutex.withLock {
        var tempFile: File? = null
        try {
            recoverPendingRestoreInternal()
            val modules = registry.all()
            val createdAt = System.currentTimeMillis()
            val payloads = capturePayloads(modules, createdAt)
            val archiveFile = createArchiveFile(payloads, createdAt)
            tempFile = archiveFile
            validateArchiveFile(archiveFile)
            val archiveId = FileInputStream(archiveFile).use { BackupArchiveCodec.read(it).archiveId }
            storageManager.storeSnapshot(folder, archiveFile, retentionCount)
            BackupResult(
                success = true,
                archiveId = archiveId,
                moduleCount = modules.size,
                recordCount = modules.sumOf { it.recordCount(payloads.getValue(it.id).second) }
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            BackupResult(success = false, error = failure.message ?: "Automatic backup failed")
        } finally {
            tempFile?.delete()
        }
    }

    suspend fun previewRestore(source: Uri): BackupPreview = operationMutex.withLock {
        recoverPendingRestoreInternal()
        buildPreview(readArchive(source))
    }

    suspend fun previewRestore(source: File): BackupPreview = operationMutex.withLock {
        recoverPendingRestoreInternal()
        buildPreview(readArchive(source))
    }

    private suspend fun buildPreview(archive: BackupArchive): BackupPreview {
        val known = validateKnownModules(archive)
        val unknown = archive.modulePayloads.keys.filter { registry.get(it) == null }.sorted()
        return BackupPreview(
            archiveId = archive.archiveId,
            createdAtMs = archive.createdAtMs,
            appVersion = archive.appVersion,
            moduleInfos = known,
            unknownModuleIds = unknown,
            warnings = buildList {
                if (unknown.isNotEmpty()) add("Some optional archive modules are not supported by this app version.")
                if (archive.appVersionCode > BuildConfig.VERSION_CODE.toLong()) {
                    add("The archive was created by a newer app version.")
                }
                if ("phone_favorites" in archive.modulePayloads || "manual_contacts" in archive.modulePayloads) {
                    add("The archive contains phone numbers and is not password-encrypted.")
                }
                if ("trips" in archive.modulePayloads || "navigation" in archive.modulePayloads) {
                    add("Trip or saved-destination coordinates may be included.")
                }
                if ("custom_streams" in archive.modulePayloads) {
                    add("Custom stream URLs are included and may contain private access details.")
                }
                if ("settings" in archive.modulePayloads) {
                    add("Custom background image files and Android permission grants are not portable in this archive.")
                }
            }
        )
    }

    suspend fun restore(
        source: Uri,
        selectedModuleIds: Set<String>
    ): RestoreResult = restoreInternal(selectedModuleIds) { readArchive(source) }

    suspend fun restore(
        source: File,
        selectedModuleIds: Set<String>
    ): RestoreResult = restoreInternal(selectedModuleIds) { readArchive(source) }

    private suspend fun restoreInternal(
        selectedModuleIds: Set<String>,
        sourceReader: () -> BackupArchive
    ): RestoreResult = operationMutex.withLock {
        var safetyFile: File? = null
        var restoreStarted = false
        var tripWritesPaused = false
        var maintenanceLockHeld = false
        var eventLockHeld = false
        var tpmsPaused = false
        var selectedModuleIdsForRollback: Set<String> = emptySet()
        try {
            recoverPendingRestoreInternal()
            val archive = sourceReader()
            if (archive.appVersionCode > BuildConfig.VERSION_CODE.toLong()) {
                throw BackupValidationException("This backup was created by a newer app version. Update Quick Cockpit before restoring it.")
            }
            val knownInfos = validateKnownModules(archive)
            val archivedKnownIds = knownInfos.map { it.id }.toSet()
            val selected = if (selectedModuleIds.isEmpty()) archivedKnownIds else selectedModuleIds
            if (selected.isEmpty()) throw BackupValidationException("No restorable modules were selected")
            if (!archivedKnownIds.containsAll(selected)) {
                throw BackupValidationException("The selected data is not present in this archive")
            }
            val modules = resolveSelectedModules(selected)
            val selectedPayloads = modules.associate { it.id to archive.modulePayloads.getValue(it.id) }
            val restoresMaintenance = "maintenance" in selected
            val restoresEvents = "notification_events" in selected || restoresMaintenance
            // Maintenance reconciliation can update its historical event rows. Include those
            // rows in the private rollback snapshot even when the user selected maintenance only.
            val safetyModules = if (restoresMaintenance && "notification_events" !in selected) {
                modules + registry.require("notification_events")
            } else modules
            val safetyModuleIds = safetyModules.mapTo(linkedSetOf()) { it.id }
            selectedModuleIdsForRollback = safetyModuleIds
            if (restoresMaintenance) {
                maintenanceRepository.lockForArchiveRestore()
                maintenanceLockHeld = true
                maintenanceRepository.prepareForArchiveRestore()
            }
            if (restoresEvents) {
                notificationEventRepository.lockForArchiveRestore()
                eventLockHeld = true
            }
            if ("tpms_history" in selected) {
                tpmsHistoryRepository.pauseForArchiveRestore()
                tpmsPaused = true
            }
            if ("trips" in selected) {
                tripRepository.beginArchiveRestore()
                tripWritesPaused = true
            }

            journalDirectory.mkdirs()
            safetyFile = File(journalDirectory, "safety-${UUID.randomUUID()}.qcbak")
            val now = System.currentTimeMillis()
            val safetyPayloads = capturePayloads(safetyModules, now, safetySnapshot = true)
            FileOutputStream(safetyFile).use { out ->
                BackupArchiveCodec.write(
                    ArchiveCloseShieldOutputStream(out),
                    BuildConfig.VERSION_NAME,
                    BuildConfig.VERSION_CODE.toLong(),
                    now,
                    safetyPayloads
                )
                out.fd.sync()
            }
            validateArchiveFile(safetyFile)

            saveJournal(
                phase = "PREPARED",
                snapshotFile = safetyFile.name,
                moduleIds = safetyModuleIds
            )
            saveJournal(
                phase = "APPLYING",
                snapshotFile = safetyFile.name,
                moduleIds = safetyModuleIds
            )
            restoreStarted = true

            applyModules(modules, selectedPayloads)
            saveJournal(
                phase = "VERIFYING",
                snapshotFile = safetyFile.name,
                moduleIds = safetyModuleIds
            )
            verifyRestored(modules, selectedPayloads)
            saveJournal(
                phase = "COMMITTED",
                snapshotFile = safetyFile.name,
                moduleIds = safetyModuleIds
            )
            if (tripWritesPaused) tripRepository.completeArchiveRestore(committed = true)
            tripWritesPaused = false
            cleanupJournal(safetyFile)

            RestoreResult(
                success = true,
                restoredModuleIds = modules.map { it.id },
                restoredRecordCount = modules.sumOf { it.recordCount(selectedPayloads.getValue(it.id)) },
                warnings = buildList {
                    if (archive.unknownModuleIds.isNotEmpty()) {
                        add("Unsupported optional modules were skipped.")
                    }
                }
            )
        } catch (failure: Throwable) {
            val rollbackFile = safetyFile
            if (!restoreStarted || rollbackFile == null || !rollbackFile.exists()) {
                if (tripWritesPaused) {
                    if (runCatching { tripRepository.completeArchiveRestore(committed = false) }.isSuccess) {
                        tripWritesPaused = false
                    }
                }
                rollbackFile?.delete()
                journalFile.delete()
                if (failure is CancellationException) throw failure
                return@withLock RestoreResult(
                    success = false,
                    error = failure.message ?: "Restore validation failed",
                    rollbackSucceeded = null
                )
            }

            val rollback = runCatching {
                saveJournal(
                    phase = "ROLLING_BACK",
                    snapshotFile = rollbackFile.name,
                    moduleIds = selectedModuleIdsForRollback
                )
                val snapshot = FileInputStream(rollbackFile).use { BackupArchiveCodec.read(it) }
                val rollbackModules = resolveSelectedModules(snapshot.modulePayloads.keys)
                validateKnownModules(snapshot)
                applyModules(rollbackModules, snapshot.modulePayloads)
                verifyRestored(rollbackModules, snapshot.modulePayloads, safetySnapshot = true)
            }
            if (rollback.isSuccess) {
                saveJournal(
                    phase = "ROLLED_BACK",
                    snapshotFile = rollbackFile.name,
                    moduleIds = selectedModuleIdsForRollback
                )
                if (tripWritesPaused && runCatching { tripRepository.completeArchiveRestore(committed = false) }.isSuccess) {
                    tripWritesPaused = false
                }
                cleanupJournal(rollbackFile)
            } else {
                saveJournal(
                    phase = "ROLLBACK_FAILED",
                    snapshotFile = rollbackFile.name,
                    moduleIds = selectedModuleIdsForRollback
                )
                if (tripWritesPaused) {
                    if (runCatching { tripRepository.completeArchiveRestore(committed = false) }.isSuccess) {
                        tripWritesPaused = false
                    }
                }
            }
            val failedRestoreResult = RestoreResult(
                success = false,
                error = failure.message ?: "Restore failed",
                rollbackSucceeded = rollback.isSuccess,
                warnings = if (rollback.isFailure) {
                    listOf("The safety snapshot was retained. Recovery will be retried on the next backup operation.")
                } else emptyList()
            )
            if (failure is CancellationException) throw failure
            failedRestoreResult
        } finally {
            if (tripWritesPaused) runCatching { tripRepository.completeArchiveRestore(committed = false) }
            if (tpmsPaused) tpmsHistoryRepository.resumeAfterArchiveRestore()
            if (eventLockHeld) notificationEventRepository.unlockAfterArchiveRestore()
            if (maintenanceLockHeld) maintenanceRepository.unlockAfterArchiveRestore()
        }
    }

    fun hasPendingRecovery(): Boolean = journalFile.exists()

    suspend fun recoverPendingRestore() = operationMutex.withLock {
        recoverPendingRestoreInternal()
    }

    private suspend fun recoverPendingRestoreInternal() {
        if (!journalFile.exists()) return
        val journal = runCatching { JSONObject(journalFile.readText(Charsets.UTF_8)) }.getOrNull()
            ?: throw IllegalStateException("Backup recovery journal is unreadable")
        val phase = journal.optString("phase")
        val snapshotName = journal.optString("snapshotFile")
        if (!snapshotName.matches(Regex("safety-[a-fA-F0-9-]+\\.qcbak"))) {
            throw IllegalStateException("Backup recovery snapshot path is invalid")
        }
        if (phase == "COMMITTED" || phase == "ROLLED_BACK") {
            File(journalDirectory, snapshotName).delete()
            journalFile.delete()
            return
        }
        val snapshotFile = File(journalDirectory, snapshotName)
        if (!snapshotFile.isFile) throw IllegalStateException("Backup recovery snapshot is missing")

        val snapshot = FileInputStream(snapshotFile).use { BackupArchiveCodec.read(it) }
        validateKnownModules(snapshot)
        val modules = resolveSelectedModules(snapshot.modulePayloads.keys)
        val restoresTrips = "trips" in snapshot.modulePayloads
        val restoresMaintenance = "maintenance" in snapshot.modulePayloads
        val restoresEvents = "notification_events" in snapshot.modulePayloads || restoresMaintenance
        val restoresTpms = "tpms_history" in snapshot.modulePayloads
        var maintenanceLockHeld = false
        var eventLockHeld = false
        var tpmsPaused = false
        var tripWritesPaused = false
        try {
            if (restoresMaintenance) {
                maintenanceRepository.lockForArchiveRestore()
                maintenanceLockHeld = true
                maintenanceRepository.prepareForArchiveRestore()
            }
            if (restoresEvents) {
                notificationEventRepository.lockForArchiveRestore()
                eventLockHeld = true
            }
            if (restoresTpms) {
                tpmsHistoryRepository.pauseForArchiveRestore()
                tpmsPaused = true
            }
            if (restoresTrips) {
                tripRepository.beginArchiveRestore()
                tripWritesPaused = true
            }

            saveJournal("ROLLING_BACK", snapshotName, snapshot.modulePayloads.keys)
            applyModules(modules, snapshot.modulePayloads)
            verifyRestored(modules, snapshot.modulePayloads, safetySnapshot = true)
            saveJournal("ROLLED_BACK", snapshotName, snapshot.modulePayloads.keys)
            if (tripWritesPaused) tripRepository.completeArchiveRestore(committed = false)
            tripWritesPaused = false
            cleanupJournal(snapshotFile)
        } finally {
            if (tripWritesPaused) runCatching { tripRepository.completeArchiveRestore(committed = false) }
            if (tpmsPaused) tpmsHistoryRepository.resumeAfterArchiveRestore()
            if (eventLockHeld) notificationEventRepository.unlockAfterArchiveRestore()
            if (maintenanceLockHeld) maintenanceRepository.unlockAfterArchiveRestore()
        }
    }

    private suspend fun capturePayloads(
        modules: List<BackupModule>,
        createdAtMs: Long,
        safetySnapshot: Boolean = false
    ): LinkedHashMap<String, Pair<Int, JSONObject>> {
        if (!safetySnapshot && modules.any { it.id == "trips" }) {
            tripRepository.flushActiveTripForBackup()
        }
        val payloads = LinkedHashMap<String, Pair<Int, JSONObject>>()
        val roomModules = modules.filter { it.restoreGroup == BackupRestoreGroup.ROOM }
        if (roomModules.isNotEmpty()) {
            database.withTransaction {
                roomModules.forEach { module ->
                    val payload = if (safetySnapshot) module.exportSafetyPayload(createdAtMs) else module.exportPayload(createdAtMs)
                    module.validatePayload(payload)
                    payloads[module.id] = module.schemaVersion to payload
                }
            }
        }
        modules.filter { it.restoreGroup != BackupRestoreGroup.ROOM }.forEach { module ->
            val payload = if (safetySnapshot) module.exportSafetyPayload(createdAtMs) else module.exportPayload(createdAtMs)
            module.validatePayload(payload)
            payloads[module.id] = module.schemaVersion to payload
        }
        return payloads
    }
    private suspend fun applyModules(
        modules: List<BackupModule>,
        payloads: Map<String, JSONObject>
    ) {
        modules.forEach { module -> module.beforeRestore(payloads.getValue(module.id)) }
        val roomModules = modules.filter { it.restoreGroup == BackupRestoreGroup.ROOM }
        if (roomModules.isNotEmpty()) {
            database.withTransaction {
                roomModules.forEach { module ->
                    module.restorePayload(payloads.getValue(module.id))
                }
            }
            roomModules.forEach { module -> module.afterRestore(payloads.getValue(module.id)) }
        }
        modules.filter { it.restoreGroup != BackupRestoreGroup.ROOM }.forEach { module ->
            module.restorePayload(payloads.getValue(module.id))
            module.afterRestore(payloads.getValue(module.id))
        }
    }

    private suspend fun verifyRestored(
        modules: List<BackupModule>,
        sourcePayloads: Map<String, JSONObject>,
        safetySnapshot: Boolean = false
    ) {
        modules.forEach { module ->
            val now = System.currentTimeMillis()
            val actual = if (safetySnapshot) module.exportSafetyPayload(now) else module.exportPayload(now)
            module.validatePayload(actual)
            val expectedCount = module.recordCount(sourcePayloads.getValue(module.id))
            val actualCount = module.recordCount(actual)
            if (expectedCount != actualCount || !module.verifyPayload(sourcePayloads.getValue(module.id), actual)) {
                throw IllegalStateException("Restore verification failed for ${module.id}: expected $expectedCount records, found $actualCount")
            }
        }
    }

    private suspend fun createArchiveFile(
        payloads: Map<String, Pair<Int, JSONObject>>,
        createdAtMs: Long
    ): File {
        val directory = File(context.cacheDir, "backup_archive").apply { mkdirs() }
        val file = File(directory, "export-${UUID.randomUUID()}.qcbak")
        try {
            FileOutputStream(file).use { output ->
                BackupArchiveCodec.write(
                    ArchiveCloseShieldOutputStream(output),
                    BuildConfig.VERSION_NAME,
                    BuildConfig.VERSION_CODE.toLong(),
                    createdAtMs,
                    payloads
                )
                output.fd.sync()
            }
            return file
        } catch (failure: Throwable) {
            file.delete()
            throw failure
        }
    }

    private suspend fun validateArchiveFile(file: File) {
        FileInputStream(file).use { input ->
            val archive = BackupArchiveCodec.read(input)
            validateKnownModules(archive)
        }
    }

    private fun readArchive(uri: Uri): BackupArchive {
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Could not open the selected backup file")
        val archive = input.use { legacyImporter.read(it) }
        val unknown = archive.modulePayloads.keys.filter { registry.get(it) == null }.sorted()
        return archive.copy(unknownModuleIds = unknown)
    }

    private fun readArchive(file: File): BackupArchive {
        if (!file.isFile || !file.canRead()) {
            throw IllegalStateException("The selected backup file is unavailable")
        }
        if (file.length() > BackupArchiveCodec.MAX_ARCHIVE_BYTES) {
            throw BackupValidationException("The selected backup file is too large")
        }
        val archive = FileInputStream(file).use { legacyImporter.read(it) }
        val unknown = archive.modulePayloads.keys.filter { registry.get(it) == null }.sorted()
        return archive.copy(unknownModuleIds = unknown)
    }

    private suspend fun validateKnownModules(archive: BackupArchive): List<BackupModuleInfo> {
        val known = mutableListOf<BackupModuleInfo>()
        archive.moduleInfos.forEach { info ->
            val module = registry.get(info.id) ?: return@forEach
            if (module.schemaVersion != info.schemaVersion) {
                throw BackupValidationException("Unsupported schema version for ${info.id}")
            }
            val payload = archive.modulePayloads.getValue(info.id)
            module.validatePayload(payload)
            val actualCount = module.recordCount(payload)
            if (actualCount != info.recordCount) {
                throw BackupValidationException("Record count mismatch for ${info.id}")
            }
            known += info
        }
        return known
    }

    private fun resolveSelectedModules(ids: Set<String>): List<BackupModule> {
        if (ids.isEmpty()) throw BackupValidationException("No backup modules selected")
        return ids.sorted().map { registry.require(it) }
    }

    private fun saveJournal(phase: String, snapshotFile: String, moduleIds: Set<String>) {
        journalDirectory.mkdirs()
        val json = JSONObject()
            .put("phase", phase)
            .put("snapshotFile", snapshotFile)
            .put("moduleIds", JSONArray(moduleIds.sorted()))
            .put("updatedAtMs", System.currentTimeMillis())
        val temp = File(journalDirectory, "restore_journal.tmp")
        try {
            FileOutputStream(temp).use { output ->
                output.write(json.toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            // Same-directory rename atomically replaces the previous journal.
            Os.rename(temp.absolutePath, journalFile.absolutePath)
        } catch (failure: Throwable) {
            temp.delete()
            throw IllegalStateException("Could not commit restore journal", failure)
        }
    }

    private fun cleanupJournal(snapshotFile: File?) {
        snapshotFile?.delete()
        journalFile.delete()
        journalDirectory.listFiles()
            ?.filter { it.name.startsWith("safety-") && it.name.endsWith(".qcbak") }
            ?.forEach { it.delete() }
    }
}
