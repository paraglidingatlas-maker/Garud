package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightExtras
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightMeta
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.TerrainSource
import com.paraglidingatlas.garud.game.GeoidSource
import com.paraglidingatlas.garud.game.Plausible
import com.paraglidingatlas.garud.game.SegmentCache
import com.paraglidingatlas.garud.game.SegmentCheck
import com.paraglidingatlas.garud.ui.CutRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** G0, E4: plausible segments, the logbook airtime and the pilot's cut. */
class G0PlausibleTest {
    @get:Rule
    val tmp = TemporaryFolder()

    companion object {
        const val T0 = 1_766_570_000_000L
        /** Degrees of latitude per metre. */
        const val DEG = 1.0 / 111_195.0

        /**
         * [seconds] fixes, one a second, from [t], going north at [speedKmh], height changing by [climbMs] each second.
         * [baro] adds a barometer height 20 m under GPS.
         */
        fun leg(t: Long, seconds: Int, lat: Double, alt: Double, speedKmh: Double, climbMs: Double, baro: Boolean = true): List<Sample> =
            (0 until seconds).map { i ->
                val a = alt + climbMs * i
                Sample(t + i * 1000L, lat + i * speedKmh / 3.6 * DEG, 35.5, a, if (baro) a - 20 else null, (speedKmh / 3.6).toFloat(), climbMs.toFloat(), null)
            }

        /** A circling climb: a small circle at walking ground speed, rising [climbMs]. */
        fun circling(t: Long, seconds: Int, lat: Double, alt: Double, climbMs: Double): List<Sample> = (0 until seconds).map { i ->
            val a = Math.toRadians(i * 12.0)
            val h = alt + climbMs * i
            Sample(t + i * 1000L, lat + 40 * DEG * kotlin.math.sin(a), 35.5 + 40 * DEG * kotlin.math.cos(a), h, h - 20, 9f, climbMs.toFloat(), null)
        }

        fun after(s: List<Sample>) = s.last().t + 1000
    }

    /** Ground everywhere at [groundM]. */
    private fun flat(groundM: Double) = TerrainSource { _, _ -> groundM }
    /** The geoid everywhere at [m] (ellipsoid minus sea level). */
    private fun geoid(m: Double = 0.0) = GeoidSource { _, _ -> m }

    /** A 20 min glide from 2000 m, landing, then a 15 min drive at 70 km/h on the valley road (1000 m). */
    private fun flightThenDrive(): Pair<List<Sample>, List<FlightEvent>> {
        val flight = leg(T0, 1200, 0.60, 2000.0, 30.0, -0.8)
        val ground = leg(after(flight), 120, flight.last().lat, 1010.0, 0.0, 0.0)
        val drive = leg(after(ground), 900, ground.last().lat, 1005.0, 70.0, 0.0)
        val all = flight + ground + drive
        val events = listOf(
            FlightEvent.TakeOff(T0), FlightEvent.Landing(flight.last().t),
            FlightEvent.TakeOff(drive.first().t + 10_000), FlightEvent.Landing(drive.last().t)
        )
        return all to events
    }

    @Test
    fun aDriveAfterLandingIsNotAFlightWhenTerrainIsSaved() {
        val (s, e) = flightThenDrive()
        val segs = Plausible.segments(s, e, flat(1000.0), geoid())
        assertEquals(2, segs.size)
        assertEquals(SegmentCheck.FLOWN, segs[0].check)
        assertEquals(SegmentCheck.ROAD_TERRAIN, segs[1].check)
        assertFalse(segs[1].countsForLogbook)
        assertFalse(segs[1].countsForGame)
        // Without terrain the drive at 70 km/h cannot be told from a glide: it counts (05, section 1.7).
        assertEquals(SegmentCheck.FLOWN, Plausible.segments(s, e, null)[1].check)
        // Nor without the geoid: GPS height is not a sea level height.
        assertEquals(SegmentCheck.FLOWN, Plausible.segments(s, e, flat(1000.0), null)[1].check)
    }

