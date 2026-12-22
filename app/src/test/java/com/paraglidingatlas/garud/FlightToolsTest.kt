package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightJournal
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.record.VarioTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FlightToolsTest {

    @Test
    fun varioIsSilentInNormalGlide() {
        assertNull(VarioTone.of(0f))
        assertNull(VarioTone.of(-1.2f))
        assertNull(VarioTone.of(-2.4f))
    }

    @Test
    fun strongerClimbBeepsHigherAndFaster() {
        val weak = VarioTone.of(0.5f)!!
        val strong = VarioTone.of(3f)!!
        assertTrue(strong.freqHz > weak.freqHz)
        assertTrue(strong.periodS < weak.periodS)
        assertEquals(0.5f, strong.duty, 0f)
    }

    @Test
    fun strongSinkIsALowContinuousTone() {
        val t = VarioTone.of(-3.5f)!!
        assertEquals(1f, t.duty, 0f)
        assertTrue(t.freqHz < 300f)
    }

    @Test
    fun glideRatioFromSpeedAndSink() {
        val r = Glide.ratio(List(30) { 10f }, List(30) { -1.25f })
        assertNotNull(r)
        assertEquals(8f, r!!, 0.01f)
        assertNull(Glide.ratio(List(30) { 10f }, List(30) { 0.5f })) // climbing
        assertNull(Glide.ratio(listOf(10f), listOf(-1f)))            // too little data
    }

    @Test
    fun reachBackToTakeoff() {
        assertEquals(5f, Glide.needed(5000.0, 1000.0)!!, 0.001f)
        assertNull(Glide.needed(5000.0, -50.0))
        assertEquals(Glide.Reach.EASY, Glide.reach(8f, 5f))
        assertEquals(Glide.Reach.TIGHT, Glide.reach(5.5f, 5f))
        assertEquals(Glide.Reach.NO, Glide.reach(4f, 5f))
        assertEquals(Glide.Reach.NO, Glide.reach(8f, null))
        assertEquals(Glide.Reach.UNKNOWN, Glide.reach(null, 5f))
        assertEquals(Glide.Reach.NO, Glide.reach(null, 19f))  // no paraglider glides 19:1
    }

    @Test
    fun journalLinesRoundTripAndSurviveACutOffEnd() {
        val a = Sample(1_000, 0.512345, 35.612345, 2345.6, 2340.1, 9.5f, -1.2f, 112)
        val b = Sample(2_000, 0.512400, 35.612400, 2344.0, null, 9.7f, -1.1f, null)
        val text = FlightJournal.line(a) + FlightJournal.line(b) + "3000,0.5124,35.61"  // last line cut short
        val back = FlightJournal.parse(text)
        assertEquals(2, back.size)
        assertEquals(a.t, back[0].t)
        assertEquals(112, back[0].hr)
        assertEquals(2340.1, back[0].baroAlt!!, 0.05)
        assertNull(back[1].baroAlt)
        assertNull(back[1].hr)
    }
}
