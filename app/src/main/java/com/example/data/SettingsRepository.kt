package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AnimationIntensity
import com.example.model.AppLanguage
import com.example.model.CalendarType
import com.example.model.DashboardLayoutType
import com.example.model.DayNightMode
import com.example.model.GaugeStyle
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.NumeralStyle
import com.example.model.OdometerPreference
import com.example.model.PressureUnit
import com.example.model.SpeedUnit
import com.example.model.ThemePalette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cockpitDataStore: DataStore<Preferences> by preferencesDataStore(name = "quick_cockpit_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val LAYOUT = stringPreferencesKey("layout")
        val PALETTE = stringPreferencesKey("palette")
        val CUSTOM_ACCENT = longPreferencesKey("custom_accent")
        val GAUGE_STYLE = stringPreferencesKey("gauge_style")
        val NUMERAL_STYLE = stringPreferencesKey("numeral_style")
        val LANGUAGE = stringPreferencesKey("language")
        val CALENDAR_TYPE = stringPreferencesKey("calendar_type")
        val USE_24H = booleanPreferencesKey("use_24h")
        val ANIM_INTENSITY = stringPreferencesKey("anim_intensity")
        val SPEED_UNIT = stringPreferencesKey("speed_unit")
        val PRESSURE_UNIT = stringPreferencesKey("pressure_unit")
        val USE_FAHRENHEIT = booleanPreferencesKey("use_fahrenheit")
        val DAY_NIGHT = stringPreferencesKey("day_night")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val SHOW_VEHICLE = booleanPreferencesKey("show_vehicle")
        val SHOW_WEATHER = booleanPreferencesKey("show_weather")
        val SHOW_MEDIA = booleanPreferencesKey("show_media")
        val SHOW_TRIP = booleanPreferencesKey("show_trip")
        val SIM_MODE = booleanPreferencesKey("sim_mode")
        val AUTO_DETECT_MEDIA = booleanPreferencesKey("auto_detect_media")
        val PREFERRED_MEDIA = stringPreferencesKey("preferred_media")
        val EXP_BT_ACQUIRE = booleanPreferencesKey("exp_bt_acquire")
        val EXP_AM_RDS = booleanPreferencesKey("exp_am_rds")
        val EXP_CALL_CTRL = booleanPreferencesKey("exp_call_ctrl")
        val EXP_REMOTE_KEY = booleanPreferencesKey("exp_remote_key")
        val EXP_REMOTE_KEY_SEC = intPreferencesKey("exp_remote_key_sec")
        val VOICE_ALERTS = booleanPreferencesKey("voice_alerts")
        val GREETING = booleanPreferencesKey("greeting")
        val ALERT_DOOR = booleanPreferencesKey("alert_door")
        val ALERT_TRUNK = booleanPreferencesKey("alert_trunk")
        val ALERT_HANDBRAKE = booleanPreferencesKey("alert_handbrake")
        val ALERT_TPMS = booleanPreferencesKey("alert_tpms")
        val ALERT_OVERSPEED = booleanPreferencesKey("alert_overspeed")
        val OVERSPEED_KMH = intPreferencesKey("overspeed_kmh")
        val ALERT_LIGHTS = booleanPreferencesKey("alert_lights")
        val VOICE_VOL = intPreferencesKey("voice_vol")
        val QUIET_HOURS = booleanPreferencesKey("quiet_hours")
        val QUIET_START = intPreferencesKey("quiet_start")
        val QUIET_END = intPreferencesKey("quiet_end")
        val PREFERRED_NAV = stringPreferencesKey("preferred_nav")
        val SAVE_GPS_TRIPS = booleanPreferencesKey("save_gps_trips")
        val ODO_PREF = stringPreferencesKey("odo_pref")
        val EMERGENCY_HOLD_MS = longPreferencesKey("emergency_hold_ms")
        val FLOATING_RETURN = booleanPreferencesKey("floating_return")
        val SCREENSAVER_SEC = intPreferencesKey("screensaver_sec")
        val SCREENSAVER_ENABLED = booleanPreferencesKey("screensaver_enabled")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val WEATHER_LAT = doublePreferencesKey("weather_lat")
        val WEATHER_LON = doublePreferencesKey("weather_lon")
        val CUSTOM_BG_URI = stringPreferencesKey("custom_bg_uri")
        val SAVED_BRIGHTNESS = intPreferencesKey("saved_brightness")
    }

    val settings: Flow<LauncherSettings> = context.cockpitDataStore.data.map { p ->
        LauncherSettings(
            layout = enumOrDefault(p[Keys.LAYOUT], DashboardLayoutType.LUXURY_COCKPIT),
            palette = enumOrDefault(p[Keys.PALETTE], ThemePalette.MIDNIGHT_LUXURY),
            customAccentHex = p[Keys.CUSTOM_ACCENT] ?: 0xFF38BDF8L,
            gaugeStyle = enumOrDefault(p[Keys.GAUGE_STYLE], GaugeStyle.CIRCULAR),
            numeralStyle = enumOrDefault(p[Keys.NUMERAL_STYLE], NumeralStyle.WESTERN),
            language = enumOrDefault(p[Keys.LANGUAGE], AppLanguage.AR),
            calendarType = enumOrDefault(p[Keys.CALENDAR_TYPE], CalendarType.GREGORIAN),
            use24HourClock = p[Keys.USE_24H] ?: true,
            animationIntensity = enumOrDefault(p[Keys.ANIM_INTENSITY], AnimationIntensity.SUBTLE),
            speedUnit = enumOrDefault(p[Keys.SPEED_UNIT], SpeedUnit.KMH),
            pressureUnit = enumOrDefault(p[Keys.PRESSURE_UNIT], PressureUnit.BAR),
            useFahrenheit = p[Keys.USE_FAHRENHEIT] ?: false,
            dayNightMode = enumOrDefault(p[Keys.DAY_NIGHT], DayNightMode.AUTO),
            fontScale = (p[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.25f),
            showVehicleGraphic = p[Keys.SHOW_VEHICLE] ?: true,
            showWeatherCard = p[Keys.SHOW_WEATHER] ?: true,
            showMediaCard = p[Keys.SHOW_MEDIA] ?: true,
            showTripCard = p[Keys.SHOW_TRIP] ?: true,
            useSimulationMode = p[Keys.SIM_MODE] ?: false,
            autoDetectMediaSource = p[Keys.AUTO_DETECT_MEDIA] ?: true,
            preferredMediaSource = enumOrDefault(p[Keys.PREFERRED_MEDIA], MediaSourceType.RADIO),
            experimentalBtAcquireEnabled = p[Keys.EXP_BT_ACQUIRE] ?: false,
            experimentalAmRdsEnabled = p[Keys.EXP_AM_RDS] ?: false,
            experimentalCallControlEnabled = p[Keys.EXP_CALL_CTRL] ?: false,
            experimentalRemoteKeyAlertEnabled = p[Keys.EXP_REMOTE_KEY] ?: false,
            experimentalRemoteKeySensitivitySec = p[Keys.EXP_REMOTE_KEY_SEC] ?: 8,
            voiceAlertsEnabled = p[Keys.VOICE_ALERTS] ?: true,
            startupGreetingEnabled = p[Keys.GREETING] ?: true,
            alertDoorEnabled = p[Keys.ALERT_DOOR] ?: true,
            alertTrunkEnabled = p[Keys.ALERT_TRUNK] ?: true,
            alertHandbrakeEnabled = p[Keys.ALERT_HANDBRAKE] ?: true,
            alertTpmsEnabled = p[Keys.ALERT_TPMS] ?: true,
            alertOverspeedEnabled = p[Keys.ALERT_OVERSPEED] ?: true,
            overspeedThresholdKmh = p[Keys.OVERSPEED_KMH] ?: 120,
            alertLightsLeftOnEnabled = p[Keys.ALERT_LIGHTS] ?: true,
            alertVoiceVolumePercent = p[Keys.VOICE_VOL] ?: 85,
            quietHoursEnabled = p[Keys.QUIET_HOURS] ?: false,
            quietStartHour = p[Keys.QUIET_START] ?: 23,
            quietEndHour = p[Keys.QUIET_END] ?: 6,
            preferredNavPackage = p[Keys.PREFERRED_NAV] ?: "",
            saveGpsTripLocations = p[Keys.SAVE_GPS_TRIPS] ?: false,
            odometerPreference = enumOrDefault(p[Keys.ODO_PREF], OdometerPreference.AUTO_ICM_FIRST),
            emergencyExitHoldMs = p[Keys.EMERGENCY_HOLD_MS] ?: 2000L,
            floatingReturnEnabled = p[Keys.FLOATING_RETURN] ?: false,
            screensaverIdleSeconds = p[Keys.SCREENSAVER_SEC] ?: 120,
            screensaverEnabled = p[Keys.SCREENSAVER_ENABLED] ?: false,
            weatherCityLabel = p[Keys.WEATHER_CITY] ?: "Tehran",
            weatherLat = p[Keys.WEATHER_LAT] ?: 35.6892,
            weatherLon = p[Keys.WEATHER_LON] ?: 51.3890,
            customBackgroundUri = p[Keys.CUSTOM_BG_URI] ?: ""
        )
    }

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        context.cockpitDataStore.edit { prefs ->
            val cur = LauncherSettings(
                layout = enumOrDefault(prefs[Keys.LAYOUT], DashboardLayoutType.LUXURY_COCKPIT),
                palette = enumOrDefault(prefs[Keys.PALETTE], ThemePalette.MIDNIGHT_LUXURY),
                customAccentHex = prefs[Keys.CUSTOM_ACCENT] ?: 0xFF38BDF8L,
                gaugeStyle = enumOrDefault(prefs[Keys.GAUGE_STYLE], GaugeStyle.CIRCULAR),
                numeralStyle = enumOrDefault(prefs[Keys.NUMERAL_STYLE], NumeralStyle.WESTERN),
                language = enumOrDefault(prefs[Keys.LANGUAGE], AppLanguage.AR),
                calendarType = enumOrDefault(prefs[Keys.CALENDAR_TYPE], CalendarType.GREGORIAN),
                use24HourClock = prefs[Keys.USE_24H] ?: true,
                animationIntensity = enumOrDefault(prefs[Keys.ANIM_INTENSITY], AnimationIntensity.SUBTLE),
                speedUnit = enumOrDefault(prefs[Keys.SPEED_UNIT], SpeedUnit.KMH),
                pressureUnit = enumOrDefault(prefs[Keys.PRESSURE_UNIT], PressureUnit.BAR),
                useFahrenheit = prefs[Keys.USE_FAHRENHEIT] ?: false,
                dayNightMode = enumOrDefault(prefs[Keys.DAY_NIGHT], DayNightMode.AUTO),
                fontScale = prefs[Keys.FONT_SCALE] ?: 1.0f,
                showVehicleGraphic = prefs[Keys.SHOW_VEHICLE] ?: true,
                showWeatherCard = prefs[Keys.SHOW_WEATHER] ?: true,
                showMediaCard = prefs[Keys.SHOW_MEDIA] ?: true,
                showTripCard = prefs[Keys.SHOW_TRIP] ?: true,
                useSimulationMode = prefs[Keys.SIM_MODE] ?: false,
                autoDetectMediaSource = prefs[Keys.AUTO_DETECT_MEDIA] ?: true,
                preferredMediaSource = enumOrDefault(prefs[Keys.PREFERRED_MEDIA], MediaSourceType.RADIO),
                experimentalBtAcquireEnabled = prefs[Keys.EXP_BT_ACQUIRE] ?: false,
                experimentalAmRdsEnabled = prefs[Keys.EXP_AM_RDS] ?: false,
                experimentalCallControlEnabled = prefs[Keys.EXP_CALL_CTRL] ?: false,
                experimentalRemoteKeyAlertEnabled = prefs[Keys.EXP_REMOTE_KEY] ?: false,
                experimentalRemoteKeySensitivitySec = prefs[Keys.EXP_REMOTE_KEY_SEC] ?: 8,
                voiceAlertsEnabled = prefs[Keys.VOICE_ALERTS] ?: true,
                startupGreetingEnabled = prefs[Keys.GREETING] ?: true,
                alertDoorEnabled = prefs[Keys.ALERT_DOOR] ?: true,
                alertTrunkEnabled = prefs[Keys.ALERT_TRUNK] ?: true,
                alertHandbrakeEnabled = prefs[Keys.ALERT_HANDBRAKE] ?: true,
                alertTpmsEnabled = prefs[Keys.ALERT_TPMS] ?: true,
                alertOverspeedEnabled = prefs[Keys.ALERT_OVERSPEED] ?: true,
                overspeedThresholdKmh = prefs[Keys.OVERSPEED_KMH] ?: 120,
                alertLightsLeftOnEnabled = prefs[Keys.ALERT_LIGHTS] ?: true,
                alertVoiceVolumePercent = prefs[Keys.VOICE_VOL] ?: 85,
                quietHoursEnabled = prefs[Keys.QUIET_HOURS] ?: false,
                quietStartHour = prefs[Keys.QUIET_START] ?: 23,
                quietEndHour = prefs[Keys.QUIET_END] ?: 6,
                preferredNavPackage = prefs[Keys.PREFERRED_NAV] ?: "",
                saveGpsTripLocations = prefs[Keys.SAVE_GPS_TRIPS] ?: false,
                odometerPreference = enumOrDefault(prefs[Keys.ODO_PREF], OdometerPreference.AUTO_ICM_FIRST),
                emergencyExitHoldMs = prefs[Keys.EMERGENCY_HOLD_MS] ?: 2000L,
                floatingReturnEnabled = prefs[Keys.FLOATING_RETURN] ?: false,
                screensaverIdleSeconds = prefs[Keys.SCREENSAVER_SEC] ?: 120,
                screensaverEnabled = prefs[Keys.SCREENSAVER_ENABLED] ?: false,
                weatherCityLabel = prefs[Keys.WEATHER_CITY] ?: "Tehran",
                weatherLat = prefs[Keys.WEATHER_LAT] ?: 35.6892,
                weatherLon = prefs[Keys.WEATHER_LON] ?: 51.3890,
                customBackgroundUri = prefs[Keys.CUSTOM_BG_URI] ?: ""
            )
            val next = transform(cur)
            prefs[Keys.LAYOUT] = next.layout.name
            prefs[Keys.PALETTE] = next.palette.name
            prefs[Keys.CUSTOM_ACCENT] = next.customAccentHex
            prefs[Keys.GAUGE_STYLE] = next.gaugeStyle.name
            prefs[Keys.NUMERAL_STYLE] = next.numeralStyle.name
            prefs[Keys.LANGUAGE] = next.language.name
            prefs[Keys.CALENDAR_TYPE] = next.calendarType.name
            prefs[Keys.USE_24H] = next.use24HourClock
            prefs[Keys.ANIM_INTENSITY] = next.animationIntensity.name
            prefs[Keys.SPEED_UNIT] = next.speedUnit.name
            prefs[Keys.PRESSURE_UNIT] = next.pressureUnit.name
            prefs[Keys.USE_FAHRENHEIT] = next.useFahrenheit
            prefs[Keys.DAY_NIGHT] = next.dayNightMode.name
            prefs[Keys.FONT_SCALE] = next.fontScale
            prefs[Keys.SHOW_VEHICLE] = next.showVehicleGraphic
            prefs[Keys.SHOW_WEATHER] = next.showWeatherCard
            prefs[Keys.SHOW_MEDIA] = next.showMediaCard
            prefs[Keys.SHOW_TRIP] = next.showTripCard
            prefs[Keys.SIM_MODE] = next.useSimulationMode
            prefs[Keys.AUTO_DETECT_MEDIA] = next.autoDetectMediaSource
            prefs[Keys.PREFERRED_MEDIA] = next.preferredMediaSource.name
            prefs[Keys.EXP_BT_ACQUIRE] = next.experimentalBtAcquireEnabled
            prefs[Keys.EXP_AM_RDS] = next.experimentalAmRdsEnabled
            prefs[Keys.EXP_CALL_CTRL] = next.experimentalCallControlEnabled
            prefs[Keys.EXP_REMOTE_KEY] = next.experimentalRemoteKeyAlertEnabled
            prefs[Keys.EXP_REMOTE_KEY_SEC] = next.experimentalRemoteKeySensitivitySec
            prefs[Keys.VOICE_ALERTS] = next.voiceAlertsEnabled
            prefs[Keys.GREETING] = next.startupGreetingEnabled
            prefs[Keys.ALERT_DOOR] = next.alertDoorEnabled
            prefs[Keys.ALERT_TRUNK] = next.alertTrunkEnabled
            prefs[Keys.ALERT_HANDBRAKE] = next.alertHandbrakeEnabled
            prefs[Keys.ALERT_TPMS] = next.alertTpmsEnabled
            prefs[Keys.ALERT_OVERSPEED] = next.alertOverspeedEnabled
            prefs[Keys.OVERSPEED_KMH] = next.overspeedThresholdKmh
            prefs[Keys.ALERT_LIGHTS] = next.alertLightsLeftOnEnabled
            prefs[Keys.VOICE_VOL] = next.alertVoiceVolumePercent
            prefs[Keys.QUIET_HOURS] = next.quietHoursEnabled
            prefs[Keys.QUIET_START] = next.quietStartHour
            prefs[Keys.QUIET_END] = next.quietEndHour
            prefs[Keys.PREFERRED_NAV] = next.preferredNavPackage
            prefs[Keys.SAVE_GPS_TRIPS] = next.saveGpsTripLocations
            prefs[Keys.ODO_PREF] = next.odometerPreference.name
            prefs[Keys.EMERGENCY_HOLD_MS] = next.emergencyExitHoldMs
            prefs[Keys.FLOATING_RETURN] = next.floatingReturnEnabled
            prefs[Keys.SCREENSAVER_SEC] = next.screensaverIdleSeconds
            prefs[Keys.SCREENSAVER_ENABLED] = next.screensaverEnabled
            prefs[Keys.WEATHER_CITY] = next.weatherCityLabel
            prefs[Keys.WEATHER_LAT] = next.weatherLat
            prefs[Keys.WEATHER_LON] = next.weatherLon
            prefs[Keys.CUSTOM_BG_URI] = next.customBackgroundUri
        }
    }

    suspend fun resetDefaults() {
        context.cockpitDataStore.edit { it.clear() }
    }

    suspend fun saveInitialBrightness(value: Int) {
        context.cockpitDataStore.edit { prefs ->
            if (!prefs.contains(Keys.SAVED_BRIGHTNESS)) {
                prefs[Keys.SAVED_BRIGHTNESS] = value
            }
        }
    }

    val savedInitialBrightness: Flow<Int?> = context.cockpitDataStore.data.map { it[Keys.SAVED_BRIGHTNESS] }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return try {
            enumValueOf<T>(raw)
        } catch (_: Throwable) {
            default
        }
    }
}
