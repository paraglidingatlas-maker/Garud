package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/** Wave 7, 7.7: the forecasts for many places from one download, by place key, and when it was made. */
data class FlyableSaved(val fetchedMs: Long, val forecasts: Map<String, WeatherForecast>)

data class FlyableState(val saved: FlyableSaved? = null, val loading: Boolean = false, val problem: String? = null)

/**
 * Wave 7, 7.7: one Open-Meteo request for all the pilot's places (it takes lists of latitudes and longitudes), cached in
 * files/flyable.json. Offline the last download is used, with its age. Refreshed by hand, and by itself at most once an
 * hour (or when a place has no forecast yet). File and network work run on the IO dispatcher.
 */
object FlyableStore {
    private const val FILE = "flyable.json"
    private val _state = MutableStateFlow(FlyableState())
    val state: StateFlow<FlyableState> = _state
    private val lock = Mutex()
    /**
     * The last automatic download that failed, so a failing one is not retried on every visit. Only failures wait: after
     * a good download a newly saved place is fetched at once.
     */
    @Volatile private var lastFailMs = 0L

    /** The request for [points]: the same values as the single forecast, for every point at once. */
    fun url(points: List<Pair<Double, Double>>): String {
        fun list(f: (Pair<Double, Double>) -> Double) = points.joinToString(",") { String.format(Locale.US, "%.4f", f(it)) }
        return Weather.url(0.0, 0.0).replace("latitude=0.0000&longitude=0.0000", "latitude=${list { it.first }}&longitude=${list { it.second }}")
    }

    /** One forecast per point, in the order asked: Open-Meteo answers a list with an array, a single point with an object. */
    fun parseMany(json: String): List<WeatherForecast> {
        val t = json.trimStart()
        return if (t.startsWith("[")) JSONArray(t).let { a -> (0 until a.length()).map { Weather.parse(a.getJSONObject(it).toString()) } }
        else listOf(Weather.parse(t))
    }

    /** Pairs the parsed forecasts with the keys they were asked for; a short answer leaves the rest out. */
    fun byKey(keys: List<String>, forecasts: List<WeatherForecast>): Map<String, WeatherForecast> =
        keys.zip(forecasts).toMap()

    /**
     * Whether to download without being asked: missing places, or the last download over an hour old; not within an
     * hour of a failed try ([lastFailMs]).
     */
    fun shouldFetch(saved: FlyableSaved?, keys: List<String>, nowMs: Long, lastFailMs: Long = 0L): Boolean {
        if (keys.isEmpty()) return false
        if (nowMs - lastFailMs < Weather.REFRESH_MS && lastFailMs > 0) return false
        if (saved == null) return true
        return Weather.needsRefresh(saved.fetchedMs, nowMs) || keys.any { it !in saved.forecasts }
    }

    /** Shows the saved forecasts, then downloads new ones for [places] if [shouldFetch] (or [force]). */
    suspend fun refresh(context: Context, places: List<FlyPlace>, force: Boolean = false) = lock.withLock {
        val cached = withContext(Dispatchers.IO) { load(context) }
        _state.value = FlyableState(cached)
        val keys = places.map { it.key }
        val now = System.currentTimeMillis()
        if (!force && !shouldFetch(cached, keys, now, lastFailMs)) return@withLock
        if (keys.isEmpty()) return@withLock
        _state.value = FlyableState(cached, loading = true)
        val fresh = withContext(Dispatchers.IO) {
            try {
                val body = download(url(places.map { it.lat to it.lon }))
                val saved = FlyableSaved(System.currentTimeMillis(), byKey(keys, parseMany(body)))
                save(context, saved.fetchedMs, keys, body)
                saved
            } catch (e: Exception) { null }
        }
        lastFailMs = if (fresh != null) 0L else now
        _state.value = if (fresh != null) FlyableState(fresh)
            else FlyableState(cached, problem = if (cached != null) tr("No signal: showing the last forecast") else tr("No forecast yet: it needs signal once"))
    }

    /** Step 12: the raw forecast answer for [points], for the background look at watched sites. Blocking; throws. */
    fun fetch(points: List<Pair<Double, Double>>): String = download(url(points))

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", tr("Garud"))
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    private fun save(context: Context, fetchedMs: Long, keys: List<String>, body: String) {
        val o = JSONObject().put("fetchedMs", fetchedMs).put("keys", JSONArray(keys)).put("response", body)
        val f = File(context.filesDir, FILE)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
    }

    /** The last download, or null. Reads a file: not on the main thread. */
    fun load(context: Context): FlyableSaved? {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return null
        return try {
            val o = JSONObject(f.readText())
            val a = o.getJSONArray("keys")
            val keys = (0 until a.length()).map { a.getString(it) }
            FlyableSaved(o.getLong("fetchedMs"), byKey(keys, parseMany(o.getString("response"))))
        } catch (e: Exception) { null }
    }
}
