package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.BreathPhase
import com.paraglidingatlas.garud.data.BreathingTimer
import com.paraglidingatlas.garud.data.Compare
import com.paraglidingatlas.garud.data.Confidence
import com.paraglidingatlas.garud.data.PartResult
import com.paraglidingatlas.garud.data.Reaction
import com.paraglidingatlas.garud.data.ReactionSession
import com.paraglidingatlas.garud.data.Readiness
import com.paraglidingatlas.garud.data.ReadinessCheck
import com.paraglidingatlas.garud.data.ReadinessPart
import com.paraglidingatlas.garud.data.median
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.random.Random

class ReadinessTest {

    private val day = 24 * 3600_000L

    private fun usual(i: Int) = ReadinessCheck(
        timeMs = 1_700_000_000_000L + i * day, sleepH = 7.5, sleepQuality = 4,
        reactionMs = 300, lapses = 1, falseStarts = 0, pulse = 58, rmssdMs = 60
    )

    private fun history(n: Int) = (0 until n).map { usual(it) }

    // ---- reaction stats ----

    @Test fun reactionStatsMedianAndLapses() {
        val s = Reaction.stats(listOf(280, 320, 300, 650, 1500), falseStarts = 2)
        assertEquals(320, s.medianMs)
        assertEquals(2, s.lapses)
        assertEquals(2, s.falseStarts)
        assertEquals(5, s.count)
        assertEquals(310, Reaction.stats(listOf(300, 320), 0).medianMs)
        assertNull(Reaction.stats(emptyList(), 0).medianMs)
    }

    @Test fun gapsStayInRange() {
        val r = Random(1)
        repeat(500) { assertTrue(Reaction.gapMs(r) in 1500L..4000L) }
    }

    @Test fun sessionHitsFalseStartsAndMisses() {
        val s = ReactionSession(durationMs = 60_000, random = Random(3))
        var t = 0L
        s.start(t)
        assertEquals(ReactionSession.Tap.FALSE_START, s.tap(10))
        assertEquals(1, s.falseStarts)
        // Run until it lights, then tap 250 ms later.
        while (!s.update(t)) t += 10
        assertEquals(ReactionSession.Tap.HIT, s.tap(t + 250))
        assertEquals(listOf(250), s.reactions)
        // Next one: no tap, so it is scored as a miss.
        t += 250
        while (!s.update(t)) t += 10
        t += Reaction.MISS_MS.toLong()
        s.update(t)
        assertEquals(Reaction.MISS_MS, s.reactions.last())
        // Runs out after the duration.
        while (!s.done) { t += 10; if (s.update(t)) s.tap(t + 200) }
        assertTrue(t >= 60_000)
        assertEquals(ReactionSession.Tap.IGNORED, s.tap(t + 1))
        assertEquals(1, s.stats().lapses)
    }

    // ---- baseline ----

    @Test fun baselineIsMedianOfLast14() {
        val old = (0 until 10).map { usual(it).copy(reactionMs = 900) }
        val recent = (10 until 24).map { usual(it).copy(reactionMs = 300 + it) }
        val b = Readiness.baseline(recent.shuffled(Random(2)) + old)
        assertEquals(24, b.checks)
        assertEquals(316.5, b.reactionMs!!, 0.001) // median of 310..323
        assertEquals(Confidence.HIGH, b.confidence)
    }

    @Test fun baselineIgnoresSamplePulse() {
        val h = history(6).mapIndexed { i, c -> if (i < 3) c.copy(pulse = 90, rmssdMs = 20, sampleBody = true) else c }
        val b = Readiness.baseline(h)
        assertEquals(58.0, b.pulse!!, 0.0)
        assertEquals(60.0, b.rmssdMs!!, 0.0)
    }

    @Test fun confidenceAndBuildingText() {
        val b3 = Readiness.baseline(history(3))
        assertTrue(b3.building)
        assertEquals(Confidence.LOW, b3.confidence)
        assertEquals("Building your baseline (3 of 5)", Readiness.buildingText(b3))
        val b5 = Readiness.baseline(history(5))
        assertFalse(b5.building)
        assertEquals(Confidence.MEDIUM, b5.confidence)
        assertNull(Readiness.buildingText(b5))
        assertEquals(Confidence.HIGH, Readiness.baseline(history(10)).confidence)
    }

    @Test fun medianOfEvenAndOdd() {
        assertEquals(2.0, median(listOf(3.0, 1.0, 2.0))!!, 0.0)
        assertEquals(2.5, median(listOf(4.0, 1.0, 2.0, 3.0))!!, 0.0)
        assertNull(median(emptyList()))
    }

    // ---- score ----

    @Test fun usualDayScoresSeventyAndNormalFocus() {
        val r = Readiness.result(usual(20), history(10))
        assertEquals(70, r.score)
        assertEquals(3, r.parts.size)
        assertTrue(r.parts.all { it.compare == Compare.USUAL })
        assertEquals(Readiness.FOCUS_NORMAL, r.focus)
    }

    @Test fun scoreFromPartialParts() {
        // Only the reaction test, 12% faster than usual: that part alone sets the score.
        val c = ReadinessCheck(timeMs = 0, reactionMs = 264, lapses = 1)
        val r = Readiness.result(c, history(10))
        assertEquals(1, r.parts.size)
        assertEquals(ReadinessPart.REACTION, r.parts[0].part)
        assertEquals(Compare.BETTER, r.parts[0].compare)
        assertEquals(100, r.score)
        // Sleep and reaction: mean of the two part scores.
        val r2 = Readiness.result(c.copy(sleepH = 7.5, sleepQuality = 4), history(10))
        assertEquals(85, r2.score)
        // Nothing done: no score.
        assertNull(Readiness.result(ReadinessCheck(0), history(10)).score)
    }

