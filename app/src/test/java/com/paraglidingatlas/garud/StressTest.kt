package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.BaselineSource
import com.paraglidingatlas.garud.data.StressConfidence
import com.paraglidingatlas.garud.data.FeelCheck
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Stress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class StressTest {

    private val t0 = 1_700_000_000_000L

    private fun samples(n: Int, alt: (Int) -> Double = { 1500.0 }, vario: (Int) -> Float = { 0f }, hr: (Int) -> Int?): List<Sample> =
        (0 until n).map { i -> Sample(t0 + i * 1000L, 0.67, 35.5 + i * 1e-5, alt(i), null, 10f, vario(i), hr(i)) }

    private fun flight(s: List<Sample>, events: List<FlightEvent> = emptyList()) = Flight(
        FlightSummary("20260101-100000", s.first().t, (s.last().t - s.first().t) / 1000, 0, 0f, 0f, null, null, null),
        s, emptyList(), events = events
    )

    // ---------- baseline ----------

    @Test fun baselineFromRestingPulseFirst() {
        val b = Stress.baseline(58, listOf(List(1000) { 90 }), List(100) { 100 })!!
        assertEquals(BaselineSource.RESTING, b.source)
        assertEquals(58.0, b.bpm, 0.0)
    }

    @Test fun baselineFromPastFlightsThenOwn() {
        val past = listOf((1..400).map { 80 + it % 40 }, (1..400).map { 85 + it % 40 })
        val b = Stress.baseline(null, past, List(100) { 120 })!!
        assertEquals(BaselineSource.PAST_FLIGHTS, b.source)
        assertEquals(2, b.flights)
        assertTrue(b.bpm in 80.0..90.0)
        // Too little past pulse: this flight's own 10th percentile.
        val own = (1..100).toList()
        val o = Stress.baseline(null, listOf(List(100) { 90 }), own)!!
        assertEquals(BaselineSource.THIS_FLIGHT, o.source)
        assertEquals(10.0, o.bpm, 0.0)
        assertNull(Stress.baseline(null, emptyList(), emptyList()))
    }

    @Test fun maxPulseChoice() {
        assertEquals(185, Stress.maxPulse(185, 1980, 2026))
        assertEquals(220 - 46, Stress.maxPulse(null, 1980, 2026))
        assertEquals(190, Stress.maxPulse(null, null, 2026))
    }

    // ---------- index ----------

    @Test fun indexMathsAndClamp() {
        assertEquals(0.5, Stress.raw(125, 1000.0, 60.0, 190), 1e-9)
        assertEquals(0.0, Stress.raw(50, 1000.0, 60.0, 190), 0.0)
        assertEquals(1.0, Stress.raw(230, 1000.0, 60.0, 190), 0.0)
    }

    @Test fun altitudeCorrectionIsSmall() {
        assertEquals(0.0, Stress.altitudeCorrection(2400.0), 0.0)
        assertEquals(5.0, Stress.altitudeCorrection(4000.0), 1e-9)
        // 5 bpm less at 4 000 m.
        assertEquals(Stress.raw(120, 1000.0, 60.0, 190), Stress.raw(125, 4000.0, 60.0, 190), 1e-9)
    }

    @Test fun indexIsSmoothedOver15s() {
        // One spike second in a calm minute is spread over its 15 s neighbours.
        val s = samples(60) { if (it == 30) 190 else 60 }
        val idx = Stress.index(s, 60.0, 190)
        assertEquals(1.0 / 15, idx[30]!!, 1e-9)
        assertEquals(1.0 / 15, idx[23]!!, 1e-9)
        assertEquals(0.0, idx[22]!!, 1e-9)
    }

    // ---------- peaks ----------

    @Test fun peaksAreSpacedAndOrdered() {
        // Bumps at 100 s, 130 s (too close, lower), 300 s, 500 s, 700 s, 900 s, 1100 s.
        val bumps = mapOf(100 to 0.9, 130 to 0.8, 300 to 0.5, 500 to 0.7, 700 to 0.6, 900 to 0.4, 1100 to 0.3)
        val s = samples(1200) { 80 }
        val idx = s.indices.map { i -> bumps.entries.maxOf { (c, h) -> (h - abs(i - c) * 0.02).coerceAtLeast(0.0) } }
        val p = Stress.peaks(s, idx)
        assertEquals(listOf(100, 500, 700, 300, 900), p)
        for (a in p) for (b in p) if (a != b) assertTrue(abs(a - b) >= 60)
    }

    @Test fun flatCalmGivesNoPeaks() {
        val s = samples(600) { 70 }
        assertTrue(Stress.peaks(s, List(600) { 0.0 }).isEmpty())
    }

    @Test fun noPulseGivesNoResult() {
        assertNull(Stress.analyse(flight(samples(600) { null }), null, null, null, 2026))
        // A strap that dropped out after 30 s is not enough either.
        assertNull(Stress.analyse(flight(samples(600) { if (it < 30) 100 else null }), null, null, null, 2026))
    }

    @Test fun analyseFindsTheTenseStretchAndPhase() {
        // Calm at 90, tense at 170 between 600 and 840 s, while climbing in a thermal.
        val s = samples(1800, vario = { if (it in 500..900) 2f else -1f }) { if (it in 600..840) 170 else 90 }
        val ev = listOf(FlightEvent.TakeOff(t0), FlightEvent.ThermalEntered(t0 + 500_000, 2.0),
            FlightEvent.ThermalLeft(t0 + 900_000, 800.0, 400, 2.0), FlightEvent.Landing(t0 + 1_790_000))
        val r = Stress.analyse(flight(s, ev), 60, 190, null, 2026)!!
        assertEquals(BaselineSource.RESTING, r.baseline.source)
        assertEquals(StressConfidence.MEDIUM, r.confidence)
        val top = r.moments.first()
        assertTrue(top.elapsedS in 600..840)
        assertEquals("climbing", top.phase)
        assertEquals(170, top.hr)
        assertTrue(r.tenseS in 220..250)
        assertEquals(4, r.tenseMin)
        // 13 % of the flight tense, peak about 0.85: share says 3, peak says 4, so 3.
        assertEquals(3, r.measured)
    }

    @Test fun ownBaselineHasLowConfidence() {
        val r = Stress.analyse(flight(samples(600) { 90 + it % 30 }), null, null, null, 2026)!!
        assertEquals(BaselineSource.THIS_FLIGHT, r.baseline.source)
        assertEquals(StressConfidence.LOW, r.confidence)
    }

    @Test fun phasesFromEvents() {
        val s = samples(1200) { 90 }
        val ev = listOf(FlightEvent.TakeOff(t0 + 100_000), FlightEvent.ThermalEntered(t0 + 300_000, 1.5),
            FlightEvent.ThermalLeft(t0 + 500_000, 300.0, 200, 1.5), FlightEvent.Landing(t0 + 1_100_000))
        assertEquals("on the ground", Stress.phaseAt(s, ev, 50))
        assertEquals("take-off", Stress.phaseAt(s, ev, 130))
        assertEquals("gliding", Stress.phaseAt(s, ev, 200))
        assertEquals("climbing", Stress.phaseAt(s, ev, 400))
        assertEquals("gliding", Stress.phaseAt(s, ev, 700))
        assertEquals("landing approach", Stress.phaseAt(s, ev, 1000))
        assertEquals("landed", Stress.phaseAt(s, ev, 1150))
    }

    // ---------- self-rating ----------

    @Test fun measuredLevelMapping() {
        assertEquals(1, Stress.measuredLevel(0.0, 0.2))
        assertEquals(1, Stress.measuredLevel(0.01, 0.5))   // brief bump: peak 2, minus one
        assertEquals(2, Stress.measuredLevel(0.05, 0.55))
        assertEquals(3, Stress.measuredLevel(0.10, 0.7))
        assertEquals(4, Stress.measuredLevel(0.01, 0.95))  // one sharp spike
        assertEquals(4, Stress.measuredLevel(0.30, 0.8))
        assertEquals(5, Stress.measuredLevel(0.5, 0.95))
    }

    @Test fun gapAndMatching() {
        assertEquals(-2, Stress.gap(2, 4))
        assertTrue(Stress.matches(3, 4))
        assertFalse(Stress.matches(2, 4))
        val pairs = listOf(3 to 3, 2 to 4, 4 to 3, 1 to 1, 5 to 2, 2 to 2, 3 to 4, 4 to 4, 1 to 5)
        // Only the last eight count: the ninth (1 to 5) is left out.
        assertEquals(6 to 8, Stress.matching(pairs))
        assertNull(FeelCheck.matchLine(2, 2))
        assertEquals("Your ratings match your pulse on 6 of the last 8 flights.", FeelCheck.matchLine(6, 8))
    }

    @Test fun comparisonText() {
        assertEquals("You rated stress 2 of 5. Your pulse said 4 of 5 (tense for 12 min).", FeelCheck.comparison(2, 4, 12))
        assertEquals("Your pulse ran higher than it felt.", FeelCheck.gapText(2, 4))
        assertEquals("It felt more stressful than your pulse showed.", FeelCheck.gapText(5, 2))
    }

    @Test fun askOnlySoonAfterLanding() {
        val end = t0
        assertTrue(FeelCheck.shouldAsk(end + 60_000, end, rated = false, skipped = false))
        assertFalse(FeelCheck.shouldAsk(end + 60_000, end, rated = true, skipped = false))
        assertFalse(FeelCheck.shouldAsk(end + 60_000, end, rated = false, skipped = true))
        assertFalse(FeelCheck.shouldAsk(end + 13 * 3_600_000L, end, rated = false, skipped = false))
    }
}
