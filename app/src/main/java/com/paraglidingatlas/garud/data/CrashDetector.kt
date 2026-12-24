package com.paraglidingatlas.garud.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/** Wave 3, S3: a likely crash. [atMs] is the impact; the position is the last fix, where the phone now lies. */
data class CrashSignal(val atMs: Long, val peakG: Double, val lat: Double?, val lon: Double?, val alt: Double?)

/**
 * Wave 3, S3 (beta): finds a hard impact followed by stillness, from the raw accelerometer and the GPS fixes.
 * Pure, so every case can be run in tests. Fed by [com.paraglidingatlas.garud.record.CrashWatch] during a
 * recording; all times are on one clock (the phone's), in epoch milliseconds.
 *
 * Rules (defaults in the companion):
 * - **Armed** only once the flight has taken off (the recorder's phase left ON_GROUND), never before.
 * - **Impact:** one reading above [thresholdG] (settings: 3 to 6 g, default 4), counted only while the pilot
 *   was flying a moment ago: a fix in the last [AIRBORNE_MS] with ground speed over [AIRBORNE_SPEED] or sink
 *   over [AIRBORNE_SINK]. So dropping the harness long after landing, a knock on the ground before take-off,
 *   or a jolt while hanging still in ridge lift, never counts. A second impact while waiting starts the wait
 *   again (tumbling).
 * - **Then still:** a [STILL_MS] window that ends within [WITHIN_MS] of the impact (and starts at least
 *   [SETTLE_MS] after it) in which:
 *   - at least [STILL_SHARE] of the accelerometer readings are within [STILL_G] of 1 g (at least [MIN_READINGS]);
 *   - the fixes are quiet, allowing for GPS noise: at most [MAX_RESTLESS_SHARE] of them at [STILL_SPEED] or more
 *     or with the climb beyond [STILL_VARIO], or else every position within [STILL_SPREAD_M] of the window's
 *     middle (a phone lying in one place, whatever the speed noise says);
 *   - the height stays put: the altitudes span under [STILL_ALT_RANGE_M] (the highest and lowest tenth left
 *     out, for GPS spikes) and the mean climb is within [STILL_VARIO]. Hanging still in ridge lift keeps the
 *     speed near nought, but the height moves.
 *   Walking keeps the speed low but shakes the phone; flying on keeps the speed up. A window with no fix at all
 *   (GPS lost under the wing) is judged by the accelerometer alone.
 * - **Flying again** ([AGAIN_FIXES] fixes in a row over [AIRBORNE_SPEED], or climbing over [AGAIN_CLIMB])
 *   drops the waiting impact, and after a signal re-arms the detector.
 * - One [CrashSignal] per crash; [rearm] (after "I'm OK") or flying again lets it fire again.
 */
class CrashDetector(var thresholdG: Double = DEFAULT_G) {

    enum class State { DISARMED, ARMED, WAITING, FIRED }

    var state: State = State.DISARMED
        private set

    private var tookOff = false
    private var lastAirborneMs = Long.MIN_VALUE
    private var againRun = 0

    private var lastLat: Double? = null
    private var lastLon: Double? = null
    private var lastAlt: Double? = null

    // The impact being checked.
    private var impactMs = 0L
    private var peakG = 0.0
    /** Readings and fixes since the impact: time and whether it was still. Trimmed to the window. */
    private val readings = ArrayDeque<Long>()
    private val readingOk = ArrayDeque<Boolean>()
    private var okCount = 0
    private class FixRec(val t: Long, val restless: Boolean, val lat: Double?, val lon: Double?, val alt: Double?, val vario: Double)
    private val fixes = ArrayDeque<FixRec>()
    private var restlessFixes = 0

    fun reset() {
        state = State.DISARMED
        tookOff = false
        lastAirborneMs = Long.MIN_VALUE
        againRun = 0
        lastLat = null; lastLon = null; lastAlt = null
        clearWait()
    }

    /** Arms at once, as if the flight had taken off (the simulated crash uses it). */
    fun arm() {
        tookOff = true
        if (state == State.DISARMED) state = State.ARMED
    }

    /** After "I'm OK": watch for the next crash. */
    fun rearm() {
        clearWait()
        state = if (tookOff) State.ARMED else State.DISARMED
    }

