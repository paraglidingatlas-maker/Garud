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
import java.util.Locale
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import com.paraglidingatlas.garud.l10n.tr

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

/**
 * G0, E5: the tour group a flight was flown with, kept in its tour.json. [sample]: the invented sample group, which
 * never counts for anything.
 */
data class TourTag(val code: String, val groupName: String, val role: TourRole, val sample: Boolean)

object TourTags {
    /** The tag for a session in a group, or null. */
    fun of(s: TourSession): TourTag? = if (!s.inGroup) null else
        TourTag(s.code, s.groupName, s.role, sample = s.groupName == TourSample.NAME || TourSample.isSample(s.code))

    /** The tag for this phone's session now, or null. Reads the saved session once. */
    fun current(context: Context): TourTag? = runCatching { Tour.ensureLoaded(context); of(Tour.state.value) }.getOrNull()

    fun encode(t: TourTag): String = JSONObject().put("version", 1).put("code", t.code).put("groupName", t.groupName)
        .put("role", t.role.name).put("sample", t.sample).toString()

    fun decode(text: String): TourTag? = runCatching {
        val o = JSONObject(text)
        val role = TourRole.entries.firstOrNull { it.name == o.optString("role") } ?: TourRole.NONE
        TourTag(o.optString("code"), o.optString("groupName"), role, o.optBoolean("sample", false))
            .takeIf { it.code.isNotEmpty() && role != TourRole.NONE }
    }.getOrNull()
}

/** Join codes: 6 characters with no 0, O, 1 or I, so they read clearly over a radio. */
object TourCodes {
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LENGTH = 6

    fun generate(random: java.util.Random = java.security.SecureRandom()): String =
        String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] })

    /** Upper case, with spaces and dashes dropped ("k7p-2qx" reads as "K7P2QX"). */
    fun normalise(input: String): String = input.uppercase(Locale.ROOT).filter { !it.isWhitespace() && it != '-' }

    fun isValid(code: String): Boolean = code.length == LENGTH && code.all { it in ALPHABET }

    /** The text the guide shares. */
    fun shareText(code: String, groupName: String): String =
        tr("Join my Garud group") + (if (groupName.isNotBlank()) " \"$groupName\"" else "") + ": $code"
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
    CRASH(tr("Crash detected")),
    SOS("SOS"),
    NEED_PICKUP(tr("Needs pickup")),
    NO_UPDATE(tr("No update")),
    FLYING(tr("Flying")),
    LANDED_OK(tr("Landed OK")),
    PICKED_UP(tr("Picked up")),
    GROUND(tr("On the ground"));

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
        if (lastAt == null) return tr("No update yet")
        val s = ((nowMs - lastAt) / 1000).coerceAtLeast(0)
        return when {
            s < 60 -> tr("{0} s ago", s)
            s < 3600 -> tr("{0} min ago", s / 60)
            else -> tr("{0} h ago", s / 3600)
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
                kind == AlertKind.CRASH || (kind == null && p.state == PilotState.CRASH) -> tr("crash detected")
                kind == AlertKind.SOS || (kind == null && p.state == PilotState.SOS) -> "SOS"
                else -> tr("needs pickup")
            }
            val alarm = what != tr("needs pickup")
            out.add(Line(p.id, (if (alarm) tr("Alert: ") else tr("Tour: ")) + "$name, $what", alarm))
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
    val NAME: String get() = tr("Sample group: Kerio Valley")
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
            pilots += LivePilot("${ID_PREFIX}1", tr("Amani (sample)"), PilotState.FLYING, 74, nowMs - 8_000,
                LivePoint(nowMs - 8_000, lat, lon, 2450.0 + 900 * climbPhase, 1.8 + 0.6 * sin(a), 9.0), null)
        }
        // 2. Gliding north along the escarpment and back, 10 km legs at 10 m/s.
        run {
            val leg = 1000.0
            val s = t % (2 * leg)
            val north = if (s < leg) s * 10 else (2 * leg - s) * 10
            val (lat, lon) = at(LAUNCH_LAT, LAUNCH_LON, north - 2000, 1200.0)
            pilots += LivePilot("${ID_PREFIX}2", tr("Wanjiru (sample)"), PilotState.FLYING, 58, nowMs - 20_000,
                LivePoint(nowMs - 20_000, lat, lon, 2700.0 - 200 * sin(2 * PI * s / (2 * leg)), -1.1, 10.0), null)
        }
        // 3. Landed on the valley floor and asking to be picked up, walking slowly towards the road.
        run {
            val walk = (t % 3600.0) * 0.8
            val (lat, lon) = at(LAUNCH_LAT, LAUNCH_LON, -3500 + walk * 0.3, 8500 - walk * 0.2)
            pilots += LivePilot("${ID_PREFIX}3", tr("Tom (sample)"), PilotState.NEED_PICKUP, 41, nowMs - 45_000,
                LivePoint(nowMs - 45_000, lat, lon, 1010.0, 0.0, 0.8), null)
        }
        // 4. Landed OK near the take-off road.
        run {
            val (lat, lon) = at(LAUNCH_LAT, LAUNCH_LON, -600.0, 2200.0)
            pilots += LivePilot("${ID_PREFIX}4", tr("Leila (sample)"), PilotState.LANDED_OK, 88, nowMs - 3 * 60_000,
                LivePoint(nowMs - 3 * 60_000, lat, lon, 1250.0, 0.0, 0.0), null)
        }
        // Wave 8, 8.3: what the sample pilots show the guide.
        return LiveGroup(NAME, pilots.map { p ->
            (overrides[p.id]?.let { p.copy(state = it) } ?: p).copy(ready = SampleSchool.ready(p.id, nowMs),
                flights = SampleSchool.flightCount(p.id), signed = SampleSchool.signedCount(p.id))
        })
    }
}

