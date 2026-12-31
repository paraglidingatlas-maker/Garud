package com.paraglidingatlas.garud.game

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

// G1, builder D: active weeks this season and season goals (files/game/season.json). Pure apart from SeasonStore.
// Not a streak: weeks are counted, never chained; an empty week takes nothing away; a pause only changes the words.

/** A season: the calendar year, or 1 July to 30 June in the southern hemisphere. [startYear]: the year it starts. */
data class Season(val startYear: Int, val southern: Boolean) {
    val start: LocalDate get() = if (southern) LocalDate.of(startYear, 7, 1) else LocalDate.of(startYear, 1, 1)
    /** The first day after the season. */
    val end: LocalDate get() = start.plusYears(1)
    /** "2026", or "2026/27" in the south. */
    val label: String get() = if (southern) String.format(Locale.UK, "%d/%02d", startYear, (startYear + 1) % 100) else "$startYear"
    fun contains(d: LocalDate) = !d.isBefore(start) && d.isBefore(end)

    companion object {
        fun of(d: LocalDate, southern: Boolean) = Season(if (southern && d.monthValue < 7) d.year - 1 else d.year, southern)
        fun of(ms: Long, southern: Boolean, zone: ZoneId) = of(Instant.ofEpochMilli(ms).atZone(zone).toLocalDate(), southern)
    }
}

/** Why the pilot paused (one tap). Only the words change. */
enum class PauseReason(val label: String) { OFF_SEASON("off-season"), INJURY("injury"), TRAVEL("travel") }

data class Pause(val reason: PauseReason, val sinceMs: Long)

/** What can make a week active. */
enum class WeekKind(val label: String) {
    FLIGHT(tr("a flight")), GROUND_HANDLING(tr("ground handling")), GEAR_CHECK(tr("a gear check")), RESERVE_DRILL(tr("reserve practice")),
    WALKED_DOWN(tr("a walk down")), BRIEFING(tr("a site briefing")), GOOD_CALL(tr("a Good Call"))
}

/** One dated thing that can make its week active. [minutes]: ground handling only. */
data class WeekItem(val t: Long, val kind: WeekKind, val minutes: Int = 0)

/** One active week: its Monday and what made it active. */
data class ActiveWeek(val monday: LocalDate, val kinds: Set<WeekKind>)

object Weeks {
    /** Ground handling makes a week active from this many minutes in it. */
    const val GROUND_MIN = 20
    private const val DAY = 86_400_000L

    /**
     * Review fix: a flight counts when its game gate allows green items (green only or full): real, not outside the
     * limits, judged, not held, not a sample tour, with a segment that counts. [gate]: the engine's, else worked out.
     */
    fun flightCounts(f: FlightFacts, gate: GameVerdict = Engine.gate(f)): Boolean =
        Engine.inScope(f, Scope.ANY) && Engine.allows(gate, Grade.GREEN)

    /**
     * Everything that can make a week active, from the engine's facts (with its [gates] by flight id), the ground log,
     * the activity log (site briefings read, not only opened) and the calls.
     */
    fun items(
        flights: List<FlightFacts>, ground: List<GroundEntry>, activity: List<ActivityEntry>, calls: List<GoodCallFact>,
        gates: Map<String, GameVerdict> = emptyMap()
    ): List<WeekItem> =
        flights.filter { flightCounts(it, gates[it.id] ?: Engine.gate(it)) }.map { WeekItem(it.takeoffMs, WeekKind.FLIGHT) } +
            ground.map {
                when (it.kind) {
                    GroundKind.GROUND_HANDLING -> WeekItem(it.t, WeekKind.GROUND_HANDLING, it.minutes)
                    GroundKind.GEAR_CHECK -> WeekItem(it.t, WeekKind.GEAR_CHECK)
                    GroundKind.RESERVE_PRACTICE -> WeekItem(it.t, WeekKind.RESERVE_DRILL)
                    GroundKind.WALKED_DOWN -> WeekItem(it.t, WeekKind.WALKED_DOWN)
                }
            } +
            activity.filter { it.kind == ActivityKind.SITE_READ }.map { WeekItem(it.t, WeekKind.BRIEFING) } +
            calls.map { WeekItem(it.t, WeekKind.GOOD_CALL) }

    fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /**
     * The active weeks of [season] (Monday to Sunday, phone calendar [zone]): a week with any one item, or with
     * [GROUND_MIN] minutes of ground handling in all. Only days inside the season count, so a week across New Year
     * (or 1 July) counts in the season of the day that made it active. Nothing dated after [nowMs] plus a day counts.
     */
    fun active(items: List<WeekItem>, season: Season, zone: ZoneId, nowMs: Long): List<ActiveWeek> {
        val byWeek = items.filter { it.t <= nowMs + DAY }
            .map { Instant.ofEpochMilli(it.t).atZone(zone).toLocalDate() to it }
            .filter { season.contains(it.first) }
            .groupBy({ monday(it.first) }, { it.second })
        return byWeek.mapNotNull { (mon, list) ->
            val gh = list.filter { it.kind == WeekKind.GROUND_HANDLING }.sumOf { it.minutes.coerceIn(0, 12 * 60) }
            val kinds = list.map { it.kind }.filter { it != WeekKind.GROUND_HANDLING }.toMutableSet()
            if (gh >= GROUND_MIN) kinds += WeekKind.GROUND_HANDLING
            if (kinds.isEmpty()) null else ActiveWeek(mon, kinds)
        }.sortedBy { it.monday }
    }

    /** "Active weeks this season: 9". */
    fun headline(n: Int): String = tr("Active weeks this season: {0}", n)

    /** The line under it: what counts, or the pause. Never "in a row", never a loss. */
    fun sub(pause: Pause?, zone: ZoneId): String = if (pause == null)
        tr("A week counts with any one of: a flight not outside your limits, {0} minutes of ground handling, ", GROUND_MIN) +
            tr("a gear check, reserve practice, a site briefing or a Good Call. An empty week takes nothing away.")
    else tr("Paused for {0} since {1}. Nothing is lost while you are away; ", pause.reason.label, day(pause.sinceMs, zone)) +
        tr("the count carries on when you are back.")

    /** "This week: ground handling and a gear check", or null when nothing yet (nothing is said then). */
    fun thisWeek(weeks: List<ActiveWeek>, nowMs: Long, zone: ZoneId): String? {
        val mon = monday(Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate())
        val w = weeks.firstOrNull { it.monday == mon } ?: return null
        val words = WeekKind.entries.filter { it in w.kinds }.map { it.label }
        return tr("This week: ") + if (words.size <= 1) words.joinToString() else words.dropLast(1).joinToString(", ") + " and " + words.last()
    }

    fun day(ms: Long, zone: ZoneId): String =
        Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("d MMM", com.paraglidingatlas.garud.data.Lang.locale))
}

// ---------- season goals ----------

/**
 * A goal the pilot can choose: a ground or habit fact, never a flying outcome (03 section 5, idea 2, with the
 * flying targets left out: no flights, hours, top landings, sites or distances to chase). [target] in its own unit.
 */
enum class GoalKind(val title: String, val target: Int) {
    KITE_SESSIONS(tr("10 ground handling sessions"), 10),
    KITE_HOURS(tr("10 hours of ground handling"), 10),
    RESERVE_PRACTICE(tr("Reserve throw practised (clinic, simulator or SIV)"), 1),
    HANDLE_DRILL(tr("\"Know your handle\" drill, 3 times"), 3),
    SIV_COURSE(tr("An SIV course"), 1),
    GEAR_CHECK(tr("A full gear check"), 1),
    LIMITS_REVIEWED(tr("Personal limits set or reviewed"), 1),
    BRIEFINGS(tr("Briefings of 3 Atlas sites read"), 3),
    GOOD_CALLS(tr("3 Good Calls, each with a reason"), 3),
    RATED(tr("10 flights rated in the debrief"), 10),
    READINESS(tr("14 mornings with a readiness check"), 14);

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name }
    }
}

