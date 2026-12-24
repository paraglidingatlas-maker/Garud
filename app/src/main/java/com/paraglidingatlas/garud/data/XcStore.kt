package com.paraglidingatlas.garud.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

// Wave 4, I4-score

/** The score of a flight as kept in its folder (xc.json), with the rules version it was worked out under. */
object XcJson {
    fun toJson(s: XcScore): JSONObject = JSONObject().apply {
        put("version", XcRules.VERSION)
        put("league", XcRules.LEAGUE)
        s.best?.let { put("best", it.type.name) }
        s.free?.let { put("free", result(it)) }
        s.flat?.let { put("flat", result(it)) }
        s.fai?.let { put("fai", result(it)) }
    }

    /** Null when the file is from other rules or cannot be read, so it is worked out again. */
    fun fromJson(text: String): XcScore? = try {
        val o = JSONObject(text)
        if (o.optInt("version") != XcRules.VERSION) null else {
            val free = o.optJSONObject("free")?.let { result(it) }
            val flat = o.optJSONObject("flat")?.let { result(it) }
            val fai = o.optJSONObject("fai")?.let { result(it) }
            val best = when (o.optString("best")) { "FREE" -> free; "FLAT" -> flat; "FAI" -> fai; else -> null }
            XcScore(best, free, flat, fai)
        }
    } catch (e: Exception) { null }

    private fun pt(p: XcPoint) = JSONArray().put(p.t).put(p.lat).put(p.lon)
    private fun pt(a: JSONArray) = XcPoint(a.getLong(0), a.getDouble(1), a.getDouble(2))

    private fun result(r: XcResult) = JSONObject().apply {
        put("type", r.type.name); put("km", r.km); put("points", r.points)
        put("tps", JSONArray().apply { r.turnpoints.forEach { put(pt(it)) } })
        r.start?.let { put("start", pt(it)) }
        r.finish?.let { put("finish", pt(it)) }
        r.closingKm?.let { put("closingKm", it) }
    }

    private fun result(o: JSONObject): XcResult {
        val tps = o.getJSONArray("tps")
        return XcResult(
            XcType.valueOf(o.getString("type")), o.getDouble("km"), o.getDouble("points"),
            (0 until tps.length()).map { pt(tps.getJSONArray(it)) },
            o.optJSONArray("start")?.let { pt(it) }, o.optJSONArray("finish")?.let { pt(it) },
            if (o.has("closingKm")) o.getDouble("closingKm") else null
        )
    }
}

/** One scored flight for the season. */
data class XcEntry(val id: String, val startMs: Long, val best: XcResult?)

/** The season: the best [XcRules.SEASON_FLIGHTS] real flights of the last year, their points added up. */
data class XcSeason(val points: Double, val counted: List<XcEntry>, val best: XcEntry?, val scored: Int)

object XcSeasons {
    /** Sample flights are left out. Pure. */
    fun of(entries: List<XcEntry>, nowMs: Long): XcSeason {
        val since = nowMs - XcRules.SEASON_DAYS * 24L * 3600 * 1000
        val real = entries.filter { !DemoFlights.isDemo(it.id) && it.startMs in since..nowMs && (it.best?.points ?: 0.0) > 0 }
        val top = real.sortedByDescending { it.best!!.points }.take(XcRules.SEASON_FLIGHTS)
        return XcSeason(top.sumOf { it.best!!.points }, top, top.firstOrNull(), real.size)
    }
}

/** Reads and writes the cached score; works it out when missing. Files: call off the main thread. */
object XcStore {
    fun points(f: Flight): List<XcPoint> = f.samples.map { XcPoint(it.t, it.lat, it.lon) }

    fun get(context: Context, f: Flight): XcScore {
        cached(context, f.summary.id)?.let { return it }
        return XcScorer.score(points(f), Budget.DEBRIEF).also { write(context, f.summary.id, it) }
    }

    fun get(context: Context, s: FlightSummary): XcScore? {
        cached(context, s.id)?.let { return it }
        val f = FlightStore.load(context, s.id)?.takeIf { it.samples.size >= 2 } ?: return null
        return XcScorer.score(points(f), Budget.DEBRIEF).also { write(context, s.id, it) }
    }

    /** The kept score, or null when none (or from other rules). Reads a file: call off the main thread. */
    fun cached(context: Context, id: String): XcScore? {
        val file = FlightStore.file(context, id, FlightFiles.XC)
        if (!file.exists()) return null
        return try { XcJson.fromJson(file.readText()) } catch (e: Exception) { null }
    }

    /** Keeps a score in the flight's folder. Writes a file: call off the main thread. */
    fun write(context: Context, id: String, s: XcScore) {
        val file = FlightStore.file(context, id, FlightFiles.XC)
        val dir = file.parentFile?.takeIf { it.isDirectory } ?: return
        try {
            val tmp = java.io.File(dir, FlightFiles.XC + ".tmp")
            tmp.writeText(XcJson.toJson(s).toString())
            tmp.renameTo(file)
        } catch (e: Exception) {
            // A cache only: worked out again next time.
        }
    }
}
