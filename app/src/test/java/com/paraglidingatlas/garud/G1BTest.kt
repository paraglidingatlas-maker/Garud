package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.ReadinessCheck
import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourTag
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.game.ActivityEntry
import com.paraglidingatlas.garud.game.ActivityKind
import com.paraglidingatlas.garud.game.DFlight
import com.paraglidingatlas.garud.game.Discovery
import com.paraglidingatlas.garud.game.DiscoveryFacts
import com.paraglidingatlas.garud.game.DiscoveryState
import com.paraglidingatlas.garud.game.FeatureGroup
import com.paraglidingatlas.garud.game.FeatureId
import com.paraglidingatlas.garud.game.FlightFacts
import com.paraglidingatlas.garud.game.Introduction
import com.paraglidingatlas.garud.game.JudgeSource
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.PilotStage
import com.paraglidingatlas.garud.game.Rules
import com.paraglidingatlas.garud.game.Trigger
import com.paraglidingatlas.garud.game.Trust
import com.paraglidingatlas.garud.ui.Screen
import com.paraglidingatlas.garud.ui.TileId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** G1.2, builder B: discovery. The day-one set, the introductions in the rules file, the queue and the marks. */
class G1BTest {
    private val text = File("src/main/assets/game/rules.json").readText()
    private val web = File("../web/game/rules.json").readText()
    private val intros = Discovery.parse(text)
    private val t0 = 1_798_000_000_000L
    private val hour = 3_600_000L

    private fun days(n: Int): List<String> = (0 until n).map { java.time.LocalDate.of(2027, 1, 1).plusDays(it.toLong()).toString() }

    private fun flight(i: Int, airtimeS: Long = 600, thermals: Int = 0, km: Double = 0.0, pulse: Boolean = false, rated: Boolean = false,
                       month: String = "2027-01", atlas: Boolean = false) =
        DFlight("f$i", t0 + i * hour * 24, airtimeS, thermals, km, pulse, rated, atlas = atlas, month = month)

    /** Every day: pick, then "Show me". The features in the order they came. */
    private fun run(facts: DiscoveryFacts, stage: PilotStage, n: Int = 40, start: DiscoveryState = DiscoveryState(), trophies: Boolean = true): List<FeatureId> {
        var s = start
        val out = ArrayList<FeatureId>()
        for (d in days(n)) {
            val (p, next) = Discovery.pick(intros, facts, stage, s, d, demo = false, introduce = true, trophies = trophies)
            s = next
            if (p != null) { out += p.intro.feature; s = Discovery.opened(s, p.intro.feature, d) }
        }
        return out
    }

    // ---------- the day-one set (05, section 2.2) ----------

    @Test
    fun theDayOneSetIsPinned() {
        assertEquals(
            setOf(FeatureId.START, FeatureId.SOS, FeatureId.CRASH_DETECTION, FeatureId.AIRSPACE_TERRAIN, FeatureId.GO_NO_GO, FeatureId.CURRENCY,
                FeatureId.LIVE_TRACKING, FeatureId.WEATHER, FeatureId.SITE_GUIDE, FeatureId.READINESS_BREATHING, FeatureId.GEAR_LOG,
                FeatureId.LOGBOOK, FeatureId.RETURN_AFTER_SCARE, FeatureId.TOUR_MODE),
            FeatureId.ALWAYS
        )
        // No introduction names one, and none is ever marked new, even if a file said it was introduced.
        assertTrue(intros.none { it.feature.always })
        val all = DiscoveryState(introduced = FeatureId.entries.associateWith { "2027-01-01" })
        FeatureId.ALWAYS.forEach { assertFalse("$it is never new", all.isNew(it)) }
        // A file that tries is refused.
        val bad = """{"version": 2, "introductions": [{"feature": "sos", "trigger": "real_flights", "title": {"en": "SOS"}, "text": {"en": "Call."}, "screen": "settings"}]}"""
        assertTrue(Discovery.lint(bad).any { it.contains("day-one") })
    }

