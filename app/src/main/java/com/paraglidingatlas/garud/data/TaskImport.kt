package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.zip.Inflater

// Wave 4, I4-task: reading tasks and waypoints made by other apps. Pure code, tested on the JVM.

/**
 * XCTrack tasks (the open format at xctrack.org/Competition_Interfaces.html): the `.xctsk` file (version 1
 * JSON) and the QR code text (`XCTSK:` with version 2 JSON, points polyline-encoded; `XCTSKZ:` the same
 * zlib-compressed in base64). SeeYou `.cup` waypoint files become saved places.
 *
 * The format marks the start's direction as obsolete and tells readers to ignore it. Here it is worked out
 * from the task: a take-off inside the start cylinder means an exit start, outside it an enter start. Without
 * a take-off the old field is used if present, else exit.
 */
object TaskImport {

    /** Reads any of the three task forms; null when it is not a task. */
    fun parse(text: String, name: String? = null): FlightTask? {
        val t = text.trim().removePrefix("\uFEFF")
        return runCatching {
            when {
                t.startsWith("XCTSKZ:") -> parseV2(JSONObject(inflate(t.removePrefix("XCTSKZ:").trim()).trim().removePrefix("XCTSK:")), name)
                t.startsWith("XCTSK:") -> parseV2(JSONObject(t.removePrefix("XCTSK:").trim()), name)
                else -> {
                    val o = JSONObject(t)
                    if (o.has("turnpoints")) parseV1(o, name) else if (o.has("t")) parseV2(o, name) else null
                }
            }
        }.getOrNull()?.takeIf { it.points.isNotEmpty() }
    }

