package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RadioFavoritesMigrationTest {

    @Test
    fun migration8To9DeduplicatesExistingRadioFavoritesBeforeUniqueIndex() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "radio_favorites_migration_8_9.db"
        context.deleteDatabase(databaseName)

        val current = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        current.openHelper.writableDatabase
        current.close()

        val databaseFile = context.getDatabasePath(databaseName)
        val legacy = SQLiteDatabase.openDatabase(
            databaseFile.path,
            null,
            SQLiteDatabase.OPEN_READWRITE
        )
        try {
            legacy.execSQL("DROP INDEX IF EXISTS index_radio_favorites_band_frequencyRaw")
            legacy.execSQL(
                "INSERT INTO radio_favorites (id, band, frequencyRaw, label) VALUES (1, 0, 9850, '98.5 FM First')"
            )
            legacy.execSQL(
                "INSERT INTO radio_favorites (id, band, frequencyRaw, label) VALUES (2, 0, 9850, '98.5 FM Duplicate')"
            )
            legacy.execSQL(
                "INSERT INTO radio_favorites (id, band, frequencyRaw, label) VALUES (3, 3, 999, '999 kHz AM')"
            )
            legacy.version = 8
        } finally {
            legacy.close()
        }

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(AppDatabase.MIGRATION_8_9)
            .allowMainThreadQueries()
            .build()

        try {
            val rows = migrated.radioFavoriteDao().observeAll().first()
            assertEquals(2, rows.size)
            assertEquals("98.5 FM First", rows.first { it.band == 0 && it.frequencyRaw == 9850 }.label)
            assertEquals("999 kHz AM", rows.first { it.band == 3 && it.frequencyRaw == 999 }.label)
        } finally {
            migrated.close()
            context.deleteDatabase(databaseName)
        }
    }
}
