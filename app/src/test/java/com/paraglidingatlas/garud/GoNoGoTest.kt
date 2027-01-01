package com.paraglidingatlas.garud

// Wave 7, 7.1, 7.2 and 7.7 (Agent D): personal limits, go or no-go, currency, flyable for you.

import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.AtlasJson
import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.Currency
import com.paraglidingatlas.garud.data.CurrencyFlag
import com.paraglidingatlas.garud.data.CurrencyKind
import com.paraglidingatlas.garud.data.FlyKind
import com.paraglidingatlas.garud.data.FlyPlace
import com.paraglidingatlas.garud.data.FlyRecord
import com.paraglidingatlas.garud.data.FlyRow
import com.paraglidingatlas.garud.data.Flyable
import com.paraglidingatlas.garud.data.FlyableSaved
import com.paraglidingatlas.garud.data.FlyableStore
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.Grade
import com.paraglidingatlas.garud.data.HourVerdict
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Preflight
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.ReadinessNote
import com.paraglidingatlas.garud.data.SpeedUnit
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.data.WeatherDay
import com.paraglidingatlas.garud.data.WeatherForecast
import com.paraglidingatlas.garud.data.WeatherHour
import com.paraglidingatlas.garud.data.WeatherLevel
import com.paraglidingatlas.garud.data.WeatherThermals
import com.paraglidingatlas.garud.data.Wing
import com.paraglidingatlas.garud.ui.limitStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.TimeZone

class GoNoGoTest {
    private val day = WeatherDay("2026-12-24", "06:30", "18:40")
    private val b = PersonalLimits.defaults(Cert.EN_B)

    /** A calm, flyable hour at a 1000 m site: wind 10, gusts 14, moderate thermals, base 1250 m, no rain. */
    private fun hour(
        h: Int = 12, wind: Double? = 10.0, gust: Double? = 14.0, aloft: Double = 15.0, blh: Double = 1500.0,
        temp: Double = 20.0, dew: Double = 10.0, rain: Double? = 0.0, date: String = "2026-12-24"
    ) = WeatherHour(
        String.format("%sT%02d:00", date, h), wind, 270.0, gust,
        listOf(WeatherLevel(850, 1500.0, aloft, 270.0), WeatherLevel(700, 3100.0, aloft + 10, 270.0)),
        temp, dew, 0.0, blh, 0.0, rain, 0.0
    )

    private fun judge(h: WeatherHour, readiness: ReadinessNote? = null, currency: List<CurrencyFlag> = emptyList()) =
        GoNoGo.judge(h, day, 1000.0, b, readiness, currency)

    // ---------- limits ----------

    @Test fun defaultsAreLowerForEnAThanEnC() {
        val a = PersonalLimits.defaults(Cert.EN_A)
        val c = PersonalLimits.defaults(Cert.EN_C)
        for (k in LimitKind.entries) {
            if (k.isMax) assertTrue("$k", a[k] <= c[k]) else assertTrue("$k", a[k] >= c[k])
        }
        assertTrue(a[LimitKind.WIND] < c[LimitKind.WIND])
        assertEquals(WeatherThermals.MODERATE, a.thermals)
        for (cert in Cert.entries) for (k in LimitKind.entries) {
            assertTrue("$cert $k in range", PersonalLimits.defaults(cert)[k] in PersonalLimits.RANGES.getValue(k))
        }
    }

    @Test fun ownValuesWinAndAreMarked() {
        val p = PersonalLimits.set(Prefs(wing = Wing(cert = Cert.EN_A)), LimitKind.GUST, 22.0)
        val l = PersonalLimits.of(p)
        assertEquals(22.0, l[LimitKind.GUST], 0.0)
        assertEquals(15.0, l[LimitKind.WIND], 0.0)
        assertEquals(setOf(LimitKind.GUST), l.setByMe)
        assertEquals("1 set by you, the rest EN-A defaults", PersonalLimits.summary(l))
        assertEquals(emptySet<LimitKind>(), PersonalLimits.of(PersonalLimits.reset(p)).setByMe)
        // Kept inside the range.
        assertEquals(60.0, PersonalLimits.of(PersonalLimits.set(p, LimitKind.GUST, 500.0))[LimitKind.GUST], 0.0)
    }

