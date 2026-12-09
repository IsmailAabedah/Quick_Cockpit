package com.example

import android.app.Application
import android.content.Intent
import android.os.Build
import com.example.alerts.AlertEngine
import com.example.alerts.ArabicAudioManager
import com.example.data.AppCatalogRepository
import com.example.data.AppDatabase
import com.example.data.ConnectivityRepository
import com.example.data.MaintenanceRepository
import com.example.data.NotificationEventRepository
import com.example.data.NavigationRepository
import com.example.data.PhoneFavoritesStore
import com.example.data.SettingsRepository
import com.example.data.TripRepository
import com.example.data.TpmsHistoryRepository
import com.example.data.WeatherRepository
import com.example.media.BluetoothRepository
import com.example.media.MediaSourceCoordinator
import com.example.media.PhoneIntegrationRepository
import com.example.media.RadioRepository
import com.example.media.UsbMediaRepository
import com.example.service.UsbEjectGuardPolicy
import com.example.service.UsbEjectGuardService
import com.example.vehicle.CanRepository
import com.example.vehicle.DiagnosticCenter
import com.example.vehicle.LogicRepository
import com.example.vehicle.McuRepository
import com.example.vehicle.SimulationVehicleProvider
import com.example.vehicle.SystemStateRepository
import com.example.vehicle.TpmsCacheStore
import com.example.vehicle.VehicleDataCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class QuickCockpitApplication : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database by lazy { AppDatabase.getInstance(this) }
    val diagnostics by lazy { DiagnosticCenter() }
    // DataStore migration and snapshot collection belong on the repository's IO scope, not the UI scope.
    val settingsRepository by lazy { SettingsRepository(this) }
    val phoneFavoritesStore by lazy { PhoneFavoritesStore(this) }
    val navigationRepository by lazy { NavigationRepository(this) }
    val tpmsCacheStore by lazy { TpmsCacheStore(this) }
    val usbEjectGuardPolicy by lazy { UsbEjectGuardPolicy() }

    val canRepository by lazy { CanRepository(this, diagnostics, appScope) }
    val logicRepository by lazy { LogicRepository(diagnostics, appScope) }
    val mcuRepository by lazy { McuRepository(diagnostics, appScope) }
    val systemStateRepository by lazy { SystemStateRepository(this, diagnostics, appScope) }
    val simulationProvider by lazy { SimulationVehicleProvider(appScope) }

    val vehicleCoordinator by lazy {
        VehicleDataCoordinator(
            context = this,
            canRepository = canRepository,
            logicRepository = logicRepository,
            mcuRepository = mcuRepository,
            systemStateRepository = systemStateRepository,
            simulationProvider = simulationProvider,
            diagnostics = diagnostics,
            scope = appScope,
            tpmsCacheStore = tpmsCacheStore
        )
    }

    val tpmsHistoryRepository by lazy {
        TpmsHistoryRepository(database.tpmsHistoryDao(), vehicleCoordinator.vehicleState, appScope)
    }

    val usbMediaRepository by lazy { UsbMediaRepository(this, diagnostics, appScope) }
    val bluetoothRepository by lazy { BluetoothRepository(this, logicRepository, diagnostics, appScope, systemStateRepository = systemStateRepository) }
    val radioRepository by lazy { RadioRepository(mcuRepository, logicRepository, diagnostics, appScope) }
    val mediaCoordinator by lazy {
        MediaSourceCoordinator(
            logicRepository = logicRepository,
            mcuRepository = mcuRepository,
            systemStateRepository = systemStateRepository,
            usbMediaRepository = usbMediaRepository,
            bluetoothRepository = bluetoothRepository,
            radioRepository = radioRepository,
            scope = appScope,
            context = this
        )
    }

    val phoneIntegrationRepository by lazy {
        PhoneIntegrationRepository(this, systemStateRepository)
    }
    val appCatalogRepository by lazy {
        AppCatalogRepository(
            context = this,
            appPreferenceDao = database.appPreferenceDao(),
            scope = appScope,
            diagnostics = diagnostics,
            onExternalLaunch = { usbEjectGuardPolicy.onUserLaunchedExternalApp() }
        )
    }
    val connectivityRepository by lazy {
        ConnectivityRepository(
            context = this,
            appCatalogRepository = appCatalogRepository,
            diagnostics = diagnostics,
            onExternalLaunch = { usbEjectGuardPolicy.onUserLaunchedExternalApp() }
        )
    }
    val tripRepository by lazy {
        TripRepository(database.tripDao(), database.fuelLogDao(), appScope)
    }
    val notificationEventRepository by lazy {
        NotificationEventRepository(database)
    }
    val maintenanceRepository by lazy {
        MaintenanceRepository(this, database, notificationEventRepository, appScope)
    }
    val weatherRepository by lazy { WeatherRepository(this) }

    val arabicAudioManager by lazy { ArabicAudioManager(this, appScope, diagnostics = diagnostics) }
    val alertEngine by lazy { AlertEngine(arabicAudioManager, notificationEventRepository, appScope) }

    override fun onCreate() {
        super.onCreate()
        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
        } catch (_: Throwable) {
            "1.0"
        }
        diagnostics.attachContext(this, appVersion = versionName, packageName = packageName)
        installUncaughtCrashLogger()

        arabicAudioManager.externalGpsMixVolumeProvider = {
            mcuRepository.audioSettings.value.let { if (it.isMcuReachable) it.gpsVolume else null }
        }
        arabicAudioManager.onNavigationVoiceStateChanged = { active ->
            mcuRepository.setNavigationVoiceActive(active)
        }
        vehicleCoordinator.start()
        tpmsHistoryRepository.start()
        mediaCoordinator.start()
        phoneIntegrationRepository.start()
        appScope.launch {
            settingsRepository.settingsState.collect { s ->
                bluetoothRepository.updateConfiguredRoutes(
                    playPause = s.btPlayPauseRoute,
                    next = s.btNextRoute,
                    prev = s.btPrevRoute
                )
            }
        }
        appCatalogRepository.start()
        connectivityRepository.start()
        tripRepository.start()
        appScope.launch(Dispatchers.IO) {
            runCatching { notificationEventRepository.pruneHistory() }
        }
        startUsbEjectGuardService()
    }

    private fun startUsbEjectGuardService() {
        try {
            val svcIntent = Intent(this, UsbEjectGuardService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(svcIntent)
            } else {
                startService(svcIntent)
            }
        } catch (_: Throwable) {
        }
    }

    private fun installUncaughtCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                diagnostics.recordUnhandledException(thread, throwable)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
