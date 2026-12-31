package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Wave 8, 8.1: the flight page on the web. A pilot chooses to put one flight where anyone with the link can open it
 * in a browser (`web/flight/`): the track, heights and climb, and, if left on, the pulse colours and the pilot's name.
 *
 * The page's content is built here, on the phone, and stored by the live service (`share_flight` in
 * `backend/supabase/schema.sql`). The phone keeps the page's id and a write token, so only it can change or remove
 * the page. Nothing is sent until the pilot presses the button.
 */
interface WebShareApi {
    /** Puts [flight] on the web under [id], or replaces it with the right [token]. */
    suspend fun shareFlight(id: String, token: String, flight: JSONObject): LiveResult<Unit>

    /** Removes the page. Fails with [WebShare.NO_FLIGHT] when it is already gone. */
    suspend fun deleteFlight(id: String, token: String): LiveResult<Unit>
}

/** One flight's page: its link id and write token, what the pilot chose to show, and when it was last put up. */
data class WebLink(val id: String, val token: String, val name: Boolean, val pulse: Boolean, val atMs: Long) {
    val url: String get() = WebShare.PAGE_URL + id

    /** The service removes the page by itself after this. */
    val untilMs: Long get() = atMs + WebShare.KEEP_DAYS * 24L * 3600 * 1000
}

/** Building the page's content. Pure, so it can be tested. */
object WebShare {
    /** The page a shared flight opens; the page id goes after the #. */
    const val PAGE_URL = "https://paraglidingatlas-maker.github.io/Garud/flight/#"

    /** The page holds at most this many points of the track (the service refuses more than 1500). */
    const val MAX_POINTS = 1200

    /** How long the service keeps a page after it was last put up (`_garud_flight_keep` in schema.sql). */
    const val KEEP_DAYS = 365

    const val NO_FLIGHT = "no_flight"
    const val VERSION = 1

    /**
     * Which of [n] points the page keeps: at most [max], evenly spread, always the first and the last, and always
     * every index in [must] (the moments the page points at). Sorted, no doubles.
     */
    fun indices(n: Int, max: Int = MAX_POINTS, must: List<Int> = emptyList()): List<Int> {
        if (n <= 0) return emptyList()
        val keep = sortedSetOf<Int>()
        val room = (max - must.size).coerceAtLeast(2)
        if (n <= room) keep.addAll(0 until n)
        else {
            val step = (n - 1).toDouble() / (room - 1)
            for (k in 0 until room) keep.add(if (k == room - 1) n - 1 else (k * step).toInt())
        }
        must.filterTo(keep) { it in 0 until n }
        return keep.toList()
    }

    /** The stress index with its gaps filled from the value before (a leading gap from the first value). */
    private fun filled(index: List<Double?>): List<Double?> {
        var last: Double? = index.firstOrNull { it != null }
        return index.map { v -> if (v != null) { last = v; v } else last }
    }

