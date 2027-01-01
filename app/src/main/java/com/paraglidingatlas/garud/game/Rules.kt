package com.paraglidingatlas.garud.game

import org.json.JSONObject
import com.paraglidingatlas.garud.l10n.tr

// G0.2: rules as data (05, section 3.4). A rules file can add a trophy, a tier or new words; it cannot add a metric,
// so it cannot add code or reward anything the app does not already count safely.

/** The closed vocabulary. [wire] is the name in the rules file; [ground] metrics come from the ground facts. */
enum class Metric(val wire: String, val ground: Boolean = false) {
    FLIGHTS("flights"),
    AIRTIME_H("airtime_h"),
    SITES_FLOWN("sites_flown"),
    ATLAS_SITE_FLOWN("atlas_site_flown"),
    READINESS_BEFORE_FLIGHT("readiness_before_flight"),
    PREFLIGHT_BEFORE_FLIGHT("preflight_before_flight"),
    SOS_CONTACT_SET("sos_contact_set", ground = true),
    RETRIEVE_CONTACT_SET("retrieve_contact_set", ground = true),
    OWN_LIMITS_SET("own_limits_set", ground = true),
    RESERVE_IN_DATE("reserve_packed_within_interval", ground = true),

    // ---- G1: rules v1 (lead pre-work). Flight metrics read [FlightFacts]; ground metrics read [GroundFacts]. ----
    /** Craft: flights with at least one thermal (amber). */
    THERMAL_FLIGHTS("flights_with_thermal"),
    /** Craft: flights tagged as part of an SIV course (manoeuvres file). */
    SIV_COURSE("siv_course_flights"),
    /** Craft: hours of ground handling in the ground log (never wind strength). */
    GROUND_HANDLING_H("ground_handling_h", ground = true),
    /** Craft: reserve practice sessions in the ground log (clinic, simulator, SIV, a drill at home). */
    RESERVE_PRACTICE("reserve_practice", ground = true),
    /** Craft: licence skills signed in the licence logbook, each skill ([Each.SKILL]). */
    LICENCE_SKILL("licence_skill_signed", ground = true),
    /** Judgement: Good Calls (not flying today), at most one a day and three a week counted. */
    GOOD_CALLS("good_calls", ground = true),
    /** Judgement: a Good Call on a day the forecast said inside the pilot's limits. Same caps. */
    OWN_CALLS("own_calls", ground = true),
    /** Judgement: walked down without launching (ground log). */
    WALKED_DOWN("walked_down", ground = true),
    /** Judgement: gear checks done (ground log). */
    GEAR_CHECKS("gear_checks", ground = true),
    /** Judgement: calendar days with a readiness check (the baseline). */
    READINESS_MORNINGS("readiness_mornings", ground = true),
    /** Judgement: crash detection switched on. */
    CRASH_DETECTION_ON("crash_detection_on", ground = true),
    /** Judgement: an offline map, terrain or airspace area saved on the phone. */
    OFFLINE_MAP_SAVED("offline_map_saved", ground = true),
    /** Judgement: SOS contact, retrieve contact, crash detection and an offline map, all four. */
    SAFETY_SETUP("safety_setup_complete", ground = true),
    /** Judgement: landed early by choice (the debrief toggle). */
    LANDED_BY_CHOICE("landed_by_choice"),
    /** Judgement: the breathing routine finished before a flight. */
    BREATHING_BEFORE_FLIGHT("breathing_before_flight"),
    /** Judgement: the Atlas site guide opened before the first flight at that site, each site. */
    BRIEFED("briefed_before_atlas_flight"),
    /** Judgement: flights rated after landing (the act only, never the rating). */
    RATED_FLIGHTS("rated_flights"),
    /** Judgement: after a gap of 60 days or more, a ground handling session before the first flight back. */
    SEASON_OPENER("season_opener"),
    /** Journeys: calendar days with a flight (several flights on one day count once). */
    FLYING_DAYS("flying_days"),
    /** Journeys: countries flown in (amber). */
    COUNTRIES("countries_flown"),
    /** Journeys: one thermal with at least this gain in metres (amber, a first). */
    THERMAL_GAIN_M("thermal_gain_m"),
    /** Journeys: one flight of at least this many hours (amber, a first). */
    SINGLE_FLIGHT_H("single_flight_h"),
    /** Journeys: one flight with at least this free distance in km (amber, a first, XC stage only). */
    FREE_DISTANCE_KM("free_distance_km"),
    /** Journeys: one flight with a closed triangle (flat or FAI) of at least this many km (amber, a first, XC stage only). Pack C. */
    TRIANGLE_KM("triangle_km"),
    /** Journeys: flights with a tour group (not the sample group). */
    TOUR_FLIGHTS("tour_flights"),
    /** Journeys: a year since Garud was installed. */
    YEAR_WITH_GARUD("year_with_garud", ground = true);

