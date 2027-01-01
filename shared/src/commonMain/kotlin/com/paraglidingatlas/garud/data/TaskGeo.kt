package com.paraglidingatlas.garud.data

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.atan

// Wave 4, I4-task: task geometry (optimised route), progress through a task, and final glide. Pure code.

/** A cylinder to touch: centre, radius in metres, and whether only its edge counts (an exit start). */
class Cyl(val lat: Double, val lon: Double, val r: Double, val edgeOnly: Boolean = false)

object TaskGeo {
    private const val R_EARTH = 6_371_000.0

    fun dist(a: DoubleArray, b: DoubleArray, earth: Earth = Earth.WGS84) = dist(a[0], a[1], b, earth)
    fun dist(lat: Double, lon: Double, b: DoubleArray, earth: Earth = Earth.WGS84) =
        if (earth == Earth.WGS84) wgs84(lat, lon, b[0], b[1]) else Stats.haversine(lat, lon, b[0], b[1])

    private const val WGS_A = 6_378_137.0
    private const val WGS_F = 1 / 298.257223563
    private const val WGS_B = WGS_A * (1 - WGS_F)

    /**
     * Distance on the WGS84 ellipsoid, m (Vincenty's inverse formula, good to a millimetre). Falls back to the
     * sphere for the rare nearly opposite points where the formula does not settle: no task has such a leg.
     */
    fun wgs84(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        if (lat1 == lat2 && lon1 == lon2) return 0.0
        val l = toRadians(lon2 - lon1)
        val u1 = atan((1 - WGS_F) * tan(toRadians(lat1))); val u2 = atan((1 - WGS_F) * tan(toRadians(lat2)))
        val su1 = sin(u1); val cu1 = cos(u1); val su2 = sin(u2); val cu2 = cos(u2)
        var lam = l
        var sinSig = 0.0; var cosSig = 0.0; var sig = 0.0; var cos2Al = 0.0; var cos2Sm = 0.0
        var settled = false
        for (k in 0 until 100) {
            val sl = sin(lam); val cl = cos(lam)
            sinSig = sqrt((cu2 * sl) * (cu2 * sl) + (cu1 * su2 - su1 * cu2 * cl) * (cu1 * su2 - su1 * cu2 * cl))
            if (sinSig == 0.0) return 0.0
            cosSig = su1 * su2 + cu1 * cu2 * cl
            sig = atan2(sinSig, cosSig)
            val sinAl = cu1 * cu2 * sl / sinSig
            cos2Al = 1 - sinAl * sinAl
            cos2Sm = if (cos2Al == 0.0) 0.0 else cosSig - 2 * su1 * su2 / cos2Al
            val c = WGS_F / 16 * cos2Al * (4 + WGS_F * (4 - 3 * cos2Al))
            val next = l + (1 - c) * WGS_F * sinAl * (sig + c * sinSig * (cos2Sm + c * cosSig * (-1 + 2 * cos2Sm * cos2Sm)))
            val step = abs(next - lam)
            lam = next
            if (step < 1e-12) { settled = true; break }
        }
        if (!settled) return Stats.haversine(lat1, lon1, lat2, lon2)
        val uSq = cos2Al * (WGS_A * WGS_A - WGS_B * WGS_B) / (WGS_B * WGS_B)
        val a = 1 + uSq / 16384 * (4096 + uSq * (-768 + uSq * (320 - 175 * uSq)))
        val b = uSq / 1024 * (256 + uSq * (-128 + uSq * (74 - 47 * uSq)))
        val dSig = b * sinSig * (cos2Sm + b / 4 * (cosSig * (-1 + 2 * cos2Sm * cos2Sm) -
            b / 6 * cos2Sm * (-3 + 4 * sinSig * sinSig) * (-3 + 4 * cos2Sm * cos2Sm)))
        return WGS_B * a * (sig - dSig)
    }

