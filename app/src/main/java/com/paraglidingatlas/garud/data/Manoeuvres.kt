package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.sqrt
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 7, 7.5: the SIV and manoeuvre log. The tag model, the numbers worked out for a tag from the flight's data,
 * and the suggestions found by themselves where the data is clear (spiral dive, big ears, reserve throw). Pure, so
 * every rule runs in tests. The pilot confirms or removes each suggestion; nothing is logged without him.
 */
enum class ManoeuvreType(val key: String, val label: String) {
    BIG_EARS("big_ears", tr("Big ears")),
    B_STALL("b_stall", "B-stall"),
    SPIRAL("spiral", tr("Spiral dive")),
    WINGOVER("wingover", tr("Wingover")),
    ASYMMETRIC("asym_collapse", tr("Asymmetric collapse")),
    FRONTAL("frontal_collapse", tr("Frontal collapse")),
    FULL_STALL("full_stall", tr("Full stall")),
    SPIN("spin", tr("Spin")),
    ACCELERATED("accel_collapse", tr("Accelerated collapse")),
    RESERVE("reserve", tr("Reserve throw")),
    OTHER("other", tr("Other"));

    companion object {
        /** Null for a key this version does not know (a later version's tag): such tags are kept but not shown. */
        fun of(key: String): ManoeuvreType? = entries.firstOrNull { it.key == key }
    }
}

/**
 * One logged manoeuvre: what, from [startMs] to [endMs] on the samples' clock (epoch ms), the pilot's [note]
 * (for "Other" or anything else), and whether it came from a confirmed suggestion ([found]).
 */
data class ManoeuvreTag(
    val type: ManoeuvreType, val startMs: Long, val endMs: Long, val note: String = "", val found: Boolean = false
) {
    val durationS: Long get() = ((endMs - startMs) / 1000).coerceAtLeast(0)
    /** The label shown: the type, or the note for "Other". */
    val title: String get() = if (type == ManoeuvreType.OTHER && note.isNotBlank()) note.trim() else type.label
}

/** A manoeuvre found in the data, offered for the pilot to confirm or remove. [why] says what was seen. */
data class ManoeuvreSuggestion(val type: ManoeuvreType, val startMs: Long, val endMs: Long, val why: String) {
    /** Stable for the same flight, so a removed suggestion stays removed. */
    val key: String get() = "${type.key}@$startMs"
    fun toTag() = ManoeuvreTag(type, startMs, endMs, found = true)
}

/** What is kept for one flight in its folder ([ManoeuvreStore.FILE]). */
data class FlightManoeuvres(
    val tags: List<ManoeuvreTag> = emptyList(),
    /** Keys of suggestions the pilot removed. */
    val dismissed: Set<String> = emptySet(),
    /** The flight was part of an SIV course. */
    val sivCourse: Boolean = false
)

/** The numbers of one tag, from the flight's data. Null where that data was not recorded. */
data class ManoeuvreNumbers(
    val durationS: Long,
    val peakG: Double?, val avgG: Double?,
    /** Sink as a positive number, m/s. */
    val maxSinkMs: Double?, val avgSinkMs: Double?,
    val hrStart: Int?, val hrPeak: Int?,
    /** Seconds from the start until the pulse was back within 10 bpm of the start; null if not within the data. */
    val hrBackS: Long?
)

/**
 * The flight's motion, one value per sample: the track's turn rate (degrees a second, + to the right, from the GPS
 * track since the phone has no gyroscope data in the file), and the highest and lowest g since the sample before
 * (every accelerometer second up to this sample's, so a fix every 2 s in low-power mode loses none; NaN where the
 * accelerometer gave nothing, or for the lowest g on flights recorded before Wave 7). [stepS]: the usual time between
 * samples, seconds (1, or 2 in low-power mode), so rules written in seconds can count samples with [count].
 */
