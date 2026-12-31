package com.paraglidingatlas.garud.game

import android.content.Context
import com.paraglidingatlas.garud.data.Backup
import com.paraglidingatlas.garud.data.ReadinessCheck
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File
import com.paraglidingatlas.garud.l10n.local
import com.paraglidingatlas.garud.l10n.tr

// G1, builder B: discovery (05, sections 2.1 to 2.5 and 3.4). Discovery introduces; it never locks. Every feature stays
// reachable from Settings, the logbook and "Everything Garud can do"; what changes is what home puts in front of the
// pilot, and when. On the ground only: nothing here writes while recording or armed.

/** The four groups of "Everything Garud can do". */
enum class FeatureGroup(val label: String) {
    BEFORE(tr("Before you fly")), AIR(tr("In the air")), AFTER(tr("After landing")), MONTHS(tr("Over months"))
}

/**
 * The features Garud can introduce or list. [always]: the day-one set of 05 section 2.2, never hidden and never marked
 * new (no introduction may name one). [game]: hidden with everything else when "Show trophies" is off. [inFlight]:
 * used in the air, so the list offers a simulated flight. [tile]: the home tile ([com.paraglidingatlas.garud.ui.TileId]
 * name) that carries the green "New" mark. [link]: the route key the list opens ("{flight}": the newest real flight).
 */
