package com.paraglidingatlas.garud.data

import kotlin.math.abs
import com.paraglidingatlas.garud.l10n.tr

/** Wave 7, 7.6: how sure a collapse-like moment is. */
enum class CollapseConfidence(val label: String) { LOW("low"), MEDIUM("medium"), HIGH("high") }

/**
 * Wave 7, 7.6 (beta): one collapse-like moment. [tMs] is the unloading, on the samples' clock. [straightAgainS] is
 * how long until the turn rate and g were back to normal (null: not within a minute of data). [hrRise] is the
 * pulse's rise over the 30 s after it, from [hrStart].
 */
data class CollapseMoment(
    val tMs: Long,
    val lowestG: Double,
    val straightAgainS: Long?,
    val hrStart: Int?,
    val hrRise: Int?,
    /** A g surge after the unloading. */
    val surge: Boolean,
    /** A sharp turn the pilot did not start (the track's turn rate jumped while not circling). */
    val turn: Boolean,
    /** How far the climb fell below the 10 s before, m/s. */
    val sinkDrop: Double,
    /** It happened while circling, where a turn says nothing: less sure. */
    val circling: Boolean,
    val confidence: CollapseConfidence
)

/** [recorded] false: this flight has no lowest-g data (recorded before Wave 7, or without an accelerometer). */
data class CollapseResult(val recorded: Boolean, val moments: List<CollapseMoment>)

/**
 * Wave 7, 7.6 (beta): finds collapse-like moments: a sudden unloading (the lowest g of a second well under 1),
 * followed within a few seconds by a surge (a g peak) or a sharp turn the pilot did not start (the GPS track's turn
 * rate jumps while no circle is in progress), together with a sink spike. Always worded as "collapse-like
 * moment", never as a collapse: the phone feels the harness, not the wing. Pure, so every case runs in tests.
 *
 * Turn rate comes from the GPS track once a second, or every 2 s in low-power mode ([Motion]); g from the
 * accelerometer's highest and lowest value each second, which the recorder keeps from Wave 7 on. Every window below
 * is in seconds and counted in samples by the flight's spacing ([Motion.count]), so it is the same length at 2 s.
 */
object Collapses {
    /** Unloading: the lowest g of a second at or below this. */
    const val UNLOAD_G = 0.5
    /** Deep unloading, for high confidence. */
    const val DEEP_G = 0.3
    /** Surge: a peak at or above this within [AFTER_S] seconds. */
    const val SURGE_G = 1.6
    /** A turn jump: the turn rate within [AFTER_S] seconds is this much above the mean of the 10 s before, °/s. */
    const val TURN_JUMP = 35.0
    /** Circling: the mean turn rate over the 15 s before is at least this, °/s (a thermal turn is about 15). */
    const val CIRCLING_TURN = 8.0
    /** Sink spike: the climb within [AFTER_S] seconds falls this far below the mean of the 10 s before, m/s. */
    const val SINK_DROP = 2.0
    const val AFTER_S = 4
    /** Straight again: two seconds in a row with the turn rate under this (or near the circling rate before) ... */
    const val STRAIGHT_TURN = 15.0
    /** ... and the g between these. */
    const val NORMAL_G_LO = 0.7
    const val NORMAL_G_HI = 1.3
    /** Moments closer than this are one. */
    const val MERGE_S = 10
    /** Not counted this close to take-off and landing (running, the flare). */
    const val EDGE_MS = 15_000L
    /** The windows before a moment: the turn and climb base, the circling check, the speed check, seconds. */
    const val BASE_S = 10
    const val CIRCLING_S = 15
    const val SPEED_S = 5
    /** The pulse's rise is read over this long after the moment, seconds. */
    const val HR_RISE_S = 30
    /** Straight again: calm for this long in a row, seconds. */
    const val CALM_S = 2

    val NOT_RECORDED: String get() = tr("Not recorded on this flight: the lowest g each second is kept from this version of Garud on.")
    val BETA: String get() = tr("Beta: a guide, you decide. The phone feels the harness, not the wing.")

    fun find(samples: List<Sample>, accel: List<AccelPeak>, events: List<FlightEvent> = emptyList()): CollapseResult =
        find(Motion.of(samples, accel), events)

