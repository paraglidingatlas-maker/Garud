package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.DayAirs
import com.paraglidingatlas.garud.data.DayWord
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.OdRisk
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.data.WeatherDay
import com.paraglidingatlas.garud.data.WeatherForecast
import com.paraglidingatlas.garud.data.WeatherHour
import com.paraglidingatlas.garud.data.WeatherLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Pack A (chat 33): the day's air, model agreement, the one thing in the way, the wind by height. */
class PackATest {
    private val date = "2027-06-10"
    private val limits = PersonalLimits.defaults(Cert.EN_B)

    private fun hour(
        h: Int, wind: Double? = 10.0, gust: Double? = 14.0, aloft: Double = 15.0, blh: Double? = 1600.0,
        temp: Double = 22.0, dew: Double = 8.0, cape: Double? = 50.0, li: Double? = 2.0, rainProb: Double = 0.0
    ) = WeatherHour(
        String.format("%sT%02d:00", date, h), wind, 270.0, gust,
        listOf(WeatherLevel(925, 800.0, aloft - 5, 260.0), WeatherLevel(850, 1500.0, aloft, 270.0), WeatherLevel(700, 3100.0, aloft + 10, 280.0)),
        temp, dew, cape, blh, 0.0, rainProb, 0.0, li
    )

    private fun forecast(make: (Int) -> WeatherHour) =
        WeatherForecast(46.0, 8.0, 600.0, "Europe/Zurich", 7200, (0..23).map(make), listOf(WeatherDay(date, "05:30", "21:15")))

    // ---------- the day's air ----------

    @Test fun usableHeightIsTheLowerOfLiftAndCloudBase() {
        // Base: 125 m x (22 - 8) = 1750 m; lift tops at 1600 m at 14:00.
        val f = forecast { h -> hour(h, blh = if (h == 14) 1600.0 else 900.0) }
        val a = DayAirs.of(f, date, 600.0)
        assertEquals(1600.0, a.topOfLiftM!!, 0.1)
        assertEquals(1750.0, a.cloudBaseM!!, 0.1)
        assertEquals(1600.0, a.liftM!!, 0.1)
        assertEquals(14, a.peakHour)
        assertEquals(DayWord.GOOD, a.word)
        assertEquals(OdRisk.LOW, a.odRisk)
        assertNull(a.odFromHour)
        // A low cloud base caps it: 125 x 6 = 750 m.
        val low = DayAirs.of(forecast { h -> hour(h, dew = 16.0) }, date, 600.0)
        assertEquals(750.0, low.liftM!!, 0.1)
        assertEquals(DayWord.WEAK, low.word)
    }

    @Test fun wordsFollowTheMarks() {
        assertEquals(DayWord.POOR, DayAirs.wordFor(300.0))
        assertEquals(DayWord.WEAK, DayAirs.wordFor(999.0))
        assertEquals(DayWord.FAIR, DayAirs.wordFor(1000.0))
        assertEquals(DayWord.GOOD, DayAirs.wordFor(1500.0))
        assertEquals(DayWord.VERY_GOOD, DayAirs.wordFor(2400.0))
    }

    @Test fun overdevelopmentHasALevelAndAStartTime() {
        assertNull(DayAirs.odRisk(null, null))
        assertEquals(OdRisk.LOW, DayAirs.odRisk(100.0, 1.0))
        assertEquals(OdRisk.MEDIUM, DayAirs.odRisk(450.0, null))
        assertEquals(OdRisk.MEDIUM, DayAirs.odRisk(null, -2.5))
        assertEquals(OdRisk.HIGH, DayAirs.odRisk(1200.0, 0.0))
        assertEquals(OdRisk.HIGH, DayAirs.odRisk(100.0, -5.0))
        val f = forecast { h -> hour(h, cape = when { h >= 17 -> 1300.0; h >= 15 -> 500.0; else -> 50.0 }) }
        val a = DayAirs.of(f, date, 600.0)
        assertEquals(OdRisk.HIGH, a.odRisk)
        assertEquals(15, a.odFromHour)
        assertEquals("High from 15:00", DayAirs.odText(a))
        // A high risk marks the word down one step and says why.
        assertEquals(DayWord.FAIR, a.word)
        assertEquals(1, a.downs.size)
    }

    @Test fun strongWindHigherUpAndRainMarkTheWordDown() {
        val windy = DayAirs.of(forecast { h -> hour(h, aloft = 35.0) }, date, 600.0)
        assertEquals(DayWord.FAIR, windy.word)
        val both = DayAirs.of(forecast { h -> hour(h, aloft = 35.0, rainProb = 70.0) }, date, 600.0)
        assertEquals(DayWord.WEAK, both.word)
        assertEquals(2, both.downs.size)
    }

    @Test fun nothingKnownWithoutABoundaryLayer() {
        val a = DayAirs.of(forecast { h -> hour(h, blh = null, cape = null, li = null) }, date, 600.0)
        assertNull(a.word)
        assertNull(a.liftM)
        assertNull(a.odRisk)
        assertNotNull(a.cloudBaseM)
    }