    @Test
    fun everyFeatureHasAGroupAWordAndAReadableLink() {
        FeatureGroup.entries.forEach { g -> assertTrue("$g has features", FeatureId.entries.any { it.group == g }) }
        for (f in FeatureId.entries) {
            assertTrue(f.title.isNotBlank() && f.line.isNotBlank())
            assertFalse("$f: no em-dash", (f.title + f.line).contains('\u2014'))
            assertFalse("$f: no exclamation mark", (f.title + f.line).contains('!'))
            f.link?.let { assertNotNull("$f: $it reads", Screen.parse(it.replace("{flight}", "x"))) }
            f.tile?.let { t -> assertTrue("$f: tile $t exists", TileId.entries.any { it.name == t }) }
            assertEquals(f, FeatureId.of(f.wire))
        }
    }

    // ---------- the rules file ----------

    @Test
    fun theIntroductionsLintCleanInBothCopies() {
        assertEquals("the published copy is the bundled one", text, web)
        assertEquals(emptyList<String>(), Rules.lint(text))
        assertEquals(emptyList<String>(), Discovery.lint(text))
        val n = org.json.JSONObject(text).getJSONArray("introductions").length()
        assertEquals("every entry reads", n, intros.size)
        assertTrue(n >= 20)
        for (i in intros) {
            val s = Screen.parse(i.screen.replace("{flight}", "x"))
            assertNotNull("${i.feature}: ${i.screen}", s)
            // Never a decision screen.
            assertFalse(s is Screen.GoNoGo || s is Screen.Flyable || s is Screen.Readiness || s is Screen.Preflight || s is Screen.Limits)
        }
        // The rules file loader uses the same lint, so a bad download is ignored.
        val asset = File("src/main/java/com/paraglidingatlas/garud/game/VersionedAsset.kt").readText()
        assertTrue(asset.contains("Rules.load(t)?.takeIf { Discovery.lint(t).isEmpty() }?.copy(introductions = Discovery.parse(t))"))
        // Every 05 section 2.3 feature that has a trigger is introduced at every stage.
        val introduced = intros.map { it.feature }.toSet()
        val listOnly = setOf(FeatureId.GLOVE_SUNLIGHT, FeatureId.TROPHIES, FeatureId.GOOD_CALLS)
        FeatureId.entries.filter { !it.always && it !in listOnly }.forEach { assertTrue("$it is introduced", it in introduced) }
        for (st in PilotStage.entries) {
            val mine = Discovery.forStage(intros, st).map { it.feature }.toSet()
            assertEquals("$st meets every feature once", introduced, mine)
        }
    }

    @Test
    fun theLintCatchesBadEntries() {
        fun one(e: String) = Discovery.lint("""{"version": 2, "introductions": [$e]}""")
        val ok = """{"feature": "thermals", "trigger": "flights_with_thermal", "title": {"en": "Thermals"}, "text": {"en": "Thermals: {thermals}."}, "screen": "debrief/{flight}"}"""
        assertEquals(emptyList<String>(), one(ok))
        assertTrue(one(ok.replace("thermals\", \"trigger", "jetpack\", \"trigger")).any { it.contains("unknown feature") })
        assertTrue(one(ok.replace("flights_with_thermal", "max_altitude")).any { it.contains("unknown trigger") })
        assertTrue(one(ok.replace("Thermals: ", "Thermals \u2014 ")).any { it.contains("em-dash") })
        assertTrue(one(ok.replace("Thermals: ", "Great! ")).any { it.contains("exclamation") })
        assertTrue(one(ok.replace("Thermals: ", "See http://example.com ")).any { it.contains("https") })
        assertTrue(one(ok.replace("{thermals}", "{altitude}")).any { it.contains("placeholder") })
        assertTrue(one(ok.replace("debrief/{flight}", "gonogo")).any { it.contains("screen") })
        assertTrue(one(ok.replace("\"trigger\"", "\"stages\": [\"pro\"], \"trigger\"")).any { it.contains("stage") })
        assertTrue(Discovery.lint("""{"version": 2, "introductions": [$ok, $ok]}""").any { it.contains("one stage") })
        val xc = ok.replace("\"trigger\"", "\"stages\": [\"xc\"], \"trigger\"")
        val newPilot = ok.replace("\"trigger\"", "\"stages\": [\"new\"], \"trigger\"")
        assertEquals(emptyList<String>(), Discovery.lint("""{"version": 2, "introductions": [$xc, $newPilot]}"""))
        assertEquals(emptyList<String>(), Discovery.lint("""{"version": 2, "rules": []}"""))
    }

