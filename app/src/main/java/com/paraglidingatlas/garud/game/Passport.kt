package com.paraglidingatlas.garud.game

import com.paraglidingatlas.garud.data.Atlas
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.Site
import com.paraglidingatlas.garud.data.SiteGeo
import com.paraglidingatlas.garud.data.SiteRegion
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// G1, builder C: the Atlas passport (stamps, regions, places flown), "On this day" and the season story. Pure: the
// screens in ui/PassportScreen.kt read the engine's report and the guide and hand them to these functions.

object Passport {
    /** The engine's rules the passport reads (rules v1). */
    const val SITE_RULE = "atlas-site"
    const val REGION_RULE = "atlas-region"
    const val GOOD_CALL_RULE = "good-call"

    /**
     * The country (ISO 3166 alpha-2) a take-off at [lat], [lon] is in, when known: the Atlas region's country when the
     * take-off stamps an Atlas site ([SiteGeo.stampAt]); otherwise the country of the forecast's IANA zone [timezone]
     * ("Africa/Nairobi" to "KE"). Null when neither says.
     */
    fun countryOf(lat: Double, lon: Double, sites: List<Site>, timezone: String?): String? =
        SiteGeo.stampAt(sites, lat, lon)?.countryCode?.takeIf { it.isNotEmpty() } ?: ZoneCountry.of(timezone)

    // ---------- stamps ----------

    /** One stamp: the site, the flight that earned it (take-off time) and whether it came from the pilot's history. */
    data class Stamp(val siteId: String, val flightId: String?, val flownMs: Long, val history: Boolean, val awardKey: String)

    /**
     * The stamps in the engine's state, by site id: the `atlas-site` awards (the engine has applied the gate, the
     * scope and history marks already). Retired awards are left out.
     */
    fun stamps(state: GameState?): Map<String, Stamp> = state?.awards.orEmpty()
        .filter { it.ruleId == SITE_RULE && !it.retired && !it.each.isNullOrEmpty() }
        .associate { a -> a.each!! to Stamp(a.each, a.evidenceIds.firstOrNull(), a.evidenceMs, a.history, a.key) }

    /** A region as the passport shows it: its sites, which of them are stamped, and the count ("2 of 6 sites"). */
    data class RegionView(val region: SiteRegion, val stamped: List<Pair<Site, Stamp>>) {
        val total: Int get() = region.sites.size
        val comingSoon: Boolean get() = region.comingSoon
        /** "Kenya: 2 of 6 sites"; a region of one site reads "Bir Billing: 1 of 1 site". */
        val countText: String get() = "${region.name}: ${stamped.size} of $total site" + if (total == 1) "" else "s"
    }

    /**
     * Every region of the guide: open regions first (in the guide's order, those with stamps before those without),
     * then "coming soon" ones. Stamps for sites no longer in the guide are not shown (the award stays in the state).
     */
    fun regions(atlas: Atlas, stamps: Map<String, Stamp>): List<RegionView> {
        val views = atlas.regions.map { r ->
            RegionView(r, r.sites.mapNotNull { s -> stamps[s.id]?.let { s to it } }.sortedBy { it.second.flownMs })
        }
        return views.filter { !it.comingSoon && it.stamped.isNotEmpty() } + views.filter { !it.comingSoon && it.stamped.isEmpty() } +
            views.filter { it.comingSoon }
    }

    /** Stamps of sites that are in the guide now. */
    fun stampCount(atlas: Atlas?, stamps: Map<String, Stamp>): Int =
        if (atlas == null) 0 else atlas.sites.count { it.id in stamps }

    /** "Atlas passport: 3 stamps". */
    fun hubText(count: Int): String = "Atlas passport: $count stamp" + if (count == 1) "" else "s"

    // ---------- where you have flown ----------

