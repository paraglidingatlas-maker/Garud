package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.Reason
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.game.ActivityKind
import com.paraglidingatlas.garud.game.Award
import com.paraglidingatlas.garud.game.Cabinet
import com.paraglidingatlas.garud.game.CabinetNames
import com.paraglidingatlas.garud.game.DebriefGame
import com.paraglidingatlas.garud.game.FlightFacts
import com.paraglidingatlas.garud.game.GameFlightRow
import com.paraglidingatlas.garud.game.GameState
import com.paraglidingatlas.garud.game.GameVerdict
import com.paraglidingatlas.garud.game.GroundFacts
import com.paraglidingatlas.garud.game.JudgeSource
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.Judgement
import com.paraglidingatlas.garud.game.PilotStage
import com.paraglidingatlas.garud.game.RuleProgress
import com.paraglidingatlas.garud.game.RuleSet
import com.paraglidingatlas.garud.game.Rules
import com.paraglidingatlas.garud.game.Shelf
import com.paraglidingatlas.garud.game.Trust
import com.paraglidingatlas.garud.ui.BentoLayouts
import com.paraglidingatlas.garud.ui.EmblemShape
import com.paraglidingatlas.garud.ui.Moment
import com.paraglidingatlas.garud.ui.Sz
import com.paraglidingatlas.garud.ui.TileId
import com.paraglidingatlas.garud.ui.TrophyHome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** G1.1, builder A: the cabinet's shelves, the next ones, the words, the debrief tile's lines and the home pieces. */
class G1ATest {
    private val rules = Rules.parse(File("src/main/assets/game/rules.json").readText())
    private val day = 86_400_000L
    private val t0 = 1_798_000_000_000L
    private val names = CabinetNames(
        sites = mapOf("kerio-valley" to "Kerio Valley"), regions = mapOf("kenya" to "Kenya"), skills = mapOf("big_ears" to "Big ears")
    )
    private val ground = GroundFacts(nowMs = t0 + 100 * day, stage = PilotStage.CLUB)

    private fun award(key: String, rule: String, tier: Double? = null, each: String? = null, ev: List<String> = emptyList(),
                      at: Long = t0, found: Long = t0, history: Boolean = false, ref: String? = null) =
        Award(key, rule, 1, tier, each, ev, at, found, history, ref = ref)

    private fun ff(id: String, trust: Trust = Trust.RECORDED, judge: JudgeState = JudgeState.JUDGED, gameVerdict: Verdict = Verdict.GO,
                   segments: Int = 1) = FlightFacts(
        id, t0, t0 + 1_800_000, 1800, trust, true, false, 0.0, 0.0, "s-$id", null, null, 0.0, 0, 0.0, false,
        judge, JudgeSource.SEEN, gameVerdict, gameVerdict, false, setOf(ActivityKind.GONOGO_OPENED), false, null, false, null, segments,
        emptyList(), emptySet(), false, true, emptySet(), false
    )

    private fun shelves(state: GameState, progress: Map<String, RuleProgress> = emptyMap(), g: GroundFacts = ground, r: RuleSet = rules) =
        Cabinet.shelves(state, r, progress, g, names, 0L)

    @Test
    fun g1aJourneysShowNothingBeforeItIsEarned() {
        val empty = shelves(GameState(), mapOf("hours" to RuleProgress("hours", 8.0, 10.0), "sites" to RuleProgress("sites", 2.0, 3.0)))
        assertTrue(empty.none { it.shelf == Shelf.JOURNEYS })
        assertTrue(empty.any { it.shelf == Shelf.CRAFT } && empty.any { it.shelf == Shelf.JUDGEMENT })
        val one = shelves(GameState(awards = listOf(award("hours:10", "hours", 10.0, ev = listOf("f1")))),
            mapOf("hours" to RuleProgress("hours", 12.0, 25.0)))
        val j = one.single { it.shelf == Shelf.JOURNEYS }
        assertEquals(listOf("10 hours in the air"), j.groups.flatMap { g -> g.earned.map { it.title } })
        assertTrue(j.groups.all { it.next.isEmpty() })
    }