    @Test
    fun airtimeOfAFlightWithADriveIsTheFlownPartOnly() {
        val (s, e) = flightThenDrive()
        val segs = Plausible.segments(s, e, flat(1000.0), geoid())
        assertEquals(1199L, Plausible.airtimeS(segs))
        assertEquals(1199L, Plausible.gameAirtimeS(segs))
    }

    @Test
    fun aFastDriveIsARoadEvenWithoutTerrain() {
        val drive = leg(T0, 600, 0.6, 1500.0, 120.0, -0.2)
        val segs = Plausible.segments(drive, listOf(FlightEvent.TakeOff(T0), FlightEvent.Landing(drive.last().t)))
        assertEquals(SegmentCheck.ROAD_SPEED, segs.single().check)
    }

    @Test
    fun aDownwindGlideAt75KmhIsFlown() {
        val glide = leg(T0, 900, 0.6, 2500.0, 75.0, -1.2)
        val segs = Plausible.segments(glide, listOf(FlightEvent.TakeOff(T0), FlightEvent.Landing(glide.last().t)), flat(1000.0), geoid())
        assertEquals(SegmentCheck.FLOWN, segs.single().check)
    }

    @Test
    fun aRideUpIsNotAFlight() {
        // A cable car: 8 minutes, 400 m up, never down.
        val ride = leg(T0, 480, 0.6, 1000.0, 10.0, 0.85)
        val segs = Plausible.segments(ride, listOf(FlightEvent.TakeOff(T0), FlightEvent.Landing(ride.last().t)))
        assertEquals(SegmentCheck.RIDE, segs.single().check)
        // Review fix: the game leaves a ride up out; the logbook keeps it (only a road drive is left out there).
        assertFalse(segs.single().countsForGame)
        assertTrue(segs.single().countsForLogbook)
        assertEquals(segs.single().durationS, Plausible.airtimeS(segs))
        assertEquals(0L, Plausible.gameAirtimeS(segs))
    }

    @Test
    fun aShortHopIsNotAFlight() {
        val hop = leg(T0, 120, 0.6, 1100.0, 25.0, -1.0)
        assertEquals(SegmentCheck.SHORT, Plausible.segments(hop, listOf(FlightEvent.TakeOff(T0), FlightEvent.Landing(hop.last().t))).single().check)
        // Long enough but neither 50 m of height nor 1 km of track: a pilot kiting on the slope.
        val kite = leg(T0, 600, 0.6, 1100.0, 1.0, 0.0)
        val k = Plausible.segments(kite, listOf(FlightEvent.TakeOff(T0), FlightEvent.Landing(kite.last().t)), flat(1100.0), geoid()).single()
        assertEquals(SegmentCheck.SHORT, k.check)
        // Review fix: a training hop keeps its logbook airtime.
        assertTrue(k.countsForLogbook)
        assertFalse(k.countsForGame)
    }

    @Test
    fun aFortyMinuteSoarWithATopLandingKeepsItsLogbookAirtime() {
        // Ridge soaring for 40 min: climbs 150 m in 20 min, wanders within 30 m, top lands 120 m above take-off.
        val s = (0 until 2400).map { i ->
            val alt = 1000.0 + minOf(i / 8.0, 150.0) - (if (i > 1200) 30.0 * ((i / 60) % 2) else 0.0)
            val a = if (i > 2340) 1120.0 else alt
            Sample(T0 + i * 1000L, 0.6 + (i % 200) * 0.00002, 35.5, a, a, 8f, 0f, null)
        }
        val e = listOf(FlightEvent.TakeOff(s.first().t), FlightEvent.Landing(s.last().t))
        val seg = Plausible.segments(s, e, flat(1000.0), geoid()).single()
        assertTrue(seg.countsForLogbook)
        assertEquals(2399L, Plausible.airtimeS(listOf(seg)))
    }

