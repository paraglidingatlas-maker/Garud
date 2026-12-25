package com.paraglidingatlas.garud.game

import com.paraglidingatlas.garud.data.CurrencyKind
import com.paraglidingatlas.garud.data.Verdict

// G0.3: the engine (05, section 3.5) and the gate (03, section 3.1). Pure: the same facts give the same result, in
// any order.

/** What one flight can add to the game. */
enum class GameVerdict(val text: String) {
    /** Sample, mock, red with the frozen limits, a sample tour group, or no segment that counts for the game. */
    NOTHING("Earns nothing"),
    /** Close to a limit, conditions unknown, a currency flag, a new site, no decision screen opened, or late landing. */
    GREEN_ONLY("Green items only"),
    /** Inside the limits and through the amber gate. */
    FULL("Green and amber items"),
    /** A reserve throw or a scare: added once the incident steps are done. */
    HELD("Held until the incident steps are done"),
    /** Not judged yet: held, never shown and then taken back. */
    PENDING("Waits for the conditions at take-off")
}

/** One item the facts earn now, with its evidence. */
data class Earned(
    val key: String,
    val ruleId: String,
    val rev: Int,
    val tier: Double?,
    val each: String?,
    val evidenceIds: List<String>,
    val evidenceMs: Long,
    val history: Boolean
)

/** [earned]: what counts now; [held]: what held or pending flights would add once they clear. */
data class Evaluation(val earned: List<Earned>, val held: List<Earned>, val gates: Map<String, GameVerdict>)

/** What changed in the state: [revoked] only when the pilot deleted the evidence flight (or a rule says revoke). */
data class Diff(val new: List<Award>, val kept: List<Award>, val held: List<Earned>, val revoked: List<Award>)

object Engine {
    /** Currency flags that keep a flight to green items (03 rule 5); the new-site flag is the amber gate's item 6. */
    private val GREEN_FLAGS = setOf(CurrencyKind.SEASON, CurrencyKind.WING)

    /** The gate for one flight, before any incident hold: nothing, green only or full. */
    fun base(f: FlightFacts): GameVerdict {
        if (f.trust == Trust.SAMPLE || f.trust == Trust.MOCK) return GameVerdict.NOTHING
        if (f.tour?.sample == true) return GameVerdict.NOTHING
        // Review fix: a ride up, a hop or a drive only (no segment counts for the game) earns nothing at all.
        if (f.segmentsKept == 0) return GameVerdict.NOTHING
        if (f.judgeState == JudgeState.PENDING) return GameVerdict.PENDING
        if (f.judgeState == JudgeState.JUDGED && f.gameVerdict == Verdict.NOGO) return GameVerdict.NOTHING
        val full = f.judgeState == JudgeState.JUDGED && f.gameVerdict == Verdict.GO && f.currency.isEmpty() &&
            f.decisionBefore && f.landedBeforeSunset != false && !f.newSite
        if (f.currency.any { it in GREEN_FLAGS }) return GameVerdict.GREEN_ONLY
        return if (full) GameVerdict.FULL else GameVerdict.GREEN_ONLY
    }

    /** The gate: [base], held while an incident's steps are not done (only when the base would earn something). */
    fun gate(f: FlightFacts): GameVerdict {
        val b = base(f)
        if (b == GameVerdict.NOTHING || b == GameVerdict.PENDING) return b
        return if (f.held.isNotEmpty() && !f.heldReleased) GameVerdict.HELD else b
    }

    /** Whether a flight with gate [v] counts for a rule of [grade]. */
    fun allows(v: GameVerdict, grade: Grade): Boolean = when (grade) {
        Grade.GREEN -> v == GameVerdict.GREEN_ONLY || v == GameVerdict.FULL
        Grade.AMBER -> v == GameVerdict.FULL
    }

    fun inScope(f: FlightFacts, s: Scope): Boolean = when (s) {
        Scope.RECORDED -> f.trust == Trust.RECORDED
        Scope.ANY -> f.trust == Trust.RECORDED || f.trust == Trust.FRESH_IMPORT || f.trust == Trust.HISTORY
    }

    private fun num(v: Double) = if (v == Math.floor(v)) v.toLong().toString() else v.toString()

    fun key(r: Rule, tier: Double?, each: String?): String =
        r.id + (if (r.tiers.isNotEmpty() && tier != null) ":" + num(tier) else "") + (each?.let { ":$it" } ?: "")

    /** Everything the facts earn, and what held or pending flights would add. */
    fun evaluate(rules: RuleSet, flights: List<FlightFacts>, ground: GroundFacts): Evaluation {
        val sorted = flights.sortedWith(compareBy({ it.takeoffMs }, { it.id }))
        val gates = sorted.associate { it.id to gate(it) }
        val earned = earn(rules, sorted, ground) { gates.getValue(it.id) }
        // Held and pending flights as if cleared: held ones at their base, pending ones at their best.
        val wouldBe = earn(rules, sorted, ground) { f ->
            when (val g = gates.getValue(f.id)) {
                GameVerdict.HELD -> base(f)
                GameVerdict.PENDING -> GameVerdict.FULL
                else -> g
            }
        }
        val have = earned.map { it.key }.toSet()
        return Evaluation(earned, wouldBe.filter { it.key !in have }, gates)
    }

