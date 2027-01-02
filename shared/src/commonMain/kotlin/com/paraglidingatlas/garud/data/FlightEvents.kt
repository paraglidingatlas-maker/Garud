package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr

/** Something that happened in a flight, at epoch milliseconds [t]. Stored in events.csv. */
sealed class FlightEvent(open val t: Long) {
    data class TakeOff(override val t: Long) : FlightEvent(t)
    data class Landing(override val t: Long) : FlightEvent(t)
    /** Started circling in lift; [avgClimb] is the 20 s average climb when it was noticed, m/s. */
    data class ThermalEntered(override val t: Long, val avgClimb: Double) : FlightEvent(t)
    /** Left a thermal: height gained, time in it and its average climb. */
    data class ThermalLeft(override val t: Long, val gainM: Double, val durationS: Long, val avgClimb: Double) : FlightEvent(t)
    data class GlideStarted(override val t: Long) : FlightEvent(t)
    /** A moment the pilot (or a later feature) marked, with a short text. */
    data class Marker(override val t: Long, val text: String) : FlightEvent(t)

    companion object {
        /** Review fix: the marker text kept when the crash alarm goes off in a recording (the game holds the flight). */
        val CRASH_ALARM: String get() = tr("Crash alarm")
    }

    /** The type word used in events.csv. */
    val type: String
        get() = when (this) {
            is TakeOff -> "takeoff"
            is Landing -> "landing"
            is ThermalEntered -> "thermal_in"
            is ThermalLeft -> "thermal_out"
            is GlideStarted -> "glide"
            is Marker -> "marker"
        }
}

/** What the glider is doing, as the event detector sees it. */
enum class FlightPhase { ON_GROUND, CLIMBING, GLIDING }

/**
 * Finds take-off, landing, thermals and glides from the fixes of a flight, one fix at a time.
 * Pure, so it can be run on recorded and simulated flights in tests. Thresholds:
 * - Take-off: ground speed over 15 km/h for 10 s with 25 m covered in them, or the height (5 s average) more than 15 m away
 *   from what it was 30 s earlier. The height rule needs a barometer, or GPS height together with
 *   ground speed over 8 km/h, because GPS height alone drifts by tens of metres on a still phone.
 * - Landing (after take-off), all over the last 60 s: average ground speed under 3 km/h with no fix over
 *   8 km/h, the 30 s average climb within ±0.3 m/s, and the phone still: the climb varying by less than
 *   0.15 m/s (standard deviation), or the accelerometer's peaks all within 0.08 g of 1 g. A pilot hanging
 *   still over a ridge in strong wind has ~0 ground speed but a restless climb and accelerometer.
 *   The 60 s must be covered by fixes: 20 or more, or for a slow logger at least 4 with no gap over 15 s and
 *   the height staying within 3 m.
 * - Thermal entered: the track turned more than 300° over the last 45 s and the 20 s average climb
 *   is over +0.3 m/s. Left: hardly turning for 20 s (under 60°, see [turning]) or the 20 s average under −0.5 m/s.
 *   Turns are counted on the heading over the last 3 s of positions, not the track handed in.
 * - Glide started: 30 s after leaving a thermal, once not turning.
 */
class EventDetector {

    private class Fix(val t: Long, val alt: Double, val vario: Double, val turn: Double, val speed: Float, val lat: Double, val lon: Double)

    private val fixes = ArrayDeque<Fix>()
    private val peaks = ArrayDeque<AccelPeak>()
    private var lastTrack: Double? = null

    var phase = FlightPhase.ON_GROUND
        private set
    val flying: Boolean get() = phase != FlightPhase.ON_GROUND

    private var fastSince: Long? = null
    private var flyingSince = 0L
    private var thermalStart: Fix? = null
    private var lastExitT = Long.MIN_VALUE
    private var glidePendingSince: Long? = null

    fun reset() {
        fixes.clear(); peaks.clear(); lastTrack = null; phase = FlightPhase.ON_GROUND
        fastSince = null; flyingSince = 0L; thermalStart = null; lastExitT = Long.MIN_VALUE; glidePendingSince = null
    }

