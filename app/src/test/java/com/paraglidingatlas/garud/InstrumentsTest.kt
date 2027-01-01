package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.BoxValue
import com.paraglidingatlas.garud.data.DialMaths
import com.paraglidingatlas.garud.data.FlightPagesCodec
import com.paraglidingatlas.garud.data.FlightPagesSetup
import com.paraglidingatlas.garud.data.PageBox
import com.paraglidingatlas.garud.data.PageGrid
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.RingMaths
import com.paraglidingatlas.garud.data.WindSide
import com.paraglidingatlas.garud.ui.BoxInputs
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.boxText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// The wind and direction ring and the speed dial.
class InstrumentsTest {

    @Test fun windIsNamedByWhereItHitsThePilot() {
        assertEquals(WindSide.HEAD, RingMaths.windSide(20.0, 20.0))
        assertEquals(WindSide.HEAD, RingMaths.windSide(350.0, 30.0))
        assertEquals(WindSide.TAIL, RingMaths.windSide(200.0, 20.0))
        assertEquals(WindSide.LEFT, RingMaths.windSide(290.0, 20.0))
        assertEquals(WindSide.RIGHT, RingMaths.windSide(110.0, 20.0))
        assertEquals(WindSide.LEFT, RingMaths.windSide(300.0, 10.0)) // across north
        assertEquals(-90.0, RingMaths.relative(290.0, 20.0), 1e-9)
        assertEquals(180.0, kotlin.math.abs(RingMaths.relative(200.0, 20.0)), 1e-9)
    }

    @Test fun theTrackIsTheNewestKnownOne() {
        assertNull(RingMaths.lastTrack(listOf(null, null)))
        assertEquals(40.0, RingMaths.lastTrack(listOf(10f, 40f, null))!!, 1e-9)
    }

    @Test fun theDialRunsFromLeftToRight() {
        assertEquals(-DialMaths.HALF_SWEEP, DialMaths.angle(0.0), 1e-9)
        assertEquals(0.0, DialMaths.angle(DialMaths.MAX_KMH / 2), 1e-9)
        assertEquals(DialMaths.HALF_SWEEP, DialMaths.angle(95.0), 1e-9) // past the end stays at the end
        assertEquals(-DialMaths.HALF_SWEEP, DialMaths.angle(-3.0), 1e-9)
        assertEquals(0, DialMaths.lit(3.0))
        assertEquals(6, DialMaths.lit(23.0))
        assertEquals(DialMaths.SEGMENTS, DialMaths.lit(120.0))
    }

    @Test fun slowOnlyInTheAirWithAnAirspeed() {
        assertTrue(DialMaths.slow(22.0, flying = true))
        assertFalse(DialMaths.slow(24.0, flying = true))
        assertFalse(DialMaths.slow(5.0, flying = false)) // standing on launch
        assertFalse(DialMaths.slow(null, flying = true)) // no wind yet: ground speed alone says nothing
    }

    @Test fun anInstrumentIsAddedBigWhenThePageHasRoom() {
        assertEquals(PageBox(BoxValue.RING, wide = true, height = PageBox.TALL), PageGrid.toAdd(emptyList(), BoxValue.RING))
        val threeRows = List(6) { PageBox(BoxValue.ALTITUDE) }
        assertEquals(PageBox(BoxValue.SPEED_DIAL, wide = true), PageGrid.toAdd(threeRows, BoxValue.SPEED_DIAL))
        assertEquals(PageBox(BoxValue.ALTITUDE), PageGrid.toAdd(emptyList(), BoxValue.ALTITUDE)) // plain boxes as before
        assertTrue(BoxValue.RING.drawn && BoxValue.SPEED_DIAL.drawn && !BoxValue.WIND.drawn)
    }

    @Test fun aPageWithTheInstrumentsIsSavedAndReadBack() {
        val boxes = listOf(PageBox(BoxValue.RING, wide = true, height = PageBox.TALL), PageBox(BoxValue.SPEED_DIAL, wide = true, height = PageBox.TALL))
        val setup = FlightPagesSetup().let { it.copy(boxes = listOf(boxes) + it.boxes.drop(1)) }
        assertEquals(boxes, FlightPagesCodec.decode(FlightPagesCodec.encode(setup)).boxes[0])
    }

