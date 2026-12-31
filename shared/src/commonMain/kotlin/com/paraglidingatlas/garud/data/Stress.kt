package com.paraglidingatlas.garud.data

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

/** Where the calm pulse used for the stress index came from. */
enum class BaselineSource { RESTING, PAST_FLIGHTS, THIS_FLIGHT }

data class StressBaseline(val bpm: Double, val source: BaselineSource, val flights: Int = 0)

enum class StressConfidence(val label: String) { LOW("low"), MEDIUM("medium") }

/** One of the tensest moments of a flight. [level] is the smoothed stress index, 0 to 1. */
data class StressMoment(
    val index: Int, val tMs: Long, val elapsedS: Long, val level: Double,
    val hr: Int, val altM: Double, val phase: String
)

data class StressResult(
    val baseline: StressBaseline,
    val maxHr: Int,
    /** Smoothed stress index per sample, 0 to 1; null where there was no pulse. */
    val index: List<Double?>,
    val moments: List<StressMoment>,
    /** Seconds with the index above [Stress.TENSE]. */
    val tenseS: Long,
    val peak: Double,
    /** Share of the samples that carry a pulse. */
    val coverage: Double,
    val confidence: StressConfidence,
    /** Stress from pulse on the same 1 to 5 scale as the pilot's own rating. */
    val measured: Int
) {
    val tenseMin: Int get() = (tenseS / 60.0).roundToInt()
}

/**
 * Stress from pulse, against the pilot's own calm pulse (brief section 6, rules 1, 2 and 4). Pure.
 *
 * index = (pulse - baseline) / (max pulse - baseline), clamped to 0..1 and smoothed over 15 s.
 * Climbing high raises the pulse on its own, so above 2 500 m a small term is taken off first:
 * about 1 bpm per 300 m. That figure is an estimate, not measured for this pilot.
 * This describes the pulse only; it is not a health measure.
 */
object Stress {
    const val TENSE = 0.6
    const val SMOOTH_S = 15
    const val ALT_FREE_M = 2500.0
    const val M_PER_BPM = 300.0
    /** Fewer pulse samples than this and there is nothing to say. */
    const val MIN_PULSE = 60
    /** Past flights need at least this many pulse samples between them to give a baseline. */
    const val MIN_PAST_PULSE = 600

