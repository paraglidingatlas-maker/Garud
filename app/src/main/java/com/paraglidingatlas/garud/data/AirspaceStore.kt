package com.paraglidingatlas.garud.data

import android.content.Context
import com.paraglidingatlas.garud.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/**
 * Downloads OpenAIP airspace for an area and keeps it on the phone (I2, beta). One JSON file per saved
 * area in files/airspace/, holding the raw OpenAIP items and the download date, so the parser is the same
 * for a fresh download and the offline copy. Every call here does network or file work: never call it on
 * the main thread.
 *
 * The API key is the one typed in settings, else the one built into the app. It is sent only in the
 * request header and never written to a file or a log.
 */
object AirspaceStore {
    const val AREA_RADIUS_M = 60_000
    /** Shown as old from this age; refreshed automatically from [REFRESH_DAYS]. */
    const val OLD_DAYS = 28
    const val REFRESH_DAYS = 7
    private const val API = "https://api.core.openaip.net/api/airspaces"
    private const val PAGE_LIMIT = 1000
    private const val MAX_PAGES = 8

    /**
     * Airspace saved around the place last asked about, and when it was downloaded. [areas] are the saved
     * areas it came from, each (centre lat, centre lon, radius m), so a caller can tell when it leaves them.
     */
    data class Loaded(
        val items: List<Airspace>, val savedMs: Long, val lat: Double, val lon: Double,
        val areas: List<DoubleArray> = emptyList()
    )

    private val _near = MutableStateFlow<Loaded?>(null)
    /** What the maps draw and the flight warns about; null when nothing is saved for the area. */
    val near: StateFlow<Loaded?> = _near

    /** The key to use: the pilot's own when typed, else the app's. Empty means airspace is off. */
    fun key(p: Prefs): String = p.openAipKey.trim().ifEmpty { BuildConfig.OPENAIP_API_KEY }

    fun hasKey(p: Prefs): Boolean = key(p).isNotEmpty()

    private fun dir(c: Context) = File(c.filesDir, "airspace").apply { mkdirs() }

    private fun fileFor(c: Context, lat: Double, lon: Double) =
        File(dir(c), String.format(Locale.US, "area_%.2f_%.2f.json", lat, lon))

    /**
     * Downloads the airspace within [AREA_RADIUS_M] of a point and saves it. Returns the number of
     * airspaces saved; throws on a network or server error (the message is safe to show, no key in it).
     */
    fun download(c: Context, lat: Double, lon: Double, key: String): Int {
        require(key.isNotEmpty()) { tr("No OpenAIP key") }
        val all = try {
            fetchAll(lat, lon, key, String.format(Locale.US, "pos=%.5f,%.5f&dist=%d", lat, lon, AREA_RADIUS_M))
        } catch (e: KeyRefused) {
            throw e
        } catch (e: java.io.IOException) {
            // The position search can be refused by the server's firewall on some networks (seen from a data
            // centre, Dec 2026). Then the whole country is fetched and cut down to the area here.
            val cc = countryOf(c, lat, lon) ?: throw e
            fetchAll(lat, lon, key, "country=$cc")
        }
        val o = JSONObject().put("v", 1).put("savedMs", System.currentTimeMillis()).put("lat", lat).put("lon", lon)
            .put("radiusM", AREA_RADIUS_M).put("items", all)
        val f = fileFor(c, lat, lon)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        // Older saves whose centre is close to this one are replaced by it.
        dir(c).listFiles()?.filter { it != f && it.name.endsWith(".json") }?.forEach { g ->
            val h = header(g) ?: return@forEach
            if (Stats.haversine(h.first, h.second, lat, lon) < 5_000) g.delete()
        }
        loadNear(c, lat, lon)
        return AirspaceParser.items(all).size
    }

    /** The key was refused: no point trying another query. */
    class KeyRefused(msg: String) : java.io.IOException(msg)

