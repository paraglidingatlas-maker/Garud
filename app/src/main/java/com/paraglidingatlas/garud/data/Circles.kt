package com.paraglidingatlas.garud.data

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * One full 360 degree turn inside a thermal. Positions are metres east ([cx]) and north ([cy]) of the
 * thermal's first fix, in the frame that drifts with the wind (see [ThermalAnalysis]).
 */
data class ThermalCircle(
    /** First and last sample index of the turn, inclusive, in the flight's samples. */
    val from: Int,
    val to: Int,
    val startMs: Long,
    val endMs: Long,
    val cx: Double,
    val cy: Double,
    val radiusM: Double,
    /** Average climb over the turn, m/s. */
    val avgClimb: Double,
    /** Average climb in each of the 8 sectors round the centre (0 = north, 1 = north-east, ...); null when no fix fell in it. */
    val sectorClimb: List<Double?>,
    /** The sector with the strongest climb. */
    val bestSector: Int,
    /** Climb-weighted centroid of the fixes in [bestSector]. */
    val bestX: Double,
    val bestY: Double,
    /** Distance from this circle's centre to the thermal's likely core, metres. */
    val coreOffsetM: Double,
    /** True when turning right (clockwise seen from above). */
    val clockwise: Boolean
)

/**
 * One thermal of a flight, split into full turns. Everything is in a local metric frame centred on the
 * thermal's first fix at [refMs], with the wind drift taken out: a fix at time t is moved back by
 * wind × (t − refMs), so circles flown in air that drifts downwind sit on top of each other instead of
 * smearing. [xs] and [ys] are that frame's
 * positions of every fix from [from] to [to].
 */
data class ThermalAnalysis(
    val index: Int,
    val from: Int,
    val to: Int,
    val startMs: Long,
    val endMs: Long,
    val gainM: Double,
    /** Average climb over the whole thermal, m/s. */
    val avgClimb: Double,
    val originLat: Double,
    val originLon: Double,
    val refMs: Long,
    /** The wind used to take out the drift: the way the air moves, m/s east and north. */
    val windEast: Double,
    val windNorth: Double,
    val xs: List<Double>,
    val ys: List<Double>,
    /** Climb (vario, m/s) of every fix from [from] to [to]. */
    val climbs: List<Double>,
    val circles: List<ThermalCircle>,
    /** The likely core, climb-weighted over the best sector of each circle; null with no circles. */
    val coreX: Double?,
    val coreY: Double?,
    /** Mean of the circles' core offsets, metres. */
    val meanOffsetM: Double?,
    /** How well centred, 0 to 100: 100 × (1 − mean core offset / mean radius), clamped. Low confidence. */
    val score: Int?,
    /** From the middle of the circles to the core: distance in metres and bearing in degrees from north. */
    val shiftM: Double?,
    val shiftDeg: Double?
) {
    val durationS: Long get() = (endMs - startMs) / 1000
}

/**
 * Thermal centring: splits each thermal into full turns, fits a circle to each, finds where the climb was
 * strongest and how far the circles were from it. Pure, so it can be tested on invented flights.
 *
 * - Thermals: ThermalEntered to ThermalLeft events; a flight without thermal events uses runs of turning
 *   (see [turningRuns]) whose average climb is above zero.
 * - Drift: the wind from the flight's wind log (nearest in time), else worked out from the circling with
 *   [WindEstimator], else none.
 * - A turn ends once the heading (in the drifting frame) has changed by 360 degrees. Turns with fewer than
 *   8 fixes, or a fitted radius outside 5 to 400 m, are left out.
 * - Core: the climb-weighted centroid of the best sector of each circle, averaged over the circles with
 *   weight = the best sector's climb (at least 0.05). A rough guide: it can only lie where the pilot flew.
 */
object Circles {

    private const val M_PER_DEG = 111_320.0
    const val SECTORS = 8

