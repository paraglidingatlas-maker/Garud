package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AccelPeak
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.EventDetector
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.record.VarioFilter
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
        while (after < 120 && samples.size < 6 * 3600) {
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

    /** 30 s of launch run and glide at 10 m/s, then [rest] seconds made by [fix]. Returns the events. */
    private fun afterLaunch(d: EventDetector, rest: Int, fix: (Int, Long) -> Sample): List<FlightEvent> {
        val out = ArrayList<FlightEvent>()
        for (i in 0 until 30) out += d.add(Sample(i * 1000L, 0.0, i * 1e-4, 1500.0 - i, 1500.0 - i, 10f, -1f, null), 90.0)
        for (i in 0 until rest) {
            val t = (30 + i) * 1000L
            out += d.add(fix(i, t), 90.0)
        }
        return out
    }

    @Test
    fun parkedOnARidgeInStrongWindIsNotALanding() {
        val rnd = Random(9)
        for (withAccel in listOf(false, true)) {
            val d = EventDetector()
            val out = afterLaunch(d, 180) { i, t ->
                // Hanging still over the ridge: almost no ground speed, the climb swinging ±0.5 m/s in turbulence.
                val v = 0.5 * Math.sin(2 * Math.PI * i / 8) + rnd.nextGaussian() * 0.15
                if (withAccel) d.addAccel(AccelPeak(t, (1.15 + abs(rnd.nextGaussian()) * 0.15).toFloat()))
                Sample(t, 0.0, 0.003, 1480.0 + v, 1480.0 + v, abs(rnd.nextGaussian() * 0.25).toFloat(), v.toFloat(), null)
            }
            assertTrue("accel $withAccel: $out", out.none { it is FlightEvent.Landing })
            assertTrue(d.flying)
        }
    }

    @Test
    fun aGpsOnlyLandingIsFound() {
        // No barometer: the climb comes from noisy GPS height through the same filter the recorder uses.
        val rnd = Random(5)
        val filter = VarioFilter(altitudeTauS = 1.5, varioTauS = 3.0)
        val d = EventDetector()
        val out = afterLaunch(d, 240) { i, t ->
            val h = 1200.0 + rnd.nextGaussian() * 4
            val v = filter.update(h, t / 1000.0)
            d.addAccel(AccelPeak(t, (1.0 + rnd.nextGaussian() * 0.02).toFloat())) // lying on the ground
            Sample(t, 0.0, 0.003, h, null, abs(rnd.nextGaussian() * 0.3).toFloat(), v.toFloat(), null)
        }
        val landing = out.filterIsInstance<FlightEvent.Landing>()
        assertEquals(out.toString(), 1, landing.size)
        assertTrue(landing[0].t in 30_000L..50_000L)
    }

    @Test
    fun driftingGpsHeightOnAStillPhoneIsNotATakeOff() {
        val rnd = Random(11)
        val d = EventDetector()
        var h = 1500.0
        val out = ArrayList<FlightEvent>()
        for (i in 0 until 600) {
            // A random walk that wanders about 20 m a minute, no speed, no barometer.
            h += rnd.nextGaussian() * 2.6
            out += d.add(Sample(i * 1000L, 0.0, 0.0, h, null, abs(rnd.nextGaussian() * 0.3).toFloat(), 0f, null), null)
        }
        assertTrue(out.toString(), out.isEmpty())
    }

    @Test
    fun aFixWithoutHeightIsNeverZeroMetres() {
        val r = com.paraglidingatlas.garud.record.FlightRecorder
        r.start(hasBarometer = false)
        r.onLocation(1_000, 0.67, 35.51, null, 0f)     // no height yet: skipped
        r.onLocation(2_000, 0.67, 35.51, 2350.0, 0f)
        r.onLocation(3_000, 0.67, 35.51, null, 0f)     // carried
        val rec = r.stop()
        assertEquals(listOf(2350.0, 2350.0), rec.samples.map { it.gpsAlt })
    }

    /** A launch at a fix a second, then a glider standing in the landing field, logged every [stepS] seconds. */
    private fun landedEvery(stepS: Int): List<FlightEvent> {
        val rnd = Random(3)
        val d = EventDetector()
        val out = ArrayList<FlightEvent>()
        for (i in 0 until 90) out += d.add(Sample(i * 1000L, 0.0, i * 1e-4, 1500.0 - i, 1500.0 - i, 10f, -1f, null), 90.0)
        var t = 90_000L
        while (t < 400_000L) {
            val v = (rnd.nextGaussian() * 0.03).toFloat()
            out += d.add(Sample(t, 0.0, 0.009, 1410.0, 1410.0, abs(rnd.nextGaussian() * 0.2).toFloat(), v, null), null)
            t += stepS * 1000L
        }
        return out
    }

    @Test
    fun aSlowLoggerLandsToo() {
        // A vario that writes a fix every 4 to 15 seconds: fewer than 20 fixes a minute, but the minute is covered.
        for (step in listOf(1, 3, 4, 5, 10, 15)) {
            val landing = landedEvery(step).filterIsInstance<FlightEvent.Landing>()
            assertEquals("a fix every $step s", 1, landing.size)
            assertTrue("a fix every $step s: landed at ${landing[0].t}", landing[0].t in 88_000L..125_000L)
        }
    }

    @Test
    fun fixesTooFarApartDoNotMakeALanding() {
        // A fix every 20 or 30 seconds says too little about the minute to call it a landing.
        for (step in listOf(20, 30)) assertTrue("a fix every $step s", landedEvery(step).none { it is FlightEvent.Landing })
    }
}
