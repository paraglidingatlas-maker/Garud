package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourTag
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.game.ActivityEntry
import com.paraglidingatlas.garud.game.ActivityKind
import com.paraglidingatlas.garud.game.Cabinet
import com.paraglidingatlas.garud.game.Calls
import com.paraglidingatlas.garud.game.DFlight
import com.paraglidingatlas.garud.game.Discovery
import com.paraglidingatlas.garud.game.DiscoveryFacts
import com.paraglidingatlas.garud.game.Engine
import com.paraglidingatlas.garud.game.FeatureId
import com.paraglidingatlas.garud.game.FlightFacts
import com.paraglidingatlas.garud.game.GameFiles
import com.paraglidingatlas.garud.game.GameFlightRow
import com.paraglidingatlas.garud.game.GameState
import com.paraglidingatlas.garud.game.GameVerdict
import com.paraglidingatlas.garud.game.GoalKind
import com.paraglidingatlas.garud.game.Goals
import com.paraglidingatlas.garud.game.GroundEntry
import com.paraglidingatlas.garud.game.GroundFacts
import com.paraglidingatlas.garud.game.GroundKind
import com.paraglidingatlas.garud.game.GroundLog
import com.paraglidingatlas.garud.game.HeldReason
import com.paraglidingatlas.garud.game.Introduction
import com.paraglidingatlas.garud.game.JudgeSource
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.PilotStage
import com.paraglidingatlas.garud.game.Rules
import com.paraglidingatlas.garud.game.SeasonJson
import com.paraglidingatlas.garud.game.Trigger
import com.paraglidingatlas.garud.game.Trust
import com.paraglidingatlas.garud.game.WeekKind
import com.paraglidingatlas.garud.game.Weeks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** G1, fix agent X: the reviewer 1 logic findings (and reviewer 2 items 10 and 11). */
class G1FixXTest {
    private val t0 = 1_780_000_000_000L
    private val day = 86_400_000L

    private fun ff(
        id: String, t: Long = t0, trust: Trust = Trust.RECORDED, judge: JudgeState = JudgeState.JUDGED,
        gameVerdict: Verdict? = Verdict.GO, segments: Int = 1, held: Set<HeldReason> = emptySet(), tour: TourTag? = null,
        airtimeS: Long = 1800, atlas: String? = null, siteKey: String = "s"
    ) = FlightFacts(
        id, t, t + airtimeS * 1000, airtimeS, trust, true, false, 0.0, 0.0, siteKey, atlas, null, 0.0, 0, 0.0, false,
        judge, JudgeSource.SEEN, gameVerdict, gameVerdict, false, emptySet(), false, tour, false, null, segments, emptyList(),
        emptySet(), false, true, held, false
    )

    // Finding 2: active weeks count only flights whose gate allows green items.
    @Test
    fun activeWeeksLeaveOutPendingHeldSampleTourAndNoSegmentFlights() {
        val tour = TourTag("x", "Sample", TourRole.PILOT, sample = true)
        val flights = listOf(
            ff("ok"), ff("pending", judge = JudgeState.PENDING, gameVerdict = null), ff("held", held = setOf(HeldReason.SCARE_MARKED)),
            ff("tour", tour = tour), ff("drive", segments = 0), ff("red", gameVerdict = Verdict.NOGO), ff("sample", trust = Trust.SAMPLE)
        )
        val items = Weeks.items(flights, emptyList(), emptyList(), emptyList())
        assertEquals(1, items.count { it.kind == WeekKind.FLIGHT })
        // The engine's own gate wins when given: a flight it held does not count.
        assertTrue(Weeks.items(listOf(ff("ok")), emptyList(), emptyList(), emptyList(), mapOf("ok" to GameVerdict.HELD)).isEmpty())
    }

    // Finding 7: opening a site page is not a briefing read.
    @Test
    fun onlyABriefingReadMakesAWeekActive() {
        val opened = listOf(ActivityEntry(t0, ActivityKind.SITE_OPENED, "kerio"))
        assertTrue(Weeks.items(emptyList(), emptyList(), opened, emptyList()).isEmpty())
        val read = listOf(ActivityEntry(t0, ActivityKind.SITE_READ, "kerio"))
        assertEquals(listOf(WeekKind.BRIEFING), Weeks.items(emptyList(), emptyList(), read, emptyList()).map { it.kind })
    }

    // Reviewer 2, item 10: the rated goal needs flying, so no menu offers it.
    @Test
    fun noMenuOffersTheRatedGoal() {
        for (s in PilotStage.entries) assertFalse(s.name, GoalKind.RATED in Goals.menu(s))
    }

    // Finding 3: a flight from an Atlas site counts as stamped only when the passport holds that site.
    @Test
    fun aFlightIsStampedOnlyWhenThePassportHoldsItsSite() {
        val fl = listOf(ff("a", atlas = "kerio"), ff("b", atlas = "bir"))
        assertEquals(0.0, DiscoveryFacts.of(fl, 0, emptyList(), emptyList()).value(Trigger.ATLAS_SITE_FLIGHTS), 0.0)
        assertEquals(1.0, DiscoveryFacts.of(fl, 0, emptyList(), emptyList(), stamped = setOf("kerio")).value(Trigger.ATLAS_SITE_FLIGHTS), 0.0)
    }

    // Finding 11: "Your longest flight was {h} h" names the longest flight, not the newest 2 h one.
    @Test
    fun theLongestFlightCardNamesTheLongestFlight() {
        val facts = DiscoveryFacts(flights = listOf(
            DFlight("long", t0, 5 * 3600L), DFlight("newer", t0 + day, 2 * 3600L + 60), DFlight("short", t0 + 2 * day, 600)
        ))
        val i = Introduction(FeatureId.REMINDERS, Trigger.LONGEST_FLIGHT_H, 2.0, text = mapOf("en" to "Your longest flight was {h} h."), screen = "settings")
        assertEquals("long", facts.evidence(i)?.id)
        assertEquals("Your longest flight was 5 h.", Discovery.words(i, facts).line)
    }

