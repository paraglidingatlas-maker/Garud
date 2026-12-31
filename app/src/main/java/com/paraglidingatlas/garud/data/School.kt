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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 8, 8.3: the guide and school dashboard. A pilot in a tour group may show the guide their flights and
 * today's readiness check; the guide writes comments pinned to a moment of a flight and signs skills off. All of
 * it lives with the group on the live service (`backend/supabase/schema.sql`, "8.3") and goes when the pilot leaves
 * or the group ends; what the guide wrote is kept on the pilot's phone ([SchoolStore]).
 *
 * Nothing is sent unless the pilot switched it on for this group, and never while recording or armed.
 */

/** A guide's comment on a flight. [tS]: seconds from the flight's start, or null for the flight as a whole. */
data class GuideNote(val id: Long, val tS: Int?, val text: String, val atMs: Long)

/** A skill the guide signed off. [skill] is a [LicenceSkill] id. [group]: the group's name, kept on the pilot's phone. */
data class SignOff(val skill: String, val note: String, val by: String, val atMs: Long, val group: String = "")

/** A pilot's readiness check as the guide sees it. */
data class PilotReady(val score: Int?, val focus: String, val atMs: Long)

/** One shared flight in the guide's list of a pilot (no track). */
data class SharedFlightRow(
    val id: Long, val fid: String, val startMs: Long, val durS: Long, val distKm: Double, val maxAltM: Int,
    val site: String, val date: String, val pulse: Boolean, val notes: Int, val sample: Boolean = false
)

data class PilotCard(val flights: List<SharedFlightRow>, val signoffs: List<SignOff>)

/** A shared flight with its track, as the guide reviews it. Lists are all the same length. */
class SharedFlight(
    val id: Long, val fid: String, val site: String, val date: String, val startMs: Long, val durS: Long,
    val distKm: Double, val maxAltM: Int, val maxClimb: Double, val sample: Boolean,
    /** Seconds from the start. */
    val t: List<Int>, val lat: List<Double>, val lon: List<Double>, val alt: List<Int>,
    /** Climb in m/s. */
    val climb: List<Double>,
    /** Pulse level 0 to 100 against the pilot's own calm pulse, -1 where there was none; null with no pulse at all. */
    val pulse: List<Int>?,
    val notes: List<GuideNote>
)

/** What the service holds for this pilot in the group: the guide's comments by flight id, and sign-offs. */
data class MyGroup(val code: String?, val notes: Map<String, List<GuideNote>>, val signoffs: List<SignOff>)

/** The service calls of the dashboard. [SupabaseLiveApi] is the real one; the sample group uses [SampleSchool]. */
interface SchoolApi {
    suspend fun groupShareFlight(id: String, token: String, fid: String, flight: JSONObject): LiveResult<Unit>
    /** [fid] null takes every flight back. */
    suspend fun groupUnshareFlight(id: String, token: String, fid: String?): LiveResult<Unit>
    /** [ready] null takes it back. */
    suspend fun groupSetReady(id: String, token: String, ready: PilotReady?): LiveResult<Unit>
    suspend fun groupMy(id: String, token: String): LiveResult<MyGroup>

    suspend fun groupPilot(code: String, guideToken: String, pilotId: String): LiveResult<PilotCard>
    suspend fun groupFlight(code: String, guideToken: String, flightId: Long): LiveResult<SharedFlight>
    suspend fun groupAddNote(code: String, guideToken: String, flightId: Long, tS: Int?, text: String): LiveResult<Long>
    suspend fun groupDeleteNote(code: String, guideToken: String, noteId: Long): LiveResult<Unit>
    suspend fun groupSign(code: String, guideToken: String, pilotId: String, skill: String, note: String, by: String): LiveResult<Unit>
    suspend fun groupUnsign(code: String, guideToken: String, pilotId: String, skill: String): LiveResult<Unit>
}

