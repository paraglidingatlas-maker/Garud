package com.paraglidingatlas.garud.data

import java.util.Locale
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** One observation about a flight, tied to a moment in the track. */
data class Finding(val title: String, val detail: String, val atS: Long)

/**
 * First, simple findings from a single flight. No baseline yet, so these describe the
 * flight rather than judge it; confidence stays low until there are more flights.
 */
object Findings {

    fun of(flight: Flight): List<Finding> {
        val s = flight.samples
        if (s.size < 180) return emptyList()
        val t0 = s.first().t
        fun at(i: Int) = (s[i].t - t0) / 1000
        val out = ArrayList<Finding>()

        // Strongest minute of climb.
        val w = 60
        var best = -1
        var bestAvg = Double.NEGATIVE_INFINITY
        var sum = 0.0
        for (i in s.indices) {
            sum += s[i].vario
            if (i >= w) sum -= s[i - w].vario
            if (i >= w - 1 && sum / w > bestAvg) { bestAvg = sum / w; best = i - w + 1 }
        }
        if (best >= 0 && bestAvg > 0.3) {
            val hrs = s.subList(best, best + w).mapNotNull { it.hr }
            val pulse = if (hrs.isEmpty()) "" else tr(", pulse {0} bpm", hrs.average().roundToInt())
            out += Finding(
                tr("Best climb"),
                String.format(Locale.US, tr("%+.1f m/s averaged over a minute from %s m%s."),
                    bestAvg, s[best].gpsAlt.roundToInt(), pulse),
                at(best)
            )
        }

        // Highest pulse away from launch and landing.
        val skip = 120
        val mid = (skip until s.size - skip).filter { s[it].hr != null }
        if (mid.isNotEmpty()) {
            val i = mid.maxBy { s[it].hr!! }
            val ground = s.last().gpsAlt
            val above = (s[i].gpsAlt - ground).roundToInt()
            val low = above < 450
            out += Finding(
                tr("Pulse peak"),
                tr("{0} bpm at {1} m above landing", s[i].hr, above) +
                    (if (low) tr(", while low. Worth replaying how that low point developed.") else "."),
                at(i)
            )
        }

        // Longest straight glide: a run of sinking flight at speed, at least a minute long.
        var runStart = -1
        var bestRun = 0 to 0
        for (i in s.indices) {
            val gliding = s[i].vario < -0.2 && s[i].speed > 6f
            if (gliding && runStart < 0) runStart = i
            if ((!gliding || i == s.lastIndex) && runStart >= 0) {
                if (i - runStart > bestRun.second - bestRun.first) bestRun = runStart to i
                runStart = -1
            }
        }
        val (a, b) = bestRun
        if (b - a >= 60) {
            val dist = Stats.trackDistanceM(s.subList(a, b + 1))
            val lost = s[a].gpsAlt - s[b].gpsAlt
            if (lost > 20) {
                out += Finding(
                    tr("Longest glide"),
                    String.format(Locale.US, tr("%.1f km at about 1:%d, losing %d m."),
                        dist / 1000, (dist / lost).roundToInt(), lost.roundToInt()),
                    at(a)
                )
            }
        }
        return out.sortedBy { it.atS }
    }
}
