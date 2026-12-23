package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.EventDetector
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Sample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.abs

class EventsTest {

    private class Sim(val samples: List<Sample>, val phases: List<String>)

    /** A simulated flight, second by second, with what the simulation was doing each second. */
    private fun simulate(seed: Long, plannedS: Int = 3600): Sim {
        val gen = DemoFlights.Generator(seed, plannedS)
        val samples = ArrayList<Sample>()
        val phases = ArrayList<String>()
        var t = 1_766_400_000_000
        var after = 0
        while (after < 60 && samples.size < 6 * 3600) {
            samples += gen.next(t).sample
            phases += gen.phaseName
            if (gen.landed) after++
            t += 1000
        }
        return Sim(samples, phases)
    }

    /** Start and end (seconds) of each stretch the simulation spent in a thermal. */
    private fun thermals(phases: List<String>): List<IntRange> {
        val out = ArrayList<IntRange>()
        var i = 0
        while (i < phases.size) {
            if (phases[i] == "THERMAL") {
                var j = i
                while (j < phases.size && phases[j] == "THERMAL") j++
                out += i until j
                i = j
            } else i++
        }
        return out
    }

    @Test
    fun simulatedFlightsGiveOneTakeOffTheirThermalsAndOneLanding() {
        for (seed in 1L..12L) {
            val sim = simulate(seed)
            val t0 = sim.samples.first().t
            fun s(e: FlightEvent) = ((e.t - t0) / 1000).toInt()
            val events = EventDetector.run(sim.samples)

            val takeOffs = events.filterIsInstance<FlightEvent.TakeOff>()
            assertEquals("seed $seed", 1, takeOffs.size)
            assertTrue("seed $seed", s(takeOffs[0]) <= 15)

            val landings = events.filterIsInstance<FlightEvent.Landing>()
            assertEquals("seed $seed", 1, landings.size)
            val landedAt = sim.phases.indexOf("LANDED")
            assertTrue("seed $seed landing ${s(landings[0])} vs $landedAt", abs(s(landings[0]) - landedAt) <= 10)
            assertEquals("landing is last", landings[0], events.last())

            // Every thermal the simulation flew (at least 20 s of circling) is found once, near where it began.
            val expected = thermals(sim.phases).filter { it.last - it.first >= 20 }
            val entered = events.filterIsInstance<FlightEvent.ThermalEntered>()
            val left = events.filterIsInstance<FlightEvent.ThermalLeft>()
            assertEquals("seed $seed thermals", expected.size, entered.size)
            assertEquals("seed $seed thermals left", expected.size, left.size)
            expected.zip(entered).forEach { (r, e) -> assertTrue("seed $seed thermal at ${r.first}, found ${s(e)}", abs(s(e) - r.first) <= 10) }
            left.forEach { assertTrue("seed $seed gain ${it.gainM}", it.gainM > 0 && it.avgClimb > 0.3 && it.durationS >= 15) }
            assertEquals("seed $seed glides", expected.size, events.count { it is FlightEvent.GlideStarted })
        }
    }

    @Test
    fun sampleFlightsGetEvents() {
        val (samples, _) = DemoFlights.build(seed = 11, startMs = 1_766_400_000_000, plannedS = 6000)
        val events = EventDetector.run(samples)
        assertTrue(events.first() is FlightEvent.TakeOff)
        assertTrue(events.count { it is FlightEvent.ThermalEntered } >= 5)
    }

    @Test
    fun aPhoneOnATableGivesNoEvents() {
        val rnd = Random(3)
        val d = EventDetector()
        var t = 0L
        val events = ArrayList<FlightEvent>()
        repeat(3 * 3600) {
            // GPS noise: a few metres of position and height, a little speed, the track all over the place.
            val s = Sample(
                t, 0.6705 + rnd.nextGaussian() * 3e-5, 35.516 + rnd.nextGaussian() * 3e-5,
                2350 + rnd.nextGaussian() * 6, null, abs(rnd.nextGaussian() * 0.6).toFloat(),
                (rnd.nextGaussian() * 0.25).toFloat(), null
            )
            events += d.add(s, rnd.nextDouble() * 360)
            t += 1000
        }
        assertTrue(events.toString(), events.isEmpty())
        assertEquals(FlightPhase.ON_GROUND, d.phase)
    }

    @Test
    fun aClearHeightChangeIsATakeOffToo() {
        // Launched into a strong climb at little ground speed (soaring a ridge into the wind).
        val d = EventDetector()
        val out = ArrayList<FlightEvent>()
        for (i in 0 until 120) {
            val climbing = i >= 40
            val alt = 1000.0 + if (climbing) (i - 40) * 1.5 else 0.0
            out += d.add(Sample(i * 1000L, 0.0, 0.0, alt, alt, 2f, if (climbing) 1.5f else 0f, null), 90.0)
        }
        assertEquals(1, out.filterIsInstance<FlightEvent.TakeOff>().size)
        assertEquals(FlightPhase.GLIDING, d.phase)
    }
}
