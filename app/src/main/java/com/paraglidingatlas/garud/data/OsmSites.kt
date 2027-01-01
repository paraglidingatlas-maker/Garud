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

/*
 * Step 12 (1 Jan 2027): sites everywhere, from OpenStreetMap. Paragliding Earth was the planned base, but its
 * service was down for maintenance, and the owner said: use OpenStreetMap now. OpenStreetMap marks free-flying
 * take-offs and landings (sport=free_flying): good in the Alps and parts of Europe, thin elsewhere, and with no
 * description, rules or hazards. So these are kept apart from the Atlas guide and named as what they are.
 *
 * The model and the reader are pure (org.json only) and run in JVM tests. [Overpass] asks the public servers,
 * [OsmSiteStore] saves an area.
 */

/** A take-off or a landing field as OpenStreetMap knows it. [altM] is NaN when not given; [facing] compass names. */
data class OsmSite(val id: Long, val name: String, val lat: Double, val lon: Double, val altM: Double, val takeoff: Boolean, val facing: List<String>)

object OsmSites {
    const val CREDIT = "Sites © OpenStreetMap contributors"
    private val COMPASS = setOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
    private val CLOSED = setOf("closed", "abandoned", "disused", "inactive", "forbidden")

    fun query(lat: Double, lon: Double, radiusM: Int): String = String.format(Locale.US,
        "[out:json][timeout:60];nwr[\"sport\"~\"free_flying\"](around:%d,%.5f,%.5f);out center tags qt;", radiusM, lat, lon)

    /**
     * Reads an Overpass answer ("out center tags"). Kept: what is marked as a take-off or a landing, for
     * paragliders, open, and with a name. Shops, schools and hang-glider ramps carry the same sport tag and are left out.
     */
    fun fromOverpass(body: String): List<OsmSite> {
        val els = JSONObject(body).optJSONArray("elements") ?: return emptyList()
        val out = ArrayList<OsmSite>()
        for (i in 0 until els.length()) {
            val e = els.optJSONObject(i) ?: continue
            val t = e.optJSONObject("tags") ?: continue
            val site = t.optString("free_flying:site")
            val takeoff = site == "takeoff" || t.optString("free_flying:takeoff") == "yes"
            val landing = site == "landing" || t.optString("free_flying:landing") == "yes"
            if (!takeoff && !landing) continue
            val pg = t.optString("free_flying:paragliding")
            if (pg == "no" || (pg.isEmpty() && t.optString("free_flying:hanggliding") == "yes" && takeoff)) continue
            if (t.optString("status").lowercase(Locale.ROOT) in CLOSED || t.optString("access") in setOf("no", "private")) continue
            val name = t.optString("name").trim().take(60)
            if (name.isEmpty()) continue
            val c = e.optJSONObject("center")
            val lat = if (e.has("lat")) e.optDouble("lat") else c?.optDouble("lat") ?: Double.NaN
            val lon = if (e.has("lon")) e.optDouble("lon") else c?.optDouble("lon") ?: Double.NaN
            if (lat.isNaN() || lon.isNaN() || lat < -90 || lat > 90 || lon < -180 || lon > 180) continue
            val ele = Regex("^-?[0-9]+(\\.[0-9]+)?").find(t.optString("ele").trim())?.value?.toDoubleOrNull() ?: Double.NaN
            val dir = t.optString("free_flying:site_orientation").ifEmpty { t.optString("direction:ideal") }.ifEmpty { t.optString("direction") }
            val facing = dir.uppercase(Locale.ROOT).split(',', ';', ' ', '/').map { it.trim() }.filter { it in COMPASS }.distinct()
            // The type goes into the id so a node and a way with the same number stay two sites.
            val id = e.optLong("id") * 4 + when (e.optString("type")) { "node" -> 0; "way" -> 1; else -> 2 }
            out += OsmSite(id, name, lat, lon, ele, takeoff, facing)
        }
        return out
    }

    fun toJson(items: List<OsmSite>): JSONArray = JSONArray().apply {
        for (s in items) put(JSONObject().put("i", s.id).put("n", s.name).put("a", s.lat).put("o", s.lon)
            .put("e", if (s.altM.isNaN()) JSONObject.NULL else s.altM).put("t", s.takeoff).put("f", s.facing.joinToString(",")))
    }

    fun fromJson(a: JSONArray): List<OsmSite> = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { o ->
        OsmSite(o.optLong("i"), o.optString("n"), o.optDouble("a"), o.optDouble("o"), o.optDouble("e", Double.NaN), o.optBoolean("t"),
            o.optString("f").split(',').filter { it.isNotEmpty() })
    }

    /** "Take-off · faces S, SE · 1,340 m" for a list or a map label. */
    fun line(s: OsmSite): String = listOfNotNull(
        if (s.takeoff) tr("Take-off") else tr("Landing"),
        s.facing.takeIf { it.isNotEmpty() }?.let { tr("faces {0}", it.joinToString(", ")) }
    ).joinToString(" · ")