class Motion(
    val samples: List<Sample>, val turn: DoubleArray, val peakG: DoubleArray, val minG: DoubleArray,
    val stepS: Double = stepOf(samples)
) {
    val size get() = samples.size
    val hasG: Boolean get() = peakG.any { !it.isNaN() }
    val hasMinG: Boolean get() = minG.any { !it.isNaN() }

    /** How many samples cover [seconds] at this flight's spacing; at least 1. */
    fun count(seconds: Int): Int = maxOf(1, Math.round(seconds / stepS).toInt())

    /** The real length of the stretch [r] in seconds: first to last sample plus one sample's time. */
    fun seconds(r: IntRange): Long = Math.round((samples[r.last].t - samples[r.first].t) / 1000.0 + stepS)

    companion object {
        /** Accelerometer seconds further back than this from a sample are not given to it (a gap in the GPS). */
        const val MAX_SPAN_S = 5L

        /** The median time between samples, seconds, held between 1 and 10 (1 for under two samples). */
        fun stepOf(samples: List<Sample>): Double {
            if (samples.size < 2) return 1.0
            val d = DoubleArray(samples.size - 1) { (samples[it + 1].t - samples[it].t) / 1000.0 }
            d.sort()
            return d[d.size / 2].coerceIn(1.0, 10.0)
        }

        fun of(samples: List<Sample>, accel: List<AccelPeak>): Motion {
            val n = samples.size
            val turn = DoubleArray(n)
            val peak = DoubleArray(n) { Double.NaN }
            val low = DoubleArray(n) { Double.NaN }
            var bearing: Double? = null
            for (i in 1 until n) {
                val a = samples[i - 1]; val b = samples[i]
                if (Stats.haversine(a.lat, a.lon, b.lat, b.lon) > 2.0) {
                    val nb = WindEstimator.bearing(a.lat, a.lon, b.lat, b.lon)
                    val prev = bearing
                    if (prev != null) {
                        val dt = ((b.t - a.t) / 1000.0).coerceAtLeast(1.0)
                        turn[i] = wrap(nb - prev) / dt
                    }
                    bearing = nb
                }
            }
            if (accel.isNotEmpty()) {
                val bySecond = HashMap<Long, AccelPeak>(accel.size * 2)
                for (p in accel) bySecond[Math.floorDiv(p.t, 1000L)] = p
                var prevSec = Long.MIN_VALUE
                for (i in 0 until n) {
                    val sec = Math.floorDiv(samples[i].t, 1000L)
                    // Every accelerometer second since the sample before, this one's included.
                    val from = if (prevSec == Long.MIN_VALUE) sec else maxOf(prevSec + 1, sec - MAX_SPAN_S)
                    prevSec = maxOf(prevSec, sec)
                    var hi = Double.NaN
                    var lo = Double.NaN
                    for (k in from..sec) {
                        val p = bySecond[k] ?: continue
                        val g = p.g.toDouble(); val m = p.minG.toDouble()
                        if (!g.isNaN() && (hi.isNaN() || g > hi)) hi = g
                        if (!m.isNaN() && (lo.isNaN() || m < lo)) lo = m
                    }
                    peak[i] = hi
                    low[i] = lo
                }
            }
            return Motion(samples, turn, peak, low)
        }

        /** An angle difference brought into -180 to 180 degrees. */
        fun wrap(d: Double): Double {
            var x = d % 360.0
            if (x > 180) x -= 360
            if (x < -180) x += 360
            return x
        }
    }
}

object Manoeuvres {

    // All durations here are seconds; they are turned into samples by the flight's spacing ([Motion.count]).

    // Spiral dive: a sustained turn with high sink and raised g.
    /** Sink at or beyond this, m/s, every sample (one-sample gaps allowed). */
    const val SPIRAL_SINK = 8.0
    const val SPIRAL_MIN_S = 10
    /** Mean turn rate over the stretch, degrees a second (a spiral turns a full circle in 3 to 6 s). */
    const val SPIRAL_TURN = 30.0
    /** Median of the per-second peak g over the stretch, when the accelerometer was recorded. */
    const val SPIRAL_G = 1.6

