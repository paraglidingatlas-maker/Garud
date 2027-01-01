package com.paraglidingatlas.garud.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 5, R7: one flight as the logbook shows it. Built once per flight on IO ([LogbookIndex]); searching and
 * filtering are pure, in memory.
 */
data class LogbookEntry(
    val id: String,
    val startMs: Long,
    /** Take-off to landing when the flight has events, else the whole recording. */
    val airtimeS: Long,
    val distanceKm: Float,
    val maxAltM: Int,
    val avgHr: Int?,
    /** Site name, blank when none was found or typed. */
    val site: String,
    /** Wing name, blank when unknown. */
    val wing: String,
    val text: String,
    val sample: Boolean,
    val imported: Boolean,
    /** The first fix, for the site suggestions; null when the flight has none. */
    val lat: Double? = null,
    val lon: Double? = null,
    /** Step 10: flown with a passenger. */
    val tandem: Boolean = false
) {
    /** The folded site, wing, note and date text, made once per entry and time zone (not on every keystroke). */
    @Volatile private var search: Pair<String, String>? = null

    fun searchText(zone: TimeZone): String {
        search?.let { if (it.first == zone.id) return it.second }
        val t = Logbook.fold(listOf(site, wing, text, if (tandem) tr("Tandem") else "", Logbook.dateText(startMs, zone)).joinToString(" "))
        search = zone.id to t
        return t
    }
}

/** What the pilot picked on the logbook screen. Null means "any". */
data class LogbookFilter(
    val query: String = "",
    val year: Int? = null,
    val site: String? = null,
    val wing: String? = null,
    val withPulse: Boolean = false,
    val showSamples: Boolean = true
)

data class LogbookTotals(val flights: Int, val airtimeS: Long, val distanceKm: Double)

object Logbook {
    /** A site take-off or saved place closer than this to the first fix names the flight. */
    const val SITE_RADIUS_M = 2_000.0

    /** The calendar year the flight started in, in [zone]. */
    fun year(startMs: Long, zone: TimeZone = TimeZone.getDefault()): Int =
        java.util.Calendar.getInstance(zone).apply { timeInMillis = startMs }.get(java.util.Calendar.YEAR)

    /** Dates the search box understands: "24 Dec 2026", "24 December 2026", "2026-12-24", "24/12/2026". */
    fun dateText(startMs: Long, zone: TimeZone = TimeZone.getDefault()): String =
        listOf(tr("d MMM yyyy"), tr("d MMMM yyyy"), "yyyy-MM-dd", "dd/MM/yyyy", "EEEE").joinToString(" ") {
            SimpleDateFormat(it, com.paraglidingatlas.garud.data.Lang.locale).apply { timeZone = zone }.format(Date(startMs))
        }

    /** True when every word of [query] is found in the site, wing, note or date. Case and accents are ignored. */
    fun matches(e: LogbookEntry, query: String, zone: TimeZone = TimeZone.getDefault()): Boolean = matchesWords(e, words(query), zone)

    private fun words(query: String) = fold(query).split(' ').filter { it.isNotBlank() }

    private fun matchesWords(e: LogbookEntry, words: List<String>, zone: TimeZone): Boolean {
        if (words.isEmpty()) return true
        val hay = e.searchText(zone)
        return words.all { hay.contains(it) }
    }

    fun filter(entries: List<LogbookEntry>, f: LogbookFilter, zone: TimeZone = TimeZone.getDefault()): List<LogbookEntry> {
        val words = words(f.query)
        return entries.filter { e ->
            (f.showSamples || !e.sample) &&
                (f.year == null || year(e.startMs, zone) == f.year) &&
                (f.site == null || e.site.equals(f.site, ignoreCase = true)) &&
                (f.wing == null || e.wing.equals(f.wing, ignoreCase = true)) &&
                (!f.withPulse || e.avgHr != null) &&
                matchesWords(e, words, zone)
        }
    }

    fun totals(entries: List<LogbookEntry>): LogbookTotals =
        LogbookTotals(entries.size, entries.sumOf { it.airtimeS }, entries.sumOf { it.distanceKm.toDouble() })

    /** Years with flights, newest first. */
    fun years(entries: List<LogbookEntry>, zone: TimeZone = TimeZone.getDefault()): List<Int> =
        entries.map { year(it.startMs, zone) }.distinct().sortedDescending()

    /** Site names, most flown first; blanks left out. */
    fun sites(entries: List<LogbookEntry>): List<String> = mostUsed(entries.map { it.site })

    /** Wing names, most flown first; blanks left out. */
    fun wings(entries: List<LogbookEntry>): List<String> = mostUsed(entries.map { it.wing })

    private fun mostUsed(names: List<String>): List<String> =
        names.filter { it.isNotBlank() }.groupBy { it.lowercase(Locale.ROOT) }
            .entries.sortedWith(compareByDescending<Map.Entry<String, List<String>>> { it.value.size }.thenBy { it.key })
            .map { it.value.first() }

    /**
     * The name for a flight that started at ([lat], [lon]): the nearest Atlas site take-off within [SITE_RADIUS_M],
     * else the nearest saved place within it, else "".
     */
    fun siteName(lat: Double, lon: Double, sites: List<Site>, places: List<Place>): String {
        val site = sites.flatMap { s -> s.takeoffs.map { s to Stats.haversine(lat, lon, it.lat, it.lon) } }
            .filter { it.second <= SITE_RADIUS_M }.minByOrNull { it.second }?.first
        if (site != null) return site.name
        return places.map { it to Stats.haversine(lat, lon, it.lat, it.lon) }
            .filter { it.second <= SITE_RADIUS_M }.minByOrNull { it.second }?.first?.name ?: ""
    }

    /** Names to suggest when editing: sites and places within [radiusM], nearest first, at most [max]. */
    fun nearbyNames(lat: Double, lon: Double, sites: List<Site>, places: List<Place>, radiusM: Double = 20_000.0, max: Int = 4): List<String> {
        val all = sites.map { s -> s.name to SiteGeo.distanceTo(s, lat, lon) } +
            places.map { it.name to Stats.haversine(lat, lon, it.lat, it.lon) }
        return all.filter { it.second <= radiusM && it.first.isNotBlank() }.sortedBy { it.second }
            .map { it.first }.distinctBy { it.lowercase(Locale.ROOT) }.take(max)
    }

    /** Lower case without accents, for searching: "Ölüdeniz" finds "oludeniz". */
    fun fold(s: String): String =
        java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
}
