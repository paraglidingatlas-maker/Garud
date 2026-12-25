package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.WeatherDay
import com.paraglidingatlas.garud.data.WeatherForecast
import com.paraglidingatlas.garud.data.WeatherHour
import com.paraglidingatlas.garud.data.WeatherLevel
import com.paraglidingatlas.garud.game.ActivityEntry
import com.paraglidingatlas.garud.game.ActivityKind
import com.paraglidingatlas.garud.game.Calls
import com.paraglidingatlas.garud.game.Choice
import com.paraglidingatlas.garud.game.Engine
import com.paraglidingatlas.garud.game.FlightFacts
import com.paraglidingatlas.garud.game.GameState
import com.paraglidingatlas.garud.game.GoalFacts
import com.paraglidingatlas.garud.game.GoalKind
import com.paraglidingatlas.garud.game.Goals
import com.paraglidingatlas.garud.game.GoodCall
import com.paraglidingatlas.garud.game.GoodCallFact
import com.paraglidingatlas.garud.game.GroundEntry
import com.paraglidingatlas.garud.game.GroundFacts
import com.paraglidingatlas.garud.game.GroundItem
import com.paraglidingatlas.garud.game.GroundKind
import com.paraglidingatlas.garud.game.GroundLog
import com.paraglidingatlas.garud.game.JudgeSource
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.LandedChoice
import com.paraglidingatlas.garud.game.Pause
import com.paraglidingatlas.garud.game.PauseReason
import com.paraglidingatlas.garud.game.PilotStage
import com.paraglidingatlas.garud.game.ReserveDetail
import com.paraglidingatlas.garud.game.Rules
import com.paraglidingatlas.garud.game.Season
import com.paraglidingatlas.garud.game.SeasonFile
import com.paraglidingatlas.garud.game.SeasonGoal
import com.paraglidingatlas.garud.game.SeasonJson
import com.paraglidingatlas.garud.game.Stage
import com.paraglidingatlas.garud.game.Trust
import com.paraglidingatlas.garud.game.WeekItem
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
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** G1, builder D: the ground log, Good Calls, landed by choice, active weeks and season goals. */
class G1DTest {
    private val utc: ZoneId = ZoneOffset.UTC
    private val day = 86_400_000L
    private fun ms(y: Int, m: Int, d: Int, h: Int = 12, min: Int = 0) = LocalDate.of(y, m, d).atTime(h, min).atZone(utc).toInstant().toEpochMilli()

    // ---------- stores: round trip, broken files, merges ----------

    @Test
    fun groundLogRoundTripAndBrokenFilesReadEmpty() {
        val items = listOf(
            GroundItem(GroundEntry("a", 1000, GroundKind.GROUND_HANDLING, minutes = 40, place = "Training slope")),
            GroundItem(GroundEntry("b", 2000, GroundKind.RESERVE_PRACTICE, detail = ReserveDetail.DRILL)),
            GroundItem(GroundEntry("c", 3000, GroundKind.WALKED_DOWN, place = "Iten"), sample = true),
            GroundItem(GroundEntry("d", 4000, GroundKind.GEAR_CHECK, detail = "Harness"))
        )
        assertEquals(items, GroundLog.decode(GroundLog.encode(items)))
        assertEquals(emptyList<GroundItem>(), GroundLog.decode(null))
        assertEquals(emptyList<GroundItem>(), GroundLog.decode(""))
        assertEquals(emptyList<GroundItem>(), GroundLog.decode("{not json"))
        assertEquals(emptyList<GroundItem>(), GroundLog.decode("{\"entries\": 3}"))
        // A broken or unknown entry is left out, the rest kept.
        val mixed = "{\"entries\":[{\"id\":\"x\",\"t\":5,\"kind\":\"KITING_IN_40_KMH\"},{\"t\":6,\"kind\":\"GEAR_CHECK\"},{\"id\":\"y\",\"t\":7,\"kind\":\"GEAR_CHECK\"}]}"
        assertEquals(listOf("y"), GroundLog.decode(mixed).map { it.entry.id })
        // Samples are shown, never counted.
        assertEquals(listOf("a", "b", "d"), GroundLog.facts(items).map { it.id })
    }

