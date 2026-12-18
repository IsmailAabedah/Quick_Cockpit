package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppPreferenceUsageMigrationTest {

    @Test
    fun migrationPreservesExistingPreferencesAndLaunchCountsUpdateAtomically() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "app_preference_usage_migration.db"
        context.deleteDatabase(databaseName)

        // Create a valid v8 Room file, then rewind only the app-preference table to
        // its real v7 shape. Existing preference values must survive the migration.
        val current = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        current.openHelper.writableDatabase
        current.openHelper.writableDatabase.execSQL(
            "INSERT INTO app_preferences " +
                "(packageAndActivity, isFavorite, isPinned, lastLaunchedMs, launchCount) " +
                "VALUES ('com.example.music/MainActivity', 1, 0, 1234, 0)"
        )
        current.close()

        val databaseFile = context.getDatabasePath(databaseName)
        val legacy = SQLiteDatabase.openDatabase(
            databaseFile.path,
            null,
            SQLiteDatabase.OPEN_READWRITE
        )
        try {
            legacy.execSQL("ALTER TABLE app_preferences DROP COLUMN launchCount")
            legacy.version = 7
        } finally {
            legacy.close()
        }

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(AppDatabase.MIGRATION_7_8, AppDatabase.MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()

        try {
            val dao = migrated.appPreferenceDao()
            val preserved = dao.observeAll().first().single()
            assertEquals("com.example.music/MainActivity", preserved.packageAndActivity)
            assertTrue(preserved.isFavorite)
            assertEquals(1234L, preserved.lastLaunchedMs)
            assertEquals(0L, preserved.launchCount)

            dao.recordLaunch("com.example.music/MainActivity", 2345L)
            val afterLaunch = dao.observeAll().first().single()
            assertTrue(afterLaunch.isFavorite)
            assertEquals(2345L, afterLaunch.lastLaunchedMs)
            assertEquals(1L, afterLaunch.launchCount)

            dao.setFavorite("com.example.music/MainActivity", false)
            val afterFavorite = dao.observeAll().first().single()
            assertFalse(afterFavorite.isFavorite)
            assertEquals(2345L, afterFavorite.lastLaunchedMs)
            assertEquals(1L, afterFavorite.launchCount)

            dao.recordLaunch("com.example.maps/MainActivity", 3456L)
            val mapApp = dao.observeAll().first().single {
                it.packageAndActivity == "com.example.maps/MainActivity"
            }
            assertEquals(1L, mapApp.launchCount)
            assertFalse(mapApp.isFavorite)
        } finally {
            migrated.close()
            context.deleteDatabase(databaseName)
        }
    }
}
