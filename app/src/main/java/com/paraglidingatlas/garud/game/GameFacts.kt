package com.paraglidingatlas.garud.game

import com.paraglidingatlas.garud.data.Budget
import com.paraglidingatlas.garud.data.Currency
import com.paraglidingatlas.garud.data.CurrencyKind
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightTask
import com.paraglidingatlas.garud.data.ReadinessCheck
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Site
import com.paraglidingatlas.garud.data.SiteGeo
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.TaskGeo
import com.paraglidingatlas.garud.data.TaskProgress
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.XcPoint
import com.paraglidingatlas.garud.data.XcScorer
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone
import com.paraglidingatlas.garud.l10n.tr

// G0.1: what the game knows about each flight and about the pilot on the ground (05, sections 1.7 and 3.3). Pure.

/** How far a flight can be trusted (05, section 1.7). */
enum class Trust(val text: String) {
    SAMPLE(tr("Sample: never counts")),
    MOCK(tr("Mock location: never counts")),
    HISTORY(tr("From your history")),
    FRESH_IMPORT(tr("Imported within 92 days")),
    RECORDED(tr("Recorded with Garud"))
}

/** Why a flight's awards wait (03, rule 21). Review fix: a crash alarm marker saved with the flight holds it too. */
enum class HeldReason(val text: String) {
    RESERVE_THROW(tr("Reserve throw logged")), SCARE_MARKED(tr("Scare marked")), CRASH_ALARM(tr("Crash alarm went off"))
}

/**
 * The heavy part of a flight's facts, worked out once from its samples and cached in files/game/facts.json:
 * take-off and landing (GPS time), airtime over the plausible segments, XC free distance over the flown segments
 * (estimated with [Budget.LIVE]), thermals and the best gain in one, and a task goal made with its optimised distance.
 */
data class FlightCore(
    val id: String,
    val takeoffMs: Long,
    val landingMs: Long,
    val lat: Double,
    val lon: Double,
    val airtimeS: Long,
    val segments: List<FlightSegment>,
    val baro: Boolean,
    val pulse: Boolean,
    val xcFreeKm: Double,
    val thermals: Int,
    val bestGainM: Double,
    val taskGoalKm: Double? = null,
    /** Pack C: the perimeter of the best closed triangle (flat or FAI) over the flown segments, 0 when none. */
    val xcTriKm: Double = 0.0
) {
    /** Segments that count for the game (review fix: the game's answer, not the logbook's). */
    val segmentsKept: Int get() = segments.count { it.countsForGame }
    val dropped: List<SegmentCheck> get() = segments.filter { !it.countsForGame }.map { it.check }
}

/** Everything read from one flight's folder besides the core. */
data class FlightInputs(
    val core: FlightCore,
    val metaDemo: Boolean = false,
    val mockFixes: Int = 0,
    val imported: Boolean = false,
    /** When it was imported (for imports before G0, the meta file's date). */
    val importedMs: Long? = null,
    val judgement: Judgement? = null,
    val rated: Boolean = false,
    val tour: com.paraglidingatlas.garud.data.TourTag? = null,
    val sivCourse: Boolean = false,
    val reserveThrow: Boolean = false,
    val scareMarked: Boolean = false,
    val liveTracking: Boolean = false,
    /** Review fix: a crash alarm marker is in the flight's events. */
    val crashAlarm: Boolean = false,
    /** G1 (builder D): "Landed early by choice" set on the debrief (choice.json). */
    val landedByChoice: Boolean = false,
    /** G1 (builder C): the country flown in (ISO 3166 alpha-2), when known. */
    val country: String? = null
)