    @Test
    fun groundLogMergeIsTheUnionByIdWithTheEarliestDateAndNoTombstoned() {
        val a = listOf(GroundItem(GroundEntry("a", 5000, GroundKind.GEAR_CHECK)), GroundItem(GroundEntry("b", 1000, GroundKind.WALKED_DOWN)))
        val b = listOf(GroundItem(GroundEntry("a", 3000, GroundKind.GEAR_CHECK)), GroundItem(GroundEntry("c", 2000, GroundKind.GEAR_CHECK)),
            GroundItem(GroundEntry("gone", 2500, GroundKind.GEAR_CHECK)))
        val m = GroundLog.merge(a, b, setOf("ground:gone"))
        assertEquals(listOf("b", "c", "a"), m.map { it.entry.id })
        assertEquals(3000L, m.first { it.entry.id == "a" }.entry.t)
    }

    @Test
    fun anEntryCanBeDatedEarlierButNeverInTheFuture() {
        val now = ms(2026, 12, 25, 15)
        assertEquals(now, GroundLog.timeFor(LocalDate.of(2026, 12, 25), now, utc))
        assertEquals(now, GroundLog.timeFor(LocalDate.of(2026, 12, 30), now, utc))
        assertEquals(ms(2026, 12, 20, 12), GroundLog.timeFor(LocalDate.of(2026, 12, 20), now, utc))
    }

    @Test
    fun callsRoundTripMergeAndFacts() {
        val c1 = GoodCall("c1", 1000, "Kerio Valley", "kerio", 0.6, 35.5, 2300.0, listOf("Gusty"), "cycles", "Not flying today", "the sock",
            own = true, hour = "2026-12-25T13", atCall = mapOf(LimitKind.GUST to 22.0))
        val c2 = GoodCall("c2", 2000, "Iten", saw = emptyList(), sawText = "", sample = false)
        val c3 = GoodCall("c3", 3000, "Iten", saw = listOf("Tired"), sample = true)
        val list = listOf(c1, c2, c3)
        assertEquals(list, Calls.decode(Calls.encode(list)))
        assertEquals(emptyList<GoodCall>(), Calls.decode("[]"))
        assertEquals(emptyList<GoodCall>(), Calls.decode("garbage"))
        // Only real calls with a site and a reason count; c2 has no reason, c3 is a sample.
        assertEquals(listOf(GoodCallFact("c1", 1000, true)), Calls.facts(list))
        // Merge: union by id, earliest version, the look back from either, tombstoned ids out.
        val later = c1.copy(t = 1500, after = mapOf(LimitKind.GUST to 28.0), afterMs = 9000)
        val m = Calls.merge(listOf(c1, c3), listOf(later, c2), setOf("call:c3"))
        assertEquals(listOf("c1", "c2"), m.map { it.id })
        assertEquals(1000L, m[0].t)
        assertEquals(mapOf(LimitKind.GUST to 28.0), m[0].after)
    }

    @Test
    fun seasonFileRoundTripBrokenAndMerge() {
        val s = SeasonFile(true, Pause(PauseReason.INJURY, 500), 500, listOf(SeasonGoal("g1", GoalKind.KITE_SESSIONS, 100)), setOf("g0"))
        assertEquals(s, SeasonJson.decode(SeasonJson.encode(s)))
        assertEquals(SeasonFile(), SeasonJson.decode("{broken"))
        assertEquals(SeasonFile(), SeasonJson.decode(null))
        val phone = SeasonFile(null, null, 900, listOf(SeasonGoal("g1", GoalKind.KITE_SESSIONS, 300)))
        val m = SeasonJson.merge(phone, s)
        assertEquals(true, m.southern) // the phone never picked: the restored choice
        assertNull(m.pause) // lifted on the phone after the restored pause was set
        assertEquals(100L, m.goals.single().chosenMs)
        assertEquals(setOf("g0"), m.removed)
    }