    /**
     * The page's content. [name] empty means the pilot is not named. [stress] null, or [withPulse] false, leaves out
     * everything that comes from the pulse (the colours, the moments, the confidence). [date] is the flight's date as
     * text, in the pilot's own time zone. Arrays are all the same length: `t` seconds from the start, `lat` and `lon`
     * to five decimals (about a metre), `alt` whole metres, `v` climb in tenths of a metre a second, `s` the pulse
     * level 0 to 100 against the pilot's own calm pulse (-1 where there was none).
     */
    fun payload(
        flight: Flight, stress: StressResult?, name: String, site: String, date: String,
        withPulse: Boolean, sample: Boolean, colourSafe: Boolean
    ): JSONObject {
        val s = flight.samples
        val body = stress?.takeIf { withPulse && it.index.size == s.size }
        val moments = body?.moments.orEmpty().filter { it.index in s.indices }
        val keep = indices(s.size, MAX_POINTS, moments.map { it.index })
        val t0 = s.firstOrNull()?.t ?: 0L
        val o = JSONObject()
        o.put("ver", VERSION)
        o.put("name", name.trim().take(40))
        o.put("site", site.trim().take(40))
        o.put("date", date)
        o.put("start", flight.summary.startMs)
        o.put("dur", flight.summary.durationS)
        o.put("dist", round(flight.summary.distanceKm.toDouble(), 1))
        o.put("maxAlt", flight.summary.maxAltM)
        o.put("maxClimb", round(flight.summary.maxClimb.toDouble(), 1))
        if (sample) o.put("sample", true)
        if (colourSafe) o.put("cs", true)
        o.put("t", JSONArray().apply { keep.forEach { put(((s[it].t - t0) / 1000.0).roundToInt()) } })
        o.put("lat", JSONArray().apply { keep.forEach { put(round(s[it].lat, 5)) } })
        o.put("lon", JSONArray().apply { keep.forEach { put(round(s[it].lon, 5)) } })
        o.put("alt", JSONArray().apply { keep.forEach { put(s[it].gpsAlt.takeIf { a -> a.isFinite() }?.roundToInt() ?: 0) } })
        o.put("v", JSONArray().apply { keep.forEach { put((s[it].vario.takeIf { v -> v.isFinite() } ?: 0f).times(10).roundToInt().coerceIn(-300, 300)) } })
        if (body != null) {
            val f = filled(body.index)
            o.put("s", JSONArray().apply { keep.forEach { put(f[it]?.let { v -> (v * 100).roundToInt().coerceIn(0, 100) } ?: -1) } })
            o.put("conf", body.confidence.label)
            o.put("moments", JSONArray().apply {
                moments.forEach { m ->
                    put(JSONObject().put("i", keep.indexOf(m.index)).put("bpm", m.hr).put("phase", m.phase))
                }
            })
        }
        return o
    }

    private fun round(v: Double, decimals: Int): Double {
        if (!v.isFinite()) return 0.0
        var f = 1.0
        repeat(decimals) { f *= 10 }
        return Math.round(v * f) / f
    }
}

/**
 * Which flights of this phone are on the web, and pages still to be removed when the phone next has signal.
 * Kept in the "garud.webshare" preferences file, which is in no backup: the tokens stay on this phone.
 */
object WebShareStore {
    private const val FILE = "garud.webshare"
    private const val K_FLIGHT = "f."
    private const val K_PENDING = "pendingDelete"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun encode(l: WebLink): String =
        JSONObject().put("id", l.id).put("token", l.token).put("name", l.name).put("pulse", l.pulse).put("at", l.atMs).toString()

    fun decode(text: String?): WebLink? = try {
        val o = JSONObject(text ?: "")
        val id = o.optString("id")
        val token = o.optString("token")
        if (LiveIdentity.isValidId(id) && LiveIdentity.isValidToken(token))
            WebLink(id, token, o.optBoolean("name", false), o.optBoolean("pulse", false), o.optLong("at", 0L)) else null
    } catch (_: Exception) {
        null
    }

    /** The page of flight [flightId], or null when it is not on the web (or its 12 months are over). */
    fun get(context: Context, flightId: String, nowMs: Long = System.currentTimeMillis()): WebLink? {
        val l = decode(prefs(context).getString(K_FLIGHT + flightId, null)) ?: return null
        if (nowMs > l.untilMs) { prefs(context).edit().remove(K_FLIGHT + flightId).apply(); return null }
        return l
    }

    /** Wave 8, 8.4: every flight of this phone that is on the web, by flight id. */
    fun all(context: Context): Map<String, WebLink> =
        prefs(context).all.filterKeys { it.startsWith(K_FLIGHT) }
            .mapNotNull { (k, v) -> decode(v as? String)?.let { k.removePrefix(K_FLIGHT) to it } }.toMap()

