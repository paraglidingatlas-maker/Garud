package com.paraglidingatlas.garud.data

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

// Step 3 (1 Jan 2027): what the plain boxes need that one fix alone cannot tell: the highest point, the height gained
// in this thermal, the wind at each height and the height over the last minutes. Plain Kotlin, fed once per fix.

/** The wind measured in one band of height. [floorM] is the band's lower edge; speed in m/s. */
data class WindBand(val floorM: Int, val speed: Double, val fromDeg: Double)

/** The tally so far, as the boxes read it. Metres. */
data class TallyNow(
    val maxAltM: Double? = null,
    /** True while circling. */
    val inThermal: Boolean = false,
    /** Height gained since this thermal was entered (can be negative); null when not circling. */
    val gainM: Double? = null,
    /** The gain of the last thermal left; null before the first. */
    val lastGainM: Double? = null,
    /** Highest band first. */
    val winds: List<WindBand> = emptyList(),
    /** Pack D: the average climb while circling in each band of height (its lower edge), m/s. */
    val climbs: Map<Int, Double> = emptyMap(),
    /** Height every [FlightTally.STEP_MS], oldest first, at most [FlightTally.KEEP] entries. */
    val heights: List<Float> = emptyList()
) {
    companion object { val NONE = TallyNow() }
}

class FlightTally {
    private var maxAlt: Double? = null
    private var entryAlt: Double? = null
    private var lastGain: Double? = null
    private var lastWindAt = Long.MIN_VALUE
    private var lastStepT = Long.MIN_VALUE
    private val heights = ArrayDeque<Float>()
    /** The last few heights, for the height a thermal was entered at: circling is noticed some seconds in. */
    private val recent = ArrayDeque<Double>()
    /** Band floor to the wind's east and north parts, m/s. */
    private val bands = HashMap<Int, DoubleArray>()
    /** Pack D: band floor to the height gained and the seconds spent circling in it. */
    private val climbBands = HashMap<Int, DoubleArray>()
    private var prevT = Long.MIN_VALUE
    private var prevAlt = 0.0

    fun reset() {
        maxAlt = null; entryAlt = null; lastGain = null; lastWindAt = Long.MIN_VALUE; lastStepT = Long.MIN_VALUE
        heights.clear(); recent.clear(); bands.clear(); climbBands.clear(); prevT = Long.MIN_VALUE
    }

    fun onFix(tMs: Long, altM: Double, phase: FlightPhase, wind: Wind?): TallyNow {
        maxAlt = maxOf(maxAlt ?: altM, altM)
        if (lastStepT == Long.MIN_VALUE || tMs - lastStepT >= STEP_MS || tMs < lastStepT) {
            lastStepT = tMs
            heights.addLast(altM.toFloat())
            while (heights.size > KEEP) heights.removeFirst()
        }
        val circling = phase == FlightPhase.CLIMBING
        if (circling && prevT != Long.MIN_VALUE && tMs - prevT in 1..5_000) {
            val b = climbBands.getOrPut((floor(altM / BAND_M) * BAND_M).toInt()) { DoubleArray(2) }
            b[0] += altM - prevAlt; b[1] += (tMs - prevT) / 1000.0
        }
        prevT = tMs; prevAlt = altM
        if (circling && entryAlt == null) entryAlt = minOf(recent.minOrNull() ?: altM, altM)
        if (!circling && entryAlt != null) { lastGain = altM - entryAlt!!; entryAlt = null }
        recent.addLast(altM)
        while (recent.size > ENTRY_LOOKBACK) recent.removeFirst()
        if (wind != null && wind.atMs != lastWindAt) {
            lastWindAt = wind.atMs
            val floorM = (floor(altM / BAND_M) * BAND_M).toInt()
            val old = bands[floorM]
            // A new measurement counts for half: steadier than the last circle alone, still quick to follow a change.
            bands[floorM] = if (old == null) doubleArrayOf(wind.east, wind.north)
            else doubleArrayOf((old[0] + wind.east) / 2, (old[1] + wind.north) / 2)
        }
        return TallyNow(
            maxAltM = maxAlt, inThermal = circling, gainM = entryAlt?.let { altM - it }, lastGainM = lastGain,
            winds = bands.entries.sortedByDescending { it.key }.map { (f, w) ->
                WindBand(f, hypot(w[0], w[1]), (Math.toDegrees(atan2(w[0], w[1])) + 180.0 + 360.0) % 360.0)
            },
            heights = heights.toList(),
            climbs = climbBands.filterValues { it[1] >= MIN_CLIMB_S }.mapValues { it.value[0] / it.value[1] }
        )
    }

    companion object {
        const val STEP_MS = 5_000L
        /** 15 minutes of heights. */
        const val KEEP = 180
        const val BAND_M = 200.0
        const val ENTRY_LOOKBACK = 20
        /** A band's climb is shown after this many seconds of circling in it. */
        const val MIN_CLIMB_S = 10.0
    }
}