    // Finding 5: the history summary leaves out what earns nothing.
    @Test
    fun historyFlightsAreOnlyThoseThatEarnGreen() {
        val rows = listOf(
            GameFlightRow(ff("a", trust = Trust.HISTORY), GameVerdict.GREEN_ONLY, null),
            GameFlightRow(ff("red", trust = Trust.HISTORY, gameVerdict = Verdict.NOGO), GameVerdict.NOTHING, null),
            GameFlightRow(ff("drive", trust = Trust.FRESH_IMPORT, segments = 0), GameVerdict.NOTHING, null),
            GameFlightRow(ff("pending", trust = Trust.HISTORY), GameVerdict.PENDING, null)
        )
        assertEquals(listOf("a"), Cabinet.historyFlights(rows).map { it.id })
    }

    // Finding 6: the rule texts say what earned them; both copies stay the same.
    @Test
    fun ruleTextsSayWhatEarnedThem() {
        val app = File("src/main/assets/game/rules.json").readText()
        assertEquals(app, File("../web/game/rules.json").readText())
        val rules = Rules.parse(app)
        fun text(id: String) = rules.rule(id)!!.text["en"].orEmpty()
        for (id in listOf("hours", "flying-days", "first-garud-flight")) assertTrue(id, text(id).contains("not outside your limits"))
        assertTrue(Rules.lint(app).isEmpty())
        // Reviewer 2, item 11: no XContest words for students, new and club pilots.
        val xc = Discovery.parse(app).filter { it.feature == FeatureId.XC_SCORE && PilotStage.CLUB in it.stages }
        assertTrue(xc.isNotEmpty())
        assertTrue(xc.none { it.text.values.any { t -> t.contains("XContest") } })
    }

    // Finding 8: a file that is there but does not read is set aside, not overwritten.
    @Test
    fun aBrokenFileIsSetAsideBeforeAWrite() {
        val dir = Files.createTempDirectory("g1fx").toFile()
        try {
            val f = File(dir, "ground.json")
            assertNull(GameFiles.setAsideIfBroken(f, 1L) { GroundLog.reads(it) }) // missing: nothing to do
            f.writeText(GroundLog.encode(emptyList()))
            assertNull(GameFiles.setAsideIfBroken(f, 2L) { GroundLog.reads(it) }) // reads: kept
            f.writeText("{\"version\": 1, \"entries\": [") // cut short
            val bad = GameFiles.setAsideIfBroken(f, 3L) { GroundLog.reads(it) }
            assertNotNull(bad)
            assertEquals("ground.json.bad-3", bad!!.name)
            assertEquals("{\"version\": 1, \"entries\": [", bad.readText())
            assertFalse(f.exists())
            f.writeText("")
            assertNull(GameFiles.setAsideIfBroken(f, 4L) { GroundLog.reads(it) }) // empty reads as empty
        } finally { dir.deleteRecursively() }
        assertFalse(GroundLog.reads("{}"))
        assertFalse(Calls.reads("{\"calls\": 3}"))
        assertTrue(Calls.reads(Calls.encode(emptyList())))
        assertTrue(SeasonJson.reads("{}"))
        assertFalse(SeasonJson.reads("not json"))
        assertFalse(Discovery.reads("[1"))
    }

    // Finding 10: a run that read an entry deleted meanwhile neither gives nor takes back its award.
    @Test
    fun aDeleteDuringARunCausesNoFlip() {
        val rules = Rules.parse(File("src/main/assets/game/rules.json").readText())
        val now = t0 + 10 * day
        fun ground(vararg e: GroundEntry) = GroundFacts(nowMs = now, zone = "UTC", groundLog = e.toList())
        val w = GroundEntry("w", now - 2 * day, GroundKind.WALKED_DOWN)
        val v = GroundEntry("v", now - day, GroundKind.WALKED_DOWN)
        val (s1, _) = Engine.diff(GameState(), Engine.evaluate(rules, emptyList(), ground(w, v)), rules, now)
        val a1 = s1.award("walked-down")!!
        assertEquals("ground:w", a1.ref)
        // "w" is deleted while a run that had read it is still going.
        val deleted = s1.copy(tombstones = s1.tombstones + "ground:w")
        val (s2, d2) = Engine.diffFresh(deleted, Engine.evaluate(rules, emptyList(), ground(w, v)), rules, now)
        assertTrue(d2.revoked.isEmpty())
        assertEquals(a1, s2.award("walked-down"))
        // The next run, without "w", keeps it from "v".
        val (s3, d3) = Engine.diffFresh(s2, Engine.evaluate(rules, emptyList(), ground(v)), rules, now)
        assertTrue(d3.revoked.isEmpty() && d3.new.isEmpty())
        assertEquals("ground:v", s3.award("walked-down")!!.ref)
        // A run that read a deleted entry never gives a new award from it.
        val (s4, d4) = Engine.diffFresh(GameState(tombstones = setOf("ground:w")), Engine.evaluate(rules, emptyList(), ground(w)), rules, now)
        assertTrue(d4.new.isEmpty() && s4.awards.isEmpty())
        // Without anything deleted it is the plain diff.
        val ev = Engine.evaluate(rules, emptyList(), ground(w))
        assertEquals(Engine.diff(GameState(), ev, rules, now), Engine.diffFresh(GameState(), ev, rules, now))
    }
}
