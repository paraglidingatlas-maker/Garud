package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.Earth
import com.paraglidingatlas.garud.data.FlightTask
import com.paraglidingatlas.garud.data.GoalKind
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.RaceMaths
import com.paraglidingatlas.garud.data.StartType
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.TaskCloud
import com.paraglidingatlas.garud.data.TaskGeo
import com.paraglidingatlas.garud.data.TaskImport
import com.paraglidingatlas.garud.data.TaskJson
import com.paraglidingatlas.garud.data.TaskProgress
import com.paraglidingatlas.garud.data.TpKind
import com.paraglidingatlas.garud.data.Turnpoint
import com.paraglidingatlas.garud.ui.BoxInputs
import com.paraglidingatlas.garud.ui.BoxTone
import com.paraglidingatlas.garud.ui.boxText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Racing (chat 31): WGS84 distances, the elevated goal, the task file written, the task code and the racing boxes. */
class RacingTest {
    private fun tp(name: String, lat: Double, lon: Double, r: Double, kind: TpKind = TpKind.TURN, alt: Double = 500.0) =
        Turnpoint(Place(name, lat, lon, alt), r, kind)

    private val task = FlightTask("Race", listOf(
        tp("TO", 46.70, 7.80, 400.0, TpKind.TAKEOFF), tp("S", 46.70, 7.80, 3000.0, TpKind.SSS),
        tp("A", 46.70, 8.20, 2000.0), tp("E", 46.55, 8.00, 1000.0, TpKind.ESS), tp("G", 46.55, 7.95, 400.0, TpKind.GOAL)),
        startGatesUtc = listOf("12:00")).normalised()

    @Test fun vincentyMatchesThePublishedExample() {
        // Flinders Peak to Buninyong, the worked example of Vincenty's formula: 54 972.271 m.
        val d = TaskGeo.wgs84(-(37 + 57 / 60.0 + 3.72030 / 3600), 144 + 25 / 60.0 + 29.52440 / 3600,
            -(37 + 39 / 60.0 + 10.15610 / 3600), 143 + 55 / 60.0 + 35.38390 / 3600)
        assertEquals(54_972.271, d, 0.01)
        assertEquals(0.0, TaskGeo.wgs84(46.0, 8.0, 46.0, 8.0), 0.0)
    }

    @Test fun sphereAndWgs84DifferByTensOfMetresOnALargeCylinder() {
        // 20 km due north at 46° N: the ellipsoid is longer there than the sphere says.
        val q = TaskGeo.dest(46.0, 8.0, 0.0, 20_000.0)
        val onSphere = Stats.haversine(46.0, 8.0, q[0], q[1])
        val onWgs = TaskGeo.wgs84(46.0, 8.0, q[0], q[1])
        assertEquals(20_000.0, onSphere, 0.5)
        assertTrue("differs by ${onWgs - onSphere}", abs(onWgs - onSphere) in 5.0..80.0)
    }

    @Test fun theEdgeOfACylinderIsItsRadiusAwayOnTheTasksEarth() {
        for (brg in listOf(0.0, 45.0, 90.0, 200.0)) {
            val w = TaskGeo.edge(46.0, 8.0, brg, 25_000.0, Earth.WGS84)
            assertEquals(25_000.0, TaskGeo.wgs84(46.0, 8.0, w[0], w[1]), 0.01)
            val s = TaskGeo.edge(46.0, 8.0, brg, 25_000.0, Earth.SPHERE)
            assertEquals(25_000.0, Stats.haversine(46.0, 8.0, s[0], s[1]), 0.5)
        }
    }

    @Test fun aFixBetweenTheTwoEdgesCountsOnOneEarthOnly() {
        // A 20 km cylinder; to the north at 46° N the WGS84 edge lies about 7 m further out than the sphere's.
        // A fix 5 m outside the sphere's edge is inside the WGS84 one.
        val q = TaskGeo.dest(46.0, 8.0, 0.0, 20_005.0)
        val wgsD = TaskGeo.wgs84(46.0, 8.0, q[0], q[1])
        fun reached(e: Earth): Boolean {
            val t = FlightTask("One", listOf(tp("TO", 46.5, 8.0, 0.0, TpKind.TAKEOFF), tp("C", 46.0, 8.0, 20_000.0), tp("G", 45.5, 8.0, 400.0)), earth = e).normalised()
            val p = TaskProgress(t)
            p.add(0, 46.5, 8.0); p.add(1000, q[0], q[1])
            return p.next > 1
        }
        assertTrue("the two earths must disagree here: $wgsD", wgsD < 20_000.0)
        assertTrue(reached(Earth.WGS84))
        assertTrue(!reached(Earth.SPHERE))
    }

    @Test fun theOptimisedRouteIsMeasuredOnTheTasksEarth() {
        val w = TaskGeo.optimised(task).distM
        val s = TaskGeo.optimised(task.copy(earth = Earth.SPHERE)).distM
        assertTrue(w > 20_000 && s > 20_000)
        assertTrue("differ by ${w - s}", abs(w - s) in 1.0..200.0)
    }

