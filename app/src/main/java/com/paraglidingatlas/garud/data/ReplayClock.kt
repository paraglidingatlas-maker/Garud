package com.paraglidingatlas.garud.data

import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/**
 * The playback clock of the animated replay. Positions are milliseconds of flight time from the first fix
 * (0 to [durationMs]); wall time is any steady millisecond clock (the screen uses System.nanoTime).
 * Position = where it was when last started or moved, plus the wall time since then times the speed,
 * clamped to the ends. Pausing keeps the position. Plain Kotlin, so it can be tested.
 */
class ReplayClock(val durationMs: Long, speed: Int = DEFAULT_SPEED) {
    var speed: Int = speed
        private set
    var playing: Boolean = false
        private set
    private var anchorPos = 0L
    private var anchorWall = 0L

    /** Flight time shown at wall time [wallMs]. */
    fun position(wallMs: Long): Long {
        if (!playing) return anchorPos
        val p = anchorPos + ((wallMs - anchorWall).coerceAtLeast(0) * speed)
        return p.coerceIn(0, durationMs)
    }

    /** True once playback has reached the end. */
    fun atEnd(wallMs: Long): Boolean = position(wallMs) >= durationMs

    /** Starts playing. From the very end it starts again at the beginning. */
    fun play(wallMs: Long) {
        if (playing) return
        if (anchorPos >= durationMs) anchorPos = 0
        anchorWall = wallMs
        playing = true
    }

    fun pause(wallMs: Long) {
        if (!playing) return
        anchorPos = position(wallMs)
        playing = false
    }

    fun toggle(wallMs: Long) = if (playing) pause(wallMs) else play(wallMs)

    /** Jumps to [posMs] (clamped); keeps playing if it was playing. */
    fun seek(posMs: Long, wallMs: Long) {
        anchorPos = posMs.coerceIn(0, durationMs)
        anchorWall = wallMs
    }

    /** Changes speed without a jump in position. */
    fun setSpeed(newSpeed: Int, wallMs: Long) {
        anchorPos = position(wallMs)
        anchorWall = wallMs
        speed = newSpeed.coerceAtLeast(1)
    }

    companion object {
        val SPEEDS = listOf(1, 10, 30, 60)
        const val DEFAULT_SPEED = 30
        /** The screen redraws at most this often while playing. */
        const val FRAME_MS = 33L
    }
}

/** One moment of the replay, between fixes where needed. */
data class ReplayPoint(
    val lat: Double, val lon: Double, val altM: Double, val climb: Float, val hr: Int?,
    /** Direction of travel over the ground, degrees from north; null when hardly moving. */
    val headingDeg: Double?
)

/** A place in the flight the replay can step to. [tMs] is flight time from the first fix. */
data class ReplayStop(val tMs: Long, val label: String)

/** Looking up and stepping through a recorded flight by flight time. Pure, for tests. */
object ReplayTrack {

    /** Flight times (ms from the first fix) of every sample, ascending. */
    fun times(samples: List<Sample>): LongArray {
        if (samples.isEmpty()) return LongArray(0)
        val t0 = samples.first().t
        return LongArray(samples.size) { samples[it].t - t0 }
    }

