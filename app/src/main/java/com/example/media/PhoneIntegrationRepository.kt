package com.example.media

import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.example.model.BluetoothConnectionStatus
import com.example.vehicle.SystemStateRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

enum class PhoneDataStatus {
    DISCONNECTED,
    LOADING,
    AVAILABLE,
    EMPTY,
    UNAVAILABLE,
    ERROR
}

data class DiscoveredContact(
    val id: String,
    val name: String,
    val numbers: List<String>
)

data class DiscoveredCallLogEntry(
    val id: String,
    val name: String,
    val number: String,
    val type: Int
)

data class PhoneFavorite(
    val id: Long,
    val name: String,
    val number: String
)

data class PhoneProbeSummary(
    val phoneConnected: Boolean = false,
    val connectionStatus: BluetoothConnectionStatus = BluetoothConnectionStatus.UNKNOWN,
    val phoneAddressAvailable: Boolean = false,
    val batteryLevel: Int? = null,
    val signalLevel: Int? = null,
    val contactsStatus: PhoneDataStatus = PhoneDataStatus.UNAVAILABLE,
    val callLogStatus: PhoneDataStatus = PhoneDataStatus.UNAVAILABLE,
    val contacts: List<DiscoveredContact> = emptyList(),
    val callLogs: List<DiscoveredCallLogEntry> = emptyList()
)

/**
 * Reads the phone-provider mirror exposed by the head unit.
 *
 * Only the currently connected handset is queried. Its Bluetooth address is kept in this
 * repository's private in-memory state and is never exposed through StateFlow or diagnostics.
 * Provider access is read-only; all returned names and numbers remain in RAM.
 */
