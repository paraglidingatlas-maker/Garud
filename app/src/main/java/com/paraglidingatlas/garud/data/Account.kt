package com.paraglidingatlas.garud.data

import android.content.Context
import com.paraglidingatlas.garud.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 8, 8.4: an optional account. A pilot signs in with their email and a one-time code, and Garud keeps a second
 * copy of the logbook in the cloud (see [CloudSync]). Garud stays fully usable without one, and the phone stays the
 * master copy. Spec: `docs/specs/8.4.md`; the service side is the last part of `backend/supabase/schema.sql`.
 */
data class Session(val userId: String, val email: String, val access: String, val refresh: String, val expiresAtMs: Long)

/** One flight as the cloud lists it. [removed]: the pilot deleted it, so no phone brings it back or copies it up. */
data class CloudFlight(
    val id: String, val startMs: Long, val durationS: Int, val distanceKm: Double, val bytes: Long, val stamp: String,
    val removed: Boolean = false
)

/** The cloud's list for one account, with the room used and allowed. */
data class CloudList(val bytes: Long, val maxBytes: Long, val flights: List<CloudFlight>) {
    val kept: List<CloudFlight> get() = flights.filter { !it.removed }
}

/** A flight page on the web (8.1) that belongs to the account. */
data class AccountPage(val id: String, val site: String, val date: String, val sharedAtMs: Long, val untilMs: Long) {
    val url: String get() = WebShare.PAGE_URL + id
}

/** The account service. Every call runs on IO and never throws; failures are [LiveResult.Failed] with a code. */
interface AccountApi {
    suspend fun sendCode(email: String): LiveResult<Unit>
    suspend fun verify(email: String, code: String): LiveResult<Session>
    /** A new session from a refresh token. The refresh token changes with every use. */
    suspend fun refresh(old: Session): LiveResult<Session>
    suspend fun signOut(access: String): LiveResult<Unit>

    suspend fun list(access: String): LiveResult<CloudList>
    suspend fun put(access: String, flight: CloudFlight): LiveResult<Unit>
    suspend fun markRemoved(access: String, flightId: String): LiveResult<Unit>

    /** Stores [file] at [path] in the account's folder, replacing what is there. */
    suspend fun upload(access: String, path: String, file: File): LiveResult<Unit>
    /** Fetches [path] into [to]. [Account.NO_FILE] when there is none. */
    suspend fun download(access: String, path: String, to: File): LiveResult<Unit>
    suspend fun removeFiles(access: String, paths: List<String>): LiveResult<Unit>
    /** Names (not paths) of up to 1000 files directly under [folder]. */
    suspend fun listFiles(access: String, folder: String): LiveResult<List<String>>

    suspend fun claimPage(access: String, id: String, token: String): LiveResult<Unit>
    suspend fun myPages(access: String): LiveResult<List<AccountPage>>
    suspend fun deleteMyPage(access: String, id: String): LiveResult<Unit>
    /** Removes the list, the pages and the account. Refuses with [Account.FILES_LEFT] while a file remains. */
    suspend fun deleteAccount(access: String): LiveResult<Unit>

    // Step 28: the Claude connector.
    /** The two switches and the counts; with [stamps], each listed flight's summary stamp. */
    suspend fun claudeState(access: String, stamps: Boolean): LiveResult<ClaudeState> = LiveResult.Failed(SupabaseLiveApi.BAD_RESPONSE)
    suspend fun claudeSet(access: String, flights: Boolean, body: Boolean, profile: JSONObject?): LiveResult<ClaudeState> = LiveResult.Failed(SupabaseLiveApi.BAD_RESPONSE)
    /** Sends up to 50 summaries: [{id, stamp, summary}]. */
    suspend fun putSummaries(access: String, items: JSONArray): LiveResult<Unit> = LiveResult.Failed(SupabaseLiveApi.BAD_RESPONSE)
    /** True when Garud's sign-in for outside programs is switched on, so Claude can connect at all. */
    suspend fun claudeOpen(): Boolean = false
}