    @Test
    fun landedByChoiceRoundTrip() {
        val c = Choice(true, "Conditions changing")
        assertEquals(c, LandedChoice.decode(LandedChoice.encode(c)))
        assertEquals(Choice(), LandedChoice.decode("nope"))
        val dir = Files.createTempDirectory("g1d").toFile()
        try {
            assertFalse(LandedChoice.read(dir))
            File(dir, "choice.json").writeText(LandedChoice.encode(c))
            assertTrue(LandedChoice.read(dir))
            assertEquals("Conditions changing", LandedChoice.readChoice(dir).reason)
            File(dir, "choice.json").writeText("{broken")
            assertFalse(LandedChoice.read(dir))
        } finally { dir.deleteRecursively() }
    }

    // ---------- the own-call verdict ----------

    private fun hour(time: String, wind: Double, gust: Double) = WeatherHour(
        time, wind, 270.0, gust, listOf(WeatherLevel(850, 1500.0, 15.0, 270.0)), 20.0, 8.0, 100.0, 1000.0, 0.0, 0.0, 0.0
    )

    private fun forecast(wind: Double, gust: Double) = WeatherForecast(
        0.0, 0.0, 0.0, "UTC", 0, (8..19).map { hour(String.format("2026-12-25T%02d:00", it), wind, gust) },
        listOf(WeatherDay("2026-12-25", "07:00", "18:30"))
    )

    @Test
    fun ownCallIsInsideBothTheShownAndTheGameLimits() {
        val shown = PersonalLimits.defaults(Cert.EN_B)
        val game = Stage.clamp(shown, PilotStage.NEW)
        val t = ms(2026, 12, 25, 13, 20)
        val calm = Calls.ownCall(forecast(10.0, 14.0), 0.0, shown, game, t, utc)
        assertNotNull(calm)
        assertTrue(calm!!.first)
        assertEquals("2026-12-25T13", calm.second)
        assertEquals(14.0, calm.third[LimitKind.GUST]!!, 1e-9)
        // Gusts 23: inside the EN-B defaults shown on go or no-go, but close to the new pilot's ceiling: no own call,
        // so loosening limits never makes one.
        val gusty = Calls.ownCall(forecast(12.0, 23.0), 0.0, shown, game, t, utc)!!
        assertFalse(gusty.first)
        // Outside the shown limits.
        assertFalse(Calls.ownCall(forecast(25.0, 35.0), 0.0, shown, shown, t, utc)!!.first)
        // A forecast without the hour gives no verdict.
        assertNull(Calls.ownCall(forecast(10.0, 14.0), 0.0, shown, game, ms(2026, 12, 27, 13), utc))
    }

    @Test
    fun theCallHourStaysInsideTheFlyingDay() {
        assertEquals("2026-12-25T09", Calls.callHour(null, ms(2026, 12, 25, 6, 30), utc))
        assertEquals("2026-12-25T18", Calls.callHour(null, ms(2026, 12, 25, 21), utc))
        assertEquals("2026-12-25T14", Calls.callHour(null, ms(2026, 12, 25, 14, 59), utc))
        // The place's own zone from the forecast.
        val nairobi = forecast(10.0, 14.0).copy(timezone = "Africa/Nairobi", utcOffsetS = 10800)
        assertEquals("2026-12-25T13", Calls.callHour(nairobi, ms(2026, 12, 25, 10), utc))
    }

    @Test
    fun theLookBackIsDueFromSixTheNextEvening() {
        val c = GoodCall("c", ms(2026, 12, 25, 11), "Iten", lat = 0.6, lon = 35.5, saw = listOf("Gusty"), hour = "2026-12-25T11")
        assertEquals(ms(2026, 12, 26, 18), Calls.lookBackFromMs(c, utc))
        assertFalse(Calls.lookBackDue(c, ms(2026, 12, 26, 17, 59), utc))
        assertTrue(Calls.lookBackDue(c, ms(2026, 12, 26, 18), utc))
        assertFalse(Calls.lookBackDue(c.copy(after = emptyMap()), ms(2026, 12, 27), utc)) // answered once: never again
        assertFalse(Calls.lookBackDue(c.copy(lat = null), ms(2026, 12, 27), utc)) // a typed name only: no place to ask for
        assertFalse(Calls.lookBackDue(c, ms(2026, 12, 25, 11) + 120 * day, utc)) // out of past_days reach
        val f = forecast(11.0, 30.0)
        assertEquals(30.0, Calls.valuesAt(f, "2026-12-25T11", 0.0)!![LimitKind.GUST]!!, 1e-9)
        assertNull(Calls.valuesAt(f, "2026-12-29T11", 0.0))
    }

