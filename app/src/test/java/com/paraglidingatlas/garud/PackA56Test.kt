package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.CheckKind
import com.paraglidingatlas.garud.data.CheckSource
import com.paraglidingatlas.garud.data.CheckVerdict
import com.paraglidingatlas.garud.data.DayChecks
import com.paraglidingatlas.garud.data.DayReaches
import com.paraglidingatlas.garud.data.DemoLibrary
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.Flown
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.OwnPace
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Polar
import com.paraglidingatlas.garud.data.WeatherDay
import com.paraglidingatlas.garud.data.WeatherForecast
import com.paraglidingatlas.garud.data.WeatherHour
import com.paraglidingatlas.garud.data.WeatherLevel
import com.paraglidingatlas.garud.data.WeatherThermals
import com.paraglidingatlas.garud.data.XcPoint
import com.paraglidingatlas.garud.data.XcScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Pack A, A5 and A6 (chat 35): the forecast against what was flown, and the possible distance of a day. */
class PackA56Test {
    @get:Rule val tmp = TemporaryFolder()
    private val date = "2027-06-10"
    private val limits = PersonalLimits.defaults(Cert.EN_B)

    private fun hour(
        h: Int, wind: Double? = 10.0, gust: Double? = 14.0, aloft: Double = 15.0, blh: Double? = 1600.0,
        temp: Double = 24.0, dew: Double = 8.0, levels: Boolean = true
    ) = WeatherHour(
        String.format("%sT%02d:00", date, h), wind, 270.0, gust,
        if (levels) listOf(WeatherLevel(925, 800.0, aloft - 5, 260.0), WeatherLevel(850, 1500.0, aloft, 270.0), WeatherLevel(700, 3100.0, aloft + 10, 280.0)) else emptyList(),
        temp, dew, 50.0, blh, 0.0, 0.0, 0.0, 2.0
    )

    private fun forecast(make: (Int) -> WeatherHour) =
        WeatherForecast(46.0, 8.0, 600.0, "Europe/Zurich", 7200, (0..23).map(make), listOf(WeatherDay(date, "05:30", "21:15")))

    /** A flight from 12:00 to 15:00 off a 1000 m take-off. */
    private fun flown(max: Double = 2500.0, mean: Double = 1700.0, wind: Double? = 16.0, climb: Double? = 1.8, thermals: Int = 6, airS: Long = 3 * 3600) =
        Flown(date, 12, 15, 1000.0, max, mean, airS, wind, wind?.let { 265.0 }, climb, thermals)

    // ---------------------------------------------------------------- A5

    @Test fun aDayAsForecastSaysSoOnEveryLine() {
        // Lift 1600 m over a 1000 m take-off: top at 2600 m. Wind at 1500 m: 15 km/h. Thermals: moderate (1.2 to 2.5 m/s).
        val c = DayChecks.of("f1", 1L, forecast { hour(it) }, flown(), CheckSource.KEPT)
        val h = c.row(CheckKind.HEIGHT)!!
        assertEquals(2600.0, h.forecast!!, 0.1)
        assertEquals(2500.0, h.flown!!, 0.1)
        assertEquals(CheckVerdict.AS_FORECAST, h.verdict)
        val w = c.row(CheckKind.WIND)!!
        assertEquals(15.0, w.forecast!!, 0.1)
        assertEquals(1500.0, w.levelM!!, 0.1)
        assertEquals(270.0, w.forecastDeg!!, 0.5)
        assertEquals(CheckVerdict.AS_FORECAST, w.verdict)
        val k = c.row(CheckKind.CLIMB)!!
        assertEquals(WeatherThermals.MODERATE.ordinal.toDouble(), k.forecast!!, 0.0)
        assertEquals(CheckVerdict.AS_FORECAST, k.verdict)
        assertEquals("The day was about as forecast", DayChecks.head(c))
        assertEquals(3, c.tested.size)
    }

