package com.example.data

import com.example.media.PhoneFavorite
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [25])
class PhoneFavoritesStoreTest {

    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun clearStore() {
        context.getSharedPreferences("quick_cockpit_phone_favorites", 0)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun cleanUp() {
        context.getSharedPreferences("quick_cockpit_phone_favorites", 0)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun saveConfirmsPersistenceBeforePublishingSuccess() {
        val store = PhoneFavoritesStore(context)
        val favorites = listOf(
            PhoneFavorite(-1L, "علي", "+989121234567"),
            PhoneFavorite(-2L, "Mariam", "021445566")
        )

        assertTrue(store.save(favorites))
        assertEquals(favorites, PhoneFavoritesStore(context).load())
    }
}