    /** Every page of one query, kept only where it reaches the area. */
    private fun fetchAll(lat: Double, lon: Double, key: String, query: String): JSONArray {
        val all = JSONArray()
        var page = 1
        while (page <= MAX_PAGES) {
            val url = String.format(Locale.US, "%s?%s&limit=%d&page=%d", API, query, PAGE_LIMIT, page)
            val body = get(url, key)
            val p = AirspaceParser.page(body)
            // Kept only when it reaches the area, in case the server ever ignores the position filter.
            for (i in 0 until p.raw.length()) {
                val raw = p.raw.optJSONObject(i) ?: continue
                val a = AirspaceParser.item(raw) ?: continue
                if (AirspaceGeo.near(lat, lon, a, AREA_RADIUS_M.toDouble())) all.put(raw)
            }
            if (page >= p.totalPages || p.raw.length() == 0) break
            page++
        }
        return all
    }

    /** ISO country code of a point from the phone's geocoder (needs signal), else null. */
    private fun countryOf(c: Context, lat: Double, lon: Double): String? = try {
        if (!android.location.Geocoder.isPresent()) null
        else {
            @Suppress("DEPRECATION")
            android.location.Geocoder(c, Locale.UK).getFromLocation(lat, lon, 1)?.firstOrNull()?.countryCode
                ?.uppercase(Locale.US)?.takeIf { it.length == 2 && it.all { ch -> ch in 'A'..'Z' } }
        }
    } catch (_: Exception) { null }

