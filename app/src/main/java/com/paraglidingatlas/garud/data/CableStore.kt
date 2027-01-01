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
import java.net.URLEncoder
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/**
 * Step 6: cables and power lines on the phone, files/cables/area_<lat>_<lon>.json, one file per saved area like
 * the airspace. Downloaded from OpenStreetMap through the public Overpass servers, which ask for fair use: two
 * small questions per area, saved, and asked again only after [REFRESH_DAYS].
 *
 * High-voltage lines and cableways come for [AREA_RADIUS_M]; the many small power lines for [MINOR_RADIUS_M].
 */
object CableStore {
    const val AREA_RADIUS_M = 60_000
    const val MINOR_RADIUS_M = 30_000
    const val REFRESH_DAYS = 30

    /** Public Overpass servers, tried in turn. A busy one answers 429 or 504 and the next is asked. */
    private val SERVERS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter"
    )

    class Loaded(val index: CableIndex, val savedMs: Long, val lat: Double, val lon: Double) {
        val items: List<Cable> get() = index.items
    }

    private val _near = MutableStateFlow<Loaded?>(null)
    /** What the maps draw; null when nothing is saved for the area last asked about. */
    val near: StateFlow<Loaded?> = _near

    private fun dir(c: Context) = File(c.filesDir, "cables").apply { mkdirs() }

    private fun fileFor(c: Context, lat: Double, lon: Double) =
        File(dir(c), String.format(Locale.US, "area_%.2f_%.2f.json", lat, lon))

    fun queries(lat: Double, lon: Double): List<String> = listOf(
        String.format(Locale.US, "[out:json][timeout:90];(way[\"power\"=\"line\"](around:%d,%.5f,%.5f);way[\"aerialway\"](around:%d,%.5f,%.5f););out geom qt;",
            AREA_RADIUS_M, lat, lon, AREA_RADIUS_M, lat, lon),
        String.format(Locale.US, "[out:json][timeout:90];way[\"power\"=\"minor_line\"](around:%d,%.5f,%.5f);out geom qt;", MINOR_RADIUS_M, lat, lon)
    )

    /**
     * Downloads the cables round a point and saves them. Returns how many were saved; throws on a network or
     * server error with a message that is safe to show. The last saved copy is kept when it fails.
     */
    fun download(c: Context, lat: Double, lon: Double): Int {
        val qs = queries(lat, lon)
        val main = Cables.within(Cables.fromOverpass(ask(qs[0])), lat, lon, AREA_RADIUS_M.toDouble())
        // The small lines are a second, lighter question; when it fails the main answer is still worth saving.
        val minor = try { Cables.within(Cables.fromOverpass(ask(qs[1])), lat, lon, MINOR_RADIUS_M.toDouble()) } catch (_: Exception) { null }
        val all = main + minor.orEmpty()
        val o = JSONObject().put("v", 1).put("savedMs", System.currentTimeMillis()).put("lat", lat).put("lon", lon)
            .put("radiusM", AREA_RADIUS_M).put("minor", minor != null).put("items", Cables.toJson(all))
        val f = fileFor(c, lat, lon)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        dir(c).listFiles()?.filter { it != f && it.name.endsWith(".json") }?.forEach { g ->
            val h = header(g) ?: return@forEach
            if (Stats.haversine(h.first, h.second, lat, lon) < 5_000) g.delete()
        }
        loadNear(c, lat, lon)
        return all.size
    }

    private fun ask(query: String): String {
        var last: Exception? = null
        for (s in SERVERS) {
            try { return post(s, query) } catch (e: Exception) { last = e }
        }
        throw java.io.IOException(last?.message ?: tr("no signal"))
    }

    private fun post(server: String, query: String): String {
        val conn = URL(server).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 100_000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "Garud/" + BuildConfig.VERSION_NAME + " (Android)")
            conn.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
            val code = conn.responseCode
            if (code !in 200..299) throw java.io.IOException(tr("The cable server answered HTTP {0}. Try again later", code))
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            if (!body.trimStart().startsWith("{")) throw java.io.IOException(tr("The cable server is busy. Try again later"))
            return body
        } finally {
            conn.disconnect()
        }
    }

    private fun header(f: File): Triple<Double, Double, Long>? = try {
        // The header keys come first in the file; only the start is read.
        val head = f.bufferedReader().use { r -> CharArray(400).let { String(it, 0, r.read(it).coerceAtLeast(0)) } }
        fun num(k: String) = Regex("\"$k\":(-?[0-9.Ee+-]+)").find(head)?.groupValues?.get(1)?.toDouble()
        val la = num("lat"); val lo = num("lon"); val ms = num("savedMs")
        if (la != null && lo != null && ms != null) Triple(la, lo, ms.toLong())
        else JSONObject(f.readText()).let { Triple(it.getDouble("lat"), it.getDouble("lon"), it.optLong("savedMs")) }
    } catch (_: Exception) { null }

    /** When the newest save covering the point was downloaded, or null when none covers it. */
    fun savedMsNear(c: Context, lat: Double, lon: Double): Long? =
        dir(c).listFiles()?.filter { it.name.endsWith(".json") }?.mapNotNull { header(it) }
            ?.filter { Stats.haversine(it.first, it.second, lat, lon) < AREA_RADIUS_M - 20_000 }
            ?.maxOfOrNull { it.third }

    fun needsRefresh(c: Context, lat: Double, lon: Double, nowMs: Long = System.currentTimeMillis()): Boolean {
        val saved = savedMsNear(c, lat, lon) ?: return true
        return nowMs - saved >= REFRESH_DAYS * 86_400_000L
    }

    /**
     * Loads every saved area whose circle reaches the point, cables known twice kept once. With [publish] it
     * becomes [near] for the maps; the in-flight check passes false and keeps its own copy.
     */
    fun loadNear(c: Context, lat: Double, lon: Double, publish: Boolean = true): Loaded? {
        val files = dir(c).listFiles()?.filter { it.name.endsWith(".json") } ?: emptyList()
        val byId = LinkedHashMap<Long, Cable>()
        var oldest = Long.MAX_VALUE
        for (f in files) {
            try {
                val h = header(f) ?: continue
                if (Stats.haversine(h.first, h.second, lat, lon) > AREA_RADIUS_M) continue
                val o = JSONObject(f.readText())
                for (cb in Cables.fromJson(o.optJSONArray("items") ?: JSONArray())) byId[cb.id] = cb
                oldest = minOf(oldest, o.optLong("savedMs"))
            } catch (_: Exception) {
                // A broken file is skipped, never fatal.
            }
        }
        val l = if (oldest == Long.MAX_VALUE) null else Loaded(CableIndex(byId.values.toList()), oldest, lat, lon)
        if (publish) _near.value = l
        return l
    }
}
