package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/** Where a forecast is for: a name to show, the point, and the ground height when known (else NaN). */
data class WeatherPlace(val name: String, val lat: Double, val lon: Double, val elevM: Double = Double.NaN) {
    /** Cache key: the point rounded to about a kilometre. */
    val key: String get() = String.format(Locale.US, "%.2f_%.2f", lat, lon)
}

/** A forecast as saved: the place it was asked for and when it was downloaded. */
data class WeatherSaved(
    val place: WeatherPlace, val fetchedMs: Long, val forecast: WeatherForecast,
    /** Pack A: the same days from several models, when the second download worked (else null). */
    val models: ModelSet? = null
) {
    /** Ground height to work from: the place's own height when known, else the forecast model's. */
    val groundM: Double get() = place.elevM.takeIf { !it.isNaN() } ?: forecast.elevationM
}

/** What the weather screen and tiles show: the forecast (maybe old), whether a download is running, and any problem. */
data class WeatherState(val saved: WeatherSaved? = null, val loading: Boolean = false, val problem: String? = null)

/**
 * Downloads Open-Meteo forecasts and keeps the last one per place in files/weather/. Offline, the saved
 * one is shown with its age. All file and network work runs on the IO dispatcher.
 */
object WeatherStore {
    private val _state = MutableStateFlow(WeatherState())
    val state: StateFlow<WeatherState> = _state
    private val lock = Mutex()

    private fun dir(context: Context) = File(context.filesDir, "weather").apply { mkdirs() }

    /** Shows the saved forecast for [place], then downloads a new one if it is missing or older than an hour (or [force]). */
    suspend fun refresh(context: Context, place: WeatherPlace, force: Boolean = false) = lock.withLock {
        val cached = withContext(Dispatchers.IO) { load(context, place) }
        val now = System.currentTimeMillis()
        _state.value = WeatherState(cached, loading = false, problem = null)
        if (!force && cached != null && !Weather.needsRefresh(cached.fetchedMs, now)) return@withLock
        _state.value = WeatherState(cached, loading = true)
        val fresh = withContext(Dispatchers.IO) {
            try {
                val body = download(Weather.url(place.lat, place.lon))
                // Pack A: a second, small request for the other models. Its failure never loses the forecast.
                val modelsBody = try { download(DayAirs.modelsUrl(place.lat, place.lon)) } catch (e: Exception) { null }
                val models = modelsBody?.let { runCatching { DayAirs.parseModels(it) }.getOrNull() }
                val f = DayAirs.fill(Weather.parse(body), models)
                val saved = WeatherSaved(place, System.currentTimeMillis(), f, models)
                save(context, place, saved.fetchedMs, body, modelsBody.takeIf { models != null })
                saved
            } catch (e: Exception) { null }
        }
        _state.value = if (fresh != null) WeatherState(fresh)
            else WeatherState(cached, problem = if (cached != null) tr("No signal: showing the last forecast") else tr("No forecast yet: it needs signal once"))
    }

    /** One GET, as text. Throws on anything but 200 (the code is in the message: "HTTP 400"). */
    internal fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", tr("Garud"))
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    private fun save(context: Context, place: WeatherPlace, fetchedMs: Long, body: String, modelsBody: String? = null) {
        val o = JSONObject()
            .put("fetchedMs", fetchedMs)
            .put("name", place.name).put("lat", place.lat).put("lon", place.lon)
            .put("elev", if (place.elevM.isNaN()) JSONObject.NULL else place.elevM)
            .put("response", body)
        if (modelsBody != null) o.put("models", modelsBody)
        val f = File(dir(context), "${place.key}.json")
        val tmp = File(f.path + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(f)
        runCatching { keepDay(context, place, o.toString(), body) }
    }

    // ---------- A5: the forecast of each day, kept for the debrief ----------

    private fun daysDir(context: Context) = File(dir(context), "days").apply { mkdirs() }

    /**
     * Keeps this download as "the forecast of today" for the place: the last one from before 10:00 local time, or
     * the first of the day when there was none that early. Files older than [KEEP_DAYS] days are removed.
     */
    private fun keepDay(context: Context, place: WeatherPlace, saved: String, body: String) {
        val o = JSONObject(body)
        val now = System.currentTimeMillis()
        val local = DayChecks.localStamp(now, o.optInt("utc_offset_seconds", 0))
        val date = local.substringBefore('T')
        val f = File(daysDir(context), "${date}_${place.key}.json")
        if (!f.exists() || (local.substringAfter('T').toIntOrNull() ?: 12) < DayChecks.KEPT_BEFORE_HOUR) f.writeText(saved)
        val oldest = DayChecks.localStamp(now - KEEP_DAYS * 86_400_000L, 0).substringBefore('T')
        daysDir(context).listFiles()?.filter { it.name.substringBefore('_') < oldest }?.forEach { it.delete() }
    }

    private const val KEEP_DAYS = 21

    /** The kept forecast of [date] asked for nearest to a point, within [DayChecks.NEAR_KM]. Reads files: call on IO. */
    fun keptDay(context: Context, date: String, lat: Double, lon: Double): WeatherSaved? =
        daysDir(context).listFiles()?.filter { it.name.startsWith("${date}_") }?.mapNotNull { read(it, null) }
            ?.map { it to Stats.haversine(lat, lon, it.place.lat, it.place.lon) / 1000.0 }
            ?.filter { it.second <= DayChecks.NEAR_KM }?.minByOrNull { it.second }?.first

    /** The saved forecast for [place]'s cache key, or null. Reads a file: not on the main thread. */
    fun load(context: Context, place: WeatherPlace): WeatherSaved? {
        val f = File(dir(context), "${place.key}.json")
        if (!f.exists()) return null
        return read(f, place)
    }

    /** Reads a saved forecast file; [place] null: the place written in the file. */
    private fun read(f: File, place: WeatherPlace?): WeatherSaved? = try {
        val o = JSONObject(f.readText())
        val models = o.optString("models", "").takeIf { it.isNotEmpty() }?.let { runCatching { DayAirs.parseModels(it) }.getOrNull() }
        val p = place ?: WeatherPlace(o.optString("name"), o.getDouble("lat"), o.getDouble("lon"), if (o.isNull("elev")) Double.NaN else o.optDouble("elev"))
        WeatherSaved(p, o.getLong("fetchedMs"), DayAirs.fill(Weather.parse(o.getString("response")), models), models)
    } catch (e: Exception) { null }
}
