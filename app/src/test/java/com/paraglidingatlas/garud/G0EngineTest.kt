package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AtlasJson
import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.CurrencyKind
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightImport
import com.paraglidingatlas.garud.data.ImportSource
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.ReadinessCheck
import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourTag
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.Wing
import com.paraglidingatlas.garud.game.ActivityEntry
import com.paraglidingatlas.garud.game.ActivityKind
import com.paraglidingatlas.garud.game.Award
import com.paraglidingatlas.garud.game.Engine
import com.paraglidingatlas.garud.game.FlightCore
import com.paraglidingatlas.garud.game.FlightFacts
import com.paraglidingatlas.garud.game.FlightInputs
import com.paraglidingatlas.garud.game.GameFacts
import com.paraglidingatlas.garud.game.GameState
import com.paraglidingatlas.garud.game.GameStateJson
import com.paraglidingatlas.garud.game.GameVerdict
import com.paraglidingatlas.garud.game.GroundFacts
import com.paraglidingatlas.garud.game.GroundSince
import com.paraglidingatlas.garud.game.HeldReason
import com.paraglidingatlas.garud.game.Judge
import com.paraglidingatlas.garud.game.JudgeSource
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.JudgeSync
import com.paraglidingatlas.garud.game.Judgement
import com.paraglidingatlas.garud.game.Metric
import com.paraglidingatlas.garud.game.PilotStage
import com.paraglidingatlas.garud.game.Rule
import com.paraglidingatlas.garud.game.RuleSet
import com.paraglidingatlas.garud.game.Rules
import com.paraglidingatlas.garud.game.SegmentCache
import com.paraglidingatlas.garud.game.Trust
import com.paraglidingatlas.garud.game.VersionedAsset
import com.paraglidingatlas.garud.game.Grade
import com.paraglidingatlas.garud.game.Scope
import com.paraglidingatlas.garud.game.Each
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule as JRule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.TimeZone

/** G0.1 to G0.3: facts, rules, the gate and the engine, and the properties that protect the owner's rules. */
class G0EngineTest {
    @get:JRule
    val tmp = TemporaryFolder()

    // G1: the engine tests below were written against rules v0, kept as a test file; the bundled file is rules v1.
    private val bundledText = File("src/test/resources/game/rules-v0.json").readText()
    private val shippedText = File("src/main/assets/game/rules.json").readText()
    private val rules = Rules.parse(bundledText)
    private val day = 86_400_000L
    private val start = 1_798_000_000_000L // the engine's first run (Dec 2026)
    private val now = start + 30 * day

    /** A recorded, judged green flight, an hour long, at a site key of its own unless given. */
    private fun ff(
        id: String, t: Long, trust: Trust = Trust.RECORDED, gameVerdict: Verdict? = Verdict.GO, state: JudgeState = JudgeState.JUDGED,
        airtimeS: Long = 3600, site: String = "s-$id", atlas: String? = null, habits: Set<ActivityKind> = setOf(ActivityKind.GONOGO_OPENED),
        currency: Set<CurrencyKind> = emptySet(), newSite: Boolean = false, sunset: Boolean? = true, held: Set<HeldReason> = emptySet(),
        released: Boolean = false, tour: TourTag? = null, readiness: Boolean = false, kept: Int = 1
    ) = FlightFacts(
        id, t, t + airtimeS * 1000, airtimeS, trust, true, false, 0.0, 0.0, site, atlas, atlas?.let { "kenya" }, 0.0, 0, 0.0, false,
        state, JudgeSource.SEEN, gameVerdict, gameVerdict, readiness, habits, false, tour, false, null, kept,
        if (kept == 0) listOf(com.paraglidingatlas.garud.game.SegmentCheck.RIDE) else emptyList(), currency, newSite,
        sunset, held, released
    )

    private val ground = GroundFacts(nowMs = now)
    private fun keys(fs: List<FlightFacts>, g: GroundFacts = ground, r: RuleSet = rules) = Engine.evaluate(r, fs, g).earned.map { it.key }.toSet()

    private fun many(n: Int, from: Long = start + day) = (0 until n).map { ff("f%03d".format(it), from + it * 3_600_000L * 3) }

    // ---------- rules ----------

