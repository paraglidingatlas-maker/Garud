package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import com.paraglidingatlas.garud.l10n.tr

// Wave 7, 7.3: return after a scare. The plan is pure ([ScarePlans]); [ScareStore] keeps it in files/scare-plan.json.

/** The pilot marked [flightId] "I had a scare". [done] holds each ticked step with the day it was done. */
data class ScarePlan(
    val flightId: String,
    val flightMs: Long,
    val markedMs: Long,
    val done: Map<String, Long> = emptyMap()
)

data class ScareStep(val id: String, val title: String, val detail: String)

/** The pilot's usual confidence before the scare and since, from the rated real flights. */
data class BeforeAfter(val before: Double?, val beforeN: Int, val after: Double?, val afterN: Int) {
    /** True when the ratings since the scare are back within half a step of the usual; null without both. */
    val backNearUsual: Boolean?
        get() = if (before == null || after == null) null else after >= before - ScarePlans.NEAR_USUAL
}

object ScarePlans {
    /** Rated flights on each side of the scare that make "usual" and "since". */
    const val COMPARE_FLIGHTS = 5
    /** Back "near his usual": within this many rating steps below it. */
    const val NEAR_USUAL = 0.5

    val STEPS = listOf(
        ScareStep("talk", tr("Talk it through"),
            tr("With an instructor or a pilot you trust: what happened, and what you would do next time.")),
        ScareStep("ground", tr("Ground handling session"),
            tr("Time with the wing on the ground brings back the feel for it.")),
        ScareStep("calm", tr("Calm-air flights at a familiar site"),
            tr("Morning or evening air, at a site you know well.")),
        ScareStep("local", tr("Short local flights in light thermals"),
            tr("Stay near take-off and the landing field.")),
        ScareStep("normal", tr("Back to your normal flying"),
            tr("When your confidence ratings are back near your usual."))
    )

    val INTRO: String get() = tr("Most pilots have a scare at some point. Go at your own pace; an instructor can help you set the steps.")

    fun progress(p: ScarePlan): Int = STEPS.count { it.id in p.done }

    fun finished(p: ScarePlan): Boolean = progress(p) == STEPS.size

    /** The first step not ticked yet; null when all are. */
    fun next(p: ScarePlan): ScareStep? = STEPS.firstOrNull { it.id !in p.done }

    /** Ticks [stepId] on [dayMs], or unticks it with null. Unknown steps are ignored. */
    fun tick(p: ScarePlan, stepId: String, dayMs: Long?): ScarePlan {
        if (STEPS.none { it.id == stepId }) return p
        return p.copy(done = if (dayMs == null) p.done - stepId else p.done + (stepId to dayMs))
    }

    /** "2 of 5 steps done". */
    fun progressText(p: ScarePlan): String = tr("{0} of {1} steps done", progress(p), STEPS.size)

    /** Marks a flight; marking the same flight again keeps its plan. */
    fun mark(plans: List<ScarePlan>, flightId: String, flightMs: Long, nowMs: Long): List<ScarePlan> =
        if (plans.any { it.flightId == flightId }) plans else plans + ScarePlan(flightId, flightMs, nowMs)

    fun unmark(plans: List<ScarePlan>, flightId: String): List<ScarePlan> = plans.filter { it.flightId != flightId }

    /** The plan shown on the confidence screen: the newest one marked. */
    fun current(plans: List<ScarePlan>): ScarePlan? = plans.maxByOrNull { it.markedMs }

    fun forFlight(plans: List<ScarePlan>, flightId: String): ScarePlan? = plans.firstOrNull { it.flightId == flightId }

    fun update(plans: List<ScarePlan>, p: ScarePlan): List<ScarePlan> = plans.map { if (it.flightId == p.flightId) p else it }

