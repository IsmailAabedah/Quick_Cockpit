package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationEventMigrationTest {

    @Test
    fun migratesLegacyAlertHistoryWithoutLosingTheRecord() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "notification_migration_test.db"
        context.deleteDatabase(databaseName)

        // Start with a fully valid Room database so all unrelated v6 tables and the Room master
        // identity table are present. Then replace only the notification table with its v5 shape.
        val current = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .allowMainThreadQueries()
            .build()
        current.openHelper.writableDatabase
        current.close()

        val databaseFile = context.getDatabasePath(databaseName)
        val legacy = SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            legacy.execSQL("DROP TABLE notification_events")
            legacy.execSQL(
                "CREATE TABLE alert_history (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "timestampMs INTEGER NOT NULL, " +
                    "alertType TEXT NOT NULL, " +
                    "severity TEXT NOT NULL, " +
                    "message TEXT NOT NULL, " +
                    "sourceSignal TEXT NOT NULL)"
            )
            legacy.execSQL(
                "INSERT INTO alert_history (timestampMs, alertType, severity, message, sourceSignal) " +
                    "VALUES (1234, 'DOOR_FL_OPEN', 'WARNING', 'Front-left door open', 'CAN564')"
            )
            legacy.version = 5
        } finally {
            legacy.close()
        }

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(AppDatabase.MIGRATION_5_6)
            .allowMainThreadQueries()
            .build()

        try {
            val events = migrated.notificationEventDao().observeAll().first()
            assertEquals(1, events.size)
            val event = events.single()
            assertEquals("legacy:1", event.eventKey)
            assertEquals("VEHICLE", event.category)
            assertEquals("DOOR_FL_OPEN", event.eventType)
            assertEquals("DOOR_FL_OPEN", event.title)
            assertEquals("HISTORICAL", event.status)
            assertTrue(event.isRead)
            assertEquals(1234L, event.createdAtMs)
            assertEquals("VEHICLE_DETAILS", event.targetRoute)
            assertEquals("doors", event.targetEntityId)
            assertEquals("door_fl", event.targetSubId)
            assertEquals("CAN564", event.source)
        } finally {
            migrated.close()
            context.deleteDatabase(databaseName)
        }
    }
}
