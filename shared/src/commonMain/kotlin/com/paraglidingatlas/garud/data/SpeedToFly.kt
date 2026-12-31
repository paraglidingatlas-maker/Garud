package com.paraglidingatlas.garud.data

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** Faster, slower or on speed, against the speed to fly. */
enum class StfVerdict(val label: String) { FASTER(tr("Faster")), SLOWER(tr("Slower")), ON_SPEED(tr("On speed")) }

/** What the Glide page shows: the speed to fly and how the glider is doing against it. */
data class StfNow(
    /** Airspeed to fly, km/h. */
    val targetKmh: Double,
    /** Estimated airspeed now, km/h (ground velocity with the wind taken off). */
    val airspeedKmh: Double,
    /** The MacCready setting used, m/s. */
    val mc: Double,
    /** Air-mass vertical movement, m/s, positive when the air rises. */
    val netto: Double,
    /** Headwind along the track, km/h (negative for a tailwind). */
    val headwindKmh: Double,
    val verdict: StfVerdict
)

/** How a flight's glides compared with the speed to fly, for the debrief. */
data class StfFlight(
    /** Seconds counted as straight gliding. */
    val glideS: Int,
    /** Share of glide time within [StfMaths.DEBRIEF_BAND_KMH] of the speed to fly at MC 0, 0 to 1. */
    val shareMc0: Double,
    /** The same at the flight's average climb, and that climb (m/s), or null without thermals. */
    val shareAvgClimb: Double?,
    val avgClimb: Double?,
    /** Share of glide time flown faster or slower than the MC 0 speed by more than the band. */
    val fasterShare: Double,
    val slowerShare: Double,
    /** Estimated height lost against gliding at the MC 0 speed over the same ground, metres, never negative. */
    val heightCostM: Double,
    /** True when the wind came from circling; false means ground speed stood in for airspeed. */
    val hadWind: Boolean
)

/**
 * Speed to fly (MacCready) and the numbers around it. Pure arithmetic over [Polar.speedToFly], so it
 * can be tested. Speeds km/h, climbs and sinks m/s.
 *
 * Air-mass movement (netto) = measured climb + the polar's sink at the estimated airspeed: what the air
 * itself did. The speed to fly then uses airmassSink = −netto and the headwind along the track.
 */
object StfMaths {
    /** MacCready settings the pilot can pick; [AUTO] uses the last thermal's average climb. */
    val MC_CHOICES = listOf(0.0, 0.5, 1.0, 1.5, 2.0)
    const val AUTO = -1.0

    /** "On speed" within this many km/h of the target in the air. */
    const val BAND_KMH = 3.0

    /** "Within" this many km/h for the debrief share. */
    const val DEBRIEF_BAND_KMH = 5.0

    /** Fixes in the live averages: 20 s at one fix a second. */
    const val WINDOW_FIXES = 20

    /** Auto MacCready: the last thermal's average climb rounded to 0.5, 0 to 3 m/s; 0 before any thermal. */
    fun autoMc(lastThermalClimb: Double?): Double {
        val c = lastThermalClimb ?: return 0.0
        if (c.isNaN() || c <= 0) return 0.0
        return ((c * 2).roundToInt() / 2.0).coerceIn(0.0, 3.0)
    }

    /** The MacCready value to fly with for a stored setting. */
    fun mcFor(setting: Double, lastThermalClimb: Double?): Double =
        if (setting < 0) autoMc(lastThermalClimb) else setting

    /** Air-mass vertical speed, m/s (positive rising), from the measured climb and the polar's sink at [airspeedKmh]. */
    fun netto(climb: Double, airspeedKmh: Double, polar: Polar): Double = climb + polar.sink(airspeedKmh)

    /** Wind component against a ground track, km/h: positive on the nose, negative behind. */
    fun headwindKmh(trackDeg: Double, wind: Wind?): Double {
        if (wind == null) return 0.0
        val (ue, un) = velocity(1.0, trackDeg)
        return -(wind.east * ue + wind.north * un) * 3.6
    }

    /** Airspeed, km/h, from one ground speed (m/s) and track with the wind taken off; ground speed when the wind is unknown. */
    fun airspeedKmh(speed: Double, trackDeg: Double, wind: Wind?): Double {
        if (wind == null) return speed * 3.6
        val (e, n) = velocity(speed, trackDeg)
        return hypot(e - wind.east, n - wind.north) * 3.6
    }

    fun verdict(targetKmh: Double, airspeedKmh: Double, band: Double = BAND_KMH): StfVerdict = when {
        airspeedKmh < targetKmh - band -> StfVerdict.FASTER
        airspeedKmh > targetKmh + band -> StfVerdict.SLOWER
        else -> StfVerdict.ON_SPEED
    }

    /**
     * The live speed to fly from the last [WINDOW_FIXES] fixes (about one a second): ground [speeds] m/s,
     * [tracks] degrees, [climbs] m/s, newest last. Null with fewer than 5 moving fixes.
     */
    fun now(polar: Polar, mc: Double, wind: Wind?, speeds: List<Float>, tracks: List<Float?>, climbs: List<Float>): StfNow? {
        val n = minOf(WINDOW_FIXES, speeds.size, tracks.size, climbs.size)
        if (n < 5) return null
        val air = ArrayList<Double>()
        val head = ArrayList<Double>()
        var climb = 0.0
        for (k in 0 until n) {
            val s = speeds[speeds.size - n + k].toDouble()
            val tr = tracks[tracks.size - n + k]?.toDouble()
            climb += climbs[climbs.size - n + k]
            if (tr == null || s < 2.0) continue
            air += airspeedKmh(s, tr, wind)
            head += headwindKmh(tr, wind)
        }
        if (air.size < 5) return null
        val va = air.average()
        val netto = netto(climb / n, va, polar)
        val hw = head.average()
        val target = polar.speedToFly(mc, -netto, hw)
        return StfNow(target, va, mc, netto, hw, verdict(target, va))
    }

