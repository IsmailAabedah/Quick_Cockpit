package com.example

import com.example.ui.theme.NumeralFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

class NumeralFormatterInputTest {

    @Test
    fun convertsArabicIndicDigitsToAscii() {
        assertEquals(
            "0123456789",
            NumeralFormatter.normalizeInputDigits("٠١٢٣٤٥٦٧٨٩")
        )
    }

    @Test
    fun convertsPersianDigitsToAscii() {
        assertEquals(
            "0123456789",
            NumeralFormatter.normalizeInputDigits("۰۱۲۳۴۵۶۷۸۹")
        )
    }

    @Test
    fun normalizesArabicDecimalAndGroupingSeparators() {
        assertEquals(
            "1234.5",
            NumeralFormatter.normalizeInputDigits("١٬٢٣٤٫٥")
        )
        assertEquals(
            "12.5",
            NumeralFormatter.normalizeInputDigits("۱۲٫۵")
        )
    }

    @Test
    fun preservesOrdinaryTextAndUnrelatedPunctuation() {
        assertEquals(
            "ورشة 123، بوابة 4",
            NumeralFormatter.normalizeInputDigits("ورشة ١٢٣، بوابة ۴")
        )
    }

    @Test
    fun normalizedCallbackPassesCanonicalInputToStateOwner() {
        var received = ""
        val callback = NumeralFormatter.normalizedInputCallback { received = it }

        callback("۱۲٫۵")

        assertEquals("12.5", received)
    }
}