/** Names, paths and the words for refusals. Pure. */
object Account {
    const val BUCKET = "flights"
    /** The web page where an account can be deleted without the app (Google Play asks for one). */
    const val WEB_URL = "https://paraglidingatlas-maker.github.io/Garud/account/"

    const val NO_FILE = "no_file"
    const val FILES_LEFT = "files_left"
    const val FULL = "full"
    /** The whole service has no room, though this pilot has. */
    const val SERVICE_FULL = "service_full"
    /** The session is no longer accepted: sign in again. */
    const val AUTH = "auth"
    const val NOT_SIGNED_IN = "not_signed_in"
    const val BAD_CODE = "otp_expired"
    const val EMAIL_LIMIT = "over_email_send_rate_limit"
    const val EMAIL_NOT_ALLOWED = "email_address_not_authorized"
    const val REFUSED = "refused"

    fun flightPath(userId: String, flightId: String) = "$userId/f/$flightId.zip"
    fun settingsPath(userId: String) = "$userId/settings.zip"
    fun flightsFolder(userId: String) = "$userId/f"

    /** A plausible email address, trimmed and in lower case; null when it cannot be one. */
    fun cleanEmail(text: String): String? {
        val e = text.trim().lowercase(java.util.Locale.ROOT)
        return e.takeIf { it.length in 6..254 && Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s.]{2,}$").matches(it) }
    }

    /** The digits of a typed code (spaces and dashes dropped); null unless there are 6 to 10. */
    fun cleanCode(text: String): String? =
        text.filter { it.isDigit() }.takeIf { it.length in 6..10 && text.all { c -> c.isDigit() || c == ' ' || c == '-' } }

    /**
     * The short code in a refusal: Auth answers `{error_code, msg}`, the database `{message}` (our own codes), storage
     * `{statusCode, error, message}` with HTTP 400 whatever went wrong.
     */
    fun errorCode(status: Int, body: String?): String {
        val o = try { JSONObject(body ?: "") } catch (_: Exception) { return if (status == 401) AUTH else "http_$status" }
        val inner = o.optString("statusCode").toIntOrNull()
        val msg = o.optString("message")
        val code = o.optString("error_code").ifEmpty { o.optString("code") }
        return when {
            status == 401 || inner == 401 || code == "PGRST301" || code == "PGRST303" || msg.contains("jwt", ignoreCase = true) -> AUTH
            inner == 404 -> NO_FILE
            inner == 403 -> REFUSED
            inner == 413 -> "too_large"
            inner != null -> "http_$inner"
            o.has("error_code") && code.matches(Regex("^[a-z_]{2,60}$")) -> code
            msg.matches(Regex("^[a-z_]{2,40}$")) -> msg
            else -> "http_$status"
        }
    }

    /** Words for a refusal, in the pilot's terms. */
    fun words(r: LiveResult.Failed): String = when {
        r.code == LiveResult.NOT_SET_UP -> tr("Accounts are not set up in this build.")
        r.offline && r.code != EMAIL_LIMIT -> tr("No signal. Try again when the phone is online.")
        r.code == EMAIL_LIMIT -> tr("Too many codes were asked for just now. Wait a few minutes and try again.")
        r.code == EMAIL_NOT_ALLOWED -> tr("Sign-in by email is not open to every address yet. Garud works without an account.")
        r.code == "over_request_rate_limit" -> tr("Too many tries. Wait a few minutes.")
        r.code == BAD_CODE -> tr("That code is wrong or too old. Check it, or ask for a new one.")
        r.code == "validation_failed" || r.code == "email_address_invalid" -> tr("That email address was not accepted.")
        r.code == "signup_disabled" -> tr("New accounts are closed for now.")
        r.code == AUTH || r.code == NOT_SIGNED_IN -> tr("You were signed out. Sign in again.")
        r.code == FULL -> tr("Your room in the cloud is full.")
        r.code == SERVICE_FULL -> tr("The cloud service is full for now. Your flights stay on the phone.")
        r.code == FILES_LEFT -> tr("Some files could not be removed yet. Try again in a moment.")
        else -> tr("The service refused ({0}).", r.code)
    }