    // ---------- tombstones ----------

    @Test
    fun deletingACallOrAnEntryTakesBackWhatItEarned() {
        val rules = Rules.parse(File("src/main/assets/game/rules.json").readText())
        val now = ms(2026, 12, 25)
        val g1 = GroundFacts(nowMs = now, zone = "UTC", calls = listOf(GoodCallFact("x", now - day, own = true)),
            groundLog = listOf(GroundEntry("w", now - day, GroundKind.WALKED_DOWN)))
        val (s1, d1) = Engine.diff(GameState(), Engine.evaluate(rules, emptyList(), g1), rules, now)
        val keys = d1.new.map { it.key }.toSet()
        assertTrue("good-call:1" in keys && "own-call" in keys && "walked-down" in keys)
        assertEquals("call:x", s1.award("good-call:1")!!.ref)
        val deleted = s1.copy(tombstones = s1.tombstones + "call:x" + "ground:w")
        val (s2, d2) = Engine.diff(deleted, Engine.evaluate(rules, emptyList(), GroundFacts(nowMs = now, zone = "UTC")), rules, now)
        assertEquals(setOf("good-call:1", "own-call", "walked-down"), d2.revoked.map { it.key }.toSet())
        assertTrue(s2.awards.isEmpty())
        // The tombstones stay (they are not flight ids), so a restored copy cannot bring the call back.
        assertTrue("call:x" in s2.tombstones)
    }

    // ---------- active weeks ----------

    private fun ff(id: String, t: Long, trust: Trust = Trust.RECORDED, gameVerdict: Verdict? = Verdict.GO) = FlightFacts(
        id, t, t + 1_800_000, 1800, trust, true, false, 0.0, 0.0, "s", null, null, 0.0, 0, 0.0, false,
        JudgeState.JUDGED, JudgeSource.SEEN, gameVerdict, gameVerdict, false, emptySet(), false, null, false, null, 1, emptyList(),
        emptySet(), false, true, emptySet(), false
    )

