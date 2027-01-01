package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Step 6 (1 Jan 2027): cables and power lines. The data is OpenStreetMap's (power lines, smaller power lines,
 * cable cars, lifts and goods cableways), read through the Overpass service and saved per area like the airspace.
 * This file is pure Kotlin (org.json only), so all of it runs in JVM tests: the model, the Overpass reader, the
 * saved form, a grid to find the cables near a point, and the "cable ahead" rule. Downloading is in CableStore.
 *
 * What it cannot know: OpenStreetMap has no heights for most cables, and many low cables (hay cables, farm
 * ropeways, a new line) are on no map at all. So a cable's height is a guess from the ground at its two ends and
 * a usual mast height for its kind, and silence never means the way is clear.
 */

/** The kinds Garud tells apart, each with the mast height it assumes, metres above the ground at the mast. */
enum class CableKind(val code: String, val mastM: Double) {
    /** High-voltage line on pylons. */
    POWER("p", 60.0),
    /** Smaller power line on poles. */
    MINOR("m", 15.0),
    /** Cable car, gondola, chair lift, goods cableway, zip line. */
    LIFT("l", 30.0),
    /** Drag lifts: T-bar, platter, rope tow. Low, along the slope. */
    DRAG("d", 10.0);

    val isPower: Boolean get() = this == POWER || this == MINOR

    companion object {
        fun of(code: String): CableKind? = entries.firstOrNull { it.code == code }
    }
}

/** One cable: [pts] holds lat, lon, lat, lon … along it. */
class Cable(val id: Long, val kind: CableKind, val name: String, val pts: DoubleArray) {
    val size: Int get() = pts.size / 2
    fun lat(i: Int) = pts[2 * i]
    fun lon(i: Int) = pts[2 * i + 1]
    val south: Double; val north: Double; val west: Double; val east: Double

    init {
        var s = 90.0; var n = -90.0; var w = 180.0; var e = -180.0
        for (i in 0 until size) { s = min(s, lat(i)); n = max(n, lat(i)); w = min(w, lon(i)); e = max(e, lon(i)) }
        south = s; north = n; west = w; east = e
    }
}

object Cables {
    const val CREDIT = "Cables © OpenStreetMap contributors"

    /** Aerialway values that are no cable in the air. */
    private val NOT_A_CABLE = setOf("station", "pylon", "magic_carpet", "proposed", "construction", "abandoned", "disused", "razed")
    private val DRAG = setOf("drag_lift", "t-bar", "j-bar", "platter", "rope_tow")

    /** The kind of an OpenStreetMap way from its tags, or null when it is not a cable in the air. */
    fun kindOf(tags: JSONObject): CableKind? {
        if (tags.optString("location") == "underground" || tags.optString("location") == "underwater") return null
        if (tags.optString("tunnel").let { it.isNotEmpty() && it != "no" }) return null
        return when (tags.optString("power")) {
            "line" -> CableKind.POWER
            "minor_line" -> CableKind.MINOR
            else -> when (val a = tags.optString("aerialway")) {
                "" -> null
                in NOT_A_CABLE -> null
                in DRAG -> CableKind.DRAG
                else -> CableKind.LIFT
            }
        }
    }

    /** Reads an Overpass answer ("out geom"): every way that is a cable, with its line. Anything odd is skipped. */
    fun fromOverpass(body: String): List<Cable> {
        val els = JSONObject(body).optJSONArray("elements") ?: return emptyList()
        val out = ArrayList<Cable>()
        for (i in 0 until els.length()) {
            val e = els.optJSONObject(i) ?: continue
            if (e.optString("type") != "way") continue
            val tags = e.optJSONObject("tags") ?: continue
            val kind = kindOf(tags) ?: continue
            val g = e.optJSONArray("geometry") ?: continue
            val pts = ArrayList<Double>(g.length() * 2)
            for (j in 0 until g.length()) {
                val p = g.optJSONObject(j) ?: continue
                val la = p.optDouble("lat"); val lo = p.optDouble("lon")
                if (la.isNaN() || lo.isNaN() || la < -90 || la > 90 || lo < -180 || lo > 180) continue
                pts += la; pts += lo
            }
            if (pts.size < 4) continue
            out += Cable(e.optLong("id"), kind, tags.optString("name").take(60), pts.toDoubleArray())
        }
        return out
    }

