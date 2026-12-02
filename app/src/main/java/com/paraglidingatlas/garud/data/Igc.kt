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

    fun write(samples: List<Sample>, pilot: String = "Pilot"): String {
        val sb = StringBuilder()
        val first = samples.firstOrNull()?.t ?: System.currentTimeMillis()
        sb.append("AXGDGARUD\r\n")
        sb.append("HFDTE").append(utc("ddMMyy", first)).append("\r\n")
        sb.append("HFPLTPILOTINCHARGE:").append(pilot).append("\r\n")
        sb.append("HFGTYGLIDERTYPE:Paraglider\r\n")
        sb.append("HFDTM100GPSDATUM:WGS-1984\r\n")
        sb.append("HFFTYFRTYPE:Garud,Android\r\n")
        for (s in samples) sb.append(bRecord(s)).append("\r\n")
        return sb.toString()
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
