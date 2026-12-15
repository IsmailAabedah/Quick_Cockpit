package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.location.LocationProvider
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.model.ConnectivityState
import com.example.model.GpsFreshnessPolicy
import com.example.vehicle.DiagnosticCenter
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Monitors Wi-Fi, Bluetooth, GPS speed/bearing/location, network, USB drives,
 * and handles safe reversible screen brightness, system beep, and screen-off.
 */
class ConnectivityRepository(
    private val context: Context,
    private val appCatalogRepository: AppCatalogRepository,
    private val diagnostics: DiagnosticCenter? = null,
    private val onExternalLaunch: (() -> Unit)? = null
) {
    private val _state = MutableStateFlow(ConnectivityState())
    val state: StateFlow<ConnectivityState> = _state.asStateFlow()

    private val _screenBrightness = MutableStateFlow(readScreenBrightness())
    val screenBrightness: StateFlow<Int> = _screenBrightness.asStateFlow()

    @Volatile
    private var brightnessLockEnabled: Boolean = false
    @Volatile
    private var lockedTargetBrightness: Int? = null
    @Volatile
    private var lastSelfBrightnessWriteMs: Long = 0L

    private val brightnessObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            onSystemBrightnessChanged()
        }
    }

    private val wifiManager: WifiManager? by lazy {
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    }

    private val locationManager: LocationManager? by lazy {
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }

    private val gpsFreshnessHandler = Handler(Looper.getMainLooper())
    private var gpsFreshnessMonitorStarted = false
    private val gpsFreshnessRunnable = object : Runnable {
        override fun run() {
            expireGpsSignals(System.currentTimeMillis())
            gpsFreshnessHandler.postDelayed(this, 1_000L)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            refreshState()
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val nowWallMs = System.currentTimeMillis()
            val fixAtMs = GpsFreshnessPolicy.toWallClockTimestampMs(
                elapsedRealtimeNanos = location.elapsedRealtimeNanos,
                locationTimeMs = location.time,
                nowWallClockMs = nowWallMs,
                nowElapsedRealtimeMs = SystemClock.elapsedRealtime(),
                maxAgeMs = GpsFreshnessPolicy.LOCATION_MAX_AGE_MS
            ) ?: run {
                expireGpsSignals(nowWallMs)
                return
            }

            val previous = _state.value
            fun mayReplace(previousFixAtMs: Long, maxAgeMs: Long): Boolean =
                previousFixAtMs <= 0L ||
                    fixAtMs >= previousFixAtMs ||
                    !GpsFreshnessPolicy.isFresh(previousFixAtMs, nowWallMs, maxAgeMs)

            val dynamicSignalsFresh = GpsFreshnessPolicy.isFresh(fixAtMs, nowWallMs)
            val acceptSpeed = dynamicSignalsFresh && mayReplace(previous.gpsSpeedUpdatedAtMs, GpsFreshnessPolicy.MAX_AGE_MS)
            val acceptBearing = dynamicSignalsFresh && mayReplace(previous.gpsBearingUpdatedAtMs, GpsFreshnessPolicy.MAX_AGE_MS)
            val acceptLocation = mayReplace(previous.gpsLocationUpdatedAtMs, GpsFreshnessPolicy.LOCATION_MAX_AGE_MS)

            val hasCoordinates = location.latitude.isFinite() &&
                location.longitude.isFinite() &&
                location.latitude in -90.0..90.0 &&
                location.longitude in -180.0..180.0
            val kmh = if (location.hasSpeed() && location.speed.isFinite() && location.speed >= 0f) {
                (location.speed * 3.6f).roundToInt().coerceAtLeast(0)
            } else null
            val bearing = if (location.hasBearing() && location.bearing.isFinite() &&
                location.bearing >= 0f && location.bearing < 360f
            ) location.bearing else null
            val accuracyM = if (location.hasAccuracy() && location.accuracy.isFinite() && location.accuracy >= 0f) {
                location.accuracy
            } else null

            _state.value = previous.copy(
                gpsHasFix = if (acceptLocation) hasCoordinates else previous.gpsHasFix,
                gpsSpeedKmh = when {
                    !dynamicSignalsFresh -> previous.gpsSpeedKmh
                    !acceptSpeed -> previous.gpsSpeedKmh
                    else -> kmh
                },
                gpsSpeedUpdatedAtMs = when {
                    !dynamicSignalsFresh || !acceptSpeed -> previous.gpsSpeedUpdatedAtMs
                    kmh != null -> fixAtMs
                    else -> 0L
                },
                gpsBearingDeg = when {
                    !dynamicSignalsFresh || !acceptBearing -> previous.gpsBearingDeg
                    else -> bearing
                },
                gpsBearingUpdatedAtMs = when {
                    !dynamicSignalsFresh || !acceptBearing -> previous.gpsBearingUpdatedAtMs
                    bearing != null -> fixAtMs
                    else -> 0L
                },
                gpsLatitude = when {
                    !acceptLocation -> previous.gpsLatitude
                    hasCoordinates -> location.latitude
                    else -> null
                },
                gpsLongitude = when {
                    !acceptLocation -> previous.gpsLongitude
                    hasCoordinates -> location.longitude
                    else -> null
                },
                gpsAccuracyM = when {
                    !acceptLocation -> previous.gpsAccuracyM
                    hasCoordinates -> accuracyM
                    else -> null
                },
                gpsLocationUpdatedAtMs = when {
                    !acceptLocation -> previous.gpsLocationUpdatedAtMs
                    hasCoordinates -> fixAtMs
                    else -> 0L
                }
            )
        }

        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
            if (status != LocationProvider.AVAILABLE) clearGpsSignals()
        }

        override fun onProviderEnabled(provider: String) = refreshState()

        override fun onProviderDisabled(provider: String) {
            clearGpsSignals()
            refreshState()
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        val filter = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        try {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        } catch (_: Throwable) {
        }

        refreshGpsTracking()
        try {
            val cr = context.contentResolver
            Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS)?.let {
                cr.registerContentObserver(it, false, brightnessObserver)
            }
            Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE)?.let {
                cr.registerContentObserver(it, false, brightnessObserver)
            }
        } catch (_: Throwable) {
        }
        refreshState()
        if (!gpsFreshnessMonitorStarted) {
            gpsFreshnessMonitorStarted = true
            gpsFreshnessHandler.postDelayed(gpsFreshnessRunnable, 1_000L)
        }
    }

    fun stop() {
        gpsFreshnessHandler.removeCallbacks(gpsFreshnessRunnable)
        gpsFreshnessMonitorStarted = false
        clearGpsSignals()
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Throwable) {
        }
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (_: Throwable) {
        }
        try {
            context.contentResolver.unregisterContentObserver(brightnessObserver)
        } catch (_: Throwable) {
        }
    }

    /**
     * Re-register after the user grants or changes location permission.
     * A zero distance threshold keeps the stationary position fresh without using network data.
     */
    @SuppressLint("MissingPermission")
    fun refreshGpsTracking() {
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (_: Throwable) {
        }
        val hasFineLoc = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (hasFineLoc) {
            try {
                locationManager?.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    2_000L,
                    0f,
                    locationListener
                )
            } catch (_: Throwable) {
            }
        } else {
            clearGpsSignals()
        }
        refreshState()
    }

    @SuppressLint("MissingPermission")
    fun refreshState() {
        val wifiEnabled = wifiManager?.isWifiEnabled ?: false
        val wifiInfo = try {
            @Suppress("DEPRECATION")
            wifiManager?.connectionInfo
        } catch (_: Throwable) {
            null
        }
        val wifiConnected = wifiEnabled && wifiInfo != null && wifiInfo.networkId != -1
        val ssid = wifiInfo?.ssid?.trim('"')
            ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
            ?: ""
        val rssi = wifiInfo?.rssi ?: -100
        val wifiLevel = WifiManager.calculateSignalLevel(rssi, 5).coerceIn(0, 4)

        val btAdapter = try {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()
        } catch (_: Throwable) {
            null
        }
        val btAdapterEnabled = try {
            btAdapter?.isEnabled == true
        } catch (_: Throwable) {
            false
        }
        val btSysConnected = try {
            Settings.System.getString(context.contentResolver, "bt_connected").equals("true", true)
        } catch (_: Throwable) {
            false
        }
        val btProfileConnected = try {
            btAdapter != null && btAdapterEnabled && (
                btAdapter.getProfileConnectionState(android.bluetooth.BluetoothProfile.A2DP) ==
                    BluetoothAdapter.STATE_CONNECTED ||
                    btAdapter.getProfileConnectionState(android.bluetooth.BluetoothProfile.HEADSET) ==
                    BluetoothAdapter.STATE_CONNECTED
                )
        } catch (_: Throwable) {
            false
        }
        val btName = try {
            Settings.System.getString(context.contentResolver, "bt_name")
                ?.takeIf { it.isNotBlank() }
                ?: Settings.System.getString(context.contentResolver, "bt_device_name")
                    ?.takeIf { it.isNotBlank() }
                ?: ""
        } catch (_: Throwable) {
            ""
        }

        val gpsEnabled = try {
            locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
        } catch (_: Throwable) {
            false
        }

        val netOk = isNetworkAvailable()
        val usbPaths = listOf("/storage/udisk1", "/storage/udisk2").filter {
            try {
                val f = File(it)
                f.exists() && f.canRead() && (f.listFiles()?.isNotEmpty() == true)
            } catch (_: Throwable) {
                false
            }
        }

        _state.value = _state.value.copy(
            bluetoothEnabled = btAdapterEnabled || btSysConnected,
            bluetoothConnected = btSysConnected || btProfileConnected,
            bluetoothDeviceName = btName,
            wifiEnabled = wifiEnabled,
            wifiConnected = wifiConnected,
            wifiSsid = ssid,
            wifiLevel = wifiLevel,
            gpsEnabled = gpsEnabled,
            networkAvailable = netOk,
            usbMounted = usbPaths.isNotEmpty(),
            usbPaths = usbPaths
        )
        if (!gpsEnabled) clearGpsSignals() else expireGpsSignals(System.currentTimeMillis())
    }

    private fun expireGpsSignals(nowMs: Long) {
        val current = _state.value
        val speedFresh = GpsFreshnessPolicy.isFresh(current.gpsSpeedUpdatedAtMs, nowMs)
        val bearingFresh = GpsFreshnessPolicy.isFresh(current.gpsBearingUpdatedAtMs, nowMs)
        val locationFresh = GpsFreshnessPolicy.isFresh(current.gpsLocationUpdatedAtMs, nowMs, GpsFreshnessPolicy.LOCATION_MAX_AGE_MS)
        if (current.gpsHasFix != locationFresh ||
            (!speedFresh && (current.gpsSpeedKmh != null || current.gpsSpeedUpdatedAtMs != 0L)) ||
            (!bearingFresh && (current.gpsBearingDeg != null || current.gpsBearingUpdatedAtMs != 0L)) ||
            (!locationFresh && (current.gpsLatitude != null || current.gpsLongitude != null ||
                current.gpsAccuracyM != null || current.gpsLocationUpdatedAtMs != 0L))
        ) {
            _state.value = current.copy(
                gpsHasFix = locationFresh,
                gpsSpeedKmh = if (speedFresh) current.gpsSpeedKmh else null,
                gpsSpeedUpdatedAtMs = if (speedFresh) current.gpsSpeedUpdatedAtMs else 0L,
                gpsBearingDeg = if (bearingFresh) current.gpsBearingDeg else null,
                gpsBearingUpdatedAtMs = if (bearingFresh) current.gpsBearingUpdatedAtMs else 0L,
                gpsLatitude = if (locationFresh) current.gpsLatitude else null,
                gpsLongitude = if (locationFresh) current.gpsLongitude else null,
                gpsAccuracyM = if (locationFresh) current.gpsAccuracyM else null,
                gpsLocationUpdatedAtMs = if (locationFresh) current.gpsLocationUpdatedAtMs else 0L
            )
        }
    }

    private fun clearGpsSignals() {
        val current = _state.value
        if (current.gpsHasFix || current.gpsSpeedKmh != null || current.gpsBearingDeg != null ||
            current.gpsLatitude != null || current.gpsLongitude != null || current.gpsAccuracyM != null ||
            current.gpsSpeedUpdatedAtMs != 0L || current.gpsBearingUpdatedAtMs != 0L ||
            current.gpsLocationUpdatedAtMs != 0L
        ) {
            _state.value = current.copy(
                gpsHasFix = false,
                gpsSpeedKmh = null,
                gpsSpeedUpdatedAtMs = 0L,
                gpsBearingDeg = null,
                gpsBearingUpdatedAtMs = 0L,
                gpsLatitude = null,
                gpsLongitude = null,
                gpsAccuracyM = null,
                gpsLocationUpdatedAtMs = 0L
            )
        }
    }

    fun openWifiSettings(): Boolean {
        return appCatalogRepository.launchPackageOrAction(action = Settings.ACTION_WIFI_SETTINGS) ||
            appCatalogRepository.launchPackageOrAction(action = Settings.ACTION_SETTINGS)
    }

    fun openBluetoothSettings(): Boolean {
        return appCatalogRepository.launchPackageOrAction(action = Settings.ACTION_BLUETOOTH_SETTINGS) ||
            appCatalogRepository.launchPackageOrAction(action = Settings.ACTION_SETTINGS)
    }

    fun toggleWifiOrOpenSettings(): Boolean {
        val wm = wifiManager
        if (wm != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                @Suppress("DEPRECATION")
                val toggled = wm.setWifiEnabled(!wm.isWifiEnabled)
                if (toggled) {
                    refreshState()
                    return true
                }
            } catch (_: Throwable) {
            }
        }
        return openWifiSettings()
    }

    fun toggleBluetoothOrOpenSettings(): Boolean {
        val adapter = try {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()
        } catch (_: Throwable) {
            null
        }
        val canToggleBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADMIN) ==
                PackageManager.PERMISSION_GRANTED
        }
        if (adapter != null && canToggleBt) {
            try {
                @Suppress("DEPRECATION")
                val ok = if (adapter.isEnabled) adapter.disable() else adapter.enable()
                if (ok) {
                    refreshState()
                    return true
                }
            } catch (_: SecurityException) {
            } catch (_: Throwable) {
            }
        }
        return openBluetoothSettings()
    }

    fun openLocationSettings(): Boolean {
        return appCatalogRepository.launchPackageOrAction(action = Settings.ACTION_LOCATION_SOURCE_SETTINGS)
    }

    fun readScreenBrightness(): Int {
        return try {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 190)
        } catch (_: Throwable) {
            190
        }
    }

    fun canWriteSystemSettings(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.System.canWrite(context)
        } else true
    }

    fun openWriteSettingsPermission(): Boolean {
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            onExternalLaunch?.invoke()
            context.startActivity(intent)
            true
        } catch (t: Throwable) {
            diagnostics?.log("ConnectivityRepository", "WARN", "Unable to open Write Settings UI: ${t.message}")
            false
        }
    }

    fun canDrawOverlays(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else true
    }

    fun openOverlayPermission(): Boolean {
        return try {
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            onExternalLaunch?.invoke()
            context.startActivity(intent)
            true
        } catch (t: Throwable) {
            diagnostics?.log("ConnectivityRepository", "WARN", "Unable to open Overlay permission UI: ${t.message}")
            false
        }
    }

    fun setBrightnessLockTarget(enabled: Boolean, targetBrightness: Int?) {
        brightnessLockEnabled = enabled
        if (enabled && targetBrightness != null && targetBrightness in 20..255) {
            lockedTargetBrightness = targetBrightness
        } else if (!enabled) {
            lockedTargetBrightness = null
        }
    }

    private fun onSystemBrightnessChanged() {
        val current = readScreenBrightness()
        if (brightnessLockEnabled) {
            val target = lockedTargetBrightness
            val withinSelfWriteWindow = (SystemClock.elapsedRealtime() - lastSelfBrightnessWriteMs) < 300L
            if (!withinSelfWriteWindow && target != null && target in 20..255 && canWriteSystemSettings()) {
                val mode = runCatching {
                    Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
                }.getOrNull()
                if (current != target || mode != Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) {
                    diagnostics?.log("ConnectivityRepository", "INFO", "Re-enforcing locked brightness=$target (external=$current, mode=$mode)")
                    setScreenBrightness(target, lockManualMode = true)
                    return
                }
            }
        }
        _screenBrightness.value = current
    }

    fun applyBrightnessLock(preventAutoDim: Boolean, targetBrightness: Int? = lockedTargetBrightness): Boolean {
        setBrightnessLockTarget(preventAutoDim, targetBrightness)
        if (!canWriteSystemSettings()) return false
        return try {
            if (preventAutoDim) {
                lastSelfBrightnessWriteMs = SystemClock.elapsedRealtime()
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                val target = (targetBrightness ?: lockedTargetBrightness)?.takeIf { it in 20..255 }
                if (target != null) {
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, target)
                    _screenBrightness.value = target
                }
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun enforceBrightnessLockIfNeeded(): Boolean {
        if (!brightnessLockEnabled) return false
        val target = lockedTargetBrightness?.takeIf { it in 20..255 } ?: return false
        if (!canWriteSystemSettings()) return false
        val current = readScreenBrightness()
        val mode = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE)
        }.getOrNull()
        if (current != target || mode != Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) {
            return setScreenBrightness(target, lockManualMode = true)
        }
        return true
    }

    fun setScreenBrightness(value: Int, lockManualMode: Boolean = true): Boolean {
        val clamped = value.coerceIn(20, 255)
        if (lockManualMode) {
            lockedTargetBrightness = clamped
        }
        if (!canWriteSystemSettings()) {
            diagnostics?.log("ConnectivityRepository", "WARN", "WRITE_SETTINGS permission not granted for brightness")
            return false
        }
        return try {
            lastSelfBrightnessWriteMs = SystemClock.elapsedRealtime()
            if (lockManualMode) {
                val modeWritten = Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                if (!modeWritten) return false
            }
            val brightnessWritten = Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                clamped
            )
            if (!brightnessWritten) return false
            _screenBrightness.value = clamped
            true
        } catch (t: Throwable) {
            diagnostics?.log("ConnectivityRepository", "WARN", "Brightness write failed: ${t.message}")
            false
        }
    }

    fun triggerZhongHongBeep() {
        try {
            context.sendBroadcast(Intent("com.zhonghong.android.key").putExtra("data", 4608))
        } catch (_: Throwable) {
        }
    }

    fun triggerCloseScreen() {
        try {
            context.sendBroadcast(Intent("com.zhonghong.logic.close_screen"))
        } catch (_: Throwable) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } else {
            @Suppress("DEPRECATION")
            cm.activeNetworkInfo?.isConnected == true
        }
    }
}