    /** One raw accelerometer reading, m/s² with gravity, as Android gives it. */
    fun onAccel(tMs: Long, x: Float, y: Float, z: Float): CrashSignal? {
        val g = sqrt((x * x + y * y + z * z).toDouble()) / AccelPeaks.G
        if (g.isNaN()) return null
        return onAccelG(tMs, g)
    }

    /** The same, with the size of the acceleration already in g. */
    fun onAccelG(tMs: Long, g: Double): CrashSignal? {
        when (state) {
            State.DISARMED, State.FIRED -> return null
            State.ARMED -> {
                if (g > thresholdG && lastAirborneMs != Long.MIN_VALUE && tMs - lastAirborneMs <= AIRBORNE_MS) startWait(tMs, g)
                return null
            }
            State.WAITING -> {
                if (g > thresholdG) {
                    // Still tumbling: wait from this impact instead, keeping the hardest one.
                    val peak = maxOf(peakG, g)
                    startWait(tMs, g)
                    peakG = peak
                    return null
                }
                readings.addLast(tMs)
                val ok = abs(g - 1.0) <= STILL_G
                readingOk.addLast(ok)
                if (ok) okCount++
                return check(tMs)
            }
        }
    }

    /**
     * One GPS fix: ground speed m/s, climb m/s, the recorder's phase, and the position. Returns a signal when this
     * fix completes the still window.
     */
    fun onFix(
        tMs: Long, speedMs: Double, vario: Double, phase: FlightPhase,
        lat: Double? = null, lon: Double? = null, alt: Double? = null
    ): CrashSignal? {
        if (lat != null && lon != null) { lastLat = lat; lastLon = lon }
        if (alt != null) lastAlt = alt
        if (phase != FlightPhase.ON_GROUND && !tookOff) {
            tookOff = true
            if (state == State.DISARMED) state = State.ARMED
        }
        val airborne = speedMs > AIRBORNE_SPEED || vario < -AIRBORNE_SINK
        if (airborne) lastAirborneMs = tMs
        againRun = if (speedMs > AIRBORNE_SPEED || vario > AGAIN_CLIMB) againRun + 1 else 0
        when (state) {
            State.DISARMED, State.ARMED -> return null
            State.FIRED -> {
                if (againRun >= AGAIN_FIXES) { clearWait(); state = State.ARMED }
                return null
            }
            State.WAITING -> {
                if (againRun >= AGAIN_FIXES) { clearWait(); state = State.ARMED; return null }
                val restless = speedMs >= STILL_SPEED || abs(vario) > STILL_VARIO
                fixes.addLast(FixRec(tMs, restless, lat, lon, alt, vario))
                if (restless) restlessFixes++
                return check(tMs)
            }
        }
    }

    private fun startWait(tMs: Long, g: Double) {
        clearWait()
        state = State.WAITING
        impactMs = tMs
        peakG = g
    }

    private fun clearWait() {
        readings.clear(); readingOk.clear(); okCount = 0
        fixes.clear(); restlessFixes = 0
        peakG = 0.0
    }

    /** Looks at the window ending now; gives up once the window can no longer end in time. */
    private fun check(nowMs: Long): CrashSignal? {
        if (nowMs - impactMs > WITHIN_MS) { clearWait(); state = State.ARMED; return null }
        val from = maxOf(impactMs + SETTLE_MS, nowMs - STILL_MS)
        while (readings.isNotEmpty() && readings.first() < from) {
            readings.removeFirst()
            if (readingOk.removeFirst()) okCount--
        }
        while (fixes.isNotEmpty() && fixes.first().t < from) {
            if (fixes.removeFirst().restless) restlessFixes--
        }
        if (nowMs - from < STILL_MS) return null
        val n = readings.size
        if (n < MIN_READINGS || readings.first() - from > COVER_MS) return null
        if (okCount < STILL_SHARE * n) return null
        if (fixes.isNotEmpty() && !fixesStill()) return null
        val s = CrashSignal(impactMs, peakG, lastLat, lastLon, lastAlt)
        clearWait()
        state = State.FIRED
        return s
    }

