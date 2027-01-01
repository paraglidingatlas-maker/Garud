package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import com.paraglidingatlas.garud.l10n.tr

// Wave 4, I4-task: the competition-style task (turnpoints, start, goal) and where it is kept.


/** A task as JSON: kept in preferences and written as task.json with a flight. */
object TaskJson {
    fun toJson(t: FlightTask): JSONObject = JSONObject().apply {
        put("name", t.name)
        put("startDir", t.startDir.name)
        put("gates", JSONArray().apply { t.startGatesUtc.forEach { put(it) } })
        put("goal", t.goal.name)
        t.deadlineUtc?.let { put("deadline", it) }
        put("startType", t.startType.name)
        put("earth", t.earth.name)
        if (t.finishAltM > 0) put("finishAlt", t.finishAltM)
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
            name = o.optString("name", tr("Task")),
            points = pts,
            startDir = StartDir.entries.firstOrNull { it.name == o.optString("startDir") } ?: StartDir.EXIT,
            startGatesUtc = g?.let { (0 until it.length()).map { i -> it.getString(i) } } ?: emptyList(),
            goal = GoalKind.entries.firstOrNull { it.name == o.optString("goal") } ?: GoalKind.CYLINDER,
            deadlineUtc = o.optString("deadline").takeIf { it.isNotEmpty() },
            startType = StartType.entries.firstOrNull { it.name == o.optString("startType") } ?: StartType.RACE,
            // A task saved before the choice existed was measured on the sphere: it becomes WGS84, as competitions score.
            earth = Earth.entries.firstOrNull { it.name == o.optString("earth") } ?: Earth.WGS84,
            finishAltM = o.optDouble("finishAlt", 0.0).let { if (it.isFinite() && it > 0) it else 0.0 }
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
