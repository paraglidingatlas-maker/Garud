package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/*
 * Step 7 (1 Jan 2027): live wind stations, from winds.mobi, which joins Holfuy, Pioupiou, MeteoSwiss, the FFVL
 * beacons and many more in one service. The owner has their permission; the credit is shown on the map.
 * The model, the reader and the rules are pure (org.json only) and run in JVM tests; [WindStationStore] downloads.
 */

/** One station with its last reading. Speeds are km/h as the service gives them; [timeS] is Unix seconds. */
data class WindStation(
    val id: String, val name: String, val lat: Double, val lon: Double, val altM: Double, val provider: String,
    val timeS: Long, val dirDeg: Double, val avgKmh: Double, val maxKmh: Double, val tempC: Double? = null
) {
    fun ageMin(nowMs: Long): Long = (nowMs / 1000 - timeS) / 60
    val avgMs: Double get() = avgKmh / 3.6
    val maxMs: Double get() = maxKmh / 3.6
}

object WindStations {
    const val CREDIT = "Wind stations: winds.mobi"
    /** A reading older than this is drawn grey and never spoken. */
    const val STALE_MIN = 30L
    /** A reading older than this is not shown at all. */
    const val GONE_MIN = 180L
    /** Gusts from here on are strong for a paraglider, and from [TOO_STRONG_KMH] too strong: amber and red on the map. */
    const val STRONG_KMH = 25.0
    const val TOO_STRONG_KMH = 35.0

    /** Reads the service's answer: a list of stations. One with no reading or no place is left out. */
    fun parse(body: String): List<WindStation> {
        val a = JSONArray(body)
        val out = ArrayList<WindStation>(a.length())
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val last = o.optJSONObject("last") ?: continue
            val xy = o.optJSONObject("loc")?.optJSONArray("coordinates") ?: continue
            val lon = xy.optDouble(0); val lat = xy.optDouble(1)
            val dir = last.optDouble("w-dir"); val avg = last.optDouble("w-avg")
            val time = last.optLong("_id")
            if (lat.isNaN() || lon.isNaN() || dir.isNaN() || avg.isNaN() || time <= 0) continue
            if (o.optString("status") == "red") continue // the service's own mark for a station that is out of order
            val max = last.optDouble("w-max").let { if (it.isNaN()) avg else it }
            out += WindStation(o.optString("_id"), o.optString("short").ifEmpty { o.optString("name") }.take(40), lat, lon,
                o.optDouble("alt", Double.NaN), o.optString("pv-name"), time, dir, avg, max,
                last.optDouble("temp").takeIf { !it.isNaN() })
        }
        return out
    }

    /** 0 fine, 1 strong, 2 too strong, by the gust. */
    fun level(s: WindStation): Int = if (s.maxKmh >= TOO_STRONG_KMH) 2 else if (s.maxKmh >= STRONG_KMH) 1 else 0

    /** The stations worth drawing at [nowMs]: not older than [GONE_MIN]. */
    fun shown(all: List<WindStation>, nowMs: Long): List<WindStation> = all.filter { it.ageMin(nowMs) in -10..GONE_MIN }

    /**
     * The station to speak: the nearest with a reading younger than [STALE_MIN], within [maxDistM], and not more
     * than [maxBelowM] below or above the pilot when both heights are known (a valley station says little at 3,000 m).
     */
    fun toSpeak(all: List<WindStation>, lat: Double, lon: Double, altM: Double?, nowMs: Long,
                maxDistM: Double = 15_000.0, maxHeightM: Double = 1_200.0): WindStation? =
        all.asSequence().filter { it.ageMin(nowMs) in -10..STALE_MIN }
            .filter { altM == null || it.altM.isNaN() || kotlin.math.abs(it.altM - altM) <= maxHeightM }
            .map { it to Stats.haversine(lat, lon, it.lat, it.lon) }.filter { it.second <= maxDistM }
            .minByOrNull { it.second }?.first

    fun url(lat: Double, lon: Double, radiusM: Int, limit: Int): String = String.format(Locale.US,
        "https://winds.mobi/api/2.3/stations/?near-lat=%.4f&near-lon=%.4f&near-distance=%d&limit=%d" +
            "&keys=short&keys=name&keys=loc&keys=alt&keys=status&keys=pv-name&keys=last._id&keys=last.w-dir&keys=last.w-avg&keys=last.w-max&keys=last.temp",
        lat, lon, radiusM, limit)
}

/** The stations round the place last asked about, kept in memory and as one small file for the next start. */
object WindStationStore {
    const val RADIUS_M = 50_000
    const val LIMIT = 80
    /** Asked again no sooner than this, and sooner only after moving [MOVE_M]. */
    const val REFRESH_MS = 5 * 60_000L
    private const val MOVE_M = 15_000.0

    class Loaded(val items: List<WindStation>, val fetchedMs: Long, val lat: Double, val lon: Double)

    private val _near = MutableStateFlow<Loaded?>(null)
    val near: StateFlow<Loaded?> = _near
    @Volatile private var busy = false
    @Volatile private var triedMs = 0L

    private fun file(c: Context) = File(c.filesDir, "windstations.json")

    /** True when a new download is due for this place. */
    fun due(lat: Double, lon: Double, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (busy || nowMs - triedMs < 60_000) return false
        val l = _near.value ?: return true
        return nowMs - l.fetchedMs >= REFRESH_MS || Stats.haversine(l.lat, l.lon, lat, lon) > MOVE_M
    }

    /**
     * Downloads the stations round a point when due. Blocking: call it off the main thread. No signal or an error
     * leaves the last answer in place. Returns what is known afterwards.
     */
    fun refresh(c: Context, lat: Double, lon: Double, force: Boolean = false): Loaded? {
        if (_near.value == null) restore(c)
        if (!force && !due(lat, lon)) return _near.value
        busy = true
        triedMs = System.currentTimeMillis()
        try {
            val body = get(WindStations.url(lat, lon, RADIUS_M, LIMIT))
            val l = Loaded(WindStations.parse(body), System.currentTimeMillis(), lat, lon)
            _near.value = l
            try {
                file(c).writeText(JSONObject().put("fetchedMs", l.fetchedMs).put("lat", lat).put("lon", lon).put("body", body).toString())
            } catch (_: Exception) {}
        } catch (_: Exception) {
            // Kept quiet: the map shows the last readings with their age.
        } finally { busy = false }
        return _near.value
    }

    private fun restore(c: Context) {
        try {
            val o = JSONObject(file(c).readText())
            _near.value = Loaded(WindStations.parse(o.getString("body")), o.getLong("fetchedMs"), o.getDouble("lat"), o.getDouble("lon"))
        } catch (_: Exception) {}
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "Garud")
        c.setRequestProperty("Accept", "application/json")
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }
}