    companion object {
        fun of(wire: String?): Metric? = entries.firstOrNull { it.wire == wire }
    }
}

/** [RECORDED]: Garud recordings after the game started; [ANY]: history too, shown "from your history". */
enum class Scope(val wire: String) { RECORDED("recorded"), ANY("any") }

/** 03, section 4: green is safe to reward; amber only through the amber gate. */
enum class Grade(val wire: String) { GREEN("green"), AMBER("amber") }

/** A rule earned once per Atlas site, per region, or (G1) per licence skill. */
enum class Each(val wire: String) { SITE("site"), REGION("region"), SKILL("skill") }

/**
 * G1: the three shelves of the cabinet (`docs/GAME_CONCEPT.md` 3.1). Craft and Judgement may show progress towards
 * the next item; Journeys shows earned items only (nothing before it is earned).
 */
enum class Shelf(val wire: String, val label: String, val showsProgress: Boolean) {
    CRAFT("craft", tr("Craft"), true), JUDGEMENT("judgement", tr("Judgement"), true), JOURNEYS("journeys", tr("Journeys"), false);

    companion object {
        fun of(wire: String?): Shelf? = entries.firstOrNull { it.wire == wire }
    }
}

data class RuleGroup(val id: String, val title: Map<String, String>)

data class Rule(
    val id: String,
    val rev: Int,
    val group: String,
    val metric: Metric,
    val scope: Scope,
    val grade: Grade,
    val atLeast: Double? = null,
    val tiers: List<Double> = emptyList(),
    val each: Each? = null,
    val title: Map<String, String> = emptyMap(),
    val text: Map<String, String> = emptyMap(),
    val retired: Boolean = false,
    /** Only for a rule that awarded wrongly: its awards are taken back. */
    val revoke: Boolean = false,
    /** G1: the cabinet shelf. Rules v0 had none (read as [Shelf.JOURNEYS], shown only once earned). */
    val shelf: Shelf = Shelf.JOURNEYS,
    /** G1: only offered to pilots at these stages (empty: every stage). Hidden, never teased, for other stages. */
    val stages: Set<PilotStage> = emptySet()
) {
    /** The thresholds to cross: the tiers, or the one [atLeast] (1 when neither is given). */
    val thresholds: List<Double> get() = tiers.ifEmpty { listOf(atLeast ?: 1.0) }
}

data class RuleSet(val version: Int, val updated: String, val groups: List<RuleGroup>, val rules: List<Rule>,
    val introductions: List<Introduction> = emptyList() /* G1, builder B: the file's "introductions" (Discovery.parse) */) {
    fun rule(id: String): Rule? = rules.firstOrNull { it.id == id }
}

object Rules {
    /**
     * Never a metric (05 Appendix B, 03 rule 11): flying outcomes that push towards risk, numbers that are not
     * trustworthy as measured, and self-reports that must stay honest. Matched against metric names.
     */
    val DENY: Set<String> = setOf(
        "altitude", "max_alt", "height_above_ground", "agl", "climb", "sink", "g_force", "gforce", "bank", "speed",
        "wind", "track_length", "longest", "collapse", "manoeuvre", "maneuver", "spiral", "stall", "spin", "reserve_throw",
        "pulse", "heart", "stress", "variability", "hrv", "readiness_score", "sleep", "feel", "rating", "confidence",
        "scare", "consecutive", "streak", "flights_per_day", "per_day"
    )

    private const val EM_DASH = '\u2014'

    /** True when a metric name would reward something on the deny list. */
    fun denied(wire: String): Boolean {
        val w = wire.lowercase(java.util.Locale.ROOT)
        return DENY.any { w.contains(it) }
    }

