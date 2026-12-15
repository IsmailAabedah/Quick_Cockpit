package com.example.data

import android.content.Context
import com.example.media.PhoneFavorite
import com.example.media.PhoneNumberPolicy

class PhoneFavoritesStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun load(): List<PhoneFavorite> {
        val encoded = preferences.getString(FAVORITES_KEY, "").orEmpty()
        return PhoneFavoritesCodec.decode(encoded)
    }

    fun save(favorites: List<PhoneFavorite>): Boolean {
        return preferences.edit()
            .putString(FAVORITES_KEY, PhoneFavoritesCodec.encode(favorites))
            .commit()
    }


    fun exportBackupPayload(): org.json.JSONObject {
        val records = org.json.JSONArray()
        load().forEach { favorite ->
            records.put(
                org.json.JSONObject()
                    .put("id", favorite.id)
                    .put("name", favorite.name)
                    .put("number", favorite.number)
            )
        }
        return org.json.JSONObject().put("records", records)
    }

    fun restoreBackupPayload(payload: org.json.JSONObject) {
        val records = payload.optJSONArray("records")
            ?: throw IllegalArgumentException("Phone favorites are missing")
        require(records.length() <= 500) { "Too many phone favorites" }
        val ids = HashSet<Long>()
        val numbers = HashSet<String>()
        val restored = buildList {
            for (index in 0 until records.length()) {
                val item = records.optJSONObject(index)
                    ?: throw IllegalArgumentException("Invalid phone favorite")
                val id = item.optLong("id", Long.MIN_VALUE)
                val name = item.optString("name").trim().take(64)
                val number = PhoneNumberPolicy.normalize(item.optString("number"))
                    ?: throw IllegalArgumentException("Invalid phone number")
                require(id != Long.MIN_VALUE && ids.add(id)) { "Duplicate phone favorite id" }
                require(name.isNotBlank() && numbers.add(number)) { "Invalid or duplicate phone favorite" }
                add(PhoneFavorite(id = id, name = name, number = number))
            }
        }
        val committed = preferences.edit()
            .putString(FAVORITES_KEY, PhoneFavoritesCodec.encode(restored))
            .commit()
        check(committed) { "Could not persist restored phone favorites" }
    }

    private companion object {
        const val PREFERENCES_NAME = "quick_cockpit_phone_favorites"
        const val FAVORITES_KEY = "favorites_v1"
    }
}

internal object PhoneFavoritesCodec {
    private const val HEX = "0123456789abcdef"

    fun encode(favorites: List<PhoneFavorite>): String = favorites.joinToString("\n") { favorite ->
        "${favorite.id}|${encodeField(favorite.name)}|${encodeField(favorite.number)}"
    }

    fun decode(encoded: String): List<PhoneFavorite> {
        if (encoded.isBlank()) return emptyList()

        val seenIds = HashSet<Long>()
        val seenNumbers = HashSet<String>()
        return encoded.lineSequence().mapNotNull { line ->
            val fields = line.split('|')
            if (fields.size != 3) return@mapNotNull null

            val id = fields[0].toLongOrNull() ?: return@mapNotNull null
            if (!seenIds.add(id)) return@mapNotNull null

            val name = decodeField(fields[1])?.trim()?.take(64)
                ?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val rawNumber = decodeField(fields[2]) ?: return@mapNotNull null
            val number = PhoneNumberPolicy.normalize(rawNumber)
                ?: return@mapNotNull null
            if (!seenNumbers.add(number)) return@mapNotNull null

            PhoneFavorite(id = id, name = name, number = number)
        }.toList()
    }

    private fun encodeField(value: String): String = buildString {
        value.toByteArray(Charsets.UTF_8).forEach { byte ->
            val unsigned = byte.toInt() and 0xff
            append(HEX[unsigned ushr 4])
            append(HEX[unsigned and 0x0f])
        }
    }

    private fun decodeField(value: String): String? {
        if (value.length % 2 != 0) return null
        val bytes = ByteArray(value.length / 2)
        for (index in bytes.indices) {
            val high = value[index * 2].digitToIntOrNull(16) ?: return null
            val low = value[index * 2 + 1].digitToIntOrNull(16) ?: return null
            bytes[index] = ((high shl 4) or low).toByte()
        }
        return runCatching { String(bytes, Charsets.UTF_8) }.getOrNull()
    }
}