/**
 * Which pilot names the guide map draws: the selected pilot always, then each dot in list order whose
 * position is at least [minGapPx] from every dot already labelled, so close pilots' names never overlap.
 */
object TourLabels {
    data class Dot(val id: String, val x: Float, val y: Float)

    fun pick(dots: List<Dot>, selected: String?, minGapPx: Float): Set<String> {
        val out = LinkedHashSet<String>()
        val placed = ArrayList<Dot>()
        val order = dots.filter { it.id == selected } + dots.filter { it.id != selected }
        val gap2 = minGapPx * minGapPx
        for (d in order) {
            if (placed.all { (it.x - d.x) * (it.x - d.x) + (it.y - d.y) * (it.y - d.y) >= gap2 }) {
                out += d.id; placed += d
            }
        }
        return out
    }
}

/** This phone's live track, shared with live tracking (S2) and crash alerts (S3): one identity per phone. */
object TourIdentity {
    fun get(context: Context): Pair<String, String> = LiveIdentity.get(context).let { it.id to it.token }

    suspend fun ensureRegistered(context: Context, api: LiveApi, name: String): LiveResult<Unit> =
        LiveIdentity.ensureRegistered(context, api, name)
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
    /** A "leave" the service has not heard yet (no signal when the pilot left): `id:token` of the track. */
    private const val KEY_LEAVE = "tour.leavePending"
    /** Offline retries for a pilot's state and an SOS: every 30 s for 30 minutes. */
    const val RETRY_MS = 30_000L
    const val RETRY_FOR_MS = 30 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(TourSession())
    val state: StateFlow<TourSession> = _state
    @Volatile private var loaded = false
    private var sending: Job? = null
    private var leaving: Job? = null
    private var raising: Job? = null
    private var rejoining: Job? = null

    // Wave 5, R6: kept out of the "garud" file, which Android backs up; moved there once by [LiveStatePrefs].
    private fun prefs(c: Context) = LiveStatePrefs.of(c)

