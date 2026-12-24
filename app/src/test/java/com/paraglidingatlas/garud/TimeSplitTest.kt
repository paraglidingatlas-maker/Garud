package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.SplitPart
import com.paraglidingatlas.garud.data.TimeSplit
import com.paraglidingatlas.garud.data.TimeSplitResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.sin

class TimeSplitTest {

    private val t0 = 1_760_000_000_000L
    private val lat0 = 46.0
    private val k = 111_320.0 * cos(Math.toRadians(lat0))

    /**
     * 120 s straight glide east at 10 m/s sinking 1 m/s, 120 s circling in a thermal at +2 m/s (with events),
     * 120 s circling at −0.5 m/s with no thermal (searching), 120 s straight glide; then landing.
     */
    private fun flight(): Pair<List<Sample>, List<FlightEvent>> {
        var x = 0.0; var y = 0.0; var alt = 2000.0
        val s = ArrayList<Sample>()
        for (i in 0 until 480) {
            val circling = i in 120 until 360
            val v = when {
                i < 120 || i >= 360 -> -1.0
                i < 240 -> 2.0
                else -> -0.5
            }
            if (circling) {
                val a = Math.toRadians((i - 120) * 15.0)
                x += 8 * sin(a); y += 8 * cos(a)
            } else x += 10.0
            alt += v
            s += Sample(t0 + i * 1000L, lat0 + y / 111_320.0, 8.0 + x / k, alt, alt, 10f, v.toFloat(), null)
        }
        val events = listOf(
            FlightEvent.TakeOff(t0),
            FlightEvent.ThermalEntered(t0 + 120_000, 2.0),
            FlightEvent.ThermalLeft(t0 + 240_000, 240.0, 120, 2.0),
            FlightEvent.Landing(t0 + 479_000)
        )
        return s to events
    }

    @Test fun knownClimbingGlidingSearching() {
        val (s, e) = flight()
        val r = TimeSplit.of(s, e, t0)
        assertEquals(120.0, r.climbS.toDouble(), 2.0)
        // The 10 s either side of a turn counts as turning, so the glides lose about 10 s at each end.
        assertEquals(220.0, r.glideS.toDouble(), 15.0)
        assertEquals(140.0, r.searchS.toDouble(), 15.0)
        assertEquals(479L, r.totalS)
        assertEquals(2.0, r.climbAvg!!, 0.05)
        assertEquals(10.0, r.glideRatio!!, 0.5)
        assertEquals(1.0, r.glideSink!!, 0.05)
        assertTrue(r.searchAvg!! < 0)
        assertEquals(1.0, r.share(SplitPart.CLIMBING) + r.share(SplitPart.GLIDING) + r.share(SplitPart.SEARCHING), 1e-9)
    }

    @Test fun nothingOutsideAirtime() {
        val (s, e) = flight()
        val parts = TimeSplit.classify(s, e.map { if (it is FlightEvent.TakeOff) FlightEvent.TakeOff(t0 + 60_000) else it })
        assertTrue(parts.take(60).all { it == null })
        assertEquals(SplitPart.GLIDING, parts[70])
        assertNull(parts.last())
    }

    private fun at(zone: String, y: Int, m: Int, d: Int, h: Int, min: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone(zone)).apply { clear(); set(y, m - 1, d, h, min) }.timeInMillis

    private fun split(startMs: Long, s: Long) = TimeSplitResult(TimeSplit.VERSION, startMs, s, s / 2, s / 4, s - s / 2 - s / 4, 0.0, 0.0, 0.0, 0.0)

    @Test fun monthlyGroupingAcrossAMonthBoundary() {
        val late = at("UTC", 2026, 1, 31, 23, 30)
        val early = at("UTC", 2026, 2, 1, 0, 30)
        val now = at("UTC", 2026, 3, 15, 12, 0)
        val utc = TimeSplit.monthly(listOf(split(late, 3600), split(early, 1800)), now, TimeZone.getTimeZone("UTC"))
        assertEquals(12, utc.size)
        assertEquals(2025 to 4, utc.first().year to utc.first().month)
        assertEquals(2026 to 3, utc.last().year to utc.last().month)
        val jan = utc.first { it.month == 1 }; val feb = utc.first { it.month == 2 }
        assertEquals(1, jan.flights); assertEquals(3600L, jan.airtimeS); assertEquals(1800L, jan.climbS)
        assertEquals(1, feb.flights); assertEquals(1800L, feb.airtimeS)
        // In Oslo (UTC+1) the late January flight was already on 1 February.
        val oslo = TimeSplit.monthly(listOf(split(late, 3600), split(early, 1800)), now, TimeZone.getTimeZone("Europe/Oslo"))
        assertEquals(0, oslo.first { it.month == 1 }.flights)
        assertEquals(2, oslo.first { it.month == 2 }.flights)
        assertEquals(5400L, oslo.first { it.month == 2 }.airtimeS)
    }

    @Test fun monthlyFromTheLastDayOfALongMonth() {
        // 31 March back one month must be February, not 3 March.
        val now = at("UTC", 2026, 3, 31, 12, 0)
        val m = TimeSplit.monthly(emptyList(), now, TimeZone.getTimeZone("UTC"), 3)
        assertEquals(listOf(1, 2, 3), m.map { it.month })
    }

    @Test fun cacheRoundTripAndVersion() {
        val (s, e) = flight()
        val r = TimeSplit.of(s, e, t0)
        assertEquals(r, TimeSplit.fromJson(TimeSplit.toJson(r).toString()))
        val old = TimeSplit.toJson(r).put("version", TimeSplit.VERSION - 1).toString()
        assertNull(TimeSplit.fromJson(old))
        assertNull(TimeSplit.fromJson("not json"))
    }
}
