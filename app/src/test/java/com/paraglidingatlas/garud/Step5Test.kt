package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Airspace
import com.paraglidingatlas.garud.data.AirspaceHours
import com.paraglidingatlas.garud.data.AirspaceLimit
import com.paraglidingatlas.garud.data.AirspaceOff
import com.paraglidingatlas.garud.data.AirspaceOptions
import com.paraglidingatlas.garud.data.AirspaceRef
import com.paraglidingatlas.garud.data.AirspaceSession
import com.paraglidingatlas.garud.data.AirspaceTypes
import com.paraglidingatlas.garud.data.AirspaceUnit
import com.paraglidingatlas.garud.data.AirspaceWarner
import com.paraglidingatlas.garud.data.OpenAir
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 5: published hours, "off for today", "goes active soon" and the pilot's own OpenAir file. */
class Step5Test {
    // Monday 4 Jan 2027 00:00 UTC.
    private val mon = 1799020800000L
    private fun at(day: Int, h: Int, m: Int = 0) = mon + day * 86_400_000L + h * 3_600_000L + m * 60_000L

    private fun hours(vararg slots: Triple<Int, String, String>): AirspaceHours? {
        val arr = slots.joinToString(",") { (d, a, b) ->
            """{"dayOfWeek":$d,"startTime":"$a","endTime":"$b","byNotam":false,"sunrise":false,"sunset":false,"publicHolidaysExcluded":false}"""
        }
        return AirspaceHours.parse(JSONObject("""{"operatingHours":[$arr]}"""))
    }

    private fun box(id: String, hours: AirspaceHours? = null, type: Int = AirspaceTypes.RESTRICTED) = Airspace(
        id, "R-$id", type, 8,
        listOf(doubleArrayOf(46.0, 7.0), doubleArrayOf(46.0, 7.1), doubleArrayOf(46.1, 7.1), doubleArrayOf(46.1, 7.0)),
        AirspaceLimit.GROUND, AirspaceLimit(3000.0, AirspaceUnit.M, AirspaceRef.MSL), hours
    )