enum class FeatureId(
    val wire: String,
    val title: String,
    val line: String,
    val group: FeatureGroup,
    val always: Boolean = false,
    val game: Boolean = false,
    val inFlight: Boolean = false,
    val tile: String? = null,
    val link: String? = null
) {
    // ---- 05 section 2.2: day one, never hidden, never marked "new" ----
    START("start", tr("Start, pre-flight check and armed mode"), tr("Start flight on home. The check runs first when it is on."), FeatureGroup.BEFORE, always = true, inFlight = true),
    SOS("sos", tr("SOS and your SOS contact"), tr("Calls for help with your position, from home and in flight."), FeatureGroup.BEFORE, always = true, inFlight = true, link = "sos"),
    CRASH_DETECTION("crash_detection", tr("Crash detection (beta)"), tr("Off until you switch it on in Settings."), FeatureGroup.BEFORE, always = true, link = "settings"),
    AIRSPACE_TERRAIN("airspace_terrain", tr("Airspace and terrain (beta)"), tr("Warnings in flight; save the map for an area before you go."), FeatureGroup.BEFORE, always = true, link = "settings"),
    GO_NO_GO("go_no_go", tr("Go or no-go, your limits, flyable for you"), tr("The forecast against the limits you set."), FeatureGroup.BEFORE, always = true, link = "gonogo"),
    CURRENCY("currency", tr("Currency check"), tr("How recently you flew, in the pre-flight check and on home."), FeatureGroup.BEFORE, always = true, link = "logbook"),
    LIVE_TRACKING("live_tracking", tr("Live tracking, retrieve and PureTrack"), tr("Your position for your retrieve while you fly."), FeatureGroup.AIR, always = true, inFlight = true, link = "settings"),
    WEATHER("weather", tr("Weather"), tr("Wind and the thermal window for your site."), FeatureGroup.BEFORE, always = true, link = "weather"),
    SITE_GUIDE("site_guide", tr("Site guide with its hazards"), tr("Take-offs, landings and hazards of the Atlas sites."), FeatureGroup.BEFORE, always = true, link = "sites"),
    READINESS_BREATHING("readiness_breathing", tr("Readiness and breathing"), tr("A short check of sleep and reactions, and a calm breath."), FeatureGroup.BEFORE, always = true, link = "readiness"),
    GEAR_LOG("gear_log", tr("Gear log and reserve repack"), tr("Your wing, harness and reserve, and when each is due."), FeatureGroup.BEFORE, always = true, link = "gear"),
    LOGBOOK("logbook", tr("Logbook, import and backup"), tr("Every flight, your vario's files and a backup you keep."), FeatureGroup.AFTER, always = true, link = "logbook"),
    RETURN_AFTER_SCARE("return_after_scare", tr("Return after a scare"), tr("\"I had a scare\" on the debrief, and a plan back."), FeatureGroup.AFTER, always = true, link = "confidence"),
    TOUR_MODE("tour_mode", tr("Tour mode"), tr("Join your guide's group on a tour."), FeatureGroup.BEFORE, always = true, link = "tour"),

    // ---- 05 section 2.3: introduced through use ----
    FINDINGS("findings", tr("Findings"), tr("Short notes on what happened in a flight, and when."), FeatureGroup.AFTER, link = "debrief/{flight}"),
    REPLAY_SHARE("replay_share", tr("Replay and share card"), tr("Play a flight back and make a picture to share."), FeatureGroup.AFTER, link = "replay/{flight}"),
    THERMALS("thermals", tr("Thermals and centring"), tr("Each thermal of a flight, where the lift was and how you centred."), FeatureGroup.AFTER, link = "debrief/{flight}"),
    THERMAL_ASSISTANT("thermal_assistant", tr("Thermal assistant"), tr("The Thermal page shows where the lift was while you circle."), FeatureGroup.AIR, inFlight = true, link = "flightpages"),
    TIME_SPLIT("time_split", tr("Time split"), tr("How a flight split into climbing, gliding and the rest."), FeatureGroup.AFTER, link = "debrief/{flight}"),
    MONTHLY_STATS("monthly_stats", tr("Monthly stats"), tr("Your flights, hours and sites month by month."), FeatureGroup.MONTHS, tile = "MONTH", link = "stats"),
    STRESS_MAP("stress_map", tr("Stress map and tensest moments"), tr("Where your pulse rose in a flight, on the map."), FeatureGroup.AFTER, link = "debrief/{flight}"),
    RATINGS_PULSE("ratings_pulse", tr("Your ratings and your pulse"), tr("How your own ratings compare with your pulse."), FeatureGroup.AFTER, link = "confidence"),
    CONFIDENCE("confidence", tr("Fear and confidence trend"), tr("How your rated flights felt, over months."), FeatureGroup.MONTHS, link = "confidence"),
    SPEED_TO_FLY("speed_to_fly", tr("Speed to fly"), tr("The speed for your glides, on the Glide page and the debrief."), FeatureGroup.AIR, inFlight = true, link = "debrief/{flight}"),
    XC_SCORE("xc_score", tr("Cross-country score and XContest"), tr("The score of a flight, the season score and the upload."), FeatureGroup.AFTER, link = "debrief/{flight}"),
    TASKS("tasks", tr("Tasks and final glide"), tr("Set a task; the final glide shows in the air."), FeatureGroup.AIR, inFlight = true, tile = "TASK", link = "task"),
    FLIGHT_PAGES("flight_pages", tr("Choose your flight pages"), tr("Which pages you see in the air, and in what order."), FeatureGroup.AIR, inFlight = true, link = "flightpages"),
    VOICE("voice", tr("Voice announcements"), tr("Garud says take-off, landing and more out loud."), FeatureGroup.AIR, inFlight = true, link = "settings"),
    REMINDERS("reminders", tr("Drink and fatigue reminders"), tr("A reminder to drink, and one after hours in the air."), FeatureGroup.AIR, inFlight = true, link = "settings"),
    LOW_POWER("low_power", tr("Low-power mode"), tr("Longer flights on one charge."), FeatureGroup.AIR, inFlight = true, link = "battery"),
    BLUETOOTH_VARIO("bluetooth_vario", tr("Bluetooth vario"), tr("Your vario's pressure and sound through Garud."), FeatureGroup.AIR, inFlight = true, link = "extvario"),
    WATCH_OR_RING("watch_or_ring", tr("Watch or ring"), tr("Sleep, pulse and variability from your watch or ring."), FeatureGroup.BEFORE, link = "healthlink"),
    MANOEUVRES_SIV("manoeuvres_siv", tr("Manoeuvres and SIV log"), tr("Big ears, spirals and the rest, tagged on your flights."), FeatureGroup.AFTER, link = "sivlog"),
    LICENCE("licence", tr("Licence logbook"), tr("Your licence skills, signed off as you go."), FeatureGroup.MONTHS, link = "licence"),
    GLOVE_SUNLIGHT("glove_sunlight", tr("Glove and sunlight mode"), tr("Bigger buttons and high contrast in flight."), FeatureGroup.AIR, inFlight = true, link = "settings"),

    // ---- G1: the game's own features (hidden when "Show trophies" is off) ----
    TROPHIES("trophies", tr("Progress and trophies"), tr("What you have done, with the date and the flight."), FeatureGroup.MONTHS, game = true, tile = "TROPHIES", link = "progress"),
    PASSPORT("passport", tr("Atlas passport"), tr("A stamp for each Atlas site you fly."), FeatureGroup.MONTHS, game = true, link = "passport"),
    GOOD_CALLS("good_calls", tr("Good Calls"), tr("Days you decided not to fly, and why."), FeatureGroup.MONTHS, game = true, link = "goodcall"),
    GROUND_LOG("ground_log", tr("Ground log"), tr("Ground handling, reserve practice and gear checks."), FeatureGroup.MONTHS, game = true, link = "groundlog");

    companion object {
        fun of(wire: String?): FeatureId? = entries.firstOrNull { it.wire == wire }

        /** 05 section 2.2, pinned by a test. */
        val ALWAYS: Set<FeatureId> get() = entries.filter { it.always }.toSet()
    }
}

