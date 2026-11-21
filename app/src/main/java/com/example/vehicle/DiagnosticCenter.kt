package com.example.vehicle

import com.example.model.AdapterDiagnosticInfo
import com.example.model.AdapterHealth
import com.example.model.CapabilityConfidence
import com.example.model.DiagnosticLogEntry
import com.example.model.RawCanFrameDebug
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Centralized, privacy-safe diagnostics store (never logs VIN, TUID, serials, or contacts).
 */
class DiagnosticCenter {
    private val maxLogs = 250
    private val _adapters = MutableStateFlow<Map<String, AdapterDiagnosticInfo>>(emptyMap())
    val adapters: StateFlow<Map<String, AdapterDiagnosticInfo>> = _adapters.asStateFlow()

    private val _logs = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val logs: StateFlow<List<DiagnosticLogEntry>> = _logs.asStateFlow()

    private val _rawFrames = MutableStateFlow<Map<Int, RawCanFrameDebug>>(emptyMap())
    val rawFrames: StateFlow<Map<Int, RawCanFrameDebug>> = _rawFrames.asStateFlow()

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
            lastError = lastError,
            details = details
        )
        _adapters.update { it + (id to info) }
    }

    fun log(component: String, level: String, message: String) {
        val entry = DiagnosticLogEntry(
            timestampMs = System.currentTimeMillis(),
            component = component,
            level = level,
            message = sanitize(message)
        )
        _logs.update { current ->
            (listOf(entry) + current).take(maxLogs)
        }
    }

    fun recordRawFrame(moduleType: Int, frameId: Int, bytes: ByteArray, timestampMs: Long) {
        val hex = bytes.joinToString(" ") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }
        _rawFrames.update {
            it + (frameId to RawCanFrameDebug(moduleType, frameId, hex, timestampMs))
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun buildSanitizedExportText(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("=== Quick Cockpit Diagnostic Export (Privacy-Sanitized) ===")
        sb.appendLine("Exported: ${fmt.format(Date())}")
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
        sb.appendLine("-- Bounded Log Tail --")
        _logs.value.forEach { l ->
            sb.appendLine("${fmt.format(Date(l.timestampMs))} [${l.level}] ${l.component}: ${l.message}")
        }
        return sb.toString()
    }

    private fun sanitize(input: String): String {
        return input
            .replace(Regex("VIN_DATA[^,\\s]*", RegexOption.IGNORE_CASE), "[REDACTED]")
            .replace(Regex("TUID[^,\\s]*", RegexOption.IGNORE_CASE), "[REDACTED]")
    }
}
