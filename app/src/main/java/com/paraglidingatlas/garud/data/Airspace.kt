package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import com.paraglidingatlas.garud.l10n.tr

/*
 * Airspace (I2, beta): the model, OpenAIP parsing, geometry and the in-flight warning rules. Pure Kotlin
 * (org.json only), so all of it runs in JVM tests. Downloading and caching live in AirspaceStore.
 *
 * Beta: do not rely on it. The data is community data from OpenAIP, activation times and NOTAMs are not
 * known to Garud, and heights are compared with GPS altitude.
 */

/** Unit of a vertical limit, as OpenAIP gives it (0 metres, 1 feet, 6 flight level). */
enum class AirspaceUnit { M, FT, FL }

/** What a vertical limit is measured from (OpenAIP 0 GND, 1 MSL, 2 STD = pressure altitude). */
enum class AirspaceRef { GND, MSL, STD }

/** One vertical limit: "1500 ft MSL", "FL 95", "GND". */
data class AirspaceLimit(val value: Double, val unit: AirspaceUnit, val ref: AirspaceRef) {
    /** The value in metres, from its own reference. A flight level is FL x 100 ft in the standard atmosphere. */
    val metres: Double
        get() = when (unit) {
            AirspaceUnit.M -> value
            AirspaceUnit.FT -> value * FT
            AirspaceUnit.FL -> value * 100 * FT
        }

    /** True for "the ground itself" (GND, 0): always at or below the pilot. */
    val isGround: Boolean get() = ref == AirspaceRef.GND && value <= 0.0

    /**
     * The limit as a height above sea level, metres, to compare with the pilot's GPS altitude. MSL as given;
     * a flight level as pressure altitude (standard atmosphere, so it can be off by a few hundred feet on a
     * low or high pressure day); above ground needs the terrain height [groundM], else null (unknown).
     */
    fun mslM(groundM: Double?, qnhHpa: Double? = null): Double? = when (ref) {
        AirspaceRef.MSL -> metres
        // Wave 6, 6.4: a flight level is a pressure, on the standard setting; with the QNH known it has a true height.
        AirspaceRef.STD -> if (qnhHpa != null) Altimeter.heightFromStd(metres, qnhHpa) else metres
        AirspaceRef.GND -> if (isGround) groundM ?: Double.NEGATIVE_INFINITY else groundM?.let { it + metres }
    }

    /** As printed on a chart: "1500 ft", "FL 95", "300 m above ground", "Ground". */
    fun label(): String = when {
        isGround -> tr("Ground")
        unit == AirspaceUnit.FL -> "FL ${value.roundToInt()}"
        else -> {
            val u = if (unit == AirspaceUnit.FT) "ft" else "m"
            "${value.roundToInt()} $u" + when (ref) { AirspaceRef.GND -> tr(" above ground"); AirspaceRef.STD -> " STD"; else -> "" }
        }
    }

    /** For speaking and short banners in the pilot's unit: "1500" (ft) or "460" (m), "flight level 95", "300 above ground". */
    fun spoken(alt: AltUnit): String = when {
        isGround -> "ground"
        unit == AirspaceUnit.FL -> tr("flight level {0}", value.roundToInt())
        else -> {
            val n = if (alt == AltUnit.FT) roundTo(metres / FT, 100.0) else roundTo(metres, 10.0)
            "$n" + if (ref == AirspaceRef.GND) tr(" above ground") else ""
        }
    }

    companion object {
        const val FT = 0.3048
        val GROUND = AirspaceLimit(0.0, AirspaceUnit.FT, AirspaceRef.GND)
        private fun roundTo(v: Double, step: Double) = ((v / step).roundToInt() * step).roundToInt()
    }
}

/** One airspace: a polygon with a floor and a ceiling. [polygon] holds (lat, lon) pairs. */
data class Airspace(
    val id: String,
    val name: String,
    /** OpenAIP type code, see [AirspaceTypes]. */
    val type: Int,
    /** OpenAIP ICAO class code: 0 A to 6 G, 8 unclassified / special use. */
    val icaoClass: Int,
    val polygon: List<DoubleArray>,
    val lower: AirspaceLimit,
    val upper: AirspaceLimit
) {
    val south: Double = polygon.minOfOrNull { it[0] } ?: 0.0
    val north: Double = polygon.maxOfOrNull { it[0] } ?: 0.0
    val west: Double = polygon.minOfOrNull { it[1] } ?: 0.0
    val east: Double = polygon.maxOfOrNull { it[1] } ?: 0.0

    /** "TMA" or "Restricted". */
    val typeLabel: String get() = AirspaceTypes.label(type)
    /** "C", or "" when unclassified. */
    val classLabel: String get() = AirspaceTypes.classLabel(icaoClass)

    /** "TMA · class C · 1500 ft to FL 95". */
    val summary: String
        get() = listOfNotNull(typeLabel, classLabel.takeIf { it.isNotEmpty() }?.let { "class $it" },
            "${lower.label()} to ${upper.label()}").joinToString(" · ")
}