    @Test fun heightsAreRounded() {
        assertEquals("1 450 m", DayAirs.height(1437.0, AltUnit.M))
        assertEquals("4 700 ft", DayAirs.height(1437.0, AltUnit.FT))
    }

    // ---------- models ----------

    private fun modelsJson(gfsWind: Double, ecmwfWind: Double, iconWind: Double? = 10.0): String {
        val times = (0..23).joinToString(",") { "\"%sT%02d:00\"".format(date, it) }
        fun col(v: Double?) = (0..23).joinToString(",") { v?.toString() ?: "null" }
        return """{"hourly":{"time":[$times],
            "wind_speed_10m_icon_seamless":[${col(iconWind)}],"wind_gusts_10m_icon_seamless":[${col(iconWind?.plus(4))}],"precipitation_icon_seamless":[${col(0.0)}],
            "boundary_layer_height_icon_seamless":[${col(null)}],"cape_icon_seamless":[${col(20.0)}],"lifted_index_icon_seamless":[${col(null)}],
            "wind_speed_10m_gfs_seamless":[${col(gfsWind)}],"wind_gusts_10m_gfs_seamless":[${col(gfsWind + 4)}],"precipitation_gfs_seamless":[${col(0.0)}],
            "boundary_layer_height_gfs_seamless":[${col(1400.0)}],"cape_gfs_seamless":[${col(30.0)}],"lifted_index_gfs_seamless":[${col(1.5)}],
            "wind_speed_10m_ecmwf_ifs":[${col(ecmwfWind)}],"wind_gusts_10m_ecmwf_ifs":[${col(ecmwfWind + 4)}],"precipitation_ecmwf_ifs":[${col(0.0)}],
            "boundary_layer_height_ecmwf_ifs":[${col(1200.0)}],"cape_ecmwf_ifs":[${col(null)}],"lifted_index_ecmwf_ifs":[${col(null)}]}}"""
    }

    @Test fun modelsAreReadByTheirSuffix() {
        val m = DayAirs.parseModels(modelsJson(12.0, 30.0))
        assertEquals(setOf("icon_seamless", "gfs_seamless", "ecmwf_ifs"), m.runs.keys)
        assertEquals(12.0, m.runs.getValue("gfs_seamless")[12].windKmh!!, 0.01)
        assertNull(m.runs.getValue("icon_seamless")[12].boundaryLayerM)
        // A model with no values at all is left out.
        val two = DayAirs.parseModels(modelsJson(12.0, 30.0, iconWind = null).replace("cape_icon_seamless\":[", "cape_icon_seamless_x\":["))
        assertEquals(setOf("gfs_seamless", "ecmwf_ifs"), two.runs.keys)
        val u = DayAirs.modelsUrl(46.68, 7.86)
        listOf("models=icon_seamless,gfs_seamless,ecmwf_ifs", "boundary_layer_height", "lifted_index", "latitude=46.6800", "forecast_days=3").forEach { assertTrue(it, u.contains(it)) }
    }

    @Test fun whatTheMainForecastLacksIsFilledIn() {
        val f = forecast { h -> hour(h, blh = null, cape = null, li = null) }
        val filled = DayAirs.fill(f, DayAirs.parseModels(modelsJson(12.0, 30.0)))
        val noon = filled.hours[12]
        assertEquals(1400.0, noon.boundaryLayerM!!, 0.1) // the first model that has it: GFS, since ICON gives none
        assertEquals(20.0, noon.capeJkg!!, 0.1)          // ICON has CAPE
        assertEquals(1.5, noon.liftedIndex!!, 0.01)
        // A value the main forecast has is kept.
        val kept = DayAirs.fill(forecast { h -> hour(h, blh = 900.0, cape = null) }, DayAirs.parseModels(modelsJson(12.0, 30.0)))
        assertEquals(900.0, kept.hours[12].boundaryLayerM!!, 0.1)
        assertEquals(f, DayAirs.fill(f, null))
    }

    @Test fun agreementCountsTheModelsThatSayTheSame() {
        val f = forecast { h -> hour(h) } // flyable all day
        // ICON 10 and GFS 12 km/h agree; ECMWF 30 km/h is over the 20 km/h limit all day.
        val a = DayAirs.agreement(f, DayAirs.parseModels(modelsJson(12.0, 30.0)), date, limits)!!
        assertEquals(2, a.agree)
        assertEquals(3, a.of)
        assertEquals("2 of 3 forecasts agree", a.line)
        assertTrue(!a.weak)
        val split = DayAirs.agreement(f, DayAirs.parseModels(modelsJson(30.0, 30.0)), date, limits)!!
        assertEquals(1, split.agree)
        assertTrue(split.weak)
        assertNull(DayAirs.agreement(f, null, date, limits))
        assertNull(DayAirs.agreement(f, DayAirs.parseModels(modelsJson(12.0, 30.0)), "2027-06-11", limits))
    }