    @Test
    fun theBundledRulesPassTheLint() {
        assertEquals(emptyList<String>(), Rules.lint(bundledText))
        assertNotNull(Rules.load(bundledText))
        assertEquals(11, rules.rules.size)
        assertEquals(emptyList<String>(), Rules.lint(shippedText))
        assertNotNull(Rules.load(shippedText))
    }

    @Test
    fun thePublishedCopyMatchesTheBundledOne() {
        assertEquals(shippedText, File("../web/game/rules.json").readText())
    }

    @Test
    fun aRuleOnADeniedOrUnknownMetricFailsTheLint() {
        val denied = bundledText.replace("\"metric\": \"airtime_h\"", "\"metric\": \"max_altitude\"")
        assertTrue(Rules.lint(denied).any { it.contains("deny list") })
        assertNull(Rules.load(denied))
        val unknown = bundledText.replace("\"metric\": \"sites_flown\"", "\"metric\": \"best_climb\"")
        assertTrue(Rules.lint(unknown).any { it.contains("not in the vocabulary") })
        assertNull(Rules.load(unknown))
        for (w in listOf("max_speed", "consecutive_days", "pulse_low", "longest_flight", "sleep_hours", "collapses", "flights_per_day")) {
            assertTrue(w, Rules.denied(w))
        }
    }

    @Test
    fun noMetricInTheVocabularyIsDenied() {
        for (m in Metric.entries) assertFalse(m.wire, Rules.denied(m.wire))
    }

    @Test
    fun emDashesAndPlainLinksFailTheLint() {
        assertTrue(Rules.lint(bundledText.replace("Recorded, saved", "Recorded \u2014 saved")).any { it.contains("em-dash") })
        assertTrue(Rules.lint(bundledText.replace("\"note\":", "\"link\": \"http://example.com\", \"note\":")).any { it.contains("https") })
        assertTrue(Rules.lint("{broken").isNotEmpty())
        assertTrue(Rules.lint(bundledText.replace("\"tiers\": [10, 25, 50, 100], \"title\": {\"en\": \"{n} flights\"}", "\"tiers\": [25, 10], \"title\": {\"en\": \"{n} flights\"}")).isNotEmpty())
        assertTrue(Rules.lint(bundledText.replace("\"id\": \"sites\"", "\"id\": \"hours\"")).any { it.contains("twice") })
        assertNull(Rules.load(null))
    }

    @Test
    fun theHigherVersionWins() {
        val remote = rules.copy(version = 2)
        assertEquals(2, VersionedAsset.choose(rules, remote) { it.version }!!.version)
        assertEquals(1, VersionedAsset.choose(rules, rules.copy(version = 1)) { it.version }!!.version)
        assertEquals(1, VersionedAsset.choose(rules, null) { it.version }!!.version)
        assertEquals(2, VersionedAsset.choose(null, remote) { it.version }!!.version)
    }

    @Test
    fun ruleWordsFillIn() {
        assertEquals("25 hours in the air", Rules.words("{n} hours in the air", 25.0, null))
        assertEquals("Flown from Kerio Valley.", Rules.words("Flown from {site}.", null, "Kerio Valley"))
    }

    // ---------- each metric ----------

    @Test
    fun flightsTiersAndTheFirstGarudFlight() {
        val k = keys(many(26))
        assertTrue("first-garud-flight" in k)
        assertTrue("flights:10" in k && "flights:25" in k)
        assertFalse("flights:50" in k)
    }

    @Test
    fun theEvidenceIsTheFlightThatCrossedTheThreshold() {
        val fs = many(12)
        val ev = Engine.evaluate(rules, fs.shuffled(java.util.Random(3)), ground)
        val ten = ev.earned.first { it.key == "flights:10" }
        assertEquals(listOf("f009"), ten.evidenceIds)
        assertEquals(fs[9].takeoffMs, ten.evidenceMs)
        assertEquals(listOf("f000"), ev.earned.first { it.key == "first-garud-flight" }.evidenceIds)
    }

    @Test
    fun hoursAndSitesAndAtlasStamps() {
        val fs = many(11).mapIndexed { i, f -> f.copy(siteKey = "k${i % 4}", atlasSiteId = if (i == 2) "kerio-valley" else if (i == 5) "bir-billing" else null) }
        val k = keys(fs)
        assertTrue("hours:10" in k)
        assertFalse("hours:25" in k)
        assertTrue("sites:3" in k)
        assertFalse("sites:5" in k)
        assertTrue("atlas-site:kerio-valley" in k && "atlas-site:bir-billing" in k)
    }