    /** Every thermal of [f], in time order. */
    fun of(f: Flight): List<ThermalAnalysis> {
        val s = f.samples
        if (s.size < 10) return emptyList()
        val ranges = thermalRanges(s, f.events)
        if (ranges.isEmpty()) return emptyList()
        val estimates = if (f.wind.isEmpty()) estimateWind(s) else emptyList()
        return ranges.mapIndexedNotNull { n, r ->
            val mid = (s[r.first].t + s[r.last].t) / 2
            val (we, wn) = windAt(f.wind, estimates, mid)
            analyse(s, r, we, wn, n)
        }.mapIndexed { n, a -> a.copy(index = n) }
    }

    /** The air's movement (east, north, m/s) from a logged wind point: "from 270" means the air moves east. */
    fun airMove(w: WindPoint): Pair<Double, Double> {
        val a = Math.toRadians(w.fromDeg)
        return -w.speedMs * sin(a) to -w.speedMs * cos(a)
    }

    private fun windAt(log: List<WindPoint>, estimates: List<Wind>, atMs: Long): Pair<Double, Double> {
        log.minByOrNull { abs(it.t - atMs) }?.let { return airMove(it) }
        val w = estimates.lastOrNull { it.atMs <= atMs } ?: estimates.firstOrNull() ?: return 0.0 to 0.0
        return w.east to w.north
    }

    /** Every wind estimate the circling gives, in time order. */
    fun estimateWind(s: List<Sample>): List<Wind> {
        val est = WindEstimator()
        val out = ArrayList<Wind>()
        var track: Double? = null
        for (i in s.indices) {
            if (i > 0 && Stats.haversine(s[i - 1].lat, s[i - 1].lon, s[i].lat, s[i].lon) > 2.0)
                track = WindEstimator.bearing(s[i - 1].lat, s[i - 1].lon, s[i].lat, s[i].lon)
            val w = est.add(s[i].t, s[i].speed.toDouble(), track)
            if (w != null && (out.isEmpty() || out.last() !== w)) out += w
        }
        return out
    }

    /** Sample index ranges of the thermals: from events when there are any, else turning runs with gain. */
    fun thermalRanges(s: List<Sample>, events: List<FlightEvent>): List<IntRange> {
        if (s.isEmpty()) return emptyList()
        val sorted = events.sortedBy { it.t }
        if (sorted.any { it is FlightEvent.ThermalEntered }) {
            val out = ArrayList<IntRange>()
            var start: Long? = null
            for (e in sorted) when (e) {
                is FlightEvent.ThermalEntered -> if (start == null) start = e.t
                is FlightEvent.ThermalLeft, is FlightEvent.Landing -> start?.let { st ->
                    val r = indexAt(s, st)..indexAt(s, e.t)
                    if (r.last - r.first >= 5) out += r
                    start = null
                }
                else -> {}
            }
            start?.let { st -> val r = indexAt(s, st)..s.lastIndex; if (r.last - r.first >= 5) out += r }
            return out
        }
        return turningRuns(s).filter { r -> alt(s[r.last]) - alt(s[r.first]) > 0 }
    }

    /** Height used for gains: barometric when the phone has one (smoother), else GPS. */
    fun alt(x: Sample): Double = x.baroAlt ?: x.gpsAlt

