package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.data.Polar
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.StfMaths
import com.paraglidingatlas.garud.data.StfVerdict
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.data.WindPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedToFlyTest {
    private val p = Polar.GENERIC

    // Hand-computed for the generic polar: sink(v) = 0.0021429 v² − 0.125 v + 2.80571 (km/h, m/s);
    // speed to fly = h + sqrt(h² + (b·h + c + mc + airmassSink) / a).
    @Test
    fun speedToFlyMatchesHandValuesForTheGenericPolar() {
        assertEquals(36.18, p.speedToFly(0.0, 0.0, 0.0), 0.05)
        assertEquals(42.14, p.speedToFly(1.0, 0.0, 0.0), 0.05)
        assertEquals(47.36, p.speedToFly(2.0, 0.0, 0.0), 0.05)
        assertEquals(42.14, p.speedToFly(0.0, 1.0, 0.0), 0.05)
        assertEquals(38.74, p.speedToFly(0.0, 0.0, 10.0), 0.05)
        assertEquals(34.64, p.speedToFly(0.0, 0.0, -10.0), 0.05)
    }

    @Test
    fun speedToFlyRisesWithMacCreadyAndSinkAndFallsWithTailwind() {
        val mcs = StfMaths.MC_CHOICES.map { p.speedToFly(it, 0.0, 0.0) }
        assertTrue(mcs.zipWithNext().all { (a, b) -> b > a })
        assertTrue(p.speedToFly(0.0, 1.5, 0.0) > p.speedToFly(0.0, 0.5, 0.0))
        assertTrue(p.speedToFly(1.0, 0.0, -8.0) < p.speedToFly(1.0, 0.0, 0.0))
        assertTrue(p.speedToFly(1.0, 0.0, 8.0) > p.speedToFly(1.0, 0.0, 0.0))
    }

    @Test
    fun nettoIsClimbPlusPolarSink() {
        // Still air at 40 km/h: the vario shows the polar sink, netto is zero.
        val sink40 = p.sink(40.0)
        assertEquals(1.234, sink40, 0.002)
        assertEquals(0.0, StfMaths.netto(-sink40, 40.0, p), 1e-9)
        // Sinking 2.0 at 40 km/h: the air goes down about 0.77.
        assertEquals(-0.766, StfMaths.netto(-2.0, 40.0, p), 0.002)
    }

    @Test
    fun headwindAndAirspeedFromWind() {
        // Wind from the north at 5 m/s: the air moves south.
        val w = Wind(0.0, -5.0, 0)
        assertEquals(18.0, StfMaths.headwindKmh(0.0, w), 1e-6)
        assertEquals(-18.0, StfMaths.headwindKmh(180.0, w), 1e-6)
        assertEquals(0.0, StfMaths.headwindKmh(90.0, w), 1e-6)
        // Ground speed 5 m/s north into it means 10 m/s through the air.
        assertEquals(36.0, StfMaths.airspeedKmh(5.0, 0.0, w), 1e-6)
        val back = StfMaths.windOf(WindPoint(0, 5.0, 0.0))
        assertEquals(-5.0, back.north, 1e-9)
    }

    @Test
    fun autoMacCreadyAndVerdict() {
        assertEquals(0.0, StfMaths.autoMc(null), 0.0)
        assertEquals(1.5, StfMaths.autoMc(1.4), 0.0)
        assertEquals(1.0, StfMaths.autoMc(1.2), 0.0)
        assertEquals(3.0, StfMaths.autoMc(4.6), 0.0)
        assertEquals(0.0, StfMaths.autoMc(-0.4), 0.0)
        assertEquals(1.0, StfMaths.mcFor(1.0, 2.6), 0.0)
        assertEquals(2.5, StfMaths.mcFor(StfMaths.AUTO, 2.6), 0.0)
        assertEquals(StfVerdict.FASTER, StfMaths.verdict(42.0, 36.0))
        assertEquals(StfVerdict.SLOWER, StfMaths.verdict(36.0, 42.0))
        assertEquals(StfVerdict.ON_SPEED, StfMaths.verdict(40.0, 42.5))
    }

    @Test
    fun liveSpeedToFlyInStillAir() {
        val v = 36.0
        val n = 20
        val now = StfMaths.now(p, 1.0, null, List(n) { (v / 3.6).toFloat() }, List(n) { 10f }, List(n) { (-p.sink(v)).toFloat() })
        assertNotNull(now)
        assertEquals(0.0, now!!.netto, 1e-3)
        assertEquals(42.14, now.targetKmh, 0.1)
        assertEquals(StfVerdict.FASTER, now.verdict)
        assertNull(StfMaths.now(p, 1.0, null, List(3) { 10f }, List(3) { 10f }, List(3) { -1f }))
        // Rising air of 1 m/s: slower than in still air.
        val up = StfMaths.now(p, 1.0, null, List(n) { 10f }, List(n) { 10f }, List(n) { (1.0 - p.sink(36.0)).toFloat() })!!
        assertTrue(up.targetKmh < now.targetKmh)
    }

    /** A straight glide north: [segments] of (seconds, airspeed km/h) in still air. */
    private fun glideFlight(vararg segments: Pair<Int, Double>): Flight {
        val t0 = 1_700_000_000_000L
        val out = ArrayList<Sample>()
        var lat = 0.0
        var t = t0
        var alt = 2000.0
        for ((secs, v) in segments) repeat(secs) {
            val ms = v / 3.6
            val sink = p.sink(v)
            out += Sample(t, lat, 35.0, alt, null, ms.toFloat(), (-sink).toFloat(), null)
            lat += ms / 111_195.0
            alt -= sink
            t += 1000
        }
        val sum = FlightSummary("x", t0, (t - t0) / 1000, 2000, 0f, 1f, null, null, null)
        return Flight(sum, out, emptyList(), events = listOf(FlightEvent.TakeOff(t0), FlightEvent.Landing(t - 1000)))
    }

    @Test
    fun debriefShareAndHeightCost() {
        val onSpeed = StfMaths.flight(glideFlight(200 to 36.0), p)!!
        assertEquals(1.0, onSpeed.shareMc0, 0.01)
        assertEquals(0.0, onSpeed.heightCostM, 0.5)
        assertNull(onSpeed.shareAvgClimb)
        assertTrue(!onSpeed.hadWind)

        val fast = StfMaths.flight(glideFlight(200 to 45.0), p)!!
        assertEquals(0.0, fast.shareMc0, 0.01)
        assertEquals(1.0, fast.fasterShare, 0.01)
        // Per second: sink(45) − sink(36.18) × 45 / 36.18, over the seconds counted.
        val perS = p.sink(45.0) - p.sink(36.1847) * 45.0 / 36.1847
        assertEquals(perS * fast.glideS, fast.heightCostM, perS * fast.glideS * 0.05)

        val half = StfMaths.flight(glideFlight(150 to 36.0, 150 to 45.0), p)!!
        assertEquals(0.5, half.shareMc0, 0.06)
        assertEquals(0.5, half.fasterShare, 0.06)
    }

    @Test
    fun thermalsAreLeftOutAndGiveTheAverageClimb() {
        val f = glideFlight(300 to 36.0)
        val t0 = f.samples.first().t
        val withThermal = f.copy(events = f.events + listOf(
            FlightEvent.ThermalEntered(t0 + 100_000, 1.0), FlightEvent.ThermalLeft(t0 + 160_000, 120.0, 60, 2.0)))
        val r = StfMaths.flight(withThermal, p)!!
        assertTrue(r.glideS < StfMaths.flight(f, p)!!.glideS - 50)
        assertEquals(2.0, r.avgClimb!!, 1e-9)
        assertNotNull(r.shareAvgClimb)
        assertNull(StfMaths.flight(glideFlight(20 to 36.0), p))
    }

    @Test
    fun simulatedFlightWithoutSavedWindGetsItFromItsCircles() {
        // The simulator glides at 11 m/s through the air with a 3 m/s westerly: ground speed alone would read 50 km/h.
        val (s, rr) = com.paraglidingatlas.garud.data.DemoFlights.build(7, 1_700_000_000_000L, 3600)
        val f = Flight(FlightSummary("demo-x", s.first().t, 3600, 2000, 3f, 10f, null, null, null), s, rr,
            events = com.paraglidingatlas.garud.data.EventDetector.run(s))
        val r = StfMaths.flight(f, p)!!
        assertTrue(r.hadWind)
        assertTrue("share ${r.shareMc0}", r.shareMc0 > 0.6)
        assertTrue("cost ${r.heightCostM}", r.heightCostM < 300)
    }

    @Test
    fun macCreadySettingIsStoredAndChecked() {
        assertEquals(1.5, Prefs.fromMap(Prefs(mcSetting = 1.5).toMap()).mcSetting, 0.0)
        assertEquals(StfMaths.AUTO, Prefs.fromMap(Prefs(mcSetting = StfMaths.AUTO).toMap()).mcSetting, 0.0)
        assertEquals(0.0, Prefs.fromMap(mapOf("set.mc" to "7.0")).mcSetting, 0.0)
        assertEquals(0.0, Prefs().mcSetting, 0.0)
    }
}