/** OpenAIP's type and class codes, and which ones Garud warns about. */
object AirspaceTypes {
    const val RESTRICTED = 1
    const val DANGER = 2
    const val PROHIBITED = 3
    const val CTR = 4
    const val TMZ = 5
    const val RMZ = 6
    const val TMA = 7
    const val FIR = 10
    const val UIR = 11
    const val CTA = 26
    const val ACC = 27
    const val FIS = 33

    /** Warned about in flight. Everything else is drawn on the map only. */
    val WARNED = setOf(CTR, TMA, CTA, RESTRICTED, DANGER, PROHIBITED, TMZ, RMZ)
    /** Restricted, danger and prohibited: warned about whatever their class. */
    val SPECIAL_USE = setOf(RESTRICTED, DANGER, PROHIBITED)
    /**
     * Warned about whatever their ICAO class: special use, and zones that need a radio or transponder a
     * paraglider rarely carries (RMZ and TMZ are often class E or G, and still apply).
     */
    val ANY_CLASS = SPECIAL_USE + setOf(TMZ, RMZ)
    /** Huge regions that would cover the whole map: not drawn. */
    val NOT_DRAWN = setOf(FIR, UIR, ACC, FIS)
    /** ICAO classes E, F and G. */
    val CLASS_EFG = setOf(4, 5, 6)

    private val LABELS = mapOf(
        0 to tr("Other"), 1 to tr("Restricted"), 2 to tr("Danger"), 3 to tr("Prohibited"), 4 to "CTR", 5 to "TMZ", 6 to "RMZ",
        7 to "TMA", 8 to "TRA", 9 to "TSA", 10 to "FIR", 11 to "UIR", 12 to "ADIZ", 13 to "ATZ", 14 to "MATZ",
        15 to tr("Airway"), 16 to "MTR", 17 to tr("Alert area"), 18 to tr("Warning area"), 19 to tr("Protected area"), 20 to "HTZ",
        21 to tr("Gliding sector"), 22 to "TRP", 23 to "TIZ", 24 to "TIA", 25 to "MTA", 26 to "CTA", 27 to tr("ACC sector"),
        28 to tr("Sport area"), 29 to tr("Low overflight restriction"), 30 to "MRT", 31 to "TFR", 32 to tr("VFR sector"),
        33 to tr("FIS sector"), 34 to "LTA", 35 to "UTA", 36 to "MCTR"
    )

    fun label(type: Int): String = LABELS[type] ?: tr("Airspace")

    fun classLabel(icao: Int): String = when (icao) {
        in 0..6 -> "ABCDEFG"[icao].toString()
        else -> ""
    }

    /** Whether an airspace is warned about in flight: its type is on the list, and (CTR, TMA, CTA) class E to G only when asked. */
    fun warned(a: Airspace, includeEfg: Boolean): Boolean =
        a.type in WARNED && (a.type in ANY_CLASS || includeEfg || a.icaoClass !in CLASS_EFG)

    /** How the map colours it: 2 red (restricted, danger, prohibited), 1 blue (CTR, TMA, CTA), 0 grey. */
    fun colourGroup(type: Int): Int = when (type) {
        in SPECIAL_USE -> 2
        CTR, TMA, CTA, 36 -> 1
        else -> 0
    }
}

/** A page of the OpenAIP airspace list. */
class AirspacePage(val items: List<Airspace>, val page: Int, val totalPages: Int, val raw: JSONArray)

/** Reads OpenAIP core API JSON. Items without a usable polygon or limits are skipped, never guessed. */
object AirspaceParser {
    fun page(json: String): AirspacePage {
        val o = JSONObject(json)
        val arr = o.optJSONArray("items") ?: JSONArray()
        return AirspacePage(items(arr), o.optInt("page", 1), o.optInt("totalPages", 1), arr)
    }

