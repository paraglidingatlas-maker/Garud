package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.l10n.tr

/** A reminder: spoken (when voice is on) and shown for a few seconds at the top of the live screen. */
data class Reminder(val text: String, val priority: SpeechPriority, val key: String, val ttlMs: Long? = null)

/**
 * Drinking and fatigue reminders, by airtime since take-off. Pure, with the time passed in. Off unless
 * switched on in settings.
 * - Drink ([Prefs.drinkOn]): every [Prefs.drinkEveryMin] minutes of airtime, "Drink". An EVENT line that
 *   waits up to [DRINK_TTL_MS] in the queue, so neither the routine gap nor quiet-in-climb drops it.
 * - High and long ([Prefs.drinkOn]): above 3000 m for more than 20 minutes, once a flight. The clock
 *   restarts only below 2950 m, so GPS noise at the line does not keep resetting it.
 * - Fatigue ([Prefs.fatigueOn]): after [Prefs.fatigueAfterH] hours, then every 30 minutes, "2 hours flown."
 * A reminder switched on mid-flight starts at its next due time, with no backlog. An interval changed
 * mid-flight is recomputed from the airtime so far: the next reminder is the next multiple of the new one.
 */
class Reminders {
    private var flyingSince: Long? = null
    private var drinks = 0L
    private var drinkEvery = 0L
    private var fatigues = -1L
    private var fatigueFirst = 0L
    private var highSince: Long? = null
    private var highSaid = false

    fun reset() {
        flyingSince = null; drinks = 0; drinkEvery = 0; fatigues = -1; fatigueFirst = 0; highSince = null; highSaid = false
    }

    fun onEvent(e: FlightEvent) {
        when (e) {
            is FlightEvent.TakeOff -> { reset(); flyingSince = e.t }
            is FlightEvent.Landing -> flyingSince = null
            else -> {}
        }
    }

    fun onFix(t: Long, altM: Double, p: Prefs): List<Reminder> {
        val since = flyingSince ?: return emptyList()
        val air = (t - since).coerceAtLeast(0)
        val out = ArrayList<Reminder>(1)

        val every = drinkEveryMs(p)
        if (every != drinkEvery) {
            // First fix, or the interval changed: count from here, without a backlog.
            if (drinkEvery != 0L) drinks = air / every
            drinkEvery = every
        }
        val n = air / every
        if (n > drinks) {
            drinks = n
            if (p.drinkOn) out += drink()
        }

        if (altM > HIGH_M) { if (highSince == null) highSince = t }
        else if (altM < HIGH_M - 50) highSince = null
        val hs = highSince
        if (hs != null && !highSaid && t - hs > HIGH_FOR_MS) {
            highSaid = true
            if (p.drinkOn) out += Reminder(tr("High for 20 minutes. Drink and check your hands are warm."), SpeechPriority.EVENT, "high")
        }

        val first = (p.fatigueAfterH.coerceAtLeast(0.25) * 3_600_000).toLong()
        if (first != fatigueFirst) {
            if (fatigueFirst != 0L) fatigues = if (air >= first) (air - first) / FATIGUE_EVERY_MS else -1
            fatigueFirst = first
        }
        if (air >= first) {
            val k = (air - first) / FATIGUE_EVERY_MS
            if (k > fatigues) {
                fatigues = k
                if (p.fatigueOn) {
                    val minutes = ((first + k * FATIGUE_EVERY_MS) / 60_000).toInt()
                    out += Reminder(tr("{0}. Check how tired you are.", flown(minutes)), SpeechPriority.EVENT, "fatigue")
                }
            }
        }
        return out
    }

    private fun drinkEveryMs(p: Prefs) = p.drinkEveryMin.coerceAtLeast(5) * 60_000L

    private fun drink() = Reminder(tr("Drink"), SpeechPriority.EVENT, KEY_DRINK, DRINK_TTL_MS)

    /**
     * The drink reminder now, if it is due within [withinMs] of [t] (so it can be said together with the
     * routine line); it then counts as said. Null when it is not due so soon, or drinking reminders are off.
     */
    fun drinkEarly(t: Long, withinMs: Long, p: Prefs): Reminder? {
        val since = flyingSince ?: return null
        if (!p.drinkOn) return null
        val air = (t - since).coerceAtLeast(0)
        val every = drinkEveryMs(p)
        if (every != drinkEvery) return null
        if ((drinks + 1) * every - air > withinMs) return null
        drinks++
        return drink()
    }

    companion object {
        const val KEY_DRINK = "drink"
        /** Longer than the queue keeps any other line, so a drink waits out a run of other lines. */
        const val DRINK_TTL_MS = 60_000L
        const val HIGH_M = 3000.0
        /** The speech keys reminders use. */
        val KEYS = setOf("drink", "high", "fatigue")
        const val HIGH_FOR_MS = 20 * 60_000L
        const val FATIGUE_EVERY_MS = 30 * 60_000L

        /** "2 hours flown", "1 hour 30 minutes flown". */
        fun flown(minutes: Int): String {
            val h = minutes / 60
            val m = minutes % 60
            val hours = when (h) { 0 -> null; 1 -> tr("1 hour"); else -> "$h hours" }
            val mins = if (m == 0) null else "$m minutes"
            return listOfNotNull(hours, mins).joinToString(" ") + " flown"
        }
    }
}