/** One flight as the engine sees it. */
data class FlightFacts(
    val id: String,
    val takeoffMs: Long,
    val landingMs: Long,
    val airtimeS: Long,
    val trust: Trust,
    val baro: Boolean,
    val pulse: Boolean,
    val lat: Double,
    val lon: Double,
    /** 1 km cluster of take-offs, from the coordinates only (never the editable site name). */
    val siteKey: String,
    val atlasSiteId: String?,
    val atlasRegionId: String?,
    val xcFreeKm: Double,
    val thermals: Int,
    val bestGainM: Double,
    val rated: Boolean,
    val judgeState: JudgeState,
    val judgeSource: JudgeSource,
    val verdict: Verdict?,
    val gameVerdict: Verdict?,
    val readinessBefore: Boolean,
    val habitsBefore: Set<ActivityKind>,
    val liveTracking: Boolean,
    val tour: com.paraglidingatlas.garud.data.TourTag?,
    val sivCourse: Boolean,
    val taskGoalKm: Double?,
    val segmentsKept: Int,
    val dropped: List<SegmentCheck>,
    val currency: Set<CurrencyKind>,
    val newSite: Boolean,
    val landedBeforeSunset: Boolean?,
    val held: Set<HeldReason>,
    val heldReleased: Boolean,
    // ---- G1 (lead pre-work) ----
    /** "Landed early by choice" on the debrief. */
    val landedByChoice: Boolean = false,
    /** Pack C: the best closed triangle of the flight in km, 0 when none. */
    val xcTriKm: Double = 0.0,
    /** The first flight at its Atlas site (history included) with the site guide opened before take-off. */
    val briefedFirst: Boolean = false,
    /** The first flight after 60 days or more without one, with a ground handling session in between. */
    val seasonOpener: Boolean = false,
    /** The local calendar day of take-off ("2026-12-25"), in the take-off place's zone when known. */
    val day: String = "",
    /** ISO 3166 alpha-2, when known. */
    val country: String? = null
) {
    /** Opened a decision screen or did a readiness check before take-off (amber gate, item 4). */
    val decisionBefore: Boolean get() = readinessBefore || habitsBefore.any { it in DECISION }

    companion object {
        val DECISION = setOf(ActivityKind.GONOGO_OPENED, ActivityKind.FLYABLE_OPENED, ActivityKind.PREFLIGHT_DONE)
    }
}

/** The pilot on the ground. [since]: when each ground fact was first seen true, by metric wire name. */
data class GroundFacts(
    val sosSet: Boolean = false,
    val retrieveSet: Boolean = false,
    val limitsSet: Boolean = false,
    val reservePackedMs: Long? = null,
    val repackDays: Int = 180,
    val lineCheckMs: Long? = null,
    val licenceSkills: Map<String, Long> = emptyMap(),
    val stage: PilotStage = PilotStage.NEW,
    val installMs: Long? = null,
    val nowMs: Long = 0L,
    /** First seen true, by ground metric wire name. */
    val since: Map<String, Long> = emptyMap(),
    // ---- G1 (lead pre-work) ----
    /** The ground log (builder D). */
    val groundLog: List<GroundEntry> = emptyList(),
    /** Good Calls (builder D). */
    val calls: List<GoodCallFact> = emptyList(),
    /** The first readiness check of each calendar day with one (not sample body data). */
    val readinessDays: List<Long> = emptyList(),
    val crashDetectionOn: Boolean = false,
    val offlineMapSaved: Boolean = false,
    /** The phone's zone (IANA id), for calendar days and weeks of ground facts. */
    val zone: String = "UTC"
)

object GameFacts {
    /** Review fix: 2, game airtime and segments from the game's answer. */
    const val FACTS_VERSION = 3
    /** Imported this long after it was flown or more: history (Open-Meteo's `past_days` reach). */
    const val FRESH_MS = 92 * 24 * 3_600_000L
    /** Take-offs within this of a cluster's first one share its site key. */
    const val SITE_CLUSTER_M = 1_000.0
    /** Ground habits this long before take-off count for it. */
    const val HABIT_WINDOW_MS = 12 * 3_600_000L
    /** G1: a site guide opened this long before the first flight at the site counts as briefed. */
    const val BRIEFED_WINDOW_MS = 30 * 24 * 3_600_000L
    /** G1: a gap this long or more without a flight makes the next flight a season opener candidate. */
    const val SEASON_GAP_MS = 60 * 24 * 3_600_000L
    private const val DAY_MS = 24 * 3_600_000L

