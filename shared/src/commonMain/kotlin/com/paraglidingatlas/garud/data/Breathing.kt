package com.paraglidingatlas.garud.data

import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** Paced breathing: 4 s in, 4 s hold, 6 s out. Pure timing, so it can be tested. */
enum class BreathPhase(val word: String) { IN(tr("Breathe in")), HOLD(tr("Hold")), OUT(tr("Breathe out")) }

data class BreathFrame(
    val phase: BreathPhase,
    /** Whole seconds left in this phase, counting down: 4, 3, 2, 1. */
    val count: Int,
    /** 0 to 1 through this phase. */
    val progress: Float,
    /** Circle size, [BreathingTimer.SMALL] (empty) to 1 (full). */
    val scale: Float,
    /** Breath number, from 1. */
    val round: Int,
    val remainingMs: Long,
    val done: Boolean
)

class BreathingTimer(minutes: Int, val inS: Int = 4, val holdS: Int = 4, val outS: Int = 6) {
    val cycleMs = (inS + holdS + outS) * 1000L

    /** Whole breaths closest to the chosen minutes, so the routine always ends on a full breath out. */
    val rounds: Int = (minutes * 60_000.0 / cycleMs).roundToInt().coerceAtLeast(1)
    val totalMs: Long = rounds * cycleMs

    fun at(elapsedMs: Long): BreathFrame {
        if (elapsedMs >= totalMs) return BreathFrame(BreathPhase.OUT, 0, 1f, SMALL, rounds, 0, true)
        val e = elapsedMs.coerceAtLeast(0)
        val round = (e / cycleMs).toInt() + 1
        val t = e % cycleMs
        val (phase, start, len) = when {
            t < inS * 1000L -> Triple(BreathPhase.IN, 0L, inS * 1000L)
            t < (inS + holdS) * 1000L -> Triple(BreathPhase.HOLD, inS * 1000L, holdS * 1000L)
            else -> Triple(BreathPhase.OUT, (inS + holdS) * 1000L, outS * 1000L)
        }
        val into = t - start
        val p = into.toFloat() / len
        val count = ((len - into + 999) / 1000).toInt()
        val eased = ease(p)
        val scale = when (phase) {
            BreathPhase.IN -> SMALL + (1 - SMALL) * eased
            BreathPhase.HOLD -> 1f
            BreathPhase.OUT -> 1 - (1 - SMALL) * eased
        }
        return BreathFrame(phase, count, p, scale, round, totalMs - e, false)
    }

    /** True when a new phase (or the end) starts between [fromMs] (exclusive) and [toMs] (inclusive). */
    fun phaseChanged(fromMs: Long, toMs: Long): Boolean {
        if (toMs <= fromMs) return false
        val a = at(fromMs)
        val b = at(toMs)
        return a.phase != b.phase || a.round != b.round || a.done != b.done
    }

    companion object {
        const val SMALL = 0.45f
        val CHOICES = listOf(2, 3, 5)
        private fun ease(p: Float): Float = (0.5 - 0.5 * kotlin.math.cos(kotlin.math.PI * p.coerceIn(0f, 1f))).toFloat()
    }
}