    @Test fun limitsSurviveTheSettingsStoreAndBadValuesFallBack() {
        var p = Prefs()
        p = PersonalLimits.set(p, LimitKind.WIND, 18.0)
        p = PersonalLimits.set(p, LimitKind.THERMALS, 2.0)
        p = PersonalLimits.set(p, LimitKind.BASE, 900.0)
        val stored = p.toMap().filterValues { it != null }
        assertEquals(p, Prefs.fromMap(stored))
        assertFalse(stored.containsKey("set.lim.gust"))
        val bad = Prefs.fromMap(mapOf("set.lim.wind" to "999", "set.lim.therm" to 7, "set.lim.rain" to "wet"))
        assertNull(bad.limWindKmh); assertNull(bad.limThermals); assertNull(bad.limRainPct)
    }

    @Test fun stepsFollowThePilotsUnits() {
        val kmh = Prefs()
        assertEquals(21.0, limitStep(LimitKind.WIND, 20.0, true, kmh), 1e-9)
        val kt = Prefs(speed = SpeedUnit.KT)
        // 20 km/h is 11 kn; one up is 12 kn. 800 m is 2 625 ft: 2 600 to the nearest 100, one up 2 700.
        assertEquals(12 * 1.852, limitStep(LimitKind.WIND, 20.0, true, kt), 1e-9)
        assertEquals(850.0, limitStep(LimitKind.BASE, 800.0, true, kmh), 1e-9)
        assertEquals(2700 / 3.28084, limitStep(LimitKind.BASE, 800.0, true, Prefs(alt = AltUnit.FT)), 1e-6)
        assertEquals(3.0, limitStep(LimitKind.THERMALS, 3.0, true, kmh), 0.0) // already the top
        assertEquals(0.0, limitStep(LimitKind.RAIN, 0.0, false, kmh), 0.0)
    }

    // ---------- judging an hour ----------

    @Test fun insideEveryLimitIsGreen() {
        val v = judge(hour())
        assertEquals(Verdict.GO, v.verdict)
        assertTrue(v.reasons.isEmpty())
        assertEquals(4.0, v.values[LimitKind.SPREAD]!!, 1e-9)
        assertEquals(1250.0, v.values[LimitKind.BASE]!!, 1e-9)
        assertEquals(15.0, v.values[LimitKind.WIND_ALOFT]!!, 1e-9)
    }

    @Test fun aBrokenLimitIsRedWithItsNumberAndTheLimit() {
        val v = judge(hour(wind = 15.0, gust = 28.0))
        assertEquals(Verdict.NOGO, v.verdict)
        val gust = v.reasons.first { it.kind == LimitKind.GUST }
        assertEquals("Gusts 28 km/h, your limit 25", GoNoGo.text(gust))
        // The spread (13) breaks 10 too; both are listed, worst first.
        assertTrue(v.reasons.any { it.kind == LimitKind.SPREAD && it.verdict == Verdict.NOGO })
        assertEquals("Gust spread 13 km/h, your limit 10", GoNoGo.text(v.reasons.first { it.kind == LimitKind.SPREAD }))
    }

    @Test fun within15PercentIsYellow() {
        // Wind 18 against 20: within 15%. Exactly at the limit is still yellow, past it red.
        assertEquals(Verdict.CLOSE, judge(hour(wind = 18.0, gust = 22.0)).verdict)
        assertEquals(Verdict.CLOSE, judge(hour(wind = 20.0, gust = 23.0)).verdict)
        assertEquals(Verdict.NOGO, judge(hour(wind = 20.5, gust = 23.0)).verdict)
        assertEquals(Verdict.GO, judge(hour(wind = 16.0, gust = 20.0)).verdict)
        // Cloud base is a lowest limit: 800 m; 900 is close, 700 broken.
        assertEquals(Verdict.CLOSE, judge(hour(temp = 17.2, dew = 10.0)).verdict) // 900 m
        val low = judge(hour(temp = 15.6, dew = 10.0)) // 700 m
        assertEquals(Verdict.NOGO, low.verdict)
        assertEquals("Cloud base 700 m above take-off, your limit 800", GoNoGo.text(low.reasons.first()))
    }

    @Test fun thermalsAndRainAndWindAloft() {
        val a = PersonalLimits.defaults(Cert.EN_A)
        val strong = GoNoGo.judge(hour(blh = 2600.0), day, 1000.0, a)
        assertEquals(Verdict.NOGO, strong.verdict)
        assertEquals("Thermals strong, your limit moderate", GoNoGo.text(strong.reasons.first()))
        assertEquals(Verdict.NOGO, judge(hour(rain = 45.0)).verdict)
        assertEquals("Rain chance 45%, your limit 30", GoNoGo.text(judge(hour(rain = 45.0)).reasons.first()))
        assertEquals(Verdict.NOGO, judge(hour(aloft = 32.0)).verdict)
        assertEquals("Wind at 1 500 m 32 km/h, your limit 25", GoNoGo.text(judge(hour(aloft = 32.0)).reasons.first()))
    }