    /** Reads the saved session once; safe to call from anywhere. Resumes a state that had not been sent. */
    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _state.value = decode(prefs(context).getString(KEY, null))
            loaded = true
        }
        if (_state.value.pending != null) resend(context.applicationContext)
        if (prefs(context).contains(KEY_LEAVE)) Live.api?.let { sendLeave(context.applicationContext, it) }
    }

    /** The name this phone's track goes by: the same as live tracking uses, so the two never rename it back and forth. */
    private fun trackName(): String =
        Settings.state.value.pilotName.trim().ifBlank { _state.value.pilotName.trim() }.ifBlank { tr("Pilot") }.take(40)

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
            r.offline -> tr("No signal. Try again when the phone is online.")
            r.code == LiveResult.NO_GROUP -> tr("No group with that code. Check it with the guide.")
            r.code == LiveResult.BAD_TOKEN -> tr("The service did not accept this phone. Leave and join again.")
            else -> tr("The service said no ({0}). Try again.", r.code)
        }
    )

    /** Starts a group as guide; a new code is tried if one is taken. */
    suspend fun startGroup(context: Context, api: LiveApi, name: String): TourOutcome {
        ensureLoaded(context)
        val token = LiveIdentity.newToken()
        repeat(5) {
            val code = TourCodes.generate()
            when (val r = api.createGroup(code, token, name.trim().ifBlank { tr("Tour group") })) {
                is LiveResult.Ok -> {
                    save(context, TourSession(TourRole.GUIDE, code, name.trim().ifBlank { tr("Tour group") }, token, numbers = _state.value.numbers))
                    return TourOutcome.Done
                }
                is LiveResult.Failed -> if (r.code != LiveResult.CODE_TAKEN) return problem(r)
            }
        }
        return TourOutcome.Problem(tr("Could not make a free code. Try again."))
    }

    /** Joins a group as pilot: registers this phone's track, then joins. */
    suspend fun joinGroup(context: Context, api: LiveApi, rawCode: String, pilotName: String): TourOutcome {
        ensureLoaded(context)
        val code = TourCodes.normalise(rawCode)
        // A leave still waiting for signal must not land after this join and drop the pilot from the new group.
        synchronized(this) { leaving?.cancel(); leaving = null; prefs(context).edit().remove(KEY_LEAVE).apply() }
        if (!TourCodes.isValid(code)) return TourOutcome.Problem(tr("A code has 6 letters and numbers, for example K7P2QX."))
        if (pilotName.isBlank()) return TourOutcome.Problem(tr("Type your name, so the guide knows who you are."))
        if (pilotName.isNotBlank()) Settings.update(context) { it.copy(pilotName = pilotName.trim().take(40)) } // Wave 3: one pilot name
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

    /**
     * Pilot: leaves the group. Left on this phone at once, even without signal; the leave is saved and sent when
     * it can be, retried every 30 s for 30 minutes and again at the next app start.
     */
    suspend fun leave(context: Context, api: LiveApi?) {
        ensureLoaded(context)
        val name = _state.value.pilotName
        sending?.cancel()
        rejoining?.cancel()
        save(context, TourSession(pilotName = name))
        // Wave 8, 8.3: the service drops what the pilot showed this group; the choices start again in the next one.
        SchoolStore.update(context) { it.forGroup("", "") }
        if (api != null) {
            prefs(context).edit().putBoolean(KEY_LEAVE, true).apply()
            sendLeave(context.applicationContext, api)
        }
    }

    @Synchronized
    private fun sendLeave(app: Context, api: LiveApi) {
        leaving?.cancel()
        leaving = scope.launch {
            val until = System.currentTimeMillis() + RETRY_FOR_MS
            while (true) {
                if (!prefs(app).contains(KEY_LEAVE)) return@launch
                val (id, token) = TourIdentity.get(app)
                val r = try { api.leaveGroup(id, token) } catch (_: Exception) { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
                if (r.ok || (r is LiveResult.Failed && !r.offline)) {
                    synchronized(this@Tour) { prefs(app).edit().remove(KEY_LEAVE).apply() }
                    return@launch
                }
                if (System.currentTimeMillis() > until) return@launch // tried again at the next app start
                delay(RETRY_MS)
            }
        }
    }

    /** True while a leave is waiting for signal. */
    fun leavePending(context: Context): Boolean = prefs(context).contains(KEY_LEAVE)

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

    /**
     * Pilot: "Landed OK" or "Need pickup". Saved first, then sent, and retried quietly while there is no signal.
     * Not while a crash or SOS alert of this phone is open ([alarmOpen], or [OpenAlerts]): that is cancelled first,
     * so the guide is never told "Landed OK" over an open alarm. False when it was not set.
     */
    fun setOwnState(context: Context, state: PilotState, alarmOpen: Boolean = false): Boolean {
        ensureLoaded(context)
        val s = _state.value
        if (s.role != TourRole.PILOT) return false
        if (!TourRules.pilotCanSet(openAlarm(context, alarmOpen), state)) return false
        save(context, s.copy(pending = state))
        resend(context.applicationContext)
        return true
    }

    /** SOS or CRASH while an alert of this phone is (or may be) open; null otherwise. */
    fun openAlarm(context: Context, alarmOpen: Boolean = false): PilotState? {
        OpenAlerts.ensureLoaded(context)
        val open = OpenAlerts.state.value
        return when {
            AlertKind.CRASH in open || alarmOpen -> PilotState.CRASH
            AlertKind.SOS in open -> PilotState.SOS
            else -> null
        }
    }

    /**
     * At the start of each recording: what the pilot chose after the last landing no longer holds, so it is
     * dropped (the live feed sends `flying` from take-off).
     */
    fun onRecordingStart(context: Context) {
        ensureLoaded(context)
        synchronized(this) {
            sending?.cancel(); sending = null
            val s = _state.value
            if (s.sent != null || s.pending != null) save(context, s.copy(sent = null, pending = null))
        }
    }

    /**
     * The phone's track id changed (a new link was made; `LiveIdentity.onNewIdentity`, wired by the lead).
     * A pilot joins the saved group again with the new track, in the background, retried while offline. A guide's
     * group is held by the guide token, not the track, so nothing changes for a guide.
     */
    fun onIdentityChanged(context: Context) {
        ensureLoaded(context)
        val s = _state.value
        if (s.role != TourRole.PILOT || !s.inGroup) return
        val api = Live.api ?: return
        val app = context.applicationContext
        synchronized(this) {
            rejoining?.cancel()
            rejoining = scope.launch {
                val until = System.currentTimeMillis() + RETRY_FOR_MS
                while (true) {
                    val now = _state.value
                    if (now.role != TourRole.PILOT || now.code != s.code) return@launch
                    val reg = TourIdentity.ensureRegistered(app, api, trackName())
                    val r: LiveResult<String> = if (reg is LiveResult.Failed) reg else {
                        val (id, token) = TourIdentity.get(app)
                        api.joinGroup(s.code, id, token)
                    }
                    if (r is LiveResult.Ok) return@launch
                    if (r is LiveResult.Failed && !r.offline) return@launch // e.g. the group ended
                    if (System.currentTimeMillis() > until) return@launch
                    delay(RETRY_MS)
                }
            }
        }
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
        ensureLoaded(app)
        OpenAlerts.stopCancelling() // an older clean-up must not close this new alert
        // Saved before sending: an answer lost on the way still leaves an alert to cancel.
        OpenAlerts.mark(app, kind, OpenAlerts.state.value[kind] ?: OpenAlerts.UNKNOWN)
        synchronized(this) {
            raising?.cancel()
            raising = scope.launch {
                val until = System.currentTimeMillis() + RETRY_FOR_MS
                while (true) {
                    // Review fix 7: a track that the service does not know yet is registered first (no link shared).
                    val reg = try { TourIdentity.ensureRegistered(app, api, trackName()) } catch (_: Exception) { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
                    val r: LiveResult<Long> = if (reg is LiveResult.Failed) reg else {
                        val (id, token) = TourIdentity.get(app)
                        try { api.raiseAlert(id, token, kind, lat, lon, alt) } catch (_: Exception) { LiveResult.Failed(LiveResult.OFFLINE, offline = true) }
                    }
                    if (r is LiveResult.Ok) { OpenAlerts.mark(app, kind, r.value); return@launch }
                    if (r is LiveResult.Failed && !r.offline) { OpenAlerts.clear(app, kind); return@launch }
                    if (System.currentTimeMillis() > until) return@launch // left marked: closed at the next recording
                    delay(RETRY_MS)
                }
            }
        }
    }

    /**
     * "I'm OK: cancel the alert" on the SOS card and the Tour screen: stops an SOS still being sent and closes
     * every alert this phone left open, retried while offline. [onDone] gets true once the service confirmed.
     */
    fun cancelAlerts(context: Context, onDone: (Boolean) -> Unit = {}) {
        val app = context.applicationContext
        synchronized(this) { raising?.cancel(); raising = null }
        OpenAlerts.cancelAll(app, Live.api, onDone)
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