    @Test fun lowerHigherAndTheToleranceOfTheHeight() {
        val f = forecast { hour(it) } // top 2600 m, tolerance 250 m
        fun v(max: Double) = DayChecks.of("f", 1L, f, flown(max = max), CheckSource.KEPT).row(CheckKind.HEIGHT)!!.verdict
        assertEquals(CheckVerdict.LESS, v(2300.0))
        assertEquals(CheckVerdict.AS_FORECAST, v(2360.0))
        assertEquals(CheckVerdict.AS_FORECAST, v(2840.0))
        assertEquals(CheckVerdict.MORE, v(2900.0))
        // Cloud base caps the forecast: 125 x (14 - 8) = 750 m, so the top is 1750 m.
        val low = DayChecks.of("f", 1L, forecast { hour(it, temp = 14.0) }, flown(max = 1800.0), CheckSource.KEPT).row(CheckKind.HEIGHT)!!
        assertEquals(1750.0, low.forecast!!, 0.1)
        // The note under "you stayed lower" does not blame the pilot or the forecast.
        val less = DayChecks.of("f", 1L, f, flown(max = 2000.0), CheckSource.KEPT).row(CheckKind.HEIGHT)!!
        assertTrue(DayChecks.note(less)!!.contains("Only you know"))
    }

    @Test fun aShortFlightNearTheHillTestsNothing() {
        val short = flown(max = 1100.0, mean = 950.0, wind = null, climb = null, thermals = 0, airS = 600)
        assertFalse(short.testsLift)
        val c = DayChecks.of("f", 1L, forecast { hour(it) }, short, CheckSource.KEPT)
        assertTrue(c.rows.all { it.verdict == CheckVerdict.UNKNOWN })
        assertEquals("This flight could not test the forecast", DayChecks.head(c))
        assertNotNull(DayChecks.note(c.row(CheckKind.HEIGHT)!!))
        assertNotNull(DayChecks.note(c.row(CheckKind.WIND)!!))
        assertNotNull(DayChecks.note(c.row(CheckKind.CLIMB)!!))
    }

    @Test fun theWindIsReadAtFlyingHeightAndOnlyThenJudged() {
        val f = forecast { hour(it, aloft = 15.0) }
        // Flying around 3000 m: the 700 hPa level, 25 km/h from 280.
        val high = DayChecks.of("f", 1L, f, flown(mean = 2900.0, wind = 40.0), CheckSource.KEPT).row(CheckKind.WIND)!!
        assertEquals(25.0, high.forecast!!, 0.1)
        assertEquals(CheckVerdict.MORE, high.verdict)
        assertEquals(CheckVerdict.LESS, DayChecks.of("f", 1L, f, flown(wind = 4.0), CheckSource.KEPT).row(CheckKind.WIND)!!.verdict)
        // Without winds by height the wind near the ground is shown and not compared.
        val ground = DayChecks.of("f", 1L, forecast { hour(it, levels = false) }, flown(wind = 30.0), CheckSource.RECORD).row(CheckKind.WIND)!!
        assertNull(ground.levelM)
        assertEquals(10.0, ground.forecast!!, 0.1)
        assertEquals(CheckVerdict.UNKNOWN, ground.verdict)
        assertTrue(DayChecks.note(ground)!!.contains("near the ground"))
        assertEquals(20.0, DayChecks.degApart(350.0, 10.0), 0.001)
    }

    @Test fun climbsAgainstTheThermalWord() {
        val f = forecast { hour(it) } // moderate
        fun v(climb: Double, n: Int = 5) = DayChecks.of("f", 1L, f, flown(climb = climb, thermals = n), CheckSource.KEPT).row(CheckKind.CLIMB)!!.verdict
        assertEquals(CheckVerdict.LESS, v(0.8))
        assertEquals(CheckVerdict.AS_FORECAST, v(2.0))
        assertEquals(CheckVerdict.MORE, v(3.1))
        assertEquals(CheckVerdict.UNKNOWN, v(2.0, n = 1))
        assertEquals("Moderate", DayChecks.climbWord(DayChecks.of("f", 1L, f, flown(), CheckSource.KEPT).row(CheckKind.CLIMB)!!))
    }