    /** The point on the edge of a cylinder: [r] metres from its centre along [bearingDeg], measured on [earth]. */
    fun edge(lat: Double, lon: Double, bearingDeg: Double, r: Double, earth: Earth = Earth.WGS84): DoubleArray {
        var q = dest(lat, lon, bearingDeg, r)
        if (earth == Earth.SPHERE || r <= 0.0) return q
        var s = r
        repeat(3) {
            val d = wgs84(lat, lon, q[0], q[1])
            if (d <= 0.0) return q
            s *= r / d
            q = dest(lat, lon, bearingDeg, s)
        }
        return q
    }
    fun bearing(a: DoubleArray, b: DoubleArray) = WindEstimator.bearing(a[0], a[1], b[0], b[1])

    /** The point [distM] from ([lat], [lon]) along [bearingDeg] on the sphere. */
    fun dest(lat: Double, lon: Double, bearingDeg: Double, distM: Double): DoubleArray {
        val d = distM / R_EARTH
        val b = toRadians(bearingDeg)
        val la1 = toRadians(lat); val lo1 = toRadians(lon)
        val la2 = asin(sin(la1) * cos(d) + cos(la1) * sin(d) * cos(b))
        val lo2 = lo1 + atan2(sin(b) * sin(d) * cos(la1), cos(d) - sin(la1) * sin(la2))
        return doubleArrayOf(toDegrees(la2), ((toDegrees(lo2) + 540) % 360) - 180)
    }

    /** The point a fraction [f] of the way from [a] to [b] along the great circle. */
    fun along(a: DoubleArray, b: DoubleArray, f: Double): DoubleArray {
        val la1 = toRadians(a[0]); val lo1 = toRadians(a[1])
        val la2 = toRadians(b[0]); val lo2 = toRadians(b[1])
        val x1 = cos(la1) * cos(lo1); val y1 = cos(la1) * sin(lo1); val z1 = sin(la1)
        val x2 = cos(la2) * cos(lo2); val y2 = cos(la2) * sin(lo2); val z2 = sin(la2)
        val dot = (x1 * x2 + y1 * y2 + z1 * z2).coerceIn(-1.0, 1.0)
        val w = acos(dot)
        if (w < 1e-12) return doubleArrayOf(a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f)
        val s1 = sin((1 - f) * w) / sin(w); val s2 = sin(f * w) / sin(w)
        val x = s1 * x1 + s2 * x2; val y = s1 * y1 + s2 * y2; val z = s1 * z1 + s2 * z2
        return doubleArrayOf(toDegrees(atan2(z, sqrt(x * x + y * y))), toDegrees(atan2(y, x)))
    }

    /** Fraction along a→b of the point closest to [c] (distance along a short arc to a point has one minimum). */
    fun closestFraction(a: DoubleArray, b: DoubleArray, c: DoubleArray, earth: Earth = Earth.WGS84): Double {
        var lo = 0.0; var hi = 1.0
        repeat(60) {
            val m1 = lo + (hi - lo) / 3; val m2 = hi - (hi - lo) / 3
            if (dist(along(a, b, m1), c, earth) < dist(along(a, b, m2), c, earth)) hi = m2 else lo = m1
        }
        return (lo + hi) / 2
    }

    /** Fraction in [lo, hi] where the distance to [c] crosses [r], given one end inside and the other outside. */
    fun crossing(a: DoubleArray, b: DoubleArray, c: DoubleArray, r: Double, lo0: Double, hi0: Double, earth: Earth = Earth.WGS84): Double {
        var lo = lo0; var hi = hi0
        val loInside = dist(along(a, b, lo), c, earth) <= r
        repeat(50) {
            val m = (lo + hi) / 2
            if ((dist(along(a, b, m), c, earth) <= r) == loInside) lo = m else hi = m
        }
        return (lo + hi) / 2
    }

