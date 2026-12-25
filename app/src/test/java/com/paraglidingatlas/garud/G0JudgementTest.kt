package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.CurrencyFlag
import com.paraglidingatlas.garud.data.CurrencyKind
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightExtras
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightMeta
import com.paraglidingatlas.garud.data.FlyableStore
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.Limits
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Reason
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.game.CachedForecast
import com.paraglidingatlas.garud.game.Judge
import com.paraglidingatlas.garud.game.JudgeSource
import com.paraglidingatlas.garud.game.JudgeState
import com.paraglidingatlas.garud.game.JudgeSync
import com.paraglidingatlas.garud.game.Judgement
import com.paraglidingatlas.garud.game.LimitsEntry
import com.paraglidingatlas.garud.game.LimitsHistory
import com.paraglidingatlas.garud.game.PilotStage
import com.paraglidingatlas.garud.game.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** G0, E1: the verdict with every flight, the limits history and the stage ceiling. */
class G0JudgementTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun res(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    private val kerioText by lazy { res("openmeteo-kerio.json") }
    private val kerio by lazy { Weather.parse(kerioText) }
    private val oslo by lazy { Weather.parse(res("openmeteo-oslo.json")) }

    /** 24 Dec 2026, 13:10 in Kenya (UTC+3). */
    private val takeoff = 1_798_107_000_000L
    private val day = 86_400_000L
    private val defaults = PersonalLimits.defaults(Cert.EN_B)

    private fun base(t: Long = takeoff, landing: Long = t + 3_600_000) =
        Judgement(t, landing, 0.6678, 35.647, 2000.0, JudgeState.PENDING)

    @Test
    fun theTakeOffHourIsJudgedFromASavedResponse() {
        assertEquals("2026-12-24T13", Weather.localNow(kerio, takeoff))
        val seen = CachedForecast(0.6678, 35.647, takeoff - 3_600_000, kerio)
        val j = Judge.initial(base(), seen, defaults, defaults, takeoff + 7_200_000)
        assertEquals(JudgeState.JUDGED, j.state)
        assertEquals(JudgeSource.SEEN, j.source)
        assertEquals("2026-12-24T13", j.hour)
        val h = kerio.hours.first { it.time == "2026-12-24T13:00" }
        val expected = GoNoGo.judge(h, kerio.day("2026-12-24"), 2000.0, defaults)
        assertEquals(expected.verdict, j.verdict)
        assertEquals(expected.verdict, j.gameVerdict)
        assertEquals(10800, j.utcOffsetS)
        assertEquals("18:39", j.sunset)
        assertEquals(takeoff - 3_600_000, j.fetchedMs)
    }

    @Test
    fun noForecastWithin10KmGivesPending() {
        // Only Oslo is saved: far away.
        val far = CachedForecast(59.91, 10.75, takeoff - 3_600_000, oslo)
        assertNull(Judge.pickSeen(listOf(far), 0.6678, 35.647, takeoff))
        val j = Judge.initial(base(), null, defaults, defaults, takeoff + 7_200_000)
        assertEquals(JudgeState.PENDING, j.state)
        assertEquals(JudgeSource.NONE, j.source)
        assertEquals("Conditions at take-off not checked yet", Judge.line(j))
    }

    @Test
    fun aForecastFetchedAfterTakeOffOrStaleIsNotSeen() {
        assertNull(Judge.pickSeen(listOf(CachedForecast(0.6678, 35.647, takeoff + 60_000, kerio)), 0.6678, 35.647, takeoff))
        assertNull(Judge.pickSeen(listOf(CachedForecast(0.6678, 35.647, takeoff - 2 * day, kerio)), 0.6678, 35.647, takeoff))
        // 8 km away and an hour old: seen. The newer of two wins.
        val a = CachedForecast(0.6678 + 8_000 / 111_195.0, 35.647, takeoff - 3_600_000, kerio)
        val b = CachedForecast(0.6678, 35.647, takeoff - 600_000, kerio)
        assertEquals(b, Judge.pickSeen(listOf(a, b), 0.6678, 35.647, takeoff))
        assertEquals(a, Judge.pickSeen(listOf(a), 0.6678, 35.647, takeoff))
    }

    @Test
    fun aForecastWithoutTheHourCannotJudge() {
        val later = takeoff + 5 * day
        assertNull(Judge.hourOf(kerio, later))
        assertNull(Judge.judge(base(later), kerio, JudgeSource.AFTER, later, defaults, defaults, later))
    }

    @Test
    fun aPastDaysResponseParsesAndJudges() {
        // A batch answer is an array of the same objects; a single one an object.
        val batch = "[" + kerioText + "," + kerioText + "]"
        val many = FlyableStore.parseMany(batch)
        assertEquals(2, many.size)
        assertEquals(kerio.hours.size, many[1].hours.size)
        val j = Judge.judge(base(), many[0], JudgeSource.AFTER, takeoff + day, defaults, defaults, takeoff + day)!!
        assertEquals(JudgeSource.AFTER, j.source)
        val url = Judge.afterUrl(0.6678, 35.647, 3)
        assertTrue(url.endsWith("&past_days=3"))
        assertTrue(url.contains("timezone=auto"))
        // Review fix: only what go or no-go judges on.
        assertTrue(url.contains("wind_gusts_10m") && url.contains("boundary_layer_height") && url.contains("geopotential_height_850hPa"))
        assertFalse(url.contains("cloud_cover_low") || url.contains("wind_direction_10m") || url.contains("precipitation,"))
        // What the narrow answer gives judges the same as the full one.
        val narrow = Weather.parse(kerioText.replace("\"cloud_cover_low\"", "\"x_low\""))
        assertEquals(Judge.judge(base(), kerio, JudgeSource.AFTER, 1, defaults, defaults, 1)!!.verdict,
            Judge.judge(base(), narrow, JudgeSource.AFTER, 1, defaults, defaults, 1)!!.verdict)
    }

    @Test
    fun pastDaysReachBack92DaysAndNoMore() {
        assertEquals(2, Judge.pastDays(takeoff, takeoff + 3_600_000))
        assertEquals(12, Judge.pastDays(takeoff, takeoff + 10 * day + 1000))
        assertEquals(92, Judge.pastDays(takeoff, takeoff + 91 * day))
        assertNull(Judge.pastDays(takeoff, takeoff + 93 * day))
        assertTrue(Judge.judgeable(takeoff, takeoff + 30 * day))
        assertFalse(Judge.judgeable(takeoff, takeoff + 120 * day))
        // Too old at save: unknown, with no request.
        assertEquals(JudgeState.UNKNOWN, Judge.initial(base(), null, defaults, defaults, takeoff + 200 * day).state)
    }

    @Test
    fun aPendingFlightTurnsUnknownAfter7Days() {
        val p = Judge.initial(base(), null, defaults, defaults, takeoff + 7_200_000)
        val landing = p.landingMs
        assertEquals(JudgeState.PENDING, Judge.expire(p, landing + 6 * day).state)
        assertEquals(JudgeState.UNKNOWN, Judge.expire(p, landing + 7 * day + 1).state)
        assertEquals("Conditions at take-off unknown", Judge.line(Judge.expire(p, landing + 8 * day)))
        // A judged one never expires.
        val judged = Judge.judge(p, kerio, JudgeSource.AFTER, takeoff + day, defaults, defaults, takeoff + day)!!
        assertEquals(judged, Judge.expire(judged, landing + 30 * day))
    }

    private fun lim(wind: Double, gust: Double) = Limits(defaults.values + mapOf(LimitKind.WIND to wind, LimitKind.GUST to gust), setOf(LimitKind.GUST))

    @Test
    fun theFreezeUsesTheLimitsIn72HoursBefore() {
        val h = listOf(LimitsEntry(takeoff - 10 * day, lim(15.0, 20.0)), LimitsEntry(takeoff - 2 * day, lim(18.0, 23.0)),
            LimitsEntry(takeoff - 3_600_000, lim(30.0, 40.0)))
        // At take-off the pilot's own limits are the last set, an hour before.
        assertEquals(40.0, LimitsHistory.inForce(h, takeoff, defaults)[LimitKind.GUST], 0.0)
        // The game uses those of 72 h before: 10 days old, not the ones raised on launch.
        assertEquals(20.0, LimitsHistory.forGame(h, takeoff, defaults, PilotStage.XC)[LimitKind.GUST], 0.0)
        // None that old: the oldest known.
        val young = h.drop(1)
        assertEquals(23.0, LimitsHistory.forGame(young, takeoff, defaults, PilotStage.XC)[LimitKind.GUST], 0.0)
        // None at all: the defaults, clamped.
        assertEquals(minOf(25.0, 29.0), LimitsHistory.forGame(emptyList(), takeoff, defaults, PilotStage.XC)[LimitKind.GUST], 0.0)
    }

    @Test
    fun theCeilingClampsLooseLimits() {
        val loose = lim(40.0, 50.0)
        val p2 = Stage.clamp(loose, PilotStage.NEW)
        assertEquals(19.0, p2[LimitKind.WIND], 0.0)
        assertEquals(24.0, p2[LimitKind.GUST], 0.0)
        assertEquals(8.0, p2[LimitKind.SPREAD], 0.0)
        assertEquals(1.0, p2[LimitKind.THERMALS], 0.0)
        // Wind aloft, base and rain are the pilot's own.
        assertEquals(loose[LimitKind.WIND_ALOFT], p2[LimitKind.WIND_ALOFT], 0.0)
        assertEquals(loose[LimitKind.BASE], p2[LimitKind.BASE], 0.0)
        assertEquals(loose[LimitKind.RAIN], p2[LimitKind.RAIN], 0.0)
        val p3 = Stage.clamp(loose, PilotStage.COMP)
        assertEquals(24.0, p3[LimitKind.WIND], 0.0)
        assertEquals(29.0, p3[LimitKind.GUST], 0.0)
        // Tighter own limits stay.
        assertEquals(12.0, Stage.clamp(lim(12.0, 15.0), PilotStage.XC)[LimitKind.WIND], 0.0)
        // A raised limit on launch cannot turn the game's red into green: judged with the frozen limits.
        val h = listOf(LimitsEntry(takeoff - 10 * day, lim(5.0, 6.0)), LimitsEntry(takeoff - 600_000, lim(50.0, 60.0)))
        val j = Judge.judge(base(), kerio, JudgeSource.SEEN, takeoff, LimitsHistory.inForce(h, takeoff, defaults),
            LimitsHistory.forGame(h, takeoff, defaults, PilotStage.XC), takeoff)!!
        assertEquals(Verdict.NOGO, j.gameVerdict)
    }

    @Test
    fun theStageComesFromTheLogbookUnlessPicked() {
        assertEquals(PilotStage.NEW, Stage.of("", 89, 50.0))
        assertEquals(PilotStage.NEW, Stage.of("", 120, 19.0))
        assertEquals(PilotStage.XC, Stage.of("", 90, 20.0))
        assertEquals(PilotStage.STUDENT, Stage.of("student", 300, 300.0))
        assertEquals(PilotStage.NEW, Stage.of("nonsense", 1, 1.0))
    }

    @Test
    fun limitsHistoryRecordsOnlyChangesAndRoundTrips() {
        val m = 60_000L
        var h = LimitsHistory.record(emptyList(), 1000, defaults)
        h = LimitsHistory.record(h, 20 * m, defaults)
        assertEquals(1, h.size)
        h = LimitsHistory.record(h, 40 * m, lim(18.0, 22.0))
        assertEquals(2, h.size)
        assertEquals(h, LimitsHistory.decode(LimitsHistory.encode(h)))
        assertTrue(LimitsHistory.decode("{broken").isEmpty())
        assertEquals(3, LimitsHistory.merge(h, listOf(LimitsEntry(30 * m, defaults), h[0]), 40 * m).size)
        // Review fix: a change within 10 minutes of the last replaces it; going back to what was before drops it.
        val tried = LimitsHistory.record(h, 45 * m, lim(19.0, 23.0))
        assertEquals(2, tried.size)
        assertEquals(23.0, tried.last().limits[LimitKind.GUST], 0.0)
        assertEquals(1, LimitsHistory.record(h, 45 * m, defaults).size)
    }

    @Test
    fun threeHundredTapsBeforeTakeOffNeverLoosenTheFreeze() {
        // Review fix: the pilot's limits for weeks, then 300 taps between loose and strict in the hour before take-off.
        val strict = lim(15.0, 20.0)
        var h = LimitsHistory.record(emptyList(), takeoff - 30 * day, strict)
        for (i in 0 until 300) h = LimitsHistory.record(h, takeoff - 3_600_000 + i * 10_000L, if (i % 2 == 0) lim(40.0, 50.0) else lim(15.0, 21.0))
        h = LimitsHistory.record(h, takeoff - 60_000, lim(40.0, 50.0))
        assertTrue("coalesced: ${h.size}", h.size <= 3)
        assertEquals(20.0, LimitsHistory.forGame(h, takeoff, defaults, PilotStage.XC)[LimitKind.GUST], 0.0)
        assertEquals(strict, h.first().limits)
    }

    @Test
    fun pruningKeepsWhatTheFreezeNeeds() {
        // Review fix: entries an hour apart for 1000 hours: the newest one older than 72 h and everything after it stay;
        // only older ones are capped.
        val now = takeoff
        val many = (0 until 1000).map { i -> LimitsEntry(now - (1000 - i) * 3_600_000L, lim(10.0 + i % 2, 20.0 + i % 3)) }
        val pruned = LimitsHistory.prune(many, now)
        val anchor = many.last { it.t <= now - LimitsHistory.FREEZE_MS }
        assertTrue(pruned.contains(anchor))
        assertEquals(many.filter { it.t >= anchor.t }, pruned.filter { it.t >= anchor.t })
        assertEquals(LimitsHistory.CAP, pruned.count { it.t < anchor.t })
        assertEquals(LimitsHistory.inForce(many, now - LimitsHistory.FREEZE_MS, defaults), LimitsHistory.inForce(pruned, now - LimitsHistory.FREEZE_MS, defaults))
        assertEquals(pruned, LimitsHistory.merge(many, emptyList(), now))
    }

    @Test
    fun theGameJudgesWithTheStricterOfFrozenAndTakeOffLimits() {
        // Review fix: lowered on launch counts; raised on launch does not.
        val lowered = listOf(LimitsEntry(takeoff - 10 * day, lim(15.0, 20.0)), LimitsEntry(takeoff - 3_600_000, lim(12.0, 16.0)))
        assertEquals(16.0, LimitsHistory.forGame(lowered, takeoff, defaults, PilotStage.XC)[LimitKind.GUST], 0.0)
        assertEquals(12.0, LimitsHistory.forGame(lowered, takeoff, defaults, PilotStage.XC)[LimitKind.WIND], 0.0)
        val raised = listOf(LimitsEntry(takeoff - 10 * day, lim(15.0, 20.0)), LimitsEntry(takeoff - 3_600_000, lim(18.0, 30.0)))
        assertEquals(20.0, LimitsHistory.forGame(raised, takeoff, defaults, PilotStage.XC)[LimitKind.GUST], 0.0)
        // A minimum (cloud base): the higher one is the stricter.
        val a = defaults.copy(values = defaults.values + (LimitKind.BASE to 800.0))
        val b = defaults.copy(values = defaults.values + (LimitKind.BASE to 1200.0))
        assertEquals(1200.0, LimitsHistory.stricter(a, b)[LimitKind.BASE], 0.0)
    }

    @Test
    fun aPickedCompStageMustBeEarnedInTheLogbook() {
        // Review fix: a new pilot who picks Comp is still judged with the new pilot's ceiling.
        assertEquals(PilotStage.NEW, Stage.forTakeoff("comp", emptyList(), takeoff))
        assertEquals(PilotStage.NEW, Stage.forTakeoff("xc", emptyList(), takeoff))
        val logbook = (1..90).map { takeoff - it * day to 1_000L }
        assertEquals(PilotStage.COMP, Stage.forTakeoff("comp", logbook, takeoff))
        // Flights after this take-off do not count for it.
        assertEquals(PilotStage.NEW, Stage.forTakeoff("comp", logbook.map { it.first + 100 * day to it.second }, takeoff))
        // Students, new and club pilots stay as picked; nothing picked comes from the logbook.
        assertEquals(PilotStage.CLUB, Stage.forTakeoff("club", logbook, takeoff))
        assertEquals(PilotStage.XC, Stage.forTakeoff("", logbook, takeoff))
        val loose = listOf(LimitsEntry(takeoff - 10 * day, lim(40.0, 50.0)))
        val i = JudgeSync.Inputs(Prefs(pilotLevel = "comp"), emptyList(), emptyList(), loose, emptyList())
        assertEquals(PilotStage.NEW, i.stageAt(takeoff))
        assertEquals(19.0, i.gameLimits(takeoff)[LimitKind.WIND], 0.0)
        assertEquals(24.0, i.gameLimits(takeoff)[LimitKind.GUST], 0.0)
    }

    private fun hour(time: String, wind: Double) = com.paraglidingatlas.garud.data.WeatherHour(
        time, wind, 180.0, wind + 3, emptyList(), 20.0, 5.0, 100.0, 1000.0, 0.0, 0.0, 0.0)

    @Test
    fun theTakeOffHourFollowsTheClockChange() {
        // Review fix: a forecast fetched in November (UTC+1) judging a take-off on 24 Oct 2026 at 13:10 summer time (UTC+2).
        val t = java.time.Instant.parse("2026-10-24T11:10:00Z").toEpochMilli()
        val f = com.paraglidingatlas.garud.data.WeatherForecast(47.0, 8.0, 1000.0, "Europe/Berlin", 3600,
            listOf(hour("2026-10-24T12:00", 5.0), hour("2026-10-24T13:00", 45.0)),
            listOf(com.paraglidingatlas.garud.data.WeatherDay("2026-10-24", "07:50", "18:20")))
        val b = Judgement(t, t + 4 * 3_600_000L + 50 * 60_000L, 47.0, 8.0, 1000.0, JudgeState.PENDING)
        val j = Judge.judge(b, f, JudgeSource.AFTER, t + day, defaults, defaults, t + day)!!
        assertEquals("2026-10-24T13", j.hour)
        assertEquals(Verdict.NOGO, j.verdict)
        assertEquals("13:10", Judge.takeoffClock(j))
        assertEquals("Europe/Berlin", Judge.decode(Judge.encode(j))!!.timezone)
        // Landed 18:00 summer time: not 30 min before the 18:20 sunset (it would be 17:00 on the November offset).
        assertEquals(false, Judge.landedBeforeSunset(j))
        // The landing from the data now (a cut moved it to 17:00 summer time): before sunset.
        assertEquals(true, Judge.landedBeforeSunset(j, t + 3 * 3_600_000L + 50 * 60_000L))
    }

    @Test
    fun judgementRoundTripsWithMissingValues() {
        val r = listOf(Reason(Verdict.CLOSE, LimitKind.WIND_ALOFT, Double.NaN, 25.0, heightM = Double.NaN), Reason(Verdict.CLOSE, note = "New wing: 2 h on it so far"))
        val j = base().copy(state = JudgeState.JUDGED, source = JudgeSource.AFTER, hour = "2026-12-24T13", utcOffsetS = 10800, sunset = "18:39",
            verdict = Verdict.CLOSE, reasons = r, limits = defaults.values, gameVerdict = Verdict.CLOSE, gameReasons = r.take(1),
            gameLimits = defaults.values, currency = listOf(CurrencyFlag(CurrencyKind.WING, "New wing: 2 h on it so far")), fetchedMs = 5, createdMs = 4, judgedMs = 6)
        val back = Judge.decode(Judge.encode(j))!!
        assertEquals(j.copy(reasons = emptyList(), gameReasons = emptyList()), back.copy(reasons = emptyList(), gameReasons = emptyList()))
        assertTrue(back.reasons[0].missing)
        assertEquals(r[1], back.reasons[1])
        assertNull(Judge.decode("nope"))
    }

    @Test
    fun theDebriefLineSaysTheVerdictAndTheMainReason() {
        val gust = Reason(Verdict.CLOSE, LimitKind.GUST, 23.0, 25.0)
        val j = base().copy(state = JudgeState.JUDGED, utcOffsetS = 10800, verdict = Verdict.CLOSE, reasons = listOf(gust))
        assertEquals("Take-off 13:10: close to a limit, gusts 23 km/h, your limit 25", Judge.line(j))
        val red = j.copy(verdict = Verdict.NOGO, reasons = listOf(Reason(Verdict.NOGO, LimitKind.GUST, 28.0, 25.0), gust))
        assertEquals("Take-off 13:10: outside your limits, gusts 28 km/h, your limit 25", Judge.line(red))
        assertEquals("Take-off 13:10: inside your limits", Judge.line(j.copy(verdict = Verdict.GO, reasons = emptyList())))
        assertEquals("Conditions at take-off not checked yet", Judge.line(null))
        for (s in listOf(Judge.line(j), Judge.line(red))) assertFalse(s.contains('\u2014'))
    }

    @Test
    fun landedBeforeSunsetUsesThePlaceTime() {
        val j = base().copy(utcOffsetS = 10800, sunset = "18:39")
        // Landing 14:10 local.
        assertEquals(true, Judge.landedBeforeSunset(j))
        // Landing 18:20 local: within 30 minutes of sunset.
        assertEquals(false, Judge.landedBeforeSunset(j.copy(landingMs = takeoff + (5 * 60 + 10) * 60_000L)))
        assertNull(Judge.landedBeforeSunset(base()))
    }

    // ---------- the flight folders ----------

    private fun kerioFlight(root: File, id: String, t: Long): File {
        val samples = (0 until 1200).map { i -> Sample(t + i * 1000L, 0.6678 + i * 1e-5, 35.647, 2000.0 - i * 0.5, 1980.0 - i * 0.5, 9f, -0.5f, null) }
        val dir = File(root, id)
        FlightFiles.write(dir, id, samples, emptyList(), FlightExtras(events = listOf(FlightEvent.TakeOff(t), FlightEvent.Landing(t + 1_199_000))), FlightMeta())
        return dir
    }

    private fun inputs(saved: List<CachedForecast> = emptyList()) =
        JudgeSync.Inputs(Prefs(), emptyList(), emptyList(), emptyList(), saved)

    @Test
    fun flightsGetAJudgementAndPendingOnesAreJudgedAfter() {
        val root = tmp.newFolder("flights")
        val dir = kerioFlight(root, "20261224-101000", takeoff)
        kerioFlight(root, "demo-20261224-101000", takeoff)
        val now = takeoff + 2 * 3_600_000
        assertEquals(listOf("20261224-101000"), JudgeSync.localPass(root, inputs(), now))
        assertEquals(JudgeState.PENDING, Judge.read(dir)!!.state)
        assertNull("samples are never judged", Judge.read(File(root, "demo-20261224-101000")))
        // Offline: stays pending.
        assertTrue(JudgeSync.networkPass(root, inputs(), now) { throw java.io.IOException("offline") }.isEmpty())
        assertEquals(JudgeState.PENDING, Judge.read(dir)!!.state)
        var asked = ""
        assertEquals(listOf("20261224-101000"), JudgeSync.networkPass(root, inputs(), now) { asked = it; kerioText })
        assertTrue(asked.contains("past_days=2"))
        val j = Judge.read(dir)!!
        assertEquals(JudgeState.JUDGED, j.state)
        assertEquals(JudgeSource.AFTER, j.source)
        assertNotNull(j.verdict)
        // Nothing left pending: no request.
        assertTrue(JudgeSync.networkPass(root, inputs(), now) { error("no request expected") }.isEmpty())
    }

    @Test
    fun aFailedRequestBacksOffForSixHours() {
        val root = tmp.newFolder("flights-backoff")
        val dir = kerioFlight(root, "20261224-101000", takeoff)
        val now = takeoff + 2 * 3_600_000
        JudgeSync.localPass(root, inputs(), now)
        val backoff = JudgeSync.FileBackoff(File(tmp.root, "judge-retry.json"))
        var calls = 0
        assertTrue(JudgeSync.networkPass(root, inputs(), now, backoff) { calls++; throw java.io.IOException("offline") }.isEmpty())
        assertEquals(1, calls)
        assertEquals(now + JudgeSync.BACKOFF_MS, backoff.nextTryMs())
        // Within 6 h: no request at all.
        assertTrue(JudgeSync.networkPass(root, inputs(), now + 3_600_000, backoff) { calls++; kerioText }.isEmpty())
        assertEquals(1, calls)
        assertEquals(JudgeState.PENDING, Judge.read(dir)!!.state)
        // After: asked again and judged.
        assertEquals(listOf("20261224-101000"), JudgeSync.networkPass(root, inputs(), now + JudgeSync.BACKOFF_MS, backoff) { calls++; kerioText })
    }

    @Test
    fun aCutMovesTheLandingInTheJudgement() {
        // Review fix: the landing follows the cut (and its undo), the take-off judged stays.
        val root = tmp.newFolder("flights-cut")
        val dir = kerioFlight(root, "20261224-101000", takeoff)
        val now = takeoff + 2 * 3_600_000
        JudgeSync.localPass(root, inputs(), now)
        assertEquals(takeoff + 1_199_000, Judge.read(dir)!!.landingMs)
        assertTrue(FlightFiles.writeCut(dir, takeoff + 600_000))
        assertEquals(listOf("20261224-101000"), JudgeSync.localPass(root, inputs(), now))
        assertEquals(takeoff + 600_000, Judge.read(dir)!!.landingMs)
        assertEquals(takeoff, Judge.read(dir)!!.takeoffMs)
        assertTrue(JudgeSync.localPass(root, inputs(), now).isEmpty())
        FlightFiles.removeCut(dir)
        JudgeSync.localPass(root, inputs(), now)
        assertEquals(takeoff + 1_199_000, Judge.read(dir)!!.landingMs)
    }

    @Test
    fun theLocalPassStopsInTheAir() {
        val root = tmp.newFolder("flights-air")
        val dir = kerioFlight(root, "20261224-101000", takeoff)
        assertTrue(JudgeSync.localPass(root, inputs(), takeoff + 3_600_000) { true }.isEmpty())
        assertNull(Judge.read(dir))
    }

    @Test
    fun aSeenForecastJudgesAtOnce() {
        val root = tmp.newFolder("flights2")
        val dir = kerioFlight(root, "20261224-101000", takeoff)
        JudgeSync.localPass(root, inputs(listOf(CachedForecast(0.6678, 35.647, takeoff - 1_800_000, kerio))), takeoff + 3_600_000)
        assertEquals(JudgeSource.SEEN, Judge.read(dir)!!.source)
        // An old flight (an import from long ago) is unknown without a request.
        val old = kerioFlight(root, "20250101-101000", takeoff - 400 * day)
        JudgeSync.localPass(root, inputs(), takeoff)
        assertEquals(JudgeState.UNKNOWN, Judge.read(old)!!.state)
    }
}