    @Test fun unitsInTheReasonText() {
        val r = judge(hour(wind = 15.0, gust = 28.0)).reasons.first { it.kind == LimitKind.GUST }
        assertEquals("Gusts 15 kn, your limit 13", GoNoGo.text(r, SpeedUnit.KT))
        val base = judge(hour(temp = 15.6, dew = 10.0)).reasons.first()
        assertEquals("Cloud base 2 297 ft above take-off, your limit 2 625", GoNoGo.text(base, alt = AltUnit.FT))
    }

    @Test fun missingValuesAreNotGuessedAndNeverGreen() {
        val v = judge(hour(wind = null, gust = null, rain = null))
        assertEquals(Verdict.CLOSE, v.verdict)
        assertNull(v.values[LimitKind.WIND]); assertNull(v.values[LimitKind.SPREAD]); assertNull(v.values[LimitKind.RAIN])
        assertEquals(listOf("Wind: no forecast", "Gusts: no forecast", "Rain chance: no forecast"), v.reasons.map { GoNoGo.text(it) })
    }

    @Test fun currencyAddsYellowNeverRedAndReadinessStaysOutOfTheVerdict() {
        // Pack B: flight form sits beside the weather verdict, never inside it.
        val low = ReadinessNote(48)
        assertTrue(low.low)
        val v = judge(hour(), readiness = low)
        assertEquals(Verdict.GO, v.verdict)
        assertTrue(v.reasons.isEmpty())
        assertEquals(Verdict.GO, judge(hour(), readiness = ReadinessNote(75)).verdict)
        val flag = CurrencyFlag(CurrencyKind.SEASON, "First flight in 74 days: ground handle first and pick a calm hour")
        val both = judge(hour(), low, listOf(flag, flag))
        assertEquals(Verdict.CLOSE, both.verdict)
        assertEquals(2, both.reasons.size)
        // A broken limit stays red, and comes first.
        val red = judge(hour(gust = 30.0), low, listOf(flag))
        assertEquals(Verdict.NOGO, red.verdict)
        assertEquals(LimitKind.GUST, red.reasons.first().kind)
    }

    // ---------- the day ----------

    private fun hv(hour: Int, v: Verdict) = HourVerdict(hour, v, emptyList(), emptyMap())

    @Test fun bestWindowIsTheLongestGreenRun() {
        val hours = listOf(Verdict.CLOSE, Verdict.GO, Verdict.GO, Verdict.NOGO, Verdict.GO, Verdict.GO, Verdict.GO, Verdict.CLOSE)
            .mapIndexed { i, v -> hv(9 + i, v) }
        val w = GoNoGo.bestWindow(hours)!!
        assertEquals(13, w.startHour); assertEquals(16, w.endHour); assertEquals(Verdict.GO, w.verdict)
        assertEquals("13:00 to 16:00", w.text)
        // From 14:00 on (later today) only two green hours are left.
        assertEquals(14, GoNoGo.bestWindow(hours, 14)!!.startHour)
    }

    @Test fun noGreenFallsBackToYellowAndAllRedHasNoWindow() {
        val yellow = listOf(Verdict.NOGO, Verdict.CLOSE, Verdict.CLOSE, Verdict.NOGO, Verdict.CLOSE).mapIndexed { i, v -> hv(9 + i, v) }
        val w = GoNoGo.bestWindow(yellow)!!
        assertEquals(10, w.startHour); assertEquals(12, w.endHour); assertEquals(Verdict.CLOSE, w.verdict)
        assertNull(GoNoGo.bestWindow(listOf(hv(9, Verdict.NOGO), hv(10, Verdict.NOGO))))
        // A gap in the hours (a missing forecast hour) breaks a run.
        val gap = listOf(hv(9, Verdict.GO), hv(10, Verdict.GO), hv(12, Verdict.GO))
        assertEquals(9 to 11, GoNoGo.bestWindow(gap)!!.let { it.startHour to it.endHour })
    }