    @Test fun aHabitIsSaidFromThreeDaysAndUsesTheMiddleDay() {
        val f = forecast { hour(it) } // top 2600 m
        fun check(id: String, max: Double, wind: Double? = 16.0) = DayChecks.of(id, 1L, f, flown(max = max, wind = wind), CheckSource.KEPT)
        val two = listOf(check("a", 2000.0), check("b", 2100.0))
        assertNull(DayChecks.habit(two, CheckKind.HEIGHT))
        val four = two + check("c", 2200.0) + check("d", 2550.0) + DayChecks.of("e", 1L, f, flown(max = 1100.0, thermals = 0, airS = 300), CheckSource.KEPT)
        val h = DayChecks.habit(four, CheckKind.HEIGHT)!!
        assertEquals("the short flight is not counted", 4, h.days)
        assertEquals(3, h.less)
        assertEquals(1, h.asForecast)
        assertEquals(-400.0, h.medianDiff, 0.1)
        assertEquals("Height: on your 4 days you topped out about 400 m under the forecast.", DayChecks.habitText(h) { "${it.toInt()} m" })
        val w = DayChecks.habit(four, CheckKind.WIND)!!
        // The short flight circled enough to measure the wind, so it counts here.
        assertEquals("Wind: on your 5 days the forecast was about right.", DayChecks.habitText(w) { "${it.toInt()} km/h" })
        assertTrue(DayChecks.habitText(DayChecks.habit(four, CheckKind.CLIMB)!!) { "" }.startsWith("Climbs: as forecast on 4 of your 4 days"))
    }

    @Test fun aCheckIsKeptAndReadBack() {
        val c = DayChecks.of("2027-06-10_1200", 1_812_000_000_000L, forecast { hour(it, levels = false) }, flown(wind = null), CheckSource.PAST, liftFromRecord = true)
        val back = DayChecks.fromJson(DayChecks.toJson(c))
        assertEquals(c, back)
        assertNull(DayChecks.fromJson("{not json"))
        assertEquals(CheckSource.RECORD, CheckSource.of("something new"))
    }

    @Test fun pastDaysAreAskedForByDateAndTheRecordFillsTheLift() {
        val past = DayChecks.pastUrl(46.6812, 7.8634, "2024-07-15")
        assertTrue(past.startsWith("https://historical-forecast-api.open-meteo.com/v1/forecast?latitude=46.6812&longitude=7.8634&start_date=2024-07-15&end_date=2024-07-15"))
        assertTrue(past.contains("wind_speed_850hPa") && past.contains("boundary_layer_height") && past.contains("timezone=auto"))
        val rec = DayChecks.recordUrl(46.68, 7.86, "2018-07-15")
        assertTrue(rec.startsWith("https://archive-api.open-meteo.com/v1/archive?"))
        assertTrue(rec.contains("geopotential_height_700hPa"))
        assertFalse(DayChecks.recordUrl(46.68, 7.86, "2018-07-15", levels = false).contains("hPa"))
        assertFalse("the record has no chance of rain", rec.contains("precipitation_probability"))
        // The kept forecast has no top of lift; the record gives it.
        val (filled, did) = DayChecks.fillLift(forecast { hour(it, blh = null) }, forecast { hour(it, blh = 1234.0) })
        assertTrue(did)
        assertEquals(1234.0, filled.hoursOn(date)[13].boundaryLayerM!!, 0.0)
        assertEquals(15.0, filled.hoursOn(date)[13].levels[1].speedKmh, 0.0)
        assertFalse(DayChecks.fillLift(forecast { hour(it) }, forecast { hour(it, blh = 1.0) }).second)
        assertFalse(DayChecks.fillLift(forecast { hour(it, blh = null) }, null).second)
    }

    @Test fun theDayIsFoundFromTheSunBeforeTheTimeZoneIsKnown() {
        // 2024-07-15 23:30 UTC is already the 16th in Nepal (84 E) and in the Alps, and still the 15th in Colombia.
        val t = 1_721_086_200_000L
        assertEquals("2024-07-16", DayChecks.solarDate(t, 84.0))
        assertEquals("2024-07-16", DayChecks.solarDate(t, 8.0))
        assertEquals("2024-07-15", DayChecks.solarDate(t, -75.0))
        // Midday flights, the usual case: the same day everywhere.
        assertEquals("2024-07-15", DayChecks.solarDate(t - 12 * 3_600_000L, 8.0))
        assertEquals("2024-07-16T01", DayChecks.localStamp(t, 7200))
    }