    @Test
    fun weeksCountWhatIsNotRedAndTwentyMinutesOfGroundHandling() {
        val flights = listOf(
            ff("ok", ms(2026, 3, 2)), ff("red", ms(2026, 3, 9), gameVerdict = Verdict.NOGO), ff("sample", ms(2026, 3, 16), Trust.SAMPLE),
            ff("mock", ms(2026, 3, 23), Trust.MOCK), ff("unknown", ms(2026, 3, 30), gameVerdict = null), ff("hist", ms(2026, 4, 6), Trust.HISTORY)
        )
        val ground = listOf(
            GroundEntry("g1", ms(2026, 5, 4), GroundKind.GROUND_HANDLING, minutes = 10),
            GroundEntry("g2", ms(2026, 5, 7), GroundKind.GROUND_HANDLING, minutes = 10), // 20 in that week: active
            GroundEntry("g3", ms(2026, 5, 11), GroundKind.GROUND_HANDLING, minutes = 15), // 15 only: not
            GroundEntry("g4", ms(2026, 5, 18), GroundKind.GEAR_CHECK)
        )
        val activity = listOf(ActivityEntry(ms(2026, 6, 1), ActivityKind.SITE_OPENED, "kerio"), ActivityEntry(ms(2026, 6, 8), ActivityKind.GONOGO_OPENED))
        val calls = listOf(GoodCallFact("c", ms(2026, 6, 15)))
        val items = Weeks.items(flights, ground, activity, calls)
        val weeks = Weeks.active(items, Season(2026, false), utc, ms(2026, 12, 25))
        assertEquals(
            listOf(LocalDate.of(2026, 3, 2), LocalDate.of(2026, 3, 30), LocalDate.of(2026, 4, 6), LocalDate.of(2026, 5, 4),
                LocalDate.of(2026, 5, 18), LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 15)),
            weeks.map { it.monday }
        )
        assertEquals(setOf(WeekKind.GROUND_HANDLING), weeks.first { it.monday == LocalDate.of(2026, 5, 4) }.kinds)
        // Nothing dated ahead of the clock counts.
        assertTrue(Weeks.active(listOf(WeekItem(ms(2026, 12, 30), WeekKind.GEAR_CHECK)), Season(2026, false), utc, ms(2026, 12, 25)).isEmpty())
    }

    @Test
    fun seasonsInBothHemispheresAndAWeekAcrossTheBoundary() {
        assertEquals(Season(2026, false), Season.of(LocalDate.of(2026, 1, 1), false))
        assertEquals(Season(2026, false), Season.of(LocalDate.of(2026, 12, 31), false))
        assertEquals(Season(2025, true), Season.of(LocalDate.of(2026, 6, 30), true))
        assertEquals(Season(2026, true), Season.of(LocalDate.of(2026, 7, 1), true))
        assertEquals("2026/27", Season(2026, true).label)
        assertEquals("2026", Season(2026, false).label)
        // Monday 28 Dec 2026 to Sunday 3 Jan 2027: a gear check on 31 Dec counts in 2026, one on 2 Jan in 2027.
        val dec = WeekItem(ms(2026, 12, 31), WeekKind.GEAR_CHECK)
        val jan = WeekItem(ms(2027, 1, 2), WeekKind.GEAR_CHECK)
        val now = ms(2027, 1, 3)
        assertEquals(listOf(LocalDate.of(2026, 12, 28)), Weeks.active(listOf(dec), Season(2026, false), utc, now).map { it.monday })
        assertEquals(1, Weeks.active(listOf(jan), Season(2027, false), utc, now).size)
        assertTrue(Weeks.active(listOf(jan), Season(2026, false), utc, now).isEmpty())
        // Ground handling across New Year: 10 min each side is not 20 in either season.
        val gh = listOf(WeekItem(ms(2026, 12, 31), WeekKind.GROUND_HANDLING, 10), WeekItem(ms(2027, 1, 2), WeekKind.GROUND_HANDLING, 10))
        assertTrue(Weeks.active(gh, Season(2026, false), utc, now).isEmpty())
        // Southern: 30 June and 1 July fall in different seasons.
        val june = WeekItem(ms(2026, 6, 30), WeekKind.GOOD_CALL)
        val july = WeekItem(ms(2026, 7, 1), WeekKind.GOOD_CALL)
        assertEquals(1, Weeks.active(listOf(june, july), Season(2025, true), utc, now).size)
        assertEquals(1, Weeks.active(listOf(june, july), Season(2026, true), utc, now).size)
        assertEquals(2, Weeks.active(listOf(june, july, WeekItem(ms(2026, 8, 10), WeekKind.FLIGHT)), Season(2026, true), utc, now).size)
    }

    @Test
    fun thePauseOnlyChangesTheWordsAndNothingIsAStreak() {
        val open = Weeks.sub(null, utc)
        val paused = Weeks.sub(Pause(PauseReason.INJURY, ms(2026, 12, 3)), utc)
        assertTrue(paused.startsWith("Paused for injury since 3 Dec"))
        assertTrue(open.contains("An empty week takes nothing away"))
        for (s in listOf(open, paused, Weeks.headline(9))) {
            assertFalse(s.contains("in a row", ignoreCase = true))
            assertFalse(s.contains("streak", ignoreCase = true))
            assertFalse(s.contains('!'))
            assertFalse(s.contains('\u2014'))
        }
        assertEquals("Active weeks this season: 9", Weeks.headline(9))
        val weeks = Weeks.active(listOf(WeekItem(ms(2026, 12, 21), WeekKind.GEAR_CHECK), WeekItem(ms(2026, 12, 22), WeekKind.FLIGHT)),
            Season(2026, false), utc, ms(2026, 12, 25))
        assertEquals("This week: a flight and a gear check", Weeks.thisWeek(weeks, ms(2026, 12, 25), utc))
        assertNull(Weeks.thisWeek(weeks, ms(2026, 12, 29), utc))
    }

    // ---------- season goals ----------

    @Test
    fun goalsRollOverWithWhatTheyHadAndDoneOnesStayInTheirSeason() {
        val goals = listOf(
            SeasonGoal("kite", GoalKind.KITE_SESSIONS, ms(2025, 3, 1)),
            SeasonGoal("gear", GoalKind.GEAR_CHECK, ms(2025, 4, 1)),
            SeasonGoal("drill", GoalKind.HANDLE_DRILL, ms(2026, 2, 1))
        )
        val ground = (0 until 6).map { GroundEntry("k$it", ms(2025, 5, 1 + it), GroundKind.GROUND_HANDLING, minutes = 30) } +
            (0 until 5).map { GroundEntry("k2$it", ms(2026, 1, 10 + it), GroundKind.GROUND_HANDLING, minutes = 30) } +
            GroundEntry("gc", ms(2025, 6, 1), GroundKind.GEAR_CHECK) +
            GroundEntry("d1", ms(2026, 2, 2), GroundKind.RESERVE_PRACTICE, detail = ReserveDetail.DRILL) +
            GroundEntry("cl", ms(2026, 2, 3), GroundKind.RESERVE_PRACTICE, detail = ReserveDetail.CLINIC)
        val f = GoalFacts(ground = ground, zone = "UTC")
        val now = ms(2026, 3, 1)
        val shown = Goals.shown(SeasonFile(goals = goals), f, now)
        // The 2025 kite goal rolled over with its 6 sessions and is done in 2026 at the 10th; the done 2025 gear goal is
        // not shown in 2026; the drill goal counts drills only.
        val kite = shown.first { it.goal.id == "kite" }
        assertEquals(Season(2025, false), kite.from)
        assertEquals(11.0, kite.count, 1e-9)
        assertEquals(ms(2026, 1, 13), kite.doneMs)
        assertTrue(shown.none { it.goal.id == "gear" })
        assertEquals(1.0, shown.first { it.goal.id == "drill" }.count, 1e-9)
        assertFalse(shown.first { it.goal.id == "drill" }.done)
        assertEquals("1 of 3", Goals.line(shown.first { it.goal.id == "drill" }, utc))
        // In 2025, before rolling over, the kite goal was open at 6.
        val before = Goals.shown(SeasonFile(goals = goals), f, ms(2025, 12, 1)).first { it.goal.id == "kite" }
        assertEquals(6.0, before.count, 1e-9)
        assertFalse(before.done)
        // Removed goals are not shown.
        assertTrue(Goals.shown(SeasonFile(goals = goals, removed = setOf("drill")), f, now).none { it.goal.id == "drill" })
    }

    @Test
    fun threeAtATimeAndTheMenusHoldNoFlyingTargets() {
        val now = ms(2026, 3, 1)
        val goals = listOf(GoalKind.KITE_SESSIONS, GoalKind.GEAR_CHECK, GoalKind.BRIEFINGS).mapIndexed { i, k -> SeasonGoal("g$i", k, now - i) }
        val shown = Goals.shown(SeasonFile(goals = goals), GoalFacts(zone = "UTC"), now)
        assertFalse(Goals.canAdd(shown, Season(2026, false)))
        assertTrue(Goals.canAdd(shown.take(2), Season(2026, false)))
        assertFalse(GoalKind.KITE_SESSIONS in Goals.offer(PilotStage.NEW, shown))
        for (stage in PilotStage.entries) {
            val menu = Goals.menu(stage)
            assertTrue(menu.size >= 3)
            for (k in menu) for (w in listOf("flights flown", "hours flown", "km", "sites flown", "top landing", "altitude", "climb"))
                assertFalse("${k.title} names $w", k.title.contains(w, ignoreCase = true))
        }
        // Good Calls in a goal use the engine's caps: two on one day count once.
        val calls = listOf(GoodCallFact("a", now), GoodCallFact("b", now + 60_000))
        val p = Goals.progress(SeasonGoal("c", GoalKind.GOOD_CALLS, now), GoalFacts(calls = calls, zone = "UTC"), false, now + day)
        assertEquals(1.0, p.count, 1e-9)
        // Briefings count distinct sites.
        val br = GoalFacts(briefings = listOf(now to "kerio", now + 1 to "kerio", now + 2 to "bir"), zone = "UTC")
        assertEquals(2.0, Goals.progress(SeasonGoal("b", GoalKind.BRIEFINGS, now), br, false, now + day).count, 1e-9)
    }
}
