package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 3 contract (S2, S3, T1): the small online service for live positions, crash and SOS alerts and tour groups.
 * Written by the lead before the builders start; see `docs/specs/wave3.md` for the matching SQL functions.
 * [SupabaseLiveApi] (Agent A) is the real one; tests use fakes. No Supabase SDK, no Play Services.
 *
 * Every call runs off the main thread, never throws for network or server errors, and returns a [LiveResult].
 */
interface LiveApi {
    suspend fun registerTrack(id: String, token: String, name: String): LiveResult<Unit>

    /** Returns the number of points the server accepted (duplicates are ignored, so a retry is safe). */
    suspend fun pushPositions(id: String, token: String, points: List<LivePoint>, state: PilotState, battery: Int?): LiveResult<Int>

    suspend fun setState(id: String, token: String, state: PilotState): LiveResult<Unit>

    /** Removes the track and its positions on the server ("Stop sharing"). */
    suspend fun deleteTrack(id: String, token: String): LiveResult<Unit>

    /** What a viewer of the share link sees: points newer than [sinceMs] (epoch ms). */
    suspend fun getTrack(id: String, sinceMs: Long): LiveResult<LiveTrack>

    /** Returns the alert id. Also sets the track's state to [PilotState.CRASH] or [PilotState.SOS]. */
    suspend fun raiseAlert(id: String, token: String, kind: AlertKind, lat: Double?, lon: Double?, alt: Double?): LiveResult<Long>

    suspend fun cancelAlert(id: String, token: String, alertId: Long): LiveResult<Unit>

    /**
     * Closes every open alert of this track and puts its state back to [PilotState.GROUND] or [PilotState.FLYING]
     * (review fix 1: an SOS, or a crash alert whose id was lost, must never stay stuck). Safe to call when none is open.
     */
    suspend fun cancelAlerts(id: String, token: String): LiveResult<Unit> = LiveResult.Failed(LiveResult.NOT_SET_UP)

    /** Fails with code [LiveResult.CODE_TAKEN] when the code is already in use. */
    suspend fun createGroup(code: String, guideToken: String, name: String): LiveResult<Unit>

    /** Returns the group's name. Fails with [LiveResult.NO_GROUP] for an unknown code. */
    suspend fun joinGroup(code: String, id: String, token: String): LiveResult<String>

    suspend fun leaveGroup(id: String, token: String): LiveResult<Unit>

    /** Guide only: every pilot's last position and state. */
    suspend fun getGroup(code: String, guideToken: String): LiveResult<LiveGroup>

    /** Guide only: set one pilot's state, e.g. [PilotState.PICKED_UP]. */
    suspend fun setPilotState(code: String, guideToken: String, pilotId: String, state: PilotState): LiveResult<Unit>

    /** Guide only: ends the group; pilots in it drop out of it. */
    suspend fun deleteGroup(code: String, guideToken: String): LiveResult<Unit>

    /**
     * Step 25: sets or moves the "back by" time. The service tells [email] when the phone has not checked in by
     * [dueMs] plus [graceMin]. Returns the service's answer as JSON ({mail: can it e-mail}).
     */
    suspend fun setDue(id: String, token: String, dueMs: Long, graceMin: Int, email: String?, contact: String, lang: String,
                       tzMin: Int, sos: String?, lat: Double?, lon: Double?): LiveResult<String> = LiveResult.Failed(LiveResult.NOT_SET_UP)

    /** Step 26: "I need help, here": an SOS alert and one e-mail to the contact. Returns the answer as JSON ({alert, mail}). */
    suspend fun sendHelp(id: String, token: String, lat: Double, lon: Double, alt: Double?, fixMs: Long, email: String?, contact: String,
                         lang: String, tzMin: Int, hourly: Boolean): LiveResult<String> = LiveResult.Failed(LiveResult.NOT_SET_UP)

    /** Step 25: "I'm down safe". Returns the answer as JSON ({alerted: had the contact been told}). */
    suspend fun checkIn(id: String, token: String): LiveResult<String> = LiveResult.Failed(LiveResult.NOT_SET_UP)