    /**
     * Glide seconds of a recorded flight compared with the speed to fly. A second counts as gliding when
     * airborne (take-off to landing, or the whole recording without events), outside thermals, and the
     * track turned less than 60 degrees over the 20 s around it. Wind from the flight's wind points
     * (the latest one before each second), else estimated from its circles, else none.
     */
    fun flight(f: Flight, polar: Polar): StfFlight? {
        val s = f.samples
        if (s.size < 30) return null
        val takeOff = f.events.firstOrNull { it is FlightEvent.TakeOff }?.t ?: s.first().t
        val landing = f.events.firstOrNull { it is FlightEvent.Landing }?.t ?: s.last().t
        val thermals = ArrayList<LongRange>()
        var inAt: Long? = null
        for (e in f.events) when (e) {
            is FlightEvent.ThermalEntered -> inAt = e.t
            is FlightEvent.ThermalLeft -> { thermals += (inAt ?: (e.t - e.durationS * 1000))..e.t; inAt = null }
            else -> {}
        }
        inAt?.let { thermals += it..landing }
        val climbs = f.events.filterIsInstance<FlightEvent.ThermalLeft>().filter { it.durationS >= 30 && it.avgClimb > 0 }
        val avgClimb = if (climbs.isEmpty()) null
            else climbs.sumOf { it.avgClimb * it.durationS } / climbs.sumOf { it.durationS }.toDouble()

        // Tracks between fixes, and the 20 s centred sums of turning.
        val track = DoubleArray(s.size) { Double.NaN }
        for (i in 1 until s.size) {
            val p = s[i - 1]; val q = s[i]
            track[i] = if (Stats.haversine(p.lat, p.lon, q.lat, q.lon) > 2.0) WindEstimator.bearing(p.lat, p.lon, q.lat, q.lon)
                else track[i - 1]
        }
        // Wind as recorded; for older or imported flights, worked out again from the circles.
        val winds = f.wind.sortedBy { it.t }.ifEmpty {
            val est = WindEstimator()
            val out = ArrayList<WindPoint>()
            for (i in s.indices) {
                val w = est.add(s[i].t, s[i].speed.toDouble(), track[i].takeIf { !it.isNaN() })
                if (w != null && w.atMs != out.lastOrNull()?.t) out += WindPoint(w.atMs, w.speed, w.fromDeg)
            }
            out
        }
        var wi = -1

        var glide = 0; var in0 = 0; var inAvg = 0; var fast = 0; var slow = 0
        var cost = 0.0
        for (i in s.indices) {
            val x = s[i]
            if (x.t < takeOff || x.t > landing || thermals.any { x.t in it } || track[i].isNaN() || x.speed < 3f) continue
            // Turning over the 20 s around this fix.
            var turn = 0.0
            var j = i
            while (j > 0 && x.t - s[j - 1].t <= 10_000) { j--; }
            var k = i
            while (k < s.size - 1 && s[k + 1].t - x.t <= 10_000) k++
            for (m in j + 1..k) if (!track[m].isNaN() && !track[m - 1].isNaN()) turn += WindEstimator.angleDiff(track[m - 1], track[m])
            if (abs(turn) >= 60.0 || k - j < 10) continue

            while (wi + 1 < winds.size && winds[wi + 1].t <= x.t) wi++
            val w = winds.getOrNull(maxOf(wi, 0))?.let { windOf(it) }
            // 20 s average climb around this fix, for the air-mass estimate.
            var cs = 0.0
            for (m in j..k) cs += s[m].vario
            val climb = cs / (k - j + 1)
            val va = airspeedKmh(x.speed.toDouble(), track[i], w)
            val hw = headwindKmh(track[i], w)
            val netto = netto(climb, va, polar)
            val v0 = polar.speedToFly(0.0, -netto, hw)
            glide++
            if (abs(va - v0) <= DEBRIEF_BAND_KMH) in0++
            else if (va > v0) fast++ else slow++
            if (avgClimb != null && abs(va - polar.speedToFly(avgClimb, -netto, hw)) <= DEBRIEF_BAND_KMH) inAvg++
            cost += extraSink(polar, va, v0, netto, hw)
        }
        if (glide < 30) return null
        return StfFlight(
            glideS = glide,
            shareMc0 = in0.toDouble() / glide,
            shareAvgClimb = avgClimb?.let { inAvg.toDouble() / glide },
            avgClimb = avgClimb,
            fasterShare = fast.toDouble() / glide,
            slowerShare = slow.toDouble() / glide,
            heightCostM = cost.coerceAtLeast(0.0),
            hadWind = winds.isNotEmpty()
        )
    }

    /**
     * Height lost in one second at airspeed [va] beyond what the ideal speed [vi] would have lost over the
     * same ground, in air moving [netto] m/s with [headwind] km/h. Zero when either speed makes no progress.
     */
    fun extraSink(polar: Polar, va: Double, vi: Double, netto: Double, headwind: Double): Double {
        val gsA = (va - headwind) / 3.6
        val gsI = (vi - headwind) / 3.6
        if (gsA <= 0.5 || gsI <= 0.5) return 0.0
        val sinkA = polar.sink(va) - netto
        val sinkI = polar.sink(vi) - netto
        return (sinkA - sinkI * gsA / gsI).coerceAtLeast(0.0)
    }

    /** A stored wind point as a wind vector (the way the air moves). */
    fun windOf(p: WindPoint): Wind {
        val (e, n) = velocity(p.speedMs, (p.fromDeg + 180.0) % 360.0)
        return Wind(e, n, p.t)
    }
}