    // ---------------------------------------------------------------- A6

    @Test fun climbAndPaceGrowWithTheLift() {
        assertEquals(1.4, DayReaches.climbFor(1000.0), 0.001)
        assertEquals(2.2, DayReaches.climbFor(2000.0), 0.001)
        assertEquals(3.5, DayReaches.climbFor(9000.0), 0.001)
        val weak = DayReaches.airPace(Polar.GENERIC, 1.0)
        val strong = DayReaches.airPace(Polar.GENERIC, 3.0)
        assertTrue("$weak $strong", weak in 12.0..22.0 && strong in 24.0..36.0 && strong > weak)
    }

    @Test fun aGoodDayForAnEnBPilotWithNoFlightsToGoOn() {
        val f = forecast { hour(it) }
        val r = DayReaches.of(f, GoNoGo.day(f, date, 600.0, limits), 600.0, Polar.GENERIC, Cert.EN_B, null)!!
        assertEquals(9, r.fromHour)
        assertEquals(19, r.toHour)
        assertEquals("capped at four hours for the class", 4.0, r.flyH, 0.001)
        assertEquals(0.5, r.share, 0.001)
        assertTrue("for the pilot: ${r.km} km", r.km in 30..60)
        assertTrue("for a practised pilot: ${r.dayKm} km", r.dayKm in 150..260 && r.dayKm > r.km)
        assertEquals(0, r.km % 5)
        assertTrue(DayReaches.head(r) { "${(it / 1000).toInt()} km" }.startsWith("About "))
        assertTrue(DayReaches.basis(r).contains("EN-B"))
        // The same day on an EN-A wing gives less, on an EN-D wing more.
        fun km(c: Cert) = DayReaches.of(f, GoNoGo.day(f, date, 600.0, PersonalLimits.defaults(c)), 600.0, Polar.GENERIC, c, null)!!.km
        assertTrue(km(Cert.EN_A) < r.km && km(Cert.EN_D) > r.km)
    }

    @Test fun hoursOverThePilotsLimitsOrWithLittleLiftDoNotCount() {
        // Wind over the limit until 13:00: the usable hours start then.
        val windy = forecast { hour(it, wind = if (it < 13) 40.0 else 10.0, gust = if (it < 13) 55.0 else 14.0) }
        val r = DayReaches.of(windy, GoNoGo.day(windy, date, 600.0, limits), 600.0, Polar.GENERIC, Cert.EN_B, null)!!
        assertEquals(13, r.fromHour)
        // Lift of 400 m all day: no usable hour, and the words say so.
        val flat = forecast { hour(it, blh = 400.0) }
        val none = DayReaches.of(flat, GoNoGo.day(flat, date, 600.0, limits), 600.0, Polar.GENERIC, Cert.EN_B, null)!!
        assertEquals(0, none.km)
        assertEquals("Not a day for distance", DayReaches.head(none) { "" })
        // Two usable hours give one flying hour: a day near the hill.
        val brief = forecast { hour(it, blh = if (it in 13..14) 900.0 else 300.0) }
        val near = DayReaches.of(brief, GoNoGo.day(brief, date, 600.0, limits), 600.0, Polar.GENERIC, Cert.EN_A, null)!!
        assertEquals(1.0, near.flyH, 0.001)
        assertEquals("A day for flying near the hill", DayReaches.head(near) { "" })
        // No top of lift in the forecast: nothing is said.
        val blind = forecast { hour(it, blh = null) }
        assertNull(DayReaches.of(blind, GoNoGo.day(blind, date, 600.0, limits), 600.0, Polar.GENERIC, Cert.EN_B, null))
        // Today after 15:00: only the hours left count.
        val late = DayReaches.of(forecast { hour(it) }, GoNoGo.day(forecast { hour(it) }, date, 600.0, limits, isToday = true, fromHour = 15), 600.0, Polar.GENERIC, Cert.EN_B, null)!!
        assertEquals(15, late.fromHour)
    }

