package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 6, 6.6: sending positions to PureTrack (puretrack.io), the live map retrieve teams and competitions watch.
 *
 * From PureTrack's Insert API page (https://puretrack.io/help/api-insert, read 24 Dec 2026): `POST
 * https://puretrack.io/api/insert` with one tracker object (or an array of them) as JSON; each tracker carries the
 * app's insert `key` (issued by PureTrack on request, the same for every tracker), a `deviceID` (a unique id the pilot
 * links to their PureTrack marker), an optional `label`, `type` (7 = paraglider, https://puretrack.io/types.json),
 * `battery` (0 to 100) and `points` (each `ts` in Unix seconds, `lat`, `lng`, and optional `alt` in m, `speed` and
 * `vspeed` in m/s). The answer says `success` and `total_points_inserted`. Rate limits exist but are not published;
 * usage without a key "will likely be blocked". Recommended point spacing: 3 s to 10 min.
 *
 * Pure apart from [HttpPureTrackSender]. Tests use a fake [PureTrackSender].
 */
object PureTrack {
    const val URL = "https://puretrack.io/api/insert"
    const val TYPE_PARAGLIDER = 7
    /** Points a call. PureTrack publishes no limit; a few minutes of points keeps each call small. */
    const val BATCH = 100
    /** Points kept waiting at most (about 3.5 days at one a minute). */
    const val CAP = 5_000
    /** Points older than this when a recording starts are stale for a live map and are dropped. */
    const val STALE_MS = 12 * 3_600_000L
    val NOT_SET_UP: String get() = tr("PureTrack is not set up in this build yet")
    /** The server would not take the app's key (or this device): kept, not retried this flight. */
    const val REFUSED = "refused"
    val PRIVACY: String get() = tr("Shared with PureTrack: your device id, name, position, height, climb, speed and battery, only while a real flight is being recorded with this switched on. Anyone viewing PureTrack's public map can see it. Simulated flights are never sent.")

/** The app's insert key from the build (`garud.puretrackKey`); empty means not set up. */
    val key: String get() = BuildConfig.PURETRACK_KEY

    val configured: Boolean get() = key.isNotBlank()

    /** This recording should send to PureTrack. */
    fun wanted(p: Prefs, keySet: Boolean, simulated: Boolean): Boolean =
        p.puretrackOn && keySet && !simulated && cleanId(p.puretrackId).isNotEmpty()

    /** Review fix: what the sender does with the settings as they are now, followed for the whole recording. */
    enum class Switch {
        /** Send points. */
        SEND,
        /** Switched on, but this build has no key. */
        NOT_SET_UP,
        /** On, but this recording is not sent (simulated, or no device id): points are neither made nor cleared. */
        IDLE,
        /** The pilot switched it off: stop, and drop what waits so nothing goes out later. */
        OFF
    }

    fun switch(p: Prefs, keySet: Boolean, simulated: Boolean): Switch = when {
        !p.puretrackOn -> Switch.OFF
        !keySet -> Switch.NOT_SET_UP
        !wanted(p, keySet, simulated) -> Switch.IDLE
        else -> Switch.SEND
    }

    /** The last quiet try when a recording ends: only while still switched on, with points waiting and no refusal. */
    fun finalSend(p: Prefs, keySet: Boolean, simulated: Boolean, queued: Int, refused: Boolean): Boolean =
        switch(p, keySet, simulated) == Switch.SEND && queued > 0 && !refused

    /** A new device id for this phone: "garud-" and eight letters or digits (no look-alikes). */
    fun newDeviceId(random: Random = Random.Default): String =
        "garud-" + (1..8).map { ID_CHARS[random.nextInt(ID_CHARS.length)] }.joinToString("")

    /** A typed device id with spaces and odd characters taken out, at most 40 characters. */
    fun cleanId(s: String): String = s.trim().filter { it.isLetterOrDigit() || it == '-' || it == '_' || it == '.' }.take(40)

    private const val ID_CHARS = "abcdefghjkmnpqrstuvwxyz23456789"

    /** The request body for [points] (one tracker). Values rounded to what matters. */
    fun body(key: String, deviceId: String, label: String, battery: Int?, points: List<LivePoint>): JSONObject =
        JSONObject().apply {
            put("key", key)
            put("deviceID", deviceId)
            if (label.isNotBlank()) put("label", label)
            put("type", TYPE_PARAGLIDER)
            battery?.takeIf { it in 0..100 }?.let { put("battery", it) }
            put("points", JSONArray().apply {
                points.forEach { p ->
                    put(JSONObject().apply {
                        put("ts", p.t / 1000)
                        put("lat", r(p.lat, 7))
                        put("lng", r(p.lon, 7))
                        p.alt?.let { put("alt", r(it, 1)) }
                        p.speed?.let { put("speed", r(it, 2)) }
                        p.vario?.let { put("vspeed", r(it, 2)) }
                    })
                }
            })
        }

    /**
     * What an answer means: 2xx is Ok with the points inserted (points with bad data are skipped by PureTrack, so
     * the count can be lower: the batch still counts as sent); 401 and 403 are [REFUSED] (wrong key: keep the points,
     * stop trying this flight); 400 and 422 are bad input (that batch is dropped, never sent again); 429 and 5xx are
     * "busy", tried again later.
     */
    fun result(status: Int, text: String, sent: Int): LiveResult<Int> = when {
        status in 200..299 -> {
            val o = runCatching { JSONObject(text) }.getOrNull()
            if (o != null && o.has("success") && !o.optBoolean("success")) LiveResult.Failed(LiveResult.BAD_INPUT)
            else LiveResult.Ok(o?.optInt("total_points_inserted", sent) ?: sent)
        }
        status == 401 || status == 403 -> LiveResult.Failed(REFUSED)
        status == 400 || status == 422 -> LiveResult.Failed(LiveResult.BAD_INPUT)
        else -> LiveResult.Failed(LiveResult.BUSY, offline = true)
    }

    private fun r(v: Double, decimals: Int): Double {
        val f = Math.pow(10.0, decimals.toDouble())
        return Math.round(v * f) / f
    }

    /** What [drain] did: points the server took, and the failure that stopped it (null when all went). */
    data class Outcome(val sent: Int, val failure: LiveResult.Failed?)

    /**
     * Sends what waits in [q] in batches of [batch] through [push], confirming each accepted batch by its points (so
     * a failed send loses nothing). A batch refused as bad input is taken out; any other failure stops with the
     * points kept.
     */
    suspend fun drain(q: LiveQueue, batch: Int = BATCH, push: suspend (List<LivePoint>) -> LiveResult<Int>): Outcome {
        var sent = 0
        while (q.size > 0) {
            val b = q.peek(batch)
            val r = push(b)
            if (r is LiveResult.Failed) {
                if (r.code == LiveResult.BAD_INPUT) q.confirm(b)
                return Outcome(sent, r)
            }
            q.confirm(b)
            sent += b.size
            if (b.size < batch) break
        }
        return Outcome(sent, null)
    }
}

/** Wave 6, 6.6: the one call PureTrack needs. Never throws; no network is `Failed(offline = true)`. */
interface PureTrackSender {
    suspend fun send(body: JSONObject, points: Int): LiveResult<Int>
}

class HttpPureTrackSender(private val url: String = PureTrack.URL) : PureTrackSender {
    override suspend fun send(body: JSONObject, points: Int): LiveResult<Int> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 15_000
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            PureTrack.result(status, text, points)
        } catch (_: IOException) {
            LiveResult.Failed(LiveResult.OFFLINE, offline = true)
        } catch (_: Exception) {
            LiveResult.Failed(LiveResult.OFFLINE, offline = true)
        } finally {
            conn?.disconnect()
        }
    }
}