    private fun get(url: String, key: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("x-openaip-api-key", key)
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", tr("Garud/{0} (Android)", BuildConfig.VERSION_NAME))
            val code = conn.responseCode
            val json = conn.contentType?.contains("json") == true
            // The API's own refusal is JSON; a firewall's refusal is a web page and says nothing about the key.
            if ((code == 401 || code == 403) && json) throw KeyRefused(tr("OpenAIP refused the key (HTTP {0}). Check the key in settings", code))
            if (code !in 200..299) throw java.io.IOException(tr("OpenAIP answered HTTP {0}. Try again later", code))
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /** (lat, lon, savedMs) of a saved area without parsing its items. */
    private fun header(f: File): Triple<Double, Double, Long>? = try {
        val o = JSONObject(f.readText())
        Triple(o.getDouble("lat"), o.getDouble("lon"), o.optLong("savedMs"))
    } catch (_: Exception) { null }

    /** When the newest save covering the point was downloaded, or null when none covers it. */
    fun savedMsNear(c: Context, lat: Double, lon: Double): Long? =
        dir(c).listFiles()?.filter { it.name.endsWith(".json") }?.mapNotNull { header(it) }
            ?.filter { Stats.haversine(it.first, it.second, lat, lon) < AREA_RADIUS_M - 20_000 }
            ?.maxOfOrNull { it.third }

    /**
     * Loads every saved area whose circle reaches the point (duplicates by id merged; the oldest download
     * date is the one reported) and returns it. With [publish] (the maps and the goal screen) it also becomes
     * [near]; the in-flight warnings pass false and keep their own copy, so a map looking elsewhere never
     * changes what the flight is warned about.
     */
    fun loadNear(c: Context, lat: Double, lon: Double, publish: Boolean = true): Loaded? {
        val files = dir(c).listFiles()?.filter { it.name.endsWith(".json") } ?: emptyList()
        val byId = LinkedHashMap<String, Airspace>()
        val areas = ArrayList<DoubleArray>()
        var oldest = Long.MAX_VALUE
        for (f in files) {
            try {
                val o = JSONObject(f.readText())
                val r = o.optDouble("radiusM", AREA_RADIUS_M.toDouble())
                if (Stats.haversine(o.getDouble("lat"), o.getDouble("lon"), lat, lon) > r) continue
                for (a in AirspaceParser.items(o.optJSONArray("items") ?: JSONArray())) byId[a.id] = a
                areas.add(doubleArrayOf(o.getDouble("lat"), o.getDouble("lon"), r))
                oldest = minOf(oldest, o.optLong("savedMs"))
            } catch (_: Exception) {
                // A broken file is skipped, never fatal.
            }
        }
        // Step 5: the pilot's own files. They count as covering their whole extent, and never make the data "old".
        var ownNewest = 0L
        for (o in own(c)) {
            if (Stats.haversine(o.lat, o.lon, lat, lon) > o.radiusM + AREA_RADIUS_M) continue
            for (a in o.items) if (AirspaceGeo.near(lat, lon, a, AREA_RADIUS_M.toDouble())) byId[a.id] = a
            areas.add(doubleArrayOf(o.lat, o.lon, o.radiusM))
            ownNewest = maxOf(ownNewest, o.savedMs)
        }
        if (oldest == Long.MAX_VALUE && ownNewest > 0) oldest = ownNewest
        val l = if (oldest == Long.MAX_VALUE) null else Loaded(byId.values.toList(), oldest, lat, lon, areas)
        if (publish) _near.value = l
        return l
    }

    /** Used by the automatic refresh: true when the area has no save or the save is older than [REFRESH_DAYS]. */
    fun needsRefresh(c: Context, lat: Double, lon: Double, nowMs: Long = System.currentTimeMillis()): Boolean {
        val saved = savedMsNear(c, lat, lon) ?: return true
        return AirspaceWarner.ageDays(saved, nowMs) >= REFRESH_DAYS
    }

    // ---- Step 5: the pilot's own airspace files (OpenAir) ----

    /** One own file, read: its airspaces and the circle round all of them. */
    class Own(val name: String, val savedMs: Long, val items: List<Airspace>, val lat: Double, val lon: Double, val radiusM: Double)

    private val ownCache = HashMap<String, Own>()

    private fun ownDir(c: Context) = File(dir(c), "own").apply { mkdirs() }

    /** File names are kept to plain characters, so they are safe in an id and on disk. */
    fun ownName(raw: String): String =
        raw.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().take(60).ifEmpty { "airspace.txt" }

    private fun read(name: String, savedMs: Long, text: String): Own {
        val items = OpenAir.parse(text, "own:$name").items
        val s = items.minOfOrNull { it.south } ?: 0.0; val n = items.maxOfOrNull { it.north } ?: 0.0
        val w = items.minOfOrNull { it.west } ?: 0.0; val e = items.maxOfOrNull { it.east } ?: 0.0
        val la = (s + n) / 2; val lo = (w + e) / 2
        return Own(name, savedMs, items, la, lo, Stats.haversine(la, lo, n, e))
    }

    /** Every own file, read once and again only when the file changes. */
    @Synchronized
    fun own(c: Context): List<Own> {
        val files = ownDir(c).listFiles()?.filter { it.isFile } ?: emptyList()
        ownCache.keys.retainAll(files.map { it.name }.toSet())
        return files.sortedBy { it.name }.mapNotNull { f ->
            val hit = ownCache[f.name]
            if (hit != null && hit.savedMs == f.lastModified()) hit
            else try { read(f.name, f.lastModified(), f.readText()).also { ownCache[f.name] = it } } catch (_: Exception) { null }
        }
    }

    fun hasOwn(c: Context): Boolean = ownDir(c).listFiles()?.any { it.isFile } == true

    /**
     * Saves an OpenAir file the pilot picked. Returns what was read; throws when nothing in it could be read
     * (then nothing is saved). A file of the same name is replaced.
     */
    fun addOwn(c: Context, rawName: String, text: String): OpenAir.Result {
        require(text.length <= 8_000_000) { tr("The file is too large") }
        val name = ownName(rawName)
        val r = OpenAir.parse(text, "own:$name")
        require(r.items.isNotEmpty()) { tr("No airspace could be read from this file. It must be an OpenAir text file") }
        File(ownDir(c), name).writeText(text)
        return r
    }

    fun removeOwn(c: Context, name: String) { File(ownDir(c), ownName(name)).delete() }
}
