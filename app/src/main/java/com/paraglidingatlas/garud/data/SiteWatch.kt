package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr
import java.util.Locale

/*
 * Step 12, second part (1 Jan 2027): "tell me when a site turns good". The pilot marks places in "Flyable for you";
 * a few times a day, with signal, Garud reads the forecast for them and sends one notification when a marked place
 * has a good window today or tomorrow. Everything here is pure and runs in JVM tests; SiteWatchWorker does the
 * downloading and the notification.
 *
 * Good means: the best window is inside the pilot's own limits (green) for at least [MIN_HOURS], and, when the
 * place's facing is known, the wind in that window blows onto the take-off. A forecast is a model: the alert is an
 * invitation to look, never a promise.
 */

/** A place the pilot wants to hear about. [facing] are compass names, empty when not known. */
data class WatchedSite(val name: String, val lat: Double, val lon: Double, val elevM: Double, val facing: List<String> = emptyList()) {
    /** The same key as the place has in "Flyable for you": the point to about 10 m. */
    val key: String get() = String.format(Locale.US, "%.4f_%.4f", lat, lon)
}

/** One thing to tell the pilot. [today] false means tomorrow. */
data class SiteAlert(val site: WatchedSite, val date: String, val today: Boolean, val window: Window) {
    val told: String get() = site.key + "@" + date
}

object SiteWatch {
    const val MAX_SITES = 8
    const val MIN_HOURS = 2
    /** A wind this light is flyable from any side. */
    const val LIGHT_KMH = 6.0
    /** How far outside a named sector the wind may come and still count as onto the take-off. */
    const val EXTRA_DEG = 22.5

    // ---- the saved list: one place a line, fields split by a tab (a name never holds one) ----

    fun encode(sites: List<WatchedSite>): String = sites.take(MAX_SITES).joinToString("\n") { s ->
        listOf(String.format(Locale.US, "%.5f", s.lat), String.format(Locale.US, "%.5f", s.lon),
            if (s.elevM.isNaN()) "" else String.format(Locale.US, "%.0f", s.elevM), s.facing.joinToString(","),
            s.name.replace('\t', ' ').replace('\n', ' ')).joinToString("\t")
    }

    fun decode(text: String): List<WatchedSite> = text.split('\n').mapNotNull { l ->
        val p = l.split('\t')
        if (p.size < 5) return@mapNotNull null
        val la = p[0].toDoubleOrNull() ?: return@mapNotNull null
        val lo = p[1].toDoubleOrNull() ?: return@mapNotNull null
        WatchedSite(p[4], la, lo, p[2].toDoubleOrNull() ?: Double.NaN, p[3].split(',').filter { it.isNotEmpty() })
    }.take(MAX_SITES)

    fun isWatched(text: String, key: String): Boolean = decode(text).any { it.key == key }

    /** The list with [s] added, or taken out when it was in. Null when the list is full. */
    fun toggle(text: String, s: WatchedSite): String? {
        val all = decode(text)
        if (all.any { it.key == s.key }) return encode(all.filter { it.key != s.key })
        if (all.size >= MAX_SITES) return null
        return encode(all + s)
    }

    // ---- wind against the take-off ----

    /** True when a wind from [fromDeg] blows onto a take-off facing [facing]; always true when the facing is not known. */
    fun onTakeOff(fromDeg: Double?, kmh: Double?, facing: List<String>): Boolean {
        if (facing.isEmpty() || fromDeg == null) return true
        if (kmh != null && kmh < LIGHT_KMH) return true
        val known = facing.mapNotNull { f -> SiteWind.centreDeg(f)?.let { it to SiteWind.halfWidthDeg(f) } }
        if (known.isEmpty()) return true
        return known.any { (c, h) -> SiteWind.angleBetween(fromDeg, c) <= h + EXTRA_DEG + 1e-9 }
    }

    /**
     * How the wind of [f] sits on the take-off during [w] on [date]: the share of the window's hours with the wind
     * onto it (1.0 when the facing is not known), and the usual direction in the window as a compass name, or null.
     */
    fun windFit(f: WeatherForecast, date: String, w: Window, facing: List<String>): Pair<Double, String?> {
        val hours = f.hoursOn(date).filter { it.hour >= w.startHour && it.hour < w.endHour }
        if (hours.isEmpty()) return 1.0 to null
        val ok = hours.count { onTakeOff(it.windFromDeg, it.windKmh, facing) }
        // The direction of the strongest hour stands for the window.
        val lead = hours.filter { it.windFromDeg != null }.maxByOrNull { it.windKmh ?: 0.0 }?.windFromDeg
        return ok.toDouble() / hours.size to lead?.let { TourGeo.compass(it) }
    }

    /** True when the wind is onto the take-off for at least half of the window. */
    fun windOk(f: WeatherForecast, date: String, w: Window, facing: List<String>): Boolean = windFit(f, date, w, facing).first >= 0.5

    // ---- what to tell ----

    /**
     * The alerts due now. [forecasts] by site key; [told] holds "key@date" for what was already said, so a day is
     * announced once. Today counts only while its window has not started more than an hour ago.
     */
    fun due(
        sites: List<WatchedSite>, forecasts: Map<String, WeatherForecast>, limits: Limits, nowMs: Long, told: Set<String>
    ): List<SiteAlert> {
        val out = ArrayList<SiteAlert>()
        for (s in sites) {
            val f = forecasts[s.key] ?: continue
            val ground = s.elevM.takeIf { !it.isNaN() } ?: f.elevationM ?: 0.0
            val days = GoNoGo.days(f, ground, limits, nowMs, count = 2)
            days.forEachIndexed { i, d ->
                val w = d.best ?: return@forEachIndexed
                if (w.verdict != Verdict.GO || w.hours < MIN_HOURS) return@forEachIndexed
                if (!windOk(f, d.date, w, s.facing)) return@forEachIndexed
                val a = SiteAlert(s, d.date, i == 0 && d.date == Weather.localNow(f, nowMs).substringBefore('T'), w)
                if (a.told !in told) out += a
            }
        }
        return out
    }

    /** [told] with the new alerts added and everything before [today] ("2027-01-01") dropped. */
    fun remember(told: Set<String>, alerts: List<SiteAlert>, today: String): Set<String> =
        (told + alerts.map { it.told }).filter { it.substringAfterLast('@') >= today }.toSet()

    /** "Niesen: good today, 11:00 to 15:00" */
    fun line(a: SiteAlert): String =
        if (a.today) tr("{0}: good today, {1}", a.site.name, a.window.text) else tr("{0}: good tomorrow, {1}", a.site.name, a.window.text)

    fun title(alerts: List<SiteAlert>): String =
        if (alerts.size == 1) line(alerts[0]) else tr("{0} of your sites look good", alerts.map { it.site.key }.distinct().size)

    fun body(alerts: List<SiteAlert>): String =
        (if (alerts.size == 1) "" else alerts.joinToString("\n") { line(it) } + "\n") + tr("Inside your limits by the forecast. A guide: you decide.")
}
