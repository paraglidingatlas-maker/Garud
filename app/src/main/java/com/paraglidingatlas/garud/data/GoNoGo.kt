package com.paraglidingatlas.garud.data

import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** Wave 7, 7.1: green, yellow or red for one hour. Never "safe": a guide, the pilot decides on the hill. */
enum class Verdict(val label: String, val short: String) {
    GO(tr("Inside your limits"), "Go"),
    CLOSE(tr("Close to a limit"), tr("Care")),
    NOGO(tr("Outside your limits"), "No-go")
}

/**
 * One reason for a verdict: a limit near or broken (with its value and the limit), a value the forecast does not give
 * ([missing]: [value] is NaN), or a readiness or currency note. [heightM]: the real height of the wind-aloft level.
 */
data class Reason(
    val verdict: Verdict,
    val kind: LimitKind? = null,
    val value: Double = Double.NaN,
    val limit: Double = Double.NaN,
    val note: String = "",
    val heightM: Double = Double.NaN
) {
    val missing: Boolean get() = kind != null && value.isNaN()
}

/** Today's readiness as go or no-go reads it: the score of today's check, and whether it is low. */
data class ReadinessNote(val score: Int, val sample: Boolean = false) {
    val low: Boolean get() = score < GoNoGo.LOW_READINESS
    val line: String get() = tr("Readiness {0} today", score) + (if (low) tr(", lower than usual") else "") + (if (sample) " (sample)" else "")
}

/**
 * The verdict for one hour, its reasons (worst first) and the forecast values it was judged on (null when missing).
 * [aloftM]: the height of the level the wind aloft was read at (null when no level is near 1500 m).
 */
data class HourVerdict(
    val hour: Int,
    val verdict: Verdict,
    val reasons: List<Reason>,
    val values: Map<LimitKind, Double?>,
    val aloftM: Double? = null
)

/** A run of hours, [startHour] to [endHour] (exclusive), all at [verdict] or better. */
data class Window(val startHour: Int, val endHour: Int, val verdict: Verdict) {
    val hours: Int get() = endHour - startHour
    /** "11:00 to 15:00". */
    val text: String get() = String.format(Locale.UK, "%02d:00 to %02d:00", startHour, endHour)
}

/** One day from 09:00 to 18:00: the hours judged, and the best window from [fromHour] on (today: from now). */
data class DayPlan(val date: String, val hours: List<HourVerdict>, val best: Window?, val fromHour: Int = GoNoGo.FIRST_HOUR) {
    /** The day's verdict: the best window's, or null when no hour is left to judge. */
    val verdict: Verdict? get() = best?.verdict ?: hours.filter { it.hour >= fromHour }.takeIf { it.isNotEmpty() }?.let { Verdict.NOGO }
}

object GoNoGo {
    const val FIRST_HOUR = 9
    const val LAST_HOUR = 18
    /** Within this share of a limit (15%) counts as close. */
    const val NEAR = 0.15
    /** A readiness score under this counts as low (70 is the pilot's usual). */
    const val LOW_READINESS = 60
    const val ALOFT_M = 1500.0

    /**
     * The level the wind aloft is read at: the one nearest 1500 m and within 700 m of it, above the ground. Null when
     * there is none (a high take-off with only the 700 hPa level above it): then the wind aloft is missing, not guessed.
     */
    fun aloftLevel(h: WeatherHour, groundM: Double): WeatherLevel? = Weather.levelNear(h, ALOFT_M, groundM)

