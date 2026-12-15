package com.example

import android.app.Application
import android.os.SystemClock
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.alerts.ArabicAudioClip
import com.example.data.MaintenanceEntity
import com.example.data.MaintenanceSchedulePolicy
import com.example.data.NotificationEventEntity
import com.example.data.RadioFavoriteEntity
import com.example.data.backup.BackupUiState
import com.example.media.BluetoothMusicCommand
import com.example.media.PhoneFavorite
import com.example.media.PhoneNumberPolicy
import com.example.media.PhoneSerialCommand
import com.example.model.AppInfo
import com.example.model.AudioEqPreset
import com.example.model.BtCallPhase
import com.example.model.BtControlRoute
import com.example.model.DashboardLayoutType
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.UsbTrackItem
import com.example.service.CockpitAccessibilityService
import com.example.service.FloatingReturnController
import com.example.service.FloatingReturnService
import com.example.ui.strings.CockpitStrings
import com.example.ui.strings.LocalizedStrings
import com.example.vehicle.SimulationPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class CockpitRoute {
    DASHBOARD,
    NAVIGATION,
    APP_DRAWER,
    MEDIA,
    VEHICLE_DETAILS,
    TRIP_MAINTENANCE,
    PHONE,
    SETTINGS,
    DIAGNOSTICS,
    NOTIFICATION_CENTER
}

data class NotificationNavigationTarget(
    val requestId: Long,
    val route: CockpitRoute,
    val entityId: String?,
    val subId: String?
)

class CockpitViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as QuickCockpitApplication
    private val db = app.database

    val settings: StateFlow<LauncherSettings> = app.settingsRepository.settingsState
    private val _backupUiState = MutableStateFlow(
        BackupUiState(
            availableModuleIds = app.backupRestoreCoordinator.availableModules().map { it.id },
            autoBackupEnabled = app.backupSettingsStore.isAutoBackupEnabled(),
            hasDestination = app.backupSettingsStore.destinationUri() != null,
            retentionCount = app.backupSettingsStore.retentionCount(),
            lastBackupAtMs = app.backupSettingsStore.lastBackupAtMs()
        )
    )
    val backupUiState: StateFlow<BackupUiState> = _backupUiState.asStateFlow()
    private var pendingCentralRestoreUri: Uri? = null


    val vehicleState = app.vehicleCoordinator.vehicleState
    val mediaState = app.mediaCoordinator.mediaState
    val mcuAudio = app.mcuRepository.audioSettings
    val connectivity = app.connectivityRepository.state
    val currentBrightness: StateFlow<Int> = app.connectivityRepository.screenBrightness
    val weather = app.weatherRepository.weather
    val apps = app.appCatalogRepository.apps
    val navApps = app.appCatalogRepository.navApps
    val savedNavigationDestinations = app.navigationRepository.destinations
    val phoneLinkApp = app.appCatalogRepository.phoneLinkApp
    val liveTrip = app.tripRepository.liveTrip
    val tripHistory = app.tripRepository.tripHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val fuelLogs = app.tripRepository.fuelLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val zeroToHundredMs = app.tripRepository.zeroToHundredMs
    val zeroToHundredState = app.tripRepository.zeroToHundredState
    val maintenanceItems = app.maintenanceRepository.items.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val maintenanceHistory = app.maintenanceRepository.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val factoryReminders = app.maintenanceRepository.factoryReminders
    val activeAlerts = app.alertEngine.activeAlerts
    val notificationEvents = app.notificationEventRepository.events.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val radioFavorites = db.radioFavoriteDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _phoneFavorites = MutableStateFlow(app.phoneFavoritesStore.load())
    val phoneFavorites: StateFlow<List<PhoneFavorite>> = _phoneFavorites.asStateFlow()
    private val _phonePlusAs00 = MutableStateFlow(false)
    val phonePlusAs00: StateFlow<Boolean> = _phonePlusAs00.asStateFlow()
    private val _phoneCallStartedAtElapsedMs = MutableStateFlow<Long?>(null)
    val phoneCallStartedAtElapsedMs: StateFlow<Long?> = _phoneCallStartedAtElapsedMs.asStateFlow()
    private var nextPhoneFavoriteId = run {
        val lowestExistingId = _phoneFavorites.value.minOfOrNull { it.id }
        if (lowestExistingId == null || lowestExistingId == Long.MIN_VALUE) -1L else lowestExistingId - 1L
    }
    val phoneProbeSummary = app.phoneIntegrationRepository.probeSummary
    val tpmsHistory = db.tpmsHistoryDao().observeRecent(4000).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val adapters = app.diagnostics.adapters
    val logs = app.diagnostics.logs
    val rawFrames = app.diagnostics.rawFrames
    val logFileStats = app.diagnostics.logFileCountAndBytes
    val arabicTtsStatus = app.arabicAudioManager.ttsStatus

    private val _currentRoute = MutableStateFlow(CockpitRoute.DASHBOARD)
    val currentRoute: StateFlow<CockpitRoute> = _currentRoute.asStateFlow()

    private val _notificationTarget = MutableStateFlow<NotificationNavigationTarget?>(null)
    val notificationTarget: StateFlow<NotificationNavigationTarget?> = _notificationTarget.asStateFlow()
    private var nextNotificationTargetRequestId = 1L

    private val _forceUsbMediaTab = MutableStateFlow(false)
    val forceUsbMediaTab: StateFlow<Boolean> = _forceUsbMediaTab.asStateFlow()

    private val _previewLayout = MutableStateFlow<DashboardLayoutType?>(null)
    val previewLayout: StateFlow<DashboardLayoutType?> = _previewLayout.asStateFlow()

    private val _screensaverVisible = MutableStateFlow(false)
    val screensaverVisible: StateFlow<Boolean> = _screensaverVisible.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage = _toastMessage.asSharedFlow()

    private val _isLauncherForeground = MutableStateFlow(true)
    private val _isWindowFocused = MutableStateFlow(true)
    private val _lockedBrightnessOverride = MutableStateFlow<Float?>(null)
    val lockedBrightnessOverride: StateFlow<Float?> = _lockedBrightnessOverride.asStateFlow()

    // The floating Back action needs a live AccessibilityService binding, not just an
    // enabled-services settings entry. Reflect the actual connection state in the UI.
    val accessibilityServiceConnected: StateFlow<Boolean> = CockpitAccessibilityService.connectionState

    private var lastTouchMs = System.currentTimeMillis()
    private var floatingReturnServiceStarted: Boolean = false
    private var pendingBrightnessValue: Int? = null
    private var pendingFloatingReturnEnable: Boolean = false
    private var lastAppliedLockState: Triple<Boolean, Int, Boolean>? = null
    private var lastNetAvailable: Boolean = false
    private var lastShowWeatherCard: Boolean = false
    private var lastWeatherAutoFetchMs: Long = 0L

    private fun currentStrings(): CockpitStrings = LocalizedStrings.get(settings.value.language)

    init {
        viewModelScope.launch {
            combine(
                mediaState,
                app.phoneIntegrationRepository.probeSummary
            ) { media, phone ->
                media.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE && phone.phoneConnected
            }.collect { callActive ->
                val hasStart = _phoneCallStartedAtElapsedMs.value != null
                when {
                    callActive && !hasStart ->
                        _phoneCallStartedAtElapsedMs.value = SystemClock.elapsedRealtime()
                    !callActive && hasStart ->
                        _phoneCallStartedAtElapsedMs.value = null
                }
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            val curBrightness = app.connectivityRepository.readScreenBrightness()
            app.settingsRepository.saveInitialBrightness(curBrightness)
            val initialSettings = settings.value
            val initialOdometer = MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
                vehicle = vehicleState.value,
                settings = initialSettings,
                nowMs = System.currentTimeMillis()
            )
            app.maintenanceRepository.seedAndRefresh(initialOdometer, initialSettings.language)
            app.maintenanceRepository.evaluateReminders(initialOdometer, initialSettings.language)
            if (settings.value.showWeatherCard) {
                lastWeatherAutoFetchMs = System.currentTimeMillis()
                refreshWeather()
            }
        }

        // Propagate settings & connectivity into coordinator, logger, alert engine, brightness lock, weather, and trip repo
        viewModelScope.launch {
            combine(
                settings,
                connectivity,
                vehicleState,
                mediaState,
                combine(_isLauncherForeground, _isWindowFocused) { fg, foc -> fg to foc }
            ) { s, c, v, m, (fg, _) ->
                app.diagnostics.setFileLoggingEnabled(s.diagnosticFileLoggingEnabled)
                app.vehicleCoordinator.updateSettings(s)
                app.vehicleCoordinator.updateConnectivity(c)
                app.tripRepository.onVehicleUpdate(v, c, s)
                syncFloatingReturnVisibility(s, v.isInReverse, m.btCallPhase, fg)


                val lockSig = Triple(s.preventAutoBrightnessDim, s.lockedBrightnessLevel, v.isIlluminationOn)
                if (lastAppliedLockState != lockSig) {
                    lastAppliedLockState = lockSig
                    syncBrightnessLock(s)
                }

                val nowMs = System.currentTimeMillis()
                val netJustConnected = c.networkAvailable && !lastNetAvailable
                val weatherJustEnabled = s.showWeatherCard && !lastShowWeatherCard
                val weatherMissing = weather.value.temperatureC == null && (nowMs - lastWeatherAutoFetchMs) > 60_000L
                val weatherStale = (nowMs - weather.value.updatedAtMs) > 30 * 60_000L &&
                    (nowMs - lastWeatherAutoFetchMs) > 60_000L
                if (s.showWeatherCard && (weatherJustEnabled || (c.networkAvailable && (netJustConnected || weatherMissing || weatherStale)))) {
                    lastWeatherAutoFetchMs = nowMs
                    refreshWeather()
                }
                lastNetAvailable = c.networkAvailable
                lastShowWeatherCard = s.showWeatherCard
            }.collect {}
        }

        // Re-evaluate when a fresh selected odometer changes and at least hourly for calendar
        // intervals. Repository-side coalescing keeps CAN update bursts from flooding Room.
        viewModelScope.launch(Dispatchers.IO) {
            var lastEvaluationKey: String? = null
            while (true) {
                val snapshot = settings.value
                val odometer = MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
                    vehicle = vehicleState.value,
                    settings = snapshot,
                    nowMs = System.currentTimeMillis()
                )
                val hourBucket = System.currentTimeMillis() / 3_600_000L
                val key = "${odometer?.toLong() ?: "unavailable"}|${snapshot.language.name}|$hourBucket"
                if (key != lastEvaluationKey) {
                    app.maintenanceRepository.evaluateReminders(odometer, snapshot.language)
                    lastEvaluationKey = key
                }
                delay(30_000L)
            }
        }

        // Preserve the existing ZhongHong Logic Domain 2 media-button handling.
        viewModelScope.launch {
            app.logicRepository.mediaButtons.collect { evt ->
                app.mediaCoordinator.onLogicMediaButton(evt)
            }
        }
    }

    fun onAndroidKeyDown(keyCode: Int): Boolean {
        return when (keyCode) {
            android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> {
                mediaNext()
                true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                mediaPrev()
                true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_STOP -> {
                mediaStop()
                true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY,
            android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                mediaPlayPause()
                true
            }
            else -> false
        }
    }

    fun navigateTo(route: CockpitRoute) {
        _screensaverVisible.value = false
        _notificationTarget.value = null
        if (route != CockpitRoute.MEDIA) _forceUsbMediaTab.value = false
        _currentRoute.value = route
        if (route == CockpitRoute.PHONE) {
            viewModelScope.launch { app.phoneIntegrationRepository.probeProviders() }
        }
    }

    /**
     * The top-bar bell is intentionally the only in-app return path from notification details.
     * The notification list/filter/scroll state lives above route content and remains untouched.
     */
    fun handleNotificationBellClick() {
        _screensaverVisible.value = false
        _notificationTarget.value = null
        _forceUsbMediaTab.value = false
        _currentRoute.value = CockpitRoute.NOTIFICATION_CENTER
    }

    fun openNotificationTarget(event: NotificationEventEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { app.notificationEventRepository.markRead(event.id) }
        }
        val targetRoute = when (event.targetRoute) {
            "DASHBOARD" -> CockpitRoute.DASHBOARD
            "TRIP_MAINTENANCE" -> CockpitRoute.TRIP_MAINTENANCE
            "DIAGNOSTICS" -> CockpitRoute.DIAGNOSTICS
            else -> CockpitRoute.VEHICLE_DETAILS
        }
        _screensaverVisible.value = false
        _forceUsbMediaTab.value = false
        _notificationTarget.value = if (
            targetRoute == CockpitRoute.VEHICLE_DETAILS || targetRoute == CockpitRoute.TRIP_MAINTENANCE
        ) {
            NotificationNavigationTarget(
                requestId = nextNotificationTargetRequestId++,
                route = targetRoute,
                entityId = event.targetEntityId,
                subId = event.targetSubId
            )
        } else null
        _currentRoute.value = targetRoute
        if (targetRoute == CockpitRoute.PHONE) {
            viewModelScope.launch { app.phoneIntegrationRepository.probeProviders() }
        }
    }

    fun openExternalNotificationTarget(
        route: CockpitRoute,
        entityId: String?,
        subId: String?,
        eventKey: String?
    ) {
        if (!eventKey.isNullOrBlank()) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { app.notificationEventRepository.markReadByKey(eventKey) }
            }
        }
        _screensaverVisible.value = false
        _forceUsbMediaTab.value = false
        _notificationTarget.value = if (
            route == CockpitRoute.VEHICLE_DETAILS || route == CockpitRoute.TRIP_MAINTENANCE
        ) {
            NotificationNavigationTarget(
                requestId = nextNotificationTargetRequestId++,
                route = route,
                entityId = entityId,
                subId = subId
            )
        } else null
        _currentRoute.value = route
    }

    fun consumeNotificationTarget(requestId: Long) {
        if (_notificationTarget.value?.requestId == requestId) {
            _notificationTarget.value = null
        }
    }

    fun openUsbMediaAfterInsertion() {
        _screensaverVisible.value = false
        _forceUsbMediaTab.value = true
        _currentRoute.value = CockpitRoute.MEDIA
    }

    fun navigateBack() {
        if (_screensaverVisible.value) {
            _screensaverVisible.value = false
            return
        }
        if (_currentRoute.value != CockpitRoute.DASHBOARD) {
            _forceUsbMediaTab.value = false
            _currentRoute.value = CockpitRoute.DASHBOARD
        }
    }

    fun previewDashboardLayout(layout: DashboardLayoutType?) {
        _previewLayout.value = layout
    }

    fun applyDashboardLayout(layout: DashboardLayoutType) {
        _previewLayout.value = null
        updateSettings { it.copy(layout = layout) }
        _toastMessage.tryEmit(currentStrings().toastLayoutApplied)
    }

    fun cycleDashboardLayout() {
        val all = DashboardLayoutType.entries
        val idx = all.indexOf(settings.value.layout)
        val next = all[(idx + 1) % all.size]
        updateSettings { it.copy(layout = next) }
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings): kotlinx.coroutines.Job {
        // DataStore.edit is main-safe and suspending; keep UI updates on the ViewModel context.
        return viewModelScope.launch {
            app.settingsRepository.update(transform)
            app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
        }
    }

    fun resetLauncherSettings() {
        viewModelScope.launch {
            app.settingsRepository.resetDefaults()
            _toastMessage.tryEmit(currentStrings().toastSettingsReset)
        }
    }

    fun onUserInteraction() {
        lastTouchMs = System.currentTimeMillis()
        if (_screensaverVisible.value) {
            _screensaverVisible.value = false
        }
    }

    fun showScreensaver() {
        _screensaverVisible.value = true
    }

    fun dismissScreensaver() {
        _screensaverVisible.value = false
        lastTouchMs = System.currentTimeMillis()
    }

    fun setLauncherForeground(foreground: Boolean) {
        _isLauncherForeground.value = foreground
        if (foreground) {
            lastTouchMs = System.currentTimeMillis()
        }
        syncFloatingReturnVisibility(
            settings = settings.value,
            inReverse = vehicleState.value.isInReverse,
            callPhase = mediaState.value.btCallPhase,
            foreground = foreground
        )
    }

    fun setLauncherWindowFocused(hasFocus: Boolean) {
        _isWindowFocused.value = hasFocus
        if (hasFocus) {
            lastTouchMs = System.currentTimeMillis()
            syncBrightnessLock(settings.value)
        }
        syncFloatingReturnVisibility(
            settings = settings.value,
            inReverse = vehicleState.value.isInReverse,
            callPhase = mediaState.value.btCallPhase,
            foreground = _isLauncherForeground.value
        )
    }

    fun onLauncherPaused() {
        app.mediaCoordinator.onLauncherPaused()
    }

    fun enforceBrightnessLockTick() {
        if (settings.value.preventAutoBrightnessDim && _isLauncherForeground.value) {
            app.connectivityRepository.enforceBrightnessLockIfNeeded()
        }
    }

    fun onResume() {
        if (_currentRoute.value == CockpitRoute.PHONE) {
            viewModelScope.launch { app.phoneIntegrationRepository.probeProviders() }
        }
        lastTouchMs = System.currentTimeMillis()
        setLauncherForeground(true)
        app.vehicleCoordinator.refreshOnResume()
        app.mediaCoordinator.refreshOnResume()
        app.connectivityRepository.refreshState()
        app.appCatalogRepository.refreshInstalledApps()
        evaluateMaintenanceRemindersNow()
        syncBrightnessLock(settings.value)

        val pendingBright = pendingBrightnessValue
        if (pendingBright != null && app.connectivityRepository.canWriteSystemSettings()) {
            pendingBrightnessValue = null
            setBrightness(pendingBright)
        }
        if (pendingFloatingReturnEnable && app.connectivityRepository.canDrawOverlays()) {
            pendingFloatingReturnEnable = false
            setFloatingReturnEnabled(true)
        }
    }

    // Media & Radio controls
    fun selectMediaSource(source: MediaSourceType) {
        app.mediaCoordinator.selectSource(source)
    }

    fun selectUsbTrack(index: Int, track: UsbTrackItem) {
        app.mediaCoordinator.selectUsbTrack(index, track)
    }

    fun setUsbNavigationScope(originalTrackIndexes: List<Int>?) {
        app.mediaCoordinator.setUsbNavigationScope(originalTrackIndexes)
    }

    fun mediaPlayPause() = app.mediaCoordinator.playPauseCurrent()
    fun mediaStop() = app.mediaCoordinator.stopCurrent()
    fun mediaNext() = app.mediaCoordinator.nextCurrent()
    fun mediaPrev() = app.mediaCoordinator.prevCurrent()
    fun btPlayPause() = app.mediaCoordinator.btPlayPause()
    fun btStop() = app.mediaCoordinator.btStop()
    fun btNext() = app.mediaCoordinator.btNext()
    fun btPrev() = app.mediaCoordinator.btPrev()
    fun toggleBtMute() = app.bluetoothRepository.toggleMute()
    fun sendBtMusicCommand(command: BluetoothMusicCommand) = app.bluetoothRepository.sendMusicCommand(command)
    fun setStreamMusicVolume(level: Int) = app.bluetoothRepository.setStreamMusicVolume(level)
    fun adjustStreamMusicVolume(raise: Boolean) = app.bluetoothRepository.adjustStreamMusicVolume(raise)

    fun isBtRouteBAvailable(): Boolean = app.bluetoothRepository.isRouteBAvailable()

    fun testBtControlButton(keyCode: Int, route: BtControlRoute) {
        app.bluetoothRepository.testBtControlRoute(keyCode, route)
    }

    fun adoptBtControlRoute(keyCode: Int, route: BtControlRoute) {
        val current = settings.value
        val nextSettings = when (keyCode) {
            android.view.KeyEvent.KEYCODE_MEDIA_NEXT, 87 -> current.copy(btNextRoute = route)
            android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88 -> current.copy(btPrevRoute = route)
            else -> current.copy(btPlayPauseRoute = route)
        }
        app.bluetoothRepository.updateConfiguredRoutes(
            playPause = nextSettings.btPlayPauseRoute,
            next = nextSettings.btNextRoute,
            prev = nextSettings.btPrevRoute
        )
        updateSettings { cur ->
            when (keyCode) {
                android.view.KeyEvent.KEYCODE_MEDIA_NEXT, 87 -> cur.copy(btNextRoute = route)
                android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS, 88 -> cur.copy(btPrevRoute = route)
                else -> cur.copy(btPlayPauseRoute = route)
            }
        }
    }

    fun tuneFm(freq10Khz: Int) = app.radioRepository.tuneFm(freq10Khz)
    fun tuneAm(freqKhz: Int) = app.radioRepository.tuneAm(freqKhz)

    fun saveRadioFavorite(band: Int, freqRaw: Int, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.radioFavoriteDao().insert(RadioFavoriteEntity(band = band, frequencyRaw = freqRaw, label = label))
            app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
        }
    }

    fun deleteRadioFavorite(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.radioFavoriteDao().deleteById(id)
            app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
        }
    }

    // MCU sound, EQ & brightness
    fun setMcuSoundKey(key: String, value: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = app.mcuRepository.writeConfirmedSoundKey(key, value)
            if (!ok) {
                // A rejected or rolled-back write must not leave the slider showing an optimistic value.
                app.mcuRepository.refreshAll()
                _toastMessage.tryEmit("${currentStrings().toastMcuUnconfirmed} ($key)")
            } else if (key == "bass" || key == "SYS_MID" || key == "treb") {
                val cur = app.mcuRepository.audioSettings.value
                val matchesPreset = settings.value.audioEqPreset.let { p ->
                    p != AudioEqPreset.CUSTOM && cur.bass == p.bass && cur.mid == p.mid && cur.treble == p.treble
                }
                if (!matchesPreset && settings.value.audioEqPreset != AudioEqPreset.CUSTOM) {
                    app.settingsRepository.update { it.copy(audioEqPreset = AudioEqPreset.CUSTOM) }
                }
            }
        }
    }

    fun applyEqPreset(preset: AudioEqPreset) {
        viewModelScope.launch(Dispatchers.IO) {
            if (preset == AudioEqPreset.CUSTOM) {
                app.settingsRepository.update { it.copy(audioEqPreset = AudioEqPreset.CUSTOM) }
                return@launch
            }

            val applied = app.mcuRepository.applyEqPreset(preset)
            if (applied) {
                app.settingsRepository.update { it.copy(audioEqPreset = preset) }
            } else {
                app.mcuRepository.refreshAll()
                _toastMessage.tryEmit(currentStrings().toastAudioUnavailable)
            }
        }
    }

    fun restoreMcuAudio() {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = app.mcuRepository.restoreInitialAudioSettings()
            if (ok) {
                val restored = app.mcuRepository.audioSettings.value
                val restoredPreset = AudioEqPreset.entries.firstOrNull { preset ->
                    preset != AudioEqPreset.CUSTOM &&
                        restored.bass == preset.bass &&
                        restored.mid == preset.mid &&
                        restored.treble == preset.treble
                } ?: AudioEqPreset.CUSTOM
                app.settingsRepository.update { it.copy(audioEqPreset = restoredPreset) }
            } else {
                app.mcuRepository.refreshAll()
            }
            val s = currentStrings()
            _toastMessage.tryEmit(if (ok) s.toastAudioRestored else s.toastAudioUnavailable)
        }
    }

    fun hasWriteSettingsPermission(): Boolean = app.connectivityRepository.canWriteSystemSettings()

    fun requestWriteSettingsPermission(pendingBrightness: Int? = null) {
        if (pendingBrightness != null) {
            pendingBrightnessValue = pendingBrightness
        }
        app.connectivityRepository.openWriteSettingsPermission()
    }

    fun setBrightness(value: Int) {
        val clamped = value.coerceIn(20, 255)
        val lock = settings.value.preventAutoBrightnessDim
        updateSettings { it.copy(lockedBrightnessLevel = clamped) }
        app.connectivityRepository.setBrightnessLockTarget(lock, clamped)
        val ok = app.connectivityRepository.setScreenBrightness(clamped, lockManualMode = lock)
        if (lock) {
            _lockedBrightnessOverride.value = (clamped / 255f).coerceIn(0.08f, 1.0f)
        }
        if (!ok) {
            pendingBrightnessValue = clamped
            _toastMessage.tryEmit(currentStrings().toastWriteSettingsRequired)
        }
    }

    private fun syncBrightnessLock(s: LauncherSettings) {
        if (s.preventAutoBrightnessDim) {
            val storedTarget = s.lockedBrightnessLevel
            val target = if (storedTarget in 20..255) {
                storedTarget
            } else {
                val initial = app.connectivityRepository.readScreenBrightness().coerceIn(20, 255)
                updateSettings { cur ->
                    if (cur.lockedBrightnessLevel in 20..255) cur else cur.copy(lockedBrightnessLevel = initial)
                }
                initial
            }
            _lockedBrightnessOverride.value = (target / 255f).coerceIn(0.08f, 1.0f)
            app.connectivityRepository.applyBrightnessLock(true, target)
        } else {
            _lockedBrightnessOverride.value = null
            app.connectivityRepository.applyBrightnessLock(false, null)
        }
    }

    fun restoreInitialBrightness() {
        viewModelScope.launch {
            val saved = app.settingsRepository.savedInitialBrightness.first()
            if (saved != null) setBrightness(saved)
        }
    }

    fun triggerBeep() = app.connectivityRepository.triggerZhongHongBeep()
    fun triggerScreenOff() = app.connectivityRepository.triggerCloseScreen()

    // Alerts & Arabic audio
    fun testArabicClip(clip: ArabicAudioClip) {
        val current = settings.value
        app.arabicAudioManager.playClip(
            clip = clip,
            volumePercent = current.alertVoiceVolumePercent,
            speechRate = current.alertSpeechRate,
            voicePersona = current.alertVoicePersona
        )
    }

    fun testArabicToneOnly(clip: ArabicAudioClip) {
        app.arabicAudioManager.playToneOnly(clip, settings.value.alertVoiceVolumePercent)
    }

    fun clearAlertHistory() {
        // Keep active notifications intact; this legacy settings action clears only the archive.
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { app.notificationEventRepository.clearHistory() }
        }
    }

    // Connectivity quick actions
    fun toggleWifi() = app.connectivityRepository.toggleWifiOrOpenSettings()
    fun openWifiSettings() = app.connectivityRepository.openWifiSettings()
    fun toggleBluetooth() = app.connectivityRepository.toggleBluetoothOrOpenSettings()
    fun openBluetoothSettings() = app.connectivityRepository.openBluetoothSettings()
    fun openLocationSettings() = app.connectivityRepository.openLocationSettings()
    fun refreshGpsTracking() = app.connectivityRepository.refreshGpsTracking()

    // App launches, Icons & Factory UI exit
    fun loadAppIconBitmap(packageName: String, activityName: String): Bitmap? {
        return app.appCatalogRepository.loadAppIconBitmap(packageName, activityName)
    }

    fun launchApp(appInfo: AppInfo) {
        if (!app.appCatalogRepository.launchApp(appInfo)) {
            _toastMessage.tryEmit("${currentStrings().toastLaunchFailed}: ${appInfo.label}")
        }
    }

    fun toggleAppFavorite(appInfo: AppInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            app.appCatalogRepository.toggleFavorite(appInfo)
            app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
        }
    }

    fun openAppInfo(pkg: String) = app.appCatalogRepository.openAppInfo(pkg)
    fun requestUninstall(pkg: String) = app.appCatalogRepository.requestUninstall(pkg)

    fun launchPreferredNavigation() {
        if (!app.appCatalogRepository.launchNavigation(settings.value.preferredNavPackage)) {
            _toastMessage.tryEmit(currentStrings().toastNoNavApp)
        }
    }

    fun selectPreferredNavPackage(packageName: String) {
        updateSettings { it.copy(preferredNavPackage = packageName) }
    }

    fun launchNavigationSearch(query: String, latitude: Double? = null, longitude: Double? = null) {
        val launched = if (latitude != null && longitude != null) {
            app.appCatalogRepository.launchNearbyNavigationSearch(
                query = query,
                preferredPackage = settings.value.preferredNavPackage,
                latitude = latitude,
                longitude = longitude
            )
        } else {
            app.appCatalogRepository.launchNavigationSearch(
                query = query,
                preferredPackage = settings.value.preferredNavPackage
            )
        }
        if (!launched) _toastMessage.tryEmit(currentStrings().toastNoNavApp)
    }

    fun launchSavedNavigationDestination(latitude: Double, longitude: Double, label: String) {
        val gps = connectivity.value
        val hasOrigin = gps.gpsHasFix && gps.gpsLatitude != null && gps.gpsLongitude != null
        if (!app.appCatalogRepository.launchNavigationCoordinates(
                latitude = latitude,
                longitude = longitude,
                label = label,
                preferredPackage = settings.value.preferredNavPackage,
                originLatitude = gps.gpsLatitude.takeIf { hasOrigin },
                originLongitude = gps.gpsLongitude.takeIf { hasOrigin }
            )
        ) {
            _toastMessage.tryEmit(currentStrings().toastNoNavApp)
        }
    }

    fun launchCurrentGpsLocation() {
        val gps = connectivity.value
        val latitude = gps.gpsLatitude
        val longitude = gps.gpsLongitude
        if (!gps.gpsHasFix || latitude == null || longitude == null) {
            _toastMessage.tryEmit(currentStrings().navGpsSearching)
            return
        }
        if (!app.appCatalogRepository.launchNavigationCoordinates(
                latitude = latitude,
                longitude = longitude,
                label = "My location",
                preferredPackage = settings.value.preferredNavPackage
            )
        ) {
            _toastMessage.tryEmit(currentStrings().toastNoNavApp)
        }
    }

    fun saveNavigationDestination(name: String, latitude: Double, longitude: Double): Boolean {
        val saved = app.navigationRepository.saveDestination(name, latitude, longitude)
        if (saved) app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
        return saved
    }

    fun deleteNavigationDestination(id: String) {
        app.navigationRepository.deleteDestination(id)
        app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
    }

    fun launchEasyConnected(appType: Int = 7) {
        if (!app.appCatalogRepository.launchEasyConnected(appType)) {
            _toastMessage.tryEmit(currentStrings().toastNoPhoneLink)
        }
    }

    fun triggerEmergencyFactoryExit() {
        if (!app.appCatalogRepository.launchEmergencyFactoryHome()) {
            _toastMessage.tryEmit(currentStrings().toastFactoryExitFallback)
        }
    }

    fun openActiveFactoryMedia() {
        val ok = when (mediaState.value.activeSource) {
            MediaSourceType.RADIO -> app.appCatalogRepository.openFactoryRadio()
            MediaSourceType.USB_MUSIC -> app.appCatalogRepository.openFactoryUsbMusic()
            MediaSourceType.VIDEO -> app.appCatalogRepository.openFactoryVideo()
            MediaSourceType.BLUETOOTH_MUSIC -> app.appCatalogRepository.openFactoryBtMusic()
            MediaSourceType.AUX -> app.appCatalogRepository.openFactoryAux()
            MediaSourceType.PHONE_LINK -> app.appCatalogRepository.launchEasyConnected(7)
            MediaSourceType.BT_CALL -> app.appCatalogRepository.openFactoryBtDialer()
            else -> {
                navigateTo(CockpitRoute.MEDIA)
                true
            }
        }
        if (!ok) {
            _toastMessage.tryEmit(currentStrings().toastLaunchFailed)
        }
    }

    private fun launchOrToast(attempt: () -> Boolean) {
        if (!attempt()) {
            _toastMessage.tryEmit(currentStrings().toastLaunchFailed)
        }
    }

    fun openFactoryUsbMusic() = launchOrToast { app.appCatalogRepository.openFactoryUsbMusic() }
    fun openFactoryRadio() = launchOrToast { app.appCatalogRepository.openFactoryRadio() }
    fun openFactoryBtDialer() = launchOrToast { app.appCatalogRepository.openFactoryBtDialer() }
    fun openFactoryBtMusic() = launchOrToast { app.appCatalogRepository.openFactoryBtMusic() }
    fun openFactoryBtSettings() = launchOrToast { app.appCatalogRepository.openFactoryBtSettings() }
    fun openFactoryVideo() = launchOrToast { app.appCatalogRepository.openFactoryVideo() }
    fun openFactoryPicture() = launchOrToast { app.appCatalogRepository.openFactoryPicture() }
    fun openFactoryAux() = launchOrToast { app.appCatalogRepository.openFactoryAux() }
    fun openFactoryCarSettings() = launchOrToast { app.appCatalogRepository.openFactoryCarSettings() }
    fun openFactorySoundSettings() = launchOrToast { app.appCatalogRepository.openFactorySoundSettings() }
    fun openFactoryEq() = launchOrToast { app.appCatalogRepository.openFactoryEqualizer() }
    fun openFileManager() = launchOrToast { app.appCatalogRepository.openFileManager() }
    fun openBrowser() = launchOrToast { app.appCatalogRepository.openBrowser() }
    fun openAndroidSettings() = launchOrToast { app.appCatalogRepository.openAndroidSettings() }

    // Live phone-provider data remains in RAM; explicitly saved favorites use private app storage.
    fun setPhonePlusAs00(enabled: Boolean) {
        _phonePlusAs00.value = enabled
    }

    /** Reload the read-only factory phonebook and call-log mirror for the active handset. */
    fun refreshPhoneData() {
        viewModelScope.launch { app.phoneIntegrationRepository.probeProviders() }
    }

    fun dialPhoneNumber(number: String, replaceLeadingPlusWith00: Boolean = false) {
        val phoneStatus = app.phoneIntegrationRepository.probeSummary.value
        if (!phoneStatus.phoneConnected || !phoneStatus.phoneAddressAvailable) return
        if (!mediaState.value.btControlProbeComplete || !mediaState.value.btControlAvailable) {
            _toastMessage.tryEmit("التحكم المباشر غير متاح")
            return
        }
        val normalized = PhoneNumberPolicy.prepareForDial(number, replaceLeadingPlusWith00) ?: run {
            _toastMessage.tryEmit("رقم الهاتف غير صالح")
            return
        }
        app.bluetoothRepository.dialPhoneNumber(normalized)
    }

    fun sendPhoneCommand(command: PhoneSerialCommand) {
        val phoneStatus = app.phoneIntegrationRepository.probeSummary.value
        if (!phoneStatus.phoneConnected || !phoneStatus.phoneAddressAvailable) return
        if (!mediaState.value.btControlProbeComplete || !mediaState.value.btControlAvailable) {
            _toastMessage.tryEmit("التحكم المباشر غير متاح")
            return
        }
        app.bluetoothRepository.sendPhoneCommand(command)
    }

    fun addPhoneFavorite(name: String, phone: String) {
        val cleanName = name.trim().take(64)
        val normalized = PhoneNumberPolicy.normalize(phone) ?: return
        if (cleanName.isBlank()) return
        if (_phoneFavorites.value.any { PhoneNumberPolicy.normalize(it.number) == normalized }) return
        while (_phoneFavorites.value.any { it.id == nextPhoneFavoriteId }) {
            nextPhoneFavoriteId = if (nextPhoneFavoriteId == Long.MIN_VALUE) -1L else nextPhoneFavoriteId - 1L
        }
        val favorite = PhoneFavorite(
            id = nextPhoneFavoriteId,
            name = cleanName,
            number = normalized
        )
        nextPhoneFavoriteId = if (nextPhoneFavoriteId == Long.MIN_VALUE) -1L else nextPhoneFavoriteId - 1L
        _phoneFavorites.value = _phoneFavorites.value + favorite
        app.phoneFavoritesStore.save(_phoneFavorites.value)
        app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
    }

    fun updatePhoneFavorite(id: Long, name: String, phone: String) {
        val cleanName = name.trim().take(64)
        val normalized = PhoneNumberPolicy.normalize(phone) ?: return
        if (cleanName.isBlank()) return
        val existingIndex = _phoneFavorites.value.indexOfFirst { it.id == id }
        if (existingIndex < 0) return
        if (_phoneFavorites.value.any { it.id != id && PhoneNumberPolicy.normalize(it.number) == normalized }) return

        val updated = _phoneFavorites.value.toMutableList()
        updated[existingIndex] = updated[existingIndex].copy(name = cleanName, number = normalized)
        _phoneFavorites.value = updated
        app.phoneFavoritesStore.save(updated)
        app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
    }

    fun deletePhoneFavorite(id: Long) {
        _phoneFavorites.value = _phoneFavorites.value.filterNot { it.id == id }
        app.phoneFavoritesStore.save(_phoneFavorites.value)
        app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
    }

    // Trip & Maintenance & Streams
    fun startManualTrip() = viewModelScope.launch {
        app.tripRepository.startManualTrip()
        app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
    }
    fun endManualTrip() = viewModelScope.launch {
        app.tripRepository.endManualTrip()
        app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
    }
    fun resetCurrentTrip() = viewModelScope.launch {
        app.tripRepository.resetCurrentTrip()
        app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
    }
    fun armZeroToHundred() = app.tripRepository.armZeroToHundredTest()
    fun cancelZeroToHundred() = app.tripRepository.cancelZeroToHundredTest()
    fun clearTrips() = viewModelScope.launch {
        app.tripRepository.clearTrips()
        app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
    }

    fun deleteTrip(id: Long) = viewModelScope.launch {
        app.tripRepository.deleteTrip(id)
    }

    fun addFuelLog(liters: Double, cost: Double?, odoKm: Double, fullTank: Boolean, note: String) {
        viewModelScope.launch {
            app.tripRepository.addFuelLog(liters, cost, odoKm, fullTank, note)
            app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
        }
    }

    fun updateFuelLogFullTank(id: Long, fullTank: Boolean) {
        viewModelScope.launch {
            app.tripRepository.updateFuelLogFullTank(id, fullTank)
            app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
        }
    }

    fun deleteFuelLog(id: Long) = viewModelScope.launch {
        app.tripRepository.deleteFuelLog(id)
        app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
    }

    fun createCentralBackup(uri: Uri, moduleIds: Set<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            _backupUiState.value = _backupUiState.value.copy(isBusy = true, message = null)
            val result = app.backupRestoreCoordinator.createBackup(uri, moduleIds)
            _backupUiState.value = _backupUiState.value.copy(
                isBusy = false,
                message = if (result.success) {
                    "تم إنشاء الأرشيف والتحقق منه بنجاح (" + result.recordCount + " سجل)"
                } else {
                    "تعذر إنشاء الأرشيف: " + (result.error ?: "خطأ غير معروف")
                }
            )
        }
    }

    fun previewCentralRestore(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _backupUiState.value = _backupUiState.value.copy(isBusy = true, message = null, preview = null)
            try {
                val preview = app.backupRestoreCoordinator.previewRestore(uri)
                pendingCentralRestoreUri = uri
                _backupUiState.value = _backupUiState.value.copy(isBusy = false, preview = preview, message = null)
            } catch (failure: Throwable) {
                pendingCentralRestoreUri = null
                _backupUiState.value = _backupUiState.value.copy(
                    isBusy = false,
                    message = "الملف غير صالح أو غير مدعوم: " + (failure.message ?: "خطأ غير معروف")
                )
            }
        }
    }

    fun confirmCentralRestore(moduleIds: Set<String>) {
        val uri = pendingCentralRestoreUri ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _backupUiState.value = _backupUiState.value.copy(isBusy = true, message = null)
            val result = app.backupRestoreCoordinator.restore(uri, moduleIds)
            pendingCentralRestoreUri = null
            if (result.success) {
                _phoneFavorites.value = app.phoneFavoritesStore.load()
                val lowest = _phoneFavorites.value.minOfOrNull { it.id }
                nextPhoneFavoriteId = if (lowest == null || lowest == Long.MIN_VALUE) -1L else lowest - 1L
                if ("maintenance" in result.restoredModuleIds) {
                    val restoredSettings = app.settingsRepository.settingsState.value
                    val restoredOdometerKm = MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
                        vehicle = app.vehicleCoordinator.vehicleState.value,
                        settings = restoredSettings,
                        nowMs = System.currentTimeMillis()
                    )
                    app.maintenanceRepository.evaluateReminders(
                        restoredOdometerKm,
                        restoredSettings.language
                    )
                }
            }
            val message = when {
                result.success -> "تمت الاستعادة والتحقق بنجاح (" + result.restoredRecordCount + " سجل)"
                result.rollbackSucceeded == true -> "فشلت الاستعادة، وأُعيدت البيانات السابقة بنجاح."
                result.rollbackSucceeded == false -> "فشلت الاستعادة وتعذر إكمال التراجع. ستُعاد محاولة التعافي عند تشغيل التطبيق."
                else -> "تعذرت الاستعادة: " + (result.error ?: "خطأ غير معروف")
            }
            _backupUiState.value = _backupUiState.value.copy(isBusy = false, preview = null, message = message)
        }
    }

    fun dismissCentralRestorePreview() {
        pendingCentralRestoreUri = null
        _backupUiState.value = _backupUiState.value.copy(preview = null)
    }

    fun refreshCentralBackupStatus() {
        _backupUiState.value = _backupUiState.value.copy(
            autoBackupEnabled = app.backupSettingsStore.isAutoBackupEnabled(),
            hasDestination = app.backupSettingsStore.destinationUri() != null,
            retentionCount = app.backupSettingsStore.retentionCount(),
            lastBackupAtMs = app.backupSettingsStore.lastBackupAtMs()
        )
    }

    fun dismissBackupMessage() {
        _backupUiState.value = _backupUiState.value.copy(message = null)
    }

    fun configureCentralBackupFolder(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                app.backupSettingsStore.setDestination(uri)
                app.backupScheduler.refreshSchedule(app.backupSettingsStore)
            }.onSuccess {
                _backupUiState.value = _backupUiState.value.copy(hasDestination = true, message = "تم تحديد مجلد الأرشيف.")
            }.onFailure {
                _backupUiState.value = _backupUiState.value.copy(message = "تعذر تحديد مجلد الأرشيف: " + (it.message ?: "خطأ غير معروف"))
            }
        }
    }

    fun setCentralAutoBackupEnabled(enabled: Boolean) {
        app.backupSettingsStore.setAutoBackupEnabled(enabled)
        app.backupScheduler.refreshSchedule(app.backupSettingsStore)
        _backupUiState.value = _backupUiState.value.copy(autoBackupEnabled = enabled)
    }

    fun setCentralBackupRetention(count: Int) {
        runCatching { app.backupSettingsStore.setRetentionCount(count) }
            .onSuccess { _backupUiState.value = _backupUiState.value.copy(retentionCount = count) }
            .onFailure { _backupUiState.value = _backupUiState.value.copy(message = it.message) }
    }
    private fun evaluateMaintenanceRemindersNow() {
        val snapshot = settings.value
        val odometer = MaintenanceSchedulePolicy.resolveCurrentOdometerKm(
            vehicle = vehicleState.value,
            settings = snapshot,
            nowMs = System.currentTimeMillis()
        )
        app.maintenanceRepository.evaluateReminders(odometer, snapshot.language)
    }

    fun updateMaintenanceItem(item: MaintenanceEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { app.maintenanceRepository.updateItem(item) }
                .onSuccess {
                    app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
                    evaluateMaintenanceRemindersNow()
                }
                .onFailure { _toastMessage.tryEmit("تعذر حفظ إعدادات الصيانة: ${it.message ?: "خطأ غير معروف"}") }
        }
    }

    fun toggleMaintenanceNotifications(item: MaintenanceEntity) {
        updateMaintenanceItem(item.copy(notificationsEnabled = !item.notificationsEnabled))
    }

    fun addCustomMaintenanceItem(title: String, intervalKm: Int?, intervalDays: Int?) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { app.maintenanceRepository.addCustomItem(title, intervalKm, intervalDays) }
                .onSuccess {
                    app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
                    evaluateMaintenanceRemindersNow()
                }
                .onFailure { _toastMessage.tryEmit("تعذرت إضافة بند الصيانة: ${it.message ?: "بيانات غير صالحة"}") }
        }
    }

    fun recordMaintenanceService(
        item: MaintenanceEntity,
        servicedAtMs: Long,
        odometerKm: Double?,
        cost: Double?,
        workshop: String,
        notes: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                app.maintenanceRepository.recordService(item, servicedAtMs, odometerKm, cost, workshop, notes)
            }.onSuccess {
                app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
                evaluateMaintenanceRemindersNow()
                _toastMessage.tryEmit("تم تسجيل الصيانة وحفظها في الأرشيف")
            }.onFailure {
                _toastMessage.tryEmit("تعذر تسجيل الصيانة: ${it.message ?: "خطأ غير معروف"}")
            }
        }
    }

    fun updateMaintenanceServiceRecord(
        entryId: Long,
        servicedAtMs: Long,
        odometerKm: Double?,
        cost: Double?,
        workshop: String,
        notes: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                app.maintenanceRepository.updateServiceRecord(
                    entryId, servicedAtMs, odometerKm, cost, workshop, notes
                )
            }.onSuccess {
                app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
                evaluateMaintenanceRemindersNow()
                _toastMessage.tryEmit("تم تصحيح سجل الصيانة وتحديث موعدها")
            }.onFailure {
                _toastMessage.tryEmit("تعذر تعديل سجل الصيانة: ${it.message ?: "خطأ غير معروف"}")
            }
        }
    }

    // Weather
    private suspend fun refreshWeatherFor(settingsSnapshot: LauncherSettings) {
        val connection = connectivity.value
        val gpsLatitude = connection.gpsLatitude
        val gpsLongitude = connection.gpsLongitude
        val useLiveVehicleLocation = settingsSnapshot.weatherUseVehicleLocation &&
            gpsLatitude != null && gpsLongitude != null
        val latitude = if (useLiveVehicleLocation) gpsLatitude!! else settingsSnapshot.weatherLat
        val longitude = if (useLiveVehicleLocation) gpsLongitude!! else settingsSnapshot.weatherLon
        val locationLabel = if (useLiveVehicleLocation) {
            when (settingsSnapshot.language) {
                com.example.model.AppLanguage.AR -> "موقع السيارة"
                com.example.model.AppLanguage.EN -> "Vehicle location"
                com.example.model.AppLanguage.FA -> "موقعیت خودرو"
            }
        } else {
            settingsSnapshot.weatherCityLabel
        }
        app.weatherRepository.refreshWeather(latitude, longitude, locationLabel)
    }

    fun refreshWeather() {
        viewModelScope.launch { refreshWeatherFor(settings.value) }
    }

    fun setWeatherUseVehicleLocation(enabled: Boolean) {
        viewModelScope.launch {
            app.settingsRepository.update { it.copy(weatherUseVehicleLocation = enabled) }
            refreshWeatherFor(app.settingsRepository.settingsState.value)
        }
    }

    fun selectWeatherCity(cityId: String, latitude: Double, longitude: Double) {
        viewModelScope.launch {
            app.settingsRepository.update {
                it.copy(
                    weatherUseVehicleLocation = false,
                    weatherCityLabel = cityId,
                    weatherLat = latitude,
                    weatherLon = longitude
                )
            }
            app.weatherRepository.refreshWeather(latitude, longitude, cityId)
        }
    }


    // Simulation controls
    fun applySimulationPreset(preset: SimulationPreset) = app.simulationProvider.applyPreset(preset)
    fun toggleSimDoor(door: String) = app.simulationProvider.toggleSimulatedDoor(door)
    fun toggleSimLight(light: String) = app.simulationProvider.toggleSimulatedLight(light)
    fun toggleSimSeatbelt() = app.simulationProvider.toggleSimulatedSeatbelt()
    fun toggleSimRemoteKeyAnomaly(active: Boolean) = app.simulationProvider.triggerSimulatedRemoteKeyPepsAnomaly(active)

    // Diagnostics export & clear
    fun exportSanitizedDiagnostics(): String = app.diagnostics.buildSanitizedExportText()
    fun exportDiagnosticsJson(): String = app.diagnostics.buildSanitizedJsonReport()

    fun shareDiagnosticsZipIntent(): Intent? {
        val dir = File(app.cacheDir, "diag_exports")
        val zipFile = app.diagnostics.exportReportZip(dir) ?: run {
            _toastMessage.tryEmit(currentStrings().toastZipFailed)
            return null
        }
        return try {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", zipFile)
            _toastMessage.tryEmit(currentStrings().toastZipReady)
            Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Throwable) {
            _toastMessage.tryEmit(currentStrings().toastZipFailed)
            null
        }
    }

    fun exportDiagnosticsToUsb() {
        viewModelScope.launch(Dispatchers.IO) {
            val res = app.diagnostics.exportToUsbFlash()
            val s = currentStrings()
            if (res.isSuccess) {
                _toastMessage.tryEmit("${s.toastUsbExportOk}: ${File(res.getOrThrow()).name}")
            } else {
                _toastMessage.tryEmit(s.toastUsbExportMissing)
            }
        }
    }

    fun clearDiagnosticLogs() {
        app.diagnostics.clearLogs()
        _toastMessage.tryEmit(currentStrings().toastLogsCleared)
    }

    fun readScreenBrightness(): Int = app.connectivityRepository.readScreenBrightness()

    fun installApkFromUri(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val tmpDir = File(app.cacheDir, "apk_install").apply { mkdirs() }
                val outFile = File(tmpDir, "picked_installer.apk")
                app.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                val ok = app.appCatalogRepository.launchApkInstaller(outFile)
                if (!ok) _toastMessage.tryEmit(currentStrings().toastApkLaunchFailed)
            } catch (_: Throwable) {
                _toastMessage.tryEmit(currentStrings().toastApkReadFailed)
            }
        }
    }

    fun checkScreensaverIdleTimeout(nowMs: Long) {
        val s = settings.value
        if (!s.screensaverEnabled || _screensaverVisible.value || !_isLauncherForeground.value) return
        val v = vehicleState.value
        val m = mediaState.value
        if (v.isInReverse || m.btCallPhase == BtCallPhase.OUTGOING_OR_ACTIVE) return

        val speed = v.speedKmh.value ?: 0
        val gear = v.gear.value
        val isDriving = speed > 0 || gear == GearPosition.D || gear == GearPosition.S || gear == GearPosition.R
        if (s.screensaverDisableWhileDriving && isDriving) return

        if (nowMs - lastTouchMs >= s.screensaverIdleSeconds * 1000L) {
            _screensaverVisible.value = true
        }
    }

    // Accessibility / Smart Floating Return Button (#21)
    fun hasOverlayPermission(): Boolean = app.connectivityRepository.canDrawOverlays()

    fun requestOverlayPermission() {
        pendingFloatingReturnEnable = true
        app.connectivityRepository.openOverlayPermission()
    }

    fun setFloatingReturnEnabled(enabled: Boolean) {
        if (enabled && !app.connectivityRepository.canDrawOverlays()) {
            pendingFloatingReturnEnable = true
            _toastMessage.tryEmit(currentStrings().toastOverlayRequired)
            app.connectivityRepository.openOverlayPermission()
            return
        }
        updateSettings { it.copy(floatingReturnEnabled = enabled) }
        syncFloatingReturnVisibility(
            settings = settings.value.copy(floatingReturnEnabled = enabled),
            inReverse = vehicleState.value.isInReverse,
            callPhase = mediaState.value.btCallPhase,
            foreground = _isLauncherForeground.value
        )
    }

    fun triggerAccessibilityBack(): Boolean = CockpitAccessibilityService.performBack()

    fun openAccessibilitySettings() {
        try {
            app.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (t: Throwable) {
            app.diagnostics.log(
                "AccessibilitySettings",
                "WARN",
                "Unable to open Android accessibility settings: ${t.message}"
            )
            _toastMessage.tryEmit(
                when (settings.value.language) {
                    com.example.model.AppLanguage.AR -> "تعذر فتح إعدادات إمكانية الوصول."
                    com.example.model.AppLanguage.EN -> "Unable to open Accessibility settings."
                    com.example.model.AppLanguage.FA -> "باز کردن تنظیمات دسترس‌پذیری ممکن نیست."
                }
            )
        }
    }

    private fun syncFloatingReturnVisibility(
        settings: LauncherSettings,
        inReverse: Boolean,
        callPhase: BtCallPhase,
        foreground: Boolean
    ) {
        val inCall = callPhase == BtCallPhase.OUTGOING_OR_ACTIVE
        FloatingReturnController.update(
            enabled = settings.floatingReturnEnabled,
            launcherForeground = foreground,
            hasWindowFocus = _isWindowFocused.value,
            inReverse = inReverse,
            inActiveCall = inCall
        )
        val shouldRunService = settings.floatingReturnEnabled && app.connectivityRepository.canDrawOverlays()
        if (!shouldRunService) {
            if (floatingReturnServiceStarted) {
                app.stopService(Intent(app, FloatingReturnService::class.java))
                floatingReturnServiceStarted = false
            }
            return
        }

        if (!floatingReturnServiceStarted) {
            try {
                floatingReturnServiceStarted =
                    app.startService(Intent(app, FloatingReturnService::class.java)) != null
            } catch (t: Throwable) {
                floatingReturnServiceStarted = false
                app.diagnostics.log(
                    "FloatingReturnService",
                    "WARN",
                    "Unable to start floating return button: ${t.message}"
                )
            }
        }
    }
}
