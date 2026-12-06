package com.example.model

enum class AlertSeverity {
    CRITICAL,
    WARNING,
    INFO
}

enum class AlertType {
    DOOR_FL_OPEN,
    DOOR_FR_OPEN,
    DOOR_RL_OPEN,
    DOOR_RR_OPEN,
    TRUNK_OPEN,
    HANDBRAKE_WHILE_MOVING,
    ENGINE_RUNNING_DOOR_OPEN,
    TPMS_LOW_PRESSURE,
    TPMS_HIGH_PRESSURE,
    TPMS_HIGH_TEMP,
    TPMS_SENSOR_ERROR,
    TPMS_LEAK,
    TPMS_LOW_BATTERY,
    TRANSMISSION_WARNING,
    MAINTENANCE_DUE,
    OVERSPEED,
    LIGHTS_LEFT_ON,
    REMOTE_KEY_LEFT_EXPERIMENTAL,
    DRIVER_SEATBELT_UNBUCKLED,
    DANGEROUS_DOOR_WHILE_MOVING,
    DANGEROUS_TRUNK_WHILE_MOVING,
    DANGEROUS_SEATBELT_WHILE_MOVING
}

data class ActiveAlert(
    val id: String,
    val type: AlertType,
    val severity: AlertSeverity,
    val titleKey: String,
    val message: String,
    val triggeredAtMs: Long,
    val isExperimental: Boolean = false
)

/**
 * Stable semantic priority within the same severity tier.
 * Severity remains the primary ordering rule; this only resolves ties.
 */
fun AlertType.displayPriority(): Int = when (this) {
    AlertType.TRANSMISSION_WARNING -> 100
    AlertType.DANGEROUS_DOOR_WHILE_MOVING -> 96
    AlertType.DANGEROUS_TRUNK_WHILE_MOVING -> 95
    AlertType.DANGEROUS_SEATBELT_WHILE_MOVING -> 94
    AlertType.HANDBRAKE_WHILE_MOVING -> 93
    AlertType.TPMS_LEAK -> 92
    AlertType.TPMS_HIGH_TEMP -> 91
    AlertType.TPMS_LOW_PRESSURE -> 90
    AlertType.DRIVER_SEATBELT_UNBUCKLED -> 82
    AlertType.TPMS_HIGH_PRESSURE -> 81
    AlertType.DOOR_FL_OPEN -> 78
    AlertType.DOOR_FR_OPEN -> 77
    AlertType.DOOR_RL_OPEN -> 76
    AlertType.DOOR_RR_OPEN -> 75
    AlertType.TRUNK_OPEN -> 74
    AlertType.TPMS_SENSOR_ERROR -> 72
    AlertType.TPMS_LOW_BATTERY -> 71
    AlertType.LIGHTS_LEFT_ON -> 68
    AlertType.OVERSPEED -> 84
    AlertType.REMOTE_KEY_LEFT_EXPERIMENTAL -> 66
    AlertType.ENGINE_RUNNING_DOOR_OPEN -> 50
    AlertType.MAINTENANCE_DUE -> 40
}

/**
 * Shared ordering for the global banner, detail center, and engine state.
 * Critical alerts always lead, followed by semantic urgency, then oldest trigger.
 */
fun sortActiveAlertsForDisplay(alerts: List<ActiveAlert>): List<ActiveAlert> =
    alerts.sortedWith(
        compareBy<ActiveAlert> { it.severity.ordinal }
            .thenByDescending { it.type.displayPriority() }
            .thenBy { it.triggeredAtMs }
            .thenBy { it.id }
    )

enum class SteeringButtonAction {
    NONE,
    VOLUME_UP,
    VOLUME_DOWN,
    MUTE,
    MEDIA_NEXT,
    MEDIA_PREVIOUS,
    MEDIA_PLAY_PAUSE,
    HOME,
    BACK,
    OPEN_MUSIC,
    OPEN_RADIO,
    OPEN_NAVIGATION,
    OPEN_APP_DRAWER,
    SWITCH_LAYOUT
}

data class SteeringButtonConfig(
    val mcuCode: Int,
    val defaultName: String,
    val assignedAction: SteeringButtonAction
)

data class LiveTripMetrics(
    val isActive: Boolean = false,
    val tripId: Long = 0L,
    val startTimeMs: Long = 0L,
    val ignitionElapsedSec: Long = 0L,
    val engineRunningSec: Long = 0L,
    val distanceKm: Double = 0.0,
    val averageSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Int = 0,
    val startOdoKm: Double? = null,
    val currentOdoKm: Double? = null,
    val avgAmbientTempC: Double? = null,
    val maxAmbientTempC: Double? = null,
    val startLat: Double? = null,
    val startLon: Double? = null,
    val endLat: Double? = null,
    val endLon: Double? = null
)

data class FactoryMaintenanceReminder(
    val key: String,
    val labelKey: String,
    val targetIntervalKm: Int,
    val previousServiceOdoKm: Int,
    val remainingKm: Int?
)
