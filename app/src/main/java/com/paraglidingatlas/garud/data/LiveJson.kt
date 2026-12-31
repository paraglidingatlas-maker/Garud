package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Wave 3, S2: the JSON the live service sends and takes, in plain functions (no network), so it can be tested on the
 * JVM. Request bodies are the named arguments of the SQL functions in `backend/supabase/schema.sql`.
 */
object LiveJson {
    /** The server's limits (schema.sql): a point outside them would refuse a whole push, so the app never sends one. */
    private val ALT_RANGE = -1000.0..15000.0
    private val VARIO_RANGE = -100.0..100.0
    private val SPEED_RANGE = 0.0..300.0

    /**
     * A point the server will take, or null when its position is unusable. Heights, climbs and speeds that are not
     * finite or out of range are dropped (sent as missing), not the whole point.
     */
    fun clean(p: LivePoint): LivePoint? {
        if (p.t < 0 || !p.lat.isFinite() || !p.lon.isFinite() || p.lat !in -90.0..90.0 || p.lon !in -180.0..180.0) return null
        if (p.lat == 0.0 && p.lon == 0.0) return null // no fix yet
        fun ok(v: Double?, r: ClosedFloatingPointRange<Double>) = v?.takeIf { it.isFinite() && it in r }
        return LivePoint(p.t, p.lat, p.lon, ok(p.alt, ALT_RANGE), ok(p.vario, VARIO_RANGE), ok(p.speed, SPEED_RANGE))
    }

    /** One point as JSON, rounded to what matters (about 1 cm, 0.1 m, 0.01 m/s) so the queue file stays small. */
    fun point(p: LivePoint): JSONObject = JSONObject().apply {
        put("t", p.t)
        put("lat", round(p.lat, 7))
        put("lon", round(p.lon, 7))
        p.alt?.let { put("alt", round(it, 1)) }
        p.vario?.let { put("vario", round(it, 2)) }
        p.speed?.let { put("speed", round(it, 2)) }
    }

    fun points(list: List<LivePoint>): JSONArray = JSONArray().apply { list.forEach { put(point(it)) } }

    /** Reads a point; null when it is damaged (a torn last line in the queue file, a bad value from the server). */
    fun pointFrom(o: JSONObject): LivePoint? {
        if (!o.has("t") || o.isNull("t")) return null
        val t = o.optLong("t", -1L).takeIf { it >= 0 } ?: return null
        val lat = num(o, "lat") ?: return null
        val lon = num(o, "lon") ?: return null
        return LivePoint(t, lat, lon, num(o, "alt"), num(o, "vario"), num(o, "speed"))
    }

    fun pointFrom(line: String): LivePoint? = try {
        if (line.isBlank()) null else pointFrom(JSONObject(line))
    } catch (_: Exception) {
        null
    }

    /** A request body: the function's named arguments; a null value is sent as JSON null. */
    fun args(vararg pairs: Pair<String, Any?>): JSONObject = JSONObject().apply {
        for ((k, v) in pairs) put(k, v ?: JSONObject.NULL)
    }

    fun register(id: String, token: String, name: String) = args("p_id" to id, "p_token" to token, "p_name" to name)

    fun push(id: String, token: String, pts: List<LivePoint>, state: PilotState?, battery: Int?) = args(
        "p_id" to id, "p_token" to token, "p_points" to points(pts.mapNotNull { clean(it) }),
        "p_state" to state?.wire, "p_battery" to battery?.coerceIn(0, 100)
    )

    fun raise(id: String, token: String, kind: AlertKind, lat: Double?, lon: Double?, alt: Double?): JSONObject {
        val pos = lat != null && lon != null && lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0
        return args(
            "p_id" to id, "p_token" to token, "p_kind" to kind.wire,
            "p_lat" to lat.takeIf { pos }, "p_lon" to lon.takeIf { pos },
            "p_alt" to alt?.takeIf { it.isFinite() && it in ALT_RANGE }
        )
    }

    // ---------- responses ----------

    fun alertFrom(v: Any?): LiveAlert? {
        val o = v as? JSONObject ?: return null
        val kind = AlertKind.fromWire(o.optString("kind", "")) ?: return null
        val id = if (o.has("id") && !o.isNull("id")) o.optLong("id") else null
        return LiveAlert(id, kind, o.optLong("t", 0L), num(o, "lat"), num(o, "lon"))
    }

    /** `get_track`'s answer. Throws on a body that is not the expected object. */
    fun track(body: String): LiveTrack {
        val o = JSONObject(body)
        val arr = o.optJSONArray("points") ?: JSONArray()
        val pts = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { p -> pointFrom(p) } }
        return LiveTrack(
            name = o.optString("name", ""),
            state = PilotState.fromWire(o.optString("state", "")),
            battery = int(o, "battery"),
            lastAt = long(o, "last_at"),
            points = pts,
            alert = alertFrom(o.opt("alert"))
        )
    }

    /** `get_group`'s answer. */
    fun group(body: String): LiveGroup {
        val o = JSONObject(body)
        val arr = o.optJSONArray("pilots") ?: JSONArray()
        val pilots = (0 until arr.length()).mapNotNull { i ->
            val p = arr.optJSONObject(i) ?: return@mapNotNull null
            val id = p.optString("id", "").ifEmpty { return@mapNotNull null }
            val last = if (p.has("t") && !p.isNull("t")) pointFrom(p) else null
            LivePilot(id, p.optString("name", ""), PilotState.fromWire(p.optString("state", "")), int(p, "battery"),
                long(p, "last_at"), last, alertFrom(p.opt("alert")), long(p, "joined_at"),
                SchoolJson.ready(p.opt("ready"), long(p, "ready_at")), p.optInt("flights", 0), p.optInt("signed", 0))
        }
        return LiveGroup(o.optString("name", ""), pilots)
    }

    /** `join_group`'s answer: the group's name. */
    fun groupName(body: String): String = JSONObject(body).optString("name", "")

    /**
     * The short error code from a refused call. The SQL functions raise their code as the message
     * (`{"code":"P0001","message":"bad_token"}`); anything else becomes `http_<status>`.
     */
    fun errorCode(status: Int, body: String?): String {
        val msg = try {
            body?.takeIf { it.isNotBlank() }?.let { JSONObject(it).optString("message", "") } ?: ""
        } catch (_: Exception) {
            ""
        }
        return if (msg.matches(Regex("^[a-z_]{2,40}$"))) msg else "http_$status"
    }

    /**
     * True when a refusal is worth trying again later (server busy or paused, or the service's hourly limit for new
     * tracks and groups, code `busy`), like having no signal.
     */
    fun retryable(status: Int, code: String? = null): Boolean =
        status >= 500 || status == 408 || status == 429 || code == LiveResult.BUSY

    private fun num(o: JSONObject, k: String): Double? =
        if (!o.has(k) || o.isNull(k)) null else o.optDouble(k, Double.NaN).takeIf { it.isFinite() }

    private fun int(o: JSONObject, k: String): Int? = num(o, k)?.toInt()

    private fun long(o: JSONObject, k: String): Long? =
        if (!o.has(k) || o.isNull(k)) null else o.optLong(k)

    private fun round(v: Double, decimals: Int): Double {
        var f = 1.0
        repeat(decimals) { f *= 10 }
        return Math.round(v * f) / f
    }
}
