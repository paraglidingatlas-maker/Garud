package com.paraglidingatlas.garud.data

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Step 5: reads an airspace file in the OpenAir text format (the format national clubs and competitions hand out),
 * into the same [Airspace] model as the OpenAIP download. Pure Kotlin, tested in the JVM.
 *
 * Read: AC class, AY type (the newer form), AN name, AL floor, AH ceiling, DP point, V X= centre, V D= direction,
 * DC circle, DA arc by angles, DB arc by two points. Left out: DY airways, and the pen, brush and label lines.
 * A block with no usable outline or with a height that cannot be read is skipped and counted, never guessed.
 */
object OpenAir {
    class Result(val items: List<Airspace>, val skipped: Int)

    private const val NM = 1852.0
    private const val M_PER_DEG = 111_195.0

    /** OpenAir class letters to OpenAIP's (type, ICAO class). Classes A to G become a control area of that class. */
    private fun kind(ac: String, ay: String?): Pair<Int, Int> {
        val icao = if (ac.length == 1 && ac[0] in 'A'..'G') ac[0] - 'A' else 8
        val k = (ay ?: ac).uppercase()
        val t = when {
            k == "R" -> AirspaceTypes.RESTRICTED
            k == "Q" || (ay != null && k == "D") -> AirspaceTypes.DANGER
            k == "P" || k == "GP" -> AirspaceTypes.PROHIBITED
            k == "CTR" -> AirspaceTypes.CTR
            k == "TMZ" -> AirspaceTypes.TMZ
            k == "RMZ" -> AirspaceTypes.RMZ
            k == "TMA" -> AirspaceTypes.TMA
            k == "CTA" || (k.length == 1 && k[0] in 'A'..'G') -> AirspaceTypes.CTA
            k == "TRA" -> 8
            k == "TSA" -> 9
            k == "ATZ" -> 13
            k == "MATZ" -> 14
            k == "AWY" -> 15
            k == "GSEC" || k == "W" -> 21
            else -> 0
        }
        return t to icao
    }

    /** "SFC", "GND", "1500ft MSL", "1500 FT AMSL", "FL95", "300m AGL", "UNL", "4500". Null when unreadable. */
    fun limit(text: String): AirspaceLimit? {
        val t = text.trim().uppercase()
        if (t.isEmpty()) return null
        if (t == "SFC" || t == "GND" || t == "0" || t.startsWith("SURFACE") || t.startsWith("GROUND")) return AirspaceLimit.GROUND
        if (t.startsWith("UNL")) return AirspaceLimit(999.0, AirspaceUnit.FL, AirspaceRef.STD)
        if (t.startsWith("FL")) {
            val n = t.drop(2).trim().takeWhile { it.isDigit() }.toDoubleOrNull() ?: return null
            return AirspaceLimit(n, AirspaceUnit.FL, AirspaceRef.STD)
        }
        val m = Regex("""^(\d+(?:\.\d+)?)\s*(FT|F(?![A-Z])|M(?![A-Z]))?\s*(.*)$""").find(t) ?: return null
        val n = m.groupValues[1].toDouble()
        val unit = if (m.groupValues[2] == "M") AirspaceUnit.M else AirspaceUnit.FT
        val rest = m.groupValues[3]
        val ref = if (Regex("""\b(AGL|GND|SFC|ASFC)\b""").containsMatchIn(rest)) AirspaceRef.GND else AirspaceRef.MSL
        if (ref == AirspaceRef.GND && n == 0.0) return AirspaceLimit.GROUND
        return AirspaceLimit(n, unit, ref)
    }

    /** "46:23:30 N 007:12:00 E", "46:23.5N 7:12.0E", "46.39 N 7.2 E" to (lat, lon). */
    fun point(text: String): DoubleArray? {
        val m = Regex("""([\d:.]+)\s*([NS])\s*,?\s*([\d:.]+)\s*([EW])""").find(text.uppercase()) ?: return null
        fun deg(s: String): Double? {
            val p = s.split(":").map { it.toDoubleOrNull() ?: return null }
            return when (p.size) { 1 -> p[0]; 2 -> p[0] + p[1] / 60; 3 -> p[0] + p[1] / 60 + p[2] / 3600; else -> null }
        }
        val lat = (deg(m.groupValues[1]) ?: return null) * if (m.groupValues[2] == "S") -1 else 1
        val lon = (deg(m.groupValues[3]) ?: return null) * if (m.groupValues[4] == "W") -1 else 1
        return if (lat in -90.0..90.0 && lon in -180.0..180.0) doubleArrayOf(lat, lon) else null
    }