    @Test
    fun anEachRegionRuleIsEarnedOncePerRegion() {
        val r = RuleSet(1, "", emptyList(), listOf(Rule("region", 1, "p", Metric.ATLAS_SITE_FLOWN, Scope.ANY, Grade.GREEN, each = Each.REGION)))
        val fs = many(3).map { it.copy(atlasSiteId = "kerio-valley", atlasRegionId = "kenya") }
        assertEquals(setOf("region:kenya"), keys(fs, r = r))
    }

    @Test
    fun habitsBeforeAFlight() {
        val fs = many(3).mapIndexed { i, f -> if (i == 1) f.copy(readinessBefore = true, habitsBefore = setOf(ActivityKind.PREFLIGHT_DONE)) else f }
        val ev = Engine.evaluate(rules, fs, ground)
        assertEquals(listOf("f001"), ev.earned.first { it.key == "readiness-first" }.evidenceIds)
        assertEquals(listOf("f001"), ev.earned.first { it.key == "preflight-first" }.evidenceIds)
    }

    @Test
    fun groundFactsWithTheirDates() {
        val g = GroundFacts(sosSet = true, retrieveSet = true, limitsSet = true, reservePackedMs = now - 30 * day, repackDays = 180, nowMs = now,
            since = mapOf("sos_contact_set" to start + 5))
        val ev = Engine.evaluate(rules, emptyList(), g)
        val k = ev.earned.associateBy { it.key }
        assertEquals(start + 5, k.getValue("sos-contact").evidenceMs)
        assertEquals(now - 30 * day, k.getValue("reserve-in-date").evidenceMs)
        assertTrue("retrieve-contact" in k && "own-limits" in k)
        // Out of date: not earned.
        assertFalse("reserve-in-date" in keys(emptyList(), g.copy(reservePackedMs = now - 200 * day)))
        // First seen dates are kept.
        val since = GroundSince.update(g.copy(since = emptyMap()), mapOf("sos_contact_set" to 7L), limitsSince = 9L)
        assertEquals(7L, since["sos_contact_set"])
        assertEquals(9L, since["own_limits_set"])
        assertEquals(now, since["retrieve_contact_set"])
    }

    // ---------- the gate ----------

    @Test
    fun theGate() {
        val t = start + day
        assertEquals(GameVerdict.FULL, Engine.gate(ff("a", t)))
        assertEquals(GameVerdict.NOTHING, Engine.gate(ff("a", t, trust = Trust.SAMPLE)))
        assertEquals(GameVerdict.NOTHING, Engine.gate(ff("a", t, trust = Trust.MOCK)))
        assertEquals(GameVerdict.NOTHING, Engine.gate(ff("a", t, gameVerdict = Verdict.NOGO)))
        assertEquals(GameVerdict.NOTHING, Engine.gate(ff("a", t, tour = TourTag("SAMPLE", "Sample group", TourRole.PILOT, true))))
        assertEquals(GameVerdict.PENDING, Engine.gate(ff("a", t, state = JudgeState.PENDING, gameVerdict = null)))
        assertEquals(GameVerdict.GREEN_ONLY, Engine.gate(ff("a", t, gameVerdict = Verdict.CLOSE)))
        assertEquals(GameVerdict.GREEN_ONLY, Engine.gate(ff("a", t, state = JudgeState.UNKNOWN, gameVerdict = null)))
        assertEquals(GameVerdict.GREEN_ONLY, Engine.gate(ff("a", t, currency = setOf(CurrencyKind.SEASON))))
        assertEquals(GameVerdict.GREEN_ONLY, Engine.gate(ff("a", t, newSite = true)))
        assertEquals(GameVerdict.GREEN_ONLY, Engine.gate(ff("a", t, habits = emptySet())))
        assertEquals(GameVerdict.FULL, Engine.gate(ff("a", t, habits = emptySet(), readiness = true)))
        assertEquals(GameVerdict.GREEN_ONLY, Engine.gate(ff("a", t, sunset = false)))
        assertEquals(GameVerdict.FULL, Engine.gate(ff("a", t, sunset = null)))
        assertEquals(GameVerdict.HELD, Engine.gate(ff("a", t, held = setOf(HeldReason.SCARE_MARKED))))
        assertEquals(GameVerdict.FULL, Engine.gate(ff("a", t, held = setOf(HeldReason.SCARE_MARKED), released = true)))
        // A red flight with an incident is still nothing.
        assertEquals(GameVerdict.NOTHING, Engine.gate(ff("a", t, gameVerdict = Verdict.NOGO, held = setOf(HeldReason.RESERVE_THROW))))
    }