    /** Wave 8, 8.4: the page [pageId] was removed through the account: this phone no longer lists it as shared. */
    fun forgetPage(context: Context, pageId: String) {
        val p = prefs(context)
        val e = p.edit()
        all(context).filterValues { it.id == pageId }.keys.forEach { e.remove(K_FLIGHT + it) }
        e.apply()
    }

    fun put(context: Context, flightId: String, link: WebLink) {
        prefs(context).edit().putString(K_FLIGHT + flightId, encode(link)).apply()
    }

    /** Forgets the flight's page here and queues its removal from the web. Does nothing for a flight not on the web. */
    fun queueRemoval(context: Context, flightId: String) {
        val p = prefs(context)
        val l = decode(p.getString(K_FLIGHT + flightId, null)) ?: return
        val pending = (p.getStringSet(K_PENDING, emptySet()) ?: emptySet()) + (l.id + ":" + l.token)
        p.edit().remove(K_FLIGHT + flightId).putStringSet(K_PENDING, pending).apply()
    }

    fun pending(context: Context): Set<String> = prefs(context).getStringSet(K_PENDING, emptySet())?.toSet() ?: emptySet()

    /**
     * Removes every queued page from the web. A page that is gone, or that the service refuses for good, leaves the
     * queue; without signal it stays for the next try. Returns how many are still waiting. Never throws.
     */
    suspend fun flush(context: Context, api: WebShareApi?): Int {
        if (api == null) return pending(context).size
        for (entry in pending(context)) {
            val r = api.deleteFlight(entry.substringBefore(':'), entry.substringAfter(':'))
            if (r.ok || (r is LiveResult.Failed && !r.offline)) {
                val p = prefs(context)
                synchronized(this) {
                    p.edit().putStringSet(K_PENDING, (p.getStringSet(K_PENDING, emptySet()) ?: emptySet()) - entry).apply()
                }
            }
        }
        return pending(context).size
    }

    /** The live service as the flight page's service, when the build has one. */
    val api: WebShareApi? get() = Live.api as? WebShareApi

    /**
     * A flight is being deleted from the logbook: its page on the web goes too, now if there is signal, else the
     * next time the app opens. Called by [FlightStore.delete]; returns at once.
     */
    fun onFlightDeleted(context: Context, flightId: String) {
        val app = context.applicationContext
        if (decode(prefs(app).getString(K_FLIGHT + flightId, null)) == null) return
        queueRemoval(app, flightId)
        CoroutineScope(Dispatchers.IO).launch { runCatching { flush(app, api) } }
    }

    /**
     * Puts the flight on the web (or replaces its page, keeping the link) and remembers the link. A brand-new id that
     * someone else already holds (very unlikely) is tried once more with another.
     */
    suspend fun publish(
        context: Context, api: WebShareApi, flightId: String, payload: JSONObject, name: Boolean, pulse: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): LiveResult<WebLink> {
        val old = get(context, flightId, nowMs)
        var link = WebLink(old?.id ?: LiveIdentity.newId(), old?.token ?: LiveIdentity.newToken(), name, pulse, nowMs)
        var r = api.shareFlight(link.id, link.token, payload)
        if (old == null && r is LiveResult.Failed && r.code == LiveResult.BAD_TOKEN) {
            link = link.copy(id = LiveIdentity.newId(), token = LiveIdentity.newToken())
            r = api.shareFlight(link.id, link.token, payload)
        }
        return when (r) {
            is LiveResult.Ok -> { put(context, flightId, link); LiveResult.Ok(link) }
            is LiveResult.Failed -> r
        }
    }

    /**
     * "Remove from the web". True when the page is gone now; false when there was no signal, in which case it is
     * queued and removed the next time the app opens with signal. Either way the phone no longer lists it as shared.
     */
    suspend fun remove(context: Context, api: WebShareApi?, flightId: String): Boolean {
        val before = pending(context)
        queueRemoval(context, flightId)
        val mine = pending(context) - before
        flush(context, api)
        return mine.none { it in pending(context) }
    }
}
