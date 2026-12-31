package com.paraglidingatlas.garud.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

// Wave 7, 7.3: fear and confidence trend. Pure, for tests.

/** One real flight as the confidence trend sees it. Any of the values can be missing. */
data class FlightFeel(
    val id: String,
    val startMs: Long,
    /** The "How did it feel?" ratings (Wave 1, B4). */
    val rating: SelfRating? = null,
    /** Mean pulse in the 60 s before and after take-off, bpm. */
    val launchHr: Double? = null,
    /** Mean pulse at the flight's tensest moments in the air (Wave 1, B1), bpm. */
    val roughHr: Double? = null,
    val site: String = "",
    /**
     * The pilot's resting pulse for this flight, bpm: the morning check on the flight's day, else the one in settings;
     * null without either. The launch pulse trend is read against it (rule 1: the pilot's own baseline).
     */
    val restingHr: Double? = null
)

enum class FeelMetric(val label: String, val pulse: Boolean) {
    CONFIDENCE(tr("Confidence"), false),
    STRESS(tr("Stress"), false),
    FATIGUE(tr("Fatigue"), false),
    LAUNCH_PULSE(tr("Pulse at launch"), true),
    ROUGH_PULSE(tr("Pulse in rough air"), true)
}

enum class FeelDirection(val word: String) { UP("up"), DOWN("down"), STEADY("steady") }

/** A plain trend line over the pilot's flights, with how many flights it rests on. */
data class FeelTrend(
    val metric: FeelMetric,
    val flights: Int,
    /** The change across the flights used, from the fitted line: rating steps or bpm. */
    val change: Double,
    val direction: FeelDirection,
    val fromMs: Long,
    val text: String,
    /** "low", "medium" or "good": from the number of flights. */
    val confidence: String,
    /** Launch pulse only: the trend is of the pulse over the resting pulse, not the raw pulse. */
    val overResting: Boolean = false
) {
    /** "Low confidence · 6 flights". */
    val confidenceText: String get() = tr("{0} confidence · {1} flights", confidence.replaceFirstChar { it.uppercase() }, flights)
}

object ConfidenceTrend {
    /** Nothing is said from fewer flights than this. */
    const val MIN_FLIGHTS = 5
    /** Ratings: the trend is over the last this many rated flights. */
    const val RATING_WINDOW = 10
    /** Pulse: the trend is over the last this many flights with pulse. */
    const val PULSE_WINDOW = 30
    /** Launch pulse: this long either side of take-off. */
    const val LAUNCH_WINDOW_MS = 60_000L
    /** Fewer pulse readings than this around take-off and the flight has no launch pulse. */
    const val MIN_LAUNCH_READINGS = 20
    /** A change smaller than this (rating steps) is "steady". */
    const val RATING_STEP = 0.5
    /** A change smaller than this (bpm) is "steady". */
    const val PULSE_STEP = 3.0
    /**
     * Shown with every pulse trend (rule 2): pulse is not only nerves. The trend says nothing of where or when each
     * flight was, so the pilot weighs that.
     */
    val CONFOUNDERS: String get() = tr("Pulse also rises with altitude, cold, heat and the season, not only with nerves.")

    /** Phases of a stress moment that are not "in the air" for the rough-air pulse. */
    private val GROUND = setOf(tr("on the ground"), "take-off", "landed")

    fun value(f: FlightFeel, m: FeelMetric): Double? = when (m) {
        FeelMetric.CONFIDENCE -> f.rating?.confidence?.toDouble()
        FeelMetric.STRESS -> f.rating?.stress?.toDouble()
        FeelMetric.FATIGUE -> f.rating?.fatigue?.toDouble()
        FeelMetric.LAUNCH_PULSE -> f.launchHr
        FeelMetric.ROUGH_PULSE -> f.roughHr
    }

    /** Sample and simulated flights left out. */
    fun real(feels: List<FlightFeel>): List<FlightFeel> = feels.filter { !DemoFlights.isDemo(it.id) }

    /** The take-off time: the first take-off event, else the first fix. */
    fun takeOffT(samples: List<Sample>, events: List<FlightEvent>): Long? =
        events.firstOrNull { it is FlightEvent.TakeOff }?.t ?: samples.firstOrNull()?.t

    /** Mean pulse from 60 s before to 60 s after [takeOffMs]; null with too few readings. */
    fun launchPulse(samples: List<Sample>, takeOffMs: Long): Double? {
        val hrs = samples.filter { abs(it.t - takeOffMs) <= LAUNCH_WINDOW_MS }.mapNotNull { it.hr }
        return if (hrs.size < MIN_LAUNCH_READINGS) null else hrs.average()
    }

