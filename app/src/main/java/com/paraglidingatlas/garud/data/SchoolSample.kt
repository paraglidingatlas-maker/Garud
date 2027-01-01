package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.paraglidingatlas.garud.l10n.tr

/**
 * Wave 8, 8.3: the dashboard of the sample group (demo mode, no live service). Invented flights over the Kerio
 * Valley for the sample pilots, kept in memory: comments and sign-offs made here last until Garud is closed and
 * never leave the phone.
 */
object SampleSchool : SchoolApi {
    private const val DAY = 86_400_000L
    private val owners = mapOf(1L to "${TourSample.ID_PREFIX}1", 2L to "${TourSample.ID_PREFIX}1", 3L to "${TourSample.ID_PREFIX}2",
        4L to "${TourSample.ID_PREFIX}3")
    private val notes = HashMap<Long, MutableList<GuideNote>>()
    private val signs = HashMap<String, MutableList<SignOff>>()
    private var nextNote = 100L
    private var seeded = false

    /** How many flights each sample pilot shows the guide. */
    fun flightCount(pilotId: String): Int = owners.values.count { it == pilotId }

    fun signedCount(pilotId: String): Int = synchronized(this) { seed(); signs[pilotId]?.size ?: 0 }

    /** The sample pilots' readiness of today; the fourth has not done a check. */
    fun ready(pilotId: String, nowMs: Long): PilotReady? = when (pilotId.removePrefix(TourSample.ID_PREFIX)) {
        "1" -> PilotReady(82, tr("All parts as usual. Fly your plan."), earlierToday(nowMs, 3))
        "2" -> PilotReady(58, tr("Sleep was short: keep the first flight simple."), earlierToday(nowMs, 2))
        "3" -> PilotReady(71, tr("Reactions a little slower than usual."), earlierToday(nowMs, 4))
        else -> null
    }

    /** [hours] ago, but never yesterday: just after midnight the sample pilots have still done today's check. */
    private fun earlierToday(nowMs: Long, hours: Int): Long =
        (nowMs - hours * 3_600_000L).takeIf { School.sameDay(it, nowMs) } ?: nowMs

    private fun seed() {
        if (seeded) return
        seeded = true
        val now = System.currentTimeMillis()
        notes[1L] = mutableListOf(
            GuideNote(1, 620, tr("Good patience here: you stayed with the weak climb until it turned on."), now - 3_600_000L),
            GuideNote(2, 1500, tr("You left this climb 300 m below the others. Next time take it to the top before the crossing."), now - 3_500_000L)
        )
        signs["${TourSample.ID_PREFIX}1"] = mutableListOf(SignOff("thermalling", tr("Centres well, both directions"), tr("Sample guide"), now - DAY))
    }

    /** An invented flight: [climbs] thermals of ten minutes each with a glide after every one. Same shape every time for a [seed]. */
    fun body(seed: Int, startMs: Long, climbs: Int, site: String = tr("Kerio View (sample)")): JSONObject {
        val step = 10
        val t = JSONArray(); val lat = JSONArray(); val lon = JSONArray(); val alt = JSONArray(); val v = JSONArray(); val s = JSONArray()
        var north = 0.0; var east = 0.0; var h = 2350.0
        var maxAlt = h; var maxClimb = 0.0
        val total = climbs * 1200
        var k = 0
        while (k * step <= total) {
            val sec = k * step
            val inLeg = sec % 1200
            val climbing = inLeg < 600
            val climb = if (climbing) 1.6 + 0.9 * sin(sec / 97.0 + seed) else -1.45 + 0.25 * sin(sec / 53.0 + seed)
            if (climbing) {
                val a = 2 * PI * (sec % 30) / 30.0
                north += 28 * cos(a) + 4; east += 28 * sin(a) + 9
            } else {
                // Each glide takes a new line, so the track is not one straight run.
                val heading = 0.9 + seed * 0.6 + (sec / 1200) * 1.25 * (if ((sec / 1200) % 2 == 0) 1 else -1)
                north += 95 * cos(heading); east += 95 * sin(heading)
            }
            h += climb * step
            maxAlt = maxOf(maxAlt, h); maxClimb = maxOf(maxClimb, climb)
            val level = (30 + 28 * sin(sec / 310.0 + seed * 2) + (if (!climbing && inLeg < 720) 30 else 0) + (if (sec < 180) 25 else 0)).roundToInt().coerceIn(0, 100)
            t.put(sec)
            lat.put(Math.round((TourSample.LAUNCH_LAT + north / 111_200.0) * 1e5) / 1e5)
            lon.put(Math.round((TourSample.LAUNCH_LON + east / (111_200.0 * cos(Math.toRadians(TourSample.LAUNCH_LAT)))) * 1e5) / 1e5)
            alt.put(h.roundToInt()); v.put((climb * 10).roundToInt()); s.put(level)
            k++
        }
        val dist = Math.round(kotlin.math.sqrt(north * north + east * east) / 100.0) / 10.0
        return JSONObject().put("ver", WebShare.VERSION).put("name", "").put("site", site).put("date", ShareCard.dateText(startMs))
            .put("start", startMs).put("dur", total).put("dist", dist).put("maxAlt", maxAlt.roundToInt())
            .put("maxClimb", Math.round(maxClimb * 10) / 10.0).put("sample", true)
            .put("t", t).put("lat", lat).put("lon", lon).put("alt", alt).put("v", v).put("s", s).put("conf", "medium")
    }