/** What an introduction waits for: a closed vocabulary of facts the app already has. */
enum class Trigger(val wire: String) {
    /** True from the first day (for example the licence logbook for a student). */
    DAY_ONE("day_one"),
    REAL_FLIGHTS("real_flights"),
    /** Flights with at least 3 minutes in the air ([DiscoveryFacts.FINDINGS_S]; findings need 180 samples). */
    FLIGHTS_WITH_FINDINGS("flights_with_findings"),
    FLIGHTS_WITH_THERMAL("flights_with_thermal"),
    FLIGHTS_WITH_PULSE("flights_with_pulse"),
    RATED_FLIGHTS("rated_flights"),
    RATED_FLIGHTS_WITH_PULSE("rated_flights_with_pulse"),
    SIV_COURSE_FLIGHTS("siv_course_flights"),
    ATLAS_SITE_FLIGHTS("atlas_site_flights"),
    TOUR_FLIGHTS("tour_flights"),
    /** Calendar months with a real flight. */
    FLYING_MONTHS("flying_months"),
    /** The longest free distance of one flight, km (flown segments). */
    FREE_DISTANCE_KM("free_distance_km"),
    /** The longest flight, hours. */
    LONGEST_FLIGHT_H("longest_flight_h"),
    IMPORTED_FLIGHTS("imported_flights"),
    READINESS_CHECKS("readiness_checks"),
    /** Readiness checks with no pulse from a strap, watch or ring. */
    READINESS_WITHOUT_STRAP("readiness_without_strap"),
    /** Distinct Atlas site guides opened. */
    SITE_BRIEFINGS_OPENED("site_briefings_opened");

    companion object {
        fun of(wire: String?): Trigger? = entries.firstOrNull { it.wire == wire }
    }
}

/** One introduction from the rules file: [feature] is introduced once [trigger] reaches [atLeast], for [stages]. */
data class Introduction(
    val feature: FeatureId,
    val trigger: Trigger,
    val atLeast: Double = 1.0,
    /** Empty: every stage. Entries for the same feature never share a stage (lint). */
    val stages: Set<PilotStage> = emptySet(),
    val title: Map<String, String> = emptyMap(),
    val text: Map<String, String> = emptyMap(),
    /** A route key, "{flight}" filled with the flight the trigger points at. */
    val screen: String
)

/** A real flight (not a sample, no mock location) as discovery sees it. */
data class DFlight(
    val id: String,
    val takeoffMs: Long,
    val airtimeS: Long,
    val thermals: Int = 0,
    val xcFreeKm: Double = 0.0,
    val pulse: Boolean = false,
    val rated: Boolean = false,
    val siv: Boolean = false,
    val atlas: Boolean = false,
    val tour: Boolean = false,
    /** "2026-12", for the flying months. */
    val month: String = ""
)