    @Test fun firstCheckUsesStartingPointsAndCountsPulseAsUsual() {
        val r = Readiness.result(ReadinessCheck(0, sleepH = 7.0, sleepQuality = 3, pulse = 80, rmssdMs = 20), emptyList())
        assertEquals(Confidence.LOW, r.baseline.confidence)
        assertTrue(r.parts.all { it.compare == Compare.USUAL })
        assertEquals(70, r.score)
    }

    @Test fun highPulseAloneMakesBodyWorse() {
        // Variability a bit better but pulse 8 above usual: still flagged.
        val r = Readiness.result(usual(20).copy(pulse = 66, rmssdMs = 66), history(10))
        assertEquals(Compare.WORSE, r.parts.first { it.part == ReadinessPart.BODY }.compare)
        assertEquals(Readiness.FOCUS_BREATHE, r.focus)
    }

    // ---- focus order ----

    private fun p(part: ReadinessPart, c: Compare) = PartResult(part, c, 50, "")

    @Test fun focusRuleOrder() {
        val allWorse = ReadinessPart.entries.map { p(it, Compare.WORSE) }
        assertEquals(Readiness.FOCUS_REACTION, Readiness.focus(allWorse))
        assertEquals(Readiness.FOCUS_BREATHE, Readiness.focus(listOf(p(ReadinessPart.SLEEP, Compare.WORSE), p(ReadinessPart.BODY, Compare.WORSE))))
        assertEquals(Readiness.FOCUS_SLEEP, Readiness.focus(listOf(p(ReadinessPart.SLEEP, Compare.WORSE), p(ReadinessPart.REACTION, Compare.BETTER))))
        assertEquals(Readiness.FOCUS_NORMAL, Readiness.focus(listOf(p(ReadinessPart.BODY, Compare.BETTER))))
        assertEquals(Readiness.FOCUS_NORMAL, Readiness.focus(emptyList()))
    }

    @Test fun slowReactionsGiveShortFlightFocus() {
        val r = Readiness.result(usual(20).copy(reactionMs = 380, lapses = 4, sleepH = 5.0), history(10))
        assertEquals(Compare.WORSE, r.parts.first { it.part == ReadinessPart.REACTION }.compare)
        assertEquals(Readiness.FOCUS_REACTION, r.focus)
    }

    // ---- today and file ----

    @Test fun todayScoreTakesLatestOfToday() {
        val cal = Calendar.getInstance()
        cal.set(2026, Calendar.DECEMBER, 23, 7, 0)
        val morning = cal.timeInMillis
        val h = listOf(
            ReadinessCheck(morning - day, score = 40),
            ReadinessCheck(morning, score = 60),
            ReadinessCheck(morning + 3600_000, score = 75)
        )
        assertEquals(75, Readiness.todayScore(h, morning + 5 * 3600_000))
        assertNull(Readiness.todayScore(h.take(1), morning))
    }

    @Test fun jsonRoundTrip() {
        val l = listOf(usual(1).copy(score = 70), ReadinessCheck(5, pulse = 60, sampleBody = true), ReadinessCheck(6, sleepH = 6.25))
        assertEquals(l, Readiness.fromJson(Readiness.toJson(l)))
        assertEquals(emptyList<ReadinessCheck>(), Readiness.fromJson("not json"))
        assertEquals(emptyList<ReadinessCheck>(), Readiness.fromJson(null))
    }

    // ---- breathing ----

    @Test fun breathingPhasesAndCounts() {
        val t = BreathingTimer(2)
        assertEquals(14_000L, t.cycleMs)
        assertEquals(9, t.rounds)        // 120 s / 14 s, nearest whole breath
        assertEquals(126_000L, t.totalMs)
        assertEquals(13, BreathingTimer(3).rounds)
        assertEquals(21, BreathingTimer(5).rounds)

        val f0 = t.at(0)
        assertEquals(BreathPhase.IN, f0.phase); assertEquals(4, f0.count); assertEquals(BreathingTimer.SMALL, f0.scale, 0.001f)
        assertEquals(3, t.at(1_500).count)
        assertEquals(BreathPhase.HOLD, t.at(4_000).phase); assertEquals(1f, t.at(5_000).scale, 0.001f)
        val out = t.at(8_000)
        assertEquals(BreathPhase.OUT, out.phase); assertEquals(6, out.count)
        assertEquals(1, t.at(13_999).count)
        assertEquals(2, t.at(14_000).round)
        assertEquals(BreathPhase.IN, t.at(14_000).phase)
        assertTrue(t.at(126_000).done)
        assertFalse(t.at(125_999).done)
    }

    @Test fun breathingScaleGrowsAndShrinks() {
        val t = BreathingTimer(2)
        val grow = (0..40).map { t.at(it * 100L).scale }
        assertTrue(grow.zipWithNext().all { (a, b) -> b >= a })
        val shrink = (80..140).map { t.at(it * 100L).scale }
        assertTrue(shrink.zipWithNext().all { (a, b) -> b <= a + 1e-6f })
    }

    @Test fun phaseChangeTicks() {
        val t = BreathingTimer(2)
        assertFalse(t.phaseChanged(1_000, 1_016))
        assertTrue(t.phaseChanged(3_990, 4_005))
        assertTrue(t.phaseChanged(7_990, 8_010))
        assertTrue(t.phaseChanged(13_990, 14_010))
        assertTrue(t.phaseChanged(125_990, 126_010))
        // Ticks over one routine: three per breath.
        var n = 0
        var prev = 0L
        var e = 16L
        while (e <= t.totalMs) { if (t.phaseChanged(prev, e)) n++; prev = e; e += 16 }
        assertEquals(9 * 3, n)
    }
}
