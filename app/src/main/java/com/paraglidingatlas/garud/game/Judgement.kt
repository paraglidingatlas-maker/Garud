package com.paraglidingatlas.garud.game

import com.paraglidingatlas.garud.data.AltUnit
import com.paraglidingatlas.garud.data.CurrencyFlag
import com.paraglidingatlas.garud.data.CurrencyKind
import com.paraglidingatlas.garud.data.GoNoGo
import com.paraglidingatlas.garud.data.LimitKind
import com.paraglidingatlas.garud.data.Limits
import com.paraglidingatlas.garud.data.Reason
import com.paraglidingatlas.garud.data.SpeedUnit
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.Verdict
import com.paraglidingatlas.garud.data.Weather
import com.paraglidingatlas.garud.data.WeatherForecast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import com.paraglidingatlas.garud.l10n.tr

// G0, E1: the verdict with every flight, kept in the flight's judgement.json. Pure, apart from the two file helpers.

/** Where the forecast came from: [SEEN] a saved one fetched before take-off, [AFTER] fetched after landing. */
enum class JudgeSource { SEEN, AFTER, NONE }

/** [PENDING]: not judged yet (no forecast to hand); [UNKNOWN]: cannot be judged (too old, or 7 days without one). */
enum class JudgeState { JUDGED, PENDING, UNKNOWN }

/**
 * The take-off of one flight judged against the forecast for its hour. [verdict] and [reasons]: with the pilot's
 * limits at take-off, as the go or no-go screen would (the debrief line). [gameVerdict] and [gameReasons]: with the
 * limits in force 72 h before, clamped to the stage ceiling, readiness left out (safety rule 22). [hour] is the local
 * hour judged ("2026-12-24T13"); [utcOffsetS] and [sunset] ("18:39", local) come from the forecast.
 */
data class Judgement(
    val takeoffMs: Long,
    val landingMs: Long,
    val lat: Double,
    val lon: Double,
    val groundM: Double,
    val state: JudgeState,
    val source: JudgeSource = JudgeSource.NONE,
    val hour: String? = null,
    val utcOffsetS: Int? = null,
    val sunset: String? = null,
    val verdict: Verdict? = null,
    val reasons: List<Reason> = emptyList(),
    val limits: Map<LimitKind, Double> = emptyMap(),
    val gameVerdict: Verdict? = null,
    val gameReasons: List<Reason> = emptyList(),
    val gameLimits: Map<LimitKind, Double> = emptyMap(),
    val currency: List<CurrencyFlag> = emptyList(),
    val fetchedMs: Long? = null,
    val createdMs: Long = 0L,
    val judgedMs: Long? = null,
    /** Review fix: the forecast's IANA time zone ("Europe/Berlin"), for the local hour on either side of a clock change. */
    val timezone: String? = null,
    /** Review fix: the stamp of the flight's cut file when this was written (0: no cut), so a cut leads to a new look. */
    val cutStamp: Long = 0L
) {
    val currencyKinds: Set<CurrencyKind> get() = currency.map { it.kind }.toSet()
}

/** A forecast saved on the phone: the place it was asked for and when it was downloaded. */
data class CachedForecast(val lat: Double, val lon: Double, val fetchedMs: Long, val forecast: WeatherForecast)

object Judge {
    /** A saved forecast this near the take-off is the one the pilot saw. */
    const val SEEN_M = 10_000.0
    /** ... and at most this old at take-off (older is stale, as the weather screen marks it). */
    const val SEEN_MAX_AGE_MS = Weather.STALE_MS
    /** Open-Meteo's forecast API gives up to this many past days. */
    const val PAST_DAYS_MAX = 92
    /** Not judged this long after landing: unknown. */
    const val PENDING_MS = 7 * 24 * 3_600_000L
    private const val DAY_MS = 24 * 3_600_000L

