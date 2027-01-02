package com.paraglidingatlas.garud

// Wave 6, 6.2 and 6.3: the thermal assistant and the pilot's flight pages.

import com.paraglidingatlas.garud.data.AssistFix
import com.paraglidingatlas.garud.data.AssistMode
import com.paraglidingatlas.garud.data.BatteryNow
import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.FlightPage
import com.paraglidingatlas.garud.data.FlightPagesCodec
import com.paraglidingatlas.garud.data.FlightPagesSetup
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.PageBox
import com.paraglidingatlas.garud.data.PageGrid
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.ThermalAssist
import com.paraglidingatlas.garud.data.compass
import com.paraglidingatlas.garud.ui.BoxInputs
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.boxText
import com.paraglidingatlas.garud.ui.sampleCircling
import com.paraglidingatlas.garud.data.AltUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class FlightPagesTest {

    // ---------- 6.2 thermal assistant ----------

    private val lat0 = 46.0
    private val lon0 = 8.0
    private val k = 111_320.0 * cos(Math.toRadians(lat0))

    /**
     * Circling at 1 fix a second round a centre at ([cx], [cy]) m, radius [r], 25 s a turn, the air moving [we], [wn]
     * m/s; climb strongest towards [liftDeg]. Ends at t = 0 so the window holds all of it.
     */
    private fun circles(n: Int = 60, r: Double = 60.0, cx: Double = 0.0, cy: Double = 0.0, we: Double = 0.0, wn: Double = 0.0,
        liftDeg: Double = 45.0, swing: Double = 1.2): List<AssistFix> = List(n) { i ->
        val a = i * 2 * Math.PI / 25
        val x = cx + r * sin(a) + we * i
        val y = cy + r * cos(a) + wn * i
        // The vario lags the air by about 1.6 s (Circles.BARO_LAG_MS): the reading now is the air of 1.6 s ago.
        val aAir = (i - 1.6) * 2 * Math.PI / 25
        val climb = 1.8 + swing * cos(aAir - Math.toRadians(liftDeg))
        AssistFix(1_000_000L + i * 1000L, lat0 + y / 111_320.0, lon0 + x / k, climb.toFloat())
    }

    /** The core's position in metres east and north of the circles' centre, from a view whose glider is at the last fix. */
    private fun coreFromCentre(fixes: List<AssistFix>, v: com.paraglidingatlas.garud.data.AssistView, cx0: Double, cy0: Double): Pair<Double, Double> {
        val last = fixes.last()
        val gx = (last.lon - lon0) * k; val gy = (last.lat - lat0) * 111_320.0
        return (v.coreX!! + gx - cx0) to (v.coreY!! + gy - cy0)
    }

    @Test fun knownCirclesGiveTheCoreOnTheStrongSide() {
        val f = circles(liftDeg = 45.0)
        val v = ThermalAssist.view(f, 0.0, 0.0, hasBarometer = true)
        assertNotNull(v)
        v!!
        assertTrue(v.circles >= 2)
        assertEquals(f.size, v.points.size)
        // The glider is at the origin.
        assertEquals(0.0, v.points.last().x, 1e-6); assertEquals(0.0, v.points.last().y, 1e-6)
        val (ex, ey) = coreFromCentre(f, v, 0.0, 0.0)
        val bearing = (Math.toDegrees(Math.atan2(ex, ey)) + 360) % 360
        assertEquals(45.0, bearing, 15.0)
        assertTrue("core within a radius of the centre", hypot(ex, ey) in 5.0..60.0)
    }

    @Test fun driftIsTakenOut() {
        // The air moves 2 m/s east: over the ground the circles smear, in the air they sit on one centre.
        val we = 2.0
        val f = circles(we = we, liftDeg = 180.0)
        val drifted = ThermalAssist.view(f, we, 0.0, true)!!
        val plain = ThermalAssist.view(f, 0.0, 0.0, true)!!
        assertTrue(drifted.driftCorrected)
        // In the air the glider is on the circle at its last fix, so the centre is one radius back from it.
        val aLast = (f.size - 1) * 2 * Math.PI / 25
        val centreX = -60 * sin(aLast); val centreY = -60 * cos(aLast)
        val worst = drifted.points.maxOf { hypot(it.x - centreX, it.y - centreY) }
        assertEquals("every point one radius from the centre", 60.0, worst, 3.0)
        // Without the correction the drawing is spread over the 118 m drifted.
        fun spread(v: com.paraglidingatlas.garud.data.AssistView) = v.points.maxOf { it.x } - v.points.minOf { it.x }
        assertTrue("smeared without the wind", spread(plain) > spread(drifted) + 50.0)
        val bearing = (Math.toDegrees(Math.atan2(drifted.coreX!! - centreX, drifted.coreY!! - centreY)) + 360) % 360
        assertEquals("core south of the centre", 180.0, bearing, 15.0)
    }

    @Test fun noWindMeansNoDriftCorrection() {
        val v = ThermalAssist.view(circles(), null, null, true)!!
        assertFalse(v.driftCorrected)
    }

    @Test fun tooFewPointsDrawNothing() {
        assertNull(ThermalAssist.view(emptyList(), 0.0, 0.0, true))
        assertNull(ThermalAssist.view(circles(n = ThermalAssist.MIN_FIXES - 1), 0.0, 0.0, true))
        // Enough points, but less than a full circle: points drawn, no core.
        val part = ThermalAssist.view(circles(n = 18), 0.0, 0.0, true)!!
        assertEquals(0, part.circles)
        assertNull(part.coreX)
        assertEquals("No full circle yet", ThermalAssist.coreLine(part) { "${it.toInt()} m" })
    }

    @Test fun onlyTheLastMinuteIsUsed() {
        val f = circles(n = 150)
        val v = ThermalAssist.view(f, 0.0, 0.0, true)!!
        assertEquals(61, v.points.size)
    }

    @Test fun coreLineInWords() {
        val v = com.paraglidingatlas.garud.data.AssistView(emptyList(), -28.0, 29.0, 2, true)
        assertEquals("Core 40 m north-west", ThermalAssist.coreLine(v) { "${it.toInt()} m" })
        val near = com.paraglidingatlas.garud.data.AssistView(emptyList(), 3.0, 4.0, 2, true)
        assertEquals("Core within 10 m", ThermalAssist.coreLine(near) { "${it.toInt()} m" })
        assertEquals("No full circle yet", ThermalAssist.coreLine(null) { "" })
        for (d in 0 until 360 step 15) assertTrue(ThermalAssist.compassWords(d.toDouble()).isNotEmpty())
        assertEquals("south-east", ThermalAssist.compassWords(135.0))
        assertEquals("NW", compass(315.0))
    }

    @Test fun trackUpTurnsTheDrawing() {
        // Flying east, a point straight ahead (east) is drawn up.
        val (x, y) = ThermalAssist.toScreen(10.0, 0.0, 90.0, northUp = false)
        assertEquals(0.0, x, 1e-9); assertEquals(10.0, y, 1e-9)
        // A point to the south is then on the right.
        val (x2, y2) = ThermalAssist.toScreen(0.0, -10.0, 90.0, false)
        assertEquals(10.0, x2, 1e-9); assertEquals(0.0, y2, 1e-9)
        assertEquals(10.0 to 0.0, ThermalAssist.toScreen(10.0, 0.0, 90.0, northUp = true))
        assertEquals(10.0 to 0.0, ThermalAssist.toScreen(10.0, 0.0, null, northUp = false))
    }

    @Test fun opensWhenCirclingAndClosesAfterTwentySecondsOfGlide() {
        val m = AssistMode.CIRCLING
        assertTrue(ThermalAssist.shows(m, FlightPhase.CLIMBING, 100_000, 100_000))
        assertTrue(ThermalAssist.shows(m, FlightPhase.GLIDING, 100_000, 119_000))
        assertFalse(ThermalAssist.shows(m, FlightPhase.GLIDING, 100_000, 120_000))
        assertFalse(ThermalAssist.shows(m, FlightPhase.GLIDING, null, 120_000))
        assertFalse(ThermalAssist.shows(m, FlightPhase.ON_GROUND, 100_000, 101_000))
        assertTrue(ThermalAssist.shows(AssistMode.ALWAYS, FlightPhase.GLIDING, null, 0))
        assertFalse(ThermalAssist.shows(AssistMode.OFF, FlightPhase.CLIMBING, 0, 0))
        assertEquals(AssistMode.CIRCLING, AssistMode.of(null))
        assertEquals(AssistMode.CIRCLING, AssistMode.of("later"))
        assertEquals(AssistMode.OFF, AssistMode.of("off"))
    }

    @Test fun thePreviewSampleHasACore() {
        val f = sampleCircling(1_000_000)
        val v = ThermalAssist.view(f, 1.5, 1.0, true)
        assertNotNull(v?.coreX)
    }

    // ---------- 6.3 flight pages ----------

    @Test fun defaultsAreTheStandardPages() {
        val d = FlightPagesSetup.DEFAULT
        assertEquals(listOf(FlightPage.THERMAL, FlightPage.GLIDE, FlightPage.MAP), d.visible(hasTask = false))
        assertEquals(listOf(FlightPage.THERMAL, FlightPage.GLIDE, FlightPage.TASK, FlightPage.RACE_MAP, FlightPage.MAP), d.visible(hasTask = true))
        // The page codes the start page has always used; step 27's task map is 9.
        assertEquals(listOf(0, 1, 3, 9, 2), d.visible(true).map { it.code })
        assertEquals(d, FlightPagesSetup.decode(""))
        assertEquals(d, FlightPagesSetup.decode(null))
        assertEquals(d, FlightPagesSetup.decode(Prefs().flightPages))
        d.boxes.forEach { assertTrue(PageGrid.rows(it).size <= PageGrid.MAX_ROWS) }
    }

    @Test fun encodeAndDecode() {
        val s = FlightPagesSetup.DEFAULT
            .switch(FlightPage.VARIO, true).move(FlightPage.VARIO, -1).move(FlightPage.VARIO, -1).move(FlightPage.VARIO, -1).move(FlightPage.VARIO, -1).move(FlightPage.VARIO, -1)
            .switch(FlightPage.CUSTOM2, true).switch(FlightPage.GLIDE, false)
            .withBoxes(FlightPage.CUSTOM2, listOf(PageBox(BoxValue.BATTERY, wide = true), PageBox(BoxValue.CLIMB), PageBox(BoxValue.CLOCK)))
            .withBoxes(FlightPage.CUSTOM3, emptyList())
        val text = s.encode()
        val back = FlightPagesSetup.decode(text)
        assertEquals(s, back)
        assertEquals(listOf(FlightPage.VARIO, FlightPage.THERMAL, FlightPage.MAP, FlightPage.CUSTOM2), back.visible(false))
        assertTrue(text.startsWith("1;pages:vario,thermal,-glide,"))
        assertTrue(text.contains("custom2:battery*,climb,clock"))
        assertEquals(emptyList<PageBox>(), back.boxesOf(FlightPage.CUSTOM3))
    }

    @Test fun unknownValuesFromALaterVersionAreIgnored() {
        val s = FlightPagesSetup.decode("1;pages:thermal,hologram,-glide,map,thermal;custom1:alt,warpdrive*,climb*;custom9:alt;extra:zzz")
        assertEquals(listOf(FlightPage.THERMAL, FlightPage.GLIDE, FlightPage.MAP), s.pages.take(3).map { it.page })
        assertFalse(s.isOn(FlightPage.GLIDE))
        // Pages the text did not list follow, off.
        assertEquals(FlightPage.entries.size, s.pages.size)
        assertFalse(s.isOn(FlightPage.TASK)); assertFalse(s.isOn(FlightPage.VARIO))
        assertEquals(listOf(PageBox(BoxValue.ALTITUDE), PageBox(BoxValue.CLIMB, wide = true)), s.boxesOf(FlightPage.CUSTOM1))
        // Sections missing: standard boxes.
        assertEquals(FlightPagesSetup.DEFAULT_BOXES[1], s.boxesOf(FlightPage.CUSTOM2))
        // Garbage gives the standard pages.
        assertEquals(FlightPagesSetup.DEFAULT, FlightPagesSetup.decode("nonsense"))
        assertEquals(FlightPagesSetup.DEFAULT.pages, FlightPagesSetup.decode(";;;").pages)
    }

    @Test fun taskPageOnlyWithATask() {
        val onlyTask = FlightPagesCodec.decode("1;pages:task,-thermal,-glide,-map")
        // Only Task on is not allowed: Thermal comes back so there is always a page.
        assertTrue(onlyTask.isOn(FlightPage.THERMAL))
        assertEquals(listOf(FlightPage.THERMAL), onlyTask.visible(false))
        assertEquals(listOf(FlightPage.TASK, FlightPage.RACE_MAP, FlightPage.THERMAL), onlyTask.visible(true)) // step 27: the task map comes with Task
        val noTask = FlightPagesSetup.DEFAULT.switch(FlightPage.TASK, false).switch(FlightPage.RACE_MAP, false)
        assertEquals(noTask.visible(false), noTask.visible(true))
    }

    @Test fun onePageAlwaysStaysOn() {
        var s = FlightPagesSetup.DEFAULT.switch(FlightPage.GLIDE, false).switch(FlightPage.MAP, false)
        assertTrue(s.isOn(FlightPage.THERMAL))
        assertFalse(s.canSwitchOff(FlightPage.THERMAL))
        assertEquals(s, s.switch(FlightPage.THERMAL, false))
        // Task does not count: it only shows with a task.
        assertTrue(s.isOn(FlightPage.TASK))
        assertTrue(s.canSwitchOff(FlightPage.TASK))
        s = s.switch(FlightPage.VARIO, true)
        assertTrue(s.canSwitchOff(FlightPage.THERMAL))
        assertEquals(listOf(FlightPage.VARIO), s.switch(FlightPage.THERMAL, false).visible(false))
        // An off page can always be switched (on).
        assertTrue(s.canSwitchOff(FlightPage.CUSTOM1))
    }

    @Test fun movingStopsAtTheEnds() {
        val d = FlightPagesSetup.DEFAULT
        assertEquals(d, d.move(FlightPage.THERMAL, -1))
        assertEquals(d, d.move(d.pages.last().page, 1))
        assertEquals(FlightPage.GLIDE, d.move(FlightPage.THERMAL, 1).pages[0].page)
    }

    @Test fun gridRowsAndFit() {
        val n = PageBox(BoxValue.CLIMB); val w = PageBox(BoxValue.WIND, wide = true)
        assertEquals(listOf(listOf(n, n), listOf(w), listOf(n)), PageGrid.rows(listOf(n, n, w, n)))
        // A normal box before a wide one keeps its row.
        assertEquals(3, PageGrid.rows(listOf(n, w, n)).size)
        assertEquals(8, PageGrid.fit(List(12) { n }).size)
        assertEquals(4, PageGrid.fit(List(6) { w }).size)
        assertFalse(PageGrid.canAdd(List(8) { n }))
        assertTrue(PageGrid.canAdd(List(7) { n }))
        // Decoding cuts what does not fit.
        val s = FlightPagesSetup.decode("1;pages:thermal;custom1:" + List(10) { "alt" }.joinToString(","))
        assertEquals(8, s.boxesOf(FlightPage.CUSTOM1).size)
    }

    @Test fun prefsKeepTheSetup() {
        val p = Prefs(flightPages = "1;pages:vario,thermal", thermalAssist = "off", thermalAssistNorthUp = true)
        val back = Prefs.fromMap(p.toMap())
        assertEquals(p.flightPages, back.flightPages)
        assertEquals("off", back.thermalAssist)
        assertTrue(back.thermalAssistNorthUp)
        assertEquals("circling", Prefs.fromMap(mapOf("set.thAssist" to "telepathy")).thermalAssist)
        assertEquals("", Prefs.fromMap(emptyMap<String, Any>()).flightPages)
    }

    // ---------- boxes ----------

    @Test fun boxesUseThePilotsUnits() {
        val i = BoxInputs.SAMPLE
        val m = Units.METRIC
        assertEquals("2 350", boxText(BoxValue.ALTITUDE, i, m).value)
        assertEquals("m", boxText(BoxValue.ALTITUDE, i, m).unit)
        val ft = Units(altUnit = AltUnit.FT)
        assertEquals("ft", boxText(BoxValue.ALTITUDE, i, ft).unit)
        assertEquals("+2.1", boxText(BoxValue.CLIMB, i, m).value)
        assertEquals("8.4", boxText(BoxValue.GLIDE, i, m).value)
        assertEquals("01:32:00", boxText(BoxValue.FLIGHT_TIME, i, m).value)
        assertEquals("64", boxText(BoxValue.BATTERY, i, m).value)
        assertEquals("about 4 h 12 left", boxText(BoxValue.BATTERY, i, m).note)
        assertEquals("Auto", boxText(BoxValue.ALTIMETER, i, m).value)
    }

    @Test fun missingValuesShowADash() {
        val none = BoxInputs()
        val m = Units.METRIC
        assertEquals("—", boxText(BoxValue.BATTERY, none, m).value)
        assertEquals("—", boxText(BoxValue.ALTITUDE, none, m).value)
        assertEquals("—", boxText(BoxValue.AGL, none, m).value)
        assertEquals("—", boxText(BoxValue.GOAL_DIST, none, m).value)
        assertEquals("no goal set", boxText(BoxValue.GOAL_DIST, none, m).note)
        assertEquals("—", boxText(BoxValue.NEXT_TP, none, m).value)
        assertEquals("—", boxText(BoxValue.ALTIMETER, none, m).value)
        assertEquals("circle once", boxText(BoxValue.WIND, none, m).note)
        // Every box has text with no inputs at all.
        BoxValue.entries.forEach { assertTrue(boxText(it, none, m).value.isNotEmpty()) }
        assertEquals("charging", boxText(BoxValue.BATTERY, BoxInputs(battery = BatteryNow(40, true)), m).note)
    }
}