    fun items(arr: JSONArray): List<Airspace> = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { item(it) } }

    fun item(o: JSONObject): Airspace? {
        val geom = o.optJSONObject("geometry") ?: return null
        if (geom.optString("type") != "Polygon") return null
        val ring = geom.optJSONArray("coordinates")?.optJSONArray(0) ?: return null
        val poly = ArrayList<DoubleArray>(ring.length())
        for (i in 0 until ring.length()) {
            val p = ring.optJSONArray(i) ?: continue
            if (p.length() < 2) continue
            val lon = p.optDouble(0); val lat = p.optDouble(1)
            if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
            poly += doubleArrayOf(lat, lon)
        }
        // A closed ring repeats its first point; drop the repeat.
        if (poly.size >= 2 && poly.first()[0] == poly.last()[0] && poly.first()[1] == poly.last()[1]) poly.removeAt(poly.size - 1)
        if (poly.size < 3) return null
        val lower = limit(o.optJSONObject("lowerLimit")) ?: return null
        val upper = limit(o.optJSONObject("upperLimit")) ?: return null
        return Airspace(
            id = o.optString("_id").ifEmpty { o.optString("name") + poly.first()[0] },
            name = o.optString("name").trim().ifEmpty { tr("Unnamed") },
            type = o.optInt("type", 0),
            icaoClass = o.optInt("icaoClass", 8),
            polygon = poly, lower = lower, upper = upper
        )
    }

    private fun limit(o: JSONObject?): AirspaceLimit? {
        o ?: return null
        if (!o.has("value")) return null
        val v = o.optDouble("value")
        if (v.isNaN()) return null
        val unit = when (o.optInt("unit", -1)) { 0 -> AirspaceUnit.M; 1 -> AirspaceUnit.FT; 6 -> AirspaceUnit.FL; else -> return null }
        val ref = when (o.optInt("referenceDatum", -1)) { 0 -> AirspaceRef.GND; 1 -> AirspaceRef.MSL; 2 -> AirspaceRef.STD; else -> return null }
        return AirspaceLimit(v, unit, ref)
    }
}

/** Geometry in a local metric frame (flat projection around the point asked about; fine within ~100 km). */
object AirspaceGeo {
    private const val M_PER_DEG = 111_195.0

    private class Frame(val lat0: Double, val lon0: Double) {
        val k = cos(Math.toRadians(lat0))
        fun x(lon: Double) = (lon - lon0) * M_PER_DEG * k
        fun y(lat: Double) = (lat - lat0) * M_PER_DEG
    }

    /** True when (lat, lon) is inside the polygon (ray casting). */
    fun inside(lat: Double, lon: Double, poly: List<DoubleArray>): Boolean {
        var inside = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val yi = poly[i][0]; val xi = poly[i][1]; val yj = poly[j][0]; val xj = poly[j][1]
            if ((yi > lat) != (yj > lat) && lon < (xj - xi) * (lat - yi) / (yj - yi) + xi) inside = !inside
            j = i
        }
        return inside
    }

    /** Horizontal distance from (lat, lon) to the nearest edge of the polygon, metres (also when inside). */
    fun distanceToEdgeM(lat: Double, lon: Double, poly: List<DoubleArray>): Double {
        val f = Frame(lat, lon)
        var best = Double.MAX_VALUE
        var j = poly.size - 1
        for (i in poly.indices) {
            best = min(best, segDist(f.x(poly[j][1]), f.y(poly[j][0]), f.x(poly[i][1]), f.y(poly[i][0])))
            j = i
        }
        return best
    }

    /** Distance from the origin to the segment (ax, ay)-(bx, by). */
    private fun segDist(ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax; val dy = by - ay
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0.0) 0.0 else ((-ax * dx - ay * dy) / len2).coerceIn(0.0, 1.0)
        val px = ax + t * dx; val py = ay + t * dy
        return sqrt(px * px + py * py)
    }

    /** A quick lower bound of the distance to the airspace's bounding box, metres; 0 inside the box. */
    fun boxDistanceM(lat: Double, lon: Double, a: Airspace): Double {
        val dLat = max(0.0, max(a.south - lat, lat - a.north)) * M_PER_DEG
        val dLon = max(0.0, max(a.west - lon, lon - a.east)) * M_PER_DEG * cos(Math.toRadians(lat))
        return sqrt(dLat * dLat + dLon * dLon)
    }

    /** True when the airspace's box comes within [radiusM] of the point. */
    fun near(lat: Double, lon: Double, a: Airspace, radiusM: Double): Boolean = boxDistanceM(lat, lon, a) <= radiusM
}

/** Where the pilot is vertically against an airspace's band. */
enum class AirspaceVertical { BELOW, INSIDE, ABOVE, UNKNOWN }

/** A warning to show and maybe say. [spoken] has no unit symbols, for the voice; [text] is for the banner. */
data class AirspaceAlert(val airspace: Airspace, val inside: Boolean, val distM: Double, val text: String, val spoken: String)

