package com.example.ui.screens

import com.example.media.DiscoveredCallLogEntry
import com.example.media.DiscoveredContact
import com.example.media.PhoneFavorite
import com.example.media.PhoneNumberPolicy
import com.example.ui.theme.NumeralFormatter

/**
 * The phone dial pad is intentionally laid out left-to-right even when the
 * surrounding Arabic/Persian screen is right-to-left.
 */
internal val PHONE_DIAL_PAD_ROWS = listOf(
    listOf("1", "2", "3"),
    listOf("4", "5", "6"),
    listOf("7", "8", "9"),
    listOf("+", "0", "⌫")
)

internal fun filterPhoneContacts(
    contacts: List<DiscoveredContact>,
    query: String
): List<DiscoveredContact> {
    val term = NumeralFormatter.normalizeInputDigits(query.trim())
    if (term.isEmpty()) return contacts
    return contacts.filter { contact ->
        contact.name.contains(term, ignoreCase = true) ||
            contact.numbers.any { number -> number.contains(term, ignoreCase = true) }
    }
}

internal fun isPhoneFavoriteNumberDuplicate(
    favorites: List<PhoneFavorite>,
    number: String,
    editingFavoriteId: Long? = null
): Boolean {
    val normalized = PhoneNumberPolicy.normalize(number) ?: return false
    return favorites.any { favorite ->
        favorite.id != editingFavoriteId && PhoneNumberPolicy.normalize(favorite.number) == normalized
    }
}

internal fun filterPhoneCallLogs(
    entries: List<DiscoveredCallLogEntry>,
    query: String
): List<DiscoveredCallLogEntry> {
    val term = NumeralFormatter.normalizeInputDigits(query.trim())
    if (term.isEmpty()) return entries
    return entries.filter { entry ->
        entry.name.contains(term, ignoreCase = true) ||
            entry.number.contains(term, ignoreCase = true)
    }
}

internal enum class PhoneBatteryBand {
    GREEN,
    LIME,
    YELLOW,
    ORANGE,
    RED
}

internal data class PhoneBatteryVisual(
    val fraction: Float,
    val band: PhoneBatteryBand
)

internal fun resolvePhoneBatteryVisual(level: Int): PhoneBatteryVisual {
    val safeLevel = level.coerceIn(0, 5)
    val band = when (safeLevel) {
        5 -> PhoneBatteryBand.GREEN
        4 -> PhoneBatteryBand.LIME
        3 -> PhoneBatteryBand.YELLOW
        2 -> PhoneBatteryBand.ORANGE
        else -> PhoneBatteryBand.RED
    }
    return PhoneBatteryVisual(
        fraction = safeLevel / 5f,
        band = band
    )
}


internal fun phoneContactDisplayName(contact: DiscoveredContact): String? =
    contact.name.takeIf { it.isNotBlank() }

internal fun resolvePhoneSignalSegments(level: Int): Int = level.coerceIn(0, 5)
