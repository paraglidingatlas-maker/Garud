package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Finding
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.ReplayClock
import com.paraglidingatlas.garud.data.ReplayTrack
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.ui.Router
import com.paraglidingatlas.garud.ui.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayTest {

    @Test
    fun clockRunsAtSpeedAndPauseKeepsPosition() {
        val c = ReplayClock(600_000, speed = 30)
        assertEquals(0L, c.position(1_000))
        c.play(1_000)
        assertEquals(30_000L, c.position(2_000)) // one second of wall time is 30 s of flight
        c.pause(3_000)
        assertEquals(60_000L, c.position(3_000))
        assertEquals(60_000L, c.position(99_000)) // paused: does not move
        c.play(100_000)
        assertEquals(90_000L, c.position(101_000))
    }

    @Test
    fun clockClampsAtTheEndsAndRestartsFromTheEnd() {
        val c = ReplayClock(10_000, speed = 60)
        c.play(0)
        assertEquals(10_000L, c.position(5_000))
        assertTrue(c.atEnd(5_000))
        c.pause(5_000)
        c.play(6_000) // from the end it starts again
        assertEquals(0L, c.position(6_000))
        c.seek(-5_000, 6_000)
        assertEquals(0L, c.position(6_000))
        c.seek(50_000, 6_000)
        assertEquals(10_000L, c.position(6_000))
    }

    @Test
    fun speedChangeHasNoJump() {
        val c = ReplayClock(1_000_000, speed = 10)
        c.play(0)
        assertEquals(10_000L, c.position(1_000))
        c.setSpeed(60, 1_000)
        assertEquals(10_000L, c.position(1_000))
        assertEquals(70_000L, c.position(2_000))
        c.seek(500_000, 2_000) // seeking while playing keeps playing
        assertEquals(560_000L, c.position(3_000))
    }

    @Test
    fun binarySearchFindsTheSampleAtOrBefore() {
        val t = longArrayOf(0, 1_000, 2_000, 4_000, 9_000)
        assertEquals(0, ReplayTrack.indexAt(t, -50))
        assertEquals(0, ReplayTrack.indexAt(t, 999))
        assertEquals(1, ReplayTrack.indexAt(t, 1_000))
        assertEquals(2, ReplayTrack.indexAt(t, 3_999))
        assertEquals(3, ReplayTrack.indexAt(t, 8_999))
        assertEquals(4, ReplayTrack.indexAt(t, 20_000))
        val big = LongArray(10_000) { it * 1_000L }
        for (q in listOf(0L, 1L, 4_999_500L, 9_999_000L)) assertEquals((q / 1000).toInt(), ReplayTrack.indexAt(big, q))
    }

    @Test
    fun interpolatesBetweenFixesWithHeading() {
        val s = listOf(sample(0, 0.0, 0.0, 1000.0, 1f), sample(1, 0.0, 0.001, 1010.0, 3f), sample(2, 0.0, 0.002, 1020.0, 3f))
        val t = ReplayTrack.times(s)
        val p = ReplayTrack.at(s, t, 500)
        assertEquals(0.0005, p.lon, 1e-9)
        assertEquals(1005.0, p.altM, 1e-9)
        assertEquals(2f, p.climb, 1e-6f)
        assertEquals(90.0, p.headingDeg!!, 1.0) // flying east
    }

    @Test
    fun stopsFromEventsAndFindingsAndStepping() {
        val s = (0..600).map { sample(it.toLong(), 0.0, it * 1e-4, 1000.0, 0f) }
        val t0 = s.first().t
        val events = listOf(
            FlightEvent.TakeOff(t0 + 20_000),
            FlightEvent.ThermalEntered(t0 + 100_000, 1.0),
            FlightEvent.ThermalLeft(t0 + 200_000, 100.0, 100, 1.0),
            FlightEvent.ThermalEntered(t0 + 300_000, 1.5),
            FlightEvent.Landing(t0 + 580_000)
        )
        val findings = listOf(Finding("Best climb", "", 302), Finding("Pulse peak", "", 400))
        val stops = ReplayTrack.stops(s, events, findings)
        assertEquals(listOf("Take-off", "Thermal 1", "Thermal 2", "Pulse peak", "Landing"), stops.map { it.label }) // 302 s merged
        assertEquals("Thermal 1", ReplayTrack.next(stops, 20_000)?.label)
        assertEquals("Thermal 1", ReplayTrack.next(stops, 50_000)?.label)
        assertNull(ReplayTrack.next(stops, 580_000))
        assertEquals("Take-off", ReplayTrack.previous(stops, 100_000)?.label)
        assertEquals("Thermal 1", ReplayTrack.previous(stops, 150_000)?.label)
        assertEquals("Take-off", ReplayTrack.previous(stops, 101_500)?.label) // just after a stop goes one further back
        assertNull(ReplayTrack.previous(stops, 21_000))
    }

    @Test
    fun noEventsGivesStartAndEnd() {
        val s = (0..100).map { sample(it.toLong(), 0.0, 0.0, 1000.0, 0f) }
        val stops = ReplayTrack.stops(s, emptyList(), emptyList())
        assertEquals(listOf(0L to "Take-off", 100_000L to "Landing"), stops.map { it.tMs to it.label })
    }

    @Test
    fun fractionsAndClock() {
        assertEquals(0.5f, ReplayTrack.fraction(50_000, 100_000), 1e-6f)
        assertEquals(1f, ReplayTrack.fraction(200_000, 100_000), 1e-6f)
        assertEquals(37_000L, ReplayTrack.atFraction(0.3712f, 100_000))
        assertEquals("4:05", ReplayTrack.clock(245_000))
        assertEquals("1:02:03", ReplayTrack.clock(3_723_000))
    }

    @Test
    fun routesSurviveSaveAndRestore() {
        val r = Router()
        r.open(Screen.Debrief("20261224-101500"))
        r.open(Screen.Replay("20261224-101500"))
        r.back()
        r.open(Screen.ShareCard("20261224-101500"))
        val back = Router.restore(r.save())
        assertEquals(r.stack.value, back.stack.value)
        assertEquals(Screen.Replay("x"), Screen.parse("replay/x"))
        assertNull(Screen.parse("sharecard/"))
        assertNotNull(Screen.parse("sharecard/demo-1"))
        assertFalse(Screen.parse("replay/a") == Screen.ShareCard("a"))
    }

    private fun sample(sec: Long, lat: Double, lon: Double, alt: Double, vario: Float) =
        Sample(1_766_570_000_000L + sec * 1000, lat, lon, alt, null, 8f, vario, null)
}