    @Test
    fun amberRulesNeedTheFullGate() {
        val r = RuleSet(1, "", emptyList(), listOf(Rule("amber", 1, "m", Metric.FLIGHTS, Scope.RECORDED, Grade.AMBER, atLeast = 1.0)))
        assertTrue(keys(listOf(ff("a", start + day)), r = r).isNotEmpty())
        assertTrue(keys(listOf(ff("a", start + day, gameVerdict = Verdict.CLOSE)), r = r).isEmpty())
        assertTrue(keys(listOf(ff("a", start + day, newSite = true)), r = r).isEmpty())
    }

    // ---------- properties ----------

    @Test
    fun addingSampleSimulatedOrMockFlightsNeverChangesTheEarnedSet() {
        val base = many(9)
        val before = keys(base)
        val fakes = (0 until 30).map { i ->
            ff("x$i", start + day + i * 1000L, trust = if (i % 2 == 0) Trust.SAMPLE else Trust.MOCK, site = "fake$i", atlas = "kerio-valley", readiness = true)
        }
        assertEquals(before, keys(base + fakes))
    }

    @Test
    fun aRedFlightNeverAddsAnAward() {
        val base = many(9)
        val red = ff("red", start + 2 * day, gameVerdict = Verdict.NOGO, atlas = "kerio-valley", site = "new", readiness = true,
            habits = setOf(ActivityKind.PREFLIGHT_DONE), airtimeS = 50 * 3600)
        assertEquals(keys(base), keys(base + red))
    }

    @Test
    fun aPendingFlightIsHeldNotShown() {
        val base = many(9)
        val pend = ff("pend", start + 40 * day, state = JudgeState.PENDING, gameVerdict = null)
        val ev = Engine.evaluate(rules, base + pend, ground)
        assertFalse(ev.earned.any { it.key == "flights:10" })
        assertTrue(ev.held.any { it.key == "flights:10" })
        val (s, d) = Engine.diff(GameState(), ev, rules, now)
        assertFalse(s.awards.any { it.key == "flights:10" })
        assertTrue(d.held.any { it.key == "flights:10" })
    }

    @Test
    fun aHeldFlightAddsOnceReleased() {
        val base = many(9)
        val scare = ff("scare", start + 40 * day, held = setOf(HeldReason.SCARE_MARKED))
        assertFalse("flights:10" in keys(base + scare))
        assertTrue("flights:10" in keys(base + scare.copy(heldReleased = true)))
    }

    @Test
    fun inputOrderDoesNotMatterAndRunsAreIdempotent() {
        val fs = many(30).mapIndexed { i, f -> f.copy(siteKey = "k${i % 6}", atlasSiteId = if (i % 7 == 0) "site$i" else null) }
        val a = Engine.evaluate(rules, fs, ground)
        for (seed in 1..5) assertEquals(a, Engine.evaluate(rules, fs.shuffled(java.util.Random(seed.toLong())), ground))
        val (s1, d1) = Engine.diff(GameState(gameStartMs = start), a, rules, now)
        assertEquals(d1.new.size, s1.awards.size)
        val (s2, d2) = Engine.diff(s1, a, rules, now + day)
        assertEquals(s1, s2)
        assertTrue(d2.new.isEmpty())
        assertTrue(d2.revoked.isEmpty())
    }