    @Test
    fun g1aCraftAndJudgementShowTheNextOneWithProgress() {
        val p = mapOf("good-call" to RuleProgress("good-call", 3.0, 5.0), "kite-time" to RuleProgress("kite-time", 2.54, 5.0))
        val s = shelves(GameState(awards = listOf(award("good-call:1", "good-call", 1.0, ref = "call:a"))), p)
        val calls = s.single { it.shelf == Shelf.JUDGEMENT }.groups.single { it.id == "calls" }
        assertEquals(listOf("Good calls: 1"), calls.earned.map { it.title })
        val next = calls.next.first()
        assertEquals("Good calls: 5", next.title)
        assertTrue(next.showsBar)
        assertEquals("3 of 5", Cabinet.progressText(next.rule, next.progress!!))
        assertTrue(calls.next.size <= Cabinet.NEXT_PER_GROUP)
        val kite = s.single { it.shelf == Shelf.CRAFT }.groups.single { it.id == "ground-handling" }.next.single()
        assertEquals("5 h of ground handling", kite.title)
        assertEquals("2.5 of 5 h", Cabinet.progressText(kite.rule, kite.progress!!))
        // A switch: shown as a next one until it is earned, without a bar.
        val safety = s.single { it.shelf == Shelf.JUDGEMENT }.groups.single { it.id == "safety" }
        assertEquals(listOf("Reserve ready", "SOS contact set"), safety.next.map { it.title })
        assertFalse(safety.next.first().showsBar)
        val set = shelves(GameState(awards = listOf(award("reserve-in-date", "reserve-in-date"), award("sos-contact", "sos-contact"))))
        val safety2 = set.single { it.shelf == Shelf.JUDGEMENT }.groups.single { it.id == "safety" }
        assertEquals(listOf("Retrieve contact set", "Crash detection on"), safety2.next.map { it.title })
        // Every tier done: no next one. "0 of 1" is no bar.
        val done = Cabinet.next(rules.rule("good-call")!!, GameState(), mapOf("good-call" to RuleProgress("good-call", 30.0, null)), ground)
        assertNull(done)
        val first = Cabinet.next(rules.rule("gear-care")!!, GameState(), mapOf("gear-care" to RuleProgress("gear-care", 0.0, 1.0)), ground)!!
        assertFalse(first.showsBar)
        // "each" rules have no single next one.
        assertNull(Cabinet.next(rules.rule("licence-skill")!!, GameState(), emptyMap(), ground))
    }

    @Test
    fun g1aRulesForAnotherStageAreHidden() {
        val text = File("src/main/assets/game/rules.json").readText()
            .replace("\"id\": \"breathe-first\", \"rev\": 1,", "\"id\": \"breathe-first\", \"rev\": 1, \"stages\": [\"xc\"],")
        val r = Rules.parse(text)
        assertEquals(setOf(PilotStage.XC), r.rule("breathe-first")!!.stages)
        val p = mapOf("breathe-first" to RuleProgress("breathe-first", 4.0, 10.0))
        val rule = r.rule("breathe-first")!!
        assertNull(Cabinet.next(rule, GameState(), p, ground))
        assertEquals("Breathe first", Cabinet.next(rule, GameState(), p, ground.copy(stage = PilotStage.XC))!!.title)
        // Tier rows of an earned item for another stage list no next tier either.
        val item = Cabinet.items(GameState(awards = listOf(award("breathe-first", "breathe-first", ev = listOf("f")))), r, names, 0L).single()
        assertTrue(Cabinet.tierRows(item, p["breathe-first"], ground).isEmpty())
    }

    @Test
    fun g1aRetiredAndDroppedRules() {
        // A v0 award whose rule v1 dropped is not shown; a rule still in the file but retired keeps its award, no next one.
        val text = File("src/main/assets/game/rules.json").readText()
            .replace("\"id\": \"honest-log\", \"rev\": 1,", "\"id\": \"honest-log\", \"rev\": 1, \"retired\": true,")
        val r = Rules.parse(text)
        val state = GameState(awards = listOf(award("flights:10", "flights", 10.0, ev = listOf("f")), award("honest-log:10", "honest-log", 10.0, ev = listOf("f"))))
        val items = Cabinet.items(state, r, names, 0L)
        assertEquals(listOf("honest-log"), items.map { it.rule.id })
        val honest = Cabinet.shelves(state, r, mapOf("honest-log" to RuleProgress("honest-log", 12.0, 25.0)), ground, names, 0L)
            .single { it.shelf == Shelf.JUDGEMENT }.groups.single { it.id == "honest" }
        assertEquals(1, honest.earned.size)
        assertTrue(honest.next.isEmpty())
        assertTrue(Cabinet.tierRows(items.single(), RuleProgress("honest-log", 12.0, 25.0), ground).none { it.second == null })
    }

