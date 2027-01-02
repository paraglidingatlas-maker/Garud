package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.ClaudeLink
import com.paraglidingatlas.garud.data.ClaudeState
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightNotes
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.SelfRating
import com.paraglidingatlas.garud.data.WindPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** Step 28: the Claude connector, the phone's part. What a flight's summary holds, and which summaries are due. */
class Step28Test {
    private val t0 = 1_782_900_000_000L // 1 July 2026, 10:00 UTC
    private val utc = TimeZone.getTimeZone("UTC")

    private fun flight(note: String = "A calm day, cloud base near 3000.") = Flight(
        FlightSummary("20260701-100000", t0, 7200, 3100, 4.2f, 45.2f, 121, 158, 38),
        (0..7200 step 60).map { Sample(t0 + it * 1000L, 46.40812 + it * 1e-5, 8.13377, 2200.0 + it * 0.1, null, 10f, 0.5f, 120) },
        emptyList(),
        events = listOf(FlightEvent.TakeOff(t0), FlightEvent.ThermalLeft(t0 + 900_000, 620.0, 300, 2.1),
            FlightEvent.ThermalLeft(t0 + 2_400_000, 340.0, 200, 1.7), FlightEvent.Marker(t0 + 100_000, "low save")),
        wind = listOf(WindPoint(t0 + 600_000, 3.0, 240.0), WindPoint(t0 + 1_200_000, 5.0, 255.0)),
        notes = FlightNotes(rating = SelfRating(2, 4, 1), site = "Fiesch", wingName = "Ozone Rush 6", text = note, tandem = false)
    )

    @Test fun summaryHoldsTheFlightAndNotTheTrack() {
        val o = ClaudeLink.summary(flight(), null, null, utc, body = false)
        assertEquals("2026-07-01T10:00", o.getString("date"))
        assertEquals("Fiesch", o.getString("site")); assertEquals("Ozone Rush 6", o.getString("wing"))
        assertEquals(3100, o.getInt("max_alt_m"))
        val th = o.getJSONObject("thermals")
        assertEquals(2, th.getInt("count")); assertEquals(960, th.getInt("total_gain_m")); assertEquals(620, th.getInt("best_gain_m"))
        assertEquals(4.0, o.getJSONObject("wind").getDouble("avg_ms"), 1e-9)
        assertEquals("low save", o.getJSONArray("markers").getJSONObject(0).getString("text"))
        assertTrue(o.getString("pilot_note").startsWith("A calm day"))
        // The take-off is rounded to about a kilometre, and no position but that one is in it.
        assertEquals(46.41, o.getJSONArray("takeoff").getDouble(0), 1e-9)
        assertFalse(o.toString().contains("46.408"))
        assertFalse(o.has("body")); assertFalse(o.has("tandem")); assertFalse(o.has("imported"))
        assertFalse(o.toString().contains("\"hr\""))
    }

    @Test fun bodyDataOnlyWhenAsked() {
        val b = ClaudeLink.summary(flight(), null, null, utc, body = true).getJSONObject("body")
        assertEquals(121, b.getInt("avg_hr")); assertEquals(158, b.getInt("max_hr")); assertEquals(38, b.getInt("rmssd_ms"))
        assertEquals(2, b.getJSONObject("self_rating").getInt("stress"))
    }

    @Test fun summaryStaysSmall() {
        val o = ClaudeLink.summary(flight("x".repeat(5000)), null, null, utc, body = true)
        assertTrue(o.toString().toByteArray().size <= ClaudeLink.MAX_BYTES)
        assertEquals(ClaudeLink.MAX_NOTE, o.getString("pilot_note").length)
    }

    @Test fun whichSummariesAreDue() {
        val local = mapOf("a" to "11111111", "b" to "22222222", "c" to "33333333", "onlyHere" to "44444444")
        val server = mapOf("a" to "11111111", "b" to "0000aaaa", "c" to null, "onlyThere" to null)
        assertEquals(setOf("b", "c"), ClaudeLink.due(local, server).toSet())
    }

    @Test fun stateFromTheServer() {
        val s = ClaudeLink.stateFrom("""{"flights":true,"body":false,"listed":3,"have":1,"stamps":[["f1","abcdef12"],["f3",null]]}""")
        assertEquals(ClaudeState(true, false, 3, 1, mapOf("f1" to "abcdef12", "f3" to null)), s)
        assertNull(ClaudeLink.stateFrom("""{"flights":false,"body":false,"listed":0,"have":0,"stamps":null}""").stamps)
        assertEquals(ClaudeState(), ClaudeLink.stateFrom("not json"))
        assertEquals("https://x.supabase.co/functions/v1/claude", ClaudeLink.address("https://x.supabase.co/"))
    }

    @Test fun profileHasNoName() {
        val p = ClaudeLink.profile(Prefs(pilotLevel = "xc"))
        assertEquals("xc", p.getString("level")); assertTrue(p.has("wing_class"))
        assertEquals(setOf("level", "wing_class", "language"), p.keys().asSequence().toSet())
    }
}
