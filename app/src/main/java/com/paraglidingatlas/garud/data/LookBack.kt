package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr
import com.paraglidingatlas.garud.l10n.trn
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/*
 * Pack C of the study of the top apps (chat 34): looking back. The pilot's own bests (never a ranking against
 * others), the year in the air, and the sites flown as a collection. Pure: the screens read the logbook once on IO
 * and hand the entries in. Sample flights never count. No best climb or best sink on purpose: a rate to chase is
 * what the trophy rules keep out (game/Rules.kt, DENY), and the raw figure is too noisy to be proud of.
 */

enum class BestKind(val title: String) {
    LONGEST(tr("Longest flight")), FURTHEST(tr("Furthest")), HIGHEST(tr("Highest"))
}

/** One best: which flight, when, and the figure (seconds, km of free distance, metres). */
data class Best(val kind: BestKind, val flightId: String, val startMs: Long, val value: Double, val site: String)

/** "A best today": the flight set the pilot's best of [kind], of all time ([year] null) or of that year. */
data class BestToday(val kind: BestKind, val year: Int?, val before: Double)

object Bests {
    /** A best is only called one with this many real flights to compare with (this one included). */
    const val MIN_FLIGHTS = 3

    fun real(entries: List<LogbookEntry>): List<LogbookEntry> = entries.filter { !it.sample }

    private fun inYear(e: LogbookEntry, year: Int?, zone: TimeZone) = year == null || Logbook.year(e.startMs, zone) == year

    /**
     * The furthest flight by free distance. [freeKm] gives a flight's free distance (slow: it may have to be worked
     * out), so it is asked for as few flights as possible: the free distance is never more than the track length,
     * so flights are tried longest track first and the search stops when no track left could beat the best found.
     */
    fun furthest(entries: List<LogbookEntry>, freeKm: (LogbookEntry) -> Double?): Pair<LogbookEntry, Double>? {
        var best: Pair<LogbookEntry, Double>? = null
        for (e in entries.sortedWith(compareByDescending<LogbookEntry> { it.distanceKm }.thenBy { it.startMs })) {
            if (best != null && e.distanceKm <= best.second) break
            val km = freeKm(e) ?: continue
            if (km >= 1.0 && (best == null || km > best.second)) best = e to km
        }
        return best
    }

    /** The bests of [year], or of all time when null. Empty with no real flight in it. */
    fun of(entries: List<LogbookEntry>, year: Int?, zone: TimeZone = TimeZone.getDefault(), freeKm: (LogbookEntry) -> Double? = { null }): List<Best> {
        val all = real(entries).filter { inYear(it, year, zone) }
        if (all.isEmpty()) return emptyList()
        return buildList {
            all.filter { it.airtimeS > 0 }.maxWithOrNull(compareBy<LogbookEntry>({ it.airtimeS }, { -it.startMs }))
                ?.let { add(Best(BestKind.LONGEST, it.id, it.startMs, it.airtimeS.toDouble(), it.site)) }
            furthest(all, freeKm)?.let { (e, km) -> add(Best(BestKind.FURTHEST, e.id, e.startMs, km, e.site)) }
            all.filter { it.maxAltM > 0 }.maxWithOrNull(compareBy<LogbookEntry>({ it.maxAltM }, { -it.startMs }))
                ?.let { add(Best(BestKind.HIGHEST, it.id, it.startMs, it.maxAltM.toDouble(), it.site)) }
        }
    }

