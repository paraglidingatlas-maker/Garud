package com.paraglidingatlas.garud.data

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import com.paraglidingatlas.garud.l10n.tr

/**
 * One full 360 degree turn inside a thermal. Positions are metres east ([cx]) and north ([cy]) of the
 * thermal's first fix, in the frame that drifts with the wind (see [ThermalAnalysis]).
 *
 * Climb round the turn is fitted as climb(θ) = [meanClimb] + [amp] × cos(θ − [liftDeg]), θ being each fix's
 * bearing from the fitted centre, after the vario lag is taken out (see [Circles.lagMs]).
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
    /** Average climb over the turn as the vario showed it, m/s. */
    val avgClimb: Double,
    /** Average climb (lag corrected) in each of the 8 sectors round the centre (0 = north, 1 = north-east, ...); null when no fix fell in it. */
    val sectorClimb: List<Double?>,
    /** Fitted mean climb round the turn, m/s. */
    val meanClimb: Double,
    /** Fitted swing of climb round the turn, m/s: how much stronger one side was than the average. */
    val amp: Double,
    /** Bearing from the centre, degrees from north, of the side where the fitted climb was strongest. */
    val liftDeg: Double,
    /**
     * Rough distance from this circle's centre to the core, metres: radius × amp / mean climb (at least
     * 0.5), at most one radius. It assumes climb falls by about the mean climb across one radius, so it is
     * a rough figure only.
     */
    val roughOffsetM: Double,
    /** True when turning right (clockwise seen from above). */
    val clockwise: Boolean
) {
    /** Where this circle says the core was: the centre moved [roughOffsetM] towards [liftDeg]. */
    val coreX: Double get() = cx + roughOffsetM * sin(toRadians(liftDeg))
    val coreY: Double get() = cy + roughOffsetM * cos(toRadians(liftDeg))
}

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
    /** Climb (vario, m/s, lag corrected so it sits where it was flown) of every fix from [from] to [to]. */
    val climbs: List<Double>,
    val circles: List<ThermalCircle>,
    /** The likely core: the average of the circles' [ThermalCircle.coreX], [ThermalCircle.coreY]; null with no circles. Rough. */
    val coreX: Double?,
    val coreY: Double?,
    /** Mean of the circles' rough core offsets, metres. */
    val meanOffsetM: Double?,
    /** How well centred, 0 to 100: 100 × (1 − mean amp / max(mean climb, 0.5)), clamped. */
    val score: Int?,
    /** Mean rough offset, metres, and the climb-swing-weighted mean direction of the strong side, degrees from north. */
    val shiftM: Double?,
    val shiftDeg: Double?,
    /** How steady the strong side's direction was from circle to circle, 0 (all over) to 1 (always the same). */
    val steadiness: Double? = null
) {
    val durationS: Long get() = (endMs - startMs) / 1000
}

