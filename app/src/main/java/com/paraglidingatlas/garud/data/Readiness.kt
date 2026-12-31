package com.paraglidingatlas.garud.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import kotlin.math.roundToInt
import kotlin.random.Random
import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn

/**
 * The readiness check before flying: sleep (self-report), a 60-second reaction test and a resting
 * pulse with variability from the strap. Each part is compared with the pilot's own usual values
 * (median of the last 14 checks), never with an average pilot. Pure logic apart from [ReadinessStore].
 */

/** One saved check. Every part can be skipped, so every value can be missing. */
data class ReadinessCheck(
    val timeMs: Long,
    val sleepH: Double? = null,
    /** 1 (poor) to 5 (very good). */
    val sleepQuality: Int? = null,
    /** Median reaction time. */
    val reactionMs: Int? = null,
    /** Reactions slower than [Reaction.LAPSE_MS], misses included. */
    val lapses: Int? = null,
    val falseStarts: Int? = null,
    val pulse: Int? = null,
    val rmssdMs: Int? = null,
    /** Pulse and variability were invented in demo mode; kept out of the baseline. */
    val sampleBody: Boolean = false,
    val score: Int? = null,
    // Wave 6, 6.7: where pulse and variability came from: null is the chest strap's morning reading, "hc:<app>" a
    // watch or ring through Health Connect. Each source has its own baseline. The names are for the result line.
    val bodySource: String? = null,
    val bodySourceName: String? = null,
    /** Wave 6, 6.7: sleep hours came from this app (Health Connect), not typed in. */
    val sleepSourceName: String? = null
) {
    val hasSleep get() = sleepH != null || sleepQuality != null
    val hasReaction get() = reactionMs != null
    val hasBody get() = pulse != null || rmssdMs != null
    val hasAnything get() = hasSleep || hasReaction || hasBody
}

// ---------- reaction test ----------

data class ReactionStats(val medianMs: Int?, val lapses: Int, val falseStarts: Int, val count: Int)

object Reaction {
    const val TEST_MS = 60_000L
    const val LAPSE_MS = 500
    /** No tap this long after the screen turns orange counts as a miss, scored at this time. */
    const val MISS_MS = 1500
    const val MIN_GAP_MS = 1500L
    const val MAX_GAP_MS = 4000L

    fun stats(timesMs: List<Int>, falseStarts: Int): ReactionStats = ReactionStats(
        medianMs = median(timesMs.map { it.toDouble() })?.roundToInt(),
        lapses = timesMs.count { it > LAPSE_MS },
        falseStarts = falseStarts,
        count = timesMs.size
    )

    fun gapMs(random: Random): Long = MIN_GAP_MS + random.nextLong(MAX_GAP_MS - MIN_GAP_MS + 1)
}

/**
 * The reaction test as a clock-driven state machine: the screen calls [update] every frame and
 * [tap] on each touch, both with the same clock in milliseconds.
 */
class ReactionSession(
    private val durationMs: Long = Reaction.TEST_MS,
    private val random: Random = Random.Default
) {
    enum class Tap { HIT, FALSE_START, IGNORED }

    private var startMs = -1L
    private var nextLitMs = 0L
    var litAtMs: Long? = null
        private set
    private val times = ArrayList<Int>()
    var falseStarts = 0
        private set
    var done = false
        private set

    val started get() = startMs >= 0
    val lit get() = litAtMs != null
    val reactions: List<Int> get() = times

    fun start(nowMs: Long) {
        startMs = nowMs
        nextLitMs = nowMs + Reaction.gapMs(random)
    }

    fun remainingMs(nowMs: Long): Long = if (!started) durationMs else (durationMs - (nowMs - startMs)).coerceAtLeast(0)

    /** Moves the test on to [nowMs]: lights up, scores a miss, or finishes. Returns true while lit. */
    fun update(nowMs: Long): Boolean {
        if (!started || done) return false
        val lit = litAtMs
        if (lit != null) {
            if (nowMs - lit >= Reaction.MISS_MS) {
                times.add(Reaction.MISS_MS)
                litAtMs = null
                nextLitMs = nowMs + Reaction.gapMs(random)
            } else return true
        }
        if (nowMs - startMs >= durationMs) { done = true; return false }
        if (nowMs >= nextLitMs && nextLitMs - startMs < durationMs) { litAtMs = nowMs; return true }
        return false
    }

    fun tap(nowMs: Long): Tap {
        if (!started || done) return Tap.IGNORED
        val lit = litAtMs
        return if (lit != null) {
            times.add((nowMs - lit).toInt().coerceIn(0, Reaction.MISS_MS))
            litAtMs = null
            nextLitMs = nowMs + Reaction.gapMs(random)
            Tap.HIT
        } else {
            falseStarts++
            // A tap while waiting starts the wait again, so guessing does not pay.
            nextLitMs = nowMs + Reaction.gapMs(random)
            Tap.FALSE_START
        }
    }

    fun stats(): ReactionStats = Reaction.stats(times, falseStarts)
}

