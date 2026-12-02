package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Igc
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.record.HeartRateParser
import com.paraglidingatlas.garud.record.VarioFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {

    @Test
    fun igcCoordinates() {
        // 59 deg 54.780 min N, 10 deg 45.000 min E (Oslo)
        assertEquals("5954780N", Igc.coord(59.913, 2, 'N'))
        assertEquals("01045000E", Igc.coord(10.75, 3, 'E'))
        // Rounding must carry into the degrees, never print 60 minutes.
        assertEquals("6000000N", Igc.coord(59.9999999, 2, 'N'))
        assertEquals("00130000W", Igc.coord(-1.5, 3, 'W'))
    }

    @Test
    fun igcAltitude() {
        assertEquals("02140", Igc.alt(2140))
        assertEquals("-0012", Igc.alt(-12))
    }

    @Test
    fun igcBRecordShape() {
        // 2026-12-02 12:34:56 UTC
        val s = Sample(1796214896000L, 59.913, 10.75, 2140.4, 2101.6, 9f, 1.2f, 110)
        val b = Igc.bRecord(s)
        assertEquals(35, b.length)
        assertEquals("B1234565954780N01045000EA0210202140", b)
    }

    @Test
    fun igcFileHasHeaderAndRecords() {
        val s = Sample(1796214896000L, 59.913, 10.75, 2140.0, null, 9f, 1.2f, null)
        val text = Igc.write(listOf(s, s.copy(t = s.t + 1000)))
        assertTrue(text.startsWith("AXGDGARUD\r\n"))
        assertTrue(text.contains("HFDTE021226\r\n"))
        assertEquals(2, text.lines().count { it.startsWith("B") })
    }

    @Test
    fun heartRateEightBit() {
        val r = HeartRateParser.parse(byteArrayOf(0x00, 72))
        assertEquals(72, r!!.bpm)
        assertTrue(r.rrMs.isEmpty())
    }

    @Test
    fun heartRateWithRrIntervals() {
        // flags 0x10: 8-bit rate, RR present. 1024/1024 s = 1000 ms, 512/1024 s = 500 ms.
        val r = HeartRateParser.parse(byteArrayOf(0x10, 60, 0x00, 0x04, 0x00, 0x02))
        assertEquals(60, r!!.bpm)
        assertEquals(listOf(1000, 500), r.rrMs)
    }

    @Test
    fun heartRateSixteenBitWithEnergy() {
        // flags 0x19: 16-bit rate, energy expended present, RR present.
        val r = HeartRateParser.parse(byteArrayOf(0x19, 0x2C, 0x01, 0x05, 0x00, 0x00, 0x04))
        assertEquals(300, r!!.bpm)
        assertEquals(listOf(1000), r.rrMs)
    }

    @Test
    fun heartRateTruncatedPacket() {
        assertNull(HeartRateParser.parse(byteArrayOf()))
        assertNull(HeartRateParser.parse(byteArrayOf(0x01, 0x2C)))
    }

    @Test
    fun varioTracksASteadyClimb() {
        val f = VarioFilter()
        var v = 0.0
        // 2 m/s climb sampled at 25 Hz for 10 seconds.
        for (i in 0..250) v = f.update(1000.0 + 2.0 * i / 25.0, i / 25.0)
        assertEquals(2.0, v, 0.1)
    }

    @Test
    fun varioIgnoresASensorGap() {
        val f = VarioFilter()
        f.update(1000.0, 0.0)
        f.update(1000.0, 0.04)
        assertEquals(0.0, f.update(1500.0, 60.0), 0.0001)
    }

    @Test
    fun rmssdOfAlternatingIntervals() {
        // Alternating 800 and 850 ms: every successive difference is 50 ms.
        val rr = List(100) { if (it % 2 == 0) 800 else 850 }
        assertEquals(50, Stats.rmssd(rr))
    }

    @Test
    fun rmssdSkipsArtefactsAndNeedsEnoughBeats() {
        assertNull(Stats.rmssd(listOf(800, 810, 805)))
        val rr = MutableList(100) { if (it % 2 == 0) 800 else 850 }
        rr[50] = 1700 // a missed beat
        assertNotNull(Stats.rmssd(rr))
        assertEquals(50, Stats.rmssd(rr))
    }

    @Test
    fun haversineOneDegreeOfLatitude() {
        assertEquals(111_195.0, Stats.haversine(0.0, 0.0, 1.0, 0.0), 50.0)
    }

    @Test
    fun sampleFlightIsPlausible() {
        val (samples, rr) = com.paraglidingatlas.garud.data.DemoFlights.build(11L, 0L, 3600)
        val s = Stats.summarise("demo-test", samples, rr)
        assertTrue("lands after the planned time", s.durationS in 3600..7200)
        assertTrue("climbs above launch", s.maxAltM > 2600)
        assertTrue("covers ground", s.distanceKm > 5f)
        assertNotNull(s.avgHr)
        assertTrue("variability in a human range", (s.rmssdMs ?: 0) in 10..80)
    }

    @Test
    fun sampleFlightHasFindings() {
        val (samples, rr) = com.paraglidingatlas.garud.data.DemoFlights.build(23L, 0L, 3300)
        val flight = com.paraglidingatlas.garud.data.Flight(Stats.summarise("demo-t", samples, rr), samples, rr)
        val found = com.paraglidingatlas.garud.data.Findings.of(flight)
        assertEquals(listOf("Best climb", "Longest glide", "Pulse peak").sorted(), found.map { it.title }.sorted())
        found.forEach { println("${it.title}: ${it.detail} @${it.atS}") }
    }
}