/** The facts the triggers read. Pure. */
data class DiscoveryFacts(
    val flights: List<DFlight> = emptyList(),
    val imported: Int = 0,
    val readinessChecks: Int = 0,
    val readinessWithoutStrap: Int = 0,
    val briefings: Int = 0
) {
    private val newestFirst by lazy { flights.sortedByDescending { it.takeoffMs } }

    private fun perFlight(t: Trigger): ((DFlight) -> Boolean)? = when (t) {
        Trigger.REAL_FLIGHTS -> { _ -> true }
        Trigger.FLIGHTS_WITH_FINDINGS -> { f -> f.airtimeS >= FINDINGS_S }
        Trigger.FLIGHTS_WITH_THERMAL -> { f -> f.thermals > 0 }
        Trigger.FLIGHTS_WITH_PULSE -> { f -> f.pulse }
        Trigger.RATED_FLIGHTS -> { f -> f.rated }
        Trigger.RATED_FLIGHTS_WITH_PULSE -> { f -> f.rated && f.pulse }
        Trigger.SIV_COURSE_FLIGHTS -> { f -> f.siv }
        Trigger.ATLAS_SITE_FLIGHTS -> { f -> f.atlas }
        Trigger.TOUR_FLIGHTS -> { f -> f.tour }
        else -> null
    }

    /** The trigger's number now: a count, km or hours. */
    fun value(t: Trigger): Double = when (t) {
        Trigger.DAY_ONE -> 1.0
        Trigger.FLYING_MONTHS -> flights.map { it.month }.filter { it.isNotEmpty() }.distinct().size.toDouble()
        Trigger.FREE_DISTANCE_KM -> flights.maxOfOrNull { it.xcFreeKm } ?: 0.0
        Trigger.LONGEST_FLIGHT_H -> (flights.maxOfOrNull { it.airtimeS } ?: 0L) / 3600.0
        Trigger.IMPORTED_FLIGHTS -> imported.toDouble()
        Trigger.READINESS_CHECKS -> readinessChecks.toDouble()
        Trigger.READINESS_WITHOUT_STRAP -> readinessWithoutStrap.toDouble()
        Trigger.SITE_BRIEFINGS_OPENED -> briefings.toDouble()
        else -> perFlight(t)?.let { p -> flights.count(p).toDouble() } ?: 0.0
    }

    fun met(i: Introduction): Boolean = value(i.trigger) >= i.atLeast

    /** The flight an introduction points at: the newest that meets its trigger, else the newest real flight. */
    fun evidence(i: Introduction): DFlight? {
        val p: ((DFlight) -> Boolean)? = perFlight(i.trigger) ?: when (i.trigger) {
            Trigger.FREE_DISTANCE_KM -> { f -> f.xcFreeKm >= i.atLeast }
            else -> null
        }
        // Review fix: "Your longest flight was {h} h" names the longest flight, not the newest long one.
        if (i.trigger == Trigger.LONGEST_FLIGHT_H) return flights.maxWithOrNull(compareBy({ it.airtimeS }, { it.takeoffMs }))
        return (p?.let { newestFirst.firstOrNull(it) }) ?: newestFirst.firstOrNull()
    }

    companion object {
        /** Findings need 180 samples (`Findings.of`); 3 minutes in the air stands in for them here. */
        const val FINDINGS_S = 180L

        /**
         * From the game's facts (samples and mock locations left out), the readiness checks and the activity log.
         * [stamped]: the Atlas site ids with a passport stamp ([Passport.stamps]); a flight counts as stamped only then.
         */
        fun of(
            flights: List<FlightFacts>, importedFlights: Int, readiness: List<ReadinessCheck>, activity: List<ActivityEntry>,
            zone: java.util.TimeZone = java.util.TimeZone.getDefault(), stamped: Set<String> = emptySet()
        ): DiscoveryFacts {
            val real = flights.filter { it.trust != Trust.SAMPLE && it.trust != Trust.MOCK }.map { f ->
                DFlight(
                    f.id, f.takeoffMs, f.airtimeS, f.thermals, f.xcFreeKm, f.pulse, f.rated, f.sivCourse, f.atlasSiteId != null && f.atlasSiteId in stamped,
                    f.tour?.sample == false,
                    f.day.takeIf { it.length >= 7 }?.substring(0, 7)
                        ?: java.time.Instant.ofEpochMilli(f.takeoffMs).atZone(zone.toZoneId()).toLocalDate().toString().substring(0, 7)
                )
            }
            val checks = readiness.filter { !it.sampleBody }
            return DiscoveryFacts(
                flights = real, imported = importedFlights, readinessChecks = checks.size,
                readinessWithoutStrap = checks.count { it.pulse == null && it.rmssdMs == null },
                briefings = activity.filter { it.kind == ActivityKind.SITE_OPENED || it.kind == ActivityKind.SITE_READ }
                    .mapNotNull { it.id?.takeIf { id -> id.isNotBlank() } }.distinct().size
            )
        }
    }
}

