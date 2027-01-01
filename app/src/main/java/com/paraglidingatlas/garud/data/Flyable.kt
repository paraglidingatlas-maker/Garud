package com.paraglidingatlas.garud.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import com.paraglidingatlas.garud.l10n.tr

/** Wave 7, 7.7: where a place in the "flyable for you" list comes from. */
enum class FlyKind(val label: String) { SITE(tr("Atlas site")), SAVED(tr("Saved place")), LOGBOOK(tr("From your logbook")), OSM(tr("OpenStreetMap site")) }

/** The pilot's record at a place, from the logbook (sample flights left out). */
data class FlyRecord(val flights: Int, val bestS: Long, val lastMs: Long)

/** One of the pilot's places. [elevM] is NaN when not known (the forecast model's ground height is used). */
data class FlyPlace(
    val name: String,
    val lat: Double,
    val lon: Double,
    val elevM: Double,
    val kind: FlyKind,
    val siteId: String? = null,
    val record: FlyRecord? = null,
    /** Step 12: a short extra for the row, e.g. "faces S, SE". */
    val note: String? = null,
    /** Step 12: the take-off's facing as compass names, empty when not known. */
    val facing: List<String> = emptyList()
) {
    /** Cache key: the point to about 10 m. */
    val key: String get() = String.format(Locale.US, "%.4f_%.4f", lat, lon)
}

/** One row of the list: the place, how far from the pilot, and its days (today first; null where no forecast). */
data class FlyRow(val place: FlyPlace, val distanceM: Double?, val days: List<DayPlan?>,
                  /** Step 12: said when the wind in the next good window does not blow onto the take-off. */
                  val windNote: String? = null) {
    /** The verdict the list sorts by: the first day that still has hours to judge. */
    val leadVerdict: Verdict? get() = days.firstOrNull { it?.verdict != null }?.verdict
}

object Flyable {
    /** Take-offs from the logbook closer than this are one place; a logbook take-off this close to a site or saved place is that place. */
    const val GROUP_M = 1_000.0
    /** At most this many places in one forecast request (the nearest). */
    const val MAX_PLACES = 40

    /** A saved place counts as a take-off when its name says so. */
    fun isTakeOffName(name: String): Boolean {
        val n = name.lowercase(Locale.ROOT)
        return listOf("take-off", "takeoff", tr("take off"), "launch", "t/o").any { it in n } || Regex("""\bto\b""").containsMatchIn(n)
    }