    /** Index of the last sample at or before [tMs] (binary search); 0 before the start. */
    fun indexAt(times: LongArray, tMs: Long): Int {
        if (times.isEmpty()) return -1
        var lo = 0
        var hi = times.lastIndex
        if (tMs <= times[0]) return 0
        if (tMs >= times[hi]) return hi
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (times[mid] <= tMs) lo = mid else hi = mid - 1
        }
        return lo
    }

    /**
     * The glider at [tMs], interpolated linearly between the two fixes around it so the marker moves smoothly at
     * high speed. Pulse is the nearest earlier fix's (not interpolated). Heading from the positions 2 s either side.
     */
    fun at(samples: List<Sample>, times: LongArray, tMs: Long): ReplayPoint {
        val (lat, lon, alt, climb) = lerp(samples, times, tMs)
        val i = indexAt(times, tMs)
        val a = lerp(samples, times, tMs - HEADING_SPAN_MS)
        val b = lerp(samples, times, tMs + HEADING_SPAN_MS)
        val moved = Stats.haversine(a[0], a[1], b[0], b[1])
        val heading = if (moved > 2.0) WindEstimator.bearing(a[0], a[1], b[0], b[1]) else null
        return ReplayPoint(lat, lon, alt, climb.toFloat(), samples[i].hr, heading)
    }

    private fun lerp(samples: List<Sample>, times: LongArray, tMs: Long): DoubleArray {
        val i = indexAt(times, tMs)
        val s = samples[i]
        val n = samples.getOrNull(i + 1)
        if (n == null || tMs <= times[i]) return doubleArrayOf(s.lat, s.lon, s.gpsAlt, s.vario.toDouble())
        val f = ((tMs - times[i]).toDouble() / (times[i + 1] - times[i]).coerceAtLeast(1)).coerceIn(0.0, 1.0)
        return doubleArrayOf(
            s.lat + (n.lat - s.lat) * f, s.lon + (n.lon - s.lon) * f,
            s.gpsAlt + (n.gpsAlt - s.gpsAlt) * f, s.vario + (n.vario - s.vario) * f
        )
    }

    /**
     * The places to step to: take-off, each thermal, landing and the findings. A flight without events gets the
     * first and last fix as take-off and landing. Sorted, and stops within 5 s of each other kept once.
     */
    fun stops(samples: List<Sample>, events: List<FlightEvent>, findings: List<Finding>): List<ReplayStop> {
        if (samples.isEmpty()) return emptyList()
        val t0 = samples.first().t
        val end = samples.last().t - t0
        val out = ArrayList<ReplayStop>()
        var thermal = 0
        for (e in events) {
            val t = (e.t - t0).coerceIn(0, end)
            when (e) {
                is FlightEvent.TakeOff -> out += ReplayStop(t, tr("Take-off"))
                is FlightEvent.Landing -> out += ReplayStop(t, tr("Landing"))
                is FlightEvent.ThermalEntered -> out += ReplayStop(t, tr("Thermal {0}", ++thermal))
                else -> {}
            }
        }
        if (out.none { it.label == "Take-off" }) out += ReplayStop(0, tr("Take-off"))
        if (out.none { it.label == tr("Landing") }) out += ReplayStop(end, tr("Landing"))
        findings.forEach { out += ReplayStop((it.atS * 1000).coerceIn(0, end), it.title) }
        out.sortBy { it.tMs }
        val kept = ArrayList<ReplayStop>()
        for (s in out) if (kept.isEmpty() || s.tMs - kept.last().tMs >= MERGE_MS) kept += s
        return kept
    }

    /** The first stop after [posMs], or null at the last one. */
    fun next(stops: List<ReplayStop>, posMs: Long): ReplayStop? = stops.firstOrNull { it.tMs > posMs + NEAR_MS }

    /**
     * The stop before [posMs]. Just after a stop (within 3 s of flight time) it goes to the one before that,
     * so pressing twice keeps going back rather than sticking.
     */
    fun previous(stops: List<ReplayStop>, posMs: Long): ReplayStop? = stops.lastOrNull { it.tMs < posMs - NEAR_MS }

    /** "12:34" or "1:02:03" of flight time. */
    fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return if (s >= 3600) String.format(java.util.Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
        else String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60)
    }

    /** Fraction 0 to 1 of the way through. */
    fun fraction(posMs: Long, durationMs: Long): Float =
        if (durationMs <= 0) 0f else (posMs.toDouble() / durationMs).toFloat().coerceIn(0f, 1f)

    /** Flight time for a fraction of the way through, rounded to whole seconds. */
    fun atFraction(f: Float, durationMs: Long): Long =
        ((f.coerceIn(0f, 1f) * durationMs / 1000.0).roundToInt() * 1000L).coerceAtMost(durationMs)

    private const val HEADING_SPAN_MS = 2_000L
    private const val MERGE_MS = 5_000L
    private const val NEAR_MS = 3_000L
}