    /** The saved form: small, with positions to about a metre. */
    fun toJson(items: List<Cable>): JSONArray {
        val a = JSONArray()
        for (c in items) {
            val p = JSONArray()
            for (v in c.pts) p.put((v * 1e5).roundToInt())
            val o = JSONObject().put("i", c.id).put("k", c.kind.code).put("p", p)
            if (c.name.isNotEmpty()) o.put("n", c.name)
            a.put(o)
        }
        return a
    }

    fun fromJson(a: JSONArray): List<Cable> {
        val out = ArrayList<Cable>(a.length())
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val kind = CableKind.of(o.optString("k")) ?: continue
            val p = o.optJSONArray("p") ?: continue
            if (p.length() < 4 || p.length() % 2 != 0) continue
            out += Cable(o.optLong("i"), kind, o.optString("n"), DoubleArray(p.length()) { p.optInt(it) / 1e5 })
        }
        return out
    }

    /** Only the cables that reach into the circle, in case a server gives more than was asked. */
    fun within(items: List<Cable>, lat: Double, lon: Double, radiusM: Double): List<Cable> {
        val dLat = radiusM / 111_320.0
        val dLon = dLat / max(0.05, cos(Math.toRadians(lat)))
        return items.filter { it.north >= lat - dLat && it.south <= lat + dLat && it.east >= lon - dLon && it.west <= lon + dLon }
    }
}

/**
 * The cables of an area in a grid of about one kilometre, so the in-flight check looks at a handful of them each
 * second, not at thousands.
 */
class CableIndex(val items: List<Cable>) {
    private val cells = HashMap<Long, IntArray>()

    init {
        val tmp = HashMap<Long, ArrayList<Int>>()
        items.forEachIndexed { n, c ->
            for (i in 0 until c.size - 1) {
                val la0 = c.lat(i); val lo0 = c.lon(i); val la1 = c.lat(i + 1); val lo1 = c.lon(i + 1)
                val steps = max(1, (max(kotlin.math.abs(la1 - la0), kotlin.math.abs(lo1 - lo0)) / (CELL / 2)).toInt() + 1)
                for (s in 0..steps) {
                    val k = s.toDouble() / steps
                    val key = key(la0 + (la1 - la0) * k, lo0 + (lo1 - lo0) * k)
                    val l = tmp.getOrPut(key) { ArrayList() }
                    if (l.isEmpty() || l.last() != n) l += n
                }
            }
        }
        for ((k, v) in tmp) cells[k] = v.distinct().toIntArray()
    }

    private fun key(lat: Double, lon: Double): Long = floor(lat / CELL).toLong() * 100_000L + floor(lon / CELL).toLong()

    /** The cables with a part in the grid squares around the line from a to b (one square of margin). */
    fun near(lat0: Double, lon0: Double, lat1: Double, lon1: Double): List<Cable> {
        val seen = HashSet<Int>()
        val steps = max(1, (max(kotlin.math.abs(lat1 - lat0), kotlin.math.abs(lon1 - lon0)) / (CELL / 2)).toInt() + 1)
        for (s in 0..steps) {
            val k = s.toDouble() / steps
            val la = lat0 + (lat1 - lat0) * k; val lo = lon0 + (lon1 - lon0) * k
            for (dy in -1..1) for (dx in -1..1) cells[key(la + dy * CELL, lo + dx * CELL)]?.forEach { seen += it }
        }
        return seen.map { items[it] }
    }

    companion object {
        /** Grid square, degrees: about 1.1 km north to south. */
        const val CELL = 0.01
    }
}

/** A cable in the way: how far ahead, and how much height the pilot would have over it (null when not known). */
class CableAhead(val cable: Cable, val distM: Double, val clearM: Double?, val lat: Double, val lon: Double)

object CableWatch {
    /** How far ahead the check looks: this many seconds at the present ground speed, within the two limits. */
    const val LOOK_S = 30.0
    const val MIN_LOOK_M = 250.0
    const val MAX_LOOK_M = 900.0
    /** Passing closer than this beside a cable counts as meeting it. */
    const val SIDE_M = 40.0
    /** Warned about when the height over the cable's guessed top would be less than this. */
    const val MARGIN_M = 80.0