    /** Feeds one fix with the current track over the ground (degrees, null when not moving). Returns any new events. */
    fun add(s: Sample, trackDeg: Double?): List<FlightEvent> {
        val t = s.t
        val alt = s.baroAlt ?: s.gpsAlt
        // The heading for counting turns is taken over the last 3 s of positions and only once the glider has moved
        // 6 m in them: from one fix to the next, a glider held near still by the wind gives headings that swing at
        // random, which added up to a "circle" (653 of 3,789 thermals on the owner's flights, chat 41).
        val heading = headingNow(s) ?: trackDeg.takeIf { fixes.isEmpty() || s.lat == fixes.last().lat && s.lon == fixes.last().lon && s.speed > 1f }
        val prevTrack = lastTrack
        val turn = if (prevTrack != null && heading != null) WindEstimator.angleDiff(prevTrack, heading) else 0.0
        if (heading != null) lastTrack = heading
        val fix = Fix(t, alt, s.vario.toDouble(), turn, s.speed, s.lat, s.lon)
        fixes.addLast(fix)
        while (fixes.isNotEmpty() && t - fixes.first().t > KEEP_MS) fixes.removeFirst()

        val out = ArrayList<FlightEvent>(2)
        if (!flying) {
            takeOff(s, t)?.let { out += FlightEvent.TakeOff(it); phase = FlightPhase.GLIDING; flyingSince = t }
            return out
        }

        landed(t)?.let { since ->
            out += FlightEvent.Landing(since)
            phase = FlightPhase.ON_GROUND
            fastSince = null; thermalStart = null; glidePendingSince = null
            return out
        }

        val climb20 = average(t - 20_000) { it.vario }
        val start = thermalStart
        if (start == null) {
            val turned = kotlin.math.abs(sumSince(maxOf(t - 45_000, lastExitT)) { it.turn })
            if (turned > THERMAL_TURN && climb20 != null && climb20 > THERMAL_CLIMB && span() >= 20_000) {
                val entry = firstSince(t - 20_000) ?: fix
                thermalStart = entry
                phase = FlightPhase.CLIMBING
                glidePendingSince = null
                out += FlightEvent.ThermalEntered(entry.t, climb20)
            } else {
                val pending = glidePendingSince
                if (pending != null && t - pending >= GLIDE_AFTER_MS && !turning(t)) {
                    out += FlightEvent.GlideStarted(t)
                    glidePendingSince = null
                }
            }
        } else {
            val straight = !turning(t) && t - start.t >= 20_000
            val sinking = climb20 != null && climb20 < LEAVE_SINK && t - start.t >= 20_000
            if (straight || sinking) {
                val exit = firstSince(t - 20_000)?.takeIf { it.t > start.t } ?: fix
                val duration = (exit.t - start.t) / 1000
                val gain = exit.alt - start.alt
                out += FlightEvent.ThermalLeft(exit.t, gain, duration, if (duration > 0) gain / duration else 0.0)
                thermalStart = null
                phase = FlightPhase.GLIDING
                lastExitT = exit.t
                glidePendingSince = exit.t
            }
        }
        return out
    }

    /** The way the glider went over the last [HEADING_MS] (the newest fix at least that old, at most 15 s old), or null when it hardly moved. */
    private fun headingNow(s: Sample): Double? {
        val from = fixes.lastOrNull { s.t - it.t >= HEADING_MS } ?: return null
        if (s.t - from.t > SLOW_GAP_MS) return null
        if (Stats.haversine(from.lat, from.lon, s.lat, s.lon) < HEADING_MIN_M) return null
        return WindEstimator.bearing(from.lat, from.lon, s.lat, s.lon)
    }

    private fun takeOff(s: Sample, t: Long): Long? {
        fastSince = if (s.speed > TAKEOFF_SPEED) fastSince ?: t else null
        // ... and the glider must have gone somewhere in those 10 s: a position that wanders while the GPS settles
        // reads as speed (8 take-offs minutes early in the owner's files, chat 41).
        fastSince?.let { since ->
            if (t - since >= 10_000) {
                val from = fixes.firstOrNull { it.t >= since }
                if (from == null || Stats.haversine(from.lat, from.lon, s.lat, s.lon) >= TAKEOFF_MOVED_M) return since
            }
        }
        // A clear height change: the last 5 s against the 5 s half a minute earlier. Only with a barometer,
        // or with GPS height while moving, as GPS height wanders on a still phone.
        if (span() >= 35_000 && (s.baroAlt != null || s.speed > MOVING_SPEED)) {
            val now = average(t - 5_000) { it.alt }
            val before = fixes.filter { it.t in (t - 35_000)..(t - 30_000) }.map { it.alt }.takeIf { it.isNotEmpty() }?.average()
            if (now != null && before != null && kotlin.math.abs(now - before) > TAKEOFF_HEIGHT_M) return t - 30_000
        }
        return null
    }

    /** Feeds one accelerometer peak (one a second), used to tell a phone lying still on the ground. */
    fun addAccel(p: AccelPeak) {
        peaks.addLast(p)
        while (peaks.isNotEmpty() && p.t - peaks.first().t > KEEP_MS) peaks.removeFirst()
    }