    /**
     * The zone of a forecast or a judgement: the IANA zone when it reads (review fix: right on either side of a clock
     * change), else the single UTC offset given, else null.
     */
    fun zoneOf(timezone: String?, utcOffsetS: Int?): java.time.ZoneId? =
        timezone?.takeIf { it.isNotBlank() }?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() }
            ?: utcOffsetS?.let { runCatching { java.time.ZoneOffset.ofTotalSeconds(it) }.getOrNull() }

    /** Local "yyyy-MM-ddTHH" of [ms] in [zone]. */
    fun localHour(ms: Long, zone: java.time.ZoneId): String =
        java.time.Instant.ofEpochMilli(ms).atZone(zone).format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH", Locale.US))

    /** The forecast hour a take-off at [takeoffMs] falls in, by the place's local time then; null when not in [f]. */
    fun hourOf(f: WeatherForecast, takeoffMs: Long): com.paraglidingatlas.garud.data.WeatherHour? {
        val local = zoneOf(f.timezone, f.utcOffsetS)?.let { localHour(takeoffMs, it) } ?: Weather.localNow(f, takeoffMs)
        return f.hours.firstOrNull { it.time.startsWith(local) }
    }

    /** The newest saved forecast within [SEEN_M] of the take-off, fetched in the day before it, holding its hour. */
    fun pickSeen(saved: List<CachedForecast>, lat: Double, lon: Double, takeoffMs: Long): CachedForecast? =
        saved.filter {
            it.fetchedMs <= takeoffMs && takeoffMs - it.fetchedMs <= SEEN_MAX_AGE_MS &&
                Stats.haversine(lat, lon, it.lat, it.lon) <= SEEN_M && hourOf(it.forecast, takeoffMs) != null
        }.maxByOrNull { it.fetchedMs }

    /** Whether a flight that took off at [takeoffMs] can still be judged with `past_days` at [nowMs]. */
    fun judgeable(takeoffMs: Long, nowMs: Long): Boolean = pastDays(takeoffMs, nowMs) != null

    /** The `past_days` that reaches back to [takeoffMs] (a day spare for time zones), or null beyond [PAST_DAYS_MAX]. */
    fun pastDays(takeoffMs: Long, nowMs: Long): Int? {
        val n = Math.floorDiv(nowMs - takeoffMs, DAY_MS).toInt().coerceAtLeast(0) + 2
        return if (n > PAST_DAYS_MAX + 1) null else n.coerceAtMost(PAST_DAYS_MAX)
    }

    /**
     * Review fix: only the hourly values go or no-go judges on: wind, gusts, temperature and dew point (cloud base),
     * CAPE and boundary layer (thermals), rain chance, and the pressure levels (wind aloft).
     */
    val GONOGO_HOURLY: List<String> = listOf(
        "wind_speed_10m", "wind_gusts_10m", "temperature_2m", "dew_point_2m", "cape", "boundary_layer_height",
        "precipitation_probability"
    ) + Weather.LEVELS.flatMap { listOf("wind_speed_${it}hPa", "wind_direction_${it}hPa", "geopotential_height_${it}hPa") }

    /** The request for one or more places after the fact (Open-Meteo takes lists of places). */
    fun afterUrl(points: List<Pair<Double, Double>>, pastDays: Int): String {
        fun list(f: (Pair<Double, Double>) -> Double) = points.joinToString(",") { String.format(Locale.US, "%.4f", f(it)) }
        return "https://api.open-meteo.com/v1/forecast?latitude=${list { it.first }}&longitude=${list { it.second }}" +
            "&hourly=${GONOGO_HOURLY.joinToString(",")}&daily=sunrise,sunset&timezone=auto&forecast_days=1" +
            "&wind_speed_unit=kmh&past_days=$pastDays"
    }

    fun afterUrl(lat: Double, lon: Double, pastDays: Int) = afterUrl(listOf(lat to lon), pastDays)

    /**
     * Judges [j]'s take-off hour with [f]: the pilot's limits ([pilot]) with the currency flags, as go or no-go shows it;
     * the game's ([game]) without readiness or currency (the gate reads the flags itself). Null when [f] lacks the hour.
     */
    fun judge(
        j: Judgement, f: WeatherForecast, source: JudgeSource, fetchedMs: Long, pilot: Limits, game: Limits, nowMs: Long
    ): Judgement? {
        val h = hourOf(f, j.takeoffMs) ?: return null
        val day = f.day(h.date)
        val shown = GoNoGo.judge(h, day, j.groundM, pilot, readiness = null, currency = j.currency)
        val gameV = GoNoGo.judge(h, day, j.groundM, game)
        return j.copy(
            state = JudgeState.JUDGED, source = source, hour = h.time.take(13), utcOffsetS = f.utcOffsetS, sunset = day?.sunset,
            timezone = f.timezone.takeIf { it.isNotBlank() },
            verdict = shown.verdict, reasons = shown.reasons, limits = pilot.values,
            gameVerdict = gameV.verdict, gameReasons = gameV.reasons, gameLimits = game.values,
            fetchedMs = fetchedMs, judgedMs = nowMs
        )
    }

    /**
     * The judgement at save: [seen] judged straight away; otherwise pending when the take-off is within reach of
     * `past_days`, else unknown with no request.
     */
    fun initial(
        base: Judgement, seen: CachedForecast?, pilot: Limits, game: Limits, nowMs: Long
    ): Judgement {
        val b = base.copy(createdMs = nowMs)
        seen?.let { s -> judge(b, s.forecast, JudgeSource.SEEN, s.fetchedMs, pilot, game, nowMs)?.let { return it } }
        return b.copy(state = if (judgeable(b.takeoffMs, nowMs)) JudgeState.PENDING else JudgeState.UNKNOWN)
    }

    /** A pending judgement that waited [PENDING_MS] after landing, or can no longer be reached, becomes unknown. */
    fun expire(j: Judgement, nowMs: Long): Judgement =
        if (j.state == JudgeState.PENDING && (nowMs - j.landingMs > PENDING_MS || !judgeable(j.takeoffMs, nowMs))) j.copy(state = JudgeState.UNKNOWN)
        else j

    /**
     * Landed at [landingMs] at least [minutesBefore] before sunset, when the forecast gave a sunset; null when unknown.
     * Review fix: [landingMs] is the landing from the flight's data as it is now (a cut moves it), not the one kept in
     * judgement.json; local times in the forecast's own zone.
     */
    fun landedBeforeSunset(j: Judgement, landingMs: Long = j.landingMs, minutesBefore: Int = 30): Boolean? {
        val zone = zoneOf(j.timezone, j.utcOffsetS) ?: return null
        val set = j.sunset ?: return null
        val h = set.take(2).toIntOrNull() ?: return null
        val m = set.drop(3).take(2).toIntOrNull() ?: return null
        val land = java.time.Instant.ofEpochMilli(landingMs).atZone(zone)
        val off = java.time.Instant.ofEpochMilli(j.takeoffMs).atZone(zone)
        // Landing on a later local day than take-off (a night flight) is never before sunset.
        return land.toLocalDate() == off.toLocalDate() && land.hour * 60 + land.minute <= h * 60 + m - minutesBefore
    }

    // ---------- words ----------

    /** "13:10", the take-off in the place's local time (the phone's when the forecast gave none). */
    fun takeoffClock(j: Judgement, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String {
        // Review fix: the place's own zone (right across a clock change), else its offset, else the phone's.
        val z = zoneOf(j.timezone, j.utcOffsetS) ?: zone.toZoneId()
        return java.time.Instant.ofEpochMilli(j.takeoffMs).atZone(z).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm", com.paraglidingatlas.garud.data.Lang.locale))
    }

    /**
     * The debrief line: "Take-off 13:10: inside your limits", "Take-off 13:10: close to a limit, gusts 23 km/h, your
     * limit 25", "Conditions at take-off not checked yet" or "Conditions at take-off unknown".
     */
    fun line(j: Judgement?, speed: SpeedUnit = SpeedUnit.KMH, alt: AltUnit = AltUnit.M,
             zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String {
        if (j == null || j.state == JudgeState.PENDING) return tr("Conditions at take-off not checked yet")
        val v = j.verdict
        if (j.state == JudgeState.UNKNOWN || v == null) return tr("Conditions at take-off unknown")
        val head = tr("Take-off {0}: {1}", takeoffClock(j, zone), v.label.lowercase(Locale.UK))
        val main = j.reasons.firstOrNull { it.verdict == v } ?: return head
        return head + ", " + GoNoGo.text(main, speed, alt).replaceFirstChar { it.lowercase(Locale.UK) }
    }

    // ---------- file ----------

    private fun num(o: JSONObject, k: String, v: Double) { if (!v.isNaN() && !v.isInfinite()) o.put(k, v) }

    fun reasonJson(r: Reason) = JSONObject().apply {
        put("verdict", r.verdict.name)
        r.kind?.let { put("kind", it.name) }
        num(this, "value", r.value); num(this, "limit", r.limit); num(this, "heightM", r.heightM)
        if (r.note.isNotEmpty()) put("note", r.note)
    }

    fun reasonFrom(o: JSONObject): Reason? {
        val v = Verdict.entries.firstOrNull { it.name == o.optString("verdict") } ?: return null
        fun d(k: String) = if (o.has(k)) o.optDouble(k) else Double.NaN
        return Reason(v, LimitKind.entries.firstOrNull { it.name == o.optString("kind") }, d("value"), d("limit"), o.optString("note"), d("heightM"))
    }

    private fun mapJson(m: Map<LimitKind, Double>) = JSONObject().apply { m.forEach { (k, v) -> num(this, k.name, v) } }
    private fun mapFrom(o: JSONObject?): Map<LimitKind, Double> =
        o?.let { m -> LimitKind.entries.filter { m.has(it.name) }.associateWith { m.optDouble(it.name) } }.orEmpty()

    fun encode(j: Judgement): String = JSONObject().apply {
        put("version", 1)
        put("takeoffMs", j.takeoffMs); put("landingMs", j.landingMs); put("lat", j.lat); put("lon", j.lon)
        num(this, "groundM", j.groundM)
        put("state", j.state.name); put("source", j.source.name)
        j.hour?.let { put("hour", it) }
        j.utcOffsetS?.let { put("utcOffsetS", it) }
        j.sunset?.let { put("sunset", it) }
        j.verdict?.let { put("verdict", it.name) }
        put("reasons", JSONArray().apply { j.reasons.forEach { put(reasonJson(it)) } })
        put("limits", mapJson(j.limits))
        j.gameVerdict?.let { put("gameVerdict", it.name) }
        put("gameReasons", JSONArray().apply { j.gameReasons.forEach { put(reasonJson(it)) } })
        put("gameLimits", mapJson(j.gameLimits))
        put("currency", JSONArray().apply { j.currency.forEach { c -> put(JSONObject().put("kind", c.kind.name).put("line", c.line).apply { c.siteId?.let { put("site", it) } }) } })
        j.fetchedMs?.let { put("fetchedMs", it) }
        put("createdMs", j.createdMs)
        j.judgedMs?.let { put("judgedMs", it) }
        j.timezone?.let { put("timezone", it) }
        if (j.cutStamp != 0L) put("cutStamp", j.cutStamp)
    }.toString()

    fun decode(text: String): Judgement? = runCatching {
        val o = JSONObject(text)
        fun reasons(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let { r -> reasonFrom(r) } } }.orEmpty()
        val currency = o.optJSONArray("currency")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
                val c = a.optJSONObject(i) ?: return@mapNotNull null
                val k = CurrencyKind.entries.firstOrNull { it.name == c.optString("kind") } ?: return@mapNotNull null
                CurrencyFlag(k, c.optString("line"), if (c.has("site")) c.optString("site") else null)
            }
        }.orEmpty()
        Judgement(
            takeoffMs = o.getLong("takeoffMs"), landingMs = o.getLong("landingMs"), lat = o.getDouble("lat"), lon = o.getDouble("lon"),
            groundM = if (o.has("groundM")) o.optDouble("groundM") else Double.NaN,
            state = JudgeState.valueOf(o.getString("state")),
            source = JudgeSource.entries.firstOrNull { it.name == o.optString("source") } ?: JudgeSource.NONE,
            hour = if (o.has("hour")) o.optString("hour") else null,
            utcOffsetS = if (o.has("utcOffsetS")) o.optInt("utcOffsetS") else null,
            sunset = if (o.has("sunset")) o.optString("sunset") else null,
            verdict = Verdict.entries.firstOrNull { it.name == o.optString("verdict") },
            reasons = reasons("reasons"), limits = mapFrom(o.optJSONObject("limits")),
            gameVerdict = Verdict.entries.firstOrNull { it.name == o.optString("gameVerdict") },
            gameReasons = reasons("gameReasons"), gameLimits = mapFrom(o.optJSONObject("gameLimits")),
            currency = currency,
            fetchedMs = if (o.has("fetchedMs")) o.optLong("fetchedMs") else null,
            createdMs = o.optLong("createdMs"),
            judgedMs = if (o.has("judgedMs")) o.optLong("judgedMs") else null,
            timezone = if (o.has("timezone")) o.optString("timezone") else null,
            cutStamp = o.optLong("cutStamp", 0L)
        )
    }.getOrNull()

    fun read(dir: File): Judgement? = File(dir, com.paraglidingatlas.garud.data.FlightFiles.JUDGEMENT).takeIf { it.exists() }
        ?.let { runCatching { decode(it.readText()) }.getOrNull() }

    fun write(dir: File, j: Judgement) = GameFiles.writeAtomic(File(dir, com.paraglidingatlas.garud.data.FlightFiles.JUDGEMENT), encode(j))
}