    // ---------- the queue ----------

    @Test
    fun atMostOneADay() {
        val facts = DiscoveryFacts(flights = (1..5).map { flight(it, thermals = 2) })
        val d = days(3)
        val (p1, s1) = Discovery.pick(intros, facts, PilotStage.CLUB, DiscoveryState(), d[0], false, true, true)
        assertNotNull(p1)
        assertEquals(d[0], s1.introduced[p1!!.intro.feature])
        // The same card again that day, however often home opens.
        val (again, s1b) = Discovery.pick(intros, facts, PilotStage.CLUB, s1, d[0], false, true, true)
        assertEquals(p1.intro.feature, again?.intro?.feature)
        assertEquals(s1, s1b)
        // "Show me" that day: nothing else that day.
        val opened = Discovery.opened(s1, p1.intro.feature, d[0])
        assertNull(Discovery.pick(intros, facts, PilotStage.CLUB, opened, d[0], false, true, true).first)
        // "Later" that day: nothing else that day either.
        val later = Discovery.later(s1, p1.intro.feature, d[0])
        assertNull(Discovery.pick(intros, facts, PilotStage.CLUB, later, d[0], false, true, true).first)
        // The next day, the next one.
        val (p2, _) = Discovery.pick(intros, facts, PilotStage.CLUB, opened, d[1], false, true, true)
        assertNotNull(p2)
        assertTrue(p2!!.intro.feature != p1.intro.feature)
        // A big import never floods home: thirty introductions take thirty days.
        val big = DiscoveryFacts(flights = (1..200).map { flight(it, airtimeS = 4 * 3600L, thermals = 3, km = 12.0, pulse = true, rated = true, month = "2026-%02d".format(1 + it % 12)) }, imported = 200)
        assertEquals(10, run(big, PilotStage.CLUB, n = 10).size)
    }

    @Test
    fun theQueueFollowsTheStage() {
        val oneFlight = DiscoveryFacts(flights = listOf(flight(1, airtimeS = 900)))
        // A student meets the licence logbook on day one, tasks only after a cross-country flight.
        val student = run(oneFlight, PilotStage.STUDENT)
        assertEquals(listOf(FeatureId.LICENCE, FeatureId.FINDINGS, FeatureId.REPLAY_SHARE, FeatureId.THERMAL_ASSISTANT, FeatureId.VOICE), student)
        assertEquals(listOf(FeatureId.LICENCE), run(DiscoveryFacts(), PilotStage.NEW))
        // A cross-country pilot meets tasks, the score and flight pages after the first flight, the licence after ten.
        val xc = run(oneFlight, PilotStage.XC)
        assertEquals(listOf(FeatureId.FINDINGS, FeatureId.REPLAY_SHARE, FeatureId.TASKS, FeatureId.XC_SCORE, FeatureId.FLIGHT_PAGES,
            FeatureId.THERMAL_ASSISTANT, FeatureId.VOICE), xc)
        assertFalse(FeatureId.LICENCE in xc)
        // A club pilot: tasks once a flight covers 3 km.
        val club = run(DiscoveryFacts(flights = listOf(flight(1, airtimeS = 900, km = 4.2))), PilotStage.CLUB)
        assertTrue(FeatureId.TASKS in club && FeatureId.XC_SCORE in club && FeatureId.SPEED_TO_FLY in club)
        assertTrue(club.indexOf(FeatureId.SPEED_TO_FLY) < club.indexOf(FeatureId.XC_SCORE))
        assertTrue(FeatureId.TASKS !in run(oneFlight, PilotStage.CLUB))
    }