    @Test fun aScreenReaderHearsTheInstruments() {
        val u = Units(Prefs())
        val ring = boxText(BoxValue.RING, BoxInputs.SAMPLE, u)
        assertEquals("+2.1", ring.value)
        assertTrue(ring.note!!.startsWith("wind 14 km/h from"))
        assertEquals("35", boxText(BoxValue.SPEED_DIAL, BoxInputs.SAMPLE, u).value)
        assertNull(boxText(BoxValue.SPEED_DIAL, BoxInputs(), u).note)
    }
}

// Step 3: the plain boxes.
class PlainBoxesTest {
    private val u = Units()
    private fun wind(east: Double, north: Double, at: Long) = com.paraglidingatlas.garud.data.Wind(east, north, at)

    @Test fun theTallyKeepsTheHighestPointAndTheThermalGain() {
        val t = com.paraglidingatlas.garud.data.FlightTally()
        val glide = com.paraglidingatlas.garud.data.FlightPhase.GLIDING
        val climb = com.paraglidingatlas.garud.data.FlightPhase.CLIMBING
        var now = t.onFix(0, 1000.0, glide, null)
        assertNull(now.gainM); assertNull(now.lastGainM)
        for (k in 1..10) now = t.onFix(k * 1000L, 1000.0 - k, glide, null)          // sinks to 990
        for (k in 1..60) now = t.onFix((10 + k) * 1000L, 990.0 + k * 2, climb, null) // circling up to 1110
        assertTrue(now.inThermal)
        // Entered at the lowest of the last seconds, not where circling was noticed.
        assertEquals(120.0, now.gainM!!, 3.0)
        now = t.onFix(71_000, 1105.0, glide, null)
        assertNull(now.gainM)
        assertEquals(115.0, now.lastGainM!!, 3.0)
        assertEquals(1110.0, now.maxAltM!!, 0.01)
        // One height every five seconds.
        assertEquals(15, now.heights.size)
        t.reset()
        assertEquals(1, t.onFix(0, 500.0, glide, null).heights.size)
    }

    @Test fun windIsKeptByHeightHighestFirst() {
        val t = com.paraglidingatlas.garud.data.FlightTally()
        val c = com.paraglidingatlas.garud.data.FlightPhase.CLIMBING
        t.onFix(0, 1250.0, c, wind(3.0, 0.0, 1))       // blows east, so from the west
        t.onFix(1000, 1260.0, c, wind(3.0, 0.0, 1))    // the same measurement: not counted twice
        val now = t.onFix(2000, 1650.0, c, wind(0.0, -5.0, 2)) // blows south, so from the north
        assertEquals(listOf(1600, 1200), now.winds.map { it.floorM })
        assertEquals(5.0, now.winds[0].speed, 0.01); assertEquals(0.0, now.winds[0].fromDeg % 360.0, 0.01)
        assertEquals(270.0, now.winds[1].fromDeg, 0.01)
        assertEquals(u.speed(5.0), boxText(BoxValue.WIND_HEIGHT, BoxInputs(tally = now), u).value)
    }

    @Test fun theNewBoxesSayWhatTheyCannotShow() {
        val none = BoxInputs()
        for (v in listOf(BoxValue.SUNSET, BoxValue.MAX_ALT, BoxValue.THERMAL_GAIN, BoxValue.FLIGHT_LEVEL, BoxValue.TRACK, BoxValue.XC_SPEED,
            BoxValue.TP_ARRIVAL, BoxValue.TP_GLIDE, BoxValue.WIND_HEIGHT, BoxValue.ALT_GRAPH, BoxValue.SIDE_VIEW)) {
            assertEquals(v.name, "—", boxText(v, none, u).value)
            assertTrue(v.name, boxText(v, BoxInputs.SAMPLE, u).value != "—")
        }
        assertEquals("FL079", boxText(BoxValue.FLIGHT_LEVEL, BoxInputs.SAMPLE, u).value)
        assertEquals("020°", boxText(BoxValue.TRACK, BoxInputs.SAMPLE, u).value)
        assertEquals("+340", boxText(BoxValue.THERMAL_GAIN, BoxInputs.SAMPLE, u).value)
        assertEquals("in 2 h 10", boxText(BoxValue.SUNSET, BoxInputs.SAMPLE, u).note)
    }