    @Test
    fun onlyDeletingTheEvidenceFlightRevokes() {
        val fs = many(10)
        val (s1, _) = Engine.diff(GameState(), Engine.evaluate(rules, fs, ground), rules, now)
        // Absent (a new phone without the zip): nothing taken back.
        val (s2, d2) = Engine.diff(s1, Engine.evaluate(rules, emptyList(), ground), rules, now)
        assertEquals(s1.awards, s2.awards)
        assertTrue(d2.revoked.isEmpty())
        // Deleted in the app: the award it was the evidence for goes, the rest stay.
        val deleted = s1.copy(tombstones = setOf("f009"))
        val (s3, d3) = Engine.diff(deleted, Engine.evaluate(rules, fs.dropLast(1), ground), rules, now)
        // The tenth flight was also the tenth hour and the tenth site.
        assertEquals(listOf("flights:10", "hours:10", "sites:10"), d3.revoked.map { it.key })
        assertTrue(s3.award("first-garud-flight") != null)
        // Deleted, but another flight earns it now: kept, with the new evidence.
        val (s4, d4) = Engine.diff(deleted, Engine.evaluate(rules, fs.dropLast(1) + ff("g", start + 9 * day), ground), rules, now)
        assertTrue(d4.revoked.isEmpty())
        assertEquals(listOf("g"), s4.award("flights:10")!!.evidenceIds)
    }

    @Test
    fun raisedThresholdsAndRetiredRulesKeepAwards() {
        val fs = many(10)
        val (s1, _) = Engine.diff(GameState(), Engine.evaluate(rules, fs, ground), rules, now)
        val raised = rules.copy(version = 2, rules = rules.rules.map { if (it.id == "flights") it.copy(rev = 2, tiers = listOf(20.0, 50.0)) else it })
        val (s2, d2) = Engine.diff(s1, Engine.evaluate(raised, fs, ground), raised, now)
        assertNotNull(s2.award("flights:10"))
        assertTrue(d2.revoked.isEmpty())
        assertEquals(2, s2.rulesVersion)
        val retired = rules.copy(rules = rules.rules.map { if (it.id == "first-garud-flight") it.copy(retired = true) else it })
        val (s3, _) = Engine.diff(s1, Engine.evaluate(retired, fs, ground), retired, now)
        assertTrue(s3.award("first-garud-flight")!!.retired)
        val wrong = rules.copy(rules = rules.rules.map { if (it.id == "first-garud-flight") it.copy(revoke = true) else it })
        val (s4, d4) = Engine.diff(s1, Engine.evaluate(wrong, fs, ground), wrong, now)
        assertNull(s4.award("first-garud-flight"))
        assertEquals(1, d4.revoked.size)
    }

    @Test
    fun historyFlightsCountOnlyForAnyScopeAndAreMarked() {
        val old = (0 until 10).map { ff("h$it", start - 400 * day + it * day, trust = Trust.HISTORY, state = JudgeState.UNKNOWN, gameVerdict = null) }
        val ev = Engine.evaluate(rules, old, ground)
        val k = ev.earned.associateBy { it.key }
        assertNull("first Garud flight never from history", k["first-garud-flight"])
        assertTrue(k.getValue("flights:10").history)
        val withRecorded = Engine.evaluate(rules, old + ff("r", start + day), ground).earned.associateBy { it.key }
        assertFalse(withRecorded.getValue("first-garud-flight").history)
    }

    // ---------- facts ----------

    @Test
    fun the92DayLineBetweenFreshImportsAndHistory() {
        val t = start - 100 * day
        assertEquals(Trust.FRESH_IMPORT, GameFacts.trust("a", false, 0, true, t + 91 * day, t, start))
        assertEquals(Trust.HISTORY, GameFacts.trust("a", false, 0, true, t + 93 * day, t, start))
        assertEquals(Trust.HISTORY, GameFacts.trust("a", false, 0, true, null, t, start))
        assertEquals(Trust.HISTORY, GameFacts.trust("a", false, 0, false, null, start - 1, start))
        assertEquals(Trust.RECORDED, GameFacts.trust("a", false, 0, false, null, start + 1, start))
        assertEquals(Trust.SAMPLE, GameFacts.trust("demo-a", false, 0, false, null, start + 1, start))
        assertEquals(Trust.SAMPLE, GameFacts.trust("a", true, 0, false, null, start + 1, start))
        assertEquals(Trust.MOCK, GameFacts.trust("a", false, 3, false, null, start + 1, start))
    }

    @Test
    fun siteKeysDoNotDependOnOrder() {
        val pts = listOf(Triple("a", 3L, 0.6000 to 35.5), Triple("b", 1L, 0.6050 to 35.5), Triple("c", 2L, 0.6400 to 35.5), Triple("d", 4L, 0.6420 to 35.5))
        val k = GameFacts.siteKeys(pts)
        assertEquals(k, GameFacts.siteKeys(pts.reversed()))
        assertEquals(k["a"], k["b"])
        assertEquals(k["c"], k["d"])
        assertTrue(k["a"] != k["c"])
    }

