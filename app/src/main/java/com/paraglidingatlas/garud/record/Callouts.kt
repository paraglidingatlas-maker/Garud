package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Prefs

/**
 * Voice announcements and reminders together, as one flight feeds them: what to say and what to show
 * on the live screen. Pure; [VoiceFeed] runs it on the recorder, tests run it on simulated flights.
 */
class Callouts(xcScore: () -> com.paraglidingatlas.garud.data.XcResult? = { null }) { // Wave 4, I4-score: the live score for the voice
    private val announcer = Announcer(xcScore)
    private val reminders = Reminders()

    class Out(val say: List<Say>, val banners: List<String>) {
        val isEmpty: Boolean get() = say.isEmpty() && banners.isEmpty()
    }

    /**
     * The routine line and "Drink" due within [JOIN_MS] of each other become one line, said now: the
     * other is pulled forward. The joined line is an EVENT with the drink's time-to-live, so the drink is
     * never lost to the queue's 20 s routine gap.
     */
    private fun join(say: List<Say>): List<Say> {
        val routine = say.firstOrNull { it.key == Announcer.KEY_ROUTINE } ?: return say
        val drink = say.firstOrNull { it.key == Reminders.KEY_DRINK } ?: return say
        val joined = Say("${routine.text}. ${drink.text}", drink.priority, Announcer.KEY_ROUTINE, drink.ttlMs)
        return say.filter { it !== routine && it !== drink } + joined
    }

    fun reset() { announcer.reset(); reminders.reset() }

    fun onEvent(e: FlightEvent, p: Prefs): Out {
        reminders.onEvent(e)
        return Out(announcer.onEvent(e, p), emptyList())
    }

    fun onFix(f: VoiceFix, goal: Place?, p: Prefs): Out {
        val rem = reminders.onFix(f.t, f.altM, p).toMutableList()
        val drinkNow = p.voice && rem.any { it.key == Reminders.KEY_DRINK }
        val ann = announcer.onFix(f, goal, p, earlyMs = if (drinkNow) JOIN_MS else 0)
        if (!drinkNow && ann.any { it.key == Announcer.KEY_ROUTINE }) reminders.drinkEarly(f.t, JOIN_MS, p)?.let { rem += it }
        val say = ann + rem.map { Say(it.text, it.priority, it.key, it.ttlMs) }
        return Out(join(say), rem.map { it.text })
    }

    companion object {
        /** A routine line and a drink this close together are said as one. The queue's routine gap. */
        const val JOIN_MS = 20_000L
    }
}
