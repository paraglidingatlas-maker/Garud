package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/**
 * Pack A (chat 33): "a forecast a new pilot can read". The day's air in a few plain values (one word for the day, how
 * high the lift goes, cloud base, the risk of overdevelopment and from when), how many forecast models agree, the one
 * thing in the way of flying, and the wind by height as rows. Pure (org.json only), so it is unit-tested.
 * Every value is a rough guide worked out from a forecast model: the screens say so.
 */

/** One word for the day's thermal air, worst to best. Never "safe": it describes the air, not the pilot. */
enum class DayWord(val label: String) {
    POOR(tr("Poor")), WEAK(tr("Weak")), FAIR(tr("Fair")), GOOD(tr("Good")), VERY_GOOD(tr("Very good"))
}

/** The chance that clouds overdevelop into showers or storms. */
enum class OdRisk(val label: String) { LOW(tr("Low")), MEDIUM(tr("Medium")), HIGH(tr("High")) }

/**
 * The air of one day above a site. Heights are above the take-off. [liftM] is the usable height: the top of the
 * lift, or the cloud base when that is lower. Null values: the forecast did not give them.
 */
data class DayAir(
    val date: String,
    val word: DayWord?,
    val topOfLiftM: Double?,
    val cloudBaseM: Double?,
    val liftM: Double?,
    val peakHour: Int?,
    val odRisk: OdRisk?,
    val odFromHour: Int?,
    /** What pulled the word down, as short texts ("strong wind at 1 500 m"). */
    val downs: List<String> = emptyList()
)

/** One hour of one forecast model, with only what is compared between models or filled in from them. */
data class ModelHour(
    val time: String, val windKmh: Double?, val gustKmh: Double?, val rainMm: Double?,
    val boundaryLayerM: Double?, val capeJkg: Double?, val liftedIndex: Double?
) {
    val date: String get() = time.substringBefore('T')
    val hour: Int get() = time.substringAfter('T').take(2).toIntOrNull() ?: 0
}

/** The same hours from several forecast models, by model name. */
data class ModelSet(val runs: Map<String, List<ModelHour>>)

/** How many of the models with values for a day say the same as the main forecast ([agree] of [of]). */
data class Agreement(val agree: Int, val of: Int) {
    val line: String get() = tr("{0} of {1} forecasts agree", agree, of)
    /** Less than two in three agreeing: worth a warning. */
    val weak: Boolean get() = agree * 3 < of * 2
}

/** The one thing in the way: the reason, the hour it is at its worst, and when the best window opens (null: it does not). */
data class Blocker(val reason: Reason, val hour: Int, val untilHour: Int?)

/** One height of the wind table: its label height above sea level (null: at take-off) and a cell per hour. */
data class WindRow(val heightM: Double?, val cells: List<WindCell>)

/** Wind in one hour at one height, judged against the pilot's limit for that height. Null speed: no forecast. */
data class WindCell(val hour: Int, val speedKmh: Double?, val fromDeg: Double?, val verdict: Verdict?)

object DayAirs {
    /** The hours the day's air is read from: late morning to late afternoon. */
    const val FIRST = 10
    const val LAST = 17
    /** The German federation's marks for the usable height above take-off: fine from 1000 m, good from 1500 m. */
    const val LIFT_OK_M = 1000.0
    const val LIFT_GOOD_M = 1500.0
    /** Wind near 1500 m above this makes thermals broken and drifting: the word drops one step. */
    const val ALOFT_ROUGH_KMH = 30.0

    /** The models compared with the main forecast. Names as Open-Meteo takes them. */
    val MODELS = listOf("icon_seamless", "gfs_seamless", "ecmwf_ifs")
    private val MODEL_HOURLY = listOf("wind_speed_10m", "wind_gusts_10m", "precipitation", "boundary_layer_height", "cape", "lifted_index")