/**
 * Thermal centring: splits each thermal into full turns, fits a circle to each, fits how the climb changed
 * round each circle and how far the circles were from the core. Pure, so it can be tested on invented flights.
 *
 * - Thermals: ThermalEntered to ThermalLeft events; a flight without thermal events uses runs of turning
 *   (see [turningRuns]) whose average climb is above zero.
 * - Drift: the wind from the flight's wind log (nearest in time), else worked out from the circling with
 *   [WindEstimator], else none.
 * - A turn ends once the heading (in the drifting frame) has changed by 360 degrees. Turns with fewer than
 *   8 fixes, or a fitted radius outside 5 to 400 m, are left out.
 * - Vario lag: the vario reading at t + lag is put at the fix at t ([lagMs]: 1.6 s with a barometer, the
 *   0.4 s + 1.2 s filters; 4.5 s for climb from GPS height, 1.5 s + 3.0 s).
 * - Each circle: least squares fit climb(θ) = m + A cos(θ − φ). φ is the strong side; A the swing.
 * - Score: 100 × (1 − mean A / max(mean m, 0.5)), clamped 0 to 100. A pilot circling right on the core
 *   feels the same climb all round (A near 0); the further off, the bigger the swing.
 * - Core: each circle's centre moved towards φ by the rough offset R × A / max(m, 0.5) (at most R),
 *   averaged over the circles. Rough: it assumes climb falls by about the mean climb across one radius.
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
        val a = toRadians(w.fromDeg)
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
        val k = M_PER_DEG * cos(toRadians(o.lat))
        val xs = ArrayList<Double>(r.last - r.first + 1)
        val ys = ArrayList<Double>(r.last - r.first + 1)
        val lag = lagMs(o)
        val climbs = r.map { climbAfter(s, it, lag) }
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
            val h = toDegrees(atan2(dx, dy))
            prev?.let { cum += WindEstimator.angleDiff(it, h) }
            prev = h
            if (abs(cum) >= 359.9) {
                circle(s, r.first, xs, ys, climbs, start, j, cum > 0)?.let { circles += it }
                start = j
                cum = 0.0
            }
        }

        // The likely core: each circle's estimate, averaged.
        var coreX: Double? = null
        var coreY: Double? = null
        var meanOffset: Double? = null
        var score: Int? = null
        var shiftM: Double? = null
        var shiftDeg: Double? = null
        var steadiness: Double? = null
        if (circles.isNotEmpty()) {
            coreX = circles.map { it.coreX }.average()
            coreY = circles.map { it.coreY }.average()
            meanOffset = circles.map { it.roughOffsetM }.average()
            val meanAmp = circles.map { it.amp }.average()
            val meanM = circles.map { it.meanClimb }.average()
            score = (100 * (1 - meanAmp / maxOf(meanM, 0.5))).roundToInt().coerceIn(0, 100)
            var ve = 0.0; var vn = 0.0
            for (c in circles) {
                ve += c.amp * sin(toRadians(c.liftDeg)); vn += c.amp * cos(toRadians(c.liftDeg))
            }
            val sumAmp = circles.sumOf { it.amp }
            steadiness = if (sumAmp > 1e-9) hypot(ve, vn) / sumAmp else 0.0
            shiftM = meanOffset
            shiftDeg = (toDegrees(atan2(ve, vn)) + 360) % 360
        }

        val e = s[r.last]
        val dur = (e.t - o.t) / 1000.0
        val gain = alt(e) - alt(o)
        return ThermalAnalysis(
            index, r.first, r.last, o.t, e.t, gain, if (dur > 0) gain / dur else 0.0,
            o.lat, o.lon, ref, we, wn, xs, ys, climbs, circles, coreX, coreY, meanOffset, score, shiftM, shiftDeg, steadiness
        )
    }

    /** Lag of the recorded climb behind the air it was measured in, ms: barometer 1.6 s, GPS height 4.5 s. */
    fun lagMs(x: Sample): Long = if (x.baroAlt != null) BARO_LAG_MS else GPS_LAG_MS

    const val BARO_LAG_MS = 1600L
    const val GPS_LAG_MS = 4500L

    /** The vario reading [lag] ms after sample [i], linearly between fixes; the last one past the end. */
    fun climbAfter(s: List<Sample>, i: Int, lag: Long): Double {
        val t = s[i].t + lag
        var j = i
        while (j < s.lastIndex && s[j + 1].t < t) j++
        if (j >= s.lastIndex) return s.last().vario.toDouble()
        val a = s[j]; val b = s[j + 1]
        val span = (b.t - a.t).toDouble()
        val f = if (span <= 0) 1.0 else ((t - a.t) / span).coerceIn(0.0, 1.0)
        return a.vario + f * (b.vario - a.vario)
    }

    /**
     * Least squares fit v = m + p cos θ + q sin θ over bearings [th] (radians from north) and climbs [v].
     * Returns (m, amp, bearing of the strong side in degrees), or null when the bearings do not go round.
     */
    fun fitSwing(th: DoubleArray, v: DoubleArray): Triple<Double, Double, Double>? {
        val n = th.size
        if (n < 3) return null
        // Normal equations for columns 1, cos, sin.
        val m = Array(3) { DoubleArray(3) }
        val rhs = DoubleArray(3)
        for (i in 0 until n) {
            val row = doubleArrayOf(1.0, cos(th[i]), sin(th[i]))
            for (a in 0..2) { rhs[a] += row[a] * v[i]; for (b in 0..2) m[a][b] += row[a] * row[b] }
        }
        val x = solve3(m, rhs) ?: return null
        val amp = hypot(x[1], x[2])
        // cos(θ − φ) = cos θ cos φ + sin θ sin φ, and θ is measured from north towards east.
        val deg = (toDegrees(atan2(x[2], x[1])) + 360) % 360
        return Triple(x[0], amp, deg)
    }

    private fun solve3(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        fun det(m: Array<DoubleArray>) =
            m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) +
                m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])
        val d = det(a)
        if (abs(d) < 1e-9) return null
        return DoubleArray(3) { c -> det(Array(3) { r -> DoubleArray(3) { k -> if (k == c) b[r] else a[r][k] } }) / d }
    }

    /** One turn from local index [a] to [b] (inclusive) of the thermal starting at sample [base]; [climbs] lag corrected. */
    private fun circle(s: List<Sample>, base: Int, xs: List<Double>, ys: List<Double>, climbs: List<Double>, a: Int, b: Int, cw: Boolean): ThermalCircle? {
        if (b - a + 1 < 8) return null
        // The last fix closes the turn on the first one: leave it out of the fits so that bearing is not counted twice.
        val last = if (b > a + 8) b - 1 else b
        val pts = (a..last).map { xs[it] to ys[it] }
        val (cx, cy, rad) = WindEstimator.fitCircle(pts) ?: return null
        if (rad < 5.0 || rad > 400.0) return null
        val sums = DoubleArray(SECTORS)
        val counts = IntArray(SECTORS)
        var total = 0.0
        for (j in a..b) total += s[base + j].vario
        val th = DoubleArray(last - a + 1)
        val v = DoubleArray(last - a + 1)
        for (j in a..last) {
            val dx = xs[j] - cx; val dy = ys[j] - cy
            th[j - a] = atan2(dx, dy)
            v[j - a] = climbs[j]
            val sec = sectorOf(dx, dy)
            sums[sec] += climbs[j]; counts[sec]++
        }
        val sector = List(SECTORS) { if (counts[it] == 0) null else sums[it] / counts[it] }
        val (m, amp, deg) = fitSwing(th, v) ?: return null
        val offset = (rad * amp / maxOf(m, 0.5)).coerceAtMost(rad)
        return ThermalCircle(
            base + a, base + b, s[base + a].t, s[base + b].t, cx, cy, rad, total / (b - a + 1),
            sector, m, amp, deg, offset, cw
        )
    }

    /** The sector (0 = north, clockwise in 45 degree steps) a point at [dx] east, [dy] north of a centre lies in. */
    fun sectorOf(dx: Double, dy: Double): Int {
        val b = (toDegrees(atan2(dx, dy)) + 360) % 360
        return ((b + 22.5) / 45).toInt() % SECTORS
    }

    /** A plain sentence about where the lift was stronger, for the thermal screen. */
    fun shiftText(a: ThermalAnalysis, distance: (Double) -> String): String {
        val m = a.shiftM ?: return tr("Under one full turn, so there are no circles to compare.")
        val deg = a.shiftDeg ?: 0.0
        return when {
            (a.score ?: 0) >= 85 || m < 5.0 -> tr("Climb was about even all round your circles.")
            (a.steadiness ?: 1.0) < 0.4 -> tr("The stronger side moved round from circle to circle.")
            else -> tr("Lift was stronger to the {0}, roughly {1} off your circles.", compass(deg), distance(m))
        }
    }

    /** A word for the centring score. */
    fun scoreWord(score: Int?): String = when {
        score == null -> tr("No full circles")
        score >= 75 -> tr("Well centred")
        score >= 50 -> tr("Fairly centred")
        else -> tr("Off the core")
    }

    /** Ground position (lat, lon) at [atMs] of a point [x], [y] in the drifting frame of [a]. */
    fun toLatLon(a: ThermalAnalysis, x: Double, y: Double, atMs: Long): Pair<Double, Double> {
        val dt = (atMs - a.refMs) / 1000.0
        val gx = x + a.windEast * dt
        val gy = y + a.windNorth * dt
        val k = M_PER_DEG * cos(toRadians(a.originLat))
        return (a.originLat + gy / M_PER_DEG) to (a.originLon + gx / k)
    }
}
