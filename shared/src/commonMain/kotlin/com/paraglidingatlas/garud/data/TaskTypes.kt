package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr

// Wave 4, I4-task: the competition-style task (turnpoints, start, goal). Wave 8, 8.8: shared.

/** A named point: a landing field, a goal, a take-off. Altitude in metres above sea level. */
data class Place(val name: String, val lat: Double, val lon: Double, val alt: Double)

enum class TpKind(val label: String) { TAKEOFF(tr("Take-off")), SSS(tr("Start")), TURN(tr("Turnpoint")), ESS(tr("End of speed")), GOAL(tr("Goal")) }
enum class StartDir(val label: String) { EXIT(tr("Exit")), ENTER(tr("Enter")) }
enum class GoalKind(val label: String) { CYLINDER(tr("Cylinder")), LINE(tr("Line")) }
/** How the speed section is timed: a race runs from the last gate before the start crossing, elapsed time from the crossing. */
enum class StartType(val label: String) { RACE(tr("Race")), ELAPSED(tr("Elapsed time")) }

/**
 * How distances and cylinders are measured. Competitions are scored on the WGS84 ellipsoid today; the FAI sphere
 * (radius 6,371 km) is the older rule. They differ by up to 0.3 %, which is 60 m on a 20 km cylinder.
 */
enum class Earth(val label: String) { WGS84(tr("WGS84")), SPHERE(tr("FAI sphere")) }

/** Smallest cylinder radius kept for points other than take-off, m: a smaller one is never reliably reached. */
const val MIN_TP_RADIUS_M = 50.0

data class Turnpoint(val place: Place, val radiusM: Double, val kind: TpKind)

/**
 * A task: turnpoints in order, the start (exit or enter, with gate times in UTC "HH:MM"), the goal type and
 * an optional deadline (UTC "HH:MM"). The last turnpoint is the goal. With no ESS point, the goal ends the
 * speed section.
 */
data class FlightTask(
    val name: String, val points: List<Turnpoint>,
    val startDir: StartDir = StartDir.EXIT, val startGatesUtc: List<String> = emptyList(), // "12:00"
    val goal: GoalKind = GoalKind.CYLINDER, val deadlineUtc: String? = null,
    val startType: StartType = StartType.RACE,
    val earth: Earth = Earth.WGS84,
    /** Height needed in goal above the goal point's own height, m ("elevated goal"); 0 for none. */
    val finishAltM: Double = 0.0
) {
    /** Index of the start, or null when the task has none (then the clock runs from the first turnpoint). */
    val sssIndex: Int? get() = points.indexOfFirst { it.kind == TpKind.SSS }.takeIf { it >= 0 }

    /** Index of the end of the speed section: the ESS point, else the goal. */
    val essIndex: Int get() = points.indexOfFirst { it.kind == TpKind.ESS }.takeIf { it >= 0 } ?: points.lastIndex

    val goalIndex: Int get() = points.lastIndex

    /** The points flown to: all but a take-off at the start. */
    val firstNavIndex: Int get() = if (points.firstOrNull()?.kind == TpKind.TAKEOFF) 1 else 0

    /** "TP 2 of 5" numbering: 1 for the first point after take-off. */
    fun number(index: Int): Int = index - firstNavIndex + 1
    val navCount: Int get() = points.size - firstNavIndex

    /** At least one point to fly to after take-off. */
    val usable: Boolean get() = navCount >= 1

    /** Kinds made consistent: take-off only first, goal last, one start, one ESS before the goal. */
    fun normalised(): FlightTask {
        if (points.isEmpty()) return this
        var sssSeen = false
        var essSeen = false
        val out = points.mapIndexed { i, p ->
            val k = when {
                i == points.lastIndex -> TpKind.GOAL
                p.kind == TpKind.TAKEOFF && i == 0 -> TpKind.TAKEOFF
                p.kind == TpKind.TAKEOFF -> TpKind.TURN
                p.kind == TpKind.GOAL -> TpKind.TURN
                p.kind == TpKind.SSS && (sssSeen || essSeen) -> TpKind.TURN
                p.kind == TpKind.ESS && essSeen -> TpKind.TURN
                else -> p.kind
            }
            if (k == TpKind.SSS) sssSeen = true
            if (k == TpKind.ESS) essSeen = true
            val r = if (k == TpKind.TAKEOFF || p.radiusM >= MIN_TP_RADIUS_M) p.radiusM else MIN_TP_RADIUS_M
            if (k == p.kind && r == p.radiusM) p else p.copy(kind = k, radiusM = r)
        }
        return copy(points = out, startGatesUtc = startGatesUtc.mapNotNull { TaskTime.clean(it) }.distinct().sorted(),
            deadlineUtc = deadlineUtc?.let { TaskTime.clean(it) })
    }
}

/** Task times are UTC "HH:MM" (seconds allowed); turned into epoch ms on the day of a given moment. */
object TaskTime {
    private val re = Regex("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?Z?$")

    /** "12:00", "12:00:00Z", "9:05" → "12:00", "09:05"; null when it is not a time. Seconds are kept only when not zero. */
    fun clean(s: String): String? {
        val m = re.find(s.trim().uppercase()) ?: return null
        val h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toInt(); val se = m.groupValues[3].toIntOrNull() ?: 0
        if (h > 23 || mi > 59 || se > 59) return null
        return if (se == 0) zeroPad(h, 2) + ":" + zeroPad(mi, 2)
        else zeroPad(h, 2) + ":" + zeroPad(mi, 2) + ":" + zeroPad(se, 2)
    }

    /** The UTC time [hhmm] on the UTC day of [dayOfMs], in epoch ms; null when unreadable. */
    fun onDay(hhmm: String, dayOfMs: Long): Long? {
        val m = re.find(hhmm.trim().uppercase()) ?: return null
        return UtcTime.dayStart(dayOfMs) +
            (m.groupValues[1].toInt() * 3600L + m.groupValues[2].toInt() * 60L + (m.groupValues[3].toIntOrNull() ?: 0)) * 1000L
    }
    private const val DAY_MS = 86_400_000L

    /**
     * The occurrence of UTC [hhmm] nearest [anchorMs] (within 12 hours either side), so a task flown across
     * UTC midnight (the Americas in the evening, New Zealand in the morning) keeps its times on the right day.
     */
    fun nearest(hhmm: String, anchorMs: Long): Long? {
        var t = onDay(hhmm, anchorMs) ?: return null
        while (t - anchorMs > DAY_MS / 2) t -= DAY_MS
        while (anchorMs - t > DAY_MS / 2) t += DAY_MS
        return t
    }

    /**
     * The task's start gates and deadline as epoch ms for a flight that began at [anchorMs]: each the nearest
     * occurrence, and the deadline moved a day on when that puts it before the first gate.
     */
    fun resolve(task: FlightTask, anchorMs: Long): Pair<List<Long>, Long?> {
        val gates = task.startGatesUtc.mapNotNull { nearest(it, anchorMs) }.sorted()
        var dl = task.deadlineUtc?.let { nearest(it, anchorMs) }
        val first = gates.firstOrNull()
        if (dl != null && first != null && dl < first) dl += DAY_MS
        return gates to dl
    }
}