    @Test
    fun g1aWordsUseSiteRegionAndSkillNames() {
        fun t(key: String, rule: String, each: String?, tier: Double? = null) =
            Cabinet.title(rules.rule(rule), award(key, rule, tier, each), names)
        assertEquals("Kerio Valley", t("atlas-site:kerio-valley", "atlas-site", "kerio-valley"))
        assertEquals("Kenya", t("atlas-region:kenya", "atlas-region", "kenya"))
        assertEquals("Signed off: Big ears", t("licence-skill:big_ears", "licence-skill", "big_ears"))
        assertEquals("Signed off: Top landing", t("licence-skill:top_landing", "licence-skill", "top_landing")) // id, made readable
        assertEquals("Briefed: Kerio Valley", t("briefed:kerio-valley", "briefed", "kerio-valley"))
        assertEquals("Said how 25 flights felt after landing.", Cabinet.words(rules.rule("honest-log"), award("honest-log:25", "honest-log", 25.0), names))
        assertEquals("Read the site guide before your first flight at Kerio Valley.",
            Cabinet.words(rules.rule("briefed"), award("briefed:kerio-valley", "briefed", null, "kerio-valley"), names))
        // The real skill labels come from the licence checklist, the pilot's federation first.
        val real = Cabinet.names(null, "BHPA")
        assertEquals("Big ears", real.skills["big_ears"])
        assertEquals("B-line stall or spiral dive", real.skills["descent"])
        assertEquals("Spiral dive", Cabinet.names(null, "DHV").skills["descent"])
    }

    @Test
    fun g1aTiersFoldIntoOneItemAndNewMarks() {
        val state = GameState(awards = listOf(
            award("kite-time:1", "kite-time", 1.0, at = t0, found = t0, ref = "ground:a"),
            award("kite-time:5", "kite-time", 5.0, at = t0 + day, found = t0 + 2 * day, ref = "ground:b"),
            award("atlas-site:kerio-valley", "atlas-site", null, "kerio-valley", listOf("f"), found = t0 + 3 * day, history = true)
        ))
        val items = Cabinet.items(state, rules, names, t0 + day)
        val kite = items.single { it.rule.id == "kite-time" }
        assertEquals("5 h of ground handling", kite.title)
        assertEquals(2, kite.tiers.size)
        assertTrue(kite.isNew)
        assertFalse(items.single { it.rule.id == "atlas-site" }.isNew) // history comes as one summary, never a "New"
        assertEquals("kite-time:5", Cabinet.newest(items.filter { !it.history })!!.award.key)
        val rows = Cabinet.tierRows(kite, RuleProgress("kite-time", 6.0, 10.0), ground)
        assertEquals(listOf(1.0, 5.0, 10.0), rows.map { it.first })
        assertNull(rows.last().second)
        // Journeys never lists a tier not yet earned.
        val hours = Cabinet.items(GameState(awards = listOf(award("hours:10", "hours", 10.0, ev = listOf("f")))), rules, names, 0L).single()
        assertEquals(listOf(10.0), Cabinet.tierRows(hours, RuleProgress("hours", 12.0, 25.0), ground).map { it.first })
    }

    @Test
    fun g1aEvidenceLines() {
        val d: (Long) -> String = { "1 May 2027" }
        assertEquals("A flight on 1 May 2027", Cabinet.evidenceLine(award("k", "hours", ev = listOf("f")), names, d))
        assertEquals("From your history: a flight on 1 May 2027", Cabinet.evidenceLine(award("k", "hours", ev = listOf("f"), history = true), names, d))
        assertEquals("Logged in your ground log on 1 May 2027", Cabinet.evidenceLine(award("k", "kite-time", ref = "ground:x"), names, d))
        assertEquals("A Good Call on 1 May 2027", Cabinet.evidenceLine(award("k", "good-call", ref = "call:x"), names, d))
        assertEquals("Signed in your licence logbook on 1 May 2027: Big ears", Cabinet.evidenceLine(award("k", "licence-skill", ref = "skill:big_ears"), names, d))
        assertEquals("Set on 1 May 2027", Cabinet.evidenceLine(award("k", "sos-contact"), names, d))
    }