/**
 * What the pilot has seen, by phone calendar day ("2026-12-25"). [introduced]: first shown as a card. [opened]: the
 * feature's screen opened (from the card or anywhere). [dismissed]: "No thanks", never shown again. [later]: "Later",
 * kept in the queue for another day. [shownDay] and [shownFeature]: the one card of that day.
 */
data class DiscoveryState(
    val introduced: Map<FeatureId, String> = emptyMap(),
    val opened: Map<FeatureId, String> = emptyMap(),
    val dismissed: Map<FeatureId, String> = emptyMap(),
    val later: Map<FeatureId, String> = emptyMap(),
    val shownDay: String? = null,
    val shownFeature: FeatureId? = null
) {
    /** Introduced and not yet opened or dismissed: the green "New" mark. Never on a day-one feature. */
    fun isNew(f: FeatureId): Boolean = f in introduced && f !in opened && f !in dismissed && !f.always
}

/** The card to show today: the introduction and its words with the pilot's own numbers. */
data class DiscoveryPick(val intro: Introduction, val title: String, val line: String, val screen: String)

object Discovery {
    private const val EM_DASH = '\u2014'
    /** Screens an introduction may open. Never a decision screen (go or no-go, flyable, readiness, pre-flight check). */
    val SCREENS = setOf(
        "debrief", "finding", "replay", "sharecard", "thermal", "stats", "task", "confidence", "flightpages", "extvario",
        "healthlink", "sivlog", "licence", "settings", "battery", "import", "logbook", "passport", "progress", "features",
        "groundlog", "goodcall", "sites", "tour"
    )
    val PLACEHOLDERS = setOf("{n}", "{min}", "{thermals}", "{km}", "{h}")
    private val PLACEHOLDER = Regex("\\{[a-z]+\\}")

    // ---------- the rules file's "introductions" (05 section 3.4) ----------

    private fun words(o: JSONObject?): Map<String, String> =
        o?.let { w -> w.keys().asSequence().associateWith { w.optString(it) } }.orEmpty()