    /** The [p]th percentile (0 to 100) by nearest rank; null for no values. */
    fun percentile(values: List<Int>, p: Double): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val rank = ceil(p / 100.0 * sorted.size).toInt().coerceIn(1, sorted.size)
        return sorted[rank - 1].toDouble()
    }

    /**
     * Resting pulse from settings if set, else the 10th percentile of pulse over the past flights
     * (each list one flight's pulses), else this flight's own 10th percentile.
     */
    fun baseline(restingHr: Int?, past: List<List<Int>>, own: List<Int>): StressBaseline? {
        if (restingHr != null && restingHr in 30..120) return StressBaseline(restingHr.toDouble(), BaselineSource.RESTING)
        val used = past.filter { it.isNotEmpty() }
        val pooled = used.flatten()
        if (pooled.size >= MIN_PAST_PULSE) return StressBaseline(percentile(pooled, 10.0)!!, BaselineSource.PAST_FLIGHTS, used.size)
        return percentile(own, 10.0)?.let { StressBaseline(it, BaselineSource.THIS_FLIGHT) }
    }

    /** Max pulse from settings, else 220 minus age, else 190. */
    fun maxPulse(maxHr: Int?, birthYear: Int?, year: Int): Int = when {
        maxHr != null && maxHr in 120..240 -> maxHr
        birthYear != null && year - birthYear in 12..100 -> 220 - (year - birthYear)
        else -> 190
    }

    /** The beats per minute taken off for height alone. */
    fun altitudeCorrection(altM: Double): Double = if (altM > ALT_FREE_M) (altM - ALT_FREE_M) / M_PER_BPM else 0.0

    /** The raw index for one pulse reading. */
    fun raw(hr: Int, altM: Double, baseline: Double, maxHr: Int): Double {
        val span = (maxHr - baseline).coerceAtLeast(20.0)
        return ((hr - altitudeCorrection(altM) - baseline) / span).coerceIn(0.0, 1.0)
    }

    /** The smoothed index for every sample; null where there was no pulse. */
    fun index(samples: List<Sample>, baseline: Double, maxHr: Int): List<Double?> {
        val raw = samples.map { s -> s.hr?.let { raw(it, s.gpsAlt, baseline, maxHr) } }
        val half = SMOOTH_S / 2
        return raw.indices.map { i ->
            if (raw[i] == null) null
            else {
                var sum = 0.0; var n = 0
                for (k in maxOf(0, i - half)..minOf(raw.lastIndex, i + half)) raw[k]?.let { sum += it; n++ }
                sum / n
            }
        }
    }

    /**
     * The [n] highest local peaks of [index], each at least [spacingS] seconds from any other chosen.
     * A peak is the highest point within half the spacing either side; flat zero stretches give none.
     */
    fun peaks(samples: List<Sample>, index: List<Double?>, n: Int = 5, spacingS: Long = 60): List<Int> {
        val halfMs = spacingS * 500
        val candidates = ArrayList<Int>()
        var lo = 0
        var hi = 0
        // A queue-free scan is plenty for a few hours of 1 Hz samples: check the window around each point.
        for (i in index.indices) {
            val v = index[i] ?: continue
            if (v <= 0.0) continue
            val t = samples[i].t
            while (samples[lo].t < t - halfMs) lo++
            if (hi < i) hi = i
            while (hi + 1 < samples.size && samples[hi + 1].t <= t + halfMs) hi++
            var top = true
            for (k in lo..hi) {
                val w = index[k] ?: continue
                // Ties: only the first of equal values counts, so a plateau gives one peak.
                if (w > v || (w == v && k < i)) { top = false; break }
            }
            if (top) candidates.add(i)
        }
        candidates.sortByDescending { index[it] }
        val chosen = ArrayList<Int>()
        for (c in candidates) {
            if (chosen.size == n) break
            if (chosen.all { abs(samples[it].t - samples[c].t) >= spacingS * 1000 }) chosen.add(c)
        }
        return chosen
    }

    /** What the pilot was doing at sample [i]: from the recorded events when there are any, else from climb. */
    fun phaseAt(samples: List<Sample>, events: List<FlightEvent>, i: Int): String {
        val t = samples[i].t
        val takeOff = events.firstOrNull { it is FlightEvent.TakeOff }?.t ?: samples.first().t
        // No landing found (the recording often stops first): the last fix stands in for it.
        val landing = events.lastOrNull { it is FlightEvent.Landing }?.t ?: samples.last().t
        if (t < takeOff) return tr("on the ground")
        if (t < takeOff + 60_000) return "take-off"
        if (t > landing) return "landed"
        if (t >= landing - 180_000) return tr("landing approach")
        if (events.isNotEmpty()) {
            val last = events.lastOrNull { it.t <= t && (it is FlightEvent.ThermalEntered || it is FlightEvent.ThermalLeft) }
            return if (last is FlightEvent.ThermalEntered) "climbing" else "gliding"
        }
        val near = (maxOf(0, i - 10)..minOf(samples.lastIndex, i + 10)).map { samples[it].vario }
        return if (near.average() > 0.3) "climbing" else "gliding"
    }

    /** Stress from pulse on a 1 to 5 scale: from the share of time above [TENSE] and the highest point. */
    fun measuredLevel(tenseShare: Double, peak: Double): Int {
        val share = when {
            tenseShare < 0.02 -> 1
            tenseShare < 0.08 -> 2
            tenseShare < 0.20 -> 3
            tenseShare < 0.40 -> 4
            else -> 5
        }
        val top = when {
            peak < 0.4 -> 1
            peak < 0.6 -> 2
            peak < 0.75 -> 3
            peak < 0.9 -> 4
            else -> 5
        }
        // A short spike counts, but less than a long tense stretch.
        return maxOf(share, top - 1).coerceIn(1, 5)
    }

    /** Self-awareness gap: the pilot's rating minus the pulse's. Positive means it felt worse than the pulse showed. */
    fun gap(rated: Int, measured: Int): Int = rated - measured

    /** A rating "matches" when it is within one step of the pulse. */
    fun matches(rated: Int, measured: Int): Boolean = abs(gap(rated, measured)) <= 1

    /** (matching, total) over pairs of (rated, measured), newest first, at most [last] of them. */
    fun matching(pairs: List<Pair<Int, Int>>, last: Int = 8): Pair<Int, Int> {
        val used = pairs.take(last)
        return used.count { matches(it.first, it.second) } to used.size
    }

    /**
     * The whole analysis of one flight, or null with too little pulse. [past] holds the pulses of up to
     * ten earlier real flights; pass none for a sample or simulated flight.
     */
    fun analyse(
        flight: Flight, restingHr: Int?, maxHr: Int?, birthYear: Int?, year: Int,
        past: List<List<Int>> = emptyList()
    ): StressResult? {
        val s = flight.samples
        val own = s.mapNotNull { it.hr }
        if (own.size < MIN_PULSE) return null
        val base = baseline(restingHr, past, own) ?: return null
        val top = maxPulse(maxHr, birthYear, year)
        val idx = index(s, base.bpm, top)
        var tenseMs = 0L
        for (i in s.indices) {
            val v = idx[i] ?: continue
            if (v > TENSE) tenseMs += if (i < s.lastIndex) (s[i + 1].t - s[i].t).coerceIn(0, 5000) else 1000
        }
        val durMs = (s.last().t - s.first().t).coerceAtLeast(1000)
        val peak = idx.filterNotNull().maxOrNull() ?: 0.0
        val coverage = own.size.toDouble() / s.size
        val confidence = when {
            coverage < 0.8 -> StressConfidence.LOW
            base.source == BaselineSource.RESTING -> StressConfidence.MEDIUM
            base.source == BaselineSource.PAST_FLIGHTS && base.flights >= 3 -> StressConfidence.MEDIUM
            else -> StressConfidence.LOW
        }
        val moments = peaks(s, idx).map { i ->
            StressMoment(i, s[i].t, (s[i].t - s.first().t) / 1000, idx[i]!!, s[i].hr ?: 0, s[i].gpsAlt, phaseAt(s, flight.events, i))
        }
        return StressResult(
            base, top, idx, moments, tenseMs / 1000, peak, coverage, confidence,
            measuredLevel(tenseMs.toDouble() / durMs, peak)
        )
    }

    /** Text for where the baseline came from. */
    fun baselineText(b: StressBaseline): String = when (b.source) {
        BaselineSource.RESTING -> tr("baseline: your resting pulse in settings")
        BaselineSource.PAST_FLIGHTS -> trn(b.flights, "baseline: your last {0} flight", "baseline: your last {0} flights", b.flights)
        BaselineSource.THIS_FLIGHT -> tr("baseline: this flight only")
    }
}