/** One chosen goal: [chosenMs] decides its season (with the hemisphere picked now). */
data class SeasonGoal(val id: String, val kind: GoalKind, val chosenMs: Long)

/** What goal progress is counted from (all real facts; samples are left out by the stores and the engine). */
data class GoalFacts(
    val ground: List<GroundEntry> = emptyList(),
    val calls: List<GoodCallFact> = emptyList(),
    /** Atlas site ids whose briefing was read in the site guide (scrolled to the hazards), with when. */
    val briefings: List<Pair<Long, String>> = emptyList(),
    /** Take-off times of real flights rated in the debrief, whose gate allows green items and recorded with Garud. */
    val rated: List<Long> = emptyList(),
    /** Take-off times of real flights on a logged SIV course, whose gate allows green items. */
    val sivFlights: List<Long> = emptyList(),
    /** When the pilot set or changed their own limits. */
    val limitsChanges: List<Long> = emptyList(),
    val readinessDays: List<Long> = emptyList(),
    val zone: String = "UTC"
)

/** [count] of [target]; [doneMs]: when the target was reached, null while open. [from]: the season it was chosen in. */
data class GoalProgress(val goal: SeasonGoal, val count: Double, val target: Int, val doneMs: Long?, val from: Season) {
    val done: Boolean get() = doneMs != null
}

object Goals {
    const val PER_SEASON = 3

    /**
     * The menu for a stage (03 section 5, idea 2), ground and habit goals only. Review fix: [GoalKind.RATED] is no
     * longer offered (it needs flying); one chosen before still shows and counts.
     */
    fun menu(stage: PilotStage): List<GoalKind> = when (stage) {
        PilotStage.STUDENT -> listOf(GoalKind.KITE_HOURS, GoalKind.KITE_SESSIONS, GoalKind.HANDLE_DRILL, GoalKind.BRIEFINGS,
            GoalKind.GEAR_CHECK, GoalKind.READINESS)
        PilotStage.NEW, PilotStage.CLUB -> listOf(GoalKind.KITE_SESSIONS, GoalKind.RESERVE_PRACTICE, GoalKind.LIMITS_REVIEWED,
            GoalKind.HANDLE_DRILL, GoalKind.BRIEFINGS, GoalKind.GEAR_CHECK, GoalKind.GOOD_CALLS, GoalKind.READINESS)
        PilotStage.XC, PilotStage.COMP -> listOf(GoalKind.SIV_COURSE, GoalKind.RESERVE_PRACTICE, GoalKind.KITE_SESSIONS,
            GoalKind.HANDLE_DRILL, GoalKind.GEAR_CHECK, GoalKind.LIMITS_REVIEWED, GoalKind.BRIEFINGS, GoalKind.GOOD_CALLS)
    }

    /** The dated amounts a goal counts. */
    private fun items(k: GoalKind, f: GoalFacts): List<Pair<Long, Double>> {
        fun ground(kind: GroundKind, pick: (GroundEntry) -> Boolean = { true }, amount: (GroundEntry) -> Double = { 1.0 }) =
            f.ground.filter { it.kind == kind && pick(it) }.map { it.t to amount(it) }
        return when (k) {
            GoalKind.KITE_SESSIONS -> ground(GroundKind.GROUND_HANDLING)
            GoalKind.KITE_HOURS -> ground(GroundKind.GROUND_HANDLING) { it.minutes.coerceIn(0, 12 * 60) / 60.0 }
            GoalKind.RESERVE_PRACTICE -> ground(GroundKind.RESERVE_PRACTICE, { it.detail != ReserveDetail.DRILL })
            GoalKind.HANDLE_DRILL -> ground(GroundKind.RESERVE_PRACTICE, { it.detail == ReserveDetail.DRILL })
            GoalKind.SIV_COURSE -> ground(GroundKind.RESERVE_PRACTICE, { it.detail == ReserveDetail.SIV }) + f.sivFlights.map { it to 1.0 }
            GoalKind.GEAR_CHECK -> ground(GroundKind.GEAR_CHECK)
            GoalKind.LIMITS_REVIEWED -> f.limitsChanges.map { it to 1.0 }
            GoalKind.BRIEFINGS -> f.briefings.sortedBy { it.first }.distinctBy { it.second }.map { it.first to 1.0 }
            GoalKind.GOOD_CALLS -> Engine.countedCalls(f.calls, f.zone).map { it.t to 1.0 }
            GoalKind.RATED -> f.rated.map { it to 1.0 }
            GoalKind.READINESS -> f.readinessDays.map { it to 1.0 }
        }
    }