    /**
     * Every problem with the introductions of a rules file, or none: an unknown feature, a day-one feature, an unknown
     * trigger or stage, two entries for one feature and stage, missing English words, an em-dash, an exclamation mark,
     * a link that is not https, an unknown placeholder, or a screen an introduction may not open. A file without
     * introductions is clean. Runs in the tests and on every download, with [Rules.lint].
     */
    fun lint(text: String): List<String> {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return listOf(tr("not JSON"))
        if (!o.has("introductions")) return emptyList()
        val a = o.optJSONArray("introductions") ?: return listOf(tr("introductions is not a list"))
        val problems = ArrayList<String>()
        val seen = HashMap<FeatureId, MutableList<Set<PilotStage>>>()
        for (i in 0 until a.length()) {
            val e = a.optJSONObject(i) ?: run { problems += tr("introduction {0} is not an object", i); null } ?: continue
            val name = "introduction $i (${e.optString("feature")})"
            val f = FeatureId.of(e.optString("feature"))
            if (f == null) problems += tr("{0}: unknown feature", name)
            if (f != null && f.always) problems += tr("{0}: a day-one feature is never introduced", name)
            if (Trigger.of(e.optString("trigger")) == null) problems += tr("{0}: unknown trigger \"{1}\"", name, e.optString("trigger"))
            if (e.has("atLeast") && !(e.optDouble("atLeast") > 0)) problems += tr("{0}: atLeast must be positive", name)
            val stages = HashSet<PilotStage>()
            e.optJSONArray("stages")?.let { s ->
                for (k in 0 until s.length()) {
                    val st = PilotStage.of(s.optString(k))
                    if (st == null) problems += tr("{0}: unknown stage", name) else stages += st
                }
            }
            if (f != null) {
                val before = seen.getOrPut(f) { ArrayList() }
                if (before.any { it.isEmpty() || stages.isEmpty() || it.intersect(stages).isNotEmpty() }) problems += tr("{0}: two introductions for one stage", name)
                before += stages
            }
            val title = e.optJSONObject("title")?.optString("en").orEmpty()
            val body = e.optJSONObject("text")?.optString("en").orEmpty()
            if (title.isBlank() || body.isBlank()) problems += tr("{0}: needs a title and a text in English", name)
            for (w in listOf(title, body)) {
                if (w.contains(EM_DASH)) problems += tr("{0}: an em-dash", name)
                if (w.contains('!')) problems += tr("{0}: an exclamation mark", name)
                if (w.contains("http://")) problems += tr("{0}: a link that is not https", name)
                PLACEHOLDER.findAll(w).map { it.value }.filter { it !in PLACEHOLDERS }.forEach { problems += tr("{0}: unknown placeholder {1}", name, it) }
            }
            val screen = e.optString("screen")
            if (screen.isBlank() || screen.substringBefore('/') !in SCREENS) problems += tr("{0}: screen \"{1}\" is not one an introduction may open", name, screen)
            PLACEHOLDER.findAll(screen).map { it.value }.filter { it != "{flight}" }.forEach { problems += tr("{0}: unknown screen placeholder {1}", name, it) }
        }
        return problems
    }

    /** The introductions of a rules file that passed [lint], in file order. */
    fun parse(text: String): List<Introduction> = runCatching {
        val a = JSONObject(text).optJSONArray("introductions") ?: return emptyList()
        (0 until a.length()).mapNotNull { i ->
            val e = a.getJSONObject(i)
            Introduction(
                feature = FeatureId.of(e.getString("feature")) ?: return@mapNotNull null,
                trigger = Trigger.of(e.getString("trigger")) ?: return@mapNotNull null,
                atLeast = if (e.has("atLeast")) e.getDouble("atLeast") else 1.0,
                stages = e.optJSONArray("stages")?.let { s -> (0 until s.length()).mapNotNull { PilotStage.of(s.optString(it)) }.toSet() }.orEmpty(),
                title = words(e.optJSONObject("title")), text = words(e.optJSONObject("text")),
                screen = e.getString("screen")
            )
        }
    }.getOrDefault(emptyList())

    // ---------- the queue ----------

    /** The introductions for [stage], one per feature, in file order (the level-aware order of 05 section 2.5). */
    fun forStage(intros: List<Introduction>, stage: PilotStage): List<Introduction> =
        intros.filter { (it.stages.isEmpty() || stage in it.stages) && !it.feature.always }.distinctBy { it.feature }

    /**
     * Today's card and the state to keep. At most one card a phone calendar day: once a card was shown on [today], only
     * that card can come back that day (until "Show me", "Later" or "No thanks"). Then the queue: introductions met by
     * the facts, not opened, not dismissed; ones never put off first, in file order, then the ones put off longest ago.
     * Nothing in demo mode or with "Introduce features as I go" off; no game features with "Show trophies" off.
     */
    fun pick(
        intros: List<Introduction>, facts: DiscoveryFacts, stage: PilotStage, state: DiscoveryState, today: String,
        demo: Boolean, introduce: Boolean, trophies: Boolean
    ): Pair<DiscoveryPick?, DiscoveryState> {
        if (demo || !introduce) return null to state
        val mine = forStage(intros, stage).filter { trophies || !it.feature.game }
        fun pending(f: FeatureId) = f !in state.opened && f !in state.dismissed && state.later[f] != today
        if (state.shownDay == today) {
            val f = state.shownFeature ?: return null to state
            val i = mine.firstOrNull { it.feature == f }?.takeIf { pending(f) } ?: return null to state
            return words(i, facts) to state
        }
        val next = mine.withIndex()
            .filter { pending(it.value.feature) && facts.met(it.value) }
            .sortedWith(compareBy({ state.later[it.value.feature] ?: "" }, { it.index }))
            .firstOrNull()?.value ?: return null to state
        val f = next.feature
        return words(next, facts) to state.copy(
            shownDay = today, shownFeature = f, introduced = state.introduced + (f to (state.introduced[f] ?: today))
        )
    }

