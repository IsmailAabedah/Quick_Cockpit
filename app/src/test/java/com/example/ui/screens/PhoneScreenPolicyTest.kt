package com.example.ui.screens

import com.example.media.DiscoveredCallLogEntry
import com.example.media.DiscoveredContact
import com.example.media.PhoneFavorite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneScreenPolicyTest {

    @Test
    fun dialPadRowsAreSpecifiedInLeftToRightOrder() {
        assertEquals(listOf("1", "2", "3"), PHONE_DIAL_PAD_ROWS[0])
        assertEquals(listOf("4", "5", "6"), PHONE_DIAL_PAD_ROWS[1])
        assertEquals(listOf("7", "8", "9"), PHONE_DIAL_PAD_ROWS[2])
        assertEquals(listOf("+", "0", "⌫"), PHONE_DIAL_PAD_ROWS[3])
    }

    @Test
    fun contactsSearchMatchesNamesAndPartialNumbersImmediately() {
        val contacts = listOf(
            DiscoveredContact("1", "Ali Hassan", listOf("+989121234567")),
            DiscoveredContact("2", "Mariam", listOf("021445566")),
            DiscoveredContact("3", "Ali Reza", listOf("09125550000"))
        )

        assertEquals(
            listOf("1", "3"),
            filterPhoneContacts(contacts, "ali").map { it.id }
        )
        assertEquals(
            listOf("1"),
            filterPhoneContacts(contacts, "12345").map { it.id }
        )
        assertEquals(
            listOf("1"),
            filterPhoneContacts(contacts, "۱۲۳۴۵").map { it.id }
        )
        assertEquals(contacts, filterPhoneContacts(contacts, "  "))
    }

    @Test
    fun callHistorySearchMatchesNamesAndPartialNumbers() {
        val entries = listOf(
            DiscoveredCallLogEntry("1", "Ali", "0912000111", 7),
            DiscoveredCallLogEntry("2", "Mariam", "0215550101", 6),
            DiscoveredCallLogEntry("3", "Unknown", "+989121234567", 5)
        )

        assertEquals(
            listOf("1"),
            filterPhoneCallLogs(entries, "ali").map { it.id }
        )
        assertEquals(
            listOf("3"),
            filterPhoneCallLogs(entries, "1234567").map { it.id }
        )
        assertEquals(
            listOf("3"),
            filterPhoneCallLogs(entries, "١٢٣٤٥٦٧").map { it.id }
        )
    }

    @Test
    fun unnamedContactDoesNotUseItsNumberAsASecondHeading() {
        val unnamed = DiscoveredContact("raw-1", "", listOf("09123456789"))
        val named = DiscoveredContact("named-1", "Ali", listOf("09123456789"))

        assertEquals(null, phoneContactDisplayName(unnamed))
        assertEquals("Ali", phoneContactDisplayName(named))
    }

    @Test
    fun favoriteDuplicateCheckAllowsKeepingOwnNumberWhenEditing() {
        val favorites = listOf(
            PhoneFavorite(1L, "Ali", "+989121234567"),
            PhoneFavorite(2L, "Mariam", "021445566")
        )

        assertTrue(isPhoneFavoriteNumberDuplicate(favorites, "+98 912-123-4567"))
        assertFalse(isPhoneFavoriteNumberDuplicate(favorites, "+98 (912) 123-4567", editingFavoriteId = 1L))
        assertTrue(isPhoneFavoriteNumberDuplicate(favorites, "021 445 566", editingFavoriteId = 1L))
        assertFalse(isPhoneFavoriteNumberDuplicate(favorites, "09125550000", editingFavoriteId = 1L))
        assertFalse(isPhoneFavoriteNumberDuplicate(favorites, "invalid", editingFavoriteId = 1L))
    }

    @Test
    fun signalIndicatorUsesZeroToFiveBarsAndClampsUnknownValues() {
        assertEquals(0, resolvePhoneSignalSegments(0))
        assertEquals(2, resolvePhoneSignalSegments(2))
        assertEquals(5, resolvePhoneSignalSegments(5))
        assertEquals(0, resolvePhoneSignalSegments(-1))
        assertEquals(5, resolvePhoneSignalSegments(8))
    }

    @Test
    fun batteryIndicatorShowsProgressAndDescendingColorBands() {
        val levels = (0..5).map(::resolvePhoneBatteryVisual)
        assertEquals(0f, levels[0].fraction, 0.0001f)
        assertEquals(0.2f, levels[1].fraction, 0.0001f)
        assertEquals(0.4f, levels[2].fraction, 0.0001f)
        assertEquals(0.6f, levels[3].fraction, 0.0001f)
        assertEquals(0.8f, levels[4].fraction, 0.0001f)
        assertEquals(1f, levels[5].fraction, 0.0001f)
        assertEquals(PhoneBatteryBand.RED, levels[0].band)
        assertEquals(PhoneBatteryBand.RED, levels[1].band)
        assertEquals(PhoneBatteryBand.ORANGE, levels[2].band)
        assertEquals(PhoneBatteryBand.YELLOW, levels[3].band)
        assertEquals(PhoneBatteryBand.LIME, levels[4].band)
        assertEquals(PhoneBatteryBand.GREEN, levels[5].band)
        assertEquals(1f, resolvePhoneBatteryVisual(9).fraction, 0.0001f)
        assertEquals(0f, resolvePhoneBatteryVisual(-1).fraction, 0.0001f)
    }
}
