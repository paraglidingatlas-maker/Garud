package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.FlyKind
import com.paraglidingatlas.garud.data.FlyPlace
import com.paraglidingatlas.garud.data.Flyable
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.SiteWatch
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.WeatherDay
import com.paraglidingatlas.garud.data.WeatherForecast
import com.paraglidingatlas.garud.data.WeatherHour
import com.paraglidingatlas.garud.data.WeatherLevel
import com.paraglidingatlas.garud.data.WatchedSite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 12, second part: the saved-site alert. */
class SiteWatchTest {
    private val niesen = WatchedSite("Niesen", 46.645, 7.651, 2340.0, listOf("N", "NW"))
    private val plain = WatchedSite("My hill\twith a tab", 59.91234, 10.75432, Double.NaN)

    @Test fun theListComesBackTheSame() {
        val text = SiteWatch.encode(listOf(niesen, plain))
        val back = SiteWatch.decode(text)
        assertEquals(2, back.size)
        assertEquals(niesen, back[0])
        assertEquals("My hill with a tab", back[1].name)
        assertTrue(back[1].elevM.isNaN()); assertTrue(back[1].facing.isEmpty())
        assertEquals(plain.key, back[1].key)
        assertTrue(SiteWatch.decode("").isEmpty())
        assertTrue(SiteWatch.decode("rubbish\n1\t2").isEmpty())
    }

    @Test fun togglingAddsRemovesAndStopsAtTheLimit() {
        val one = SiteWatch.toggle("", niesen)!!
        assertTrue(SiteWatch.isWatched(one, niesen.key))
        assertEquals("", SiteWatch.toggle(one, niesen))
        var all = ""
        for (i in 0 until SiteWatch.MAX_SITES) all = SiteWatch.toggle(all, WatchedSite("s$i", 46.0 + i * 0.01, 7.0, 500.0))!!
        assertEquals(SiteWatch.MAX_SITES, SiteWatch.decode(all).size)
        assertNull(SiteWatch.toggle(all, niesen))                       // full
        assertEquals(SiteWatch.MAX_SITES - 1, SiteWatch.decode(SiteWatch.toggle(all, WatchedSite("s0", 46.0, 7.0, 500.0))!!).size) // taking one out still works
    }

    @Test fun windOntoTheTakeOff() {
        val s = listOf("S")
        assertTrue(SiteWatch.onTakeOff(180.0, 15.0, s))
        assertTrue(SiteWatch.onTakeOff(225.0, 15.0, s))   // south-west on a south take-off: a cross wind, still launchable
        assertFalse(SiteWatch.onTakeOff(270.0, 15.0, s))  // west: across
        assertFalse(SiteWatch.onTakeOff(0.0, 15.0, s))    // north: from behind
        assertTrue(SiteWatch.onTakeOff(0.0, 4.0, s))      // nearly calm: any side
        assertTrue(SiteWatch.onTakeOff(0.0, 15.0, emptyList()))  // facing not known
        assertTrue(SiteWatch.onTakeOff(null, 15.0, s))
        assertTrue(SiteWatch.onTakeOff(350.0, 15.0, listOf("N", "NW")))
        assertTrue(SiteWatch.onTakeOff(0.0, 15.0, listOf("nonsense")))
    }

    @Test fun rememberingDropsOldDays() {
        val told = setOf("a@2026-12-30", "a@2027-01-01", "b@2027-01-02")
        assertEquals(setOf("a@2027-01-01", "b@2027-01-02"), SiteWatch.remember(told, emptyList(), "2027-01-01"))
    }

    // ---------- what is due ----------

