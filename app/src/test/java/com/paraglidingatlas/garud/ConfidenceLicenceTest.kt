package com.paraglidingatlas.garud

// Wave 7, 7.3 and 7.4: confidence trend, return after a scare, licence logbook and its PDF pages.

import com.paraglidingatlas.garud.data.ConfidenceTrend
import com.paraglidingatlas.garud.data.FeelDirection
import com.paraglidingatlas.garud.data.FeelMetric
import com.paraglidingatlas.garud.data.Federation
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightFeel
import com.paraglidingatlas.garud.data.Licence
import com.paraglidingatlas.garud.data.LicenceFlight
import com.paraglidingatlas.garud.data.LicenceManoeuvre
import com.paraglidingatlas.garud.data.LicencePages
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.ScarePlan
import com.paraglidingatlas.garud.data.ScarePlans
import com.paraglidingatlas.garud.data.SelfRating
import com.paraglidingatlas.garud.data.StressMoment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ConfidenceLicenceTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 86_400_000L
    // 1 Oct 2026 00:00 UTC
    private val oct1 = 1790812800000L

    private fun feel(i: Int, conf: Int? = null, launch: Double? = null, rough: Double? = null, id: String = "f$i") =
        FlightFeel(id, oct1 + i * 7 * day, conf?.let { SelfRating(3, it, 2) }, launch, rough)

    // ---------- trends ----------

    @Test fun noTrendFromFewerThanFiveFlights() {
        val feels = (0 until 4).map { feel(it, conf = 2 + it) }
        assertNull(ConfidenceTrend.trend(feels, FeelMetric.CONFIDENCE, utc))
        assertEquals("Confidence: 4 of 5 rated flights so far", ConfidenceTrend.notYet(feels, FeelMetric.CONFIDENCE))
    }

    @Test fun confidenceUpOverTheLastTenFlights() {
        val feels = (0 until 12).map { feel(it, conf = (1 + it / 3).coerceAtMost(5)) }
        val t = ConfidenceTrend.trend(feels, FeelMetric.CONFIDENCE, utc)!!
        assertEquals(FeelDirection.UP, t.direction)
        assertEquals(10, t.flights)
        assertEquals("Confidence up over the last 10 flights", t.text)
        assertEquals("medium", t.confidence)
    }

    @Test fun steadyRatings() {
        val feels = (0 until 6).map { feel(it, conf = if (it % 2 == 0) 3 else 4) }
        val t = ConfidenceTrend.trend(feels, FeelMetric.CONFIDENCE, utc)!!
        assertEquals(FeelDirection.STEADY, t.direction)
        assertEquals("Confidence steady over the last 6 flights", t.text)
        assertEquals("low", t.confidence)
        assertEquals("Low confidence · 6 flights", t.confidenceText)
    }

    @Test fun launchPulseDownSinceOctober() {
        // 140 bpm falling 2 bpm a flight over 7 flights: 12 bpm down.
        val feels = (0 until 7).map { feel(it, launch = 140.0 - 2 * it) }
        val t = ConfidenceTrend.trend(feels, FeelMetric.LAUNCH_PULSE, utc)!!
        assertEquals(FeelDirection.DOWN, t.direction)
        assertEquals("Pulse at launch down 12 bpm since October", t.text)
    }

    @Test fun pulseTrendNamesTheYearWhenItStartedLastYear() {
        // From 27 Aug 2025, a flight every 30 days, 1 bpm more each time.
        val feels = (0 until 6).map { FlightFeel("f$it", oct1 - 400 * day + it * 30 * day, null, null, 150.0 + it) }
        val t = ConfidenceTrend.trend(feels, FeelMetric.ROUGH_PULSE, utc)!!
        assertEquals("Pulse in rough air up 5 bpm since August 2025", t.text)
    }

    @Test fun sampleFlightsDoNotCount() {
        val feels = (0 until 6).map { feel(it, conf = 3, id = "demo-$it") }
        assertNull(ConfidenceTrend.trend(feels, FeelMetric.CONFIDENCE, utc))
        assertEquals(0, ConfidenceTrend.count(feels, FeelMetric.CONFIDENCE))
        // The demo-mode sample series has its own trend.
        assertNotNull(ConfidenceTrend.sampleTrend(ConfidenceTrend.sampleFeels(oct1), FeelMetric.CONFIDENCE, utc))
    }

    @Test fun slopeOfAStraightLine() {
        assertEquals(2.0, ConfidenceTrend.slope(listOf(1.0, 3.0, 5.0, 7.0)), 1e-9)
        assertEquals(0.0, ConfidenceTrend.slope(listOf(4.0)), 1e-9)
    }

    // ---------- launch and rough-air pulse ----------

    private fun s(t: Long, hr: Int?) = Sample(t, 0.0, 0.0, 1000.0, null, 0f, 0f, hr)

    @Test fun launchPulseWindowIsSixtySecondsEitherSide() {
        val t0 = 1_000_000L
        // 100 bpm inside the window, 200 bpm outside it.
        val samples = (-120..120).map { k -> s(t0 + k * 1000L, if (kotlin.math.abs(k) <= 60) 100 else 200) }
        assertEquals(100.0, ConfidenceTrend.launchPulse(samples, t0)!!, 1e-9)
        assertEquals(t0, ConfidenceTrend.takeOffT(samples, listOf(FlightEvent.TakeOff(t0))))
        assertEquals(samples.first().t, ConfidenceTrend.takeOffT(samples, emptyList()))
    }

    @Test fun noLaunchPulseWithTooFewReadings() {
        val t0 = 1_000_000L
        val samples = (-60..60).map { k -> s(t0 + k * 1000L, if (k % 10 == 0) 120 else null) }
        assertNull(ConfidenceTrend.launchPulse(samples, t0))
    }

    @Test fun launchAboveResting() {
        assertEquals(30, ConfidenceTrend.aboveResting(90.4, 60))
        assertNull(ConfidenceTrend.aboveResting(90.0, null))
    }

    @Test fun roughAirLeavesOutGroundMoments() {
        fun m(hr: Int, phase: String) = StressMoment(0, 0, 0, 0.8, hr, 1000.0, phase)
        assertEquals(150.0, ConfidenceTrend.roughAirPulse(listOf(m(140, "gliding"), m(160, "climbing"), m(190, "take-off"), m(120, "landed")))!!, 1e-9)
        assertNull(ConfidenceTrend.roughAirPulse(listOf(m(150, "on the ground"))))
    }

    // ---------- return after a scare ----------

    @Test fun planProgressAndNextStep() {
        var p = ScarePlan("f5", oct1, oct1 + day)
        assertEquals(0, ScarePlans.progress(p))
        assertEquals("talk", ScarePlans.next(p)!!.id)
        p = ScarePlans.tick(p, "talk", oct1 + 2 * day)
        p = ScarePlans.tick(p, "ground", oct1 + 3 * day)
        p = ScarePlans.tick(p, "nonsense", oct1)
        assertEquals("2 of 5 steps done", ScarePlans.progressText(p))
        assertEquals("calm", ScarePlans.next(p)!!.id)
        p = ScarePlans.tick(p, "ground", null)
        assertEquals(1, ScarePlans.progress(p))
        for (st in ScarePlans.STEPS) p = ScarePlans.tick(p, st.id, oct1)
        assertTrue(ScarePlans.finished(p))
        assertNull(ScarePlans.next(p))
    }

    @Test fun markUnmarkAndCurrent() {
        var plans = ScarePlans.mark(emptyList(), "a", oct1, 10)
        plans = ScarePlans.mark(plans, "b", oct1 + day, 20)
        plans = ScarePlans.mark(plans, "a", oct1, 30)
        assertEquals(2, plans.size)
        assertEquals("b", ScarePlans.current(plans)!!.flightId)
        assertEquals("a", ScarePlans.current(ScarePlans.unmark(plans, "b"))!!.flightId)
    }

    @Test fun planJsonRoundTrip() {
        val p = ScarePlan("f1", oct1, oct1 + 5, mapOf("talk" to oct1 + day))
        assertEquals(listOf(p), ScarePlans.fromJson(ScarePlans.toJson(listOf(p))))
        assertEquals(emptyList<ScarePlan>(), ScarePlans.fromJson("not json"))
        // A step from a later version is dropped.
        val later = """{"plans":[{"flight":"x","flightMs":1,"marked":2,"done":{"talk":3,"future":4}}]}"""
        assertEquals(mapOf("talk" to 3L), ScarePlans.fromJson(later).single().done)
    }

    @Test fun ratingsBeforeAndAfterTheScare() {
        val feels = listOf(
            feel(0, conf = 4), feel(1, conf = 4), feel(2, conf = 3), // before
            feel(3, conf = 1), // the scare flight
            feel(4, conf = 2), feel(5, conf = 3), FlightFeel("demo-x", oct1 + 50 * day, SelfRating(1, 5, 1))
        )
        val p = ScarePlan("f3", feels[3].startMs, 0)
        val b = ScarePlans.beforeAfter(p, feels)
        assertEquals(11.0 / 3, b.before!!, 1e-9)
        assertEquals(3, b.beforeN)
        assertEquals(2.5, b.after!!, 1e-9)
        assertEquals(2, b.afterN)
        assertEquals(false, b.backNearUsual)
        assertEquals("Your usual confidence 3.7 of 5 (3 flights). Since the scare 2.5 (2 flights).", ScarePlans.compareText(b, false))
        val after = ScarePlans.beforeAfter(p, feels + feel(6, conf = 4) + feel(7, conf = 4))
        assertEquals(true, after.backNearUsual)
    }

    // ---------- licence logbook ----------

    private fun entry(id: String, startMs: Long, site: String, airtimeS: Long, alt: Int, sample: Boolean = false) =
        LogbookEntry(id, startMs, airtimeS, 10f, alt, null, site, "Wing", "", sample, false)

    @Test fun totalsLeaveOutSamples() {
        val entries = listOf(
            entry("a", oct1, "Bir", 3600, 2500),
            entry("b", oct1 + day, "bir", 7200, 3100),
            entry("c", oct1 + 2 * day, "", 600, 1200),
            entry("demo-1", oct1 + 3 * day, "Bir", 99999, 9000, sample = true)
        )
        val flights = Licence.flights(entries, mapOf("b" to 42.5))
        assertEquals(listOf("a", "b", "c"), flights.map { it.id })
        val t = Licence.totals(flights)
        assertEquals(3, t.flights)
        assertEquals(11400L, t.airtimeS)
        assertEquals(listOf("Bir" to 2, Licence.UNKNOWN_SITE to 1), t.sites)
        assertEquals("b", t.longest!!.id)
        assertEquals("b", t.highest!!.id)
        assertEquals(42.5, t.xcTotalKm, 1e-9)
        assertEquals("b", t.xcBest!!.id)
        assertEquals(oct1, t.firstMs)
        assertEquals(oct1 + 2 * day, t.lastMs)
    }

    @Test fun emptyTotals() {
        val t = Licence.totals(emptyList())
        assertEquals(0, t.flights)
        assertNull(t.longest)
        assertNull(t.firstMs)
    }

    @Test fun federationSkillLists() {
        for (f in Federation.entries) {
            val s = Licence.skills(f)
            assertEquals(12, s.size)
            assertEquals(s.size, s.map { it.id }.toSet().size)
            assertEquals("forward_launch", s.first().id)
            assertEquals("siv", s.last().id)
        }
        assertEquals("B-line stall or spiral dive", Licence.skills(Federation.BHPA).single { it.id == "descent" }.label)
        assertEquals("Spiral dive", Licence.skills(Federation.DHV).single { it.id == "descent" }.label)
        assertNull(Licence.federation("NOPE"))
        assertEquals(Federation.FFVL, Licence.federation("FFVL"))
    }

    @Test fun skillDatesRoundTrip() {
        val london = TimeZone.getTimeZone("Europe/London")
        val d = mapOf("big_ears" to Licence.dayStart(20400, london), "forward_launch" to Licence.dayStart(20000, london))
        val text = Licence.encodeDates(d, london)
        assertEquals("big_ears=20400;forward_launch=20000", text)
        assertEquals(d, Licence.decodeDates(text, london))
        assertEquals(mapOf("ok" to Licence.dayStart(5, utc)), Licence.decodeDates("ok=5;bad;=3;x=y;a b=4", utc))
        assertEquals(emptyMap<String, Long>(), Licence.decodeDates("", utc))
    }

    @Test fun licencePrefsRoundTrip() {
        val p = Prefs(licenceFederation = "BHPA", licenceLevel = "Club Pilot", licenceNumber = "12345",
            licenceSchool = "Peak School", licenceSkills = "siv=20400")
        assertEquals(p, Prefs.fromMap(p.toMap()))
        // An unknown federation from a later version falls back to none.
        assertEquals("", Prefs.fromMap(p.toMap() + ("set.licFed" to "MARS")).licenceFederation)
    }

    @Test fun manoeuvresCountAndSuggestSkills() {
        val flights = listOf(LicenceFlight("a", oct1, "", "", 60, 1.0, null, 0, ""))
        val ms = listOf(
            LicenceManoeuvre("Big ears", "a", oct1 + 50), LicenceManoeuvre("Big ears", "a", oct1 + 10),
            LicenceManoeuvre("Spiral dive", "a", oct1 + 20), LicenceManoeuvre("Wingover", "a", oct1 + 30, sivCourse = true),
            LicenceManoeuvre("Big ears", "gone", oct1)
        )
        val counts = Licence.manoeuvreCounts(ms, flights)
        assertEquals(Triple("Big ears", 2, oct1 + 10), counts.first())
        assertEquals(3, counts.size)
        val sug = Licence.suggestedDates(ms, flights)
        assertEquals(oct1 + 10, sug["big_ears"])
        assertEquals(oct1 + 20, sug["descent"])
        assertEquals(oct1 + 30, sug["siv"])
        assertFalse("gone" in sug.keys)
    }

    // ---------- PDF page layout ----------

    @Test fun rowsPerPage() {
        // A4: 842 - 2 * 48 - 56 - 22 - 36 = 632 points for rows.
        assertEquals(35, LicencePages.rowsPerPage(LicencePages.FLIGHT_ROW))
        assertEquals(13, LicencePages.rowsPerPage(LicencePages.SKILL_ROW))
        assertEquals(1, LicencePages.rowsPerPage(5000f))
    }

    @Test fun pagesAndSlices() {
        assertEquals(1, LicencePages.pages(0, 35))
        assertEquals(1, LicencePages.pages(35, 35))
        assertEquals(2, LicencePages.pages(36, 35))
        assertEquals(35 until 36, LicencePages.slice(36, 35, 1))
        assertEquals(0 until 0, LicencePages.slice(0, 35, 0))
        val plan = LicencePages.plan(flights = 80, skills = 12)
        assertEquals(3, plan.flightPages)
        assertEquals(1, plan.skillPages)
        assertEquals(5, plan.total)
        assertEquals(2, plan.flightPageNo(0))
        assertEquals(5, plan.skillPageNo(0))
        assertEquals("Page 2 of 5", LicencePages.pageText(2, plan.total))
    }
}
