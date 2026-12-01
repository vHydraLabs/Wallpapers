package studio.wallpapers.weather

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume

private val Context.weatherStore by preferencesDataStore("local_weather")
private val snapshot = stringPreferencesKey("conditions_v1")
internal const val REFRESH_MS = 30 * 60_000L
internal class AreaUnavailable : IOException()

internal class WeatherRepository(private val context: Context) {
    private val mutex = Mutex()
    private var lastAttempt: Long? = null
    val readings = context.weatherStore.data.map { prefs ->
        prefs[snapshot]?.let { runCatching { decode(JSONObject(it)) }.getOrNull() }
    }

    fun permitted() = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh(explicit: Boolean = false): Conditions? = mutex.withLock {
        val old = readings.first()
        if (!permitted() || (!explicit && old == null)) return@withLock old
        val now = System.currentTimeMillis()
        val elapsed = SystemClock.elapsedRealtime()
        if (!explicit && (old != null && now - old.fetched in 0 until REFRESH_MS ||
                lastAttempt?.let { elapsed - it < 300_000L } == true)) return@withLock old
        lastAttempt = elapsed
        val fix = deviceArea()
        val area = fix ?: (if (!explicit) old?.area else null) ?: throw AreaUnavailable()
        if (!permitted()) return@withLock old
        val reading = withContext(Dispatchers.IO) { fetch(area) }
        context.weatherStore.edit { it[snapshot] = encode(reading).toString() }
        reading
    }

    // Background launchers may restrict location access. Keep refreshing the saved area
    // until Android supplies a recent approximate fix. Never request background permission.
    @SuppressLint("MissingPermission")
    private suspend fun deviceArea(): Area? {
        val manager = context.getSystemService(LocationManager::class.java)
        fun recent(fix: Location?) = fix?.takeIf { it.elapsedRealtimeAgeMillis in 0..900_000 }
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER)
        val last = (providers + LocationManager.PASSIVE_PROVIDER).mapNotNull {
            runCatching { recent(manager.getLastKnownLocation(it)) }.getOrNull()
        }.maxByOrNull { it.elapsedRealtimeNanos }
        if (last != null) return Area.approximate(last.latitude, last.longitude)
        for (provider in providers) {
            if (!runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)) continue
            val fix = withTimeoutOrNull(5_000L) {
                suspendCancellableCoroutine<Location?> { c ->
                    val signal = CancellationSignal()
                    c.invokeOnCancellation { signal.cancel() }
                    try { manager.getCurrentLocation(provider, signal, context.mainExecutor) { c.resume(it) } }
                    catch (_: SecurityException) { c.resume(null) }
                    catch (_: IllegalArgumentException) { c.resume(null) }
                }
            }
            if (fix != null) return Area.approximate(fix.latitude, fix.longitude)
        }
        return null
    }

    private fun fetch(area: Area): Conditions {
        val fields = "weather_code,cloud_cover,precipitation,wind_speed_10m,wind_direction_10m,wind_gusts_10m"
        val url = URL("https://api.open-meteo.com/v1/forecast?latitude=${area.lat}&longitude=${area.lon}" +
            "&current=$fields&wind_speed_unit=ms&timeformat=unixtime")
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            if (connection.responseCode != 200) throw IOException("Weather service unavailable")
            val json = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            return fromCurrent(area, json.getJSONObject("current"), System.currentTimeMillis())
        } finally { connection.disconnect() }
    }

    companion object {
        internal fun fromCurrent(area: Area, cur: JSONObject, now: Long): Conditions {
            val interval = cur.getInt("interval")
            require(interval > 0)
            val code = cur.getInt("weather_code")
            require(code in setOf(0,1,2,3,45,48,51,53,55,56,57,61,63,65,66,67,71,73,75,77,80,81,82,85,86,95,96,99))
            return Conditions(area, cur.getLong("time") * 1000, now, code,
                cur.getDouble("cloud_cover").toFloat().coerceIn(0f,100f) / 100f,
                (cur.getDouble("precipitation") * 3600 / interval).toFloat().coerceAtLeast(0f),
                cur.getDouble("wind_speed_10m").toFloat().coerceAtLeast(0f),
                cur.getDouble("wind_direction_10m").toFloat(), cur.getDouble("wind_gusts_10m").toFloat())
        }

        internal fun encode(c: Conditions) = JSONObject().put("lat",c.area.lat).put("lon",c.area.lon)
            .put("observed",c.observed).put("fetched",c.fetched).put("code",c.code)
            .put("cloud",c.cloud.toDouble()).put("rain",c.precipitation.toDouble())
            .put("wind",c.wind.toDouble()).put("bearing",c.bearing.toDouble()).put("gust",c.gust.toDouble())

        internal fun decode(j: JSONObject) = Conditions(Area(j.getDouble("lat"),j.getDouble("lon")),
            j.getLong("observed"),j.getLong("fetched"),j.getInt("code"), j.getDouble("cloud").toFloat(),
            j.getDouble("rain").toFloat(),j.getDouble("wind").toFloat(),j.getDouble("bearing").toFloat(),j.getDouble("gust").toFloat())
    }
}