    /** The fixes in the window: quiet enough (or in one place), and at one height. */
    private fun fixesStill(): Boolean {
        val quiet = restlessFixes <= MAX_RESTLESS_SHARE * fixes.size
        if (!quiet && !inOnePlace()) return false
        if (abs(fixes.sumOf { it.vario } / fixes.size) > STILL_VARIO) return false
        val alts = fixes.mapNotNull { it.alt }.sorted()
        if (alts.size >= MIN_ALTS) {
            val cut = alts.size / 10
            if (alts[alts.size - 1 - cut] - alts[cut] >= STILL_ALT_RANGE_M) return false
        }
        return true
    }

    /** Every fix with a position within [STILL_SPREAD_M] of their middle; false with too few positions to tell. */
    private fun inOnePlace(): Boolean {
        val pts = fixes.filter { it.lat != null && it.lon != null }
        if (pts.size < MIN_ALTS) return false
        val la = pts.sumOf { it.lat!! } / pts.size
        val lo = pts.sumOf { it.lon!! } / pts.size
        val k = cos(Math.toRadians(la))
        return pts.all {
            val dn = (it.lat!! - la) * M_PER_DEG
            val de = (it.lon!! - lo) * M_PER_DEG * k
            dn * dn + de * de < STILL_SPREAD_M * STILL_SPREAD_M
        }
    }

    /** One input, for replaying a sequence (tests and the simulated crash). */
    sealed interface Input {
        val t: Long
        data class Accel(override val t: Long, val g: Double) : Input
        data class Fix(override val t: Long, val speed: Double, val vario: Double, val phase: FlightPhase,
                       val lat: Double?, val lon: Double?, val alt: Double?) : Input
    }

    /** Feeds [inputs] in order; the first signal, if any. */
    fun feed(inputs: List<Input>): CrashSignal? {
        var out: CrashSignal? = null
        for (i in inputs) {
            val s = when (i) {
                is Input.Accel -> onAccelG(i.t, i.g)
                is Input.Fix -> onFix(i.t, i.speed, i.vario, i.phase, i.lat, i.lon, i.alt)
            }
            if (out == null && s != null) out = s
        }
        return out
    }

    companion object {
        const val DEFAULT_G = 4.0
        /** The impact counts only if the pilot was moving like a glider this shortly before it. */
        const val AIRBORNE_MS = 5_000L
        const val AIRBORNE_SPEED = 4.0
        const val AIRBORNE_SINK = 1.0
        const val AGAIN_CLIMB = 1.0
        const val AGAIN_FIXES = 3
        const val SETTLE_MS = 1_000L
        const val STILL_MS = 45_000L
        /** How long after the impact a still window is still looked for (a pilot dragged, or rolling, first). */
        const val WITHIN_MS = 180_000L
        const val STILL_SPEED = 1.5
        const val STILL_VARIO = 0.5
        const val STILL_G = 0.15
        const val STILL_SHARE = 0.9
        /** GPS noise: up to this share of the window's fixes may look restless. */
        const val MAX_RESTLESS_SHARE = 0.2
        const val STILL_SPREAD_M = 30.0
        const val STILL_ALT_RANGE_M = 5.0
        /** Fewer altitudes or positions than this in a window are not judged (too little to tell). */
        const val MIN_ALTS = 5
        private const val M_PER_DEG = 111_195.0
        /** About one reading a second at the least; the service gives 5 to 50 a second. */
        const val MIN_READINGS = 45
        /** The first reading of the window must come within this of its start (no long gap). */
        const val COVER_MS = 5_000L

        /**
         * "Simulate a crash": a glider at 9 m/s, a 6.5 g impact, then 47 s of a phone lying still, from [startMs].
         * Fixes once a second, readings ten a second, with a little sensor noise.
         */
        fun simulatedCrash(startMs: Long, lat: Double?, lon: Double?, alt: Double?): List<Input> {
            val out = ArrayList<Input>()
            out += Input.Fix(startMs, 9.0, -1.2, FlightPhase.GLIDING, lat, lon, alt)
            out += Input.Accel(startMs + 400, 6.5)
            out += Input.Accel(startMs + 500, 2.4)
            var k = 0
            for (ms in 600L..48_000L step 100L) {
                val t = startMs + ms
                out += Input.Accel(t, 1.0 + 0.02 * ((k++ % 5) - 2))
                if (ms % 1000L == 0L) out += Input.Fix(t, 0.2, 0.05, FlightPhase.GLIDING, lat, lon, alt)
            }
            return out
        }
    }
}
