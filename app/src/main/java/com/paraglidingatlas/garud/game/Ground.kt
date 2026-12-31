package com.paraglidingatlas.garud.game

import android.content.Context
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.Limits
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.WeatherForecast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

// G1, builder D: the ground log (files/game/ground.json) and Good Calls (files/game/calls.json). The models and the
// JSON are pure; the stores do atomic writes under a lock, never while recording or armed, and poke the engine.

/** What a ground-log entry records. Ground handling keeps minutes and a place, never the wind strength. */
enum class GroundKind { GROUND_HANDLING, RESERVE_PRACTICE, WALKED_DOWN, GEAR_CHECK }

/**
 * One dated entry in the ground log. [id] is unique (an award names it as `ground:<id>`); [minutes] for ground
 * handling; [detail] for reserve practice ("clinic", "simulator", "siv", "drill") or free text; [place] a name only.
 */
data class GroundEntry(
    val id: String,
    val t: Long,
    val kind: GroundKind,
    val minutes: Int = 0,
    val detail: String = "",
    val place: String = ""
)

/**
 * One Good Call: the pilot decided not to fly. [own]: the forecast said inside the pilot's limits for that hour
 * (an "Own Call"). [id] is unique (an award names it as `call:<id>`). The words the pilot wrote are kept by the store.
 */
data class GoodCallFact(val id: String, val t: Long, val own: Boolean = false)

/** A ground-log entry as kept in the file. [sample]: added in demo mode; shown, never counted. */
data class GroundItem(val entry: GroundEntry, val sample: Boolean = false)

/** Reserve practice kinds, as kept in [GroundEntry.detail]. */
object ReserveDetail {
    const val CLINIC = "clinic"
    const val SIMULATOR = "simulator"
    const val SIV = "siv"
    const val DRILL = "drill"
    val ALL = listOf(CLINIC, SIMULATOR, SIV, DRILL)

    fun label(d: String): String = when (d) {
        CLINIC -> tr("Reserve clinic")
        SIMULATOR -> tr("Simulator or zip line")
        SIV -> tr("Throw on an SIV course")
        DRILL -> tr("\"Know your handle\" drill at home")
        else -> d.ifBlank { tr("Reserve practice") }
    }
}

/** The ground log as JSON, and the pure rules for dates and merges. */
object GroundLog {
    const val VERSION = 1
    private const val DAY = 86_400_000L

    fun label(k: GroundKind): String = when (k) {
        GroundKind.GROUND_HANDLING -> tr("Ground handling")
        GroundKind.RESERVE_PRACTICE -> tr("Reserve practice")
        GroundKind.WALKED_DOWN -> tr("Walked down")
        GroundKind.GEAR_CHECK -> tr("Gear check")
    }

    /**
     * The time kept for an entry on [day] (phone calendar): now when it is today, noon on an earlier day. A future
     * day is never allowed: it becomes today.
     */
    fun timeFor(day: LocalDate, nowMs: Long, zone: ZoneId): Long {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return if (!day.isBefore(today)) nowMs else day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    }

    fun encode(items: List<GroundItem>): String = JSONObject().put("version", VERSION).put("entries", JSONArray().apply {
        items.sortedWith(compareBy({ it.entry.t }, { it.entry.id })).forEach { i ->
            val e = i.entry
            put(JSONObject().put("id", e.id).put("t", e.t).put("kind", e.kind.name).put("minutes", e.minutes)
                .put("detail", e.detail).put("place", e.place).apply { if (i.sample) put("sample", true) })
        }
    }).toString()

    /** G1 fix X: the text is a ground log this version can read (else it is set aside before a write). */
    fun reads(text: String): Boolean = runCatching { JSONObject(text).getJSONArray("entries") }.isSuccess

