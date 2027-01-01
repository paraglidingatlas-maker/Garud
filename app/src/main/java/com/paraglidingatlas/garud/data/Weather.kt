package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt
import com.paraglidingatlas.garud.l10n.tr

/** Wind at one pressure level: its height above sea level (geopotential), speed in km/h and where it blows from. */
data class WeatherLevel(val hPa: Int, val heightM: Double, val speedKmh: Double, val fromDeg: Double)

/** One forecast hour, in the place's local time ("2026-12-24T13:00"). Missing values are null. */
data class WeatherHour(
    val time: String,
    val windKmh: Double?,
    val windFromDeg: Double?,
    val gustKmh: Double?,
    val levels: List<WeatherLevel>,
    val tempC: Double?,
    val dewPointC: Double?,
    val capeJkg: Double?,
    val boundaryLayerM: Double?,
    val cloudLowPct: Double?,
    val rainProbPct: Double?,
    val rainMm: Double?,
    /** Pack A: the lifted index, K (negative means unstable air). Null in older saved forecasts and some models. */
    val liftedIndex: Double? = null
) {
    /** "2026-12-24". */
    val date: String get() = time.substringBefore('T')
    /** Local hour, 0 to 23. */
    val hour: Int get() = time.substringAfter('T').take(2).toIntOrNull() ?: 0
}

/** Sunrise and sunset of one day, local "HH:mm". */
data class WeatherDay(val date: String, val sunrise: String?, val sunset: String?)

/** A parsed Open-Meteo forecast. [elevationM] is the model's ground height at the point. */
data class WeatherForecast(
    val lat: Double,
    val lon: Double,
    val elevationM: Double,
    val timezone: String,
    val utcOffsetS: Int,
    val hours: List<WeatherHour>,
    val days: List<WeatherDay>
) {
    fun day(date: String): WeatherDay? = days.firstOrNull { it.date == date }
    fun hoursOn(date: String): List<WeatherHour> = hours.filter { it.date == date }
    val dates: List<String> get() = hours.map { it.date }.distinct()
}

/** A rough guess of thermal strength. */
enum class WeatherThermals(val label: String) { NONE(tr("No thermals")), WEAK(tr("Weak")), MODERATE(tr("Moderate")), STRONG(tr("Strong")) }

/** A label for an hour, never a promise: the pilot judges on the hill. */
enum class WeatherFlyable(val label: String) { FLYABLE(tr("Looks flyable")), WINDY(tr("Windy")), GUSTY(tr("Gusty")), RAIN(tr("Rain likely")) }

/**
 * Open-Meteo forecasts: the request, parsing and the values worked out from them. Pure (org.json only),
 * so it runs in unit tests on a saved response.
 */
object Weather {
    /** Pressure levels asked for, low to high: about 800, 1000, 1500, 2000, 3000 and 4200 m above sea level. */
    val LEVELS = listOf(925, 900, 850, 800, 700, 600)

    const val WIND_LIMIT_KMH = 20.0
    const val GUST_LIMIT_KMH = 25.0
    const val RAIN_LIMIT_PCT = 30.0

    /** Refresh when the saved forecast is older than this and there is signal. */
    const val REFRESH_MS = 3_600_000L
    /** Marked stale when older than this. */
    const val STALE_MS = 24 * 3_600_000L

    private val HOURLY = listOf(
        "wind_speed_10m", "wind_direction_10m", "wind_gusts_10m",
        "temperature_2m", "dew_point_2m", "cape", "boundary_layer_height", "cloud_cover_low",
        "precipitation_probability", "precipitation", "lifted_index"
    ) + LEVELS.flatMap { listOf("wind_speed_${it}hPa", "wind_direction_${it}hPa", "geopotential_height_${it}hPa") }