    private fun core(id: String, t: Long, lat: Double = 0.6) = FlightCore(id, t, t + 3_600_000, lat, 35.5, 3600,
        listOf(com.paraglidingatlas.garud.game.FlightSegment(t, t + 3_600_000, com.paraglidingatlas.garud.game.SegmentCheck.FLOWN)), true, false, 0.0, 0, 0.0)

    // ---------- review fixes ----------

    @Test
    fun aFlightWithNoSegmentForTheGameEarnsNothing() {
        // Review fix: a ride up only (no segment counts for the game): no flights, sites, stamps or firsts.
        val ride = ff("ride", start + day, kept = 0, airtimeS = 0, atlas = "kerio-valley")
        assertEquals(GameVerdict.NOTHING, Engine.gate(ride))
        val ev = Engine.evaluate(rules, listOf(ride), ground)
        assertTrue(ev.earned.none { it.evidenceIds.isNotEmpty() })
        assertTrue(ev.held.none { it.evidenceIds.isNotEmpty() })
        // The same flight with a flown segment earns.
        assertTrue(keys(listOf(ride.copy(segmentsKept = 1, dropped = emptyList()))).contains("first-garud-flight"))
    }

    @Test
    fun aTombstonedFlightImportedAgainIsANormalFlightAndNeverFlips() {
        // Review fix: deleted, then imported again (or restored): the tombstone goes, the award is stable.
        val fs = listOf(ff("X", start + day))
        var s = GameState(tombstones = setOf("X"))
        val seen = ArrayList<Set<String>>()
        for (i in 1..4) {
            val (n, d) = Engine.diff(s, Engine.evaluate(rules, fs, ground), rules, now + i)
            assertTrue("run $i revokes nothing", d.revoked.isEmpty())
            seen += n.awards.map { it.key }.toSet()
            s = n
        }
        assertTrue(s.tombstones.isEmpty())
        assertTrue(seen.all { it == seen[0] && "first-garud-flight" in it })
        // Deleted again: taken back.
        val (gone, d) = Engine.diff(s.copy(tombstones = setOf("X")), Engine.evaluate(rules, emptyList(), ground), rules, now + 9)
        assertTrue(d.revoked.any { it.key == "first-garud-flight" })
        assertNull(gone.award("first-garud-flight"))
    }

    @Test
    fun aCrashAlarmMarkerHoldsTheFlight() {
        // Review fix: the alarm leaves a marker in the recording; a flight with one is held like a reserve throw.
        val t = start + day
        val a = FlightInputs(core("a", t), crashAlarm = true, judgement = Judgement(t, t + 3_600_000, 0.6, 35.5, 2000.0, JudgeState.JUDGED,
            JudgeSource.SEEN, gameVerdict = Verdict.GO, verdict = Verdict.GO))
        val f = GameFacts.build(listOf(a), emptyList(), emptyList(), start, null, emptyList()).single()
        assertEquals(setOf(HeldReason.CRASH_ALARM), f.held)
        assertEquals(GameVerdict.HELD, Engine.gate(f))
        val dir = tmp.newFolder("alarm")
        File(dir, FlightFiles.EVENTS).writeText(FlightFiles.eventLine(com.paraglidingatlas.garud.data.FlightEvent.Marker(t, com.paraglidingatlas.garud.data.FlightEvent.CRASH_ALARM)))
        assertTrue(com.paraglidingatlas.garud.game.GameRunner.crashAlarmIn(dir))
        File(dir, FlightFiles.EVENTS).writeText(FlightFiles.eventLine(com.paraglidingatlas.garud.data.FlightEvent.Marker(t, "Recording resumed")))
        assertFalse(com.paraglidingatlas.garud.game.GameRunner.crashAlarmIn(dir))
        // The record code keeps the marker when the alarm goes off (and only then, not for a test).
        val watch = File("src/main/java/com/paraglidingatlas/garud/record/CrashWatch.kt").readText()
        assertTrue(watch.contains("if (!test) FlightRecorder.mark(com.paraglidingatlas.garud.data.FlightEvent.Marker("))
    }