    // Big ears: steady sink of 2.5 to 5 m/s at normal speed, no turning, for 20 s or more.
    const val EARS_SINK_LO = 2.5
    const val EARS_SINK_HI = 5.0
    /** Each second may sit a little outside the band; the mean must be inside it. */
    const val EARS_SINK_SLACK = 0.6
    const val EARS_MIN_SPEED = 6.0
    const val EARS_MAX_SPEED = 20.0
    /** Each second's turn rate, and the stretch's mean, degrees a second. */
    const val EARS_TURN_EACH = 12.0
    const val EARS_TURN_MEAN = 6.0
    /** Steady: the sink's standard deviation over the stretch, m/s. */
    const val EARS_SINK_SD = 0.7
    const val EARS_MIN_S = 20

    // Reserve throw: a sharp event, then a long steady descent at 4 to 6 m/s with almost no forward speed.
    const val RESERVE_SINK_LO = 4.0
    const val RESERVE_SINK_HI = 6.0
    const val RESERVE_SINK_SLACK = 1.0
    /** Ground speed under a reserve is the wind's drift only. */
    const val RESERVE_MAX_SPEED = 5.0
    const val RESERVE_MIN_S = 30
    /** The sharp event: in the 20 s before the descent (or its first 5 s), a peak this high, or sink or turning this hard. */
    const val RESERVE_EVENT_G = 2.0
    const val RESERVE_EVENT_SINK = 8.0
    const val RESERVE_EVENT_TURN = 60.0

    /** Suggestions over a whole flight, in time order. Runs over the track once per rule; call off the main thread. */
    fun suggest(m: Motion): List<ManoeuvreSuggestion> =
        (spirals(m) + bigEars(m) + reserves(m)).sortedBy { it.startMs }

    /** Suggestions not yet confirmed (no tag of the same type overlapping) and not removed by the pilot. */
    fun open(suggestions: List<ManoeuvreSuggestion>, saved: FlightManoeuvres): List<ManoeuvreSuggestion> =
        suggestions.filter { s ->
            s.key !in saved.dismissed && saved.tags.none { it.type == s.type && it.startMs <= s.endMs && s.startMs <= it.endMs }
        }

    internal fun spirals(m: Motion): List<ManoeuvreSuggestion> {
        val s = m.samples
        return runs(m.size, m.count(SPIRAL_MIN_S), gap = 1) { i -> -s[i].vario >= SPIRAL_SINK }.mapNotNull { r ->
            val turn = r.map { abs(m.turn[it]) }.average()
            if (turn < SPIRAL_TURN) return@mapNotNull null
            val g = r.map { m.peakG[it] }.filter { !it.isNaN() }
            val gMedian = if (g.size * 2 >= r.count()) median(g) else null
            if (gMedian != null && gMedian < SPIRAL_G) return@mapNotNull null
            val sink = r.map { -s[it].vario.toDouble() }.average()
            val why = tr("Turning {0}°/s with {1} m/s sink for {2} s", turn.toInt(), fmt1(sink), m.seconds(r)) +
                (if (gMedian != null) ", ${fmt1(gMedian)} g" else tr(", g not recorded"))
            ManoeuvreSuggestion(ManoeuvreType.SPIRAL, s[r.first].t, s[r.last].t, why)
        }
    }

    internal fun bigEars(m: Motion): List<ManoeuvreSuggestion> {
        val s = m.samples
        return runs(m.size, m.count(EARS_MIN_S), gap = 0) { i ->
            val sink = -s[i].vario
            sink >= EARS_SINK_LO - EARS_SINK_SLACK && sink <= EARS_SINK_HI + EARS_SINK_SLACK &&
                s[i].speed >= EARS_MIN_SPEED && s[i].speed <= EARS_MAX_SPEED && abs(m.turn[i]) <= EARS_TURN_EACH
        }.mapNotNull { r ->
            val sinks = r.map { -s[it].vario.toDouble() }
            val mean = sinks.average()
            if (mean < EARS_SINK_LO || mean > EARS_SINK_HI) return@mapNotNull null
            if (sd(sinks) > EARS_SINK_SD) return@mapNotNull null
            if (r.map { abs(m.turn[it]) }.average() > EARS_TURN_MEAN) return@mapNotNull null
            ManoeuvreSuggestion(ManoeuvreType.BIG_EARS, s[r.first].t, s[r.last].t,
                tr("Steady {0} m/s sink flying straight for {1} s", fmt1(mean), m.seconds(r)))
        }
    }