    private fun earn(rules: RuleSet, flights: List<FlightFacts>, g: GroundFacts, gateOf: (FlightFacts) -> GameVerdict): List<Earned> {
        val out = ArrayList<Earned>()
        for (r in rules.rules.filter { !it.retired && !it.revoke }) {
            if (r.metric.ground) { ground(r, g)?.let { out += it }; continue }
            val eligible = flights.filter { inScope(it, r.scope) && allows(gateOf(it), r.grade) }
            out += flightRule(r, eligible)
        }
        return out.sortedBy { it.key }
    }

    private fun earnedFrom(r: Rule, tier: Double?, each: String?, f: FlightFacts) =
        Earned(key(r, tier, each), r.id, r.rev, tier.takeIf { r.tiers.isNotEmpty() }, each, listOf(f.id), f.takeoffMs, f.trust != Trust.RECORDED)

    /** A running total: the flight at which it crossed each threshold. */
    private fun running(r: Rule, flights: List<FlightFacts>, add: (FlightFacts, MutableSet<String>) -> Double): List<Earned> {
        val out = ArrayList<Earned>()
        val seen = HashSet<String>()
        var total = 0.0
        val left = r.thresholds.sorted().toMutableList()
        for (f in flights) {
            total += add(f, seen)
            while (left.isNotEmpty() && total + 1e-9 >= left[0]) out += earnedFrom(r, left.removeAt(0), null, f)
            if (left.isEmpty()) break
        }
        return out
    }

    private fun flightRule(r: Rule, flights: List<FlightFacts>): List<Earned> = when (r.metric) {
        Metric.FLIGHTS -> running(r, flights) { _, _ -> 1.0 }
        Metric.AIRTIME_H -> running(r, flights) { f, _ -> f.airtimeS / 3600.0 }
        Metric.SITES_FLOWN -> running(r, flights) { f, seen -> if (f.siteKey.isNotEmpty() && seen.add(f.siteKey)) 1.0 else 0.0 }
        Metric.READINESS_BEFORE_FLIGHT -> running(r, flights) { f, _ -> if (f.readinessBefore) 1.0 else 0.0 }
        Metric.PREFLIGHT_BEFORE_FLIGHT -> running(r, flights) { f, _ -> if (ActivityKind.PREFLIGHT_DONE in f.habitsBefore) 1.0 else 0.0 }
        Metric.ATLAS_SITE_FLOWN -> {
            val by: (FlightFacts) -> String? = if (r.each == Each.REGION) { f -> f.atlasRegionId } else { f -> f.atlasSiteId }
            if (r.each == null) flights.firstOrNull { it.atlasSiteId != null }?.let { listOf(earnedFrom(r, null, null, it)) }.orEmpty()
            else flights.mapNotNull { f -> by(f)?.let { it to f } }.distinctBy { it.first }.map { (k, f) -> earnedFrom(r, null, k, f) }
        }
        else -> emptyList()
    }

    private fun ground(r: Rule, g: GroundFacts): Earned? {
        val since = g.since[r.metric.wire]
        val at: Long = when (r.metric) {
            Metric.SOS_CONTACT_SET -> if (g.sosSet) since ?: g.nowMs else return null
            Metric.RETRIEVE_CONTACT_SET -> if (g.retrieveSet) since ?: g.nowMs else return null
            Metric.OWN_LIMITS_SET -> if (g.limitsSet) since ?: g.nowMs else return null
            Metric.RESERVE_IN_DATE -> {
                val packed = g.reservePackedMs ?: return null
                if (packed + g.repackDays * 86_400_000L < g.nowMs || packed > g.nowMs + 86_400_000L) return null
                packed
            }
            else -> return null
        }
        return Earned(key(r, null, null), r.id, r.rev, null, null, emptyList(), at, history = false)
    }

    /**
     * The new state from the old one and what is earned now. Kept: everything already awarded, with the earliest
     * evidence (a raised threshold or a retired rule never takes an award back; flights that are merely absent never
     * do). Revoked: only an award whose evidence flight the pilot deleted (a tombstone) and that nothing else earns
     * now, or one whose rule says "revoke". New: earned and not yet in the state, dated [nowMs].
     * Review fix: a tombstoned flight that is there again (imported again, restored) is a normal flight: its tombstone
     * is cleared first, so an award never flips between runs.
     */
    fun diff(state0: GameState, ev: Evaluation, rules: RuleSet, nowMs: Long): Pair<GameState, Diff> {
        val state = state0.copy(tombstones = state0.tombstones - ev.gates.keys)
        val earned = ev.earned.associateBy { it.key }
        val kept = ArrayList<Award>()
        val revoked = ArrayList<Award>()
        for (a in state.awards.sortedBy { it.key }) {
            val e = earned[a.key]
            val rule = rules.rule(a.ruleId)
            val gone = a.evidenceIds.any { it in state.tombstones }
            when {
                rule?.revoke == true -> revoked += a
                gone && (e == null || e.evidenceIds.any { it in state.tombstones }) -> revoked += a
                else -> {
                    var k = a
                    if (e != null && (gone || e.evidenceMs < a.evidenceMs)) k = k.copy(evidenceIds = e.evidenceIds, evidenceMs = e.evidenceMs, history = e.history)
                    kept += k.copy(retired = rule == null || rule.retired)
                }
            }
        }
        val have = state.awards.map { it.key }.toSet()
        val new = ev.earned.filter { it.key !in have }.map {
            Award(it.key, it.ruleId, it.rev, it.tier, it.each, it.evidenceIds, it.evidenceMs, nowMs, it.history)
        }
        val next = state.copy(awards = (kept + new).sortedBy { it.key }, rulesVersion = rules.version)
        return next to Diff(new, kept, ev.held, revoked)
    }
}