    /**
     * Confidence ratings before the scare (the [COMPARE_FLIGHTS] rated real flights before it) and after it (the
     * latest [COMPARE_FLIGHTS] rated real flights since). The scare flight itself is in neither.
     */
    fun beforeAfter(p: ScarePlan, feels: List<FlightFeel>): BeforeAfter {
        val rated = ConfidenceTrend.real(feels).filter { it.rating != null && it.id != p.flightId }.sortedBy { it.startMs }
        val before = rated.filter { it.startMs < p.flightMs }.takeLast(COMPARE_FLIGHTS)
        val after = rated.filter { it.startMs > p.flightMs }.takeLast(COMPARE_FLIGHTS)
        return BeforeAfter(ConfidenceTrend.mean(before, FeelMetric.CONFIDENCE), before.size,
            ConfidenceTrend.mean(after, FeelMetric.CONFIDENCE), after.size)
    }

    /** "Your usual confidence 3.8 of 5 (5 flights). Since the scare 3.0 (2 flights)." */
    fun compareText(b: BeforeAfter, finished: Boolean): String {
        fun f(v: Double) = String.format(java.util.Locale.UK, "%.1f", v)
        fun n(k: Int) = if (k == 1) "1 flight" else "$k flights"
        val before = b.before?.let { tr("Your usual confidence {0} of 5 ({1}).", f(it), n(b.beforeN)) } ?: tr("No rated flights before the scare.")
        val label = if (finished) tr("After") else tr("Since the scare")
        val after = b.after?.let { "$label ${f(it)} (${n(b.afterN)})." } ?: tr("No rated flights since the scare yet.")
        return "$before $after"
    }

    /** One neutral line on the comparison; nothing is judged. */
    fun nearText(b: BeforeAfter): String? = when (b.backNearUsual) {
        true -> tr("Your ratings are back near your usual.")
        false -> tr("Your ratings are still below your usual. That is fine: take the time you need.")
        null -> null
    }

    fun toJson(plans: List<ScarePlan>): String = JSONObject().apply {
        put("version", 1)
        put("plans", JSONArray().apply {
            plans.forEach { p ->
                put(JSONObject().apply {
                    put("flight", p.flightId); put("flightMs", p.flightMs); put("marked", p.markedMs)
                    put("done", JSONObject().apply { p.done.forEach { (k, v) -> put(k, v) } })
                })
            }
        })
    }.toString()

    /** Unknown step ids from a later version are dropped; a file that does not read gives no plans. */
    fun fromJson(text: String): List<ScarePlan> = try {
        val a = JSONObject(text).optJSONArray("plans") ?: JSONArray()
        val ids = STEPS.map { it.id }.toSet()
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("flight").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val d = o.optJSONObject("done")
            val done = d?.keys()?.asSequence()?.filter { it in ids }?.associateWith { d.getLong(it) } ?: emptyMap()
            ScarePlan(id, o.optLong("flightMs"), o.optLong("marked"), done)
        }
    } catch (e: Exception) { emptyList() }
}

/** The plans on disk (files/scare-plan.json, in the Android backup rules). Blocking reads and writes: call on IO. */
object ScareStore {
    const val FILE = "scare-plan.json"
    private val lock = Any()
    private val _plans = MutableStateFlow<List<ScarePlan>?>(null)
    /** Null until [load] has run once. */
    val plans: StateFlow<List<ScarePlan>?> = _plans

    private fun file(context: Context) = File(context.filesDir, FILE)

    fun load(context: Context): List<ScarePlan> = synchronized(lock) {
        _plans.value ?: (runCatching { file(context).takeIf { it.exists() }?.readText()?.let { ScarePlans.fromJson(it) } }.getOrNull()
            ?: emptyList()).also { _plans.value = it }
    }

    fun update(context: Context, change: (List<ScarePlan>) -> List<ScarePlan>) = synchronized(lock) {
        val next = change(load(context))
        _plans.value = next
        val f = file(context)
        val tmp = File(f.parentFile, "$FILE.tmp")
        tmp.writeText(ScarePlans.toJson(next))
        if (!tmp.renameTo(f)) { f.writeText(ScarePlans.toJson(next)); tmp.delete() }
    }
}
