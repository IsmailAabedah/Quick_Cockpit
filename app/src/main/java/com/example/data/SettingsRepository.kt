package com.example.data

import android.content.Context
import android.content.SharedPreferences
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
import com.example.model.AlertVoicePersona
import com.example.model.AnimationIntensity
import com.example.model.AppLanguage
import com.example.model.AppDrawerStartTab
import com.example.model.AudioControlPolicy
import com.example.model.AudioEqPreset
import com.example.model.BtControlRoute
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
import com.example.model.ScreensaverStyle
import com.example.model.ThemePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private val Context.cockpitDataStore: DataStore<Preferences> by preferencesDataStore(name = "quick_cockpit_settings")

class SettingsRepository(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val fastCacheName: String = "quick_cockpit_settings_fast_cache",
    private val settingsDataStore: DataStore<Preferences> = context.cockpitDataStore
) {

    private val fastCache: SharedPreferences by lazy {
        context.applicationContext.getSharedPreferences(fastCacheName, Context.MODE_PRIVATE)
    }

    private val _settingsState by lazy {
        MutableStateFlow(readFromFastCacheOrDefault())
    }
    val settingsState: StateFlow<LauncherSettings> by lazy { _settingsState.asStateFlow() }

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
        val TOUCH_FEEDBACK_ENABLED = booleanPreferencesKey("touch_feedback_enabled")
        val TOUCH_FEEDBACK_VOLUME = intPreferencesKey("touch_feedback_volume")
        val SPEED_UNIT = stringPreferencesKey("speed_unit")
        val PRESSURE_UNIT = stringPreferencesKey("pressure_unit")
        val USE_FAHRENHEIT = booleanPreferencesKey("use_fahrenheit")
        val DAY_NIGHT = stringPreferencesKey("day_night")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val SHOW_VEHICLE = booleanPreferencesKey("show_vehicle")
        val SHOW_WEATHER = booleanPreferencesKey("show_weather")
        val SHOW_MEDIA = booleanPreferencesKey("show_media")
        val SHOW_TRIP = booleanPreferencesKey("show_trip")
        val HOME_SHOW_SENSORS = booleanPreferencesKey("home_show_sensors")
        val HOME_SHOW_NAV = booleanPreferencesKey("home_show_nav")
        val HOME_CUSTOM_LAYOUT = booleanPreferencesKey("home_custom_layout")
        val HOME_MODULE_ORDER = stringPreferencesKey("home_module_order")
        val SIM_MODE = booleanPreferencesKey("sim_mode")
        val AUTO_DETECT_MEDIA = booleanPreferencesKey("auto_detect_media")
        val PREFERRED_MEDIA = stringPreferencesKey("preferred_media")
        val AUDIO_EQ_PRESET = stringPreferencesKey("audio_eq_preset")
        val LOUDNESS_BASS_REDUCTION = intPreferencesKey("loudness_bass_reduction")
        val LOUDNESS_BASS_BASE = intPreferencesKey("loudness_bass_base")
        val BT_PLAY_PAUSE_ROUTE = stringPreferencesKey("bt_play_pause_route")
        val BT_NEXT_ROUTE = stringPreferencesKey("bt_next_route")
        val BT_PREV_ROUTE = stringPreferencesKey("bt_prev_route")
        val PREVENT_AUTO_DIM = booleanPreferencesKey("prevent_auto_dim")
        val EXP_REMOTE_KEY = booleanPreferencesKey("exp_remote_key")
        val EXP_REMOTE_KEY_SEC = intPreferencesKey("exp_remote_key_sec")
        val VOICE_ALERTS = booleanPreferencesKey("voice_alerts")
        val GREETING = booleanPreferencesKey("greeting")
        val ALERT_DOOR = booleanPreferencesKey("alert_door")
        val ALERT_TRUNK = booleanPreferencesKey("alert_trunk")
        val ALERT_HANDBRAKE = booleanPreferencesKey("alert_handbrake")
        val ALERT_SEATBELT = booleanPreferencesKey("alert_seatbelt")
        val INVERT_SEATBELT = booleanPreferencesKey("invert_seatbelt")
        val ALERT_TPMS = booleanPreferencesKey("alert_tpms")
        val ALERT_OVERSPEED = booleanPreferencesKey("alert_overspeed")
        val ALERT_OVERSPEED_VOICE = booleanPreferencesKey("alert_overspeed_voice")
        val OVERSPEED_KMH = intPreferencesKey("overspeed_kmh")
        val ALERT_LIGHTS = booleanPreferencesKey("alert_lights")
        val VOICE_VOL = intPreferencesKey("voice_vol")
        val ALERT_VOICE_PERSONA = stringPreferencesKey("alert_voice_persona")
        val ALERT_SPEECH_RATE = floatPreferencesKey("alert_speech_rate")
        val SMART_ALERT_FILTER = booleanPreferencesKey("smart_alert_filter")
        val QUIET_HOURS = booleanPreferencesKey("quiet_hours")
        val QUIET_START = intPreferencesKey("quiet_start")
        val QUIET_END = intPreferencesKey("quiet_end")
        val DANGER_ALERTS = booleanPreferencesKey("danger_alerts")
        val DANGER_DOOR_MOVING = booleanPreferencesKey("danger_door_moving")
        val DANGER_SEATBELT_MOVING = booleanPreferencesKey("danger_seatbelt_moving")
        val DANGER_HANDBRAKE_MOVING = booleanPreferencesKey("danger_handbrake_moving")
        val DANGER_COOLDOWN_SEC = intPreferencesKey("danger_cooldown_sec")
        val MIGRATED_DANGER_COOLDOWN_V2 = booleanPreferencesKey("migrated_danger_cooldown_v2")
        val DIAG_FILE_LOGGING = booleanPreferencesKey("diag_file_logging")
        val PREFERRED_NAV = stringPreferencesKey("preferred_nav")
        val APP_DRAWER_START_TAB = stringPreferencesKey("app_drawer_start_tab")
        val SAVE_GPS_TRIPS = booleanPreferencesKey("save_gps_trips")
        val ODO_PREF = stringPreferencesKey("odo_pref")
        val FLOATING_RETURN = booleanPreferencesKey("floating_return")
        val MIGRATED_FLOATING_RETURN_DEFAULT_V1 = booleanPreferencesKey("migrated_floating_return_default_v1")
        val SCREENSAVER_SEC = intPreferencesKey("screensaver_sec")
        val SCREENSAVER_ENABLED = booleanPreferencesKey("screensaver_enabled")
        val SCREENSAVER_NO_DRIVE = booleanPreferencesKey("screensaver_no_drive")
        val SCREENSAVER_STYLE = stringPreferencesKey("screensaver_style")
        val SCREENSAVER_VEHICLE_INFO = booleanPreferencesKey("screensaver_vehicle_info")
        val SCREENSAVER_MEDIA_INFO = booleanPreferencesKey("screensaver_media_info")
        val SCREENSAVER_WEATHER_INFO = booleanPreferencesKey("screensaver_weather_info")
        val WEATHER_USE_VEHICLE_LOCATION = booleanPreferencesKey("weather_use_vehicle_location")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val WEATHER_LAT = doublePreferencesKey("weather_lat")
        val WEATHER_LON = doublePreferencesKey("weather_lon")
        val CUSTOM_BG_URI = stringPreferencesKey("custom_bg_uri")
        val SAVED_BRIGHTNESS = intPreferencesKey("saved_brightness")
        val LOCKED_BRIGHTNESS_LEVEL = intPreferencesKey("locked_brightness_level")
        val TOP_BAR_SCALE = floatPreferencesKey("top_bar_scale")
        val TOP_BAR_CLOCK = booleanPreferencesKey("top_bar_clock")
        val TOP_BAR_MEDIA = booleanPreferencesKey("top_bar_media")
        val TOP_BAR_AMBIENT = booleanPreferencesKey("top_bar_ambient")
        val TOP_BAR_USB = booleanPreferencesKey("top_bar_usb")
        val TOP_BAR_GPS = booleanPreferencesKey("top_bar_gps")
        val TOP_BAR_WIFI = booleanPreferencesKey("top_bar_wifi")
        val TOP_BAR_BT = booleanPreferencesKey("top_bar_bt")
        val TOP_BAR_NAV = booleanPreferencesKey("top_bar_nav")
        val TOP_BAR_DIAG = booleanPreferencesKey("top_bar_diag")
        val TOP_BAR_SETTINGS = booleanPreferencesKey("top_bar_settings")
        val TOP_BAR_FACTORY = booleanPreferencesKey("top_bar_factory")
        val WRITE_SEQ = longPreferencesKey("write_seq")
    }

    private val cacheLock = Any()

    /**
     * Publishes a settings snapshot only when it is not older than the cached revision.
     * DataStore operations are serialized, but their caller coroutines can resume in a different
     * order; the revision check prevents a late older write from reverting the live UI or cache.
     */
    private fun publishSnapshot(snapshot: LauncherSettings, sequence: Long) {
        synchronized(cacheLock) {
            val cachedSequence = fastCache.getLong("write_seq", 0L)
            if (shouldPublishSettingsSnapshot(sequence, cachedSequence)) {
                writeFastCache(snapshot, sequence)
                _settingsState.value = snapshot
            }
        }
    }

    private fun readFromPreferences(p: Preferences): LauncherSettings = LauncherSettings(
        layout = enumOrDefault(p[Keys.LAYOUT], DashboardLayoutType.LUXURY_COCKPIT),
        palette = enumOrDefault(p[Keys.PALETTE], ThemePalette.MIDNIGHT_LUXURY),
        customAccentHex = p[Keys.CUSTOM_ACCENT] ?: 0xFF38BDF8L,
        gaugeStyle = enumOrDefault(p[Keys.GAUGE_STYLE], GaugeStyle.CIRCULAR),
        numeralStyle = enumOrDefault(p[Keys.NUMERAL_STYLE], NumeralStyle.WESTERN),
        language = enumOrDefault(p[Keys.LANGUAGE], AppLanguage.AR),
        calendarType = enumOrDefault(p[Keys.CALENDAR_TYPE], CalendarType.GREGORIAN),
        use24HourClock = p[Keys.USE_24H] ?: true,
        animationIntensity = enumOrDefault(p[Keys.ANIM_INTENSITY], AnimationIntensity.SUBTLE),
        touchFeedbackEnabled = p[Keys.TOUCH_FEEDBACK_ENABLED] ?: true,
        touchFeedbackVolumePercent = (p[Keys.TOUCH_FEEDBACK_VOLUME] ?: 35).coerceIn(0, 100),
        speedUnit = enumOrDefault(p[Keys.SPEED_UNIT], SpeedUnit.KMH),
        pressureUnit = enumOrDefault(p[Keys.PRESSURE_UNIT], PressureUnit.BAR),
        useFahrenheit = p[Keys.USE_FAHRENHEIT] ?: false,
        dayNightMode = enumOrDefault(p[Keys.DAY_NIGHT], DayNightMode.AUTO),
        fontScale = (p[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.25f),
        showVehicleGraphic = p[Keys.SHOW_VEHICLE] ?: true,
        showWeatherCard = p[Keys.SHOW_WEATHER] ?: true,
        showMediaCard = p[Keys.SHOW_MEDIA] ?: true,
        showTripCard = p[Keys.SHOW_TRIP] ?: true,
        homeShowSensors = p[Keys.HOME_SHOW_SENSORS] ?: true,
        homeShowNavShortcut = p[Keys.HOME_SHOW_NAV] ?: true,
        homeCustomLayoutEnabled = p[Keys.HOME_CUSTOM_LAYOUT] ?: false,
        homeModuleOrder = p[Keys.HOME_MODULE_ORDER] ?: LauncherSettings().homeModuleOrder,
        useSimulationMode = p[Keys.SIM_MODE] ?: false,
        autoDetectMediaSource = p[Keys.AUTO_DETECT_MEDIA] ?: true,
        preferredMediaSource = enumOrDefault(p[Keys.PREFERRED_MEDIA], MediaSourceType.RADIO),
        audioEqPreset = enumOrDefault(p[Keys.AUDIO_EQ_PRESET], AudioEqPreset.STANDARD),
        loudnessBassReduction = AudioControlPolicy.clampLoudnessBassReduction(p[Keys.LOUDNESS_BASS_REDUCTION] ?: 0),
        loudnessBassBase = (p[Keys.LOUDNESS_BASS_BASE] ?: -1).let { if (it in 0..14) it else -1 },
        btPlayPauseRoute = enumOrDefault(p[Keys.BT_PLAY_PAUSE_ROUTE], BtControlRoute.A1_80MS),
        btNextRoute = enumOrDefault(p[Keys.BT_NEXT_ROUTE], BtControlRoute.A1_80MS),
        btPrevRoute = enumOrDefault(p[Keys.BT_PREV_ROUTE], BtControlRoute.A1_80MS),
        preventAutoBrightnessDim = p[Keys.PREVENT_AUTO_DIM] ?: true,
        lockedBrightnessLevel = p[Keys.LOCKED_BRIGHTNESS_LEVEL] ?: -1,
        topBarElementScale = (p[Keys.TOP_BAR_SCALE] ?: 1.0f).coerceIn(0.80f, 1.15f),
        topBarShowClock = p[Keys.TOP_BAR_CLOCK] ?: true,
        topBarShowMediaPill = p[Keys.TOP_BAR_MEDIA] ?: true,
        topBarShowAmbientTemp = p[Keys.TOP_BAR_AMBIENT] ?: true,
        topBarShowUsb = p[Keys.TOP_BAR_USB] ?: true,
        topBarShowGps = p[Keys.TOP_BAR_GPS] ?: true,
        topBarShowWifi = p[Keys.TOP_BAR_WIFI] ?: true,
        topBarShowBluetooth = p[Keys.TOP_BAR_BT] ?: true,
        topBarShowNav = p[Keys.TOP_BAR_NAV] ?: true,
        topBarShowDiagnostics = p[Keys.TOP_BAR_DIAG] ?: true,
        topBarShowSettings = p[Keys.TOP_BAR_SETTINGS] ?: true,
        topBarShowFactoryExit = p[Keys.TOP_BAR_FACTORY] ?: true,
        experimentalRemoteKeyAlertEnabled = p[Keys.EXP_REMOTE_KEY] ?: false,
        experimentalRemoteKeySensitivitySec = p[Keys.EXP_REMOTE_KEY_SEC] ?: 8,
        voiceAlertsEnabled = p[Keys.VOICE_ALERTS] ?: true,
        startupGreetingEnabled = p[Keys.GREETING] ?: true,
        alertDoorEnabled = p[Keys.ALERT_DOOR] ?: true,
        alertTrunkEnabled = p[Keys.ALERT_TRUNK] ?: true,
        alertHandbrakeEnabled = p[Keys.ALERT_HANDBRAKE] ?: true,
        alertSeatbeltEnabled = p[Keys.ALERT_SEATBELT] ?: true,
        invertSeatbeltPolarity = p[Keys.INVERT_SEATBELT] ?: false,
        alertTpmsEnabled = p[Keys.ALERT_TPMS] ?: true,
        alertOverspeedEnabled = p[Keys.ALERT_OVERSPEED] ?: true,
        alertOverspeedVoiceEnabled = p[Keys.ALERT_OVERSPEED_VOICE] ?: false,
        overspeedThresholdKmh = p[Keys.OVERSPEED_KMH] ?: 120,
        alertLightsLeftOnEnabled = p[Keys.ALERT_LIGHTS] ?: true,
        alertVoiceVolumePercent = p[Keys.VOICE_VOL] ?: 85,
        alertVoicePersona = enumOrDefault(p[Keys.ALERT_VOICE_PERSONA], AlertVoicePersona.NEURAL_FEMALE),
        alertSpeechRate = (p[Keys.ALERT_SPEECH_RATE] ?: 1.08f).coerceIn(0.85f, 1.45f),
        smartAlertFilteringEnabled = p[Keys.SMART_ALERT_FILTER] ?: true,
        quietHoursEnabled = p[Keys.QUIET_HOURS] ?: false,
        quietStartHour = p[Keys.QUIET_START] ?: 23,
        quietEndHour = p[Keys.QUIET_END] ?: 6,
        dangerAlertsEnabled = p[Keys.DANGER_ALERTS] ?: true,
        dangerDoorWhileMovingEnabled = p[Keys.DANGER_DOOR_MOVING] ?: true,
        dangerSeatbeltWhileMovingEnabled = p[Keys.DANGER_SEATBELT_MOVING] ?: true,
        dangerHandbrakeWhileMovingEnabled = p[Keys.DANGER_HANDBRAKE_MOVING] ?: true,
        dangerRepeatCooldownSec = run {
            val raw = p[Keys.DANGER_COOLDOWN_SEC]
            val migrated = p[Keys.MIGRATED_DANGER_COOLDOWN_V2] == true
            if (!migrated && (raw == null || raw == 25)) 5 else (raw ?: 5).coerceIn(4, 60)
        },
        diagnosticFileLoggingEnabled = p[Keys.DIAG_FILE_LOGGING] ?: true,
        preferredNavPackage = p[Keys.PREFERRED_NAV] ?: "",
        appDrawerStartTab = enumOrDefault(p[Keys.APP_DRAWER_START_TAB], AppDrawerStartTab.ALL),
        saveGpsTripLocations = p[Keys.SAVE_GPS_TRIPS] ?: false,
        odometerPreference = enumOrDefault(p[Keys.ODO_PREF], OdometerPreference.AUTO_ICM_FIRST),
        floatingReturnEnabled = p[Keys.FLOATING_RETURN] ?: true,
        screensaverIdleSeconds = p[Keys.SCREENSAVER_SEC] ?: 120,
        screensaverEnabled = p[Keys.SCREENSAVER_ENABLED] ?: false,
        screensaverDisableWhileDriving = p[Keys.SCREENSAVER_NO_DRIVE] ?: true,
        screensaverStyle = enumOrDefault(p[Keys.SCREENSAVER_STYLE], ScreensaverStyle.LUXURY),
        screensaverShowVehicleInfo = p[Keys.SCREENSAVER_VEHICLE_INFO] ?: true,
        screensaverShowMediaInfo = p[Keys.SCREENSAVER_MEDIA_INFO] ?: true,
        screensaverShowWeatherInfo = p[Keys.SCREENSAVER_WEATHER_INFO] ?: true,
        weatherUseVehicleLocation = p[Keys.WEATHER_USE_VEHICLE_LOCATION] ?: true,
        weatherCityLabel = p[Keys.WEATHER_CITY] ?: "Tehran",
        weatherLat = p[Keys.WEATHER_LAT] ?: 35.6892,
        weatherLon = p[Keys.WEATHER_LON] ?: 51.3890,
        customBackgroundUri = p[Keys.CUSTOM_BG_URI] ?: ""
    )

    val settings: Flow<LauncherSettings> = settingsDataStore.data
        .map { p -> (p[Keys.WRITE_SEQ] ?: 0L) to readFromPreferences(p) }
        .onEach { (seq, synced) -> publishSnapshot(synced, seq) }
        .map { (_, synced) -> synced }

    init {
        scope.launch {
            // Remove preferences belonging to the retired automatic driving/stopped profile feature.
            settingsDataStore.edit { prefs ->
                if (prefs[Keys.MIGRATED_FLOATING_RETURN_DEFAULT_V1] != true) {
                    prefs[Keys.FLOATING_RETURN] = true
                    prefs[Keys.MIGRATED_FLOATING_RETURN_DEFAULT_V1] = true
                }
                prefs.remove(booleanPreferencesKey("auto_drive_mode"))
                prefs.remove(stringPreferencesKey("drive_mode_layout"))
                prefs.remove(booleanPreferencesKey("startup_welcome"))
                prefs.remove(intPreferencesKey("startup_welcome_duration"))
                // Retire only the three unused experimental switches; keep the remote-key alert preference.
                prefs.remove(booleanPreferencesKey("exp_bt_acquire"))
                prefs.remove(booleanPreferencesKey("exp_am_rds"))
                prefs.remove(booleanPreferencesKey("exp_call_ctrl"))
                prefs.remove(longPreferencesKey("emergency_hold_ms"))
            }
            fastCache.edit()
                .remove("auto_drive_mode")
                .remove("drive_mode_layout")
                .remove("startup_welcome")
                .remove("startup_welcome_duration")
                .remove("exp_bt_acquire")
                .remove("exp_am_rds")
                .remove("exp_call_ctrl")
                .remove("emergency_hold_ms")
                .apply()
            settings.collect { }
        }
    }

    suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
        var nextSnapshot: LauncherSettings? = null
        var nextSeq = 0L
        settingsDataStore.edit { prefs ->
            val cur = readFromPreferences(prefs)
            val next = transform(cur)
            nextSnapshot = next
            nextSeq = nextSettingsWriteSequence(prefs[Keys.WRITE_SEQ] ?: 0L)
            prefs[Keys.WRITE_SEQ] = nextSeq
            prefs[Keys.LAYOUT] = next.layout.name
            prefs[Keys.PALETTE] = next.palette.name
            prefs[Keys.CUSTOM_ACCENT] = next.customAccentHex
            prefs[Keys.GAUGE_STYLE] = next.gaugeStyle.name
            prefs[Keys.NUMERAL_STYLE] = next.numeralStyle.name
            prefs[Keys.LANGUAGE] = next.language.name
            prefs[Keys.CALENDAR_TYPE] = next.calendarType.name
            prefs[Keys.USE_24H] = next.use24HourClock
            prefs[Keys.ANIM_INTENSITY] = next.animationIntensity.name
            prefs[Keys.TOUCH_FEEDBACK_ENABLED] = next.touchFeedbackEnabled
            prefs[Keys.TOUCH_FEEDBACK_VOLUME] = next.touchFeedbackVolumePercent.coerceIn(0, 100)
            prefs[Keys.SPEED_UNIT] = next.speedUnit.name
            prefs[Keys.PRESSURE_UNIT] = next.pressureUnit.name
            prefs[Keys.USE_FAHRENHEIT] = next.useFahrenheit
            prefs[Keys.DAY_NIGHT] = next.dayNightMode.name
            prefs[Keys.FONT_SCALE] = next.fontScale
            prefs[Keys.SHOW_VEHICLE] = next.showVehicleGraphic
            prefs[Keys.SHOW_WEATHER] = next.showWeatherCard
            prefs[Keys.SHOW_MEDIA] = next.showMediaCard
            prefs[Keys.SHOW_TRIP] = next.showTripCard
            prefs[Keys.HOME_SHOW_SENSORS] = next.homeShowSensors
            prefs[Keys.HOME_SHOW_NAV] = next.homeShowNavShortcut
            prefs[Keys.HOME_CUSTOM_LAYOUT] = next.homeCustomLayoutEnabled
            prefs[Keys.HOME_MODULE_ORDER] = next.homeModuleOrder
            prefs[Keys.SIM_MODE] = next.useSimulationMode
            prefs[Keys.AUTO_DETECT_MEDIA] = next.autoDetectMediaSource
            prefs[Keys.PREFERRED_MEDIA] = next.preferredMediaSource.name
            prefs[Keys.AUDIO_EQ_PRESET] = next.audioEqPreset.name
            prefs[Keys.LOUDNESS_BASS_REDUCTION] = AudioControlPolicy.clampLoudnessBassReduction(next.loudnessBassReduction)
            prefs[Keys.LOUDNESS_BASS_BASE] = next.loudnessBassBase.takeIf { it in 0..14 } ?: -1
            prefs[Keys.BT_PLAY_PAUSE_ROUTE] = next.btPlayPauseRoute.name
            prefs[Keys.BT_NEXT_ROUTE] = next.btNextRoute.name
            prefs[Keys.BT_PREV_ROUTE] = next.btPrevRoute.name
            prefs[Keys.PREVENT_AUTO_DIM] = next.preventAutoBrightnessDim
            prefs[Keys.LOCKED_BRIGHTNESS_LEVEL] = next.lockedBrightnessLevel
            prefs[Keys.TOP_BAR_SCALE] = next.topBarElementScale.coerceIn(0.80f, 1.15f)
            prefs[Keys.TOP_BAR_CLOCK] = next.topBarShowClock
            prefs[Keys.TOP_BAR_MEDIA] = next.topBarShowMediaPill
            prefs[Keys.TOP_BAR_AMBIENT] = next.topBarShowAmbientTemp
            prefs[Keys.TOP_BAR_USB] = next.topBarShowUsb
            prefs[Keys.TOP_BAR_GPS] = next.topBarShowGps
            prefs[Keys.TOP_BAR_WIFI] = next.topBarShowWifi
            prefs[Keys.TOP_BAR_BT] = next.topBarShowBluetooth
            prefs[Keys.TOP_BAR_NAV] = next.topBarShowNav
            prefs[Keys.TOP_BAR_DIAG] = next.topBarShowDiagnostics
            prefs[Keys.TOP_BAR_SETTINGS] = next.topBarShowSettings
            prefs[Keys.TOP_BAR_FACTORY] = next.topBarShowFactoryExit
            prefs[Keys.EXP_REMOTE_KEY] = next.experimentalRemoteKeyAlertEnabled
            prefs[Keys.EXP_REMOTE_KEY_SEC] = next.experimentalRemoteKeySensitivitySec
            prefs[Keys.VOICE_ALERTS] = next.voiceAlertsEnabled
            prefs[Keys.GREETING] = next.startupGreetingEnabled
            prefs[Keys.ALERT_DOOR] = next.alertDoorEnabled
            prefs[Keys.ALERT_TRUNK] = next.alertTrunkEnabled
            prefs[Keys.ALERT_HANDBRAKE] = next.alertHandbrakeEnabled
            prefs[Keys.ALERT_SEATBELT] = next.alertSeatbeltEnabled
            prefs[Keys.INVERT_SEATBELT] = next.invertSeatbeltPolarity
            prefs[Keys.ALERT_TPMS] = next.alertTpmsEnabled
            prefs[Keys.ALERT_OVERSPEED] = next.alertOverspeedEnabled
            prefs[Keys.ALERT_OVERSPEED_VOICE] = next.alertOverspeedVoiceEnabled
            prefs[Keys.OVERSPEED_KMH] = next.overspeedThresholdKmh
            prefs[Keys.ALERT_LIGHTS] = next.alertLightsLeftOnEnabled
            prefs[Keys.VOICE_VOL] = next.alertVoiceVolumePercent
            prefs[Keys.ALERT_VOICE_PERSONA] = next.alertVoicePersona.name
            prefs[Keys.ALERT_SPEECH_RATE] = next.alertSpeechRate.coerceIn(0.85f, 1.45f)
            prefs[Keys.SMART_ALERT_FILTER] = next.smartAlertFilteringEnabled
            prefs[Keys.QUIET_HOURS] = next.quietHoursEnabled
            prefs[Keys.QUIET_START] = next.quietStartHour
            prefs[Keys.QUIET_END] = next.quietEndHour
            prefs[Keys.DANGER_ALERTS] = next.dangerAlertsEnabled
            prefs[Keys.DANGER_DOOR_MOVING] = next.dangerDoorWhileMovingEnabled
            prefs[Keys.DANGER_SEATBELT_MOVING] = next.dangerSeatbeltWhileMovingEnabled
            prefs[Keys.DANGER_HANDBRAKE_MOVING] = next.dangerHandbrakeWhileMovingEnabled
            prefs[Keys.DANGER_COOLDOWN_SEC] = next.dangerRepeatCooldownSec.coerceIn(4, 60)
            prefs[Keys.MIGRATED_DANGER_COOLDOWN_V2] = true
            prefs[Keys.DIAG_FILE_LOGGING] = next.diagnosticFileLoggingEnabled
            prefs[Keys.PREFERRED_NAV] = next.preferredNavPackage
            prefs[Keys.APP_DRAWER_START_TAB] = next.appDrawerStartTab.name
            prefs[Keys.SAVE_GPS_TRIPS] = next.saveGpsTripLocations
            prefs[Keys.ODO_PREF] = next.odometerPreference.name
            prefs[Keys.FLOATING_RETURN] = next.floatingReturnEnabled
            prefs[Keys.SCREENSAVER_SEC] = next.screensaverIdleSeconds
            prefs[Keys.SCREENSAVER_ENABLED] = next.screensaverEnabled
            prefs[Keys.SCREENSAVER_NO_DRIVE] = next.screensaverDisableWhileDriving
            prefs[Keys.SCREENSAVER_STYLE] = next.screensaverStyle.name
            prefs[Keys.SCREENSAVER_VEHICLE_INFO] = next.screensaverShowVehicleInfo
            prefs[Keys.SCREENSAVER_MEDIA_INFO] = next.screensaverShowMediaInfo
            prefs[Keys.SCREENSAVER_WEATHER_INFO] = next.screensaverShowWeatherInfo
            prefs[Keys.WEATHER_USE_VEHICLE_LOCATION] = next.weatherUseVehicleLocation
            prefs[Keys.WEATHER_CITY] = next.weatherCityLabel
            prefs[Keys.WEATHER_LAT] = next.weatherLat
            prefs[Keys.WEATHER_LON] = next.weatherLon
            prefs[Keys.CUSTOM_BG_URI] = next.customBackgroundUri
        }
        nextSnapshot?.let { publishSnapshot(it, nextSeq) }
    }

    /**
     * Portable JSON backup of launcher settings only. Vehicle, trip, fuel and maintenance records stay separate.
     */
    suspend fun exportBackupJson(): String {
        // Materialize defaults too, so a fresh install can produce a complete backup.
        update { it }
        val preferences = settingsDataStore.data.first()
        val entries = JSONArray()
        preferences.asMap().entries.sortedBy { it.key.name }.forEach { (key, value) ->
            val type = when (value) {
                is String -> "string"
                is Boolean -> "boolean"
                is Int -> "int"
                is Long -> "long"
                is Float -> "float"
                is Double -> "double"
                else -> return@forEach
            }
            entries.put(
                JSONObject()
                    .put("key", key.name)
                    .put("type", type)
                    .put("value", value.toString())
            )
        }
        return JSONObject()
            .put("format", "quick-cockpit-settings")
            .put("version", 1)
            .put("createdAt", System.currentTimeMillis())
            .put("entries", entries)
            .toString(2)
    }

    /**
     * Restores only known preference keys. Unknown keys from later backups are safely skipped.
     * Invalid input is rejected before the existing settings are changed.
     */
    suspend fun validateBackupJson(rawJson: String, requireComplete: Boolean = false) {
        require(rawJson.isNotBlank() && rawJson.length <= 1_000_000) { "Invalid backup size" }
        val root = JSONObject(rawJson)
        require(root.optString("format") == "quick-cockpit-settings") { "Unsupported backup file" }
        require(root.optInt("version", -1) == 1) { "Unsupported backup version" }
        val entries = root.optJSONArray("entries") ?: throw IllegalArgumentException("Missing settings")
        require(entries.length() in 1..200) { "Invalid settings entry count" }
        update { it }
        val expectedTypes = settingsDataStore.data.first().asMap().entries
            .associate { (key, value) -> key.name to backupValueType(value) }
        val seenKeys = HashSet<String>()
        var compatibleCount = 0
        for (index in 0 until entries.length()) {
            val item = entries.optJSONObject(index)
                ?: throw IllegalArgumentException("Invalid settings entry")
            val name = item.optString("key")
            val type = item.optString("type")
            val value = item.optString("value")
            require(name.isNotBlank() && name.length <= 100 && value.length <= 10_000) {
                "Invalid settings entry"
            }
            require(seenKeys.add(name)) { "Duplicate settings key" }
            val expectedType = expectedTypes[name] ?: continue
            require(expectedType == type) { "Settings value type mismatch: $name" }
            val valid = when (type) {
                "string" -> true
                "boolean" -> value == "true" || value == "false"
                "int" -> value.toIntOrNull() != null
                "long" -> value.toLongOrNull() != null
                "float" -> value.toFloatOrNull()?.isFinite() == true
                "double" -> value.toDoubleOrNull()?.isFinite() == true
                else -> false
            }
            require(valid) { "Invalid settings value: $name" }
            compatibleCount++
        }
        require(compatibleCount > 0) { "No compatible settings found" }
        if (requireComplete) {
            val excludedKeys = setOf(
                "write_seq",
                "custom_bg_uri",
                "saved_brightness",
                "saved_initial_brightness",
                // Older settings archives predate this optional apps-page preference.
                "app_drawer_start_tab",
                // Optional audio-compensation settings were added after earlier complete archives.
                "loudness_bass_reduction",
                "loudness_bass_base"
            )
            val missing = expectedTypes.keys.filterNot { key ->
                key.startsWith("migrated_") || key in excludedKeys || key in seenKeys
            }
            require(missing.isEmpty()) {
                "Incomplete settings archive; missing " + missing.size + " setting(s)"
            }
        }
    }
    suspend fun importBackupJson(rawJson: String, forceDisableSimulation: Boolean = true) {
        require(rawJson.isNotBlank() && rawJson.length <= 1_000_000) { "Invalid backup size" }
        val root = JSONObject(rawJson)
        require(root.optString("format") == "quick-cockpit-settings") { "Unsupported backup file" }
        require(root.optInt("version", -1) == 1) { "Unsupported backup version" }
        val entries = root.optJSONArray("entries") ?: throw IllegalArgumentException("Missing settings")
        require(entries.length() in 1..200) { "Invalid settings entry count" }

        // Ensure every supported key has a persisted typed default; this gives us a strict
        // name-to-type allowlist and rejects edited or mismatched backup values safely.
        update { it }
        val expectedTypes: Map<String, String> = settingsDataStore.data.first().asMap()
            .entries
            .associate { (key, value) -> key.name to backupValueType(value) }
        val parsed = mutableListOf<Pair<String, Pair<String, String>>>()
        val seenKeys = HashSet<String>()
        for (index in 0 until entries.length()) {
            val item = entries.optJSONObject(index)
                ?: throw IllegalArgumentException("Invalid settings entry")
            val name = item.optString("key")
            val type = item.optString("type")
            val value = item.optString("value")
            require(name.isNotBlank() && name.length <= 100 && value.length <= 10_000) {
                "Invalid settings entry"
            }
            require(seenKeys.add(name)) { "Duplicate settings key" }
            val expectedType = expectedTypes[name] ?: continue
            require(expectedType == type) { "Settings value type mismatch: $name" }
            val valid = when (type) {
                "string" -> true
                "boolean" -> value == "true" || value == "false"
                "int" -> value.toIntOrNull() != null
                "long" -> value.toLongOrNull() != null
                "float" -> value.toFloatOrNull()?.isFinite() == true
                "double" -> value.toDoubleOrNull()?.isFinite() == true
                else -> false
            }
            require(valid) { "Invalid settings value: $name" }
            parsed += name to (type to value)
        }
        require(parsed.isNotEmpty()) { "No compatible settings found" }

        var newSequence = 0L
        settingsDataStore.edit { prefs ->
            newSequence = nextSettingsWriteSequence(prefs[Keys.WRITE_SEQ] ?: 0L)
            // Do not clear the complete DataStore: omitted keys may belong to a newer app
            // version or to device-local state that is intentionally outside this archive.
            parsed.forEach { (name, typed) ->
                val (type, value) = typed
                when (type) {
                    "string" -> prefs[stringPreferencesKey(name)] = value
                    "boolean" -> prefs[booleanPreferencesKey(name)] = value.toBoolean()
                    "int" -> prefs[intPreferencesKey(name)] = value.toInt()
                    "long" -> prefs[longPreferencesKey(name)] = value.toLong()
                    "float" -> prefs[floatPreferencesKey(name)] = value.toFloat()
                    "double" -> prefs[doublePreferencesKey(name)] = value.toDouble()
                }
            }
            // A portable archive must never switch a real head unit into simulation mode.
            // Internal safety snapshots may restore the exact pre-restore setting after rollback.
            if (forceDisableSimulation) {
                prefs[booleanPreferencesKey("sim_mode")] = false
            }
            prefs[Keys.MIGRATED_FLOATING_RETURN_DEFAULT_V1] = true
            prefs[Keys.WRITE_SEQ] = newSequence
        }

        val restoredPreferences = settingsDataStore.data.first()
        val restored = readFromPreferences(restoredPreferences)
        val restoredSequence = restoredPreferences[Keys.WRITE_SEQ] ?: newSequence
        publishSnapshot(restored, restoredSequence)
    }

    private fun backupValueType(value: Any): String = when (value) {
        is String -> "string"
        is Boolean -> "boolean"
        is Int -> "int"
        is Long -> "long"
        is Float -> "float"
        is Double -> "double"
        else -> "unsupported"
    }

    suspend fun resetDefaults() {
        var resetSequence = 0L
        var resetSnapshot = LauncherSettings()
        settingsDataStore.edit { prefs ->
            resetSequence = nextSettingsWriteSequence(prefs[Keys.WRITE_SEQ] ?: 0L)
            // These values describe an active MCU EQ offset. Resetting launcher preferences
            // must not forget the offset while leaving the hardware bass band attenuated.
            val loudnessReduction = AudioControlPolicy.clampLoudnessBassReduction(
                prefs[Keys.LOUDNESS_BASS_REDUCTION] ?: 0
            )
            val loudnessBase = (prefs[Keys.LOUDNESS_BASS_BASE] ?: -1)
                .let { if (it in 0..14) it else -1 }
            prefs.clear()
            prefs[Keys.WRITE_SEQ] = resetSequence
            prefs[Keys.MIGRATED_FLOATING_RETURN_DEFAULT_V1] = true
            prefs[Keys.LOUDNESS_BASS_REDUCTION] = loudnessReduction
            prefs[Keys.LOUDNESS_BASS_BASE] = loudnessBase
            resetSnapshot = LauncherSettings(
                loudnessBassReduction = loudnessReduction,
                loudnessBassBase = loudnessBase
            )
        }
        publishSnapshot(resetSnapshot, resetSequence)
    }

    private fun readFromFastCacheOrDefault(): LauncherSettings {
        val defaults = LauncherSettings()
        val sp = fastCache
        if (!sp.contains("cached_once")) return defaults
        return LauncherSettings(
            layout = enumOrDefault(sp.getString("layout", null), defaults.layout),
            palette = enumOrDefault(sp.getString("palette", null), defaults.palette),
            customAccentHex = sp.getLong("custom_accent", defaults.customAccentHex),
            gaugeStyle = enumOrDefault(sp.getString("gauge_style", null), defaults.gaugeStyle),
            numeralStyle = enumOrDefault(sp.getString("numeral_style", null), defaults.numeralStyle),
            language = enumOrDefault(sp.getString("language", null), defaults.language),
            appDrawerStartTab = enumOrDefault(sp.getString("app_drawer_start_tab", null), defaults.appDrawerStartTab),
            calendarType = enumOrDefault(sp.getString("calendar_type", null), defaults.calendarType),
            use24HourClock = sp.getBoolean("use_24h", defaults.use24HourClock),
            animationIntensity = enumOrDefault(sp.getString("anim_intensity", null), defaults.animationIntensity),
            touchFeedbackEnabled = sp.getBoolean("touch_feedback_enabled", defaults.touchFeedbackEnabled),
            touchFeedbackVolumePercent = sp.getInt("touch_feedback_volume", defaults.touchFeedbackVolumePercent).coerceIn(0, 100),
            speedUnit = enumOrDefault(sp.getString("speed_unit", null), defaults.speedUnit),
            pressureUnit = enumOrDefault(sp.getString("pressure_unit", null), defaults.pressureUnit),
            useFahrenheit = sp.getBoolean("use_fahrenheit", defaults.useFahrenheit),
            dayNightMode = enumOrDefault(sp.getString("day_night", null), defaults.dayNightMode),
            fontScale = sp.getFloat("font_scale", defaults.fontScale).coerceIn(0.85f, 1.25f),
            showVehicleGraphic = sp.getBoolean("show_vehicle", defaults.showVehicleGraphic),
            showWeatherCard = sp.getBoolean("show_weather", defaults.showWeatherCard),
            weatherUseVehicleLocation = sp.getBoolean("weather_use_vehicle_location", defaults.weatherUseVehicleLocation),
            showMediaCard = sp.getBoolean("show_media", defaults.showMediaCard),
            showTripCard = sp.getBoolean("show_trip", defaults.showTripCard),
            homeShowSensors = sp.getBoolean("home_show_sensors", defaults.homeShowSensors),
            homeShowNavShortcut = sp.getBoolean("home_show_nav", defaults.homeShowNavShortcut),
            homeCustomLayoutEnabled = sp.getBoolean("home_custom_layout", defaults.homeCustomLayoutEnabled),
            homeModuleOrder = sp.getString("home_module_order", defaults.homeModuleOrder) ?: defaults.homeModuleOrder,
            useSimulationMode = sp.getBoolean("sim_mode", defaults.useSimulationMode),
            autoDetectMediaSource = sp.getBoolean("auto_detect_media", defaults.autoDetectMediaSource),
            preferredMediaSource = enumOrDefault(sp.getString("preferred_media", null), defaults.preferredMediaSource),
            audioEqPreset = enumOrDefault(sp.getString("audio_eq_preset", null), defaults.audioEqPreset),
            loudnessBassReduction = sp.getInt("loudness_bass_reduction", defaults.loudnessBassReduction)
                .let(AudioControlPolicy::clampLoudnessBassReduction),
            loudnessBassBase = sp.getInt("loudness_bass_base", defaults.loudnessBassBase)
                .let { if (it in 0..14) it else -1 },
            btPlayPauseRoute = enumOrDefault(sp.getString("bt_play_pause_route", null), defaults.btPlayPauseRoute),
            btNextRoute = enumOrDefault(sp.getString("bt_next_route", null), defaults.btNextRoute),
            btPrevRoute = enumOrDefault(sp.getString("bt_prev_route", null), defaults.btPrevRoute),
            preventAutoBrightnessDim = sp.getBoolean("prevent_auto_dim", defaults.preventAutoBrightnessDim),
            lockedBrightnessLevel = sp.getInt("locked_brightness_level", defaults.lockedBrightnessLevel),
            topBarElementScale = sp.getFloat("top_bar_scale", defaults.topBarElementScale).coerceIn(0.80f, 1.15f),
            dangerRepeatCooldownSec = run {
                val raw = sp.getInt("danger_cooldown_sec", defaults.dangerRepeatCooldownSec)
                val migrated = sp.getBoolean("migrated_danger_cooldown_v2", false)
                if (!migrated && raw == 25) defaults.dangerRepeatCooldownSec else raw.coerceIn(4, 60)
            },
            floatingReturnEnabled = sp.getBoolean("floating_return", defaults.floatingReturnEnabled),
            customBackgroundUri = sp.getString("custom_bg_uri", defaults.customBackgroundUri) ?: defaults.customBackgroundUri,
            screensaverStyle = enumOrDefault(sp.getString("screensaver_style", null), defaults.screensaverStyle),
            screensaverShowVehicleInfo = sp.getBoolean("screensaver_vehicle_info", defaults.screensaverShowVehicleInfo),
            screensaverShowMediaInfo = sp.getBoolean("screensaver_media_info", defaults.screensaverShowMediaInfo),
            screensaverShowWeatherInfo = sp.getBoolean("screensaver_weather_info", defaults.screensaverShowWeatherInfo),
        )
    }

    private fun writeFastCache(s: LauncherSettings, writeSeq: Long = fastCache.getLong("write_seq", 0L)) {
        try {
            fastCache.edit()
                .putBoolean("cached_once", true)
                .putLong("write_seq", writeSeq)
                .putString("layout", s.layout.name)
                .putString("palette", s.palette.name)
                .putLong("custom_accent", s.customAccentHex)
                .putString("gauge_style", s.gaugeStyle.name)
                .putString("numeral_style", s.numeralStyle.name)
                .putString("language", s.language.name)
                .putString("app_drawer_start_tab", s.appDrawerStartTab.name)
                .putString("calendar_type", s.calendarType.name)
                .putBoolean("use_24h", s.use24HourClock)
                .putString("anim_intensity", s.animationIntensity.name)
                .putBoolean("touch_feedback_enabled", s.touchFeedbackEnabled)
                .putInt("touch_feedback_volume", s.touchFeedbackVolumePercent.coerceIn(0, 100))
                .putString("speed_unit", s.speedUnit.name)
                .putString("pressure_unit", s.pressureUnit.name)
                .putBoolean("use_fahrenheit", s.useFahrenheit)
                .putString("day_night", s.dayNightMode.name)
                .putFloat("font_scale", s.fontScale)
                .putBoolean("show_vehicle", s.showVehicleGraphic)
                .putBoolean("show_weather", s.showWeatherCard)
                .putBoolean("weather_use_vehicle_location", s.weatherUseVehicleLocation)
                .putBoolean("show_media", s.showMediaCard)
                .putBoolean("show_trip", s.showTripCard)
                .putBoolean("home_show_sensors", s.homeShowSensors)
                .putBoolean("home_show_nav", s.homeShowNavShortcut)
                .putBoolean("home_custom_layout", s.homeCustomLayoutEnabled)
                .putString("home_module_order", s.homeModuleOrder)
                .putBoolean("sim_mode", s.useSimulationMode)
                .putBoolean("auto_detect_media", s.autoDetectMediaSource)
                .putString("preferred_media", s.preferredMediaSource.name)
                .putString("audio_eq_preset", s.audioEqPreset.name)
                .putInt("loudness_bass_reduction", AudioControlPolicy.clampLoudnessBassReduction(s.loudnessBassReduction))
                .putInt("loudness_bass_base", s.loudnessBassBase.takeIf { it in 0..14 } ?: -1)
                .putString("bt_play_pause_route", s.btPlayPauseRoute.name)
                .putString("bt_next_route", s.btNextRoute.name)
                .putString("bt_prev_route", s.btPrevRoute.name)
                .putBoolean("prevent_auto_dim", s.preventAutoBrightnessDim)
                .putInt("locked_brightness_level", s.lockedBrightnessLevel)
                .putFloat("top_bar_scale", s.topBarElementScale)
                .putInt("danger_cooldown_sec", s.dangerRepeatCooldownSec)
                .putBoolean("migrated_danger_cooldown_v2", true)
                .putBoolean("floating_return", s.floatingReturnEnabled)
                .putString("custom_bg_uri", s.customBackgroundUri)
                .putString("screensaver_style", s.screensaverStyle.name)
                .putBoolean("screensaver_vehicle_info", s.screensaverShowVehicleInfo)
                .putBoolean("screensaver_media_info", s.screensaverShowMediaInfo)
                .putBoolean("screensaver_weather_info", s.screensaverShowWeatherInfo)
                .remove("auto_drive_mode")
                .remove("drive_mode_layout")
                .apply()
        } catch (_: Throwable) {
        }
    }

    suspend fun saveInitialBrightness(value: Int) {
        settingsDataStore.edit { prefs ->
            if (!prefs.contains(Keys.SAVED_BRIGHTNESS)) {
                prefs[Keys.SAVED_BRIGHTNESS] = value
            }
        }
    }

    val savedInitialBrightness: Flow<Int?> = settingsDataStore.data.map { it[Keys.SAVED_BRIGHTNESS] }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return try {
            enumValueOf<T>(raw)
        } catch (_: Throwable) {
            default
        }
    }
}
