package com.paraglidingatlas.garud.game

import android.content.Context
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.Gear
import com.paraglidingatlas.garud.data.Licence
import com.paraglidingatlas.garud.data.LiveSession
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.ManoeuvreStore
import com.paraglidingatlas.garud.data.ManoeuvreType
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.ReadinessStore
import com.paraglidingatlas.garud.data.ScareStore
import com.paraglidingatlas.garud.data.Site
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.data.TerrainSource
import org.json.JSONObject
import java.io.File

/** One flight in the game check: its facts, its gate and its judgement. */
data class GameFlightRow(val facts: FlightFacts, val gate: GameVerdict, val judgement: Judgement?)

/** What a run found, for the game check screen. */
data class GameReport(
    val atMs: Long,
    val stage: PilotStage,
    val rulesVersion: Int,
    val flights: List<GameFlightRow>,
    val state: GameState,
    val diff: Diff,
    val ground: GroundFacts,
    val rules: RuleSet?,
    /** G1, builder A: where each rule stands (the cabinet's "next one" on Craft and Judgement). */
    val progress: Map<String, RuleProgress> = emptyMap()
)

/**
 * G0.3: one run of the engine over the phone's files: the facts (heavy parts cached in files/game/facts.json), the
 * ground facts, the rules, then [Engine.evaluate] and [Engine.diff] into files/game/state.json. Inside [GameSync] only.
 */
object GameRunner {
    private val cacheLock = Any()

    /** The stamp of the files a flight's core comes from. */
    fun stamp(dir: File): Long = listOf(FlightFiles.SUMMARY, FlightFiles.SAMPLES, FlightFiles.IGC, FlightFiles.EVENTS, FlightFiles.CUT,
        FlightFiles.TASK, FlightFiles.SEGMENTS).sumOf { File(dir, it).let { f -> if (f.exists()) f.lastModified() * 31 + f.length() else 3L } } +
        GameFacts.FACTS_VERSION

    /** Each flight's core, from the cache when its files have not changed. Writes the cache back. */
    fun cores(context: Context, root: File, terrain: TerrainSource?, geoid: GeoidSource?): Map<String, FlightCore> = synchronized(cacheLock) {
        val file = File(GameFiles.dir(context), GameStore.FACTS)
        val cache = GameFacts.decodeCache(GameFiles.readOrNull(file))
        val out = HashMap<String, Pair<Long, FlightCore>>()
        for (dir in (root.listFiles() ?: emptyArray()).filter { it.isDirectory && !it.name.startsWith(".") }) {
            if (GameSync.inAir()) break
            // The segments first: they write their own cache, which is part of the stamp.
            val seg = runCatching { SegmentCache.load(dir, terrain, geoid) }.getOrNull() ?: continue
            val st = stamp(dir)
            val hit = cache[dir.name]?.takeIf { it.first == st }
            if (hit != null) { out[dir.name] = hit; continue }
            val core = runCatching {
                val f = FlightFiles.read(dir) ?: return@runCatching null
                GameFacts.core(dir.name, f.samples, f.events, seg.segments, FlightFiles.readTask(dir))
            }.getOrNull() ?: continue
            out[dir.name] = st to core
        }
        if (out != cache) runCatching { GameFiles.writeAtomic(file, GameFacts.encodeCache(out)) }
        out.mapValues { it.value.second }
    }

    private fun inputs(context: Context, root: File, core: FlightCore, scared: Set<String>, sites: List<Site>): FlightInputs {
        val dir = File(root, core.id)
        val metaJson = runCatching { JSONObject(File(dir, FlightFiles.META).readText()) }.getOrNull()
        val meta = metaJson?.let { runCatching { FlightFiles.metaFrom(it) }.getOrNull() }
        val man = runCatching { ManoeuvreStore.read(File(dir, ManoeuvreStore.FILE)) }.getOrNull()
        return FlightInputs(
            core = core, metaDemo = meta?.demo == true, mockFixes = meta?.mockFixes ?: 0, imported = meta?.imported == true,
            importedMs = meta?.importedMs ?: if (meta?.imported == true) File(dir, FlightFiles.META).lastModified().takeIf { it > 0 } else null,
            judgement = Judge.read(dir), rated = FlightFiles.readNotes(dir).rating != null, tour = FlightFiles.readTour(dir),
            sivCourse = man?.sivCourse == true, reserveThrow = man?.tags?.any { it.type == ManoeuvreType.RESERVE } == true,
            scareMarked = core.id in scared, liveTracking = File(dir, LiveSession.FILE).exists(),
            crashAlarm = crashAlarmIn(dir),
            // G1
            landedByChoice = LandedChoice.read(dir),
            country = Passport.countryOf(core.lat, core.lon, sites, Judge.read(dir)?.timezone)
        )
    }

    /** Review fix: a crash alarm marker anywhere in the recorded events (a cut never hides one). */
    fun crashAlarmIn(dir: File): Boolean = runCatching {
        val f = File(dir, FlightFiles.EVENTS)
        f.exists() && FlightFiles.parseEvents(f.readText()).any { it is FlightEvent.Marker && it.text == FlightEvent.CRASH_ALARM }
    }.getOrDefault(false)