    /**
     * Progress of [g]: everything from the start of the season it was chosen in, so a goal that rolls over keeps what
     * it had and nothing is lost. No end date, no countdown.
     */
    fun progress(g: SeasonGoal, f: GoalFacts, southern: Boolean, nowMs: Long): GoalProgress {
        val zone = runCatching { ZoneId.of(f.zone) }.getOrDefault(java.time.ZoneOffset.UTC)
        val from = Season.of(g.chosenMs, southern, zone)
        val startMs = from.start.atStartOfDay(zone).toInstant().toEpochMilli()
        var total = 0.0
        var done: Long? = null
        for ((t, a) in items(g.kind, f).filter { it.first >= startMs && it.first <= nowMs + DAY_MS }.sortedBy { it.first }) {
            total += a
            if (done == null && total + 1e-9 >= g.kind.target) done = t
        }
        return GoalProgress(g, total, g.kind.target, done, from)
    }

    private const val DAY_MS = 86_400_000L

    /**
     * The goals shown in the season of [nowMs]: those chosen in it (open or done), and ones from earlier seasons still
     * open or reached in this one (rolled over, with what they had).
     */
    fun shown(file: SeasonFile, f: GoalFacts, nowMs: Long): List<GoalProgress> {
        val zone = runCatching { ZoneId.of(f.zone) }.getOrDefault(java.time.ZoneOffset.UTC)
        val south = file.southern == true
        val now = Season.of(nowMs, south, zone)
        val startMs = now.start.atStartOfDay(zone).toInstant().toEpochMilli()
        return file.goals.filter { it.id !in file.removed }.map { progress(it, f, south, nowMs) }
            .filter { it.from == now || (it.from.start.isBefore(now.start) && (it.doneMs == null || it.doneMs >= startMs)) }
            .sortedWith(compareBy({ it.done }, { it.goal.chosenMs }))
    }

    /** A goal can be added while fewer than three are open and fewer than three were chosen this season. */
    fun canAdd(shown: List<GoalProgress>, nowSeason: Season): Boolean =
        shown.count { !it.done } < PER_SEASON && shown.count { it.from == nowSeason } < PER_SEASON

    /** The menu without what is open now. */
    fun offer(stage: PilotStage, shown: List<GoalProgress>): List<GoalKind> =
        menu(stage).filter { k -> shown.none { it.goal.kind == k && !it.done } }

    /** "4 of 10", "2.5 of 10 h", "Done 3 May". */
    fun line(p: GoalProgress, zone: ZoneId): String = when {
        p.doneMs != null -> tr("Done ") + Instant.ofEpochMilli(p.doneMs).atZone(zone).format(DateTimeFormatter.ofPattern("d MMM yyyy", com.paraglidingatlas.garud.data.Lang.locale))
        p.goal.kind == GoalKind.KITE_HOURS -> String.format(Locale.UK, "%.1f of %d h", p.count, p.target)
        else -> "${p.count.toInt()} of ${p.target}"
    }
}

// ---------- season.json ----------

/**
 * files/game/season.json: the hemisphere ([southern], null until picked: northern), the pause ([pauseMs]: when it
 * was last set or lifted), the chosen goals and the ids removed.
 */