    /**
     * What the flight [id] is the best of: all time when it beats every other real flight, else its own year. Only
     * with [MIN_FLIGHTS] real flights in that span, and only a clear best (a tie is not one). The furthest is judged
     * by the track length here (the debrief must not wait for every flight's score); its own score is shown below.
     */
    fun today(entries: List<LogbookEntry>, id: String, zone: TimeZone = TimeZone.getDefault()): List<BestToday> {
        val all = real(entries)
        val me = all.firstOrNull { it.id == id } ?: return emptyList()
        val year = Logbook.year(me.startMs, zone)
        val kinds: List<Pair<BestKind, (LogbookEntry) -> Double>> = listOf(
            BestKind.LONGEST to { e -> e.airtimeS.toDouble() },
            BestKind.FURTHEST to { e -> e.distanceKm.toDouble() },
            BestKind.HIGHEST to { e -> e.maxAltM.toDouble() }
        )
        return kinds.mapNotNull { (kind, v) ->
            if (v(me) <= 0) return@mapNotNull null
            fun bestIn(span: List<LogbookEntry>): Double? {
                val others = span.filter { it.id != id }
                if (others.size + 1 < MIN_FLIGHTS) return null
                val top = others.maxOf(v)
                return if (v(me) > top) top else null
            }
            bestIn(all)?.let { BestToday(kind, null, it) }
                ?: bestIn(all.filter { Logbook.year(it.startMs, zone) == year })?.let { BestToday(kind, year, it) }
        }
    }

    /** "Your longest flight so far" or "Your highest flight of 2027". */
    fun todayText(b: BestToday): String = when (b.kind) {
        BestKind.LONGEST -> if (b.year == null) tr("Your longest flight so far") else tr("Your longest flight of {0}", b.year.toString())
        BestKind.FURTHEST -> if (b.year == null) tr("Your most distance in one flight so far") else tr("Your most distance in one flight of {0}", b.year.toString())
        BestKind.HIGHEST -> if (b.year == null) tr("Your highest flight so far") else tr("Your highest flight of {0}", b.year.toString())
    }
}

// ---------------------------------------------------------------- sites as a collection

enum class SiteBadge(val label: String) {
    FIRST(tr("First flight")), FIVE(tr("5 flights")), TEN(tr("10 flights")), TWENTY_FIVE(tr("25 flights")),
    HOUR(tr("An hour here")), SEASONS(tr("Three years running"))
}

/** One site the pilot has flown, with what was collected there. */
data class SiteCard(
    val name: String, val firstMs: Long, val lastMs: Long, val flights: Int, val airtimeS: Long,
    val longestS: Long, val badges: List<SiteBadge>, val lat: Double?, val lon: Double?
)

object SiteBook {
    /** Flights with no site name are grouped by where they started, in squares of about a kilometre. */
    private fun keyOf(e: LogbookEntry): String? = when {
        e.site.isNotBlank() -> "n:" + Logbook.fold(e.site.trim())
        e.lat != null && e.lon != null -> String.format(Locale.US, "p:%.2f,%.2f", e.lat, e.lon)
        else -> null
    }

    /**
     * Every site flown, the newest first flight at the top, so a new site shows at once.
     * Badges are for coming back and for time in the air, never for height, speed or distance.
     */
    fun of(entries: List<LogbookEntry>, zone: TimeZone = TimeZone.getDefault()): List<SiteCard> =
        Bests.real(entries).mapNotNull { e -> keyOf(e)?.let { it to e } }.groupBy({ it.first }, { it.second }).map { (_, fs) ->
            val sorted = fs.sortedBy { it.startMs }
            val named = sorted.firstOrNull { it.site.isNotBlank() }
            val years = sorted.map { Logbook.year(it.startMs, zone) }.toSortedSet()
            val badges = buildList {
                add(SiteBadge.FIRST)
                if (fs.size >= 5) add(SiteBadge.FIVE)
                if (fs.size >= 10) add(SiteBadge.TEN)
                if (fs.size >= 25) add(SiteBadge.TWENTY_FIVE)
                if (fs.any { it.airtimeS >= 3600 }) add(SiteBadge.HOUR)
                if (years.any { y -> (y + 1) in years && (y + 2) in years }) add(SiteBadge.SEASONS)
            }
            SiteCard(
                named?.site?.trim() ?: tr("Unnamed place"), sorted.first().startMs, sorted.last().startMs, fs.size,
                fs.sumOf { it.airtimeS }, fs.maxOf { it.airtimeS }, badges, sorted.first().lat, sorted.first().lon
            )
        }.sortedWith(compareByDescending<SiteCard> { it.firstMs }.thenBy { it.name })

