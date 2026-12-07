package com.example.data

import android.content.Context
import android.provider.Settings
import com.example.model.FactoryMaintenanceReminder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Local 26-item Saipa Quick maintenance book (unconfigured intervals until owner edits)
 * plus dynamic reader for ZhongHong factory Settings.System maintenance reminders.
 */
class MaintenanceRepository(
    private val context: Context,
    private val maintenanceDao: MaintenanceDao,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    val items: Flow<List<MaintenanceEntity>> = maintenanceDao.observeAll()

    private val _factoryReminders = MutableStateFlow<List<FactoryMaintenanceReminder>>(emptyList())
    val factoryReminders: StateFlow<List<FactoryMaintenanceReminder>> = _factoryReminders.asStateFlow()

    companion object {
        val DEFAULT_CATALOGUE_KEYS = listOf(
            "maint_coolant_inspect",
            "maint_engine_oil_level",
            "maint_tyres_wheels",
            "maint_washer_fluid",
            "maint_alternator_belt",
            "maint_engine_oil_replace",
            "maint_oil_filter_replace",
            "maint_timing_belt",
            "maint_spark_plugs",
            "maint_air_filter",
            "maint_fuel_line",
            "maint_battery",
            "maint_electrical",
            "maint_brake_hoses",
            "maint_parking_brake",
            "maint_brake_fluid",
            "maint_brake_pads_discs",
            "maint_suspension",
            "maint_brake_pedal",
            "maint_cabin_filter",
            "maint_trans_fluid_inspect",
            "maint_coolant_replace",
            "maint_ext_fuel_filter",
            "maint_tyre_replace",
            "maint_cvt_fluid_filter",
            "maint_int_fuel_filter"
        )

        val FACTORY_KEYS = listOf(
            "CAR_ENGINE_OIL_CHANGE_REMAIN_TYPE" to "maint_engine_oil_replace",
            "CAR_ENGINE_OIR_FILTER_CHANGE_REMAIN_TYPE" to "maint_oil_filter_replace",
            "CAR_ENGINE_AIR_FILTER_CHANGE_REMAIN_TYPE" to "maint_air_filter",
            "CAR_FUEL_FILTER_CHANGE_REMAIN_TYPE" to "maint_ext_fuel_filter"
        )

        fun parseFactoryMaintenanceValue(
            key: String,
            labelKey: String,
            rawValue: String?,
            currentOdoKm: Double?
        ): FactoryMaintenanceReminder? {
            if (rawValue.isNullOrBlank()) return null
            val parts = rawValue.trim().split("_")
            if (parts.size != 2) return null
            val interval = parts[0].toIntOrNull() ?: return null
            val prevOdo = parts[1].toIntOrNull() ?: return null
            val remaining = currentOdoKm?.let { (interval - (it.toInt() - prevOdo)) }
            return FactoryMaintenanceReminder(
                key = key,
                labelKey = labelKey,
                targetIntervalKm = interval,
                previousServiceOdoKm = prevOdo,
                remainingKm = remaining
            )
        }
    }

    fun seedAndRefresh(currentOdoKm: Double?) {
        scope.launch(ioDispatcher) {
            if (maintenanceDao.count() == 0) {
                val seeded = DEFAULT_CATALOGUE_KEYS.mapIndexed { idx, key ->
                    MaintenanceEntity(
                        sortOrder = idx + 1,
                        titleKey = key,
                        intervalKm = null,   // Owner-configurable; never hard-coded from another car
                        intervalDays = null,
                        lastServiceOdoKm = null,
                        lastServiceDateMs = null
                    )
                }
                maintenanceDao.insertAll(seeded)
            }
            refreshFactoryReminders(currentOdoKm)
        }
    }

    fun refreshFactoryReminders(currentOdoKm: Double?) {
        val list = FACTORY_KEYS.mapNotNull { (sysKey, labelKey) ->
            val raw = try {
                Settings.System.getString(context.contentResolver, sysKey)
            } catch (_: Throwable) {
                null
            }
            parseFactoryMaintenanceValue(sysKey, labelKey, raw, currentOdoKm)
        }
        _factoryReminders.value = list
    }

    suspend fun updateItem(item: MaintenanceEntity) {
        maintenanceDao.update(item)
    }

    suspend fun markServicedNow(item: MaintenanceEntity, currentOdoKm: Double?) {
        maintenanceDao.update(
            item.copy(
                lastServiceOdoKm = currentOdoKm ?: item.lastServiceOdoKm,
                lastServiceDateMs = System.currentTimeMillis()
            )
        )
    }
}