    /**
     * The pilot's take-offs for the ground map: the first fix of every real flight in the logbook (samples, flights
     * without a fix and [excluded] ids, such as mock-location flights, left out), one point per ~100 m so a home site
     * flown a hundred times is one dot.
     */
    fun takeoffs(entries: List<LogbookEntry>, excluded: Set<String> = emptySet()): List<DoubleArray> =
        entries.asSequence()
            .filter { !it.sample && it.id !in excluded && it.lat != null && it.lon != null }
            .map { doubleArrayOf(it.lat!!, it.lon!!) }
            .distinctBy { Math.round(it[0] * 1000) to Math.round(it[1] * 1000) }
            .toList()

    /** The stamped sites as points with their names, for the ground map. */
    fun stampPoints(atlas: Atlas?, stamps: Map<String, Stamp>): List<Pair<DoubleArray, String>> =
        atlas?.sites.orEmpty().filter { it.id in stamps }.map { doubleArrayOf(it.lat, it.lon) to it.name }

    // ---------- on this day ----------

    /** A flight [years] ago today. */
    data class Memory(val id: String, val startMs: Long, val years: Int)

    /**
     * A real flight exactly 1, 2, 3... years ago [today] in [zone] (the phone's calendar): the most recent year with
     * one, and its first flight that day. A flight on 29 February comes back only on a 29 February. [flights]: id and
     * take-off time of real flights only (the caller leaves samples and mock flights out).
     */
    fun onThisDay(flights: List<Pair<String, Long>>, today: LocalDate, zone: ZoneId): Memory? =
        flights.mapNotNull { (id, t) ->
            val d = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
            val years = today.year - d.year
            if (years >= 1 && d.monthValue == today.monthValue && d.dayOfMonth == today.dayOfMonth) Memory(id, t, years) else null
        }.sortedWith(compareBy({ it.years }, { it.startMs })).firstOrNull()

    /** "1 year ago today", "3 years ago today". */
    fun memoryText(m: Memory): String = "${m.years} year" + (if (m.years == 1) "" else "s") + " ago today"

    // ---------- the season story ----------

    /** A season: the calendar year, or 1 July to 30 June for a pilot in the southern hemisphere. */
    data class Season(val start: LocalDate, val end: LocalDate, val label: String) {
        operator fun contains(d: LocalDate) = !d.isBefore(start) && !d.isAfter(end)
        fun previous(): Season = of(start.minusDays(1), start.monthValue == 7)
        companion object {
            fun of(today: LocalDate, southern: Boolean): Season =
                if (!southern) Season(LocalDate.of(today.year, 1, 1), LocalDate.of(today.year, 12, 31), "${today.year}")
                else {
                    val y = if (today.monthValue >= 7) today.year else today.year - 1
                    Season(LocalDate.of(y, 7, 1), LocalDate.of(y + 1, 6, 30), "$y to ${y + 1}")
                }
        }
    }

    /** A best moment of the season: which flight and what, from the facts; the screen adds the finding's words. */
    data class Highlight(val kind: HighlightKind, val flightId: String, val takeoffMs: Long, val value: Double)
    enum class HighlightKind(val title: String) { LONGEST("Longest flight"), CLIMB("Best climb"), DISTANCE("Furthest") }

    /** One line of "what improved": a habit before more of the season's flights than last season. */
    data class Improved(val text: String)

    data class SeasonStory(
        val season: Season,
        val flights: Int,
        val airtimeS: Long,
        /** Distinct take-off places (1 km clusters, as the "sites" rule). */
        val sites: Int,
        /** Atlas sites stamped this season, in the order they were flown. */
        val stamps: List<Stamp>,
        val goodCalls: Int,
        val highlights: List<Highlight>,
        val improved: List<Improved>
    ) {
        val empty: Boolean get() = flights == 0 && stamps.isEmpty() && goodCalls == 0
    }

    private fun dayOf(f: FlightFacts, zone: ZoneId): LocalDate =
        runCatching { LocalDate.parse(f.day) }.getOrNull() ?: Instant.ofEpochMilli(f.takeoffMs).atZone(zone).toLocalDate()

    /** Shares count as "improved" only with this many recorded flights in both seasons. */
    const val IMPROVED_MIN_FLIGHTS = 3

