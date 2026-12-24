package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

// Wave 4, I4-task: the competition-style task (turnpoints, start, goal) and where it is kept.

enum class TpKind(val label: String) { TAKEOFF("Take-off"), SSS("Start"), TURN("Turnpoint"), ESS("End of speed"), GOAL("Goal") }
enum class StartDir(val label: String) { EXIT("Exit"), ENTER("Enter") }
enum class GoalKind(val label: String) { CYLINDER("Cylinder"), LINE("Line") }
/** How the speed section is timed: a race runs from the last gate before the start crossing, elapsed time from the crossing. */
enum class StartType(val label: String) { RACE("Race"), ELAPSED("Elapsed time") }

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
    val startType: StartType = StartType.RACE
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
        return if (se == 0) String.format(java.util.Locale.US, "%02d:%02d", h, mi)
        else String.format(java.util.Locale.US, "%02d:%02d:%02d", h, mi, se)
    }

    /** The UTC time [hhmm] on the UTC day of [dayOfMs], in epoch ms; null when unreadable. */
    fun onDay(hhmm: String, dayOfMs: Long): Long? {
        val m = re.find(hhmm.trim().uppercase()) ?: return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = dayOfMs
        cal.set(Calendar.HOUR_OF_DAY, m.groupValues[1].toInt())
        cal.set(Calendar.MINUTE, m.groupValues[2].toInt())
        cal.set(Calendar.SECOND, m.groupValues[3].toIntOrNull() ?: 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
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

/** A task as JSON: kept in preferences and written as task.json with a flight. */
object TaskJson {
    fun toJson(t: FlightTask): JSONObject = JSONObject().apply {
        put("name", t.name)
        put("startDir", t.startDir.name)
        put("gates", JSONArray().apply { t.startGatesUtc.forEach { put(it) } })
        put("goal", t.goal.name)
        t.deadlineUtc?.let { put("deadline", it) }
        put("startType", t.startType.name)
        put("points", JSONArray().apply {
            t.points.forEach { p ->
                put(JSONObject().put("name", p.place.name).put("lat", p.place.lat).put("lon", p.place.lon)
                    .put("radius", p.radiusM).put("kind", p.kind.name)
                    .apply { if (p.place.alt.isFinite()) put("alt", p.place.alt) }) // no "alt": height unknown
            }
        })
    }

    fun fromJson(o: JSONObject): FlightTask {
        val a = o.getJSONArray("points")
        val pts = (0 until a.length()).map { i ->
            val p = a.getJSONObject(i)
            Turnpoint(
                Place(p.getString("name"), p.getDouble("lat"), p.getDouble("lon"), p.optDouble("alt", Double.NaN)),
                p.optDouble("radius", 400.0).let { if (it.isFinite()) it.coerceAtLeast(0.0) else 400.0 },
                TpKind.entries.firstOrNull { it.name == p.optString("kind") } ?: TpKind.TURN
            )
        }
        val g = o.optJSONArray("gates")
        return FlightTask(
            name = o.optString("name", "Task"),
            points = pts,
            startDir = StartDir.entries.firstOrNull { it.name == o.optString("startDir") } ?: StartDir.EXIT,
            startGatesUtc = g?.let { (0 until it.length()).map { i -> it.getString(i) } } ?: emptyList(),
            goal = GoalKind.entries.firstOrNull { it.name == o.optString("goal") } ?: GoalKind.CYLINDER,
            deadlineUtc = o.optString("deadline").takeIf { it.isNotEmpty() },
            startType = StartType.entries.firstOrNull { it.name == o.optString("startType") } ?: StartType.RACE
        ).normalised()
    }

    fun encode(t: FlightTask): String = toJson(t).toString()
    fun decode(s: String?): FlightTask? = s?.let { runCatching { fromJson(JSONObject(it)) }.getOrNull() }

    fun encodeList(l: List<FlightTask>): String = JSONArray().apply { l.forEach { put(toJson(it)) } }.toString()
    fun decodeList(s: String?): List<FlightTask> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).mapNotNull { runCatching { fromJson(a.getJSONObject(it)) }.getOrNull() }
    }.getOrDefault(emptyList())
}

/** The active task (one at a time) and the saved ones, kept on the phone like [Places]. */
object TaskStore {
    private const val KEY_ACTIVE = "task.active"
    private const val KEY_SAVED = "task.saved"

    private val _active = MutableStateFlow<FlightTask?>(null)
    val active: StateFlow<FlightTask?> = _active
    private val _saved = MutableStateFlow<List<FlightTask>>(emptyList())
    val saved: StateFlow<List<FlightTask>> = _saved
    private var loaded = false

    /** The task flown in the recording now under way; written with the flight when it is saved. */
    @Volatile private var forFlight: FlightTask? = null

    private fun prefs(c: Context) = c.getSharedPreferences("garud", Context.MODE_PRIVATE)

    @Synchronized
    fun ensureLoaded(context: Context) {
        if (loaded) return
        val p = prefs(context)
        _active.value = TaskJson.decode(p.getString(KEY_ACTIVE, null))
        _saved.value = TaskJson.decodeList(p.getString(KEY_SAVED, null))
        loaded = true
    }

    /** Saves [task] under its name (replacing one of the same name) and optionally makes it the active task. */
    @Synchronized
    fun save(context: Context, task: FlightTask, makeActive: Boolean) {
        ensureLoaded(context)
        val t = task.normalised()
        _saved.value = _saved.value.filterNot { it.name.equals(t.name, ignoreCase = true) } + t
        if (makeActive) _active.value = t
        else if (_active.value?.name.equals(t.name, ignoreCase = true)) _active.value = t
        write(context)
    }

    @Synchronized
    fun setActive(context: Context, task: FlightTask?) {
        ensureLoaded(context)
        _active.value = task?.normalised()
        write(context)
    }

    @Synchronized
    fun delete(context: Context, task: FlightTask) {
        ensureLoaded(context)
        _saved.value = _saved.value.filterNot { it.name.equals(task.name, ignoreCase = true) }
        if (_active.value?.name.equals(task.name, ignoreCase = true)) _active.value = null
        write(context)
    }

    private fun write(context: Context) {
        prefs(context).edit()
            .putString(KEY_SAVED, TaskJson.encodeList(_saved.value))
            .apply { _active.value?.let { putString(KEY_ACTIVE, TaskJson.encode(it)) } ?: remove(KEY_ACTIVE) }
            .apply()
    }

    /** Called when a recording starts: the task flown, or null. */
    fun beginFlight(task: FlightTask?) { forFlight = task }

    /** Called once by the logbook when the flight is saved: the task to keep with it, then forgotten. */
    fun takeForFlight(): FlightTask? { val t = forFlight; forFlight = null; return t }
}