    /** Cylinders to touch for points [from] to the goal of [task]. A take-off is a point, a goal line its centre. */
    fun cylinders(task: FlightTask, from: Int = 0, startTaken: Boolean = false): List<Cyl> =
        task.points.withIndex().drop(from).map { (i, p) ->
            val point = p.kind == TpKind.TAKEOFF || (i == task.goalIndex && task.goal == GoalKind.LINE)
            Cyl(p.place.lat, p.place.lon, if (point) 0.0 else p.radiusM,
                edgeOnly = p.kind == TpKind.SSS && task.startDir == StartDir.EXIT && !startTaken)
        }

    /** The shortest path from [start] (or from the first cylinder when null) touching each cylinder in order. */
    class Route(val points: List<DoubleArray>, val distM: Double)

    fun optimise(cyls: List<Cyl>, start: DoubleArray? = null, earth: Earth = Earth.WGS84): Route {
        if (cyls.isEmpty()) return Route(listOfNotNull(start), 0.0)
        val touch = cyls.map { doubleArrayOf(it.lat, it.lon) }.toMutableList()
        // Each touch point in turn moves to its best place between its neighbours, until nothing moves 5 cm.
        for (sweep in 0 until 200) {
            var moved = 0.0
            for (i in cyls.indices) {
                val prev = if (i == 0) start else touch[i - 1]
                val next = touch.getOrNull(i + 1)
                val p = place(cyls[i], prev, next, earth) ?: continue
                moved = maxOf(moved, dist(p, touch[i], earth))
                touch[i] = p
            }
            if (moved < 0.05) break
        }
        return finish(touch, start, earth)
    }

    private fun finish(touch: List<DoubleArray>, start: DoubleArray?, earth: Earth): Route {
        val all = listOfNotNull(start) + touch
        var d = 0.0
        for (i in 1 until all.size) d += dist(all[i - 1], all[i], earth)
        return Route(all, d)
    }

    /** Where on (or in) [c] the path between [prev] and [next] should touch it. */
    private fun place(c: Cyl, prev: DoubleArray?, next: DoubleArray?, earth: Earth): DoubleArray? {
        val centre = doubleArrayOf(c.lat, c.lon)
        if (c.r <= 0.0) return centre
        if (prev == null && next == null) return centre
        if (prev == null || next == null) {
            val other = prev ?: next!!
            val d = dist(other, centre, earth)
            if (d <= c.r && !c.edgeOnly) return other
            if (d < 1e-6) return edge(c.lat, c.lon, 0.0, c.r, earth)
            return edge(c.lat, c.lon, bearing(centre, other), c.r, earth)
        }
        if (!c.edgeOnly) {
            val f = closestFraction(prev, next, centre, earth)
            val m = along(prev, next, f)
            if (dist(m, centre, earth) <= c.r) return m
        } else if ((dist(prev, centre, earth) <= c.r) != (dist(next, centre, earth) <= c.r)) {
            return along(prev, next, crossing(prev, next, centre, c.r, 0.0, 1.0, earth))
        }
        // Around the edge: a coarse look, then golden-section search near the best.
        fun cost(th: Double): Double { val q = edge(c.lat, c.lon, th, c.r, earth); return dist(prev, q, earth) + dist(q, next, earth) }
        var best = 0.0; var bestCost = Double.MAX_VALUE
        var th = 0.0
        while (th < 360.0) { val k = cost(th); if (k < bestCost) { bestCost = k; best = th }; th += 5.0 }
        var lo = best - 5.0; var hi = best + 5.0
        val g = (sqrt(5.0) - 1) / 2
        var x1 = hi - g * (hi - lo); var x2 = lo + g * (hi - lo)
        var f1 = cost(x1); var f2 = cost(x2)
        repeat(60) {
            if (f1 < f2) { hi = x2; x2 = x1; f2 = f1; x1 = hi - g * (hi - lo); f1 = cost(x1) }
            else { lo = x1; x1 = x2; f1 = f2; x2 = lo + g * (hi - lo); f2 = cost(x2) }
        }
        return edge(c.lat, c.lon, (lo + hi) / 2, c.r, earth)
    }

