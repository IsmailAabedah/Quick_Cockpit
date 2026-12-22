package com.example

import com.example.data.NavigationRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONArray
import org.json.JSONObject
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
    @Test
    fun `pinned destinations are limited and rename and pin state persist`() {
        val repository = NavigationRepository(context)
        val ids = (0 until 5).map { index ->
            assertTrue(
                repository.saveDestination(
                    "Place $index",
                    35.0 + index * 0.02,
                    51.0 + index * 0.02
                )
            )
            repository.destinations.value.first().id
        }

        ids.take(NavigationRepository.MAX_PINNED_DESTINATIONS).forEach { id ->
            assertTrue(repository.setDestinationPinned(id, true))
        }
        assertFalse(repository.setDestinationPinned(ids.last(), true))
        assertTrue(repository.renameDestination(ids[0], "Home"))
        assertTrue(repository.setDestinationPinned(ids[0], false))
        assertTrue(repository.setDestinationPinned(ids.last(), true))

        val restored = NavigationRepository(context).destinations.value.associateBy { it.id }
        assertEquals("Home", restored.getValue(ids[0]).name)
        assertFalse(restored.getValue(ids[0]).isPinned)
        assertTrue(restored.getValue(ids.last()).isPinned)
        assertEquals(
            NavigationRepository.MAX_PINNED_DESTINATIONS,
            restored.values.count { it.isPinned }
        )
    }

    @Test
    fun `legacy backup without pinned field restores as unpinned`() {
        val repository = NavigationRepository(context)
        val payload = JSONObject().put(
            "records",
            JSONArray().put(
                JSONObject()
                    .put("id", "legacy-home")
                    .put("name", "Home")
                    .put("latitude", 35.6892)
                    .put("longitude", 51.3890)
                    .put("createdAtMs", 1_000L)
            )
        )

        repository.restoreBackupPayload(payload)

        val restored = repository.destinations.value.single()
        assertEquals("Home", restored.name)
        assertFalse(restored.isPinned)
    }

    @Test
    fun `backup round trip preserves pinned destination state`() {
        val repository = NavigationRepository(context)
        assertTrue(repository.saveDestination("Home", 35.6892, 51.3890))
        val id = repository.destinations.value.single().id
        assertTrue(repository.setDestinationPinned(id, true))

        val payload = repository.exportBackupPayload()
        repository.deleteDestination(id)
        repository.restoreBackupPayload(payload)

        val restored = repository.destinations.value.single()
        assertEquals(id, restored.id)
        assertTrue(restored.isPinned)
    }

}
