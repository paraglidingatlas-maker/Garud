package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import com.paraglidingatlas.garud.l10n.tr

/**
 * Pack A, A5 (chat 35): the forecast against what was flown, in the debrief. Three things a flight can test: how high
 * the lift went, the wind at flying height and how strong the climbs were. Each is shown as "forecast" beside "you
 * found" with a plain word, and kept, so that after a few days the pilot sees how the forecast usually compares with
 * his own days. Pure (org.json only), so it is unit-tested. Nothing here judges the pilot: a flight that stayed low
 * may have stayed low by choice, and the screens say so.
 */

/** Where the forecast values of a check came from. */
enum class CheckSource(val id: String) {
    /** The forecast Garud had downloaded on the morning of the flight. */
    KEPT("kept"),
    /** The forecast of that day as Open-Meteo keeps it (from 2022 on). */
    PAST("past"),
    /** The weather record worked out afterwards (a reanalysis): not a forecast. */
    RECORD("record");

    val label: String get() = when (this) {
        KEPT -> tr("Against the forecast Garud had that morning.")
        PAST -> tr("Against the forecast of that day, as Open-Meteo keeps it.")
        RECORD -> tr("Against the weather record worked out afterwards, not the forecast of the day: none is kept for that year.")
    }
    companion object { fun of(id: String?): CheckSource = entries.firstOrNull { it.id == id } ?: RECORD }
}

enum class CheckKind(val id: String) { HEIGHT("height"), WIND("wind"), CLIMB("climb") }

/** What the flight found against the forecast. UNKNOWN: the flight could not test it, or the forecast lacks it. */
enum class CheckVerdict(val id: String) { AS_FORECAST("as"), LESS("less"), MORE("more"), UNKNOWN("unknown") }

/**
 * One line of a check. HEIGHT: metres above sea level. WIND: km/h ([forecastDeg], [flownDeg]: where it blows from;
 * [levelM]: the height the forecast wind was read at, null for the wind near the ground). CLIMB: [forecast] is the
 * ordinal of the forecast's thermal word, [flown] the average climb in the flight's thermals, m/s.
 */
data class DayCheckRow(
    val kind: CheckKind, val forecast: Double?, val flown: Double?, val verdict: CheckVerdict,
    val forecastDeg: Double? = null, val flownDeg: Double? = null, val levelM: Double? = null
) {
    /** Flown minus forecast, when both are known and the flight could test it. */
    val diff: Double? get() = if (verdict == CheckVerdict.UNKNOWN || forecast == null || flown == null) null else flown - forecast
}

/** What the flight itself shows, in the place's local time. Heights above sea level. */
data class Flown(
    val date: String, val fromHour: Int, val toHour: Int,
    val takeoffM: Double, val maxM: Double, val meanM: Double, val airtimeS: Long,
    val windKmh: Double?, val windFromDeg: Double?, val climbMs: Double?, val thermals: Int
) {
    /** Long or high enough to say something about the day's lift. */
    val testsLift: Boolean get() = thermals >= 2 || maxM - takeoffM >= DayChecks.TEST_GAIN_M || airtimeS >= DayChecks.TEST_AIRTIME_S
}

/** A flight's check, as kept. [liftFromRecord]: the forecast had no top of lift, so that one value is from the record. */
data class DayCheck(
    val flightId: String, val startMs: Long, val date: String, val source: CheckSource,
    val word: DayWord?, val rows: List<DayCheckRow>, val liftFromRecord: Boolean = false
) {
    fun row(kind: CheckKind): DayCheckRow? = rows.firstOrNull { it.kind == kind }
    /** The lines the flight could test. */
    val tested: List<DayCheckRow> get() = rows.filter { it.verdict != CheckVerdict.UNKNOWN }
}

/** What several days say together about one kind: how many days, how many as forecast, and the middle difference. */
data class CheckHabit(val kind: CheckKind, val days: Int, val asForecast: Int, val less: Int, val more: Int, val medianDiff: Double)