// ---------- baseline, parts and score ----------

enum class Compare(val label: String) { BETTER(tr("Better than usual")), USUAL(tr("Usual")), WORSE(tr("Worse than usual")) }

enum class Confidence(val label: String) { LOW("low"), MEDIUM("medium"), HIGH("high") }

enum class ReadinessPart(val label: String) { SLEEP(tr("Sleep")), REACTION(tr("Reactions")), BODY(tr("Pulse and variability")) }

/** The pilot's usual values: medians over the last [Readiness.WINDOW] checks. Null where there is no data. */
data class Baseline(
    val checks: Int,
    val sleepH: Double?,
    val sleepQuality: Double?,
    val reactionMs: Double?,
    val lapses: Double?,
    val pulse: Double?,
    val rmssdMs: Double?
) {
    val building get() = checks < Readiness.MIN_CHECKS
    val confidence
        get() = when {
            checks < Readiness.MIN_CHECKS -> Confidence.LOW
            checks < 10 -> Confidence.MEDIUM
            else -> Confidence.HIGH
        }
}

data class PartResult(val part: ReadinessPart, val compare: Compare, val score: Int, val detail: String)

data class ReadinessResult(
    /** 0 to 100 from the parts that were done; null when every part was skipped. */
    val score: Int?,
    val parts: List<PartResult>,
    val focus: String,
    val baseline: Baseline,
    /** Wave 6, 6.7: "from Samsung Health, last night" when pulse and variability came from a watch or ring. */
    val bodyFrom: String? = null
)

fun median(values: List<Double>): Double? {
    if (values.isEmpty()) return null
    val s = values.sorted()
    val m = s.size / 2
    return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2
}

object Readiness {
    const val WINDOW = 14
    const val MIN_CHECKS = 5

    /** A part counts as better or worse than usual beyond this many "units" of change (see [result]). */
    const val THRESHOLD = 0.35

    // Starting points used only until the pilot has values of their own (confidence is then low).
    const val START_SLEEP_H = 7.0
    const val START_SLEEP_Q = 3.0
    const val START_REACTION_MS = 330.0
    const val START_LAPSES = 1.0

    val FOCUS_REACTION: String get() = tr("Keep the first flight short and simple.")
    val FOCUS_BREATHE: String get() = tr("Do the breathing routine before launch.")
    val FOCUS_SLEEP: String get() = tr("Pick a calm window and land early.")
    val FOCUS_NORMAL: String get() = tr("Normal day. Fly your plan.")

    /**
     * Medians of the last [WINDOW] checks in [history] (any order). Invented pulse values are left out. Wave 6, 6.7:
     * pulse and variability come only from checks of the same [bodySource] (null: the strap), since a watch and a
     * strap measure differently.
     */
    fun baseline(history: List<ReadinessCheck>, bodySource: String? = null): Baseline {
        val last = history.sortedBy { it.timeMs }.takeLast(WINDOW)
        val real = last.filter { !it.sampleBody && it.bodySource == bodySource } // Wave 6, 6.7: same source only
        return Baseline(
            checks = history.size,
            sleepH = median(last.mapNotNull { it.sleepH }),
            sleepQuality = median(last.mapNotNull { it.sleepQuality?.toDouble() }),
            reactionMs = median(last.mapNotNull { it.reactionMs?.toDouble() }),
            lapses = median(last.mapNotNull { it.lapses?.toDouble() }),
            pulse = median(real.mapNotNull { it.pulse?.toDouble() }),
            rmssdMs = median(real.mapNotNull { it.rmssdMs?.toDouble() })
        )
    }