    @Test fun thePilotsOwnFlightsSetThePaceAndTheLength() {
        assertNull("four flights are too few", DayReaches.pace(List(4) { 3600L to 10.0 }))
        assertNull("short flights do not count", DayReaches.pace(List(9) { 1800L to 10.0 }))
        // Eight flights of an hour and a half: 3 to 24 km; the pace of the better ones is 12 km/h.
        val own = DayReaches.pace((1..8).map { 5400L to it * 3.0 })!!
        assertEquals(8, own.flights)
        assertEquals(1.5, own.longestH, 0.001)
        assertEquals(12.0, own.kmh, 0.001)
        val f = forecast { hour(it) }
        val plan = GoNoGo.day(f, date, 600.0, limits)
        val mine = DayReaches.of(f, plan, 600.0, Polar.GENERIC, Cert.EN_B, own)!!
        assertEquals(0.6, mine.share, 0.001)
        assertEquals("a quarter longer than the longest flight so far", 1.875, mine.flyH, 0.001)
        assertTrue(DayReaches.basis(mine).contains("your own 8 flights"))
        // A fast pilot with long flights gets the whole day, and never more than the practised figure.
        val fast = DayReaches.of(f, plan, 600.0, Polar.GENERIC, Cert.EN_B, OwnPace(40, 31.0, 9.0))!!
        assertEquals(1.0, fast.share, 0.001)
        assertEquals(fast.dayKm, fast.km)
    }

    /** The owner's own flights (the demo library in the app): the figures the starting values were set against. */
    @Test fun theDemoLibraryGivesABelievablePaceAndEveryLongFlightCanBeRead() {
        val zip = listOf("src/main/assets/demo/flights.zip", "app/src/main/assets/demo/flights.zip").map { File(it) }.first { it.exists() }
        val root = tmp.newFolder("flights")
        assertTrue(zip.inputStream().use { DemoLibrary.install(it, root, tmp.newFolder("t"), "test") { _, _ -> } })
        val long = root.listFiles()!!.filter { it.isDirectory }.mapNotNull { FlightFiles.read(it) }
            .filter { it.samples.size > 30 && (it.samples.last().t - it.samples.first().t) / 1000 >= DayReaches.OWN_MIN_S }
        assertTrue("long flights: ${long.size}", long.size >= 20)
        val pairs = long.map { f -> (f.samples.last().t - f.samples.first().t) / 1000 to (XcScorer.score(f.samples.map { XcPoint(it.t, it.lat, it.lon) }).free?.km ?: 0.0) }
        val own = DayReaches.pace(pairs)!!
        println("A6 library: ${own.flights} flights of 45 min or more, pace ${"%.1f".format(own.kmh)} km/h, longest ${"%.1f".format(own.longestH)} h, " +
            "middle ${"%.1f".format(pairs.map { it.second / (it.first / 3600.0) }.sorted().let { it[it.size / 2] })} km/h")
        assertTrue("pace ${own.kmh}", own.kmh in 3.0..35.0)
        var winds = 0; var climbs = 0
        for (f in long) {
            val fl = DayChecks.flown(f, 3600)
            assertNotNull(f.summary.id, fl); fl!!
            assertTrue(f.summary.id, fl.maxM >= fl.takeoffM - 1 && fl.fromHour in 0..23 && fl.toHour >= fl.fromHour)
            if (fl.windKmh != null) { winds++; assertTrue("${f.summary.id} wind ${fl.windKmh}", fl.windKmh!! in 0.0..90.0 && fl.windFromDeg!! in 0.0..360.0) }
            if (fl.climbMs != null) { climbs++; assertTrue("${f.summary.id} climb ${fl.climbMs}", fl.climbMs!! in 0.1..6.0) }
        }
        println("A5 library: ${long.size} long flights, wind measured on $winds, climbs on $climbs")
        assertTrue(winds > long.size / 2 && climbs > long.size / 2)
    }
}