    /** Optimised distance of the whole task. */
    fun optimised(task: FlightTask): Route = optimise(cylinders(task), null, task.earth)

    /** Distance through the turnpoint centres. */
    fun centreDistance(task: FlightTask): Double {
        var d = 0.0
        for (i in 1 until task.points.size) {
            val a = task.points[i - 1].place; val b = task.points[i].place
            d += dist(a.lat, a.lon, doubleArrayOf(b.lat, b.lon), task.earth)
        }
        return d
    }

    /** East and north metres of ([lat], [lon]) from ([lat0], [lon0]): flat, for the few hundred metres of a goal line. */
    fun local(lat0: Double, lon0: Double, lat: Double, lon: Double): DoubleArray =
        doubleArrayOf(toRadians(lon - lon0) * R_EARTH * cos(toRadians(lat0)), toRadians(lat - lat0) * R_EARTH)

    /** The two ends of a goal line: through the goal, square to the last leg, 2 × radius long. */
    fun goalLine(task: FlightTask): Pair<DoubleArray, DoubleArray>? {
        if (task.goal != GoalKind.LINE || task.points.size < 2) return null
        val g = task.points.last(); val p = task.points[task.points.size - 2].place
        val b = WindEstimator.bearing(p.lat, p.lon, g.place.lat, g.place.lon)
        return dest(g.place.lat, g.place.lon, b - 90, g.radiusM) to dest(g.place.lat, g.place.lon, b + 90, g.radiusM)
    }
}

/** Figures a racing pilot reads off a task. Pure code. */
object RaceMaths {
    /** Length of the speed section over the shortest route, m: from the start (or the first point flown to) to the end of speed. */
    fun speedSectionM(task: FlightTask): Double? {
        if (task.points.size < 2) return null
        val from = task.sssIndex ?: task.firstNavIndex
        val to = task.essIndex
        if (to <= from) return null
        val r = TaskGeo.optimised(task).points
        if (r.size != task.points.size) return null
        var d = 0.0
        for (i in from + 1..to) d += TaskGeo.dist(r[i - 1], r[i], task.earth)
        return d
    }
}

/** Where a task stands now. */
data class TaskStatus(
    val task: FlightTask,
    /** Index of the next point to reach; null once in goal. */
    val next: Int?,
    /** Metres to the edge of the next cylinder (out to the edge for an exit start from inside). */
    val toEdgeM: Double?,
    /** Bearing to where the optimised route touches the next cylinder. */
    val bearingDeg: Double?,
    /** Metres left along the optimised route from here. */
    val leftM: Double,
    /** The optimised route from here, starting at the glider. */
    val route: List<DoubleArray>,
    /** Time each point was reached (epoch ms), null if not yet. */
    val tagged: List<Long?>,
    val startMs: Long?,
    val essMs: Long?,
    val goalMs: Long?,
    /** Before the first start gate: ms until it opens; 0 once open; null when there are no gates. */
    val gateInMs: Long?,
    val insideStart: Boolean
) {
    val madeGoal: Boolean get() = goalMs != null
    /** Speed section time, ms, once the end of speed is reached. */
    val speedSectionMs: Long? get() = if (startMs != null && essMs != null) essMs - startMs else null
}

sealed interface TaskEvent {
    val t: Long
    data class Tagged(override val t: Long, val index: Int, val kind: TpKind) : TaskEvent
    data class StartOpen(override val t: Long) : TaskEvent
    /** An exit start opened while the glider is inside the start cylinder. */
    data class InStartCylinder(override val t: Long) : TaskEvent
}

