package com.paraglidingatlas.garud

// Starter Garud (28 Dec 2026): the short home, the simple flight page and the "Way back" box for student and new pilots.

import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.FlightPage
import com.paraglidingatlas.garud.data.FlightPagesSetup
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.PageGrid
import com.paraglidingatlas.garud.data.Starter
import com.paraglidingatlas.garud.ui.BentoLayouts
import com.paraglidingatlas.garud.ui.BoxInputs
import com.paraglidingatlas.garud.ui.BoxTone
import com.paraglidingatlas.garud.ui.Moment
import com.paraglidingatlas.garud.ui.Sz
import com.paraglidingatlas.garud.ui.TileId
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.boxText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StarterTest {
    @Test
    fun onlyStudentAndNewPilotsAreStarters() {
        assertTrue(Starter.isStarter("student")); assertTrue(Starter.isStarter("new"))
        listOf("", "club", "xc", "comp", "nonsense").forEach { assertFalse(it, Starter.isStarter(it)) }
    }

    @Test
    fun aStarterFliesWithTheSimplePageThenTheMap() {
        val s = FlightPagesSetup.decode("", "new")
        assertEquals(listOf(FlightPage.SIMPLE, FlightPage.MAP), s.visible(hasTask = false))
        assertEquals(listOf(FlightPage.SIMPLE, FlightPage.MAP), s.visible(hasTask = true))
        // Every other page is still there to switch on.
        assertEquals(FlightPage.entries.toSet(), s.pages.map { it.page }.toSet())
        assertEquals(FlightPage.entries.size, s.pages.size)
        // The simple page fits the grid and survives being saved and read back.
        assertEquals(4, PageGrid.rows(s.boxesOf(FlightPage.SIMPLE)).size)
        assertEquals(s.boxesOf(FlightPage.SIMPLE), PageGrid.fit(s.boxesOf(FlightPage.SIMPLE)))
        assertEquals(s.visible(false), FlightPagesSetup.decode(s.switch(FlightPage.THERMAL, true).switch(FlightPage.THERMAL, false).encode(), "new").visible(false))
    }

    @Test
    fun everyoneElseKeepsTheFullPagesAndOwnSetupsAreKept() {
        listOf("", "club", "xc").forEach {
            assertEquals(it, listOf(FlightPage.THERMAL, FlightPage.GLIDE, FlightPage.MAP), FlightPagesSetup.decode("", it).visible(false))
        }
        // A setup the pilot saved wins over the level, and an older saved setup gains the Simple page switched off.
        val own = FlightPagesSetup.decode("1;pages:vario,thermal", "student")
        assertEquals(listOf(FlightPage.VARIO, FlightPage.THERMAL), own.visible(false))
        assertFalse(own.isOn(FlightPage.SIMPLE))
        assertEquals(FlightPage.entries.size, own.pages.size)
    }

    @Test
    fun theStarterHomeIsShortAndNeedsNoStrap() {
        val body = setOf(TileId.PULSE, TileId.HRV, TileId.SLEEP, TileId.READY, TileId.STRAP, TileId.BREATHE)
        Moment.entries.forEach { m ->
            val l = BentoLayouts.defaultsFor("student").getValue(m)
            assertTrue("$m has ${l.size} tiles", l.size <= 5)
            assertTrue("$m", l.none { it.first in body })
            assertTrue("$m", l.any { it.first == TileId.START })
            l.forEach { (t, sz) -> assertTrue("$m $t $sz", sz in t.sizes) }
            assertEquals(l, BentoLayouts.decode(BentoLayouts.encode(l)))
        }
        assertEquals(BentoLayouts.defaults, BentoLayouts.defaultsFor(""))
        assertEquals(BentoLayouts.defaults, BentoLayouts.defaultsFor("comp"))
    }

    @Test
    fun pulseJoinsTheStarterHomeOnlyWithAStrap() {
        val l = BentoLayouts.starter.getValue(Moment.LAUNCH)
        assertEquals(l, BentoLayouts.withPulse(l, strapConnected = false))
        val with = BentoLayouts.withPulse(l, strapConnected = true)
        assertEquals(l + (TileId.PULSE to Sz.M), with)
        assertEquals(with, BentoLayouts.withPulse(with, strapConnected = true))
    }

    @Test
    fun theWayBackBoxSaysWhereHowFarAndWhetherItIsInReach() {
        val m = Units.METRIC
        fun box(i: BoxInputs) = boxText(BoxValue.WAY_BACK, i, m)
        val easy = box(BoxInputs(hasFix = true, backName = "take-off", backDistM = 2_400.0, backReach = Glide.Reach.EASY))
        assertEquals("to take-off · within glide", easy.note); assertEquals(BoxTone.NORMAL, easy.tone)
        val tight = box(BoxInputs(hasFix = true, backName = "Landing", backDistM = 3_100.0, backReach = Glide.Reach.TIGHT))
        assertEquals("to Landing · tight", tight.note); assertEquals(BoxTone.WARN, tight.tone)
        val out = box(BoxInputs(hasFix = true, backName = "take-off", backDistM = 9_000.0, backReach = Glide.Reach.NO))
        assertEquals("to take-off · out of glide", out.note); assertEquals(BoxTone.WARN, out.tone)
        val unknown = box(BoxInputs(hasFix = true, backName = "take-off", backDistM = 900.0, backReach = Glide.Reach.UNKNOWN))
        assertEquals("to take-off", unknown.note)
        val noFix = box(BoxInputs())
        assertEquals("—", noFix.value); assertEquals("to take-off", noFix.note)
    }
}

