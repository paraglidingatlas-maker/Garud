package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Igc
import com.paraglidingatlas.garud.data.IgcRead
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.TaskTime
import com.paraglidingatlas.garud.data.UtcTime
import com.paraglidingatlas.garud.data.foldAccents
import com.paraglidingatlas.garud.data.zeroPad
import kotlin.test.Test
import kotlin.test.assertEquals

/** Wave 8, 8.8: runs on Java and as a native program, so the shared code is proven to need no Java. */
class SharedTest {
    @Test fun utcTimeMatchesKnownMoments() {
        assertEquals(UtcTime(1970, 1, 1, 0, 0, 0), UtcTime.of(0))
        assertEquals(UtcTime(2026, 12, 31, 19, 5, 16), UtcTime.of(1_798_743_916_000L))
        assertEquals(UtcTime(2024, 2, 29, 23, 59, 59), UtcTime.of(1_709_251_199_000L))
        assertEquals(UtcTime(1969, 12, 31, 23, 59, 59), UtcTime.of(-1000))
        assertEquals(1_709_251_199_000L, UtcTime.toMs(2024, 2, 29, 23, 59, 59))
        assertEquals(1_798_675_200_000L, UtcTime.dayStart(1_798_743_916_000L))
    }

    @Test fun everyDayOfFourCenturiesRoundTrips() {
        var ms = UtcTime.toMs(1900, 1, 1)
        val end = UtcTime.toMs(2300, 1, 1)
        while (ms < end) {
            val t = UtcTime.of(ms)
            assertEquals(ms, UtcTime.toMs(t.year, t.month, t.day))
            ms += UtcTime.DAY_MS
        }
    }

    @Test fun zeroPadKeepsTheSign() {
        assertEquals("007", zeroPad(7, 3))
        assertEquals("-0042", zeroPad(-42, 4))
        assertEquals("12345", zeroPad(12345, 3))
    }

    @Test fun igcWrittenHereReadsBackTheSame() {
        val t0 = UtcTime.toMs(2026, 12, 31, 10, 0, 0)
        val flown = (0 until 50).map { Sample(t0 + it * 1000L, 0.6412 + it * 1e-4, 35.5217 - it * 1e-4, 2400.0 + it, 2390.0 + it, 9f, 1f, null) }
        val text = Igc.write(flown, "Zoë Müller", "Ozone Rush 6")
        assertEquals("HFDTE311226", text.lines()[1])
        assertEquals("HFPLTPILOTINCHARGE:Zoe Muller", text.lines()[2])
        val back = IgcRead.samples(text)
        assertEquals(50, back.size)
        assertEquals(flown.first().t, back.first().t)
        assertEquals(flown.last().lat, back.last().lat, 1e-4)
        assertEquals(2449.0, back.last().gpsAlt, 0.5)
    }

    @Test fun accentsFold() {
        assertEquals("Aninder Elan Oeuvre", foldAccents("Aninder Élan Oeuvre"))
    }

    @Test fun taskTimesStayOnTheRightDay() {
        val noon = UtcTime.toMs(2027, 1, 20, 12, 0, 0)
        assertEquals("09:05", TaskTime.clean("9:05"))
        assertEquals(UtcTime.toMs(2027, 1, 20, 13, 30, 0), TaskTime.onDay("13:30", noon))
        assertEquals(UtcTime.toMs(2027, 1, 21, 0, 30, 0), TaskTime.nearest("00:30", UtcTime.toMs(2027, 1, 20, 23, 0, 0)))
    }
}
