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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: FuelLogEntity)

    @Query("DELETE FROM fuel_logs WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface MaintenanceDao {
    @Query("SELECT * FROM maintenance_items ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<MaintenanceEntity>>

    @Query("SELECT COUNT(*) FROM maintenance_items")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<MaintenanceEntity>)

    @Update
    suspend fun update(item: MaintenanceEntity)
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
    @Query("SELECT * FROM custom_streams ORDER BY name ASC")
    fun observeAll(): Flow<List<CustomStreamEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(stream: CustomStreamEntity)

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
        AlertHistoryEntity::class,
        RadioFavoriteEntity::class,
        CustomStreamEntity::class,
        SteeringMappingEntity::class,
        ManualContactEntity::class,
        AppPreferenceEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun fuelLogDao(): FuelLogDao
    abstract fun maintenanceDao(): MaintenanceDao
    abstract fun alertHistoryDao(): AlertHistoryDao
    abstract fun radioFavoriteDao(): RadioFavoriteDao
    abstract fun customStreamDao(): CustomStreamDao
    abstract fun steeringMappingDao(): SteeringMappingDao
    abstract fun manualContactDao(): ManualContactDao
    abstract fun appPreferenceDao(): AppPreferenceDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "quick_cockpit.db"
                ).fallbackToDestructiveMigration(false).build().also { INSTANCE = it }
            }
        }
    }
}
