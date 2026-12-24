package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Wave 3, T1: tour mode (beta). A guide starts a group and sees every pilot in it; a pilot joins with the
 * 6-character code. The pure rules (codes, urgency, distance and bearing, "no update", state changes, the
 * sample group) are in the small objects below; [Tour] keeps the role and group on the phone and talks to
 * [Live.api] off the main thread.
 */
enum class TourRole { NONE, GUIDE, PILOT }

/** What this phone is doing in tour mode, saved in the `garud` preferences. */
data class TourSession(
    val role: TourRole = TourRole.NONE,
    val code: String = "",
    val groupName: String = "",
    /** Guide only: the secret that lets this phone read the whole group. */
    val guideToken: String = "",
    /** Pilot only: the name the guide sees. */
    val pilotName: String = "",
    /** Pilot only: a state chosen after landing that has not reached the service yet. */
    val pending: PilotState? = null,
    /** Pilot only: the last state the service accepted from this phone. */
    val sent: PilotState? = null,
    /** Guide only: phone numbers the guide typed for pilots, by pilot id. Kept on this phone, never sent. */
    val numbers: Map<String, String> = emptyMap()
) {
    val inGroup: Boolean get() = role != TourRole.NONE && code.isNotEmpty()
}

/** Join codes: 6 characters with no 0, O, 1 or I, so they read clearly over a radio. */
object TourCodes {
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LENGTH = 6

    fun generate(random: java.util.Random = SecureRandom()): String =
        String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] })

    /** Upper case, with spaces and dashes dropped ("k7p-2qx" reads as "K7P2QX"). */
    fun normalise(input: String): String = input.uppercase(Locale.ROOT).filter { !it.isWhitespace() && it != '-' }

    fun isValid(code: String): Boolean = code.length == LENGTH && code.all { it in ALPHABET }

    /** The text the guide shares. */
    fun shareText(code: String, groupName: String): String =
        "Join my Garud group" + (if (groupName.isNotBlank()) " \"$groupName\"" else "") + ": $code"
}

/** Distances and directions between two positions, on a round earth (good to a few metres over a valley). */
object TourGeo {
    private const val R = 6_371_000.0

    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
        val dp = p2 - p1; val dl = Math.toRadians(lon2 - lon1)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * R * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    /** Initial bearing from the first point to the second, 0 to 360 degrees from north. */
    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
        val dl = Math.toRadians(lon2 - lon1)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        val b = Math.toDegrees(atan2(y, x))
        return (b + 360.0) % 360.0
    }

    private val POINTS = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

    fun compass(deg: Double): String = POINTS[(((deg % 360 + 360) % 360 + 22.5) / 45).toInt() % 8]

    /** "3.4 km NE" or "650 m SW". */
    fun describe(distanceM: Double, bearingDeg: Double): String {
        val d = if (distanceM < 1000) "${(distanceM / 10).roundToInt() * 10} m"
            else String.format(Locale.US, "%.1f km", distanceM / 1000)
        return "$d ${compass(bearingDeg)}"
    }
}

/** How urgently the guide needs to look at a pilot, most urgent first. */
enum class TourUrgency(val label: String) {
    CRASH("Crash detected"),
    SOS("SOS"),
    NEED_PICKUP("Needs pickup"),
    NO_UPDATE("No update"),
    FLYING("Flying"),
    LANDED_OK("Landed OK"),
    PICKED_UP("Picked up"),
    GROUND("On the ground");

    val alarm: Boolean get() = this == CRASH || this == SOS
}

object TourRules {
    /** A flying pilot with nothing new for this long is shown as "No update". */
    const val STALE_MS = 5 * 60_000L

    /** Flying, and the last position is older than [STALE_MS] (or there has never been one). */
    fun noUpdate(p: LivePilot, nowMs: Long): Boolean =
        p.state == PilotState.FLYING && (p.lastAt == null || nowMs - p.lastAt > STALE_MS)

    fun urgency(p: LivePilot, nowMs: Long): TourUrgency {
        // An alert that is still open wins over the state, in case the two arrive out of step.
        when (p.alert?.kind) {
            AlertKind.CRASH -> return TourUrgency.CRASH
            AlertKind.SOS -> return TourUrgency.SOS
            null -> {}
        }
        return when (p.state) {
            PilotState.CRASH -> TourUrgency.CRASH
            PilotState.SOS -> TourUrgency.SOS
            PilotState.NEED_PICKUP -> TourUrgency.NEED_PICKUP
            PilotState.FLYING -> if (noUpdate(p, nowMs)) TourUrgency.NO_UPDATE else TourUrgency.FLYING
            PilotState.LANDED_OK -> TourUrgency.LANDED_OK
            PilotState.PICKED_UP -> TourUrgency.PICKED_UP
            PilotState.GROUND -> TourUrgency.GROUND
        }
    }