/**
 * Follows a flight through a task, one fix at a time. A point is reached when a fix is inside its cylinder or
 * the straight line from the last fix passes through it, so a gap in the fixes neither skips nor invents a
 * turnpoint. Points are taken strictly in order. The start counts only after the first gate: an exit start
 * when the glider leaves the start cylinder, an enter start when it comes in; a later start replaces it until
 * the next turnpoint is reached. A goal line counts when crossed forwards within its length.
 */
class TaskProgress(val task: FlightTask) {
    private val n = task.points.size
    private val earth = task.earth
    private val tags = arrayOfNulls<Long>(n)
    var next: Int = 0
        private set
    var startMs: Long? = null
        private set
    private var prev: DoubleArray? = null
    private var prevT = 0L
    private var announcedOpen = false
    private val sss = task.sssIndex
    private val line = TaskGeo.goalLine(task)

    val tagged: List<Long?> get() = tags.toList()
    val essMs: Long? get() = tags.getOrNull(task.essIndex)
    val goalMs: Long? get() = tags.getOrNull(task.goalIndex)

    // Gates and deadline are fixed once, against the first fix, so they stay put across UTC midnight.
    private var times: Pair<List<Long>, Long?>? = null
    private fun times(t: Long) = times ?: TaskTime.resolve(task, t).also { times = it }
    /** The resolved start gates, epoch ms, earliest first (empty before the first fix when there are none). */
    val gatesMs: List<Long> get() = times?.first.orEmpty()
    val deadlineMs: Long? get() = times?.second
    private fun firstGate(t: Long) = times(t).first.firstOrNull()
    private fun deadline(t: Long) = times(t).second

    /** When the speed section clock starts for a start crossing at [tc]: a race from the last gate at or before it. */
    private fun clockStart(tc: Long): Long =
        if (task.startType == StartType.RACE) times(tc).first.lastOrNull { it <= tc } ?: tc else tc

    private fun centre(i: Int) = doubleArrayOf(task.points[i].place.lat, task.points[i].place.lon)
    private fun radius(i: Int) = task.points[i].radiusM
    private fun inside(i: Int, p: DoubleArray) = TaskGeo.dist(p, centre(i), earth) <= radius(i)

    fun add(t: Long, lat: Double, lon: Double): List<TaskEvent> {
        val out = ArrayList<TaskEvent>()
        if (n == 0) return out
        val here = doubleArrayOf(lat, lon)
        val gate = firstGate(t)
        val startedBefore = startMs != null
        if (prev == null) {
            if (task.points[0].kind == TpKind.TAKEOFF) { tags[0] = t; next = 1 }
        }
        if (!announcedOpen && sss != null && gate != null && t >= gate && startMs == null) {
            announcedOpen = true
            out += TaskEvent.StartOpen(t)
            if (task.startDir == StartDir.EXIT && inside(sss, here)) out += TaskEvent.InStartCylinder(t)
        }
        val dl = deadline(t)
        // The first fix is a segment of no length, so a start inside a cylinder still counts where it should.
        val p0 = prev ?: here
        if (dl == null || t <= dl) {
            // Walk the segment from the last fix, tagging points in order; each tag moves the segment's start on.
            var segFrom = 0.0
            var guard = 0
            while (next < n && guard++ < n + 2) {
                val i = next
                // A later start replaces an earlier one until the next turnpoint is reached.
                if (sss != null && startedBefore && i == sss + 1) startCrossing(p0, here, segFrom, t)?.let { (f, tc) ->
                    if (gate == null || tc >= gate) { tags[sss] = tc; startMs = clockStart(tc); out += TaskEvent.Tagged(tc, sss, TpKind.SSS) }
                    segFrom = f
                }
                val hit = when {
                    i == sss -> startCrossing(p0, here, segFrom, t)?.takeIf { gate == null || it.second >= gate }
                    i == task.goalIndex && line != null -> lineCrossing(p0, here, segFrom, t)
                    else -> touch(i, p0, here, segFrom, t)
                } ?: break
                val (f, tc) = hit
                tags[i] = tc
                if (i == sss) startMs = clockStart(tc)
                if (sss == null && startMs == null) startMs = tc
                out += TaskEvent.Tagged(tc, i, task.points[i].kind)
                next = i + 1
                segFrom = f
            }
        }
        prev = here; prevT = t
        return out
    }

