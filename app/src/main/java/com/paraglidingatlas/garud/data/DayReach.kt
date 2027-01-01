package com.paraglidingatlas.garud.data

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/**
 * Pack A, A6 (chat 35): the possible distance of a day, for this pilot. Worked out in four plain steps, each shown on
 * the screen: the hours the air is usable and inside the pilot's limits; the climb that air gives; the pace a wing
 * makes across country with that climb and the wind behind it; and how much of that pace and of those hours this
 * pilot uses, from his own flights when there are enough, else a starting guess for his wing class.
 * Pure, so it is unit-tested. Every constant is a starting value of mine, not a measured one: a rough guide only.
 */

/** The pilot's own cross-country pace, from [flights] flights of 45 minutes or more. */
data class OwnPace(val flights: Int, val kmh: Double, val longestH: Double)

/**
 * The day's reach. [km] is for this pilot, [dayKm] for a practised cross-country pilot on the same wing (both rounded
 * to 5; [km] 0: a day for flying near the hill). [fromHour] to [toHour] (exclusive) are the usable hours, [flyH] the
 * hours of them this pilot is counted to fly.
 */
data class DayReach(
    val km: Int, val dayKm: Int, val fromHour: Int, val toHour: Int, val flyH: Double,
    val climbMs: Double, val windKmh: Double, val paceKmh: Double, val share: Double, val own: OwnPace?, val cert: Cert
)

object DayReaches {
    /** An hour is usable for going somewhere from this much lift above take-off. */
    const val USABLE_LIFT_M = 600.0
    /** Of the usable hours, this much goes on getting up at the start and on the last glide. */
    const val LOST_H = 1.0
    /** A practised pilot makes this share of the pace the wing's figures give: the rest goes on searching and low saves. */
    const val PRACTISED = 0.6
    /** Half of the wind aloft helps: a flight rarely goes straight downwind all day. Never counted above [WIND_MAX_KMH]. */
    const val WIND_SHARE = 0.5
    const val WIND_MAX_KMH = 25.0
    /** The pace of a practised pilot that a pilot's own pace is set against. */
    const val PRACTISED_KMH = 20.0
    /** The pilot's own pace counts from this many flights of [OWN_MIN_S] or longer. */
    const val OWN_FLIGHTS = 5
    const val OWN_MIN_S = 45 * 60L

    /** The climb a usable lift gives, m/s averaged over a thermal: 1.4 at 1000 m, 2.2 at 2000 m, never above 3.5. */
    fun climbFor(liftM: Double): Double = (0.6 + 0.8 * liftM / 1000.0).coerceIn(0.3, 3.5)

    /** The share of a practised pilot's pace, and the longest flight counted, for a wing class with no flights to go on. */
    fun starting(cert: Cert): Pair<Double, Double> = when (cert) {
        Cert.EN_A -> 0.3 to 2.0
        Cert.EN_B -> 0.5 to 4.0
        Cert.EN_C -> 0.75 to 6.0
        Cert.EN_D, Cert.CCC -> 0.9 to 8.0
    }

    /**
     * The pilot's own pace from (airtime in seconds, free distance in km) of his flights: the pace of his better
     * flights (three quarters of them are slower) and his longest airtime. Null under [OWN_FLIGHTS] flights.
     */
    fun pace(flights: List<Pair<Long, Double>>): OwnPace? {
        val long = flights.filter { it.first >= OWN_MIN_S && it.second >= 0 }
        if (long.size < OWN_FLIGHTS) return null
        val speeds = long.map { it.second / (it.first / 3600.0) }.sorted()
        return OwnPace(long.size, speeds[((speeds.size - 1) * 0.75).roundToInt()], long.maxOf { it.first } / 3600.0)
    }

    /** The pace a wing makes through still air between climbs of [climbMs]: glide at the speed to fly, then climb back. */
    fun airPace(polar: Polar, climbMs: Double): Double {
        val v = polar.speedToFly(climbMs, 0.0, 0.0)
        val sink = polar.sink(v)
        return v * climbMs / (climbMs + sink)
    }

    /**
     * The reach of [plan]'s day. Usable hours: the longest run of hours in daylight that are not a no-go for this
     * pilot and have [USABLE_LIFT_M] of lift or more. Null when the forecast has no top of lift for the day.
     */
    fun of(f: WeatherForecast, plan: DayPlan, groundM: Double, polar: Polar, cert: Cert, own: OwnPace?): DayReach? {
        val day = f.day(plan.date)
        val hours = f.hoursOn(plan.date).associateBy { it.hour }
        if (hours.values.none { it.boundaryLayerM != null }) return null
        fun usable(v: HourVerdict): Boolean {
            val h = hours[v.hour] ?: return false
            return v.hour >= plan.fromHour && v.verdict != Verdict.NOGO && Weather.daylight(h, day) && (DayChecks.liftOf(h) ?: 0.0) >= USABLE_LIFT_M
        }
        // The longest run of usable hours.
        var best = 0 to 0
        var start = -1
        val judged = plan.hours.sortedBy { it.hour }
        for ((i, v) in judged.withIndex()) {
            if (usable(v)) { if (start < 0) start = v.hour }
            if (start >= 0 && (!usable(v) || i == judged.lastIndex)) {
                val end = if (usable(v)) v.hour + 1 else v.hour
                if (end - start > best.second - best.first) best = start to end
                start = -1
            }
        }
        val (share, longest) = own?.let { (it.kmh / PRACTISED_KMH).coerceIn(0.1, 1.0) to max(1.0, 1.25 * it.longestH) } ?: starting(cert)
        val run = (best.first until best.second).mapNotNull { hours[it] }
        if (run.size < 2) return DayReach(0, 0, best.first, best.second, 0.0, 0.0, 0.0, 0.0, share, own, cert)
        val climb = run.mapNotNull { DayChecks.liftOf(it) }.map { climbFor(it) }.average()
        val wind = run.mapNotNull { GoNoGo.aloftLevel(it, groundM)?.speedKmh ?: it.windKmh }.takeIf { it.isNotEmpty() }?.average() ?: 0.0
        val pace = PRACTISED * airPace(polar, climb) + WIND_SHARE * min(wind, WIND_MAX_KMH)
        val dayH = max(0.0, run.size - LOST_H)
        val flyH = min(dayH, longest)
        fun round5(km: Double) = (km / 5).roundToInt() * 5
        return DayReach(round5(pace * share * flyH), round5(pace * dayH), best.first, best.second, flyH, climb, wind, pace * share, share, own, cert)
    }

    // ---------- words ----------

    /** "About 40 km", or the words for a day that is not for going anywhere. */
    fun head(r: DayReach, dist: (Double) -> String): String = when {
        r.toHour - r.fromHour < 2 -> tr("Not a day for distance")
        r.km < 10 -> tr("A day for flying near the hill")
        else -> tr("About {0}", dist(r.km * 1000.0))
    }

    /** Where the pilot's share comes from. */
    fun basis(r: DayReach): String =
        if (r.own != null) tr("For you: from the pace of your own {0} flights of 45 minutes or more.", r.own.flights)
        else tr("For you: a starting guess for {0} wings, until Garud has five of your flights of 45 minutes or more.", r.cert.label)
}
