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
    val isActive: Boolean,
    @ColumnInfo(defaultValue = "0") val isInterrupted: Boolean = false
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

@Entity(
    tableName = "notification_events",
    indices = [
        Index(value = ["eventKey"]),
        Index(value = ["status", "timestampMs"]),
        Index(value = ["category", "status"])
    ]
)
data class NotificationEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(defaultValue = "''") val eventKey: String = "",
    @ColumnInfo(defaultValue = "'VEHICLE'") val category: String = "VEHICLE",
    @ColumnInfo(name = "alertType") val eventType: String,
    @ColumnInfo(defaultValue = "''") val title: String = "",
    val severity: String,
    val message: String,
    @ColumnInfo(name = "sourceSignal") val source: String = "",
    @ColumnInfo(name = "timestampMs") val createdAtMs: Long,
    @ColumnInfo(defaultValue = "0") val lastUpdatedAtMs: Long = 0L,
    val resolvedAtMs: Long? = null,
    @ColumnInfo(defaultValue = "'HISTORICAL'") val status: String = "HISTORICAL",
    @ColumnInfo(defaultValue = "0") val isRead: Boolean = false,
    val targetRoute: String? = null,
    val targetEntityId: String? = null,
    val targetSubId: String? = null,
    @ColumnInfo(defaultValue = "''") val details: String = ""
)

@Entity(
    tableName = "radio_favorites",
    indices = [Index(value = ["band", "frequencyRaw"], unique = true)]
)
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
    val lastLaunchedMs: Long = 0L,
    @ColumnInfo(defaultValue = "0") val launchCount: Long = 0L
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
