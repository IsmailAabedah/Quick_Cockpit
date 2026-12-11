package com.example.data.backup

import android.app.job.JobInfo
import android.os.Build
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class BackupSettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun destinationUri(): Uri? =
        prefs.getString(KEY_DESTINATION_URI, null)?.let { runCatching { Uri.parse(it) }.getOrNull() }

    fun isAutoBackupEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_ENABLED, false)

    fun retentionCount(): Int = prefs.getInt(KEY_RETENTION_COUNT, DEFAULT_RETENTION).coerceIn(5, 20)

    fun lastBackupAtMs(): Long = prefs.getLong(KEY_LAST_BACKUP_AT, 0L)

    fun setDestination(uri: Uri) {
        require(uri.scheme == "content" && uri.pathSegments.size >= 2 &&
            uri.pathSegments[0] == "tree" && uri.pathSegments[1].isNotBlank()
        ) { "Choose a folder using the system folder picker" }
        appContext.contentResolver.takePersistableUriPermission(
            uri,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        prefs.edit().putString(KEY_DESTINATION_URI, uri.toString()).apply()
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_ENABLED, enabled).apply()
    }

    fun setRetentionCount(count: Int) {
        require(count in setOf(5, 10, 20)) { "Retention must be 5, 10, or 20" }
        prefs.edit().putInt(KEY_RETENTION_COUNT, count).apply()
    }

    fun recordBackupSuccess(timestampMs: Long) {
        prefs.edit().putLong(KEY_LAST_BACKUP_AT, timestampMs).apply()
    }

    companion object {
        private const val PREFS_NAME = "quick_cockpit_backup_settings"
        private const val KEY_DESTINATION_URI = "destination_tree_uri"
        private const val KEY_AUTO_ENABLED = "auto_backup_enabled"
        private const val KEY_RETENTION_COUNT = "retention_count"
        private const val KEY_LAST_BACKUP_AT = "last_backup_at_ms"
        private const val DEFAULT_RETENTION = 10
    }
}

class BackupScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val jobScheduler =
        appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler

    fun refreshSchedule(settings: BackupSettingsStore) {
        if (!settings.isAutoBackupEnabled() || settings.destinationUri() == null) {
            jobScheduler.cancel(PERIODIC_JOB_ID)
            jobScheduler.cancel(CHANGED_JOB_ID)
            return
        }
        val component = ComponentName(appContext, BackupAutoJobService::class.java)
        val periodicBuilder = JobInfo.Builder(PERIODIC_JOB_ID, component)
            .setPeriodic(TimeUnit.DAYS.toMillis(1))
            .setRequiresCharging(true)
            .setBackoffCriteria(TimeUnit.MINUTES.toMillis(15), JobInfo.BACKOFF_POLICY_EXPONENTIAL)
        // Persisted jobs require API 24; API 23 is rescheduled when the app starts.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            periodicBuilder.setPersisted(true)
        }
        val periodic = periodicBuilder.build()
        jobScheduler.schedule(periodic)
    }

    fun scheduleAfterImportantChange(settings: BackupSettingsStore) {
        if (!settings.isAutoBackupEnabled() || settings.destinationUri() == null) return
        val component = ComponentName(appContext, BackupAutoJobService::class.java)
        val changed = JobInfo.Builder(CHANGED_JOB_ID, component)
            .setPersisted(true)
            .setRequiresCharging(true)
            .setMinimumLatency(TimeUnit.MINUTES.toMillis(15))
            .setOverrideDeadline(TimeUnit.HOURS.toMillis(1))
            .setBackoffCriteria(TimeUnit.MINUTES.toMillis(15), JobInfo.BACKOFF_POLICY_EXPONENTIAL)
            .build()
        jobScheduler.schedule(changed)
    }

    companion object {
        private const val PERIODIC_JOB_ID = 24061
        private const val CHANGED_JOB_ID = 24062
    }
}

class BackupStorageManager(private val context: Context) {
    fun storeSnapshot(treeUri: Uri, archiveFile: File, retentionCount: Int): Uri {
        require(treeUri.scheme == "content" && treeUri.pathSegments.size >= 2 &&
            treeUri.pathSegments[0] == "tree"
        ) { "Invalid backup folder" }
        val treeDocumentId = treeUri.pathSegments.getOrNull(1)
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Invalid backup folder")
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocumentId)
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val finalName = "$FILE_PREFIX$timestamp.qcbak"
        val pendingName = "$FILE_PREFIX$timestamp.pending"
        val pending = DocumentsContract.createDocument(
            context.contentResolver,
            parentUri,
            "application/octet-stream",
            pendingName
        ) ?: throw IllegalStateException("Could not create a temporary archive in the selected folder")

