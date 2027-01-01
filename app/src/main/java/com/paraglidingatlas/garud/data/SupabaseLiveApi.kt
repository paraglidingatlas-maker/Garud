package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Wave 3, S2: the live service over plain HTTPS: Supabase's REST endpoint `<url>/rest/v1/rpc/<function>`, with the
 * publishable key in `apikey` and `Authorization: Bearer`. No SDK. The key is public by design; the database only
 * lets it call the functions in `backend/supabase/schema.sql`.
 *
 * Every call runs on [Dispatchers.IO] and never throws: no network or a timeout is `Failed(offline = true)`, a
 * server refusal is `Failed(code)` with the SQL function's code (`bad_token`, `no_group`, ...).
 */
class SupabaseLiveApi(baseUrl: String, private val key: String) : LiveApi, WebShareApi, SchoolApi {
    private val base = baseUrl.trim().trimEnd('/')

    override suspend fun registerTrack(id: String, token: String, name: String): LiveResult<Unit> =
        call("register_track", LiveJson.register(id, token, name)) { }

    override suspend fun pushPositions(id: String, token: String, points: List<LivePoint>, state: PilotState, battery: Int?): LiveResult<Int> =
        call("push_positions", LiveJson.push(id, token, points, state, battery)) { it.trim().toInt() }

    override suspend fun setState(id: String, token: String, state: PilotState): LiveResult<Unit> =
        call("set_state", LiveJson.args("p_id" to id, "p_token" to token, "p_state" to state.wire)) { }

    override suspend fun deleteTrack(id: String, token: String): LiveResult<Unit> =
        call("delete_track", LiveJson.args("p_id" to id, "p_token" to token)) { }

    override suspend fun getTrack(id: String, sinceMs: Long): LiveResult<LiveTrack> =
        call("get_track", LiveJson.args("p_id" to id, "p_since_ms" to sinceMs)) { LiveJson.track(it) }

    override suspend fun raiseAlert(id: String, token: String, kind: AlertKind, lat: Double?, lon: Double?, alt: Double?): LiveResult<Long> =
        call("raise_alert", LiveJson.raise(id, token, kind, lat, lon, alt)) { it.trim().toLong() }

    override suspend fun cancelAlert(id: String, token: String, alertId: Long): LiveResult<Unit> =
        call("cancel_alert", LiveJson.args("p_id" to id, "p_token" to token, "p_alert" to alertId)) { }

    override suspend fun cancelAlerts(id: String, token: String): LiveResult<Unit> =
        call("cancel_alerts", LiveJson.args("p_id" to id, "p_token" to token)) { }

    override suspend fun createGroup(code: String, guideToken: String, name: String): LiveResult<Unit> =
        call("create_group", LiveJson.args("p_code" to code, "p_guide_token" to guideToken, "p_name" to name)) { }

    override suspend fun joinGroup(code: String, id: String, token: String): LiveResult<String> =
        call("join_group", LiveJson.args("p_code" to code, "p_id" to id, "p_token" to token)) { LiveJson.groupName(it) }

    override suspend fun leaveGroup(id: String, token: String): LiveResult<Unit> =
        call("leave_group", LiveJson.args("p_id" to id, "p_token" to token)) { }

    override suspend fun getGroup(code: String, guideToken: String): LiveResult<LiveGroup> =
        call("get_group", LiveJson.args("p_code" to code, "p_guide_token" to guideToken)) { LiveJson.group(it) }

    override suspend fun setPilotState(code: String, guideToken: String, pilotId: String, state: PilotState): LiveResult<Unit> =
        call("set_pilot_state", LiveJson.args("p_code" to code, "p_guide_token" to guideToken, "p_id" to pilotId, "p_state" to state.wire)) { }

    override suspend fun deleteGroup(code: String, guideToken: String): LiveResult<Unit> =
        call("delete_group", LiveJson.args("p_code" to code, "p_guide_token" to guideToken)) { }

    override suspend fun removePilot(code: String, guideToken: String, pilotId: String): LiveResult<Unit> =
        call("remove_pilot", LiveJson.args("p_code" to code, "p_guide_token" to guideToken, "p_pilot" to pilotId)) { }

    override suspend fun setDue(id: String, token: String, dueMs: Long, graceMin: Int, email: String?, contact: String, lang: String,
                                tzMin: Int, sos: String?, lat: Double?, lon: Double?): LiveResult<String> =
        call("set_due", LiveJson.args("p_id" to id, "p_token" to token, "p_due_ms" to dueMs, "p_grace_min" to graceMin,
            "p_email" to email, "p_contact" to contact, "p_lang" to lang, "p_tz_min" to tzMin, "p_sos" to sos,
            "p_lat" to lat, "p_lon" to lon)) { it }

    override suspend fun sendHelp(id: String, token: String, lat: Double, lon: Double, alt: Double?, fixMs: Long, email: String?, contact: String,
                                  lang: String, tzMin: Int, hourly: Boolean): LiveResult<String> =
        call("send_help", LiveJson.args("p_id" to id, "p_token" to token, "p_lat" to lat, "p_lon" to lon, "p_alt" to alt, "p_fix_ms" to fixMs,
            "p_email" to email, "p_contact" to contact, "p_lang" to lang, "p_tz_min" to tzMin, "p_hourly" to hourly)) { it }

