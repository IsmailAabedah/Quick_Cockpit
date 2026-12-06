package com.example.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.hardware.usb.UsbManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

enum class ObdStatusCode {
    ADAPTER_REQUIRED,
    NO_BT_USB_FOUND,
    ENDPOINTS_DISCOVERED,
    WIFI_CONNECTED,
    WIFI_UNAVAILABLE,
    BT_UNAVAILABLE,
    BT_CONNECTED,
    BT_FAILED,
    DISCONNECTED
}

data class ObdDiagnosticState(
    val statusCode: ObdStatusCode = ObdStatusCode.ADAPTER_REQUIRED,
    val statusDetail: String = "",
    val discoveredAdapters: List<String> = emptyList(),
    val isConnected: Boolean = false,
    val transportType: String = "",
    val dtcCodes: List<String> = emptyList(),
    val rpm: Int? = null,
    val coolantTempC: Int? = null,
    val batteryVolts: String? = null
)

/**
 * Optional, read-only ELM327 OBD-II discovery module (Bluetooth SPP / Wi-Fi TCP 192.168.0.10:35000 / USB).
 * Never assumes factory GOC Bluetooth provides SPP and never executes code clearing or actuator writes.
 */
class ObdRepository(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val _state = MutableStateFlow(ObdDiagnosticState())
    val state: StateFlow<ObdDiagnosticState> = _state.asStateFlow()

    private var btSocket: BluetoothSocket? = null
    private var wifiSocket: Socket? = null

    @SuppressLint("MissingPermission")
    suspend fun discoverAdapters() = withContext(ioDispatcher) {
        val found = mutableListOf<String>()
        try {
            @Suppress("DEPRECATION")
            val bt = BluetoothAdapter.getDefaultAdapter()
            if (bt != null && bt.isEnabled) {
                bt.bondedDevices?.forEach { dev ->
                    found.add("BT: ${dev.name ?: dev.address} (${dev.address})")
                }
            }
        } catch (_: Throwable) {
        }
        try {
            val usbMgr = context.getSystemService(Context.USB_SERVICE) as? UsbManager
            usbMgr?.deviceList?.values?.forEach { dev ->
                found.add("USB: ${dev.productName ?: "Serial"} (VID=${dev.vendorId}, PID=${dev.productId})")
            }
        } catch (_: Throwable) {
        }
        found.add("Wi-Fi ELM327: 192.168.0.10:35000")

        _state.value = _state.value.copy(
            discoveredAdapters = found,
            statusCode = if (found.size <= 1) ObdStatusCode.NO_BT_USB_FOUND else ObdStatusCode.ENDPOINTS_DISCOVERED,
            statusDetail = found.size.toString()
        )
    }

    suspend fun connectWifiElm327(host: String = "192.168.0.10", port: Int = 35000) = withContext(ioDispatcher) {
        disconnect()
        try {
            val s = Socket()
            s.connect(InetSocketAddress(host, port), 2_500)
            s.soTimeout = 2_500
            wifiSocket = s
            val out = s.getOutputStream()
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            out.write("ATZ\r".toByteArray())
            out.flush()
            val resp = reader.readLine() ?: "ELM327"
            _state.value = _state.value.copy(
                isConnected = true,
                transportType = "Wi-Fi $host:$port",
                statusCode = ObdStatusCode.WIFI_CONNECTED,
                statusDetail = resp
            )
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                isConnected = false,
                statusCode = ObdStatusCode.WIFI_UNAVAILABLE,
                statusDetail = t.message ?: ""
            )
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun connectBluetoothElm327(address: String) = withContext(ioDispatcher) {
        disconnect()
        try {
            @Suppress("DEPRECATION")
            val bt = BluetoothAdapter.getDefaultAdapter() ?: run {
                _state.value = _state.value.copy(statusCode = ObdStatusCode.BT_UNAVAILABLE, statusDetail = "")
                return@withContext
            }
            val device: BluetoothDevice = bt.getRemoteDevice(address)
            val sock = device.createRfcommSocketToServiceRecord(SPP_UUID)
            sock.connect()
            btSocket = sock
            _state.value = _state.value.copy(
                isConnected = true,
                transportType = "Bluetooth SPP ($address)",
                statusCode = ObdStatusCode.BT_CONNECTED,
                statusDetail = address
            )
        } catch (t: Throwable) {
            _state.value = _state.value.copy(
                isConnected = false,
                statusCode = ObdStatusCode.BT_FAILED,
                statusDetail = t.message ?: ""
            )
        }
    }

    fun disconnect() {
        try { btSocket?.close() } catch (_: Throwable) {}
        try { wifiSocket?.close() } catch (_: Throwable) {}
        btSocket = null
        wifiSocket = null
        _state.value = _state.value.copy(
            isConnected = false,
            transportType = "",
            statusCode = ObdStatusCode.DISCONNECTED
        )
    }
}
