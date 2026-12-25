package com.paraglidingatlas.garud.game

import android.content.Context
import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.Limits
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** G0, E1: the pilot's limits from [t] on (phone time). */
data class LimitsEntry(val t: Long, val limits: Limits)

/**
 * G0, E1: every change of the limits, kept in files/game/limits-history.json (capped at [CAP]), so the game judges a
 * flight with the limits in force 72 hours before take-off (decision 4) and raising a limit on launch earns nothing.
 */
object LimitsHistory {
    const val CAP = 500
    const val FREEZE_MS = 72 * 3_600_000L

    /** [list] with [limits] added at [t], unless they are what is already in force. */
    fun record(list: List<LimitsEntry>, t: Long, limits: Limits): List<LimitsEntry> {
        val last = list.maxByOrNull { it.t }
        if (last != null && last.limits.values == limits.values && last.limits.setByMe == limits.setByMe) return list
        return (list + LimitsEntry(t, limits)).sortedBy { it.t }.takeLast(CAP)
    }

    /** The limits in force at [atMs]: the latest from before it; if none is that old, the oldest known; else [fallback]. */
    fun inForce(list: List<LimitsEntry>, atMs: Long, fallback: Limits): Limits {
        val sorted = list.sortedBy { it.t }
        return sorted.lastOrNull { it.t <= atMs }?.limits ?: sorted.firstOrNull()?.limits ?: fallback
    }

    /** The game's limits for a take-off at [takeoffMs]: those in force 72 h before, never looser than the stage ceiling. */
    fun forGame(list: List<LimitsEntry>, takeoffMs: Long, defaults: Limits, stage: PilotStage): Limits =
        Stage.clamp(inForce(list, takeoffMs - FREEZE_MS, defaults), stage)

    fun merge(a: List<LimitsEntry>, b: List<LimitsEntry>): List<LimitsEntry> =
        (a + b).distinctBy { it.t }.sortedBy { it.t }.takeLast(CAP)

    fun limitsJson(l: Limits) = JSONObject().apply {
        put("cert", l.cert.name)
        put("values", JSONObject().apply { l.values.forEach { (k, v) -> put(k.name, v) } })
        put("mine", JSONArray().apply { l.setByMe.forEach { put(it.name) } })
    }

    fun limitsFrom(o: JSONObject): Limits? {
        val v = o.optJSONObject("values") ?: return null
        val values = LimitKind.entries.associateWith { k -> if (v.has(k.name)) v.optDouble(k.name) else Double.NaN }
        if (values.values.any { it.isNaN() }) return null
        val mine = o.optJSONArray("mine")?.let { a -> (0 until a.length()).mapNotNull { i -> LimitKind.entries.firstOrNull { it.name == a.optString(i) } } }.orEmpty()
        return Limits(values, mine.toSet(), Cert.entries.firstOrNull { it.name == o.optString("cert") } ?: Cert.EN_B)
    }

    fun encode(list: List<LimitsEntry>): String = JSONObject().put("version", 1).put("entries", JSONArray().apply {
        list.forEach { put(JSONObject().put("t", it.t).put("limits", limitsJson(it.limits))) }
    }).toString()

    /** A broken file reads as empty; a broken entry is left out. */
    fun decode(text: String?): List<LimitsEntry> = runCatching {
        if (text.isNullOrBlank()) return emptyList()
        val a = JSONObject(text).getJSONArray("entries")
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val l = o.optJSONObject("limits")?.let { limitsFrom(it) } ?: return@mapNotNull null
            if (!o.has("t")) null else LimitsEntry(o.getLong("t"), l)
        }.sortedBy { it.t }
    }.getOrDefault(emptyList())
}

object LimitsHistoryStore {
    const val FILE = "limits-history.json"
    private val lock = Any()

    fun file(context: Context) = File(GameFiles.dir(context), FILE)

    fun load(context: Context): List<LimitsEntry> = synchronized(lock) { LimitsHistory.decode(GameFiles.readOrNull(file(context))) }

    /** Keeps [limits] as in force from now, when they differ from the last kept. */
    fun record(context: Context, limits: Limits, nowMs: Long = System.currentTimeMillis()) = synchronized(lock) {
        val list = load(context)
        val next = LimitsHistory.record(list, nowMs, limits)
        if (next != list) GameFiles.writeAtomic(file(context), LimitsHistory.encode(next))
    }

    fun mergeIn(context: Context, other: List<LimitsEntry>) = synchronized(lock) {
        GameFiles.writeAtomic(file(context), LimitsHistory.encode(LimitsHistory.merge(load(context), other)))
    }
}