    @Test fun sunsetWarnsInTheLastHalfHour() {
        val now = 1_766_500_000_000
        assertEquals(com.paraglidingatlas.garud.ui.BoxTone.WARN, boxText(BoxValue.SUNSET, BoxInputs(clockMs = now, sunsetMs = now + 20 * 60_000), u).tone)
        assertEquals(com.paraglidingatlas.garud.ui.BoxTone.NORMAL, boxText(BoxValue.SUNSET, BoxInputs(clockMs = now, sunsetMs = now + 90 * 60_000), u).tone)
    }

    @Test fun theSideViewFindsWhereTheGlideMeetsTheGround() {
        val flat = com.paraglidingatlas.garud.data.SideView(5000.0, List(26) { 1000.0 })
        // 500 m over flat ground at 10 : 1 for 5 km: 500 m lost, so the line just reaches the ground at the far end.
        val i = BoxInputs(hasFix = true, altM = 1500.0, side = flat, slope = 0.1)
        assertEquals(0.0, com.paraglidingatlas.garud.ui.SideMaths.clearanceM(i)!!, 0.01)
        // Not sinking: the line is level.
        assertEquals(500.0, com.paraglidingatlas.garud.ui.SideMaths.clearanceM(BoxInputs(hasFix = true, altM = 1500.0, side = flat))!!, 0.01)
        assertNull(com.paraglidingatlas.garud.ui.SideMaths.clearanceM(BoxInputs(hasFix = true, altM = 1500.0)))
        val p = com.paraglidingatlas.garud.data.SideView.ahead(60.0, 10.0, 90.0, 5000.0)
        assertEquals(60.0, p[0], 1e-6); assertEquals(10.0 + 5000.0 / (111_320.0 * Math.cos(Math.toRadians(60.0))), p[1], 1e-6)
    }

    @Test fun aChartBoxIsAddedAsAWholeRow() {
        assertEquals(PageBox(BoxValue.ALT_GRAPH, wide = true), PageGrid.toAdd(emptyList(), BoxValue.ALT_GRAPH))
        assertTrue(BoxValue.SIDE_VIEW.chart && !BoxValue.SIDE_VIEW.drawn && !BoxValue.SUNSET.chart)
        // Every box has its own id, so a saved page never reads as another box.
        assertEquals(BoxValue.entries.size, BoxValue.entries.map { it.id }.toSet().size)
    }
}

// Step 2: the three vario sounds and the "near a thermal" tone.
class VarioSoundsTest {
    private val tone = com.paraglidingatlas.garud.record.VarioTone
    private val styles = com.paraglidingatlas.garud.record.VarioTone.Style.entries

    @Test fun everySoundFollowsTheSameRules() {
        for (s in styles) {
            assertNull(s.id, tone.of(0f, s)); assertNull(s.id, tone.of(-2.4f, s))
            val weak = tone.of(0.5f, s)!!; val strong = tone.of(4f, s)!!
            assertTrue(s.id, strong.freqHz > weak.freqHz && strong.periodS < weak.periodS)
            // Strong sink sounds the same in all three: it is a warning, not a taste.
            assertEquals(tone.of(-3.5f)!!, tone.of(-3.5f, s)!!)
        }
        assertEquals(tone.of(2f)!!, tone.of(2f, com.paraglidingatlas.garud.record.VarioTone.Style.CLASSIC)!!)
        assertTrue(tone.of(1f, styles[1])!!.freqHz < tone.of(1f, styles[0])!!.freqHz && tone.of(1f, styles[2])!!.freqHz > tone.of(1f, styles[0])!!.freqHz)
        assertEquals(com.paraglidingatlas.garud.record.VarioTone.Style.CLASSIC, com.paraglidingatlas.garud.record.VarioTone.Style.of("gone"))
    }

