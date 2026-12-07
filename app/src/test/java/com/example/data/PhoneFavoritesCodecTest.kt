package com.example.data

import com.example.media.PhoneFavorite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneFavoritesCodecTest {

    @Test
    fun roundTripsArabicNamesAndInternationalNumbers() {
        val favorites = listOf(
            PhoneFavorite(-1L, "علي أحمد", "+989121234567"),
            PhoneFavorite(-2L, "Mariam", "021445566")
        )

        assertEquals(favorites, PhoneFavoritesCodec.decode(PhoneFavoritesCodec.encode(favorites)))
    }

    @Test
    fun ignoresCorruptedRowsAndDuplicateNumbers() {
        val valid = PhoneFavoritesCodec.encode(
            listOf(
                PhoneFavorite(-1L, "Ali", "09121234567"),
                PhoneFavorite(-2L, "Duplicate", "09121234567")
            )
        )
        val restored = PhoneFavoritesCodec.decode("$valid\nnot-a-valid-row\n3|abc|bad")

        assertEquals(1, restored.size)
        assertEquals("Ali", restored.single().name)
        assertEquals("09121234567", restored.single().number)
    }

    @Test
    fun emptyPayloadProducesEmptyFavorites() {
        assertTrue(PhoneFavoritesCodec.decode("").isEmpty())
    }
}
