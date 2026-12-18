package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY startTimeMs DESC")
    fun observeAll(): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips WHERE isActive = 1 ORDER BY startTimeMs DESC LIMIT 1")
    suspend fun getActiveTrip(): TripEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(trip: TripEntity): Long

    @Update
    suspend fun update(trip: TripEntity): Int

    @Query("DELETE FROM trips WHERE id = :id AND isActive = 0")
    suspend fun deleteCompletedById(id: Long): Int

    @Query("DELETE FROM trips")
    suspend fun deleteAll(): Int
}

@Dao
interface FuelLogDao {
    @Query("SELECT * FROM fuel_logs ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<FuelLogEntity>>

    @Query("SELECT * FROM fuel_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FuelLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: FuelLogEntity): Long

    @Update
    suspend fun update(log: FuelLogEntity): Int

    @Query("DELETE FROM fuel_logs WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface MaintenanceDao {
    @Query("SELECT * FROM maintenance_items ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<MaintenanceEntity>>

    @Query("SELECT * FROM maintenance_items ORDER BY sortOrder ASC")
    suspend fun getAll(): List<MaintenanceEntity>

    @Query("SELECT * FROM maintenance_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): MaintenanceEntity?

    @Query("SELECT COUNT(*) FROM maintenance_items")
    suspend fun count(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), 0) + 1 FROM maintenance_items")
    suspend fun nextSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: MaintenanceEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MaintenanceEntity>)

    @Update
    suspend fun update(item: MaintenanceEntity): Int

    @Query("DELETE FROM maintenance_items")
    suspend fun deleteAll()
}

@Dao
interface MaintenanceHistoryDao {
    @Query("SELECT * FROM maintenance_history ORDER BY servicedAtMs DESC, id DESC")
    fun observeAll(): Flow<List<MaintenanceHistoryEntity>>

    @Query("SELECT * FROM maintenance_history ORDER BY servicedAtMs DESC, id DESC")
    suspend fun getAll(): List<MaintenanceHistoryEntity>

    @Query("SELECT * FROM maintenance_history WHERE id = :entryId LIMIT 1")
    suspend fun getById(entryId: Long): MaintenanceHistoryEntity?

    @Query("SELECT * FROM maintenance_history WHERE maintenanceItemId = :itemId ORDER BY servicedAtMs DESC, id DESC")
    suspend fun getForItem(itemId: Long): List<MaintenanceHistoryEntity>

    @Query("SELECT * FROM maintenance_history WHERE maintenanceItemId = :itemId ORDER BY servicedAtMs DESC, id DESC LIMIT 1")
    suspend fun getLatestForItem(itemId: Long): MaintenanceHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: MaintenanceHistoryEntity): Long

    @Update
    suspend fun update(entry: MaintenanceHistoryEntity): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<MaintenanceHistoryEntity>)

    @Query("DELETE FROM maintenance_history")
    suspend fun deleteAll()
}

@Dao
interface NotificationEventDao {
    @Query(
        """
        SELECT * FROM notification_events
        WHERE status = 'ACTIVE'
           OR id IN (
               SELECT id FROM notification_events
               WHERE status <> 'ACTIVE'
               ORDER BY COALESCE(resolvedAtMs, lastUpdatedAtMs, timestampMs) DESC, id DESC
               LIMIT 500
           )
        ORDER BY timestampMs DESC, id DESC
        """
    )
    fun observeAll(): Flow<List<NotificationEventEntity>>

    @Query("SELECT * FROM notification_events WHERE eventKey = :eventKey AND status = 'ACTIVE' ORDER BY timestampMs DESC LIMIT 1")
    suspend fun findActiveByKey(eventKey: String): NotificationEventEntity?

    @Query("SELECT * FROM notification_events WHERE eventKey = :eventKey ORDER BY timestampMs DESC LIMIT 1")
    suspend fun findLatestByKey(eventKey: String): NotificationEventEntity?

    @Query("SELECT * FROM notification_events WHERE status = 'ACTIVE' AND category = :category")
    suspend fun getActiveByCategory(category: String): List<NotificationEventEntity>

    @Insert
    suspend fun insert(entry: NotificationEventEntity): Long

    @Update
    suspend fun update(entry: NotificationEventEntity)

    @Query("UPDATE notification_events SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE notification_events SET isRead = 1 WHERE id = (SELECT id FROM notification_events WHERE eventKey = :eventKey ORDER BY timestampMs DESC LIMIT 1)")
    suspend fun markReadByKey(eventKey: String)

    @Query("DELETE FROM notification_events WHERE status <> 'ACTIVE'")
    suspend fun clearHistory(): Int

    @Query(
        """
        DELETE FROM notification_events
        WHERE status <> 'ACTIVE'
          AND id NOT IN (
              SELECT id FROM notification_events
              WHERE status <> 'ACTIVE'
              ORDER BY COALESCE(resolvedAtMs, lastUpdatedAtMs, timestampMs) DESC, id DESC
              LIMIT :maxTerminalHistory
          )
        """
    )
    suspend fun pruneTerminalHistory(maxTerminalHistory: Int)

