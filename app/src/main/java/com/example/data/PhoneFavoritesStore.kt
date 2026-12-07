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

    fun save(favorites: List<PhoneFavorite>) {
        preferences.edit()
            .putString(FAVORITES_KEY, PhoneFavoritesCodec.encode(favorites))
            .apply()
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