    /**
     * Every problem with a rules file, or none: a metric not in the vocabulary or on the deny list, an em-dash in any
     * text, a link that is not https, a rule without an id, unknown scope or grade, an "each" other than site or
     * region, thresholds that are not positive and rising, or a duplicate id. Runs in the tests and on every download.
     */
    fun lint(text: String): List<String> {
        val problems = ArrayList<String>()
        if (text.contains(EM_DASH)) problems += tr("an em-dash in the text")
        Regex("http://[^\"\\s]*").findAll(text).forEach { problems += tr("a link that is not https: {0}", it.value) }
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return problems + tr("not JSON")
        if (o.optInt("version", 0) <= 0) problems += tr("no version")
        val rules = o.optJSONArray("rules") ?: return problems + tr("no rules")
        val ids = HashSet<String>()
        for (i in 0 until rules.length()) {
            val r = rules.optJSONObject(i) ?: run { problems += tr("rule {0} is not an object", i); null } ?: continue
            val id = r.optString("id")
            if (id.isBlank()) problems += tr("rule {0} has no id", i)
            if (!ids.add(id)) problems += tr("{0}: id used twice", id)
            val m = r.optString("metric")
            if (Metric.of(m) == null) problems += tr("{0}: metric \"{1}\" is not in the vocabulary", id, m)
            if (denied(m)) problems += tr("{0}: metric \"{1}\" is on the deny list", id, m)
            if (r.has("scope") && Scope.entries.none { it.wire == r.optString("scope") }) problems += tr("{0}: unknown scope", id)
            // Review fix: a missing grade is no grade (never taken as green).
            if (!r.has("grade") || Grade.entries.none { it.wire == r.optString("grade") }) problems += tr("{0}: missing or unknown grade", id)
            if (r.has("each") && Each.entries.none { it.wire == r.optString("each") }) problems += tr("{0}: unknown each", id)
            val tiers = r.optJSONArray("tiers")?.let { a -> (0 until a.length()).map { a.optDouble(it) } }.orEmpty()
            if (tiers.any { it.isNaN() || it <= 0 } || tiers.zipWithNext().any { (a, b) -> b <= a }) problems += tr("{0}: tiers must be positive and rising", id)
            if (r.has("atLeast") && !(r.optDouble("atLeast") > 0)) problems += tr("{0}: atLeast must be positive", id)
            if (r.optInt("rev", 1) < 1) problems += tr("{0}: rev must be 1 or more", id)
            // G1: a shelf, when given, must be known; from version 2 every rule needs one. Stages must be known.
            if (r.has("shelf") && Shelf.of(r.optString("shelf")) == null) problems += tr("{0}: unknown shelf", id)
            if (!r.has("shelf") && o.optInt("version", 0) >= 2) problems += tr("{0}: no shelf", id)
            r.optJSONArray("stages")?.let { a -> for (k in 0 until a.length()) if (PilotStage.of(a.optString(k)) == null) problems += tr("{0}: unknown stage", id) }
            if (r.optString("each") == Each.SKILL.wire && Metric.of(m) != Metric.LICENCE_SKILL) problems += tr("{0}: each skill needs licence_skill_signed", id)
        }
        return problems
    }

    private fun words(o: JSONObject?): Map<String, String> =
        o?.let { w -> w.keys().asSequence().associateWith { w.optString(it) } }.orEmpty()

    /** Parses a file that passed [lint]. Throws on anything it cannot read. */
    fun parse(text: String): RuleSet {
        val o = JSONObject(text)
        val groups = o.optJSONArray("groups")?.let { a ->
            (0 until a.length()).map { i -> a.getJSONObject(i).let { RuleGroup(it.getString("id"), words(it.optJSONObject("title"))) } }
        }.orEmpty()
        val rules = o.getJSONArray("rules").let { a ->
            (0 until a.length()).map { i ->
                val r = a.getJSONObject(i)
                Rule(
                    id = r.getString("id"), rev = r.optInt("rev", 1), group = r.optString("group"),
                    metric = Metric.of(r.getString("metric")) ?: error("metric"),
                    scope = Scope.entries.firstOrNull { it.wire == r.optString("scope") } ?: Scope.RECORDED,
                    grade = Grade.entries.firstOrNull { r.has("grade") && it.wire == r.getString("grade") } ?: error("grade"),
                    atLeast = if (r.has("atLeast")) r.getDouble("atLeast") else null,
                    tiers = r.optJSONArray("tiers")?.let { t -> (0 until t.length()).map { t.getDouble(it) } }.orEmpty(),
                    each = if (r.has("each")) Each.entries.first { it.wire == r.getString("each") } else null,
                    title = words(r.optJSONObject("title")), text = words(r.optJSONObject("text")),
                    retired = r.optBoolean("retired", false), revoke = r.optBoolean("revoke", false),
                    shelf = Shelf.of(r.optString("shelf")) ?: Shelf.JOURNEYS,
                    stages = r.optJSONArray("stages")?.let { t -> (0 until t.length()).mapNotNull { PilotStage.of(t.optString(it)) }.toSet() }.orEmpty()
                )
            }
        }
        return RuleSet(o.getInt("version"), o.optString("updated"), groups, rules)
    }

    /** The rules from [text] when it lints clean and parses, else null (a bad download is ignored). */
    fun load(text: String?): RuleSet? {
        if (text.isNullOrBlank()) return null
        if (lint(text).isNotEmpty()) return null
        return runCatching { parse(text) }.getOrNull()
    }

    /** "{n} hours in the air" with n filled in; "{site}" (and, G1, "{each}") with the site, region or skill name. */
    fun words(template: String, n: Double?, site: String?): String =
        template.replace("{n}", n?.let { if (it == Math.floor(it)) it.toLong().toString() else it.toString() } ?: "")
            .replace("{site}", site ?: "").replace("{each}", site ?: "")
}