    @Test
    fun aDismissedCardNeverComesBack() {
        val facts = DiscoveryFacts(flights = (1..12).map { flight(it, thermals = 1, pulse = true, rated = true) }, imported = 3, readinessWithoutStrap = 4)
        val d = days(1)[0]
        val (p, s) = Discovery.pick(intros, facts, PilotStage.NEW, DiscoveryState(), d, false, true, true)
        val gone = Discovery.dismissed(s, p!!.intro.feature, d)
        val seen = run(facts, PilotStage.NEW, n = 60, start = gone.copy(shownDay = null))
        assertFalse(p.intro.feature in seen)
        assertTrue(seen.size > 10)
        // And no "New" mark for it.
        assertFalse(gone.isNew(p.intro.feature))
    }

    @Test
    fun laterKeepsItQueuedBehindTheRest() {
        val facts = DiscoveryFacts(flights = listOf(flight(1, airtimeS = 900)))
        val d = days(4)
        val (p, s) = Discovery.pick(intros, facts, PilotStage.CLUB, DiscoveryState(), d[0], false, true, true)
        assertEquals(FeatureId.FINDINGS, p!!.intro.feature)
        val later = Discovery.later(s, FeatureId.FINDINGS, d[0])
        val (p2, s2) = Discovery.pick(intros, facts, PilotStage.CLUB, later, d[1], false, true, true)
        assertEquals("the rest of the queue first", FeatureId.REPLAY_SHARE, p2!!.intro.feature)
        val rest = run(facts, PilotStage.CLUB, n = 10, start = Discovery.opened(s2, FeatureId.REPLAY_SHARE, d[1]))
        assertEquals(FeatureId.FINDINGS, rest.last())
    }

    @Test
    fun demoModeAndTheSwitchIntroduceNothing() {
        val facts = DiscoveryFacts(flights = (1..5).map { flight(it, thermals = 2) })
        val s = DiscoveryState(introduced = mapOf(FeatureId.MONTHLY_STATS to "2027-01-01"))
        val d = days(1)[0]
        assertEquals(null to s, Discovery.pick(intros, facts, PilotStage.CLUB, s, d, demo = true, introduce = true, trophies = true))
        assertEquals(null to s, Discovery.pick(intros, facts, PilotStage.CLUB, s, d, demo = false, introduce = false, trophies = true))
        assertNull(Discovery.badge(s, TileId.MONTH.name, demo = true, introduce = true, trophies = true))
        assertNull(Discovery.badge(s, TileId.MONTH.name, demo = false, introduce = false, trophies = true))
        // Show trophies off: the game's own features are not introduced.
        val atlas = DiscoveryFacts(flights = listOf(flight(1, atlas = true)))
        assertTrue(FeatureId.PASSPORT in run(atlas, PilotStage.CLUB))
        assertFalse(FeatureId.PASSPORT in run(atlas, PilotStage.CLUB, trophies = false))
    }

    @Test
    fun theNewMarkIsForIntroducedAndUnopenedTiles() {
        val d = "2027-01-02"
        val none = DiscoveryState()
        assertNull(Discovery.badge(none, TileId.MONTH.name, false, true, true))
        val introduced = none.copy(introduced = mapOf(FeatureId.MONTHLY_STATS to d, FeatureId.TROPHIES to d))
        assertEquals("New", Discovery.badge(introduced, TileId.MONTH.name, false, true, true))
        assertNull("other tiles", Discovery.badge(introduced, TileId.TASK.name, false, true, true))
        assertNull("opened", Discovery.badge(Discovery.opened(introduced, FeatureId.MONTHLY_STATS, d), TileId.MONTH.name, false, true, true))
        assertNull("no thanks", Discovery.badge(Discovery.dismissed(introduced, FeatureId.MONTHLY_STATS, d), TileId.MONTH.name, false, true, true))
        assertEquals("New", Discovery.badge(introduced, TileId.TROPHIES.name, false, true, true))
        assertNull("trophies off", Discovery.badge(introduced, TileId.TROPHIES.name, false, true, false))
        // Reset forgets everything.
        assertNull(Discovery.badge(Discovery.reset(), TileId.MONTH.name, false, true, true))
    }