    fun find(m: Motion, events: List<FlightEvent> = emptyList()): CollapseResult {
        if (!m.hasMinG) return CollapseResult(false, emptyList())
        val s = m.samples
        val takeOff = events.firstOrNull { it is FlightEvent.TakeOff }?.t
        val landing = events.lastOrNull { it is FlightEvent.Landing }?.t
        val out = ArrayList<CollapseMoment>()
        val base = m.count(BASE_S)
        val circ = m.count(CIRCLING_S)
        val speedN = m.count(SPEED_S)
        val after = m.count(AFTER_S)
        val hrN = m.count(HR_RISE_S)
        val merge = m.count(MERGE_S)
        var i = base
        while (i < m.size - 1) {
            val lo = m.minG[i]
            val t = s[i].t
            val inFlight = (takeOff == null || t >= takeOff + EDGE_MS) && (landing == null || t <= landing - EDGE_MS) &&
                s.subList(maxOf(0, i - speedN), i).map { it.speed }.average() >= 3.0
            if (lo.isNaN() || lo > UNLOAD_G || !inFlight) { i++; continue }
            val end = minOf(m.size - 1, i + after)
            val turnBefore = (i - circ until i).filter { it >= 1 }.map { abs(m.turn[it]) }.average()
            val circling = turnBefore >= CIRCLING_TURN
            val turnBase = (i - base until i).filter { it >= 1 }.map { abs(m.turn[it]) }.average()
            val turnJump = (i..end).maxOf { abs(m.turn[it]) } - turnBase
            val surge = (i..end).any { !m.peakG[it].isNaN() && m.peakG[it] >= SURGE_G }
            val climbBase = (i - base until i).map { s[it].vario.toDouble() }.average()
            val drop = climbBase - (i - 1..end).minOf { s[it].vario.toDouble() }
            val turned = !circling && turnJump >= TURN_JUMP
            if (drop < SINK_DROP || !(surge || turned)) { i++; continue }

            // Deepest unloading in the moment.
            var deepest = lo
            for (k in i..end) if (!m.minG[k].isNaN() && m.minG[k] < deepest) deepest = m.minG[k]
            val straight = straightAgain(m, i, if (circling) turnBefore else 0.0)
            val hrStart = s[i].hr ?: s.getOrNull(i - 1)?.hr
            val hrMax = s.subList(i, minOf(s.size, i + hrN + 1)).mapNotNull { it.hr }.maxOrNull()
            val rise = if (hrStart != null && hrMax != null) (hrMax - hrStart).coerceAtLeast(0) else null
            val conf = when {
                circling -> CollapseConfidence.LOW
                surge && turned && deepest <= DEEP_G -> CollapseConfidence.HIGH
                else -> CollapseConfidence.MEDIUM
            }
            out += CollapseMoment(t, deepest, straight, hrStart, rise, surge, turned, drop, circling, conf)
            i += merge
        }
        return CollapseResult(true, out)
    }

    /** Seconds from [i] until [CALM_S] seconds in a row are straight (or back to the circling rate) with normal g. */
    private fun straightAgain(m: Motion, i: Int, circlingRate: Double): Long? {
        val s = m.samples
        fun calm(k: Int): Boolean {
            val turnOk = abs(m.turn[k]) <= maxOf(STRAIGHT_TURN, circlingRate + 10)
            val hi = m.peakG[k]; val lo = m.minG[k]
            val gOk = (hi.isNaN() || hi <= NORMAL_G_HI) && (lo.isNaN() || lo >= NORMAL_G_LO)
            return turnOk && gOk
        }
        // Two samples at one a second; one at two seconds (a sample there already covers two seconds).
        val need = maxOf(1, m.count(CALM_S))
        for (k in i + 1 until m.size - need + 1) {
            if (s[k].t - s[i].t > 60_000) return null
            if ((k until k + need).all { calm(it) }) return (s[k].t - s[i].t) / 1000
        }
        return null
    }

    /** "12:41: unloaded to 0.3 g, straight again in 3 s, pulse +22". [clock] is the moment's time of day. */
    fun line(m: CollapseMoment, clock: String): String {
        val parts = ArrayList<String>()
        parts += tr("unloaded to {0} g", Manoeuvres.fmt1(m.lowestG))
        parts += m.straightAgainS?.let { tr("straight again in {0} s", it) } ?: tr("no clear recovery in the data")
        m.hrRise?.let { parts += tr("pulse +{0}", it) }
        return "$clock: " + parts.joinToString(", ")
    }

    /** What was seen, in a few words, for the detail under the line. */
    fun seen(m: CollapseMoment): String {
        val what = listOfNotNull(if (m.surge) tr("a surge") else null, if (m.turn) tr("a turn you did not start") else null).joinToString(" and ")
        return tr("Unloading, then {0}, sink {1} m/s below the moment before", what, Manoeuvres.fmt1(m.sinkDrop)) +
            (if (m.circling) tr(", while circling") else "") + tr(". Confidence {0}.", m.confidence.label)
    }
}