    /** The index of the first sample at or after [t] (the last one if none). */
    fun indexAt(s: List<Sample>, t: Long): Int {
        var lo = 0
        var hi = s.lastIndex
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (s[mid].t < t) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** Heading change at each sample over the ground, degrees (signed); 0 where the glider did not move. */
    fun turns(s: List<Sample>): DoubleArray {
        val out = DoubleArray(s.size)
        var prev: Double? = null
        for (i in 1 until s.size) {
            val a = s[i - 1]; val b = s[i]
            if (Stats.haversine(a.lat, a.lon, b.lat, b.lon) <= 1.0) continue
            val h = WindEstimator.bearing(a.lat, a.lon, b.lat, b.lon)
            prev?.let { out[i] = WindEstimator.angleDiff(it, h) }
            prev = h
        }
        return out
    }

    /** Total heading change, either way, in the [halfMs] before and after each sample. */
    fun turnAround(s: List<Sample>, turns: DoubleArray, halfMs: Long): DoubleArray {
        val out = DoubleArray(s.size)
        var lo = 0
        var hi = 0
        var sum = 0.0
        for (i in s.indices) {
            while (hi < s.size && s[hi].t <= s[i].t + halfMs) { sum += abs(turns[hi]); hi++ }
            while (s[lo].t < s[i].t - halfMs) { sum -= abs(turns[lo]); lo++ }
            out[i] = sum
        }
        return out
    }

    /**
     * Runs of circling found from the heading alone: a fix is "turning" when the heading changed by more
     * than 120 degrees in the 20 s around it; runs closer than 8 s are joined; a run counts when it lasts at
     * least 25 s and turns through at least 300 degrees one way.
     */
    fun turningRuns(s: List<Sample>): List<IntRange> {
        if (s.size < 3) return emptyList()
        val turns = turns(s)
        val around = turnAround(s, turns, 10_000)
        val raw = ArrayList<IntRange>()
        var start = -1
        for (i in s.indices) {
            val on = around[i] > 120.0
            if (on && start < 0) start = i
            if (!on && start >= 0) { raw += start until i; start = -1 }
        }
        if (start >= 0) raw += start..s.lastIndex
        val joined = ArrayList<IntRange>()
        for (r in raw) {
            val last = joined.lastOrNull()
            if (last != null && s[r.first].t - s[last.last].t <= 8_000) joined[joined.lastIndex] = last.first..r.last
            else joined += r
        }
        return joined.filter { r ->
            var net = 0.0
            for (i in r.first + 1..r.last) net += turns[i]
            s[r.last].t - s[r.first].t >= 25_000 && abs(net) >= 300.0
        }
    }

    /** Analyses one thermal (samples [r]) with the air moving [we] east and [wn] north, m/s. */
    fun analyse(s: List<Sample>, r: IntRange, we: Double, wn: Double, index: Int = 0): ThermalAnalysis? {
        if (r.isEmpty() || r.first < 0 || r.last > s.lastIndex || r.last - r.first < 2) return null
        val o = s[r.first]
        val ref = o.t
        val k = M_PER_DEG * cos(Math.toRadians(o.lat))
        val xs = ArrayList<Double>(r.last - r.first + 1)
        val ys = ArrayList<Double>(r.last - r.first + 1)
        for (i in r) {
            val dt = (s[i].t - ref) / 1000.0
            xs += (s[i].lon - o.lon) * k - we * dt
            ys += (s[i].lat - o.lat) * M_PER_DEG - wn * dt
        }

        // Split into full turns by the heading in the drifting frame.
        val circles = ArrayList<ThermalCircle>()
        var start = 0
        var cum = 0.0
        var prev: Double? = null
        for (j in 1 until xs.size) {
            val dx = xs[j] - xs[j - 1]; val dy = ys[j] - ys[j - 1]
            if (hypot(dx, dy) < 0.3) continue
            val h = Math.toDegrees(atan2(dx, dy))
            prev?.let { cum += WindEstimator.angleDiff(it, h) }
            prev = h
            if (abs(cum) >= 359.9) {
                circle(s, r.first, xs, ys, start, j, cum > 0)?.let { circles += it }
                start = j
                cum = 0.0
            }
        }

        // The likely core, and each circle's offset from it.
        var coreX: Double? = null
        var coreY: Double? = null
        if (circles.isNotEmpty()) {
            var sw = 0.0; var sx = 0.0; var sy = 0.0
            for (c in circles) {
                val w = maxOf(c.sectorClimb[c.bestSector] ?: 0.0, 0.05)
                sw += w; sx += w * c.bestX; sy += w * c.bestY
            }
            coreX = sx / sw; coreY = sy / sw
        }
        val withOffsets = if (coreX != null && coreY != null)
            circles.map { it.copy(coreOffsetM = hypot(it.cx - coreX, it.cy - coreY)) } else circles
        val meanOffset = withOffsets.takeIf { it.isNotEmpty() }?.map { it.coreOffsetM }?.average()
        val meanRadius = withOffsets.takeIf { it.isNotEmpty() }?.map { it.radiusM }?.average()
        val score = if (meanOffset != null && meanRadius != null && meanRadius > 0)
            (100 * (1 - meanOffset / meanRadius)).roundToInt().coerceIn(0, 100) else null
        var shiftM: Double? = null
        var shiftDeg: Double? = null
        if (coreX != null && coreY != null) {
            val mx = withOffsets.map { it.cx }.average()
            val my = withOffsets.map { it.cy }.average()
            shiftM = hypot(coreX - mx, coreY - my)
            shiftDeg = (Math.toDegrees(atan2(coreX - mx, coreY - my)) + 360) % 360
        }

        val e = s[r.last]
        val dur = (e.t - o.t) / 1000.0
        val gain = alt(e) - alt(o)
        return ThermalAnalysis(
            index, r.first, r.last, o.t, e.t, gain, if (dur > 0) gain / dur else 0.0,
            o.lat, o.lon, ref, we, wn, xs, ys, r.map { s[it].vario.toDouble() }, withOffsets, coreX, coreY, meanOffset, score, shiftM, shiftDeg
        )
    }

    /** One turn from local index [a] to [b] (inclusive) of the thermal starting at sample [base]. */
    private fun circle(s: List<Sample>, base: Int, xs: List<Double>, ys: List<Double>, a: Int, b: Int, cw: Boolean): ThermalCircle? {
        if (b - a + 1 < 8) return null
        val pts = (a..b).map { xs[it] to ys[it] }
        val (cx, cy, rad) = WindEstimator.fitCircle(pts) ?: return null
        if (rad < 5.0 || rad > 400.0) return null
        val sums = DoubleArray(SECTORS)
        val counts = IntArray(SECTORS)
        var total = 0.0
        for (j in a..b) {
            val v = s[base + j].vario.toDouble()
            total += v
            val sec = sectorOf(xs[j] - cx, ys[j] - cy)
            sums[sec] += v; counts[sec]++
        }
        val sector = List(SECTORS) { if (counts[it] == 0) null else sums[it] / counts[it] }
        val enough = (0 until SECTORS).filter { counts[it] >= 2 }.ifEmpty { (0 until SECTORS).filter { counts[it] >= 1 } }
        val best = enough.maxByOrNull { sector[it]!! } ?: return null
        // Climb-weighted centroid of the best sector, weights lifted so the weakest fix still counts a little.
        val inBest = (a..b).filter { sectorOf(xs[it] - cx, ys[it] - cy) == best }
        val low = inBest.minOf { s[base + it].vario.toDouble() }
        var sw = 0.0; var sx = 0.0; var sy = 0.0
        for (j in inBest) {
            val w = s[base + j].vario - low + 0.05
            sw += w; sx += w * xs[j]; sy += w * ys[j]
        }
        return ThermalCircle(
            base + a, base + b, s[base + a].t, s[base + b].t, cx, cy, rad, total / (b - a + 1),
            sector, best, sx / sw, sy / sw, 0.0, cw
        )
    }

    /** The sector (0 = north, clockwise in 45 degree steps) a point at [dx] east, [dy] north of a centre lies in. */
    fun sectorOf(dx: Double, dy: Double): Int {
        val b = (Math.toDegrees(atan2(dx, dy)) + 360) % 360
        return ((b + 22.5) / 45).toInt() % SECTORS
    }

    /** A plain sentence about where the core was, for the thermal screen. */
    fun shiftText(a: ThermalAnalysis, distance: (Double) -> String): String {
        val m = a.shiftM ?: return "Under one full turn, so there are no circles to compare."
        val deg = a.shiftDeg ?: 0.0
        return if (m < 10.0) "Your circles sat close to the strongest climb."
        else "Core was ${distance(m)} to the ${compass(deg)} of your circles."
    }

    /** A word for the centring score. */
    fun scoreWord(score: Int?): String = when {
        score == null -> "No full circles"
        score >= 75 -> "Well centred"
        score >= 50 -> "Fairly centred"
        else -> "Off the core"
    }

    /** Ground position (lat, lon) at [atMs] of a point [x], [y] in the drifting frame of [a]. */
    fun toLatLon(a: ThermalAnalysis, x: Double, y: Double, atMs: Long): Pair<Double, Double> {
        val dt = (atMs - a.refMs) / 1000.0
        val gx = x + a.windEast * dt
        val gy = y + a.windNorth * dt
        val k = M_PER_DEG * cos(Math.toRadians(a.originLat))
        return (a.originLat + gy / M_PER_DEG) to (a.originLon + gx / k)
    }
}
