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
        // DocumentsContract.getTreeDocumentId was added after API 23. The tree document ID
        // is the second path segment in the persisted SAF tree URI on the supported APIs.
        val treeDocumentId = treeUri.pathSegments.getOrNull(1)
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Invalid backup folder")
        require(treeDocumentId.isNotBlank()) { "Invalid backup folder" }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocumentId)
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val fileName = "QuickCockpit-Auto-Backup-$timestamp.qcbak"
        val created = DocumentsContract.createDocument(
            context.contentResolver,
            parentUri,
            "application/octet-stream",
            fileName
        ) ?: throw IllegalStateException("Could not create an archive in the selected folder")

        try {
            val output = context.contentResolver.openOutputStream(created, "w")
                ?: throw IllegalStateException("Backup file is not writable")
            output.use { sink ->
                FileInputStream(archiveFile).use { source -> source.copyTo(sink) }
                sink.flush()
            }
            context.contentResolver.openInputStream(created)?.use { input ->
                BackupArchiveCodec.read(input)
            } ?: throw IllegalStateException("Could not verify the saved archive")
        } catch (failure: Throwable) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, created) }
            throw failure
        }

        pruneSnapshots(treeUri, treeDocumentId, retentionCount.coerceIn(5, 20))
        return created
    }

    private fun pruneSnapshots(treeUri: Uri, treeDocumentId: String, retentionCount: Int) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocumentId)
        val snapshots = mutableListOf<Pair<String, String>>()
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
                    if (name.startsWith(FILE_PREFIX) && name.endsWith(".qcbak")) {
                        snapshots += name to id
                    }
                }
            }
        }
        val validSnapshots = mutableListOf<Pair<String, String>>()
        val invalidSnapshots = mutableListOf<String>()
        snapshots.forEach { (name, documentId) ->
            val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
            val valid = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BackupArchiveCodec.read(input)
                } ?: throw IllegalStateException("Backup snapshot is unreadable")
            }.isSuccess
            if (valid) validSnapshots += name to documentId else invalidSnapshots += documentId
        }
        // Remove only incomplete Quick Cockpit automatic snapshots. Manual archives are kept.
        invalidSnapshots.forEach { documentId ->
            val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId)
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
        }
        validSnapshots.sortedByDescending { it.first }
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
