package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr

/** Wave 5, R4: where an armed recording ("start at take-off") is. */
enum class ArmPhase { ARMED, FLYING, LANDED_WAIT, STOP, TIMED_OUT }

/**
 * What the recorder must do after feeding [Armed] a fix or a tick. REARM: the "flight" that began was not one (a
 * cable car, a drive or a walk up): drop what was kept since its take-off and wait for the real take-off again.
 */
enum class ArmStep { NONE, BEGIN, STOP, TIMED_OUT, REARM }

/**
 * Wave 5, R4: the armed mode's state machine. Pure, so it can be run on recorded and simulated flights in tests.
 *
 * ARMED: GPS, barometer and the event detector run, nothing is kept beyond [KEEP_ARMED_MS].
 * The detector's take-off gives BEGIN: the recording proper starts, keeping [KEEP_BEFORE_TAKEOFF_MS] before it.
 * FLYING: with [autoStop], the detector's landing moves to LANDED_WAIT. A flight started by hand never gets here
 * (the recorder drops the machine).
 * LANDED_WAIT: [AFTER_LANDING_MS] more on the ground (each fix under [GROUND_SPEED] and not climbing) gives STOP,
 * but only after a real flight ([isFlight]); anything else gives REARM and the machine is ARMED again, its 4 h count
 * going on. A new take-off goes back to FLYING. Armed for [MAX_ARMED_MS] without take-off gives TIMED_OUT.
 */
class Armed(val armedAtMs: Long, val autoStop: Boolean, phase: ArmPhase = ArmPhase.ARMED, takeOffT: Long? = null) {

    var phase: ArmPhase = phase
        private set

    /** Time of the take-off that began the recording (detector time), null while armed. */
    var takeOffT: Long? = takeOffT
        private set

    private var groundSince: Long? = null

    // Wave 5 fix: what the flight since take-off looked like, to tell a flight from a ride up ([isFlight]).
    /** Fixes of the last [KEEP_ARMED_MS] while armed, to find the take-off point (the detector reports it late). */
    private val recent = ArrayDeque<Sample>()
    private var track: Track? = null
    private var landingT: Long? = null