    /** The entry that was the pilot's first flight at its site, by flight id. */
    fun firstFlights(entries: List<LogbookEntry>): Map<String, LogbookEntry> =
        Bests.real(entries).mapNotNull { e -> keyOf(e)?.let { it to e } }.groupBy({ it.first }, { it.second })
            .values.map { fs -> fs.minWith(compareBy<LogbookEntry>({ it.startMs }, { it.id })) }.associateBy { it.id }
}

// ---------------------------------------------------------------- the year in the air

data class YearTotals(val flights: Int, val airtimeS: Long, val days: Int, val sites: Int, val trackKm: Double) {
    val empty: Boolean get() = flights == 0
}

enum class MilestoneKind { FIRST_FLIGHT, NEW_SITE, FLIGHT_COUNT, HOURS, LONGEST, HIGHEST, FURTHEST, BUSIEST_MONTH }

/** One point on the year's timeline. [flightId] opens that flight; null for a month. */
data class Milestone(val tMs: Long, val kind: MilestoneKind, val text: String, val flightId: String?)

data class YearInAir(
    val year: Int, val now: YearTotals, val last: YearTotals,
    /** In time order. */
    val milestones: List<Milestone>,
    val bests: List<Best>,
    /** New sites this year: flown for the first time ever. */
    val newSites: List<String>
)

object YearsInAir {
    val COUNT_MARKS = listOf(1, 10, 25, 50, 100, 250, 500, 1000)
    val HOUR_MARKS = listOf(10, 25, 50, 100, 250, 500, 1000)
    /** New sites named one by one on the timeline; the rest are counted. */
    const val SITES_NAMED = 6

    fun totals(entries: List<LogbookEntry>, year: Int, zone: TimeZone = TimeZone.getDefault()): YearTotals {
        val fs = Bests.real(entries).filter { Logbook.year(it.startMs, zone) == year }
        return YearTotals(fs.size, fs.sumOf { it.airtimeS }, fs.map { dayOf(it.startMs, zone) }.toSet().size,
            SiteBook.of(fs, zone).size, fs.sumOf { it.distanceKm.toDouble() })
    }