    /** A missing or broken file reads as empty; a broken or unknown entry is left out. */
    fun decode(text: String?): List<GroundItem> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            val a = JSONObject(text).getJSONArray("entries")
            (0 until a.length()).mapNotNull { i ->
                val o = a.optJSONObject(i) ?: return@mapNotNull null
                runCatching {
                    val kind = GroundKind.entries.firstOrNull { it.name == o.optString("kind") } ?: return@runCatching null
                    val id = o.getString("id").takeIf { it.isNotBlank() } ?: return@runCatching null
                    GroundItem(GroundEntry(id, o.getLong("t"), kind, o.optInt("minutes", 0).coerceAtLeast(0),
                        o.optString("detail"), o.optString("place")), o.optBoolean("sample", false))
                }.getOrNull()
            }.distinctBy { it.entry.id }
        }.getOrDefault(emptyList())
    }

    /** Two logs as one (a restore): the union by id, the earliest date kept; tombstoned ids (`ground:<id>`) left out. */
    fun merge(a: List<GroundItem>, b: List<GroundItem>, tombstones: Set<String> = emptySet()): List<GroundItem> =
        (a + b).groupBy { it.entry.id }.values.map { list -> list.minBy { it.entry.t } }
            .filter { "ground:${it.entry.id}" !in tombstones }.sortedBy { it.entry.t }

    /** What the engine reads: real entries only (the engine itself leaves out any dated ahead of the clock). */
    fun facts(items: List<GroundItem>): List<GroundEntry> = items.filter { !it.sample }.map { it.entry }.sortedBy { it.t }
}

/** The ground log on the phone. */
object GroundStore {
    const val FILE = "ground.json"
    private val lock = Any()

    fun file(context: Context) = File(GameFiles.dir(context), FILE)

    /** Every entry, samples included (for the screen). Reads a file: not on the main thread. */
    fun all(context: Context): List<GroundItem> = synchronized(lock) { GroundLog.decode(GameFiles.readOrNull(file(context))) }

    /** What the engine reads: real entries only. */
    fun load(context: Context): List<GroundEntry> = GroundLog.facts(all(context))

    /** Adds [item]; nothing while recording or armed. */
    fun add(context: Context, item: GroundItem) {
        if (GameSync.inAir()) return
        synchronized(lock) {
            GameFiles.setAsideIfBroken(file(context)) { GroundLog.reads(it) } // G1 fix X
            GameFiles.writeAtomic(file(context), GroundLog.encode(all(context).filter { it.entry.id != item.entry.id } + item))
        }
        GameSync.poke(context)
    }

    /** Deletes the entry [id]: gone from the file, and a tombstone `ground:<id>` takes back what it earned. */
    fun delete(context: Context, id: String) {
        if (GameSync.inAir()) return
        val gone = synchronized(lock) {
            GameFiles.setAsideIfBroken(file(context)) { GroundLog.reads(it) } // G1 fix X
            val all = all(context)
            val hit = all.firstOrNull { it.entry.id == id }
            GameFiles.writeAtomic(file(context), GroundLog.encode(all.filter { e -> e.entry.id != id }))
            hit
        }
        if (gone != null && !gone.sample) GameStore.update(context) { it.copy(tombstones = it.tombstones + "ground:$id") }
        GameSync.poke(context)
    }

    /** A restored log merged into this phone's. */
    fun mergeIn(context: Context, other: List<GroundItem>) {
        val tomb = GameStore.load(context).tombstones
        synchronized(lock) {
            GameFiles.setAsideIfBroken(file(context)) { GroundLog.reads(it) } // G1 fix X
            GameFiles.writeAtomic(file(context), GroundLog.encode(GroundLog.merge(all(context), other, tomb)))
        }
    }
}

/**
 * One Good Call as the pilot wrote it. [site] a name (an Atlas site's [siteId] when it is one) and the point it
 * stands for, when known; [saw] chips and [sawText]; [decided]; [watch] what to watch next time. [own] and [atCall]:
 * what the saved forecast said for [hour] ("2026-12-25T13", the place's local time) when the call was made, worked
 * out at save. [after]: what the forecast said for the same hour, asked again the next evening ([afterMs]); an empty
 * map means the answer had no values for that hour. [sample]: made in demo mode; shown, never counted.
 */
data class GoodCall(
    val id: String,
    val t: Long,
    val site: String,
    val siteId: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val groundM: Double? = null,
    val saw: List<String> = emptyList(),
    val sawText: String = "",
    val decided: String = "",
    val watch: String = "",
    val own: Boolean = false,
    val hour: String? = null,
    val atCall: Map<LimitKind, Double> = emptyMap(),
    val after: Map<LimitKind, Double>? = null,
    val afterMs: Long? = null,
    val sample: Boolean = false
) {
    /** A site and a reason: needed for a call to count. */
    val complete: Boolean get() = site.isNotBlank() && (saw.isNotEmpty() || sawText.isNotBlank())
}

/** Good Calls: JSON, merges, the "Own Call" verdict and the look back. Pure. */
object Calls {
    const val VERSION = 1
    /** The look back is shown from this local hour of the day after the call. */
    const val LOOK_BACK_HOUR = 18

