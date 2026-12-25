package com.paraglidingatlas.garud.game

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// G0.3: the game's state in files/game/state.json. Pure model and JSON; the store does atomic writes.

/**
 * One earned item: [key] is the rule id, then the tier and the "each" value when the rule has them
 * ("flights:10", "atlas-site:kerio-valley"). [evidenceIds] are the flights it came from (empty for a ground fact),
 * [evidenceMs] when it was earned (take-off time or the ground fact's date), [awardedMs] when the engine first found it.
 * [history]: from imported flights or recordings before the game started. [retired]: the rule is no longer offered.
 */
data class Award(
    val key: String,
    val ruleId: String,
    val rev: Int,
    val tier: Double? = null,
    val each: String? = null,
    val evidenceIds: List<String> = emptyList(),
    val evidenceMs: Long = 0L,
    val awardedMs: Long = 0L,
    val history: Boolean = false,
    val retired: Boolean = false,
    /** G1: the ground fact it came from when not a flight (`ground:<id>`, `call:<id>`, `skill:<name>`). */
    val ref: String? = null
)

/**
 * Everything the engine keeps. [gameStartMs]: the engine's first run; recordings that took off before it are history.
 * [tombstones]: flights the pilot deleted in the app (an award they were the evidence for is taken back).
 * [groundSeen]: when each ground fact was first seen true, for its date.
 */
data class GameState(
    val gameStartMs: Long? = null,
    val rulesVersion: Int = 0,
    val awards: List<Award> = emptyList(),
    val tombstones: Set<String> = emptySet(),
    val groundSeen: Map<String, Long> = emptyMap()
) {
    fun award(key: String): Award? = awards.firstOrNull { it.key == key }
}

object GameStateJson {
    const val VERSION = 1

    fun encode(s: GameState): String = JSONObject().apply {
        put("version", VERSION)
        s.gameStartMs?.let { put("gameStart", it) }
        put("rulesVersion", s.rulesVersion)
        put("awards", JSONArray().apply { s.awards.sortedBy { it.key }.forEach { put(award(it)) } })
        put("tombstones", JSONArray().apply { s.tombstones.sorted().forEach { put(it) } })
        put("groundSeen", JSONObject().apply { s.groundSeen.toSortedMap().forEach { (k, v) -> put(k, v) } })
    }.toString()

    private fun award(a: Award) = JSONObject().apply {
        put("key", a.key); put("rule", a.ruleId); put("rev", a.rev)
        a.tier?.let { put("tier", it) }
        a.each?.let { put("each", it) }
        put("evidence", JSONArray().apply { a.evidenceIds.forEach { put(it) } })
        put("evidenceMs", a.evidenceMs); put("awardedMs", a.awardedMs)
        put("history", a.history); put("retired", a.retired)
        a.ref?.let { put("ref", it) }
    }

