package com.example.data

import android.content.Context
import com.example.model.WeatherState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Optional Open-Meteo weather fetcher with local offline cache.
 * Weather temperature is kept strictly separate from vehicle CAN ambient temperature.
 */
class WeatherRepository(
    private val context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val prefs = context.getSharedPreferences("weather_cache", Context.MODE_PRIVATE)
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val _weather = MutableStateFlow(loadCached())
    val weather: StateFlow<WeatherState> = _weather.asStateFlow()

    suspend fun refreshWeather(lat: Double, lon: Double, locationLabel: String) = withContext(ioDispatcher) {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current_weather=true"
        try {
            val req = Request.Builder().url(url).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    markStale("HTTP ${resp.code}")
                    return@withContext
                }
                val body = resp.body?.string() ?: run {
                    markStale("Empty body")
                    return@withContext
                }
                val json = JSONObject(body)
                val current = json.getJSONObject("current_weather")
                val temp = current.getDouble("temperature")
                val wind = current.optDouble("windspeed", 0.0)
                val code = current.optInt("weathercode", 0)
                val now = System.currentTimeMillis()
                val next = WeatherState(
                    temperatureC = temp,
                    windSpeedKmh = wind,
                    weatherCode = code,
                    locationLabel = locationLabel,
                    updatedAtMs = now,
                    isOfflineOrStale = false,
                    errorMessage = null
                )
                saveCache(next)
                _weather.value = next
            }
        } catch (t: Throwable) {
            markStale(t.message ?: "Offline")
        }
    }

    private fun markStale(err: String) {
        val cur = _weather.value
        _weather.value = cur.copy(isOfflineOrStale = true, errorMessage = err)
    }

    private fun saveCache(w: WeatherState) {
        prefs.edit()
            .putString("temp", w.temperatureC?.toString())
            .putString("wind", w.windSpeedKmh?.toString())
            .putInt("code", w.weatherCode ?: -1)
            .putString("loc", w.locationLabel)
            .putLong("ts", w.updatedAtMs)
            .apply()
    }

    private fun loadCached(): WeatherState {
        val temp = prefs.getString("temp", null)?.toDoubleOrNull()
        val wind = prefs.getString("wind", null)?.toDoubleOrNull()
        val code = prefs.getInt("code", -1).takeIf { it >= 0 }
        val loc = prefs.getString("loc", "") ?: ""
        val ts = prefs.getLong("ts", 0L)
        return WeatherState(
            temperatureC = temp,
            windSpeedKmh = wind,
            weatherCode = code,
            locationLabel = loc,
            updatedAtMs = ts,
            isOfflineOrStale = true
        )
    }
}
