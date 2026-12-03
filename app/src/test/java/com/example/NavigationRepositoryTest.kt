package com.example

import com.example.data.NavigationRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class NavigationRepositoryTest {

    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun clearStoredDestinations() {
        context.getSharedPreferences("quick_cockpit_navigation", 0)
            .edit()
            .clear()
            .commit()
    }

    @After
    fun cleanUp() {
        context.getSharedPreferences("quick_cockpit_navigation", 0)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `saved destinations persist locally and can be deleted`() {
        val repository = NavigationRepository(context)
        assertTrue(repository.saveDestination("Home", 35.6892, 51.3890))

        val restored = NavigationRepository(context).destinations.value
        assertEquals(1, restored.size)
        assertEquals("Home", restored.first().name)
        assertEquals(35.6892, restored.first().latitude, 0.000001)
        assertEquals(51.3890, restored.first().longitude, 0.000001)

        assertTrue(repository.deleteDestination(restored.first().id))
        assertTrue(NavigationRepository(context).destinations.value.isEmpty())
    }

    @Test
    fun `invalid duplicate and excess places are rejected`() {
        val repository = NavigationRepository(context)
        assertFalse(repository.saveDestination("Bad", 95.0, 51.0))
        assertFalse(repository.saveDestination(" ", 35.0, 51.0))

        assertTrue(repository.saveDestination("Place 0", 35.0, 51.0))
        assertFalse(repository.saveDestination("Duplicate", 35.00001, 51.00001))

        for (index in 1 until NavigationRepository.MAX_DESTINATIONS) {
            assertTrue(
                repository.saveDestination(
                    "Place $index",
                    35.0 + index * 0.01,
                    51.0 + index * 0.01
                )
            )
        }
        assertEquals(NavigationRepository.MAX_DESTINATIONS, repository.destinations.value.size)
        assertFalse(repository.saveDestination("Overflow", 36.0, 52.0))
    }
}