    @Test fun daysJudgeNineToSixAndReadinessOnlyToday() {
        val f = GoNoGo.sample("2026-12-24")
        // 10:00 UTC on 24 Dec, offset 0.
        val now = 1_798_106_400_000L
        assertEquals("2026-12-24T10", Weather.localNow(f, now))
        val days = GoNoGo.days(f, 0.0, b, now, ReadinessNote(40))
        assertEquals(listOf("2026-12-24", "2026-12-25"), days.map { it.date })
        assertEquals((9..18).toList(), days[0].hours.map { it.hour })
        assertEquals(10, days[0].fromHour)
        assertTrue(days[0].best == null || days[0].best!!.startHour >= 10)
        // Pack B: a low readiness changes no hour, today or tomorrow.
        assertEquals(GoNoGo.days(f, 0.0, b, now).map { d -> d.hours.map { it.verdict } }, days.map { d -> d.hours.map { it.verdict } })
        assertTrue(days.all { d -> d.hours.none { h -> h.reasons.any { it.kind == null } } })
        // The sample's third afternoon has rain.
        val three = GoNoGo.days(f, 0.0, b, now, count = 3)
        assertTrue(three[2].hours.filter { it.hour >= 13 }.all { it.verdict == Verdict.NOGO })
    }

    @Test fun dayLines() {
        val p = GoNoGo.day(GoNoGo.sample("2026-12-24"), "2026-12-24", 0.0, b)
        assertTrue(GoNoGo.dayLine(p, "today").startsWith("Best today "))
        val late = GoNoGo.day(GoNoGo.sample("2026-12-24"), "2026-12-24", 0.0, b, fromHour = 20)
        assertNull(late.verdict)
        assertEquals("No hours left to judge today", GoNoGo.dayLine(late, "today"))
    }

    @Test fun theSampleForecastIsWellFormed() {
        val f = GoNoGo.sample("2026-12-31", variant = 3, utcOffsetS = 3600)
        assertEquals(72, f.hours.size)
        assertEquals(listOf("2026-12-31", "2027-01-01", "2027-01-02"), f.dates)
        assertEquals(3600, f.utcOffsetS)
        assertTrue(f.hours.all { it.gustKmh!! >= it.windKmh!! })
    }

    // ---------- currency (7.2) ----------

    private val day0 = 1_798_106_400_000L // 24 Dec 2026
    private val dayMs = 86_400_000L
    private fun entry(daysAgo: Int, lat: Double = 0.67, lon: Double = 35.5, airS: Long = 3600, wing: String = "Ozone Rush 6", sample: Boolean = false, site: String = "Iten") =
        LogbookEntry("f$daysAgo$lat", day0 - daysAgo * dayMs, airS, 10f, 2000, null, site, wing, "", sample, false, lat, lon)
    private val rush = Wing("Ozone", "Rush 6", "", Cert.EN_B, generic = false)

    @Test fun currentPilotHasNoFlags() {
        val c = Currency.check(listOf(entry(3), entry(10), entry(200)), day0, rush, 120.0, 0.67 to 35.5)
        assertTrue(c.flags.isEmpty())
        assertEquals(3, c.daysSinceLast)
        assertEquals(2, c.flights90)
        assertEquals(2.0, c.hours90, 1e-9)
        assertEquals("Last flight 3 days ago · 2 flights, 2 h in 90 days", c.summary)
        assertEquals(Grade.GREEN, Preflight.currency(c).grade)
    }

    @Test fun firstFlightOfTheSeason() {
        val c = Currency.check(listOf(entry(74), entry(80)), day0, rush, 120.0, null)
        assertEquals(CurrencyKind.SEASON, c.flags.single().kind)
        assertEquals("First flight in 74 days: ground handle first and pick a calm hour", c.flags.single().line)
        assertNull(Currency.check(listOf(entry(59)), day0, rush, 120.0, null).flags.firstOrNull())
        val row = Preflight.currency(c)
        assertEquals(Grade.AMBER, row.grade)
        assertEquals("Currency", row.title)
    }

    @Test fun samplesDoNotCount() {
        val c = Currency.check(listOf(entry(1, sample = true), entry(90)), day0, rush, 120.0, null)
        assertEquals(90, c.daysSinceLast)
        assertEquals(CurrencyKind.SEASON, c.flags.single().kind)
        val none = Currency.check(listOf(entry(1, sample = true)), day0, rush, 120.0, 10.0 to 10.0)
        assertEquals("No flights in your logbook yet", none.summary)
        assertTrue(none.flags.isEmpty()) // no logbook: no "new site" for everywhere
    }