    /** The trust level of one flight. [gameStartMs]: the engine's first run (null: not started, so everything is history). */
    fun trust(id: String, metaDemo: Boolean, mockFixes: Int, imported: Boolean, importedMs: Long?, takeoffMs: Long, gameStartMs: Long?): Trust = when {
        DemoFlights.isDemo(id) || metaDemo -> Trust.SAMPLE
        mockFixes > 0 -> Trust.MOCK
        imported -> if (importedMs != null && importedMs - takeoffMs < FRESH_MS) Trust.FRESH_IMPORT else Trust.HISTORY
        gameStartMs == null || takeoffMs < gameStartMs -> Trust.HISTORY
        else -> Trust.RECORDED
    }

    /**
     * Site keys from the coordinates: flights in take-off order, each joining the first cluster whose first take-off is
     * within [SITE_CLUSTER_M], else starting one keyed by its own position. The same flights give the same keys in any order.
     */
    fun siteKeys(points: List<Triple<String, Long, Pair<Double, Double>>>): Map<String, String> {
        val centres = ArrayList<Pair<String, Pair<Double, Double>>>()
        val out = HashMap<String, String>()
        for ((id, _, p) in points.sortedWith(compareBy({ it.second }, { it.first }))) {
            val c = centres.firstOrNull { Stats.haversine(it.second.first, it.second.second, p.first, p.second) <= SITE_CLUSTER_M }
            out[id] = c?.first ?: String.format(java.util.Locale.US, "%.3f,%.3f", p.first, p.second).also { centres += it to p }
        }
        return out
    }

    /**
     * The core of a flight from its fixes and events (cut already applied) and its [segments]: airtime, distance and
     * thermals over the segments that count for the game.
     */
    fun core(id: String, samples: List<Sample>, events: List<FlightEvent>, segments: List<FlightSegment>, task: FlightTask? = null): FlightCore? {
        if (samples.isEmpty()) return null
        val (fix, landing) = JudgeSync.takeoffOf(samples, events) ?: return null
        val flown = segments.filter { it.countsForGame }
        val scores = flown.mapNotNull { seg ->
            val pts = samples.filter { it.t in seg.fromMs..seg.toMs }.map { XcPoint(it.t, it.lat, it.lon) }
            runCatching { XcScorer.score(pts, Budget.LIVE) }.getOrNull()
        }
        val xc = scores.maxOfOrNull { it.free?.km ?: 0.0 } ?: 0.0
        val tri = scores.maxOfOrNull { maxOf(it.flat?.km ?: 0.0, it.fai?.km ?: 0.0) } ?: 0.0
        val inFlown = { t: Long -> flown.any { t in it.fromMs..it.toMs } }
        val left = events.filterIsInstance<FlightEvent.ThermalLeft>().filter { inFlown(it.t) }
        val goalKm = task?.let { t ->
            runCatching {
                val p = TaskProgress(t)
                for (s in samples) if (inFlown(s.t)) p.add(s.t, s.lat, s.lon)
                if (p.goalMs != null) TaskGeo.optimised(t).distM / 1000.0 else null
            }.getOrNull()
        }
        return FlightCore(
            id, fix.t, landing, fix.lat, fix.lon, Plausible.gameAirtimeS(segments), segments,
            baro = samples.any { it.baroAlt != null }, pulse = samples.count { it.hr != null } >= 10,
            xcFreeKm = xc, thermals = left.size, bestGainM = left.maxOfOrNull { it.gainM } ?: 0.0, taskGoalKm = goalKm,
            xcTriKm = tri
        )
    }