// Build 2 (28 Dec 2026): the competition setup, its boxes and the sample task of a simulated flight.
class CompetitionSetupTest {
    private val m = com.paraglidingatlas.garud.ui.Units.METRIC
    private fun box(v: BoxValue, i: BoxInputs) = boxText(v, i, m)

    @Test
    fun aCompetitionPilotStartsWithTheRacePages() {
        val s = FlightPagesSetup.decode("", "comp")
        assertEquals(listOf(FlightPage.CUSTOM1, FlightPage.THERMAL, FlightPage.GLIDE, FlightPage.MAP), s.visible(hasTask = false))
        assertEquals(listOf(FlightPage.RACE_MAP, FlightPage.TASK), s.visible(hasTask = true).take(2)) // step 27: the task map first
        assertEquals(FlightPage.entries.size, s.pages.size)
        assertEquals(FlightPagesSetup.COMPETITION_BOXES, s.boxesOf(FlightPage.CUSTOM1))
        assertEquals(FlightPagesSetup.COMPETITION_BOXES, PageGrid.fit(FlightPagesSetup.COMPETITION_BOXES))
        // Saved and read back unchanged; a saved setup of the pilot's own still wins.
        assertEquals(s, FlightPagesSetup.decode(s.encode(), ""))
        assertEquals(listOf(FlightPage.VARIO), FlightPagesSetup.decode("1;pages:vario", "comp").visible(true))
    }

    @Test
    fun theStartBoxCountsDownThenUp() {
        assertEquals("no task", box(BoxValue.START_IN, BoxInputs()).note)
        val waiting = box(BoxValue.START_IN, BoxInputs(hasTask = true, gateInMs = 95_000))
        assertEquals("1:35", waiting.value); assertEquals("start opens in", waiting.note)
        assertEquals("Open", box(BoxValue.START_IN, BoxInputs(hasTask = true, gateInMs = 0)).value)
        assertEquals("Open", box(BoxValue.START_IN, BoxInputs(hasTask = true)).value)
        val racing = box(BoxValue.START_IN, BoxInputs(hasTask = true, gateInMs = 0, sinceStartS = 3_725))
        assertEquals("1:02:05", racing.value); assertEquals("since start", racing.note)
        assertEquals("Goal", box(BoxValue.START_IN, BoxInputs(hasTask = true, sinceStartS = 10, inGoal = true)).value)
    }