    /**
     * The forecast values each limit is judged on (null when the forecast does not give one). Thermals as a
     * [WeatherThermals] ordinal (none at night; missing in daylight without a boundary layer); cloud base above the ground.
     */
    fun values(h: WeatherHour, day: WeatherDay?, groundM: Double): Map<LimitKind, Double?> {
        val aloft = aloftLevel(h, groundM)
        val thermals = if (Weather.daylight(h, day) && h.boundaryLayerM == null) null else Weather.thermals(h, day).ordinal.toDouble()
        return mapOf(
            LimitKind.WIND to h.windKmh,
            LimitKind.GUST to h.gustKmh,
            LimitKind.SPREAD to if (h.windKmh != null && h.gustKmh != null) max(0.0, h.gustKmh - h.windKmh) else null,
            LimitKind.WIND_ALOFT to aloft?.speedKmh,
            LimitKind.THERMALS to thermals,
            LimitKind.BASE to if (h.tempC != null && h.dewPointC != null) Weather.cloudBaseAgl(h.tempC, h.dewPointC) else null,
            LimitKind.RAIN to h.rainProbPct
        )
    }

    /** Where one value sits against its limit. */
    fun against(kind: LimitKind, value: Double, limit: Double): Verdict = when {
        kind == LimitKind.THERMALS -> if (value.roundToInt() > limit.roundToInt()) Verdict.NOGO else Verdict.GO
        kind.isMax && value > limit -> Verdict.NOGO
        // A limit of 0 (no rain at all): 0 is inside it, not close to it.
        kind.isMax && value > 0 && value >= limit * (1 - NEAR) -> Verdict.CLOSE
        !kind.isMax && value < limit -> Verdict.NOGO
        !kind.isMax && value < limit * (1 + NEAR) -> Verdict.CLOSE
        else -> Verdict.GO
    }

    /**
     * Judges one forecast hour: red when any limit is broken, yellow when one is within 15% of its limit, or a value
     * is missing from the forecast (an hour that cannot be checked is never green), or a currency flag applies (never
     * red on its own), else green. Pack B: readiness is no longer part of the verdict. No study links a readiness score
     * to piloting, so flight form is shown beside the verdict and never inside it; [readiness] is kept for old callers. The gust spread is not reported missing on its own:
     * it is missing only when the wind or the gusts are, which are reported.
     */
    fun judge(
        h: WeatherHour, day: WeatherDay?, groundM: Double, limits: Limits,
        readiness: ReadinessNote? = null, currency: List<CurrencyFlag> = emptyList()
    ): HourVerdict {
        val values = values(h, day, groundM)
        val aloftM = aloftLevel(h, groundM)?.heightM
        val reasons = ArrayList<Reason>()
        for (k in LimitKind.entries) {
            val v = values[k]
            val at = if (k == LimitKind.WIND_ALOFT) aloftM ?: Double.NaN else Double.NaN
            if (v == null) {
                if (k != LimitKind.SPREAD) reasons += Reason(Verdict.CLOSE, k, Double.NaN, limits[k], heightM = at)
                continue
            }
            val verdict = against(k, v, limits[k])
            if (verdict != Verdict.GO) reasons += Reason(verdict, k, v, limits[k], heightM = at)
        }
        currency.forEach { reasons += Reason(Verdict.CLOSE, note = it.line) }
        val verdict = reasons.maxOfOrNull { it.verdict } ?: Verdict.GO
        return HourVerdict(h.hour, verdict, reasons.sortedByDescending { it.verdict }, values, aloftM)
    }

    /** The best window: the longest run of green hours from [fromHour]; without one, the longest run of yellow or better. */
    fun bestWindow(hours: List<HourVerdict>, fromHour: Int = FIRST_HOUR): Window? {
        val left = hours.filter { it.hour >= fromHour }.sortedBy { it.hour }
        for (target in listOf(Verdict.GO, Verdict.CLOSE)) {
            var best: Window? = null
            var start = -1
            var prev = -2
            fun close(end: Int) {
                if (start >= 0 && (best == null || end - start > best!!.hours)) best = Window(start, end, target)
                start = -1
            }
            for (h in left) {
                val ok = h.verdict <= target
                if (ok && start >= 0 && h.hour != prev + 1) close(prev + 1)
                if (ok && start < 0) start = h.hour
                if (!ok) close(prev + 1)
                prev = h.hour
            }
            close(prev + 1)
            if (best != null) return best
        }
        return null
    }

