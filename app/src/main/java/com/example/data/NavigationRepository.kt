package com.example.data

import android.content.Context
import com.example.model.SavedNavigationDestination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Small on-device destination store. It deliberately does not use a network service or
 * introduce a Room schema migration for a short list of personal places.
 */
class NavigationRepository(context: Context) {

    companion object {
        private const val PREFS_NAME = "quick_cockpit_navigation"
        private const val KEY_DESTINATIONS = "saved_destinations_json"
        const val MAX_DESTINATIONS = 16
        const val MAX_PINNED_DESTINATIONS = 4
    }

    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _destinations = MutableStateFlow(readDestinations())
    val destinations: StateFlow<List<SavedNavigationDestination>> = _destinations.asStateFlow()

    @Synchronized
    fun saveDestination(name: String, latitude: Double, longitude: Double): Boolean {
        val safeName = name.trim().take(36)
        if (safeName.isBlank() ||
            !latitude.isFinite() || latitude !in -90.0..90.0 ||
            !longitude.isFinite() || longitude !in -180.0..180.0
        ) return false

        val current = _destinations.value
        if (current.size >= MAX_DESTINATIONS) return false

        val duplicate = current.any {
            kotlin.math.abs(it.latitude - latitude) < 0.00008 &&
                kotlin.math.abs(it.longitude - longitude) < 0.00008
        }
        if (duplicate) return false

        val next = listOf(
            SavedNavigationDestination(
                id = UUID.randomUUID().toString(),
                name = safeName,
                latitude = latitude,
                longitude = longitude,
                createdAtMs = System.currentTimeMillis()
            )
        ) + current
        persist(next)
        _destinations.value = next
        return true
    }

    @Synchronized
    fun renameDestination(id: String, name: String): Boolean {
        val safeName = name.trim().take(36)
        if (safeName.isBlank()) return false
        val current = _destinations.value
        val target = current.firstOrNull { it.id == id } ?: return false
        if (target.name == safeName) return true
        val next = current.map { if (it.id == id) it.copy(name = safeName) else it }
        persist(next)
        _destinations.value = next
        return true
    }

    @Synchronized
    fun setDestinationPinned(id: String, pinned: Boolean): Boolean {
        val current = _destinations.value
        val target = current.firstOrNull { it.id == id } ?: return false
        if (target.isPinned == pinned) return true
        if (pinned && current.count { it.isPinned } >= MAX_PINNED_DESTINATIONS) return false
        val next = current.map { if (it.id == id) it.copy(isPinned = pinned) else it }
        persist(next)
        _destinations.value = next
        return true
    }

    @Synchronized
    fun deleteDestination(id: String): Boolean {
        val next = _destinations.value.filterNot { it.id == id }
        if (next.size == _destinations.value.size) return false
        persist(next)
        _destinations.value = next
        return true
    }

    fun exportBackupPayload(): JSONObject {
        val records = JSONArray()
        _destinations.value.forEach { item ->
            records.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("latitude", item.latitude)
                    .put("longitude", item.longitude)
                    .put("createdAtMs", item.createdAtMs)
                    .put("isPinned", item.isPinned)
                    .put("isPinned", item.isPinned)
            )
        }
        return JSONObject().put("records", records)
    }

    @Synchronized
    fun restoreBackupPayload(payload: JSONObject) {
        val records = payload.optJSONArray("records")
            ?: throw IllegalArgumentException("Saved destinations are missing")
        require(records.length() <= MAX_DESTINATIONS) { "Too many saved destinations" }
        val ids = HashSet<String>()
        val next = buildList {
            for (index in 0 until records.length()) {
                val item = records.optJSONObject(index)
                    ?: throw IllegalArgumentException("Invalid saved destination")
                val id = item.optString("id")
                val name = item.optString("name").trim().take(36)
                val latitude = item.optDouble("latitude", Double.NaN)
                val longitude = item.optDouble("longitude", Double.NaN)
                val createdAtMs = item.optLong("createdAtMs", 0L)
                val isPinned = item.optBoolean("isPinned", false)
                require(id.isNotBlank() && ids.add(id)) { "Duplicate saved destination" }
                require(name.isNotBlank() && latitude.isFinite() && latitude in -90.0..90.0 &&
                    longitude.isFinite() && longitude in -180.0..180.0 && createdAtMs >= 0L
                ) { "Invalid saved destination" }
                add(SavedNavigationDestination(id, name, latitude, longitude, createdAtMs, isPinned))
            }
        }
        require(next.count { it.isPinned } <= MAX_PINNED_DESTINATIONS) { "Too many pinned destinations" }
        val coordinateKeys = HashSet<String>()
        next.forEach { item ->
            val key = String.format(java.util.Locale.US, "%.5f:%.5f", item.latitude, item.longitude)
            require(coordinateKeys.add(key)) { "Duplicate saved destination coordinates" }
        }
        persist(next)
        _destinations.value = next
    }

    private fun persist(items: List<SavedNavigationDestination>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("latitude", item.latitude)
                    .put("longitude", item.longitude)
                    .put("createdAtMs", item.createdAtMs)
                    .put("isPinned", item.isPinned)
            )
        }
        check(
            preferences.edit().putString(KEY_DESTINATIONS, array.toString()).commit()
        ) { "Could not persist navigation destinations" }
    }

    private fun readDestinations(): List<SavedNavigationDestination> {
        val raw = preferences.getString(KEY_DESTINATIONS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            var pinnedCount = 0
            buildList {
                for (index in 0 until minOf(array.length(), MAX_DESTINATIONS)) {
                    val item = array.optJSONObject(index) ?: continue
                    val destination = SavedNavigationDestination(
                        id = item.optString("id"),
                        name = item.optString("name").trim().take(36),
                        latitude = item.optDouble("latitude", Double.NaN),
                        longitude = item.optDouble("longitude", Double.NaN),
                        createdAtMs = item.optLong("createdAtMs", 0L),
                        isPinned = item.optBoolean("isPinned", false) &&
                            pinnedCount < MAX_PINNED_DESTINATIONS
                    )
                    if (destination.id.isNotBlank() &&
                        destination.name.isNotBlank() &&
                        destination.hasValidCoordinates
                    ) {
                        if (destination.isPinned) pinnedCount++
                        add(destination)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
}