    // ---------- words, facts and the file ----------

    @Test
    fun theCardUsesThePilotsOwnNumbers() {
        val facts = DiscoveryFacts(flights = listOf(flight(1, airtimeS = 2700, thermals = 4), flight(2, airtimeS = 600)))
        val i = intros.first { it.feature == FeatureId.THERMALS }
        val w = Discovery.words(i, facts)
        assertEquals("Thermals in your 45 min flight: 4. See where the lift was and how you centred.", w.line)
        assertEquals("debrief/f1", w.screen)
        val months = Discovery.words(intros.first { it.feature == FeatureId.MONTHLY_STATS },
            DiscoveryFacts(flights = listOf(flight(1, month = "2027-01"), flight(2, month = "2027-02"), flight(3, month = "2027-02"))))
        assertTrue(months.line.startsWith("You have flown in 2 months."))
        for (x in intros) {
            val p = Discovery.words(x, facts)
            assertFalse("${x.feature}: placeholders filled", (p.title + p.line).contains('{'))
        }
    }

    @Test
    fun factsLeaveOutSamplesAndMockFlights() {
        fun ff(id: String, trust: Trust, tour: TourTag? = null) = FlightFacts(
            id, t0, t0 + 600_000, 600, trust, true, true, 0.0, 0.0, "s", "kerio", "kenya", 0.0, 2, 0.0, true,
            JudgeState.JUDGED, JudgeSource.SEEN, Verdict.GO, Verdict.GO, false, emptySet(), false, tour, false, null, 1, emptyList(), emptySet(),
            false, true, emptySet(), false, day = "2027-01-05"
        )
        val sampleTour = TourTag("x", "Sample", TourRole.PILOT, sample = true)
        val f = DiscoveryFacts.of(
            listOf(ff("a", Trust.RECORDED, sampleTour), ff("b", Trust.HISTORY), ff("c", Trust.SAMPLE), ff("d", Trust.MOCK)), 2,
            listOf(ReadinessCheck(t0), ReadinessCheck(t0, pulse = 60), ReadinessCheck(t0, sampleBody = true)),
            listOf(ActivityEntry(t0, ActivityKind.SITE_OPENED, "kerio"), ActivityEntry(t0, ActivityKind.SITE_READ, "kerio"), ActivityEntry(t0, ActivityKind.GONOGO_OPENED)),
            stamped = setOf("kerio") // G1 fix X: a flight is stamped only when the passport holds its site
        )
        assertEquals(2.0, f.value(Trigger.REAL_FLIGHTS), 0.0)
        assertEquals(2.0, f.value(Trigger.FLIGHTS_WITH_THERMAL), 0.0)
        assertEquals(2.0, f.value(Trigger.ATLAS_SITE_FLIGHTS), 0.0)
        assertEquals("a sample tour group is not a tour", 0.0, f.value(Trigger.TOUR_FLIGHTS), 0.0)
        assertEquals(1.0, f.value(Trigger.FLYING_MONTHS), 0.0)
        assertEquals(2.0, f.value(Trigger.READINESS_CHECKS), 0.0)
        assertEquals(1.0, f.value(Trigger.READINESS_WITHOUT_STRAP), 0.0)
        assertEquals(1.0, f.value(Trigger.SITE_BRIEFINGS_OPENED), 0.0)
        assertEquals(2.0, f.value(Trigger.IMPORTED_FLIGHTS), 0.0)
        assertEquals(1.0, f.value(Trigger.DAY_ONE), 0.0)
    }

