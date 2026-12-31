package com.paraglidingatlas.garud.data

import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

// Wave 8, 8.2: the end-of-tour report. Made on the pilot's own phone from the flights that carry the tour's tag
// (FlightFiles.readTour); nothing is fetched and nothing leaves the phone unless the pilot shares it. Pure.

/** One flight of the tour as the report needs it. [measured] is stress from pulse, 1 (calm) to 5, null without a strap. */
data class TourFlightLine(
    val id: String, val startMs: Long, val durationS: Long, val distanceKm: Float, val maxAltM: Int, val maxClimb: Float,
    val site: String? = null, val measured: Int? = null, val tenseMin: Int? = null, val rated: SelfRating? = null
)

/** How the pulse-based stress moved from the first flights of the tour to the last. */
data class StressProgress(val firstAvg: Double, val lastAvg: Double, val flights: Int) {
    /** -1 calmer, 0 about the same, +1 tenser. Half a step on the 1 to 5 scale counts as a change. */
    val trend: Int get() = when {
        lastAvg <= firstAvg - 0.5 -> -1
        lastAvg >= firstAvg + 0.5 -> 1
        else -> 0
    }
}

/** The flight to remember and why. */
data class TourBest(val line: TourFlightLine, val kind: Kind) {
    enum class Kind { FURTHEST, LONGEST, HIGHEST }
}

data class TourReport(
    val tag: TourTag,
    /** Oldest first. */
    val flights: List<TourFlightLine>,
    val airtimeS: Long, val distanceKm: Double, val days: Int, val maxAltM: Int, val bestClimb: Float,
    val stress: StressProgress?, val confidence: Pair<Int, Int>?, val best: TourBest?
)

object TourReports {
    /** A flight of at least this far is remembered for its distance; shorter tours for their longest flight. */
    const val FAR_KM = 10f
    private const val DAY_MS = 86_400_000L

    /** The tours in [tags] (flight id to its tag), the one flown last first, each with its number of flights. */
    fun tours(flights: List<FlightSummary>, tags: Map<String, TourTag>): List<Pair<TourTag, Int>> =
        flights.filter { tags[it.id] != null }.groupBy { tags.getValue(it.id).code }
            .map { (_, list) -> Triple(tags.getValue(list.maxBy { it.startMs }.id), list.size, list.maxOf { it.startMs }) }
            .sortedByDescending { it.third }.map { it.first to it.second }

    /** The report of the tour [tag] from its flights, in any order. [zoneOffsetMs] turns flight times into local days. */
    fun build(tag: TourTag, lines: List<TourFlightLine>, zoneOffsetMs: Long = 0): TourReport {
        val f = lines.sortedBy { it.startMs }
        return TourReport(
            tag = tag, flights = f,
            airtimeS = f.sumOf { it.durationS }, distanceKm = f.sumOf { it.distanceKm.toDouble() },
            days = f.map { (it.startMs + zoneOffsetMs).floorDiv(DAY_MS) }.distinct().size,
            maxAltM = f.maxOfOrNull { it.maxAltM } ?: 0, bestClimb = f.maxOfOrNull { it.maxClimb } ?: 0f,
            stress = stressProgress(f), confidence = confidence(f), best = best(f)
        )
    }

    /**
     * Stress from pulse in the first half of the tour's flights against the second half. Needs at least two flights
     * with a pulse; with an odd number the middle flight belongs to neither half.
     */
    fun stressProgress(sorted: List<TourFlightLine>): StressProgress? {
        val m = sorted.mapNotNull { it.measured }
        if (m.size < 2) return null
        val half = m.size / 2
        return StressProgress(m.take(half).average(), m.takeLast(half).average(), m.size)
    }

    /** The pilot's own confidence rating (1 to 5) on the first and the last rated flight, when there are two. */
    fun confidence(sorted: List<TourFlightLine>): Pair<Int, Int>? {
        val r = sorted.mapNotNull { it.rated?.confidence }
        return if (r.size < 2) null else r.first() to r.last()
    }

    fun best(sorted: List<TourFlightLine>): TourBest? {
        if (sorted.isEmpty()) return null
        val far = sorted.maxBy { it.distanceKm }
        if (far.distanceKm >= FAR_KM) return TourBest(far, TourBest.Kind.FURTHEST)
        val long = sorted.maxBy { it.durationS }
        if (long.durationS >= 20 * 60) return TourBest(long, TourBest.Kind.LONGEST)
        return TourBest(sorted.maxBy { it.maxAltM }, TourBest.Kind.HIGHEST)
    }

    /** "3 h 05 min" or "42 min". */
    fun airtime(seconds: Long): String {
        val min = (seconds / 60.0).roundToInt()
        return if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)} min" else "$min min"
    }

    /** One line on how the stress moved, in words that claim no more than the pulse shows. */
    fun stressLine(p: StressProgress): String = when (p.trend) {
        -1 -> tr("Your pulse was calmer on the later flights than on the first ones.")
        1 -> tr("Your pulse ran higher on the later flights than on the first ones.")
        else -> tr("Your pulse stayed at about the same level through the tour.")
    }

    /**
     * The message a pilot sends the guide: their words, and whether they may be published. Blank words give null.
     * The pilot's name is first name only when [mayPublish], as that is what would be shown.
     */
    fun testimonial(words: String, pilotName: String, groupName: String, mayPublish: Boolean): String? {
        val w = words.trim()
        if (w.isEmpty()) return null
        val name = pilotName.trim().ifEmpty { tr("A pilot") }
        return buildString {
            append(tr("About the tour")).append(if (groupName.isBlank()) "" else " \"${groupName.trim()}\"").append(":\n\n")
            append(w).append("\n\n— ").append(name).append("\n\n")
            append(if (mayPublish) tr("You may publish this with my first name.") else tr("Please keep this private; do not publish it."))
        }
    }

    /** The message a guide sends the group at the end of the tour. */
    fun askGroup(groupName: String): String =
        tr("The tour{0} is over. Thank you for flying with me. ", if (groupName.isBlank()) "" else " \"${groupName.trim()}\"") +
            tr("In Garud, open Tour, then My tour report: your flights, your progress and your best flight are there, ") +
            tr("and you can send me a few words on how it was.")

    /** An invented tour for demo mode: six flights over five days in the Kerio Valley, getting longer and calmer. */
    fun sample(nowMs: Long): TourReport {
        val day0 = nowMs - 6 * DAY_MS
        fun line(n: Int, day: Int, min: Int, km: Float, alt: Int, climb: Float, measured: Int, conf: Int) = TourFlightLine(
            "demo-tour-$n", day0 + day * DAY_MS + 10 * 3_600_000L, min * 60L, km, alt, climb, tr("Kerio View"),
            measured, tenseMin = (min * (measured - 1) / 12), rated = SelfRating(stress = measured, confidence = conf, fatigue = 2)
        )
        return build(TourTag("SAMPLE", tr("Kerio Valley, sample tour"), TourRole.PILOT, sample = true), listOf(
            line(1, 0, 18, 3.2f, 2480, 2.1f, 4, 2), line(2, 1, 34, 7.5f, 2710, 2.8f, 4, 3), line(3, 2, 52, 14.0f, 2950, 3.4f, 3, 3),
            line(4, 2, 25, 5.1f, 2600, 2.2f, 3, 3), line(5, 3, 96, 31.4f, 3320, 4.1f, 2, 4), line(6, 4, 74, 22.8f, 3180, 3.6f, 2, 4)
        ))
    }
}
