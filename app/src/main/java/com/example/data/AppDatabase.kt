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
    suspend fun update(trip: TripEntity)

    @Query("DELETE FROM trips")
    suspend fun deleteAll()
}

@Dao
interface FuelLogDao {
    @Query("SELECT * FROM fuel_logs ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<FuelLogEntity>>

    @Query("SELECT * FROM fuel_logs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FuelLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: FuelLogEntity)

    @Update
    suspend fun update(log: FuelLogEntity)

    @Query("DELETE FROM fuel_logs WHERE id = :id")
    suspend fun deleteById(id: Long)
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
    suspend fun update(item: MaintenanceEntity)

    @Query("DELETE FROM maintenance_items")
    suspend fun deleteAll()
}

@Dao
interface MaintenanceHistoryDao {
    @Query("SELECT * FROM maintenance_history ORDER BY servicedAtMs DESC LIMIT 2000")
    fun observeAll(): Flow<List<MaintenanceHistoryEntity>>

    @Query("SELECT * FROM maintenance_history ORDER BY servicedAtMs DESC")
    suspend fun getAll(): List<MaintenanceHistoryEntity>

    @Query("SELECT * FROM maintenance_history WHERE maintenanceItemId = :itemId ORDER BY servicedAtMs DESC")
    suspend fun getForItem(itemId: Long): List<MaintenanceHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: MaintenanceHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<MaintenanceHistoryEntity>)

    @Query("DELETE FROM maintenance_history")
    suspend fun deleteAll()
}

@Dao
interface AlertHistoryDao {
    @Query("SELECT * FROM alert_history ORDER BY timestampMs DESC LIMIT 100")
    fun observeRecent(): Flow<List<AlertHistoryEntity>>

    @Insert
    suspend fun insert(entry: AlertHistoryEntity)

    @Query("DELETE FROM alert_history")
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
    @Query("SELECT * FROM radio_favorites ORDER BY frequencyRaw ASC")
    fun observeAll(): Flow<List<RadioFavoriteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(fav: RadioFavoriteEntity)

    @Query("DELETE FROM radio_favorites WHERE id = :id")
    suspend fun deleteById(id: Long)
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
interface SteeringMappingDao {
    @Query("SELECT * FROM steering_mappings ORDER BY mcuCode ASC")
    fun observeAll(): Flow<List<SteeringMappingEntity>>

    @Query("SELECT COUNT(*) FROM steering_mappings")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(list: List<SteeringMappingEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(mapping: SteeringMappingEntity)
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pref: AppPreferenceEntity)
}

@Database(
    entities = [
        TripEntity::class,
        FuelLogEntity::class,
        MaintenanceEntity::class,
        MaintenanceHistoryEntity::class,
        AlertHistoryEntity::class,
        RadioFavoriteEntity::class,
        CustomStreamEntity::class,
        SteeringMappingEntity::class,
        ManualContactEntity::class,
        AppPreferenceEntity::class,
        TpmsHistoryEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun fuelLogDao(): FuelLogDao
    abstract fun maintenanceDao(): MaintenanceDao
    abstract fun maintenanceHistoryDao(): MaintenanceHistoryDao
    abstract fun alertHistoryDao(): AlertHistoryDao
    abstract fun radioFavoriteDao(): RadioFavoriteDao
    abstract fun customStreamDao(): CustomStreamDao
    abstract fun steeringMappingDao(): SteeringMappingDao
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "quick_cockpit.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
