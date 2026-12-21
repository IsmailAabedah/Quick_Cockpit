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
    ROYAL_SAPPHIRE,
    CHAMPAGNE_TITANIUM,
    CARBON_AMBER,
    DAYLIGHT_SILVER,
    EMERALD_DRIVE,
    CUSTOM_ACCENT
}

/**
 * Four actively supported visual identities. Legacy palette enum entries remain readable so
 * older saved settings can be migrated without invalidating the settings store.
 */
val AVAILABLE_THEME_PALETTES: List<ThemePalette> = listOf(
    ThemePalette.MIDNIGHT_LUXURY,
    ThemePalette.OBSIDIAN_SPORT,
    ThemePalette.CHAMPAGNE_TITANIUM,
    ThemePalette.DAYLIGHT_SILVER
)

/**
 * Maps every retired palette identity, including the former custom-accent palette,
 * to one of the four supported design families. Enum entries stay readable for
 * settings and backup compatibility; they are not independently selectable themes.
 */
fun ThemePalette.toAvailableThemePalette(): ThemePalette = when (this) {
    ThemePalette.ROYAL_SAPPHIRE,
    ThemePalette.CUSTOM_ACCENT -> ThemePalette.MIDNIGHT_LUXURY
    ThemePalette.CARBON_AMBER -> ThemePalette.OBSIDIAN_SPORT
    ThemePalette.EMERALD_DRIVE -> ThemePalette.DAYLIGHT_SILVER
    else -> this
}

enum class AudioEqPreset(
    val bass: Int,
    val mid: Int,
    val treble: Int
) {
    STANDARD(bass = 7, mid = 7, treble = 7),
    BASS_BOOST(bass = 11, mid = 6, treble = 8),
    VOCAL_CLEAR(bass = 6, mid = 10, treble = 9),
    CRYSTAL_HIFI(bass = 9, mid = 8, treble = 11),
    DYNAMIC_DRIVE(bass = 10, mid = 9, treble = 10),
    ROCK(bass = 11, mid = 8, treble = 11),
    JAZZ(bass = 9, mid = 10, treble = 9),
    CLASSICAL(bass = 8, mid = 9, treble = 11),
    SPOKEN_WORD(bass = 6, mid = 11, treble = 10),
    CUSTOM(bass = 7, mid = 7, treble = 7)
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

enum class ScreensaverStyle {
    LUXURY,
    DIGITAL,
    MINIMAL
}

enum class AppDrawerStartTab {
    ALL,
    FAVORITES
}

enum class OdometerPreference {
    AUTO_ICM_FIRST,
    ICM_ONLY,
    BCM_ONLY
}

enum class AlertVoicePersona {
    NEURAL_FEMALE,
    NEURAL_MALE
}

enum class BtControlRoute {
    A1_80MS,
    A2_250MS,
    B_MEDIA_SESSION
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
    val homeShowSensors: Boolean = true,
    val homeShowNavShortcut: Boolean = true,
    val homeCustomLayoutEnabled: Boolean = false,
    val homeModuleOrder: String = "speed,vehicle,media,navigation,sensors,trip",
    val useSimulationMode: Boolean = false,
    val autoDetectMediaSource: Boolean = true,
    val preferredMediaSource: MediaSourceType = MediaSourceType.RADIO,
    val audioEqPreset: AudioEqPreset = AudioEqPreset.STANDARD,
    val btPlayPauseRoute: BtControlRoute = BtControlRoute.A1_80MS,
    val btNextRoute: BtControlRoute = BtControlRoute.A1_80MS,
    val btPrevRoute: BtControlRoute = BtControlRoute.A1_80MS,
    val preventAutoBrightnessDim: Boolean = true,
    val lockedBrightnessLevel: Int = -1,
    val topBarElementScale: Float = 1.0f,
    val topBarShowClock: Boolean = true,
    val topBarShowMediaPill: Boolean = true,
    val topBarShowAmbientTemp: Boolean = true,
    val topBarShowUsb: Boolean = true,
    val topBarShowGps: Boolean = true,
    val topBarShowWifi: Boolean = true,
    val topBarShowBluetooth: Boolean = true,
    val topBarShowNav: Boolean = true,
    val topBarShowDiagnostics: Boolean = true,
    val topBarShowSettings: Boolean = true,
    val topBarShowFactoryExit: Boolean = true,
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
    val alertOverspeedVoiceEnabled: Boolean = false,
    val overspeedThresholdKmh: Int = 120,
    val alertLightsLeftOnEnabled: Boolean = true,
    val alertVoiceVolumePercent: Int = 85,
    val alertVoicePersona: AlertVoicePersona = AlertVoicePersona.NEURAL_FEMALE,
    val alertSpeechRate: Float = 1.08f,
    val smartAlertFilteringEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietStartHour: Int = 23,
    val quietEndHour: Int = 6,
    val dangerAlertsEnabled: Boolean = true,
    val dangerDoorWhileMovingEnabled: Boolean = true,
    val dangerSeatbeltWhileMovingEnabled: Boolean = true,
    val dangerHandbrakeWhileMovingEnabled: Boolean = true,
    val dangerRepeatCooldownSec: Int = 5,
    val diagnosticFileLoggingEnabled: Boolean = true,
    val preferredNavPackage: String = "",
    val appDrawerStartTab: AppDrawerStartTab = AppDrawerStartTab.ALL,
    val saveGpsTripLocations: Boolean = false,
    val odometerPreference: OdometerPreference = OdometerPreference.AUTO_ICM_FIRST,
    val floatingReturnEnabled: Boolean = true,
    val screensaverIdleSeconds: Int = 120,
    val screensaverEnabled: Boolean = false,
    val screensaverDisableWhileDriving: Boolean = true,
    val screensaverStyle: ScreensaverStyle = ScreensaverStyle.LUXURY,
    val screensaverShowVehicleInfo: Boolean = true,
    val screensaverShowMediaInfo: Boolean = true,
    val screensaverShowWeatherInfo: Boolean = true,
    val weatherUseVehicleLocation: Boolean = true,
    val weatherCityLabel: String = "Tehran",
    val weatherLat: Double = 35.6892,
    val weatherLon: Double = 51.3890,
    val customBackgroundUri: String = "",
    val touchFeedbackEnabled: Boolean = true,
    val touchFeedbackVolumePercent: Int = 35,
    /** EQ-band attenuation applied only while the MCU Loudness switch is enabled. */
    val loudnessBassReduction: Int = 0,
    /** Logical EQ bass before Loudness attenuation; -1 means use the live MCU value. */
    val loudnessBassBase: Int = -1,
)