    @Query("DELETE FROM notification_events")
    suspend fun clearAll()
}


@Dao
interface TpmsHistoryDao {
    @Query("SELECT * FROM tpms_history ORDER BY recordedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TpmsHistoryEntity>>

    @Query("SELECT * FROM tpms_history ORDER BY recordedAtMs DESC LIMIT 1")
    suspend fun getLatest(): TpmsHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: TpmsHistoryEntity)

    @Query("DELETE FROM tpms_history WHERE recordedAtMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)

    @Query("DELETE FROM tpms_history")
    suspend fun clearAll()
}

@Dao
interface RadioFavoriteDao {
    @Query("SELECT * FROM radio_favorites ORDER BY band ASC, frequencyRaw ASC")
    fun observeAll(): Flow<List<RadioFavoriteEntity>>

    @Query("SELECT * FROM radio_favorites WHERE band = :band ORDER BY frequencyRaw ASC")
    suspend fun getForBand(band: Int): List<RadioFavoriteEntity>

    @Query("SELECT * FROM radio_favorites WHERE band = :band AND frequencyRaw = :frequencyRaw LIMIT 1")
    suspend fun findByBandAndFrequency(band: Int, frequencyRaw: Int): RadioFavoriteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(fav: RadioFavoriteEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(fav: RadioFavoriteEntity): Long

    @Query("DELETE FROM radio_favorites WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface CustomStreamDao {
    @Query("SELECT * FROM custom_streams ORDER BY isFavorite DESC, name ASC")
    fun observeAll(): Flow<List<CustomStreamEntity>>

    @Query("SELECT url FROM custom_streams")
    suspend fun getAllUrls(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(stream: CustomStreamEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(streams: List<CustomStreamEntity>)

    @Query("UPDATE custom_streams SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query("UPDATE custom_streams SET lastPlayedMs = :timestampMs WHERE id = :id")
    suspend fun markPlayed(id: Long, timestampMs: Long)

    @Query("DELETE FROM custom_streams WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ManualContactDao {
    @Query("SELECT * FROM manual_contacts ORDER BY name ASC")
    fun observeAll(): Flow<List<ManualContactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(contact: ManualContactEntity)

    @Query("DELETE FROM manual_contacts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AppPreferenceDao {
    @Query("SELECT * FROM app_preferences")
    fun observeAll(): Flow<List<AppPreferenceEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(pref: AppPreferenceEntity)

    @Query("UPDATE app_preferences SET isFavorite = :isFavorite WHERE packageAndActivity = :key")
    suspend fun updateFavorite(key: String, isFavorite: Boolean): Int

    @Query("UPDATE app_preferences SET lastLaunchedMs = :launchedAtMs, launchCount = launchCount + 1 WHERE packageAndActivity = :key")
    suspend fun incrementLaunchCount(key: String, launchedAtMs: Long)

    @androidx.room.Transaction
    suspend fun setFavorite(key: String, isFavorite: Boolean): Boolean {
        insertIfMissing(AppPreferenceEntity(packageAndActivity = key))
        return updateFavorite(key, isFavorite) > 0
    }

    @androidx.room.Transaction
    suspend fun recordLaunch(key: String, launchedAtMs: Long) {
        insertIfMissing(AppPreferenceEntity(packageAndActivity = key))
        incrementLaunchCount(key, launchedAtMs)
    }
}

@Database(
    entities = [
        TripEntity::class,
        FuelLogEntity::class,
        MaintenanceEntity::class,
        MaintenanceHistoryEntity::class,
        NotificationEventEntity::class,
        RadioFavoriteEntity::class,
        CustomStreamEntity::class,
        ManualContactEntity::class,
        AppPreferenceEntity::class,
        TpmsHistoryEntity::class
    ],
    version = 9,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun fuelLogDao(): FuelLogDao
    abstract fun maintenanceDao(): MaintenanceDao
    abstract fun maintenanceHistoryDao(): MaintenanceHistoryDao
    abstract fun notificationEventDao(): NotificationEventDao
    abstract fun radioFavoriteDao(): RadioFavoriteDao
    abstract fun customStreamDao(): CustomStreamDao
    abstract fun manualContactDao(): ManualContactDao
    abstract fun appPreferenceDao(): AppPreferenceDao
    abstract fun tpmsHistoryDao(): TpmsHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE custom_streams ADD COLUMN groupTitle TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE custom_streams ADD COLUMN logoUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE custom_streams ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE custom_streams ADD COLUMN lastPlayedMs INTEGER NOT NULL DEFAULT 0")
            }
        }


        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS tpms_history (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "recordedAtMs INTEGER NOT NULL, " +
                        "odometerKm REAL, " +
                        "flPressureBar REAL, frPressureBar REAL, rlPressureBar REAL, rrPressureBar REAL, " +
                        "flTempC INTEGER, frTempC INTEGER, rlTempC INTEGER, rrTempC INTEGER)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_tpms_history_recordedAtMs " +
                        "ON tpms_history(recordedAtMs)"
                )
            }
        }

        val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE maintenance_items ADD COLUMN notificationsEnabled INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE maintenance_items ADD COLUMN lastNotificationCycleKey TEXT"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS maintenance_history (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "maintenanceItemId INTEGER NOT NULL, " +
                        "titleSnapshot TEXT NOT NULL, " +
                        "servicedAtMs INTEGER NOT NULL, " +
                        "odometerKm REAL, " +
                        "cost REAL, " +
                        "workshop TEXT NOT NULL, " +
                        "notes TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_maintenance_history_maintenanceItemId " +
                        "ON maintenance_history(maintenanceItemId)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_maintenance_history_servicedAtMs " +
                        "ON maintenance_history(servicedAtMs)"
                )
                // Preserve the one known last-service record from pre-ledger database versions.
                db.execSQL(
                    "INSERT INTO maintenance_history " +
                        "(maintenanceItemId, titleSnapshot, servicedAtMs, odometerKm, cost, workshop, notes) " +
                        "SELECT id, CASE WHEN customTitle != '' THEN customTitle ELSE titleKey END, " +
                        "lastServiceDateMs, lastServiceOdoKm, NULL, '', '' " +
                        "FROM maintenance_items WHERE lastServiceDateMs IS NOT NULL AND lastServiceDateMs > 0"
                )
            }
        }