    @Test fun newWingByHoursOrByAChange() {
        val few = Currency.check(listOf(entry(2)), day0, rush, 2.0, null)
        assertEquals("New wing: 2 h on it so far", few.flags.single().line)
        val swapped = Currency.check(listOf(entry(2, wing = "Advance Iota 2")), day0, rush, 1.5, null)
        assertEquals("New wing since your last flight: 1.5 h on it so far", swapped.flags.single().line)
        val known = Currency.check(listOf(entry(2, wing = "Advance Iota 2")), day0, rush, 40.0, null)
        assertEquals("Wing changed since your last flight (that was on Advance Iota 2)", known.flags.single().line)
        // The generic placeholder never flags; nor does the same wing in another case.
        assertTrue(Currency.check(listOf(entry(2)), day0, Wing(), 0.0, null).flags.isEmpty())
        assertTrue(Currency.check(listOf(entry(2, wing = "ozone rush 6")), day0, rush, 40.0, null).flags.isEmpty())
    }

    @Test fun newSiteWithTheAtlasGuide() {
        val atlas = AtlasJson.parse(File("src/main/assets/sites/atlas.json").readText())
        val site = atlas.sites.first { it.takeoffs.isNotEmpty() }
        val t = site.takeoffs.first()
        val elsewhere = listOf(entry(5, lat = t.lat + 1.0, lon = t.lon))
        val c = Currency.check(elsewhere, day0, rush, 50.0, t.lat to t.lon, atlas.sites)
        val f = c.flags.single()
        assertEquals(CurrencyKind.SITE, f.kind)
        assertEquals("First time at this site: get the site briefing", f.line)
        assertEquals(site.id, f.siteId)
        // Flown within 5 km before: not new.
        val been = listOf(entry(5, lat = t.lat + 0.03, lon = t.lon))
        assertTrue(Currency.check(been, day0, rush, 50.0, t.lat to t.lon, atlas.sites).flags.isEmpty())
        // Not an Atlas site: no link.
        assertNull(Currency.check(elsewhere, day0, rush, 50.0, -40.0 to 170.0, atlas.sites).flags.single().siteId)
    }

    @Test fun severalFlagsOnTheCheckRow() {
        val c = Currency.check(listOf(entry(100, wing = "Old wing")), day0, rush, 0.5, 10.0 to 10.0)
        assertEquals(listOf(CurrencyKind.SEASON, CurrencyKind.WING, CurrencyKind.SITE), c.flags.map { it.kind })
        assertTrue(Preflight.currency(c).line.endsWith("(+2 more)"))
        assertEquals("30 min", Currency.hoursText(0.5))
        assertEquals("yesterday", Currency.ago(1))
    }

    // ---------- flyable for you (7.7) ----------

    @Test fun logbookTakeOffsGroupWithinAKilometre() {
        val e = listOf(
            entry(10, lat = 1.0, lon = 36.0, site = "Kerio"), entry(9, lat = 1.004, lon = 36.003, site = "Kerio"),
            entry(8, lat = 1.006, lon = 36.0, site = "Kerio top"), entry(7, lat = 1.2, lon = 36.0, site = ""),
            entry(6, lat = 1.0, lon = 36.0, sample = true)
        )
        val g = Flyable.groupTakeOffs(e)
        assertEquals(2, g.size)
        val kerio = g.first { it.name == "Kerio" }
        assertEquals(3, kerio.record!!.flights)
        assertTrue(g.any { it.name.startsWith("Take-off at ") && it.record!!.flights == 1 })
        assertTrue(g.all { it.kind == FlyKind.LOGBOOK })
    }

    @Test fun placesMergeLogbookTakeOffsIntoSitesAndSavedTakeOffs() {
        val atlas = AtlasJson.parse(File("src/main/assets/sites/atlas.json").readText())
        val site = atlas.sites.first { it.takeoffs.isNotEmpty() }
        val t = site.takeoffs.first()
        val saved = listOf(Place("Home hill take-off", 5.0, 5.0, 900.0), Place("Landing field", 5.1, 5.1, 300.0))
        val e = listOf(entry(3, lat = t.lat + 0.002, lon = t.lon, airS = 7800), entry(2, lat = 5.003, lon = 5.0), entry(1, lat = 8.0, lon = 8.0, site = "Far"))
        val places = Flyable.places(atlas.sites, saved, e)
        val s = places.first { it.siteId == site.id }
        assertEquals(1, s.record!!.flights)
        assertEquals(7800, s.record!!.bestS)
        assertEquals(t.alt, s.elevM, 0.0)
        assertTrue(places.any { it.kind == FlyKind.SAVED && it.name == "Home hill take-off" && it.record?.flights == 1 })
        assertFalse(places.any { it.name == "Landing field" })
        assertEquals(listOf("Far"), places.filter { it.kind == FlyKind.LOGBOOK }.map { it.name })
        assertEquals(atlas.sites.size + 2, places.size)
        assertTrue(Flyable.isTakeOffName("Launch north"))
        assertTrue(Flyable.isTakeOffName("Iten TO"))
        assertFalse(Flyable.isTakeOffName("Toronto"))
    }