    private fun inflate(b64: String): String {
        val bytes = Base64.getDecoder().decode(b64.replace("\n", "").replace("\r", ""))
        val inf = Inflater()
        inf.setInput(bytes)
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!inf.finished()) {
            val k = inf.inflate(buf)
            if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break
            out.write(buf, 0, k)
        }
        inf.end()
        return out.toString("UTF-8")
    }

    fun parseV1(o: JSONObject, name: String?): FlightTask {
        val a = o.getJSONArray("turnpoints")
        val pts = (0 until a.length()).map { i ->
            val tp = a.getJSONObject(i)
            val w = tp.getJSONObject("waypoint")
            val kind = when (tp.optString("type").uppercase()) {
                "TAKEOFF" -> TpKind.TAKEOFF; "SSS" -> TpKind.SSS; "ESS" -> TpKind.ESS; else -> TpKind.TURN
            }
            Turnpoint(Place(w.optString("name", "TP${i + 1}"), w.getDouble("lat"), w.getDouble("lon"),
                w.optDouble("altSmoothed", w.optDouble("alt", 0.0))), tp.optDouble("radius", 400.0), kind)
        }
        val sss = o.optJSONObject("sss")
        val gates = sss?.optJSONArray("timeGates")?.let { strings(it) } ?: emptyList()
        val oldDir = sss?.optString("direction")?.uppercase()?.let { if (it == "ENTER") StartDir.ENTER else if (it == "EXIT") StartDir.EXIT else null }
        val goal = o.optJSONObject("goal")
        val goalKind = if (goal?.optString("type")?.uppercase() == "LINE") GoalKind.LINE else GoalKind.CYLINDER
        val deadline = goal?.optString("deadline")?.takeIf { it.isNotEmpty() }
        return build(name ?: "Imported task", pts, gates, oldDir, goalKind, deadline)
    }

    fun parseV2(o: JSONObject, name: String?): FlightTask {
        val a = o.getJSONArray("t")
        val pts = (0 until a.length()).map { i ->
            val tp = a.getJSONObject(i)
            val z = Polyline.decode(tp.getString("z"))
            val kind = when (tp.optInt("t", 0)) { 2 -> TpKind.SSS; 3 -> TpKind.ESS; else -> TpKind.TURN }
            Turnpoint(Place(tp.optString("n", "TP${i + 1}"), z[1] / 1e5, z[0] / 1e5, z.getOrElse(2) { 0L }.toDouble()),
                z.getOrElse(3) { 400L }.toDouble(), kind)
        }.toMutableList()
        // Version 2 has no take-off mark: an unmarked first point straight before the start is the take-off.
        if (pts.size >= 3 && pts[0].kind == TpKind.TURN && pts[1].kind == TpKind.SSS) pts[0] = pts[0].copy(kind = TpKind.TAKEOFF)
        val s = o.optJSONObject("s")
        val gates = s?.optJSONArray("g")?.let { strings(it) } ?: emptyList()
        val oldDir = when (s?.optInt("d", 0)) { 1 -> StartDir.ENTER; 2 -> StartDir.EXIT; else -> null }
        val g = o.optJSONObject("g")
        val goalKind = if (g?.optInt("t", 2) == 1) GoalKind.LINE else GoalKind.CYLINDER
        val deadline = g?.optString("d")?.takeIf { it.isNotEmpty() }
        return build(name ?: "Scanned task", pts, gates, oldDir, goalKind, deadline)
    }

    private fun strings(a: JSONArray) = (0 until a.length()).map { a.getString(it) }

    private fun build(name: String, pts: List<Turnpoint>, gates: List<String>, oldDir: StartDir?, goal: GoalKind, deadline: String?): FlightTask {
        val sss = pts.indexOfFirst { it.kind == TpKind.SSS }
        val takeoff = pts.firstOrNull()?.takeIf { it.kind == TpKind.TAKEOFF }
        val dir = if (sss >= 0 && takeoff != null) {
            val s = pts[sss]
            if (Stats.haversine(takeoff.place.lat, takeoff.place.lon, s.place.lat, s.place.lon) <= s.radiusM) StartDir.EXIT else StartDir.ENTER
        } else oldDir ?: StartDir.EXIT
        return FlightTask(name, pts, dir, gates, goal, deadline).normalised()
    }

    // ---------- SeeYou .cup ----------

    /** The waypoints of a SeeYou .cup file as places. Lines that do not read are skipped; tasks at the end are ignored. */
    fun parseCup(text: String): List<Place> {
        val out = ArrayList<Place>()
        for ((n, raw) in text.removePrefix("\uFEFF").lineSequence().withIndex()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("-----Related Tasks", ignoreCase = true)) break
            val f = csv(line)
            if (n == 0 && f.firstOrNull()?.trim()?.lowercase() in setOf("name", "title")) continue
            if (f.size < 6) continue
            val lat = cupAngle(f[3], 2, 'N', 'S') ?: continue
            val lon = cupAngle(f[4], 3, 'E', 'W') ?: continue
            val elev = cupElevation(f[5]) ?: 0.0
            val name = f[0].trim().ifEmpty { f[1].trim() }.ifEmpty { "WP${out.size + 1}" }
            out += Place(name, lat, lon, elev)
        }
        return out
    }

    /** "4628.123N" (degrees then decimal minutes, [degDigits] digits of degrees) to signed degrees. */
    fun cupAngle(s: String, degDigits: Int, pos: Char, neg: Char): Double? {
        val t = s.trim().uppercase()
        if (t.length < degDigits + 3) return null
        val hemi = t.last()
        if (hemi != pos && hemi != neg) return null
        val body = t.dropLast(1)
        val deg = body.take(degDigits).toIntOrNull() ?: return null
        val min = body.drop(degDigits).toDoubleOrNull() ?: return null
        if (min >= 60) return null
        val v = deg + min / 60
        if (v > (if (degDigits == 2) 90.0 else 180.0)) return null
        return if (hemi == neg) -v else v
    }

    /** "1234.0m", "4000ft" or "1234" to metres. */
    fun cupElevation(s: String): Double? {
        val t = s.trim().lowercase()
        if (t.isEmpty()) return null
        return when {
            t.endsWith("ft") -> t.removeSuffix("ft").trim().toDoubleOrNull()?.let { it * 0.3048 }
            t.endsWith("m") -> t.removeSuffix("m").trim().toDoubleOrNull()
            else -> t.toDoubleOrNull()
        }
    }

    /** One CSV line: commas inside double quotes are kept, "" is a quote. */
    fun csv(line: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var q = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                q && ch == '"' && line.getOrNull(i + 1) == '"' -> { sb.append('"'); i++ }
                ch == '"' -> q = !q
                ch == ',' && !q -> { out += sb.toString(); sb.clear() }
                else -> sb.append(ch)
            }
            i++
        }
        out += sb.toString()
        return out
    }
}

/**
 * Google's polyline number encoding, as XCTrack's QR task uses it: each turnpoint's `z` holds longitude and
 * latitude (× 100 000), altitude and radius (whole metres), each coded on its own.
 */
object Polyline {
    fun decode(s: String): List<Long> {
        val out = ArrayList<Long>()
        var i = 0
        while (i < s.length) {
            var result = 0L; var shift = 0
            var b: Int
            do {
                b = s[i++].code - 63
                result = result or ((b and 0x1f).toLong() shl shift)
                shift += 5
            } while (b >= 0x20 && i < s.length)
            out += if (result and 1L != 0L) (result shr 1).inv() else result shr 1
        }
        return out
    }

    fun encode(values: List<Long>): String = buildString {
        for (v0 in values) {
            var v = if (v0 < 0) (v0 shl 1).inv() else v0 shl 1
            while (v >= 0x20) { append(((0x20L or (v and 0x1f)) + 63).toInt().toChar()); v = v shr 5 }
            append((v + 63).toInt().toChar())
        }
    }

    /** One XCTrack turnpoint `z`. */
    fun point(lat: Double, lon: Double, alt: Double, radius: Double): String =
        encode(listOf(Math.round(lon * 1e5), Math.round(lat * 1e5), Math.round(alt), Math.round(radius)))
}