    /**
     * Every flight's facts. [readiness]: checks with their times; [activity]: the ground-habit log; [reservePackedMs]:
     * the gear log's last repack (releases a held flight); [zone]: the phone's, for "the same morning".
     */
    fun build(
        inputs: List<FlightInputs>, readiness: List<ReadinessCheck>, activity: List<ActivityEntry>, gameStartMs: Long?,
        reservePackedMs: Long?, sites: List<Site>, zone: TimeZone = TimeZone.getDefault(),
        groundLog: List<GroundEntry> = emptyList()
    ): List<FlightFacts> {
        val trusted = inputs.associate { i ->
            i.core.id to trust(i.core.id, i.metaDemo, i.mockFixes, i.imported, i.importedMs, i.core.takeoffMs, gameStartMs)
        }
        val counted = inputs.filter { trusted[it.core.id] !in setOf(Trust.SAMPLE, Trust.MOCK) }
        val keys = siteKeys(counted.map { Triple(it.core.id, it.core.takeoffMs, it.core.lat to it.core.lon) })
        val order = counted.sortedWith(compareBy({ it.core.takeoffMs }, { it.core.id }))
        return inputs.sortedWith(compareBy({ it.core.takeoffMs }, { it.core.id })).map { i ->
            val c = i.core
            val trust = trusted.getValue(c.id)
            val j = i.judgement
            val earlier = order.filter { it.core.takeoffMs < c.takeoffMs }
            val newSite = earlier.isNotEmpty() && earlier.none { Stats.haversine(it.core.lat, it.core.lon, c.lat, c.lon) <= Currency.NEW_SITE_M }
            val site = SiteGeo.stampAt(sites, c.lat, c.lon) // G1, builder C: the passport stamp rule (5 km of a take-off, or the area radius)
            val habits = activity.filter { it.t in (c.takeoffMs - HABIT_WINDOW_MS)..c.takeoffMs }.map { it.kind }.toSet()
            val ready = readiness.any { r ->
                !r.sampleBody && r.timeMs <= c.takeoffMs && Currency.calendarDays(r.timeMs, c.takeoffMs, zone) == 0
            }
            val held = buildSet {
                if (i.reserveThrow) add(HeldReason.RESERVE_THROW)
                if (i.scareMarked) add(HeldReason.SCARE_MARKED)
                if (i.crashAlarm) add(HeldReason.CRASH_ALARM)
            }
            // G1: briefed (first flight at this Atlas site, guide opened in the 30 days before take-off).
            val briefed = site != null && earlier.none { e -> SiteGeo.stampAt(sites, e.core.lat, e.core.lon)?.id == site.id /* G1, builder C */ } &&
                activity.any { (it.kind == ActivityKind.SITE_OPENED || it.kind == ActivityKind.SITE_READ) && it.id == site.id &&
                    it.t in (c.takeoffMs - BRIEFED_WINDOW_MS)..c.takeoffMs }
            // G1: season opener (60 days without a flight, a ground handling session between the last landing and this take-off).
            val prev = earlier.maxByOrNull { it.core.landingMs }
            val opener = prev != null && c.takeoffMs - prev.core.landingMs >= SEASON_GAP_MS &&
                groundLog.any { it.kind == GroundKind.GROUND_HANDLING && it.t > prev.core.landingMs && it.t < c.takeoffMs }
            val zoneHere = j?.let { Judge.zoneOf(it.timezone, it.utcOffsetS) } ?: zone.toZoneId()
            val day = java.time.Instant.ofEpochMilli(c.takeoffMs).atZone(zoneHere).toLocalDate().toString()
            val released = held.isNotEmpty() && (
                activity.any { it.kind == ActivityKind.DEBRIEF_OPENED && it.id == c.id && it.t >= c.landingMs + DAY_MS } ||
                    (reservePackedMs != null && reservePackedMs > c.landingMs))
            FlightFacts(
                id = c.id, takeoffMs = c.takeoffMs, landingMs = c.landingMs, airtimeS = c.airtimeS, trust = trust,
                baro = c.baro, pulse = c.pulse, lat = c.lat, lon = c.lon,
                siteKey = keys[c.id] ?: "", atlasSiteId = site?.id, atlasRegionId = site?.regionId,
                xcFreeKm = c.xcFreeKm, xcTriKm = c.xcTriKm, thermals = c.thermals, bestGainM = c.bestGainM, rated = i.rated,
                judgeState = j?.state ?: JudgeState.PENDING, judgeSource = j?.source ?: JudgeSource.NONE,
                verdict = j?.verdict, gameVerdict = j?.gameVerdict,
                readinessBefore = ready, habitsBefore = habits, liveTracking = i.liveTracking, tour = i.tour,
                sivCourse = i.sivCourse, taskGoalKm = c.taskGoalKm, segmentsKept = c.segmentsKept, dropped = c.dropped,
                currency = j?.currencyKinds.orEmpty(), newSite = newSite,
                // Review fix: the landing from the data as it is now (a cut moves it), never the one in judgement.json.
                landedBeforeSunset = j?.let { Judge.landedBeforeSunset(it, c.landingMs) }, held = held, heldReleased = released,
                landedByChoice = i.landedByChoice, briefedFirst = briefed, seasonOpener = opener, day = day, country = i.country
            )
        }
    }