    @Test
    fun landedBeforeSunsetComesFromTheLandingNow() {
        // Review fix: judgement.json keeps the landing as it was; the facts use the core's (after a cut).
        val t = 1_798_107_000_000L // 13:10 in Kenya
        val j = Judgement(t, t + 6 * 3_600_000L, 0.6, 35.5, 2000.0, JudgeState.JUDGED, JudgeSource.SEEN, gameVerdict = Verdict.GO,
            verdict = Verdict.GO, utcOffsetS = 10800, sunset = "18:39", timezone = "Africa/Nairobi")
        val c = core("a", t) // lands an hour after take-off
        val f = GameFacts.build(listOf(FlightInputs(c, judgement = j)), emptyList(), emptyList(), start, null, emptyList()).single()
        assertEquals(true, f.landedBeforeSunset)
        assertEquals(false, Judge.landedBeforeSunset(j))
    }

    @Test
    fun aRuleWithoutAGradeIsRejected() {
        val noGrade = """{"version":1,"rules":[{"id":"x","metric":"flights","tiers":[1],"scope":"recorded"}]}"""
        assertTrue(Rules.lint(noGrade).any { it.contains("grade") })
        assertTrue(runCatching { Rules.parse(noGrade) }.isFailure)
        val odd = noGrade.replace("\"scope\"", "\"grade\":\"gold\",\"scope\"")
        assertTrue(Rules.lint(odd).any { it.contains("grade") })
        assertTrue(runCatching { Rules.parse(odd) }.isFailure)
    }

    @Test
    fun readinessTheSameMorningUsesCalendarDaysInTheZone() {
        // Take-off 09:00 UTC; a check at 23:30 UTC the day before is the same morning in Nairobi (02:30), not in London.
        val takeoff = 1_798_189_200_000L // 25 Dec 2026, 09:00 UTC
        val check = ReadinessCheck(takeoff - 9 * 3_600_000L - 30 * 60_000L)
        val ins = listOf(FlightInputs(core("a", takeoff)))
        val nairobi = GameFacts.build(ins, listOf(check), emptyList(), start, null, emptyList(), TimeZone.getTimeZone("Africa/Nairobi"))
        val london = GameFacts.build(ins, listOf(check), emptyList(), start, null, emptyList(), TimeZone.getTimeZone("Europe/London"))
        assertTrue(nairobi.single().readinessBefore)
        assertFalse(london.single().readinessBefore)
        // Sample readiness values never count; a check after take-off never counts.
        assertFalse(GameFacts.build(ins, listOf(check.copy(sampleBody = true)), emptyList(), start, null, emptyList(), TimeZone.getTimeZone("Africa/Nairobi")).single().readinessBefore)
        assertFalse(GameFacts.build(ins, listOf(ReadinessCheck(takeoff + 60_000)), emptyList(), start, null, emptyList()).single().readinessBefore)
    }

    @Test
    fun factsFromInputs() {
        val t = start + day
        val a = FlightInputs(core("a", t), judgement = Judgement(t, t + 3_600_000, 0.6, 35.5, 2000.0, JudgeState.JUDGED, JudgeSource.SEEN,
            gameVerdict = Verdict.GO, verdict = Verdict.GO, utcOffsetS = 10800, sunset = "18:39"))
        val b = FlightInputs(core("b", t + day, lat = 1.5), reserveThrow = true)
        val c = FlightInputs(core("c", t + 2 * day), scareMarked = true)
        val act = listOf(ActivityEntry(t - 3_600_000, ActivityKind.GONOGO_OPENED), ActivityEntry(t - 20 * 3_600_000L, ActivityKind.PREFLIGHT_DONE),
            ActivityEntry(t + 2 * day + 3_600_000 + day + 1, ActivityKind.DEBRIEF_OPENED, "c"))
        val f = GameFacts.build(listOf(c, b, a), emptyList(), act, start, reservePackedMs = null, sites = emptyList()).associateBy { it.id }
        assertEquals(setOf(ActivityKind.GONOGO_OPENED), f.getValue("a").habitsBefore)
        assertTrue(f.getValue("a").decisionBefore)
        assertEquals(true, f.getValue("a").landedBeforeSunset)
        assertFalse(f.getValue("a").newSite)
        assertTrue("100 km away from every earlier take-off", f.getValue("b").newSite)
        assertEquals(setOf(HeldReason.RESERVE_THROW), f.getValue("b").held)
        assertFalse(f.getValue("b").heldReleased)
        assertTrue("debrief opened again after 24 h", f.getValue("c").heldReleased)
        // A repack after landing releases the reserve throw.
        assertTrue(GameFacts.build(listOf(a, b), emptyList(), emptyList(), start, t + 3 * day, emptyList()).first { it.id == "b" }.heldReleased)
        // No judgement yet: pending.
        assertEquals(JudgeState.PENDING, f.getValue("b").judgeState)
    }

