package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.EventDetector
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.WindEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin

/** Chat 41: what the replay of the owner's flights through the in-flight logic found and fixed (docs/research/inflight-replay.md). */
class InFlightFixTest {

    /** A glider flown a second at a time: [step] gives the heading (degrees), airspeed (m/s) and climb (m/s) for second i. */
    private class Flown(val samples: List<Sample>, val told: List<Pair<Int, FlightEvent>>)

    private fun fly(seconds: Int, windEast: Double = 0.0, jitterM: Double = 0.0, step: (Int) -> Triple<Double, Double, Double>): Flown {
        val rnd = Random(3)
        val d = EventDetector()
        var e = 0.0; var n = 0.0; var alt = 1500.0
        val out = ArrayList<Sample>(); val told = ArrayList<Pair<Int, FlightEvent>>()
        var track: Double? = null
        for (i in 0 until seconds) {
            val (h, v, climb) = step(i)
            val ve = v * sin(Math.toRadians(h)) + windEast; val vn = v * cos(Math.toRadians(h))
            e += ve; n += vn; alt += climb
            val lat = 46.0 + (n + rnd.nextGaussian() * jitterM) / 111_320.0
            val lon = 8.0 + (e + rnd.nextGaussian() * jitterM) / (111_320.0 * cos(Math.toRadians(46.0)))
            val s = Sample(1_700_000_000_000 + i * 1000L, lat, lon, alt, alt, Math.hypot(ve, vn).toFloat(), climb.toFloat(), null)
            out.lastOrNull()?.let { p -> if (Stats.haversine(p.lat, p.lon, lat, lon) > 2.0) track = WindEstimator.bearing(p.lat, p.lon, lat, lon) }
            out += s
            for (ev in d.add(s, track)) told += i to ev
        }
        return Flown(out, told)
    }

    @Test fun theWindIsEstimatedOnceACircleNotOnceASecond() {
        // Two minutes of 20 s circles in a 3 m/s west wind.
        val f = fly(120, windEast = 3.0) { i -> Triple(i * 18.0, 10.0, 1.0) }
        val est = WindEstimator()
        val at = HashSet<Long>()
        var track: Double? = null
        f.samples.forEachIndexed { i, s ->
            if (i > 0) track = WindEstimator.bearing(f.samples[i - 1].lat, f.samples[i - 1].lon, s.lat, s.lon)
            est.add(s.t, s.speed.toDouble(), track)?.let { at += it.atMs }
        }
        assertTrue("estimates: ${at.size}", at.size in 4..6)
        assertEquals(3.0, est.latest!!.east, 0.5); assertEquals(0.0, est.latest!!.north, 0.5)
    }

    @Test fun aThermalEndsWhenTheCirclingStopsEvenInAirThatStillCarries() {
        // 20 s straight, 80 s of circles climbing, then straight in air that neither lifts nor sinks, the track wobbling.
        val f = fly(220, jitterM = 1.0) { i ->
            when {
                i < 20 -> Triple(0.0, 10.0, -1.0)
                i < 100 -> Triple((i - 20) * 18.0, 10.0, 2.0)
                else -> Triple(if (i % 2 == 0) 8.0 else -8.0, 10.0, 0.0)
            }
        }
        val left = f.told.firstOrNull { it.second is FlightEvent.ThermalLeft }
        assertTrue("entered: ${f.told}", f.told.any { it.second is FlightEvent.ThermalEntered })
        assertTrue("left: ${f.told}", left != null && left.first in 100..135)
    }

    @Test fun heldStillByTheWindInLiftIsNotAThermal() {
        // Take-off, then three minutes hardly moving over the ground (wind as strong as the wing is fast), climbing:
        // the positions wander a metre or two, so the fix-to-fix track swings at random.
        val f = fly(200, windEast = -9.5, jitterM = 1.5) { i -> if (i < 15) Triple(270.0, 10.0, 0.5) else Triple(90.0, 10.0, 1.0) }
        assertTrue(f.told.toString(), f.told.any { it.second is FlightEvent.TakeOff })
        assertTrue(f.told.toString(), f.told.none { it.second is FlightEvent.ThermalEntered })
    }
}