/** Step 4: a thermal left this flight: where it was circled, how it climbed, and the wind then (m/s, east and north). */
data class ThermalSpot(val t: Long, val lat: Double, val lon: Double, val climb: Double, val gainM: Double,
    val windEast: Double = 0.0, val windNorth: Double = 0.0)

/** Step 4: the last thermals, for the map. They move with the wind, since the air that rose has drifted on. */
object ThermalSpots {
    const val KEEP = 8
    /** Less than this gained is a turn in a bubble, not a thermal worth coming back to. */
    const val MIN_GAIN_M = 50.0
    const val MAX_AGE_MS = 30 * 60_000L
    /** A mark is not moved further than this: beyond it the guess is worth nothing. */
    const val MAX_DRIFT_M = 4_000.0

    fun add(all: List<ThermalSpot>, s: ThermalSpot): List<ThermalSpot> =
        if (s.gainM < MIN_GAIN_M || s.climb <= 0.0) all else (all + s).takeLast(KEEP)

    /** The spots still worth showing at [nowMs]. */
    fun shown(all: List<ThermalSpot>, nowMs: Long): List<ThermalSpot> = all.filter { nowMs - it.t in 0..MAX_AGE_MS }

    /** Where [s] is drawn at [nowMs]: moved with its wind, latitude and longitude. */
    fun at(s: ThermalSpot, nowMs: Long): DoubleArray {
        val secs = ((nowMs - s.t).coerceAtLeast(0)) / 1000.0
        var e = s.windEast * secs; var n = s.windNorth * secs
        val d = hypot(e, n)
        if (d > MAX_DRIFT_M) { e *= MAX_DRIFT_M / d; n *= MAX_DRIFT_M / d }
        return doubleArrayOf(s.lat + n / 111_320.0, s.lon + e / (111_320.0 * cos(Math.toRadians(s.lat)).coerceAtLeast(0.01)))
    }

    /** How strongly a spot is drawn, 1 fresh to 0.25 at [MAX_AGE_MS]. */
    fun strength(s: ThermalSpot, nowMs: Long): Float = (1f - 0.75f * ((nowMs - s.t).coerceIn(0, MAX_AGE_MS)).toFloat() / MAX_AGE_MS)
}

/** The ground and the air ahead along the track, for the side view box. Heights above sea level, metres. */
class SideView(
    val lengthM: Double,
    /** Ground height at even steps from the glider to [lengthM]; null where no terrain is saved. */
    val ground: List<Double?>,
    /** Airspace ahead: from and to as parts of the length (0 to 1), floor and top in metres. */
    val airspaces: List<Slab> = emptyList()
) {
    class Slab(val from: Float, val to: Float, val lowerM: Double, val upperM: Double, val name: String)

    companion object {
        const val LENGTH_M = 5_000.0
        const val POINTS = 26

        /** The point [distM] from [lat], [lon] on bearing [brgDeg]. Flat maths: fine over a few km. */
        fun ahead(lat: Double, lon: Double, brgDeg: Double, distM: Double): DoubleArray {
            val b = Math.toRadians(brgDeg)
            val dLat = distM * cos(b) / 111_320.0
            val dLon = distM * sin(b) / (111_320.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.01))
            return doubleArrayOf(lat + dLat, lon + dLon)
        }

        /** The side view along [brgDeg] from the glider. [groundAt] and [spacesAt] are the saved terrain and airspace. */
        fun along(lat: Double, lon: Double, brgDeg: Double, spaces: List<Airspace>, qnhHpa: Double?, groundAt: (Double, Double) -> Double?): SideView {
            val pts = List(POINTS) { k -> ahead(lat, lon, brgDeg, LENGTH_M * k / (POINTS - 1)) }
            val ground = pts.map { groundAt(it[0], it[1]) }
            val slabs = ArrayList<Slab>()
            val end = pts.last()
            val south = minOf(lat, end[0]); val north = maxOf(lat, end[0]); val west = minOf(lon, end[1]); val east = maxOf(lon, end[1])
            for (a in spaces) {
                if (a.polygon.size < 3 || a.north < south || a.south > north || a.east < west || a.west > east) continue
                var from = -1
                for (k in 0..POINTS) {
                    val inside = k < POINTS && AirspaceGeo.inside(pts[k][0], pts[k][1], a.polygon)
                    if (inside && from < 0) from = k
                    if (!inside && from >= 0) {
                        val g = ground.subList(from, k).filterNotNull().minOrNull()
                        val lo = a.lower.mslM(g, qnhHpa)?.takeIf { it.isFinite() } ?: (g ?: 0.0)
                        val up = a.upper.mslM(g, qnhHpa)
                        if (up != null && up.isFinite() && up > lo) slabs += Slab(
                            (from - 0.5f).coerceAtLeast(0f) / (POINTS - 1), (k - 0.5f).coerceAtMost(POINTS - 1f) / (POINTS - 1), lo, up, a.name)
                        from = -1
                    }
                }
                if (slabs.size >= 4) break
            }
            return SideView(LENGTH_M, ground, slabs)
        }
    }
}