    /** Feeds one fix with the events the detector found on it. */
    fun onFix(s: Sample, events: List<FlightEvent>, aglM: Double? = null): ArmStep {
        when (phase) {
            ArmPhase.ARMED -> {
                recent.addLast(s)
                while (recent.isNotEmpty() && s.t - recent.first().t > KEEP_ARMED_MS) recent.removeFirst()
                val t = events.firstOrNull { it is FlightEvent.TakeOff } ?: return ArmStep.NONE
                takeOffT = t.t
                phase = ArmPhase.FLYING
                if (autoStop) replay(recent.toList())
                recent.clear()
                return ArmStep.BEGIN
            }
            ArmPhase.FLYING -> {
                track?.add(s, aglM)
                val landing = events.firstOrNull { it is FlightEvent.Landing }
                if (!autoStop || landing == null) return ArmStep.NONE
                phase = ArmPhase.LANDED_WAIT
                landingT = landing.t
                groundSince = null
                return ground(s)
            }
            ArmPhase.LANDED_WAIT -> {
                track?.add(s, aglM)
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
        if (!wasFlight()) {
            // Not a flight: a cable car, a drive or a walk up. Armed again; the 4 h count from arming goes on.
            phase = ArmPhase.ARMED
            takeOffT = null; track = null; landingT = null; groundSince = null
            recent.clear()
            return ArmStep.REARM
        }
        phase = ArmPhase.STOP
        return ArmStep.STOP
    }

    /**
     * Whether what was flown since take-off counts as a flight. When nothing is known about it (a machine set up
     * without the fixes), it counts: a real flight is never thrown away for want of data.
     */
    fun wasFlight(): Boolean {
        val tr = track ?: return true
        val start = takeOffT ?: return true
        val end = landingT ?: tr.lastT
        if (isDrive(tr.fixes, tr.aglFixes, tr.maxAglM, tr.fastMs)) return false // Pack D: a drive to launch
        return isFlight(end - start, tr.maxAwayM, tr.pathM, tr.riseM, tr.maxDipM)
    }

    /**
     * Feeds the fixes since the take-off again, after [takeOffT] is set: the start of an armed flight, or a recording
     * picked back up after Android stopped it. [landedAt]: the detector's landing, when the machine is waiting on
     * the ground.
     */
    fun replay(samples: List<Sample>, landedAt: Long? = null) {
        val from = takeOffT ?: return
        val tr = Track()
        for (x in samples) if (x.t >= from) tr.add(x)
        if (tr.lastT == Long.MIN_VALUE) {
            // The take-off was before the first fix kept: start from the first one there is.
            samples.lastOrNull()?.let { tr.add(it) }
        }
        track = tr.takeIf { it.lastT != Long.MIN_VALUE }
        if (landedAt != null) landingT = landedAt
    }

    /** Height and distance since take-off. Heights from the barometer when the take-off fix had one, else GPS. */
    private class Track {
        private var useBaro: Boolean? = null
        private var startAlt = 0.0
        private var high = 0.0
        private var lat = 0.0
        private var lon = 0.0
        var lastT = Long.MIN_VALUE
        var pathM = 0.0
        var maxAwayM = 0.0
        var maxDipM = 0.0
        var riseM = 0.0
        // Pack D: for telling a drive. Fixes in all, those with a known height above ground, the most of it, time driven fast.
        var fixes = 0
        var aglFixes = 0
        var maxAglM = 0.0
        var fastMs = 0L

        fun add(s: Sample, aglM: Double? = null) {
            fixes++
            if (aglM != null) { aglFixes++; maxAglM = maxOf(maxAglM, aglM) }
            if (lastT != Long.MIN_VALUE && s.speed >= DRIVE_SPEED && s.t - lastT in 1..5_000) fastMs += s.t - lastT
            val baro = useBaro ?: (s.baroAlt != null).also { useBaro = it; startAlt = s.baroAlt ?: s.gpsAlt; high = startAlt; lat = s.lat; lon = s.lon }
            if (lastT != Long.MIN_VALUE) pathM += Stats.haversine(lat, lon, s.lat, s.lon)
            lat = s.lat; lon = s.lon; lastT = s.t
            val alt = if (baro) s.baroAlt ?: return else s.gpsAlt
            maxAwayM = maxOf(maxAwayM, kotlin.math.abs(alt - startAlt))
            high = maxOf(high, alt)
            maxDipM = maxOf(maxDipM, high - alt)
            riseM = alt - startAlt
        }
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

        // Wave 5 fix: what an armed flight must be before it stops by itself. A pilot who armed before the cable car,
        // the drive or the walk up would otherwise have the ride saved as the flight and the real one not recorded.
        /** At least this long from take-off to landing (a short lift or a car park shuffle is shorter). */
        const val MIN_FLIGHT_MS = 3 * 60_000L
        /** And at least this much height lost or gained, at any time, from the take-off point ... */
        const val MIN_HEIGHT_M = 50.0
        /** ... or at least this far flown (along the track: a ridge soaring flight that top lands still counts). */
        const val MIN_PATH_M = 1_000.0
        /**
         * A ride up: ended at least this much above the take-off point ... ([RIDE_UP_M]) without ever going down
         * more than [RIDE_DIP_M] on the way. A cable car, a drive or a walk climbs all the way; a flight that lands
         * above its launch has glided somewhere on the way, so it is still a flight.
         */
        const val RIDE_UP_M = 100.0
        const val RIDE_DIP_M = 50.0

        /**
         * Whether a "flight" from take-off to landing was a real one: [durationMs] long, [maxAwayM] the most height
         * away from the take-off point, [pathM] the distance along the track, [riseM] the height at the end above
         * the take-off point and [maxDipM] the most height lost below the highest point so far.
         */
        fun isFlight(durationMs: Long, maxAwayM: Double, pathM: Double, riseM: Double, maxDipM: Double): Boolean {
            if (durationMs < MIN_FLIGHT_MS) return false
            if (maxAwayM < MIN_HEIGHT_M && pathM < MIN_PATH_M) return false
            if (riseM >= RIDE_UP_M && maxDipM < RIDE_DIP_M) return false
            return true
        }
        // Pack D: a drive to launch. Only said when the ground height is known for nearly the whole track, the pilot
        // was never more than [DRIVE_AGL_M] above it, and went faster than [DRIVE_SPEED] for [DRIVE_FAST_MS] in all.
        // Without saved terrain nothing is said: a real flight is never thrown away on a guess.
        const val DRIVE_AGL_M = 50.0
        const val DRIVE_SPEED = 60f / 3.6f
        const val DRIVE_FAST_MS = 30_000L

        /** Whether a track with [fixes] fixes, [aglFixes] of them with a known height above ground, was a drive. */
        fun isDrive(fixes: Int, aglFixes: Int, maxAglM: Double, fastMs: Long): Boolean =
            fixes >= 60 && aglFixes >= fixes * 0.8 && maxAglM < DRIVE_AGL_M && fastMs >= DRIVE_FAST_MS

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

    /** Wave 5 fix: no fix at all this long after a recording was picked back up. */
    const val NO_FIX_AFTER_RESUME_MS = 60_000L

    /**
     * [resumedAtMs]: when the recording was picked back up after Android stopped it, if it was. A resumed service
     * may get no location at all (started from the background), so no fix for a minute after it is a problem too.
     */
    fun problem(gpsOn: Boolean, lastFixMs: Long?, hasBarometer: Boolean, lastBaroMs: Long?, nowMs: Long, resumedAtMs: Long? = null,
                /** Review fix: the Bluetooth vario's own note when it went quiet ("Vario lost, ..."), said instead of the barometer's. */
                varioLost: String? = null): String? = when {
        !gpsOn -> tr("Location is off: turn it on to keep recording")
        lastFixMs != null && nowMs - lastFixMs >= NO_FIX_MS -> tr("No GPS fix for {0}", since(nowMs - lastFixMs))
        lastFixMs == null && resumedAtMs != null && nowMs - resumedAtMs >= NO_FIX_AFTER_RESUME_MS ->
            tr("No GPS since the recording was picked back up")
        varioLost != null -> varioLost
        hasBarometer && lastBaroMs != null && nowMs - lastBaroMs >= BARO_STALE_MS -> tr("Barometer stopped: climb from GPS")
        else -> null
    }

    private fun since(ms: Long): String {
        val s = ms / 1000
        return if (s < 120) "${s / 5 * 5} s" else "${s / 60} min"
    }
}
