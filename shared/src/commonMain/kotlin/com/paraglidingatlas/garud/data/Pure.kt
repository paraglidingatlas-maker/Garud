package com.paraglidingatlas.garud.data

import kotlin.math.PI

// Wave 8, 8.8: the few things Java gave for free, written in plain Kotlin so the shared code runs on an iPhone too.

fun toRadians(deg: Double): Double = deg * PI / 180.0
fun toDegrees(rad: Double): Double = rad * 180.0 / PI

/** [n] as digits, padded on the left with zeros to [width]. Negative numbers keep their sign in front. */
fun zeroPad(n: Int, width: Int): String = zeroPad(n.toLong(), width)
fun zeroPad(n: Long, width: Int): String =
    if (n < 0) "-" + (-n).toString().padStart(width, '0') else n.toString().padStart(width, '0')

/** The phone's clock, epoch milliseconds. */
expect fun nowMs(): Long

/** Accented letters turned into their plain letter ("é" to "e"); anything else is left as it is. */
expect fun foldAccents(text: String): String

/** Calendar date and time of day in UTC, without Java's calendar classes. */
data class UtcTime(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val second: Int) {
    /** "241231" */
    val ddMMyy: String get() = zeroPad(day, 2) + zeroPad(month, 2) + zeroPad(year % 100, 2)
    /** "134502" */
    val hhmmss: String get() = zeroPad(hour, 2) + zeroPad(minute, 2) + zeroPad(second, 2)

    companion object {
        const val DAY_MS = 86_400_000L

        fun of(epochMs: Long): UtcTime {
            val days = epochMs.floorDiv(DAY_MS)
            val ms = epochMs.mod(DAY_MS)
            val (y, m, d) = civil(days)
            val s = (ms / 1000).toInt()
            return UtcTime(y, m, d, s / 3600, (s % 3600) / 60, s % 60)
        }

        /** Midnight UTC of the day [epochMs] falls on. */
        fun dayStart(epochMs: Long): Long = epochMs.floorDiv(DAY_MS) * DAY_MS

        /** Epoch ms of a UTC date and time. Months run 1 to 12. */
        fun toMs(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0, second: Int = 0): Long =
            daysFromCivil(year, month, day) * DAY_MS + (hour * 3600L + minute * 60L + second) * 1000L

        // Howard Hinnant's civil-date algorithms (public domain), exact over the whole Gregorian calendar.
        private fun civil(z0: Long): Triple<Int, Int, Int> {
            val z = z0 + 719_468
            val era = z.floorDiv(146_097L)
            val doe = (z - era * 146_097).toInt()
            val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
            val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
            val mp = (5 * doy + 2) / 153
            val d = doy - (153 * mp + 2) / 5 + 1
            val m = if (mp < 10) mp + 3 else mp - 9
            val y = (yoe + era * 400).toInt() + if (m <= 2) 1 else 0
            return Triple(y, m, d)
        }

        private fun daysFromCivil(y0: Int, m: Int, d: Int): Long {
            val y = (if (m <= 2) y0 - 1 else y0).toLong()
            val era = y.floorDiv(400L)
            val yoe = (y - era * 400).toInt()
            val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
            val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
            return era * 146_097 + doe - 719_468
        }
    }
}
