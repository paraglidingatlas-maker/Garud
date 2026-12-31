package com.paraglidingatlas.garud.data

import android.content.Context
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.floor
import com.paraglidingatlas.garud.l10n.tr

// Wave 7, 7.4: licence logbook. Pure, for tests; the PDF drawing is in LicencePdf.kt.

enum class Federation(val label: String, val full: String, val levelHint: String) {
    APPI("APPI", tr("Association of Paragliding Pilots and Instructors"), tr("e.g. APPI Pilot")),
    BHPA("BHPA", tr("British Hang Gliding and Paragliding Association"), tr("e.g. Club Pilot")),
    DHV("DHV", tr("Deutscher Hängegleiterverband"), tr("e.g. A-Schein")),
    FFVL("FFVL", tr("Fédération Française de Vol Libre"), tr("e.g. Brevet de pilote")),
    USHPA("USHPA", tr("United States Hang Gliding and Paragliding Association"), "e.g. P2"),
    OTHER(tr("Other"), tr("Other or none"), tr("Your licence level"))
}

data class LicenceSkill(val id: String, val label: String)

/** One real flight in the licence logbook. */
data class LicenceFlight(
    val id: String,
    val startMs: Long,
    val site: String,
    val wing: String,
    val airtimeS: Long,
    /** Track distance, km. */
    val distanceKm: Double,
    /** The best cross-country score distance when the flight has been scored, km. */
    val xcKm: Double?,
    val maxAltM: Int,
    val notes: String
)

data class LicenceTotals(
    val flights: Int,
    val airtimeS: Long,
    /** Take-offs per site, most flown first; flights with no site under "Unknown site". */
    val sites: List<Pair<String, Int>>,
    val longest: LicenceFlight?,
    val highest: LicenceFlight?,
    /** Cross-country distance over the scored flights, km. */
    val xcTotalKm: Double,
    val xcBest: LicenceFlight?,
    val firstMs: Long?,
    val lastMs: Long?
)

// ---------- hook for the manoeuvre store (Agent E, 7.5) ----------

/** One manoeuvre from the SIV and manoeuvre log, as the licence logbook reads it. [type] is the tag's name. */
data class LicenceManoeuvre(val type: String, val flightId: String, val tMs: Long, val sivCourse: Boolean = false)

/** Gives every confirmed manoeuvre of the real flights. Blocking: called on IO. */
fun interface ManoeuvreSource {
    fun all(context: Context): List<LicenceManoeuvre>
}

/** Lead merge: set [source] to read Agent E's manoeuvre store. Until then the licence shows no manoeuvres. */
object LicenceManoeuvres {
    @Volatile var source: ManoeuvreSource = ManoeuvreSource { ctx ->
        // Lead merge: Agent E's confirmed tags of real flights (suggestions and sample flights are never in allTags).
        ManoeuvreStore.allTags(ctx).map { LicenceManoeuvre(it.tag.type.label, it.flightId, it.tag.startMs, it.sivCourse) }
    }
}

object Licence {
    val PERSONAL_LOG: String get() = tr("This is a personal logbook made by Garud; check with your federation whether they accept it.")
    const val UNKNOWN_SITE = "Unknown site"

    private val COMMON_START = listOf(
        LicenceSkill("forward_launch", tr("Forward launch")),
        LicenceSkill("reverse_launch", tr("Reverse launch")),
        LicenceSkill("top_landing", tr("Top landing")),
        LicenceSkill("slope_landing", tr("Slope landing")),
        LicenceSkill("soaring", tr("Ridge soaring")),
        LicenceSkill("thermalling", tr("Thermalling")),
        LicenceSkill("big_ears", tr("Big ears")),
        LicenceSkill("speed_bar", tr("Speed bar"))
    )
    private val COMMON_END = listOf(
        LicenceSkill("xc", tr("Cross-country flight")),
        LicenceSkill("new_site", tr("Flights at a new site")),
        LicenceSkill("siv", tr("SIV course"))
    )
    private val SPIRAL = LicenceSkill("descent", tr("Spiral dive"))
    private val B_OR_SPIRAL = LicenceSkill("descent", tr("B-line stall or spiral dive"))
    private val ANY_DESCENT = LicenceSkill("descent", tr("Rapid descent (B-line stall or spiral dive)"))

    /**
     * A short, generic checklist per federation. Only the rapid descent line differs; the exact wording of each
     * federation's syllabus is not copied, and the PDF says it is a personal log.
     */
    fun skills(f: Federation): List<LicenceSkill> = COMMON_START + when (f) {
        Federation.BHPA, Federation.USHPA -> B_OR_SPIRAL
        Federation.APPI, Federation.DHV, Federation.FFVL -> SPIRAL
        Federation.OTHER -> ANY_DESCENT
    } + COMMON_END

    fun federation(name: String): Federation? = Federation.entries.firstOrNull { it.name == name }

    // ---------- skill dates, kept in one Prefs string: "forward_launch=20512;big_ears=20530" (days since 1970) ----------

    private const val DAY_MS = 86_400_000L

    fun encodeDates(dates: Map<String, Long>, zone: TimeZone = TimeZone.getDefault()): String =
        dates.entries.sortedBy { it.key }.joinToString(";") { "${it.key}=${epochDay(it.value, zone)}" }

    /** Unknown or broken entries are skipped; each date comes back as the start of its day in [zone]. */
    fun decodeDates(s: String, zone: TimeZone = TimeZone.getDefault()): Map<String, Long> =
        s.split(';').mapNotNull { part ->
            val k = part.substringBefore('=', "").trim()
            val d = part.substringAfter('=', "").trim().toLongOrNull()
            if (k.isEmpty() || !k.all { it.isLetterOrDigit() || it == '_' } || d == null) null else k to dayStart(d, zone)
        }.toMap()

