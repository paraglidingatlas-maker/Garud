package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightForm
import com.paraglidingatlas.garud.data.FlightNotes
import com.paraglidingatlas.garud.data.FormLevel
import com.paraglidingatlas.garud.data.FormSign
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.Journal
import com.paraglidingatlas.garud.data.JournalFlight
import com.paraglidingatlas.garud.data.JournalTag
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.MorningAims
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.ReadinessCheck
import com.paraglidingatlas.garud.data.Sharp
import com.paraglidingatlas.garud.data.Sharpnesses
import com.paraglidingatlas.garud.ui.Router
import com.paraglidingatlas.garud.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** Pack B (chat 34): flight form. Three words, learning first, a flag only when two signs agree, caution only. */
class PackBTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 86_400_000L
    private val t0 = 1_798_000_000_000L

    /** [n] usual mornings: 7 h sleep, quality 4, 330 ms, 1 lapse, pulse 55, variability 50. */
    private fun usual(n: Int) = (0 until n).map {
        ReadinessCheck(t0 + it * day, sleepH = 7.0, sleepQuality = 4, reactionMs = 330, lapses = 1, pulse = 55, rmssdMs = 50, score = 70)
    }
    private fun today(n: Int, sleepH: Double = 7.0, q: Int = 4, ms: Int = 330, lapses: Int = 1, pulse: Int = 55, rmssd: Int = 50) =
        ReadinessCheck(t0 + n * day, sleepH = sleepH, sleepQuality = q, reactionMs = ms, lapses = lapses, pulse = pulse, rmssdMs = rmssd, score = 64)

    // ---------- learning first ----------

    @Test fun nothingIsJudgedUntilSevenMornings() {
        val bad = today(3, sleepH = 4.0, ms = 420, pulse = 70)
        val f = FlightForm.of(bad, usual(3), utc)
        assertEquals(FormLevel.LEARNING, f.level)
        assertEquals(4, f.mornings)
        assertFalse(f.flag)
        assertEquals("Learning you", FlightForm.word(f))
        assertEquals("Morning 4 of 7. Nothing is judged until then.", FlightForm.line(f))
        // The seventh morning is judged. Two checks on one day are one morning.
        assertEquals(FormLevel.BELOW, FlightForm.of(today(6, sleepH = 4.0, ms = 420), usual(6), utc).level)
        assertEquals(3, FlightForm.mornings(usual(3) + usual(3).map { it.copy(timeMs = it.timeMs + 3600_000) }, utc))
        assertEquals(0, FlightForm.mornings(listOf(ReadinessCheck(t0)), utc)) // every part skipped
    }

    // ---------- three words, and a flag only when two signs agree ----------

    @Test fun steadyOneSignOffAndBelowYourUsual() {
        val h = usual(10)
        val steady = FlightForm.of(today(10), h, utc)
        assertEquals(FormLevel.STEADY, steady.level); assertEquals("Steady", FlightForm.word(steady))
        assertTrue(steady.moved.isEmpty())
        // A better morning than usual is still only "Steady": the form never says go.
        val better = FlightForm.of(today(10, sleepH = 9.0, ms = 290, pulse = 49, rmssd = 70), h, utc)
        assertEquals(FormLevel.STEADY, better.level)
        assertFalse(FlightForm.line(better).lowercase().contains("go "))
        // One sign off: said, but no flag.
        val one = FlightForm.of(today(10, sleepH = 5.5), h, utc)
        assertEquals(FormLevel.ONE_OFF, one.level); assertFalse(one.flag)
        assertEquals(listOf(FormSign.SLEEP_HOURS), one.moved.map { it.sign })
        assertEquals("Sleep 5.5 h, your usual 7 h", one.moved.single().text)
        // Two signs that agree: the flag, with the signs that are off first.
        val two = FlightForm.of(today(10, sleepH = 5.5, pulse = 61, rmssd = 56), h, utc)
        assertEquals(FormLevel.BELOW, two.level); assertTrue(two.flag)
        assertEquals("Below your usual", FlightForm.word(two))
        assertTrue(two.moved.take(2).all { it.off })
        assertEquals(64, two.score)
        assertEquals(FlightForm.VERSION, two.version)
        assertEquals("Flight form v1", FlightForm.versionText(two))
    }

    @Test fun aSmallChangeIsNotASignAndAtMostThreeAreNamed() {
        val h = usual(10)
        // Half an hour less sleep and 10 ms slower: under the line for "off".
        assertEquals(FormLevel.STEADY, FlightForm.of(today(10, sleepH = 6.5, ms = 340), h, utc).level)
        val all = FlightForm.of(today(10, sleepH = 4.0, q = 1, ms = 450, lapses = 6, pulse = 70, rmssd = 25), h, utc)
        assertEquals(3, all.moved.size)
        assertEquals(6, FlightForm.signs(today(10, sleepH = 4.0, q = 1, ms = 450, lapses = 6, pulse = 70, rmssd = 25), h).size)
    }

    @Test fun aSignNeedsAUsualValueAndABodyOfTheSameSource() {
        val h = usual(10)
        // A watch's pulse has no usual value among strap mornings: it is no sign.
        val watch = today(10, pulse = 80, rmssd = 20).copy(bodySource = "hc:watch")
        assertEquals(FormLevel.STEADY, FlightForm.of(watch, h, utc).level)
        // An invented (demo) pulse is never a sign.
        assertEquals(FormLevel.STEADY, FlightForm.of(today(10, pulse = 80, rmssd = 20).copy(sampleBody = true), h, utc).level)
        // Only sleep typed in: one sign can be off, never a flag on its own... unless the quality agrees.
        val sleepOnly = ReadinessCheck(t0 + 10 * day, sleepH = 5.0, sleepQuality = 2)
        assertEquals(FormLevel.BELOW, FlightForm.of(sleepOnly, h, utc).level)
        assertEquals(FormLevel.ONE_OFF, FlightForm.of(sleepOnly.copy(sleepQuality = 4), h, utc).level)
    }

    @Test fun todayReadsTheLatestCheckOfTheDayAgainstTheEarlierOnes() {
        val h = usual(10)
        assertNull(FlightForm.today(h, t0 + 12 * day, utc))
        val f = FlightForm.today(h + today(10, sleepH = 5.5), t0 + 10 * day + 3600_000, utc)!!
        assertEquals(FormLevel.ONE_OFF, f.level)
        assertEquals(11, f.mornings)
    }

    @Test fun theWordsNeverEncourageAndAreNotMedical() {
        val texts = FormLevel.entries.map { FlightForm.line(FlightForm.of(today(10), usual(10), utc).copy(level = it, mornings = 3)) } + FlightForm.causes()
        val banned = listOf("good to go", "ready to fly", "go fly", "diagnos", "illness", "disease", "treat", "medical", "doctor", "fever", "infection")
        texts.forEach { t -> banned.forEach { b -> assertFalse("\"$t\" has \"$b\"", t.lowercase().contains(b)) } }
        assertEquals(6, FlightForm.causes().size)
    }

    // ---------- beside the weather verdict, never inside it; and it can be hidden ----------

    @Test fun readinessNoLongerChangesAnHour() {
        val f = GoNoGo.sample("2026-12-24")
        val limits = com.paraglidingatlas.garud.data.PersonalLimits.of(Prefs())
        val now = 1_798_106_400_000L
        val plain = GoNoGo.days(f, 0.0, limits, now)
        val low = GoNoGo.days(f, 0.0, limits, now, com.paraglidingatlas.garud.data.ReadinessNote(20))
        assertEquals(plain.map { d -> d.hours.map { it.verdict to it.reasons.size } }, low.map { d -> d.hours.map { it.verdict to it.reasons.size } })
    }

    @Test fun flightFormCanBeHiddenAndTheSwitchIsKept() {
        assertTrue(Prefs().showForm)
        assertEquals(false, Prefs(showForm = false).toMap()["set.showForm"])
    }

    // ---------- how sharp ----------

    private fun e(daysAgo: Int, airS: Long, sample: Boolean = false, now: Long = t0 + 400 * day) =
        LogbookEntry("f$daysAgo", now - daysAgo * day, airS, 5f, 2000, null, "Iten", "", "", sample, false, 0.67, 35.5)

    @Test fun currencyFromAirtimeInPlainWords() {
        val now = t0 + 400 * day
        assertEquals(Sharp.NONE, Sharpnesses.of(emptyList(), now, utc).level)
        assertEquals(Sharp.NONE, Sharpnesses.of(listOf(e(2, 9000, sample = true)), now, utc).level)
        val current = Sharpnesses.of(listOf(e(3, 3600), e(10, 3600), e(30, 3600), e(200, 99999)), now, utc)
        assertEquals(Sharp.CURRENT, current.level); assertEquals("Current", Sharpnesses.word(current))
        assertEquals(3600L, current.week1S); assertEquals(3 * 3600L, current.week6S)
        assertEquals("3 h 0 min in the last six weeks, 1 h 0 min in the last seven days.", Sharpnesses.line(current))
        // A little flying, or a gap of more than three weeks: getting back.
        assertEquals(Sharp.GETTING_BACK, Sharpnesses.of(listOf(e(3, 1800)), now, utc).level)
        assertEquals(Sharp.GETTING_BACK, Sharpnesses.of(listOf(e(25, 3 * 3600)), now, utc).level)
        // Nothing in six weeks: rusty, with advice that only adds caution.
        val rusty = Sharpnesses.of(listOf(e(50, 5 * 3600)), now, utc)
        assertEquals(Sharp.RUSTY, rusty.level)
        assertTrue(Sharpnesses.line(rusty).contains("Ground handle first"))
        assertNull(Sharpnesses.bigWeekLine(current))
    }

    @Test fun aWeekFarAboveTheHabitIsACautionNotAPraise() {
        val now = t0 + 400 * day
        val big = Sharpnesses.of(listOf(e(1, 3 * 3600), e(2, 2 * 3600), e(3, 2 * 3600), e(30, 1800)), now, utc)
        assertTrue(big.bigWeek)
        assertTrue(Sharpnesses.bigWeekLine(big)!!.contains("rest day"))
        // The same seven hours for a pilot who flies that much every week is just a week.
        val habit = (0 until 6).flatMap { w -> listOf(e(1 + w * 7, 4 * 3600), e(3 + w * 7, 3 * 3600)) }
        assertFalse(Sharpnesses.of(habit, now, utc).bigWeek)
    }

    // ---------- the journal ----------

    private fun jf(d: Int, yes: Set<String>?, stress: Int? = 2, conf: Int? = 4, airS: Long = 3600) = JournalFlight(t0 + d * day, yes, stress, conf, airS)

    @Test fun aPatternNeedsFiveYesAndFiveNoDays() {
        val four = (0 until 4).map { jf(it, setOf("sleep"), stress = 4) } + (10 until 20).map { jf(it, emptySet()) }
        val p4 = Journal.patterns(four, utc).first { it.tag == JournalTag.SLEPT_BADLY }
        assertFalse(p4.ready); assertTrue(p4.lines.isEmpty())
        assertEquals("4 yes, 10 no: a pattern shows after 5 of each", Journal.progress(p4))
        val five = four + jf(5, setOf("sleep"), stress = 4)
        val p5 = Journal.patterns(five, utc).first { it.tag == JournalTag.SLEPT_BADLY }
        assertTrue(p5.ready)
        assertEquals(listOf("You rated the stress higher: 4.0 against 2.0 on other days"), p5.lines)
        // Flights whose journal was not filled in are neither yes nor no; three flights on one day are one day.
        val unfilled = five + (30 until 40).map { jf(it, null, stress = 5) } + listOf(jf(5, setOf("sleep")), jf(5, setOf("sleep")))
        val p = Journal.patterns(unfilled, utc).first { it.tag == JournalTag.SLEPT_BADLY }
        assertEquals(5, p.yes); assertEquals(10, p.no)
    }

    @Test fun noClearDifferenceSaysSoAndAirtimeNeedsABigGap() {
        val same = (0 until 6).map { jf(it, setOf("alone")) } + (10 until 16).map { jf(it, emptySet()) }
        val p = Journal.patterns(same, utc).first { it.tag == JournalTag.ALONE }
        assertTrue(p.ready); assertTrue(p.lines.isEmpty())
        val short = (0 until 6).map { jf(it, setOf("drive"), airS = 1200) } + (10 until 16).map { jf(it, emptySet(), airS = 3600) }
        assertEquals(listOf("You flew shorter: 20 min against 1 h 0 min on other days"),
            Journal.patterns(short, utc).first { it.tag == JournalTag.LONG_DRIVE }.lines)
        assertEquals(setOf("sleep"), Journal.clean(listOf("sleep", "nonsense")))
    }

    @Test fun theJournalIsKeptWithTheFlightAndNoIsARealAnswer() {
        val none = FlightFiles.notesFrom(FlightFiles.notesJson(FlightNotes()))
        assertNull(none.journal)
        assertEquals(emptySet<String>(), FlightFiles.notesFrom(FlightFiles.notesJson(FlightNotes(journal = emptySet()))).journal)
        assertEquals(setOf("alone", "sleep"), FlightFiles.notesFrom(FlightFiles.notesJson(FlightNotes(journal = setOf("sleep", "alone")))).journal)
    }

    // ---------- the morning report ----------

    @Test fun theAimsOfferedAreCautiousFirstAndNeverAFigureToChase() {
        val below = FlightForm.of(today(10, sleepH = 5.0, pulse = 62), usual(10), utc)
        val rusty = Sharpnesses.of(listOf(e(50, 3600)), t0 + 400 * day, utc)
        assertEquals(listOf("Ground handle before I fly", "Keep it short and simple", "Pick my landing field before take-off"), MorningAims.offer(below, rusty))
        val plain = MorningAims.offer(null, null)
        assertEquals(3, plain.size)
        (plain + MorningAims.offer(below, rusty)).forEach { a -> assertFalse(a, listOf("km", "hour", "higher", "further", "longer").any { it in a.lowercase() }) }
        assertEquals("2026-12-23", MorningAims.dayKey(1_798_000_000_000L, utc))
        assertEquals(MorningAims.MAX, MorningAims.tidy("x".repeat(99)).length)
        val r = Router(); r.open(Screen.Morning)
        assertEquals(r.stack.value, Router.restore(r.save()).stack.value)
    }
}
