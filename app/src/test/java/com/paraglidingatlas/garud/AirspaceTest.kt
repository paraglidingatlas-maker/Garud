package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Airspace
import com.paraglidingatlas.garud.data.AirspaceGeo
import com.paraglidingatlas.garud.data.AirspaceLimit
import com.paraglidingatlas.garud.data.AirspaceOptions
import com.paraglidingatlas.garud.data.AirspaceParser
import com.paraglidingatlas.garud.data.AirspaceRef
import com.paraglidingatlas.garud.data.AirspaceSession
import com.paraglidingatlas.garud.data.AirspaceTypes
import com.paraglidingatlas.garud.data.AirspaceUnit
import com.paraglidingatlas.garud.data.AirspaceVertical
import com.paraglidingatlas.garud.data.AirspaceWarner
import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.DistUnit
import com.paraglidingatlas.garud.data.Prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AirspaceTest {
    private fun sample(): String = javaClass.classLoader!!.getResource("openaip_oslo_sample.json")!!.readText()

    // ---------- parsing a saved OpenAIP response ----------

    @Test fun parsesTheOsloSample() {
        val p = AirspaceParser.page(sample())
        assertEquals(8, p.items.size)
        assertEquals(1, p.totalPages)
        val ctr = p.items.first { it.name == "GARDERMOEN CTR" }
        assertEquals(AirspaceTypes.CTR, ctr.type)
        assertEquals("D", ctr.classLabel)
        assertTrue(ctr.lower.isGround)
        assertEquals(AirspaceLimit(2500.0, AirspaceUnit.FT, AirspaceRef.MSL), ctr.upper)
        // The closing point of the ring is dropped.
        assertTrue(ctr.polygon.first()[0] != ctr.polygon.last()[0] || ctr.polygon.first()[1] != ctr.polygon.last()[1])
        val tma = p.items.first { it.name == "OSLO TMA" }
        assertEquals(AirspaceUnit.FL, tma.upper.unit)
        assertEquals(AirspaceRef.STD, tma.upper.ref)
        assertEquals("TMA · class C · 2500 ft to FL 215", tma.summary)
    }

    @Test fun skipsItemsWithoutPolygonOrLimits() {
        val json = """{"page":1,"totalPages":1,"items":[
            {"_id":"a","name":"No geometry","type":4,"icaoClass":3,"lowerLimit":{"value":0,"unit":1,"referenceDatum":0},"upperLimit":{"value":2500,"unit":1,"referenceDatum":1}},
            {"_id":"b","name":"No limits","type":4,"icaoClass":3,"geometry":{"type":"Polygon","coordinates":[[[10,60],[11,60],[11,61],[10,60]]]}},
            {"_id":"c","name":"Two points","type":4,"icaoClass":3,"geometry":{"type":"Polygon","coordinates":[[[10,60],[11,60],[10,60]]]},"lowerLimit":{"value":0,"unit":1,"referenceDatum":0},"upperLimit":{"value":2500,"unit":1,"referenceDatum":1}},
            {"_id":"d","name":"Good","type":4,"icaoClass":3,"geometry":{"type":"Polygon","coordinates":[[[10,60],[11,60],[11,61],[10,60]]]},"lowerLimit":{"value":0,"unit":1,"referenceDatum":0},"upperLimit":{"value":2500,"unit":7,"referenceDatum":1}}
        ]}"""
        // "d" has an unknown unit (7), so it is skipped too rather than guessed.
        assertEquals(0, AirspaceParser.page(json).items.size)
    }

    // ---------- heights ----------

    @Test fun flightLevelIsPressureAltitude() {
        val fl95 = AirspaceLimit(95.0, AirspaceUnit.FL, AirspaceRef.STD)
        assertEquals(2895.6, fl95.metres, 0.01)
        assertEquals(2895.6, fl95.mslM(null)!!, 0.01)
        assertEquals("FL 95", fl95.label())
        assertEquals("flight level 95", fl95.spoken(AltUnit.M))
    }

    @Test fun feetAndMetresAndGround() {
        val ft = AirspaceLimit(1500.0, AirspaceUnit.FT, AirspaceRef.MSL)
        assertEquals(457.2, ft.mslM(null)!!, 0.01)
        assertEquals("1500", ft.spoken(AltUnit.FT))
        assertEquals("460", ft.spoken(AltUnit.M))
        val agl = AirspaceLimit(1000.0, AirspaceUnit.FT, AirspaceRef.GND)
        assertNull("above ground needs terrain", agl.mslM(null))
        assertEquals(504.8, agl.mslM(200.0)!!, 0.01)
        assertEquals("300 above ground", agl.spoken(AltUnit.M))
        assertEquals(Double.NEGATIVE_INFINITY, AirspaceLimit.GROUND.mslM(null)!!, 0.0)
        assertEquals("Ground", AirspaceLimit.GROUND.label())
    }

    // ---------- geometry ----------

    /** A 10 km square centred on 60 N, 10 E. */
    private fun square(id: String = "sq", type: Int = AirspaceTypes.CTR, icao: Int = 3,
                       lower: AirspaceLimit = AirspaceLimit.GROUND,
                       upper: AirspaceLimit = AirspaceLimit(1500.0, AirspaceUnit.M, AirspaceRef.MSL)): Airspace {
        val dLat = 5_000 / 111_195.0
        val dLon = 5_000 / (111_195.0 * Math.cos(Math.toRadians(60.0)))
        return Airspace(id, "Test $id", type, icao, listOf(
            doubleArrayOf(60 - dLat, 10 - dLon), doubleArrayOf(60 - dLat, 10 + dLon),
            doubleArrayOf(60 + dLat, 10 + dLon), doubleArrayOf(60 + dLat, 10 - dLon)
        ), lower, upper)
    }

    /** A point [m] metres east of the square's centre. */
    private fun east(m: Double) = 10 + m / (111_195.0 * Math.cos(Math.toRadians(60.0)))

    @Test fun pointInPolygon() {
        val a = square()
        assertTrue(AirspaceGeo.inside(60.0, 10.0, a.polygon))
        assertTrue(AirspaceGeo.inside(60.0, east(4_900.0), a.polygon))
        assertFalse(AirspaceGeo.inside(60.0, east(5_100.0), a.polygon))
        assertFalse(AirspaceGeo.inside(61.0, 10.0, a.polygon))
    }

    @Test fun pointInTheRealGardermoenCtr() {
        val ctr = AirspaceParser.page(sample()).items.first { it.name == "GARDERMOEN CTR" }
        assertTrue("Oslo airport is in its CTR", AirspaceGeo.inside(60.1939, 11.1004, ctr.polygon))
        assertFalse("Oslo centre is not", AirspaceGeo.inside(59.9139, 10.7522, ctr.polygon))
    }

    @Test fun distanceToEdge() {
        val a = square()
        assertEquals(2_000.0, AirspaceGeo.distanceToEdgeM(60.0, east(7_000.0), a.polygon), 5.0)
        assertEquals(1_000.0, AirspaceGeo.distanceToEdgeM(60.0, east(4_000.0), a.polygon), 5.0)
        assertEquals(5_000.0, AirspaceGeo.distanceToEdgeM(60.0, 10.0, a.polygon), 5.0)
        assertTrue(AirspaceGeo.near(60.0, east(7_000.0), a, 2_100.0))
        assertFalse(AirspaceGeo.near(60.0, east(7_000.0), a, 1_900.0))
    }

    // ---------- warning rules ----------

    private val opts = AirspaceOptions(alt = AltUnit.M, dist = DistUnit.KM)

    /** Flies east to west along 60 N from [fromM] to [toM] metres east of the centre: one fix every 100 m, one a second. */
    private fun fly(w: AirspaceWarner, list: List<Airspace>, fromM: Double, toM: Double, alt: Double, t0: Long = 0): List<Pair<Long, String>> {
        val out = ArrayList<Pair<Long, String>>()
        var t = t0
        var x = fromM
        while (x >= toM) {
            for (a in w.onFix(t, 60.0, east(x), alt, 100.0, list, opts)) out += t to a.spoken
            x -= 100; t += 1_000
        }
        return out
    }

    @Test fun warnsOnceOnApproachThenInsideEvery60s() {
        val w = AirspaceWarner()
        val said = fly(w, listOf(square()), 10_000.0, -2_000.0, 800.0)
        val ahead = said.filter { it.second.startsWith("Airspace ahead") }
        assertEquals("once per approach", 1, ahead.size)
        assertEquals("Airspace ahead: Test sq, 1.9 kilometres, at your height, turn away", ahead[0].second)
        val inside = said.filter { it.second.startsWith("Inside airspace") }
        // Inside for 70 s (from 4.9 km east to 2 km west at 100 m/s): at entry and 60 s later.
        assertEquals(2, inside.size)
        assertEquals(60_000L, inside[1].first - inside[0].first)
    }

    @Test fun approachingAgainAfterLeavingWarnsAgain() {
        val w = AirspaceWarner()
        val first = fly(w, listOf(square()), 9_000.0, 6_000.0, 800.0)
        assertEquals(1, first.size)
        // Away beyond 2.5 km, then back.
        val away = fly(w, listOf(square()), 9_000.0, 8_000.0, 800.0, 10_000)
        assertTrue(away.isEmpty())
        val back = fly(w, listOf(square()), 7_500.0, 6_500.0, 800.0, 20_000)
        assertEquals(1, back.size)
    }

    @Test fun farAboveOrBelowDoesNotCount() {
        val w = AirspaceWarner()
        val high = square(lower = AirspaceLimit(2000.0, AirspaceUnit.M, AirspaceRef.MSL), upper = AirspaceLimit(3000.0, AirspaceUnit.M, AirspaceRef.MSL))
        assertTrue("1000 m under the floor", fly(w, listOf(high), 8_000.0, 0.0, 1000.0).isEmpty())
        val w2 = AirspaceWarner()
        val near = fly(w2, listOf(high), 8_000.0, 0.0, 1750.0)
        assertEquals(1, near.size)
        assertEquals("Airspace ahead: Test sq, 1.9 kilometres, base 2000", near[0].second)
    }

    @Test fun underTheFloorSaysAbove() {
        val w = AirspaceWarner()
        val tma = square(type = AirspaceTypes.TMA, icao = 2, lower = AirspaceLimit(1000.0, AirspaceUnit.M, AirspaceRef.MSL),
            upper = AirspaceLimit(95.0, AirspaceUnit.FL, AirspaceRef.STD))
        val said = w.onFix(0, 60.0, 10.0, 800.0, 100.0, listOf(tma), opts)
        assertEquals("Airspace above: Test sq, base 1000", said.single().spoken)
    }

    @Test fun groundBaseWithoutTerrainIsUnknownAndSaysAboveGround() {
        val w = AirspaceWarner()
        val a = square(lower = AirspaceLimit(300.0, AirspaceUnit.M, AirspaceRef.GND), upper = AirspaceLimit(2000.0, AirspaceUnit.M, AirspaceRef.MSL))
        val (v, _) = w.vertical(a, 500.0, null)
        assertEquals(AirspaceVertical.UNKNOWN, v)
        val said = w.onFix(0, 60.0, east(6_000.0), 500.0, null, listOf(a), opts)
        assertEquals("Airspace ahead: Test sq, 1.0 kilometres, base 300 above ground", said.single().spoken)
        // With terrain known (100 m), the base is 400 m and the pilot at 500 m is inside the band.
        assertEquals(AirspaceVertical.INSIDE, w.vertical(a, 500.0, 100.0).first)
    }

    @Test fun classEfgOnlyWhenAsked() {
        val e = square(type = AirspaceTypes.CTA, icao = 4)
        val rmzG = square(id = "rmz", type = AirspaceTypes.RMZ, icao = 6)
        val restricted = square(id = "r", type = AirspaceTypes.RESTRICTED, icao = 8)
        val other = square(id = "o", type = 28, icao = 8)
        assertFalse(AirspaceTypes.warned(e, includeEfg = false))
        assertTrue(AirspaceTypes.warned(e, includeEfg = true))
        assertTrue("RMZ and TMZ count in any class", AirspaceTypes.warned(rmzG, includeEfg = false))
        assertTrue(AirspaceTypes.warned(restricted, includeEfg = false))
        assertFalse("sport areas are drawn only", AirspaceTypes.warned(other, includeEfg = true))
        val w = AirspaceWarner()
        assertTrue(w.onFix(0, 60.0, 10.0, 500.0, 100.0, listOf(e, other), opts).isEmpty())
    }

    @Test fun insideComesFirstThenNearest() {
        val w = AirspaceWarner()
        val big = square(id = "big")
        val lat = 60.0
        val small = Airspace("small", "Small", AirspaceTypes.RESTRICTED, 8, listOf(
            doubleArrayOf(lat - 0.001, east(6_000.0)), doubleArrayOf(lat - 0.001, east(7_000.0)),
            doubleArrayOf(lat + 0.001, east(7_000.0)), doubleArrayOf(lat + 0.001, east(6_000.0))
        ), AirspaceLimit.GROUND, AirspaceLimit(1500.0, AirspaceUnit.M, AirspaceRef.MSL))
        val said = w.onFix(0, 60.0, east(4_500.0), 800.0, 100.0, listOf(small, big), opts)
        assertEquals(listOf("big", "small"), said.map { it.airspace.id })
        assertTrue(said[0].inside)
    }

    @Test fun milesAndAge() {
        assertEquals("1.2 mi" to "1.2 miles", AirspaceWarner.distanceWords(2_000.0, DistUnit.MI))
        assertEquals("under 100 m" to "under 100 metres", AirspaceWarner.distanceWords(50.0, DistUnit.KM))
        assertEquals(29, AirspaceWarner.ageDays(0, 29L * 86_400_000 + 5))
    }

    @Test fun settingsKeepTheNewFields() {
        val p = Prefs(openAipKey = "typed", airspaceWarn = false, airspaceEfg = true, terrainWarn = false)
        val back = Prefs.fromMap(p.toMap())
        assertEquals(p, back)
        val d = Prefs.fromMap(emptyMap<String, Any>())
        assertEquals("", d.openAipKey); assertTrue(d.airspaceWarn); assertFalse(d.airspaceEfg); assertTrue(d.terrainWarn)
        assertNotNull(d)
    }

    // ---------- one recording's own airspace (review fixes 1) ----------

    /** A saved area of 60 km around 60 N, 10 E: (lat, lon, radius). */
    private val area = listOf(doubleArrayOf(60.0, 10.0, 60_000.0))
    private fun north(m: Double) = 60 + m / 111_195.0

    @Test fun sessionKeepsItsOwnCopyAndReloadsAfter20km() {
        val s = AirspaceSession()
        assertTrue("nothing read yet", s.needsLoad(60.0, 10.0, 0))
        s.onLoaded(60.0, 10.0, 0, listOf(square()), area)
        assertEquals(listOf("sq"), s.items.map { it.id })
        assertFalse(s.needsLoad(north(15_000.0), 10.0, 1_000))
        assertTrue(s.needsLoad(north(21_000.0), 10.0, 1_000))
        // The warnings use the session's own list, whatever anyone else loads afterwards.
        val said = s.onFix(0, 60.0, east(6_500.0), 800.0, 100.0, opts)
        assertEquals(1, said.size)
    }

    @Test fun leavingTheSavedAreaIsSaidOnceEachTime() {
        val s = AirspaceSession()
        s.onLoaded(60.0, 10.0, 0, listOf(square()), area)
        assertNull("inside the area at the start", s.coverage(60.0, 10.0))
        assertNull(s.coverage(north(50_000.0), 10.0))
        assertEquals(AirspaceSession.Note.LEFT_AREA, s.coverage(north(56_000.0), 10.0))
        assertNull("said once", s.coverage(north(58_000.0), 10.0))
        assertNull("back inside: re-armed", s.coverage(north(40_000.0), 10.0))
        assertEquals(AirspaceSession.Note.LEFT_AREA, s.coverage(north(57_000.0), 10.0))
    }

    @Test fun noSavedAreaIsSaidAtTheStartAndRetried() {
        val s = AirspaceSession()
        s.onLoaded(60.0, 10.0, 0, null, emptyList())
        assertTrue(s.items.isEmpty())
        assertEquals(AirspaceSession.Note.NONE_SAVED, s.coverage(60.0, 10.0))
        assertNull(s.coverage(60.0, 10.0))
        assertFalse("not read again at once", s.needsLoad(60.0, 10.0, 60_000))
        assertTrue("read again every 2 minutes outside, in case an area was saved", s.needsLoad(60.0, 10.0, 120_000))
    }

    @Test fun takeOffForgetsApproachesSeenOnTheGround() {
        val s = AirspaceSession()
        s.onLoaded(60.0, 10.0, 0, listOf(square()), area)
        // Walking to launch near the boundary: the approach is used up on the ground.
        assertEquals(1, s.onFix(0, 60.0, east(6_500.0), 800.0, 100.0, opts).size)
        assertTrue(s.onFix(1_000, 60.0, east(6_400.0), 800.0, 100.0, opts).isEmpty())
        s.onTakeOff()
        val air = s.onFix(2_000, 60.0, east(6_300.0), 800.0, 100.0, opts)
        assertEquals("warns again in the air", 1, air.size)
        assertTrue(air[0].spoken.startsWith("Airspace ahead"))
    }
}
