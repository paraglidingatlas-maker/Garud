package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightTask
import com.paraglidingatlas.garud.data.MIN_TP_RADIUS_M
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Polyline
import com.paraglidingatlas.garud.data.StartDir
import com.paraglidingatlas.garud.data.StartType
import com.paraglidingatlas.garud.data.TaskEvent
import com.paraglidingatlas.garud.data.TaskImport
import com.paraglidingatlas.garud.data.TaskJson
import com.paraglidingatlas.garud.data.TaskProgress
import com.paraglidingatlas.garud.data.TaskTime
import com.paraglidingatlas.garud.data.TpKind
import com.paraglidingatlas.garud.data.Turnpoint
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wave 4 review fixes for the task: times across UTC midnight, unknown heights, radius, race starts, import checks. */
class TaskFixTest {

    private fun tp(name: String, lat: Double, lon: Double, r: Double, kind: TpKind = TpKind.TURN, alt: Double = 0.0) =
        Turnpoint(Place(name, lat, lon, alt), r, kind)

    private val day = 86_400_000L
    /** 24 Dec 2026 00:00 UTC. */
    private val d24 = 1_798_070_400_000L
    private fun at(dayStart: Long, h: Int, m: Int) = dayStart + h * 3_600_000L + m * 60_000L

    private fun track(pts: List<DoubleArray>, t0: Long, stepMs: Long = 10_000) = pts.mapIndexed { i, p -> Triple(t0 + i * stepMs, p[0], p[1]) }
    private fun run(p: TaskProgress, fixes: List<Triple<Long, Double, Double>>): List<TaskEvent> = fixes.flatMap { (t, la, lo) -> p.add(t, la, lo) }
    private fun east(lat: Double, lon0: Double, lon1: Double, step: Double = 0.002): List<DoubleArray> {
        val out = ArrayList<DoubleArray>(); var x = lon0
        while (x <= lon1 + 1e-9) { out += doubleArrayOf(lat, x); x += step }
        return out
    }

    // ---------- times across UTC midnight ----------

    @Test fun nearestOccurrenceStaysWithinTwelveHours() {
        assertEquals(at(d24 + day, 1, 0), TaskTime.nearest("01:00", at(d24, 18, 0)))
        assertEquals(at(d24, 19, 0), TaskTime.nearest("19:00", at(d24, 18, 0)))
        assertEquals(at(d24 - day, 23, 0), TaskTime.nearest("23:00", at(d24, 1, 0)))
    }

    @Test fun americasEveningDeadlineAfterUtcMidnightStillCounts() {
        // Gate 19:00Z, deadline 01:00Z the next UTC day. Flying at 20:00Z: points are tagged, deadline is 25 Dec.
        val t = FlightTask("Americas", listOf(tp("TO", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("B", 0.0, 0.05, 400.0),
            tp("G", 0.0, 0.1, 400.0, TpKind.GOAL)), startGatesUtc = listOf("19:00"), deadlineUtc = "01:00")
        val p = TaskProgress(t)
        run(p, track(east(0.0, 0.0, 0.11), at(d24, 20, 0)))
        assertNotNull(p.goalMs)
        assertEquals(at(d24 + day, 1, 0), p.deadlineMs)
        // Resolved once: a fix after UTC midnight does not move the deadline.
        p.add(at(d24 + day, 0, 30), 0.0, 0.11)
        assertEquals(at(d24 + day, 1, 0), p.deadlineMs)
    }

    @Test fun newZealandMorningGateAfterUtcMidnightIsStillAhead() {
        // In the air at 23:30Z on 23 Dec, gate 01:00Z: the gate is 24 Dec, so leaving the cylinder now is early.
        val t = FlightTask("NZ", listOf(tp("TO", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("SSS", 0.0, 0.0, 3000.0, TpKind.SSS),
            tp("B", 0.0, 0.1, 400.0), tp("G", 0.0, 0.15, 400.0, TpKind.GOAL)), startDir = StartDir.EXIT, startGatesUtc = listOf("01:00"))
        val p = TaskProgress(t)
        val t0 = at(d24 - day, 23, 30)
        val ev = run(p, track(listOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.01), doubleArrayOf(0.0, 0.04)), t0, 300_000))
        assertTrue(ev.none { it is TaskEvent.StartOpen })
        assertNull(p.startMs)
        val st = p.status(t0 + 600_000, 0.0, 0.04)
        assertEquals(at(d24, 1, 0) - (t0 + 600_000), st.gateInMs)
    }