/** The "How did it feel?" check after landing, and how it compares with the pulse. Pure. */
object FeelCheck {
    /** Ask within this long after landing; older flights are not prompted. */
    const val ASK_WITHIN_MS = 12L * 3600 * 1000

    fun shouldAsk(nowMs: Long, endMs: Long, rated: Boolean, skipped: Boolean): Boolean =
        !rated && !skipped && nowMs >= endMs && nowMs - endMs <= ASK_WITHIN_MS

    /** "You rated stress 2 of 5. Your pulse said 4 of 5 (tense for 12 min)." */
    fun comparison(rated: Int, measured: Int, tenseMin: Int): String {
        val tense = if (tenseMin <= 0) tr("no tense stretch") else tr("tense for {0} min", tenseMin)
        return tr("You rated stress {0} of 5. Your pulse said {1} of 5 ({2}).", rated, measured, tense)
    }

    /** One line on what the gap means, without judging it. */
    fun gapText(rated: Int, measured: Int): String {
        val g = Stress.gap(rated, measured)
        return when {
            g == 0 -> tr("Your feeling and your pulse agree.")
            abs(g) == 1 -> tr("Close: one step apart.")
            g > 0 -> tr("It felt more stressful than your pulse showed.")
            else -> tr("Your pulse ran higher than it felt.")
        }
    }

    /** Shown once there are at least three rated flights with pulse; null before. */
    fun matchLine(matching: Int, total: Int): String? =
        if (total < 3) null else tr("Your ratings match your pulse on {0} of the last {1} flights.", matching, total)
}