    fun sessionJson(s: Session): String = JSONObject().put("uid", s.userId).put("email", s.email).put("access", s.access)
        .put("refresh", s.refresh).put("exp", s.expiresAtMs).toString()

    fun sessionFrom(text: String?): Session? = try {
        val o = JSONObject(text ?: "")
        val s = Session(o.getString("uid"), o.optString("email"), o.getString("access"), o.getString("refresh"), o.optLong("exp"))
        s.takeIf { isUserId(it.userId) && it.refresh.isNotEmpty() }
    } catch (_: Exception) {
        null
    }

    fun isUserId(s: String) = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$").matches(s)

    /** A session from Auth's answer to verify or refresh; [old] fills what a refresh leaves out. */
    fun sessionFromAuth(body: String, nowMs: Long, old: Session? = null): Session? = try {
        val o = JSONObject(body)
        val user = o.optJSONObject("user")
        val uid = user?.optString("id")?.takeIf { it.isNotEmpty() } ?: old?.userId ?: ""
        val email = user?.optString("email")?.takeIf { it.isNotEmpty() } ?: old?.email ?: ""
        val s = Session(uid, email, o.getString("access_token"), o.getString("refresh_token"),
            nowMs + o.optLong("expires_in", 3600L) * 1000)
        s.takeIf { isUserId(uid) && it.access.isNotEmpty() && it.refresh.isNotEmpty() }
    } catch (_: Exception) {
        null
    }

    fun listFrom(body: String): CloudList {
        val o = JSONObject(body)
        val a = o.optJSONArray("flights") ?: JSONArray()
        val flights = (0 until a.length()).mapNotNull { i ->
            val f = a.optJSONObject(i) ?: return@mapNotNull null
            val id = f.optString("id")
            if (!Backup.validId(id)) null
            else CloudFlight(id, f.optLong("start"), f.optInt("dur"), f.optDouble("dist", 0.0).takeIf { it.isFinite() } ?: 0.0,
                f.optLong("bytes"), f.optString("stamp"), f.optBoolean("removed", false))
        }
        return CloudList(o.optLong("bytes"), o.optLong("max_bytes"), flights)
    }

    fun pagesFrom(body: String): List<AccountPage> {
        val a = JSONArray(body)
        return (0 until a.length()).mapNotNull { i ->
            val p = a.optJSONObject(i) ?: return@mapNotNull null
            val id = p.optString("id")
            if (!LiveIdentity.isValidId(id)) null
            else AccountPage(id, p.optString("site").take(40), p.optString("date").take(40), p.optLong("shared_at"), p.optLong("until"))
        }
    }

    /** "12.3 MB" or "340 KB". */
    fun sizeText(bytes: Long): String = when {
        bytes >= 1024L * 1024 -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        bytes <= 0 -> "0 KB"
        else -> "${(bytes / 1024).coerceAtLeast(1)} KB"
    }
}

/** Supabase Auth, the database functions and Storage over plain HTTPS. No SDK. */
class SupabaseAccountApi(baseUrl: String, private val key: String) : AccountApi {
    private val base = baseUrl.trim().trimEnd('/')

    private class Reply(val status: Int, val text: String)

    override suspend fun sendCode(email: String): LiveResult<Unit> =
        json("POST", "/auth/v1/otp", null, JSONObject().put("email", email).put("create_user", true)) { }

    override suspend fun verify(email: String, code: String): LiveResult<Session> =
        json("POST", "/auth/v1/verify", null, JSONObject().put("type", "email").put("email", email).put("token", code)) {
            Account.sessionFromAuth(it, System.currentTimeMillis()) ?: error("no session")
        }

    override suspend fun refresh(old: Session): LiveResult<Session> {
        val r = json("POST", "/auth/v1/token?grant_type=refresh_token", null, JSONObject().put("refresh_token", old.refresh)) {
            Account.sessionFromAuth(it, System.currentTimeMillis(), old) ?: error("no session")
        }
        // Auth says 400 for a refresh token it no longer knows: that is "sign in again", not a passing fault.
        return if (r is LiveResult.Failed && !r.offline && r.code != SupabaseLiveApi.BAD_RESPONSE) LiveResult.Failed(Account.AUTH) else r
    }