/** The small rules of the dashboard. Pure. */
object School {
    const val FULL = "full"
    const val NO_FLIGHT = "no_flight"
    const val NOT_IN_GROUP = "not_in_group"
    const val MAX_FLIGHTS = 40
    const val MAX_NOTE = 500
    const val MAX_SIGN_NOTE = 200

    /** "0:45" under an hour (minutes and seconds), "1:02:10" from an hour on. */
    fun clock(tS: Int): String {
        val s = tS.coerceAtLeast(0)
        return if (s < 3600) String.format(Locale.US, "%d:%02d", s / 60, s % 60)
        else String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }

    /** The index in [t] (seconds, rising) nearest to [tS]; -1 for an empty list. */
    fun nearest(t: List<Int>, tS: Int): Int {
        if (t.isEmpty()) return -1
        var best = 0
        for (i in t.indices) if (kotlin.math.abs(t[i] - tS) < kotlin.math.abs(t[best] - tS)) best = i
        return best
    }

    /** Notes in the order of the flight: pinned ones by their moment, then the unpinned by when they were written. */
    fun ordered(notes: List<GuideNote>): List<GuideNote> =
        notes.sortedWith(compareBy<GuideNote>({ it.tS == null }, { it.tS ?: 0 }, { it.atMs }, { it.id }))

    /** True when [atMs] is on the same calendar day as [nowMs]: only today's readiness says anything about today. */
    fun sameDay(atMs: Long, nowMs: Long, cal: Calendar = Calendar.getInstance()): Boolean {
        cal.timeInMillis = atMs
        val y = cal.get(Calendar.YEAR); val d = cal.get(Calendar.DAY_OF_YEAR)
        cal.timeInMillis = nowMs
        return cal.get(Calendar.YEAR) == y && cal.get(Calendar.DAY_OF_YEAR) == d
    }

    /** "Readiness 72 of 100" / "Readiness check done" / "No readiness check today". */
    fun readyLine(r: PilotReady?, nowMs: Long): String = when {
        r == null || !sameDay(r.atMs, nowMs) -> tr("No readiness check today")
        r.score == null -> tr("Readiness check done")
        else -> tr("Readiness {0} of 100", r.score)
    }

    /**
     * Which flights to send: those flown with this group ([tags] by flight id) that the guide does not have yet,
     * oldest first, and never more than the service holds for one pilot. Sample flights and other groups' never.
     */
    fun toShare(ids: List<String>, tags: Map<String, TourTag>, code: String, shared: Set<String>): List<String> {
        val mine = ids.filter { id -> tags[id]?.let { it.code == code && !it.sample } == true && !DemoFlights.isDemo(id) }
        val room = (MAX_FLIGHTS - shared.count { it in mine }).coerceAtLeast(0)
        return mine.filter { it !in shared }.sorted().take(room)
    }

    /** Flights the guide still has that are no longer on this phone. */
    fun toTakeBack(ids: List<String>, shared: Set<String>): List<String> = shared.filter { it !in ids }.sorted()

    /**
     * What the pilot's phone keeps after reading the service: for each flight the service lists, its comments as they
     * are now (so one the guide removed goes); comments on flights it does not list stay (the pilot left that group,
     * or took the flight back). Sign-offs of the group in [answer] are replaced, others stay.
     */
    fun merge(old: SchoolState, answer: MyGroup, groupName: String): SchoolState {
        val code = answer.code ?: return old
        val notes = old.notes.toMutableMap()
        answer.notes.forEach { (fid, list) -> if (list.isEmpty()) notes.remove(fid) else notes[fid] = list }
        val tag = groupName.ifBlank { code }
        val signs = old.signoffs.filter { it.group != tag } + answer.signoffs.map { it.copy(group = tag) }
        return old.copy(notes = notes, signoffs = signs)
    }

    /** The newest sign-off per skill, for the licence logbook. */
    fun bySkill(signoffs: List<SignOff>): Map<String, SignOff> =
        signoffs.groupBy { it.skill }.mapValues { (_, l) -> l.maxBy { it.atMs } }

