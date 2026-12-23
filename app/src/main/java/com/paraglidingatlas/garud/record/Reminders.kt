package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.Prefs

/** A reminder: spoken (when voice is on) and shown for a few seconds at the top of the live screen. */
data class Reminder(val text: String, val priority: SpeechPriority, val key: String)

/**
 * Drinking and fatigue reminders, by airtime since take-off. Pure, with the time passed in. Off unless
 * switched on in settings.
 * - Drink ([Prefs.drinkOn]): every [Prefs.drinkEveryMin] minutes of airtime, "Drink".
 * - High and long ([Prefs.drinkOn]): above 3000 m for more than 20 minutes, once a flight. The clock
 *   restarts only below 2950 m, so GPS noise at the line does not keep resetting it.
 * - Fatigue ([Prefs.fatigueOn]): after [Prefs.fatigueAfterH] hours, then every 30 minutes, "2 hours flown."
 * A reminder switched on mid-flight starts at its next due time, with no backlog.
 */
class Reminders {
    private var flyingSince: Long? = null
    private var drinks = 0L
    private var fatigues = -1L
    private var highSince: Long? = null
    private var highSaid = false

    fun reset() {
        flyingSince = null; drinks = 0; fatigues = -1; highSince = null; highSaid = false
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

        val every = p.drinkEveryMin.coerceAtLeast(5) * 60_000L
        val n = air / every
        if (n > drinks) {
            drinks = n
            if (p.drinkOn) out += Reminder("Drink", SpeechPriority.ROUTINE, "drink")
        }

        if (altM > HIGH_M) { if (highSince == null) highSince = t }
        else if (altM < HIGH_M - 50) highSince = null
        val hs = highSince
        if (hs != null && !highSaid && t - hs > HIGH_FOR_MS) {
            highSaid = true
            if (p.drinkOn) out += Reminder("High for 20 minutes. Drink and check your hands are warm.", SpeechPriority.EVENT, "high")
        }

        val first = (p.fatigueAfterH.coerceAtLeast(0.25) * 3_600_000).toLong()
        if (air >= first) {
            val k = (air - first) / FATIGUE_EVERY_MS
            if (k > fatigues) {
                fatigues = k
                if (p.fatigueOn) {
                    val minutes = ((first + k * FATIGUE_EVERY_MS) / 60_000).toInt()
                    out += Reminder("${flown(minutes)}. Check how tired you are.", SpeechPriority.EVENT, "fatigue")
                }
            }
        }
        return out
    }

    companion object {
        const val HIGH_M = 3000.0
        /** The speech keys reminders use. */
        val KEYS = setOf("drink", "high", "fatigue")
        const val HIGH_FOR_MS = 20 * 60_000L
        const val FATIGUE_EVERY_MS = 30 * 60_000L

        /** "2 hours flown", "1 hour 30 minutes flown". */
        fun flown(minutes: Int): String {
            val h = minutes / 60
            val m = minutes % 60
            val hours = when (h) { 0 -> null; 1 -> "1 hour"; else -> "$h hours" }
            val mins = if (m == 0) null else "$m minutes"
            return listOfNotNull(hours, mins).joinToString(" ") + " flown"
        }
    }
}