/** What the warner needs from settings. */
data class AirspaceOptions(
    val includeEfg: Boolean = false,
    val alt: AltUnit = AltUnit.M,
    val dist: DistUnit = DistUnit.KM,
    /** Wave 6, 6.4: the QNH the pilot's height is on, hPa; flight levels (STD) are then put at their true height. */
    val qnhHpa: Double? = null
)

/**
 * The warning rules, fed one fix at a time. An airspace counts when it is closer than [nearM] horizontally
 * (or the pilot is over or under it) and the pilot's altitude is within [bandM] of its floor-to-ceiling band
 * or inside it. Approaching: one warning per airspace, then quiet until the pilot has moved clearly away
 * (beyond [resetM] or more than [resetBandM] above or below), so a pilot flying along a boundary is not
 * nagged. Inside (in the polygon and inside the band): "Inside airspace" at once and then at most every
 * [insideRepeatMs]. A floor or ceiling above ground with no terrain height is unknown: treated as counting,
 * and the words say "above ground" so the pilot judges it.
 */
class AirspaceWarner(
    private val nearM: Double = 2_000.0,
    private val bandM: Double = 300.0,
    private val resetM: Double = 2_500.0,
    private val resetBandM: Double = 400.0,
    private val insideRepeatMs: Long = 60_000
) {
    private val approached = HashSet<String>()
    private val lastInside = HashMap<String, Long>()

    fun reset() { approached.clear(); lastInside.clear() }

    /** Vertical position against the band, with [margin] metres of tolerance counted as "near" by the caller. */
    fun vertical(a: Airspace, altMsl: Double, groundM: Double?, qnhHpa: Double? = null): Pair<AirspaceVertical, Double> {
        val floor = a.lower.mslM(groundM, qnhHpa) // Wave 6, 6.4
        val ceil = a.upper.mslM(groundM, qnhHpa)
        if (floor == null || ceil == null) {
            // One limit unknown: still decide on the known one when it clearly puts the pilot outside.
            if (floor != null && altMsl < floor) return AirspaceVertical.BELOW to (floor - altMsl)
            if (ceil != null && altMsl > ceil) return AirspaceVertical.ABOVE to (altMsl - ceil)
            return AirspaceVertical.UNKNOWN to 0.0
        }
        return when {
            altMsl < floor -> AirspaceVertical.BELOW to (floor - altMsl)
            altMsl > ceil -> AirspaceVertical.ABOVE to (altMsl - ceil)
            else -> AirspaceVertical.INSIDE to 0.0
        }
    }

    /**
     * Warnings for this fix, most urgent first. [altMsl] is the pilot's altitude above sea level (GPS),
     * [groundM] the terrain height under the pilot, or null when not known.
     */
    fun onFix(tMs: Long, lat: Double, lon: Double, altMsl: Double, groundM: Double?, all: List<Airspace>, o: AirspaceOptions): List<AirspaceAlert> {
        val out = ArrayList<AirspaceAlert>()
        for (a in all) {
            if (!AirspaceTypes.warned(a, o.includeEfg)) continue
            if (!AirspaceGeo.near(lat, lon, a, resetM + 500)) { approached.remove(a.id); lastInside.remove(a.id); continue }
            val inPoly = AirspaceGeo.inside(lat, lon, a.polygon)
            val edge = AirspaceGeo.distanceToEdgeM(lat, lon, a.polygon)
            val hDist = if (inPoly) 0.0 else edge
            val (v, vGap) = vertical(a, altMsl, groundM, o.qnhHpa) // Wave 6, 6.4
            val counts = hDist < nearM && (v == AirspaceVertical.INSIDE || v == AirspaceVertical.UNKNOWN || vGap <= bandM)
            val inside = inPoly && v == AirspaceVertical.INSIDE
            if (inside) {
                val last = lastInside[a.id]
                if (last == null || tMs - last >= insideRepeatMs) {
                    lastInside[a.id] = tMs
                    out += AirspaceAlert(a, true, 0.0, tr("Inside airspace: {0} ({1})", a.name, a.typeLabel), tr("Inside airspace: {0}", a.name))
                }
                approached += a.id
                continue
            }
            lastInside.remove(a.id)
            if (!counts) {
                if (hDist > resetM || (v != AirspaceVertical.INSIDE && v != AirspaceVertical.UNKNOWN && vGap > resetBandM)) approached.remove(a.id)
                continue
            }
            if (a.id in approached) continue
            approached += a.id
            val where = when {
                !inPoly -> "ahead"
                v == AirspaceVertical.BELOW -> "above"
                v == AirspaceVertical.ABOVE -> "below"
                else -> "here"
            }
            val height = when (v) {
                AirspaceVertical.BELOW, AirspaceVertical.UNKNOWN -> if (a.lower.isGround) tr("from ground") else "base " + a.lower.spoken(o.alt)
                AirspaceVertical.ABOVE -> "top " + a.upper.spoken(o.alt)
                AirspaceVertical.INSIDE -> tr("at your height")
            }
            val dist = if (inPoly) null else distanceWords(hDist, o.dist)
            out += AirspaceAlert(a, false, hDist,
                tr("Airspace {0}: {1}, ", where, a.name) + listOfNotNull(dist?.first, height).joinToString(", "),
                tr("Airspace {0}: {1}, ", where, a.name) + listOfNotNull(dist?.second, height).joinToString(", "))
        }
        return out.sortedWith(compareBy<AirspaceAlert>({ !it.inside }, { it.distM }))
    }

    companion object {
        /** ("1.5 km", "1.5 kilometres"), one decimal; under 100 m it says "under 100 metres". */
        fun distanceWords(m: Double, unit: DistUnit): Pair<String, String> {
            if (unit == DistUnit.MI) {
                val mi = m / 1609.344
                val s = String.format(Locale.UK, "%.1f", mi)
                return "$s mi" to "$s miles"
            }
            if (m < 100) return tr("under 100 m") to tr("under 100 metres")
            val s = String.format(Locale.UK, "%.1f", m / 1000)
            return "$s km" to "$s kilometres"
        }

        /** Days between [savedMs] and [nowMs], rounded down. */
        fun ageDays(savedMs: Long, nowMs: Long): Int = (abs(nowMs - savedMs) / 86_400_000L).toInt()
    }
}