    @Test fun theTestMondayIsAMonday() {
        val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = mon }
        assertEquals(java.util.Calendar.MONDAY, c.get(java.util.Calendar.DAY_OF_WEEK))
        assertEquals(0, c.get(java.util.Calendar.HOUR_OF_DAY))
    }

    @Test fun alwaysOpenHoursMeanNoHours() {
        assertNull(hours(*(0..6).map { Triple(it, "00:00", "00:00") }.toTypedArray()))
        assertNull(AirspaceHours.parse(null))
        assertNull(AirspaceHours.parse(JSONObject("""{"operatingHours":[]}""")))
        // Sunrise or sunset: Garud does not know, so it says nothing.
        assertNull(AirspaceHours.parse(JSONObject("""{"operatingHours":[{"dayOfWeek":0,"startTime":"08:00","sunrise":false,"sunset":true,"byNotam":false}]}""")))
    }

    @Test fun weekdayHours() {
        val h = hours(*(0..4).map { Triple(it, "08:00", "16:00") }.toTypedArray())!!
        assertTrue(h.activeAt(at(0, 8)))
        assertTrue(h.activeAt(at(4, 15, 59)))
        assertFalse(h.activeAt(at(0, 16)))
        assertFalse(h.activeAt(at(5, 12)))
        assertNull(h.nextStartMs(at(2, 9)))
        assertEquals(at(1, 8), h.nextStartMs(at(0, 20)))
        assertEquals(at(7, 8), h.nextStartMs(at(4, 16, 30))) // Friday evening to Monday morning
        assertEquals("Mon-Fri 08:00-16:00 UTC", h.label())
    }

    @Test fun hoursOverMidnightAndToMidnight() {
        val h = hours(Triple(5, "22:00", "02:00"), Triple(1, "18:00", "00:00"))!!
        assertTrue(h.activeAt(at(5, 23)))
        assertTrue(h.activeAt(at(6, 1, 59)))
        assertFalse(h.activeAt(at(6, 2)))
        assertTrue(h.activeAt(at(1, 23, 59)))
        assertFalse(h.activeAt(at(2, 0)))
    }

    @Test fun offForTodayEmptiesItselfTheNextDay() {
        var pref = AirspaceOff.toggle("", "2027-01-04", "a")
        pref = AirspaceOff.toggle(pref, "2027-01-04", "b")
        assertEquals(setOf("a", "b"), AirspaceOff.ids(pref, "2027-01-04"))
        assertEquals(emptySet<String>(), AirspaceOff.ids(pref, "2027-01-05"))
        pref = AirspaceOff.toggle(pref, "2027-01-04", "a")
        assertEquals(setOf("b"), AirspaceOff.ids(pref, "2027-01-04"))
        assertEquals("", AirspaceOff.toggle(pref, "2027-01-04", "b"))
        // A new day starts a new list.
        assertEquals(setOf("c"), AirspaceOff.ids(AirspaceOff.toggle(pref, "2027-01-05", "c"), "2027-01-05"))
        assertEquals("2027-01-04", AirspaceOff.day(at(0, 12), java.util.TimeZone.getTimeZone("UTC")))
    }

    @Test fun anAirspaceThatIsOffIsNotWarnedAbout() {
        val a = box("x")
        assertEquals(1, AirspaceWarner().onFix(0, 46.05, 7.05, 1000.0, 500.0, listOf(a), AirspaceOptions()).size)
        assertEquals(0, AirspaceWarner().onFix(0, 46.05, 7.05, 1000.0, 500.0, listOf(a), AirspaceOptions(off = setOf("x"))).size)
    }

    @Test fun hoursNeverSilenceAWarningTheyAddAWord() {
        val a = box("x", hours(Triple(0, "08:00", "16:00")))
        val cold = AirspaceWarner().onFix(0, 45.995, 7.05, 1000.0, 500.0, listOf(a), AirspaceOptions(nowUtcMs = at(0, 18)))
        assertEquals(1, cold.size)
        assertTrue(cold[0].text, cold[0].text.endsWith("not active now by its hours, turn away"))
        val hot = AirspaceWarner().onFix(0, 45.995, 7.05, 1000.0, 500.0, listOf(a), AirspaceOptions(nowUtcMs = at(0, 10)))
        assertFalse(hot[0].text.contains("not active"))
    }

    @Test fun goesActiveSoonIsToldOnceAndOnlyWithHours() {
        val s = AirspaceSession()
        val timed = box("t", hours(Triple(0, "14:00", "16:00")))
        s.onLoaded(46.0, 7.0, 0, listOf(timed, box("always")), emptyList())
        val o = AirspaceOptions()
        assertTrue(s.soon(at(0, 13), 46.05, 7.05, o).isEmpty())             // an hour to go
        val told = s.soon(at(0, 13, 40), 46.05, 7.05, o)
        assertEquals(1, told.size)
        assertEquals("t", told[0].first.id)
        assertEquals(20, told[0].second)
        assertTrue(s.soon(at(0, 13, 45), 46.05, 7.05, o).isEmpty())         // told once
        assertTrue(s.soon(at(0, 14, 5), 46.05, 7.05, o).isEmpty())          // active now
        // Far away, or switched off: nothing.
        val far = AirspaceSession().apply { onLoaded(46.0, 7.0, 0, listOf(timed), emptyList()) }
        assertTrue(far.soon(at(0, 13, 40), 46.5, 7.05, o).isEmpty())
        assertTrue(far.soon(at(0, 13, 40), 46.05, 7.05, AirspaceOptions(off = setOf("t"))).isEmpty())
    }

    @Test fun openAirHeights() {
        assertTrue(OpenAir.limit("SFC")!!.isGround)
        assertTrue(OpenAir.limit("GND")!!.isGround)
        assertEquals(AirspaceLimit(95.0, AirspaceUnit.FL, AirspaceRef.STD), OpenAir.limit("FL95"))
        assertEquals(AirspaceLimit(195.0, AirspaceUnit.FL, AirspaceRef.STD), OpenAir.limit("FL 195"))
        assertEquals(AirspaceLimit(1500.0, AirspaceUnit.FT, AirspaceRef.MSL), OpenAir.limit("1500ft MSL"))
        assertEquals(AirspaceLimit(1500.0, AirspaceUnit.FT, AirspaceRef.MSL), OpenAir.limit("1500MSL"))
        assertEquals(AirspaceLimit(4500.0, AirspaceUnit.FT, AirspaceRef.MSL), OpenAir.limit("4500 FT AMSL"))
        assertEquals(AirspaceLimit(300.0, AirspaceUnit.M, AirspaceRef.GND), OpenAir.limit("300m AGL"))
        assertEquals(AirspaceLimit(1000.0, AirspaceUnit.FT, AirspaceRef.GND), OpenAir.limit("1000 ft AGL"))
        assertEquals(AirspaceLimit(2000.0, AirspaceUnit.M, AirspaceRef.MSL), OpenAir.limit("2000 M"))
        assertEquals(AirspaceUnit.FL, OpenAir.limit("UNLIM")!!.unit)
        assertNull(OpenAir.limit("see NOTAM"))
    }

    @Test fun openAirPoints() {
        val p = OpenAir.point("46:30:00 N 007:15:00 E")!!
        assertEquals(46.5, p[0], 1e-9); assertEquals(7.25, p[1], 1e-9)
        val q = OpenAir.point("33:30.5S 070:40.0W")!!
        assertEquals(-33.508333, q[0], 1e-5); assertEquals(-70.666667, q[1], 1e-5)
        assertNull(OpenAir.point("nothing"))
    }

    @Test fun openAirFile() {
        val r = OpenAir.parse("""
            * A test file
            AC R
            AN LS-R8 Test range
            AL GND
            AH 2000ft MSL
            DP 46:00:00 N 007:00:00 E
            DP 46:00:00 N 007:06:00 E
            DP 46:06:00 N 007:06:00 E
            DP 46:06:00 N 007:00:00 E

            AC CTR
            AN SION CTR * with a comment
            AL SFC
            AH FL 130
            V X=46:13:00 N 007:20:00 E
            DC 5

            AC D
            AN TMA part
            AL 1500 m
            AH FL100
            V X=46:30:00 N 007:00:00 E
            V D=+
            DA 10, 270, 90
            DP 46:30:00 N 007:00:00 E

            AC Q
            AN No heights
            DP 46:00:00 N 007:00:00 E
            DP 46:00:00 N 007:06:00 E
            DP 46:06:00 N 007:06:00 E
        """.trimIndent(), "own:test.txt")
        assertEquals(3, r.items.size)
        assertEquals(1, r.skipped)
        val (range, ctr, tma) = r.items
        assertEquals("own:test.txt:0", range.id)
        assertEquals("LS-R8 Test range", range.name)
        assertEquals(AirspaceTypes.RESTRICTED, range.type)
        assertEquals(4, range.polygon.size)
        assertTrue(range.lower.isGround)
        assertEquals("SION CTR", ctr.name)
        assertEquals(AirspaceTypes.CTR, ctr.type)
        assertEquals(72, ctr.polygon.size)
        // A 5 NM circle: 9.26 km from the centre everywhere.
        for (p in ctr.polygon) assertEquals(9260.0, com.paraglidingatlas.garud.data.Stats.haversine(46.0 + 13.0 / 60, 7.0 + 20.0 / 60, p[0], p[1]), 30.0)
        assertEquals(AirspaceTypes.CTA, tma.type)
        assertEquals(3, tma.icaoClass) // class D
        assertTrue(AirspaceTypes.warned(tma, false))
        // The half circle runs over the north: its northernmost point is 10 NM north of the centre.
        assertEquals(46.5 + 18520.0 / 111_195.0, tma.north, 0.002)
        assertEquals(46.5, tma.south, 0.002)
        // The warner treats an own airspace like any other.
        assertNotNull(AirspaceWarner().onFix(0, 46.05, 7.05, 400.0, 300.0, r.items, AirspaceOptions()).firstOrNull())
    }

    @Test fun openAirArcBetweenTwoPoints() {
        val r = OpenAir.parse("""
            AC P
            AN Quarter
            AL GND
            AH 1000 FT AGL
            V X=46:00:00 N 007:00:00 E
            V D=-
            DP 46:00:00 N 007:00:00 E
            DB 46:00:00 N 007:10:00 E, 46:06:57 N 007:00:00 E
        """.trimIndent())
        val a = r.items.single()
        assertEquals(AirspaceTypes.PROHIBITED, a.type)
        // Anticlockwise from east to north: every arc point lies north-east of the centre.
        assertTrue(a.polygon.all { it[0] >= 46.0 - 1e-6 && it[1] >= 7.0 - 1e-6 })
        assertTrue(a.polygon.size > 15)
    }
}