    internal fun reserves(m: Motion): List<ManoeuvreSuggestion> {
        val s = m.samples
        return runs(m.size, m.count(RESERVE_MIN_S), gap = 1) { i ->
            val sink = -s[i].vario
            sink >= RESERVE_SINK_LO - RESERVE_SINK_SLACK && sink <= RESERVE_SINK_HI + RESERVE_SINK_SLACK && s[i].speed <= RESERVE_MAX_SPEED
        }.mapNotNull { r ->
            val mean = r.map { -s[it].vario.toDouble() }.average()
            if (mean < RESERVE_SINK_LO || mean > RESERVE_SINK_HI) return@mapNotNull null
            val t0 = s[r.first].t
            val around = s.indices.filter { s[it].t >= t0 - 20_000 && s[it].t <= t0 + 5_000 }
            val sharp = around.firstOrNull {
                (!m.peakG[it].isNaN() && m.peakG[it] >= RESERVE_EVENT_G) || -s[it].vario >= RESERVE_EVENT_SINK ||
                    abs(m.turn[it]) >= RESERVE_EVENT_TURN
            } ?: return@mapNotNull null
            ManoeuvreSuggestion(ManoeuvreType.RESERVE, s[sharp].t, s[r.last].t,
                tr("A sharp event, then {0} m/s steady descent with almost no forward speed for {1} s", fmt1(mean), m.seconds(r)))
        }
    }

    /** The numbers of [tag] from the flight's motion. */
    fun numbers(m: Motion, tag: ManoeuvreTag): ManoeuvreNumbers = numbers(m, tag.startMs, tag.endMs)

    fun numbers(m: Motion, startMs: Long, endMs: Long): ManoeuvreNumbers {
        val s = m.samples
        val win = s.indices.filter { s[it].t in startMs..endMs }
        val g = win.map { m.peakG[it] }.filter { !it.isNaN() }
        val sinks = win.map { -s[it].vario.toDouble() }
        val start = s.indices.lastOrNull { s[it].t <= startMs && startMs - s[it].t <= 5_000 && s[it].hr != null }
            ?: win.firstOrNull { s[it].hr != null }
        val hrStart = start?.let { s[it].hr }
        var hrPeak: Int? = null
        var back: Long? = null
        if (hrStart != null) {
            // The peak during the manoeuvre and the minute after; then the first moment back within 10 bpm.
            val after = s.indices.filter { s[it].t >= startMs && s[it].t <= endMs + 60_000 }
            var peakAt: Int = start ?: 0
            var top: Int = hrStart
            for (i in after) { val h = s[i].hr ?: continue; if (h > top) { top = h; peakAt = i } }
            hrPeak = top
            if (top <= hrStart + 10) back = 0
            else for (i in peakAt until s.size) {
                val h = s[i].hr ?: continue
                if (h <= hrStart + 10) { back = ((s[i].t - startMs) / 1000).coerceAtLeast(0); break }
            }
        }
        return ManoeuvreNumbers(
            durationS = ((endMs - startMs) / 1000).coerceAtLeast(0),
            peakG = g.maxOrNull(), avgG = if (g.isEmpty()) null else g.average(),
            maxSinkMs = sinks.maxOrNull()?.coerceAtLeast(0.0), avgSinkMs = if (sinks.isEmpty()) null else sinks.average().coerceAtLeast(0.0),
            hrStart = hrStart, hrPeak = hrPeak, hrBackS = back
        )
    }

