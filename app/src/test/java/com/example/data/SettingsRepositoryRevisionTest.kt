package com.example.data

import com.example.model.DayNightMode
import com.example.model.ThemePalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class SettingsRepositoryRevisionTest {

    @Test
    fun resetDefaultsAdvancesTheRevisionInsteadOfReusingAnOldCacheVersion() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val repository = SettingsRepository(context, scope)
        val fastCache = context.getSharedPreferences(
            "quick_cockpit_settings_fast_cache",
            android.content.Context.MODE_PRIVATE
        )

        try {
            repository.resetDefaults()
            repository.update {
                it.copy(
                    palette = ThemePalette.CARBON_AMBER,
                    dayNightMode = DayNightMode.NIGHT
                )
            }

            val updatedRevision = fastCache.getLong("write_seq", 0L)
            assertEquals(ThemePalette.CARBON_AMBER, repository.settingsState.value.palette)

            repository.resetDefaults()

            val resetRevision = fastCache.getLong("write_seq", 0L)
            assertTrue(
                "Reset must advance the revision so an older pending write cannot restore a previous theme",
                resetRevision > updatedRevision
            )
            assertEquals(ThemePalette.MIDNIGHT_LUXURY, repository.settingsState.value.palette)
            assertEquals(DayNightMode.AUTO, repository.settingsState.value.dayNightMode)
        } finally {
            scope.cancel()
        }
    }
}
