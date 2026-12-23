package com.paraglidingatlas.garud.data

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
 * - Take-off: ground speed over 15 km/h for 10 s, or the height (5 s average) more than 15 m away
 *   from what it was 30 s earlier.
 * - Landing (after take-off): ground speed under 3 km/h and climb within ±0.3 m/s for 30 s.
 * - Thermal entered: the track turned more than 300° over the last 45 s and the 20 s average climb
 *   is over +0.3 m/s. Left: hardly turning for 20 s (under 90° in all) or the 20 s average under −0.5 m/s.
 * - Glide started: 30 s after leaving a thermal, once not turning.
 */
class EventDetector {

    private class Fix(val t: Long, val alt: Double, val vario: Double, val turn: Double)

    private val fixes = ArrayDeque<Fix>()
    private var lastTrack: Double? = null

    var phase = FlightPhase.ON_GROUND
        private set
    val flying: Boolean get() = phase != FlightPhase.ON_GROUND

    private var fastSince: Long? = null
    private var slowSince: Long? = null
    private var thermalStart: Fix? = null
    private var lastExitT = Long.MIN_VALUE
    private var glidePendingSince: Long? = null

    fun reset() {
        fixes.clear(); lastTrack = null; phase = FlightPhase.ON_GROUND
        fastSince = null; slowSince = null; thermalStart = null; lastExitT = Long.MIN_VALUE; glidePendingSince = null
    }

    /** Feeds one fix with the current track over the ground (degrees, null when not moving). Returns any new events. */
    fun add(s: Sample, trackDeg: Double?): List<FlightEvent> {
        val t = s.t
        val alt = s.baroAlt ?: s.gpsAlt
        val prevTrack = lastTrack
        val turn = if (prevTrack != null && trackDeg != null) WindEstimator.angleDiff(prevTrack, trackDeg) else 0.0
        if (trackDeg != null) lastTrack = trackDeg
        val fix = Fix(t, alt, s.vario.toDouble(), turn)
        fixes.addLast(fix)
        while (fixes.isNotEmpty() && t - fixes.first().t > KEEP_MS) fixes.removeFirst()

        val out = ArrayList<FlightEvent>(2)
        if (!flying) {
            takeOff(s, t)?.let { out += FlightEvent.TakeOff(it); phase = FlightPhase.GLIDING; slowSince = null }
            return out
        }

        // Landing: slow and level for half a minute.
        val slow = s.speed < LANDED_SPEED && kotlin.math.abs(s.vario) <= LEVEL_CLIMB
        slowSince = if (slow) slowSince ?: t else null
        val since = slowSince
        if (since != null && t - since >= LANDED_MS) {
            out += FlightEvent.Landing(since)
            phase = FlightPhase.ON_GROUND
            fastSince = null; thermalStart = null; glidePendingSince = null; slowSince = null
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

    private fun takeOff(s: Sample, t: Long): Long? {
        fastSince = if (s.speed > TAKEOFF_SPEED) fastSince ?: t else null
        fastSince?.let { if (t - it >= 10_000) return it }
        // A clear height change: the last 5 s against the 5 s half a minute earlier.
        if (span() >= 35_000) {
            val now = average(t - 5_000) { it.alt }
            val before = fixes.filter { it.t in (t - 35_000)..(t - 30_000) }.map { it.alt }.takeIf { it.isNotEmpty() }?.average()
            if (now != null && before != null && kotlin.math.abs(now - before) > TAKEOFF_HEIGHT_M) return t - 30_000
        }
        return null
    }

    /** Hardly turning: under 90° of track change, either way, over the last 20 s. */
    private fun turning(t: Long): Boolean = sumSince(t - 20_000) { kotlin.math.abs(it.turn) } >= STRAIGHT_TURN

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
        const val LANDED_SPEED = 3f / 3.6f
        const val LEVEL_CLIMB = 0.3f
        const val LANDED_MS = 30_000L
        const val THERMAL_TURN = 300.0
        const val THERMAL_CLIMB = 0.3
        const val LEAVE_SINK = -0.5
        const val STRAIGHT_TURN = 90.0
        const val GLIDE_AFTER_MS = 30_000L
        private const val KEEP_MS = 60_000L

        /** Runs the detector over a whole recorded flight, working out the track from the positions. */
        fun run(samples: List<Sample>): List<FlightEvent> {
            val d = EventDetector()
            var track: Double? = null
            val out = ArrayList<FlightEvent>()
            for (i in samples.indices) {
                val s = samples[i]
                if (i > 0) {
                    val p = samples[i - 1]
                    if (Stats.haversine(p.lat, p.lon, s.lat, s.lon) > 2.0) track = WindEstimator.bearing(p.lat, p.lon, s.lat, s.lon)
                }
                out += d.add(s, track)
            }
            return out
        }
    }
}