    /** Logbook take-offs (first fixes, samples left out) grouped within [GROUP_M], each named by its most used site
     * name (the latest on a tie). */
    fun groupTakeOffs(entries: List<LogbookEntry>): List<FlyPlace> {
        class G(val lat: Double, val lon: Double) { val members = ArrayList<LogbookEntry>() }
        val groups = ArrayList<G>()
        for (e in entries.filter { !it.sample && it.lat != null && it.lon != null }.sortedBy { it.startMs }) {
            val g = groups.firstOrNull { Stats.haversine(it.lat, it.lon, e.lat!!, e.lon!!) <= GROUP_M } ?: G(e.lat!!, e.lon!!).also { groups += it }
            g.members += e
        }
        return groups.map { g ->
            val name = g.members.map { it.site.trim() }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount()
                .maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenBy { g.members.indexOfLast { e -> e.site.trim() == it.key } })?.key
                ?: tr("Take-off at {0}", Coords.format(g.lat, g.lon))
            FlyPlace(name, g.lat, g.lon, Double.NaN, FlyKind.LOGBOOK, record = record(g.members))
        }
    }

    /** The record of [entries] (all at one place); null when there are none. */
    fun record(entries: List<LogbookEntry>): FlyRecord? {
        val real = entries.filter { !it.sample }
        if (real.isEmpty()) return null
        return FlyRecord(real.size, real.maxOf { it.airtimeS }, real.maxOf { it.startMs })
    }

    /** The real flights that took off within [GROUP_M] of the point. */
    fun flightsAt(entries: List<LogbookEntry>, lat: Double, lon: Double, radiusM: Double = GROUP_M): List<LogbookEntry> =
        entries.filter { !it.sample && it.lat != null && it.lon != null && Stats.haversine(lat, lon, it.lat, it.lon) <= radiusM }

    /**
     * Every place: Atlas sites (at their first take-off), saved places named as take-offs, and the logbook's own take-offs
     * that are not already one of those. Each carries its record.
     */
    fun places(sites: List<Site>, saved: List<Place>, entries: List<LogbookEntry>): List<FlyPlace> {
        val out = ArrayList<FlyPlace>()
        for (s in sites) {
            val t = s.takeoffs.firstOrNull()
            val mine = entries.filter { e -> !e.sample && e.lat != null && e.lon != null && s.takeoffs.any { Stats.haversine(it.lat, it.lon, e.lat, e.lon) <= GROUP_M } }
            out += FlyPlace(s.name, s.lat, s.lon, t?.alt ?: Double.NaN, FlyKind.SITE, s.id, record(mine), facing = s.wind)
        }
        for (p in saved.filter { isTakeOffName(it.name) }) {
            if (out.any { Stats.haversine(it.lat, it.lon, p.lat, p.lon) <= GROUP_M }) continue
            out += FlyPlace(p.name, p.lat, p.lon, p.alt, FlyKind.SAVED, record = record(flightsAt(entries, p.lat, p.lon)))
        }
        val taken = out.toList()
        fun near(lat: Double, lon: Double) = taken.any { pl ->
            if (pl.kind == FlyKind.SITE) sites.first { it.id == pl.siteId }.let { s ->
                (s.takeoffs.ifEmpty { listOf(SitePoint("", s.lat, s.lon, 0.0)) }).any { Stats.haversine(it.lat, it.lon, lat, lon) <= GROUP_M }
            } else Stats.haversine(pl.lat, pl.lon, lat, lon) <= GROUP_M
        }
        val loose = entries.filter { !it.sample && it.lat != null && it.lon != null && !near(it.lat, it.lon) }
        out += groupTakeOffs(loose)
        return out
    }

    /**
     * Step 12: a line for the row when the place's facing is known and the wind in the first window worth flying
     * (green or amber) is not onto the take-off for most of it: "Wind from N: not onto this take-off (faces S)".
     */
    fun windNote(p: FlyPlace, f: WeatherForecast?, days: List<DayPlan?>): String? {
        if (f == null || p.facing.isEmpty()) return null
        val d = days.firstOrNull { it?.best != null && it.best.verdict != Verdict.NOGO } ?: return null
        val (share, from) = SiteWatch.windFit(f, d.date, d.best!!, p.facing)
        if (share >= 0.5 || from == null) return null
        return tr("Wind from {0}: not onto this take-off (faces {1})", from, p.facing.joinToString(", "))
    }

    /** Sorted by verdict (green first, no forecast last), then by distance from the pilot (unknown last). */
    fun rank(rows: List<FlyRow>): List<FlyRow> = rows.sortedWith(
        compareBy<FlyRow> { it.leadVerdict?.ordinal ?: Verdict.entries.size }.thenBy { it.distanceM ?: Double.MAX_VALUE }
    )

    /** The places to ask the forecast for: the nearest [MAX_PLACES] (all of them when the pilot's position is unknown, in order). */
    /**
     * Step 12: the pilot's own places with OpenStreetMap's take-offs nearby added. The own places come first in
     * the count, so a long list of strangers never pushes a home site out of the forecast request.
     */
    fun withOsm(own: List<FlyPlace>, osm: List<OsmSite>, here: Pair<Double, Double>?): List<FlyPlace> {
        val mine = forRequest(own, here).take(MAX_PLACES - 10)
        return mine + OsmSites.forFlyable(osm, own, here, max = MAX_PLACES - mine.size)
    }

    fun forRequest(places: List<FlyPlace>, here: Pair<Double, Double>?): List<FlyPlace> =
        (if (here == null) places else places.sortedBy { Stats.haversine(here.first, here.second, it.lat, it.lon) }).take(MAX_PLACES)

    /** "6 flights, best 2 h 10, last in March", "1 flight, 1 h 05, in March 2025", or "No flights here yet". */
    fun recordLine(r: FlyRecord?, nowMs: Long, zone: TimeZone = TimeZone.getDefault()): String {
        if (r == null) return tr("No flights here yet")
        val cal = Calendar.getInstance(zone, Locale.UK)
        cal.timeInMillis = nowMs
        val thisYear = cal.get(Calendar.YEAR)
        cal.timeInMillis = r.lastMs
        val fmt = SimpleDateFormat(if (cal.get(Calendar.YEAR) == thisYear) "MMMM" else tr("MMMM yyyy"), Locale.UK).apply { timeZone = zone }
        val month = fmt.format(cal.time)
        val dur = duration(r.bestS)
        return if (r.flights == 1) tr("1 flight, {0}, in {1}", dur, month) else tr("{0} flights, best {1}, last in {2}", r.flights, dur, month)
    }

    /** "2 h 10" or "45 min". */
    fun duration(s: Long): String {
        val m = s / 60
        return if (m < 60) "$m min" else String.format(Locale.UK, "%d h %02d", m / 60, m % 60)
    }

    /** A short label for a day's best window: "11–15" or "—". */
    fun windowShort(w: Window?): String = w?.let { "${it.startHour}–${it.endHour}" } ?: "—"
}
