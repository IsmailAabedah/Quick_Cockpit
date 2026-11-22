package com.example

import android.app.Application
import com.example.alerts.AlertEngine
import com.example.alerts.ArabicAudioManager
import com.example.data.AppCatalogRepository
import com.example.data.AppDatabase
import com.example.data.ConnectivityRepository
import com.example.data.MaintenanceRepository
import com.example.data.ObdRepository
import com.example.data.SettingsRepository
import com.example.data.TripRepository
import com.example.data.WeatherRepository
import com.example.media.BluetoothRepository
import com.example.media.MediaSourceCoordinator
import com.example.media.PhoneIntegrationRepository
import com.example.media.RadioRepository
import com.example.media.UsbMediaRepository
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

class QuickCockpitApplication : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database by lazy { AppDatabase.getInstance(this) }
    val diagnostics by lazy { DiagnosticCenter() }
    val settingsRepository by lazy { SettingsRepository(this) }
    val tpmsCacheStore by lazy { TpmsCacheStore(this) }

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

    val usbMediaRepository by lazy { UsbMediaRepository(this, diagnostics, appScope) }
    val bluetoothRepository by lazy { BluetoothRepository(this, logicRepository, diagnostics) }
    val radioRepository by lazy { RadioRepository(mcuRepository, logicRepository, diagnostics, appScope) }
    val mediaCoordinator by lazy {
        MediaSourceCoordinator(
            logicRepository = logicRepository,
            mcuRepository = mcuRepository,
            systemStateRepository = systemStateRepository,
            usbMediaRepository = usbMediaRepository,
            bluetoothRepository = bluetoothRepository,
            radioRepository = radioRepository,
            scope = appScope
        )
    }

    val phoneIntegrationRepository by lazy {
        PhoneIntegrationRepository(this, bluetoothRepository, diagnostics)
    }
    val appCatalogRepository by lazy {
        AppCatalogRepository(this, database.appPreferenceDao(), appScope, diagnostics = diagnostics)
    }
    val connectivityRepository by lazy {
        ConnectivityRepository(this, appCatalogRepository, diagnostics = diagnostics)
    }
    val tripRepository by lazy {
        TripRepository(database.tripDao(), database.fuelLogDao(), appScope)
    }
    val maintenanceRepository by lazy {
        MaintenanceRepository(this, database.maintenanceDao(), appScope)
    }
    val weatherRepository by lazy { WeatherRepository(this) }
    val obdRepository by lazy { ObdRepository(this) }

    val arabicAudioManager by lazy { ArabicAudioManager(this, appScope, diagnostics = diagnostics) }
    val alertEngine by lazy { AlertEngine(arabicAudioManager, database.alertHistoryDao(), appScope) }

    override fun onCreate() {
        super.onCreate()
        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0"
        } catch (_: Throwable) {
            "1.0"
        }
        diagnostics.attachContext(this, appVersion = versionName, packageName = packageName)
        installUncaughtCrashLogger()

        vehicleCoordinator.start()
        mediaCoordinator.start()
        appCatalogRepository.start()
        connectivityRepository.start()
        tripRepository.start()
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
