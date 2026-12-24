package com.paraglidingatlas.garud.data

import java.util.Locale
import kotlin.math.roundToInt

/** Wave 7, 7.2: what a currency flag is about. */
enum class CurrencyKind { SEASON, WING, SITE }

/** One flag with its short advice line; [siteId] is the Atlas site for a new site, so the guide can be opened. */
data class CurrencyFlag(val kind: CurrencyKind, val line: String, val siteId: String? = null)

/** The pilot's recent flying (sample flights left out) and the flags that apply. */
data class CurrencyFacts(
    val flights: Int,
    val daysSinceLast: Int?,
    val flights90: Int,
    val hours90: Double,
    val flags: List<CurrencyFlag>
) {
    /** "Last flight 3 days ago · 12 flights, 14 h in 90 days", or "No flights in your logbook yet". */
    val summary: String
        get() = if (daysSinceLast == null) "No flights in your logbook yet" else
            "Last flight ${Currency.ago(daysSinceLast)} · $flights90 flight${if (flights90 == 1) "" else "s"}, " +
                "${Currency.hoursText(hours90)} in 90 days"
}

/** Wave 7, 7.2: the currency check from the logbook and the gear log. Pure, so each flag can be tested. */
object Currency {
    const val SEASON_GAP_DAYS = 60
    const val NEW_WING_HOURS = 5.0
    const val NEW_SITE_M = 5_000.0
    const val RECENT_DAYS = 90
    private const val DAY_MS = 86_400_000L

    /**
     * [entries]: the logbook (samples are dropped here). [wing]: the wing in settings, with [wingHours] on it from the
     * gear log. [at]: where the pilot means to fly (null when unknown: no site flag). [sites]: the Atlas, for the guide link.
     */
    fun check(
        entries: List<LogbookEntry>, nowMs: Long, wing: Wing, wingHours: Double,
        at: Pair<Double, Double>?, sites: List<Site> = emptyList()
    ): CurrencyFacts {
        val real = entries.filter { !it.sample }.sortedByDescending { it.startMs }
        val last = real.firstOrNull()
        val days = last?.let { Math.floorDiv(nowMs - it.startMs, DAY_MS).toInt().coerceAtLeast(0) }
        val recent = real.filter { nowMs - it.startMs <= RECENT_DAYS * DAY_MS }
        val flags = ArrayList<CurrencyFlag>()

        if (days != null && days >= SEASON_GAP_DAYS) {
            flags += CurrencyFlag(CurrencyKind.SEASON, "First flight in $days days: ground handle first and pick a calm hour")
        }

        // A named wing only: the generic placeholder says nothing about the pilot's real wing.
        if (!wing.generic) {
            val lastWing = last?.wing?.trim().orEmpty()
            val changed = lastWing.isNotEmpty() && !lastWing.equals(wing.name.trim(), ignoreCase = true)
            when {
                wingHours < NEW_WING_HOURS && changed -> flags += CurrencyFlag(CurrencyKind.WING, "New wing since your last flight: ${hoursText(wingHours)} on it so far")
                wingHours < NEW_WING_HOURS -> flags += CurrencyFlag(CurrencyKind.WING, "New wing: ${hoursText(wingHours)} on it so far")
                changed -> flags += CurrencyFlag(CurrencyKind.WING, "Wing changed since your last flight (that was on $lastWing)")
            }
        }

        // A new site needs a logbook to compare with: with no flights at all, every site would be new.
        if (at != null && real.isNotEmpty()) {
            val near = real.any { e -> e.lat != null && e.lon != null && Stats.haversine(at.first, at.second, e.lat, e.lon) <= NEW_SITE_M }
            if (!near) {
                val site = sites.map { it to SiteGeo.distanceTo(it, at.first, at.second) }.filter { it.second <= NEW_SITE_M }
                    .minByOrNull { it.second }?.first
                flags += CurrencyFlag(CurrencyKind.SITE, "First time at this site: get the site briefing", site?.id)
            }
        }
        return CurrencyFacts(real.size, days, recent.size, recent.sumOf { it.airtimeS } / 3600.0, flags)
    }

    /** "today", "yesterday", "3 days ago". */
    fun ago(days: Int): String = when (days) {
        0 -> "today"
        1 -> "yesterday"
        else -> "$days days ago"
    }

    /** "40 min", "2 h", "2.5 h", "14 h". */
    fun hoursText(h: Double): String = when {
        h < 1 -> "${(h * 60).roundToInt()} min"
        h < 10 && (h * 2).roundToInt() % 2 == 1 -> String.format(Locale.UK, "%.1f h", (h * 2).roundToInt() / 2.0)
        else -> "${h.roundToInt()} h"
    }
}