    @Test
    fun aTopLandingAndRelaunchGiveTwoFlownSegments() {
        val first = circling(T0, 600, 0.6, 1500.0, 1.0) + leg(T0 + 600_000, 300, 0.6, 2100.0, 30.0, -1.5)
        val top = leg(after(first), 300, first.last().lat, 1650.0, 0.0, 0.0)
        val second = leg(after(top), 900, top.last().lat, 1650.0, 32.0, -0.6)
        val all = first + top + second
        val e = listOf(FlightEvent.TakeOff(T0), FlightEvent.ThermalEntered(T0 + 30_000, 1.0), FlightEvent.Landing(first.last().t),
            FlightEvent.TakeOff(second.first().t), FlightEvent.Landing(second.last().t))
        val segs = Plausible.segments(all, e, flat(1000.0))
        assertEquals(listOf(SegmentCheck.FLOWN, SegmentCheck.FLOWN), segs.map { it.check })
        assertEquals((first.last().t - T0 + second.last().t - second.first().t).toDouble(), Plausible.airtimeS(segs) * 1000.0, 2000.0)
    }

    @Test
    fun aThermalProtectsLowFastFlyingFromTheRoadTest() {
        // 20 m over the terrain at 70 km/h for 10 minutes (a strong-wind run along a ridge) with a thermal in it: flown.
        val ridge = leg(T0, 600, 0.6, 1020.0, 70.0, 0.0)
        val e = listOf(FlightEvent.TakeOff(T0), FlightEvent.ThermalEntered(T0 + 100_000, 0.5), FlightEvent.Landing(ridge.last().t))
        assertEquals(SegmentCheck.FLOWN, Plausible.segments(ridge, e, flat(1000.0), geoid()).single().check)
        assertEquals(SegmentCheck.ROAD_TERRAIN, Plausible.segments(ridge, e.filter { it !is FlightEvent.ThermalEntered }, flat(1000.0), geoid()).single().check)
    }

    @Test
    fun lowRidgeSoaringMostlyUnder60KmhIsNeverARoad() {
        // Review fix: 20 m over a ridge at 25 km/h for 10 minutes, no thermal: low over the terrain, but never a road.
        val ridge = leg(T0, 600, 0.6, 1020.0, 25.0, 0.0)
        val e = listOf(FlightEvent.TakeOff(T0), FlightEvent.Landing(ridge.last().t))
        assertEquals(SegmentCheck.FLOWN, Plausible.segments(ridge, e, flat(1000.0), geoid()).single().check)
        assertEquals(0.0, Plausible.fastShare(ridge), 0.0)
    }

    @Test
    fun theTerrainTestUsesTheSeaLevelHeight() {
        // Review fix: 80 m over a coast at sea level, at 70 km/h, where GPS's ellipsoid height is 90 m under sea level
        // (as in south India). Sea level height 80 m: flown. Taken as it comes (no geoid correction), it would be -10 m.
        val run = (0 until 900).map { i -> Sample(T0 + i * 1000L, 0.6 + i * 70 / 3.6 * DEG, 35.5, 80.0 - 90.0, null, (70 / 3.6).toFloat(), 0f, null) }
        val e = listOf(FlightEvent.TakeOff(T0), FlightEvent.Landing(run.last().t))
        assertEquals(SegmentCheck.FLOWN, Plausible.segments(run, e, flat(0.0), geoid(-90.0)).single().check)
        assertEquals(SegmentCheck.ROAD_TERRAIN, Plausible.segments(run, e, flat(0.0), geoid(0.0)).single().check)
    }

    @Test
    fun theRoadSpeedTestNeedsAMinuteWithoutABreak() {
        // Review fix: GPS speed spikes on a 5 h cross-country add up to more than a minute, but never last one.
        val xc = (0 until 18000).map { i -> Sample(T0 + i * 1000L, 0.6 + i * 0.0001, 35.5, 1500.0 + (i % 600), 1500.0 + (i % 600), if (i % 1000 == 500) 40f else 12f, 0f, null) }
        val e = listOf(FlightEvent.TakeOff(T0), FlightEvent.Landing(xc.last().t))
        assertEquals(SegmentCheck.FLOWN, Plausible.segments(xc, e).single().check)
        // 50 s fast, 2 s slower, 50 s fast: no stretch of a minute.
        val broken = leg(T0, 50, 0.6, 1500.0, 120.0, 0.0) + leg(T0 + 50_000, 2, 0.6, 1500.0, 100.0, 0.0) + leg(T0 + 52_000, 50, 0.6, 1500.0, 120.0, 0.0)
        assertEquals(49.0, Plausible.longestFastS(broken), 0.0)
        val fast = leg(T0, 61, 0.6, 1500.0, 120.0, 0.0)
        assertEquals(60.0, Plausible.longestFastS(fast), 0.0)
        // Never in a segment with a thermal event.
        val drive = leg(T0, 600, 0.6, 1500.0, 120.0, -0.2)
        val withThermal = listOf(FlightEvent.TakeOff(T0), FlightEvent.ThermalEntered(T0 + 5_000, 1.0), FlightEvent.Landing(drive.last().t))
        assertEquals(SegmentCheck.FLOWN, Plausible.segments(drive, withThermal).single().check)
    }

