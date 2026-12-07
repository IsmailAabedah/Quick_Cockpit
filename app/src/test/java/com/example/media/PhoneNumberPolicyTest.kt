package com.example.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneNumberPolicyTest {

    @Test
    fun normalizesWesternArabicAndPersianDigitsAndVisualSeparators() {
        assertEquals("123456", PhoneNumberPolicy.normalize("123-456"))
        assertEquals("123456", PhoneNumberPolicy.normalize("١٢٣ ٤٥٦"))
        assertEquals("123456", PhoneNumberPolicy.normalize("۱۲۳ (۴۵۶)"))
        assertEquals("+123456", PhoneNumberPolicy.normalize("+١٢٣-٤٥٦"))
    }

    @Test
    fun internationalPrefixModeDefaultsToPlusAndCanConvertSafely() {
        assertEquals("+12345", PhoneNumberPolicy.prepareForDial("+12345", false))
        assertEquals("0012345", PhoneNumberPolicy.prepareForDial("+12345", true))
        assertEquals("12345", PhoneNumberPolicy.prepareForDial("12345", true))
        assertNull(PhoneNumberPolicy.prepareForDial("+1234567890123456789", true))
    }

    @Test
    fun rejectsExtensionsLettersAndUnsafeCommandFragments() {
        assertNull(PhoneNumberPolicy.normalize("123 ext 4"))
        assertNull(PhoneNumberPolicy.normalize("123abc"))
        assertNull(PhoneNumberPolicy.normalize("12+345"))
        assertNull(PhoneNumberPolicy.normalize("123;AT#CG"))
        assertNull(PhoneNumberPolicy.normalize("12"))
        assertNull(PhoneNumberPolicy.normalize("123456789012345678901"))
    }

    @Test
    fun commandEnumContainsExactlyTheApprovedPhoneCommands() {
        assertEquals(
            listOf(
                "AT#CE", "AT#CF", "AT#CG", "AT#CI", "AT#CJ",
                "AT#CM0", "AT#CM1", "AT#CN", "AT#CP", "AT#CH",
                "AT#CA", "AT#CB", "AT#SD", "AT#ST"
            ),
            PhoneSerialCommand.values().map { it.wireCommand }
        )
    }

    @Test
    fun allowlistAcceptsOnlyApprovedMusicPhoneAndValidatedDialCommands() {
        val approved = listOf(
            "AT#MA", "AT#MS", "AT#MJ", "AT#MC", "AT#MD", "AT#ME", "AT#VA", "AT#VB",
            "AT#CE", "AT#CF", "AT#CG", "AT#CI", "AT#CJ", "AT#CM0", "AT#CM1",
            "AT#CN", "AT#CP", "AT#CH", "AT#CA", "AT#CB", "AT#SD", "AT#ST",
            "AT#CW123", "AT#CW+123456789"
        )
        approved.forEach { assertTrue(it, PhoneNumberPolicy.isAllowedWireCommand(it)) }

        val rejected = listOf(
            "AT#MR1", "AT#MT0",
            "AT#VF", "AT#CZ", "AT#UP", "AT#CV", "AT#CD", "AT#DA",
            "AT#SE", "AT#P0", "AT#MM", "AT#MN", "AT#MP", "AT#DB",
            "AT#CC", "AT#DC", "AT#CW123;AT#CG", "AT#CW+12"
        )
        rejected.forEach { assertFalse(it, PhoneNumberPolicy.isAllowedWireCommand(it)) }
    }

    @Test
    fun extractsOnlyTheMacAddressBeforeTheFirstUnderscore() {
        assertEquals(
            "AA:BB:CC:DD:EE:FF",
            PhoneNumberPolicy.extractBluetoothAddress("aa:bb:cc:dd:ee:ff_name")
        )
        assertNull(PhoneNumberPolicy.extractBluetoothAddress(null))
        assertNull(PhoneNumberPolicy.extractBluetoothAddress("not-a-mac_name"))
        assertNull(PhoneNumberPolicy.extractBluetoothAddress("AA:BB:CC:DD:EE:FF"))
    }

    @Test
    fun filtersNumbersContainingOnlyZeroDigits() {
        assertTrue(PhoneNumberPolicy.isAllZeroNumber("000000"))
        assertTrue(PhoneNumberPolicy.isAllZeroNumber("٠٠٠٠"))
        assertTrue(PhoneNumberPolicy.isAllZeroNumber("۰۰۰۰۰"))
        assertFalse(PhoneNumberPolicy.isAllZeroNumber("000012"))
    }
}