    private fun num(d: Double): String = if (d == Math.floor(d)) d.toLong().toString() else String.format(java.util.Locale.UK, "%.1f", d)

    /** The card's words, with "{n}" (the trigger's number) and the evidence flight's minutes, thermals, km and hours. */
    fun words(i: Introduction, facts: DiscoveryFacts): DiscoveryPick {
        val ev = facts.evidence(i)
        fun fill(s: String) = s.replace("{n}", num(Math.round(facts.value(i.trigger) * 10) / 10.0))
            .replace("{min}", ((ev?.airtimeS ?: 0L) / 60).toString())
            .replace("{thermals}", (ev?.thermals ?: 0).toString())
            .replace("{km}", num(Math.round((ev?.xcFreeKm ?: 0.0) * 10) / 10.0))
            .replace("{h}", num(Math.round((ev?.airtimeS ?: 0L) / 360.0) / 10.0))
        val screen = if (i.screen.contains("{flight}")) ev?.let { i.screen.replace("{flight}", it.id) } ?: "logbook" else i.screen
        return DiscoveryPick(i, fill(i.title.local().orEmpty()), fill(i.text.local().orEmpty()), screen)
    }

    /** "Show me", or the feature's screen opened anywhere. The earliest date is kept. */
    fun opened(s: DiscoveryState, f: FeatureId, today: String): DiscoveryState =
        if (f in s.opened) s else s.copy(opened = s.opened + (f to today))

    /** "Later": back in the queue, not today. */
    fun later(s: DiscoveryState, f: FeatureId, today: String): DiscoveryState = s.copy(later = s.later + (f to today))

    /** "No thanks": never shown again. */
    fun dismissed(s: DiscoveryState, f: FeatureId, today: String): DiscoveryState =
        if (f in s.dismissed) s else s.copy(dismissed = s.dismissed + (f to today))

    /** Settings, "Reset introductions": everything introduced, opened, put off or dismissed is forgotten. */
    fun reset(): DiscoveryState = DiscoveryState()

    /** The green "New" mark for a home tile (by [com.paraglidingatlas.garud.ui.TileId] name), or null. */
    fun badge(s: DiscoveryState, tile: String, demo: Boolean, introduce: Boolean, trophies: Boolean): String? {
        if (demo || !introduce) return null
        return if (FeatureId.entries.any { it.tile == tile && (trophies || !it.game) && s.isNew(it) }) tr("New") else null
    }

    // ---------- the file ----------

    private fun encodeMap(m: Map<FeatureId, String>) = JSONObject().apply { m.forEach { (k, v) -> put(k.wire, v) } }
    private fun decodeMap(o: JSONObject?): Map<FeatureId, String> =
        o?.keys()?.asSequence()?.mapNotNull { k -> FeatureId.of(k)?.let { it to o.optString(k) } }?.filter { it.second.isNotBlank() }?.toMap().orEmpty()

    fun encode(s: DiscoveryState): String = JSONObject().put("version", 1)
        .put("introduced", encodeMap(s.introduced)).put("opened", encodeMap(s.opened))
        .put("dismissed", encodeMap(s.dismissed)).put("later", encodeMap(s.later))
        .apply { s.shownDay?.let { put("shownDay", it) }; s.shownFeature?.let { put("shownFeature", it.wire) } }
        .toString()

    /** G1 fix X: the text is a discovery file this version can read (else it is set aside before a write). */
    fun reads(text: String): Boolean = runCatching { JSONObject(text) }.isSuccess