    /** The second request: a few values from each model for the same three days. */
    fun modelsUrl(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${"%.4f".format(java.util.Locale.US, lat)}" +
            "&longitude=${"%.4f".format(java.util.Locale.US, lon)}" +
            "&hourly=${MODEL_HOURLY.joinToString(",")}&models=${MODELS.joinToString(",")}" +
            "&timezone=auto&forecast_days=3&wind_speed_unit=kmh"

    /**
     * Reads the several-model answer: each value comes as "name_model" ("wind_speed_10m_gfs_seamless"). With one
     * model only, Open-Meteo leaves the model name off; that is read too. Models with no values at all are left out.
     */
    fun parseModels(json: String): ModelSet {
        val h = JSONObject(json).getJSONObject("hourly")
        val times = h.getJSONArray("time")
        fun num(a: JSONArray?, i: Int): Double? =
            if (a == null || i >= a.length() || a.isNull(i)) null else a.optDouble(i).takeIf { !it.isNaN() }
        val runs = LinkedHashMap<String, List<ModelHour>>()
        for (m in MODELS) {
            fun col(name: String): JSONArray? = h.optJSONArray("${name}_$m") ?: if (MODELS.size == 1) h.optJSONArray(name) else null
            val cols = MODEL_HOURLY.associateWith { col(it) }
            if (cols.values.all { it == null }) continue
            val hours = (0 until times.length()).map { i ->
                ModelHour(
                    times.getString(i), num(cols["wind_speed_10m"], i), num(cols["wind_gusts_10m"], i), num(cols["precipitation"], i),
                    num(cols["boundary_layer_height"], i), num(cols["cape"], i), num(cols["lifted_index"], i)
                )
            }
            if (hours.any { it.windKmh != null || it.boundaryLayerM != null }) runs[m] = hours
        }
        return ModelSet(runs)
    }

    /**
     * Fills what the main forecast lacks (boundary layer, CAPE, lifted index) from the first model that has it for
     * that hour. The regional models behind the main forecast in Europe give no boundary layer; the global ones do.
     */
    fun fill(f: WeatherForecast, models: ModelSet?): WeatherForecast {
        if (models == null || models.runs.isEmpty()) return f
        val byTime = models.runs.values.map { run -> run.associateBy { it.time } }
        fun <T> first(time: String, pick: (ModelHour) -> T?): T? = byTime.firstNotNullOfOrNull { it[time]?.let(pick) }
        return f.copy(hours = f.hours.map { h ->
            if (h.boundaryLayerM != null && h.capeJkg != null && h.liftedIndex != null) h
            else h.copy(
                boundaryLayerM = h.boundaryLayerM ?: first(h.time) { it.boundaryLayerM },
                capeJkg = h.capeJkg ?: first(h.time) { it.capeJkg },
                liftedIndex = h.liftedIndex ?: first(h.time) { it.liftedIndex }
            )
        })
    }

    // ---------- the day's air ----------

    /** The risk of overdevelopment in one hour: from CAPE and the lifted index. Null when the forecast gives neither. */
    fun odRisk(capeJkg: Double?, liftedIndex: Double?): OdRisk? {
        if (capeJkg == null && liftedIndex == null) return null
        val cape = capeJkg ?: 0.0
        val li = liftedIndex ?: 0.0
        return when {
            cape >= 1000 || li <= -4 -> OdRisk.HIGH
            cape >= 400 || li <= -2 -> OdRisk.MEDIUM
            else -> OdRisk.LOW
        }
    }

    /** The word for a usable height above take-off, before anything pulls it down. */
    fun wordFor(liftM: Double): DayWord = when {
        liftM < 400 -> DayWord.POOR
        liftM < LIFT_OK_M -> DayWord.WEAK
        liftM < LIFT_GOOD_M -> DayWord.FAIR
        liftM < 2000 -> DayWord.GOOD
        else -> DayWord.VERY_GOOD
    }

    /**
     * The air of [date] above a site at [groundM]: the deepest boundary layer between 10:00 and 17:00 in daylight is
     * the top of the lift; cloud base is read at that hour; the usable height is the lower of the two. The word comes
     * from the usable height and drops a step each for a high risk of overdevelopment, rough wind near 1500 m and
     * likely rain (60% or more at that hour).
     */
    fun of(f: WeatherForecast, date: String, groundM: Double): DayAir {
        val day = f.day(date)
        val hours = f.hoursOn(date).filter { it.hour in FIRST..LAST && Weather.daylight(it, day) }
        val peak = hours.filter { it.boundaryLayerM != null }.maxByOrNull { it.boundaryLayerM!! }
        val top = peak?.boundaryLayerM
        val baseHour = peak ?: hours.firstOrNull { it.hour == 14 } ?: hours.lastOrNull()
        val base = baseHour?.let { h -> if (h.tempC != null && h.dewPointC != null) Weather.cloudBaseAgl(h.tempC, h.dewPointC) else null }
        val lift = when {
            top != null && base != null -> minOf(top, base)
            else -> top
        }
        // Overdevelopment: judged from 10:00 to 20:00, the evening included.
        val late = f.hoursOn(date).filter { it.hour in FIRST..20 }
        val risks = late.map { it.hour to odRisk(it.capeJkg, it.liftedIndex) }.filter { it.second != null }
        val risk = risks.maxOfOrNull { it.second!! }
        val from = if (risk != null && risk != OdRisk.LOW) risks.firstOrNull { it.second!! >= OdRisk.MEDIUM }?.first else null

        val downs = ArrayList<String>()
        var word = lift?.let { wordFor(it) }
        if (word != null) {
            if (risk == OdRisk.HIGH) downs += tr("high risk of overdevelopment")
            val aloft = peak?.let { GoNoGo.aloftLevel(it, groundM) }
            if (aloft != null && aloft.speedKmh >= ALOFT_ROUGH_KMH) downs += tr("strong wind higher up")
            if ((peak?.rainProbPct ?: 0.0) >= 60) downs += tr("rain likely")
            word = DayWord.entries[(word.ordinal - downs.size).coerceAtLeast(0)]
        }
        return DayAir(date, word, top, base, lift, peak?.hour, risk, from, downs)
    }

    // ---------- do the models agree ----------

    /** Whether a run of two hours or more between 09:00 and 18:00 has wind and gusts inside the limits and no real rain. */
    private fun window(hours: List<Triple<Double?, Double?, Double?>>, limits: Limits): Boolean {
        var run = 0
        for ((wind, gust, rain) in hours) {
            val ok = wind != null && wind <= limits[LimitKind.WIND] && (gust == null || gust <= limits[LimitKind.GUST]) && (rain ?: 0.0) < 0.5
            run = if (ok) run + 1 else 0
            if (run >= 2) return true
        }
        return false
    }

    /**
     * Compares each model's answer to a plain question (is there a window of two hours or more inside the wind and
     * gust limits, without rain) with the main forecast's answer for [date]. Null with fewer than two models for the day.
     */
    fun agreement(f: WeatherForecast, models: ModelSet?, date: String, limits: Limits): Agreement? {
        if (models == null) return null
        fun span(h: Int) = h in GoNoGo.FIRST_HOUR..GoNoGo.LAST_HOUR
        val main = window(f.hoursOn(date).filter { span(it.hour) }.map { Triple(it.windKmh, it.gustKmh, it.rainMm) }, limits)
        val answers = models.runs.values.mapNotNull { run ->
            val hours = run.filter { it.date == date && span(it.hour) }
            if (hours.count { it.windKmh != null } < 6) null else window(hours.map { Triple(it.windKmh, it.gustKmh, it.rainMm) }, limits)
        }
        if (answers.size < 2) return null
        return Agreement(answers.count { it == main }, answers.size)
    }

    // ---------- the one thing in the way ----------

    /** How far past (or near) its limit a reason is: above 1 means broken. Missing values and notes count as 1. */
    private fun excess(r: Reason): Double {
        val k = r.kind ?: return 1.0
        if (r.missing || r.limit.isNaN()) return 1.0
        return when {
            k == LimitKind.THERMALS -> 1.0 + (r.value - r.limit)
            k.isMax -> if (r.limit <= 0) 2.0 else r.value / r.limit
            else -> if (r.value <= 0) 2.0 else r.limit / r.value
        }
    }

    /**
     * The one thing in the way on a day: null when the best window is green and open now. Otherwise, among the hours
     * that are not in the window (before it opens, or all that are left when there is none), the kind of reason that
     * comes up most at the worst verdict, shown at its worst hour. When the best window is only yellow, the reason comes
     * from the window's own hours.
     */
    fun blocker(p: DayPlan): Blocker? {
        val left = p.hours.filter { it.hour >= p.fromHour }
        if (left.isEmpty()) return null
        val best = p.best
        if (best != null && best.verdict == Verdict.GO && best.startHour <= left.first().hour) return null
        val from: List<HourVerdict> = when {
            best == null -> left
            best.startHour > left.first().hour -> left.filter { it.hour < best.startHour }
            else -> left.filter { it.hour >= best.startHour && it.hour < best.endHour }
        }
        val worst = from.maxOfOrNull { it.verdict } ?: return null
        if (worst == Verdict.GO) return null
        val all = from.flatMap { h -> h.reasons.filter { it.verdict == worst }.map { h.hour to it } }
        if (all.isEmpty()) return null
        // Most hours first; a real limit before a missing value or a note; then the bigger excess.
        val group = all.groupBy { it.second.kind?.name ?: it.second.note }.values
            .maxWithOrNull(compareBy({ g -> g.size }, { g -> if (g.first().second.kind != null && !g.first().second.missing) 1 else 0 }, { g -> g.maxOf { excess(it.second) } }))!!
        val pick = group.maxByOrNull { excess(it.second) }!!
        return Blocker(pick.second, pick.first, best?.startHour?.takeIf { it > left.first().hour })
    }

    /** "Wait until 13:00", "Not today" or "Take care": the headline over the reason. */
    fun blockerHead(b: Blocker, p: DayPlan, isToday: Boolean): String = when {
        b.untilHour != null -> tr("Wait until {0}", String.format(java.util.Locale.UK, "%02d:00", b.untilHour))
        p.best == null -> if (isToday) tr("Not today") else tr("Not on this day")
        else -> tr("Take care")
    }

    /** Whose limit a reason's limit is: null for a note or a missing value. */
    fun whose(r: Reason, limits: Limits): String? {
        val k = r.kind ?: return null
        if (r.missing) return null
        return if (k in limits.setByMe) tr("A limit you set yourself.")
        else tr("A starting limit for {0} wings. Set your own under Your limits.", limits.cert.label)
    }

    // ---------- wind by height ----------

    /**
     * The wind table of [date]: a row per pressure level above the ground (highest first, at most [maxLevels]) and a
     * last row for the take-off. Each cell is judged against the pilot's limit: the wind-aloft limit higher up, the
     * wind limit at take-off. The label height of a level is its middle height over the day.
     */
    fun windRows(f: WeatherForecast, date: String, groundM: Double, limits: Limits, maxLevels: Int = 5): List<WindRow> {
        val hours = (GoNoGo.FIRST_HOUR..GoNoGo.LAST_HOUR).map { hr -> hr to f.hoursOn(date).firstOrNull { it.hour == hr } }
        if (hours.all { it.second == null }) return emptyList()
        val pressures = hours.flatMap { (_, h) -> h?.let { Weather.levelsAbove(it, groundM).map { l -> l.hPa } }.orEmpty() }.distinct().sortedDescending()
        // Lowest levels first in [pressures] (highest pressure); keep the lowest [maxLevels], show highest first.
        val rows = pressures.take(maxLevels).map { p ->
            val cells = hours.map { (hr, h) ->
                val l = h?.levels?.firstOrNull { it.hPa == p && it.heightM > groundM + 100 }
                WindCell(hr, l?.speedKmh, l?.fromDeg, l?.let { GoNoGo.against(LimitKind.WIND_ALOFT, it.speedKmh, limits[LimitKind.WIND_ALOFT]) })
            }
            val heights = hours.mapNotNull { (_, h) -> h?.levels?.firstOrNull { it.hPa == p }?.heightM }.sorted()
            WindRow(heights.getOrNull(heights.size / 2), cells)
        }.reversed()
        val ground = WindRow(null, hours.map { (hr, h) ->
            WindCell(hr, h?.windKmh, h?.windFromDeg, h?.windKmh?.let { GoNoGo.against(LimitKind.WIND, it, limits[LimitKind.WIND]) })
        })
        return rows + ground
    }

    // ---------- words ----------

    /** "1 450 m" or "4 760 ft", rounded to 50 m or 100 ft. */
    fun height(m: Double, u: AltUnit): String {
        val v = if (u == AltUnit.FT) (m * 3.28084 / 100).roundToInt() * 100 else (m / 50).roundToInt() * 50
        return String.format(java.util.Locale.US, "%,d", v).replace(',', ' ') + " " + u.label
    }

    /** "Medium from 16:00", "Low", or "High from 13:00". */
    fun odText(a: DayAir): String? {
        val r = a.odRisk ?: return null
        return if (a.odFromHour != null) tr("{0} from {1}", r.label, String.format(java.util.Locale.UK, "%02d:00", a.odFromHour)) else r.label
    }

    /** What the usable height means against the two marks. */
    fun liftNote(liftM: Double): String = when {
        liftM >= LIFT_GOOD_M -> tr("Good height for going somewhere")
        liftM >= LIFT_OK_M -> tr("Enough height to stay up")
        liftM >= 400 -> tr("Low: short flights near the hill")
        else -> tr("Hardly any lift")
    }
}
