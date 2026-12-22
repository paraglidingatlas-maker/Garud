package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Coords
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.data.WindEstimator
import com.paraglidingatlas.garud.data.compass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import java.util.Random

class NavigationTest {

    /** Circles at [air] m/s in a wind moving towards (we, wn), one turn every [periodS] seconds. */
    private fun circle(est: WindEstimator, air: Double, we: Double, wn: Double, seconds: Int, periodS: Double = 24.0, noise: Double = 0.0): Wind? {
        val rnd = Random(7)
        var out: Wind? = null
        for (i in 0 until seconds) {
            val h = i * 2 * Math.PI / periodS
            val ve = air * sin(h) + we + noise * rnd.nextGaussian()
            val vn = air * cos(h) + wn + noise * rnd.nextGaussian()
            val track = (Math.toDegrees(atan2(ve, vn)) + 360) % 360
            out = est.add(i * 1000L, hypot(ve, vn), track)
        }
        return out
    }

    @Test fun windFromCircling() {
        // 4 m/s from the west: the air moves east.
        val w = circle(WindEstimator(), 10.0, 4.0, 0.0, 60)
        assertNotNull(w)
        assertEquals(4.0, w!!.speed, 0.2)
        assertEquals(270.0, w.fromDeg, 3.0)
        assertEquals("W", compass(w.fromDeg))
    }

    @Test fun windFromCirclingWithNoisyGps() {
        val w = circle(WindEstimator(), 9.5, -3.0, -3.0, 120, noise = 0.6)
        assertNotNull(w)
        assertEquals(4.24, w!!.speed, 0.6)
        assertEquals(45.0, w.fromDeg, 10.0)   // from the north-east
    }

    @Test fun noWindWithoutAFullTurn() {
        val est = WindEstimator()
        for (i in 0 until 60) assertNull(est.add(i * 1000L, 11.0, 90.0 + i * 2.0)) // a gentle 120° curve
    }

    @Test fun findsTheSimulatedFlightsWind() {
        // The demo flight drifts in a set wind; circling in its thermals should reveal it.
        val gen = com.paraglidingatlas.garud.data.DemoFlights.Generator(seed = 3, plannedS = 3600)
        val est = WindEstimator()
        var prev: com.paraglidingatlas.garud.data.Sample? = null
        var track: Double? = null
        var w: Wind? = null
        for (i in 0 until 3000) {
            val s = gen.next(i * 1000L).sample
            prev?.let { p ->
                if (com.paraglidingatlas.garud.data.Stats.haversine(p.lat, p.lon, s.lat, s.lon) > 2.0)
                    track = WindEstimator.bearing(p.lat, p.lon, s.lat, s.lon)
            }
            w = est.add(s.t, s.speed.toDouble(), track) ?: w
            prev = s
        }
        assertNotNull(w)
        val truth = Wind(com.paraglidingatlas.garud.data.DemoFlights.WIND_EAST, com.paraglidingatlas.garud.data.DemoFlights.WIND_NORTH, 0)
        assertEquals(truth.speed, w!!.speed, 0.8)
        assertEquals(truth.fromDeg, w.fromDeg, 15.0)
    }