    private fun offset(c: DoubleArray, radiusM: Double, bearingDeg: Double): DoubleArray {
        val b = Math.toRadians(bearingDeg)
        return doubleArrayOf(
            c[0] + radiusM * cos(b) / M_PER_DEG,
            c[1] + radiusM * sin(b) / (M_PER_DEG * cos(Math.toRadians(c[0])))
        )
    }

    private fun bearing(c: DoubleArray, p: DoubleArray): Double {
        val x = (p[1] - c[1]) * cos(Math.toRadians(c[0])); val y = p[0] - c[0]
        return (Math.toDegrees(atan2(x, y)) + 360) % 360
    }

    private fun distM(c: DoubleArray, p: DoubleArray): Double {
        val x = (p[1] - c[1]) * cos(Math.toRadians(c[0])) * M_PER_DEG; val y = (p[0] - c[0]) * M_PER_DEG
        return sqrt(x * x + y * y)
    }

    /** Points of an arc from [from] to [to] degrees round [c], clockwise or not, every 5 degrees, both ends included. */
    private fun arc(c: DoubleArray, radiusM: Double, from: Double, to: Double, clockwise: Boolean): List<DoubleArray> {
        var sweep = if (clockwise) (to - from + 360) % 360 else (from - to + 360) % 360
        if (sweep == 0.0) sweep = 360.0
        val steps = maxOf(1, Math.ceil(sweep / 5).toInt())
        return (0..steps).map { i ->
            val a = from + (if (clockwise) 1 else -1) * sweep * i / steps
            offset(c, radiusM, a)
        }
    }

    fun parse(text: String, idPrefix: String = "own"): Result {
        val out = ArrayList<Airspace>()
        var skipped = 0
        var ac: String? = null; var ay: String? = null; var name = ""
        var lower: AirspaceLimit? = null; var upper: AirspaceLimit? = null
        var badHeight = false
        var centre: DoubleArray? = null; var clockwise = true
        val poly = ArrayList<DoubleArray>()

        fun flush() {
            val cls = ac
            if (cls != null) {
                val lo = lower; val up = upper
                if (poly.size >= 3 && lo != null && up != null && !badHeight) {
                    if (abs(poly.first()[0] - poly.last()[0]) < 1e-9 && abs(poly.first()[1] - poly.last()[1]) < 1e-9) poly.removeAt(poly.size - 1)
                    val (type, icao) = kind(cls, ay)
                    if (poly.size >= 3) out += Airspace("$idPrefix:${out.size}", name.ifEmpty { cls }, type, icao, ArrayList(poly), lo, up)
                    else skipped++
                } else skipped++
            }
            ac = null; ay = null; name = ""; lower = null; upper = null; badHeight = false
            centre = null; clockwise = true; poly.clear()
        }

        for (raw in text.lineSequence()) {
            val line = raw.substringBefore('*').trim()
            if (line.length < 2) continue
            val key = line.take(2).uppercase()
            val rest = line.drop(2).trim()
            when (key) {
                "AC" -> { flush(); ac = rest.uppercase().ifEmpty { "?" } }
                "AY" -> ay = rest
                "AN" -> name = rest.replace('|', '/')
                "AL" -> { lower = limit(rest); if (lower == null) badHeight = true }
                "AH" -> { upper = limit(rest); if (upper == null) badHeight = true }
                "DP" -> point(rest)?.let { poly += it }
                "V " , "V\t" -> {
                    val v = rest.uppercase()
                    when {
                        v.startsWith("X") -> centre = point(v.substringAfter('='))
                        v.startsWith("D") -> clockwise = !v.substringAfter('=').trim().startsWith("-")
                    }
                }
                "DC" -> {
                    val c = centre; val r = rest.toDoubleOrNull()
                    if (c != null && r != null && r > 0) { poly.clear(); poly += arc(c, r * NM, 0.0, 360.0, true).dropLast(1) }
                }
                "DA" -> {
                    val c = centre; val p = rest.split(",").map { it.trim().toDoubleOrNull() }
                    if (c != null && p.size == 3 && p.all { it != null }) poly += arc(c, p[0]!! * NM, p[1]!!, p[2]!!, clockwise)
                }
                "DB" -> {
                    val c = centre; val p = rest.split(",")
                    val a = p.getOrNull(0)?.let { point(it) }; val b = p.getOrNull(1)?.let { point(it) }
                    if (c != null && a != null && b != null) {
                        val pts = arc(c, distM(c, a), bearing(c, a), bearing(c, b), clockwise)
                        poly += a; poly += pts.drop(1).dropLast(1); poly += b
                    }
                }
            }
        }
        flush()
        return Result(out, skipped)
    }
}