    /** Most urgent first; within a kind the oldest update first (it has waited longest), then by name. */
    fun sortByUrgency(pilots: List<LivePilot>, nowMs: Long): List<LivePilot> =
        pilots.sortedWith(compareBy<LivePilot>({ urgency(it, nowMs).ordinal }, { it.lastAt ?: Long.MIN_VALUE }, { it.name.lowercase(Locale.ROOT) }))

    /** The retrieve list: pilots who need pickup (or raised an alarm), nearest to [lat], [lon] first; unknown positions last. */
    fun retrieveList(pilots: List<LivePilot>, lat: Double?, lon: Double?, nowMs: Long): List<LivePilot> =
        pilots.filter { urgency(it, nowMs).let { u -> u == TourUrgency.NEED_PICKUP || u.alarm } }
            .sortedWith(compareBy({ distanceTo(it, lat, lon) ?: Double.MAX_VALUE }, { it.name.lowercase(Locale.ROOT) }))

    fun distanceTo(p: LivePilot, lat: Double?, lon: Double?): Double? {
        val l = p.last ?: return null
        if (lat == null || lon == null) return null
        return TourGeo.distanceM(lat, lon, l.lat, l.lon)
    }

    /** What the pilot may choose on the after-landing card: not while an alarm is open (cancel it first). */
    fun pilotCanSet(current: PilotState?, target: PilotState): Boolean =
        target in PILOT_CHOICES && current != PilotState.SOS && current != PilotState.CRASH

    val PILOT_CHOICES = setOf(PilotState.LANDED_OK, PilotState.NEED_PICKUP)

    /** The guide marks a pilot picked up once they are on the ground (or were in trouble); not while flying. */
    fun guideCanMarkPickedUp(state: PilotState): Boolean =
        state != PilotState.FLYING && state != PilotState.PICKED_UP

    /** "Need pickup" and alarms are what the guide is told about in the air. */
    fun announces(state: PilotState): Boolean =
        state == PilotState.NEED_PICKUP || state == PilotState.SOS || state == PilotState.CRASH

    /** "12 s ago", "4 min ago", "2 h ago", "No update yet". */
    fun age(lastAt: Long?, nowMs: Long): String {
        if (lastAt == null) return "No update yet"
        val s = ((nowMs - lastAt) / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> "$s s ago"
            s < 3600 -> "${s / 60} min ago"
            else -> "${s / 3600} h ago"
        }
    }
}

/**
 * Finds what is new between one poll of the group and the next, for the guide in the air (`TourWatch`):
 * a pilot whose state becomes need pickup, SOS or crash, or who has a new alert. Each is said once; a pilot
 * who goes back to flying or OK and then into trouble again is said again.
 */
class TourAlertTracker {
    private val told = HashMap<String, String>()

    data class Line(val pilotId: String, val text: String, val alarm: Boolean)

    fun update(group: LiveGroup): List<Line> {
        val out = ArrayList<Line>()
        for (p in group.pilots) {
            val al = p.alert
            val kind = al?.kind
            val tag = when {
                al != null -> "alert:${al.kind.wire}:${al.id ?: al.t}"
                TourRules.announces(p.state) -> "state:${p.state.wire}"
                else -> null
            }
            if (tag == null) { told.remove(p.id); continue }
            if (told[p.id] == tag) continue
            told[p.id] = tag
            val name = p.name.ifBlank { "A pilot" }
            val what = when {
                kind == AlertKind.CRASH || (kind == null && p.state == PilotState.CRASH) -> "crash detected"
                kind == AlertKind.SOS || (kind == null && p.state == PilotState.SOS) -> "SOS"
                else -> "needs pickup"
            }
            val alarm = what != "needs pickup"
            out.add(Line(p.id, (if (alarm) "Alert: " else "Tour: ") + "$name, $what", alarm))
        }
        val ids = group.pilots.map { it.id }.toSet()
        told.keys.retainAll(ids)
        return out
    }
}

/**
 * The sample group for demo mode with no live service: four invented pilots over the Kerio Valley, Kenya,
 * moving with the clock so the guide view can be checked without anyone flying. Ids start with "sample-".
 */