    @Test fun nearAThermalOnlyOnAGlideInRisingAir() {
        assertNull(tone.near(-1.1f, true))   // the glider's own sink: still air
        val t = tone.near(-0.3f, true)!!
        assertTrue(t.gain < 1f && t.duty < 0.2f && t.freqHz < 400f)
        assertNull(tone.near(-0.3f, false))  // circling or on the ground
        assertNull(tone.near(0.2f, true))    // a climb: the beeps take over
    }

    @Test fun theChoiceIsStored() {
        val p = Prefs(varioStyle = "sharp", nearThermal = true)
        val back = Prefs.fromMap(p.toMap())
        assertEquals("sharp", back.varioStyle); assertTrue(back.nearThermal)
        assertEquals("classic", Prefs().varioStyle); assertFalse(Prefs().nearThermal)
    }
}

// Step 4: the last thermals on the map and the automatic actions.
class Step4Test {
    private val spots = com.paraglidingatlas.garud.data.ThermalSpots
    private fun spot(t: Long, gain: Double = 300.0, east: Double = 0.0, north: Double = 0.0) =
        com.paraglidingatlas.garud.data.ThermalSpot(t, 46.0, 8.0, 2.0, gain, east, north)

    @Test fun onlyRealThermalsAreKeptAndOnlyTheLastEight() {
        var all = emptyList<com.paraglidingatlas.garud.data.ThermalSpot>()
        all = spots.add(all, spot(0, gain = 20.0))
        assertTrue(all.isEmpty())
        for (k in 1..10) all = spots.add(all, spot(k * 1000L))
        assertEquals(8, all.size); assertEquals(3000L, all.first().t)
        assertEquals(1, spots.shown(listOf(spot(0), spot(40 * 60_000L)), 41 * 60_000L).size)
    }

    @Test fun aThermalDriftsWithItsWindButNotForEver() {
        val s = spot(0, east = 5.0) // 5 m/s towards the east
        val at = spots.at(s, 100_000) // 500 m on
        assertEquals(46.0, at[0], 1e-9)
        assertEquals(500.0, (at[1] - 8.0) * 111_320.0 * Math.cos(Math.toRadians(46.0)), 1.0)
        val far = spots.at(s, 3_600_000)
        assertEquals(spots.MAX_DRIFT_M, (far[1] - 8.0) * 111_320.0 * Math.cos(Math.toRadians(46.0)), 1.0)
        assertEquals(1f, spots.strength(s, 0), 0.001f); assertEquals(0.25f, spots.strength(s, spots.MAX_AGE_MS), 0.001f)
    }

    @Test fun takingTheStartOpensTheTaskPage() {
        val task = com.paraglidingatlas.garud.data.FlightPage.TASK.code
        val glide = com.paraglidingatlas.garud.data.FlightPage.GLIDE.code
        assertEquals(task, com.paraglidingatlas.garud.data.AutoPage.onStart(glide, listOf(glide, task)))
        assertNull(com.paraglidingatlas.garud.data.AutoPage.onStart(task, listOf(glide, task)))
        assertNull(com.paraglidingatlas.garud.data.AutoPage.onStart(glide, listOf(glide)))
        assertTrue(Prefs.fromMap(Prefs(dimOnGlide = true).toMap()).dimOnGlide); assertFalse(Prefs().dimOnGlide)
    }
}

// Step 11: the kk7 hotspot layer.
class HotspotsTest {
    @Test fun rowsAreCountedFromTheSouth() {
        // Checked against the live service on 1 Jan 2027: this is the tile over central Switzerland.
        assertEquals("https://thermal.kk7.ch/tiles/thermals_all_all/10/536/663.png?src=garud", com.paraglidingatlas.garud.data.Hotspots.url(10, 536, 360))
        assertEquals("https://thermal.kk7.ch/tiles/thermals_all_all/0/0/0.png?src=garud", com.paraglidingatlas.garud.data.Hotspots.url(0, 0, 0))
        assertTrue(Prefs.fromMap(Prefs(hotspots = true).toMap()).hotspots); assertFalse(Prefs().hotspots)
    }
}
