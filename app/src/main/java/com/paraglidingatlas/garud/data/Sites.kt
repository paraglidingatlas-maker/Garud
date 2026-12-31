package com.paraglidingatlas.garud.data

// Wave 4, P3: the Atlas site guide. The data model, reading the JSON, choosing between the bundled and the
// downloaded copy, nearest-site sorting and wind sector maths are plain Kotlin (tested in SitesTest); the
// store at the bottom reads assets and files and fetches the update off the main thread.

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import com.paraglidingatlas.garud.l10n.tr

/** What a hazard is about, with the label and the small symbol the Site screen shows. */
enum class HazardKind(val id: String, val label: String, val symbol: String) {
    POWER_LINES("powerlines", tr("Power lines"), "⚡"),
    ROTOR("rotor", tr("Rotor"), "↺"),
    TURBULENCE("turbulence", tr("Turbulence"), "≋"),
    CLOUD_SUCK("cloudsuck", tr("Cloud suck"), "☁"),
    WILDLIFE("wildlife", tr("Wildlife"), "!"),
    RESTRICTED("restricted", tr("Restricted area"), "⊘"),
    CROPS("crops", tr("Crops"), "✿"),
    OTHER("other", tr("Take care"), "•");

    companion object {
        fun of(id: String?): HazardKind = entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: OTHER
    }
}

data class SiteHazard(val kind: HazardKind, val text: String, val lat: Double? = null, val lon: Double? = null)

/** A take-off or a landing. [alt] in metres above sea level; [facing] a compass name or empty. */
data class SitePoint(val name: String, val lat: Double, val lon: Double, val alt: Double, val facing: String = "", val notes: String = "")

data class SiteEpisode(val title: String, val guest: String, val url: String)

data class Site(
    val id: String,
    val name: String,
    val regionId: String,
    /** The site's rough centre as the Atlas page gives it (about a kilometre): for sorting, never for landing. */
    val areaLat: Double,
    val areaLon: Double,
    val summary: String,
    /** Best wind directions as compass names ("E", "NNE"). */
    val wind: List<String>,
    /** Directions that are a back wind or otherwise wrong for the site. */
    val windBad: List<String>,
    val windNote: String,
    val season: String,
    val rating: String,
    val rules: String,
    val contacts: String,
    val hazards: List<SiteHazard>,
    val takeoffs: List<SitePoint>,
    val landings: List<SitePoint>,
    /** Why points are missing, or a landing described without coordinates. */
    val coordsNote: String,
    val episodes: List<SiteEpisode>,
    /** True only once the Atlas guide has checked the site on the ground. */
    val checked: Boolean,
    val source: String,
    /** Credit line for third-party data used for this site (OpenStreetMap etc.); empty when none. */
    val credit: String,
    // G1, builder C: the passport. The stamp radius around the area centre for a site without take-offs (null: 15 km),
    // and the region's country (ISO 3166 alpha-2, empty when unknown).
    val areaRadiusKm: Double? = null,
    val countryCode: String = ""
) {
    /** The point used for distance: the first take-off, else the Atlas area centre. */
    val lat: Double get() = takeoffs.firstOrNull()?.lat ?: areaLat
    val lon: Double get() = takeoffs.firstOrNull()?.lon ?: areaLon
}

data class SiteRegion(
    val id: String,
    val name: String,
    val country: String,
    val season: String,
    val summary: String,
    val tour: String,
    val comingSoon: Boolean,
    val rules: String,
    val hazards: List<SiteHazard>,
    val episodes: List<SiteEpisode>,
    val sites: List<Site>,
    /** G1, builder C: ISO 3166 alpha-2 of [country] ("countryCode" in the guide, else found from the name). */
    val countryCode: String = ""
)

/** G1, builder C: [newsletter] is the Atlas newsletter sign-up link (https), empty while not set. */
data class Atlas(val version: Int, val updated: String, val regions: List<SiteRegion>, val newsletter: String = "") {
    val sites: List<Site> get() = regions.flatMap { it.sites }
    fun site(id: String): Site? = sites.firstOrNull { it.id == id }
    fun region(id: String): SiteRegion? = regions.firstOrNull { it.id == id }
}