object TourSample {
    const val NAME = "Sample group: Kerio Valley"
    const val ID_PREFIX = "sample-"

    /** Take-off on the Elgeyo escarpment above the valley, near Iten. */
    const val LAUNCH_LAT = 0.6705
    const val LAUNCH_LON = 35.5085

    fun isSample(id: String) = id.startsWith(ID_PREFIX)

    private fun at(lat: Double, lon: Double, northM: Double, eastM: Double): Pair<Double, Double> =
        (lat + northM / 111_200.0) to (lon + eastM / (111_200.0 * cos(Math.toRadians(lat))))

    fun group(nowMs: Long, overrides: Map<String, PilotState> = emptyMap()): LiveGroup {
        val t = nowMs / 1000.0
        val pilots = ArrayList<LivePilot>()

        // 1. Circling in a thermal 3 km out over the valley: 50 m radius, one turn every 30 s (about 10 m/s), climbing and drifting.
        run {
            val a = 2 * PI * (t % 30.0) / 30.0
            val drift = (t % 1200.0) * 1.5
            val (lat, lon) = at(LAUNCH_LAT, LAUNCH_LON, 50 * cos(a) - 400 + drift * 0.2, 3000 + 50 * sin(a) + drift)
            val climbPhase = (t % 1200.0) / 1200.0
            pilots += LivePilot("${ID_PREFIX}1", "Amani (sample)", PilotState.FLYING, 74, nowMs - 8_000,
                LivePoint(nowMs - 8_000, lat, lon, 2450.0 + 900 * climbPhase, 1.8 + 0.6 * sin(a), 9.0), null)
        }
        // 2. Gliding north along the escarpment and back, 10 km legs at 10 m/s.
        run {
            val leg = 1000.0
            val s = t % (2 * leg)
            val north = if (s < leg) s * 10 else (2 * leg - s) * 10
            val (lat, lon) = at(LAUNCH_LAT, LAUNCH_LON, north - 2000, 1200.0)
            pilots += LivePilot("${ID_PREFIX}2", "Wanjiru (sample)", PilotState.FLYING, 58, nowMs - 20_000,
                LivePoint(nowMs - 20_000, lat, lon, 2700.0 - 200 * sin(2 * PI * s / (2 * leg)), -1.1, 10.0), null)
        }
        // 3. Landed on the valley floor and asking to be picked up, walking slowly towards the road.
        run {
            val walk = (t % 3600.0) * 0.8
            val (lat, lon) = at(LAUNCH_LAT, LAUNCH_LON, -3500 + walk * 0.3, 8500 - walk * 0.2)
            pilots += LivePilot("${ID_PREFIX}3", "Tom (sample)", PilotState.NEED_PICKUP, 41, nowMs - 45_000,
                LivePoint(nowMs - 45_000, lat, lon, 1010.0, 0.0, 0.8), null)
        }
        // 4. Landed OK near the take-off road.
        run {
            val (lat, lon) = at(LAUNCH_LAT, LAUNCH_LON, -600.0, 2200.0)
            pilots += LivePilot("${ID_PREFIX}4", "Leila (sample)", PilotState.LANDED_OK, 88, nowMs - 3 * 60_000,
                LivePoint(nowMs - 3 * 60_000, lat, lon, 1250.0, 0.0, 0.0), null)
        }
        return LiveGroup(NAME, pilots.map { p -> overrides[p.id]?.let { p.copy(state = it) } ?: p })
    }
}

// Wave 3, T1: replace with LiveIdentity / Prefs.pilotName at merge.
/** This phone's live track id and write token, made once and kept in the `garud` preferences. */
object TourIdentity {
    private const val ID_CHARS = "abcdefghijklmnopqrstuvwxyz0123456789"
    private const val TOKEN_CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    const val KEY_ID = "live.id"
    const val KEY_TOKEN = "live.token"

    fun random(chars: String, n: Int, r: java.util.Random = SecureRandom()) = String(CharArray(n) { chars[r.nextInt(chars.length)] })

    fun newId(r: java.util.Random = SecureRandom()) = random(ID_CHARS, 12, r)
    fun newToken(r: java.util.Random = SecureRandom()) = random(TOKEN_CHARS, 32, r)

    @Synchronized
    fun get(context: Context): Pair<String, String> {
        val p = context.getSharedPreferences("garud", Context.MODE_PRIVATE)
        var id = p.getString(KEY_ID, null)
        var token = p.getString(KEY_TOKEN, null)
        if (id.isNullOrEmpty() || token.isNullOrEmpty()) {
            id = newId(); token = newToken()
            p.edit().putString(KEY_ID, id).putString(KEY_TOKEN, token).apply()
        }
        return id to token
    }

