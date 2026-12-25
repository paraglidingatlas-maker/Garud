package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourTag
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.game.ActivityKind
import com.paraglidingatlas.garud.game.Award
import com.paraglidingatlas.garud.game.Engine
import com.paraglidingatlas.garud.game.FlightFacts
import com.paraglidingatlas.garud.game.GameState
import com.paraglidingatlas.garud.game.GameStateJson
import com.paraglidingatlas.garud.game.GoodCallFact
import com.paraglidingatlas.garud.game.GroundEntry
import com.paraglidingatlas.garud.game.GroundFacts
import com.paraglidingatlas.garud.game.GroundKind
import com.paraglidingatlas.garud.game.JudgeSource
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.Metric
import com.paraglidingatlas.garud.game.PilotStage
import com.paraglidingatlas.garud.game.Rules
import com.paraglidingatlas.garud.game.Shelf
import com.paraglidingatlas.garud.game.Trust
import com.paraglidingatlas.garud.ui.HomeFacts
import com.paraglidingatlas.garud.ui.HomeTiles
import com.paraglidingatlas.garud.ui.Screen
import com.paraglidingatlas.garud.ui.Sz
import com.paraglidingatlas.garud.ui.TileId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** G1 lead pre-work: rules v1, the new metrics, progress, stages, ground refs, routes and the "At launch" rule. */
class G1PreworkTest {
    private val text = File("src/main/assets/game/rules.json").readText()
    private val rules = Rules.parse(text)
    private val day = 86_400_000L
    private val t0 = 1_798_000_000_000L
    private val now = t0 + 400 * day

    private fun ff(
        id: String, t: Long, trust: Trust = Trust.RECORDED, verdict: Verdict = Verdict.GO, airtimeS: Long = 1800,
        thermals: Int = 0, gain: Double = 0.0, xc: Double = 0.0, rated: Boolean = false, habits: Set<ActivityKind> = setOf(ActivityKind.GONOGO_OPENED),
        atlas: String? = null, tour: TourTag? = null, choice: Boolean = false, briefed: Boolean = false, opener: Boolean = false,
        dayKey: String = "d-$id", country: String? = null, siv: Boolean = false
    ) = FlightFacts(
        id, t, t + airtimeS * 1000, airtimeS, trust, true, false, 0.0, 0.0, "s-$id", atlas, atlas?.let { "kenya" }, xc, thermals, gain, rated,
        JudgeState.JUDGED, JudgeSource.SEEN, verdict, verdict, false, habits, false, tour, siv, null, 1, emptyList(), emptySet(), false,
        true, emptySet(), false, landedByChoice = choice, briefedFirst = briefed, seasonOpener = opener, day = dayKey, country = country
    )

    private fun keys(fs: List<FlightFacts>, g: GroundFacts = GroundFacts(nowMs = now)) = Engine.evaluate(rules, fs, g).earned.map { it.key }.toSet()

    @Test
    fun rulesV1LintCleanAndEveryRuleHasAShelf() {
        assertEquals(emptyList<String>(), Rules.lint(text))
        assertEquals(2, rules.version)
        assertTrue(rules.rules.size >= 30)
        for (s in Shelf.entries) assertTrue(s.wire, rules.rules.any { it.shelf == s })
        assertTrue(Rules.lint(text.replace("\"shelf\": \"craft\", \"group\": \"ground-handling\"", "\"group\": \"ground-handling\"")).any { it.contains("no shelf") })
        assertTrue(Rules.lint(text.replace("\"shelf\": \"craft\"", "\"shelf\": \"trophies\"")).any { it.contains("unknown shelf") })
        assertTrue(Rules.lint(text.replace("\"stages\": [\"xc\", \"comp\"]", "\"stages\": [\"ace\"]")).any { it.contains("unknown stage") })
    }

    @Test
    fun everyNewMetricIsUsedAndNoneIsDenied() {
        val used = rules.rules.map { it.metric }.toSet()
        for (m in Metric.entries.filter { it.ordinal >= Metric.THERMAL_FLIGHTS.ordinal }) assertTrue(m.wire, m in used)
        for (m in Metric.entries) assertFalse(m.wire, Rules.denied(m.wire))
    }

