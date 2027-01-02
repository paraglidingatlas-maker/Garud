package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AutoPage
import com.paraglidingatlas.garud.data.DemoTask
import com.paraglidingatlas.garud.data.FinalGlideResult
import com.paraglidingatlas.garud.data.FlightPage
import com.paraglidingatlas.garud.data.FlightPagesSetup
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.RaceMap
import com.paraglidingatlas.garud.data.RacePhase
import com.paraglidingatlas.garud.data.StartDir
import com.paraglidingatlas.garud.data.TaskProgress
import com.paraglidingatlas.garud.record.TaskLive
import com.paraglidingatlas.garud.ui.BoxInputs
import com.paraglidingatlas.garud.ui.BoxTone
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.raceFigures
import com.paraglidingatlas.garud.ui.raceHeader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 27: the task map. The phase, the start in words, where the map looks, the three figures, the page itself. */
class Step27Test {
    private val t0 = 1_798_070_400_000L
    private val task = DemoTask.task(t0)
    private val launch = task.points[0].place

    private fun glide(arrival: Double?) = FinalGlideResult(10_000.0, arrival, 8.0, 9.0, 900.0, Glide.Reach.EASY)

    @Test fun phaseFollowsTheTask() {
        val p = TaskProgress(task)
        p.add(t0, launch.lat, launch.lon)
        val before = p.status(t0, launch.lat, launch.lon)
        assertEquals(RacePhase.START, RaceMap.phase(null, before, null, true))
        assertTrue(before.insideStart)
        // After the gate, out of the start cylinder to the east: on course.
        val later = t0 + 10 * 60_000L
        p.add(later, launch.lat, launch.lon)
        val out = launch.lon + 2.6 / (111.32 * Math.cos(Math.toRadians(launch.lat)))
        p.add(later + 60_000, launch.lat, out)
        val s = p.status(later + 60_000, launch.lat, out)
        assertNotNull(s.startMs)
        assertEquals(RacePhase.COURSE, RaceMap.phase(RacePhase.START, s, glide(-400.0), true))
        // The estimate says goal is made: final glide, and it stays through a small dip but not a big one.
        assertEquals(RacePhase.FINAL, RaceMap.phase(RacePhase.COURSE, s, glide(20.0), true))
        assertEquals(RacePhase.FINAL, RaceMap.phase(RacePhase.FINAL, s, glide(-60.0), true))
        assertEquals(RacePhase.COURSE, RaceMap.phase(RacePhase.COURSE, s, glide(-60.0), true))
        assertEquals(RacePhase.COURSE, RaceMap.phase(RacePhase.FINAL, s, glide(-160.0), true))
        // Without a wind the estimate does not move the page.
        assertEquals(RacePhase.COURSE, RaceMap.phase(RacePhase.COURSE, s, glide(20.0), false))
        assertNotNull(RaceMap.aim(s))
        assertTrue(raceHeader(RacePhase.COURSE, s).contains("TP"))
    }

    @Test fun startInWords() {
        assertTrue(RaceMap.startHint(StartDir.EXIT, inside = true, open = false).ok)
        assertFalse(RaceMap.startHint(StartDir.EXIT, inside = false, open = false).ok)
        assertTrue(RaceMap.startHint(StartDir.EXIT, inside = true, open = true).text.contains("fly out"))
        assertTrue(RaceMap.startHint(StartDir.ENTER, inside = false, open = false).ok)
        assertFalse(RaceMap.startHint(StartDir.ENTER, inside = true, open = true).ok)
    }

    @Test fun frameHoldsGliderAndAimWithRoomOnTop() {
        val me = doubleArrayOf(46.0, 8.0); val aim = doubleArrayOf(46.1, 8.2)
        val f = RaceMap.frame(me, aim)
        assertTrue(f[0] > 46.1 && f[1] < 46.0 && f[2] > 8.2 && f[3] < 8.0)
        assertTrue("more room on top than below", f[0] - 46.1 > 46.0 - f[1])
        // At a cylinder the frame never shrinks to nothing.
        val near = RaceMap.frame(me, doubleArrayOf(46.0001, 8.0001))
        assertTrue((near[0] - near[1]) * 111_320 > 1_500)
        val alone = RaceMap.frame(me, null)
        assertTrue(alone[0] > 46.0 && alone[1] < 46.0)
    }

