package com.paraglidingatlas.garud.data

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Wind as worked out in the air. [east] and [north] are the way the air moves, in m/s,
 * so a wind *from* the west has a positive [east].
 */
data class Wind(val east: Double, val north: Double, val atMs: Long) {
    val speed: Double get() = hypot(east, north)

    /** Where the wind blows from, in degrees (0 = north, 90 = east), as pilots say it. */
    val fromDeg: Double get() = (toDegrees(atan2(east, north)) + 180.0 + 360.0) % 360.0
}

/** Ground speed and track together give the ground velocity. Track in degrees, 0 = north. */
fun velocity(speed: Double, trackDeg: Double): Pair<Double, Double> {
    val a = toRadians(trackDeg)
    return speed * sin(a) to speed * cos(a)
}

/** The eight compass points, for a short label such as "from NW". */
fun compass(deg: Double): String {
    val names = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    return names[(((deg % 360 + 360) % 360 + 22.5) / 45).toInt() % 8]
}

/**
 * Works out the wind from circling. While turning at a steady airspeed, the ground velocity
 * traces a circle whose centre is the wind: ground speed is highest flying downwind and
 * lowest flying into it. Once the last few dozen seconds cover a full turn, a circle is fitted
 * to the ground velocities and its centre taken as the wind.
 */
class WindEstimator(private val windowMs: Long = 90_000) {

    private class Fix(val t: Long, val ve: Double, val vn: Double, val track: Double)

    private val fixes = ArrayDeque<Fix>()

    /** The latest estimate, kept after circling stops so it can be used on the glide. */
    var latest: Wind? = null
        private set

    fun reset() { fixes.clear(); latest = null }

    /** Feeds one GPS fix. Returns the current estimate, which may be from an earlier turn. */
    fun add(tMs: Long, speed: Double, trackDeg: Double?): Wind? {
        if (trackDeg == null || speed < 2.0) return latest
        val (ve, vn) = velocity(speed, trackDeg)
        fixes.addLast(Fix(tMs, ve, vn, trackDeg))
        while (fixes.isNotEmpty() && tMs - fixes.first().t > windowMs) fixes.removeFirst()

        // The shortest run of recent fixes that turns through a whole circle.
        var turned = 0.0
        var start = -1
        for (i in fixes.size - 1 downTo 1) {
            turned += angleDiff(fixes[i - 1].track, fixes[i].track)
            if (abs(turned) >= 360.0) { start = i - 1; break }
        }
        if (start < 0 || fixes.size - start < 12) return latest

        val pts = (start until fixes.size).map { fixes[it].ve to fixes[it].vn }
        val fit = fitCircle(pts) ?: return latest
        val (cx, cy, r) = fit
        if (r < 4.0 || r > 25.0 || hypot(cx, cy) > 25.0) return latest
        val rms = sqrt(pts.sumOf { (x, y) -> (hypot(x - cx, y - cy) - r).let { it * it } } / pts.size)
        if (rms > 2.5) return latest

        val prev = latest
        latest = if (prev != null && tMs - prev.atMs < 600_000)
            Wind((prev.east + cx) / 2, (prev.north + cy) / 2, tMs)
        else Wind(cx, cy, tMs)
        // Start the next circle afresh, so each estimate rests on its own turn. (Before chat 41 only the fixes before
        // the circle were dropped: the next fix closed a "new" circle, so there was an estimate every second, each
        // halving the weight of the last, and the average over circles was no average at all.)
        fixes.clear()
        return latest
    }

    companion object {
        /** Signed change of heading from [a] to [b], −180 to 180 degrees. */
        fun angleDiff(a: Double, b: Double): Double {
            var d = (b - a) % 360.0
            if (d > 180) d -= 360
            if (d < -180) d += 360
            return d
        }

        /**
         * Least-squares circle through the points (Kåsa's method): centre x, centre y, radius.
         * Null when the points do not pin down a circle.
         */
        fun fitCircle(pts: List<Pair<Double, Double>>): Triple<Double, Double, Double>? {
            if (pts.size < 3) return null
            // Solve x² + y² + D·x + E·y + F = 0 for D, E, F.
            var sxx = 0.0; var sxy = 0.0; var syy = 0.0; var sx = 0.0; var sy = 0.0
            var sxz = 0.0; var syz = 0.0; var sz = 0.0
            val n = pts.size.toDouble()
            for ((x, y) in pts) {
                val z = x * x + y * y
                sxx += x * x; sxy += x * y; syy += y * y; sx += x; sy += y
                sxz += x * z; syz += y * z; sz += z
            }
            val m = arrayOf(
                doubleArrayOf(sxx, sxy, sx),
                doubleArrayOf(sxy, syy, sy),
                doubleArrayOf(sx, sy, n)
            )
            val rhs = doubleArrayOf(-sxz, -syz, -sz)
            val sol = solve3(m, rhs) ?: return null
            val cx = -sol[0] / 2
            val cy = -sol[1] / 2
            val r2 = cx * cx + cy * cy - sol[2]
            if (r2 <= 0) return null
            return Triple(cx, cy, sqrt(r2))
        }

        private fun det3(m: Array<DoubleArray>) =
            m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) -
                m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) +
                m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])

        private fun solve3(m: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
            val d = det3(m)
            if (abs(d) < 1e-9) return null
            return DoubleArray(3) { col ->
                val mc = Array(3) { r -> DoubleArray(3) { c -> if (c == col) b[r] else m[r][c] } }
                det3(mc) / d
            }
        }

        /** Initial bearing from one point to another, degrees from north. */
        fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val p1 = toRadians(lat1)
            val p2 = toRadians(lat2)
            val dl = toRadians(lon2 - lon1)
            val y = sin(dl) * cos(p2)
            val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
            return (toDegrees(atan2(y, x)) + 360) % 360
        }
    }
}
