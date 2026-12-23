package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Findings
import com.paraglidingatlas.garud.data.Flight
import com.paraglidingatlas.garud.data.Moments
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MomentsTest {

    private fun line(n: Int, gapMs: Long = 1000) = (0 until n).map { i ->
        Sample(10_000 + i * gapMs, 0.0, 0.0, 1000.0 + i, null, 10f, if (i % 2 == 0) 1f else 3f, null)
    }

    @Test
    fun findsTheNearestSample() {
        val s = line(600)
        assertEquals(0, Moments.indexAt(s, 0))
        assertEquals(125, Moments.indexAt(s, 125))
        assertEquals(599, Moments.indexAt(s, 10_000))
        // With a gap in the fixes, the closer side wins.
        val gappy = line(10, 1000) + line(10, 1000).map { it.copy(t = it.t + 60_000) }
        assertEquals(9, Moments.indexAt(gappy, 20))
        assertEquals(10, Moments.indexAt(gappy, 58))
        assertEquals(-1, Moments.indexAt(emptyList(), 3))
    }

    @Test
    fun fourMinuteWindowIsCutAtTheEnds() {
        val s = line(1000)
        assertEquals(380..620, Moments.window(s, 500))
        assertEquals(0..150, Moments.window(s, 30))
        assertEquals(870..999, Moments.window(s, 990))
        assertEquals(0.5f, Moments.fraction(s, Moments.window(s, 500), 500), 1e-6f)
        assertTrue(Moments.window(s, 5000).isEmpty())
    }

    @Test
    fun numbersAtTheMoment() {
        val s = line(100)
        val at = Moments.at(s, 50)
        assertEquals(50, at.elapsedS)
        assertEquals(1050.0, at.altM, 0.0)
        assertEquals(2f, at.climb, 0.11f) // averaged over 10 s either side
        assertNull(at.hr)
    }

    @Test
    fun everyFindingOfASampleFlightHasAMoment() {
        val (samples, rr) = DemoFlights.build(seed = 23, startMs = 1_766_400_000_000, plannedS = 3300)
        val f = Flight(Stats.summarise("demo-x", samples, rr), samples, rr)
        val findings = Findings.of(f)
        assertEquals(3, findings.size)
        for (fd in findings) {
            val i = Moments.indexAt(samples, fd.atS)
            assertEquals(fd.atS, (samples[i].t - samples.first().t) / 1000)
        }
    }
}
