package com.example.model

enum class AppCategory {
    NAVIGATION,
    MEDIA,
    PHONE,
    SYSTEM,
    UTILITIES,
    USER_APPS
}

data class AppInfo(
    val packageName: String,
    val activityName: String,
    val label: String,
    val category: AppCategory,
    val isSystemApp: Boolean,
    val isFactoryZhongHong: Boolean,
    val isPhoneLink: Boolean = false,
    val isNavigation: Boolean = false,
    val isFavorite: Boolean = false,
    val isPinnedToDashboard: Boolean = false,
    val lastLaunchedMs: Long = 0L
)

data class ConnectivityState(
    val bluetoothEnabled: Boolean = false,
    val bluetoothConnected: Boolean = false,
    val bluetoothDeviceName: String = "",
    val wifiEnabled: Boolean = false,
    val wifiConnected: Boolean = false,
    val wifiSsid: String = "",
    val wifiLevel: Int = 0, // 0..4
    val gpsEnabled: Boolean = false,
    val gpsHasFix: Boolean = false,
    val gpsSpeedKmh: Int? = null,
    val gpsSpeedUpdatedAtMs: Long = 0L,
    val gpsBearingDeg: Float? = null,
    val gpsBearingUpdatedAtMs: Long = 0L,
    val gpsLatitude: Double? = null,
    val gpsLongitude: Double? = null,
    val gpsLocationUpdatedAtMs: Long = 0L,
    val networkAvailable: Boolean = false,
    val usbMounted: Boolean = false,
    val usbPaths: List<String> = emptyList(),
    val accOn: Boolean? = null,
    val gpsAccuracyM: Float? = null
)

data class WeatherState(
    val temperatureC: Double? = null,
    val windSpeedKmh: Double? = null,
    val weatherCode: Int? = null,
    val locationLabel: String = "",
    val updatedAtMs: Long = 0L,
    val isOfflineOrStale: Boolean = true,
    val errorMessage: String? = null
)