data class SeasonFile(
    val southern: Boolean? = null,
    val pause: Pause? = null,
    val pauseMs: Long = 0L,
    val goals: List<SeasonGoal> = emptyList(),
    val removed: Set<String> = emptySet()
)

object SeasonJson {
    const val VERSION = 1

    fun encode(s: SeasonFile): String = JSONObject().apply {
        put("version", VERSION)
        s.southern?.let { put("southern", it) }
        s.pause?.let { put("pause", JSONObject().put("reason", it.reason.name).put("since", it.sinceMs)) }
        put("pauseMs", s.pauseMs)
        put("goals", JSONArray().apply { s.goals.sortedBy { it.chosenMs }.forEach { put(JSONObject().put("id", it.id).put("kind", it.kind.name).put("chosenMs", it.chosenMs)) } })
        put("removed", JSONArray().apply { s.removed.sorted().forEach { put(it) } })
    }.toString()

    /** G1 fix X: the text is a season file this version can read (else it is set aside before a write). */
    fun reads(text: String): Boolean = runCatching { JSONObject(text) }.isSuccess

    /** A missing or broken file reads as the defaults; a broken goal is left out. */
    fun decode(text: String?): SeasonFile {
        if (text.isNullOrBlank()) return SeasonFile()
        return runCatching {
            val o = JSONObject(text)
            val pause = o.optJSONObject("pause")?.let { p ->
                PauseReason.entries.firstOrNull { it.name == p.optString("reason") }?.let { Pause(it, p.optLong("since")) }
            }
            val goals = o.optJSONArray("goals")?.let { a ->
                (0 until a.length()).mapNotNull { i ->
                    val g = a.optJSONObject(i) ?: return@mapNotNull null
                    val k = GoalKind.of(g.optString("kind")) ?: return@mapNotNull null
                    val id = g.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    SeasonGoal(id, k, g.optLong("chosenMs"))
                }
            }.orEmpty()
            val removed = o.optJSONArray("removed")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } }.orEmpty()
            SeasonFile(if (o.has("southern")) o.optBoolean("southern") else null, pause, o.optLong("pauseMs", 0L),
                goals.distinctBy { it.id }, removed.toSet())
        }.getOrDefault(SeasonFile())
    }

    /**
     * The phone's file [a] and a restored one [b]: the hemisphere this phone picked (else the restored one), the
     * pause set or lifted last, the union of goals by id (earliest date) and of removed ids.
     */
    fun merge(a: SeasonFile, b: SeasonFile): SeasonFile {
        val p = if (b.pauseMs > a.pauseMs) b else a
        val removed = a.removed + b.removed
        val goals = (a.goals + b.goals).groupBy { it.id }.values.map { l -> l.minBy { it.chosenMs } }
        return SeasonFile(a.southern ?: b.southern, p.pause, p.pauseMs, goals.sortedBy { it.chosenMs }, removed)
    }
}

/** The season file on the phone. */
object SeasonStore {
    const val FILE = "season.json"
    private val lock = Any()

    fun file(context: Context) = File(GameFiles.dir(context), FILE)

    fun load(context: Context): SeasonFile = synchronized(lock) { SeasonJson.decode(GameFiles.readOrNull(file(context))) }

    /** Reads, changes and writes under the lock; nothing while recording or armed. Returns what is kept. */
    fun update(context: Context, change: (SeasonFile) -> SeasonFile): SeasonFile {
        if (GameSync.inAir()) return load(context)
        val next = synchronized(lock) {
            val n = change(load(context))
            GameFiles.setAsideIfBroken(file(context)) { SeasonJson.reads(it) } // G1 fix X
            GameFiles.writeAtomic(file(context), SeasonJson.encode(n))
            n
        }
        GameSync.poke(context)
        return next
    }

    fun mergeIn(context: Context, other: SeasonFile) = synchronized(lock) {
        val here = load(context)
        GameFiles.setAsideIfBroken(file(context)) { SeasonJson.reads(it) } // G1 fix X
        GameFiles.writeAtomic(file(context), SeasonJson.encode(SeasonJson.merge(here, other)))
    }
}