    fun epochDay(ms: Long, zone: TimeZone = TimeZone.getDefault()): Long =
        Math.floorDiv(ms + zone.getOffset(ms), DAY_MS)

    fun dayStart(day: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val utc = day * DAY_MS
        return utc - zone.getOffset(utc - zone.getOffset(utc))
    }

    // ---------- totals ----------

    /** The logbook's real flights, oldest first. [xcKm] holds the scored distance by flight id. */
    fun flights(entries: List<LogbookEntry>, xcKm: Map<String, Double> = emptyMap()): List<LicenceFlight> =
        entries.filter { !it.sample && !DemoFlights.isDemo(it.id) }.sortedBy { it.startMs }.map {
            LicenceFlight(it.id, it.startMs, it.site, it.wing, it.airtimeS, it.distanceKm.toDouble(), xcKm[it.id], it.maxAltM, it.text)
        }

    fun totals(flights: List<LicenceFlight>): LicenceTotals {
        val sites = flights.groupBy { it.site.trim().ifBlank { UNKNOWN_SITE }.lowercase(Locale.ROOT) }
            .map { (_, fs) -> fs.first().site.trim().ifBlank { UNKNOWN_SITE } to fs.size }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first.lowercase(Locale.ROOT) })
        val scored = flights.filter { it.xcKm != null }
        return LicenceTotals(
            flights = flights.size,
            airtimeS = flights.sumOf { it.airtimeS },
            sites = sites,
            longest = flights.maxByOrNull { it.airtimeS },
            highest = flights.maxByOrNull { it.maxAltM },
            xcTotalKm = scored.sumOf { it.xcKm!! },
            xcBest = scored.maxByOrNull { it.xcKm!! },
            firstMs = flights.minOfOrNull { it.startMs },
            lastMs = flights.maxOfOrNull { it.startMs }
        )
    }

    /** Manoeuvres by type, most first, with how many and the first time. Only flights in [flights] count. */
    fun manoeuvreCounts(ms: List<LicenceManoeuvre>, flights: List<LicenceFlight>): List<Triple<String, Int, Long>> {
        val ids = flights.map { it.id }.toSet()
        return ms.filter { it.flightId in ids && it.type.isNotBlank() }.groupBy { it.type }
            .map { (t, l) -> Triple(t, l.size, l.minOf { it.tMs }) }
            .sortedWith(compareByDescending<Triple<String, Int, Long>> { it.second }.thenBy { it.first })
    }

    /** The checklist skill a logged manoeuvre shows, if any. */
    fun skillFor(m: LicenceManoeuvre): String? {
        val t = m.type.lowercase(Locale.ROOT)
        return when {
            m.sivCourse -> "siv"
            "big ear" in t -> "big_ears"
            "spiral" in t || "b-stall" in t || "b stall" in t || "b-line" in t -> "descent"
            else -> null
        }
    }

    /** The first logged date of each skill the manoeuvre log shows, by skill id. */
    fun suggestedDates(ms: List<LicenceManoeuvre>, flights: List<LicenceFlight>): Map<String, Long> {
        val ids = flights.map { it.id }.toSet()
        return ms.filter { it.flightId in ids }.mapNotNull { m -> skillFor(m)?.let { it to m.tMs } }
            .groupBy({ it.first }, { it.second }).mapValues { (_, v) -> v.min() }
    }
}

/**
 * The PDF's pages, worked out before anything is drawn so every page can say "Page 2 of 5". A4 in points. Page 1
 * is the cover with the totals; then the flight list; then the skills, each with a signature line.
 */
object LicencePages {
    const val WIDTH = 595
    const val HEIGHT = 842
    const val MARGIN = 48f
    /** Room for the page title at the top of a list page. */
    const val TITLE = 56f
    /** Room for the column heads under the title. */
    const val HEADS = 22f
    /** Room for the page number and the personal-log line at the foot. */
    const val FOOTER = 36f
    const val FLIGHT_ROW = 18f
    const val SKILL_ROW = 46f

    /** Rows of [rowHeight] that fit on one list page. At least one. */
    fun rowsPerPage(rowHeight: Float, pageHeight: Int = HEIGHT): Int =
        floor((pageHeight - 2 * MARGIN - TITLE - HEADS - FOOTER) / rowHeight).toInt().coerceAtLeast(1)

    /** Pages for [rows] rows; one page (saying "none yet") when there are none. */
    fun pages(rows: Int, perPage: Int): Int = if (rows <= 0) 1 else ceil(rows / perPage.toDouble()).toInt()

    /** The rows on list page [page] (0-based) of [rows]. */
    fun slice(rows: Int, perPage: Int, page: Int): IntRange {
        val from = page * perPage
        return from until minOf(rows, from + perPage)
    }

    data class Plan(val flightsPerPage: Int, val flightPages: Int, val skillsPerPage: Int, val skillPages: Int) {
        val total: Int get() = 1 + flightPages + skillPages
        /** The 1-based page number of flight page [i] and skill page [i]. */
        fun flightPageNo(i: Int) = 2 + i
        fun skillPageNo(i: Int) = 2 + flightPages + i
    }

    fun plan(flights: Int, skills: Int): Plan {
        val fp = rowsPerPage(FLIGHT_ROW)
        val sp = rowsPerPage(SKILL_ROW)
        return Plan(fp, pages(flights, fp), sp, pages(skills, sp))
    }

    /** "Page 2 of 5". */
    fun pageText(n: Int, total: Int) = tr("Page {0} of {1}", n, total)
}
