package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

// Step 28: the Claude connector, the phone's part. With "Let Claude read my flights" on, the phone sends a small
// summary of each flight in the cloud copy; that summary, not the flight file, is what Claude reads through Garud's
// connector (backend/supabase, "Step 28"). Pure, apart from the clock's time zone handed in.

/** The two switches as the server has them, how many flights are listed and how many have a summary. */
data class ClaudeState(
    val flights: Boolean = false, val body: Boolean = false, val listed: Int = 0, val have: Int = 0,
    /** Each listed flight's id and the stamp its summary was made from (null without one); null when not asked for. */
    val stamps: Map<String, String?>? = null
)

object ClaudeLink {
    /** Flights in one call (the server takes 50; a summary may be 8000 bytes). */
    const val BATCH = 20
    /** Summaries sent in one sync run; the rest follow at the next. */
    const val MAX_A_RUN = 400
    const val MAX_BYTES = 7000
    const val MAX_FINDINGS = 8
    const val MAX_NOTE = 400

    /** The address a pilot gives Claude: Settings, Connectors, Add custom connector. */
    fun address(supabaseUrl: String): String = supabaseUrl.trimEnd('/') + "/functions/v1/claude"

    fun stateFrom(body: String): ClaudeState = try {
        val o = JSONObject(body)
        val a = o.optJSONArray("stamps")
        ClaudeState(
            o.optBoolean("flights"), o.optBoolean("body"), o.optInt("listed"), o.optInt("have"),
            a?.let { arr -> (0 until arr.length()).associate { i -> arr.getJSONArray(i).let { it.getString(0) to it.optString(1).takeIf { s -> s.isNotEmpty() && !it.isNull(1) } } } }
        )
    } catch (_: Exception) { ClaudeState() }

    /** The flights whose summary is missing on the server or was made from an older state of the flight. */
    fun due(local: Map<String, String>, server: Map<String, String?>): List<String> =
        server.filter { (id, stamp) -> local[id]?.let { it != stamp } == true }.keys.toList()

    /** A few facts about the pilot. No name, no address, no contact. */
    fun profile(p: Prefs): JSONObject = JSONObject().apply {
        if (p.pilotLevel.isNotBlank()) put("level", p.pilotLevel)
        put("wing_class", p.wing.cert.name)
        listOf(p.wing.make, p.wing.model).filter { it.isNotBlank() }.joinToString(" ").takeIf { it.isNotBlank() }?.let { put("wing", it) }
        put("language", Lang.locale.language)
    }

    private fun r1(x: Double) = (x * 10).roundToInt() / 10.0

    /**
     * One flight as Claude reads it. [body] adds pulse figures and the pilot's own rating of stress, confidence and
     * fatigue. The take-off is rounded to about a kilometre; the track is not in it.
     */
    fun summary(f: Flight, xc: XcScore?, task: FlightTask?, zone: TimeZone, body: Boolean): JSONObject {
        val s = f.summary
        val o = JSONObject()
        o.put("date", SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).apply { timeZone = zone }.format(Date(s.startMs)))
        f.notes.site?.takeIf { it.isNotBlank() }?.let { o.put("site", it.take(80)) }
        (f.notes.wingName?.takeIf { it.isNotBlank() }
            ?: f.meta?.wing?.let { w -> listOf(w.make, w.model).filter { it.isNotBlank() }.joinToString(" ") }?.takeIf { it.isNotBlank() }
            ?: f.meta?.sourceGlider?.takeIf { it.isNotBlank() })?.let { o.put("wing", it.take(60)) }
        if (f.notes.tandem) o.put("tandem", true)
        if (f.meta?.imported == true) o.put("imported", true)
        o.put("max_alt_m", s.maxAltM)
        if (s.maxClimb.isFinite()) o.put("max_climb_ms", r1(s.maxClimb.toDouble()))
        f.samples.firstOrNull()?.let { a ->
            o.put("takeoff", JSONArray().put((a.lat * 100).roundToInt() / 100.0).put((a.lon * 100).roundToInt() / 100.0))
            o.put("takeoff_alt_m", (a.baroAlt ?: a.gpsAlt).roundToInt())
        }
        f.samples.lastOrNull()?.let { o.put("landing_alt_m", (it.baroAlt ?: it.gpsAlt).roundToInt()) }
        val left = f.events.filterIsInstance<FlightEvent.ThermalLeft>()
        if (left.isNotEmpty()) o.put("thermals", JSONObject()
            .put("count", left.size)
            .put("total_gain_m", left.sumOf { it.gainM }.roundToInt())
            .put("best_gain_m", left.maxOf { it.gainM }.roundToInt())
            .put("best_avg_climb_ms", r1(left.maxOf { it.avgClimb }))
            .put("time_climbing_s", left.sumOf { it.durationS }))
        if (f.wind.isNotEmpty()) o.put("wind", JSONObject()
            .put("avg_ms", r1(f.wind.map { it.speedMs }.average())).put("max_ms", r1(f.wind.maxOf { it.speedMs }))
            .put("last_from_deg", f.wind.last().fromDeg.roundToInt()))
        xc?.best?.let { b -> o.put("xc", JSONObject().put("type", b.type.short).put("km", r1(b.km)).put("points", r1(b.points))) }
        task?.let { t -> o.put("task", JSONObject().put("name", t.name.take(60)).put("turnpoints", t.navCount)
            .put("km", r1(TaskGeo.optimised(t).distM / 1000))) }
        val marks = f.events.filterIsInstance<FlightEvent.Marker>().take(6)
        if (marks.isNotEmpty()) o.put("markers", JSONArray().apply { marks.forEach { put(JSONObject().put("at_s", (it.t - s.startMs) / 1000).put("text", it.text.take(80))) } })
        if (f.notes.text.isNotBlank()) o.put("pilot_note", f.notes.text.take(MAX_NOTE))
        if (body) {
            val b = JSONObject()
            s.avgHr?.let { b.put("avg_hr", it) }
            s.maxHr?.let { b.put("max_hr", it) }
            s.rmssdMs?.let { b.put("rmssd_ms", it) }
            f.notes.rating?.let { r -> b.put("self_rating", JSONObject().put("stress", r.stress).put("confidence", r.confidence).put("fatigue", r.fatigue)) }
            if (b.length() > 0) o.put("body", b)
        }
        // Garud's findings last: they are the first to go when a summary would be too long.
        val found = try { Findings.of(f).take(MAX_FINDINGS) } catch (_: Exception) { emptyList() }
        for (n in found.size downTo 0) {
            if (n > 0) o.put("findings", JSONArray().apply { found.take(n).forEach { put(JSONObject().put("title", it.title).put("detail", it.detail.take(300)).put("at_s", it.atS)) } })
            else o.remove("findings")
            if (o.toString().toByteArray(Charsets.UTF_8).size <= MAX_BYTES) break
        }
        if (o.toString().toByteArray(Charsets.UTF_8).size > MAX_BYTES) { o.remove("pilot_note"); o.remove("markers") }
        return o
    }

    /** One line for the Account screen. */
    fun words(on: Boolean, listed: Int, have: Int): String = when {
        !on -> com.paraglidingatlas.garud.l10n.tr("Off. Nothing about your flying is kept for Claude.")
        listed == 0 -> com.paraglidingatlas.garud.l10n.tr("On. Flights are sent after the next copy to the cloud.")
        else -> com.paraglidingatlas.garud.l10n.tr("On. {0} of {1} flights are ready for Claude.", have.coerceAtMost(listed), listed)
    }
}
