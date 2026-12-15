package com.example.vehicle

import android.content.Context
import android.os.Build
import com.example.model.AdapterDiagnosticInfo
import com.example.model.AdapterHealth
import com.example.model.CapabilityConfidence
import com.example.model.DiagnosticLogEntry
import com.example.model.RawCanFrameDebug
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Centralized, privacy-safe diagnostics store with rotating persistent file logging,
 * crash capture, sanitized TXT/JSON/ZIP export, and optional direct USB flash export.
 * Never logs VIN, TUID, hardware serials, contacts, or credentials.
 */
class DiagnosticCenter {
    companion object {
        const val MAX_MEMORY_LOGS = 300
        const val MAX_FILE_BYTES = 256 * 1024L
        const val MAX_ROTATED_FILES = 3
        const val LOG_DIR_NAME = "diagnostics_logs"
    }

    private val _adapters = MutableStateFlow<Map<String, AdapterDiagnosticInfo>>(emptyMap())
    val adapters: StateFlow<Map<String, AdapterDiagnosticInfo>> = _adapters.asStateFlow()

    private val _logs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val logs: StateFlow<List<DiagnosticLogEntry>> = _logs.asStateFlow()

    private val _rawFrames = MutableStateFlow<Map<Int, RawCanFrameDebug>>(emptyMap())
    val rawFrames: StateFlow<Map<Int, RawCanFrameDebug>> = _rawFrames.asStateFlow()

    private val _fileLoggingEnabled = MutableStateFlow(true)
    val fileLoggingEnabled: StateFlow<Boolean> = _fileLoggingEnabled.asStateFlow()

    private val _logFileCountAndBytes = MutableStateFlow(0 to 0L)
    val logFileCountAndBytes: StateFlow<Pair<Int, Long>> = _logFileCountAndBytes.asStateFlow()

    private val fileLock = Any()
    private var logDir: File? = null
    private var appMetadata: Map<String, String> = emptyMap()

    fun attachContext(context: Context, appVersion: String = "", packageName: String = "") {
        val dir = File(context.filesDir, LOG_DIR_NAME)
        attachLogDirectory(dir)
        val dm = context.resources.displayMetrics
        appMetadata = mapOf(
            "packageName" to packageName.ifBlank { context.packageName },
            "appVersion" to appVersion.ifBlank { "1.0" },
            "manufacturer" to Build.MANUFACTURER,
            "brand" to Build.BRAND,
            "model" to Build.MODEL,
            "device" to Build.DEVICE,
            "hardware" to Build.HARDWARE,
            "androidRelease" to Build.VERSION.RELEASE,
            "sdkInt" to Build.VERSION.SDK_INT.toString(),
            "abis" to Build.SUPPORTED_ABIS.joinToString(","),
            "screenPx" to "${dm.widthPixels}x${dm.heightPixels} (${dm.densityDpi}dpi)"
        )
        loadRecentFromFiles()
        log("DiagnosticCenter", "INFO", "Session started on ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT}, ${dm.widthPixels}x${dm.heightPixels})")
    }

    /**
     * Allows pure JVM tests to supply a temporary folder without requiring Android Context.
     */
    fun attachLogDirectory(dir: File) {
        synchronized(fileLock) {
            if (!dir.exists()) dir.mkdirs()
            logDir = dir
            updateFileStatsLocked()
        }
    }

    fun setFileLoggingEnabled(enabled: Boolean) {
        _fileLoggingEnabled.value = enabled
        log("DiagnosticCenter", "INFO", "Persistent file logging=${if (enabled) "ON" else "OFF"}")
    }

    fun updateAdapter(
        id: String,
        name: String,
        activeRoute: String,
        confidence: CapabilityConfidence,
        health: AdapterHealth,
        lastError: String? = null,
        details: String = ""
    ) {
        val info = AdapterDiagnosticInfo(
            id = id,
            name = name,
            activeRoute = activeRoute,
            confidence = confidence,
            health = health,
            lastUpdatedMs = System.currentTimeMillis(),
            lastError = lastError?.let { sanitize(it) },
            details = sanitize(details)
        )
        _adapters.update { it + (id to info) }
    }

    fun log(component: String, level: String, message: String) {
        val cleanMsg = sanitize(message)
        val entry = DiagnosticLogEntry(
            timestampMs = System.currentTimeMillis(),
            component = component,
            level = level,
            message = cleanMsg
        )
        _logs.update { current ->
            (listOf(entry) + current).take(MAX_MEMORY_LOGS)
        }
        if (_fileLoggingEnabled.value) {
            appendToRotatingFile(entry)
        }
    }

    fun recordUnhandledException(thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val trace = sanitize(sw.toString().take(3000))
        val entry = DiagnosticLogEntry(
            timestampMs = System.currentTimeMillis(),
            component = "CrashHandler(${thread.name})",
            level = "FATAL",
            message = trace
        )
        _logs.update { current -> (listOf(entry) + current).take(MAX_MEMORY_LOGS) }
        appendToRotatingFile(entry)
    }