    override suspend fun signOut(access: String): LiveResult<Unit> = json("POST", "/auth/v1/logout?scope=local", access, null) { } // this phone only, not the pilot's other devices

    override suspend fun list(access: String): LiveResult<CloudList> = rpc("cloud_list", access, JSONObject()) { Account.listFrom(it) }

    override suspend fun put(access: String, flight: CloudFlight): LiveResult<Unit> = rpc("cloud_put", access, LiveJson.args(
        "p_flight" to flight.id, "p_start_ms" to flight.startMs, "p_duration_s" to flight.durationS,
        "p_distance_km" to flight.distanceKm, "p_bytes" to flight.bytes, "p_stamp" to flight.stamp)) { }

    override suspend fun markRemoved(access: String, flightId: String): LiveResult<Unit> =
        rpc("cloud_remove", access, LiveJson.args("p_flight" to flightId)) { }

    override suspend fun claimPage(access: String, id: String, token: String): LiveResult<Unit> =
        rpc("claim_flight", access, LiveJson.args("p_id" to id, "p_token" to token)) { }

    override suspend fun myPages(access: String): LiveResult<List<AccountPage>> = rpc("my_flight_pages", access, JSONObject()) { Account.pagesFrom(it) }

    override suspend fun deleteMyPage(access: String, id: String): LiveResult<Unit> =
        rpc("delete_my_flight", access, LiveJson.args("p_id" to id)) { }

    override suspend fun deleteAccount(access: String): LiveResult<Unit> = rpc("delete_my_account", access, JSONObject()) { }

    override suspend fun claudeState(access: String, stamps: Boolean): LiveResult<ClaudeState> =
        rpc("claude_state", access, LiveJson.args("p_stamps" to stamps)) { ClaudeLink.stateFrom(it) }

    override suspend fun claudeSet(access: String, flights: Boolean, body: Boolean, profile: JSONObject?): LiveResult<ClaudeState> =
        rpc("claude_set", access, LiveJson.args("p_flights" to flights, "p_body" to body, "p_profile" to profile)) { ClaudeLink.stateFrom(it) }

    override suspend fun putSummaries(access: String, items: JSONArray): LiveResult<Unit> =
        rpc("cloud_summaries", access, JSONObject().put("p_items", items)) { }

    override suspend fun claudeOpen(): Boolean =
        json("GET", "/.well-known/oauth-authorization-server/auth/v1", null, null) { JSONObject(it).has("authorization_endpoint") }
            .let { it is LiveResult.Ok && it.value }

    override suspend fun removeFiles(access: String, paths: List<String>): LiveResult<Unit> {
        for (part in paths.chunked(100)) {
            val r = json("DELETE", "/storage/v1/object/${Account.BUCKET}", access, JSONObject().put("prefixes", JSONArray(part))) { }
            if (r is LiveResult.Failed) return r
        }
        return LiveResult.Ok(Unit)
    }