/** Reads the site guide JSON (schema in docs/specs/wave4.md, Agent C). */
object AtlasJson {
    /** The whole guide; throws on anything broken, so a bad download is never used. */
    fun parse(text: String): Atlas {
        val o = JSONObject(text)
        val version = o.getInt("version")
        require(version > 0) { tr("version must be positive") }
        val regions = o.getJSONArray("regions").objects().map { region(it) }
        require(regions.isNotEmpty()) { tr("no regions") }
        require(regions.map { it.id }.toSet().size == regions.size) { tr("region ids repeat") }
        val ids = regions.flatMap { r -> r.sites.map { it.id } }
        require(ids.toSet().size == ids.size) { tr("site ids repeat") }
        return Atlas(version, o.optString("updated"), regions, url(o.optString("newsletter"))) // G1, builder C: newsletter
    }

    fun parseOrNull(text: String?): Atlas? = text?.let { runCatching { parse(it) }.getOrNull() }

    private fun region(o: JSONObject): SiteRegion {
        val id = o.getString("id").also { require(it.isNotBlank()) }
        val code = countryCode(o.optString("countryCode"), o.optString("country")) // G1, builder C
        return SiteRegion(
            id = id,
            name = o.getString("name").also { require(it.isNotBlank()) { tr("region without a name") } },
            country = o.optString("country"),
            season = o.optString("season"),
            summary = o.optString("summary"),
            tour = url(o.optString("tour")),
            comingSoon = o.optBoolean("comingSoon", false),
            rules = o.optString("rules"),
            hazards = o.optJSONArray("hazards").objects().map { hazard(it) },
            episodes = o.optJSONArray("episodes").objects().map { episode(it) },
            sites = o.optJSONArray("sites").objects().map { site(it, id, code) },
            countryCode = code // G1, builder C
        )
    }

    /** G1, builder C: a two-letter code as given, else the country whose English name matches, else empty. */
    fun countryCode(given: String, name: String): String {
        val g = given.trim().uppercase(java.util.Locale.ROOT)
        if (g.isNotEmpty()) {
            require(g.length == 2 && g.all { it in 'A'..'Z' }) { tr("countryCode must be two letters: {0}", given) }
            return g
        }
        val n = name.trim()
        if (n.isEmpty()) return ""
        return java.util.Locale.getISOCountries().firstOrNull {
            java.util.Locale("", it).getDisplayCountry(java.util.Locale.ENGLISH).equals(n, ignoreCase = true)
        } ?: ""
    }

    private fun site(o: JSONObject, regionId: String, countryCode: String = ""): Site {
        val area = o.optJSONObject("area")
        val takeoffs = o.optJSONArray("takeoffs").objects().map { point(it) }
        val areaLat = area?.optDouble("lat", Double.NaN) ?: Double.NaN
        val areaLon = area?.optDouble("lon", Double.NaN) ?: Double.NaN
        require(takeoffs.isNotEmpty() || (latOk(areaLat) && lonOk(areaLon))) { tr("site without any position") }
        return Site(
            id = o.getString("id").also { require(it.isNotBlank()) },
            name = o.getString("name").also { require(it.isNotBlank()) { tr("site without a name") } },
            regionId = regionId,
            areaLat = areaLat, areaLon = areaLon,
            summary = o.optString("summary"),
            wind = strings(o.optJSONArray("wind")).filter { SiteWind.centreDeg(it) != null },
            windBad = strings(o.optJSONArray("windBad")).filter { SiteWind.centreDeg(it) != null },
            windNote = o.optString("windNote"),
            season = o.optString("season"),
            rating = o.optString("rating"),
            rules = o.optString("rules"),
            contacts = o.optString("contacts"),
            hazards = o.optJSONArray("hazards").objects().map { hazard(it) },
            takeoffs = takeoffs,
            landings = o.optJSONArray("landings").objects().map { point(it) },
            coordsNote = o.optString("coordsNote"),
            episodes = o.optJSONArray("episodes").objects().map { episode(it) },
            // Anything but an explicit true counts as unchecked.
            checked = o.optBoolean("checked", false),
            source = o.optString("source"),
            credit = o.optString("credit"),
            // G1, builder C: the passport's radius around the area centre (km), when the guide gives one.
            areaRadiusKm = area?.optDouble("radiusKm", Double.NaN)?.takeIf { !it.isNaN() }?.also {
                require(it > 0 && it <= SiteGeo.MAX_AREA_RADIUS_KM) { tr("radiusKm out of range") }
            },
            countryCode = countryCode
        )
    }

    private fun point(o: JSONObject): SitePoint {
        val lat = o.getDouble("lat"); val lon = o.getDouble("lon")
        require(latOk(lat) && lonOk(lon)) { tr("position out of range") }
        return SitePoint(
            name = o.getString("name").also { require(it.isNotBlank()) },
            lat = lat, lon = lon,
            alt = o.optDouble("alt", Double.NaN),
            facing = o.optString("facing"),
            notes = o.optString("notes")
        )
    }

