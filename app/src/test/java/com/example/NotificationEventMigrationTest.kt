package com.example

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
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
    fun migratesLegacyAlertHistoryWithoutLosingTheRecord() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "notification_migration_test.db"
        context.deleteDatabase(databaseName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(databaseName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(5) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                "CREATE TABLE alert_history (" +
                                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                    "timestampMs INTEGER NOT NULL, " +
                                    "alertType TEXT NOT NULL, " +
                                    "severity TEXT NOT NULL, " +
                                    "message TEXT NOT NULL, " +
                                    "sourceSignal TEXT NOT NULL)"
                            )
                        }

                        override fun onUpgrade(
                            db: SupportSQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int
                        ) {
                            error("The test database should start at version 5")
                        }
                    }
                )
                .build()
        )

        try {
            val database = helper.writableDatabase
            database.execSQL(
                "INSERT INTO alert_history (timestampMs, alertType, severity, message, sourceSignal) " +
                    "VALUES (1234, 'DOOR_FL_OPEN', 'WARNING', 'Front-left door open', 'CAN564')"
            )

            AppDatabase.MIGRATION_5_6.migrate(database)

            val cursor = database.query(
                "SELECT eventKey, category, alertType, title, severity, message, sourceSignal, " +
                    "timestampMs, lastUpdatedAtMs, status, isRead, targetRoute, targetEntityId, targetSubId " +
                    "FROM notification_events"
            )
            cursor.use {
                assertTrue(it.moveToFirst())
                assertEquals("legacy:1", it.getString(0))
                assertEquals("VEHICLE", it.getString(1))
                assertEquals("DOOR_FL_OPEN", it.getString(2))
                assertEquals("DOOR_FL_OPEN", it.getString(3))
                assertEquals("WARNING", it.getString(4))
                assertEquals("Front-left door open", it.getString(5))
                assertEquals("CAN564", it.getString(6))
                assertEquals(1234L, it.getLong(7))
                assertEquals(1234L, it.getLong(8))
                assertEquals("HISTORICAL", it.getString(9))
                assertEquals(1, it.getInt(10))
                assertEquals("VEHICLE_DETAILS", it.getString(11))
                assertEquals("doors", it.getString(12))
                assertEquals("door_fl", it.getString(13))
                assertTrue(!it.moveToNext())
            }
        } finally {
            helper.close()
            context.deleteDatabase(databaseName)
        }
    }
}