    /**
     * The season story from the engine's report: flights whose gate allows green items (samples, mock, red, pending
     * and held flights are left out, so no red hour is celebrated); best moments only from flights through the amber
     * gate; Good Calls as the engine counts them ([Engine.countedCalls]); "what improved" compares the share of
     * recorded flights with a habit before take-off with last season's, and says so only when it went up.
     */
    fun season(
        rows: List<GameFlightRow>, stamps: Map<String, Stamp>, calls: List<GoodCallFact>, callZone: String,
        season: Season, zone: ZoneId
    ): SeasonStory {
        val ok = rows.filter { Engine.allows(it.gate, Grade.GREEN) }
        val now = ok.filter { dayOf(it.facts, zone) in season }.map { it.facts }
        val prevSeason = season.previous()
        val before = ok.filter { dayOf(it.facts, zone) in prevSeason }.map { it.facts }
        val full = rows.filter { it.gate == GameVerdict.FULL && dayOf(it.facts, zone) in season }.map { it.facts }
        val highlights = buildList {
            full.filter { it.airtimeS > 0 }.maxWithOrNull(compareBy({ it.airtimeS }, { -it.takeoffMs }))
                ?.let { add(Highlight(HighlightKind.LONGEST, it.id, it.takeoffMs, it.airtimeS.toDouble())) }
            full.filter { it.bestGainM >= 1 }.maxWithOrNull(compareBy({ it.bestGainM }, { -it.takeoffMs }))
                ?.let { add(Highlight(HighlightKind.CLIMB, it.id, it.takeoffMs, it.bestGainM)) }
            full.filter { it.xcFreeKm >= 1 }.maxWithOrNull(compareBy({ it.xcFreeKm }, { -it.takeoffMs }))
                ?.let { add(Highlight(HighlightKind.DISTANCE, it.id, it.takeoffMs, it.xcFreeKm)) }
        }
        val cz = runCatching { ZoneId.of(callZone) }.getOrDefault(zone)
        val counted = Engine.countedCalls(calls, callZone).count { Instant.ofEpochMilli(it.t).atZone(cz).toLocalDate() in season }
        val stampsNow = stamps.values.filter { Instant.ofEpochMilli(it.flownMs).atZone(zone).toLocalDate() in season }.sortedBy { it.flownMs }
        return SeasonStory(
            season, now.size, now.sumOf { it.airtimeS }, now.map { it.siteKey }.filter { it.isNotEmpty() }.toSet().size,
            stampsNow, counted, highlights, improved(now.filter { it.trust == Trust.RECORDED }, before.filter { it.trust == Trust.RECORDED })
        )
    }

    /** The habits compared: words, "before" or "after" take-off, and the test. */
    private val HABITS: List<Triple<String, String, (FlightFacts) -> Boolean>> = listOf(
        Triple("Pre-flight check", "before") { f -> ActivityKind.PREFLIGHT_DONE in f.habitsBefore },
        Triple("Readiness check", "before") { f -> f.readinessBefore },
        Triple("Rated how it felt", "after") { f -> f.rated }
    )

    /** "Pre-flight check before 8 of 12 flights, up from 3 of 10 last season." Only habits whose share went up. */
    fun improved(now: List<FlightFacts>, before: List<FlightFacts>): List<Improved> {
        if (now.size < IMPROVED_MIN_FLIGHTS || before.size < IMPROVED_MIN_FLIGHTS) return emptyList()
        return HABITS.mapNotNull { (name, word, yes) ->
            val a = now.count(yes); val b = before.count(yes)
            // a / now.size > b / before.size, in whole numbers.
            if (a.toLong() * before.size > b.toLong() * now.size)
                Improved("$name $word $a of ${now.size} flights, up from $b of ${before.size} last season.")
            else null
        }
    }

    /** "12 h 40 min", "45 min". */
    fun hoursText(s: Long): String {
        val h = s / 3600; val m = (s % 3600) / 60
        return if (h == 0L) "$m min" else "$h h $m min"
    }
}
