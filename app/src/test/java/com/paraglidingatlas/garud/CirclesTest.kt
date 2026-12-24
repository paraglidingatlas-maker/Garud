package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Circles
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.data.WindPoint
import com.paraglidingatlas.garud.data.compass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

class CirclesTest {

    private val t0 = 1_760_000_000_000L
    private val lat0 = 46.0
    private val lon0 = 8.0
    private val k = 111_320.0 * cos(Math.toRadians(lat0))

    /**
     * A pilot circling (radius [r], 24 s a turn, clockwise) round a fixed centre in air that moves
     * [we] east and [wn] north. Position i is in the air frame at [x], [y]; climb from [climb].
     */
    private fun circling(
        n: Int, cx: Double, cy: Double, r: Double, we: Double, wn: Double,
        startDeg: Double = 0.0, climb: (Double, Double) -> Double
    ): Pair<List<Sample>, List<DoubleArray>> {
        var alt = 1500.0
        val air = ArrayList<DoubleArray>()
        val s = (0 until n).map { i ->
            val a = Math.toRadians(startDeg + i * 15.0)
            val x = cx + r * sin(a)
            val y = cy + r * cos(a)
            air += doubleArrayOf(x, y)
            val gx = x + we * i
            val gy = y + wn * i
            val v = climb(x, y)
            alt += v
            Sample(t0 + i * 1000L, lat0 + gy / 111_320.0, lon0 + gx / k, alt, alt, 9f, v.toFloat(), null)
        }
        return s to air
    }

    private fun flight(s: List<Sample>, events: List<FlightEvent>, wind: List<WindPoint> = emptyList()) = Flight(
        FlightSummary("20260101-100000", s.first().t, (s.last().t - s.first().t) / 1000, 0, 0f, 0f, null, null, null),
        s, emptyList(), events = events, wind = wind
    )

    @Test fun recoversTheCoreThroughWindDrift() {
        // Core 20 m north-east of the circles' centre; wind 4 m/s east, 1 m/s north (about 15 km/h).
        val coreX = 20 * sin(Math.toRadians(45.0)); val coreY = 20 * cos(Math.toRadians(45.0))
        val (s, air) = circling(5 * 24 + 2, 0.0, 0.0, 22.0, 4.0, 1.0) { x, y ->
            val d = hypot(x - coreX, y - coreY)
            0.5 + 2.5 * exp(-d * d / (2 * 12.0 * 12.0))
        }
        val w = Wind(4.0, 1.0, t0)
        val f = flight(s, listOf(FlightEvent.ThermalEntered(t0, 1.0), FlightEvent.ThermalLeft(s.last().t, 300.0, 120, 2.5)),
            listOf(WindPoint(t0, w.speed, w.fromDeg)))
        val th = Circles.of(f)
        assertEquals(1, th.size)
        val a = th[0]
        assertEquals(5, a.circles.size)
        a.circles.forEach { assertEquals(22.0, it.radiusM, 0.5); assertTrue(it.clockwise) }
        // The analysis frame starts at the first fix, so the true core there is core − first air position.
        val ex = coreX - air[0][0]; val ey = coreY - air[0][1]
        val err = hypot(a.coreX!! - ex, a.coreY!! - ey)
        assertTrue("core off by $err m", err < 10.0)
        assertEquals("NE", compass(a.shiftDeg!!))
        assertEquals(20.0, a.shiftM!!, 5.0)
        a.circles.forEach { assertEquals(1, it.bestSector) }
        // Circles about 20 m off a 22 m radius: poorly centred.
        assertTrue(a.score!! < 30)
        assertEquals("Core was 20 m to the NE of your circles.", Circles.shiftText(a) { "${Math.round(it / 5.0) * 5} m" })
    }

    @Test fun withoutTheWindTheCirclesSmear() {
        val (s, _) = circling(3 * 24 + 2, 0.0, 0.0, 22.0, 4.0, 1.0) { _, _ -> 1.0 }
        val drifted = Circles.analyse(s, s.indices, 0.0, 0.0)!!
        val corrected = Circles.analyse(s, s.indices, 4.0, 1.0)!!
        val spread = { c: List<com.paraglidingatlas.garud.data.ThermalCircle> -> hypot(c.first().cx - c.last().cx, c.first().cy - c.last().cy) }
        assertTrue(spread(corrected.circles) < 1.0)
        assertTrue(spread(drifted.circles) > 100.0)
    }

    @Test fun sectorClimb() {
        // Climb 2 m/s only in the north-east sector, none elsewhere. Fixes at 10, 25, 40 ... degrees.
        val (s, _) = circling(30, 0.0, 0.0, 30.0, 0.0, 0.0, startDeg = 10.0) { x, y ->
            if (Circles.sectorOf(x, y) == 1) 2.0 else 0.0
        }
        val a = Circles.analyse(s, s.indices, 0.0, 0.0)!!
        assertEquals(1, a.circles.size)
        val c = a.circles[0]
        assertEquals(1, c.bestSector)
        assertEquals(2.0, c.sectorClimb[1]!!, 1e-9)
        for (i in 0 until 8) if (i != 1) assertEquals(0.0, c.sectorClimb[i]!!, 1e-9)
        assertEquals(30.0, c.radiusM, 0.1)
    }

    @Test fun shorterThanOneTurnGivesNoCircles() {
        // 18 fixes at 15 degrees: 255 degrees of turn.
        val (s, _) = circling(18, 0.0, 0.0, 25.0, 2.0, 0.0) { _, _ -> 1.5 }
        val f = flight(s, listOf(FlightEvent.ThermalEntered(t0, 1.0), FlightEvent.ThermalLeft(s.last().t, 25.0, 17, 1.5)))
        val a = Circles.of(f).single()
        assertTrue(a.circles.isEmpty())
        assertNull(a.coreX)
        assertNull(a.score)
        assertEquals("No full circles", Circles.scoreWord(a.score))
    }

    @Test fun findsThermalsFromTurningWhenThereAreNoEvents() {
        val (circ, _) = circling(4 * 24, 0.0, 0.0, 25.0, 0.0, 0.0) { _, _ -> 1.5 }
        // Straight before and after: 60 s each way at 10 m/s, sinking.
        val before = (1..60).map { i -> Sample(t0 - (61 - i) * 1000L, lat0, lon0 - (61 - i) * 10 / k, 1500.0, 1500.0, 10f, -1f, null) }
        val shifted = circ.map { it.copy() }
        val after = (1..60).map { i -> val c = shifted.last(); c.copy(t = c.t + i * 1000L, lon = c.lon + i * 10 / k, vario = -1f) }
        val s = before + shifted + after
        val r = Circles.thermalRanges(s, emptyList())
        assertEquals(1, r.size)
        assertTrue(r[0].first in 50..70)
        assertTrue(r[0].last in 145..165)
        assertNotNull(Circles.of(flight(s, emptyList())).single().score)
    }

    @Test fun windPointToAirMovement() {
        val (e, n) = Circles.airMove(WindPoint(0, 5.0, 270.0))
        assertEquals(5.0, e, 1e-9)
        assertEquals(0.0, n, 1e-9)
    }
}