    override suspend fun listFiles(access: String, folder: String): LiveResult<List<String>> =
        json("POST", "/storage/v1/object/list/${Account.BUCKET}", access,
            JSONObject().put("prefix", folder.trimEnd('/') + "/").put("limit", 1000).put("offset", 0)) { text ->
            val a = JSONArray(text)
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotEmpty() } }
        }

    override suspend fun upload(access: String, path: String, file: File): LiveResult<Unit> = http {
        val conn = open("POST", "/storage/v1/object/${Account.BUCKET}/${enc(path)}", access)
        conn.setRequestProperty("Content-Type", "application/zip")
        conn.setRequestProperty("x-upsert", "true")
        conn.doOutput = true
        conn.setFixedLengthStreamingMode(file.length())
        file.inputStream().use { input -> conn.outputStream.use { input.copyTo(it, 64 * 1024) } }
        finish(conn) { }
    }

    override suspend fun download(access: String, path: String, to: File): LiveResult<Unit> = http {
        val conn = open("GET", "/storage/v1/object/authenticated/${Account.BUCKET}/${enc(path)}", access)
        val status = conn.responseCode
        if (status in 200..299) {
            to.parentFile?.mkdirs()
            var n = 0L
            conn.inputStream.use { input ->
                to.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val k = input.read(buf)
                        if (k < 0) break
                        n += k
                        if (n > MAX_DOWNLOAD) throw IOException("too large")
                        out.write(buf, 0, k)
                    }
                }
            }
            LiveResult.Ok(Unit)
        } else failed(status, conn.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) })
    }

    private suspend fun <T> rpc(fn: String, access: String, body: JSONObject, parse: (String) -> T) =
        json("POST", "/rest/v1/rpc/$fn", access, body, parse)

    private suspend fun <T> json(method: String, path: String, access: String?, body: JSONObject?, parse: (String) -> T): LiveResult<T> = http {
        val conn = open(method, path, access)
        conn.setRequestProperty("Content-Type", "application/json")
        if (body != null || method != "GET") {
            val bytes = (body ?: JSONObject()).toString().toByteArray(Charsets.UTF_8)
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
        }
        finish(conn, parse)
    }

    private fun open(method: String, path: String, access: String?): HttpURLConnection =
        (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            instanceFollowRedirects = false // the token never follows a redirect
            connectTimeout = SupabaseLiveApi.CONNECT_TIMEOUT_MS
            readTimeout = 60_000
            useCaches = false
            setRequestProperty("apikey", key)
            setRequestProperty("Authorization", tr("Bearer {0}", access ?: key))
            setRequestProperty("Accept", "application/json")
        }

    private fun <T> finish(conn: HttpURLConnection, parse: (String) -> T): LiveResult<T> {
        val status = conn.responseCode
        val text = (if (status in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
        return if (status in 200..299) {
            try { LiveResult.Ok(parse(text)) } catch (_: Exception) { LiveResult.Failed(SupabaseLiveApi.BAD_RESPONSE) }
        } else failed(status, text)
    }

    private fun failed(status: Int, text: String?): LiveResult.Failed {
        val code = Account.errorCode(status, text)
        return LiveResult.Failed(code, offline = LiveJson.retryable(status, code))
    }

    private suspend fun <T> http(block: () -> LiveResult<T>): LiveResult<T> = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (_: IOException) {
            LiveResult.Failed(LiveResult.OFFLINE, offline = true)
        } catch (_: Exception) {
            LiveResult.Failed(SupabaseLiveApi.BAD_RESPONSE)
        }
    }

    private fun enc(path: String) = path.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    companion object {
        /** One flight zip is at most 25 MB in the bucket; a little more is read before giving up. */
        const val MAX_DOWNLOAD = 30L * 1024 * 1024
        /** The largest file the bucket takes. */
        const val MAX_FILE = 25L * 1024 * 1024
    }
}

/** What the Account screen shows. */
data class AccountState(
    val session: Session? = null,
    val wifiOnly: Boolean = true,
    val syncSettings: Boolean = true,
    val lastSyncMs: Long = 0,
    /** The last run's outcome in a line, or "". */
    val note: String = "",
    val cloudFlights: Int = 0, val cloudBytes: Long = 0, val cloudMaxBytes: Long = 0,
    /** Real flights on this phone not in the cloud after the last run (too big, or the cloud was full). */
    val leftOut: Int = 0,
    /** Step 28: the Claude connector's two switches as last set or heard, and its counts. */
    val claude: ClaudeState = ClaudeState()
) {
    val signedIn: Boolean get() = session != null
}

/**
 * The account on this phone: the session, the two switches and what the sync remembers. Kept in the "garud.account"
 * preferences file, which is in no Android backup and not in the export zip, so the tokens stay on this phone.
 */
