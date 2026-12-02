package com.paraglidingatlas.garud.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Each flight is a folder under files/flights/ holding:
 *   summary.json  headline numbers for the logbook
 *   flight.igc    the standard tracklog
 *   samples.csv   one row per second, including heart rate
 *   rr.csv        beat-to-beat intervals from the chest strap
 */
object FlightStore {

    private fun root(context: Context) = File(context.filesDir, "flights").apply { mkdirs() }

    fun save(context: Context, samples: List<Sample>, rr: List<RrInterval>, demo: Boolean = false): String {
        val f = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        val id = (if (demo) DemoFlights.PREFIX else "") + f.format(Date(samples.first().t))
        val dir = File(root(context), id).apply { mkdirs() }

        val summary = Stats.summarise(id, samples, rr)
        File(dir, "summary.json").writeText(toJson(summary).toString())
        File(dir, "flight.igc").writeText(Igc.write(samples))
        File(dir, "samples.csv").bufferedWriter().use { w ->
            w.write("t_ms,lat,lon,gps_alt_m,baro_alt_m,speed_ms,vario_ms,hr_bpm\n")
            for (s in samples) {
                w.write(
                    String.format(
                        Locale.US, "%d,%.6f,%.6f,%.1f,%s,%.2f,%.2f,%s\n",
                        s.t, s.lat, s.lon, s.gpsAlt,
                        s.baroAlt?.let { String.format(Locale.US, "%.1f", it) } ?: "",
                        s.speed, s.vario, s.hr?.toString() ?: ""
                    )
                )
            }
        }
        File(dir, "rr.csv").bufferedWriter().use { w ->
            w.write("t_ms,rr_ms\n")
            for (r in rr) w.write("${r.t},${r.ms}\n")
        }
        return id
    }

    fun list(context: Context): List<FlightSummary> =
        (root(context).listFiles() ?: emptyArray())
            .filter { it.isDirectory }
            .mapNotNull { dir ->
                try {
                    fromJson(JSONObject(File(dir, "summary.json").readText()))
                } catch (e: Exception) {
                    null
                }
            }
            .sortedByDescending { it.startMs }

    fun load(context: Context, id: String): Flight? {
        val dir = File(root(context), id)
        return try {
            val summary = fromJson(JSONObject(File(dir, "summary.json").readText()))
            val samples = File(dir, "samples.csv").readLines().drop(1).mapNotNull { line ->
                val p = line.split(',')
                if (p.size < 8) null
                else Sample(
                    t = p[0].toLong(),
                    lat = p[1].toDouble(),
                    lon = p[2].toDouble(),
                    gpsAlt = p[3].toDouble(),
                    baroAlt = p[4].toDoubleOrNull(),
                    speed = p[5].toFloat(),
                    vario = p[6].toFloat(),
                    hr = p[7].toIntOrNull()
                )
            }
            val rrFile = File(dir, "rr.csv")
            val rr = if (!rrFile.exists()) emptyList() else rrFile.readLines().drop(1).mapNotNull { line ->
                val p = line.split(',')
                if (p.size < 2) null else RrInterval(p[0].toLong(), p[1].toInt())
            }
            Flight(summary, samples, rr)
        } catch (e: Exception) {
            null
        }
    }

    fun delete(context: Context, id: String) {
        File(root(context), id).deleteRecursively()
    }

    /** Removes every sample (fictional) flight, leaving real ones alone. */
    fun deleteDemos(context: Context) {
        root(context).listFiles()?.filter { DemoFlights.isDemo(it.name) }?.forEach { it.deleteRecursively() }
    }

    fun file(context: Context, id: String, name: String) = File(File(root(context), id), name)

    private fun toJson(s: FlightSummary) = JSONObject().apply {
        put("id", s.id)
        put("startMs", s.startMs)
        put("durationS", s.durationS)
        put("maxAltM", s.maxAltM)
        put("maxClimb", s.maxClimb.toDouble())
        put("distanceKm", s.distanceKm.toDouble())
        s.avgHr?.let { put("avgHr", it) }
        s.maxHr?.let { put("maxHr", it) }
        s.rmssdMs?.let { put("rmssdMs", it) }
    }

    private fun fromJson(o: JSONObject) = FlightSummary(
        id = o.getString("id"),
        startMs = o.getLong("startMs"),
        durationS = o.getLong("durationS"),
        maxAltM = o.getInt("maxAltM"),
        maxClimb = o.getDouble("maxClimb").toFloat(),
        distanceKm = o.getDouble("distanceKm").toFloat(),
        avgHr = if (o.has("avgHr")) o.getInt("avgHr") else null,
        maxHr = if (o.has("maxHr")) o.getInt("maxHr") else null,
        rmssdMs = if (o.has("rmssdMs")) o.getInt("rmssdMs") else null
    )
}