    private fun bodyOf(id: Long, nowMs: Long): JSONObject? = when (id) {
        1L -> body(1, nowMs - DAY - 5 * 3_600_000L, 3)
        2L -> body(2, nowMs - 2 * DAY - 4 * 3_600_000L, 2)
        3L -> body(3, nowMs - DAY - 6 * 3_600_000L, 4)
        4L -> body(4, nowMs - DAY - 3 * 3_600_000L, 1)
        else -> null
    }

    private fun flightOf(id: Long): SharedFlight? = synchronized(this) {
        seed()
        val o = bodyOf(id, System.currentTimeMillis()) ?: return null
        o.put("id", id).put("fid", "sample-flight-$id").put("notes", SchoolJson.notesOut(notes[id].orEmpty()))
        SchoolJson.flight(o)
    }

    private val notMine = LiveResult.Failed(LiveResult.NOT_SET_UP)
    override suspend fun groupShareFlight(id: String, token: String, fid: String, flight: JSONObject): LiveResult<Unit> = notMine
    override suspend fun groupUnshareFlight(id: String, token: String, fid: String?): LiveResult<Unit> = notMine
    override suspend fun groupSetReady(id: String, token: String, ready: PilotReady?): LiveResult<Unit> = notMine
    override suspend fun groupMy(id: String, token: String): LiveResult<MyGroup> = notMine

    override suspend fun groupPilot(code: String, guideToken: String, pilotId: String): LiveResult<PilotCard> = synchronized(this) {
        seed()
        val rows = owners.filterValues { it == pilotId }.keys.mapNotNull { flightOf(it) }.sortedByDescending { it.startMs }.map {
            SharedFlightRow(it.id, it.fid, it.startMs, it.durS, it.distKm, it.maxAltM, it.site, it.date, it.pulse != null, it.notes.size, true)
        }
        LiveResult.Ok(PilotCard(rows, signs[pilotId].orEmpty().toList()))
    }

    override suspend fun groupFlight(code: String, guideToken: String, flightId: Long): LiveResult<SharedFlight> =
        flightOf(flightId)?.let { LiveResult.Ok(it) } ?: LiveResult.Failed(School.NO_FLIGHT)

    override suspend fun groupAddNote(code: String, guideToken: String, flightId: Long, tS: Int?, text: String): LiveResult<Long> = synchronized(this) {
        seed()
        if (flightId !in owners || text.isBlank()) return LiveResult.Failed(LiveResult.BAD_INPUT)
        val n = GuideNote(nextNote++, tS, text.trim().take(School.MAX_NOTE), System.currentTimeMillis())
        notes.getOrPut(flightId) { mutableListOf() }.add(n)
        LiveResult.Ok(n.id)
    }

    override suspend fun groupDeleteNote(code: String, guideToken: String, noteId: Long): LiveResult<Unit> = synchronized(this) {
        notes.values.forEach { l -> l.removeAll { it.id == noteId } }
        LiveResult.Ok(Unit)
    }

    override suspend fun groupSign(code: String, guideToken: String, pilotId: String, skill: String, note: String, by: String): LiveResult<Unit> = synchronized(this) {
        seed()
        val l = signs.getOrPut(pilotId) { mutableListOf() }
        val old = l.firstOrNull { it.skill == skill }
        l.removeAll { it.skill == skill }
        l.add(SignOff(skill, note.trim().take(School.MAX_SIGN_NOTE), by.trim().take(40), old?.atMs ?: System.currentTimeMillis()))
        LiveResult.Ok(Unit)
    }

    override suspend fun groupUnsign(code: String, guideToken: String, pilotId: String, skill: String): LiveResult<Unit> = synchronized(this) {
        signs[pilotId]?.removeAll { it.skill == skill }
        LiveResult.Ok(Unit)
    }
}
