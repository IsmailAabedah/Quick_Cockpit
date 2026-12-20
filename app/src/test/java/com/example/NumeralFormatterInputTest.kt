package com.example

import com.example.ui.theme.NumeralFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun parsesLocalizedIntegersWithoutRewritingTheTypedValue() {
        val arabicInput = "٤٥٠٠٠"
        val persianInput = "۴۵۰۰۰"

        assertEquals(45_000, NumeralFormatter.parseInputInt(arabicInput))
        assertEquals(45_000, NumeralFormatter.parseInputInt(persianInput))
        assertEquals("٤٥٠٠٠", arabicInput)
        assertEquals("۴۵۰۰۰", persianInput)
    }

    @Test
    fun parsesLocalizedDecimalsAndGroupingOnlyAtTheParsingBoundary() {
        val arabicInput = "١٬٢٣٤٫٥"
        val persianInput = "۱۲٫۵"

        assertEquals(1_234.5, NumeralFormatter.parseInputDouble(arabicInput)!!, 0.001)
        assertEquals(12.5, NumeralFormatter.parseInputDouble(persianInput)!!, 0.001)
        assertEquals("١٬٢٣٤٫٥", arabicInput)
        assertEquals("۱۲٫۵", persianInput)
    }

    @Test
    fun normalizesMinusAndRejectsInvalidNumericInput() {
        assertEquals(-12.5, NumeralFormatter.parseInputDouble("−۱۲٫۵")!!, 0.001)
        assertNull(NumeralFormatter.parseInputInt("۱۲٫۵"))
        assertNull(NumeralFormatter.parseInputDouble("۱۲٫۵٫۶"))
    }

    @Test
    fun preservesOrdinaryTextAndUnrelatedPunctuation() {
        assertEquals(
            "ورشة 123، بوابة 4",
            NumeralFormatter.normalizeInputDigits("ورشة ١٢٣، بوابة ۴")
        )
    }
}
