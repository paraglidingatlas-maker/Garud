package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Earth
import com.paraglidingatlas.garud.data.FinalGlide
import com.paraglidingatlas.garud.data.FlightTask
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.GoalKind
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Polar
import com.paraglidingatlas.garud.data.Polyline
import com.paraglidingatlas.garud.data.StartDir
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.TaskEvent
import com.paraglidingatlas.garud.data.TaskGeo
import com.paraglidingatlas.garud.data.TaskImport
import com.paraglidingatlas.garud.data.TaskJson
import com.paraglidingatlas.garud.data.TaskProgress
import com.paraglidingatlas.garud.data.TaskTime
import com.paraglidingatlas.garud.data.TpKind
import com.paraglidingatlas.garud.data.Turnpoint
import com.paraglidingatlas.garud.data.Wind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import java.util.zip.Deflater

/** Wave 4, I4-task: optimised route, progress through a task, final glide and the import formats. */
class TaskTest {

    private fun tp(name: String, lat: Double, lon: Double, r: Double, kind: TpKind = TpKind.TURN, alt: Double = 0.0) =
        Turnpoint(Place(name, lat, lon, alt), r, kind)

    private fun hav(a: Double, b: Double, c: Double, d: Double) = Stats.haversine(a, b, c, d)

    /** 24 Dec 2026 at [h]:[m] UTC. */
    private fun utc(h: Int, m: Int, s: Int = 0): Long = TaskTime.onDay(String.format("%02d:%02d:%02d", h, m, s), 1_798_070_400_000L)!!

    // ---------- optimised route ----------