    @Test
    fun noRuleWordsUseTargetWords() {
        val words = rules.rules.flatMap { it.title.values + it.text.values }.joinToString(" ").lowercase()
        for (w in listOf("master", "ace", "pro", "streak", "in a row", "so close")) assertFalse(w, Regex("\\b$w\\b").containsMatchIn(words))
        assertFalse(words.contains('\u2014'))
    }

    @Test
    fun firstsNeedAmberAndJourneysShowNoProgress() {
        val fs = listOf(ff("a", t0, thermals = 2, gain = 140.0, airtimeS = 4000, xc = 12.0))
        val k = keys(fs)
        assertTrue("first-thermal-100" in k && "first-hour" in k)
        assertFalse("10 km is XC stage only", "first-10km" in k)
        assertTrue("first-10km" in keys(fs, GroundFacts(nowMs = now, stage = PilotStage.XC)))
        // Close to a limit: green only, so no amber firsts.
        assertFalse("first-hour" in keys(listOf(ff("a", t0, airtimeS = 4000, verdict = Verdict.CLOSE))))
        val ev = Engine.evaluate(rules, fs, GroundFacts(nowMs = now))
        assertNull("firsts have no running total", ev.progress["first-hour"])
        assertNull("hidden stage rules have no progress", ev.progress["first-10km"])
    }

    @Test
    fun flightCountsAndDistincts() {
        val fs = (0 until 12).map { ff("f$it", t0 + it * day, thermals = 1, rated = true, habits = setOf(ActivityKind.GONOGO_OPENED, ActivityKind.BREATHING_DONE, ActivityKind.PREFLIGHT_DONE), dayKey = "d${it / 2}", country = if (it < 6) "KE" else "IN") } +
            ff("t", t0 + 20 * day, tour = TourTag("ABC", "Kenya", TourRole.PILOT, false), choice = true, siv = true, briefed = true, atlas = "kerio", opener = true)
        val k = keys(fs)
        assertTrue("thermalling:5" in k && "thermalling:12" in k && "thermalling:25" !in k)
        assertTrue("honest-log:10" in k && "check-first:10" in k && "breathe-first" in k)
        assertTrue("countries:2" in k)
        assertFalse("12 flights on 6 days plus one", "flying-days:10" in k)
        assertTrue("tour" in k && "landed-by-choice" in k && "siv-done" in k && "season-opener" in k && "briefed:kerio" in k && "atlas-site:kerio" in k)
        // A sample tour group never counts.
        assertFalse("tour" in keys(listOf(ff("t", t0, tour = TourTag("X", "Sample", TourRole.PILOT, true)))))
        val p = Engine.evaluate(rules, fs, GroundFacts(nowMs = now)).progress
        assertEquals(12.0, p.getValue("thermalling").total, 1e-9)
        assertEquals(25.0, p.getValue("thermalling").next!!, 1e-9)
        assertEquals(7.0, p.getValue("flying-days").total, 1e-9)
    }

    @Test
    fun groundLogMetricsAndRefs() {
        val log = (0 until 12).map { GroundEntry("g$it", t0 + it * day, GroundKind.GROUND_HANDLING, minutes = 30) } +
            GroundEntry("r", t0, GroundKind.RESERVE_PRACTICE, detail = "drill") + GroundEntry("w", t0, GroundKind.WALKED_DOWN) +
            GroundEntry("c", t0, GroundKind.GEAR_CHECK) + GroundEntry("future", now + 3 * day, GroundKind.GROUND_HANDLING, minutes = 600)
        val g = GroundFacts(nowMs = now, groundLog = log, licenceSkills = mapOf("forward-launch" to t0, "top-landing" to t0 + day),
            readinessDays = (0 until 14).map { t0 + it * day }, installMs = t0, crashDetectionOn = true, offlineMapSaved = true,
            sosSet = true, retrieveSet = true)
        val ev = Engine.evaluate(rules, emptyList(), g)
        val k = ev.earned.associateBy { it.key }
        assertTrue("kite-time:1" in k && "kite-time:5" in k && "kite-time:10" !in k)
        assertEquals("ground:g9", k.getValue("kite-time:5").ref)
        assertEquals(6.0, ev.progress.getValue("kite-time").total, 1e-9)
        assertEquals(10.0, ev.progress.getValue("kite-time").next!!, 1e-9)
        assertTrue("hands-on-handle" in k && "walked-down" in k && "gear-care" in k && "baseline-built" in k)
        assertTrue("licence-skill:forward-launch" in k && "licence-skill:top-landing" in k)
        assertEquals("skill:top-landing", k.getValue("licence-skill:top-landing").ref)
        assertTrue("crash-detection" in k && "offline-map" in k && "safety-setup" in k && "year-with-garud" in k)
        assertEquals(t0 + 365 * day, k.getValue("year-with-garud").evidenceMs)
    }

