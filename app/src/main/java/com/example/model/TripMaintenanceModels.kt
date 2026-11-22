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