    @Test
    fun theFileRoundTripsAndARestoreMerges() {
        val s = DiscoveryState(
            introduced = mapOf(FeatureId.FINDINGS to "2027-01-03"), opened = mapOf(FeatureId.FINDINGS to "2027-01-04"),
            dismissed = mapOf(FeatureId.VOICE to "2027-01-05"), later = mapOf(FeatureId.TASKS to "2027-01-06"),
            shownDay = "2027-01-06", shownFeature = FeatureId.TASKS
        )
        assertEquals(s, Discovery.decode(Discovery.encode(s)))
        assertEquals(DiscoveryState(), Discovery.decode("not json"))
        assertEquals(DiscoveryState(), Discovery.decode("""{"introduced": {"jetpack": "2027-01-01"}}"""))
        val zip = DiscoveryState(
            introduced = mapOf(FeatureId.FINDINGS to "2026-12-01", FeatureId.THERMALS to "2026-12-02"),
            opened = mapOf(FeatureId.THERMALS to "2026-12-03"), dismissed = mapOf(FeatureId.VOICE to "2026-12-04", FeatureId.LOW_POWER to "2026-12-05"),
            later = mapOf(FeatureId.STRESS_MAP to "2026-12-06")
        )
        val m = Discovery.merge(s, zip)
        assertEquals(mapOf(FeatureId.FINDINGS to "2026-12-01", FeatureId.THERMALS to "2026-12-02"), m.introduced)
        assertEquals(mapOf(FeatureId.FINDINGS to "2027-01-04", FeatureId.THERMALS to "2026-12-03"), m.opened)
        assertEquals(mapOf(FeatureId.VOICE to "2026-12-04", FeatureId.LOW_POWER to "2026-12-05"), m.dismissed)
        assertEquals("the phone's own put-offs and day", s.later, m.later)
        assertEquals(s.shownDay, m.shownDay)
        // The restore block is in GameBackup.
        assertTrue(File("src/main/java/com/paraglidingatlas/garud/game/GameBackup.kt").readText().contains("DiscoveryStore.mergeIn(context, Discovery.decode(text))"))
    }

    @Test
    fun aFeaturesScreenOpenedAnywhereClearsTheMark() {
        assertEquals(FeatureId.MONTHLY_STATS, com.paraglidingatlas.garud.ui.featureOf(Screen.Stats))
        assertEquals(FeatureId.THERMALS, com.paraglidingatlas.garud.ui.featureOf(Screen.Thermal("x", 0)))
        assertNull("decision screens are no feature to mark", com.paraglidingatlas.garud.ui.featureOf(Screen.GoNoGo))
        assertTrue(File("src/main/java/com/paraglidingatlas/garud/ui/Screens.kt").readText().contains("DiscoveryOpened(screen)"))
        // In the list, demo mode marks nothing new.
        val p = com.paraglidingatlas.garud.data.Prefs()
        val s = DiscoveryState(introduced = mapOf(FeatureId.FINDINGS to "2027-01-01"))
        assertEquals("New", com.paraglidingatlas.garud.ui.featureState(FeatureId.FINDINGS, p, s))
        assertNull(com.paraglidingatlas.garud.ui.featureState(FeatureId.FINDINGS, p.copy(demo = true), s))
        assertEquals("Off", com.paraglidingatlas.garud.ui.featureState(FeatureId.CRASH_DETECTION, p, s))
        assertTrue(com.paraglidingatlas.garud.ui.featuresIn(FeatureGroup.MONTHS, p.copy(showTrophies = false))
            .none { it.game && it !in com.paraglidingatlas.garud.ui.LISTED_WITHOUT_TROPHIES })
    }

    @Test
    fun introductionsAreDataNotCode() {
        // An entry the app cannot read is left out, never guessed.
        val i = Introduction(FeatureId.FINDINGS, Trigger.REAL_FLIGHTS, screen = "logbook")
        assertTrue(DiscoveryFacts().met(i.copy(trigger = Trigger.DAY_ONE)))
        assertFalse(DiscoveryFacts().met(i))
        assertEquals(emptyList<Introduction>(), Discovery.parse("""{"introductions": [{"feature": "jetpack", "trigger": "real_flights", "screen": "x"}]}"""))
    }
}
