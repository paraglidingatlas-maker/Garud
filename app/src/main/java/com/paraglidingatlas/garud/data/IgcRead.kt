package com.paraglidingatlas.garud.data

import java.util.Calendar
import java.util.TimeZone

// Wave 4, I4-score

/**
 * Reads the fixes (B records) of an IGC file into [Sample]s: time, position, GPS altitude and pressure altitude.
 * Other records are skipped, as are lines too short to be a fix. The date comes from the HFDTE header (both the old
 * "HFDTE240126" and the newer "HFDTEDATE:240126,01" forms); a fix whose time of day is more than 12 hours earlier
 * than the one before is taken to be past midnight UTC, the next day. Speed, climb and pulse are not in a B record: speed and climb are
 * left at 0 and pulse empty. Pressure altitude 0 with a GPS altitude is read as "no barometer".
 */
object IgcRead {

    /** [includeInvalid]: also keep fixes marked V (no 3D fix); left out by default, as the scoring servers do. */
    fun samples(text: String, includeInvalid: Boolean = false): List<Sample> {
        var dayStart = 0L
        val out = ArrayList<Sample>()
        var lastSecOfDay = -1
        var dayOffset = 0L
        for (raw in text.lineSequence()) {
            val line = raw.trimEnd('\r', '\n', ' ')
            if (line.startsWith("HFDTE")) { dateOf(line)?.let { dayStart = it }; continue }
            if (line.length < 35 || line[0] != 'B') continue
            val hh = line.num(1, 3) ?: continue
            val mm = line.num(3, 5) ?: continue
            val ss = line.num(5, 7) ?: continue
            if (hh > 23 || mm > 59 || ss > 59) continue
            val lat = coord(line, 7, 2, 'N', 'S') ?: continue
            val lon = coord(line, 15, 3, 'E', 'W') ?: continue
            val valid = line[24]
            if (valid != 'A' && !(includeInvalid && valid == 'V')) continue
            val pAlt = line.signed(25, 30)
            val gAlt = line.signed(30, 35)
            val sec = hh * 3600 + mm * 60 + ss
            // A jump back of more than 12 hours is midnight; a second or two back is a repeated fix.
            if (lastSecOfDay >= 0 && lastSecOfDay - sec > 12 * 3600) dayOffset += DAY_MS
            lastSecOfDay = sec
            val gps = (gAlt ?: pAlt ?: 0).toDouble()
            val baro = pAlt?.takeIf { !(it == 0 && (gAlt ?: 0) != 0) }?.toDouble()
            out += Sample(dayStart + dayOffset + sec * 1000L, lat, lon, gps, baro, 0f, 0f, null)
        }
        return out
    }

    /** The fixes as scoring points. */
    fun points(text: String): List<XcPoint> = samples(text).map { XcPoint(it.t, it.lat, it.lon) }

    private const val DAY_MS = 86_400_000L

    /** Midnight UTC of the HFDTE date, epoch ms; null if it cannot be read. */
    internal fun dateOf(line: String): Long? {
        val digits = Regex("(\\d{6})").find(line.substring(5))?.value ?: return null
        val d = digits.substring(0, 2).toInt(); val mo = digits.substring(2, 4).toInt(); val y = digits.substring(4, 6).toInt()
        if (d !in 1..31 || mo !in 1..12) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(if (y < 80) 2000 + y else 1900 + y, mo - 1, d, 0, 0, 0)
        return cal.timeInMillis
    }

    /** DDMMmmm[NS] or DDDMMmmm[EW] at [at]. */
    private fun coord(line: String, at: Int, degDigits: Int, pos: Char, neg: Char): Double? {
        val deg = line.num(at, at + degDigits) ?: return null
        val milliMin = line.num(at + degDigits, at + degDigits + 5) ?: return null
        val h = line[at + degDigits + 5]
        val v = deg + milliMin / 60_000.0
        return when (h) { pos -> v; neg -> -v; else -> null }
    }

    private fun String.num(from: Int, to: Int): Int? {
        if (to > length) return null
        var v = 0
        for (i in from until to) { val c = this[i]; if (c !in '0'..'9') return null; v = v * 10 + (c - '0') }
        return v
    }

    private fun String.signed(from: Int, to: Int): Int? {
        if (to > length) return null
        val s = substring(from, to)
        return if (s.startsWith("-")) s.substring(1).toIntOrNull()?.let { -it } else s.toIntOrNull()
    }
}