    @Test
    fun g1aDebriefLines() {
        fun row(f: FlightFacts, gate: GameVerdict, j: Judgement? = null) = GameFlightRow(f, gate, j)
        val st = GameState(awards = listOf(award("first-garud-flight", "first-garud-flight", ev = listOf("f1")), award("hours:10", "hours", 10.0, ev = listOf("f0"))))
        fun deb(id: String, sample: Boolean, r: GameFlightRow?) = Cabinet.debrief(id, sample, r, st, rules, names, 0L)
        assertEquals(DebriefGame.Line(Cabinet.SAMPLE_LINE), deb("demo-1", true, null))
        assertEquals(DebriefGame.Line(Cabinet.SAMPLE_LINE), deb("x", false, row(ff("x", trust = Trust.SAMPLE), GameVerdict.NOTHING)))
        assertEquals(DebriefGame.Line(Cabinet.PENDING_LINE), deb("p", false, row(ff("p", judge = JudgeState.PENDING), GameVerdict.PENDING)))
        assertEquals(DebriefGame.None, deb("h", false, row(ff("h"), GameVerdict.HELD)))
        assertEquals(DebriefGame.None, deb("n", false, null))
        assertEquals(DebriefGame.None, deb("g", false, row(ff("g"), GameVerdict.FULL))) // counts, nothing new on it
        val j = Judgement(t0, t0 + 1, 0.0, 0.0, 0.0, JudgeState.JUDGED, gameVerdict = Verdict.NOGO,
            gameReasons = listOf(Reason(Verdict.CLOSE, LimitKind.WIND, 20.0, 22.0), Reason(Verdict.NOGO, LimitKind.GUST, 28.0, 25.0)))
        assertEquals(DebriefGame.Line("This flight started outside your limits (gusts 28 km/h, your limit 25), so it does not count for trophies."),
            deb("r", false, row(ff("r", gameVerdict = Verdict.NOGO), GameVerdict.NOTHING, j)))
        assertEquals(DebriefGame.Line("This flight started outside your limits, so it does not count for trophies."),
            deb("r", false, row(ff("r", gameVerdict = Verdict.NOGO), GameVerdict.NOTHING)))
        assertEquals(DebriefGame.Line(Cabinet.MOCK_LINE), deb("m", false, row(ff("m", trust = Trust.MOCK), GameVerdict.NOTHING)))
        assertEquals(DebriefGame.Line(Cabinet.NO_SEGMENT_LINE), deb("z", false, row(ff("z", segments = 0), GameVerdict.NOTHING)))
        val earned = deb("f1", false, row(ff("f1"), GameVerdict.FULL)) as DebriefGame.Earned
        assertEquals(listOf("First flight with Garud"), earned.items.map { it.title })
        // Never an em-dash or an exclamation mark in the lines.
        listOf(Cabinet.SAMPLE_LINE, Cabinet.PENDING_LINE, Cabinet.MOCK_LINE, Cabinet.TOUR_SAMPLE_LINE, Cabinet.NO_SEGMENT_LINE)
            .forEach { assertFalse(it.contains('\u2014') || it.contains('!')) }
    }

    @Test
    fun g1aTheProgressTileIsAddedToSavedLayoutsOnce() {
        val morning = BentoLayouts.encode(listOf(TileId.HERO to Sz.L, TileId.START to Sz.M))
        val landed = BentoLayouts.encode(listOf(TileId.FLIGHT to Sz.L, TileId.TROPHIES to Sz.M))
        val launch = BentoLayouts.encode(listOf(TileId.START to Sz.L))
        val writes = TrophyHome.appendOnce(false, mapOf(Moment.MORNING to morning, Moment.LANDED to landed, Moment.LAUNCH to launch))
        assertEquals(setOf(Moment.MORNING), writes.keys) // landed has it already; "At launch" never
        assertEquals(TileId.TROPHIES to Sz.S, BentoLayouts.decode(writes[Moment.MORNING])!!.last())
        assertTrue(TrophyHome.appendOnce(true, mapOf(Moment.MORNING to morning)).isEmpty())
        assertTrue(TrophyHome.appendOnce(false, mapOf(Moment.MORNING to null, Moment.LANDED to null)).isEmpty()) // defaults stay defaults
        assertFalse(Moment.LAUNCH in TrophyHome.MOMENTS)
    }

    @Test
    fun g1aHistorySummary() {
        assertEquals("Found in your history: 214 h, 31 sites, Kerio Valley stamp", Cabinet.historyLine(214.2, 31, listOf("Kerio Valley")))
        assertEquals("Found in your history: 3 h, 1 site, Kerio Valley stamp and 2 more", Cabinet.historyLine(3.0, 1, listOf("Kerio Valley", "A", "B")))
        assertEquals("Found in your history: 20 min, 1 site", Cabinet.historyLine(1.0 / 3, 1, emptyList()))
        assertNull(Cabinet.historyLine(0.0, 0, emptyList()))
        val rows = listOf(
            GameFlightRow(ff("a", trust = Trust.HISTORY), GameVerdict.GREEN_ONLY, null),
            GameFlightRow(ff("b", trust = Trust.FRESH_IMPORT), GameVerdict.GREEN_ONLY, null),
            GameFlightRow(ff("c"), GameVerdict.FULL, null),
            GameFlightRow(ff("d", trust = Trust.SAMPLE), GameVerdict.NOTHING, null)
        )
        val st = GameState(awards = listOf(award("atlas-site:kerio-valley", "atlas-site", null, "kerio-valley", listOf("a"), history = true)))
        assertEquals("Found in your history: 1 h, 2 sites, Kerio Valley stamp", Cabinet.historySummary(rows, st, rules, names))
        assertNull(Cabinet.historySummary(rows.drop(2), GameState(), rules, names))
    }

    @Test
    fun g1aEmblemsArePlainShapesInsideTheRing() {
        Shelf.entries.forEach { s ->
            val pts = EmblemShape.lines(s).flatten()
            assertTrue(pts.isNotEmpty())
            assertTrue(pts.all { (x, y) -> x * x + y * y < 0.81f }) // inside the ring's inner edge
        }
    }
}
