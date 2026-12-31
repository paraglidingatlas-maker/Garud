package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.data.SelfRating
import com.paraglidingatlas.garud.data.TourBest
import com.paraglidingatlas.garud.data.TourFlightLine
import com.paraglidingatlas.garud.data.TourReports
import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wave 8, 8.2: the end-of-tour report. */
class TourReportTest {
    private val day = 86_400_000L
    private val kerio = TourTag("ABC234", "Kerio January", TourRole.PILOT, sample = false)
    private fun line(n: Int, startMs: Long, min: Int, km: Float, alt: Int = 2000, measured: Int? = null, conf: Int? = null) =
        TourFlightLine("f$n", startMs, min * 60L, km, alt, 2f + n, measured = measured,
            rated = conf?.let { SelfRating(stress = 3, confidence = it, fatigue = 2) })
    private fun summary(id: String, startMs: Long) = FlightSummary(id, startMs, 600, 2000, 2f, 3f, null, null, null)

    @Test fun totalsDaysAndOrder() {
        val r = TourReports.build(kerio, listOf(line(2, day + 1000, 30, 6f, 2600), line(1, 5000, 20, 3f, 2400), line(3, day + 9000, 45, 12f, 3100)))
        assertEquals(listOf("f1", "f2", "f3"), r.flights.map { it.id })
        assertEquals(95 * 60L, r.airtimeS)
        assertEquals(21.0, r.distanceKm, 0.001)
        assertEquals(2, r.days)
        assertEquals(3100, r.maxAltM)
        assertEquals(5f, r.bestClimb)
        assertEquals("1 h 35 min", TourReports.airtime(r.airtimeS))
        assertEquals("42 min", TourReports.airtime(42 * 60L))
    }

    @Test fun aLocalDayIsCountedInThePilotsTimeZone() {
        // 23:30 and 00:30 UTC are one day three hours east of Greenwich.
        val lines = listOf(line(1, day - 1_800_000, 20, 3f), line(2, day + 1_800_000, 20, 3f))
        assertEquals(2, TourReports.build(kerio, lines).days)
        assertEquals(1, TourReports.build(kerio, lines, zoneOffsetMs = 3 * 3_600_000L).days)
    }

    @Test fun stressProgressComparesTheFirstHalfWithTheSecond() {
        fun p(vararg m: Int?) = TourReports.stressProgress(m.mapIndexed { i, v -> line(i, i * day, 20, 3f, measured = v) })
        assertNull(p(3))
        assertNull(p(null, null, 4))
        assertEquals(-1, p(4, 4, 2, 2)!!.trend)
        assertEquals(1, p(2, 3, 4)!!.trend) // the middle flight belongs to neither half
        assertEquals(0, p(3, null, 3)!!.trend)
        assertEquals(2, p(3, null, 3)!!.flights)
        assertTrue(TourReports.stressLine(p(4, 2)!!).contains("calmer"))
    }

    @Test fun theBestFlightIsTheFurthestThenTheLongestThenTheHighest() {
        val far = TourReports.best(listOf(line(1, 0, 90, 8f), line(2, day, 40, 14f)))!!
        assertEquals("f2" to TourBest.Kind.FURTHEST, far.line.id to far.kind)
        val long = TourReports.best(listOf(line(1, 0, 25, 4f), line(2, day, 15, 6f)))!!
        assertEquals("f1" to TourBest.Kind.LONGEST, long.line.id to long.kind)
        val high = TourReports.best(listOf(line(1, 0, 10, 2f, alt = 2100), line(2, day, 12, 1f, alt = 2500)))!!
        assertEquals("f2" to TourBest.Kind.HIGHEST, high.line.id to high.kind)
        assertNull(TourReports.best(emptyList()))
    }

    @Test fun confidenceNeedsTwoRatedFlights() {
        assertNull(TourReports.confidence(listOf(line(1, 0, 20, 3f, conf = 2), line(2, day, 20, 3f))))
        assertEquals(2 to 4, TourReports.confidence(listOf(line(1, 0, 20, 3f, conf = 2), line(2, day, 20, 3f), line(3, 2 * day, 20, 3f, conf = 4))))
    }

    @Test fun toursAreListedNewestFirstWithTheirFlights() {
        val other = TourTag("XYZ789", "Bir", TourRole.PILOT, sample = false)
        val flights = listOf(summary("a", 1000), summary("b", 2000), summary("c", 9000), summary("d", 500))
        val tours = TourReports.tours(flights, mapOf("a" to kerio, "b" to kerio, "c" to other))
        assertEquals(listOf(other to 1, kerio to 2), tours)
        assertTrue(TourReports.tours(flights, emptyMap()).isEmpty())
    }

    @Test fun theTestimonialSaysWhetherItMayBePublished() {
        assertNull(TourReports.testimonial("   ", "Maya", "Kerio", true))
        val yes = TourReports.testimonial(" Best week of my year. ", "Maya", "Kerio January", true)!!
        assertTrue(yes.contains("\"Kerio January\"") && yes.contains("Best week of my year.") && yes.contains("— Maya"))
        assertTrue(yes.contains("may publish"))
        val no = TourReports.testimonial("Good.", "", "", false)!!
        assertTrue(no.contains("A pilot") && no.contains("do not publish") && !no.contains("\"\""))
        assertTrue(TourReports.askGroup("Kerio January").contains("My tour report"))
    }

    @Test fun theSampleTourShowsEveryPartOfTheReport() {
        val r = TourReports.sample(1_800_000_000_000L)
        assertTrue(r.tag.sample)
        assertEquals(6, r.flights.size)
        assertEquals(5, r.days)
        assertEquals(-1, r.stress!!.trend)
        assertEquals(2 to 4, r.confidence)
        assertEquals(TourBest.Kind.FURTHEST, r.best!!.kind)
    }
}