    @Test fun deadlineBeforeTheFirstGateMovesToTheNextDay() {
        val t = FlightTask("Late", listOf(tp("TO", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("G", 0.0, 0.1, 400.0, TpKind.GOAL)),
            startGatesUtc = listOf("23:00"), deadlineUtc = "00:30")
        val (gates, dl) = TaskTime.resolve(t, at(d24, 12, 0))
        assertEquals(listOf(at(d24, 23, 0)), gates)
        assertEquals(at(d24 + day, 0, 30), dl)
    }

    // ---------- unknown heights ----------

    @Test fun unknownGoalHeightSurvivesJson() {
        val t = FlightTask("NaN", listOf(tp("TO", 0.0, 0.0, 400.0, TpKind.TAKEOFF, 1200.0), tp("G", 0.0, 0.1, 400.0, TpKind.GOAL, Double.NaN)))
        val json = TaskJson.encode(t)
        assertFalse(JSONObject(json).getJSONArray("points").getJSONObject(1).has("alt"))
        val back = TaskJson.decode(json)!!
        assertTrue(back.points[1].place.alt.isNaN())
        assertEquals(1200.0, back.points[0].place.alt, 0.0)
        assertEquals(t.normalised(), back)
    }

    @Test fun importsWithoutHeightReadAsUnknownNotZero() {
        val v1 = """{"version":1,"turnpoints":[
            {"type":"TAKEOFF","radius":400,"waypoint":{"name":"TO","lat":0.1,"lon":35.1,"altSmoothed":2000}},
            {"radius":400,"waypoint":{"name":"G","lat":0.2,"lon":35.2}}]}"""
        assertTrue(TaskImport.parse(v1)!!.points[1].place.alt.isNaN())
        val qr = "XCTSK:" + """{"version":2,"t":[{"z":"${Polyline.encode(listOf(3_510_000L, 10_000L))}","n":"A"},
            {"z":"${Polyline.point(0.2, 35.2, 1500.0, 400.0)}","n":"G"}]}"""
        val t = TaskImport.parse(qr)!!
        assertTrue(t.points[0].place.alt.isNaN())
        assertEquals(400.0, t.points[0].radiusM, 0.0)
        assertEquals(1500.0, t.points[1].place.alt, 0.0)
        // A .cup waypoint with no elevation is left out of saved places (counted), never stored as 0 m.
        val (pts, noHeight) = TaskImport.readCup("name,code,country,lat,lon,elev,style\n\"A\",A,KE,0040.230N,03530.960E,,1\n\"B\",B,KE,0040.230N,03530.960E,100m,1")
        assertEquals(1, pts.size)
        assertEquals(1, noHeight)
    }

    // ---------- radius ----------

    @Test fun radiusBelowTheMinimumIsRaisedExceptTakeOff() {
        val t = FlightTask("Zero", listOf(tp("TO", 0.0, 0.0, 0.0, TpKind.TAKEOFF), tp("B", 0.0, 0.05, 0.0), tp("G", 0.0, 0.1, 10.0, TpKind.GOAL))).normalised()
        assertEquals(0.0, t.points[0].radiusM, 0.0)
        assertEquals(MIN_TP_RADIUS_M, t.points[1].radiusM, 0.0)
        assertEquals(MIN_TP_RADIUS_M, t.points[2].radiusM, 0.0)
        // And a 0 m turnpoint read from a file can be reached by flying straight through it.
        val p = TaskProgress(t)
        run(p, track(east(0.0, 0.0, 0.11, 0.0013), at(d24, 12, 0)))
        assertNotNull(p.goalMs)
    }

    // ---------- import ----------

    @Test fun qrCodeWithVersionOneJsonIsRead() {
        val v1 = """{"version":1,"turnpoints":[
            {"type":"TAKEOFF","radius":400,"waypoint":{"name":"TO","lat":0.1,"lon":35.1,"altSmoothed":2000}},
            {"radius":400,"waypoint":{"name":"G","lat":0.2,"lon":35.2,"altSmoothed":1500}}]}"""
        val t = TaskImport.parse("XCTSK:$v1")
        assertNotNull(t)
        assertEquals(2, t!!.points.size)
        assertEquals(TpKind.TAKEOFF, t.points[0].kind)
    }

    @Test fun pointsOutOfRangeAreLeftOutAndCounted() {
        val v1 = """{"version":1,"turnpoints":[
            {"type":"TAKEOFF","radius":400,"waypoint":{"name":"TO","lat":0.1,"lon":35.1,"altSmoothed":2000}},
            {"radius":400,"waypoint":{"name":"Bad","lat":95.0,"lon":35.2,"altSmoothed":1500}},
            {"radius":400,"waypoint":{"name":"Bad2","lat":0.2,"lon":-181.0,"altSmoothed":1500}},
            {"radius":400,"waypoint":{"name":"G","lat":0.2,"lon":35.2,"altSmoothed":1500}}]}"""
        val r = TaskImport.read(v1)!!
        assertEquals(2, r.skipped)
        assertEquals(listOf("TO", "G"), r.task.points.map { it.place.name })
        val qr = "XCTSK:" + """{"version":2,"t":[{"z":"${Polyline.point(0.1, 35.1, 2000.0, 400.0)}","n":"A"},
            {"z":"${Polyline.point(91.0, 35.2, 1500.0, 400.0)}","n":"Bad"},
            {"z":"${Polyline.point(0.2, 35.2, 1500.0, 400.0)}","n":"G"}]}"""
        val q = TaskImport.read(qr)!!
        assertEquals(1, q.skipped)
        assertEquals(2, q.task.points.size)
    }

    // ---------- race start ----------

    private fun gated(type: StartType) = FlightTask("Race", listOf(
        tp("TO", 0.0, 0.0, 400.0, TpKind.TAKEOFF), tp("SSS", 0.0, 0.0, 3000.0, TpKind.SSS),
        tp("B", 0.0, 0.1, 400.0), tp("G", 0.0, 0.15, 400.0, TpKind.GOAL)),
        startDir = StartDir.EXIT, startGatesUtc = listOf("12:00", "12:15", "12:30"), startType = type)

    @Test fun raceClockStartsAtTheLastGateBeforeTheCrossing() {
        // Out of the 3 km start at about 12:20: a race runs from 12:15, elapsed time from the crossing.
        val fixes = track(listOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.02), doubleArrayOf(0.0, 0.04)), at(d24, 12, 10), 600_000)
        val race = TaskProgress(gated(StartType.RACE)); run(race, fixes)
        val elapsed = TaskProgress(gated(StartType.ELAPSED)); run(elapsed, fixes)
        assertEquals(at(d24, 12, 15), race.startMs)
        val crossing = elapsed.tagged[1]!!
        assertEquals(crossing, elapsed.startMs)
        assertTrue(crossing > at(d24, 12, 15) && crossing < at(d24, 12, 30))
        assertEquals(crossing, race.tagged[1])
    }

    @Test fun startTypeIsReadFromVersionOneAndKept() {
        val v1 = """{"version":1,"turnpoints":[
            {"type":"TAKEOFF","radius":400,"waypoint":{"name":"TO","lat":0.1,"lon":35.1,"altSmoothed":2000}},
            {"type":"SSS","radius":3000,"waypoint":{"name":"S","lat":0.1,"lon":35.1,"altSmoothed":2000}},
            {"radius":400,"waypoint":{"name":"G","lat":0.2,"lon":35.2,"altSmoothed":1500}}],
            "sss":{"type":"ELAPSED-TIME","timeGates":["12:00:00Z"]}}"""
        val t = TaskImport.parse(v1)!!
        assertEquals(StartType.ELAPSED, t.startType)
        assertEquals(StartType.ELAPSED, TaskJson.decode(TaskJson.encode(t))!!.startType)
        assertEquals(StartType.RACE, TaskImport.parse(v1.replace("ELAPSED-TIME", "RACE"))!!.startType)
    }
}
