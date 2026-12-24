package com.paraglidingatlas.garud.data

import kotlin.math.abs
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
 *   was flying a moment ago: a fix in the last [AIRBORNE_MS] with ground speed over [AIRBORNE_SPEED] or climb
 *   or sink beyond [AIRBORNE_VARIO]. So dropping the harness long after landing, or a knock on the ground
 *   before take-off, never counts. A second impact while waiting starts the wait again (tumbling).
 * - **Then still:** a [STILL_MS] window that ends within [WITHIN_MS] of the impact (and starts at least
 *   [SETTLE_MS] after it) in which every fix is under [STILL_SPEED] with the climb within [STILL_VARIO], and at
 *   least [STILL_SHARE] of the accelerometer readings are within [STILL_G] of 1 g (at least [MIN_READINGS]).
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
    private val fixes = ArrayDeque<Long>()
    private val fixStill = ArrayDeque<Boolean>()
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
                if (g > thresholdG && tMs - lastAirborneMs <= AIRBORNE_MS) startWait(tMs, g)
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
        val airborne = speedMs > AIRBORNE_SPEED || abs(vario) > AIRBORNE_VARIO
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
                val still = speedMs < STILL_SPEED && abs(vario) <= STILL_VARIO
                fixes.addLast(tMs)
                fixStill.addLast(still)
                if (!still) restlessFixes++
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
        fixes.clear(); fixStill.clear(); restlessFixes = 0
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
        while (fixes.isNotEmpty() && fixes.first() < from) {
            fixes.removeFirst()
            if (!fixStill.removeFirst()) restlessFixes--
        }
        if (nowMs - from < STILL_MS) return null
        if (restlessFixes > 0) return null
        val n = readings.size
        if (n < MIN_READINGS || readings.first() - from > COVER_MS) return null
        if (okCount < STILL_SHARE * n) return null
        val s = CrashSignal(impactMs, peakG, lastLat, lastLon, lastAlt)
        clearWait()
        state = State.FIRED
        return s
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
        const val AIRBORNE_MS = 10_000L
        const val AIRBORNE_SPEED = 4.0
        const val AIRBORNE_VARIO = 2.0
        const val AGAIN_CLIMB = 1.0
        const val AGAIN_FIXES = 3
        const val SETTLE_MS = 1_000L
        const val STILL_MS = 45_000L
        const val WITHIN_MS = 60_000L
        const val STILL_SPEED = 1.5
        const val STILL_VARIO = 0.5
        const val STILL_G = 0.15
        const val STILL_SHARE = 0.9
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
