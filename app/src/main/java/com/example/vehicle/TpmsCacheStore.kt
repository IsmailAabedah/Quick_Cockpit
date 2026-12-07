package com.example.vehicle

import android.content.Context
import android.content.SharedPreferences
import com.example.model.SignalStatus
import com.example.model.TpmsState
import com.example.model.TpmsWheelState
import com.example.model.WheelPosition
import org.json.JSONObject

/**
 * Persists the last valid TPMS reading per wheel so cold starts or transient BCM/RF dropouts
 * immediately display last-known pressure marked as cached (`isCached = true`, `STALE`)
 * rather than resetting back to "waiting for sensor".
 */
class TpmsCacheStore(context: Context? = null) {
    companion object {
        private const val PREFS_NAME = "quick_cockpit_tpms_cache"
        private const val KEY_JSON = "tpms_wheels_v1"
    }

    private val prefs: SharedPreferences? =
        context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var memoryCache: Map<WheelPosition, TpmsWheelState> = loadFromPrefs()

    fun saveIfValid(live: TpmsState) {
        if (!live.hasAnyReadablePressure && !live.systemConfigured) return
        val updated = memoryCache.toMutableMap()
        var changed = false
        live.wheels.forEach { w ->
            if (w.pressureBar != null && w.isReady && !w.isCached) {
                updated[w.position] = w
                changed = true
            }
        }
        if (!changed) return
        memoryCache = updated
        persistToPrefs(updated)
    }

    fun mergeWithCache(live: TpmsState, liveFreshness: SignalStatus): TpmsState {
        if (live.status == SignalStatus.LIVE && live.wheels.all { it.pressureBar != null }) {
            return live
        }
        val cache = memoryCache
        fun mergeWheel(w: TpmsWheelState): TpmsWheelState {
            if (w.pressureBar != null && (liveFreshness == SignalStatus.LIVE || liveFreshness == SignalStatus.STALE)) {
                return w.copy(status = liveFreshness, isCached = false)
            }
            val cached = cache[w.position]
            if (cached != null && cached.pressureBar != null) {
                return cached.copy(
                    isCached = true,
                    isReady = false,
                    status = SignalStatus.STALE
                )
            }
            return w
        }

        val fl = mergeWheel(live.fl)
        val fr = mergeWheel(live.fr)
        val rl = mergeWheel(live.rl)
        val rr = mergeWheel(live.rr)
        val anyCached = listOf(fl, fr, rl, rr).any { it.isCached }
        val resolvedStatus = when {
            liveFreshness == SignalStatus.LIVE -> SignalStatus.LIVE
            anyCached -> SignalStatus.STALE
            else -> live.status
        }
        val maxTs = maxOf(
            live.updatedAtMs,
            fl.updatedAtMs,
            fr.updatedAtMs,
            rl.updatedAtMs,
            rr.updatedAtMs
        )
        return live.copy(
            systemConfigured = live.systemConfigured || anyCached,
            fl = fl,
            fr = fr,
            rl = rl,
            rr = rr,
            updatedAtMs = maxTs,
            status = resolvedStatus
        )
    }

    fun clear() {
        memoryCache = emptyMap()
        prefs?.edit()?.remove(KEY_JSON)?.apply()
    }

    private fun loadFromPrefs(): Map<WheelPosition, TpmsWheelState> {
        val raw = prefs?.getString(KEY_JSON, null) ?: return emptyMap()
        return try {
            val root = JSONObject(raw)
            val map = mutableMapOf<WheelPosition, TpmsWheelState>()
            WheelPosition.entries.forEach { pos ->
                val obj = root.optJSONObject(pos.name) ?: return@forEach
                val pressure = if (obj.has("pressure")) obj.getDouble("pressure") else null
                if (pressure != null) {
                    val temp = if (obj.has("temp") && !obj.isNull("temp")) obj.getInt("temp") else null
                    map[pos] = TpmsWheelState(
                        position = pos,
                        pressureBar = pressure,
                        temperatureC = temp,
                        pressureStatus = obj.optInt("pStatus", 0),
                        tempStatus = obj.optInt("tStatus", 0),
                        sensorError = obj.optBoolean("err", false),
                        airLeakError = obj.optBoolean("leak", false),
                        lowBattery = obj.optBoolean("lowBat", false),
                        selfLocalized = obj.optBoolean("loc", true),
                        systemConfigured = obj.optBoolean("cfg", true),
                        isReady = false,
                        isCached = true,
                        status = SignalStatus.STALE,
                        updatedAtMs = obj.optLong("ts", 0L)
                    )
                }
            }
            map
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    private fun persistToPrefs(cache: Map<WheelPosition, TpmsWheelState>) {
        val p = prefs ?: return
        try {
            val root = JSONObject()
            cache.forEach { (pos, w) ->
                if (w.pressureBar != null) {
                    root.put(
                        pos.name,
                        JSONObject().apply {
                            put("pressure", w.pressureBar)
                            if (w.temperatureC != null) put("temp", w.temperatureC)
                            put("pStatus", w.pressureStatus)
                            put("tStatus", w.tempStatus)
                            put("err", w.sensorError)
                            put("leak", w.airLeakError)
                            put("lowBat", w.lowBattery)
                            put("loc", w.selfLocalized)
                            put("cfg", w.systemConfigured)
                            put("ts", w.updatedAtMs)
                        }
                    )
                }
            }
            p.edit().putString(KEY_JSON, root.toString()).apply()
        } catch (_: Throwable) {
        }
    }
}