class PhoneIntegrationRepository(
    private val context: Context,
    private val systemStateRepository: SystemStateRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    companion object {
        private const val AUTHORITY = "com.car.phone_data"
        private const val CONTACTS_URI = "content://com.car.phone_data/force_contactes"
        private const val CALL_LOG_URI = "content://com.car.phone_data/call_log"
        private val OBSERVED_KEYS = listOf(
            "key_battery_state",
            "key_signal_state",
            "remote_phone_info",
            "bt_connected"
        )
    }

    private data class DeviceSnapshot(
        val connectionStatus: BluetoothConnectionStatus,
        val address: String?,
        val battery: Int?,
        val signal: Int?
    )

    private data class QueryResult<T>(
        val status: PhoneDataStatus,
        val rows: List<T>
    )

    private val _probeSummary = MutableStateFlow(PhoneProbeSummary())
    val probeSummary: StateFlow<PhoneProbeSummary> = _probeSummary.asStateFlow()

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val refreshMutex = Mutex()
    private val observerHandler = Handler(Looper.getMainLooper())
    private var settingsObserversRegistered = false
    private var providerObserversRegistered = false
    private var connectionStateJob: kotlinx.coroutines.Job? = null
    private var lastQueriedAddress: String? = null

    private val settingsObserver = object : ContentObserver(observerHandler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            val changedKey = uri?.lastPathSegment
            val identityOrConnectionChanged = changedKey == "remote_phone_info" || changedKey == "bt_connected"
            scheduleRefresh(forceQuery = identityOrConnectionChanged)
        }
    }

    private val providerObserver = object : ContentObserver(observerHandler) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            // Some provider revisions notify observers after PBAP/contact or call-log updates.
            // Always re-query through the current phone address; never write to the provider.
            scheduleRefresh(forceQuery = true)
        }
    }

    fun start() {
        if (!settingsObserversRegistered) {
            OBSERVED_KEYS.forEach { key ->
                runCatching {
                    context.contentResolver.registerContentObserver(
                        Settings.System.getUriFor(key),
                        false,
                        settingsObserver
                    )
                }
            }
            settingsObserversRegistered = true
        }
        if (!providerObserversRegistered) {
            listOf(CONTACTS_URI, CALL_LOG_URI).forEach { providerUri ->
                runCatching {
                    context.contentResolver.registerContentObserver(
                        Uri.parse(providerUri),
                        true,
                        providerObserver
                    )
                }
            }
            providerObserversRegistered = true
        }
        connectionStateJob?.cancel()
        connectionStateJob = repositoryScope.launch {
            systemStateRepository.state
                .map { it.btConnectionStatus }
                .distinctUntilChanged()
                .collect { status ->
                    scheduleRefresh(forceQuery = status == BluetoothConnectionStatus.CONNECTED)
                }
        }
        scheduleRefresh(forceQuery = true)
    }

    fun stop() {
        connectionStateJob?.cancel()
        connectionStateJob = null
        if (settingsObserversRegistered) {
            runCatching { context.contentResolver.unregisterContentObserver(settingsObserver) }
            settingsObserversRegistered = false
        }
        if (providerObserversRegistered) {
            runCatching { context.contentResolver.unregisterContentObserver(providerObserver) }
            providerObserversRegistered = false
        }
        lastQueriedAddress = null
        _probeSummary.value = PhoneProbeSummary()
        repositoryScope.cancel()
    }

    /** Called whenever the phone page becomes visible or the launcher returns from a factory app. */
    suspend fun probeProviders() {
        refreshMutex.withLock { refreshLocked(forceQuery = true) }
    }

    private fun scheduleRefresh(forceQuery: Boolean) {
        repositoryScope.launch {
            refreshMutex.withLock { refreshLocked(forceQuery) }
        }
    }

    private suspend fun refreshLocked(forceQuery: Boolean) {
        val snapshot = withContext(ioDispatcher) { readDeviceSnapshot() }
        if (snapshot.connectionStatus != BluetoothConnectionStatus.CONNECTED) {
            lastQueriedAddress = null
            val dataStatus = if (snapshot.connectionStatus == BluetoothConnectionStatus.DISCONNECTED) {
                PhoneDataStatus.DISCONNECTED
            } else {
                PhoneDataStatus.UNAVAILABLE
            }
            _probeSummary.value = PhoneProbeSummary(
                phoneConnected = false,
                connectionStatus = snapshot.connectionStatus,
                phoneAddressAvailable = false,
                batteryLevel = snapshot.battery,
                signalLevel = snapshot.signal,
                contactsStatus = dataStatus,
                callLogStatus = dataStatus
            )
            return
        }

        val address = snapshot.address
        if (address == null) {
            lastQueriedAddress = null
            _probeSummary.value = PhoneProbeSummary(
                phoneConnected = true,
                connectionStatus = BluetoothConnectionStatus.CONNECTED,
                phoneAddressAvailable = false,
                batteryLevel = snapshot.battery,
                signalLevel = snapshot.signal,
                contactsStatus = PhoneDataStatus.UNAVAILABLE,
                callLogStatus = PhoneDataStatus.UNAVAILABLE
            )
            return
        }

        val current = _probeSummary.value
        _probeSummary.value = current.copy(
            phoneConnected = true,
            connectionStatus = BluetoothConnectionStatus.CONNECTED,
            phoneAddressAvailable = true,
            batteryLevel = snapshot.battery,
            signalLevel = snapshot.signal
        )
        if (!forceQuery && lastQueriedAddress == address) return

        lastQueriedAddress = address
        _probeSummary.value = PhoneProbeSummary(
            phoneConnected = true,
            connectionStatus = BluetoothConnectionStatus.CONNECTED,
            phoneAddressAvailable = true,
            batteryLevel = snapshot.battery,
            signalLevel = snapshot.signal,
            contactsStatus = PhoneDataStatus.LOADING,
            callLogStatus = PhoneDataStatus.LOADING
        )

        val contactsAndLogs = withContext(ioDispatcher) {
            queryContacts(address) to queryCallLog(address)
        }

        // Never publish data loaded for a previous handset after a connection or address change.
        val verifiedSnapshot = withContext(ioDispatcher) { readDeviceSnapshot() }
        if (verifiedSnapshot.connectionStatus != BluetoothConnectionStatus.CONNECTED ||
            verifiedSnapshot.address != address
        ) {
            lastQueriedAddress = null
            val verifiedAddress = verifiedSnapshot.address
            if (verifiedSnapshot.connectionStatus == BluetoothConnectionStatus.CONNECTED &&
                verifiedAddress != null
            ) {
                _probeSummary.value = PhoneProbeSummary(
                    phoneConnected = true,
                    connectionStatus = BluetoothConnectionStatus.CONNECTED,
                    phoneAddressAvailable = true,
                    batteryLevel = verifiedSnapshot.battery,
                    signalLevel = verifiedSnapshot.signal
                )
                scheduleRefresh(forceQuery = true)
            } else {
                val dataStatus = if (verifiedSnapshot.connectionStatus == BluetoothConnectionStatus.DISCONNECTED) {
                    PhoneDataStatus.DISCONNECTED
                } else {
                    PhoneDataStatus.UNAVAILABLE
                }
                _probeSummary.value = PhoneProbeSummary(
                    phoneConnected = verifiedSnapshot.connectionStatus == BluetoothConnectionStatus.CONNECTED,
                    connectionStatus = verifiedSnapshot.connectionStatus,
                    phoneAddressAvailable = false,
                    batteryLevel = verifiedSnapshot.battery,
                    signalLevel = verifiedSnapshot.signal,
                    contactsStatus = dataStatus,
                    callLogStatus = dataStatus
                )
            }
            return
        }

        val (contacts, logs) = contactsAndLogs
        _probeSummary.value = PhoneProbeSummary(
            phoneConnected = true,
            connectionStatus = BluetoothConnectionStatus.CONNECTED,
            phoneAddressAvailable = true,
            batteryLevel = verifiedSnapshot.battery,
            signalLevel = verifiedSnapshot.signal,
            contactsStatus = contacts.status,
            callLogStatus = logs.status,
            contacts = contacts.rows,
            callLogs = logs.rows
        )
    }

    private fun readDeviceSnapshot(): DeviceSnapshot {
        fun setting(key: String): String? = runCatching {
            Settings.System.getString(context.contentResolver, key)
        }.getOrNull()

        val connectionStatus = systemStateRepository.state.value.btConnectionStatus
        val address = PhoneNumberPolicy.extractBluetoothAddress(setting("remote_phone_info"))
            .takeIf { connectionStatus == BluetoothConnectionStatus.CONNECTED }
        val battery = setting("key_battery_state")?.toIntOrNull()?.takeIf { it in 0..5 }
        val signal = setting("key_signal_state")?.toIntOrNull()?.takeIf { it in 0..5 }

        return DeviceSnapshot(
            connectionStatus = connectionStatus,
            address = address,
            battery = battery,
            signal = signal
        )
    }

    private fun isProviderAvailable(): Boolean {
        return try {
            val pm = context.packageManager
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveContentProvider(AUTHORITY, PackageManager.ComponentInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveContentProvider(AUTHORITY, 0)
            }
            resolved != null
        } catch (_: Throwable) {
            false
        }
    }

    private fun queryContacts(address: String): QueryResult<DiscoveredContact> {
        if (address.isBlank()) return QueryResult(PhoneDataStatus.DISCONNECTED, emptyList())
        if (!isProviderAvailable()) return QueryResult(PhoneDataStatus.UNAVAILABLE, emptyList())

        return try {
            val cursor = context.contentResolver.query(
                Uri.parse(CONTACTS_URI),
                null,
                "address=?",
                arrayOf(address),
                null
            ) ?: return QueryResult(PhoneDataStatus.ERROR, emptyList())

            cursor.use { c ->
                val nameIndex = c.getColumnIndex("name")
                val numberIndex = c.getColumnIndex("number")
                if (nameIndex < 0 || numberIndex < 0) {
                    return QueryResult(PhoneDataStatus.ERROR, emptyList())
                }

                val grouped = LinkedHashMap<String, LinkedHashSet<String>>()
                val displayNames = HashMap<String, String>()
                while (c.moveToNext()) {
                    val name = c.getString(nameIndex)?.trim().orEmpty()
                    val number = c.getString(numberIndex)?.trim().orEmpty()
                    if (number.isBlank() || PhoneNumberPolicy.isAllZeroNumber(number)) continue

                    // Blank-name records are kept distinct by their number; named entries
                    // sharing a name are merged, including contacts with multiple numbers.
                    val key = if (name.isBlank()) "\u0000$number" else name
                    grouped.getOrPut(key) { LinkedHashSet() }.add(number)
                    if (name.isNotBlank()) displayNames[key] = name
                }

                val collator = Collator.getInstance(Locale.getDefault())
                val rows = grouped.map { (key, numbers) ->
                    DiscoveredContact(
                        id = key,
                        name = displayNames[key].orEmpty(),
                        numbers = numbers.toList()
                    )
                }.sortedWith { left, right ->
                    val leftName = left.name.ifBlank { left.numbers.firstOrNull().orEmpty() }
                    val rightName = right.name.ifBlank { right.numbers.firstOrNull().orEmpty() }
                    collator.compare(leftName, rightName)
                }
                QueryResult(
                    if (rows.isEmpty()) PhoneDataStatus.EMPTY else PhoneDataStatus.AVAILABLE,
                    rows
                )
            }
        } catch (_: SecurityException) {
            QueryResult(PhoneDataStatus.ERROR, emptyList())
        } catch (_: Throwable) {
            QueryResult(PhoneDataStatus.ERROR, emptyList())
        }
    }

    private fun queryCallLog(address: String): QueryResult<DiscoveredCallLogEntry> {
        if (address.isBlank()) return QueryResult(PhoneDataStatus.DISCONNECTED, emptyList())
        if (!isProviderAvailable()) return QueryResult(PhoneDataStatus.UNAVAILABLE, emptyList())

        return try {
            val cursor = context.contentResolver.query(
                Uri.parse(CALL_LOG_URI),
                null,
                "address=?",
                arrayOf(address),
                null
            ) ?: return QueryResult(PhoneDataStatus.ERROR, emptyList())

            cursor.use { c ->
                val idIndex = c.getColumnIndex("_id")
                val nameIndex = c.getColumnIndex("name")
                val numberIndex = c.getColumnIndex("number")
                val typeIndex = c.getColumnIndex("type")
                if (numberIndex < 0 || typeIndex < 0) {
                    return QueryResult(PhoneDataStatus.ERROR, emptyList())
                }

                val rows = ArrayList<DiscoveredCallLogEntry>()
                while (c.moveToNext()) {
                    val number = c.getString(numberIndex)?.trim().orEmpty()
                    if (number.isBlank() || PhoneNumberPolicy.isAllZeroNumber(number)) continue
                    val type = c.getInt(typeIndex)
                    if (type !in setOf(5, 6, 7)) continue
                    val cursorId = if (idIndex >= 0) c.getString(idIndex).orEmpty() else ""
                    rows.add(
                        DiscoveredCallLogEntry(
                            id = cursorId.takeIf { it.isNotBlank() } ?: "call-${rows.size}",
                            name = if (nameIndex >= 0) c.getString(nameIndex)?.trim().orEmpty() else "",
                            number = number,
                            type = type
                        )
                    )
                }

                // Preserve provider order (normally most recent first) rather than sorting
                // by timestamps, which are often absent or zero on this head unit.
                QueryResult(
                    if (rows.isEmpty()) PhoneDataStatus.EMPTY else PhoneDataStatus.AVAILABLE,
                    rows
                )
            }
        } catch (_: SecurityException) {
            QueryResult(PhoneDataStatus.ERROR, emptyList())
        } catch (_: Throwable) {
            QueryResult(PhoneDataStatus.ERROR, emptyList())
        }
    }
}