    suspend fun ensureRegistered(context: Context, api: LiveApi, name: String): LiveResult<Unit> {
        val (id, token) = get(context)
        return api.registerTrack(id, token, name)
    }
}

/** The outcome of a tour action, for the screen to show. */
sealed interface TourOutcome {
    data object Done : TourOutcome
    data class Problem(val text: String) : TourOutcome
}

/**
 * Tour mode on this phone: the role and group, kept in the `garud` preferences, and the calls to the live
 * service. Every call runs on [Dispatchers.IO]; nothing here blocks the main thread.
 */
object Tour {
    private const val KEY = "tour.session"
    /** Offline retries for a pilot's state and an SOS: every 30 s for 30 minutes. */
    const val RETRY_MS = 30_000L
    const val RETRY_FOR_MS = 30 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(TourSession())
    val state: StateFlow<TourSession> = _state
    @Volatile private var loaded = false
    private var sending: Job? = null

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("garud", Context.MODE_PRIVATE)

    /** Reads the saved session once; safe to call from anywhere. Resumes a state that had not been sent. */
    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _state.value = decode(prefs(context).getString(KEY, null))
            loaded = true
        }
        if (_state.value.pending != null) resend(context.applicationContext)
    }

    /** True while this phone is a pilot in a group: live tracking then stays on for every flight. */
    fun forcesLiveTracking(context: Context): Boolean {
        ensureLoaded(context)
        val s = _state.value
        return s.role == TourRole.PILOT && s.inGroup
    }

    @Synchronized
    private fun save(context: Context, s: TourSession) {
        _state.value = s
        prefs(context).edit().putString(KEY, encode(s)).apply()
    }

    private fun problem(r: LiveResult.Failed): TourOutcome.Problem = TourOutcome.Problem(
        when {
            r.offline -> "No signal. Try again when the phone is online."
            r.code == LiveResult.NO_GROUP -> "No group with that code. Check it with the guide."
            r.code == LiveResult.BAD_TOKEN -> "The service did not accept this phone. Leave and join again."
            else -> "The service said no (${r.code}). Try again."
        }
    )

    /** Starts a group as guide; a new code is tried if one is taken. */
    suspend fun startGroup(context: Context, api: LiveApi, name: String): TourOutcome {
        ensureLoaded(context)
        val token = TourIdentity.newToken()
        repeat(5) {
            val code = TourCodes.generate()
            when (val r = api.createGroup(code, token, name.trim().ifBlank { "Tour group" })) {
                is LiveResult.Ok -> {
                    save(context, TourSession(TourRole.GUIDE, code, name.trim().ifBlank { "Tour group" }, token, numbers = _state.value.numbers))
                    return TourOutcome.Done
                }
                is LiveResult.Failed -> if (r.code != LiveResult.CODE_TAKEN) return problem(r)
            }
        }
        return TourOutcome.Problem("Could not make a free code. Try again.")
    }

    /** Joins a group as pilot: registers this phone's track, then joins. */
    suspend fun joinGroup(context: Context, api: LiveApi, rawCode: String, pilotName: String): TourOutcome {
        ensureLoaded(context)
        val code = TourCodes.normalise(rawCode)
        if (!TourCodes.isValid(code)) return TourOutcome.Problem("A code has 6 letters and numbers, for example K7P2QX.")
        if (pilotName.isBlank()) return TourOutcome.Problem("Type your name, so the guide knows who you are.")
        val reg = TourIdentity.ensureRegistered(context, api, pilotName.trim())
        if (reg is LiveResult.Failed) return problem(reg)
        val (id, token) = TourIdentity.get(context)
        return when (val r = api.joinGroup(code, id, token)) {
            is LiveResult.Ok -> {
                save(context, TourSession(TourRole.PILOT, code, r.value, pilotName = pilotName.trim()))
                TourOutcome.Done
            }
            is LiveResult.Failed -> problem(r)
        }
    }

    /** Pilot: leaves the group. Left on this phone even without signal; the service is told when it can be. */
    suspend fun leave(context: Context, api: LiveApi?) {
        ensureLoaded(context)
        val name = _state.value.pilotName
        sending?.cancel()
        save(context, TourSession(pilotName = name))
        if (api != null) {
            val (id, token) = TourIdentity.get(context)
            api.leaveGroup(id, token)
        }
    }

    /** Guide: ends the group on the service, then forgets it here. */
    suspend fun endGroup(context: Context, api: LiveApi?): TourOutcome {
        ensureLoaded(context)
        val s = _state.value
        if (api != null && s.role == TourRole.GUIDE) {
            val r = api.deleteGroup(s.code, s.guideToken)
            if (r is LiveResult.Failed && r.offline) return problem(r)
        }
        save(context, TourSession(numbers = s.numbers))
        return TourOutcome.Done
    }

    /** Guide: a phone number for a pilot, kept on this phone only. Blank removes it. */
    fun setNumber(context: Context, pilotId: String, number: String?) {
        ensureLoaded(context)
        val s = _state.value
        val m = s.numbers.toMutableMap()
        val clean = number?.let { Sos.cleanNumber(it) }
        if (clean == null) m.remove(pilotId) else m[pilotId] = clean
        save(context, s.copy(numbers = m))
    }

    /** Pilot: "Landed OK" or "Need pickup". Saved first, then sent, and retried quietly while there is no signal. */
    fun setOwnState(context: Context, state: PilotState) {
        ensureLoaded(context)
        val s = _state.value
        if (s.role != TourRole.PILOT || !TourRules.pilotCanSet(null, state)) return
        save(context, s.copy(pending = state))
        resend(context.applicationContext)
    }

    @Synchronized
    private fun resend(app: Context) {
        sending?.cancel()
        sending = scope.launch {
            val until = System.currentTimeMillis() + RETRY_FOR_MS
            while (true) {
                val s = _state.value
                val want = s.pending ?: return@launch
                val api = Live.api ?: return@launch
                val (id, token) = TourIdentity.get(app)
                when (val r = api.setState(id, token, want)) {
                    is LiveResult.Ok -> {
                        synchronized(this@Tour) {
                            val now = _state.value
                            if (now.pending == want) save(app, now.copy(pending = null, sent = want))
                        }
                        return@launch
                    }
                    is LiveResult.Failed -> if (!r.offline || System.currentTimeMillis() > until) {
                        if (!r.offline) synchronized(this@Tour) { save(app, _state.value.copy(pending = null)) }
                        return@launch
                    }
                }
                delay(RETRY_MS)
            }
        }
    }

    /**
     * Raises an alert on this phone's track (SOS from the SOS card). Retried every 30 s for 30 minutes while
     * offline. Runs in the background: the caller never waits for it.
     */
    fun raiseAlert(context: Context, kind: AlertKind, lat: Double?, lon: Double?, alt: Double?) {
        val app = context.applicationContext
        val api = Live.api ?: return
        scope.launch {
            val (id, token) = TourIdentity.get(app)
            val until = System.currentTimeMillis() + RETRY_FOR_MS
            while (true) {
                val r = api.raiseAlert(id, token, kind, lat, lon, alt)
                if (r is LiveResult.Ok || (r is LiveResult.Failed && !r.offline) || System.currentTimeMillis() > until) return@launch
                delay(RETRY_MS)
            }
        }
    }

    // ---------- storage ----------

    fun encode(s: TourSession): String = JSONObject().apply {
        put("role", s.role.name)
        put("code", s.code)
        put("groupName", s.groupName)
        put("guideToken", s.guideToken)
        put("pilotName", s.pilotName)
        s.pending?.let { put("pending", it.wire) }
        s.sent?.let { put("sent", it.wire) }
        put("numbers", JSONObject().apply { s.numbers.forEach { (k, v) -> put(k, v) } })
    }.toString()

    fun decode(json: String?): TourSession {
        if (json.isNullOrBlank()) return TourSession()
        return try {
            val o = JSONObject(json)
            val nums = o.optJSONObject("numbers")
            TourSession(
                role = TourRole.entries.firstOrNull { it.name == o.optString("role") } ?: TourRole.NONE,
                code = o.optString("code"),
                groupName = o.optString("groupName"),
                guideToken = o.optString("guideToken"),
                pilotName = o.optString("pilotName"),
                pending = o.optString("pending").takeIf { it.isNotEmpty() }?.let { PilotState.fromWire(it) },
                sent = o.optString("sent").takeIf { it.isNotEmpty() }?.let { PilotState.fromWire(it) },
                numbers = nums?.keys()?.asSequence()?.associateWith { nums.optString(it) } ?: emptyMap()
            )
        } catch (_: Exception) { TourSession() }
    }
}