object DayChecks {
    /** A flight tests the lift when it gained this much above take-off, or lasted this long, or has two thermals. */
    const val TEST_GAIN_M = 300.0
    const val TEST_AIRTIME_S = 30 * 60L
    /** The height counts as forecast within this, or 15% of the forecast lift if that is more. */
    const val HEIGHT_TOL_M = 250.0
    /** The wind counts as forecast within this, or 30% of the forecast wind if that is more. */
    const val WIND_TOL_KMH = 8.0
    /** A habit is said only from this many days. */
    const val HABIT_DAYS = 3
    /** Open-Meteo keeps past forecasts from this date on. */
    const val PAST_FROM = "2022-01-01"
    /** A kept forecast counts for a flight when it was asked for within this distance of the take-off. */
    const val NEAR_KM = 30.0
    /** A thermal that averages more than this is a fault in the height, not a climb: left out. */
    const val MAX_CLIMB_MS = 6.0
    /** "The forecast of the morning": the last download before this local hour is the one kept for a day. */
    const val KEPT_BEFORE_HOUR = 10

    /** The average climb a thermal word stands for, m/s: lower and upper edge. Starting values, not measured ones. */
    fun climbBand(t: WeatherThermals): Pair<Double, Double> = when (t) {
        WeatherThermals.NONE -> 0.0 to 0.5
        WeatherThermals.WEAK -> 0.5 to 1.2
        WeatherThermals.MODERATE -> 1.2 to 2.5
        WeatherThermals.STRONG -> 2.5 to 99.0
    }

    // ---------- the flight ----------

    /** The local date of a moment at a longitude, by the sun: enough to ask for the right day before the time zone is known. */
    fun solarDate(tMs: Long, lon: Double): String = stamp(tMs, (lon / 15.0 * 3600).roundToInt()).substringBefore('T')

    /** "2026-07-15T13": the local date and hour of a moment at a UTC offset. */
    fun localStamp(tMs: Long, utcOffsetS: Int): String = stamp(tMs, utcOffsetS)