    /** One day of [f], 09:00 to 18:00. Readiness is used only for today ([isToday]). */
    fun day(
        f: WeatherForecast, date: String, groundM: Double, limits: Limits,
        readiness: ReadinessNote? = null, currency: List<CurrencyFlag> = emptyList(),
        isToday: Boolean = false, fromHour: Int = FIRST_HOUR
    ): DayPlan {
        val d = f.day(date)
        val hours = f.hoursOn(date).filter { it.hour in FIRST_HOUR..LAST_HOUR }
            .map { judge(it, d, groundM, limits, if (isToday) readiness else null, currency) }
        val from = max(fromHour, FIRST_HOUR)
        return DayPlan(date, hours, bestWindow(hours, from), from)
    }

    /** Today and the next days of [f] (up to [count]), today's best window counted from the hour now. */
    fun days(
        f: WeatherForecast, groundM: Double, limits: Limits, nowMs: Long,
        readiness: ReadinessNote? = null, currency: List<CurrencyFlag> = emptyList(), count: Int = 2
    ): List<DayPlan> {
        val now = Weather.localNow(f, nowMs)
        val today = now.substringBefore('T')
        val hourNow = now.substringAfter('T').toIntOrNull() ?: 0
        return f.dates.filter { it >= today }.take(count).map { date ->
            if (date == today) day(f, date, groundM, limits, readiness, currency, isToday = true, fromHour = hourNow)
            else day(f, date, groundM, limits, readiness, currency)
        }
    }

    // ---------- words ----------

    /**
     * "Gusts 28 km/h, your limit 25", in the pilot's units; "Gusts: no forecast" for a missing value; readiness and
     * currency reasons as they are.
     */
    fun text(r: Reason, speed: SpeedUnit = SpeedUnit.KMH, alt: AltUnit = AltUnit.M): String {
        val k = r.kind ?: return r.note
        if (r.missing) return tr("{0}: no forecast", missingWord(k))
        return when (k) {
            LimitKind.THERMALS -> tr("Thermals {0}, your limit {1}", thermalWord(r.value), thermalWord(r.limit))
            LimitKind.BASE -> tr("Cloud base {0} above take-off, your limit {1}", height(r.value, alt), height(r.limit, alt, false))
            LimitKind.RAIN -> tr("Rain chance {0}%, your limit {1}", r.value.roundToInt(), r.limit.roundToInt())
            LimitKind.WIND_ALOFT -> tr("{0} {1}, your limit {2}", aloftWord(r.heightM, alt), speed(r.value, speed), speed(r.limit, speed, false))
            else -> tr("{0} {1}, your limit {2}", word(k), speed(r.value, speed), speed(r.limit, speed, false))
        }
    }

    /** "Wind at 1 520 m": the real height of the level read (sea level), or the nominal 1500 m when unknown. */
    fun aloftWord(heightM: Double?, alt: AltUnit = AltUnit.M): String =
        tr("Wind at ") + height(heightM?.takeIf { !it.isNaN() } ?: ALOFT_M, alt)

    private fun missingWord(k: LimitKind) = when (k) {
        LimitKind.THERMALS -> tr("Thermals")
        LimitKind.BASE -> tr("Cloud base")
        LimitKind.RAIN -> tr("Rain chance")
        else -> word(k)
    }

    /** A value with its unit, for the hour's list: "18 km/h", "Moderate", "1 250 m", "20%". */
    fun valueText(k: LimitKind, v: Double, speed: SpeedUnit = SpeedUnit.KMH, alt: AltUnit = AltUnit.M): String = when (k) {
        LimitKind.THERMALS -> thermalWord(v).replaceFirstChar { it.uppercase() }
        LimitKind.BASE -> height(v, alt)
        LimitKind.RAIN -> "${v.roundToInt()}%"
        else -> speed(v, speed)
    }