    @Test fun zoomIsSteady() {
        assertEquals(12.5, RaceMap.zoom(12.7, null, 0), 1e-9)
        // A little closer to the point: the map keeps its zoom.
        assertEquals(12.5, RaceMap.zoom(13.2, 12.5, 0), 1e-9)
        // Much closer: it steps in.
        assertEquals(13.5, RaceMap.zoom(13.6, 12.5, 0), 1e-9)
        // The frame no longer fits: it steps out.
        assertEquals(12.0, RaceMap.zoom(12.3, 12.5, 0), 1e-9)
        // The pilot's own step holds on top of it.
        assertEquals(13.5, RaceMap.zoom(12.7, 13.5, 1), 1e-9)
        assertEquals(RaceMap.MAX_ZOOM, RaceMap.zoom(20.0, null, 3), 1e-9)
        assertEquals(RaceMap.MIN_ZOOM, RaceMap.zoom(5.0, null, 0), 1e-9)
        assertTrue(RaceMap.showsFrame(12.7, 12.5)); assertFalse(RaceMap.showsFrame(12.7, 13.5))
    }

    @Test fun threeFiguresInEveryPhase() {
        val p = TaskProgress(task)
        p.add(t0, launch.lat, launch.lon)
        val s = p.status(t0, launch.lat, launch.lon)
        val tl = TaskLive(s, glide(120.0))
        val i = BoxInputs.SAMPLE
        for (ph in RacePhase.entries) assertEquals(3, raceFigures(ph, i, tl, Units.METRIC).size)
        val start = raceFigures(RacePhase.START, i, tl, Units.METRIC)
        assertTrue(start[0].value.contains(":")) // a countdown to the gate
        val fin = raceFigures(RacePhase.FINAL, i, tl, Units.METRIC)
        assertEquals("+120", fin[0].value); assertEquals(BoxTone.LIFT, fin[0].tone)
        assertTrue(fin[1].value.contains("8.0 /"))
        assertEquals("15:00", fin[2].value)
        val short = raceFigures(RacePhase.FINAL, i, TaskLive(s, glide(-80.0)), Units.METRIC)
        assertEquals("−80", short[0].value); assertEquals(BoxTone.WARN, short[0].tone)
        assertEquals(BoxTone.WARN, raceFigures(RacePhase.FINAL, i, TaskLive(s, glide(null)), Units.METRIC)[0].tone)
    }

    @Test fun thePageOnlyWithATaskAndOldSetupsGetIt() {
        val d = FlightPagesSetup.DEFAULT
        assertFalse(FlightPage.RACE_MAP in d.visible(false))
        assertTrue(FlightPage.RACE_MAP in d.visible(true))
        assertEquals(FlightPage.RACE_MAP, FlightPagesSetup.COMPETITION.visible(true).first())
        // A setup saved before the page existed: beside Task, on or off as Task is.
        val old = FlightPagesSetup.decode("1;pages:thermal,task,glide,map,-vario,-custom1,-custom2,-custom3")
        assertEquals(listOf(FlightPage.THERMAL, FlightPage.TASK, FlightPage.RACE_MAP, FlightPage.GLIDE, FlightPage.MAP), old.visible(true))
        val off = FlightPagesSetup.decode("1;pages:thermal,-task,glide,map")
        assertFalse(off.isOn(FlightPage.RACE_MAP))
        // It survives a save and cannot be the only page left on.
        assertEquals(old, FlightPagesSetup.decode(old.encode()))
        val only = FlightPagesSetup.decode("1;pages:racemap,task,-thermal,-glide,-map")
        assertTrue(only.visible(false).isNotEmpty())
        // Taking the start opens the task map, unless the pilot is on the Task page already.
        val codes = d.visible(true).map { it.code }
        assertEquals(FlightPage.RACE_MAP.code, AutoPage.onStart(FlightPage.THERMAL.code, codes))
        assertNull(AutoPage.onStart(FlightPage.TASK.code, codes))
        assertEquals(FlightPage.TASK.code, AutoPage.onStart(FlightPage.THERMAL.code, codes - FlightPage.RACE_MAP.code))
    }
}