    override suspend fun checkIn(id: String, token: String): LiveResult<String> =
        call("check_in", LiveJson.args("p_id" to id, "p_token" to token)) { it }

    /** Wave 5, R8: a crash report or feedback (not part of [LiveApi]: no live tracking involved). */
    suspend fun reportProblem(install: String, kind: String, app: String, os: String, device: String, text: String): LiveResult<Unit> =
        call("report_problem", LiveJson.args("p_install" to install, "p_kind" to kind, "p_app" to app, "p_os" to os,
            "p_device" to device, "p_text" to text)) { }

    // Wave 8, 8.1: the flight page on the web.
    override suspend fun shareFlight(id: String, token: String, flight: JSONObject): LiveResult<Unit> =
        call("share_flight", LiveJson.args("p_id" to id, "p_token" to token, "p_flight" to flight)) { }

    override suspend fun deleteFlight(id: String, token: String): LiveResult<Unit> =
        call("delete_flight", LiveJson.args("p_id" to id, "p_token" to token)) { }

    // Wave 8, 8.3: the guide and school dashboard.
    override suspend fun groupShareFlight(id: String, token: String, fid: String, flight: JSONObject): LiveResult<Unit> =
        call("group_share_flight", LiveJson.args("p_id" to id, "p_token" to token, "p_fid" to fid, "p_flight" to flight)) { }

    override suspend fun groupUnshareFlight(id: String, token: String, fid: String?): LiveResult<Unit> =
        call("group_unshare_flight", JSONObject().put("p_id", id).put("p_token", token).put("p_fid", fid ?: JSONObject.NULL)) { }

    override suspend fun groupSetReady(id: String, token: String, ready: PilotReady?): LiveResult<Unit> =
        call("group_set_ready", JSONObject().put("p_id", id).put("p_token", token)
            .put("p_ready", ready?.let { SchoolJson.readyOut(it) } ?: JSONObject.NULL)) { }

    override suspend fun groupMy(id: String, token: String): LiveResult<MyGroup> =
        call("group_my", LiveJson.args("p_id" to id, "p_token" to token)) { SchoolJson.my(it) }

    override suspend fun groupPilot(code: String, guideToken: String, pilotId: String): LiveResult<PilotCard> =
        call("group_pilot", LiveJson.args("p_code" to code, "p_guide_token" to guideToken, "p_pilot" to pilotId)) { SchoolJson.pilot(it) }

    override suspend fun groupFlight(code: String, guideToken: String, flightId: Long): LiveResult<SharedFlight> =
        call("group_flight", LiveJson.args("p_code" to code, "p_guide_token" to guideToken, "p_flight" to flightId)) { SchoolJson.flight(it) }

    override suspend fun groupAddNote(code: String, guideToken: String, flightId: Long, tS: Int?, text: String): LiveResult<Long> =
        call("group_add_note", JSONObject().put("p_code", code).put("p_guide_token", guideToken).put("p_flight", flightId)
            .put("p_t", tS ?: JSONObject.NULL).put("p_text", text)) { it.trim().toLong() }

    override suspend fun groupDeleteNote(code: String, guideToken: String, noteId: Long): LiveResult<Unit> =
        call("group_delete_note", LiveJson.args("p_code" to code, "p_guide_token" to guideToken, "p_note" to noteId)) { }

    override suspend fun groupSign(code: String, guideToken: String, pilotId: String, skill: String, note: String, by: String): LiveResult<Unit> =
        call("group_sign", LiveJson.args("p_code" to code, "p_guide_token" to guideToken, "p_pilot" to pilotId, "p_skill" to skill,
            "p_note" to note, "p_by" to by)) { }

    override suspend fun groupUnsign(code: String, guideToken: String, pilotId: String, skill: String): LiveResult<Unit> =
        call("group_unsign", LiveJson.args("p_code" to code, "p_guide_token" to guideToken, "p_pilot" to pilotId, "p_skill" to skill)) { }

    private suspend fun <T> call(fn: String, body: JSONObject, parse: (String) -> T): LiveResult<T> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$base/rest/v1/rpc/$fn").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                useCaches = false
                setRequestProperty("apikey", key)
                setRequestProperty("Authorization", "Bearer $key")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            if (status in 200..299) {
                try {
                    LiveResult.Ok(parse(text))
                } catch (_: Exception) {
                    LiveResult.Failed(BAD_RESPONSE)
                }
            } else {
                val code = LiveJson.errorCode(status, text)
                LiveResult.Failed(code, offline = LiveJson.retryable(status, code))
            }
        } catch (_: IOException) {
            // No network, no DNS, refused, timed out, TLS cut: all "try again later".
            LiveResult.Failed(LiveResult.OFFLINE, offline = true)
        } catch (_: Exception) {
            LiveResult.Failed(BAD_RESPONSE)
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
        const val BAD_RESPONSE = "bad_response"

        /**
         * Sets [Live.api] from the build's `SUPABASE_URL` and `SUPABASE_KEY` when both are filled in; otherwise it stays
         * null and live features say [Live.NOT_SET_UP_TEXT]. Safe to call more than once.
         */
        fun install() {
            if (Live.api != null) return
            val url = BuildConfig.SUPABASE_URL
            val key = BuildConfig.SUPABASE_KEY
            if (url.isNotBlank() && key.isNotBlank()) Live.api = SupabaseLiveApi(url, key)
        }
    }
}