    private fun stamp(tMs: Long, utcOffsetS: Int): String {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US)
        fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return fmt.format(java.util.Date(tMs + utcOffsetS * 1000L))
    }

    /** What [f] shows, in local time at [utcOffsetS]. Null for a flight with too few points. */
    fun flown(f: Flight, utcOffsetS: Int): Flown? {
        val s = f.samples
        if (s.size < 30) return null
        val first = stamp(s.first().t, utcOffsetS)
        val last = stamp(s.last().t, utcOffsetS)
        val alts = s.map { Circles.alt(it) }
        // Wind: the log written in flight, or worked out from the track for an imported flight.
        val winds: List<Pair<Double, Double>> = if (f.wind.isNotEmpty()) f.wind.map { it.speedMs * 3.6 to it.fromDeg }
            else runCatching { Circles.estimateWind(s) }.getOrDefault(emptyList()).map { it.speed * 3.6 to it.fromDeg }
        val speed = winds.map { it.first }.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
        val dir = if (winds.isEmpty()) null else meanDeg(winds.map { it.second })
        val thermals = runCatching { Circles.of(f) }.getOrDefault(emptyList()).filter { it.gainM >= 50 && it.durationS >= 30 && it.gainM / it.durationS <= MAX_CLIMB_MS }
        val time = thermals.sumOf { it.durationS }
        val climb = if (time > 0) thermals.sumOf { it.gainM } / time else null
        return Flown(
            first.substringBefore('T'), first.substringAfter('T').toInt(),
            if (last.substringBefore('T') == first.substringBefore('T')) last.substringAfter('T').toInt() else 23,
            alts.first(), alts.max(), alts.average(), (s.last().t - s.first().t) / 1000,
            if (winds.size >= 2) speed else null, if (winds.size >= 2) dir else null, climb, thermals.size
        )
    }

    private fun meanDeg(d: List<Double>): Double {
        val e = d.sumOf { sin(Math.toRadians(it)) }
        val n = d.sumOf { cos(Math.toRadians(it)) }
        return (Math.toDegrees(atan2(e, n)) + 360) % 360
    }

    /** The smallest angle between two directions, 0 to 180. */
    fun degApart(a: Double, b: Double): Double = abs((a - b + 540) % 360 - 180)

    // ---------- the check ----------

    /** The usable lift of one hour above the ground: the boundary layer, or the cloud base when that is lower. */
    fun liftOf(h: WeatherHour): Double? {
        val top = h.boundaryLayerM ?: return null
        val base = if (h.tempC != null && h.dewPointC != null) Weather.cloudBaseAgl(h.tempC, h.dewPointC) else null
        return if (base != null) minOf(top, base) else top
    }

    /**
     * Compares [flown] with [f] over the hours of the flight (and the hour before, as the air the flight climbed in
     * was made then). Heights in the forecast are taken as above the take-off, as on the forecast screens.
     */
    fun of(flightId: String, startMs: Long, f: WeatherForecast, flown: Flown, source: CheckSource, liftFromRecord: Boolean = false): DayCheck {
        val day = f.day(flown.date)
        val hours = f.hoursOn(flown.date).filter { it.hour in (flown.fromHour - 1)..flown.toHour }
        val rows = ArrayList<DayCheckRow>()

        // Height: the deepest usable lift in those hours, on top of the take-off.
        val lift = hours.mapNotNull { liftOf(it) }.maxOrNull()
        val top = lift?.let { flown.takeoffM + it }
        rows += DayCheckRow(CheckKind.HEIGHT, top, flown.maxM, when {
            top == null || lift == null || !flown.testsLift -> CheckVerdict.UNKNOWN
            else -> verdict(flown.maxM - top, max(HEIGHT_TOL_M, 0.15 * lift))
        })

        // Wind: the level nearest the flight's middle height; without levels, the wind near the ground (not judged).
        val levels = hours.mapNotNull { h -> Weather.levelsAbove(h, flown.takeoffM - 300).minByOrNull { abs(it.heightM - flown.meanM) } }
            .filter { abs(it.heightM - flown.meanM) < 700 }
        if (levels.isNotEmpty()) {
            val sp = levels.map { it.speedKmh }.average()
            val dir = meanDeg(levels.map { it.fromDeg })
            rows += DayCheckRow(CheckKind.WIND, sp, flown.windKmh, if (flown.windKmh == null) CheckVerdict.UNKNOWN
                else verdict(flown.windKmh - sp, max(WIND_TOL_KMH, 0.3 * sp)), dir, flown.windFromDeg, levels.map { it.heightM }.average())
        } else {
            val ground = hours.mapNotNull { h -> h.windKmh?.let { it to h.windFromDeg } }
            val sp = ground.map { it.first }.takeIf { it.isNotEmpty() }?.average()
            val dirs = ground.mapNotNull { it.second }
            rows += DayCheckRow(CheckKind.WIND, sp, flown.windKmh, CheckVerdict.UNKNOWN, if (dirs.isEmpty()) null else meanDeg(dirs), flown.windFromDeg, null)
        }

        // Climb: the strongest thermal word of those hours against the average climb in the flight's thermals.
        val word = hours.filter { it.boundaryLayerM != null }.maxOfOrNull { Weather.thermals(it, day) }
        rows += DayCheckRow(CheckKind.CLIMB, word?.ordinal?.toDouble(), flown.climbMs, when {
            word == null || flown.climbMs == null || flown.thermals < 2 -> CheckVerdict.UNKNOWN
            flown.climbMs < climbBand(word).first -> CheckVerdict.LESS
            flown.climbMs > climbBand(word).second -> CheckVerdict.MORE
            else -> CheckVerdict.AS_FORECAST
        })

        val air = runCatching { DayAirs.of(f, flown.date, flown.takeoffM) }.getOrNull()
        return DayCheck(flightId, startMs, flown.date, source, air?.word, rows, liftFromRecord)
    }

    private fun verdict(diff: Double, tol: Double): CheckVerdict = when {
        diff < -tol -> CheckVerdict.LESS
        diff > tol -> CheckVerdict.MORE
        else -> CheckVerdict.AS_FORECAST
    }

    // ---------- words ----------

    /** One line over the check: what the flight found, all in all. */
    fun head(c: DayCheck): String {
        val t = c.tested
        return when {
            t.isEmpty() -> tr("This flight could not test the forecast")
            t.all { it.verdict == CheckVerdict.AS_FORECAST } -> tr("The day was about as forecast")
            t.none { it.verdict == CheckVerdict.AS_FORECAST } && t.all { it.verdict == CheckVerdict.LESS } -> tr("You found less than forecast")
            t.none { it.verdict == CheckVerdict.AS_FORECAST } && t.all { it.verdict == CheckVerdict.MORE } -> tr("You found more than forecast")
            else -> tr("Partly as forecast")
        }
    }

    /** The word beside a line. */
    fun word(r: DayCheckRow): String = when (r.verdict) {
        CheckVerdict.AS_FORECAST -> tr("As forecast")
        CheckVerdict.UNKNOWN -> tr("Not tested")
        CheckVerdict.LESS -> when (r.kind) { CheckKind.HEIGHT -> tr("You stayed lower"); CheckKind.WIND -> tr("Less wind"); CheckKind.CLIMB -> tr("Weaker climbs") }
        CheckVerdict.MORE -> when (r.kind) { CheckKind.HEIGHT -> tr("Higher than forecast"); CheckKind.WIND -> tr("More wind"); CheckKind.CLIMB -> tr("Stronger climbs") }
    }

    /** Why a line could not be tested, or what to keep in mind about it. Null: nothing to add. */
    fun note(r: DayCheckRow): String? = when {
        r.kind == CheckKind.HEIGHT && r.forecast == null -> tr("No top of lift is kept for that day.")
        r.kind == CheckKind.HEIGHT && r.verdict == CheckVerdict.UNKNOWN -> tr("A short flight near the hill does not test how high the lift went.")
        r.kind == CheckKind.HEIGHT && r.verdict == CheckVerdict.LESS -> tr("The lift may have been lower, or you left the climbs before the top. Only you know which.")
        r.kind == CheckKind.WIND && r.flown == null -> tr("Garud measures the wind from your circles: too few on this flight.")
        r.kind == CheckKind.WIND && r.levelM == null -> tr("Only the wind near the ground is kept for that day, so it is shown but not compared.")
        r.kind == CheckKind.CLIMB && r.verdict == CheckVerdict.UNKNOWN -> tr("Fewer than two thermals: too few to compare.")
        else -> null
    }

    /** "Weak", "Moderate": the forecast's thermal word of a climb line. */
    fun climbWord(r: DayCheckRow): String? = r.forecast?.let { WeatherThermals.entries.getOrNull(it.roundToInt())?.label }

    // ---------- several days together ----------

    /** What the kept checks say together about [kind]; null under [HABIT_DAYS] days that tested it. */
    fun habit(checks: List<DayCheck>, kind: CheckKind): CheckHabit? {
        val rows = checks.mapNotNull { it.row(kind) }.filter { it.verdict != CheckVerdict.UNKNOWN }
        if (rows.size < HABIT_DAYS) return null
        val diffs = rows.mapNotNull { it.diff }.sorted()
        return CheckHabit(kind, rows.size, rows.count { it.verdict == CheckVerdict.AS_FORECAST }, rows.count { it.verdict == CheckVerdict.LESS },
            rows.count { it.verdict == CheckVerdict.MORE }, if (diffs.isEmpty()) 0.0 else diffs[diffs.size / 2])
    }

    /**
     * A habit in a sentence, with the figure in the pilot's units ([amount] writes a difference of metres, km/h or
     * m/s). Says "about as forecast" when the middle day is inside the tolerance.
     */
    fun habitText(h: CheckHabit, amount: (Double) -> String): String {
        val big = when (h.kind) { CheckKind.HEIGHT -> HEIGHT_TOL_M; CheckKind.WIND -> WIND_TOL_KMH; CheckKind.CLIMB -> 0.5 }
        val d = h.medianDiff
        return when (h.kind) {
            CheckKind.HEIGHT -> when {
                d < -big -> tr("Height: on your {0} days you topped out about {1} under the forecast.", h.days, amount(-d))
                d > big -> tr("Height: on your {0} days you got about {1} over the forecast.", h.days, amount(d))
                else -> tr("Height: on your {0} days the forecast was about right.", h.days)
            }
            CheckKind.WIND -> when {
                d < -big -> tr("Wind: on your {0} days it was about {1} less than forecast.", h.days, amount(-d))
                d > big -> tr("Wind: on your {0} days it was about {1} more than forecast.", h.days, amount(d))
                else -> tr("Wind: on your {0} days the forecast was about right.", h.days)
            }
            CheckKind.CLIMB -> when {
                h.less * 2 > h.days -> tr("Climbs: weaker than forecast on {0} of your {1} days.", h.less, h.days)
                h.more * 2 > h.days -> tr("Climbs: stronger than forecast on {0} of your {1} days.", h.more, h.days)
                else -> tr("Climbs: as forecast on {0} of your {1} days.", h.asForecast, h.days)
            }
        }
    }

    // ---------- past days from Open-Meteo ----------

    private fun point(lat: Double, lon: Double) =
        "latitude=${"%.4f".format(Locale.US, lat)}&longitude=${"%.4f".format(Locale.US, lon)}"
    private const val TAIL = "&daily=sunrise,sunset&timezone=auto&wind_speed_unit=kmh"
    private val GROUND = listOf(
        "wind_speed_10m", "wind_direction_10m", "wind_gusts_10m", "temperature_2m", "dew_point_2m",
        "boundary_layer_height", "cloud_cover_low", "precipitation"
    )
    private val LEVELS = Weather.LEVELS.flatMap { listOf("wind_speed_${it}hPa", "wind_direction_${it}hPa", "geopotential_height_${it}hPa") }

    /** The forecast of a past day as Open-Meteo keeps it: the same values as the live forecast. */
    fun pastUrl(lat: Double, lon: Double, date: String): String =
        "https://historical-forecast-api.open-meteo.com/v1/forecast?${point(lat, lon)}&start_date=$date&end_date=$date" +
            "&hourly=${(GROUND + listOf("cape", "lifted_index", "precipitation_probability") + LEVELS).joinToString(",")}$TAIL"

    /** The weather record of a past day. [levels] false: without the winds by height, for when the record refuses them. */
    fun recordUrl(lat: Double, lon: Double, date: String, levels: Boolean = true): String =
        "https://archive-api.open-meteo.com/v1/archive?${point(lat, lon)}&start_date=$date&end_date=$date" +
            "&hourly=${(GROUND + if (levels) LEVELS else emptyList()).joinToString(",")}$TAIL"

    /** Puts the record's top of lift into a past forecast that has none. True in the pair when anything was filled. */
    fun fillLift(f: WeatherForecast, record: WeatherForecast?): Pair<WeatherForecast, Boolean> {
        if (record == null || f.hours.none { it.boundaryLayerM == null }) return f to false
        val by = record.hours.associateBy { it.time }
        var filled = false
        val hours = f.hours.map { h ->
            val b = by[h.time]?.boundaryLayerM
            if (h.boundaryLayerM == null && b != null) { filled = true; h.copy(boundaryLayerM = b) } else h
        }
        return f.copy(hours = hours) to filled
    }

    // ---------- kept as a small file ----------

    private fun num(v: Double?): Any = v ?: JSONObject.NULL
    private fun dbl(o: JSONObject, k: String): Double? = if (o.isNull(k)) null else o.optDouble(k).takeIf { !it.isNaN() }

    fun toJson(c: DayCheck): String = JSONObject()
        .put("v", 1).put("id", c.flightId).put("startMs", c.startMs).put("date", c.date).put("source", c.source.id)
        .put("word", c.word?.name ?: JSONObject.NULL).put("liftFromRecord", c.liftFromRecord)
        .put("rows", JSONArray().also { a ->
            c.rows.forEach { r ->
                a.put(JSONObject().put("kind", r.kind.id).put("forecast", num(r.forecast)).put("flown", num(r.flown)).put("verdict", r.verdict.id)
                    .put("forecastDeg", num(r.forecastDeg)).put("flownDeg", num(r.flownDeg)).put("levelM", num(r.levelM)))
            }
        }).toString()

    fun fromJson(text: String): DayCheck? = try {
        val o = JSONObject(text)
        val a = o.getJSONArray("rows")
        DayCheck(
            o.getString("id"), o.getLong("startMs"), o.getString("date"), CheckSource.of(o.optString("source")),
            o.optString("word", "").let { w -> DayWord.entries.firstOrNull { it.name == w } },
            (0 until a.length()).mapNotNull { i ->
                val r = a.getJSONObject(i)
                val kind = CheckKind.entries.firstOrNull { it.id == r.optString("kind") } ?: return@mapNotNull null
                DayCheckRow(kind, dbl(r, "forecast"), dbl(r, "flown"), CheckVerdict.entries.firstOrNull { it.id == r.optString("verdict") } ?: CheckVerdict.UNKNOWN,
                    dbl(r, "forecastDeg"), dbl(r, "flownDeg"), dbl(r, "levelM"))
            },
            o.optBoolean("liftFromRecord", false)
        )
    } catch (e: Exception) { null }
}