    private fun dayOf(ms: Long, zone: TimeZone): Int =
        Calendar.getInstance(zone).apply { timeInMillis = ms }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }

    private fun monthOf(ms: Long, zone: TimeZone): Int = Calendar.getInstance(zone).apply { timeInMillis = ms }.get(Calendar.MONTH)

    private fun hours(s: Long): String {
        val h = s / 3600; val m = (s % 3600) / 60
        return if (h == 0L) tr("{0} min", m) else tr("{0} h {1} min", h, m)
    }

    /**
     * The year [year] from the whole logbook: its totals, last year's beside them, and the moments worth a line.
     * [bests] are the year's bests (the screen works them out once, with the free distance); [alt] and [dist] write
     * a height and a distance in the pilot's units; [monthName] names a month (0 to 11).
     */
    fun of(
        entries: List<LogbookEntry>, year: Int, bests: List<Best>, zone: TimeZone = TimeZone.getDefault(),
        alt: (Double) -> String = { "${it.toInt()} m" }, dist: (Double) -> String = { String.format(Locale.US, "%.1f km", it) },
        monthName: (Int) -> String = { "${it + 1}" }
    ): YearInAir {
        val all = Bests.real(entries).sortedWith(compareBy({ it.startMs }, { it.id }))
        val mine = all.filter { Logbook.year(it.startMs, zone) == year }
        val out = ArrayList<Milestone>()
        mine.firstOrNull()?.let { out += Milestone(it.startMs, MilestoneKind.FIRST_FLIGHT, tr("First flight of the year"), it.id) }

        // Sites flown for the first time ever, this year.
        val firsts = SiteBook.firstFlights(all).values.filter { Logbook.year(it.startMs, zone) == year && it.site.isNotBlank() }
            .sortedBy { it.startMs }
        val before = all.any { Logbook.year(it.startMs, zone) < year }
        if (before) {
            firsts.take(SITES_NAMED).forEach { out += Milestone(it.startMs, MilestoneKind.NEW_SITE, tr("New site: {0}", it.site.trim()), it.id) }
            if (firsts.size > SITES_NAMED) firsts[SITES_NAMED].let {
                val more = firsts.size - SITES_NAMED
                out += Milestone(it.startMs, MilestoneKind.NEW_SITE, trn(more, "and {0} more new site", "and {0} more new sites", more), null)
            }
        }

        // Round numbers passed this year, counted over the whole logbook.
        var air = 0L
        all.forEachIndexed { i, e ->
            val n = i + 1
            val was = air; air += e.airtimeS
            if (Logbook.year(e.startMs, zone) != year) return@forEachIndexed
            if (n > 1 && n in COUNT_MARKS) out += Milestone(e.startMs, MilestoneKind.FLIGHT_COUNT, tr("Flight number {0} in your logbook", n), e.id)
            HOUR_MARKS.firstOrNull { was < it * 3600L && air >= it * 3600L }
                ?.let { out += Milestone(e.startMs, MilestoneKind.HOURS, tr("{0} hours in the air, all told", it), e.id) }
        }

        bests.forEach { b ->
            out += when (b.kind) {
                BestKind.LONGEST -> Milestone(b.startMs, MilestoneKind.LONGEST, tr("Longest flight: {0}", hours(b.value.toLong())), b.flightId)
                BestKind.FURTHEST -> Milestone(b.startMs, MilestoneKind.FURTHEST, tr("Furthest: {0} free distance", dist(b.value)), b.flightId)
                BestKind.HIGHEST -> Milestone(b.startMs, MilestoneKind.HIGHEST, tr("Highest: {0}", alt(b.value)), b.flightId)
            }
        }

        // The month with the most airtime, when the year has flights in three months or more.
        val byMonth = mine.groupBy { monthOf(it.startMs, zone) }
        if (byMonth.size >= 3) byMonth.maxByOrNull { it.value.sumOf { e -> e.airtimeS } }?.let { (m, fs) ->
            out += Milestone(fs.maxOf { it.startMs }, MilestoneKind.BUSIEST_MONTH,
                tr("Most airtime in a month: {0}, {1}", monthName(m), hours(fs.sumOf { it.airtimeS })), null)
        }
        return YearInAir(year, totals(all, year, zone), totals(all, year - 1, zone),
            out.sortedWith(compareBy({ it.tMs }, { it.kind.ordinal })), bests, if (before) firsts.map { it.site.trim() } else emptyList())
    }

    /** "3 more than 2026", "2 fewer than 2026", "the same as 2026"; null when last year had none. */
    fun against(now: Long, last: Long, lastYear: Int, lastHad: Boolean, write: (Long) -> String = { it.toString() }): String? = when {
        !lastHad -> null
        now > last -> tr("{0} more than {1}", write(now - last), lastYear.toString())
        now < last -> tr("{0} fewer than {1}", write(last - now), lastYear.toString())
        else -> tr("the same as {0}", lastYear.toString())
    }

    /**
     * Three aims to offer for the year after, each one step on from this year and none of them a height, a speed or a
     * distance: more days in the air, a site never flown, and time on the ground with the wing.
     */
    fun aims(y: YearInAir): List<String> {
        val days = y.now.days
        // The next round number of days, at least three more than this year and never under ten.
        val target = maxOf(10, ((days / 5) + 1) * 5).let { if (it - days < 3) it + 5 else it }
        return listOf(
            tr("{0} flying days", target),
            if (y.newSites.isEmpty()) tr("One site I have never flown") else tr("Two sites I have never flown"),
            tr("Ground handling every month")
        )
    }

    /** The aim as the pilot typed it, tidied: one line, at most [MAX_AIM] characters. */
    const val MAX_AIM = 60
    fun tidyAim(s: String): String = s.replace(Regex("\\s+"), " ").trim().take(MAX_AIM)

    /** The years that have a real flight, newest first. */
    fun years(entries: List<LogbookEntry>, zone: TimeZone = TimeZone.getDefault()): List<Int> = Logbook.years(Bests.real(entries), zone)
}
