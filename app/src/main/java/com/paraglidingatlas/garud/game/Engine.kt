package com.paraglidingatlas.garud.game

import com.paraglidingatlas.garud.data.CurrencyKind
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.l10n.tr

// G0.3: the engine (05, section 3.5) and the gate (03, section 3.1). Pure: the same facts give the same result, in
// any order.

/** What one flight can add to the game. */
enum class GameVerdict(val text: String) {
    /** Sample, mock, red with the frozen limits, a sample tour group, or no segment that counts for the game. */
    NOTHING(tr("Earns nothing")),
    /** Close to a limit, conditions unknown, a currency flag, a new site, no decision screen opened, or late landing. */
    GREEN_ONLY(tr("Green items only")),
    /** Inside the limits and through the amber gate. */
    FULL(tr("Green and amber items")),
    /** A reserve throw or a scare: added once the incident steps are done. */
    HELD(tr("Held until the incident steps are done")),
    /** Not judged yet: held, never shown and then taken back. */
    PENDING(tr("Waits for the conditions at take-off"))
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
    val history: Boolean,
    /** G1: the ground fact it came from, when not a flight: `ground:<id>`, `call:<id>` or `skill:<name>`. */
    val ref: String? = null
)

/**
 * G1: where a rule stands now, for the cabinet's "next one" on the Craft and Judgement shelves. [total]: the running
 * total the thresholds are compared with (flights, hours, calls...); [next]: the lowest threshold not yet reached, null
 * when every tier is done or the rule has no running total (firsts, each-site items, ground switches).
 */
data class RuleProgress(val ruleId: String, val total: Double, val next: Double?)

/**
 * [earned]: what counts now; [held]: what held or pending flights would add once they clear. [progress] (G1): by rule
 * id, for rules with a running total, offered to this pilot's stage.
 */
data class Evaluation(
    val earned: List<Earned>,
    val held: List<Earned>,
    val gates: Map<String, GameVerdict>,
    val progress: Map<String, RuleProgress> = emptyMap()
)

/** What changed in the state: [revoked] only when the pilot deleted the evidence flight (or a rule says revoke). */
data class Diff(val new: List<Award>, val kept: List<Award>, val held: List<Earned>, val revoked: List<Award>)

