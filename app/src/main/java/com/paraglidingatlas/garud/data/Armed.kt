package com.paraglidingatlas.garud.data

/** Wave 5, R4: where an armed recording ("start at take-off") is. */
enum class ArmPhase { ARMED, FLYING, LANDED_WAIT, STOP, TIMED_OUT }

/** What the recorder must do after feeding [Armed] a fix or a tick. */
enum class ArmStep { NONE, BEGIN, STOP, TIMED_OUT }

/**
 * Wave 5, R4: the armed mode's state machine. Pure, so it can be run on recorded and simulated flights in tests.
 *
 * ARMED: GPS, barometer and the event detector run, nothing is kept beyond [KEEP_ARMED_MS].
 * The detector's take-off gives BEGIN: the recording proper starts, keeping [KEEP_BEFORE_TAKEOFF_MS] before it.
 * FLYING: with [autoStop], the detector's landing moves to LANDED_WAIT. A flight started by hand never gets here
 * (the recorder drops the machine).
 * LANDED_WAIT: [AFTER_LANDING_MS] more on the ground (each fix under [GROUND_SPEED] and not climbing) gives STOP.
 * A new take-off goes back to FLYING. Armed for [MAX_ARMED_MS] without take-off gives TIMED_OUT.
 */
class Armed(val armedAtMs: Long, val autoStop: Boolean, phase: ArmPhase = ArmPhase.ARMED, takeOffT: Long? = null) {

    var phase: ArmPhase = phase
        private set

    /** Time of the take-off that began the recording (detector time), null while armed. */
    var takeOffT: Long? = takeOffT
        private set

    private var groundSince: Long? = null

    /** Feeds one fix with the events the detector found on it. */
    fun onFix(s: Sample, events: List<FlightEvent>): ArmStep {
        when (phase) {
            ArmPhase.ARMED -> {
                val t = events.firstOrNull { it is FlightEvent.TakeOff } ?: return ArmStep.NONE
                takeOffT = t.t
                phase = ArmPhase.FLYING
                return ArmStep.BEGIN
            }
            ArmPhase.FLYING -> {
                if (!autoStop || events.none { it is FlightEvent.Landing }) return ArmStep.NONE
                phase = ArmPhase.LANDED_WAIT
                groundSince = null
                return ground(s)
            }
            ArmPhase.LANDED_WAIT -> {
                if (events.any { it is FlightEvent.TakeOff }) {
                    phase = ArmPhase.FLYING
                    groundSince = null
                    return ArmStep.NONE
                }
                return ground(s)
            }
            else -> return ArmStep.NONE
        }
    }

    private fun ground(s: Sample): ArmStep {
        if (!onGround(s)) { groundSince = null; return ArmStep.NONE }
        val since = groundSince ?: s.t.also { groundSince = it }
        if (s.t - since < AFTER_LANDING_MS) return ArmStep.NONE
        phase = ArmPhase.STOP
        return ArmStep.STOP
    }

    /** Wall clock check, also with no fix at all: armed too long without take-off. */
    fun tick(nowMs: Long): ArmStep {
        if (phase != ArmPhase.ARMED || nowMs - armedAtMs < MAX_ARMED_MS) return ArmStep.NONE
        phase = ArmPhase.TIMED_OUT
        return ArmStep.TIMED_OUT
    }

    /** "Start now" on the armed card: the recording proper begins at [t]. */
    fun startNow(t: Long): ArmStep {
        if (phase != ArmPhase.ARMED) return ArmStep.NONE
        takeOffT = t
        phase = ArmPhase.FLYING
        return ArmStep.BEGIN
    }

    companion object {
        /** While armed, only this much is kept. */
        const val KEEP_ARMED_MS = 120_000L
        /** Kept from before the take-off once the recording begins. */
        const val KEEP_BEFORE_TAKEOFF_MS = 60_000L
        /** On the ground this long after the detector's landing before an armed flight stops by itself. */
        const val AFTER_LANDING_MS = 60_000L
        /** Armed this long without take-off: disarmed. */
        const val MAX_ARMED_MS = 4 * 3600_000L
        const val GROUND_SPEED = 2f
        const val NO_CLIMB = 0.5f

        /** Walking pace at most and not climbing. */
        fun onGround(s: Sample): Boolean = s.speed < GROUND_SPEED && s.vario < NO_CLIMB

        /** Removes the leading items older than [from] from a list in time order. */
        fun <T> dropBefore(list: MutableList<T>, from: Long, time: (T) -> Long) {
            var n = 0
            while (n < list.size && time(list[n]) < from) n++
            if (n > 0) list.subList(0, n).clear()
        }

        /**
         * One second of a pilot standing on launch for the simulated flight armed: at the demo's launch, still,
         * pulse about 90. [i] counts the seconds, for a little GPS noise. Returns the sample and its beat intervals.
         */
        fun demoGround(tMs: Long, i: Int): Pair<Sample, List<Int>> {
            val wobble = ((i * 7919) % 11 - 5) / 10.0
            val hr = 88 + (i % 5)
            return Sample(
                t = tMs, lat = DemoFlights.LAUNCH_LAT, lon = DemoFlights.LAUNCH_LON, gpsAlt = 2350.0 + wobble,
                baroAlt = 2350.0 - 28, speed = 0f, vario = 0f, hr = hr
            ) to listOf(60_000 / hr)
        }
    }
}

/**
 * Wave 5, R3: what is wrong with a recording right now, in one short line for the in-flight screen and the
 * notification; null when all is well. Times are on the phone's clock.
 */
object RecordingHealth {
    /** No fix for this long after having one. */
    const val NO_FIX_MS = 30_000L
    /** The barometer has not sent for this long. */
    const val BARO_STALE_MS = 10_000L

    fun problem(gpsOn: Boolean, lastFixMs: Long?, hasBarometer: Boolean, lastBaroMs: Long?, nowMs: Long): String? = when {
        !gpsOn -> "Location is off: turn it on to keep recording"
        lastFixMs != null && nowMs - lastFixMs >= NO_FIX_MS -> "No GPS fix for ${since(nowMs - lastFixMs)}"
        hasBarometer && lastBaroMs != null && nowMs - lastBaroMs >= BARO_STALE_MS -> "Barometer stopped: climb from GPS"
        else -> null
    }

    private fun since(ms: Long): String {
        val s = ms / 1000
        return if (s < 120) "${s / 5 * 5} s" else "${s / 60} min"
    }
}