    @Test fun rankingByVerdictThenDistance() {
        fun place(n: String) = FlyPlace(n, 0.0, 0.0, 0.0, FlyKind.SITE)
        fun plan(v: Verdict?) = v?.let { com.paraglidingatlas.garud.data.DayPlan("d", listOf(hv(12, it)), com.paraglidingatlas.garud.data.Window(12, 13, it).takeIf { _ -> v != Verdict.NOGO }) }
        val rows = listOf(
            FlyRow(place("red near"), 1000.0, listOf(plan(Verdict.NOGO))),
            FlyRow(place("green far"), 90_000.0, listOf(plan(Verdict.GO))),
            FlyRow(place("green near"), 5_000.0, listOf(plan(Verdict.GO))),
            FlyRow(place("no forecast"), 10.0, emptyList()),
            FlyRow(place("yellow"), null, listOf(plan(Verdict.CLOSE))),
            // Today is over: tomorrow's verdict leads.
            FlyRow(place("tomorrow green"), 50_000.0, listOf(com.paraglidingatlas.garud.data.DayPlan("d", emptyList(), null), plan(Verdict.GO)))
        )
        assertEquals(listOf("green near", "tomorrow green", "green far", "yellow", "red near", "no forecast"), Flyable.rank(rows).map { it.place.name })
    }

    @Test fun recordLines() {
        val utc = TimeZone.getTimeZone("UTC")
        val march = 1_772_668_800_000L // 5 Mar 2026
        assertEquals("6 flights, best 2 h 10, last in March", Flyable.recordLine(FlyRecord(6, 7800, march), day0, utc))
        assertEquals("1 flight, 45 min, in March 2026", Flyable.recordLine(FlyRecord(1, 2700, march), day0 + 365 * dayMs, utc))
        assertEquals("No flights here yet", Flyable.recordLine(null, day0, utc))
        assertEquals("11–15", Flyable.windowShort(com.paraglidingatlas.garud.data.Window(11, 15, Verdict.GO)))
    }

    @Test fun oneRequestForManyPlaces() {
        val u = FlyableStore.url(listOf(1.0 to 36.0, -1.25 to 36.5))
        assertTrue(u, u.contains("latitude=1.0000,-1.2500&longitude=36.0000,36.5000"))
        assertTrue(u.contains("forecast_days=3"))
        val one = File("src/test/resources/weather/openmeteo-kerio.json").readText()
        val two = "[$one,$one]"
        val parsed = FlyableStore.parseMany(two)
        assertEquals(2, parsed.size)
        assertEquals(72, parsed[1].hours.size)
        assertEquals(1, FlyableStore.parseMany(one).size)
        val keyed = FlyableStore.byKey(listOf("a", "b", "c"), parsed)
        assertEquals(setOf("a", "b"), keyed.keys)
    }

    @Test fun refreshesAtMostOnceAnHourByItself() {
        val f: WeatherForecast = GoNoGo.sample("2026-12-24")
        val saved = FlyableSaved(day0, mapOf("a" to f))
        assertTrue(FlyableStore.shouldFetch(null, listOf("a"), day0))
        assertFalse(FlyableStore.shouldFetch(saved, listOf("a"), day0 + 30 * 60_000))
        assertTrue(FlyableStore.shouldFetch(saved, listOf("a"), day0 + 61 * 60_000))
        assertTrue(FlyableStore.shouldFetch(saved, listOf("a", "b"), day0 + 60_000))
        // A failed try in the last hour waits.
        assertFalse(FlyableStore.shouldFetch(null, listOf("a"), day0, lastFailMs = day0 - 10 * 60_000))
        assertFalse(FlyableStore.shouldFetch(saved, emptyList(), day0 + 2 * 3_600_000))
        assertNotNull(saved.forecasts["a"])
    }
}
