package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.record.Announcer
import com.paraglidingatlas.garud.record.Callouts
import com.paraglidingatlas.garud.record.SpeechQueue
import com.paraglidingatlas.garud.record.VoiceFix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Callouts] feeding the real [SpeechQueue] as [com.paraglidingatlas.garud.record.Speech] does: a 250 ms
 * loop, one line at a time taking a few seconds to say, on a fake clock, with GPS fixes 0.9 to 1.3 s apart.
 */
class CalloutsQueueTest {

    private val t0 = 1_766_400_000_000

    private class Spoken(val atMs: Long, val text: String)

    private fun fly(p: Prefs, minutes: Int, seed: Long, vario: Float = 0.6f): List<Spoken> {
        val c = Callouts()
        val q = SpeechQueue()
        val rnd = java.util.Random(seed)
        val spoken = ArrayList<Spoken>()
        c.onEvent(FlightEvent.TakeOff(t0), p)
        var nextFix = t0 + 1000
        var busyUntil = 0L
        var t = t0
        val end = t0 + minutes * 60_000L + 30_000
        while (t < end) {
            if (t >= nextFix) {
                // Also an event now and then, so the routine lines compete with other lines.
                if (rnd.nextInt(200) == 0) {
                    c.onEvent(FlightEvent.ThermalLeft(nextFix, 300.0, 200, 1.5), p).say.forEach { q.offer(it.text, it.priority, it.key, t) }
                }
                val out = c.onFix(VoiceFix(nextFix, 0.67, 35.5, 2400.0, vario, 10f, 90f, null, FlightPhase.GLIDING), null, p)
                for (s in out.say) q.offer(s.text, s.priority, s.key, t, s.ttlMs ?: SpeechQueue.defaultTtl(s.priority))
                nextFix += 900 + rnd.nextInt(401)
            }
            if (t >= busyUntil) {
                q.next(t, vario.toDouble(), true)?.let {
                    spoken += Spoken(t, it.text)
                    busyUntil = t + 3_000 + it.text.length * 50L // a few seconds a line
                }
            }
            t += 250
        }
        return spoken
    }

    @Test
    fun everyDueDrinkAndRoutineLineIsSpokenWithJitteryFixes() {
        for (seed in 1L..5L) {
            val p = Prefs(voice = true, voiceEveryMin = 1, drinkOn = true, drinkEveryMin = 5)
            val spoken = fly(p, minutes = 60, seed = seed)
            val routine = spoken.filter { it.text.startsWith("2400") }
            val drinks = spoken.filter { it.text.endsWith("Drink") }
            assertEquals("seed $seed", 60, routine.size)
            assertEquals("seed $seed", 12, drinks.size)
            // Each said within a few seconds of falling due, on the take-off grid.
            routine.forEachIndexed { i, s -> assertTrue("seed $seed line $i at ${s.atMs - t0}", s.atMs - t0 in (i + 1) * 60_000L..(i + 1) * 60_000L + 15_000) }
            // A drink due with the routine line is said with it.
            assertTrue(drinks.all { it.text.startsWith("2400") })
        }
    }

    @Test
    fun drinkWithoutRoutineLinesStillSpokenAndRoutineDroppedOnlyInStrongClimb() {
        // Voice items all off but voice on: only drinks, each one spoken.
        val quiet = Prefs(voice = true, sayAltitude = false, sayClimb = false, sayGoal = false, sayWind = false,
            drinkOn = true, drinkEveryMin = 7)
        assertEquals(8, fly(quiet, minutes = 60, seed = 3).count { it.text == "Drink" })
        // In a long strong climb quiet-in-climb holds routine lines back, but the drink still gets through.
        val climbing = fly(Prefs(voice = true, voiceEveryMin = 2, drinkOn = true, drinkEveryMin = 10), minutes = 30, seed = 4, vario = 3f)
        assertEquals(3, climbing.count { it.text.endsWith("Drink") })
        assertTrue(climbing.none { it.text.startsWith("2400") && !it.text.endsWith("Drink") })
    }
}