        var pendingNeedsDelete = true
        val committed = try {
            writeAndVerify(pending, archiveFile)
            val renamed = runCatching {
                DocumentsContract.renameDocument(context.contentResolver, pending, finalName)
            }.getOrNull()
            if (renamed != null) {
                // renameDocument returns the same document under its final name. The old URI
                // must never be deleted after this point because it may address this same item.
                pendingNeedsDelete = false
                renamed
            } else {
                // Some USB document providers do not support rename. In that case, copy
                // into the final name and verify it before exposing it as a retained backup.
                val finalDocument = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    "application/octet-stream",
                    finalName
                ) ?: throw IllegalStateException("Could not finalize the automatic archive")
                try {
                    writeAndVerify(finalDocument, archiveFile)
                    finalDocument
                } catch (failure: Throwable) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, finalDocument) }
                    throw failure
                }
            }
        } catch (failure: Throwable) {
            if (pendingNeedsDelete) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, pending) }
            }
            throw failure
        }

        // In the copy fallback the pending file remains after the final archive is verified.
        if (pendingNeedsDelete) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, pending) }
        }
        pruneSnapshots(treeUri, treeDocumentId, retentionCount.coerceIn(5, 20))
        return committed
    }

    private fun writeAndVerify(destination: Uri, archiveFile: File) {
        val output = context.contentResolver.openOutputStream(destination, "w")
            ?: throw IllegalStateException("Backup destination is not writable")
        output.use { sink ->
            FileInputStream(archiveFile).use { source -> source.copyTo(sink) }
            sink.flush()
        }
        context.contentResolver.openInputStream(destination)?.use { input ->
            BackupArchiveCodec.read(input)
        } ?: throw IllegalStateException("Could not verify the saved archive")
    }

    private fun pruneSnapshots(treeUri: Uri, treeDocumentId: String, retentionCount: Int) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocumentId)
        val snapshots = mutableListOf<Pair<String, String>>()
        val stalePending = mutableListOf<Pair<String, String>>()
        context.contentResolver.query(
            childrenUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME
            ),
            null,
            null,
            null
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (idIndex >= 0 && nameIndex >= 0) {
                while (cursor.moveToNext()) {
                    val id = cursor.getString(idIndex) ?: continue
                    val name = cursor.getString(nameIndex) ?: continue
                    when {
                        name.startsWith(FILE_PREFIX) && name.endsWith(".qcbak") ->
                            snapshots += name to id
                        name.startsWith(FILE_PREFIX) && name.endsWith(".pending") ->
                            stalePending += name to id
                    }
                }
            }
        }

        // A pending/final pair is possible only during the provider fallback or after a
        // power loss while finalizing. Verify only that matching pair, not all historical files.
        val incompleteIds = mutableSetOf<String>()
        stalePending.forEach { (pendingName, pendingId) ->
            val finalName = pendingName.removeSuffix(".pending") + ".qcbak"
            val matchingFinal = snapshots.firstOrNull { it.first == finalName }
            if (matchingFinal != null) {
                val finalUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, matchingFinal.second)
                val finalIsValid = runCatching {
                    context.contentResolver.openInputStream(finalUri)?.use { input ->
                        BackupArchiveCodec.read(input)
                    } ?: throw IllegalStateException("Final archive is unreadable")
                }.isSuccess
                if (!finalIsValid) {
                    incompleteIds += matchingFinal.second
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, finalUri) }
                }
            }
            val pendingUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, pendingId)
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, pendingUri) }
        }

        // Only finalized archives are counted. The new archive is verified before finalizing;
        // do not decompress every historical 50-100 MB archive on each run.
        snapshots.filterNot { it.second in incompleteIds }.sortedByDescending { it.first }
            .drop(retentionCount)
            .forEach { (_, documentId) ->
                val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            }
    }

    companion object {
        private const val FILE_PREFIX = "QuickCockpit-Auto-Backup-"
    }
}

class BackupAutoJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runningJobs = ConcurrentHashMap<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as? com.example.QuickCockpitApplication ?: run {
            jobFinished(params, true)
            return false
        }
        val job = serviceScope.launch(start = CoroutineStart.LAZY) {
            try {
                val settings = app.backupSettingsStore
                val destination = settings.destinationUri()
                if (!settings.isAutoBackupEnabled() || destination == null) {
                    jobFinished(params, false)
                    return@launch
                }
                val result = app.backupRestoreCoordinator.createAutomaticBackup(
                    destination,
                    settings.retentionCount()
                )
                if (result.success) {
                    settings.recordBackupSuccess(System.currentTimeMillis())
                    jobFinished(params, false)
                } else {
                    jobFinished(params, true)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                jobFinished(params, true)
            } finally {
                runningJobs.remove(params.jobId)
            }
        }
        runningJobs[params.jobId] = job
        job.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        runningJobs.remove(params.jobId)?.cancel()
        return true
    }

    override fun onDestroy() {
        runningJobs.values.forEach { it.cancel() }
        runningJobs.clear()
        serviceScope.coroutineContext[Job]?.cancel()
        super.onDestroy()
    }
}