    @Test
    fun theRaceBoxesShowADashWithoutATaskAndNumbersWithOne() {
        listOf(BoxValue.ESS_DIST, BoxValue.TASK_LEFT, BoxValue.GOAL_GLIDE, BoxValue.TASK_SPEED).forEach {
            val t = box(it, BoxInputs())
            assertEquals(it.name, "—", t.value); assertEquals(it.name, "no task", t.note)
        }
        val i = BoxInputs.SAMPLE
        assertEquals("14.2", box(BoxValue.ESS_DIST, i).value)
        assertEquals("18.7", box(BoxValue.TASK_LEFT, i).value)
        assertEquals("9.6", box(BoxValue.GOAL_GLIDE, i).value)
        assertEquals("31", box(BoxValue.TASK_SPEED, i).value) // 8.6 m/s
        assertEquals("+2.3", box(BoxValue.LAST_THERMAL, i).value)
        assertEquals("out of glide", box(BoxValue.GOAL_GLIDE, BoxInputs(hasTask = true, goalNeeded = 14.0)).note)
        assertEquals("speed section done", box(BoxValue.ESS_DIST, BoxInputs(hasTask = true)).note)
        assertEquals("none yet", box(BoxValue.LAST_THERMAL, BoxInputs()).note)
    }

    @Test
    fun nearestAirspaceIsTheDistanceToItsEdgeAndInsideIsSaid() {
        val a = com.paraglidingatlas.garud.data.DemoTask.airspace
        val launch = com.paraglidingatlas.garud.ui.nearestAirspace(
            com.paraglidingatlas.garud.data.DemoFlights.LAUNCH_LAT, com.paraglidingatlas.garud.data.DemoFlights.LAUNCH_LON, listOf(a))!!
        assertEquals("Sample airspace", launch.first)
        assertEquals(8_485.0, launch.second, 150.0) // the corner 6 km east and 6 km north
        val inside = com.paraglidingatlas.garud.ui.nearestAirspace(a.polygon[0][0] + 0.02, a.polygon[0][1] + 0.02, listOf(a))!!
        assertEquals(0.0, inside.second, 0.0)
        assertEquals(null, com.paraglidingatlas.garud.ui.nearestAirspace(0.0, 0.0, emptyList()))
        assertEquals("Inside", box(BoxValue.AIRSPACE, BoxInputs(airspaceName = "CTR", airspaceDistM = 0.0)).value)
        assertEquals(BoxTone.WARN, box(BoxValue.AIRSPACE, BoxInputs(airspaceName = "CTR", airspaceDistM = 600.0)).tone)
        assertEquals("none saved near", box(BoxValue.AIRSPACE, BoxInputs()).note)
    }

    @Test
    fun theSampleTaskIsARaceTheSimulatedFlightCanFly() {
        val now = 1_766_900_000_000L
        val t = com.paraglidingatlas.garud.data.DemoTask.task(now)
        assertTrue(t.usable); assertEquals(1, t.sssIndex); assertEquals(3, t.essIndex); assertEquals(4, t.goalIndex)
        assertEquals(1, t.startGatesUtc.size)
        val p = com.paraglidingatlas.garud.data.TaskProgress(t)
        val lat = com.paraglidingatlas.garud.data.DemoFlights.LAUNCH_LAT; val lon = com.paraglidingatlas.garud.data.DemoFlights.LAUNCH_LON
        // On launch the gate opens in two to three minutes and the whole task is ahead.
        val s0 = p.status(now, lat, lon)
        assertTrue("${s0.gateInMs}", s0.gateInMs!! in 120_000L..180_000L)
        assertTrue("${s0.leftM}", s0.leftM in 8_000.0..14_000.0)
        // Flying east at 10 m/s from four minutes in: start, turnpoint, end of speed and goal are all taken.
        var ms = now + 240_000
        var x = 0.0
        while (x < 14_000) {
            p.add(ms, lat, lon + x / (111_320.0 * Math.cos(Math.toRadians(lat))))
            x += 10; ms += 1000
        }
        val end = p.status(ms, lat, lon + 14_000 / (111_320.0 * Math.cos(Math.toRadians(lat))))
        assertTrue(end.startMs != null); assertTrue(end.essMs != null); assertTrue(end.madeGoal)
        assertEquals(5_000.0, com.paraglidingatlas.garud.ui.routeTo(listOf(doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.0449158)), 1)!!, 20.0)
        assertEquals(null, com.paraglidingatlas.garud.ui.routeTo(listOf(doubleArrayOf(0.0, 0.0)), 1))
    }
}
