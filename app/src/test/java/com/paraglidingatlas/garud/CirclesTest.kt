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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

class CirclesTest {

    private val t0 = 1_760_000_000_000L
    private val lat0 = 46.0
    private val lon0 = 8.0
    private val k = 111_320.0 * cos(Math.toRadians(lat0))

    /**
     * A pilot circling (radius [r], 24 s a turn, clockwise) round a fixed centre in air that moves
     * [we] east and [wn] north. Position i is in the air frame at [x], [y]; climb from [climb]. The vario
     * lags the air by [lagS] seconds (the barometer's 1.6 s by default; with [baro] false the fixes have
     * no barometric height, as on a phone climbing from GPS).
     */
    private fun circling(
        n: Int, cx: Double, cy: Double, r: Double, we: Double, wn: Double,
        startDeg: Double = 0.0, lagS: Double = 1.6, baro: Boolean = true, climb: (Double, Double) -> Double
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
            val la = Math.toRadians(startDeg + (i - lagS) * 15.0)
            val v = climb(cx + r * sin(la), cy + r * cos(la))
            alt += v
            Sample(t0 + i * 1000L, lat0 + gy / 111_320.0, lon0 + gx / k, alt, if (baro) alt else null, 9f, v.toFloat(), null)
        }
        return s to air
    }

    private fun flight(s: List<Sample>, events: List<FlightEvent>, wind: List<WindPoint> = emptyList()) = Flight(
        FlightSummary("20260101-100000", s.first().t, (s.last().t - s.first().t) / 1000, 0, 0f, 0f, null, null, null),
        s, emptyList(), events = events, wind = wind
    )

    /** A core about 60 m wide (sigma 30 m), 3.5 m/s at the middle over 0.5 m/s sink. */
    private fun core(px: Double, py: Double) = { x: Double, y: Double ->
        val d = hypot(x - px, y - py)
        -0.5 + 4.0 * exp(-d * d / (2 * 30.0 * 30.0))
    }

    private fun angleOff(a: Double, b: Double) = abs(((a - b) % 360 + 540) % 360 - 180)

    @Test fun circlingOnTheCoreScoresHigh() {
        val (s, _) = circling(5 * 24 + 2, 0.0, 0.0, 25.0, 0.0, 0.0, climb = core(0.0, 0.0))
        val a = Circles.analyse(s, s.indices, 0.0, 0.0)!!
        assertEquals(5, a.circles.size)
        assertTrue("score ${a.score}", a.score!! > 80)
        a.circles.forEach { assertTrue(it.amp < 0.1); assertTrue(it.roughOffsetM < 2.0) }
        assertEquals("Climb was about even all round your circles.", Circles.shiftText(a) { "${it.roundToInt()} m" })
        assertEquals("Well centred", Circles.scoreWord(a.score))
    }

    @Test fun fortyMetresOffScoresLowerAndFindsTheSide() {
        // Core 40 m to the north-east of the circles' centre.
        val px = 40 * sin(Math.toRadians(45.0)); val py = 40 * cos(Math.toRadians(45.0))
        val (s, _) = circling(5 * 24 + 2, 0.0, 0.0, 25.0, 0.0, 0.0, climb = core(px, py))
        val a = Circles.analyse(s, s.indices, 0.0, 0.0)!!
        val (on, _) = circling(5 * 24 + 2, 0.0, 0.0, 25.0, 0.0, 0.0, climb = core(0.0, 0.0))
        val good = Circles.analyse(on, on.indices, 0.0, 0.0)!!.score!!
        assertTrue("score ${a.score} vs $good", a.score!! < good - 40)
        assertTrue("side ${a.shiftDeg}", angleOff(a.shiftDeg!!, 45.0) < 45.0)
        a.circles.forEach { assertTrue(angleOff(it.liftDeg, 45.0) < 45.0) }
        // The rough offset is capped at a radius, so the core mark sits towards the north-east of the centre.
        val c0 = a.circles[0]
        assertTrue(a.coreX!! - c0.cx > 5.0 && a.coreY!! - c0.cy > 5.0)
        assertTrue(Circles.shiftText(a) { "${it.roundToInt()} m" }.startsWith("Lift was stronger to the NE, roughly"))
    }

    @Test fun recoversTheSideThroughWindDrift() {
        // Core 12 m south-west of the circles' centre; wind 4 m/s east, 1 m/s north (about 15 km/h).
        val px = 12 * sin(Math.toRadians(225.0)); val py = 12 * cos(Math.toRadians(225.0))
        val (s, air) = circling(5 * 24 + 2, 0.0, 0.0, 25.0, 4.0, 1.0, climb = core(px, py))
        val w = Wind(4.0, 1.0, t0)
        val f = flight(s, listOf(FlightEvent.ThermalEntered(t0, 1.0), FlightEvent.ThermalLeft(s.last().t, 300.0, 120, 2.5)),
            listOf(WindPoint(t0, w.speed, w.fromDeg)))
        val a = Circles.of(f).single()
        assertEquals(5, a.circles.size)
        a.circles.forEach { assertEquals(25.0, it.radiusM, 0.5); assertTrue(it.clockwise) }
        assertTrue("side ${a.shiftDeg}", angleOff(a.shiftDeg!!, 225.0) < 45.0)
        assertTrue(a.steadiness!! > 0.9)
        // The analysis frame starts at the first fix, so the true core there is core − first air position.
        val ex = px - air[0][0]; val ey = py - air[0][1]
        val err = hypot(a.coreX!! - ex, a.coreY!! - ey)
        assertTrue("core off by $err m", err < 8.0)
        assertTrue("score ${a.score}", a.score!! in 30..85)
        assertEquals("SW", compass(a.shiftDeg!!))
    }

    @Test fun takesOutTheGpsVarioLag() {
        // Climb from GPS height lags 4.5 s: a quarter of a 24 s turn would put the strong side 67 degrees round.
        val px = 20 * sin(Math.toRadians(90.0)); val py = 20 * cos(Math.toRadians(90.0))
        val (s, _) = circling(5 * 24 + 2, 0.0, 0.0, 25.0, 0.0, 0.0, lagS = 4.5, baro = false, climb = core(px, py))
        val a = Circles.analyse(s, s.indices, 0.0, 0.0)!!
        assertTrue("side ${a.shiftDeg}", angleOff(a.shiftDeg!!, 90.0) < 10.0)
    }

    @Test fun fitSwing() {
        val th = DoubleArray(24) { Math.toRadians(it * 15.0) }
        val v = DoubleArray(24) { 1.0 + 0.5 * cos(th[it] - Math.toRadians(45.0)) }
        val (m, amp, deg) = Circles.fitSwing(th, v)!!
        assertEquals(1.0, m, 1e-9)
        assertEquals(0.5, amp, 1e-9)
        assertEquals(45.0, deg, 1e-6)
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
        val best = (0 until 8).maxByOrNull { c.sectorClimb[it] ?: -1.0 }
        assertEquals(1, best)
        assertTrue(angleOff(c.liftDeg, 45.0) < 30.0)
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

    @Test fun sampleFlightsShowThePilotWorkingIntoTheCore() {
        val (s, rr) = com.paraglidingatlas.garud.data.DemoFlights.build(23L, t0, 3300)
        val f = Flight(FlightSummary("demo-x", s.first().t, (s.last().t - s.first().t) / 1000, 0, 0f, 0f, null, null, null), s, rr,
            events = com.paraglidingatlas.garud.data.EventDetector.run(s))
        val th = Circles.of(f)
        val long = th.filter { it.circles.size >= 5 }
        assertTrue(long.isNotEmpty())
        // Each starts about 40 m off the core and closes in: the swing shrinks and long thermals score fairly well.
        long.forEach { a ->
            assertTrue(a.circles.last().amp < a.circles.first().amp)
            assertTrue(a.circles.first().roughOffsetM > 2 * a.circles.last().roughOffsetM)
            assertTrue("score ${a.score}", a.score!! in 40..85)
        }
        val scores = th.mapNotNull { it.score }.sorted()
        assertTrue("median ${scores[scores.size / 2]}", scores[scores.size / 2] in 30..80)
    }

    @Test fun windPointToAirMovement() {
        val (e, n) = Circles.airMove(WindPoint(0, 5.0, 270.0))
        assertEquals(5.0, e, 1e-9)
        assertEquals(0.0, n, 1e-9)
    }
}