    /** One short line of numbers for a tag. */
    fun numbersLine(n: ManoeuvreNumbers): String {
        val parts = ArrayList<String>()
        parts += "${n.durationS} s"
        n.peakG?.let { p -> parts += tr("peak {0} g", fmt1(p)) + (n.avgG?.let { tr(", avg {0} g", fmt1(it)) } ?: "") }
        n.maxSinkMs?.let { parts += tr("sink up to {0} m/s", fmt1(it)) + (n.avgSinkMs?.let { a -> tr(", avg {0}", fmt1(a)) } ?: "") }
        if (n.hrStart != null && n.hrPeak != null) {
            parts += tr("pulse {0} to {1}", n.hrStart, n.hrPeak) + when {
                n.hrBackS == 0L -> ""
                n.hrBackS != null -> tr(", back within 10 bpm after {0} s", n.hrBackS)
                else -> tr(", not back within 10 bpm in the data")
            }
        }
        return parts.joinToString(" · ")
    }

    // ---------- helpers ----------

    /**
     * Stretches of at least [minS] samples where [ok] holds, with up to [gap] samples in a row allowed to fail
     * inside a stretch (a stretch never starts or ends on a failing sample).
     */
    internal fun runs(n: Int, minS: Int, gap: Int, ok: (Int) -> Boolean): List<IntRange> {
        val out = ArrayList<IntRange>()
        var start = -1
        var last = -1
        var misses = 0
        for (i in 0 until n) {
            if (ok(i)) {
                if (start < 0) start = i
                last = i
                misses = 0
            } else if (start >= 0) {
                misses++
                if (misses > gap) {
                    if (last - start + 1 >= minS) out += start..last
                    start = -1; misses = 0
                }
            }
        }
        if (start >= 0 && last - start + 1 >= minS) out += start..last
        return out
    }

    private fun median(v: List<Double>): Double {
        val x = v.sorted()
        return if (x.size % 2 == 1) x[x.size / 2] else (x[x.size / 2 - 1] + x[x.size / 2]) / 2
    }

    private fun sd(v: List<Double>): Double {
        val m = v.average()
        return sqrt(v.sumOf { (it - m) * (it - m) } / v.size)
    }

    internal fun fmt1(x: Double) = String.format(java.util.Locale.US, "%.1f", x)
}

/** Wave 7, 7.5: [FlightManoeuvres] as JSON. Unknown tag types from a later version are kept as they were. */
object ManoeuvreJson {
    const val VERSION = 1

    fun encode(m: FlightManoeuvres, unknown: List<JSONObject> = emptyList()): String = JSONObject().apply {
        put("version", VERSION)
        put("sivCourse", m.sivCourse)
        put("tags", JSONArray().apply {
            m.tags.forEach { t ->
                put(JSONObject().put("type", t.type.key).put("start_ms", t.startMs).put("end_ms", t.endMs)
                    .put("note", t.note).put("found", t.found))
            }
            unknown.forEach { put(it) }
        })
        put("dismissed", JSONArray().apply { m.dismissed.sorted().forEach { put(it) } })
    }.toString()

    fun decode(text: String): FlightManoeuvres = decodeKeeping(text).first

    /** The flight's manoeuvres, and tags of types this version does not know, to be written back unchanged. */
    fun decodeKeeping(text: String): Pair<FlightManoeuvres, List<JSONObject>> {
        val o = JSONObject(text)
        val tags = ArrayList<ManoeuvreTag>()
        val unknown = ArrayList<JSONObject>()
        o.optJSONArray("tags")?.let { a ->
            for (i in 0 until a.length()) {
                val t = a.optJSONObject(i) ?: continue
                val type = ManoeuvreType.of(t.optString("type"))
                if (type == null) { unknown += t; continue }
                val start = t.optLong("start_ms", Long.MIN_VALUE)
                if (start == Long.MIN_VALUE) continue
                tags += ManoeuvreTag(type, start, t.optLong("end_ms", start).coerceAtLeast(start), t.optString("note", ""), t.optBoolean("found", false))
            }
        }
        val dismissed = o.optJSONArray("dismissed")?.let { a -> (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotEmpty() } }.toSet() } ?: emptySet()
        return FlightManoeuvres(tags.sortedBy { it.startMs }, dismissed, o.optBoolean("sivCourse", false)) to unknown
    }
}