    @Test fun straightLineThroughThreeCylinders() {
        // Along the equator: take-off, a 1 km cylinder on the line, a 400 m goal cylinder.
        val t = FlightTask("Line", listOf(tp("A", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("B", 0.0, 0.1, 1000.0), tp("C", 0.0, 0.2, 400.0, TpKind.GOAL)), earth = Earth.SPHERE)
        val d = TaskGeo.optimised(t).distM
        assertEquals(hav(0.0, 0.0, 0.0, 0.2) - 400.0, d, 1.0)
        assertEquals(hav(0.0, 0.0, 0.0, 0.2), TaskGeo.centreDistance(t), 0.01)
    }

    @Test fun dogLegTouchesTheNearSideOfTheCorner() {
        // Symmetric about the corner's meridian, so the best touch point is due south of the corner.
        val r = 2000.0
        val t = FlightTask("Dog-leg", listOf(tp("A", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("B", 0.09, 0.09, r), tp("C", 0.0, 0.18, 200.0, TpKind.GOAL)),
            goal = GoalKind.LINE, earth = Earth.SPHERE)
        val p = TaskGeo.dest(0.09, 0.09, 180.0, r)
        val expected = hav(0.0, 0.0, p[0], p[1]) + hav(p[0], p[1], 0.0, 0.18)
        assertEquals(expected, TaskGeo.optimised(t).distM, 1.0)
        assertTrue(TaskGeo.optimised(t).distM < TaskGeo.centreDistance(t))
    }

    @Test fun nestedCylindersExitStartGoesOutAndBack() {
        // A 5 km exit start round take-off with the first turnpoint inside it: out to the edge, back to the
        // turnpoint's far side, then on to goal. Hand-computed along the equator, where distances add exactly.
        val dB = hav(0.0, 0.0, 0.0, 0.02)
        val dC = hav(0.0, 0.0, 0.0, 0.1)
        val t = FlightTask("Nested", listOf(
            tp("TO", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("SSS", 0.0, 0.0, 5000.0, TpKind.SSS),
            tp("B", 0.0, 0.02, 400.0), tp("Goal", 0.0, 0.1, 0.0, TpKind.GOAL)), startDir = StartDir.EXIT, earth = Earth.SPHERE)
        val expected = 5000.0 + (5000.0 - dB - 400.0) + (dC - dB - 400.0)
        assertEquals(expected, TaskGeo.optimised(t).distM, 2.0)
    }

    @Test fun realisticTaskMatchesAnIndependentSearchWithinPointThreePercent() {
        // No published competition task with its optimised distance could be checked from here, so the
        // reference is worked out independently: each cylinder edge cut into 720 points and the shortest path
        // through them found by dynamic programming. Kerio Valley-like task, legs of 15 to 35 km.
        val t = FlightTask("Kerio", listOf(
            tp("Iten", 0.6705, 35.516, 400.0, TpKind.TAKEOFF), tp("Start", 0.6705, 35.516, 5000.0, TpKind.SSS),
            tp("Kapsowar", 0.98, 35.56, 1000.0), tp("Chebiemit", 1.05, 35.42, 2000.0),
            tp("Kabarnet", 0.49, 35.74, 3000.0), tp("Goal", 0.62, 35.60, 400.0, TpKind.GOAL)), startDir = StartDir.EXIT)
        val got = TaskGeo.optimised(t).distM
        val layers = t.points.drop(1).map { p -> (0 until 720).map { k -> TaskGeo.dest(p.place.lat, p.place.lon, k * 0.5, p.radiusM) } }
        val start = doubleArrayOf(0.6705, 35.516)
        var best = layers[0].map { TaskGeo.dist(start, it) }
        for (l in 1 until layers.size) {
            best = layers[l].map { q -> layers[l - 1].indices.minOf { j -> best[j] + TaskGeo.dist(layers[l - 1][j], q) } }
        }
        val reference = best.min()
        assertEquals(reference, got, reference * 0.003)
        assertTrue(got <= reference + 1.0) // the search can only be longer, never shorter
    }

    // ---------- progress ----------

    private fun track(vararg pts: DoubleArray, t0: Long, stepMs: Long = 10_000): List<Triple<Long, Double, Double>> =
        pts.mapIndexed { i, p -> Triple(t0 + i * stepMs, p[0], p[1]) }

    private fun run(p: TaskProgress, fixes: List<Triple<Long, Double, Double>>): List<TaskEvent> =
        fixes.flatMap { (t, la, lo) -> p.add(t, la, lo) }

    /** Fixes every [stepDeg] of longitude along latitude [lat] from [lon0] to [lon1]. */
    private fun east(lat: Double, lon0: Double, lon1: Double, stepDeg: Double = 0.002): List<DoubleArray> {
        val out = ArrayList<DoubleArray>()
        var x = lon0
        while (x <= lon1 + 1e-9) { out += doubleArrayOf(lat, x); x += stepDeg }
        return out
    }

    private val simple = FlightTask("Simple", listOf(
        tp("TO", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("B", 0.0, 0.05, 400.0), tp("C", 0.0, 0.1, 400.0), tp("G", 0.0, 0.15, 400.0, TpKind.GOAL)))

    @Test fun tagsInOrderAndMakesGoal() {
        val p = TaskProgress(simple)
        val ev = run(p, track(*east(0.0, 0.0, 0.16).toTypedArray(), t0 = utc(12, 0)))
        val tagged = ev.filterIsInstance<TaskEvent.Tagged>().map { it.index }
        assertEquals(listOf(1, 2, 3), tagged)
        assertNotNull(p.goalMs)
        val st = p.status(utc(13, 0), 0.0, 0.16)
        assertTrue(st.madeGoal)
        assertNull(st.next)
    }

    @Test fun missedTurnpointIsNotSkipped() {
        // Flies 2 km north of B, then through C and goal: nothing after B counts.
        val p = TaskProgress(simple)
        run(p, track(*east(0.018, 0.0, 0.16).toTypedArray(), t0 = utc(12, 0)))
        assertEquals(1, p.next)
        assertNull(p.goalMs)
        val st = p.status(utc(13, 0), 0.018, 0.16)
        assertEquals(1, st.next)
        assertTrue(st.leftM > 0)
    }

    @Test fun gapInFixesCountsOnlyIfTheLineCrossesTheCylinder() {
        // One fix before B and the next well past it, on a line through B: counts.
        val p = TaskProgress(simple)
        run(p, track(doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.03), doubleArrayOf(0.0, 0.07), t0 = utc(12, 0)))
        assertEquals(2, p.next)
        // The same jump passing 1 km beside B: does not.
        val q = TaskProgress(simple)
        run(q, track(doubleArrayOf(0.0, 0.0), doubleArrayOf(0.009, 0.03), doubleArrayOf(0.009, 0.07), t0 = utc(12, 0)))
        assertEquals(1, q.next)
    }

    private val exitStart = FlightTask("Exit", listOf(
        tp("TO", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("SSS", 0.0, 0.0, 3000.0, TpKind.SSS),
        tp("B", 0.0, 0.1, 400.0), tp("G", 0.0, 0.15, 400.0, TpKind.GOAL)), startDir = StartDir.EXIT, startGatesUtc = listOf("12:00"))

    @Test fun earlyStartBeforeTheGateDoesNotCount() {
        val p = TaskProgress(exitStart)
        // Out at 11:50 (before the gate)...
        val early = run(p, track(doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.01), doubleArrayOf(0.0, 0.035), t0 = utc(11, 49)))
        assertTrue(early.none { it is TaskEvent.Tagged && it.kind == TpKind.SSS })
        assertNull(p.startMs)
        // ...back in, the gate opens while inside, then out again at about 12:05: that start counts.
        val ev = run(p, track(doubleArrayOf(0.0, 0.01), doubleArrayOf(0.0, 0.015), doubleArrayOf(0.0, 0.04), t0 = utc(11, 58), stepMs = 180_000))
        assertTrue(ev.any { it is TaskEvent.StartOpen })
        assertTrue(ev.any { it is TaskEvent.InStartCylinder })
        val start = p.startMs
        assertNotNull(start)
        assertTrue(start!! >= utc(12, 0))
        assertEquals(2, p.next)
    }

    @Test fun laterExitReplacesTheStartUntilTheNextTurnpoint() {
        val p = TaskProgress(exitStart)
        run(p, track(doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.04), t0 = utc(12, 1)))
        val first = p.tagged[1]!!
        run(p, track(doubleArrayOf(0.0, 0.01), doubleArrayOf(0.0, 0.04), t0 = utc(12, 20)))
        assertTrue(p.tagged[1]!! > first)
        // A race with one gate: the clock still runs from that gate.
        assertEquals(utc(12, 0), p.startMs)
    }

    @Test fun enterStartCountsOnlyComingIn() {
        val t = FlightTask("Enter", listOf(
            tp("TO", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("SSS", 0.0, 0.05, 2000.0, TpKind.SSS),
            tp("G", 0.0, 0.15, 400.0, TpKind.GOAL)), startDir = StartDir.ENTER, startGatesUtc = listOf("12:00"))
        val p = TaskProgress(t)
        run(p, track(*east(0.0, 0.0, 0.1).toTypedArray(), t0 = utc(12, 0)))
        assertNotNull(p.startMs)
        assertEquals(2, p.next)
        // Taking off inside an enter start does not start the task.
        val q = TaskProgress(t.copy(points = listOf(tp("TO", 0.0, 0.05, 400.0, TpKind.TAKEOFF)) + t.points.drop(1)))
        run(q, track(*east(0.0, 0.05, 0.1).toTypedArray(), t0 = utc(12, 0)))
        assertNull(q.startMs)
    }

    @Test fun goalLineCountsWhenCrossedWithinItsLength() {
        val t = FlightTask("Line goal", listOf(
            tp("TO", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("B", 0.0, 0.05, 400.0), tp("G", 0.0, 0.1, 500.0, TpKind.GOAL)),
            goal = GoalKind.LINE)
        val p = TaskProgress(t)
        run(p, track(*east(0.0, 0.0, 0.11).toTypedArray(), t0 = utc(12, 0)))
        assertNotNull(p.goalMs)
        // Past the line's end (1 km north, the line is 500 m each side): no goal.
        val q = TaskProgress(t)
        run(q, track(*(east(0.0, 0.0, 0.07) + east(0.009, 0.072, 0.11)).toTypedArray(), t0 = utc(12, 0)))
        assertEquals(2, q.next)
        assertNull(q.goalMs)
    }

    @Test fun statusShowsTheGateCountdownAndDistanceToEdge() {
        val p = TaskProgress(exitStart)
        p.add(utc(11, 47, 30), 0.0, 0.0)
        val st = p.status(utc(11, 47, 30), 0.0, 0.0)
        assertEquals(12 * 60_000L + 30_000L, st.gateInMs)
        assertEquals(1, st.next)
        assertEquals(3000.0, st.toEdgeM!!, 1.0)
        assertTrue(st.insideStart)
    }

    // ---------- final glide ----------

    private val polar = Polar.GENERIC

    @Test fun stillAirEqualsThePolarGlide() {
        val r = FinalGlide.compute(0.0, 0.0, 2000.0, listOf(doubleArrayOf(0.0, 0.1)), 500.0, 0.0, polar, 0.0, null)
        assertEquals(polar.bestGlide.second, r.expected!!, 0.01)
        assertEquals(1500.0 - r.distM / polar.bestGlide.second, r.arrivalM!!, 0.5)
    }

    @Test fun headAndTailWind() {
        val still = FinalGlide.compute(0.0, 0.0, 2000.0, listOf(doubleArrayOf(0.0, 0.1)), 0.0, 0.0, polar, 0.0, null)
        // Flying east: a wind blowing east is a tailwind, west a headwind.
        val tail = FinalGlide.compute(0.0, 0.0, 2000.0, listOf(doubleArrayOf(0.0, 0.1)), 0.0, 0.0, polar, 0.0, Wind(4.0, 0.0, 0))
        val head = FinalGlide.compute(0.0, 0.0, 2000.0, listOf(doubleArrayOf(0.0, 0.1)), 0.0, 0.0, polar, 0.0, Wind(-4.0, 0.0, 0))
        assertTrue(tail.expected!! > still.expected!!)
        assertTrue(head.expected!! < still.expected!!)
        // The headwind leg by hand: speed to fly into 14.4 km/h, ground speed = airspeed − 4 m/s.
        val v = polar.speedToFly(0.0, 0.0, 14.4)
        assertEquals((v / 3.6 - 4.0) / polar.sink(v), head.expected!!, 0.02)
    }

    @Test fun twoLegsWithDifferentWindAngles() {
        val wind = Wind(0.0, 3.0, 0) // blowing north: a crosswind going east, a tailwind going north
        val a = doubleArrayOf(0.0, 0.1); val b = doubleArrayOf(0.1, 0.1)
        val r = FinalGlide.compute(0.0, 0.0, 3000.0, listOf(a, b), 0.0, 0.0, polar, 0.0, wind)
        fun legHeight(from: DoubleArray, to: DoubleArray): Double {
            val brg = TaskGeo.bearing(from, to)
            val head = com.paraglidingatlas.garud.data.StfMaths.headwindKmh(brg, wind)
            val v = polar.speedToFly(0.0, 0.0, head)
            val gs = Glide.groundSpeedAlong(brg, v / 3.6, wind)
            return polar.sink(v) * TaskGeo.dist(from, to) / gs
        }
        val h = legHeight(doubleArrayOf(0.0, 0.0), a) + legHeight(a, b)
        assertEquals(3000.0 - h, r.arrivalM!!, 1.0)
        // The crosswind leg costs more height than the tailwind leg of the same length.
        assertTrue(legHeight(doubleArrayOf(0.0, 0.0), a) > legHeight(a, b))
    }

    @Test fun marginIsTakenOff() {
        val none = FinalGlide.compute(0.0, 0.0, 2000.0, listOf(doubleArrayOf(0.0, 0.1)), 500.0, 0.0, polar, 1.0, null)
        val m = FinalGlide.compute(0.0, 0.0, 2000.0, listOf(doubleArrayOf(0.0, 0.1)), 500.0, 200.0, polar, 1.0, null)
        assertEquals(200.0, none.arrivalM!! - m.arrivalM!!, 0.01)
        assertTrue(m.needed!! > none.needed!!)
        // Far out of reach: needs more than any paraglider's glide.
        val far = FinalGlide.compute(0.0, 0.0, 600.0, listOf(doubleArrayOf(0.0, 0.5)), 500.0, 0.0, polar, 0.0, null)
        assertEquals(Glide.Reach.NO, far.reach)
    }

    // ---------- import ----------

    @Test fun polylineMatchesGooglesExample() {
        // Google's documented example: 38.5, -120.2 encodes to "_p~iF~ps|U" (first point, no deltas).
        assertEquals("_p~iF~ps|U", Polyline.encode(listOf(3_850_000L, -12_020_000L)))
        assertEquals(listOf(3_850_000L, -12_020_000L), Polyline.decode("_p~iF~ps|U"))
    }

    private val v1 = """
        {"taskType":"CLASSIC","version":1,"earthModel":"WGS84",
         "turnpoints":[
          {"type":"TAKEOFF","radius":400,"waypoint":{"name":"Iten","lat":0.6705,"lon":35.516,"altSmoothed":2380}},
          {"type":"SSS","radius":3000,"waypoint":{"name":"Start","lat":0.6705,"lon":35.516,"altSmoothed":2380}},
          {"radius":1000,"waypoint":{"name":"Kapsowar","lat":0.9800,"lon":35.5600,"altSmoothed":2200}},
          {"type":"ESS","radius":1000,"waypoint":{"name":"Chesoi","lat":1.1900,"lon":35.5300,"altSmoothed":2000}},
          {"radius":400,"waypoint":{"name":"Goal field","lat":1.2000,"lon":35.5200,"altSmoothed":1950}}],
         "sss":{"type":"RACE","direction":"ENTER","timeGates":["10:00:00Z","10:15:00Z"]},
         "goal":{"type":"LINE","deadline":"15:00:00Z"}}
    """.trimIndent()

    @Test fun readsAnXctrackV1File() {
        val t = TaskImport.parse(v1, "Kerio day 1")!!
        assertEquals("Kerio day 1", t.name)
        assertEquals(5, t.points.size)
        assertEquals(listOf(TpKind.TAKEOFF, TpKind.SSS, TpKind.TURN, TpKind.ESS, TpKind.GOAL), t.points.map { it.kind })
        assertEquals(3000.0, t.points[1].radiusM, 0.0)
        assertEquals(2380.0, t.points[0].place.alt, 0.0)
        // The obsolete direction says ENTER, but take-off is inside the start cylinder: an exit start.
        assertEquals(StartDir.EXIT, t.startDir)
        assertEquals(listOf("10:00", "10:15"), t.startGatesUtc)
        assertEquals(GoalKind.LINE, t.goal)
        assertEquals("15:00", t.deadlineUtc)
        assertEquals(3, t.essIndex)
        // And back through Garud's own JSON unchanged.
        assertEquals(t, TaskJson.decode(TaskJson.encode(t)))
    }

    private fun qr(): String {
        fun z(la: Double, lo: Double, alt: Double, r: Double) = Polyline.point(la, lo, alt, r)
        return "XCTSK:" + """{"taskType":"CLASSIC","version":2,"t":[
            {"z":"${z(0.6705, 35.516, 2380.0, 400.0)}","n":"Iten"},
            {"z":"${z(0.6705, 35.516, 2380.0, 5000.0)}","n":"Start","t":2},
            {"z":"${z(0.98, 35.56, 2200.0, 1000.0)}","n":"Kapsowar"},
            {"z":"${z(-0.5123, 35.4011, 1950.0, 400.0)}","n":"Goal","t":3}],
            "s":{"g":["11:30:00Z"],"d":1,"t":1},"g":{"t":2},"e":0}"""
    }

    @Test fun readsAnXctrackV2QrCode() {
        val t = TaskImport.parse(qr())!!
        assertEquals(4, t.points.size)
        assertEquals(TpKind.TAKEOFF, t.points[0].kind)
        assertEquals(TpKind.SSS, t.points[1].kind)
        assertEquals(TpKind.GOAL, t.points[3].kind)
        assertEquals(-0.5123, t.points[3].place.lat, 1e-5)
        assertEquals(35.4011, t.points[3].place.lon, 1e-5)
        assertEquals(1950.0, t.points[3].place.alt, 0.0)
        assertEquals(5000.0, t.points[1].radiusM, 0.0)
        assertEquals(listOf("11:30"), t.startGatesUtc)
        assertEquals(StartDir.EXIT, t.startDir)
        assertEquals(GoalKind.CYLINDER, t.goal)
        // The compressed form reads the same.
        val json = qr().removePrefix("XCTSK:").toByteArray()
        val d = Deflater(); d.setInput(json); d.finish()
        val buf = ByteArray(4096); val n = d.deflate(buf); d.end()
        val z = TaskImport.parse("XCTSKZ:" + Base64.getEncoder().encodeToString(buf.copyOf(n)))!!
        assertEquals(t, z)
        assertNull(TaskImport.parse("hello"))
    }

    @Test fun readsASeeYouCupFile() {
        val cup = """
            name,code,country,lat,lon,elev,style,rwdir,rwlen,freq,desc
            "Iten, launch",ITEN,KE,0040.230N,03530.960E,2380.0m,1,,,,"Main ""west"" launch"
            "Kapsowar",KAPS,KE,0058.800N,03533.600E,7218ft,1,,,,
            Bad line without numbers
            "Lake",LAKE,KE,0030.000S,03600.000W,1000m,3,,,,
            -----Related Tasks-----
            "Task","Iten, launch","Kapsowar"
        """.trimIndent()
        val p = TaskImport.parseCup(cup)
        assertEquals(3, p.size)
        assertEquals("Iten, launch", p[0].name)
        assertEquals(0.6705, p[0].lat, 1e-6)
        assertEquals(35.516, p[0].lon, 1e-6)
        assertEquals(2380.0, p[0].alt, 0.01)
        assertEquals(7218 * 0.3048, p[1].alt, 0.01)
        assertEquals(-0.5, p[2].lat, 1e-9)
        assertEquals(-36.0, p[2].lon, 1e-9)
    }

    @Test fun timesReadAndClean() {
        assertEquals("09:05", TaskTime.clean("9:05"))
        assertEquals("12:00", TaskTime.clean("12:00:00Z"))
        assertNull(TaskTime.clean("25:00"))
        assertFalse(TaskTime.onDay("12:00", 0L) == null)
    }
}