    private fun hazard(o: JSONObject): SiteHazard {
        val lat = o.optDouble("lat", Double.NaN); val lon = o.optDouble("lon", Double.NaN)
        val has = latOk(lat) && lonOk(lon)
        return SiteHazard(HazardKind.of(o.optString("kind")), o.getString("text"), if (has) lat else null, if (has) lon else null)
    }

    private fun episode(o: JSONObject) = SiteEpisode(o.getString("title"), o.optString("guest"), url(o.getString("url")))

    /** Only https links are opened; anything else is refused so a bad update cannot slip one in. */
    private fun url(s: String): String {
        if (s.isEmpty()) return s
        require(s.startsWith("https://")) { tr("link is not https: {0}", s) }
        return s
    }

    private fun latOk(v: Double) = !v.isNaN() && abs(v) <= 90
    private fun lonOk(v: Double) = !v.isNaN() && abs(v) <= 180

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
    private fun strings(a: JSONArray?): List<String> = if (a == null) emptyList() else (0 until a.length()).map { a.getString(it).trim().uppercase() }
}

/** Which copy of the guide to use, and when to look for a new one. */
object SiteChoice {
    const val DAY_MS = 24L * 3600 * 1000

    /** The downloaded copy wins only when it read cleanly and its version is higher than the bundled one. */
    fun choose(bundled: Atlas, remote: Atlas?): Atlas = if (remote != null && remote.version > bundled.version) remote else bundled

    /** At most once a day. */
    fun shouldFetch(lastFetchMs: Long, nowMs: Long): Boolean = lastFetchMs <= 0 || nowMs - lastFetchMs >= DAY_MS || nowMs < lastFetchMs
}

/** Distances from the phone to the sites. */
object SiteGeo {
    /** Within this of a site's take-off, home says "You are at ...". */
    const val AT_SITE_M = 15_000.0

    data class Near(val site: Site, val distanceM: Double)

    /** All sites, nearest first. */
    fun nearest(sites: List<Site>, lat: Double, lon: Double): List<Near> =
        sites.map { Near(it, distanceTo(it, lat, lon)) }.sortedBy { it.distanceM }

    /** The closest distance from the point to any take-off of the site, or to its area centre when it has none. */
    fun distanceTo(site: Site, lat: Double, lon: Double): Double =
        if (site.takeoffs.isNotEmpty()) site.takeoffs.minOf { Stats.haversine(lat, lon, it.lat, it.lon) }
        else Stats.haversine(lat, lon, site.areaLat, site.areaLon)

    /** The site the phone is at (within [AT_SITE_M]), or null. */
    fun atSite(sites: List<Site>, lat: Double, lon: Double): Site? =
        nearest(sites, lat, lon).firstOrNull()?.takeIf { it.distanceM <= AT_SITE_M }?.site

    // ---- G1, builder C: the Atlas passport stamp ----
    /** A stamp needs a take-off within this of one of the site's take-offs (as currency's new site). */
    const val STAMP_TAKEOFF_M = Currency.NEW_SITE_M
    /** For a site with only an area centre, unless the guide gives its own radius. */
    const val STAMP_AREA_M = AT_SITE_M
    /** The largest area radius the guide may give. */
    const val MAX_AREA_RADIUS_KM = 50.0

    /** The distance within which a take-off stamps [site]. */
    fun stampRadiusM(site: Site): Double =
        if (site.takeoffs.isNotEmpty()) STAMP_TAKEOFF_M else site.areaRadiusKm?.let { it * 1000 } ?: STAMP_AREA_M

    /**
     * The Atlas site a take-off at [lat], [lon] stamps: within [STAMP_TAKEOFF_M] of one of a site's take-offs, or
     * within the area radius of a site that has only an area centre; the nearest when several qualify. Coordinates only.
     */
    fun stampAt(sites: List<Site>, lat: Double, lon: Double): Site? =
        sites.map { it to distanceTo(it, lat, lon) }.filter { (s, d) -> d <= stampRadiusM(s) }.minByOrNull { it.second }?.first

    /** "850 m" or "12 km" or "1,240 km". */
    /** A position fix this old or newer counts as "where the pilot is now" (for "You are at"). */
    const val FRESH_MS = 60 * 60 * 1000L

    /** True when a fix taken at [fixMs] is recent enough at [nowMs]; a fix from the future (clock change) counts. */
    fun isFresh(fixMs: Long, nowMs: Long): Boolean = fixMs > 0 && nowMs - fixMs <= FRESH_MS