    fun recordRawFrame(moduleType: Int, frameId: Int, bytes: ByteArray, timestampMs: Long) {
        val hex = bytes.joinToString(" ") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }
        _rawFrames.update {
            it + (frameId to RawCanFrameDebug(moduleType, frameId, hex, timestampMs))
        }
    }

    fun clearLogs(): Boolean {
        _logs.value = emptyList()
        return synchronized(fileLock) {
            val dir = logDir ?: return@synchronized true
            var allDeleted = true
            for (i in 0 until MAX_ROTATED_FILES) {
                val file = File(dir, "diag_log_$i.txt")
                if (file.exists() && !file.delete()) {
                    allDeleted = false
                }
            }
            updateFileStatsLocked()
            allDeleted && (0 until MAX_ROTATED_FILES).none { File(dir, "diag_log_$it.txt").exists() }
        }
    }

    fun buildSanitizedExportText(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("=== Quick Cockpit Diagnostic Export (Privacy-Sanitized) ===")
        sb.appendLine("Exported: ${fmt.format(Date())}")
        if (appMetadata.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("-- Device & Build Metadata --")
            appMetadata.forEach { (k, v) -> sb.appendLine("$k=$v") }
        }
        sb.appendLine()
        sb.appendLine("-- Adapters --")
        _adapters.value.values.sortedBy { it.name }.forEach { a ->
            sb.appendLine("[${a.health}] ${a.name} | Route=${a.activeRoute} | Confidence=${a.confidence} | Err=${a.lastError ?: "none"} | ${a.details}")
        }
        sb.appendLine()
        sb.appendLine("-- Latest CAN Frames --")
        _rawFrames.value.values.sortedBy { it.frameId }.forEach { f ->
            sb.appendLine("Mod ${f.moduleType} Frame ${f.frameId}: ${f.hexPayload}")
        }
        sb.appendLine()
        sb.appendLine("-- In-Memory Log Tail --")
        _logs.value.forEach { l ->
            sb.appendLine("${fmt.format(Date(l.timestampMs))} [${l.level}] ${l.component}: ${l.message}")
        }
        val persistedTail = readPersistedLogsCombined()
        if (persistedTail.isNotBlank()) {
            sb.appendLine()
            sb.appendLine("-- Persisted Rotating Log Tail --")
            sb.appendLine(persistedTail.takeLast(32_000))
        }
        return sb.toString()
    }

    fun buildSanitizedJsonReport(): String {
        val root = JSONObject()
        root.put("exportedAtMs", System.currentTimeMillis())
        root.put("privacySanitized", true)
        root.put("metadata", JSONObject(appMetadata))

        val adaptersArr = JSONArray()
        _adapters.value.values.sortedBy { it.name }.forEach { a ->
            adaptersArr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("name", a.name)
                    put("route", a.activeRoute)
                    put("confidence", a.confidence.name)
                    put("health", a.health.name)
                    put("lastUpdatedMs", a.lastUpdatedMs)
                    put("lastError", a.lastError ?: JSONObject.NULL)
                    put("details", a.details)
                }
            )
        }
        root.put("adapters", adaptersArr)

        val framesArr = JSONArray()
        _rawFrames.value.values.sortedBy { it.frameId }.forEach { f ->
            framesArr.put(
                JSONObject().apply {
                    put("module", f.moduleType)
                    put("frameId", f.frameId)
                    put("hex", f.hexPayload)
                    put("timestampMs", f.timestampMs)
                }
            )
        }
        root.put("canFrames", framesArr)

        val logsArr = JSONArray()
        _logs.value.forEach { l ->
            logsArr.put(
                JSONObject().apply {
                    put("ts", l.timestampMs)
                    put("level", l.level)
                    put("component", l.component)
                    put("message", l.message)
                }
            )
        }
        root.put("logs", logsArr)
        return root.toString(2)
    }

    fun exportReportZip(outputDir: File, fileName: String? = null): File? {
        return try {
            if (!outputDir.exists()) outputDir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(outputDir, fileName ?: "quick_cockpit_diagnostics_$stamp.zip")
            ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
                zip.putNextEntry(ZipEntry("diagnostics_report.txt"))
                zip.write(buildSanitizedExportText().toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("diagnostics_report.json"))
                zip.write(buildSanitizedJsonReport().toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                synchronized(fileLock) {
                    val dir = logDir
                    if (dir != null && dir.exists()) {
                        for (i in 0 until MAX_ROTATED_FILES) {
                            val f = File(dir, "diag_log_$i.txt")
                            if (f.exists() && f.length() > 0L) {
                                zip.putNextEntry(ZipEntry("logs/${f.name}"))
                                f.inputStream().use { it.copyTo(zip) }
                                zip.closeEntry()
                            }
                        }
                    }
                }
            }
            outFile
        } catch (t: Throwable) {
            log("DiagnosticCenter", "ERROR", "ZIP export failed: ${t.message}")
            null
        }
    }

    fun exportToUsbFlash(candidateRoots: List<String> = listOf("/storage/udisk1", "/storage/udisk2", "/mnt/usb_storage", "/mnt/udisk")): Result<String> {
        val targetMount = candidateRoots.map { File(it) }.firstOrNull { dir ->
            try {
                dir.exists() && dir.isDirectory && dir.canWrite()
            } catch (_: Throwable) {
                false
            }
        } ?: return Result.failure(IllegalStateException("No writable USB flash drive detected"))

        val exportFolder = File(targetMount, "QuickCockpitDiagnostics")
        val exportedZip = exportReportZip(exportFolder)
            ?: return Result.failure(IllegalStateException("Unable to write ZIP to ${exportFolder.absolutePath}"))
        log("DiagnosticCenter", "INFO", "Diagnostics ZIP exported to USB: ${exportedZip.name}")
        return Result.success(exportedZip.absolutePath)
    }

    private fun appendToRotatingFile(entry: DiagnosticLogEntry) {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val line = "${fmt.format(Date(entry.timestampMs))} [${entry.level}] ${entry.component}: ${entry.message}\n"
        synchronized(fileLock) {
            val dir = logDir ?: return
            try {
                if (!dir.exists()) dir.mkdirs()
                val active = File(dir, "diag_log_0.txt")
                if (active.exists() && active.length() + line.length > MAX_FILE_BYTES) {
                    rotateFilesLocked(dir)
                }
                active.appendText(line, Charsets.UTF_8)
                updateFileStatsLocked()
            } catch (_: Throwable) {
            }
        }
    }

    private fun rotateFilesLocked(dir: File) {
        val oldest = File(dir, "diag_log_${MAX_ROTATED_FILES - 1}.txt")
        if (oldest.exists()) oldest.delete()
        for (i in (MAX_ROTATED_FILES - 2) downTo 0) {
            val src = File(dir, "diag_log_$i.txt")
            val dst = File(dir, "diag_log_${i + 1}.txt")
            if (src.exists()) {
                src.renameTo(dst)
            }
        }
    }

    private fun loadRecentFromFiles() {
        val combined = readPersistedLogsCombined()
        if (combined.isBlank()) return
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val parsed = combined.lineSequence()
            .filter { it.isNotBlank() }
            .toList()
            .takeLast(80)
            .reversed()
            .mapNotNull { line ->
                val bracketStart = line.indexOf('[')
                val bracketEnd = line.indexOf(']', bracketStart + 1)
                val colonIdx = line.indexOf(": ", bracketEnd + 1)
                if (bracketStart > 0 && bracketEnd > bracketStart && colonIdx > bracketEnd) {
                    val ts = try {
                        fmt.parse(line.substring(0, bracketStart).trim())?.time ?: System.currentTimeMillis()
                    } catch (_: Throwable) {
                        System.currentTimeMillis()
                    }
                    val level = line.substring(bracketStart + 1, bracketEnd)
                    val comp = line.substring(bracketEnd + 2, colonIdx).trim()
                    val msg = sanitize(line.substring(colonIdx + 2))
                    DiagnosticLogEntry(ts, comp, level, msg)
                } else null
            }
        if (parsed.isNotEmpty()) {
            _logs.value = parsed
        }
    }

    private fun readPersistedLogsCombined(): String {
        synchronized(fileLock) {
            val dir = logDir ?: return ""
            val sb = StringBuilder()
            for (i in (MAX_ROTATED_FILES - 1) downTo 0) {
                val f = File(dir, "diag_log_$i.txt")
                if (f.exists() && f.canRead()) {
                    try {
                        sb.append(f.readText(Charsets.UTF_8))
                    } catch (_: Throwable) {
                    }
                }
            }
            return sb.toString()
        }
    }

    private fun updateFileStatsLocked() {
        val dir = logDir ?: run {
            _logFileCountAndBytes.value = 0 to 0L
            return
        }
        var count = 0
        var bytes = 0L
        for (i in 0 until MAX_ROTATED_FILES) {
            val f = File(dir, "diag_log_$i.txt")
            if (f.exists()) {
                count++
                bytes += f.length()
            }
        }
        _logFileCountAndBytes.value = count to bytes
    }

    fun sanitize(input: String): String {
        return input
            .replace(Regex("VIN_DATA[^,\\s]*", RegexOption.IGNORE_CASE), "[REDACTED_VIN]")
            .replace(Regex("TUID[^,\\s]*", RegexOption.IGNORE_CASE), "[REDACTED_ID]")
            .replace(Regex("\\b(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}\\b"), "[REDACTED_MAC]")
            .replace(Regex("(?i)(password|token|secret|phone|tel|contact)=[^,\\s;&]+"), "$1=[REDACTED]")
    }
}
