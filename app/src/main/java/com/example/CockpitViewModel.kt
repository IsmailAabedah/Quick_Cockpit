package com.example

import android.app.Application
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.alerts.ArabicAudioClip
import com.example.data.CustomStreamEntity
import com.example.data.MaintenanceEntity
import com.example.data.ManualContactEntity
import com.example.data.RadioFavoriteEntity
import com.example.data.SteeringMappingEntity
import com.example.model.AppInfo
import com.example.model.BtCallPhase
import com.example.model.DashboardLayoutType
import com.example.model.LauncherSettings
import com.example.model.MediaSourceType
import com.example.model.SteeringButtonAction
import com.example.service.CockpitAccessibilityService
import com.example.service.FloatingReturnService
import com.example.vehicle.SimulationPreset
import kotlinx.coroutines.Dispatchers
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

enum class CockpitRoute {
    DASHBOARD,
    APP_DRAWER,
    MEDIA,
    VEHICLE_DETAILS,
    TRIP_MAINTENANCE,
    PHONE,
    SETTINGS,
    DIAGNOSTICS
}

class CockpitViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as QuickCockpitApplication
    private val db = app.database

    val settings: StateFlow<LauncherSettings> = app.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, LauncherSettings())

    val vehicleState = app.vehicleCoordinator.vehicleState
    val mediaState = app.mediaCoordinator.mediaState
    val mcuAudio = app.mcuRepository.audioSettings
    val connectivity = app.connectivityRepository.state
    val weather = app.weatherRepository.weather
    val apps = app.appCatalogRepository.apps
    val navApps = app.appCatalogRepository.navApps
    val phoneLinkApp = app.appCatalogRepository.phoneLinkApp
    val liveTrip = app.tripRepository.liveTrip
    val tripHistory = app.tripRepository.tripHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val fuelLogs = app.tripRepository.fuelLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val zeroToHundredMs = app.tripRepository.zeroToHundredMs
    val maintenanceItems = app.maintenanceRepository.items.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val factoryReminders = app.maintenanceRepository.factoryReminders
    val activeAlerts = app.alertEngine.activeAlerts
    val alertHistory = db.alertHistoryDao().observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val radioFavorites = db.radioFavoriteDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val customStreams = db.customStreamDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val steeringMappings = db.steeringMappingDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val manualContacts = db.manualContactDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val phoneProbeSummary = app.phoneIntegrationRepository.probeSummary
    val obdState = app.obdRepository.state
    val adapters = app.diagnostics.adapters
    val logs = app.diagnostics.logs
    val rawFrames = app.diagnostics.rawFrames

    private val _currentRoute = MutableStateFlow(CockpitRoute.DASHBOARD)
    val currentRoute: StateFlow<CockpitRoute> = _currentRoute.asStateFlow()

    private val _previewLayout = MutableStateFlow<DashboardLayoutType?>(null)
    val previewLayout: StateFlow<DashboardLayoutType?> = _previewLayout.asStateFlow()

    private val _screensaverVisible = MutableStateFlow(false)
    val screensaverVisible: StateFlow<Boolean> = _screensaverVisible.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage = _toastMessage.asSharedFlow()

    private val _lastHardKeyCode = MutableStateFlow<Int?>(null)
    val lastHardKeyCode: StateFlow<Int?> = _lastHardKeyCode.asStateFlow()

    private var lastTouchMs = System.currentTimeMillis()
    private var lastFloatingHidden: Boolean? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            seedSteeringDefaults()
            val curBrightness = app.connectivityRepository.readScreenBrightness()
            app.settingsRepository.saveInitialBrightness(curBrightness)
            app.maintenanceRepository.seedAndRefresh(vehicleState.value.odometerIcmKm.value)
            app.phoneIntegrationRepository.probeProviders()
        }

        // Propagate settings & connectivity into coordinator, alert engine, and trip repo
        viewModelScope.launch {
            combine(settings, connectivity, vehicleState, mediaState) { s, c, v, m ->
                app.vehicleCoordinator.updateSettings(s)
                app.vehicleCoordinator.updateConnectivity(c)
                app.tripRepository.onVehicleUpdate(v, c, s)
                app.alertEngine.evaluate(v, s, m.btCallPhase)
                syncFloatingReturnVisibility(s, v.isInReverse, m.btCallPhase)
            }.collect {}
        }

        // Listen to MCU Domain 4 steering hard keys
        viewModelScope.launch {
            app.mcuRepository.hardKeyEvents.collect { evt ->
                _lastHardKeyCode.value = evt.rawCode
                dispatchSteeringKey(evt.rawCode)
            }
        }
    }

    private suspend fun seedSteeringDefaults() {
        if (db.steeringMappingDao().count() == 0) {
            db.steeringMappingDao().insertAll(
                listOf(
                    SteeringMappingEntity(23, "Volume Up (23)", SteeringButtonAction.NONE.name), // System handles native vol to avoid doubling
                    SteeringMappingEntity(24, "Volume Down (24)", SteeringButtonAction.NONE.name),
                    SteeringMappingEntity(13, "MODE (13)", SteeringButtonAction.SWITCH_LAYOUT.name),
                    SteeringMappingEntity(15, "MUTE (15)", SteeringButtonAction.MUTE.name),
                    SteeringMappingEntity(93, "Phone Green (93)", SteeringButtonAction.NONE.name),
                    SteeringMappingEntity(92, "Phone Red (92)", SteeringButtonAction.NONE.name),
                    SteeringMappingEntity(100, "Steering Next (100)", SteeringButtonAction.MEDIA_NEXT.name),
                    SteeringMappingEntity(99, "Steering Previous (99)", SteeringButtonAction.MEDIA_PREVIOUS.name)
                )
            )
        }
    }

    private fun dispatchSteeringKey(rawCode: Int) {
        val map = steeringMappings.value.firstOrNull { it.mcuCode == rawCode } ?: return
        val action = try {
            SteeringButtonAction.valueOf(map.actionName)
        } catch (_: Throwable) {
            SteeringButtonAction.NONE
        }
        when (action) {
            SteeringButtonAction.NONE -> {}
            SteeringButtonAction.VOLUME_UP -> adjustAndroidVolume(AudioManager.ADJUST_RAISE)
            SteeringButtonAction.VOLUME_DOWN -> adjustAndroidVolume(AudioManager.ADJUST_LOWER)
            SteeringButtonAction.MUTE -> setMcuSoundKey("SYS_MUTE", if (mcuAudio.value.isMuted) 0 else 1)
            SteeringButtonAction.MEDIA_NEXT -> app.mediaCoordinator.nextCurrent()
            SteeringButtonAction.MEDIA_PREVIOUS -> app.mediaCoordinator.prevCurrent()
            SteeringButtonAction.MEDIA_PLAY_PAUSE -> app.mediaCoordinator.playPauseCurrent()
            SteeringButtonAction.HOME -> navigateTo(CockpitRoute.DASHBOARD)
            SteeringButtonAction.BACK -> navigateBack()
            SteeringButtonAction.OPEN_MUSIC -> app.appCatalogRepository.openFactoryUsbMusic()
            SteeringButtonAction.OPEN_RADIO -> app.appCatalogRepository.openFactoryRadio()
            SteeringButtonAction.OPEN_NAVIGATION -> launchPreferredNavigation()
            SteeringButtonAction.OPEN_APP_DRAWER -> navigateTo(CockpitRoute.APP_DRAWER)
            SteeringButtonAction.SWITCH_LAYOUT -> cycleDashboardLayout()
        }
    }

    private fun adjustAndroidVolume(dir: Int) {
        try {
            val am = app.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, 0)
        } catch (_: Throwable) {
        }
    }

    fun updateSteeringMapping(mcuCode: Int, defaultName: String, action: SteeringButtonAction) {
        viewModelScope.launch(Dispatchers.IO) {
            db.steeringMappingDao().upsert(SteeringMappingEntity(mcuCode, defaultName, action.name))
        }
    }

    fun resetSteeringMappings() {
        viewModelScope.launch(Dispatchers.IO) {
            db.steeringMappingDao().insertAll(
                listOf(
                    SteeringMappingEntity(23, "Volume Up (23)", SteeringButtonAction.NONE.name),
                    SteeringMappingEntity(24, "Volume Down (24)", SteeringButtonAction.NONE.name),
                    SteeringMappingEntity(13, "MODE (13)", SteeringButtonAction.SWITCH_LAYOUT.name),
                    SteeringMappingEntity(15, "MUTE (15)", SteeringButtonAction.MUTE.name),
                    SteeringMappingEntity(93, "Phone Green (93)", SteeringButtonAction.NONE.name),
                    SteeringMappingEntity(92, "Phone Red (92)", SteeringButtonAction.NONE.name),
                    SteeringMappingEntity(100, "Steering Next (100)", SteeringButtonAction.MEDIA_NEXT.name),
                    SteeringMappingEntity(99, "Steering Previous (99)", SteeringButtonAction.MEDIA_PREVIOUS.name)
                )
            )
        }
    }

    fun navigateTo(route: CockpitRoute) {
        _screensaverVisible.value = false
        _currentRoute.value = route
        if (route == CockpitRoute.PHONE) {
            viewModelScope.launch { app.phoneIntegrationRepository.probeProviders() }
        }
    }

    fun navigateBack() {
        if (_screensaverVisible.value) {
            _screensaverVisible.value = false
            return
        }
        if (_currentRoute.value != CockpitRoute.DASHBOARD) {
            _currentRoute.value = CockpitRoute.DASHBOARD
        }
    }

    fun previewDashboardLayout(layout: DashboardLayoutType?) {
        _previewLayout.value = layout
    }

    fun applyDashboardLayout(layout: DashboardLayoutType) {
        _previewLayout.value = null
        updateSettings { it.copy(layout = layout) }
    }

    fun cycleDashboardLayout() {
        val all = DashboardLayoutType.entries
        val idx = all.indexOf(settings.value.layout)
        val next = all[(idx + 1) % all.size]
        updateSettings { it.copy(layout = next) }
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) {
        viewModelScope.launch {
            app.settingsRepository.update(transform)
        }
    }

    fun resetLauncherSettings() {
        viewModelScope.launch {
            app.settingsRepository.resetDefaults()
            _toastMessage.tryEmit("Launcher settings reset")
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

    fun onResume() {
        app.mediaCoordinator.refreshOnResume()
        app.connectivityRepository.refreshState()
        app.appCatalogRepository.refreshInstalledApps()
        app.maintenanceRepository.refreshFactoryReminders(vehicleState.value.odometerIcmKm.value)
    }

    // Media & Radio controls
    fun selectMediaSource(source: MediaSourceType) {
        app.mediaCoordinator.selectSource(source, settings.value.experimentalBtAcquireEnabled)
    }

    fun mediaPlayPause() = app.mediaCoordinator.playPauseCurrent()
    fun mediaNext() = app.mediaCoordinator.nextCurrent()
    fun mediaPrev() = app.mediaCoordinator.prevCurrent()
    fun tuneFm(freq10Khz: Int) = app.radioRepository.tuneFm(freq10Khz)
    fun tuneAmExperimental(freqKhz: Int) = app.radioRepository.tuneAmExperimental(freqKhz)
    fun toggleRadioScanExperimental(start: Boolean) = app.radioRepository.toggleScanExperimental(start)

    fun saveRadioFavorite(band: Int, freqRaw: Int, label: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.radioFavoriteDao().insert(RadioFavoriteEntity(band = band, frequencyRaw = freqRaw, label = label))
        }
    }

    fun deleteRadioFavorite(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { db.radioFavoriteDao().deleteById(id) }
    }

    // MCU sound & brightness
    fun setMcuSoundKey(key: String, value: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = app.mcuRepository.writeConfirmedSoundKey(key, value)
            if (!ok) {
                _toastMessage.tryEmit("MCU write not confirmed ($key)")
            }
        }
    }

    fun restoreMcuAudio() {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = app.mcuRepository.restoreInitialAudioSettings()
            _toastMessage.tryEmit(if (ok) "Audio restored" else "Audio restore unavailable")
        }
    }

    fun setBrightness(value: Int) {
        val ok = app.connectivityRepository.setScreenBrightness(value)
        if (!ok) {
            _toastMessage.tryEmit("Grant Write Settings permission to change brightness")
        }
    }

    fun restoreInitialBrightness() {
        viewModelScope.launch {
            val saved = app.settingsRepository.savedInitialBrightness.first()
            if (saved != null) app.connectivityRepository.setScreenBrightness(saved)
        }
    }

    fun triggerBeep() = app.connectivityRepository.triggerZhongHongBeep()
    fun triggerScreenOff() = app.connectivityRepository.triggerCloseScreen()

    // Alerts & Arabic audio
    fun testArabicClip(clip: ArabicAudioClip) {
        app.arabicAudioManager.playClip(clip, settings.value.alertVoiceVolumePercent)
    }

    fun clearAlertHistory() {
        viewModelScope.launch(Dispatchers.IO) { db.alertHistoryDao().clearAll() }
    }

    // Connectivity quick actions
    fun toggleWifi() = app.connectivityRepository.toggleWifiOrOpenSettings()
    fun toggleBluetooth() = app.connectivityRepository.toggleBluetoothOrOpenSettings()
    fun openLocationSettings() = app.connectivityRepository.openLocationSettings()

    // App launches & Emergency Exit
    fun launchApp(appInfo: AppInfo) {
        if (!app.appCatalogRepository.launchApp(appInfo)) {
            _toastMessage.tryEmit("Unable to launch ${appInfo.label}")
        }
    }

    fun toggleAppFavorite(appInfo: AppInfo) {
        viewModelScope.launch(Dispatchers.IO) { app.appCatalogRepository.toggleFavorite(appInfo) }
    }

    fun toggleAppPinned(appInfo: AppInfo) {
        viewModelScope.launch(Dispatchers.IO) { app.appCatalogRepository.togglePinned(appInfo) }
    }

    fun openAppInfo(pkg: String) = app.appCatalogRepository.openAppInfo(pkg)
    fun requestUninstall(pkg: String) = app.appCatalogRepository.requestUninstall(pkg)
    fun launchPreferredNavigation() {
        if (!app.appCatalogRepository.launchNavigation(settings.value.preferredNavPackage)) {
            _toastMessage.tryEmit("No navigation app installed")
        }
    }

    fun launchEasyConnected(appType: Int = 7) {
        if (!app.appCatalogRepository.launchEasyConnected(appType)) {
            _toastMessage.tryEmit("Phone-Link app not found")
        }
    }

    fun triggerEmergencyFactoryExit() {
        if (!app.appCatalogRepository.launchEmergencyFactoryHome()) {
            _toastMessage.tryEmit("Factory HOME unavailable; opened Settings fallback")
        }
    }

    fun openFactoryUsbMusic() = app.appCatalogRepository.openFactoryUsbMusic()
    fun openFactoryUsbMusicList() = app.appCatalogRepository.openFactoryUsbMusicList()
    fun openFactoryRadio() = app.appCatalogRepository.openFactoryRadio()
    fun openFactoryBtDialer() = app.appCatalogRepository.openFactoryBtDialer()
    fun openFactoryBtMusic() = app.appCatalogRepository.openFactoryBtMusic()
    fun openFactoryBtSettings() = app.appCatalogRepository.openFactoryBtSettings()
    fun openFactoryVideo() = app.appCatalogRepository.openFactoryVideo()
    fun openFactoryPicture() = app.appCatalogRepository.openFactoryPicture()
    fun openFactoryAux() = app.appCatalogRepository.openFactoryAux()
    fun openFactoryCarSettings() = app.appCatalogRepository.openFactoryCarSettings()
    fun openFactorySoundSettings() = app.appCatalogRepository.openFactorySoundSettings()
    fun openFactoryEq() = app.appCatalogRepository.openFactoryEqualizer()
    fun openFileManager() = app.appCatalogRepository.openFileManager()
    fun openBrowser() = app.appCatalogRepository.openBrowser()
    fun openAndroidSettings() = app.appCatalogRepository.openAndroidSettings()

    // Phone experimental & manual contacts
    fun tryExperimentalCallControl() {
        val ok = app.phoneIntegrationRepository.tryExperimentalAnswerOrEndCall(settings.value.experimentalCallControlEnabled)
        if (!ok) openFactoryBtDialer()
    }

    fun addManualContact(name: String, phone: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.manualContactDao().insert(ManualContactEntity(name = name, phoneNumber = phone))
        }
    }

    fun deleteManualContact(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { db.manualContactDao().deleteById(id) }
    }

    // Trip & Maintenance & Streams
    fun startManualTrip() = viewModelScope.launch { app.tripRepository.startManualTrip() }
    fun endManualTrip() = viewModelScope.launch { app.tripRepository.endManualTrip() }
    fun resetCurrentTrip() = viewModelScope.launch { app.tripRepository.resetCurrentTrip() }
    fun armZeroToHundred() = app.tripRepository.armZeroToHundredTest()
    fun clearTrips() = viewModelScope.launch { app.tripRepository.clearTrips() }

    fun addFuelLog(liters: Double, cost: Double?, odoKm: Double, fullTank: Boolean, note: String) {
        viewModelScope.launch { app.tripRepository.addFuelLog(liters, cost, odoKm, fullTank, note) }
    }

    fun deleteFuelLog(id: Long) = viewModelScope.launch { app.tripRepository.deleteFuelLog(id) }

    fun updateMaintenanceItem(item: MaintenanceEntity) {
        viewModelScope.launch(Dispatchers.IO) { app.maintenanceRepository.updateItem(item) }
    }

    fun markMaintenanceServiced(item: MaintenanceEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            app.maintenanceRepository.markServicedNow(item, vehicleState.value.odometerIcmKm.value)
        }
    }

    fun addCustomStream(name: String, url: String) {
        viewModelScope.launch(Dispatchers.IO) { db.customStreamDao().insert(CustomStreamEntity(name = name, url = url)) }
    }

    fun deleteCustomStream(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { db.customStreamDao().deleteById(id) }
    }

    // Weather & OBD
    fun refreshWeather() {
        viewModelScope.launch {
            val s = settings.value
            val lat = connectivity.value.gpsLatitude ?: s.weatherLat
            val lon = connectivity.value.gpsLongitude ?: s.weatherLon
            app.weatherRepository.refreshWeather(lat, lon, s.weatherCityLabel)
        }
    }

    fun discoverObd() = viewModelScope.launch { app.obdRepository.discoverAdapters() }
    fun connectWifiObd() = viewModelScope.launch { app.obdRepository.connectWifiElm327() }
    fun disconnectObd() = app.obdRepository.disconnect()

    // Simulation controls
    fun applySimulationPreset(preset: SimulationPreset) = app.simulationProvider.applyPreset(preset)
    fun toggleSimDoor(door: String) = app.simulationProvider.toggleSimulatedDoor(door)
    fun toggleSimLight(light: String) = app.simulationProvider.toggleSimulatedLight(light)
    fun toggleSimRemoteKeyAnomaly(active: Boolean) = app.simulationProvider.triggerSimulatedRemoteKeyPepsAnomaly(active)

    // Diagnostics export & clear
    fun exportSanitizedDiagnostics(): String = app.diagnostics.buildSanitizedExportText()
    fun clearDiagnosticLogs() = app.diagnostics.clearLogs()
    fun readScreenBrightness(): Int = app.connectivityRepository.readScreenBrightness()

    fun installApkFromUri(uri: android.net.Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val tmpDir = java.io.File(app.cacheDir, "apk_install").apply { mkdirs() }
                val outFile = java.io.File(tmpDir, "picked_installer.apk")
                app.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output -> input.copyTo(output) }
                }
                val ok = app.appCatalogRepository.launchApkInstaller(outFile)
                if (!ok) _toastMessage.tryEmit("Unable to launch APK installer")
            } catch (_: Throwable) {
                _toastMessage.tryEmit("Failed to read selected APK file")
            }
        }
    }

    fun checkScreensaverIdleTimeout(nowMs: Long) {
        val s = settings.value
        if (s.screensaverEnabled && !_screensaverVisible.value) {
            if (nowMs - lastTouchMs >= s.screensaverIdleSeconds * 1000L) {
                _screensaverVisible.value = true
            }
        }
    }

    // Accessibility / Floating button
    fun setFloatingReturnEnabled(enabled: Boolean) {
        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(app)) {
            _toastMessage.tryEmit("Overlay permission required")
            return
        }
        updateSettings { it.copy(floatingReturnEnabled = enabled) }
        val svcIntent = Intent(app, FloatingReturnService::class.java)
        if (enabled) app.startService(svcIntent) else app.stopService(svcIntent)
    }

    fun triggerAccessibilityBack() {
        CockpitAccessibilityService.instance?.triggerBack()
    }

    private fun syncFloatingReturnVisibility(
        settings: LauncherSettings,
        inReverse: Boolean,
        callPhase: BtCallPhase
    ) {
        if (!settings.floatingReturnEnabled) return
        val shouldHide = inReverse || callPhase == BtCallPhase.OUTGOING_OR_ACTIVE
        if (lastFloatingHidden != shouldHide) {
            lastFloatingHidden = shouldHide
            try {
                app.startService(
                    Intent(app, FloatingReturnService::class.java).apply {
                        action = FloatingReturnService.ACTION_SET_HIDDEN
                        putExtra(FloatingReturnService.EXTRA_HIDDEN, shouldHide)
                    }
                )
            } catch (_: Throwable) {
            }
        }
    }
}
