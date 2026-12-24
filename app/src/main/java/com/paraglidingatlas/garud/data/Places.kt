package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

/** A named point: a landing field, a goal, a take-off. Altitude in metres above sea level. */
data class Place(val name: String, val lat: Double, val lon: Double, val alt: Double)

/**
 * The pilot's saved places and the goal for the next flight, kept on the phone.
 * The goal is shown on the Glide and Map pages; with none set, the Glide page shows take-off only.
 */
object Places {
    private const val KEY_LIST = "places"
    private const val KEY_GOAL = "goal"

    private val _all = MutableStateFlow<List<Place>>(emptyList())
    val all: StateFlow<List<Place>> = _all
    private val _goal = MutableStateFlow<Place?>(null)
    val goal: StateFlow<Place?> = _goal

    private fun prefs(c: Context) = c.getSharedPreferences("garud", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val p = prefs(context)
        _all.value = decodeList(p.getString(KEY_LIST, null))
        _goal.value = p.getString(KEY_GOAL, null)?.let { runCatching { fromJson(JSONObject(it)) }.getOrNull() }
    }

    fun add(context: Context, place: Place, makeGoal: Boolean) {
        _all.value = _all.value.filterNot { it.name.equals(place.name, ignoreCase = true) } + place
        if (makeGoal) _goal.value = place
        save(context)
    }

    /** Wave 4, I4-task: adds many places with one save (a .cup import); a later place replaces one of the same name. */
    fun addAll(context: Context, places: List<Place>) {
        if (places.isEmpty()) return
        val byName = LinkedHashMap<String, Place>()
        for (p in _all.value + places) { val k = p.name.lowercase(Locale.ROOT); byName.remove(k); byName[k] = p }
        _all.value = byName.values.toList()
        save(context)
    }

    fun remove(context: Context, place: Place) {
        _all.value = _all.value - place
        if (_goal.value == place) _goal.value = null
        save(context)
    }

    /** Wave 5, R6: the places and goal after a restore merged them ([BackupExtras]). */
    fun restore(context: Context, places: List<Place>, goal: Place?) {
        _all.value = places
        _goal.value = goal
        save(context)
    }

    fun setGoal(context: Context, place: Place?) {
        _goal.value = place
        save(context)
    }

    private fun save(context: Context) {
        prefs(context).edit()
            .putString(KEY_LIST, encodeList(_all.value))
            .apply { _goal.value?.let { putString(KEY_GOAL, toJson(it).toString()) } ?: remove(KEY_GOAL) }
            .apply()
    }

    fun encodeList(l: List<Place>): String = JSONArray().apply { l.forEach { put(toJson(it)) } }.toString()

    fun decodeList(s: String?): List<Place> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun toJson(p: Place) = JSONObject().put("name", p.name).put("lat", p.lat).put("lon", p.lon).put("alt", p.alt)
    private fun fromJson(o: JSONObject) = Place(o.getString("name"), o.getDouble("lat"), o.getDouble("lon"), o.getDouble("alt"))
}

/** Reading and writing coordinates as pilots type them. */
object Coords {

    /**
     * Reads a position typed in any common form:
     * "0.6705, 35.516", "-0.6705 35.516", "0.6705 S 35.516 E", "S 0 40.230 E 35 30.960",
     * "0°40'13.8\"S 35°30'57.6\"E". Null when it cannot be read or is out of range.
     */
    fun parse(text: String): Pair<Double, Double>? {
        val t = text.trim().uppercase(Locale.ROOT)
            .replace('°', ' ').replace('\'', ' ').replace('"', ' ').replace('′', ' ').replace('″', ' ')
        if (t.isEmpty()) return null
        // Split into latitude and longitude parts: at a hemisphere letter, or at a comma or semicolon.
        val halves: List<String> = run {
            val letters = Regex("[NSEW]").findAll(t).toList()
            if (letters.size == 2) {
                val first = letters[0].range.first
                val second = letters[1].range.first
                val leading = t.substring(0, first).isBlank()
                if (leading) listOf(t.substring(first, second), t.substring(second))
                else listOf(t.substring(0, first + 1), t.substring(first + 1))
            } else {
                val parts = t.split(Regex("[,;]")).filter { it.isNotBlank() }
                if (parts.size == 2) parts
                else {
                    val nums = Regex("-?\\d+(\\.\\d+)?").findAll(t).map { it.value }.toList()
                    if (nums.size == 2) nums else if (nums.size % 2 == 0 && nums.size <= 6) {
                        val h = nums.size / 2
                        listOf(nums.take(h).joinToString(" "), nums.drop(h).joinToString(" "))
                    } else return null
                }
            }
        }
        val lat = part(halves[0], 'N', 'S') ?: return null
        val lon = part(halves[1], 'E', 'W') ?: return null
        if (abs(lat) > 90 || abs(lon) > 180) return null
        return lat to lon
    }

    private fun part(s: String, pos: Char, neg: Char): Double? {
        val nums = Regex("-?\\d+(\\.\\d+)?").findAll(s).map { it.value.toDouble() }.toList()
        if (nums.isEmpty() || nums.size > 3) return null
        val sign = if (s.contains(neg) || nums[0] < 0) -1.0 else 1.0
        val d = abs(nums[0])
        val m = nums.getOrElse(1) { 0.0 }
        val sec = nums.getOrElse(2) { 0.0 }
        if (m >= 60 || sec >= 60) return null
        val other = if (pos == 'N') "EW" else "NS"
        if (s.any { it in other }) return null
        return sign * (d + m / 60 + sec / 3600)
    }

    fun format(lat: Double, lon: Double): String =
        String.format(Locale.US, "%.5f, %.5f", lat, lon)
}