    private fun timeAt(f: Double, t: Long) = (prevT + (t - prevT) * f).toLong()

    /** First touch of cylinder [i] on the segment from fraction [from]: (fraction, time). */
    private fun touch(i: Int, a: DoubleArray, b: DoubleArray, from: Double, t: Long): Pair<Double, Long>? {
        val c = centre(i); val r = radius(i)
        val start = TaskGeo.along(a, b, from)
        if (TaskGeo.dist(start, c, earth) <= r) return from to timeAt(from, t)
        val f = TaskGeo.closestFraction(start, b, c, earth)
        if (TaskGeo.dist(TaskGeo.along(start, b, f), c, earth) > r) return null
        val g = TaskGeo.crossing(start, b, c, r, 0.0, f, earth)
        val whole = from + (1 - from) * g
        return whole to timeAt(whole, t)
    }

    /** The start crossing on the segment from [from], in the task's direction: (fraction, time). */
    private fun startCrossing(a: DoubleArray, b: DoubleArray, from: Double, t: Long): Pair<Double, Long>? {
        val s = sss ?: return null
        val c = centre(s); val r = radius(s)
        val start = TaskGeo.along(a, b, from)
        val inA = TaskGeo.dist(start, c, earth) <= r
        val inB = TaskGeo.dist(b, c, earth) <= r
        val g: Double = if (task.startDir == StartDir.EXIT) {
            when {
                inA && !inB -> TaskGeo.crossing(start, b, c, r, 0.0, 1.0, earth)
                !inA && !inB -> {
                    val f = TaskGeo.closestFraction(start, b, c, earth)
                    if (TaskGeo.dist(TaskGeo.along(start, b, f), c, earth) > r) return null
                    TaskGeo.crossing(start, b, c, r, f, 1.0, earth)
                }
                else -> return null
            }
        } else {
            when {
                !inA && inB -> TaskGeo.crossing(start, b, c, r, 0.0, 1.0, earth)
                !inA && !inB -> {
                    val f = TaskGeo.closestFraction(start, b, c, earth)
                    if (TaskGeo.dist(TaskGeo.along(start, b, f), c, earth) > r) return null
                    TaskGeo.crossing(start, b, c, r, 0.0, f, earth)
                }
                else -> return null
            }
        }
        val whole = from + (1 - from) * g
        return whole to timeAt(whole, t)
    }

    /** A forward crossing of the goal line within its length. */
    private fun lineCrossing(a: DoubleArray, b: DoubleArray, from: Double, t: Long): Pair<Double, Long>? {
        val g = task.points.last()
        val p = task.points[task.points.size - 2].place
        val brg = toRadians(WindEstimator.bearing(p.lat, p.lon, g.place.lat, g.place.lon))
        val dx = sin(brg); val dy = cos(brg)
        val start = TaskGeo.along(a, b, from)
        val sa = TaskGeo.local(g.place.lat, g.place.lon, start[0], start[1])
        val sb = TaskGeo.local(g.place.lat, g.place.lon, b[0], b[1])
        val alongA = sa[0] * dx + sa[1] * dy
        val alongB = sb[0] * dx + sb[1] * dy
        if (!(alongA < 0 && alongB >= 0)) return null
        val f = -alongA / (alongB - alongA)
        val x = sa[0] + (sb[0] - sa[0]) * f; val y = sa[1] + (sb[1] - sa[1]) * f
        val across = x * dy - y * dx
        if (abs(across) > g.radiusM) return null
        val whole = from + (1 - from) * f
        return whole to timeAt(whole, t)
    }