    fun distanceText(m: Double): String = when {
        m < 1000 -> "${(m / 50).toInt() * 50} m"
        m < 100_000 -> "${(m / 1000).toInt().coerceAtLeast(1)} km"
        // Thousands with a space, as everywhere else in the app (2 150 m).
        else -> String.format(java.util.Locale.US, "%,d km", (m / 1000).toInt()).replace(',', ' ')
    }
}

/** Compass sectors for wind directions. Eight-point names cover 45°, sixteen-point names 22.5°. */
object SiteWind {
    private val names16 = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")

    /** The centre of a named sector in degrees, or null for an unknown name. */
    fun centreDeg(name: String): Double? {
        val i = names16.indexOf(name.trim().uppercase())
        return if (i < 0) null else i * 22.5
    }

    /** Half the width of a named sector. */
    fun halfWidthDeg(name: String): Double = if (name.trim().length >= 3) 11.25 else 22.5

    /** The sector as start and sweep in degrees clockwise from north, for drawing. */
    fun wedge(name: String): Pair<Double, Double>? {
        val c = centreDeg(name) ?: return null
        val h = halfWidthDeg(name)
        return norm(c - h) to 2 * h
    }

    /** True when a wind from [fromDeg] lies inside any of [sectors] (edges included). */
    fun inSectors(fromDeg: Double, sectors: List<String>): Boolean = sectors.any { s ->
        val c = centreDeg(s) ?: return@any false
        angleBetween(fromDeg, c) <= halfWidthDeg(s) + 1e-9
    }

    /** Smallest angle between two directions, 0 to 180. */
    fun angleBetween(a: Double, b: Double): Double {
        val d = abs(norm(a) - norm(b))
        return if (d > 180) 360 - d else d
    }

    fun norm(d: Double): Double = ((d % 360) + 360) % 360
}

/**
 * The site guide on the phone: the copy bundled in assets/sites/atlas.json, replaced by the copy at [REMOTE_URL]
 * (kept in files/sites/atlas.json) when that one has a higher version. Looked for at most once a day.
 */
object SiteStore {
    const val REMOTE_URL = "https://paraglidingatlas-maker.github.io/Garud/sites/atlas.json"
    private const val ASSET = "sites/atlas.json"
    private const val PREF_FETCHED = "sitesFetchedMs"

    private val _atlas = MutableStateFlow<Atlas?>(null)
    val atlas: StateFlow<Atlas?> = _atlas

    private fun file(context: Context) = File(File(context.filesDir, "sites").apply { mkdirs() }, "atlas.json")
    private fun prefs(context: Context) = context.getSharedPreferences("garud", Context.MODE_PRIVATE)

    /** Reads the guide (assets and files); call off the main thread. Cheap after the first time. */
    fun load(context: Context): Atlas? {
        _atlas.value?.let { return it }
        val bundled = AtlasJson.parseOrNull(runCatching { context.assets.open(ASSET).bufferedReader().use { it.readText() } }.getOrNull())
        val local = AtlasJson.parseOrNull(runCatching { file(context).takeIf { it.exists() }?.readText() }.getOrNull())
        val chosen = when {
            bundled != null -> SiteChoice.choose(bundled, local)
            else -> local
        }
        _atlas.value = chosen
        return chosen
    }

    /** Loads, then fetches the update when a day has passed. Never throws; offline it keeps what it has. */
    suspend fun refresh(context: Context) = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val current = load(app)
        val now = System.currentTimeMillis()
        if (!SiteChoice.shouldFetch(prefs(app).getLong(PREF_FETCHED, 0), now)) return@withContext
        val body = runCatching { download(REMOTE_URL) }.getOrNull() ?: return@withContext
        prefs(app).edit().putLong(PREF_FETCHED, now).apply()
        val remote = AtlasJson.parseOrNull(body) ?: return@withContext
        if (current == null || remote.version > current.version) {
            val f = file(app)
            val tmp = File(f.path + ".tmp")
            runCatching { tmp.writeText(body); tmp.renameTo(f) }
            _atlas.value = remote
        }
    }

    /** The guide is about 20 kB; anything over this is not the guide and is not read. */
    const val MAX_BYTES = 1L shl 20

    /** Reads at most [max] bytes as UTF-8; throws if the stream holds more. */
    fun readCapped(input: java.io.InputStream, max: Long): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw java.io.IOException("Guide too large")
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", tr("Garud"))
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            if (c.contentLengthLong > MAX_BYTES) throw java.io.IOException("Guide too large")
            return c.inputStream.use { readCapped(it, MAX_BYTES) }
        } finally { c.disconnect() }
    }
}