    /** G1: an offline terrain or airspace area is saved on the phone (map tiles alone are a cache, not counted). */
    fun offlineSaved(context: Context): Boolean = listOf("terrain", "airspace").any { d ->
        File(context.filesDir, d).walkTopDown().maxDepth(3).any { it.isFile && it.length() > 0 }
    }

    /** The ground facts now; [since] keeps when each first became true. */
    fun ground(context: Context, prefs: Prefs, stage: PilotStage, history: List<LimitsEntry>, since: Map<String, Long>, nowMs: Long): GroundFacts {
        val gear = Gear.read(File(context.filesDir, Gear.FILE))
        val limitsSet = PersonalLimits.of(prefs).setByMe.isNotEmpty()
        val limitsSince = history.firstOrNull { it.limits.setByMe.isNotEmpty() }?.t
        val install = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrNull()
        val g = GroundFacts(
            sosSet = Sos.contact.value != null, retrieveSet = prefs.retrieveNumber.isNotBlank(), limitsSet = limitsSet,
            reservePackedMs = gear.reservePackedMs, repackDays = gear.repackDays, lineCheckMs = gear.wingCheckMs,
            licenceSkills = runCatching { Licence.decodeDates(prefs.licenceSkills) }.getOrDefault(emptyMap()),
            stage = stage, installMs = install, nowMs = nowMs,
            crashDetectionOn = prefs.crashOn, offlineMapSaved = offlineSaved(context) // G1
        )
        return g.copy(since = GroundSince.update(g, since, limitsSince))
    }

    fun evaluate(
        context: Context, root: File, entries: List<LogbookEntry>, sites: List<Site>, prefs: Prefs, stage: PilotStage,
        state: GameState, nowMs: Long
    ): GameReport? {
        val cores = cores(context, root, LogbookIndex.terrain(context), LogbookIndex.geoid(context))
        if (GameSync.inAir()) return null
        val scared = runCatching { ScareStore.load(context).map { it.flightId }.toSet() }.getOrDefault(emptySet())
        val ins = cores.values.map { inputs(context, root, it, scared, sites) }
        val gear = Gear.read(File(context.filesDir, Gear.FILE))
        val readiness = runCatching { ReadinessStore.load(context) }.getOrDefault(emptyList())
        val groundLog = runCatching { GroundStore.load(context) }.getOrDefault(emptyList()) // G1, builder D
        val facts = GameFacts.build(ins, readiness, ActivityStore.load(context), state.gameStartMs, gear.reservePackedMs, sites,
            groundLog = groundLog)
        val history = LimitsHistoryStore.load(context)
        val ground = ground(context, prefs, stage, history, state.groundSeen, nowMs).copy(
            // G1: the ground log and Good Calls (builder D), readiness mornings, and the phone's zone.
            groundLog = groundLog, calls = runCatching { CallStore.facts(context) }.getOrDefault(emptyList()),
            readinessDays = GroundSince.readinessDays(readiness), zone = java.util.TimeZone.getDefault().id
        )
        val rules = RulesStore.load(context)
        val ev = if (rules != null) Engine.evaluate(rules, facts, ground) else Evaluation(emptyList(), emptyList(), facts.associate { it.id to Engine.gate(it) })
        var report: GameReport? = null
        GameStore.update(context) { s ->
            val base = s.copy(groundSeen = ground.since)
            // G1 fix X: a ground entry or call deleted while this run read the files earns nothing here.
            val (next, diff) = if (rules != null) Engine.diffFresh(base, ev, rules, nowMs) else base to Diff(emptyList(), base.awards, emptyList(), emptyList())
            report = GameReport(nowMs, stage, rules?.version ?: 0,
                facts.sortedByDescending { it.takeoffMs }.map { f -> GameFlightRow(f, ev.gates[f.id] ?: Engine.gate(f), ins.firstOrNull { it.core.id == f.id }?.judgement) },
                next, diff, ground, rules, ev.progress) // G1, builder A: ev.progress
            next
        }
        return report
    }
}

/** When each ground fact was first seen true. Pure. */
object GroundSince {
    fun update(g: GroundFacts, since: Map<String, Long>, limitsSince: Long?): Map<String, Long> {
        val out = since.toMutableMap()
        fun mark(m: Metric, on: Boolean, at: Long?) { if (on && m.wire !in out) out[m.wire] = at ?: g.nowMs }
        mark(Metric.SOS_CONTACT_SET, g.sosSet, null)
        mark(Metric.RETRIEVE_CONTACT_SET, g.retrieveSet, null)
        mark(Metric.OWN_LIMITS_SET, g.limitsSet, limitsSince)
        // G1
        mark(Metric.CRASH_DETECTION_ON, g.crashDetectionOn, null)
        mark(Metric.OFFLINE_MAP_SAVED, g.offlineMapSaved, null)
        mark(Metric.SAFETY_SETUP, g.sosSet && g.retrieveSet && g.crashDetectionOn && g.offlineMapSaved, null)
        return out
    }

    /** G1: the first readiness check of each phone calendar day, sample body data left out. */
    fun readinessDays(checks: List<com.paraglidingatlas.garud.data.ReadinessCheck>, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): List<Long> =
        checks.filter { !it.sampleBody }.sortedBy { it.timeMs }
            .distinctBy { java.time.Instant.ofEpochMilli(it.timeMs).atZone(zone.toZoneId()).toLocalDate() }.map { it.timeMs }
}
