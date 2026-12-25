package com.paraglidingatlas.garud.game

import android.content.Context

// G1, builder D: the ground log (files/game/ground.json) and Good Calls (files/game/calls.json).
// Lead pre-work: the pure models the engine reads, and stub stores that builder D replaces with real ones.

/** What a ground-log entry records. Ground handling keeps minutes and a place, never the wind strength. */
enum class GroundKind { GROUND_HANDLING, RESERVE_PRACTICE, WALKED_DOWN, GEAR_CHECK }

/**
 * One dated entry in the ground log. [id] is unique (an award names it as `ground:<id>`); [minutes] for ground
 * handling; [detail] for reserve practice ("clinic", "simulator", "siv", "drill") or free text; [place] a name only.
 */
data class GroundEntry(
    val id: String,
    val t: Long,
    val kind: GroundKind,
    val minutes: Int = 0,
    val detail: String = "",
    val place: String = ""
)

/**
 * One Good Call: the pilot decided not to fly. [own]: the forecast said inside the pilot's limits for that hour
 * (an "Own Call"). [id] is unique (an award names it as `call:<id>`). The words the pilot wrote are kept by the store.
 */
data class GoodCallFact(val id: String, val t: Long, val own: Boolean = false)

/** Lead pre-work stub: builder D reads files/game/ground.json here. */
object GroundStore {
    const val FILE = "ground.json"
    fun load(context: Context): List<GroundEntry> = emptyList()
}

/** Lead pre-work stub: builder D reads files/game/calls.json here. */
object CallStore {
    const val FILE = "calls.json"
    fun facts(context: Context): List<GoodCallFact> = emptyList()
}

/**
 * "Landed early by choice" for one flight, in the flight folder ([com.paraglidingatlas.garud.data.FlightFiles.CHOICE]):
 * `{"byChoice": true, "reason": "..."}`. Lead pre-work: the reader the engine uses; builder D writes it from the debrief.
 */
object LandedChoice {
    fun read(dir: java.io.File): Boolean = runCatching {
        val f = java.io.File(dir, com.paraglidingatlas.garud.data.FlightFiles.CHOICE)
        f.exists() && org.json.JSONObject(f.readText()).optBoolean("byChoice", false)
    }.getOrDefault(false)
}
