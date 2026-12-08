package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTimeMs: Long,
    val endTimeMs: Long?,
    val ignitionDurationSec: Long,
    val engineRunningDurationSec: Long,
    val distanceKm: Double,
    val averageSpeedKmh: Double,
    val maxSpeedKmh: Int,
    val startOdoKm: Double?,
    val endOdoKm: Double?,
    val avgAmbientTempC: Double?,
    val maxAmbientTempC: Double?,
    val startLat: Double?,
    val startLon: Double?,
    val endLat: Double?,
    val endLon: Double?,
    val isActive: Boolean
)

@Entity(tableName = "fuel_logs")
data class FuelLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val liters: Double,
    val cost: Double?,
    val odometerKm: Double,
    val fullTank: Boolean,
    val note: String
)

@Entity(tableName = "maintenance_items")
data class MaintenanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sortOrder: Int,
    val titleKey: String,
    val customTitle: String = "",
    val intervalKm: Int?,   // null = unconfigured until owner sets Saipa schedule
    val intervalDays: Int?, // null = unconfigured
    val lastServiceOdoKm: Double?,
    val lastServiceDateMs: Long?,
    @ColumnInfo(defaultValue = "1") val notificationsEnabled: Boolean = true,
    val lastNotificationCycleKey: String? = null,
    val notes: String = ""
)

@Entity(
    tableName = "maintenance_history",
    indices = [
        Index(value = ["maintenanceItemId"]),
        Index(value = ["servicedAtMs"])
    ]
)
data class MaintenanceHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val maintenanceItemId: Long,
    val titleSnapshot: String,
    val servicedAtMs: Long,
    val odometerKm: Double?,
    val cost: Double?,
    val workshop: String = "",
    val notes: String = ""
)

@Entity(tableName = "alert_history")
data class AlertHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val alertType: String,
    val severity: String,
    val message: String,
    val sourceSignal: String
)

@Entity(tableName = "radio_favorites")
data class RadioFavoriteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val band: Int,
    val frequencyRaw: Int,
    val label: String
)

@Entity(tableName = "custom_streams")
data class CustomStreamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val url: String,
    val groupTitle: String = "",
    val logoUrl: String = "",
    val isFavorite: Boolean = false,
    val lastPlayedMs: Long = 0L
)

@Entity(tableName = "steering_mappings")
data class SteeringMappingEntity(
    @PrimaryKey val mcuCode: Int,
    val defaultName: String,
    val actionName: String
)

@Entity(tableName = "manual_contacts")
data class ManualContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phoneNumber: String
)

@Entity(tableName = "app_preferences")
data class AppPreferenceEntity(
    @PrimaryKey val packageAndActivity: String,
    val isFavorite: Boolean = false,
    val isPinned: Boolean = false,
    val lastLaunchedMs: Long = 0L
)


@Entity(
    tableName = "tpms_history",
    indices = [Index(value = ["recordedAtMs"])]
)
data class TpmsHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordedAtMs: Long,
    val odometerKm: Double?,
    val flPressureBar: Double?,
    val frPressureBar: Double?,
    val rlPressureBar: Double?,
    val rrPressureBar: Double?,
    val flTempC: Int?,
    val frTempC: Int?,
    val rlTempC: Int?,
    val rrTempC: Int?
)