    private fun word(k: LimitKind) = when (k) {
        LimitKind.WIND -> tr("Wind")
        LimitKind.GUST -> tr("Gusts")
        LimitKind.SPREAD -> tr("Gust spread")
        LimitKind.WIND_ALOFT -> tr("Wind at 1500 m")
        else -> k.label
    }

    fun thermalWord(v: Double): String = when (v.roundToInt().coerceIn(0, 3)) {
        0 -> "none"
        1 -> "weak"
        2 -> "moderate"
        else -> "strong"
    }

    fun speedOf(kmh: Double, u: SpeedUnit): Double = when (u) {
        SpeedUnit.KMH -> kmh
        SpeedUnit.MPH -> kmh / 1.609344
        SpeedUnit.KT -> kmh / 1.852
    }

    private fun speed(kmh: Double, u: SpeedUnit, unit: Boolean = true) =
        "${speedOf(kmh, u).roundToInt()}" + if (unit) " ${u.label}" else ""

    private fun height(m: Double, u: AltUnit, unit: Boolean = true): String {
        val v = (if (u == AltUnit.FT) m * 3.28084 else m).roundToInt()
        val s = String.format(Locale.US, "%,d", v).replace(',', ' ')
        return s + if (unit) " ${u.label}" else ""
    }

    /** "Best today 11:00 to 15:00, inside your limits" or "Nothing inside your limits today". */
    fun dayLine(p: DayPlan, dayName: String): String {
        val b = p.best
        return when {
            p.hours.none { it.hour >= p.fromHour } -> tr("No hours left to judge {0}", dayName)
            b == null -> tr("Nothing inside your limits {0}", dayName)
            else -> tr("Best {0} {1}, {2}", dayName, b.text, b.verdict.label.lowercase())
        }
    }

    // ---------- sample forecast (demo mode) ----------

    /**
     * An invented three-day forecast for demo mode, starting on local [date] ("2026-12-24"): a light morning, gusty
     * early afternoon, a windier second day and rain on the third afternoon. [variant] shifts it so places
     * differ; [utcOffsetS] is the phone's, so "now" falls on the right hour. Marked sample by the caller.
     */
    fun sample(date: String, variant: Int = 0, utcOffsetS: Int = 0): WeatherForecast {
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"), Locale.US)
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        cal.time = runCatching { fmt.parse(date) }.getOrNull() ?: java.util.Date(0)
        val hours = ArrayList<WeatherHour>()
        val days = ArrayList<WeatherDay>()
        val shift = (variant % 5) * 1.5
        for (d in 0 until 3) {
            val ds = fmt.format(cal.time)
            days += WeatherDay(ds, "06:30", "18:40")
            for (h in 0 until 24) {
                // Wind builds through the day, peaking around 15:00.
                val bump = max(0.0, cos((h - 15) / 24.0 * 2 * Math.PI)) // 0 at night, 1 at 15:00
                val base = when (d) { 0 -> 6.0; 1 -> 11.0; else -> 8.0 } + shift
                val wind = base + 12 * bump * bump
                val gust = wind + 4 + 8 * bump * bump + (if (d == 1) 4 else 0)
                val blh = if (h in 9..17) 400 + 1800 * bump else 200.0
                val rain = if (d == 2 && h >= 13) 55.0 else 5.0 + 5 * bump
                val levels = listOf(
                    WeatherLevel(925, 790.0, wind + 2, 270.0),
                    WeatherLevel(850, 1520.0, wind + 8 + d * 4, 265.0),
                    WeatherLevel(700, 3150.0, wind + 15, 260.0)
                )
                hours += WeatherHour(
                    String.format(Locale.US, "%sT%02d:00", ds, h), wind, 270.0, gust, levels,
                    18.0 + 10 * bump, 9.0, if (h in 11..15) 350.0 else 50.0, blh, 10.0, rain, if (rain > 30) 0.6 else 0.0
                )
            }
            cal.add(java.util.Calendar.DAY_OF_MONTH, 1)
        }
        return WeatherForecast(0.0, 0.0, 0.0, "", utcOffsetS, hours, days)
    }
}