    @Test
    fun terrainUnderTooFewPointsIsNotUsed() {
        val drive = leg(T0, 600, 0.6, 1005.0, 50.0, 0.0)
        var n = 0
        val patchy = TerrainSource { _, _ -> if (n++ % 4 == 0) 1000.0 else null }
        assertNull(Plausible.lowShare(drive, patchy, geoid()))
        assertEquals(1.0, Plausible.lowShare(drive, flat(1000.0), geoid())!!, 0.0)
        assertNull(Plausible.lowShare(drive, flat(1000.0)) { _, _ -> null })
    }

    @Test
    fun pairsMatchTheGearAirtime() {
        val e = listOf(FlightEvent.TakeOff(1000), FlightEvent.TakeOff(2000), FlightEvent.Landing(5000), FlightEvent.Landing(6000), FlightEvent.TakeOff(8000))
        assertEquals(listOf(1000L to 5000L, 8000L to 9000L), Plausible.pairs(e, 9000))
    }

    @Test
    fun withoutTakeOffEventsTheWholeRecordingIsOneSegment() {
        val glide = leg(T0, 900, 0.6, 2500.0, 30.0, -1.2)
        val segs = Plausible.segments(glide, emptyList())
        assertEquals(1, segs.size)
        assertTrue(segs[0].countsForGame)
        assertFalse(Plausible.hasTakeOff(emptyList()))
    }

    private fun writeFlight(name: String, samples: List<Sample>, events: List<FlightEvent>): File {
        val dir = File(tmp.root, "flights/$name")
        FlightFiles.write(dir, name, samples, emptyList(), FlightExtras(events = events), FlightMeta())
        return dir
    }

    @Test
    fun logbookAirtimeLeavesTheDriveOut() {
        val (s, e) = flightThenDrive()
        writeFlight("20261224-090000", s, e)
        val entry = LogbookIndex.build(File(tmp.root, "flights"), emptyList(), emptyList(), flat(1000.0), geoid()).single()
        assertEquals(1199L, entry.airtimeS)
        LogbookIndex.clear()
    }

    @Test
    fun logbookAirtimeIsReadAgainOnceTerrainIsSaved() {
        // Review fix: the logbook's stamp holds whether terrain is saved at the take-off, so the airtime refreshes.
        LogbookIndex.clear()
        val (s, e) = flightThenDrive()
        writeFlight("20261224-091000", s, e)
        val root = File(tmp.root, "flights")
        val before = LogbookIndex.build(root, emptyList(), emptyList(), null, geoid()).single()
        assertTrue(before.airtimeS > 1199L)
        assertEquals(1199L, LogbookIndex.build(root, emptyList(), emptyList(), flat(1000.0), geoid()).single().airtimeS)
        LogbookIndex.clear()
    }

    @Test
    fun segmentCacheIsKeptAndRedoneAfterACut() {
        val (s, e) = flightThenDrive()
        val dir = writeFlight("20261224-100000", s, e)
        val r = SegmentCache.load(dir, null)!!
        assertTrue(r.hasEvents)
        assertTrue(File(dir, FlightFiles.SEGMENTS).exists())
        assertEquals(r, SegmentCache.load(dir, null))
        // Terrain saved later: worked out again.
        assertEquals(SegmentCheck.ROAD_TERRAIN, SegmentCache.load(dir, flat(1000.0), geoid())!!.segments[1].check)
        // Cut at the landing: the drive is gone.
        assertTrue(FlightFiles.writeCut(dir, e[1].t))
        assertEquals(1, SegmentCache.load(dir, null)!!.segments.size)
    }