    /** Where the task stands at the last fix ([t], [lat], [lon]). */
    fun status(t: Long, lat: Double, lon: Double): TaskStatus {
        val here = doubleArrayOf(lat, lon)
        val nx = next.takeIf { it < n }
        val gate = firstGate(t)
        val startTaken = startMs != null && sss != null
        val route = if (nx == null) TaskGeo.Route(listOf(here), 0.0)
            else TaskGeo.optimise(TaskGeo.cylinders(task, nx, startTaken), here, earth)
        val insideStart = sss != null && inside(sss, here)
        val toEdge = nx?.let { i ->
            val d = TaskGeo.dist(here, centre(i), earth)
            val isLine = i == task.goalIndex && line != null
            when {
                isLine -> d
                i == sss && task.startDir == StartDir.EXIT -> abs(radius(i) - d)
                else -> (d - radius(i)).coerceAtLeast(0.0)
            }
        }
        val brg = route.points.getOrNull(1)?.let { if (TaskGeo.dist(here, it, earth) > 1.0) TaskGeo.bearing(here, it) else null }
        return TaskStatus(
            task, nx, toEdge, brg, route.distM, route.points, tagged, startMs, essMs, goalMs,
            gateInMs = if (sss == null || gate == null) null else (gate - t).coerceAtLeast(0),
            insideStart = insideStart
        )
    }

    companion object {
        /** Runs a whole recorded track through [task] (for the debrief). */
        fun replay(task: FlightTask, samples: List<Sample>): TaskProgress {
            val p = TaskProgress(task)
            for (s in samples) p.add(s.t, s.lat, s.lon)
            return p
        }
    }
}

/** The estimate of a final glide over the rest of a route. */
data class FinalGlideResult(
    val distM: Double,
    /** Height left above the goal plus the margin, m; negative means short. Null when the wind stops progress. */
    val arrivalM: Double?,
    /** Glide over the ground needed to arrive at goal height plus the margin. Null without height to use. */
    val needed: Double?,
    /** Glide over the ground expected at the MacCready speed with this wind. */
    val expected: Double?,
    val timeS: Double?,
    val reach: Glide.Reach
)

/**
 * Final glide (Wave 4, I4-task): from here over the legs of a route to the goal. Each leg is flown at the
 * MacCready speed from the polar, with the wind along it ([Glide.groundSpeedAlong]); the sink is the polar's
 * at that speed in still air. The result is an estimate: real air sinks and lifts.
 */
object FinalGlide {
    fun compute(
        lat: Double, lon: Double, alt: Double, route: List<DoubleArray>, goalAlt: Double, marginM: Double,
        polar: Polar, mc: Double, wind: Wind?
    ): FinalGlideResult {
        var from = doubleArrayOf(lat, lon)
        var dist = 0.0; var height = 0.0; var time = 0.0
        var blocked = false
        for (p in route) {
            val d = TaskGeo.dist(from, p)
            if (d < 1.0) { from = p; continue }
            val brg = TaskGeo.bearing(from, p)
            val v = polar.speedToFly(mc, 0.0, StfMaths.headwindKmh(brg, wind))
            val gs = Glide.groundSpeedAlong(brg, v / 3.6, wind)
            dist += d
            if (gs < 0.5) blocked = true
            else { time += d / gs; height += polar.sink(v) * d / gs }
            from = p
        }
        val available = alt - goalAlt - marginM
        val needed = if (available > 1.0) dist / available else null
        if (blocked) return FinalGlideResult(dist, null, needed, null, null, Glide.Reach.NO)
        val arrival = available - height
        val expected = if (height > 0.01) dist / height else null
        val reach = when {
            needed != null && needed > Glide.BEST -> Glide.Reach.NO
            arrival >= 0 -> Glide.Reach.EASY
            arrival >= -marginM -> Glide.Reach.TIGHT
            else -> Glide.Reach.NO
        }
        return FinalGlideResult(dist, arrival, needed, expected, time, reach)
    }
}