    /**
     * The resting pulse for a flight at [startMs]: the latest real morning check with a pulse on the same day in
     * [zone] (demo pulses left out), else [fallback] (the one in settings); null without either or out of range.
     */
    fun restingFor(startMs: Long, checks: List<ReadinessCheck>, fallback: Int?, zone: TimeZone = TimeZone.getDefault()): Double? {
        fun dayOf(ms: Long) = Calendar.getInstance(zone).apply { timeInMillis = ms }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }
        val d = dayOf(startMs)
        val same = checks.filter { !it.sampleBody && it.pulse != null && it.pulse in 30..120 && dayOf(it.timeMs) == d }
            .maxByOrNull { it.timeMs }?.pulse
        return (same ?: fallback?.takeIf { it in 30..120 })?.toDouble()
    }

    /** Launch pulse above the pilot's resting pulse; null without either. */
    fun aboveResting(launchHr: Double?, restingHr: Int?): Int? =
        if (launchHr == null || restingHr == null || restingHr !in 30..120) null else (launchHr - restingHr).roundToInt()

    /** Mean pulse at the tensest moments in the air (ground and take-off moments left out). */
    fun roughAirPulse(moments: List<StressMoment>): Double? =
        moments.filter { it.phase !in GROUND && it.hr > 0 }.takeIf { it.isNotEmpty() }?.map { it.hr }?.average()

    /** Number of flights with a value for [m], real flights only. */
    fun count(feels: List<FlightFeel>, m: FeelMetric): Int = real(feels).count { value(it, m) != null }

    fun confidenceLabel(n: Int): String = when {
        n < 10 -> "low"
        n < 20 -> "medium"
        else -> "good"
    }

    /** Least-squares slope of [ys] against 0, 1, 2 ... */
    fun slope(ys: List<Double>): Double {
        val n = ys.size
        if (n < 2) return 0.0
        val mx = (n - 1) / 2.0
        val my = ys.average()
        var num = 0.0
        var den = 0.0
        ys.forEachIndexed { i, y -> num += (i - mx) * (y - my); den += (i - mx) * (i - mx) }
        return if (den == 0.0) 0.0 else num / den
    }

    /**
     * The trend of [m] over the pilot's real flights, oldest to newest in flight order; null from fewer than
     * [MIN_FLIGHTS]. "Confidence up over the last 10 flights", "Pulse at launch down 12 bpm since October".
     */
    fun trend(feels: List<FlightFeel>, m: FeelMetric, zone: TimeZone = TimeZone.getDefault()): FeelTrend? {
        val pts = real(feels).mapNotNull { f -> value(f, m)?.let { f.startMs to it } }.sortedBy { it.first }
        // Launch pulse is read over each flight's resting pulse when enough flights have one: a pulse that is high
        // because the pilot's resting pulse is high that day is not more nerves.
        val over = if (m == FeelMetric.LAUNCH_PULSE) real(feels).mapNotNull { f ->
            val l = f.launchHr; val r = f.restingHr
            if (l != null && r != null) f.startMs to (l - r) else null
        }.sortedBy { it.first }.takeLast(PULSE_WINDOW) else emptyList()
        val overResting = over.size >= MIN_FLIGHTS
        val used = if (overResting) over else pts.takeLast(if (m.pulse) PULSE_WINDOW else RATING_WINDOW)
        if (used.size < MIN_FLIGHTS) return null
        val change = slope(used.map { it.second }) * (used.size - 1)
        val step = if (m.pulse) PULSE_STEP else RATING_STEP
        val dir = when {
            change >= step -> FeelDirection.UP
            change <= -step -> FeelDirection.DOWN
            else -> FeelDirection.STEADY
        }
        val from = used.first().first
        val text = if (m.pulse) {
            val by = if (dir == FeelDirection.STEADY) "steady" else "${dir.word} ${abs(change).roundToInt()} bpm"
            "${m.label}${if (overResting) tr(" over resting") else ""} $by since ${monthText(from, used.last().first, zone)}"
        } else tr("{0} {1} over the last {2} flights", m.label, dir.word, used.size)
        return FeelTrend(m, used.size, change, dir, from, text, confidenceLabel(used.size), overResting)
    }

    /** "October", or "October 2025" when [fromMs] is in an earlier year than [toMs]. */
    fun monthText(fromMs: Long, toMs: Long, zone: TimeZone = TimeZone.getDefault()): String {
        fun year(ms: Long) = Calendar.getInstance(zone).apply { timeInMillis = ms }.get(Calendar.YEAR)
        val pattern = if (year(fromMs) == year(toMs)) "MMMM" else tr("MMMM yyyy")
        return SimpleDateFormat(pattern, com.paraglidingatlas.garud.data.Lang.locale).apply { timeZone = zone }.format(Date(fromMs))
    }

    /** "3 of 5 rated flights so far": shown instead of a trend until there are enough. */
    fun notYet(feels: List<FlightFeel>, m: FeelMetric): String {
        val n = count(feels, m)
        val what = if (m.pulse) tr("flights with pulse") else tr("rated flights")
        return tr("{0}: {1} of {2} {3} so far", m.label, n, MIN_FLIGHTS, what)
    }

    /** Mean of [m] over [feels]; null when none has it. */
    fun mean(feels: List<FlightFeel>, m: FeelMetric): Double? =
        feels.mapNotNull { value(it, m) }.takeIf { it.isNotEmpty() }?.average()

    /**
     * Invented flights for demo mode only, so the screen can be seen before there are real ones. Their ids start
     * with the sample prefix, so [real] and every trend leave them out unless asked for.
     */
    fun sampleFeels(nowMs: Long): List<FlightFeel> = (0 until 14).map { i ->
        val day = 86_400_000L
        val t = nowMs - (14 - i) * 9 * day
        val conf = (2 + i / 4).coerceAtMost(5)
        val stress = (4 - i / 5).coerceAtLeast(1)
        FlightFeel(
            id = "${DemoFlights.PREFIX}feel-$i", startMs = t,
            rating = SelfRating(stress, conf, if (i % 3 == 0) 3 else 2),
            launchHr = 128.0 - i * 1.2 + (i % 3) * 2, roughHr = 141.0 - i * 0.9 + (i % 2) * 3,
            site = tr("Sample site"), restingHr = 58.0 + (i % 2)
        )
    }

    /** The trend over sample flights (demo mode): [trend] with the sample filter off. */
    fun sampleTrend(feels: List<FlightFeel>, m: FeelMetric, zone: TimeZone = TimeZone.getDefault()): FeelTrend? =
        trend(feels.map { it.copy(id = it.id.removePrefix(DemoFlights.PREFIX)) }, m, zone)
}