    @Test
    fun theCutAppliesOnLoadAndUndoRestores() {
        val (s, e) = flightThenDrive()
        val dir = writeFlight("20261224-110000", s, e)
        val whole = FlightFiles.read(dir)!!
        val cutAt = e[1].t + 60_000
        assertTrue(FlightFiles.writeCut(dir, cutAt))
        val cut = FlightFiles.read(dir)!!
        assertTrue(cut.samples.all { it.t <= cutAt })
        assertEquals(cut.samples.size, s.count { it.t <= cutAt })
        assertTrue(cut.summary.durationS < whole.summary.durationS)
        assertEquals(cut.summary, FlightFiles.readSummary(dir))
        assertEquals(listOf("takeoff", "landing"), cut.events.map { it.type })
        // The recorded files are untouched.
        assertEquals(s.size, FlightFiles.allSamplesOf(dir).size)
        FlightFiles.removeCut(dir)
        assertEquals(whole.summary, FlightFiles.read(dir)!!.summary)
        assertEquals(whole.samples.size, FlightFiles.read(dir)!!.samples.size)
        assertNull(FlightFiles.readCut(dir))
    }

    @Test
    fun aCutWhoseSummaryDoesNotReadIsSummarisedFromTheCutSamples() {
        // Review fix: never the whole recording's summary with the cut samples.
        val (s, e) = flightThenDrive()
        val dir = writeFlight("20261224-111000", s, e)
        val whole = FlightFiles.read(dir)!!
        val cutAt = e[1].t
        assertTrue(FlightFiles.writeCut(dir, cutAt))
        val good = FlightFiles.readSummary(dir)!!
        File(dir, FlightFiles.CUT).writeText("{\"version\":1,\"cutMs\":$cutAt,\"summary\":{\"broken\":true}}")
        val again = FlightFiles.readSummary(dir)!!
        assertEquals(good.durationS, again.durationS)
        assertTrue(again.durationS < whole.summary.durationS)
        assertEquals(again, FlightFiles.read(dir)!!.summary)
    }

    @Test
    fun aCutInTheAirClosesTheOpenTakeOff() {
        val e = listOf(FlightEvent.TakeOff(1000), FlightEvent.ThermalEntered(3000, 1.0), FlightEvent.Landing(9000))
        val c = FlightFiles.applyCut(e, 5000)
        assertEquals(FlightEvent.Landing(5000), c.last())
        assertEquals(3, c.size)
    }

    @Test
    fun aCutMustKeepSomethingAndLeaveSomethingOut() {
        val (s, e) = flightThenDrive()
        val dir = writeFlight("20261224-120000", s, e)
        assertFalse(FlightFiles.writeCut(dir, s.last().t))
        assertFalse(FlightFiles.writeCut(dir, s.first().t))
        assertNull(FlightFiles.readCut(dir))
        val times = s.map { it.t }
        assertFalse(CutRules.allowed(times, times.first() + 30_000))
        assertTrue(CutRules.allowed(times, e[1].t))
        assertFalse(CutRules.allowed(times, times.last()))
        assertEquals(times.last(), CutRules.timeAt(times, 1f))
        assertNotNull(CutRules.leftOut(times, e[1].t))
    }

    @Test
    fun theXcCacheIsDroppedByACut() {
        val (s, e) = flightThenDrive()
        val dir = writeFlight("20261224-130000", s, e)
        File(dir, FlightFiles.XC).writeText("{}")
        assertTrue(FlightFiles.writeCut(dir, e[1].t))
        assertFalse(File(dir, FlightFiles.XC).exists())
        File(dir, FlightFiles.XC).writeText("{}")
        FlightFiles.removeCut(dir)
        assertFalse(File(dir, FlightFiles.XC).exists())
    }
}