    /** What the pilot can tap under "What I saw". */
    val SAW = listOf(
        tr("Gusty"), tr("Wind too strong"), tr("Wind off the slope"), tr("Strong thermals"), tr("Overdevelopment"), tr("Low cloud"),
        tr("Rain or showers"), tr("Rough air reported"), tr("Others struggling"), tr("Busy launch"), tr("Not feeling right"), tr("Tired")
    )

    /** What the pilot can tap under "What I decided". */
    val DECIDED = listOf(tr("Not flying today"), tr("Waited, packed up"), tr("Ground handled"), tr("Walked down"), tr("Came back later"))

    /**
     * The hour a call made at [tMs] is judged for: its local hour at the place (the forecast's zone, else [phoneZone]),
     * kept inside go or no-go's day of 09:00 to 18:00. "2026-12-25T13".
     */
    fun callHour(f: WeatherForecast?, tMs: Long, phoneZone: ZoneId): String {
        val zone = f?.let { Judge.zoneOf(it.timezone, it.utcOffsetS) } ?: phoneZone
        val local = Instant.ofEpochMilli(tMs).atZone(zone)
        val h = local.hour.coerceIn(GoNoGo.FIRST_HOUR, GoNoGo.LAST_HOUR)
        return String.format(Locale.US, "%sT%02d", local.toLocalDate(), h)
    }

    /** The values go or no-go judges for [hour] in [f] (only those the forecast gives), or null when [f] lacks the hour. */
    fun valuesAt(f: WeatherForecast, hour: String, groundM: Double): Map<LimitKind, Double>? {
        val h = f.hours.firstOrNull { it.time.startsWith(hour) } ?: return null
        return GoNoGo.values(h, f.day(h.date), groundM).mapNotNull { (k, v) -> v?.let { k to it } }.toMap()
    }

    /**
     * An "Own Call": for the call's hour the saved forecast [f] was inside the pilot's limits, both as go or no-go
     * shows them ([shown], the limits in force) and as the game judges ([game], the limits 72 h before, capped by the
     * stage ceiling), so loosening limits never makes one. Readiness and currency are left out: this is what the
     * forecast said. Returns the verdict with the hour and its values, or null when [f] does not hold the hour.
     */
    fun ownCall(
        f: WeatherForecast, groundM: Double, shown: Limits, game: Limits, tMs: Long, phoneZone: ZoneId
    ): Triple<Boolean, String, Map<LimitKind, Double>>? {
        val hour = callHour(f, tMs, phoneZone)
        val h = f.hours.firstOrNull { it.time.startsWith(hour) } ?: return null
        val day = f.day(h.date)
        val own = GoNoGo.judge(h, day, groundM, shown).verdict == Verdict.GO && GoNoGo.judge(h, day, groundM, game).verdict == Verdict.GO
        return Triple(own, hour, valuesAt(f, hour, groundM).orEmpty())
    }

