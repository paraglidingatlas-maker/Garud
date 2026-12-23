package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Prefs

/**
 * Voice announcements and reminders together, as one flight feeds them: what to say and what to show
 * on the live screen. Pure; [VoiceFeed] runs it on the recorder, tests run it on simulated flights.
 */
class Callouts {
    private val announcer = Announcer()
    private val reminders = Reminders()

    class Out(val say: List<Say>, val banners: List<String>) {
        val isEmpty: Boolean get() = say.isEmpty() && banners.isEmpty()
    }

    /**
     * Two routine lines due at the same fix (the routine line and "Drink") become one, as the queue
     * lets only one routine line through every 20 s and the second would expire waiting.
     */
    private fun joinRoutine(say: List<Say>): List<Say> {
        val routine = say.filter { it.priority == SpeechPriority.ROUTINE }
        if (routine.size < 2) return say
        val joined = Say(routine.joinToString(". ") { it.text }, SpeechPriority.ROUTINE, Announcer.KEY_ROUTINE)
        return say.filter { it.priority != SpeechPriority.ROUTINE } + joined
    }

    fun reset() { announcer.reset(); reminders.reset() }

    fun onEvent(e: FlightEvent, p: Prefs): Out {
        reminders.onEvent(e)
        return Out(announcer.onEvent(e, p), emptyList())
    }

    fun onFix(f: VoiceFix, goal: Place?, p: Prefs): Out {
        val say = announcer.onFix(f, goal, p) + reminders.onFix(f.t, f.altM, p).map { Say(it.text, it.priority, it.key) }
        return Out(joinRoutine(say), say.filter { it.key in Reminders.KEYS }.map { it.text })
    }
}