    /** A broken file reads as empty; unknown features are left out. */
    fun decode(text: String?): DiscoveryState = runCatching {
        if (text.isNullOrBlank()) return DiscoveryState()
        val o = JSONObject(text)
        DiscoveryState(
            decodeMap(o.optJSONObject("introduced")), decodeMap(o.optJSONObject("opened")),
            decodeMap(o.optJSONObject("dismissed")), decodeMap(o.optJSONObject("later")),
            o.optString("shownDay").ifBlank { null }, FeatureId.of(o.optString("shownFeature"))
        )
    }.getOrDefault(DiscoveryState())

    private fun earliest(a: Map<FeatureId, String>, b: Map<FeatureId, String>): Map<FeatureId, String> =
        (a.keys + b.keys).associateWith { k -> listOfNotNull(a[k], b[k]).min() }

    /** A restore: the union of introduced, opened and dismissed, earliest dates kept; the phone's own day and "Later". */
    fun merge(phone: DiscoveryState, zip: DiscoveryState): DiscoveryState = phone.copy(
        introduced = earliest(phone.introduced, zip.introduced),
        opened = earliest(phone.opened, zip.opened),
        dismissed = earliest(phone.dismissed, zip.dismissed)
    )
}

/** files/game/discovery.json ([Backup.GAME_DISCOVERY]). Read off the main thread; nothing is written in the air. */
object DiscoveryStore {
    private val lock = Any()
    private val _state = MutableStateFlow<DiscoveryState?>(null)
    /** The state once read, for the home marks and the feature list. */
    val state: StateFlow<DiscoveryState?> = _state

    fun file(context: Context) = File(context.filesDir, Backup.GAME_DISCOVERY)

    fun load(context: Context): DiscoveryState = synchronized(lock) {
        _state.value ?: Discovery.decode(GameFiles.readOrNull(file(context))).also { _state.value = it }
    }

    /** Reads, changes and writes under the lock. Nothing changes while recording or armed. */
    fun update(context: Context, change: (DiscoveryState) -> DiscoveryState): DiscoveryState = synchronized(lock) {
        val now = load(context)
        if (GameSync.inAir()) return now
        val next = change(now)
        if (next != now) {
            runCatching {
                GameFiles.setAsideIfBroken(file(context)) { Discovery.reads(it) } // G1 fix X
                GameFiles.writeAtomic(file(context), Discovery.encode(next))
            }
            _state.value = next
        }
        next
    }

    /** A restored file merged into this phone's. */
    fun mergeIn(context: Context, zip: DiscoveryState) = synchronized(lock) {
        val next = Discovery.merge(Discovery.decode(GameFiles.readOrNull(file(context))), zip)
        GameFiles.setAsideIfBroken(file(context)) { Discovery.reads(it) } // G1 fix X
        GameFiles.writeAtomic(file(context), Discovery.encode(next))
        _state.value = next
    }

    /** The phone's calendar day, "2026-12-25". */
    fun today(): String = java.time.LocalDate.now().toString()

    /**
     * Today's card for home, written to the file when it is new today. Null until the engine has run once (its report
     * carries the flights' facts and the stage), and in the air. Off the main thread.
     */
    fun pickToday(context: Context, report: GameReport?, prefs: com.paraglidingatlas.garud.data.Prefs, today: String = today()): DiscoveryPick? {
        if (GameSync.inAir() || report == null) return null
        val intros = RulesStore.load(context)?.introductions.orEmpty()
        if (intros.isEmpty()) return null
        val facts = DiscoveryFacts.of(
            report.flights.map { it.facts },
            runCatching { com.paraglidingatlas.garud.data.LogbookIndex.load(context).count { it.imported && !it.sample } }.getOrDefault(0),
            runCatching { com.paraglidingatlas.garud.data.ReadinessStore.load(context) }.getOrDefault(emptyList()),
            runCatching { ActivityStore.load(context) }.getOrDefault(emptyList()),
            stamped = Passport.stamps(report.state).keys
        )
        var out: DiscoveryPick? = null
        update(context) { s ->
            val (p, next) = Discovery.pick(intros, facts, report.stage, s, today, prefs.demo, prefs.introduceFeatures, prefs.showTrophies)
            out = p
            next
        }
        return out
    }
}