    @Test fun goalInStillAirAndInWind() {
        // Goal 5 km due east, 600 m below; 10 m/s airspeed and 1 m/s sink give 10:1.
        val lat = 0.0; val lon = 0.0
        val gLon = 5000.0 / 111_195.0
        val still = Glide.leg(lat, lon, 1600.0, 0.0, gLon, 1000.0, 10.0, 1.0, null)
        assertEquals(5000.0, still.distM, 15.0)
        assertEquals(90.0, still.bearingDeg, 0.5)
        assertEquals(100.0, still.arrivalM!!, 3.0)
        assertEquals(Glide.Reach.TIGHT, still.reach)
        // 3 m/s from the east is a headwind: 7 m/s over the ground, 7:1, about 114 m short.
        val head = Glide.leg(lat, lon, 1600.0, 0.0, gLon, 1000.0, 10.0, 1.0, Wind(-3.0, 0.0, 0))
        assertEquals(7.0, head.groundSpeed, 0.01)
        assertEquals(-114.0, head.arrivalM!!, 4.0)
        assertEquals(Glide.Reach.NO, head.reach)
        // The same wind from behind: 13:1, comfortably in.
        val tail = Glide.leg(lat, lon, 1600.0, 0.0, gLon, 1000.0, 10.0, 1.0, Wind(3.0, 0.0, 0))
        assertEquals(Glide.Reach.EASY, tail.reach)
        // Crosswind costs a little: sqrt(100 − 9) = 9.54 m/s along the course.
        assertEquals(9.54, Glide.groundSpeedAlong(90.0, 10.0, Wind(0.0, 3.0, 0)), 0.01)
        // A wind stronger than the wing cannot be crossed.
        assertNull(Glide.leg(lat, lon, 1600.0, 0.0, gLon, 1000.0, 10.0, 1.0, Wind(-11.0, 0.0, 0)).arrivalM)
    }

    @Test fun turnsAndAirspeed() {
        assertEquals(-30.0, Glide.turn(90.0, 60.0), 1e-9)
        assertEquals(20.0, Glide.turn(350.0, 10.0), 1e-9)
        // Flying east at 14 m/s over the ground in 4 m/s of tailwind is 10 m/s through the air.
        val a = Glide.airspeed(List(10) { 14f }, List(10) { 90f }, Wind(4.0, 0.0, 0))
        assertEquals(10.0, a, 0.01)
        assertEquals(Glide.TRIM_SINK to false, Glide.planningSink(List(10) { 1.5f }))
        assertEquals(1.2, Glide.planningSink(List(10) { -1.2f }).first, 1e-6)
    }

    @Test fun readsCoordinates() {
        val d = 1e-5
        Coords.parse("0.6705, 35.516")!!.let { assertEquals(0.6705, it.first, d); assertEquals(35.516, it.second, d) }
        Coords.parse("-0.6705 35.516")!!.let { assertEquals(-0.6705, it.first, d) }
        Coords.parse("0.6705 S 35.516 E")!!.let { assertEquals(-0.6705, it.first, d); assertEquals(35.516, it.second, d) }
        Coords.parse("S 0 40.230 E 35 30.960")!!.let { assertEquals(-0.6705, it.first, d); assertEquals(35.516, it.second, d) }
        Coords.parse("59°54'50.0\"N 10°45'10.0\"E")!!.let { assertEquals(59.91389, it.first, d); assertEquals(10.75278, it.second, d) }
        Coords.parse("59.9139, -10.7522")!!.let { assertEquals(-10.7522, it.second, d) }
        assertNull(Coords.parse("hello"))
        assertNull(Coords.parse("95, 10"))
        assertNull(Coords.parse("12"))
    }

    @Test fun sosText() {
        val m = Sos.message(0.67051, 35.51602, 2104.4, 1_766_400_000_000, 5)
        assertTrue(m.startsWith("SOS from Garud"))
        assertTrue(m.contains("Position: 0.67051, 35.51602"))
        assertTrue(m.contains("Altitude: 2104 m"))
        assertTrue(m.contains("https://maps.google.com/?q=0.67051,35.51602"))
        assertTrue(Sos.message(null, null, null, 0, null).contains("not known"))
        assertTrue(Sos.message(1.0, 1.0, null, 0, 300).contains("(5 min old)"))
        assertTrue(Sos.message(1.0, 1.0, null, 0, null, test = true).startsWith("TEST ONLY"))
        assertEquals("+4791234567", Sos.cleanNumber("+47 912 34 567"))
        assertEquals("+4791234567", Sos.cleanNumber("0047 91234567"))
        assertEquals("91234567", Sos.cleanNumber("912 34 567"))
        assertNull(Sos.cleanNumber("12"))
    }
}
