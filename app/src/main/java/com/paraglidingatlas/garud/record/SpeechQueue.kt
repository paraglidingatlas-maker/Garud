package com.paraglidingatlas.garud.record

/** How urgent a spoken line is. Lower ordinal goes first. */
enum class SpeechPriority { ALERT, EVENT, ROUTINE }

/** A line waiting to be spoken. [key] lets a newer line replace an older one of the same kind. */
data class SpeechItem(
    val text: String,
    val priority: SpeechPriority,
    val key: String,
    val queuedAt: Long,
    val expiresAt: Long
)

/**
 * Decides what to say next. Pure, with the time passed in, so it can be tested with a fake clock.
 * - Alerts go first and may cut a routine line that is being spoken; events next; routine last.
 * - A newer line with the same key replaces an older one still waiting.
 * - At most one routine line every [routineGapMs].
 * - No routine line while the 10 s climb is above [quietClimb] m/s, when quiet-in-climb is on.
 *   Routine lines wait for the climb to ease and are dropped if they expire first.
 * - Expired lines are dropped.
 */
class SpeechQueue(
    private val routineGapMs: Long = 20_000,
    private val quietClimb: Double = 1.5
) {
    private val items = ArrayList<SpeechItem>()
    private var lastRoutineAt = Long.MIN_VALUE / 2

    val size: Int get() = items.size

    fun offer(text: String, priority: SpeechPriority, key: String, nowMs: Long, ttlMs: Long = defaultTtl(priority)) {
        items.removeAll { it.key == key }
        items += SpeechItem(text, priority, key, nowMs, nowMs + ttlMs)
    }

    /**
     * The line to speak now, removed from the queue, or null if nothing may be spoken yet.
     * [climb10s] is the average climb over the last 10 s, m/s; null when not known.
     */
    fun next(nowMs: Long, climb10s: Double?, quietInClimb: Boolean): SpeechItem? {
        items.removeAll { it.expiresAt <= nowMs }
        val routineAllowed = nowMs - lastRoutineAt >= routineGapMs &&
            !(quietInClimb && climb10s != null && climb10s > quietClimb)
        val pick = items
            .filter { it.priority != SpeechPriority.ROUTINE || routineAllowed }
            .minWithOrNull(compareBy<SpeechItem> { it.priority.ordinal }.thenBy { it.queuedAt })
            ?: return null
        items.remove(pick)
        if (pick.priority == SpeechPriority.ROUTINE) lastRoutineAt = nowMs
        return pick
    }

    /** True when the line being spoken should be cut short for an alert that is waiting. */
    fun shouldCut(speaking: SpeechPriority, nowMs: Long): Boolean =
        speaking == SpeechPriority.ROUTINE && items.any { it.priority == SpeechPriority.ALERT && it.expiresAt > nowMs }

    fun clear() {
        items.clear()
        lastRoutineAt = Long.MIN_VALUE / 2
    }

    companion object {
        /** No line Garud says takes this long; past it the engine is assumed stuck. */
        const val MAX_LINE_MS = 15_000L

        /** True when a line started at [startedAt] has run too long and should be stopped. */
        fun overrun(startedAt: Long, nowMs: Long): Boolean = nowMs - startedAt > MAX_LINE_MS

        /** Whether the speech loop has anything to do; when not, it stops until it is needed. */
        fun keepRunning(voiceInFlight: Boolean, queued: Boolean, speaking: Boolean, test: Boolean, releasing: Boolean): Boolean =
            voiceInFlight || queued || speaking || test || releasing

        fun defaultTtl(p: SpeechPriority): Long = when (p) {
            SpeechPriority.ALERT -> 30_000
            SpeechPriority.EVENT -> 20_000
            SpeechPriority.ROUTINE -> 15_000
        }
    }
}
