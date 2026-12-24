package com.paraglidingatlas.garud.data

import java.util.Locale

/** What [IgcCheck] found. The file is fit to upload when [problems] is empty; [warnings] are worth knowing. */
data class IgcReport(val problems: List<String>, val warnings: List<String>, val fixes: Int) {
    val ok: Boolean get() = problems.isEmpty()
}

/**
 * Checks an IGC file before the pilot uploads it to a contest server such as XContest. Pure, for tests.
 * Problems: no A record on the first line, no valid HFDTE date, no B record, a B record that cannot be read
 * (time, latitude DDMMmmm N/S, longitude DDDMMmmm E/W, fix validity A or V), B records out of time order.
 * Warnings: gaps of more than 60 s between fixes. A time that jumps back by more than 12 hours is taken as
 * passing midnight UTC, not as out of order.
 */
object IgcCheck {
    const val GAP_S = 60

    fun check(text: String): IgcReport {
        val lines = text.lines().map { it.trimEnd('\r') }.filter { it.isNotEmpty() }
        val problems = ArrayList<String>()
        val warnings = ArrayList<String>()
        if (lines.isEmpty()) return IgcReport(listOf("The file is empty."), emptyList(), 0)
        if (!lines.first().startsWith("A")) problems += "The first line is not an A record (logger maker)."

        val date = lines.firstOrNull { it.startsWith("HFDTE") }
        if (date == null) problems += "There is no date line (HFDTE)."
        else if (!validDate(date)) problems += "The date line (HFDTE) cannot be read."

        var fixes = 0
        var bad = 0
        var firstBad = 0
        var lastS: Int? = null
        var dayOffset = 0
        var outOfOrder = 0
        var firstOutOfOrder = ""
        val gaps = ArrayList<Pair<Int, Int>>() // (time of day before the gap, gap length), seconds
        lines.forEachIndexed { n, line ->
            if (!line.startsWith("B")) return@forEachIndexed
            val secs = parseB(line)
            if (secs == null) {
                if (bad++ == 0) firstBad = n + 1
                return@forEachIndexed
            }
            fixes++
            val prev = lastS
            var t = secs + dayOffset
            if (prev != null && t < prev - 12 * 3600) { dayOffset += 86_400; t += 86_400 }
            if (prev != null) {
                if (t <= prev) {
                    if (outOfOrder++ == 0) firstOutOfOrder = hms(secs)
                    return@forEachIndexed
                }
                if (t - prev > GAP_S) gaps += prev to (t - prev)
            }
            lastS = t
        }
        if (bad > 0) problems += (if (bad == 1) "One track point (B record) cannot be read" else "$bad track points (B records) cannot be read") +
            ", first on line $firstBad."
        if (fixes == 0) problems += "There are no readable track points (B records)."
        if (outOfOrder > 0) problems += (if (outOfOrder == 1) "One track point is" else "$outOfOrder track points are") +
            " out of time order, first at $firstOutOfOrder UTC."
        gaps.take(3).forEach { (at, len) -> warnings += "Gap of ${gapText(len)} in the track after ${hms(at)} UTC." }
        if (gaps.size > 3) warnings += "${gaps.size - 3} more gaps over $GAP_S s."
        return IgcReport(problems, warnings, fixes)
    }

    /** HFDTEddmmyy or HFDTEDATE:ddmmyy[,nn]. */
    internal fun validDate(line: String): Boolean {
        val digits = line.removePrefix("HFDTE").removePrefix("DATE").removePrefix(":").take(6)
        if (digits.length != 6 || !digits.all { it.isDigit() }) return false
        val d = digits.substring(0, 2).toInt()
        val m = digits.substring(2, 4).toInt()
        return d in 1..31 && m in 1..12
    }

    /** Seconds of the UTC day of a B record, or null when any part is malformed. */
    internal fun parseB(line: String): Int? {
        if (line.length < 35) return null
        val hh = num(line, 1, 3) ?: return null
        val mm = num(line, 3, 5) ?: return null
        val ss = num(line, 5, 7) ?: return null
        if (hh > 23 || mm > 59 || ss > 59) return null
        val latD = num(line, 7, 9) ?: return null
        val latM = num(line, 9, 14) ?: return null
        val ns = line[14]
        val lonD = num(line, 15, 18) ?: return null
        val lonM = num(line, 18, 23) ?: return null
        val ew = line[23]
        val valid = line[24]
        if (ns != 'N' && ns != 'S') return null
        if (ew != 'E' && ew != 'W') return null
        if (valid != 'A' && valid != 'V') return null
        if (latM >= 60_000 || lonM >= 60_000) return null
        if (latD > 90 || lonD > 180 || (latD == 90 && latM > 0) || (lonD == 180 && lonM > 0)) return null
        if (!alt(line.substring(25, 30)) || !alt(line.substring(30, 35))) return null
        return hh * 3600 + mm * 60 + ss
    }

    private fun num(s: String, from: Int, to: Int): Int? {
        val p = s.substring(from, to)
        return if (p.all { it.isDigit() }) p.toInt() else null
    }

    private fun alt(p: String) = p.all { it.isDigit() } || (p[0] == '-' && p.drop(1).all { it.isDigit() })

    private fun hms(daySeconds: Int): String {
        val s = daySeconds % 86_400
        return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }

    private fun gapText(s: Int): String =
        if (s < 120) "$s s" else if (s % 60 == 0) "${s / 60} min" else "${s / 60} min ${s % 60} s"
}