    // ---------- the cache ----------

    fun coreJson(c: FlightCore) = JSONObject().apply {
        put("id", c.id); put("takeoffMs", c.takeoffMs); put("landingMs", c.landingMs); put("lat", c.lat); put("lon", c.lon)
        put("airtimeS", c.airtimeS); put("baro", c.baro); put("pulse", c.pulse); put("xcFreeKm", c.xcFreeKm)
        put("thermals", c.thermals); put("bestGainM", c.bestGainM)
        c.taskGoalKm?.let { put("taskGoalKm", it) }
        put("xcTriKm", c.xcTriKm)
        put("segments", JSONArray().apply { c.segments.forEach { put(JSONArray().put(it.fromMs).put(it.toMs).put(it.check.name)) } })
    }

    fun coreFrom(o: JSONObject): FlightCore? = runCatching {
        val a = o.getJSONArray("segments")
        FlightCore(
            o.getString("id"), o.getLong("takeoffMs"), o.getLong("landingMs"), o.getDouble("lat"), o.getDouble("lon"),
            o.getLong("airtimeS"),
            (0 until a.length()).map { i -> a.getJSONArray(i).let { FlightSegment(it.getLong(0), it.getLong(1), SegmentCheck.valueOf(it.getString(2))) } },
            o.optBoolean("baro"), o.optBoolean("pulse"), o.optDouble("xcFreeKm", 0.0), o.optInt("thermals"), o.optDouble("bestGainM", 0.0),
            if (o.has("taskGoalKm")) o.optDouble("taskGoalKm") else null, o.optDouble("xcTriKm", 0.0)
        )
    }.getOrNull()

    /** The cache file: each flight's core with the stamp of its files. A different [FACTS_VERSION] reads as empty. */
    fun encodeCache(cores: Map<String, Pair<Long, FlightCore>>): String = JSONObject().put("version", FACTS_VERSION).put("flights",
        JSONObject().apply { cores.forEach { (id, p) -> put(id, JSONObject().put("stamp", p.first).put("core", coreJson(p.second))) } }).toString()

    fun decodeCache(text: String?): Map<String, Pair<Long, FlightCore>> = runCatching {
        if (text.isNullOrBlank()) return emptyMap()
        val o = JSONObject(text)
        if (o.optInt("version") != FACTS_VERSION) return emptyMap()
        val f = o.getJSONObject("flights")
        f.keys().asSequence().mapNotNull { id ->
            val e = f.optJSONObject(id) ?: return@mapNotNull null
            val core = e.optJSONObject("core")?.let { coreFrom(it) } ?: return@mapNotNull null
            id to (e.optLong("stamp") to core)
        }.toMap()
    }.getOrDefault(emptyMap())
}