    /**
     * The nearest cable on the way ahead that the pilot would meet with less than [MARGIN_M] to spare, or null.
     * [altMsl] is the pilot's height above sea level, [varioMs] the present climb (only sink is counted, so a
     * climb never talks a cable away). [groundAt] is the saved terrain, null where none: with no terrain at the
     * cable its height is not known and nothing is returned, as a warning at every height would be noise.
     */
    fun ahead(
        lat: Double, lon: Double, altMsl: Double, trackDeg: Double, speedMs: Double, varioMs: Double,
        index: CableIndex, groundAt: (Double, Double) -> Double?
    ): CableAhead? {
        if (speedMs < 1.0) return null
        val look = (speedMs * LOOK_S).coerceIn(MIN_LOOK_M, MAX_LOOK_M)
        val mLat = 111_320.0
        val mLon = mLat * max(0.05, cos(Math.toRadians(lat)))
        val tr = Math.toRadians(trackDeg)
        val ex = sin(tr) * look; val ey = cos(tr) * look
        val endLat = lat + ey / mLat; val endLon = lon + ex / mLon
        var best: CableAhead? = null
        for (c in index.near(lat, lon, endLat, endLon)) {
            for (i in 0 until c.size - 1) {
                val ax = (c.lon(i) - lon) * mLon; val ay = (c.lat(i) - lat) * mLat
                val bx = (c.lon(i + 1) - lon) * mLon; val by = (c.lat(i + 1) - lat) * mLat
                val m = meet(ex, ey, ax, ay, bx, by) ?: continue
                val along = m[0] * look
                if (best != null && along >= best.distM) continue
                val u = m[1]
                val hx = ax + (bx - ax) * u; val hy = ay + (by - ay) * u
                val hLat = lat + hy / mLat; val hLon = lon + hx / mLon
                val gA = groundAt(c.lat(i), c.lon(i)); val gB = groundAt(c.lat(i + 1), c.lon(i + 1))
                val gH = groundAt(hLat, hLon)
                val top = when {
                    gA != null && gB != null -> max(gA + (gB - gA) * u, gH ?: Double.NEGATIVE_INFINITY) + c.kind.mastM
                    gH != null -> gH + c.kind.mastM
                    else -> null
                }
                val altThere = altMsl + min(varioMs, 0.0) * (along / speedMs)
                val clear = top?.let { altThere - it }
                if (clear == null || clear >= MARGIN_M) continue
                best = CableAhead(c, along, clear, hLat, hLon)
            }
        }
        return best
    }

    /**
     * Where the path from the origin to (ex, ey) comes within [SIDE_M] of the stretch a to b: the fraction along
     * the path and the fraction along the stretch, or null when it does not.
     */
    internal fun meet(ex: Double, ey: Double, ax: Double, ay: Double, bx: Double, by: Double): DoubleArray? {
        val dx = bx - ax; val dy = by - ay
        val den = ex * dy - ey * dx
        if (kotlin.math.abs(den) > 1e-9) {
            val t = (ax * dy - ay * dx) / den
            val u = (ax * ey - ay * ex) / den
            if (t in 0.0..1.0 && u in 0.0..1.0) return doubleArrayOf(t, u)
        }
        // No crossing: the closest of the four end-to-line distances.
        var bestD = SIDE_M; var out: DoubleArray? = null
        fun end(px: Double, py: Double, qx: Double, qy: Double, rx: Double, ry: Double, onPath: Boolean, fixed: Double) {
            val vx = rx - qx; val vy = ry - qy
            val l2 = vx * vx + vy * vy
            val k = if (l2 < 1e-9) 0.0 else (((px - qx) * vx + (py - qy) * vy) / l2).coerceIn(0.0, 1.0)
            val d = sqrt((px - qx - vx * k) * (px - qx - vx * k) + (py - qy - vy * k) * (py - qy - vy * k))
            if (d < bestD) { bestD = d; out = if (onPath) doubleArrayOf(k, fixed) else doubleArrayOf(fixed, k) }
        }
        end(ax, ay, 0.0, 0.0, ex, ey, true, 0.0)   // cable end a against the path
        end(bx, by, 0.0, 0.0, ex, ey, true, 1.0)   // cable end b against the path
        end(0.0, 0.0, ax, ay, bx, by, false, 0.0)  // the pilot against the cable
        end(ex, ey, ax, ay, bx, by, false, 1.0)    // the far end of the look against the cable
        return out
    }
}

/** Keeps the warnings apart: the same cable again only after [SAME_MS], any cable only after [ANY_MS]. */
class CableWarner {
    private val last = HashMap<Long, Long>()
    private var lastAny = Long.MIN_VALUE / 2

    fun shouldWarn(a: CableAhead, nowMs: Long): Boolean {
        if (nowMs - lastAny < ANY_MS) return false
        val t = last[a.cable.id]
        if (t != null && nowMs - t < SAME_MS) return false
        last[a.cable.id] = nowMs
        lastAny = nowMs
        return true
    }

    companion object {
        const val SAME_MS = 120_000L
        const val ANY_MS = 20_000L
    }
}