    /**
     * The take-offs to add to "flyable for you": the nearest [max] within [radiusM] of the pilot that are not
     * within [Flyable.GROUP_M] of a place already in the list (an Atlas site, a saved place, a logbook take-off).
     */
    fun forFlyable(sites: List<OsmSite>, have: List<FlyPlace>, here: Pair<Double, Double>?, max: Int = 15, radiusM: Double = 60_000.0): List<FlyPlace> {
        here ?: return emptyList()
        val out = ArrayList<FlyPlace>()
        for ((s, d) in sites.filter { it.takeoff }.map { it to Stats.haversine(here.first, here.second, it.lat, it.lon) }.filter { it.second <= radiusM }.sortedBy { it.second }) {
            if (out.size >= max) break
            if (have.any { Stats.haversine(it.lat, it.lon, s.lat, s.lon) <= Flyable.GROUP_M } || out.any { Stats.haversine(it.lat, it.lon, s.lat, s.lon) <= 300.0 }) continue
            out += FlyPlace(s.name, s.lat, s.lon, s.altM, FlyKind.OSM, note = s.facing.takeIf { it.isNotEmpty() }?.let { tr("faces {0}", it.joinToString(", ")) }, facing = s.facing)
        }
        return out
    }
}

/** The public Overpass servers (OpenStreetMap's query service), tried in turn. They ask for fair use: small questions, saved answers. */
object Overpass {
    private val SERVERS = listOf(
        "https://overpass-api.de/api/interpreter",
        "https://overpass.private.coffee/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter"
    )

    /** The answer to [query] as JSON text; throws with a message that is safe to show. Blocking. */
    fun ask(query: String): String {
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
            if (code !in 200..299) throw java.io.IOException(tr("The OpenStreetMap server answered HTTP {0}. Try again later", code))
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            if (!body.trimStart().startsWith("{")) throw java.io.IOException(tr("The OpenStreetMap server is busy. Try again later"))
            return body
        } finally {
            conn.disconnect()
        }
    }
}

/** Step 12: OpenStreetMap's flying sites on the phone, one file per saved area (files/osmsites/), like the cables. */
object OsmSiteStore {
    const val AREA_RADIUS_M = 100_000
    const val REFRESH_DAYS = 30

    class Loaded(val items: List<OsmSite>, val savedMs: Long, val lat: Double, val lon: Double)

    private val _near = MutableStateFlow<Loaded?>(null)
    val near: StateFlow<Loaded?> = _near

    private fun dir(c: Context) = File(c.filesDir, "osmsites").apply { mkdirs() }

    /** Downloads the sites round a point and saves them. Returns how many; throws with a message safe to show. */
    fun download(c: Context, lat: Double, lon: Double): Int {
        val all = OsmSites.fromOverpass(Overpass.ask(OsmSites.query(lat, lon, AREA_RADIUS_M)))
        val o = JSONObject().put("v", 1).put("savedMs", System.currentTimeMillis()).put("lat", lat).put("lon", lon).put("items", OsmSites.toJson(all))
        val f = File(dir(c), String.format(Locale.US, "area_%.2f_%.2f.json", lat, lon))
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        for (g in files(c)) if (g.first != f && Stats.haversine(g.second.getDouble("lat"), g.second.getDouble("lon"), lat, lon) < 10_000) g.first.delete()
        loadNear(c, lat, lon)
        return all.size
    }

    private fun files(c: Context): List<Pair<File, JSONObject>> =
        dir(c).listFiles()?.filter { it.name.endsWith(".json") }?.mapNotNull { f -> try { f to JSONObject(f.readText()) } catch (_: Exception) { null } } ?: emptyList()

    fun needsRefresh(c: Context, lat: Double, lon: Double, nowMs: Long = System.currentTimeMillis()): Boolean {
        val saved = files(c).filter { Stats.haversine(it.second.getDouble("lat"), it.second.getDouble("lon"), lat, lon) < AREA_RADIUS_M - 40_000 }
            .maxOfOrNull { it.second.optLong("savedMs") } ?: return true
        return nowMs - saved >= REFRESH_DAYS * 86_400_000L
    }

    /** When the newest save covering the point was downloaded, or null when none covers it. */
    fun savedMsNear(c: Context, lat: Double, lon: Double): Long? =
        files(c).filter { Stats.haversine(it.second.getDouble("lat"), it.second.getDouble("lon"), lat, lon) < AREA_RADIUS_M - 40_000 }
            .maxOfOrNull { it.second.optLong("savedMs") }

    /** Every saved area whose circle reaches the point, a site known twice kept once. Reads files: off the main thread. */
    fun loadNear(c: Context, lat: Double, lon: Double, publish: Boolean = true): Loaded? {
        val byId = LinkedHashMap<Long, OsmSite>()
        var oldest = Long.MAX_VALUE
        for ((_, o) in files(c)) {
            try {
                if (Stats.haversine(o.getDouble("lat"), o.getDouble("lon"), lat, lon) > AREA_RADIUS_M) continue
                for (s in OsmSites.fromJson(o.optJSONArray("items") ?: JSONArray())) byId[s.id] = s
                oldest = minOf(oldest, o.optLong("savedMs"))
            } catch (_: Exception) {}
        }
        val l = if (oldest == Long.MAX_VALUE) null else Loaded(byId.values.toList(), oldest, lat, lon)
        if (publish) _near.value = l
        return l
    }
}