    fun problem(r: LiveResult.Failed): String = when {
        r.offline -> tr("No signal. Try again when the phone is online.")
        r.code == FULL -> tr("That is as many as the service keeps. Remove one first.")
        r.code == NO_FLIGHT -> tr("The pilot took this flight back.")
        r.code == NOT_IN_GROUP -> tr("This pilot is no longer in the group.")
        r.code == LiveResult.NO_GROUP -> tr("This group no longer exists on the service.")
        r.code == LiveResult.NOT_SET_UP -> Live.NOT_SET_UP_TEXT
        else -> tr("The service said no ({0}). Try again.", r.code)
    }
}

/** Reading and writing the service's answers. Pure. */
object SchoolJson {
    fun ready(v: Any?, atMs: Long?): PilotReady? {
        val o = v as? JSONObject ?: return null
        val score = if (o.has("score") && !o.isNull("score")) o.optInt("score").coerceIn(0, 100) else null
        return PilotReady(score, o.optString("focus", ""), atMs ?: return null)
    }

    fun readyOut(r: PilotReady): JSONObject =
        JSONObject().put("score", r.score ?: JSONObject.NULL).put("focus", r.focus.take(160))

    fun notes(a: JSONArray?): List<GuideNote> = (0 until (a?.length() ?: 0)).mapNotNull { i ->
        val o = a?.optJSONObject(i) ?: return@mapNotNull null
        GuideNote(o.optLong("id"), if (o.has("t") && !o.isNull("t")) o.optInt("t") else null, o.optString("text", ""), o.optLong("at"))
    }

    fun notesOut(l: List<GuideNote>): JSONArray = JSONArray().apply {
        l.forEach { put(JSONObject().put("id", it.id).put("t", it.tS ?: JSONObject.NULL).put("text", it.text).put("at", it.atMs)) }
    }

    fun signoffs(a: JSONArray?): List<SignOff> = (0 until (a?.length() ?: 0)).mapNotNull { i ->
        val o = a?.optJSONObject(i) ?: return@mapNotNull null
        val skill = o.optString("skill", "").ifEmpty { return@mapNotNull null }
        SignOff(skill, o.optString("note", ""), o.optString("by", ""), o.optLong("at"), o.optString("group", ""))
    }

    fun signoffsOut(l: List<SignOff>): JSONArray = JSONArray().apply {
        l.forEach { put(JSONObject().put("skill", it.skill).put("note", it.note).put("by", it.by).put("at", it.atMs).put("group", it.group)) }
    }

    fun my(body: String): MyGroup {
        val o = JSONObject(body)
        val code = if (o.isNull("code")) null else o.optString("code", "").ifEmpty { null }
        val fl = o.optJSONArray("flights")
        val notes = (0 until (fl?.length() ?: 0)).mapNotNull { i ->
            val f = fl?.optJSONObject(i) ?: return@mapNotNull null
            f.optString("fid", "").ifEmpty { return@mapNotNull null } to notes(f.optJSONArray("notes"))
        }.toMap()
        return MyGroup(code, notes, signoffs(o.optJSONArray("signoffs")))
    }

    fun pilot(body: String): PilotCard {
        val o = JSONObject(body)
        val fl = o.optJSONArray("flights")
        val rows = (0 until (fl?.length() ?: 0)).mapNotNull { i ->
            val f = fl?.optJSONObject(i) ?: return@mapNotNull null
            SharedFlightRow(f.optLong("id"), f.optString("fid", ""), f.optLong("start"), f.optLong("dur"), f.optDouble("dist", 0.0).finite(),
                f.optInt("maxAlt"), f.optString("site", ""), f.optString("date", ""), f.optBoolean("pulse", false),
                f.optInt("notes"), f.optBoolean("sample", false))
        }
        return PilotCard(rows, signoffs(o.optJSONArray("signoffs")))
    }

    private fun Double.finite() = if (isFinite()) this else 0.0

