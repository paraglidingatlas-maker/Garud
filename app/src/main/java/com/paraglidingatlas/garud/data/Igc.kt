package com.paraglidingatlas.garud.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Writes a flight as an IGC file, the standard tracklog format.
 * The file carries no security (G) record, so contest servers will treat it as unvalidated.
 */
object Igc {

    /** Wave 5, R7: the A record Garud writes; only files that start with it are Garud's own. */
    const val A_RECORD = "AXGDGARUD"
    const val DEFAULT_PILOT = "Pilot"
    const val DEFAULT_GLIDER = "Paraglider"
    private const val PILOT_KEY = "HFPLTPILOTINCHARGE:"
    private const val GLIDER_KEY = "HFGTYGLIDERTYPE:"
    private const val GLIDER_ID_KEY = "HFGIDGLIDERID:"

    fun write(samples: List<Sample>, pilot: String = DEFAULT_PILOT, glider: String = DEFAULT_GLIDER): String {
        val sb = StringBuilder()
        val first = samples.firstOrNull()?.t ?: System.currentTimeMillis()
        sb.append(A_RECORD).append("\r\n")
        sb.append("HFDTE").append(utc("ddMMyy", first)).append("\r\n")
        sb.append(PILOT_KEY).append(clean(pilot, DEFAULT_PILOT)).append("\r\n")
        sb.append(GLIDER_KEY).append(clean(glider, DEFAULT_GLIDER)).append("\r\n")
        sb.append(GLIDER_ID_KEY).append("\r\n") // Wave 5, R7: left blank
        sb.append("HFDTM100GPSDATUM:WGS-1984\r\n")
        sb.append("HFFTYFRTYPE:Garud,Android\r\n")
        for (s in samples) sb.append(bRecord(s)).append("\r\n")
        return sb.toString()
    }

    // ---------- Wave 5, R7: pilot and glider in the header ----------

    /** The pilot's name from settings, or "Pilot" when blank. */
    fun pilotOf(name: String): String = clean(name, DEFAULT_PILOT)

    /** The wing's name, or "Paraglider" for the generic wing or none. */
    fun gliderOf(wing: Wing?): String = if (wing == null || wing.generic) DEFAULT_GLIDER else clean(wing.name, DEFAULT_GLIDER)

    /** Printable ASCII only (IGC is ASCII; CR, LF and non-ASCII would break the file), at most 60 characters. */
    fun clean(text: String, fallback: String): String {
        val folded = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        val ascii = folded.filter { it in ' '..'~' }.trim().take(60).trim()
        return ascii.ifEmpty { fallback }
    }

    /**
     * A Garud-written IGC file with its pilot and glider lines set to [pilot] and [glider], for sharing. Files from
     * other loggers (imported, with their own A record and security record) are returned unchanged, never rewritten.
     */
    fun withHeader(text: String, pilot: String, glider: String): String {
        if (!text.startsWith(A_RECORD)) return text
        val lines = text.split("\r\n", "\n").let { if (it.lastOrNull()?.isEmpty() == true) it.dropLast(1) else it }
        val out = StringBuilder()
        val hasId = lines.any { it.startsWith(GLIDER_ID_KEY) }
        for (l in lines) {
            when {
                l.startsWith(PILOT_KEY) -> out.append(PILOT_KEY).append(clean(pilot, DEFAULT_PILOT))
                l.startsWith(GLIDER_KEY) -> {
                    out.append(GLIDER_KEY).append(clean(glider, DEFAULT_GLIDER))
                    if (!hasId) out.append("\r\n").append(GLIDER_ID_KEY)
                }
                else -> out.append(l)
            }
            out.append("\r\n")
        }
        return out.toString()
    }

    fun bRecord(s: Sample): String {
        val pressureAlt = (s.baroAlt ?: s.gpsAlt).roundToInt()
        return "B" + utc("HHmmss", s.t) +
            coord(s.lat, 2, if (s.lat >= 0) 'N' else 'S') +
            coord(s.lon, 3, if (s.lon >= 0) 'E' else 'W') +
            "A" + alt(pressureAlt) + alt(s.gpsAlt.roundToInt())
    }

    /** Degrees and decimal minutes: DDMMmmm for latitude, DDDMMmmm for longitude. */
    internal fun coord(value: Double, degDigits: Int, hemisphere: Char): String {
        val a = abs(value)
        var deg = floor(a).toInt()
        var thousandthsOfMinute = ((a - deg) * 60_000).roundToInt()
        if (thousandthsOfMinute >= 60_000) {
            thousandthsOfMinute -= 60_000
            deg += 1
        }
        return String.format(Locale.US, "%0${degDigits}d%05d", deg, thousandthsOfMinute) + hemisphere
    }

    internal fun alt(metres: Int): String =
        if (metres >= 0) String.format(Locale.US, "%05d", metres.coerceAtMost(99_999))
        else String.format(Locale.US, "-%04d", (-metres).coerceAtMost(9_999))

    private fun utc(pattern: String, ms: Long): String {
        val f = SimpleDateFormat(pattern, Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        return f.format(Date(ms))
    }
}
