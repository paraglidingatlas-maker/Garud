package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.EmFix
import com.paraglidingatlas.garud.data.StrandedLogic
import com.paraglidingatlas.garud.data.StrandedState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/** Step 26: stranded mode. */
class Step26Test {
    private val m = 60_000L
    private val h = 60 * m
    private val utc = TimeZone.getTimeZone("UTC")
    private val noon = 1_800_000_000_000L / (24 * h) * (24 * h) + 12 * h
    private val fix = EmFix(0.51234, 35.5, 2210.0, 12.0, noon)

    @Test fun oneGoodFixIsEnough() {
        assertTrue(StrandedLogic.goodEnough(fix, 1000))
        assertFalse(StrandedLogic.goodEnough(fix.copy(accM = 80.0), 30_000))
        assertFalse(StrandedLogic.goodEnough(fix.copy(accM = null), 30_000))
        // After a minute and a half the best one so far is kept.
        assertTrue(StrandedLogic.goodEnough(fix.copy(accM = 80.0), 90_000))
    }

    @Test fun theNextFullHour() {
        assertEquals(noon + h, StrandedLogic.nextHour(noon, utc))
        assertEquals(noon + h, StrandedLogic.nextHour(noon + 59 * m, utc))
        // A clock half an hour off UTC has its full hours elsewhere.
        assertEquals(noon + 30 * m, StrandedLogic.nextHour(noon, TimeZone.getTimeZone("Asia/Kolkata")))
    }

    @Test fun howLongTheBatteryLasts() {
        assertNull(StrandedLogic.lastsUntil(noon, 40, noon + 10 * m, 38)) // too soon
        assertNull(StrandedLogic.lastsUntil(noon, 40, noon + h, 39)) // too small a drop
        assertNull(StrandedLogic.lastsUntil(noon, null, noon + h, 30))
        // 10 % in an hour, 30 % left: three more hours.
        assertEquals(noon + 4 * h, StrandedLogic.lastsUntil(noon, 40, noon + h, 30))
        val s = StrandedState(noon, 40)
        assertEquals("Battery 30 %: lasts until about 16:00 at this rate", StrandedLogic.batteryLine(s, noon + h, 30, utc))
        assertTrue(StrandedLogic.batteryLine(s, noon + 5 * m, 40, utc).contains("after 20 minutes"))
    }

    @Test fun theTextSaysWhereAndWhenToCall() {
        val t = StrandedLogic.message(fix, noon + 5 * m, utc)
        assertTrue(t, t.startsWith("I have landed out while paragliding and need help."))
        assertTrue(t, t.contains("Position at 12:00: 0.51234, 35.50000, 2210 m"))
        assertTrue(t, t.contains("https://maps.google.com/?q=0.51234,35.50000"))
        assertTrue(t, t.contains("only at every full hour, for 5 minutes"))
        assertTrue(StrandedLogic.message(null, noon, utc).contains("Position: not known"))
    }

    @Test fun theHelpLineIsHonest() {
        val s = StrandedState(noon, 40, fix)
        assertEquals("Nothing has been sent.", StrandedLogic.helpLine(s, "Anna", utc))
        assertTrue(StrandedLogic.helpLine(s.copy(fix = null, wantHelp = true), "Anna", utc).startsWith("Waiting for a position"))
        assertTrue(StrandedLogic.helpLine(s.copy(wantHelp = true), "Anna", utc).contains("is waiting"))
        assertTrue(StrandedLogic.helpLine(s.copy(wantHelp = true, sent = "queued", sentMs = noon + h), "Anna", utc).contains("Anna gets an e-mail"))
        val off = StrandedLogic.helpLine(s.copy(wantHelp = true, sent = "off", sentMs = noon + h), null, utc)
        assertTrue(off, off.startsWith("Sent at 13:00") && off.contains("No e-mail went to your contact"))
    }

    @Test fun theStateSurvivesBeingSaved() {
        val s = StrandedState(noon, 40, fix, wantHelp = true, sent = "queued", sentMs = noon + h)
        assertEquals(s, StrandedState.fromJson(s.toJson().toString()))
        assertEquals(StrandedState(noon), StrandedState.fromJson(StrandedState(noon).toJson().toString()))
        assertNull(StrandedState.fromJson("x"))
        assertEquals("queued", StrandedLogic.mailFrom("""{"alert": 5, "mail": "queued"}"""))
        assertNull(StrandedLogic.mailFrom("nope"))
        assertEquals("Now lock the phone.", StrandedLogic.plan().last())
    }
}