    private fun ints(a: JSONArray?, n: Int, fill: Int = 0): List<Int> = List(n) { i -> a?.optInt(i, fill) ?: fill }

    /** A flight page's content (as [WebShare.payload] builds it) with the guide's comments. Broken content is null. */
    fun flight(o: JSONObject): SharedFlight? {
        val lat = o.optJSONArray("lat") ?: return null
        val lon = o.optJSONArray("lon") ?: return null
        val n = lat.length()
        if (n < 2 || lon.length() != n) return null
        val t = o.optJSONArray("t")?.takeIf { it.length() == n }
        val dur = o.optLong("dur")
        val s = o.optJSONArray("s")?.takeIf { it.length() == n }
        return SharedFlight(
            id = o.optLong("id"), fid = o.optString("fid", ""), site = o.optString("site", ""), date = o.optString("date", ""),
            startMs = o.optLong("start"), durS = dur, distKm = o.optDouble("dist", 0.0).finite(), maxAltM = o.optInt("maxAlt"),
            maxClimb = o.optDouble("maxClimb", 0.0).finite(), sample = o.optBoolean("sample", false),
            t = if (t != null) ints(t, n) else List(n) { i -> (dur * i / (n - 1)).toInt() },
            lat = List(n) { lat.optDouble(it, 0.0).finite() }, lon = List(n) { lon.optDouble(it, 0.0).finite() },
            alt = ints(o.optJSONArray("alt")?.takeIf { it.length() == n }, n),
            climb = ints(o.optJSONArray("v")?.takeIf { it.length() == n }, n).map { it / 10.0 },
            pulse = s?.let { ints(it, n, -1) }?.takeIf { l -> l.any { it >= 0 } },
            notes = notes(o.optJSONArray("notes"))
        )
    }

    fun flight(body: String): SharedFlight = flight(JSONObject(body)) ?: throw IllegalArgumentException("flight")
}

/**
 * What the pilot chose for the group they are in, and what the guide wrote for them. Kept in `files/school.json`
 * (in Android's backup: no secret in it). The choices belong to one group ([code]) and start again as "not asked"
 * in the next; the comments and sign-offs stay for good.
 */
data class SchoolState(
    val code: String = "",
    /** The track the flights in [shared] were sent with; a new track starts empty. */
    val trackId: String = "",
    val asked: Boolean = false,
    val shareFlights: Boolean = false,
    val shareReady: Boolean = false,
    /** Flight ids the guide of [code] has. */
    val shared: Set<String> = emptySet(),
    /** `timeMs` of the readiness check last sent, 0 for none. */
    val readySent: Long = 0,
    val notes: Map<String, List<GuideNote>> = emptyMap(),
    val signoffs: List<SignOff> = emptyList()
) {
    /** The same state for group [newCode] and [newTrack]: choices kept within a group, forgotten in a new one. */
    fun forGroup(newCode: String, newTrack: String): SchoolState = when {
        newCode != code -> copy(code = newCode, trackId = newTrack, asked = false, shareFlights = false, shareReady = false,
            shared = emptySet(), readySent = 0)
        newTrack != trackId -> copy(trackId = newTrack, shared = emptySet(), readySent = 0)
        else -> this
    }

    val noteCount: Int get() = notes.values.sumOf { it.size }
}

object SchoolStore {
    const val FILE = "school.json"
    private val _state = MutableStateFlow(SchoolState())
    val state: StateFlow<SchoolState> = _state
    @Volatile private var loaded = false

    fun encode(s: SchoolState): String = JSONObject().apply {
        put("version", 1)
        put("code", s.code); put("trackId", s.trackId); put("asked", s.asked)
        put("shareFlights", s.shareFlights); put("shareReady", s.shareReady)
        put("shared", JSONArray(s.shared.sorted())); put("readySent", s.readySent)
        put("notes", JSONObject().apply { s.notes.forEach { (k, v) -> put(k, SchoolJson.notesOut(v)) } })
        put("signoffs", SchoolJson.signoffsOut(s.signoffs))
    }.toString()

