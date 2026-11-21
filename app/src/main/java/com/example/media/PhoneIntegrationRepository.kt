package com.example.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.example.model.AdapterHealth
import com.example.model.CapabilityConfidence
import com.example.vehicle.DiagnosticCenter
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

data class DiscoveredContact(
    val name: String,
    val number: String,
    val source: String
)

data class DiscoveredCallLogEntry(
    val name: String,
    val number: String,
    val type: Int,
    val dateMs: Long,
    val source: String
)

data class PhoneProbeSummary(
    val contactsSource: String = "None",
    val callLogSource: String = "None",
    val contacts: List<DiscoveredContact> = emptyList(),
    val callLogs: List<DiscoveredCallLogEntry> = emptyList(),
    val callControlRoute: String = "Factory Dialer Fallback"
)

/**
 * Probes manufacturer Bluetooth/phone providers and standard Android ContactsContract/CallLog
 * safely without fabricating contacts or call history when providers return empty/null.
 */
class PhoneIntegrationRepository(
    private val context: Context,
    private val bluetoothRepository: BluetoothRepository,
    private val diagnostics: DiagnosticCenter,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val _probeSummary = MutableStateFlow(PhoneProbeSummary())
    val probeSummary: StateFlow<PhoneProbeSummary> = _probeSummary.asStateFlow()

    suspend fun probeProviders() = withContext(ioDispatcher) {
        val (contactSrc, contacts) = discoverContacts()
        val (logSrc, logs) = discoverCallLog()

        _probeSummary.value = PhoneProbeSummary(
            contactsSource = contactSrc,
            callLogSource = logSrc,
            contacts = contacts,
            callLogs = logs,
            callControlRoute = "Factory Dialer (android.bluetooth_btdial) + Experimental Headset Hook"
        )

        diagnostics.updateAdapter(
            id = "phone_providers",
            name = "Contacts & Call History Chain",
            activeRoute = "$contactSrc / $logSrc",
            confidence = if (contacts.isNotEmpty() || logs.isNotEmpty()) {
                CapabilityConfidence.SOURCE_SUPPORTED
            } else {
                CapabilityConfidence.UNAVAILABLE
            },
            health = if (contacts.isNotEmpty() || logs.isNotEmpty()) AdapterHealth.ACTIVE else AdapterHealth.UNAVAILABLE,
            details = "contacts=${contacts.size}, logs=${logs.size}"
        )
    }

    /**
     * Experimental call-control adapter (disabled by default; falls back to factory dialer).
     */
    fun tryExperimentalAnswerOrEndCall(enabledByOwner: Boolean): Boolean {
        if (!enabledByOwner) return false
        return bluetoothRepository.dispatchMediaKey(KeyEvent.KEYCODE_HEADSETHOOK)
    }

    private fun discoverContacts(): Pair<String, List<DiscoveredContact>> {
        // 1. ZhongHong Bluetooth provider
        val btProviderContacts = querySimpleProvider(
            "content://com.zhonghong.bluetooth.provider.btinfo/btcontacts",
            "ZhongHong BT Provider"
        )
        if (btProviderContacts.isNotEmpty()) return "ZhongHong BT Provider" to btProviderContacts

        // 2. Manufacturer phone_data provider
        val carPhoneContacts = querySimpleProvider(
            "content://com.car.phone_data/contacts",
            "Manufacturer Phone Provider"
        )
        if (carPhoneContacts.isNotEmpty()) return "Manufacturer Phone Provider" to carPhoneContacts

        // 3. Standard Android ContactsContract
        val hasPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            val std = queryAndroidContacts()
            if (std.isNotEmpty()) return "Android ContactsContract" to std
        }

        return "Unavailable (Empty/No Permission)" to emptyList()
    }

    private fun isProviderAvailable(authority: String): Boolean {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveContentProvider(authority, PackageManager.ComponentInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveContentProvider(authority, 0)
            }
            info != null
        } catch (_: Throwable) {
            false
        }
    }

    private fun discoverCallLog(): Pair<String, List<DiscoveredCallLogEntry>> {
        if (isProviderAvailable("com.car.phone_data")) {
            try {
                val uri = Uri.parse("content://com.car.phone_data/call_log")
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val list = mutableListOf<DiscoveredCallLogEntry>()
                val idxName = c.getColumnIndex("name")
                val idxNum = c.getColumnIndex("number")
                while (c.moveToNext() && list.size < 50) {
                    val num = if (idxNum >= 0) c.getString(idxNum) ?: "" else ""
                    val name = if (idxName >= 0) c.getString(idxName) ?: "" else ""
                    if (num.isNotBlank() || name.isNotBlank()) {
                        list.add(DiscoveredCallLogEntry(name, num, 0, 0L, "Manufacturer Phone Provider"))
                    }
                }
                if (list.isNotEmpty()) return "Manufacturer Phone Provider" to list
            }
            } catch (_: Throwable) {
            }
        }

        val hasPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            try {
                val list = mutableListOf<DiscoveredCallLogEntry>()
                context.contentResolver.query(
                    CallLog.Calls.CONTENT_URI,
                    arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
                    null,
                    null,
                    "${CallLog.Calls.DATE} DESC"
                )?.use { c ->
                    while (c.moveToNext() && list.size < 50) {
                        list.add(
                            DiscoveredCallLogEntry(
                                name = c.getString(0) ?: "",
                                number = c.getString(1) ?: "",
                                type = c.getInt(2),
                                dateMs = c.getLong(3),
                                source = "Android CallLog"
                            )
                        )
                    }
                }
                if (list.isNotEmpty()) return "Android CallLog" to list
            } catch (_: Throwable) {
            }
        }

        return "Unavailable (Empty/No Permission)" to emptyList()
    }

    private fun querySimpleProvider(uriStr: String, sourceLabel: String): List<DiscoveredContact> {
        val uri = Uri.parse(uriStr)
        val authority = uri.authority ?: return emptyList()
        if (!isProviderAvailable(authority)) return emptyList()
        return try {
            val list = mutableListOf<DiscoveredContact>()
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idxName = c.getColumnIndex("name").takeIf { it >= 0 } ?: c.getColumnIndex("display_name")
                val idxNum = c.getColumnIndex("number").takeIf { it >= 0 } ?: c.getColumnIndex("phone")
                while (c.moveToNext() && list.size < 100) {
                    val name = if (idxName >= 0) c.getString(idxName) ?: "" else ""
                    val num = if (idxNum >= 0) c.getString(idxNum) ?: "" else ""
                    if (name.isNotBlank() || num.isNotBlank()) {
                        list.add(DiscoveredContact(name, num, sourceLabel))
                    }
                }
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun queryAndroidContacts(): List<DiscoveredContact> {
        return try {
            val list = mutableListOf<DiscoveredContact>()
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
            )?.use { c ->
                while (c.moveToNext() && list.size < 100) {
                    val name = c.getString(0) ?: ""
                    val num = c.getString(1) ?: ""
                    if (num.isNotBlank()) {
                        list.add(DiscoveredContact(name, num, "Android ContactsContract"))
                    }
                }
            }
            list
        } catch (_: Throwable) {
            emptyList()
        }
    }
}
