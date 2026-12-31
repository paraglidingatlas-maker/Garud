package com.paraglidingatlas.garud.record

import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.DistUnit
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightPhase
import com.paraglidingatlas.garud.data.Glide
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.Wind
import com.paraglidingatlas.garud.ui.Units
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** A line for [Speech.say]; [ttlMs] null means the queue's default for the priority. */
data class Say(val text: String, val priority: SpeechPriority, val key: String, val ttlMs: Long? = null)

/** One GPS fix as the in-flight voice sees it, [t] in epoch milliseconds. */
data class VoiceFix(
    val t: Long,
    val lat: Double,
    val lon: Double,
    val altM: Double,
    val vario: Float,
    val speedMs: Float,
    val trackDeg: Float?,
    val wind: Wind?,
    val phase: FlightPhase
)

/**
 * What Garud says in the air, apart from take-off and landing. Pure: fixes, events and the time come in,
 * lines come out, so it can be run on a simulated flight with a fake clock.
 *
 * - ROUTINE, every [Prefs.voiceEveryMin] minutes of airtime, one line from the items switched on:
 *   altitude ("2400"), climb ("Climbing 1.8"), goal ("Goal 12 kilometres, arrive 200 above"), wind
 *   ("Wind 15 from west"). Heights rounded to 50 m or 100 ft, climb to 0.1, in the pilot's units.
 * - EVENT "Gained 400" when a thermal is left with at least [MIN_GAIN_M] of height.
 * - EVENT "In reach of goal", once a flight, when the goal comes into reach: arriving above it for 15 s
 *   in a row, after it has been out of reach at some point since take-off.
 *
 * Nothing is produced with voice off; quiet-in-climb is left to [SpeechQueue].
 */