/**
 * The airspace side of one recording (I2, beta), pure so it can be tested. Keeps its own copy of the saved
 * airspace, from what the store's load returns (never the maps' shared copy, which the map, the goal screen
 * and the refresh on app open change), says when the saved areas should be read again, tracks whether the
 * pilot is still inside a saved area, and runs the [warner].
 */
class AirspaceSession(
    /** Read the saved areas again after moving this far from where they were last read. */
    private val reloadM: Double = 20_000.0,
    /** Outside every saved area: read again this often, in case an area was saved meanwhile. */
    private val uncoveredRetryMs: Long = 120_000,
    /** A saved area counts as covering the pilot this far inside its edge (warnings look 2 km ahead). */
    private val edgeMarginM: Double = 5_000.0,
    val warner: AirspaceWarner = AirspaceWarner()
) {
    enum class Note { NONE_SAVED, LEFT_AREA }

    /** The airspace the warnings use now. */
    var items: List<Airspace> = emptyList(); private set
    private var areas: List<DoubleArray> = emptyList()
    private var loadedAt: DoubleArray? = null
    private var loadedMs = 0L
    private var covered: Boolean? = null

    /** Whether to read the saved areas now. */
    fun needsLoad(lat: Double, lon: Double, tMs: Long): Boolean {
        val at = loadedAt ?: return true
        if (Stats.haversine(at[0], at[1], lat, lon) > reloadM) return true
        return covered == false && tMs - loadedMs >= uncoveredRetryMs
    }

    /** What the store's load returned: [loaded] items (null when nothing is saved there) and the [areas] (lat, lon, radius m). */
    fun onLoaded(lat: Double, lon: Double, tMs: Long, loaded: List<Airspace>?, areas: List<DoubleArray>) {
        loadedAt = doubleArrayOf(lat, lon)
        loadedMs = tMs
        items = loaded.orEmpty()
        this.areas = areas
    }

    fun isCovered(lat: Double, lon: Double): Boolean =
        areas.any { Stats.haversine(it[0], it[1], lat, lon) <= it[2] - edgeMarginM }

    /**
     * Checks coverage at a fix. [Note.NONE_SAVED] at the first fix when no saved area covers it;
     * [Note.LEFT_AREA] once each time the pilot leaves the saved areas (again after coming back in).
     */
    fun coverage(lat: Double, lon: Double): Note? {
        val now = isCovered(lat, lon)
        val was = covered
        covered = now
        return when {
            was == null && !now -> Note.NONE_SAVED
            was == true && !now -> Note.LEFT_AREA
            else -> null
        }
    }

    /** At take-off: approaches seen on the ground (walking to launch, driving up) are forgotten, so they warn again in the air. */
    fun onTakeOff() = warner.reset()

    fun onFix(tMs: Long, lat: Double, lon: Double, altMsl: Double, groundM: Double?, o: AirspaceOptions): List<AirspaceAlert> =
        warner.onFix(tMs, lat, lon, altMsl, groundM, items, o)
}