    /** When the look back may be shown: 18:00 on the day after the call's day, phone calendar. */
    fun lookBackFromMs(c: GoodCall, zone: ZoneId): Long {
        val day = c.hour?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: Instant.ofEpochMilli(c.t).atZone(zone).toLocalDate()
        return day.plusDays(1).atTime(LOOK_BACK_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
    }

    /** A look back is due: a place and an hour, not yet answered, the next evening reached, still within `past_days`. */
    fun lookBackDue(c: GoodCall, nowMs: Long, zone: ZoneId): Boolean =
        c.after == null && c.lat != null && c.lon != null && c.hour != null && nowMs >= lookBackFromMs(c, zone) &&
            Judge.pastDays(c.t, nowMs) != null

    /** What the engine reads: real, complete calls. */
    fun facts(calls: List<GoodCall>): List<GoodCallFact> =
        calls.filter { !it.sample && it.complete }.map { GoodCallFact(it.id, it.t, it.own) }.sortedBy { it.t }

    private fun mapJson(m: Map<LimitKind, Double>) = JSONObject().apply { m.forEach { (k, v) -> if (!v.isNaN() && !v.isInfinite()) put(k.name, v) } }
    private fun mapFrom(o: JSONObject?): Map<LimitKind, Double> =
        o?.let { m -> LimitKind.entries.filter { m.has(it.name) }.associateWith { m.optDouble(it.name) }.filterValues { !it.isNaN() } }.orEmpty()

    private fun json(c: GoodCall) = JSONObject().apply {
        put("id", c.id); put("t", c.t); put("site", c.site)
        c.siteId?.let { put("siteId", it) }
        c.lat?.let { put("lat", it) }
        c.lon?.let { put("lon", it) }
        c.groundM?.takeIf { !it.isNaN() }?.let { put("groundM", it) }
        put("saw", JSONArray().apply { c.saw.forEach { put(it) } })
        put("sawText", c.sawText); put("decided", c.decided); put("watch", c.watch)
        put("own", c.own)
        c.hour?.let { put("hour", it) }
        put("atCall", mapJson(c.atCall))
        c.after?.let { put("after", mapJson(it)) }
        c.afterMs?.let { put("afterMs", it) }
        if (c.sample) put("sample", true)
    }

    private fun from(o: JSONObject): GoodCall? {
        val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
        if (!o.has("t")) return null
        fun d(k: String) = if (o.has(k)) o.optDouble(k).takeIf { !it.isNaN() } else null
        return GoodCall(
            id = id, t = o.getLong("t"), site = o.optString("site"),
            siteId = if (o.has("siteId")) o.optString("siteId").takeIf { it.isNotBlank() } else null,
            lat = d("lat"), lon = d("lon"), groundM = d("groundM"),
            saw = o.optJSONArray("saw")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } }.orEmpty(),
            sawText = o.optString("sawText"), decided = o.optString("decided"), watch = o.optString("watch"),
            own = o.optBoolean("own", false),
            hour = if (o.has("hour")) o.optString("hour").takeIf { it.isNotBlank() } else null,
            atCall = mapFrom(o.optJSONObject("atCall")),
            after = if (o.has("after")) mapFrom(o.optJSONObject("after")) else null,
            afterMs = if (o.has("afterMs")) o.optLong("afterMs") else null,
            sample = o.optBoolean("sample", false)
        )
    }

    fun encode(calls: List<GoodCall>): String = JSONObject().put("version", VERSION)
        .put("calls", JSONArray().apply { calls.sortedWith(compareBy({ it.t }, { it.id })).forEach { put(json(it)) } }).toString()

    /** G1 fix X: the text is a calls file this version can read (else it is set aside before a write). */
    fun reads(text: String): Boolean = runCatching { JSONObject(text).getJSONArray("calls") }.isSuccess

    /** A missing or broken file reads as empty; a broken call is left out. */
    fun decode(text: String?): List<GoodCall> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            val a = JSONObject(text).getJSONArray("calls")
            (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { runCatching { from(it) }.getOrNull() } }.distinctBy { it.id }
        }.getOrDefault(emptyList())
    }

    /**
     * Two lists as one (a restore): the union by id, the earliest version kept, with a look back from either;
     * tombstoned ids (`call:<id>`) left out.
     */
    fun merge(a: List<GoodCall>, b: List<GoodCall>, tombstones: Set<String> = emptySet()): List<GoodCall> =
        (a + b).groupBy { it.id }.values.map { list ->
            val first = list.minBy { it.t }
            val withAfter = list.filter { it.after != null }.minByOrNull { it.afterMs ?: Long.MAX_VALUE }
            if (first.after == null && withAfter != null) first.copy(after = withAfter.after, afterMs = withAfter.afterMs) else first
        }.filter { "call:${it.id}" !in tombstones }.sortedBy { it.t }
}

/** Good Calls on the phone. */
object CallStore {
    const val FILE = "calls.json"
    private const val MAX_BYTES = 8L shl 20
    private val lock = Any()
    /** Calls asked about in this run of the app (a failed look back is not repeated until the app starts again). */
    private val asked = java.util.Collections.synchronizedSet(HashSet<String>())

    fun file(context: Context) = File(GameFiles.dir(context), FILE)

    /** Every call, samples included, newest first. Reads a file: not on the main thread. */
    fun all(context: Context): List<GoodCall> = synchronized(lock) { Calls.decode(GameFiles.readOrNull(file(context))) }.sortedByDescending { it.t }

    /** What the engine reads: real, complete calls (the engine applies the one-a-day, three-a-week caps). */
    fun facts(context: Context): List<GoodCallFact> = Calls.facts(all(context))