class Announcer(
    /** Wave 4, I4-score: the live cross-country score, for the optional "Score" part of the routine line. */
    private val xcScore: () -> com.paraglidingatlas.garud.data.XcResult? = { null }
) {
    private val speeds = ArrayDeque<Float>()
    private val tracks = ArrayDeque<Float?>()
    private val varios = ArrayDeque<Float>()
    /** Review fix: each trend entry's fix time, so the windows are 30 s, not 30 fixes (60 s in low-power mode). */
    private val times = ArrayDeque<Long>()
    private var flyingSince: Long? = null
    /** Routine lines are due on a grid from take-off: since + k * every. [routineIdx] is the last k said. */
    private var routineIdx = 0L
    private var routineEvery = 0L
    private var lastThermalClimb: Double? = null
    private var goalSeenOut = false
    private var goalInSince: Long? = null
    private var goalSaid = false
    private var goalKey: Place? = null

    fun reset() {
        speeds.clear(); tracks.clear(); varios.clear(); times.clear()
        flyingSince = null; routineIdx = 0L; routineEvery = 0L; lastThermalClimb = null
        resetGoal(null)
    }

    private fun resetGoal(goal: Place?) {
        goalKey = goal; goalSeenOut = false; goalInSince = null; goalSaid = false
    }

    fun onEvent(e: FlightEvent, p: Prefs): List<Say> {
        when (e) {
            is FlightEvent.TakeOff -> { flyingSince = e.t; routineIdx = 0L; routineEvery = everyMs(p) }
            is FlightEvent.Landing -> flyingSince = null
            is FlightEvent.ThermalLeft -> {
                lastThermalClimb = e.avgClimb
                val u = Units(p)
                val gain = roundHeight(u, e.gainM)
                if (p.voice && e.gainM >= MIN_GAIN_M) return listOf(Say(tr("Gained {0}", gain), SpeechPriority.EVENT, KEY_THERMAL))
            }
            else -> {}
        }
        return emptyList()
    }

    private fun everyMs(p: Prefs) = p.voiceEveryMin.coerceAtLeast(1) * 60_000L

    /** Airtime of the next routine line, ms after take-off. A changed interval starts its grid at the next multiple. */
    private fun nextRoutineAir(air: Long, p: Prefs): Long {
        val every = everyMs(p)
        if (every != routineEvery) { routineIdx = air / every; routineEvery = every }
        return (routineIdx + 1) * every
    }

    /**
     * Feeds one fix; [goal] is the goal set for this flight, if any. A routine line due within [earlyMs]
     * is said now (used to join it with a reminder that is due at the same time).
     */
    fun onFix(f: VoiceFix, goal: Place?, p: Prefs, earlyMs: Long = 0): List<Say> {
        fun <T> ArrayDeque<T>.push(v: T) { addLast(v); while (size > TREND) removeFirst() }
        speeds.push(f.speedMs); tracks.push(f.trackDeg); varios.push(f.vario); times.push(f.t)
        // Older than the window (fixes every 2 s in low-power mode): out of all four together.
        while (times.size > 1 && f.t - times.first() >= TREND_MS) { times.removeFirst(); speeds.removeFirst(); tracks.removeFirst(); varios.removeFirst() }
        val since = flyingSince ?: return emptyList()
        if (goal != goalKey) resetGoal(goal)
        val out = ArrayList<Say>(2)
        val leg = goal?.let { goalLeg(f, it, p) }

        // Goal in reach, once.
        if (leg != null) {
            val arrival = leg.arrivalM
            if (arrival == null || arrival < 0) { goalSeenOut = true; goalInSince = null }
            else if (goalSeenOut && !goalSaid) {
                val from = goalInSince ?: f.t.also { goalInSince = it }
                if (f.t - from >= REACH_HOLD_MS) {
                    goalSaid = true
                    if (p.voice && p.sayGoal) out += Say(tr("In reach of goal"), SpeechPriority.EVENT, KEY_REACH)
                }
            }
        }

        // The routine line, on its grid from take-off, so a late fix does not push the next one later.
        val air = (f.t - since).coerceAtLeast(0)
        if (air + earlyMs >= nextRoutineAir(air, p)) {
            routineIdx = maxOf(routineIdx + 1, air / routineEvery)
            if (p.voice) routineLine(f, goal, leg, p)?.let { out += Say(it, SpeechPriority.ROUTINE, KEY_ROUTINE) }
        }
        return out
    }

    /** The leg to the goal from the trends so far, as the Glide page works it out. */
    private fun goalLeg(f: VoiceFix, goal: Place, p: Prefs): Glide.Leg {
        val air = Glide.airspeed(speeds.toList(), tracks.toList(), f.wind)
        val (sink, _) = Glide.planningSink(varios.toList(), p.polar().trimSink)
        return Glide.leg(f.lat, f.lon, f.altM, goal.lat, goal.lon, goal.alt, air, sink, f.wind)
    }

    private fun routineLine(f: VoiceFix, goal: Place?, leg: Glide.Leg?, p: Prefs): String? {
        val u = Units(p)
        val parts = ArrayList<String>(4)
        if (p.sayAltitude) parts += "${roundHeight(u, f.altM)}"
        if (p.sayClimb) climbPart(u, f.phase)?.let { parts += it }
        if (p.sayGoal && goal != null && leg != null) parts += goalWords(u, leg)
        if (p.sayWind && f.wind != null) parts += windWords(u, f.wind)
        if (p.sayScore) xcScore()?.let { parts += scoreWords(u, it) } // Wave 4, I4-score
        return parts.takeIf { it.isNotEmpty() }?.joinToString(". ")
    }

    /** In a thermal: the 30 s average. Otherwise the last thermal's average, or the 30 s average before the first. */
    private fun climbPart(u: Units, phase: FlightPhase): String? {
        val thermal = lastThermalClimb
        if (phase != FlightPhase.CLIMBING && thermal != null) return tr("Last thermal {0}", climbWords(u, thermal))
        val avg30 = varios.takeIf { it.size >= 5 }?.average() ?: return null
        val v = climbWords(u, avg30)
        return if (v == "0.0") tr("Level") else if (avg30 > 0) tr("Climbing {0}", v) else tr("Sinking {0}", v)
    }

    companion object {
        const val KEY_ROUTINE = "routine"
        const val KEY_THERMAL = "thermal"
        const val KEY_REACH = "goalReach"
        private const val TREND = 30
        private const val TREND_MS = 30_000L
        const val REACH_HOLD_MS = 15_000L
        /** Smaller gains are not worth a line. */
        const val MIN_GAIN_M = 100.0
        const val MIN_SHORT = 10

        /** A height in the pilot's units, rounded for speaking: to 50 m or 100 ft. */
        fun roundHeight(u: Units, m: Double): Int {
            val step = if (u.altUnit == AltUnit.FT) 100 else 50
            return (u.altOf(m) / step).roundToInt() * step
        }

        /** A climb without its sign, to 0.1, in the pilot's climb unit: "1.8". */
        fun climbWords(u: Units, ms: Double): String = String.format(Locale.US, "%.1f", abs(u.climbOf(ms)))

        /** "12 kilometres", "4.5 miles", "1 mile": whole numbers from 10 up, one decimal below. */
        fun distWords(u: Units, m: Double): String {
            val d = u.distOf(m)
            val n = if (d >= 9.95) "${d.roundToInt()}" else String.format(Locale.US, "%.1f", d).removeSuffix(".0")
            val one = n == "1"
            val word = if (u.distUnit == DistUnit.MI) (if (one) tr("mile") else tr("miles")) else (if (one) tr("kilometre") else tr("kilometres"))
            return "$n $word"
        }

        /** Any arrival below the goal is "N short", at least [MIN_SHORT] (m or ft), never "arrive at goal height". */
        fun goalWords(u: Units, leg: Glide.Leg): String {
            val arrival = leg.arrivalM ?: return tr("Goal {0}, out of reach", distWords(u, leg.distM))
            val h = roundHeight(u, arrival)
            val tail = when {
                arrival < 0 -> tr("{0} short", maxOf(-h, MIN_SHORT))
                h > 0 -> tr("arrive {0} above", h)
                else -> tr("arrive at goal height")
            }
            return tr("Goal {0}, {1}", distWords(u, leg.distM), tail)
        }

        /** Wave 4, I4-score: "Score 23 kilometres", with the triangle type when it is one. */
        fun scoreWords(u: Units, r: com.paraglidingatlas.garud.data.XcResult): String = tr("Score {0}", distWords(u, r.km * 1000)) + when (r.type) {
            com.paraglidingatlas.garud.data.XcType.FREE -> ""
            com.paraglidingatlas.garud.data.XcType.FLAT -> tr(" flat triangle")
            com.paraglidingatlas.garud.data.XcType.FAI -> tr(" FAI triangle")
        }

        fun windWords(u: Units, w: Wind): String {
            val s = u.speedOf(w.speed).roundToInt()
            return if (s < 1) tr("Wind calm") else tr("Wind {0} from {1}", s, compassWord(w.fromDeg))
        }

        /** Eight-point compass direction as a spoken word. */
        fun compassWord(deg: Double): String {
            val names = listOf(tr("north"), tr("north-east"), tr("east"), tr("south-east"), tr("south"), tr("south-west"), tr("west"), tr("north-west"))
            return names[(((deg % 360 + 360) % 360 + 22.5) / 45).toInt() % 8]
        }
    }
}
