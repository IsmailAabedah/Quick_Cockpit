package com.example.model

enum class DashboardLayoutType {
    SPORT_DIGITAL,
    LUXURY_COCKPIT,
    CLASSIC_AUTOMOTIVE,
    MINIMAL_DRIVE,
    INFORMATION_TRIP,
    WIDE_MEDIA
}

enum class ThemePalette {
    OBSIDIAN_SPORT,
    MIDNIGHT_LUXURY,
    DAYLIGHT_SILVER,
    EMERALD_DRIVE,
    CUSTOM_ACCENT
}

enum class GaugeStyle {
    DIGITAL,
    SEGMENTED,
    CIRCULAR,
    MINIMALIST
}

enum class NumeralStyle {
    WESTERN,      // 0123456789
    ARABIC_INDIC  // ٠١٢٣٤٥٦٧٨٩
}

enum class AppLanguage {
    AR,
    EN,
    FA
}

enum class CalendarType {
    GREGORIAN,
    SOLAR_HIJRI,
    HIJRI
}

enum class AnimationIntensity {
    OFF,
    SUBTLE,
    NORMAL
}

enum class SpeedUnit {
    KMH,
    MPH
}

enum class PressureUnit {
    BAR,
    PSI
}

enum class DayNightMode {
    AUTO,
    DAY,
    NIGHT
}

enum class OdometerPreference {
    AUTO_ICM_FIRST,
    ICM_ONLY,
    BCM_ONLY
}

data class LauncherSettings(
    val layout: DashboardLayoutType = DashboardLayoutType.LUXURY_COCKPIT,
    val palette: ThemePalette = ThemePalette.MIDNIGHT_LUXURY,
    val customAccentHex: Long = 0xFF38BDF8L,
    val gaugeStyle: GaugeStyle = GaugeStyle.CIRCULAR,
    val numeralStyle: NumeralStyle = NumeralStyle.WESTERN,
    val language: AppLanguage = AppLanguage.AR,
    val calendarType: CalendarType = CalendarType.GREGORIAN,
    val use24HourClock: Boolean = true,
    val animationIntensity: AnimationIntensity = AnimationIntensity.SUBTLE,
    val speedUnit: SpeedUnit = SpeedUnit.KMH,
    val pressureUnit: PressureUnit = PressureUnit.BAR,
    val useFahrenheit: Boolean = false,
    val dayNightMode: DayNightMode = DayNightMode.AUTO,
    val fontScale: Float = 1.0f,
    val showVehicleGraphic: Boolean = true,
    val showWeatherCard: Boolean = true,
    val showMediaCard: Boolean = true,
    val showTripCard: Boolean = true,
    val useSimulationMode: Boolean = false,
    val autoDetectMediaSource: Boolean = true,
    val preferredMediaSource: MediaSourceType = MediaSourceType.RADIO,
    val experimentalBtAcquireEnabled: Boolean = false,
    val experimentalAmRdsEnabled: Boolean = false,
    val experimentalCallControlEnabled: Boolean = false,
    val experimentalRemoteKeyAlertEnabled: Boolean = false,
    val experimentalRemoteKeySensitivitySec: Int = 8,
    val voiceAlertsEnabled: Boolean = true,
    val startupGreetingEnabled: Boolean = true,
    val alertDoorEnabled: Boolean = true,
    val alertTrunkEnabled: Boolean = true,
    val alertHandbrakeEnabled: Boolean = true,
    val alertSeatbeltEnabled: Boolean = true,
    val invertSeatbeltPolarity: Boolean = false,
    val alertTpmsEnabled: Boolean = true,
    val alertOverspeedEnabled: Boolean = true,
    val overspeedThresholdKmh: Int = 120,
    val alertLightsLeftOnEnabled: Boolean = true,
    val alertVoiceVolumePercent: Int = 85,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 6,
    val dangerAlertsEnabled: Boolean = true,
    val dangerDoorWhileMovingEnabled: Boolean = true,
    val dangerSeatbeltWhileMovingEnabled: Boolean = true,
    val dangerHandbrakeWhileMovingEnabled: Boolean = true,
    val dangerRepeatCooldownSec: Int = 25,
    val diagnosticFileLoggingEnabled: Boolean = true,
    val preferredNavPackage: String = "",
    val saveGpsTripLocations: Boolean = false,
    val odometerPreference: OdometerPreference = OdometerPreference.AUTO_ICM_FIRST,
    val emergencyExitHoldMs: Long = 2000L,
    val floatingReturnEnabled: Boolean = false,
    val screensaverIdleSeconds: Int = 120,
    val screensaverEnabled: Boolean = false,
    val weatherCityLabel: String = "Tehran",
    val weatherLat: Double = 35.6892,
    val weatherLon: Double = 51.3890,
    val customBackgroundUri: String = ""
)