    private fun write(context: Context, change: (List<GoodCall>) -> List<GoodCall>) = synchronized(lock) {
        GameFiles.setAsideIfBroken(file(context)) { Calls.reads(it) } // G1 fix X
        GameFiles.writeAtomic(file(context), Calls.encode(change(Calls.decode(GameFiles.readOrNull(file(context))))))
    }

    /** Saves [c]; nothing while recording or armed. */
    fun add(context: Context, c: GoodCall) {
        if (GameSync.inAir()) return
        write(context) { list -> list.filter { it.id != c.id } + c }
        GameSync.poke(context)
    }

    /** Deletes the call [id]: gone from the file, and a tombstone `call:<id>` takes back what it earned. */
    fun delete(context: Context, id: String) {
        if (GameSync.inAir()) return
        val gone = all(context).firstOrNull { it.id == id }
        write(context) { list -> list.filter { it.id != id } }
        if (gone != null && !gone.sample) GameStore.update(context) { it.copy(tombstones = it.tombstones + "call:$id") }
        GameSync.poke(context)
    }

    /** A restored list merged into this phone's. */
    fun mergeIn(context: Context, other: List<GoodCall>) {
        val tomb = GameStore.load(context).tombstones
        write(context) { Calls.merge(it, other, tomb) }
    }

    /**
     * The next evening's look back: for each due call, one after-the-fact request for its place (the same values
     * as go or no-go, with `past_days`), kept with the call. On IO only; never while recording or armed; at most one
     * request per call in a run of the app, none again once answered. Returns true when anything was saved.
     */
    fun lookBack(context: Context, nowMs: Long, zone: ZoneId = ZoneId.systemDefault(), download: (String) -> String = ::download): Boolean {
        var any = false
        for (c in all(context).filter { !it.sample && Calls.lookBackDue(it, nowMs, zone) && it.id !in asked }.take(5)) {
            if (GameSync.inAir()) break
            asked += c.id
            val days = Judge.pastDays(c.t, nowMs) ?: continue
            val body = runCatching { download(Judge.afterUrl(c.lat!!, c.lon!!, days)) }.getOrNull() ?: break // offline: try another day
            val f = runCatching { com.paraglidingatlas.garud.data.FlyableStore.parseMany(body).firstOrNull() }.getOrNull()
            val values = f?.let { Calls.valuesAt(it, c.hour!!, c.groundM ?: it.elevationM) }.orEmpty()
            if (GameSync.inAir()) break
            write(context) { list -> list.map { if (it.id == c.id) it.copy(after = values, afterMs = nowMs) else it } }
            any = true
        }
        return any
    }

    private fun download(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", tr("Garud"))
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return c.inputStream.use { com.paraglidingatlas.garud.data.SiteStore.readCapped(it, MAX_BYTES) }
        } finally { c.disconnect() }
    }
}

/** "Landed early by choice" and its reason, as kept in choice.json. */
data class Choice(val byChoice: Boolean = false, val reason: String = "")

/**
 * "Landed early by choice" for one flight, in the flight folder ([com.paraglidingatlas.garud.data.FlightFiles.CHOICE]):
 * `{"byChoice": true, "reason": "..."}`. The engine reads [read]; the debrief writes it with [write].
 */
object LandedChoice {
    /** What the debrief can tap as the reason. */
    val REASONS = listOf(tr("Conditions changing"), tr("Getting rough"), tr("Tired or cold"), tr("Felt uneasy"), tr("Getting late"), tr("Busy air"))

    fun encode(c: Choice): String = JSONObject().put("byChoice", c.byChoice).put("reason", c.reason.trim()).toString()

    fun decode(text: String?): Choice {
        if (text.isNullOrBlank()) return Choice()
        return runCatching { JSONObject(text).let { Choice(it.optBoolean("byChoice", false), it.optString("reason")) } }.getOrDefault(Choice())
    }

    fun readChoice(dir: File): Choice = decode(GameFiles.readOrNull(File(dir, com.paraglidingatlas.garud.data.FlightFiles.CHOICE)))

    fun read(dir: File): Boolean = readChoice(dir).byChoice

    /** Writes [c] atomically; nothing while recording or armed, nothing for sample flights. */
    fun write(context: Context, dir: File, c: Choice) {
        if (GameSync.inAir() || com.paraglidingatlas.garud.data.DemoFlights.isDemo(dir.name)) return
        GameFiles.writeAtomic(File(dir, com.paraglidingatlas.garud.data.FlightFiles.CHOICE), encode(c))
        GameSync.poke(context)
    }
}