object AccountStore {
    private const val FILE = "garud.account"
    private const val K_SESSION = "session"
    private const val K_WIFI = "wifiOnly"
    private const val K_SETTINGS = "syncSettings"
    private const val K_LAST = "lastSync"
    private const val K_NOTE = "note"
    private const val K_COUNT = "cloudCount"
    private const val K_BYTES = "cloudBytes"
    private const val K_MAX = "cloudMax"
    private const val K_LEFT = "leftOut"
    private const val K_REMOVE = "remove"
    private const val K_REMOVE_UID = "removeUid"
    private const val K_SEEN = "seen"
    private const val K_CLAIMED = "claimed"
    private const val K_SETTINGS_STAMP = "settingsStamp"
    private const val P_UP = "up."
    private const val K_CLAUDE = "claude"
    private const val K_CLAUDE_BODY = "claudeBody"
    private const val K_CLAUDE_LISTED = "claudeListed"
    private const val K_CLAUDE_HAVE = "claudeHave"

    private val _state = MutableStateFlow(AccountState())
    val state: StateFlow<AccountState> = _state
    @Volatile private var loaded = false

    /** The account service, when the build has the project's URL and key. Tests may set a fake. */
    @Volatile
    var api: AccountApi? = null

    fun install() {
        if (api != null) return
        val url = BuildConfig.SUPABASE_URL
        val key = BuildConfig.SUPABASE_KEY
        if (url.isNotBlank() && key.isNotBlank()) api = SupabaseAccountApi(url, key)
    }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val p = prefs(context)
            _state.value = AccountState(
                session = Account.sessionFrom(p.getString(K_SESSION, null)),
                wifiOnly = p.getBoolean(K_WIFI, true), syncSettings = p.getBoolean(K_SETTINGS, true),
                lastSyncMs = p.getLong(K_LAST, 0), note = p.getString(K_NOTE, "") ?: "",
                cloudFlights = p.getInt(K_COUNT, 0), cloudBytes = p.getLong(K_BYTES, 0), cloudMaxBytes = p.getLong(K_MAX, 0),
                leftOut = p.getInt(K_LEFT, 0),
                claude = ClaudeState(p.getBoolean(K_CLAUDE, false), p.getBoolean(K_CLAUDE_BODY, false), p.getInt(K_CLAUDE_LISTED, 0), p.getInt(K_CLAUDE_HAVE, 0))
            )
            loaded = true
        }
    }

    fun session(context: Context): Session? { load(context); return _state.value.session }

    fun setSession(context: Context, s: Session) {
        load(context)
        val p = prefs(context)
        // Removals kept through a forced sign-out belong to that account only.
        val keptFor = p.getString(K_REMOVE_UID, null)
        val e = p.edit()
        if (keptFor != null && keptFor != s.userId) e.remove(K_REMOVE)
        e.remove(K_REMOVE_UID).putString(K_SESSION, Account.sessionJson(s)).apply()
        _state.value = _state.value.copy(session = s)
    }

    /**
     * Signed out, or the account is gone: the session and everything the sync remembered are forgotten. With
     * [keepRemovals] (the service ended the session, the pilot did not), flights deleted here whose cloud copy is
     * still to be removed stay queued, and are removed if the same account signs in again.
     */
    fun clear(context: Context, note: String = "", keepRemovals: Boolean = false) {
        load(context)
        val p = prefs(context)
        val keep = _state.value
        val removals = if (keepRemovals) pendingRemoval(context) else emptySet()
        val uid = keep.session?.userId
        val e = p.edit().clear().putBoolean(K_WIFI, keep.wifiOnly).putBoolean(K_SETTINGS, keep.syncSettings).putString(K_NOTE, note)
        if (removals.isNotEmpty() && uid != null) e.putStringSet(K_REMOVE, removals).putString(K_REMOVE_UID, uid)
        e.apply()
        _state.value = AccountState(wifiOnly = keep.wifiOnly, syncSettings = keep.syncSettings, note = note)
    }

    fun setWifiOnly(context: Context, on: Boolean) {
        load(context); prefs(context).edit().putBoolean(K_WIFI, on).apply(); _state.value = _state.value.copy(wifiOnly = on)
    }

    /** Step 28: what the server last said about the Claude connector (the stamps are not kept). */
    fun setClaude(context: Context, c: ClaudeState) {
        load(context)
        prefs(context).edit().putBoolean(K_CLAUDE, c.flights).putBoolean(K_CLAUDE_BODY, c.body).putInt(K_CLAUDE_LISTED, c.listed).putInt(K_CLAUDE_HAVE, c.have).apply()
        _state.value = _state.value.copy(claude = c.copy(stamps = null))
    }

    fun setSyncSettings(context: Context, on: Boolean) {
        load(context); prefs(context).edit().putBoolean(K_SETTINGS, on).apply(); _state.value = _state.value.copy(syncSettings = on)
    }

    fun setNote(context: Context, note: String) {
        load(context); prefs(context).edit().putString(K_NOTE, note).apply(); _state.value = _state.value.copy(note = note)
    }

    fun setResult(context: Context, nowMs: Long, note: String, list: CloudList?, leftOut: Int) {
        load(context)
        val s = _state.value
        val n = s.copy(lastSyncMs = nowMs, note = note, leftOut = leftOut,
            cloudFlights = list?.kept?.size ?: s.cloudFlights, cloudBytes = list?.bytes ?: s.cloudBytes,
            cloudMaxBytes = list?.maxBytes ?: s.cloudMaxBytes)
        prefs(context).edit().putLong(K_LAST, nowMs).putString(K_NOTE, note).putInt(K_LEFT, leftOut)
            .putInt(K_COUNT, n.cloudFlights).putLong(K_BYTES, n.cloudBytes).putLong(K_MAX, n.cloudMaxBytes).apply()
        _state.value = n
    }

    // ---------- what the sync remembers ----------

    /** The stamp each flight had when this phone last copied it up (or brought it down). */
    fun uploaded(context: Context): Map<String, String> =
        prefs(context).all.filterKeys { it.startsWith(P_UP) }.mapNotNull { (k, v) -> (v as? String)?.let { k.removePrefix(P_UP) to it } }.toMap()

    fun setUploaded(context: Context, flightId: String, stamp: String) = prefs(context).edit().putString(P_UP + flightId, stamp).apply()

    private fun set(context: Context, key: String): Set<String> = prefs(context).getStringSet(key, emptySet())?.toSet() ?: emptySet()

    @Synchronized
    private fun change(context: Context, key: String, f: (Set<String>) -> Set<String>) {
        prefs(context).edit().putStringSet(key, f(set(context, key))).apply()
    }

    /** Flights deleted on this phone whose cloud copy is still to be removed. */
    fun pendingRemoval(context: Context) = set(context, K_REMOVE)
    fun removalDone(context: Context, flightId: String) {
        change(context, K_REMOVE) { it - flightId }
        prefs(context).edit().remove(P_UP + flightId).apply()
    }

    /** Cloud flights this phone looked at and will not ask for again (the same flight is here under another id, or the zip did not read). */
    fun seen(context: Context) = set(context, K_SEEN)
    fun addSeen(context: Context, flightId: String) = change(context, K_SEEN) { it + flightId }

    /** Flight pages already tied to the account. */
    fun claimed(context: Context) = set(context, K_CLAIMED)
    fun addClaimed(context: Context, pageId: String) = change(context, K_CLAIMED) { it + pageId }

    fun settingsStamp(context: Context): String = prefs(context).getString(K_SETTINGS_STAMP, "") ?: ""
    fun setSettingsStamp(context: Context, stamp: String) = prefs(context).edit().putString(K_SETTINGS_STAMP, stamp).apply()

    /**
     * A flight is being deleted from the logbook ([FlightStore.delete]). Signed in, and not a sample flight: its cloud
     * copy is queued for removal, so it does not come back at the next sync. Returns at once.
     */
    fun onFlightDeleted(context: Context, flightId: String) {
        if (session(context) == null || DemoFlights.isDemo(flightId) || !Backup.validId(flightId)) return
        change(context, K_REMOVE) { it + flightId }
        CloudSync.poke(context)
    }
}