/** Earned items and the running total (null when the rule has none). */
private typealias Measured = Pair<List<Earned>, Double?>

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
        return Evaluation(earned, wouldBe.filter { it.key !in have }, gates, progress(rules, sorted, ground) { gates.getValue(it.id) })
    }

    /** G1: a rule is offered to the pilot's stage (empty stages: every stage). Other stages never see it. */
    fun offered(r: Rule, g: GroundFacts): Boolean = r.stages.isEmpty() || g.stage in r.stages

    private fun live(rules: RuleSet, g: GroundFacts) = rules.rules.filter { !it.retired && !it.revoke && offered(it, g) }

    private fun earn(rules: RuleSet, flights: List<FlightFacts>, g: GroundFacts, gateOf: (FlightFacts) -> GameVerdict): List<Earned> {
        val out = ArrayList<Earned>()
        for (r in live(rules, g)) {
            if (r.metric.ground) { out += groundRule(r, g).first; continue }
            val eligible = flights.filter { inScope(it, r.scope) && allows(gateOf(it), r.grade) }
            out += flightRule(r, eligible).first
        }
        return out.sortedBy { it.key }
    }

    /** G1: the running total and the next threshold of each rule that has one. */
    private fun progress(rules: RuleSet, flights: List<FlightFacts>, g: GroundFacts, gateOf: (FlightFacts) -> GameVerdict): Map<String, RuleProgress> {
        val out = HashMap<String, RuleProgress>()
        for (r in live(rules, g)) {
            val total = if (r.metric.ground) groundRule(r, g).second
                else flightRule(r, flights.filter { inScope(it, r.scope) && allows(gateOf(it), r.grade) }).second
            total ?: continue
            out[r.id] = RuleProgress(r.id, total, r.thresholds.sorted().firstOrNull { total + 1e-9 < it })
        }
        return out
    }

    private fun earnedFrom(r: Rule, tier: Double?, each: String?, f: FlightFacts) =
        Earned(key(r, tier, each), r.id, r.rev, tier.takeIf { r.tiers.isNotEmpty() }, each, listOf(f.id), f.takeoffMs, f.trust != Trust.RECORDED)

    /** A running total: the flight at which it crossed each threshold, and the total over every flight. */
    private fun running(r: Rule, flights: List<FlightFacts>, add: (FlightFacts, MutableSet<String>) -> Double): Measured {
        val out = ArrayList<Earned>()
        val seen = HashSet<String>()
        var total = 0.0
        val left = r.thresholds.sorted().toMutableList()
        for (f in flights) {
            total += add(f, seen)
            while (left.isNotEmpty() && total + 1e-9 >= left[0]) out += earnedFrom(r, left.removeAt(0), null, f)
        }
        return out to total
    }

    private fun count(r: Rule, flights: List<FlightFacts>, yes: (FlightFacts) -> Boolean) = running(r, flights) { f, _ -> if (yes(f)) 1.0 else 0.0 }

    private fun distinct(r: Rule, flights: List<FlightFacts>, value: (FlightFacts) -> String?) =
        running(r, flights) { f, seen -> value(f)?.takeIf { it.isNotEmpty() }?.let { if (seen.add(it)) 1.0 else 0.0 } ?: 0.0 }

    /** G1: a first: for each threshold, the first flight whose own value reaches it. No running total. */
    private fun first(r: Rule, flights: List<FlightFacts>, value: (FlightFacts) -> Double): Measured =
        r.thresholds.sorted().mapNotNull { t -> flights.firstOrNull { value(it) + 1e-9 >= t }?.let { earnedFrom(r, t, null, it) } } to null

    /** Once per site, region or the first: the first flight with each value. */
    private fun eachOf(r: Rule, flights: List<FlightFacts>, value: (FlightFacts) -> String?): Measured =
        (if (r.each == null) flights.firstOrNull { value(it) != null }?.let { listOf(earnedFrom(r, null, null, it)) }.orEmpty()
        else flights.mapNotNull { f -> value(f)?.let { it to f } }.distinctBy { it.first }.map { (k, f) -> earnedFrom(r, null, k, f) }) to null

    private fun flightRule(r: Rule, flights: List<FlightFacts>): Measured = when (r.metric) {
        Metric.FLIGHTS -> running(r, flights) { _, _ -> 1.0 }
        Metric.AIRTIME_H -> running(r, flights) { f, _ -> f.airtimeS / 3600.0 }
        Metric.SITES_FLOWN -> distinct(r, flights) { it.siteKey }
        Metric.READINESS_BEFORE_FLIGHT -> count(r, flights) { it.readinessBefore }
        Metric.PREFLIGHT_BEFORE_FLIGHT -> count(r, flights) { ActivityKind.PREFLIGHT_DONE in it.habitsBefore }
        Metric.ATLAS_SITE_FLOWN -> eachOf(r, flights, if (r.each == Each.REGION) { f -> f.atlasRegionId } else { f -> f.atlasSiteId })
        // G1
        Metric.THERMAL_FLIGHTS -> count(r, flights) { it.thermals > 0 }
        Metric.SIV_COURSE -> count(r, flights) { it.sivCourse }
        Metric.LANDED_BY_CHOICE -> count(r, flights) { it.landedByChoice }
        Metric.BREATHING_BEFORE_FLIGHT -> count(r, flights) { ActivityKind.BREATHING_DONE in it.habitsBefore }
        Metric.RATED_FLIGHTS -> count(r, flights) { it.rated }
        Metric.SEASON_OPENER -> count(r, flights) { it.seasonOpener }
        Metric.TOUR_FLIGHTS -> count(r, flights) { it.tour != null && it.tour.sample != true }
        Metric.FLYING_DAYS -> distinct(r, flights) { it.day }
        Metric.COUNTRIES -> distinct(r, flights) { it.country }
        Metric.BRIEFED -> eachOf(r, flights) { f -> f.atlasSiteId?.takeIf { f.briefedFirst } }
        Metric.THERMAL_GAIN_M -> first(r, flights) { it.bestGainM }
        Metric.SINGLE_FLIGHT_H -> first(r, flights) { it.airtimeS / 3600.0 }
        Metric.FREE_DISTANCE_KM -> first(r, flights) { it.xcFreeKm }
        Metric.TRIANGLE_KM -> first(r, flights) { it.xcTriKm }
        else -> emptyList<Earned>() to null
    }

    private const val DAY = 86_400_000L

    /** A ground running total over dated amounts: the date at which it crossed each threshold. */
    private fun groundRunning(r: Rule, items: List<Triple<Long, Double, String?>>): Measured {
        val out = ArrayList<Earned>()
        var total = 0.0
        val left = r.thresholds.sorted().toMutableList()
        for ((t, amount, ref) in items.sortedWith(compareBy({ it.first }, { it.third }))) {
            total += amount
            while (left.isNotEmpty() && total + 1e-9 >= left[0]) {
                val tier = left.removeAt(0)
                out += Earned(key(r, tier, null), r.id, r.rev, tier.takeIf { r.tiers.isNotEmpty() }, null, emptyList(), t, history = false, ref = ref)
            }
        }
        return out to total
    }

    /**
     * G1: the Good Calls that count, in time order: at most one a calendar day and three a week (Monday to Sunday,
     * the phone's local calendar). Later calls on a full day or week are kept by the store but do not count.
     */
    fun countedCalls(calls: List<GoodCallFact>, zone: String): List<GoodCallFact> {
        val z = runCatching { java.time.ZoneId.of(zone) }.getOrDefault(java.time.ZoneOffset.UTC)
        val days = HashSet<java.time.LocalDate>()
        val weeks = HashMap<java.time.LocalDate, Int>()
        val out = ArrayList<GoodCallFact>()
        for (c in calls.sortedWith(compareBy({ it.t }, { it.id }))) {
            val d = java.time.Instant.ofEpochMilli(c.t).atZone(z).toLocalDate()
            val monday = d.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
            if (d in days || (weeks[monday] ?: 0) >= 3) continue
            days += d; weeks[monday] = (weeks[monday] ?: 0) + 1; out += c
        }
        return out
    }

    private fun groundRule(r: Rule, g: GroundFacts): Measured {
        // Nothing dated more than a day ahead of the phone's clock counts (a wrong date is not a shortcut).
        val log = g.groundLog.filter { it.t <= g.nowMs + DAY }
        fun logged(kind: GroundKind, amount: (GroundEntry) -> Double = { 1.0 }) =
            groundRunning(r, log.filter { it.kind == kind }.map { Triple(it.t, amount(it), "ground:${it.id}") })
        when (r.metric) {
            Metric.GROUND_HANDLING_H -> return logged(GroundKind.GROUND_HANDLING) { it.minutes.coerceIn(0, 12 * 60) / 60.0 }
            Metric.RESERVE_PRACTICE -> return logged(GroundKind.RESERVE_PRACTICE)
            Metric.WALKED_DOWN -> return logged(GroundKind.WALKED_DOWN)
            Metric.GEAR_CHECKS -> return logged(GroundKind.GEAR_CHECK)
            Metric.READINESS_MORNINGS -> return groundRunning(r, g.readinessDays.filter { it <= g.nowMs + DAY }.map { Triple(it, 1.0, null) })
            Metric.GOOD_CALLS -> return groundRunning(r, countedCalls(g.calls.filter { it.t <= g.nowMs + DAY }, g.zone).map { Triple(it.t, 1.0, "call:${it.id}") })
            Metric.OWN_CALLS -> return groundRunning(r, countedCalls(g.calls.filter { it.t <= g.nowMs + DAY }, g.zone).filter { it.own }.map { Triple(it.t, 1.0, "call:${it.id}") })
            Metric.LICENCE_SKILL -> {
                val signed = g.licenceSkills.filterValues { it <= g.nowMs + DAY }.toList().sortedWith(compareBy({ it.second }, { it.first }))
                val list = if (r.each == Each.SKILL) signed.map { (k, t) -> Earned(key(r, null, k), r.id, r.rev, null, k, emptyList(), t, false, "skill:$k") }
                    else signed.firstOrNull()?.let { (k, t) -> listOf(Earned(key(r, null, null), r.id, r.rev, null, null, emptyList(), t, false, "skill:$k")) }.orEmpty()
                return list to null
            }
            else -> {}
        }
        val since = g.since[r.metric.wire]
        val at: Long = when (r.metric) {
            Metric.SOS_CONTACT_SET -> if (g.sosSet) since ?: g.nowMs else return emptyList<Earned>() to null
            Metric.RETRIEVE_CONTACT_SET -> if (g.retrieveSet) since ?: g.nowMs else return emptyList<Earned>() to null
            Metric.OWN_LIMITS_SET -> if (g.limitsSet) since ?: g.nowMs else return emptyList<Earned>() to null
            Metric.RESERVE_IN_DATE -> {
                val packed = g.reservePackedMs ?: return emptyList<Earned>() to null
                if (packed + g.repackDays * DAY < g.nowMs || packed > g.nowMs + DAY) return emptyList<Earned>() to null
                packed
            }
            Metric.CRASH_DETECTION_ON -> if (g.crashDetectionOn) since ?: g.nowMs else return emptyList<Earned>() to null
            Metric.OFFLINE_MAP_SAVED -> if (g.offlineMapSaved) since ?: g.nowMs else return emptyList<Earned>() to null
            Metric.SAFETY_SETUP -> if (g.sosSet && g.retrieveSet && g.crashDetectionOn && g.offlineMapSaved) since ?: g.nowMs
                else return emptyList<Earned>() to null
            Metric.YEAR_WITH_GARUD -> {
                val install = g.installMs ?: return emptyList<Earned>() to null
                (install + 365 * DAY).takeIf { it <= g.nowMs } ?: return emptyList<Earned>() to null
            }
            else -> return emptyList<Earned>() to null
        }
        return listOf(Earned(key(r, null, null), r.id, r.rev, null, null, emptyList(), at, history = false)) to null
    }

    /**
     * The new state from the old one and what is earned now. Kept: everything already awarded, with the earliest
     * evidence (a raised threshold or a retired rule never takes an award back; flights that are merely absent never
     * do). Revoked: only an award whose evidence flight the pilot deleted (a tombstone) and that nothing else earns
     * now, or one whose rule says "revoke". New: earned and not yet in the state, dated [nowMs].
     * Review fix: a tombstoned flight that is there again (imported again, restored) is a normal flight: its tombstone
     * is cleared first, so an award never flips between runs.
     */
    /**
     * G1 fix X: [ev] without the earned and held items whose ground ref (`ground:<id>`, `call:<id>`) is in
     * [tombstones]: an entry deleted while a run had already read it is not given back by that run.
     */
    fun withoutTombstoned(ev: Evaluation, tombstones: Set<String>): Evaluation {
        fun keep(e: Earned) = e.ref == null || e.ref !in tombstones
        return ev.copy(earned = ev.earned.filter(::keep), held = ev.held.filter(::keep))
    }

    /**
     * G1 fix X: [diff] for a run that may have read a ground entry or call deleted meanwhile. Items from such an
     * entry are dropped ([withoutTombstoned]) and an award of the same key is left exactly as it was (neither taken
     * back nor given), so the next run, which reads the files without the entry, keeps it from another entry or
     * takes it back once, with no flip in between.
     */
    fun diffFresh(state0: GameState, ev: Evaluation, rules: RuleSet, nowMs: Long): Pair<GameState, Diff> {
        val stale = ev.earned.filter { it.ref != null && it.ref in state0.tombstones }.map { it.key }.toSet()
        val (next, d) = diff(state0, withoutTombstoned(ev, state0.tombstones), rules, nowMs)
        if (stale.isEmpty()) return next to d
        val back = d.revoked.filter { it.key in stale && rules.rule(it.ruleId)?.revoke != true }
        if (back.isEmpty()) return next to d
        return next.copy(awards = (next.awards + back).sortedBy { it.key }) to d.copy(kept = d.kept + back, revoked = d.revoked - back.toSet())
    }

    fun diff(state0: GameState, ev: Evaluation, rules: RuleSet, nowMs: Long): Pair<GameState, Diff> {
        val state = state0.copy(tombstones = state0.tombstones - ev.gates.keys)
        val earned = ev.earned.associateBy { it.key }
        val kept = ArrayList<Award>()
        val revoked = ArrayList<Award>()
        for (a in state.awards.sortedBy { it.key }) {
            val e = earned[a.key]
            val rule = rules.rule(a.ruleId)
            // G1: a deleted ground entry or Good Call (tombstone `ground:<id>`, `call:<id>`) counts as deleted evidence too.
            val gone = a.evidenceIds.any { it in state.tombstones } || (a.ref != null && a.ref in state.tombstones)
            when {
                rule?.revoke == true -> revoked += a
                gone && (e == null || e.evidenceIds.any { it in state.tombstones } || (e.ref != null && e.ref in state.tombstones)) -> revoked += a
                else -> {
                    var k = a
                    if (e != null && (gone || e.evidenceMs < a.evidenceMs)) k = k.copy(evidenceIds = e.evidenceIds, evidenceMs = e.evidenceMs, history = e.history, ref = e.ref)
                    kept += k.copy(retired = rule == null || rule.retired)
                }
            }
        }
        val have = state.awards.map { it.key }.toSet()
        val new = ev.earned.filter { it.key !in have }.map {
            Award(it.key, it.ruleId, it.rev, it.tier, it.each, it.evidenceIds, it.evidenceMs, nowMs, it.history, ref = it.ref)
        }
        val next = state.copy(awards = (kept + new).sortedBy { it.key }, rulesVersion = rules.version)
        return next to Diff(new, kept, ev.held, revoked)
    }
}
