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

        // Start with a valid Room database so all unrelated tables and the Room master identity
        // are present. Rewind the changed tables and columns to their actual v5 shape.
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
            // Recreate the exact v5 trip-table shape before applying the full 5->6->7 path.
            legacy.execSQL("ALTER TABLE trips DROP COLUMN isInterrupted")
            legacy.execSQL("ALTER TABLE app_preferences DROP COLUMN launchCount")
            legacy.execSQL(
                "INSERT INTO alert_history (timestampMs, alertType, severity, message, sourceSignal) " +
                    "VALUES " +
                    "(1234, 'DOOR_FL_OPEN', 'WARNING', 'Front-left door open', 'CAN564'), " +
                    "(2345, 'LIGHTS_LEFT_ON', 'WARNING', 'Exterior lights remain on', 'CAN963'), " +
                    "(3456, 'OVERSPEED', 'WARNING', 'Speed limit exceeded', 'GPS'), " +
                    "(4567, 'TRANSMISSION_WARNING', 'WARNING', 'Transmission warning', 'CAN1218'), " +
                    "(5678, 'HANDBRAKE_WHILE_MOVING', 'WARNING', 'Handbrake engaged', 'CAN564'), " +
                    "(6789, 'REMOTE_KEY_LEFT_EXPERIMENTAL', 'WARNING', 'Check key', 'EXPERIMENTAL'), " +
                    "(7890, 'DRIVER_SEATBELT_UNBUCKLED', 'WARNING', 'Fasten seatbelt', 'CAN564'), " +
                    "(8901, 'TPMS_LOW_PRESSURE', 'WARNING', 'Low tyre pressure', 'CAN1042+1043')"
            )
            legacy.version = 5
        } finally {
            legacy.close()
        }

        val migrated = Room.databaseBuilder(context, AppDatabase::class.java, databaseName)
            .addMigrations(
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9
            )
            .allowMainThreadQueries()
            .build()

        try {
            val events = migrated.notificationEventDao().observeAll().first()
            assertEquals(8, events.size)
            assertTrue(migrated.tripDao().observeAll().first().all { !it.isInterrupted })
            assertEquals(
                listOf(
                    "TPMS_LOW_PRESSURE",
                    "DRIVER_SEATBELT_UNBUCKLED",
                    "REMOTE_KEY_LEFT_EXPERIMENTAL",
                    "HANDBRAKE_WHILE_MOVING",
                    "TRANSMISSION_WARNING",
                    "OVERSPEED",
                    "LIGHTS_LEFT_ON",
                    "DOOR_FL_OPEN"
                ),
                events.map { it.eventType }
            )

            val doorEvent = events.single { it.eventType == "DOOR_FL_OPEN" }
            assertEquals("legacy:1", doorEvent.eventKey)
            assertEquals("VEHICLE", doorEvent.category)
            assertEquals("DOOR_FL_OPEN", doorEvent.title)
            assertEquals("HISTORICAL", doorEvent.status)
            assertTrue(doorEvent.isRead)
            assertEquals(1234L, doorEvent.createdAtMs)
            assertEquals("VEHICLE_DETAILS", doorEvent.targetRoute)
            assertEquals("doors", doorEvent.targetEntityId)
            assertEquals("door_fl", doorEvent.targetSubId)
            assertEquals("CAN564", doorEvent.source)

            val lightsEvent = events.single { it.eventType == "LIGHTS_LEFT_ON" }
            assertEquals("VEHICLE_DETAILS", lightsEvent.targetRoute)
            assertEquals("lighting", lightsEvent.targetEntityId)
            assertEquals(2345L, lightsEvent.createdAtMs)

            val overspeedEvent = events.single { it.eventType == "OVERSPEED" }
            assertEquals("DASHBOARD", overspeedEvent.targetRoute)
            assertEquals("speed", overspeedEvent.targetEntityId)
            assertEquals(3456L, overspeedEvent.createdAtMs)

            val transmissionEvent = events.single { it.eventType == "TRANSMISSION_WARNING" }
            assertEquals("transmission", transmissionEvent.targetEntityId)

            val handbrakeEvent = events.single { it.eventType == "HANDBRAKE_WHILE_MOVING" }
            assertEquals("handbrake", handbrakeEvent.targetEntityId)

            val remoteKeyEvent = events.single { it.eventType == "REMOTE_KEY_LEFT_EXPERIMENTAL" }
            assertEquals("remote_key", remoteKeyEvent.targetEntityId)

            val seatbeltEvent = events.single { it.eventType == "DRIVER_SEATBELT_UNBUCKLED" }
            assertEquals("seatbelt", seatbeltEvent.targetEntityId)

            val tpmsEvent = events.single { it.eventType == "TPMS_LOW_PRESSURE" }
            assertEquals("tpms", tpmsEvent.targetEntityId)
        } finally {
            migrated.close()
            context.deleteDatabase(databaseName)
        }
    }
}