    // ---------- the one thing in the way ----------

    @Test fun theBlockerIsWhatHoldsTheHoursBeforeTheWindow() {
        // Gusty until 12:00, fine after.
        val f = forecast { h -> if (h < 13) hour(h, wind = 18.0, gust = 32.0) else hour(h) }
        val plan = GoNoGo.day(f, date, 600.0, limits, isToday = true, fromHour = 9)
        val b = DayAirs.blocker(plan)!!
        assertEquals(13, b.untilHour)
        assertEquals(Verdict.NOGO, b.reason.verdict)
        assertTrue(b.reason.kind == LimitKind.GUST || b.reason.kind == LimitKind.SPREAD)
        assertEquals("Wait until 13:00", DayAirs.blockerHead(b, plan, true))
        assertTrue(DayAirs.whose(b.reason, limits)!!.contains("EN-B"))
        val mine = limits.copy(setByMe = setOf(LimitKind.GUST, LimitKind.SPREAD))
        assertEquals("A limit you set yourself.", DayAirs.whose(b.reason, mine))
    }

    @Test fun noBlockerWhenTheDayIsGreenFromNow() {
        val plan = GoNoGo.day(forecast { h -> hour(h) }, date, 600.0, limits, isToday = true, fromHour = 10)
        assertNull(DayAirs.blocker(plan))
    }

    @Test fun aDayWithNoWindowNamesTheLimitBrokenMost() {
        // Wind over the limit all day; rain only in two hours.
        val f = forecast { h -> hour(h, wind = 28.0, gust = 33.0, rainProb = if (h in 15..16) 80.0 else 0.0) }
        val plan = GoNoGo.day(f, date, 600.0, limits)
        val b = DayAirs.blocker(plan)!!
        assertNull(b.untilHour)
        assertEquals(LimitKind.WIND, b.reason.kind)
        assertEquals("Not on this day", DayAirs.blockerHead(b, plan, false))
        assertEquals("Not today", DayAirs.blockerHead(b, plan, true))
        assertEquals("Mean wind 28 km/h, your limit 20".replace("Mean wind", "Wind"), GoNoGo.text(b.reason))
    }

    @Test fun aYellowWindowSaysWhatToTakeCareOf() {
        // Wind 18 of a 20 limit: close, all day.
        val plan = GoNoGo.day(forecast { h -> hour(h, wind = 18.0, gust = 21.0) }, date, 600.0, limits)
        val b = DayAirs.blocker(plan)!!
        assertEquals(Verdict.CLOSE, b.reason.verdict)
        assertEquals(LimitKind.WIND, b.reason.kind)
        assertEquals("Take care", DayAirs.blockerHead(b, plan, true))
    }

    // ---------- wind by height ----------

    @Test fun windRowsRunFromTheTopDownToTakeOff() {
        val f = forecast { h -> hour(h, wind = if (h >= 15) 22.0 else 10.0, aloft = 24.0) }
        val rows = DayAirs.windRows(f, date, 600.0, limits)
        // 925 hPa at 800 m is above the 600 m take-off by 200 m, so three levels and the take-off row.
        assertEquals(4, rows.size)
        assertEquals(3100.0, rows[0].heightM!!, 0.1)
        assertEquals(800.0, rows[2].heightM!!, 0.1)
        assertNull(rows[3].heightM)
        assertEquals(10, rows[0].cells.size)
        assertEquals(9, rows[0].cells.first().hour)
        // 850 hPa: 24 of a 25 km/h limit is close; 700 hPa: 34 is over.
        assertEquals(Verdict.CLOSE, rows[1].cells[3].verdict)
        assertEquals(Verdict.NOGO, rows[0].cells[3].verdict)
        // Take-off: 10 km/h green, 22 km/h from 15:00 over the 20 km/h limit.
        assertEquals(Verdict.GO, rows[3].cells[0].verdict)
        assertEquals(Verdict.NOGO, rows[3].cells[6].verdict)
        // A high take-off hides the levels below it.
        assertEquals(2, DayAirs.windRows(f, date, 1600.0, limits).size)
        assertTrue(DayAirs.windRows(f, "2027-06-12", 600.0, limits).isEmpty())
    }

    @Test fun aSavedForecastFromBeforeStillReads() {
        val f = Weather.parse(File("src/test/resources/weather/openmeteo-oslo.json").readText())
        val d = f.dates.first()
        val a = DayAirs.of(f, d, f.elevationM)
        assertNotNull(a.cloudBaseM)
        assertTrue(DayAirs.windRows(f, d, f.elevationM, limits).isNotEmpty())
        assertTrue(f.hours.all { it.liftedIndex == null })
        assertTrue(Weather.url(1.0, 2.0).contains("lifted_index"))
        assertTrue(Weather.url(1.0, 2.0).contains("wind_speed_800hPa"))
    }
}
