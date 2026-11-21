package com.example.model

enum class CapabilityConfidence {
    FIELD_CONFIRMED,
    SOURCE_SUPPORTED,
    EXPERIMENTAL,
    UNAVAILABLE
}

enum class AdapterHealth {
    ACTIVE,
    DEGRADED,
    UNAVAILABLE,
    CIRCUIT_OPEN,
    SIMULATED
}

data class AdapterDiagnosticInfo(
    val id: String,
    val name: String,
    val activeRoute: String,
    val confidence: CapabilityConfidence,
    val health: AdapterHealth,
    val lastUpdatedMs: Long = 0L,
    val lastError: String? = null,
    val details: String = ""
)

data class DiagnosticLogEntry(
    val timestampMs: Long,
    val component: String,
    val level: String,
    val message: String
)

data class RawCanFrameDebug(
    val moduleType: Int,
    val frameId: Int,
    val hexPayload: String,
    val timestampMs: Long
)
