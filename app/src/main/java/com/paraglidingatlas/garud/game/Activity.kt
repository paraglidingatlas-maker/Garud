package com.paraglidingatlas.garud.game

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// G0, E3: the ground-habit log, files/game/activity.json. Append only, the newest [ActivityLog.CAP] entries kept.

/** What the pilot did on the ground. [SITE_OPENED] and [DEBRIEF_OPENED] carry an id (Atlas site, flight). */
enum class ActivityKind {
    PREFLIGHT_DONE, BREATHING_DONE, GONOGO_OPENED, FLYABLE_OPENED, SITE_OPENED, SITE_READ, DEBRIEF_OPENED;

    companion object {
        fun of(name: String?): ActivityKind? = entries.firstOrNull { it.name == name }
    }
}

/** One entry: the phone's time, the kind and an optional id. */
data class ActivityEntry(val t: Long, val kind: ActivityKind, val id: String? = null)

object ActivityLog {
    const val CAP = 2000

    /** [log] with [e] added, in time order, the oldest dropped beyond [cap]. */
    fun append(log: List<ActivityEntry>, e: ActivityEntry, cap: Int = CAP): List<ActivityEntry> =
        (log + e).sortedBy { it.t }.takeLast(cap)

    /** Two logs as one (a restore): every entry once, in time order, capped. */
    fun merge(a: List<ActivityEntry>, b: List<ActivityEntry>, cap: Int = CAP): List<ActivityEntry> =
        (a + b).distinct().sortedBy { it.t }.takeLast(cap)

    fun encode(log: List<ActivityEntry>): String = JSONObject().put("version", 1).put("entries", JSONArray().apply {
        log.forEach { e -> put(JSONObject().put("t", e.t).put("kind", e.kind.name).apply { e.id?.let { put("id", it) } }) }
    }).toString()

    /** A broken file reads as empty; unknown kinds are left out. */
    fun decode(text: String?): List<ActivityEntry> = runCatching {
        if (text.isNullOrBlank()) return emptyList()
        val a = JSONObject(text).getJSONArray("entries")
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val k = ActivityKind.of(o.optString("kind")) ?: return@mapNotNull null
            if (!o.has("t")) return@mapNotNull null
            ActivityEntry(o.getLong("t"), k, if (o.has("id")) o.optString("id") else null)
        }.sortedBy { it.t }
    }.getOrDefault(emptyList())
}

/** The log on the phone. [log] is one line in a screen; nothing is written while recording or armed. */
object ActivityStore {
    const val FILE = "activity.json"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    fun file(context: Context) = File(GameFiles.dir(context), FILE)

    fun load(context: Context): List<ActivityEntry> = synchronized(lock) { ActivityLog.decode(GameFiles.readOrNull(file(context))) }

    /**
     * Logs [kind] now. Checked at once on the caller's thread, so a Start pressed just before recording begins is
     * kept and nothing during a recording is. [sample]: done in demo mode with invented data, not logged.
     */
    fun log(context: Context, kind: ActivityKind, id: String? = null, sample: Boolean = false) {
        if (sample || GameSync.inAir()) return
        val e = ActivityEntry(System.currentTimeMillis(), kind, id)
        val app = context.applicationContext
        scope.launch { runCatching { add(app, e) } }
    }

    fun add(context: Context, e: ActivityEntry) = synchronized(lock) {
        GameFiles.writeAtomic(file(context), ActivityLog.encode(ActivityLog.append(load(context), e)))
    }

    /** A restored log merged into this phone's. */
    fun mergeIn(context: Context, other: List<ActivityEntry>) = synchronized(lock) {
        GameFiles.writeAtomic(file(context), ActivityLog.encode(ActivityLog.merge(load(context), other)))
    }
}