    /** The forecast request for a point: hourly values for three days, sunrise and sunset, local time, km/h. */
    fun url(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${"%.4f".format(java.util.Locale.US, lat)}" +
            "&longitude=${"%.4f".format(java.util.Locale.US, lon)}" +
            "&hourly=${HOURLY.joinToString(",")}&daily=sunrise,sunset&timezone=auto&forecast_days=3&wind_speed_unit=kmh"

    fun parse(json: String): WeatherForecast {
        val o = JSONObject(json)
        val h = o.getJSONObject("hourly")
        val times = h.getJSONArray("time")
        fun col(name: String): JSONArray? = h.optJSONArray(name)
        fun num(a: JSONArray?, i: Int): Double? =
            if (a == null || i >= a.length() || a.isNull(i)) null else a.optDouble(i).takeIf { !it.isNaN() }
        val cols = HOURLY.associateWith { col(it) }
        val hours = (0 until times.length()).map { i ->
            val levels = LEVELS.mapNotNull { p ->
                val hm = num(cols["geopotential_height_${p}hPa"], i)
                val sp = num(cols["wind_speed_${p}hPa"], i)
                val dir = num(cols["wind_direction_${p}hPa"], i)
                if (hm == null || sp == null || dir == null) null else WeatherLevel(p, hm, sp, dir)
            }
            WeatherHour(
                time = times.getString(i),
                windKmh = num(cols["wind_speed_10m"], i), windFromDeg = num(cols["wind_direction_10m"], i),
                gustKmh = num(cols["wind_gusts_10m"], i), levels = levels,
                tempC = num(cols["temperature_2m"], i), dewPointC = num(cols["dew_point_2m"], i),
                capeJkg = num(cols["cape"], i), boundaryLayerM = num(cols["boundary_layer_height"], i),
                cloudLowPct = num(cols["cloud_cover_low"], i), rainProbPct = num(cols["precipitation_probability"], i),
                rainMm = num(cols["precipitation"], i), liftedIndex = num(cols["lifted_index"], i)
            )
        }
        val days = o.optJSONObject("daily")?.let { d ->
            val dt = d.optJSONArray("time") ?: return@let emptyList()
            val sr = d.optJSONArray("sunrise"); val ss = d.optJSONArray("sunset")
            (0 until dt.length()).map { i ->
                WeatherDay(dt.getString(i),
                    sr?.optString(i)?.takeIf { it.contains('T') }?.substringAfter('T'),
                    ss?.optString(i)?.takeIf { it.contains('T') }?.substringAfter('T'))
            }
        } ?: emptyList()
        return WeatherForecast(
            o.optDouble("latitude"), o.optDouble("longitude"), o.optDouble("elevation", 0.0).takeIf { !it.isNaN() } ?: 0.0,
            o.optString("timezone", ""), o.optInt("utc_offset_seconds", 0), hours, days
        )
    }

    /** Cloud base above ground, m: 125 m for each degree between temperature and dew point. */
    fun cloudBaseAgl(tempC: Double, dewPointC: Double): Double = (125.0 * (tempC - dewPointC)).coerceAtLeast(0.0)

    /** Cloud base above sea level, m, for a site at [siteElevM]. Null without temperature and dew point. */
    fun cloudBaseMsl(h: WeatherHour, siteElevM: Double): Double? {
        val t = h.tempC ?: return null
        val d = h.dewPointC ?: return null
        return siteElevM + cloudBaseAgl(t, d)
    }

    /** Daylight: from the hour of sunrise up to the hour before sunset. Unknown sun times count 08:00 to 18:00. */
    fun daylight(h: WeatherHour, day: WeatherDay?): Boolean {
        val rise = day?.sunrise?.take(2)?.toIntOrNull() ?: 8
        val set = day?.sunset?.take(2)?.toIntOrNull() ?: 18
        return h.hour in rise until set
    }

    /**
     * Thermal strength, a rough guess: from the depth of the boundary layer (under 500 m none, under 1200 m
     * weak, under 2200 m moderate, else strong), one step up when CAPE is 300 J/kg or more. None at night.
     */
    fun thermals(h: WeatherHour, day: WeatherDay?): WeatherThermals {
        if (!daylight(h, day)) return WeatherThermals.NONE
        val blh = h.boundaryLayerM ?: return WeatherThermals.NONE
        var level = when {
            blh < 500 -> 0
            blh < 1200 -> 1
            blh < 2200 -> 2
            else -> 3
        }
        if (level > 0 && (h.capeJkg ?: 0.0) >= 300) level = minOf(3, level + 1)
        return WeatherThermals.entries[level]
    }

    /** Rain first, then wind, then gusts: the first that applies, else "Looks flyable". Never "safe". */
    fun flyable(h: WeatherHour): WeatherFlyable = when {
        (h.rainProbPct ?: 0.0) >= RAIN_LIMIT_PCT -> WeatherFlyable.RAIN
        (h.windKmh ?: 0.0) >= WIND_LIMIT_KMH -> WeatherFlyable.WINDY
        (h.gustKmh ?: 0.0) >= GUST_LIMIT_KMH -> WeatherFlyable.GUSTY
        else -> WeatherFlyable.FLYABLE
    }

    /**
     * The wind levels worth showing above a site at [groundM] (sea level): levels more than 100 m above the
     * ground, lowest first. A level under the ground is a model value with no air to fly in.
     */
    fun levelsAbove(h: WeatherHour, groundM: Double): List<WeatherLevel> =
        h.levels.filter { it.heightM > groundM + 100 }.sortedBy { it.heightM }

    /** The level nearest a nominal height (800, 1500 or 3000 m), if it is above the ground. */
    fun levelNear(h: WeatherHour, nominalM: Double, groundM: Double): WeatherLevel? =
        levelsAbove(h, groundM).minByOrNull { kotlin.math.abs(it.heightM - nominalM) }
            ?.takeIf { kotlin.math.abs(it.heightM - nominalM) < 700 }

    /** Hours of a day that look flyable and have at least weak thermals, in daylight. */
    fun goodHours(f: WeatherForecast, date: String): List<WeatherHour> {
        val day = f.day(date)
        return f.hoursOn(date).filter { flyable(it) == WeatherFlyable.FLYABLE && thermals(it, day) != WeatherThermals.NONE }
    }

    /** The longest run of good hours on [date], as (first hour, last hour + 1), or null. */
    fun bestWindow(f: WeatherForecast, date: String): Pair<Int, Int>? {
        val good = goodHours(f, date).map { it.hour }.toSet()
        var best: Pair<Int, Int>? = null
        var start = -1
        for (hr in 0..24) {
            if (hr in good) { if (start < 0) start = hr }
            else if (start >= 0) {
                if (best == null || hr - start > best.second - best.first) best = start to hr
                start = -1
            }
        }
        return best
    }

    /** The forecast hour for local "yyyy-MM-ddTHH", or the nearest one after. */
    fun hourAt(f: WeatherForecast, localDateHour: String): WeatherHour? =
        f.hours.firstOrNull { it.time.startsWith(localDateHour) } ?: f.hours.firstOrNull { it.time > localDateHour }

    /** The place's local date and hour now, "2026-12-24T13", from the forecast's UTC offset. */
    fun localNow(f: WeatherForecast, nowMs: Long): String {
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH", java.util.Locale.US)
        fmt.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return fmt.format(java.util.Date(nowMs + f.utcOffsetS * 1000L))
    }

    fun isStale(fetchedMs: Long, nowMs: Long): Boolean = nowMs - fetchedMs > STALE_MS
    fun needsRefresh(fetchedMs: Long, nowMs: Long): Boolean = nowMs - fetchedMs > REFRESH_MS

    /** "just now", "25 min old", "3 h old", "2 days old". */
    fun ageText(fetchedMs: Long, nowMs: Long): String {
        val min = ((nowMs - fetchedMs) / 60_000).coerceAtLeast(0)
        return when {
            min < 2 -> tr("just now")
            min < 60 -> tr("{0} min old", min)
            min < 48 * 60 -> tr("{0} h old", (min / 60.0).roundToInt())
            else -> tr("{0} days old", min / (24 * 60))
        }
    }
}