    private fun compare(d: Double, worse: Boolean = d < -THRESHOLD) = when {
        worse -> Compare.WORSE
        d > THRESHOLD -> Compare.BETTER
        else -> Compare.USUAL
    }

    private fun partScore(d: Double) = (70 + 30 * d.coerceIn(-2.0, 1.0)).roundToInt().coerceIn(0, 100)

    private fun mean(l: List<Double>) = if (l.isEmpty()) null else l.sum() / l.size

    private fun f1(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(java.util.Locale.UK, "%.1f", v)

    /**
     * Scores [check] against the [history] before it. Each part's change is in rough "units":
     * sleep 1.5 h or 1.5 quality steps; reactions 12% of the usual median, and 0.3 per extra lapse;
     * pulse 6 bpm; variability 25% of the usual. Part score = 70 + 30 x change (capped), overall
     * score = the mean of the parts done.
     */
    fun result(check: ReadinessCheck, history: List<ReadinessCheck>): ReadinessResult {
        val b = baseline(history, check.bodySource) // Wave 6, 6.7: the body baseline of this check's source
        val parts = ArrayList<PartResult>()
        val bodyFrom = check.bodySourceName?.takeIf { check.bodySource != null && check.hasBody }?.let { tr("from {0}, last night", it) }
        var bodyWorse = false

        if (check.hasSleep) {
            val baseH = b.sleepH ?: START_SLEEP_H
            val baseQ = b.sleepQuality ?: START_SLEEP_Q
            val d = mean(listOfNotNull(
                check.sleepH?.let { (it - baseH) / 1.5 },
                check.sleepQuality?.let { (it - baseQ) / 1.5 }
            ))!!
            val text = listOfNotNull(check.sleepH?.let { "${f1(it)} h" }, check.sleepQuality?.let { tr("quality {0} of 5", it) }).joinToString(", ") +
                (b.sleepH?.let { tr(" (usual {0} h)", f1(it)) } ?: "") +
                (check.sleepSourceName?.let { tr(" (from {0})", it) } ?: "") // Wave 6, 6.7
            parts.add(PartResult(ReadinessPart.SLEEP, compare(d), partScore(d), text))
        }
        if (check.reactionMs != null) {
            val base = b.reactionMs ?: START_REACTION_MS
            val baseL = b.lapses ?: START_LAPSES
            val lapses = check.lapses ?: 0
            val d = (base - check.reactionMs) / (0.12 * base) - 0.3 * (lapses - baseL)
            val text = trn(lapses, "{0} ms, {1} lapse", "{0} ms, {1} lapses", check.reactionMs, lapses) +
                (check.falseStarts?.takeIf { it > 0 }?.let { trn(it, ", {0} false start", ", {0} false starts", it) } ?: "") +
                (b.reactionMs?.let { tr(" (usual {0} ms)", it.roundToInt()) } ?: "")
            parts.add(PartResult(ReadinessPart.REACTION, compare(d), partScore(d), text))
        }
        if (check.hasBody) {
            // With no usual value yet, a reading counts as usual.
            val dp = check.pulse?.let { p -> b.pulse?.let { (it - p) / 6.0 } ?: 0.0 }
            val dr = check.rmssdMs?.let { r -> b.rmssdMs?.let { (r - it) / (0.25 * it) } ?: 0.0 }
            val d = mean(listOfNotNull(dp, dr))!!
            bodyWorse = (dp ?: 0.0) < -THRESHOLD || (dr ?: 0.0) < -THRESHOLD
            val usual = listOfNotNull(b.pulse?.let { "${it.roundToInt()} bpm" }, b.rmssdMs?.let { "${it.roundToInt()} ms" })
            val text = listOfNotNull(check.pulse?.let { "$it bpm" }, check.rmssdMs?.let { tr("variability {0} ms", it) }).joinToString(", ") +
                (if (usual.isNotEmpty()) " (usual ${usual.joinToString(", ")})" else "") +
                (if (check.sampleBody) " (sample)" else "") +
                (bodyFrom?.let { " ($it)" } ?: "") // Wave 6, 6.7
            parts.add(PartResult(ReadinessPart.BODY, compare(d, bodyWorse), partScore(d), text))
        }

        val score = if (parts.isEmpty()) null else parts.map { it.score }.average().roundToInt()
        return ReadinessResult(score, parts, focus(parts), b, bodyFrom)
    }

    /** One focus point, the first rule that applies: reactions, then pulse, then sleep. */
    fun focus(parts: List<PartResult>): String {
        fun worse(p: ReadinessPart) = parts.any { it.part == p && it.compare == Compare.WORSE }
        return when {
            worse(ReadinessPart.REACTION) -> FOCUS_REACTION
            worse(ReadinessPart.BODY) -> FOCUS_BREATHE
            worse(ReadinessPart.SLEEP) -> FOCUS_SLEEP
            else -> FOCUS_NORMAL
        }
    }

    /** "Building your baseline (3 of 5)" while there are fewer than five earlier checks, else null. */
    fun buildingText(b: Baseline): String? = if (b.building) tr("Building your baseline ({0} of {1})", b.checks, MIN_CHECKS) else null

    /** Score of the latest check made on the same calendar day as [nowMs], or null. */
    fun todayScore(history: List<ReadinessCheck>, nowMs: Long, cal: Calendar = Calendar.getInstance()): Int? {
        cal.timeInMillis = nowMs
        val y = cal.get(Calendar.YEAR)
        val d = cal.get(Calendar.DAY_OF_YEAR)
        return history.filter {
            cal.timeInMillis = it.timeMs
            cal.get(Calendar.YEAR) == y && cal.get(Calendar.DAY_OF_YEAR) == d
        }.maxByOrNull { it.timeMs }?.score
    }

    // ---------- file format ----------

    fun toJson(l: List<ReadinessCheck>): String = JSONArray().apply {
        l.forEach { c ->
            put(JSONObject().apply {
                put("t", c.timeMs)
                c.sleepH?.let { put("sleepH", it) }
                c.sleepQuality?.let { put("sleepQ", it) }
                c.reactionMs?.let { put("reactMs", it) }
                c.lapses?.let { put("lapses", it) }
                c.falseStarts?.let { put("early", it) }
                c.pulse?.let { put("pulse", it) }
                c.rmssdMs?.let { put("rmssd", it) }
                if (c.sampleBody) put("sample", true)
                c.score?.let { put("score", it) }
                c.bodySource?.let { put("bodySrc", it) } // Wave 6, 6.7
                c.bodySourceName?.let { put("bodyName", it) }
                c.sleepSourceName?.let { put("sleepName", it) }
            })
        }
    }.toString()

    fun fromJson(s: String?): List<ReadinessCheck> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            fun int(k: String) = if (o.has(k)) o.getInt(k) else null
            ReadinessCheck(
                timeMs = o.getLong("t"),
                sleepH = if (o.has("sleepH")) o.getDouble("sleepH") else null,
                sleepQuality = int("sleepQ"),
                reactionMs = int("reactMs"),
                lapses = int("lapses"),
                falseStarts = int("early"),
                pulse = int("pulse"),
                rmssdMs = int("rmssd"),
                sampleBody = o.optBoolean("sample", false),
                score = int("score"),
                // Wave 6, 6.7
                bodySource = o.optString("bodySrc").ifEmpty { null },
                bodySourceName = o.optString("bodyName").ifEmpty { null },
                sleepSourceName = o.optString("sleepName").ifEmpty { null }
            )
        }
    }.getOrDefault(emptyList())
}

/** History of checks in files/readiness.json, oldest first. */
object ReadinessStore {
    private const val KEEP = 365

    private fun file(context: Context) = File(context.filesDir, "readiness.json")

    @Synchronized
    fun load(context: Context): List<ReadinessCheck> =
        file(context).takeIf { it.exists() }?.let { Readiness.fromJson(it.readText()) } ?: emptyList()

    /** Wave 5, R6: the history after a restore merged it ([BackupExtras]). */
    @Synchronized
    fun replace(context: Context, checks: List<ReadinessCheck>) {
        val f = file(context)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(Readiness.toJson(checks.sortedBy { it.timeMs }.takeLast(KEEP)))
        if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
    }

    @Synchronized
    fun add(context: Context, check: ReadinessCheck) {
        SchoolSync.poke(context) // Wave 8, 8.3: a pilot in a tour group may show the guide today's check
        val l = (load(context) + check).sortedBy { it.timeMs }.takeLast(KEEP)
        val f = file(context)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(Readiness.toJson(l))
        if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
        runCatching { com.paraglidingatlas.garud.game.GameSync.poke(context) } // G0
    }
}