    fun decode(text: String?): SchoolState = runCatching {
        val o = JSONObject(text ?: return SchoolState())
        val sh = o.optJSONArray("shared")
        val nt = o.optJSONObject("notes")
        SchoolState(
            code = o.optString("code", ""), trackId = o.optString("trackId", ""), asked = o.optBoolean("asked", false),
            shareFlights = o.optBoolean("shareFlights", false), shareReady = o.optBoolean("shareReady", false),
            shared = (0 until (sh?.length() ?: 0)).mapNotNull { sh?.optString(it)?.takeIf { v -> v.isNotEmpty() } }.toSet(),
            readySent = o.optLong("readySent", 0),
            notes = nt?.keys()?.asSequence()?.associateWith { SchoolJson.notes(nt.optJSONArray(it)) }?.filterValues { it.isNotEmpty() } ?: emptyMap(),
            signoffs = SchoolJson.signoffs(o.optJSONArray("signoffs"))
        )
    }.getOrDefault(SchoolState())

    private fun file(c: Context) = File(c.filesDir, FILE)

    fun ensureLoaded(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            _state.value = decode(runCatching { file(context).readText() }.getOrNull())
            loaded = true
        }
    }

    @Synchronized
    fun update(context: Context, change: (SchoolState) -> SchoolState): SchoolState {
        ensureLoaded(context)
        val next = change(_state.value)
        if (next != _state.value) {
            _state.value = next
            runCatching {
                val tmp = File(context.filesDir, "$FILE.tmp")
                tmp.writeText(encode(next))
                if (!tmp.renameTo(file(context))) { file(context).writeText(encode(next)); tmp.delete() }
            }
        }
        return next
    }

    /** The comments on one flight, in the flight's order. */
    fun notesFor(context: Context, flightId: String): List<GuideNote> {
        ensureLoaded(context)
        return School.ordered(_state.value.notes[flightId].orEmpty())
    }
}

/**
 * The pilot's side of the dashboard, run in the background when Garud opens, when the logbook changes and when a
 * switch is moved: sends what the pilot chose to show, takes back what was switched off or deleted, and reads the
 * guide's comments and sign-offs. Never while recording or armed.
 */
object SchoolSync {
    const val DEBOUNCE_MS = 4_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var pending: Job? = null
    @Volatile private var started = false

    /** Builds the page content of a flight on this phone; null when it cannot be read. Set by the app (it needs the pulse maths). */
    @Volatile var payload: ((Context, String) -> JSONObject?)? = null

    private val _note = MutableStateFlow("")
    /** The last run's outcome in a few words, for the Tour screen. */
    val note: StateFlow<String> = _note

    val api: SchoolApi? get() = Live.api as? SchoolApi

    fun start(context: Context) {
        val app = context.applicationContext
        if (!started) {
            started = true
            scope.launch { FlightStore.changes.collect { poke(app) } }
        } else poke(app)
    }

    @Synchronized
    fun poke(context: Context, delayMs: Long = DEBOUNCE_MS) {
        val app = context.applicationContext
        pending?.cancel()
        pending = scope.launch { delay(delayMs); runCatching { run(app) } }
    }

    /** The pilot's answer to "show the guide?". Saved at once; sending follows in the background. */
    fun choose(context: Context, flights: Boolean, ready: Boolean) {
        Tour.ensureLoaded(context)
        val s = Tour.state.value
        val (id, _) = TourIdentity.get(context)
        SchoolStore.update(context) { it.forGroup(s.code, id).copy(asked = true, shareFlights = flights, shareReady = ready) }
        poke(context, 300)
    }

    /** Today's newest readiness check with its focus point, or null. */
    fun readyToday(context: Context, nowMs: Long): Pair<ReadinessCheck, PilotReady>? {
        val all = ReadinessStore.load(context)
        val c = all.filter { School.sameDay(it.timeMs, nowMs) && it.hasAnything && !it.sampleBody }.maxByOrNull { it.timeMs } ?: return null
        val focus = runCatching { Readiness.result(c, all.filter { it.timeMs < c.timeMs }).focus }.getOrDefault("")
        return c to PilotReady(c.score, focus, c.timeMs)
    }