    @Test
    fun factsCacheRoundTrips() {
        val c = core("a", start).copy(taskGoalKm = 42.0, segments = listOf(com.paraglidingatlas.garud.game.FlightSegment(1, 2, com.paraglidingatlas.garud.game.SegmentCheck.ROAD_SPEED)))
        val m = mapOf("a" to (5L to c))
        assertEquals(m, GameFacts.decodeCache(GameFacts.encodeCache(m)))
        assertTrue(GameFacts.decodeCache("{\"version\":99,\"flights\":{}}").isEmpty())
        assertTrue(GameFacts.decodeCache("nope").isEmpty())
    }

    @Test
    fun stateRoundTripsAndMerges() {
        val a1 = Award("flights:10", "flights", 1, 10.0, null, listOf("f9"), 100, 1000, history = true)
        val s = GameState(start, 1, listOf(a1), setOf("gone"), mapOf("sos_contact_set" to 50L))
        assertEquals(s, GameStateJson.decode(GameStateJson.encode(s)))
        assertEquals(GameState(), GameStateJson.decode("{bad"))
        val other = GameState(start - day, 2, listOf(a1.copy(awardedMs = 500, evidenceMs = 90, history = false), Award("sos-contact", "sos-contact", 1)),
            setOf("x"), mapOf("sos_contact_set" to 20L))
        val m = GameStateJson.merge(s, other)
        assertEquals(start - day, m.gameStartMs)
        assertEquals(2, m.awards.size)
        assertEquals(500L, m.award("flights:10")!!.awardedMs)
        assertEquals(90L, m.award("flights:10")!!.evidenceMs)
        assertFalse(m.award("flights:10")!!.history)
        assertEquals(setOf("gone", "x"), m.tombstones)
        assertEquals(20L, m.groundSeen["sos_contact_set"])
        assertEquals(m, GameStateJson.merge(other, s))
    }

    // ---------- the Kerio import ----------

    @Test
    fun anImportedKerioFlightGivesAKerioValleyStampMarkedHistory() {
        val root = tmp.newFolder("flights")
        val src = File(javaClass.getResource("/igc/xctrack_kerio.igc")!!.toURI())
        val iota = Wing("Advance", "Iota 2", "", Cert.EN_B, generic = false)
        val id = FlightImport.run(listOf(ImportSource(src.name) { src.inputStream() }), root, tmp.newFolder("t"), iota, "0.1.54").single().id!!
        val dir = File(root, id)
        val sites = AtlasJson.parse(File("src/main/assets/sites/atlas.json").readText()).sites
        JudgeSync.localPass(root, JudgeSync.Inputs(Prefs(), emptyList(), sites, emptyList(), emptyList()), now)
        assertEquals(JudgeState.UNKNOWN, Judge.read(dir)!!.state)
        val f = FlightFiles.read(dir)!!
        val core = GameFacts.core(id, f.samples, f.events, SegmentCache.load(dir, null)!!.segments)!!
        val meta = f.meta!!
        val facts = GameFacts.build(listOf(FlightInputs(core, imported = meta.imported, importedMs = meta.importedMs, judgement = Judge.read(dir))),
            emptyList(), emptyList(), start, null, sites)
        assertEquals(Trust.HISTORY, facts.single().trust)
        assertEquals("kerio-valley", facts.single().atlasSiteId)
        val earned = Engine.evaluate(rules, facts, ground).earned.associateBy { it.key }
        val stamp = earned.getValue("atlas-site:kerio-valley")
        assertTrue(stamp.history)
        assertEquals(listOf(id), stamp.evidenceIds)
        assertNull("an import is never a first Garud flight", earned["first-garud-flight"])
    }
}