    private val limits = PersonalLimits.defaults(Cert.EN_B)
    private val d1 = "2026-12-24"; private val d2 = "2026-12-25"
    // 07:00 UTC on 24 December 2026; the forecasts below are in UTC.
    private val now = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, 11, 24, 7, 0) }.timeInMillis

    /** A flyable hour at a 1,000 m site (as in GoNoGoTest), or a blown-out one, with the wind from [from]. */
    private fun hour(date: String, h: Int, good: Boolean, from: Double) = WeatherHour(
        String.format("%sT%02d:00", date, h), if (good) 10.0 else 45.0, from, if (good) 14.0 else 60.0,
        listOf(WeatherLevel(850, 1500.0, 15.0, from), WeatherLevel(700, 3100.0, 25.0, from)), 20.0, 10.0, 0.0, 1500.0, 0.0, 0.0, 0.0)

    /** Two days; [good1] and [good2] are the good hours of each, wind from [from] all the time. */
    private fun forecast(good1: IntRange?, good2: IntRange?, from: Double = 0.0) = WeatherForecast(46.6, 7.6, 1000.0, "UTC", 0,
        (9..18).map { hour(d1, it, good1 != null && it in good1, from) } + (9..18).map { hour(d2, it, good2 != null && it in good2, from) },
        listOf(WeatherDay(d1, "06:30", "18:40"), WeatherDay(d2, "06:30", "18:40")))

    private val site = WatchedSite("Niesen", 46.6, 7.6, 1000.0, listOf("N", "NW"))

    @Test fun aGoodWindowIsToldOnce() {
        val f = mapOf(site.key to forecast(null, 11..14))
        // The rules this rests on: tomorrow's best window is green and four hours long.
        val plan = GoNoGo.days(f.values.first(), 1000.0, limits, now, count = 2)
        assertEquals(Verdict.GO, plan[1].best!!.verdict); assertEquals(4, plan[1].best!!.hours)
        val due = SiteWatch.due(listOf(site), f, limits, now, emptySet())
        assertEquals(1, due.size)
        assertFalse(due[0].today); assertEquals(d2, due[0].date)
        assertEquals("Niesen: good tomorrow, 11:00 to 15:00", SiteWatch.line(due[0]))
        assertEquals(SiteWatch.line(due[0]), SiteWatch.title(due))
        // Once told, the same day is not told again; the next check with the same forecast is silent.
        val told = SiteWatch.remember(emptySet(), due, d1)
        assertTrue(SiteWatch.due(listOf(site), f, limits, now, told).isEmpty())
    }

    @Test fun todayAndTomorrowAreToldApart() {
        val due = SiteWatch.due(listOf(site), mapOf(site.key to forecast(12..15, 10..16)), limits, now, emptySet())
        assertEquals(listOf(true, false), due.map { it.today })
        assertEquals("Niesen: good today, 12:00 to 16:00", SiteWatch.line(due[0]))
        assertTrue(SiteWatch.body(due).contains("Niesen: good tomorrow, 10:00 to 17:00"))
    }

    @Test fun notForAShortWindowABadDayOrAMissingForecast() {
        assertTrue(SiteWatch.due(listOf(site), mapOf(site.key to forecast(null, 12..12)), limits, now, emptySet()).isEmpty()) // one hour
        assertTrue(SiteWatch.due(listOf(site), mapOf(site.key to forecast(null, null)), limits, now, emptySet()).isEmpty())
        assertTrue(SiteWatch.due(listOf(site), emptyMap(), limits, now, emptySet()).isEmpty())
    }

    @Test fun notWhenTheWindIsFromBehind() {
        // Inside the limits all afternoon, but from the south on a take-off facing north and north-west.
        val f = forecast(null, 11..14, from = 180.0)
        assertTrue(SiteWatch.due(listOf(site), mapOf(site.key to f), limits, now, emptySet()).isEmpty())
        // The same forecast for a place whose facing is not known is told.
        val any = site.copy(facing = emptyList())
        assertEquals(1, SiteWatch.due(listOf(any), mapOf(any.key to f), limits, now, emptySet()).size)
        // And the row in "Flyable for you" says why.
        val p = FlyPlace("Niesen", 46.6, 7.6, 1000.0, FlyKind.OSM, facing = site.facing)
        val days = GoNoGo.days(f, 1000.0, limits, now, count = 2)
        assertEquals("Wind from S: not onto this take-off (faces N, NW)", Flyable.windNote(p, f, days))
        assertNull(Flyable.windNote(p, forecast(null, 11..14, from = 340.0), days))
        assertNull(Flyable.windNote(p.copy(facing = emptyList()), f, days))
    }
}