    @Test
    fun goodCallsAreCappedOneADayThreeAWeek() {
        // Monday 4 Jan 2027 00:00 UTC is 1_799_020_800_000.
        val mon = 1_799_020_800_000L
        val calls = listOf(
            GoodCallFact("a", mon + 1000), GoodCallFact("b", mon + 2000), // same day: one counts
            GoodCallFact("c", mon + day), GoodCallFact("d", mon + 2 * day, own = true), GoodCallFact("e", mon + 3 * day), // the week is full at three
            GoodCallFact("f", mon + 7 * day, own = true) // next Monday
        )
        assertEquals(listOf("a", "c", "d", "f"), Engine.countedCalls(calls, "UTC").map { it.id })
        val ev = Engine.evaluate(rules, emptyList(), GroundFacts(nowMs = mon + 30 * day, calls = calls))
        assertEquals(4.0, ev.progress.getValue("good-call").total, 1e-9)
        assertTrue(ev.earned.any { it.key == "own-call" && it.ref == "call:d" })
    }

    @Test
    fun aDeletedGroundEntryTakesItsAwardBack() {
        val g = GroundFacts(nowMs = now, groundLog = listOf(GroundEntry("w", t0, GroundKind.WALKED_DOWN)))
        val (s1, _) = Engine.diff(GameState(gameStartMs = t0), Engine.evaluate(rules, emptyList(), g), rules, now)
        assertEquals("ground:w", s1.award("walked-down")!!.ref)
        val gone = s1.copy(tombstones = s1.tombstones + "ground:w")
        val (s2, d2) = Engine.diff(gone, Engine.evaluate(rules, emptyList(), g.copy(groundLog = emptyList())), rules, now)
        assertNull(s2.award("walked-down"))
        assertEquals(listOf("walked-down"), d2.revoked.map { it.key })
    }

    @Test
    fun awardRefRoundTrips() {
        val s = GameState(awards = listOf(Award("walked-down", "walked-down", 1, ref = "ground:w"), Award("hours:10", "hours", 1, tier = 10.0)))
        val back = GameStateJson.decode(GameStateJson.encode(s))
        assertEquals("ground:w", back.award("walked-down")!!.ref)
        assertNull(back.award("hours:10")!!.ref)
    }

    @Test
    fun theProgressTileNeverShowsAtLaunch() {
        val l = listOf(TileId.START to Sz.L, TileId.TROPHIES to Sz.S)
        val f = HomeFacts(demo = true, edit = true, hasReadiness = true, hasFlightHrv = true, hasRealFlights = true, hasForecast = true,
            strapConnected = true, hasTrophies = true, atLaunch = true)
        assertEquals(listOf(TileId.START), HomeTiles.visible(l, f).map { it.first })
        val off = f.copy(demo = false, edit = false, atLaunch = false, hasTrophies = false)
        assertEquals(listOf(TileId.START), HomeTiles.visible(l, off).map { it.first })
        assertEquals(2, HomeTiles.visible(l, off.copy(hasTrophies = true)).size)
    }

    @Test
    fun newRoutesRoundTrip() {
        for (s in listOf(Screen.Progress, Screen.Trophy("atlas-site:kerio-valley"), Screen.Passport, Screen.Season, Screen.Features,
            Screen.GoodCall(), Screen.GoodCall(new = true), Screen.GroundLog)) assertEquals(s, Screen.parse(s.key))
    }
}
