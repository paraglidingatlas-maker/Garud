package com.paraglidingatlas.garud.game

import android.content.Context
import com.paraglidingatlas.garud.data.Currency
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlyableStore
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.PersonalLimits
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Site
import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.data.Wing
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * G0, E1: writes judgement.json for flights that have none, and judges pending ones after the fact. Runs inside
 * [GameSync] only (on IO, never while recording or armed).
 */
object JudgeSync {
    /** Places per after-the-fact request (one Open-Meteo request takes lists of places). */
    const val BATCH = 10
    private const val MAX_BYTES = 8L shl 20

    /** The take-off and landing of a flight: the first take-off and last landing events, else the first and last fix. */
    fun takeoffOf(samples: List<Sample>, events: List<FlightEvent>): Pair<Sample, Long>? {
        if (samples.isEmpty()) return null
        val to = events.filterIsInstance<FlightEvent.TakeOff>().minOfOrNull { it.t }
        val land = events.filterIsInstance<FlightEvent.Landing>().maxOfOrNull { it.t }?.takeIf { to == null || it >= to }
        val fix = to?.let { t -> samples.firstOrNull { it.t >= t } } ?: samples.first()
        return fix to (land ?: samples.last().t)
    }

    /** The base of a judgement (place and times) before any forecast is looked at. */
    fun base(samples: List<Sample>, events: List<FlightEvent>, currencyFlags: List<com.paraglidingatlas.garud.data.CurrencyFlag>): Judgement? {
        val (fix, landing) = takeoffOf(samples, events) ?: return null
        return Judgement(fix.t, landing, fix.lat, fix.lon, fix.gpsAlt, JudgeState.PENDING, currency = currencyFlags)
    }

    /**
     * Currency flags as they stood at take-off: the logbook before this flight, the wing flown (a named one only, with
     * its hours from before Garud and the earlier flights on it) and the take-off place.
     */
    fun currencyAt(
        id: String, takeoffMs: Long, lat: Double, lon: Double, wing: Wing?, entries: List<LogbookEntry>, sites: List<Site>
    ): List<com.paraglidingatlas.garud.data.CurrencyFlag> {
        val before = entries.filter { it.id != id && it.startMs < takeoffMs }
        val w = wing?.takeIf { !it.generic } ?: Wing()
        val hours = if (w.generic) 0.0 else w.hoursOffset +
            before.filter { !it.sample && it.wing.equals(w.name, ignoreCase = true) }.sumOf { it.airtimeS } / 3600.0
        return Currency.check(before, takeoffMs, w, hours, lat to lon, sites).flags
    }

    /** Forecasts saved by the weather screens: the single-place ones (files/weather) and the many-place one (flyable). */
    fun savedForecasts(context: Context): List<CachedForecast> {
        val out = ArrayList<CachedForecast>()
        (File(context.filesDir, "weather").listFiles() ?: emptyArray()).filter { it.name.endsWith(".json") }.forEach { f ->
            runCatching {
                val o = JSONObject(f.readText())
                out += CachedForecast(o.getDouble("lat"), o.getDouble("lon"), o.getLong("fetchedMs"), Weather.parse(o.getString("response")))
            }
        }
        runCatching { FlyableStore.load(context) }.getOrNull()?.let { saved ->
            saved.forecasts.forEach { (key, fc) ->
                val p = key.split('_')
                val la = p.getOrNull(0)?.toDoubleOrNull()
                val lo = p.getOrNull(1)?.toDoubleOrNull()
                if (la != null && lo != null) out += CachedForecast(la, lo, saved.fetchedMs, fc)
            }
        }
        return out
    }

    /** What judging needs from the rest of the app, read once per run. */
    class Inputs(
        val prefs: Prefs, val entries: List<LogbookEntry>, val sites: List<Site>, val history: List<LimitsEntry>,
        val stage: PilotStage, val saved: List<CachedForecast>
    ) {
        fun pilotLimits(takeoffMs: Long) = LimitsHistory.inForce(history, takeoffMs, PersonalLimits.of(prefs))
        fun gameLimits(takeoffMs: Long) = LimitsHistory.forGame(history, takeoffMs, PersonalLimits.defaults(prefs.wing.cert), stage)
    }

    /**
     * Every flight folder without a judgement gets one (samples never do): judged from a saved forecast seen before
     * take-off, else pending, else unknown. Pending ones past their window become unknown. Returns the ids changed.
     */
    fun localPass(root: File, inputs: Inputs, nowMs: Long): List<String> {
        val changed = ArrayList<String>()
        for (dir in (root.listFiles() ?: emptyArray()).filter { it.isDirectory && !it.name.startsWith(".") && !DemoFlights.isDemo(it.name) }) {
            val existing = Judge.read(dir)
            if (existing != null) {
                val e = Judge.expire(existing, nowMs)
                if (e != existing) { runCatching { Judge.write(dir, e) }; changed += dir.name }
                continue
            }
            val f = FlightFiles.read(dir) ?: continue
            val (fix, _) = takeoffOf(f.samples, f.events) ?: continue
            val flags = currencyAt(dir.name, fix.t, fix.lat, fix.lon, f.meta?.wing, inputs.entries, inputs.sites)
            val b = base(f.samples, f.events, flags) ?: continue
            val seen = Judge.pickSeen(inputs.saved, b.lat, b.lon, b.takeoffMs)
            val j = Judge.initial(b, seen, inputs.pilotLimits(b.takeoffMs), inputs.gameLimits(b.takeoffMs), nowMs)
            runCatching { Judge.write(dir, j); changed += dir.name }
        }
        return changed
    }

    /**
     * Judges pending flights after the fact, [BATCH] places per request, the same values as the go or no-go forecast
     * with `past_days`. Stops at once if a recording starts. Returns the ids judged.
     */
    fun networkPass(root: File, inputs: Inputs, nowMs: Long, download: (String) -> String = ::download): List<String> {
        val pending = (root.listFiles() ?: emptyArray()).filter { it.isDirectory && !DemoFlights.isDemo(it.name) }
            .mapNotNull { d -> Judge.read(d)?.takeIf { it.state == JudgeState.PENDING }?.let { d to it } }
            .sortedByDescending { it.second.takeoffMs }
        val done = ArrayList<String>()
        for (chunk in pending.chunked(BATCH)) {
            if (GameSync.inAir()) break
            val days = chunk.mapNotNull { Judge.pastDays(it.second.takeoffMs, nowMs) }.maxOrNull() ?: continue
            val url = if (chunk.size == 1) Judge.afterUrl(chunk[0].second.lat, chunk[0].second.lon, days)
                else FlyableStore.url(chunk.map { it.second.lat to it.second.lon }) + "&past_days=$days"
            val forecasts = runCatching { FlyableStore.parseMany(download(url)) }.getOrNull() ?: break // offline: try next run
            chunk.forEachIndexed { i, (dir, j) ->
                val fc = forecasts.getOrNull(i) ?: return@forEachIndexed
                val judged = Judge.judge(j, fc, JudgeSource.AFTER, nowMs, inputs.pilotLimits(j.takeoffMs), inputs.gameLimits(j.takeoffMs), nowMs)
                    ?: return@forEachIndexed
                runCatching { Judge.write(dir, judged); done += dir.name }
            }
        }
        return done
    }

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "Garud")
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.use { com.paraglidingatlas.garud.data.SiteStore.readCapped(it, MAX_BYTES) }
        } finally { c.disconnect() }
    }
}
