package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.record.Reminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindersTest {

    private val t0 = 1_766_400_000_000

    /** Takes off at t0 and feeds one fix a second for [toS] seconds; returns (minute of airtime, text). */
    private fun fly(p: Prefs, toS: Int, alt: (Int) -> Double = { 2000.0 }): List<Pair<Double, String>> {
        val r = Reminders()
        r.onEvent(FlightEvent.TakeOff(t0))
        return (1..toS).flatMap { s -> r.onFix(t0 + s * 1000L, alt(s), p).map { s / 60.0 to it.text } }
    }

    @Test
    fun offByDefault() {
        assertTrue(fly(Prefs(), 4 * 3600) { 3500.0 }.isEmpty())
    }

    @Test
    fun drinkEveryNMinutesOfAirtime() {
        val got = fly(Prefs(drinkOn = true, drinkEveryMin = 45), 2 * 3600)
        assertEquals(listOf(45.0 to "Drink", 90.0 to "Drink"), got)
    }

    @Test
    fun highForTwentyMinutesOnce() {
        val p = Prefs(drinkOn = true, drinkEveryMin = 600)
        // Above 3000 m from minute 10; a dip to 2980 m does not restart the clock, one to 2900 m does.
        val got = fly(p, 3 * 3600) { s ->
            when {
                s < 600 -> 2500.0
                s in 900..910 -> 2980.0
                s in 1200..1210 -> 2900.0
                else -> 3200.0
            }
        }
        assertEquals(1, got.size)
        assertEquals("High for 20 minutes. Drink and check your hands are warm.", got.single().second)
        assertEquals(1211 / 60.0 + 20.0 + 1 / 60.0, got.single().first, 0.02)
    }

    @Test
    fun fatigueAfterNHoursThenEveryHalfHour() {
        val got = fly(Prefs(fatigueOn = true, fatigueAfterH = 2.0), 3 * 3600 + 60)
        assertEquals(
            listOf(
                120.0 to "2 hours flown. Check how tired you are.",
                150.0 to "2 hours 30 minutes flown. Check how tired you are.",
                180.0 to "3 hours flown. Check how tired you are."
            ), got
        )
        assertEquals("1 hour 30 minutes flown", Reminders.flown(90))
        assertEquals("30 minutes flown", Reminders.flown(30))
    }

    @Test
    fun switchedOnMidFlightStartsAtTheNextDueTimeAndLandingStops() {
        val r = Reminders()
        r.onEvent(FlightEvent.TakeOff(t0))
        val off = Prefs(drinkEveryMin = 20)
        val on = off.copy(drinkOn = true)
        val got = ArrayList<Int>()
        for (s in 1..3600) {
            val p = if (s < 50 * 60) off else on
            if (r.onFix(t0 + s * 1000L, 2000.0, p).isNotEmpty()) got += s / 60
        }
        assertEquals(listOf(60), got)
        r.onEvent(FlightEvent.Landing(t0 + 3600_000))
        assertTrue((3601..9000).all { r.onFix(t0 + it * 1000L, 2000.0, on).isEmpty() })
    }

    @Test
    fun changingTheIntervalsMidFlightDoesNotSilenceThem() {
        val r = Reminders()
        r.onEvent(FlightEvent.TakeOff(t0))
        val before = Prefs(drinkOn = true, drinkEveryMin = 20, fatigueOn = true, fatigueAfterH = 3.0)
        val after = before.copy(drinkEveryMin = 60, fatigueAfterH = 1.0)
        val got = ArrayList<Pair<Int, String>>()
        for (s in 1..3 * 3600) {
            val p = if (s < 50 * 60) before else after
            r.onFix(t0 + s * 1000L, 2000.0, p).forEach { got += s / 60 to it.text }
        }
        // Drink at 20 and 40 on the old interval, then 60 and 120 on the new one; fatigue from 1 h, no backlog at 50 min.
        assertEquals(listOf(20, 40, 60, 120, 180), got.filter { it.second == "Drink" }.map { it.first })
        assertEquals(listOf(60, 90, 120, 150, 180), got.filter { it.second != "Drink" }.map { it.first })
    }

    @Test
    fun drinkIsAnEventThatOutlivesTheRoutineGapAndCanBeTakenEarly() {
        val r = Reminders()
        r.onEvent(FlightEvent.TakeOff(t0))
        val p = Prefs(drinkOn = true, drinkEveryMin = 20)
        assertTrue(r.onFix(t0 + 1000, 2000.0, p).isEmpty())
        assertEquals(null, r.drinkEarly(t0 + 19 * 60_000L, 20_000, p))
        val early = r.drinkEarly(t0 + 20 * 60_000L - 15_000, 20_000, p)!!
        assertEquals(com.paraglidingatlas.garud.record.SpeechPriority.EVENT, early.priority)
        assertTrue(early.ttlMs!! > 20_000)
        // Taken early, it is not said again at 20 minutes.
        assertTrue((20 * 60 - 14..39 * 60).all { r.onFix(t0 + it * 1000L, 2000.0, p).isEmpty() })
        assertEquals("Drink", r.onFix(t0 + 40 * 60_000L, 2000.0, p).single().text)
    }

    @Test
    fun aBannerIsNeverShownPastItsTenSeconds() {
        val b = com.paraglidingatlas.garud.record.VoiceFeed.Banner(1, "Drink", t0)
        assertEquals(10_000L, b.leftMs(t0))
        assertEquals(4_000L, b.leftMs(t0 + 6_000))
        // After a rotation 12 s later the screen asks again: nothing left to show.
        assertTrue(b.leftMs(t0 + 12_000) <= 0)
    }
}