        val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // Remove only retired steering assignments; preserve every other database table.
                db.execSQL("DROP TABLE IF EXISTS steering_mappings")
            }
        }

        val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // Reuse the existing history table as the single notification/event store.
                db.execSQL("ALTER TABLE alert_history RENAME TO notification_events")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN eventKey TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN category TEXT NOT NULL DEFAULT 'VEHICLE'")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN title TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN lastUpdatedAtMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN resolvedAtMs INTEGER")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN status TEXT NOT NULL DEFAULT 'HISTORICAL'")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN isRead INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN targetRoute TEXT")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN targetEntityId TEXT")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN targetSubId TEXT")
                db.execSQL("ALTER TABLE notification_events ADD COLUMN details TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "UPDATE notification_events SET " +
                        "eventKey = 'legacy:' || id, " +
                        "title = alertType, " +
                        "lastUpdatedAtMs = timestampMs, " +
                        "status = 'HISTORICAL', " +
                        "isRead = 1, " +
                        "targetRoute = CASE WHEN alertType = 'OVERSPEED' THEN 'DASHBOARD' " +
                            "WHEN alertType = 'MAINTENANCE_DUE' THEN 'TRIP_MAINTENANCE' " +
                            "ELSE 'VEHICLE_DETAILS' END, " +
                        "targetEntityId = CASE " +
                            "WHEN alertType IN ('DOOR_FL_OPEN','DOOR_FR_OPEN','DOOR_RL_OPEN','DOOR_RR_OPEN','TRUNK_OPEN','DANGEROUS_DOOR_WHILE_MOVING','DANGEROUS_TRUNK_WHILE_MOVING','ENGINE_RUNNING_DOOR_OPEN') THEN 'doors' " +
                            "WHEN alertType IN ('DRIVER_SEATBELT_UNBUCKLED','DANGEROUS_SEATBELT_WHILE_MOVING') THEN 'seatbelt' " +
                            "WHEN alertType LIKE 'TPMS_%' THEN 'tpms' " +
                            "WHEN alertType = 'LIGHTS_LEFT_ON' THEN 'lighting' " +
                            "WHEN alertType = 'MAINTENANCE_DUE' THEN 'maintenance' " +
                            "WHEN alertType = 'TRANSMISSION_WARNING' THEN 'transmission' " +
                            "WHEN alertType = 'HANDBRAKE_WHILE_MOVING' THEN 'handbrake' " +
                            "WHEN alertType = 'OVERSPEED' THEN 'speed' " +
                            "WHEN alertType = 'REMOTE_KEY_LEFT_EXPERIMENTAL' THEN 'remote_key' " +
                            "ELSE alertType END, " +
                        "targetSubId = CASE alertType " +
                            "WHEN 'DOOR_FL_OPEN' THEN 'door_fl' WHEN 'DOOR_FR_OPEN' THEN 'door_fr' " +
                            "WHEN 'DOOR_RL_OPEN' THEN 'door_rl' WHEN 'DOOR_RR_OPEN' THEN 'door_rr' " +
                            "WHEN 'TRUNK_OPEN' THEN 'trunk' ELSE NULL END, " +
                        "details = 'Imported from legacy alert history; previous lifecycle state was not recorded.'"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notification_events_eventKey ON notification_events(eventKey)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notification_events_status_timestampMs ON notification_events(status, timestampMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_notification_events_category_status ON notification_events(category, status)")
            }
        }

        val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN isInterrupted INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8 = object : androidx.room.migration.Migration(7, 8) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_preferences ADD COLUMN launchCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_8_9 = object : androidx.room.migration.Migration(8, 9) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(
                    "DELETE FROM radio_favorites " +
                        "WHERE id NOT IN (" +
                        "SELECT MIN(id) FROM radio_favorites GROUP BY band, frequencyRaw" +
                        ")"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_radio_favorites_band_frequencyRaw " +
                        "ON radio_favorites(band, frequencyRaw)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "quick_cockpit.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                    .fallbackToDestructiveMigration(false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