    /** A missing or broken file reads as an empty state; a broken award is left out. */
    fun decode(text: String?): GameState {
        if (text.isNullOrBlank()) return GameState()
        return try {
            val o = JSONObject(text)
            val awards = o.optJSONArray("awards")?.let { a ->
                (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { runCatching { awardFrom(it) }.getOrNull() } }
            }.orEmpty()
            val tomb = o.optJSONArray("tombstones")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() } }.orEmpty()
            val seen = o.optJSONObject("groundSeen")?.let { g -> g.keys().asSequence().associateWith { g.optLong(it) } }.orEmpty()
            GameState(
                gameStartMs = if (o.has("gameStart")) o.optLong("gameStart") else null,
                rulesVersion = o.optInt("rulesVersion", 0),
                awards = awards.distinctBy { it.key }, tombstones = tomb.toSet(), groundSeen = seen
            )
        } catch (e: Exception) {
            GameState()
        }
    }

    private fun awardFrom(o: JSONObject): Award {
        val ev = o.optJSONArray("evidence")
        return Award(
            key = o.getString("key"), ruleId = o.getString("rule"), rev = o.optInt("rev", 1),
            tier = if (o.has("tier")) o.optDouble("tier") else null,
            each = if (o.has("each")) o.optString("each") else null,
            evidenceIds = ev?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty(),
            evidenceMs = o.optLong("evidenceMs"), awardedMs = o.optLong("awardedMs"),
            history = o.optBoolean("history", false), retired = o.optBoolean("retired", false),
            ref = if (o.has("ref")) o.optString("ref").takeIf { it.isNotEmpty() } else null
        )
    }

    /**
     * Two states merged (a restore): the union of awards, tombstones and ground facts, the earliest dates kept. An award
     * in both keeps the earlier one, and is history only when both say so.
     */
    fun merge(a: GameState, b: GameState): GameState {
        val awards = (a.awards + b.awards).groupBy { it.key }.map { (_, list) ->
            val first = list.minWith(compareBy<Award>({ it.awardedMs }, { it.evidenceMs }))
            first.copy(
                evidenceMs = list.minOf { it.evidenceMs },
                history = list.all { it.history },
                retired = list.all { it.retired }
            )
        }
        val seen = (a.groundSeen.keys + b.groundSeen.keys).associateWith { k ->
            listOfNotNull(a.groundSeen[k], b.groundSeen[k]).min()
        }
        return GameState(
            gameStartMs = listOfNotNull(a.gameStartMs, b.gameStartMs).minOrNull(),
            rulesVersion = maxOf(a.rulesVersion, b.rulesVersion),
            awards = awards.sortedBy { it.key },
            tombstones = a.tombstones + b.tombstones,
            groundSeen = seen
        )
    }
}

/** Atomic writes for the game's files: a temporary file renamed over the old one. */
object GameFiles {
    fun dir(context: Context) = File(context.filesDir, "game").apply { mkdirs() }

    fun writeAtomic(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File.createTempFile(file.name + ".", ".tmp", file.parentFile) // review fix: a name of its own
        try {
            tmp.writeText(text)
            if (!tmp.renameTo(file)) file.writeText(text)
        } finally { if (tmp.exists()) tmp.delete() }
    }

    fun readOrNull(file: File): String? = runCatching { file.takeIf { it.exists() }?.readText() }.getOrNull()

    // G1 fix X: a file that is there but does not read is set aside before a write, never overwritten.
    /**
     * When [file] exists and cannot be read, or holds text that [reads] refuses, it is renamed to
     * `<name>.bad-<nowMs>` so the next write starts afresh without dropping what was there. Returns the moved file,
     * or null when nothing was moved. Throws when it cannot be moved, so the caller writes nothing.
     */
    fun setAsideIfBroken(file: File, nowMs: Long = System.currentTimeMillis(), reads: (String) -> Boolean): File? {
        if (!file.exists()) return null
        val text = runCatching { file.readText() }.getOrNull()
        if (text != null && (text.isBlank() || reads(text))) return null
        val bad = File(file.parentFile, file.name + ".bad-" + nowMs)
        if (!file.renameTo(bad)) throw java.io.IOException("Could not set aside ${file.name}")
        return bad
    }
}

/** The state file. Every read-modify-write goes through one lock. */
object GameStore {
    const val STATE = "state.json"
    const val FACTS = "facts.json"
    private val lock = Any()

    fun file(context: Context) = File(GameFiles.dir(context), STATE)

    fun load(context: Context): GameState = synchronized(lock) { GameStateJson.decode(GameFiles.readOrNull(file(context))) }

    fun save(context: Context, s: GameState) = synchronized(lock) { GameFiles.writeAtomic(file(context), GameStateJson.encode(s)) }

    /** Reads, changes and writes the state under the lock. Returns what was written. */
    fun update(context: Context, change: (GameState) -> GameState): GameState = synchronized(lock) {
        val next = change(load(context))
        save(context, next)
        next
    }

    /** The pilot deleted [id] in the app. Sample flights never earn, so they leave no tombstone. */
    fun tombstone(context: Context, id: String) {
        if (com.paraglidingatlas.garud.data.DemoFlights.isDemo(id)) return
        update(context) { it.copy(tombstones = it.tombstones + id) }
    }
}
