package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.data.LiveIdentity
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Stress
import com.paraglidingatlas.garud.data.WebLink
import com.paraglidingatlas.garud.data.WebShare
import com.paraglidingatlas.garud.data.WebShareStore
import com.paraglidingatlas.garud.ui.Screen
import com.paraglidingatlas.garud.ui.webShareError
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wave 8, 8.1: the flight page on the web. */
class WebShareTest {

    private val t0 = 1_700_000_000_000L

    private fun flight(n: Int, hr: (Int) -> Int? = { null }): Flight {
        val s = (0 until n).map { i ->
            Sample(t0 + i * 1000L, 0.67 + i * 1.23456e-5, 35.5 + i * 2.34567e-5, 2300.4 + i, null, 10f, if (i % 2 == 0) 1.26f else -0.74f, hr(i))
        }
        return Flight(FlightSummary("20261224-101500", t0, (n - 1).toLong(), 4321, 3.44f, 23.46f, null, null, null), s, emptyList())
    }

    private fun stress(f: Flight) = Stress.analyse(f, 60, 180, null, 2026)

    // ---------- which points are kept ----------

    @Test fun shortTrackKeepsEveryPoint() {
        assertEquals((0 until 50).toList(), WebShare.indices(50))
        assertEquals(emptyList<Int>(), WebShare.indices(0))
    }

    @Test fun longTrackIsThinnedEvenlyWithBothEnds() {
        val k = WebShare.indices(10_000)
        assertEquals(WebShare.MAX_POINTS, k.size)
        assertEquals(0, k.first())
        assertEquals(9_999, k.last())
        assertEquals(k.sorted().distinct(), k)
        assertTrue(k.zipWithNext { a, b -> b - a }.max() <= 10)
    }

    @Test fun momentsAreAlwaysKeptAndNeverPushThePageOverItsLimit() {
        val must = listOf(7, 4_001, 9_998, 20_000, -3)
        val k = WebShare.indices(10_000, must = must)
        assertTrue(k.containsAll(listOf(7, 4_001, 9_998)))
        assertFalse(20_000 in k)
        assertTrue(k.size <= WebShare.MAX_POINTS)
        assertTrue(k.size <= 1500) // the service's own limit
    }

    // ---------- the page's content ----------

    @Test fun payloadWithoutPulseHasNoBodyData() {
        val f = flight(300)
        val o = WebShare.payload(f, null, "  Aninder  ", "Kerio View", "24 December 2026", withPulse = true, sample = false, colourSafe = false)
        assertEquals(1, o.getInt("ver"))
        assertEquals("Aninder", o.getString("name"))
        assertEquals("Kerio View", o.getString("site"))
        assertEquals("24 December 2026", o.getString("date"))
        assertEquals(299L, o.getLong("dur"))
        assertEquals(23.5, o.getDouble("dist"), 1e-9)
        assertEquals(4321, o.getInt("maxAlt"))
        assertEquals(3.4, o.getDouble("maxClimb"), 1e-9)
        for (k in listOf("t", "lat", "lon", "alt", "v")) assertEquals(300, o.getJSONArray(k).length())
        assertFalse(o.has("s")); assertFalse(o.has("moments")); assertFalse(o.has("conf"))
        assertFalse(o.has("sample")); assertFalse(o.has("cs"))
        assertEquals(0, o.getJSONArray("t").getInt(0))
        assertEquals(299, o.getJSONArray("t").getInt(299))
        assertEquals(0.67001, o.getJSONArray("lat").getDouble(1), 1e-9) // five decimals
        assertEquals(2300, o.getJSONArray("alt").getInt(0))
        assertEquals(13, o.getJSONArray("v").getInt(0)) // 1.26 m/s in tenths
        assertEquals(-7, o.getJSONArray("v").getInt(1))
    }

    @Test fun payloadWithPulseCarriesLevelsAndMomentsThatPointIntoTheArrays() {
        val f = flight(4000) { i -> if (i in 1000..1029) null else 80 + (if (i in 2000..2100) 70 else 0) + i % 7 }
        val st = stress(f)!!
        val o = WebShare.payload(f, st, "", "Kerio View", "d", withPulse = true, sample = true, colourSafe = true)
        val n = o.getJSONArray("lat").length()
        assertTrue(n <= WebShare.MAX_POINTS)
        val s = o.getJSONArray("s")
        assertEquals(n, s.length())
        for (i in 0 until n) assertTrue(s.getInt(i) in 0..100) // gaps are filled from the value before
        assertEquals("", o.getString("name"))
        assertTrue(o.getBoolean("sample")); assertTrue(o.getBoolean("cs"))
        assertEquals(st.confidence.label, o.getString("conf"))
        val m = o.getJSONArray("moments")
        assertEquals(st.moments.size, m.length())
        assertTrue(m.length() > 0)
        for (k in 0 until m.length()) {
            val mo = m.getJSONObject(k)
            val i = mo.getInt("i")
            assertTrue(i in 0 until n)
            // The array point is the moment itself: same second of the flight.
            assertEquals(st.moments[k].elapsedS.toInt(), o.getJSONArray("t").getInt(i))
            assertEquals(st.moments[k].hr, mo.getInt("bpm"))
        }
    }

    @Test fun pulseSwitchedOffLeavesEverythingFromThePulseOut() {
        val f = flight(600) { 90 + it % 30 }
        val o = WebShare.payload(f, stress(f), "A", "S", "d", withPulse = false, sample = false, colourSafe = false)
        assertFalse(o.has("s")); assertFalse(o.has("moments")); assertFalse(o.has("conf"))
        assertFalse(o.toString().contains("bpm"))
    }

    @Test fun payloadStaysWellUnderTheServiceLimit() {
        val f = flight(20_000) { 90 + it % 60 }
        val o = WebShare.payload(f, stress(f), "A".repeat(80), "S".repeat(80), "24 December 2026", true, false, false)
        assertTrue(o.toString().length < 100_000) // the service refuses 200 000
        assertEquals(40, o.getString("name").length)
        assertEquals(40, o.getString("site").length)
    }

    // ---------- the link kept on the phone ----------

    @Test fun linkRoundTripAndBadTextRefused() {
        val l = WebLink(LiveIdentity.newId(), LiveIdentity.newToken(), name = true, pulse = false, atMs = 123L)
        assertEquals(l, WebShareStore.decode(WebShareStore.encode(l)))
        assertEquals(WebShare.PAGE_URL + l.id, l.url)
        assertEquals(123L + 365L * 24 * 3600 * 1000, l.untilMs)
        assertNull(WebShareStore.decode(null))
        assertNull(WebShareStore.decode("{"))
        assertNull(WebShareStore.decode(JSONObject().put("id", "short").put("token", l.token).toString()))
    }

    @Test fun screenKeyRoundTrip() {
        assertEquals(Screen.WebShare("demo-1"), Screen.parse(Screen.WebShare("demo-1").key))
        assertNull(Screen.parse("webshare/"))
        assertNotNull(Screen.parse("webshare/20261224-101500"))
    }

    @Test fun refusalsInPlainWords() {
        assertTrue(webShareError(LiveResult.Failed(LiveResult.OFFLINE, offline = true)).startsWith("No signal"))
        assertTrue(webShareError(LiveResult.Failed(LiveResult.BUSY, offline = true)).contains("busy"))
        assertTrue(webShareError(LiveResult.Failed("bad_input")).contains("bad_input"))
    }
}