    /**
     * Guide only: takes one pilot out of the group (review fix 12), e.g. someone who joined with the wrong code.
     * [pilotId] is the pilot's id from [getGroup] (a per-group handle, not their track id).
     */
    suspend fun removePilot(code: String, guideToken: String, pilotId: String): LiveResult<Unit> =
        LiveResult.Failed(LiveResult.NOT_SET_UP)
}

sealed class LiveResult<out T> {
    data class Ok<T>(val value: T) : LiveResult<T>()

    /** [offline] true for no network or a timeout (retry later); false for a refusal by the server ([code]). */
    data class Failed(val code: String, val offline: Boolean = false) : LiveResult<Nothing>()

    val ok: Boolean get() = this is Ok

    fun valueOrNull(): T? = (this as? Ok)?.value

    companion object {
        const val CODE_TAKEN = "code_taken"
        const val NO_GROUP = "no_group"
        const val BAD_TOKEN = "bad_token"
        const val NO_TRACK = "no_track"
        const val BAD_INPUT = "bad_input"
        const val OFFLINE = "offline"
        const val NOT_SET_UP = "not_set_up"
        /** The service refused a new track or group because too many were made in the last hour: try later. */
        const val BUSY = "busy"
    }
}

/** One position. [t] is epoch milliseconds. */
data class LivePoint(
    val t: Long,
    val lat: Double,
    val lon: Double,
    val alt: Double?,
    val vario: Double?,
    val speed: Double?
)

/** Wire names are the lower-case [wire] values, as stored in `tracks.state`. */
enum class PilotState(val wire: String) {
    GROUND("ground"),
    FLYING("flying"),
    LANDED_OK("landed_ok"),
    NEED_PICKUP("need_pickup"),
    PICKED_UP("picked_up"),
    SOS("sos"),
    CRASH("crash");

    companion object {
        fun fromWire(s: String?): PilotState = entries.firstOrNull { it.wire == s } ?: GROUND
    }
}

enum class AlertKind(val wire: String) {
    CRASH("crash"),
    SOS("sos");

    companion object {
        fun fromWire(s: String?): AlertKind? = entries.firstOrNull { it.wire == s }
    }
}

data class LiveAlert(val id: Long?, val kind: AlertKind, val t: Long, val lat: Double?, val lon: Double?)

data class LiveTrack(
    val name: String,
    val state: PilotState,
    val battery: Int?,
    val lastAt: Long?,
    val points: List<LivePoint>,
    val alert: LiveAlert?
)

/**
 * One pilot in a group, with the last position only. [id] is the pilot's handle in this group (not their track id,
 * which stays their private share link); use it for [LiveApi.setPilotState] and [LiveApi.removePilot].
 */
data class LivePilot(
    val id: String,
    val name: String,
    val state: PilotState,
    val battery: Int?,
    val lastAt: Long?,
    val last: LivePoint?,
    val alert: LiveAlert?,
    /** When the pilot joined the group, epoch ms (null from an older server). */
    val joinedAt: Long? = null,
    /** Wave 8, 8.3: the readiness check the pilot shares, and how many flights and sign-offs the guide can open. */
    val ready: PilotReady? = null,
    val flights: Int = 0,
    val signed: Int = 0
)

data class LiveGroup(val name: String, val pilots: List<LivePilot>)

/**
 * The one place that holds the live service. [api] is null until the project URL and publishable key are in the
 * build (`gradle.properties`: `garud.supabaseUrl`, `garud.supabaseKey`); then every live feature says
 * "Live service not set up yet" and stays off. Tests may set [api] to a fake.
 */
object Live {
    @Volatile
    var api: LiveApi? = null

    val configured: Boolean get() = api != null

    val NOT_SET_UP_TEXT: String get() = tr("Live service not set up yet")
    const val BETA_TEXT = "Beta: do not rely on it"

    /** The page a share link opens; the track id goes after the #. */
    const val VIEWER_URL = "https://paraglidingatlas-maker.github.io/Garud/live/#"
}