    @Test fun earthAndGoalHeightAreKeptAndRead() {
        val t = task.copy(earth = Earth.SPHERE, finishAltM = 150.0, startType = StartType.ELAPSED, goal = GoalKind.LINE, deadlineUtc = "17:00")
        val back = TaskJson.decode(TaskJson.encode(t))!!
        assertEquals(Earth.SPHERE, back.earth); assertEquals(150.0, back.finishAltM, 0.0)
        // A task saved before the choice existed reads as WGS84 with no goal height.
        val old = TaskJson.decode(TaskJson.toJson(task).apply { remove("earth") }.toString())!!
        assertEquals(Earth.WGS84, old.earth); assertEquals(0.0, old.finishAltM, 0.0)

        val x = TaskImport.parse(TaskImport.toXctsk(t), "Race")!!
        assertEquals(t.points.map { it.kind }, x.points.map { it.kind })
        assertEquals(t.points.map { it.radiusM }, x.points.map { it.radiusM })
        assertEquals(Earth.SPHERE, x.earth); assertEquals(150.0, x.finishAltM, 0.0)
        assertEquals(StartType.ELAPSED, x.startType); assertEquals(GoalKind.LINE, x.goal)
        assertEquals(listOf("12:00"), x.startGatesUtc); assertEquals("17:00", x.deadlineUtc)
        assertTrue(TaskImport.toXctsk(task).contains("\"earthModel\":\"WGS84\""))
        assertTrue(TaskImport.toXctsk(task).contains("\"timeGates\":[\"12:00:00Z\"]"))
    }

    @Test fun theQrFormCarriesEarthGoalHeightAndElapsedTime() {
        val z = { la: Double, lo: Double, r: Double -> com.paraglidingatlas.garud.data.Polyline.point(la, lo, 500.0, r) }
        val qr = """XCTSK:{"taskType":"CLASSIC","version":2,"e":1,"t":[{"z":"${z(46.7, 7.8, 400.0)}","n":"TO"},{"z":"${z(46.7, 7.8, 3000.0)}","n":"S","t":2},""" +
            """{"z":"${z(46.55, 8.0, 1000.0)}","n":"E","t":3},{"z":"${z(46.55, 7.95, 400.0)}","n":"G"}],"s":{"g":["12:00:00Z"],"t":2},"g":{"t":1,"fa":200}}"""
        val t = TaskImport.parse(qr.replace("\\", "\\\\"))!!
        assertEquals(Earth.SPHERE, t.earth); assertEquals(200.0, t.finishAltM, 0.0); assertEquals(StartType.ELAPSED, t.startType)
    }

    @Test fun taskCodes() {
        assertEquals("baba", TaskCloud.cleanCode("  BaBa "))
        assertEquals("ab12", TaskCloud.cleanCode("ab-12"))
        assertNull(TaskCloud.cleanCode("a")); assertNull(TaskCloud.cleanCode("")); assertNull(TaskCloud.cleanCode("../x"))
        assertEquals("baba", TaskCloud.codeOf("""{"taskCode": "baba", "taskHash": "aabbccddeeff0011"}"""))
        assertNull(TaskCloud.codeOf("oops"))
    }

    @Test fun speedSectionLength() {
        val len = RaceMaths.speedSectionM(task)!!
        val whole = TaskGeo.optimised(task).distM
        assertTrue(len > 10_000 && len < whole)
        assertNull(RaceMaths.speedSectionM(FlightTask("x", emptyList())))
    }

    @Test fun racingBoxes() {
        val u = com.paraglidingatlas.garud.ui.Units.METRIC
        val none = BoxInputs()
        for (v in listOf(BoxValue.START_ARRIVAL, BoxValue.START_SPEED, BoxValue.ESS_ARRIVAL, BoxValue.SPEED_DONE, BoxValue.TASK_SUMMARY))
            assertEquals(v.name, BoxTone.MUTED, boxText(v, none, u).tone)
        val early = BoxInputs(hasTask = true, beforeStart = true, startMarginS = 20, startSpeedMs = 10.0)
        assertEquals("+0:20", boxText(BoxValue.START_ARRIVAL, early, u).value)
        assertEquals(BoxTone.LIFT, boxText(BoxValue.START_ARRIVAL, early, u).tone)
        assertEquals("36", boxText(BoxValue.START_SPEED, early, u).value)
        val late = BoxInputs(hasTask = true, beforeStart = true, startMarginS = -75, startSpeedMs = 10.0)
        assertEquals("−1:15", boxText(BoxValue.START_ARRIVAL, late, u).value)
        assertEquals(BoxTone.WARN, boxText(BoxValue.START_ARRIVAL, late, u).tone)
        val flying = BoxInputs(hasTask = true, essDistM = 9_000.0, essArrivalM = -120.0, speedDone = 0.42)
        assertEquals("42", boxText(BoxValue.SPEED_DONE, flying, u).value)
        assertEquals(BoxTone.WARN, boxText(BoxValue.ESS_ARRIVAL, flying, u).tone)
        assertNotNull(boxText(BoxValue.TASK_SUMMARY, BoxInputs.SAMPLE, u).note)
    }
}