    /** The start of the last 60 s if the glider has landed in it, else null. */
    private fun landed(t: Long): Long? {
        val from = t - LANDED_MS
        if (t - flyingSince < LANDED_MS || fixes.first().t > from) return null
        val w = fixes.filter { it.t >= from }
        if (!covered(w, from, t)) return null
        // Few fixes say little about how restless the climb is (a glider parked over a ridge passed as landed in
        // 8 of the owner's flights thinned to a fix every 5 s), so a slow logger must also show a height that stays put.
        if (w.size < 20 && w.maxOf { it.alt } - w.minOf { it.alt } > SLOW_STILL_M) return null
        if (w.any { it.speed > MOVING_SPEED } || w.map { it.speed.toDouble() }.average() >= LANDED_SPEED) return null
        val climb30 = w.filter { it.t > t - 30_000 }.map { it.vario }.average()
        if (kotlin.math.abs(climb30) > LEVEL_CLIMB) return null
        val mean = w.map { it.vario }.average()
        val spread = kotlin.math.sqrt(w.sumOf { (it.vario - mean) * (it.vario - mean) } / w.size)
        val p = peaks.filter { it.t >= from }
        val stillByAccel = p.size >= 40 && p.all { kotlin.math.abs(it.g - 1f) <= STILL_G }
        if (spread >= STILL_CLIMB_SPREAD && !stillByAccel) return null
        return w.first().t
    }

    /**
     * Whether the fixes cover the whole window: 20 or more of them (a phone at a fix a second, as before), or, for
     * a slow logger (an IGC file with a fix every 4 to 15 s), at least [SLOW_FIXES] with no gap over [SLOW_GAP_MS].
     */
    private fun covered(w: List<Fix>, from: Long, t: Long): Boolean {
        if (w.size >= 20) return true
        if (w.size < SLOW_FIXES) return false
        var prev = from
        for (x in w) { if (x.t - prev > SLOW_GAP_MS) return false; prev = x.t }
        return t - prev <= SLOW_GAP_MS
    }

    /**
     * Turning: 60° or more of track change over the last 20 s, counted as the net turn of each 10 s half (so a change
     * of circling direction still counts). Adding up every fix's change whichever way, as before chat 41, let the
     * wobble of a straight track pass for turning, and a thermal then ended only once the glider sank: a third of
     * the owner's thermals were ended over half a minute late.
     */
    private fun turning(t: Long): Boolean {
        var a = 0.0; var b = 0.0
        for (x in fixes) if (x.t > t - 20_000) { if (x.t > t - 10_000) b += x.turn else a += x.turn }
        return kotlin.math.abs(a) + kotlin.math.abs(b) >= STRAIGHT_TURN
    }

    private fun span(): Long = if (fixes.isEmpty()) 0 else fixes.last().t - fixes.first().t

    private fun firstSince(from: Long): Fix? = fixes.firstOrNull { it.t >= from }

    private inline fun sumSince(from: Long, f: (Fix) -> Double): Double {
        var sum = 0.0
        for (x in fixes) if (x.t > from) sum += f(x)
        return sum
    }

    private inline fun average(from: Long, f: (Fix) -> Double): Double? {
        var sum = 0.0
        var n = 0
        for (x in fixes) if (x.t > from) { sum += f(x); n++ }
        return if (n == 0) null else sum / n
    }

    companion object {
        const val TAKEOFF_SPEED = 15f / 3.6f
        const val TAKEOFF_HEIGHT_M = 15.0
        const val TAKEOFF_MOVED_M = 25.0
        const val LANDED_SPEED = 3.0 / 3.6
        const val MOVING_SPEED = 8f / 3.6f
        const val LEVEL_CLIMB = 0.3
        const val LANDED_MS = 60_000L
        const val SLOW_FIXES = 4
        const val SLOW_GAP_MS = 15_000L
        const val SLOW_STILL_M = 3.0
        const val STILL_CLIMB_SPREAD = 0.15
        const val STILL_G = 0.08f
        const val HEADING_MS = 3_000L
        const val HEADING_MIN_M = 6.0
        const val THERMAL_TURN = 300.0
        const val THERMAL_CLIMB = 0.3
        const val LEAVE_SINK = -0.5
        const val STRAIGHT_TURN = 60.0
        const val GLIDE_AFTER_MS = 30_000L
        private const val KEEP_MS = 70_000L

        /** Runs the detector over a whole recorded flight, working out the track from the positions. */
        fun run(samples: List<Sample>, accel: List<AccelPeak> = emptyList()): List<FlightEvent> {
            val d = EventDetector()
            var k = 0
            var track: Double? = null
            val out = ArrayList<FlightEvent>()
            for (i in samples.indices) {
                val s = samples[i]
                if (i > 0) {
                    val p = samples[i - 1]
                    if (Stats.haversine(p.lat, p.lon, s.lat, s.lon) > 2.0) track = WindEstimator.bearing(p.lat, p.lon, s.lat, s.lon)
                }
                while (k < accel.size && accel[k].t <= s.t) d.addAccel(accel[k++])
                out += d.add(s, track)
            }
            return out
        }
    }
}
