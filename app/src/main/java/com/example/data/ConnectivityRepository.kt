package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.model.ConnectivityState
import com.example.vehicle.DiagnosticCenter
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
    private val diagnostics: DiagnosticCenter? = null
) {
    private val _state = MutableStateFlow(ConnectivityState())
    val state: StateFlow<ConnectivityState> = _state.asStateFlow()

    private val wifiManager: WifiManager? by lazy {
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    }

    private val locationManager: LocationManager? by lazy {
        context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            refreshState()
        }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val kmh = if (location.hasSpeed()) (location.speed * 3.6f).toInt() else null
            val bearing = if (location.hasBearing()) location.bearing else null
            _state.value = _state.value.copy(
                gpsHasFix = true,
                gpsSpeedKmh = kmh,
                gpsBearingDeg = bearing,
                gpsLatitude = location.latitude,
                gpsLongitude = location.longitude
            )
        }

        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) = refreshState()
        override fun onProviderDisabled(provider: String) = refreshState()
    }

    @SuppressLint("MissingPermission")
    fun start() {
        val filter = IntentFilter().apply {
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        try {
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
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
                    2f,
                    locationListener
                )
            } catch (_: Throwable) {
            }
        }
        refreshState()
    }

    fun stop() {
        try {
            context.unregisterReceiver(receiver)
        } catch (_: Throwable) {
        }
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (_: Throwable) {
        }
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
        val wifiConnected = wifiInfo != null && wifiInfo.networkId != -1
        val ssid = wifiInfo?.ssid?.trim('"')?.takeIf { it != "<unknown ssid>" } ?: ""
        val rssi = wifiInfo?.rssi ?: -100
        val wifiLevel = WifiManager.calculateSignalLevel(rssi, 5).coerceIn(0, 4)

        val btSys = try {
            Settings.System.getString(context.contentResolver, "bt_connected").equals("true", true)
        } catch (_: Throwable) {
            false
        }
        val btPublic = try {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()?.isEnabled == true
        } catch (_: Throwable) {
            false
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
            bluetoothConnected = btSys || btPublic,
            wifiEnabled = wifiEnabled,
            wifiConnected = wifiConnected,
            wifiSsid = ssid,
            wifiLevel = wifiLevel,
            gpsEnabled = gpsEnabled,
            networkAvailable = netOk,
            usbMounted = usbPaths.isNotEmpty(),
            usbPaths = usbPaths
        )
    }

    fun toggleWifiOrOpenSettings() {
        val wm = wifiManager
        if (wm != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            try {
                @Suppress("DEPRECATION")
                val toggled = wm.setWifiEnabled(!wm.isWifiEnabled)
                if (toggled) {
                    refreshState()
                    return
                }
            } catch (_: Throwable) {
            }
        }
        appCatalogRepository.launchPackageOrAction(action = Settings.ACTION_WIFI_SETTINGS)
    }

    fun toggleBluetoothOrOpenSettings() {
        val adapter = try {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()
        } catch (_: Throwable) {
            null
        }
        if (adapter != null) {
            try {
                @Suppress("DEPRECATION")
                if (adapter.isEnabled) adapter.disable() else adapter.enable()
                refreshState()
                return
            } catch (_: Throwable) {
            }
        }
        if (!appCatalogRepository.openFactoryBtSettings()) {
            appCatalogRepository.launchPackageOrAction(action = Settings.ACTION_BLUETOOTH_SETTINGS)
        }
    }

    fun openLocationSettings() {
        appCatalogRepository.launchPackageOrAction(action = Settings.ACTION_LOCATION_SOURCE_SETTINGS)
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
            context.startActivity(intent)
            true
        } catch (t: Throwable) {
            diagnostics?.log("ConnectivityRepository", "WARN", "Unable to open Overlay permission UI: ${t.message}")
            false
        }
    }

    fun setScreenBrightness(value: Int): Boolean {
        if (!canWriteSystemSettings()) {
            diagnostics?.log("ConnectivityRepository", "WARN", "WRITE_SETTINGS permission not granted for brightness")
            return false
        }
        val clamped = value.coerceIn(20, 230)
        return try {
            Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, clamped)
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