    suspend fun run(context: Context) = lock.withLock {
        val app = context.applicationContext
        if (CloudSync.inAir()) return@withLock
        val api = api ?: return@withLock
        Tour.ensureLoaded(app)
        val s = Tour.state.value
        if (s.role != TourRole.PILOT || !s.inGroup || TourSample.isSample(s.code)) return@withLock
        val (id, token) = TourIdentity.get(app)
        var st = SchoolStore.update(app) { it.forGroup(s.code, id) }
        fun stillHere() = Tour.state.value.let { it.role == TourRole.PILOT && it.code == s.code } && !CloudSync.inAir()

        // 1. Flights.
        if (st.shareFlights) {
            val ids = FlightStore.list(app).map { it.id }
            val tags = ids.mapNotNull { fid -> FlightFiles.readTour(FlightStore.dir(app, fid))?.let { fid to it } }.toMap()
            for (fid in School.toTakeBack(ids, st.shared)) {
                if (!stillHere()) return@withLock
                val r = api.groupUnshareFlight(id, token, fid)
                if (r is LiveResult.Failed && r.offline) { _note.value = tr("Waiting for signal"); return@withLock }
                st = SchoolStore.update(app) { it.copy(shared = it.shared - fid) }
            }
            for (fid in School.toShare(ids, tags, s.code, st.shared)) {
                if (!stillHere()) return@withLock
                val body = runCatching { payload?.invoke(app, fid) }.getOrNull() ?: continue
                when (val r = api.groupShareFlight(id, token, fid, body)) {
                    is LiveResult.Ok -> st = SchoolStore.update(app) { it.copy(shared = it.shared + fid) }
                    is LiveResult.Failed -> {
                        if (r.offline) { _note.value = tr("Waiting for signal"); return@withLock }
                        if (r.code == School.NOT_IN_GROUP || r.code == LiveResult.NO_TRACK) { _note.value = tr("The guide's group does not list this phone. Leave and join again."); return@withLock }
                        if (r.code == School.FULL || r.code == LiveResult.BUSY) { _note.value = tr("The service is full for now: some flights were not sent."); break }
                    }
                }
            }
        } else if (st.shared.isNotEmpty()) {
            val r = api.groupUnshareFlight(id, token, null)
            if (r is LiveResult.Failed && r.offline) { _note.value = tr("Waiting for signal"); return@withLock }
            st = SchoolStore.update(app) { it.copy(shared = emptySet()) }
        }

        // 2. Today's readiness check.
        if (!stillHere()) return@withLock
        if (st.shareReady) {
            val today = readyToday(app, System.currentTimeMillis())
            if (today != null && today.first.timeMs != st.readySent) {
                val r = api.groupSetReady(id, token, today.second)
                if (r.ok) st = SchoolStore.update(app) { it.copy(readySent = today.first.timeMs) }
                else if (r is LiveResult.Failed && r.offline) { _note.value = tr("Waiting for signal"); return@withLock }
            }
        } else if (st.readySent != 0L) {
            val r = api.groupSetReady(id, token, null)
            if (r is LiveResult.Failed && r.offline) { _note.value = tr("Waiting for signal"); return@withLock }
            st = SchoolStore.update(app) { it.copy(readySent = 0) }
        }

        // 3. What the guide wrote.
        if (!stillHere()) return@withLock
        when (val r = api.groupMy(id, token)) {
            is LiveResult.Ok -> {
                if (r.value.code == s.code) SchoolStore.update(app) { School.merge(it, r.value, s.groupName) }
                _note.value = ""
            }
            is LiveResult.Failed -> if (r.offline) _note.value = tr("Waiting for signal")
        }
    }
}
