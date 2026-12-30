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
import com.example.data.NavigationSearchLaunchResult
import com.example.data.RadioFavoriteEntity
import com.example.data.backup.BackupUiState
import com.example.data.backup.BackupOperation
import com.example.data.backup.BackupMessageKind
import com.example.data.backup.BackupLocation
import com.example.media.BluetoothMusicCommand
import com.example.media.PhoneFavorite
import com.example.media.PhoneNumberPolicy
import com.example.media.PhoneSerialCommand
import com.example.model.AppInfo
import com.example.model.AudioControlPolicy
import com.example.model.AudioEqPreset
import com.example.model.BtCallPhase
import com.example.model.BtControlRoute
import com.example.model.DashboardLayoutType
import com.example.model.GearPosition
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.UsbTrackItem
import com.example.service.CockpitAccessibilityService
import com.example.service.NavigationAccessibilitySearchEvents
import com.example.service.FloatingReturnController
import com.example.service.FloatingReturnService
import com.example.ui.feedback.LauncherFeedbackEvent
import com.example.ui.feedback.LauncherFeedbackKind
import com.example.ui.feedback.LauncherFeedbackMessage
import com.example.ui.feedback.LauncherFeedbackPolicy
import com.example.ui.feedback.LauncherFeedbackText
import com.example.vehicle.SimulationPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
            hasDestination = app.backupSettingsStore.hasConfiguredDestination(),
            retentionCount = app.backupSettingsStore.retentionCount(),
            destinationAvailable = false,
            destinationLabel = centralBackupDestinationLabel(),
            lastBackupAtMs = app.backupSettingsStore.lastBackupAtMs()
        )
    )
    val backupUiState: StateFlow<BackupUiState> = _backupUiState.asStateFlow()
    private var pendingCentralRestoreUri: Uri? = null
    private var pendingCentralRestoreFile: File? = null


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

    private val _feedbackEvent = MutableStateFlow<LauncherFeedbackEvent?>(null)
    val feedbackEvent: StateFlow<LauncherFeedbackEvent?> = _feedbackEvent.asStateFlow()
    private var nextFeedbackId = 1L
    private var lastFeedbackFingerprint: String? = null
    private var lastFeedbackAtMs = 0L
    private val phoneFavoritesMutex = Mutex()
    // Serialize the preference + MCU halves of each audio operation as one user command.
    private val audioSettingsCommandMutex = Mutex()

    private val _isLauncherForeground = MutableStateFlow(true)
    private val _isWindowFocused = MutableStateFlow(true)
    private val _lockedBrightnessOverride = MutableStateFlow<Float?>(null)
    val lockedBrightnessOverride: StateFlow<Float?> = _lockedBrightnessOverride.asStateFlow()

    // The floating Back action needs a live AccessibilityService binding, not just an
    // enabled-services settings entry. Reflect the actual connection state in the UI.
    val accessibilityServiceConnected: StateFlow<Boolean> = CockpitAccessibilityService.connectionState

    private var lastTouchMs = System.currentTimeMillis()
    private var floatingReturnServiceStarted: Boolean = false
    private var floatingServiceFailureNotified: Boolean = false
    private var pendingBrightnessValue: Int? = null
    private var pendingFloatingReturnEnable: Boolean = false
    private var lastAppliedLockState: Triple<Boolean, Int, Boolean>? = null
    private var lastNetAvailable: Boolean = false
    private var lastShowWeatherCard: Boolean = false
    private var lastWeatherAutoFetchMs: Long = 0L

    private fun localizedUiText(ar: String, en: String, fa: String): String =
        when (settings.value.language) {
            com.example.model.AppLanguage.AR -> ar
            com.example.model.AppLanguage.EN -> en
            com.example.model.AppLanguage.FA -> fa
        }

    private fun emitFeedback(
        message: LauncherFeedbackMessage,
        kind: LauncherFeedbackKind = LauncherFeedbackKind.SUCCESS,
        force: Boolean = false
    ) {
        val text = LauncherFeedbackText.resolve(message, settings.value.language)
        val fingerprint = "$kind:$text"
        val now = SystemClock.elapsedRealtime()
        if (!force && fingerprint == lastFeedbackFingerprint && now - lastFeedbackAtMs < 700L) return
        val active = _feedbackEvent.value
        if (!force && active != null &&
            !LauncherFeedbackPolicy.shouldReplace(
                currentKind = active.kind,
                incomingKind = kind,
                currentAgeMs = (now - lastFeedbackAtMs).coerceAtLeast(0L),
                currentDurationMs = active.durationMs
            )
        ) return
        lastFeedbackFingerprint = fingerprint
        lastFeedbackAtMs = now
        _feedbackEvent.value = LauncherFeedbackEvent(id = nextFeedbackId++, kind = kind, message = text)
    }

    fun dismissFeedback(eventId: Long) {
        if (_feedbackEvent.value?.id == eventId) _feedbackEvent.value = null
    }

    private suspend fun <T : Any> executeSafely(
        component: String,
        operation: String,
        failureMessage: LauncherFeedbackMessage,
        block: suspend () -> T
    ): T? {
        return try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            app.diagnostics.log(component, "WARN", "$operation failed: ${failure.message}")
            emitFeedback(failureMessage, LauncherFeedbackKind.ERROR)
            null
        }
    }

    private suspend fun scheduleBackupAfterMutationSafely() {
        try {
            app.backupScheduler.scheduleAfterImportantChange(app.backupSettingsStore)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            app.diagnostics.log("BackupScheduler", "WARN", "Unable to schedule post-mutation backup: ${failure.message}")
        }
    }

    init {
        viewModelScope.launch {
            NavigationAccessibilitySearchEvents.events.collect { event ->
                app.diagnostics.log(
                    "NavigationSearch",
                    "WARN",
                    "Accessibility search could not be completed: package=${event.packageName}, reason=${event.failure.name}"
                )
                emitFeedback(
                    LauncherFeedbackMessage.NAV_SEARCH_AUTOMATION_FAILED,
                    LauncherFeedbackKind.ERROR,
                    force = true
                )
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
                mediaState
            ) { s, c, v, m ->
                app.diagnostics.setFileLoggingEnabled(s.diagnosticFileLoggingEnabled)
                app.vehicleCoordinator.updateSettings(s)
                app.vehicleCoordinator.updateConnectivity(c)
                app.tripRepository.onVehicleUpdate(v, c, s)
                syncFloatingReturnVisibility(s, v.isInReverse, v.reverseState.isLive, m.btCallPhase)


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
                dashboardMediaNext()
                true
            }
            android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                dashboardMediaPrev()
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
        viewModelScope.launch {
            val saved = executeSafely("Settings", "Apply dashboard layout", LauncherFeedbackMessage.SETTINGS_SAVE_FAILED) {
                app.settingsRepository.update { it.copy(layout = layout) }
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
            emitFeedback(LauncherFeedbackMessage.LAYOUT_APPLIED)
        }
    }

    fun cycleDashboardLayout() {
        val all = DashboardLayoutType.entries
        val idx = all.indexOf(settings.value.layout)
        val next = all[(idx + 1) % all.size]
        updateSettings { it.copy(layout = next) }
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings): kotlinx.coroutines.Job {
        return viewModelScope.launch {
            val saved = executeSafely("Settings", "Update launcher preferences", LauncherFeedbackMessage.SETTINGS_SAVE_FAILED) {
                app.settingsRepository.update(transform)
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
        }
    }

    fun resetLauncherSettings() {
        viewModelScope.launch {
            val reset = executeSafely("Settings", "Reset launcher preferences", LauncherFeedbackMessage.SETTINGS_RESET_FAILED) {
                app.settingsRepository.resetDefaults()
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
            emitFeedback(LauncherFeedbackMessage.SETTINGS_RESET)
        }
    }

    fun setSimulationMode(enabled: Boolean) {
        viewModelScope.launch {
            val updated = executeSafely("Diagnostics", "Change simulation mode", LauncherFeedbackMessage.SETTINGS_SAVE_FAILED) {
                app.settingsRepository.update { it.copy(useSimulationMode = enabled) }
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
            emitFeedback(
                if (enabled) LauncherFeedbackMessage.SIMULATION_ENABLED else LauncherFeedbackMessage.SIMULATION_DISABLED,
                if (enabled) LauncherFeedbackKind.WARNING else LauncherFeedbackKind.INFO
            )
        }
    }

    fun onUserInteraction() {
        lastTouchMs = System.currentTimeMillis()
        if (_screensaverVisible.value) {
            _screensaverVisible.value = false
        }

        // dispatchTouchEvent/onKeyDown are delivered only when the user is interacting with
        // MainActivity. Treat this as positive evidence even if a delayed accessibility event
        // previously left the policy's foreground state stale.
        val wasForeground = _isLauncherForeground.value &&
            FloatingReturnController.state.value.launcherForeground
        _isLauncherForeground.value = true
        FloatingReturnController.reportLauncherUserInteraction()
        CockpitAccessibilityService.resetFloatingReturnWindowTracking()
        if (!wasForeground) {
            app.diagnostics.log(
                "FloatingReturnForeground",
                "INFO",
                "MainActivity user interaction confirmed launcher foreground"
            )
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
        val previousForeground = _isLauncherForeground.value
        _isLauncherForeground.value = foreground
        if (previousForeground != foreground) {
            app.diagnostics.log(
                "FloatingReturnForeground",
                "INFO",
                "MainActivity lifecycle foreground=$foreground"
            )
        }
        FloatingReturnController.reportLauncherLifecycleForeground(foreground)
        if (foreground) {
            CockpitAccessibilityService.resetFloatingReturnWindowTracking()
            lastTouchMs = System.currentTimeMillis()
        }
        val vehicle = vehicleState.value
        syncFloatingReturnVisibility(
            settings = settings.value,
            inReverse = vehicle.isInReverse,
            reverseStateKnown = vehicle.reverseState.isLive,
            callPhase = mediaState.value.btCallPhase
        )
    }

    fun setLauncherWindowFocused(hasFocus: Boolean) {
        val previousFocus = _isWindowFocused.value
        _isWindowFocused.value = hasFocus
        if (previousFocus != hasFocus) {
            app.diagnostics.log(
                "FloatingReturnForeground",
                "INFO",
                "MainActivity window focus=$hasFocus"
            )
        }
        if (hasFocus) {
            FloatingReturnController.reportLauncherWindowFocus(true)
            CockpitAccessibilityService.resetFloatingReturnWindowTracking()
            lastTouchMs = System.currentTimeMillis()
            syncBrightnessLock(settings.value)
        }
        val vehicle = vehicleState.value
        syncFloatingReturnVisibility(
            settings = settings.value,
            inReverse = vehicle.isInReverse,
            reverseStateKnown = vehicle.reverseState.isLive,
            callPhase = mediaState.value.btCallPhase
        )
    }

    fun onLauncherPaused() {
        app.mediaCoordinator.onLauncherPaused()
        // Paused Activities can remain visible under translucent factory/system windows and may
        // never reach onStop immediately. Use the same non-restarting debounce; onResume or direct
        // input will cancel it if this was only a transient interruption.
        setLauncherForeground(false)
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
        if (source == MediaSourceType.USB_MUSIC) {
            app.mediaCoordinator.selectUsbFromDashboard()
        } else {
            app.mediaCoordinator.selectSource(source)
        }
    }

    fun selectUsbTrack(track: UsbTrackItem) {
        app.mediaCoordinator.selectUsbTrack(track)
    }

    fun selectUsbTrack(track: UsbTrackItem, visibleQueue: List<UsbTrackItem>) {
        app.mediaCoordinator.selectUsbTrack(track, visibleQueue)
    }

    fun playAllUsbTracks() = app.mediaCoordinator.playAllUsbTracks()
    fun playUsbFolder(folderPath: String) = app.mediaCoordinator.playUsbFolder(folderPath)
    fun toggleUsbLocalPlayback() = app.mediaCoordinator.toggleUsbLocalPlayback()
    fun openUsbPage(selectedFolderPath: String?) = app.mediaCoordinator.openUsbPage(selectedFolderPath)
    fun resumeUsbLocalPlayback() = app.mediaCoordinator.resumeUsbLocalPlayback()
    fun nextUsbLocalTrack() = app.mediaCoordinator.nextUsbLocalTrack()
    fun previousUsbLocalTrack() = app.mediaCoordinator.previousUsbLocalTrack()

    fun refreshUsbLibrary() {
        app.mediaCoordinator.refreshUsbLibrary()
    }

    fun cycleUsbQueueMode() {
        app.mediaCoordinator.cycleUsbQueueMode()
    }

    fun seekUsbPlayback(positionMs: Long) {
        app.mediaCoordinator.seekUsbPlayback(positionMs)
    }

    fun setUsbNavigationFolder(folderPath: String?) {
        app.mediaCoordinator.setUsbNavigationFolder(folderPath)
    }

    fun clearUsbNavigationSession() {
        app.mediaCoordinator.clearUsbNavigationSession()
    }

    fun mediaPlayPause() = app.mediaCoordinator.playPauseCurrent()
    fun mediaStop() = app.mediaCoordinator.stopCurrent()
    fun mediaNext() = app.mediaCoordinator.nextCurrent()
    fun mediaPrev() = app.mediaCoordinator.prevCurrent()

    /** Dashboard and Android keys use the shared radio preset path; other sources keep their old route. */
    fun dashboardMediaNext() = stepDashboardMedia(forward = true)
    fun dashboardMediaPrev() = stepDashboardMedia(forward = false)

    private fun stepDashboardMedia(forward: Boolean) {
        if (mediaState.value.activeSource == MediaSourceType.RADIO) {
            app.radioRepository.stepToSavedPreset(forward, allowApsWhenNoSavedStations = true)
        } else if (forward) {
            mediaNext()
        } else {
            mediaPrev()
        }
    }

    fun radioSeekNext() = app.radioRepository.seekNext()
    fun radioSeekPrev() = app.radioRepository.seekPrev()
    fun startRadioAutoScan() = app.radioRepository.startAutoScan()
    fun stopRadioAutoScan() = app.radioRepository.stopAutoScan()
    fun switchRadioBand(toAm: Boolean) = app.radioRepository.switchBand(toAm)

    fun btPlayPause() = app.mediaCoordinator.btPlayPause()
    fun btStop() = app.mediaCoordinator.btStop()
    fun btNext() = app.mediaCoordinator.btNext()
    fun btPrev() = app.mediaCoordinator.btPrev()
    fun toggleBtMute() = app.mediaCoordinator.btMute()
    fun sendBtMusicCommand(command: BluetoothMusicCommand) = app.mediaCoordinator.sendBtMusicCommand(command)
    fun setStreamMusicVolume(level: Int) = app.bluetoothRepository.setStreamMusicVolume(level)
    fun adjustStreamMusicVolume(raise: Boolean) = app.bluetoothRepository.adjustStreamMusicVolume(raise)

    fun isBtRouteBAvailable(): Boolean = app.bluetoothRepository.isRouteBAvailable()

    fun testBtControlButton(keyCode: Int, route: BtControlRoute) {
        app.mediaCoordinator.testBtControlRoute(keyCode)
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
            val id = executeSafely("RadioFavorites", "Save radio favorite", LauncherFeedbackMessage.RADIO_FAVORITE_FAILED) {
                db.radioFavoriteDao().insert(RadioFavoriteEntity(band = band, frequencyRaw = freqRaw, label = label))
            } ?: return@launch
            if (id > 0L) {
                scheduleBackupAfterMutationSafely()
                emitFeedback(LauncherFeedbackMessage.RADIO_FAVORITE_ADDED)
            } else emitFeedback(LauncherFeedbackMessage.RADIO_FAVORITE_FAILED, LauncherFeedbackKind.ERROR)
        }
    }

    fun deleteRadioFavorite(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = executeSafely("RadioFavorites", "Delete radio favorite", LauncherFeedbackMessage.RADIO_FAVORITE_FAILED) {
                db.radioFavoriteDao().deleteById(id) > 0
            } ?: return@launch
            if (deleted) {
                scheduleBackupAfterMutationSafely()
                emitFeedback(LauncherFeedbackMessage.RADIO_FAVORITE_REMOVED)
            } else emitFeedback(LauncherFeedbackMessage.RADIO_FAVORITE_FAILED, LauncherFeedbackKind.WARNING)
        }
    }

    // MCU sound, EQ & brightness
    fun setMcuSoundKey(key: String, value: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            audioSettingsCommandMutex.withLock {
                if (key == "bass" || key == "SYS_LOUD") {
                    val audioRead = executeSafely(
                        "McuAudio",
                        "Refresh bass state before applying Loudness compensation",
                        LauncherFeedbackMessage.MCU_WRITE_UNCONFIRMED
                    ) {
                        app.mcuRepository.readDomain2Sound()
                    } ?: return@withLock
                    if (!audioRead) {
                        app.mcuRepository.refreshAll()
                        emitFeedback(LauncherFeedbackMessage.MCU_WRITE_UNCONFIRMED, LauncherFeedbackKind.WARNING)
                        return@withLock
                    }
                }
                val beforeSettings = settings.value
                val beforeAudio = app.mcuRepository.audioSettings.value
                val previousBassBase = beforeSettings.loudnessBassBase
                val baseBass = AudioControlPolicy.resolveLogicalBassTarget(
                    storedBase = previousBassBase,
                    actualMcuBass = beforeAudio.bass,
                    reduction = beforeSettings.loudnessBassReduction,
                    loudnessEnabled = beforeAudio.isLoudness
                )
                val requestedBaseBass = if (key == "bass") {
                    AudioControlPolicy.clampCenteredValue(value)
                } else {
                    baseBass
                }
                val shouldRememberBase = baseBass != previousBassBase &&
                    (previousBassBase in 0..14 || beforeSettings.loudnessBassReduction > 0)
                val targetBass = AudioControlPolicy.effectiveBassForLoudness(
                    baseBass = requestedBaseBass,
                    reduction = beforeSettings.loudnessBassReduction,
                    loudnessEnabled = if (key == "SYS_LOUD") value == 1 else beforeAudio.isLoudness
                )

                val ok = executeSafely("McuAudio", "Write sound setting", LauncherFeedbackMessage.MCU_WRITE_UNCONFIRMED) {
                    when (key) {
                        "SYS_VOL" -> app.masterVolumeCoordinator.setMasterVolume(value)
                        "bass" -> {
                            // Persist the logical EQ target first. The MCU receives only the
                            // compensated value while Loudness is active.
                            app.settingsRepository.update { it.copy(loudnessBassBase = requestedBaseBass) }
                            try {
                                val written = app.mcuRepository.writeConfirmedSoundKey("bass", targetBass)
                                if (!written) {
                                    app.settingsRepository.update { it.copy(loudnessBassBase = previousBassBase) }
                                }
                                written
                            } catch (failure: Throwable) {
                                app.settingsRepository.update { it.copy(loudnessBassBase = previousBassBase) }
                                throw failure
                            }
                        }
                        "SYS_LOUD" -> {
                            if (shouldRememberBase) {
                                app.settingsRepository.update { it.copy(loudnessBassBase = requestedBaseBass) }
                            }
                            try {
                                val written = app.mcuRepository.setLoudnessEnabled(value == 1, targetBass)
                                if (!written && shouldRememberBase) {
                                    app.settingsRepository.update { it.copy(loudnessBassBase = previousBassBase) }
                                }
                                written
                            } catch (failure: Throwable) {
                                if (shouldRememberBase) {
                                    app.settingsRepository.update { it.copy(loudnessBassBase = previousBassBase) }
                                }
                                throw failure
                            }
                        }
                        else -> app.mcuRepository.writeConfirmedSoundKey(key, value)
                    }
                } ?: return@withLock

                if (!ok) {
                    app.mcuRepository.refreshAll()
                    emitFeedback(LauncherFeedbackMessage.MCU_WRITE_UNCONFIRMED, LauncherFeedbackKind.WARNING)
                } else {
                    if (key == "bass" || key == "SYS_MID" || key == "treb") {
                        val cur = app.mcuRepository.audioSettings.value
                        val logicalBass = AudioControlPolicy.resolveLogicalBassTarget(
                            storedBase = settings.value.loudnessBassBase,
                            actualMcuBass = cur.bass,
                            reduction = settings.value.loudnessBassReduction,
                            loudnessEnabled = cur.isLoudness
                        )
                        val matchesPreset = settings.value.audioEqPreset.let { p ->
                            p != AudioEqPreset.CUSTOM &&
                                logicalBass == p.bass && cur.mid == p.mid && cur.treble == p.treble
                        }
                        if (!matchesPreset && settings.value.audioEqPreset != AudioEqPreset.CUSTOM) {
                            executeSafely("Settings", "Save custom equalizer state", LauncherFeedbackMessage.SETTINGS_SAVE_FAILED) {
                                app.settingsRepository.update { it.copy(audioEqPreset = AudioEqPreset.CUSTOM) }
                                Unit
                            }
                        }
                    }
                    if (key == "bass" || (key == "SYS_LOUD" && shouldRememberBase)) {
                        scheduleBackupAfterMutationSafely()
                    }
                }
            }
        }
    }

    fun setLoudnessBassReduction(value: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            audioSettingsCommandMutex.withLock {
                val audioRead = executeSafely(
                    "McuAudio",
                    "Refresh bass state before changing Loudness reduction",
                    LauncherFeedbackMessage.MCU_WRITE_UNCONFIRMED
                ) {
                    app.mcuRepository.readDomain2Sound()
                } ?: return@withLock
                if (!audioRead) {
                    app.mcuRepository.refreshAll()
                    emitFeedback(LauncherFeedbackMessage.MCU_WRITE_UNCONFIRMED, LauncherFeedbackKind.WARNING)
                    return@withLock
                }
                val beforeSettings = settings.value
                val beforeAudio = app.mcuRepository.audioSettings.value
                val previousReduction = beforeSettings.loudnessBassReduction
                val previousBassBase = beforeSettings.loudnessBassBase
                val reduction = AudioControlPolicy.clampLoudnessBassReduction(value)
                val baseBass = AudioControlPolicy.resolveLogicalBassTarget(
                    storedBase = previousBassBase,
                    actualMcuBass = beforeAudio.bass,
                    reduction = previousReduction,
                    loudnessEnabled = beforeAudio.isLoudness
                )
                val effectiveBass = AudioControlPolicy.effectiveBassForLoudness(
                    baseBass = baseBass,
                    reduction = reduction,
                    loudnessEnabled = beforeAudio.isLoudness
                )
                if (
                    reduction == previousReduction &&
                    previousBassBase in 0..14 &&
                    beforeAudio.bass == effectiveBass
                ) {
                    return@withLock
                }

                val saved = executeSafely(
                    "McuAudio",
                    "Set Loudness bass reduction",
                    LauncherFeedbackMessage.MCU_WRITE_UNCONFIRMED
                ) {
                    app.settingsRepository.update {
                        it.copy(
                            loudnessBassReduction = reduction,
                            loudnessBassBase = baseBass
                        )
                    }
                    try {
                        val applied = !beforeAudio.isLoudness ||
                            app.mcuRepository.writeConfirmedSoundKey("bass", effectiveBass)
                        if (!applied) {
                            app.settingsRepository.update {
                                it.copy(
                                    loudnessBassReduction = previousReduction,
                                    loudnessBassBase = previousBassBase
                                )
                            }
                        }
                        applied
                    } catch (failure: Throwable) {
                        app.settingsRepository.update {
                            it.copy(
                                loudnessBassReduction = previousReduction,
                                loudnessBassBase = previousBassBase
                            )
                        }
                        throw failure
                    }
                } ?: return@withLock

                if (!saved) {
                    app.mcuRepository.refreshAll()
                    emitFeedback(LauncherFeedbackMessage.MCU_WRITE_UNCONFIRMED, LauncherFeedbackKind.WARNING)
                } else {
                    scheduleBackupAfterMutationSafely()
                }
            }
        }
    }

    fun applyEqPreset(preset: AudioEqPreset) {
        viewModelScope.launch(Dispatchers.IO) {
            audioSettingsCommandMutex.withLock {
                if (preset == AudioEqPreset.CUSTOM) {
                    executeSafely("Settings", "Select custom equalizer", LauncherFeedbackMessage.SETTINGS_SAVE_FAILED) {
                        app.settingsRepository.update { it.copy(audioEqPreset = AudioEqPreset.CUSTOM) }
                        Unit
                    } ?: return@withLock
                    scheduleBackupAfterMutationSafely()
                    return@withLock
                }

                val beforeSettings = settings.value
                val previousBassBase = beforeSettings.loudnessBassBase
                val applied = executeSafely(
                    "McuAudio",
                    "Apply equalizer preset",
                    LauncherFeedbackMessage.AUDIO_UNAVAILABLE
                ) {
                    // Save the logical base before touching hardware so the UI can always
                    // distinguish it from the compensated value read back from the MCU.
                    app.settingsRepository.update { it.copy(loudnessBassBase = preset.bass) }
                    try {
                        val result = app.mcuRepository.applyEqPreset(
                            preset = preset,
                            loudnessBassReduction = beforeSettings.loudnessBassReduction
                        )
                        if (!result) {
                            app.settingsRepository.update { it.copy(loudnessBassBase = previousBassBase) }
                        }
                        result
                    } catch (failure: Throwable) {
                        app.settingsRepository.update { it.copy(loudnessBassBase = previousBassBase) }
                        throw failure
                    }
                } ?: return@withLock

                if (applied) {
                    executeSafely("Settings", "Save equalizer preset", LauncherFeedbackMessage.SETTINGS_SAVE_FAILED) {
                        app.settingsRepository.update { it.copy(audioEqPreset = preset) }
                        Unit
                    } ?: return@withLock
                    scheduleBackupAfterMutationSafely()
                    emitFeedback(LauncherFeedbackMessage.AUDIO_EQ_APPLIED)
                } else {
                    app.mcuRepository.refreshAll()
                    emitFeedback(LauncherFeedbackMessage.AUDIO_UNAVAILABLE, LauncherFeedbackKind.ERROR)
                }
            }
        }
    }

    fun restoreMcuAudio() {
        viewModelScope.launch(Dispatchers.IO) {
            audioSettingsCommandMutex.withLock {
                val restoredMcu = executeSafely(
                    "McuAudio",
                    "Restore factory audio settings",
                    LauncherFeedbackMessage.AUDIO_RESTORE_FAILED
                ) {
                    app.mcuRepository.restoreInitialAudioSettings()
                } ?: return@withLock

                if (!restoredMcu) {
                    app.mcuRepository.refreshAll()
                    emitFeedback(LauncherFeedbackMessage.AUDIO_RESTORE_FAILED, LauncherFeedbackKind.ERROR)
                    return@withLock
                }

                // MCU audio has already been restored and confirmed. Reset the software
                // attenuation immediately, even if the later Android stream synchronization
                // fails, so saved compensation never describes a state no longer applied.
                val restored = app.mcuRepository.audioSettings.value
                val restoredPreset = AudioEqPreset.entries.firstOrNull { preset ->
                    preset != AudioEqPreset.CUSTOM &&
                        restored.bass == preset.bass &&
                        restored.mid == preset.mid &&
                        restored.treble == preset.treble
                } ?: AudioEqPreset.CUSTOM
                executeSafely(
                    "Settings",
                    "Store restored audio preset",
                    LauncherFeedbackMessage.SETTINGS_SAVE_FAILED
                ) {
                    app.settingsRepository.update {
                        it.copy(
                            audioEqPreset = restoredPreset,
                            loudnessBassReduction = 0,
                            loudnessBassBase = restored.bass
                        )
                    }
                    Unit
                } ?: return@withLock

                val streamSynced = executeSafely(
                    "McuAudio",
                    "Synchronize restored master volume with STREAM_MUSIC",
                    LauncherFeedbackMessage.AUDIO_RESTORE_FAILED
                ) {
                    app.masterVolumeCoordinator.synchronizeStreamWithMcu()
                } ?: return@withLock
                if (!streamSynced) {
                    app.mcuRepository.refreshAll()
                    emitFeedback(LauncherFeedbackMessage.AUDIO_RESTORE_FAILED, LauncherFeedbackKind.ERROR)
                    return@withLock
                }

                // The factory VolumeReceiver clears MCU mute on any STREAM_MUSIC change.
                // Reapply the saved mute value so the restore operation remains complete.
                val muteRestored = executeSafely(
                    "McuAudio",
                    "Restore saved mute state after master-volume synchronization",
                    LauncherFeedbackMessage.AUDIO_RESTORE_FAILED
                ) {
                    app.mcuRepository.restoreInitialMuteStateAfterMasterVolumeSync()
                } ?: return@withLock
                if (!muteRestored) {
                    app.mcuRepository.refreshAll()
                    emitFeedback(LauncherFeedbackMessage.AUDIO_RESTORE_FAILED, LauncherFeedbackKind.ERROR)
                    return@withLock
                }

                scheduleBackupAfterMutationSafely()
                emitFeedback(LauncherFeedbackMessage.AUDIO_RESTORED)
            }
        }
    }

    fun hasWriteSettingsPermission(): Boolean = app.connectivityRepository.canWriteSystemSettings()

    fun requestWriteSettingsPermission(pendingBrightness: Int? = null) {
        if (pendingBrightness != null) pendingBrightnessValue = pendingBrightness
        if (!app.connectivityRepository.openWriteSettingsPermission()) {
            emitFeedback(LauncherFeedbackMessage.WRITE_SETTINGS_REQUIRED, LauncherFeedbackKind.WARNING)
        }
    }

    fun setBrightness(value: Int) {
        val clamped = value.coerceIn(20, 255)
        val lock = settings.value.preventAutoBrightnessDim
        updateSettings { it.copy(lockedBrightnessLevel = clamped) }
        app.connectivityRepository.setBrightnessLockTarget(lock, clamped)
        val ok = app.connectivityRepository.setScreenBrightness(clamped, lockManualMode = lock)
        if (lock && ok) {
            _lockedBrightnessOverride.value = (clamped / 255f).coerceIn(0.08f, 1.0f)
        }
        if (!ok) {
            pendingBrightnessValue = clamped
            val hasPermission = app.connectivityRepository.canWriteSystemSettings()
            emitFeedback(
                if (hasPermission) LauncherFeedbackMessage.OPERATION_FAILED else LauncherFeedbackMessage.WRITE_SETTINGS_REQUIRED,
                if (hasPermission) LauncherFeedbackKind.ERROR else LauncherFeedbackKind.WARNING
            )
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
            try {
                val saved = app.settingsRepository.savedInitialBrightness.first()
                if (saved != null) {
                    setBrightness(saved)
                } else {
                    emitFeedback(LauncherFeedbackMessage.NO_SAVED_BRIGHTNESS, LauncherFeedbackKind.INFO)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                app.diagnostics.log("Brightness", "WARN", "Unable to restore initial brightness: ${failure.message}")
                emitFeedback(LauncherFeedbackMessage.OPERATION_FAILED, LauncherFeedbackKind.ERROR)
            }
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
        // Keep active notifications intact; this action clears only the terminal archive.
        viewModelScope.launch(Dispatchers.IO) {
            val cleared = executeSafely("NotificationHistory", "Clear resolved alert history", LauncherFeedbackMessage.OPERATION_FAILED) {
                app.notificationEventRepository.clearHistory()
            } ?: return@launch
            if (cleared > 0) {
                emitFeedback(LauncherFeedbackMessage.ALERT_HISTORY_CLEARED)
            } else {
                emitFeedback(LauncherFeedbackMessage.ALERT_HISTORY_EMPTY, LauncherFeedbackKind.INFO)
            }
        }
    }

    // Connectivity quick actions
    fun toggleWifi() {
        if (!app.connectivityRepository.toggleWifiOrOpenSettings()) emitFeedback(LauncherFeedbackMessage.OPERATION_FAILED, LauncherFeedbackKind.ERROR)
    }
    fun openWifiSettings() {
        if (!app.connectivityRepository.openWifiSettings()) emitFeedback(LauncherFeedbackMessage.OPERATION_FAILED, LauncherFeedbackKind.ERROR)
    }
    fun toggleBluetooth() {
        if (!app.connectivityRepository.toggleBluetoothOrOpenSettings()) emitFeedback(LauncherFeedbackMessage.OPERATION_FAILED, LauncherFeedbackKind.ERROR)
    }
    fun openBluetoothSettings() {
        if (!app.connectivityRepository.openBluetoothSettings()) emitFeedback(LauncherFeedbackMessage.OPERATION_FAILED, LauncherFeedbackKind.ERROR)
    }
    fun openLocationSettings() {
        if (!app.connectivityRepository.openLocationSettings()) emitFeedback(LauncherFeedbackMessage.OPERATION_FAILED, LauncherFeedbackKind.ERROR)
    }
    fun refreshGpsTracking() = app.connectivityRepository.refreshGpsTracking()

    // App launches, Icons & Factory UI exit
    fun loadAppIconBitmap(packageName: String, activityName: String): Bitmap? {
        return app.appCatalogRepository.loadAppIconBitmap(packageName, activityName)
    }

    fun launchApp(appInfo: AppInfo) {
        if (!app.appCatalogRepository.launchApp(appInfo)) {
            emitFeedback(LauncherFeedbackMessage.APP_LAUNCH_FAILED, LauncherFeedbackKind.ERROR)
        }
    }

    fun toggleAppFavorite(appInfo: AppInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = executeSafely("AppFavorites", "Toggle app favorite", LauncherFeedbackMessage.APP_FAVORITE_FAILED) {
                app.appCatalogRepository.toggleFavorite(appInfo)
            } ?: return@launch
            if (saved) {
                scheduleBackupAfterMutationSafely()
                emitFeedback(if (appInfo.isFavorite) LauncherFeedbackMessage.APP_FAVORITE_REMOVED else LauncherFeedbackMessage.APP_FAVORITE_ADDED)
            } else emitFeedback(LauncherFeedbackMessage.APP_FAVORITE_FAILED, LauncherFeedbackKind.WARNING)
        }
    }

    fun openAppInfo(pkg: String) {
        if (!app.appCatalogRepository.openAppInfo(pkg)) emitFeedback(LauncherFeedbackMessage.APP_INFO_FAILED, LauncherFeedbackKind.ERROR)
    }

    fun requestUninstall(pkg: String) {
        if (!app.appCatalogRepository.requestUninstall(pkg)) emitFeedback(LauncherFeedbackMessage.OPERATION_FAILED, LauncherFeedbackKind.ERROR)
    }

    fun launchPreferredNavigation() {
        if (!app.appCatalogRepository.launchNavigation(settings.value.preferredNavPackage)) {
            emitFeedback(LauncherFeedbackMessage.NO_NAV_APP, LauncherFeedbackKind.ERROR)
        }
    }

    fun selectPreferredNavPackage(packageName: String) {
        updateSettings { it.copy(preferredNavPackage = packageName) }
    }

    fun launchNavigationSearch(query: String, latitude: Double? = null, longitude: Double? = null) {
        val result = if (latitude != null && longitude != null) {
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
        when (result) {
            NavigationSearchLaunchResult.LAUNCHED,
            NavigationSearchLaunchResult.ACCESSIBILITY_STARTED -> Unit
            NavigationSearchLaunchResult.ACCESSIBILITY_REQUIRED ->
                emitFeedback(LauncherFeedbackMessage.NAV_ACCESSIBILITY_REQUIRED, LauncherFeedbackKind.ERROR)
            NavigationSearchLaunchResult.NO_HANDLER ->
                emitFeedback(LauncherFeedbackMessage.NO_NAV_APP, LauncherFeedbackKind.ERROR)
            NavigationSearchLaunchResult.SEARCH_UNSUPPORTED ->
                emitFeedback(LauncherFeedbackMessage.NAV_SEARCH_UNSUPPORTED, LauncherFeedbackKind.ERROR)
            NavigationSearchLaunchResult.LAUNCH_FAILED ->
                emitFeedback(LauncherFeedbackMessage.APP_LAUNCH_FAILED, LauncherFeedbackKind.ERROR)
        }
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
            emitFeedback(LauncherFeedbackMessage.NO_NAV_APP, LauncherFeedbackKind.ERROR)
        }
    }

    fun launchCurrentGpsLocation() {
        val gps = connectivity.value
        val latitude = gps.gpsLatitude
        val longitude = gps.gpsLongitude
        if (!gps.gpsHasFix || latitude == null || longitude == null) {
            emitFeedback(LauncherFeedbackMessage.GPS_SEARCHING, LauncherFeedbackKind.WARNING)
            return
        }
        if (!app.appCatalogRepository.launchNavigationCoordinates(
                latitude = latitude,
                longitude = longitude,
                label = "My location",
                preferredPackage = settings.value.preferredNavPackage
            )
        ) {
            emitFeedback(LauncherFeedbackMessage.NO_NAV_APP, LauncherFeedbackKind.ERROR)
        }
    }

    fun saveNavigationDestination(name: String, latitude: Double, longitude: Double): Boolean {
        return try {
            val saved = app.navigationRepository.saveDestination(name, latitude, longitude)
            if (saved) {
                viewModelScope.launch(Dispatchers.IO) { scheduleBackupAfterMutationSafely() }
                emitFeedback(LauncherFeedbackMessage.NAV_DESTINATION_SAVED)
            }
            saved
        } catch (failure: Exception) {
            app.diagnostics.log("Navigation", "WARN", "Save destination failed: ${failure.message}")
            emitFeedback(LauncherFeedbackMessage.NAV_DESTINATION_SAVE_FAILED, LauncherFeedbackKind.ERROR)
            false
        }
    }

    fun renameNavigationDestination(id: String, name: String): Boolean {
        return try {
            val renamed = app.navigationRepository.renameDestination(id, name)
            if (renamed) {
                viewModelScope.launch(Dispatchers.IO) { scheduleBackupAfterMutationSafely() }
            }
            renamed
        } catch (failure: Exception) {
            app.diagnostics.log("Navigation", "WARN", "Rename destination failed: ${failure.message}")
            false
        }
    }

    fun setNavigationDestinationPinned(id: String, pinned: Boolean): Boolean {
        return try {
            val updated = app.navigationRepository.setDestinationPinned(id, pinned)
            if (updated) {
                viewModelScope.launch(Dispatchers.IO) { scheduleBackupAfterMutationSafely() }
            }
            updated
        } catch (failure: Exception) {
            app.diagnostics.log("Navigation", "WARN", "Pin destination failed: ${failure.message}")
            false
        }
    }

    fun deleteNavigationDestination(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = executeSafely("Navigation", "Delete saved destination", LauncherFeedbackMessage.NAV_DESTINATION_DELETE_FAILED) {
                app.navigationRepository.deleteDestination(id)
            } ?: return@launch
            if (deleted) {
                scheduleBackupAfterMutationSafely()
                emitFeedback(LauncherFeedbackMessage.NAV_DESTINATION_DELETED)
            } else emitFeedback(LauncherFeedbackMessage.NAV_DESTINATION_DELETE_FAILED, LauncherFeedbackKind.WARNING)
        }
    }

    fun launchEasyConnected(appType: Int = 7) {
        if (!app.appCatalogRepository.launchEasyConnected(appType)) {
            emitFeedback(LauncherFeedbackMessage.PHONE_LINK_UNAVAILABLE, LauncherFeedbackKind.ERROR)
        }
    }

    fun triggerEmergencyFactoryExit() {
        if (!app.appCatalogRepository.launchEmergencyFactoryHome()) {
            emitFeedback(LauncherFeedbackMessage.FACTORY_EXIT_FALLBACK, LauncherFeedbackKind.INFO)
        }
    }

    fun openActiveFactoryMedia() {
        when (mediaState.value.activeSource) {
            MediaSourceType.RADIO -> openFactoryRadio()
            MediaSourceType.USB_MUSIC -> openFactoryUsbMusic()
            MediaSourceType.VIDEO -> openFactoryVideo()
            MediaSourceType.BLUETOOTH_MUSIC -> openFactoryBtMusic()
            MediaSourceType.AUX -> openFactoryAux()
            MediaSourceType.PHONE_LINK -> launchOrToast { app.appCatalogRepository.launchEasyConnected(7) }
            MediaSourceType.BT_CALL -> launchOrToast { app.appCatalogRepository.openFactoryBtDialer() }
            else -> navigateTo(CockpitRoute.MEDIA)
        }
    }

    private fun launchOrToast(attempt: () -> Boolean) {
        if (!attempt()) {
            emitFeedback(LauncherFeedbackMessage.APP_LAUNCH_FAILED, LauncherFeedbackKind.ERROR)
        }
    }

    private fun openFactoryMediaAfterUsbHandoff(
        targetSource: MediaSourceType,
        attempt: () -> Boolean
    ) {
        app.mediaCoordinator.runFactoryMediaAppAfterUsbHandoff(targetSource) {
            launchOrToast(attempt)
        }
    }

    fun openFactoryUsbMusic() = openFactoryMediaAfterUsbHandoff(MediaSourceType.USB_MUSIC) {
        app.appCatalogRepository.openFactoryUsbMusic()
    }
    fun openFactoryRadio() = openFactoryMediaAfterUsbHandoff(MediaSourceType.RADIO) {
        app.appCatalogRepository.openFactoryRadio()
    }
    fun openFactoryBtDialer() = launchOrToast { app.appCatalogRepository.openFactoryBtDialer() }
    fun openFactoryBtMusic() = openFactoryMediaAfterUsbHandoff(MediaSourceType.BLUETOOTH_MUSIC) {
        app.appCatalogRepository.openFactoryBtMusic()
    }
    fun openFactoryBtSettings() = launchOrToast { app.appCatalogRepository.openFactoryBtSettings() }
    fun openFactoryVideo() = openFactoryMediaAfterUsbHandoff(MediaSourceType.VIDEO) {
        app.appCatalogRepository.openFactoryVideo()
    }
    fun openFactoryPicture() = launchOrToast { app.appCatalogRepository.openFactoryPicture() }
    fun openFactoryAux() = openFactoryMediaAfterUsbHandoff(MediaSourceType.AUX) {
        app.appCatalogRepository.openFactoryAux()
    }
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
        if (!phoneStatus.phoneConnected || !phoneStatus.phoneAddressAvailable) {
            emitFeedback(LauncherFeedbackMessage.PHONE_CONTROL_UNAVAILABLE, LauncherFeedbackKind.WARNING)
            return
        }
        if (!mediaState.value.btControlProbeComplete || !mediaState.value.btControlAvailable) {
            emitFeedback(LauncherFeedbackMessage.PHONE_CONTROL_UNAVAILABLE, LauncherFeedbackKind.WARNING)
            return
        }
        val normalized = PhoneNumberPolicy.prepareForDial(number, replaceLeadingPlusWith00) ?: run {
            emitFeedback(LauncherFeedbackMessage.PHONE_NUMBER_INVALID, LauncherFeedbackKind.WARNING)
            return
        }
        app.bluetoothRepository.dialPhoneNumber(normalized)
    }

    fun sendPhoneCommand(command: PhoneSerialCommand) {
        val phoneStatus = app.phoneIntegrationRepository.probeSummary.value
        if (!phoneStatus.phoneConnected || !phoneStatus.phoneAddressAvailable) {
            emitFeedback(LauncherFeedbackMessage.PHONE_CONTROL_UNAVAILABLE, LauncherFeedbackKind.WARNING)
            return
        }
        if (!mediaState.value.btControlProbeComplete || !mediaState.value.btControlAvailable) {
            emitFeedback(LauncherFeedbackMessage.PHONE_CONTROL_UNAVAILABLE, LauncherFeedbackKind.WARNING)
            return
        }
        app.bluetoothRepository.sendPhoneCommand(command)
    }

    fun addPhoneFavorite(name: String, phone: String) {
        viewModelScope.launch(Dispatchers.IO) {
            phoneFavoritesMutex.withLock {
                val cleanName = name.trim().take(64)
                val normalized = PhoneNumberPolicy.normalize(phone)
                if (cleanName.isBlank() || normalized == null) {
                    emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_INVALID, LauncherFeedbackKind.WARNING)
                    return@withLock
                }
                val current = _phoneFavorites.value
                if (current.any { PhoneNumberPolicy.normalize(it.number) == normalized }) {
                    emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_DUPLICATE, LauncherFeedbackKind.WARNING)
                    return@withLock
                }
                var candidateId = nextPhoneFavoriteId
                while (current.any { it.id == candidateId }) {
                    candidateId = if (candidateId == Long.MIN_VALUE) -1L else candidateId - 1L
                }
                val favorite = PhoneFavorite(id = candidateId, name = cleanName, number = normalized)
                val next = current + favorite
                val saved = executeSafely("PhoneFavorites", "Add phone favorite", LauncherFeedbackMessage.PHONE_FAVORITE_FAILED) {
                    app.phoneFavoritesStore.save(next)
                } ?: return@withLock
                if (!saved) {
                    emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_FAILED, LauncherFeedbackKind.ERROR)
                    return@withLock
                }
                _phoneFavorites.value = next
                nextPhoneFavoriteId = if (candidateId == Long.MIN_VALUE) -1L else candidateId - 1L
                scheduleBackupAfterMutationSafely()
                emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_ADDED)
            }
        }
    }

    fun updatePhoneFavorite(id: Long, name: String, phone: String) {
        viewModelScope.launch(Dispatchers.IO) {
            phoneFavoritesMutex.withLock {
                val cleanName = name.trim().take(64)
                val normalized = PhoneNumberPolicy.normalize(phone)
                if (cleanName.isBlank() || normalized == null) {
                    emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_INVALID, LauncherFeedbackKind.WARNING)
                    return@withLock
                }
                val current = _phoneFavorites.value
                val existingIndex = current.indexOfFirst { it.id == id }
                if (existingIndex < 0) {
                    emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_FAILED, LauncherFeedbackKind.ERROR)
                    return@withLock
                }
                if (current.any { it.id != id && PhoneNumberPolicy.normalize(it.number) == normalized }) {
                    emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_DUPLICATE, LauncherFeedbackKind.WARNING)
                    return@withLock
                }
                val updated = current.toMutableList()
                updated[existingIndex] = updated[existingIndex].copy(name = cleanName, number = normalized)
                val saved = executeSafely("PhoneFavorites", "Update phone favorite", LauncherFeedbackMessage.PHONE_FAVORITE_FAILED) {
                    app.phoneFavoritesStore.save(updated)
                } ?: return@withLock
                if (!saved) {
                    emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_FAILED, LauncherFeedbackKind.ERROR)
                    return@withLock
                }
                _phoneFavorites.value = updated
                scheduleBackupAfterMutationSafely()
                emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_UPDATED)
            }
        }
    }

    fun deletePhoneFavorite(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            phoneFavoritesMutex.withLock {
                val current = _phoneFavorites.value
                val updated = current.filterNot { it.id == id }
                if (updated.size == current.size) {
                    emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_FAILED, LauncherFeedbackKind.ERROR)
                    return@withLock
                }
                val saved = executeSafely("PhoneFavorites", "Delete phone favorite", LauncherFeedbackMessage.PHONE_FAVORITE_FAILED) {
                    app.phoneFavoritesStore.save(updated)
                } ?: return@withLock
                if (!saved) {
                    emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_FAILED, LauncherFeedbackKind.ERROR)
                    return@withLock
                }
                _phoneFavorites.value = updated
                scheduleBackupAfterMutationSafely()
                emitFeedback(LauncherFeedbackMessage.PHONE_FAVORITE_REMOVED)
            }
        }
    }

    // Trip & Maintenance & Streams
    fun startManualTrip() = viewModelScope.launch(Dispatchers.IO) {
        val started = executeSafely("Trips", "Start manual trip", LauncherFeedbackMessage.TRIP_ACTION_FAILED) {
            app.tripRepository.startManualTrip()
        } ?: return@launch
        if (started) {
            scheduleBackupAfterMutationSafely()
            emitFeedback(LauncherFeedbackMessage.TRIP_STARTED)
        } else emitFeedback(LauncherFeedbackMessage.TRIP_ACTION_FAILED, LauncherFeedbackKind.ERROR)
    }

    fun endManualTrip() = viewModelScope.launch(Dispatchers.IO) {
        val ended = executeSafely("Trips", "End manual trip", LauncherFeedbackMessage.TRIP_ACTION_FAILED) {
            app.tripRepository.endManualTrip()
        } ?: return@launch
        if (ended) {
            scheduleBackupAfterMutationSafely()
            emitFeedback(LauncherFeedbackMessage.TRIP_SAVED)
        } else emitFeedback(LauncherFeedbackMessage.TRIP_NOT_ACTIVE, LauncherFeedbackKind.WARNING)
    }

    fun startNewTrip() = viewModelScope.launch(Dispatchers.IO) {
        val reset = executeSafely("Trips", "Reset current trip", LauncherFeedbackMessage.TRIP_ACTION_FAILED) {
            app.tripRepository.startNewTrip()
        } ?: return@launch
        if (reset) {
            scheduleBackupAfterMutationSafely()
            emitFeedback(LauncherFeedbackMessage.TRIP_NEW_STARTED)
        } else emitFeedback(LauncherFeedbackMessage.TRIP_ACTION_FAILED, LauncherFeedbackKind.ERROR)
    }

    fun armZeroToHundred() = app.tripRepository.armZeroToHundredTest()
    fun cancelZeroToHundred() = app.tripRepository.cancelZeroToHundredTest()

    fun clearTrips() = viewModelScope.launch(Dispatchers.IO) {
        val cleared = executeSafely("Trips", "Clear trip history", LauncherFeedbackMessage.TRIPS_CLEAR_FAILED) {
            app.tripRepository.clearTrips()
        } ?: return@launch
        if (cleared) {
            scheduleBackupAfterMutationSafely()
            emitFeedback(LauncherFeedbackMessage.TRIPS_CLEARED)
        } else emitFeedback(LauncherFeedbackMessage.TRIPS_EMPTY, LauncherFeedbackKind.INFO)
    }

    fun deleteTrip(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        val deleted = executeSafely("Trips", "Delete trip", LauncherFeedbackMessage.TRIP_DELETE_FAILED) {
            app.tripRepository.deleteTrip(id)
        } ?: return@launch
        if (deleted) {
            scheduleBackupAfterMutationSafely()
            emitFeedback(LauncherFeedbackMessage.TRIP_DELETED)
        } else emitFeedback(LauncherFeedbackMessage.TRIP_DELETE_FAILED, LauncherFeedbackKind.WARNING)
    }

    fun addFuelLog(liters: Double, cost: Double?, odoKm: Double, fullTank: Boolean, refillDateMs: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = executeSafely("FuelLogs", "Add fuel entry", LauncherFeedbackMessage.FUEL_ACTION_FAILED) {
                app.tripRepository.addFuelLog(liters, cost, odoKm, fullTank, refillDateMs)
            } ?: return@launch
            if (saved) {
                scheduleBackupAfterMutationSafely()
                emitFeedback(LauncherFeedbackMessage.FUEL_SAVED)
            } else emitFeedback(LauncherFeedbackMessage.FUEL_ACTION_FAILED, LauncherFeedbackKind.ERROR)
        }
    }

    fun deleteFuelLog(id: Long) = viewModelScope.launch(Dispatchers.IO) {
        val deleted = executeSafely("FuelLogs", "Delete fuel entry", LauncherFeedbackMessage.FUEL_ACTION_FAILED) {
            app.tripRepository.deleteFuelLog(id)
        } ?: return@launch
        if (deleted) {
            scheduleBackupAfterMutationSafely()
            emitFeedback(LauncherFeedbackMessage.FUEL_DELETED)
        } else emitFeedback(LauncherFeedbackMessage.FUEL_ACTION_FAILED, LauncherFeedbackKind.WARNING)
    }


    private fun beginBackupOperation(operation: BackupOperation): Boolean {
        if (_backupUiState.value.isBusy) return false
        _backupUiState.value = _backupUiState.value.copy(
            isBusy = true,
            operation = operation,
            message = null,
            messageKind = null
        )
        return true
    }

    private fun finishBackupOperation(message: String, kind: BackupMessageKind) {
        _backupUiState.value = _backupUiState.value.copy(
            isBusy = false,
            operation = null,
            message = message,
            messageKind = kind
        )
    }

    private fun cancelBackupOperation() {
        _backupUiState.value = _backupUiState.value.copy(isBusy = false, operation = null)
    }

    private fun centralBackupDestinationLabel(): String? {
        val location = app.backupSettingsStore.destinationLocation()
        if (location != null) {
            val root = when (location.rootId) {
                "internal" -> localizedUiText("الذاكرة الداخلية", "Internal storage", "حافظه داخلی")
                "usb1" -> "USB 1"
                "usb2" -> "USB 2"
                "app_private" -> localizedUiText("مساحة التطبيق", "App storage", "فضای برنامه")
                else -> location.rootId
            }
            return if (location.relativePath.isBlank()) root else "${root} / ${location.relativePath}"
        }
        return if (app.backupSettingsStore.destinationUri() != null) {
            localizedUiText("مجلد محدد من منتقي النظام", "Folder selected in Android", "پوشه انتخاب‌شده در Android")
        } else null
    }


    fun createCentralBackup(uri: Uri, moduleIds: Set<String>) {
        if (!beginBackupOperation(BackupOperation.CREATE_BACKUP)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = app.backupRestoreCoordinator.createBackup(uri, moduleIds)
                val message = if (result.success) {
                    localizedUiText("تم إنشاء النسخة والتحقق منها", "Backup created and verified", "نسخه پشتیبان ایجاد و بررسی شد") + " (" + result.recordCount + ")"
                } else {
                    localizedUiText("تعذر إنشاء النسخة الاحتياطية", "Unable to create the backup", "ایجاد نسخه پشتیبان ممکن نشد")
                }
                finishBackupOperation(message, if (result.success) BackupMessageKind.SUCCESS else BackupMessageKind.ERROR)
            } catch (cancelled: CancellationException) {
                cancelBackupOperation()
                throw cancelled
            } catch (failure: Exception) {
                app.diagnostics.log("BackupRestore", "ERROR", "Backup creation failed: " + failure.message)
                finishBackupOperation(
                    localizedUiText("تعذر إنشاء النسخة الاحتياطية", "Unable to create the backup", "ایجاد نسخه پشتیبان ممکن نشد"),
                    BackupMessageKind.ERROR
                )
            }
        }
    }

    fun createCentralBackup(file: File, moduleIds: Set<String>) {
        if (!beginBackupOperation(BackupOperation.CREATE_BACKUP)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = app.backupRestoreCoordinator.createBackup(file, moduleIds)
                val message = if (result.success) {
                    localizedUiText("تم إنشاء النسخة والتحقق منها", "Backup created and verified", "نسخه پشتیبان ایجاد و بررسی شد") + " (" + result.recordCount + ")"
                } else {
                    localizedUiText("تعذر إنشاء النسخة الاحتياطية", "Unable to create the backup", "ایجاد نسخه پشتیبان ممکن نشد")
                }
                finishBackupOperation(message, if (result.success) BackupMessageKind.SUCCESS else BackupMessageKind.ERROR)
            } catch (cancelled: CancellationException) {
                cancelBackupOperation()
                throw cancelled
            } catch (failure: Exception) {
                app.diagnostics.log("BackupRestore", "ERROR", "Filesystem backup creation failed: " + failure.message)
                finishBackupOperation(
                    localizedUiText("تعذر إنشاء النسخة الاحتياطية", "Unable to create the backup", "ایجاد نسخه پشتیبان ممکن نشد"),
                    BackupMessageKind.ERROR
                )
            }
        }
    }

    fun previewCentralRestore(uri: Uri) {
        if (!beginBackupOperation(BackupOperation.CHECK_RESTORE_FILE)) return
        _backupUiState.value = _backupUiState.value.copy(preview = null)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val preview = app.backupRestoreCoordinator.previewRestore(uri)
                pendingCentralRestoreUri = uri
                pendingCentralRestoreFile = null
                _backupUiState.value = _backupUiState.value.copy(
                    isBusy = false,
                    operation = null,
                    preview = preview,
                    message = null,
                    messageKind = null
                )
            } catch (cancelled: CancellationException) {
                cancelBackupOperation()
                throw cancelled
            } catch (failure: Exception) {
                pendingCentralRestoreUri = null
                pendingCentralRestoreFile = null
                app.diagnostics.log("BackupRestore", "WARN", "Backup preview failed: " + failure.message)
                finishBackupOperation(
                    localizedUiText("الملف غير صالح أو غير مدعوم", "The selected file is invalid or unsupported", "فایل انتخاب‌شده نامعتبر یا پشتیبانی‌نشده است"),
                    BackupMessageKind.ERROR
                )
            }
        }
    }

    fun previewCentralRestore(file: File) {
        if (!beginBackupOperation(BackupOperation.CHECK_RESTORE_FILE)) return
        _backupUiState.value = _backupUiState.value.copy(preview = null)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val preview = app.backupRestoreCoordinator.previewRestore(file)
                pendingCentralRestoreFile = file
                pendingCentralRestoreUri = null
                _backupUiState.value = _backupUiState.value.copy(
                    isBusy = false,
                    operation = null,
                    preview = preview,
                    message = null,
                    messageKind = null
                )
            } catch (cancelled: CancellationException) {
                cancelBackupOperation()
                throw cancelled
            } catch (failure: Exception) {
                pendingCentralRestoreFile = null
                pendingCentralRestoreUri = null
                app.diagnostics.log("BackupRestore", "WARN", "Filesystem backup preview failed: " + failure.message)
                finishBackupOperation(
                    localizedUiText("الملف غير صالح أو غير مدعوم", "The selected file is invalid or unsupported", "فایل انتخاب‌شده نامعتبر یا پشتیبانی‌نشده است"),
                    BackupMessageKind.ERROR
                )
            }
        }
    }

    fun confirmCentralRestore(moduleIds: Set<String>) {
        val uri = pendingCentralRestoreUri
        val file = pendingCentralRestoreFile
        if (uri == null && file == null) return
        if (!beginBackupOperation(BackupOperation.RESTORE_BACKUP)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = if (uri != null) {
                    app.backupRestoreCoordinator.restore(uri, moduleIds)
                } else {
                    app.backupRestoreCoordinator.restore(requireNotNull(file), moduleIds)
                }
                pendingCentralRestoreUri = null
                pendingCentralRestoreFile = null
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
                        app.maintenanceRepository.evaluateReminders(restoredOdometerKm, restoredSettings.language)
                    }
                }
                val message = when {
                    result.success -> localizedUiText(
                        "تمت الاستعادة والتحقق بنجاح (" + result.restoredRecordCount + " سجل)",
                        "Restore completed and verified (" + result.restoredRecordCount + " records)",
                        "بازیابی و بررسی با موفقیت انجام شد (" + result.restoredRecordCount + " رکورد)"
                    )
                    result.rollbackSucceeded == true -> localizedUiText(
                        "فشلت الاستعادة، وأُعيدت البيانات السابقة بنجاح",
                        "Restore failed; the previous data was successfully recovered",
                        "بازیابی ناموفق بود؛ داده‌های قبلی با موفقیت بازگردانده شدند"
                    )
                    result.rollbackSucceeded == false -> localizedUiText(
                        "فشلت الاستعادة وتعذر إكمال التراجع؛ ستُعاد محاولة التعافي عند تشغيل التطبيق",
                        "Restore and rollback failed; recovery will be retried when the app starts",
                        "بازیابی و بازگردانی ناموفق بود؛ هنگام اجرای برنامه دوباره تلاش خواهد شد"
                    )
                    else -> localizedUiText(
                        "تعذرت استعادة البيانات المحددة",
                        "Unable to restore the selected data",
                        "بازیابی داده‌های انتخاب‌شده ممکن نشد"
                    )
                }
                val kind = when {
                    result.success -> BackupMessageKind.SUCCESS
                    result.rollbackSucceeded == true -> BackupMessageKind.WARNING
                    else -> BackupMessageKind.ERROR
                }
                _backupUiState.value = _backupUiState.value.copy(
                    isBusy = false,
                    operation = null,
                    preview = null,
                    message = message,
                    messageKind = kind
                )
            } catch (cancelled: CancellationException) {
                pendingCentralRestoreUri = null
                pendingCentralRestoreFile = null
                cancelBackupOperation()
                throw cancelled
            } catch (failure: Exception) {
                pendingCentralRestoreUri = null
                pendingCentralRestoreFile = null
                app.diagnostics.log("BackupRestore", "ERROR", "Restore operation failed: " + failure.message)
                finishBackupOperation(
                    localizedUiText(
                        "تعذر إتمام الاستعادة. يرجى مراجعة سجل التشخيص.",
                        "Restore could not be completed. Check diagnostics for details.",
                        "بازیابی کامل نشد. برای جزئیات گزارش عیب‌یابی را بررسی کنید."
                    ),
                    BackupMessageKind.ERROR
                )
                _backupUiState.value = _backupUiState.value.copy(preview = null)
            }
        }
    }

    fun dismissCentralRestorePreview() {
        if (_backupUiState.value.isBusy) return
        pendingCentralRestoreUri = null
        pendingCentralRestoreFile = null
        _backupUiState.value = _backupUiState.value.copy(preview = null)
    }

    fun refreshCentralBackupStatus() {
        if (_backupUiState.value.isBusy) return
        viewModelScope.launch(Dispatchers.IO) {
            val hasDestination = app.backupSettingsStore.hasConfiguredDestination()
            val destinationAvailable = app.backupSettingsStore.isDestinationAvailable()
            _backupUiState.value = _backupUiState.value.copy(
                autoBackupEnabled = app.backupSettingsStore.isAutoBackupEnabled(),
                hasDestination = hasDestination,
                destinationAvailable = destinationAvailable,
                destinationLabel = centralBackupDestinationLabel(),
                retentionCount = app.backupSettingsStore.retentionCount(),
                lastBackupAtMs = app.backupSettingsStore.lastBackupAtMs()
            )
        }
    }

    fun dismissBackupMessage() {
        if (_backupUiState.value.isBusy) return
        _backupUiState.value = _backupUiState.value.copy(message = null, messageKind = null)
    }

    fun configureCentralBackupFolder(uri: Uri) {
        if (!beginBackupOperation(BackupOperation.CONFIGURE_DESTINATION)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                app.backupSettingsStore.setDestination(uri)
                val available = app.backupSettingsStore.isDestinationAvailable()
                _backupUiState.value = _backupUiState.value.copy(
                    hasDestination = true,
                    destinationAvailable = available,
                    destinationLabel = centralBackupDestinationLabel()
                )
                try {
                    app.backupScheduler.refreshSchedule(app.backupSettingsStore)
                    val message = if (available) {
                        localizedUiText(
                            "تم تحديد مجلد النسخ الاحتياطي والتحقق من الوصول إليه",
                            "Backup folder selected and access verified",
                            "پوشه پشتیبان انتخاب و دسترسی به آن تأیید شد"
                        )
                    } else {
                        localizedUiText(
                            "حُفظ اختيار المجلد، لكن تعذر التحقق من إمكانية الوصول إليه. تحقق من التخزين والصلاحيات.",
                            "The folder selection was saved, but access could not be verified. Check storage and permissions.",
                            "انتخاب پوشه ذخیره شد، اما دسترسی به آن تأیید نشد. حافظه و مجوزها را بررسی کنید."
                        )
                    }
                    finishBackupOperation(message, if (available) BackupMessageKind.SUCCESS else BackupMessageKind.WARNING)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    app.diagnostics.log("BackupScheduler", "WARN", "Backup folder selected but schedule refresh failed: " + failure.message)
                    finishBackupOperation(
                        localizedUiText(
                            "تم تحديد المجلد، لكن تعذر تحديث جدول النسخ التلقائي",
                            "Folder selected, but the automatic backup schedule could not be refreshed",
                            "پوشه انتخاب شد، اما به‌روزرسانی زمان‌بندی پشتیبان‌گیری خودکار ممکن نشد"
                        ),
                        BackupMessageKind.WARNING
                    )
                }
            } catch (cancelled: CancellationException) {
                cancelBackupOperation()
                throw cancelled
            } catch (failure: Exception) {
                app.diagnostics.log("BackupSettings", "WARN", "Unable to select backup folder: " + failure.message)
                _backupUiState.value = _backupUiState.value.copy(
                    hasDestination = app.backupSettingsStore.hasConfiguredDestination(),
                    destinationAvailable = app.backupSettingsStore.isDestinationAvailable(),
                    destinationLabel = centralBackupDestinationLabel()
                )
                finishBackupOperation(
                    localizedUiText("تعذر تحديد مجلد النسخ الاحتياطي", "Unable to select the backup folder", "انتخاب پوشه پشتیبان ممکن نشد"),
                    BackupMessageKind.ERROR
                )
            }
        }
    }

    fun configureCentralBackupFolder(location: BackupLocation) {
        if (!beginBackupOperation(BackupOperation.CONFIGURE_DESTINATION)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val storage = com.example.data.backup.BackupStorageRepository(app)
                val directory = storage.resolveDirectory(location.rootId, location.relativePath)
                if (!storage.probeWriteAccess(directory)) throw IllegalStateException("Selected backup folder failed the write verification")
                app.backupSettingsStore.setDestination(location)
                if (!app.backupSettingsStore.isDestinationAvailable()) throw IllegalStateException("Selected backup folder is no longer available")
                _backupUiState.value = _backupUiState.value.copy(
                    hasDestination = true,
                    destinationAvailable = true,
                    destinationLabel = centralBackupDestinationLabel()
                )
                try {
                    app.backupScheduler.refreshSchedule(app.backupSettingsStore)
                    finishBackupOperation(
                        localizedUiText("تم تحديد مجلد النسخ الاحتياطي", "Backup folder selected", "پوشه پشتیبان انتخاب شد"),
                        BackupMessageKind.SUCCESS
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    app.diagnostics.log("BackupScheduler", "WARN", "Filesystem backup folder selected but schedule refresh failed: " + failure.message)
                    finishBackupOperation(
                        localizedUiText(
                            "تم تحديد المجلد، لكن تعذر تحديث جدول النسخ التلقائي",
                            "Folder selected, but the automatic backup schedule could not be refreshed",
                            "پوشه انتخاب شد، اما به‌روزرسانی زمان‌بندی پشتیبان‌گیری خودکار ممکن نشد"
                        ),
                        BackupMessageKind.WARNING
                    )
                }
            } catch (cancelled: CancellationException) {
                cancelBackupOperation()
                throw cancelled
            } catch (failure: Exception) {
                app.diagnostics.log("BackupSettings", "WARN", "Unable to select filesystem backup folder: " + failure.message)
                _backupUiState.value = _backupUiState.value.copy(
                    hasDestination = app.backupSettingsStore.hasConfiguredDestination(),
                    destinationAvailable = app.backupSettingsStore.isDestinationAvailable(),
                    destinationLabel = centralBackupDestinationLabel()
                )
                finishBackupOperation(
                    localizedUiText("تعذر تحديد مجلد النسخ الاحتياطي", "Unable to select the backup folder", "انتخاب پوشه پشتیبان ممکن نشد"),
                    BackupMessageKind.ERROR
                )
            }
        }
    }

    fun setCentralAutoBackupEnabled(enabled: Boolean) {
        if (_backupUiState.value.isBusy) return
        val previous = app.backupSettingsStore.isAutoBackupEnabled()
        try {
            app.backupSettingsStore.setAutoBackupEnabled(enabled)
            app.backupScheduler.refreshSchedule(app.backupSettingsStore)
            _backupUiState.value = _backupUiState.value.copy(
                autoBackupEnabled = enabled,
                message = null,
                messageKind = null
            )
        } catch (failure: Exception) {
            runCatching { app.backupSettingsStore.setAutoBackupEnabled(previous) }
            runCatching { app.backupScheduler.refreshSchedule(app.backupSettingsStore) }
            app.diagnostics.log("BackupScheduler", "WARN", "Unable to update automatic backup: " + failure.message)
            _backupUiState.value = _backupUiState.value.copy(
                autoBackupEnabled = previous,
                message = localizedUiText("تعذر تحديث إعداد النسخ الاحتياطي التلقائي", "Unable to update automatic backup", "به‌روزرسانی پشتیبان‌گیری خودکار ممکن نشد"),
                messageKind = BackupMessageKind.ERROR
            )
        }
    }

    fun setCentralBackupRetention(count: Int) {
        if (_backupUiState.value.isBusy) return
        try {
            app.backupSettingsStore.setRetentionCount(count)
            _backupUiState.value = _backupUiState.value.copy(
                retentionCount = app.backupSettingsStore.retentionCount(),
                message = null,
                messageKind = null
            )
        } catch (failure: Exception) {
            app.diagnostics.log("BackupSettings", "WARN", "Unable to update backup retention: " + failure.message)
            _backupUiState.value = _backupUiState.value.copy(
                message = localizedUiText("تعذر تحديث عدد النسخ المحتفظ بها", "Unable to update backup retention", "به‌روزرسانی تعداد نسخه‌های نگهداری‌شده ممکن نشد"),
                messageKind = BackupMessageKind.ERROR
            )
        }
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

    private fun saveMaintenanceItem(item: MaintenanceEntity, successMessage: LauncherFeedbackMessage) {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = executeSafely("Maintenance", "Save maintenance item", LauncherFeedbackMessage.MAINTENANCE_ACTION_FAILED) {
                app.maintenanceRepository.updateItem(item)
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
            evaluateMaintenanceRemindersNow()
            emitFeedback(successMessage)
        }
    }

    fun updateMaintenanceItem(item: MaintenanceEntity) {
        saveMaintenanceItem(item, LauncherFeedbackMessage.MAINTENANCE_SETTINGS_SAVED)
    }

    fun toggleMaintenanceNotifications(item: MaintenanceEntity) {
        val enabled = !item.notificationsEnabled
        saveMaintenanceItem(
            item.copy(notificationsEnabled = enabled),
            if (enabled) LauncherFeedbackMessage.MAINTENANCE_NOTIFICATIONS_ENABLED
            else LauncherFeedbackMessage.MAINTENANCE_NOTIFICATIONS_DISABLED
        )
    }

    fun addCustomMaintenanceItem(title: String, intervalKm: Int?, intervalDays: Int?) {
        viewModelScope.launch(Dispatchers.IO) {
            val added = executeSafely("Maintenance", "Add custom maintenance item", LauncherFeedbackMessage.MAINTENANCE_ACTION_FAILED) {
                app.maintenanceRepository.addCustomItem(title, intervalKm, intervalDays)
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
            evaluateMaintenanceRemindersNow()
            emitFeedback(LauncherFeedbackMessage.MAINTENANCE_ITEM_ADDED)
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
            val recorded = executeSafely("Maintenance", "Record service operation", LauncherFeedbackMessage.MAINTENANCE_ACTION_FAILED) {
                app.maintenanceRepository.recordService(item, servicedAtMs, odometerKm, cost, workshop, notes)
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
            evaluateMaintenanceRemindersNow()
            emitFeedback(LauncherFeedbackMessage.MAINTENANCE_RECORDED)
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
            val updated = executeSafely("Maintenance", "Update historical service operation", LauncherFeedbackMessage.MAINTENANCE_ACTION_FAILED) {
                app.maintenanceRepository.updateServiceRecord(
                    entryId, servicedAtMs, odometerKm, cost, workshop, notes
                )
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
            evaluateMaintenanceRemindersNow()
            emitFeedback(LauncherFeedbackMessage.MAINTENANCE_RECORD_UPDATED)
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
        viewModelScope.launch {
            try {
                refreshWeatherFor(settings.value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                app.diagnostics.log("Weather", "WARN", "Weather refresh failed: ${failure.message}")
                emitFeedback(LauncherFeedbackMessage.OPERATION_FAILED, LauncherFeedbackKind.WARNING)
            }
        }
    }

    fun setWeatherUseVehicleLocation(enabled: Boolean) {
        viewModelScope.launch {
            val saved = executeSafely("WeatherSettings", "Change weather location source", LauncherFeedbackMessage.SETTINGS_SAVE_FAILED) {
                app.settingsRepository.update { it.copy(weatherUseVehicleLocation = enabled) }
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
            try {
                refreshWeatherFor(app.settingsRepository.settingsState.value)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                app.diagnostics.log("Weather", "WARN", "Weather refresh after location change failed: ${failure.message}")
            }
        }
    }

    fun selectWeatherCity(cityId: String, latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || latitude !in -90.0..90.0 ||
            !longitude.isFinite() || longitude !in -180.0..180.0
        ) {
            emitFeedback(LauncherFeedbackMessage.OPERATION_FAILED, LauncherFeedbackKind.WARNING)
            return
        }
        viewModelScope.launch {
            val saved = executeSafely("WeatherSettings", "Select weather city", LauncherFeedbackMessage.SETTINGS_SAVE_FAILED) {
                app.settingsRepository.update {
                    it.copy(
                        weatherUseVehicleLocation = false,
                        weatherCityLabel = cityId,
                        weatherLat = latitude,
                        weatherLon = longitude
                    )
                }
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
            try {
                app.weatherRepository.refreshWeather(latitude, longitude, cityId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                app.diagnostics.log("Weather", "WARN", "Weather refresh for selected city failed: ${failure.message}")
            }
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
        return try {
            val dir = File(app.cacheDir, "diag_exports")
            val zipFile = app.diagnostics.exportReportZip(dir)
                ?: throw IllegalStateException("Diagnostic archive could not be created")
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", zipFile)
            emitFeedback(LauncherFeedbackMessage.ZIP_READY)
            Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (failure: Exception) {
            app.diagnostics.log("Diagnostics", "WARN", "Unable to prepare diagnostic archive: ${failure.message}")
            emitFeedback(LauncherFeedbackMessage.ZIP_FAILED, LauncherFeedbackKind.ERROR)
            null
        }
    }

    fun exportDiagnosticsToUsb() {
        viewModelScope.launch(Dispatchers.IO) {
            val result = executeSafely("Diagnostics", "Export diagnostics to USB", LauncherFeedbackMessage.USB_EXPORT_FAILED) {
                app.diagnostics.exportToUsbFlash()
            } ?: return@launch
            if (result.isSuccess) {
                emitFeedback(LauncherFeedbackMessage.USB_EXPORT_OK)
            } else {
                app.diagnostics.log(
                    "Diagnostics",
                    "WARN",
                    "USB export failed: ${result.exceptionOrNull()?.message}"
                )
                emitFeedback(LauncherFeedbackMessage.USB_EXPORT_FAILED, LauncherFeedbackKind.ERROR)
            }
        }
    }

    fun clearDiagnosticLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            val cleared = executeSafely("Diagnostics", "Clear diagnostic logs", LauncherFeedbackMessage.LOGS_CLEAR_FAILED) {
                app.diagnostics.clearLogs()
            } ?: return@launch
            if (cleared) {
                emitFeedback(LauncherFeedbackMessage.LOGS_CLEARED)
            } else {
                app.diagnostics.log("Diagnostics", "WARN", "One or more diagnostic log files could not be deleted")
                emitFeedback(LauncherFeedbackMessage.LOGS_CLEAR_FAILED, LauncherFeedbackKind.ERROR)
            }
        }
    }

    fun readScreenBrightness(): Int = app.connectivityRepository.readScreenBrightness()

    fun installApkFromUri(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val tmpDir = File(app.cacheDir, "apk_install").apply { mkdirs() }
                val outFile = File(tmpDir, "picked_installer.apk")
                val inputStream = app.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Selected APK could not be opened")
                inputStream.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                if (!outFile.isFile || outFile.length() <= 0L) {
                    throw IllegalStateException("Selected APK is empty")
                }
                val ok = app.appCatalogRepository.launchApkInstaller(outFile)
                if (ok) emitFeedback(LauncherFeedbackMessage.APK_INSTALLER_OPENED)
                else emitFeedback(LauncherFeedbackMessage.APK_LAUNCH_FAILED, LauncherFeedbackKind.ERROR)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                app.diagnostics.log("ApkInstaller", "WARN", "Unable to prepare selected APK: ${failure.message}")
                emitFeedback(LauncherFeedbackMessage.APK_READ_FAILED, LauncherFeedbackKind.ERROR)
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
        if (!app.connectivityRepository.openOverlayPermission()) {
            emitFeedback(LauncherFeedbackMessage.OVERLAY_REQUIRED, LauncherFeedbackKind.WARNING)
        }
    }

    fun setFloatingReturnEnabled(enabled: Boolean) {
        if (enabled && !app.connectivityRepository.canDrawOverlays()) {
            pendingFloatingReturnEnable = true
            emitFeedback(LauncherFeedbackMessage.OVERLAY_REQUIRED, LauncherFeedbackKind.WARNING)
            if (!app.connectivityRepository.openOverlayPermission()) {
                emitFeedback(LauncherFeedbackMessage.OVERLAY_REQUIRED, LauncherFeedbackKind.WARNING, force = true)
            }
            return
        }
        viewModelScope.launch {
            val saved = executeSafely("FloatingReturn", "Save floating return preference", LauncherFeedbackMessage.SETTINGS_SAVE_FAILED) {
                app.settingsRepository.update { it.copy(floatingReturnEnabled = enabled) }
                Unit
            } ?: return@launch
            scheduleBackupAfterMutationSafely()
            syncFloatingReturnVisibility(
                settings = settings.value.copy(floatingReturnEnabled = enabled),
                inReverse = vehicleState.value.isInReverse,
                reverseStateKnown = vehicleState.value.reverseState.isLive,
                callPhase = mediaState.value.btCallPhase
            )
            if (!enabled || floatingReturnServiceStarted) {
                emitFeedback(if (enabled) LauncherFeedbackMessage.FLOATING_ENABLED else LauncherFeedbackMessage.FLOATING_DISABLED)
            }
        }
    }

    fun triggerAccessibilityBack(): Boolean = CockpitAccessibilityService.performBack()

    fun openAccessibilitySettings() {
        try {
            app.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (failure: Exception) {
            app.diagnostics.log(
                "AccessibilitySettings",
                "WARN",
                "Unable to open Android accessibility settings: ${failure.message}"
            )
            emitFeedback(LauncherFeedbackMessage.ACCESSIBILITY_SETTINGS_FAILED, LauncherFeedbackKind.ERROR)
        }
    }

    private fun syncFloatingReturnVisibility(
        settings: LauncherSettings,
        inReverse: Boolean,
        reverseStateKnown: Boolean,
        callPhase: BtCallPhase
    ) {
        val inCall = callPhase == BtCallPhase.OUTGOING_OR_ACTIVE
        FloatingReturnController.update(
            enabled = settings.floatingReturnEnabled,
            hasWindowFocus = _isWindowFocused.value,
            inReverse = inReverse,
            reverseStateKnown = reverseStateKnown,
            inActiveCall = inCall
        )
        val serviceRunning = FloatingReturnService.isRunning
        floatingReturnServiceStarted = serviceRunning
        val shouldRunService = settings.floatingReturnEnabled && app.connectivityRepository.canDrawOverlays()
        if (!shouldRunService) {
            if (floatingReturnServiceStarted || serviceRunning) {
                app.stopService(Intent(app, FloatingReturnService::class.java))
                floatingReturnServiceStarted = false
            }
            if (!settings.floatingReturnEnabled) floatingServiceFailureNotified = false
            return
        }

        if (!floatingReturnServiceStarted) {
            try {
                floatingReturnServiceStarted =
                    app.startService(Intent(app, FloatingReturnService::class.java)) != null
                if (floatingReturnServiceStarted) {
                    floatingServiceFailureNotified = false
                } else if (!floatingServiceFailureNotified) {
                    floatingServiceFailureNotified = true
                    emitFeedback(LauncherFeedbackMessage.FLOATING_SERVICE_FAILED, LauncherFeedbackKind.ERROR)
                }
            } catch (failure: Exception) {
                floatingReturnServiceStarted = false
                app.diagnostics.log(
                    "FloatingReturnService",
                    "WARN",
                    "Unable to start floating return button: ${failure.message}"
                )
                if (!floatingServiceFailureNotified) {
                    floatingServiceFailureNotified = true
                    emitFeedback(LauncherFeedbackMessage.FLOATING_SERVICE_FAILED, LauncherFeedbackKind.ERROR)
                }
            }
        }
    }
}
