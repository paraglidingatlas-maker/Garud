package com.paraglidingatlas.garud.data

import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

/** What the glider was doing in one second of airtime. */
enum class SplitPart { CLIMBING, GLIDING, SEARCHING }

/** How a flight's airtime split into climbing, gliding and searching, with figures for each part. */
data class TimeSplitResult(
    val version: Int,
    val startMs: Long,
    val airtimeS: Long,
    val climbS: Long,
    val glideS: Long,
    val searchS: Long,
    /** Net height change while climbing, metres. */
    val climbGainM: Double,
    /** Distance over the ground and height lost while gliding, metres. */
    val glideDistM: Double,
    val glideLossM: Double,
    /** Net height change while searching, metres (usually a loss, so negative). */
    val searchGainM: Double
) {
    val totalS: Long get() = climbS + glideS + searchS
    fun share(part: SplitPart): Double {
        val t = totalS.takeIf { it > 0 } ?: return 0.0
        return seconds(part).toDouble() / t
    }
    fun seconds(part: SplitPart): Long = when (part) {
        SplitPart.CLIMBING -> climbS
        SplitPart.GLIDING -> glideS
        SplitPart.SEARCHING -> searchS
    }
    /** Average climb while climbing, m/s; null with no climbing. */
    val climbAvg: Double? get() = if (climbS > 0) climbGainM / climbS else null
    /** Average climb while searching, m/s (negative when sinking). */
    val searchAvg: Double? get() = if (searchS > 0) searchGainM / searchS else null
    /** Average sink while gliding, m/s (positive number). */
    val glideSink: Double? get() = if (glideS > 0) glideLossM / glideS else null
    /** Glide ratio over the ground while gliding; null when the glides lost no height to speak of. */
    val glideRatio: Double? get() = if (glideLossM > 5.0 && glideDistM > 0) glideDistM / glideLossM else null
}

/** One month of the logbook, split the same way. [month] is 1 to 12. */
data class MonthSplit(
    val year: Int, val month: Int, val flights: Int,
    val airtimeS: Long, val climbS: Long, val glideS: Long, val searchS: Long
)

/**
 * Time split of a flight. Each second from take-off to landing (the whole recording when the flight has no
 * take-off event) is one of:
 * - climbing: inside a thermal, as [Circles.thermalRanges] finds them (events, or circling with gain);
 * - gliding: otherwise, when the heading changed by less than 60 degrees in the 20 s around it;
 * - searching: the rest (turning without gain, short turns, S-turns).
 * Gaps between fixes longer than 5 s count as 5 s. Pure, so it can be tested on invented flights.
 */
object TimeSplit {
    const val VERSION = 1
    const val FILE = "split.json"
    private const val MAX_STEP_MS = 5_000L

    fun of(f: Flight): TimeSplitResult = of(f.samples, f.events, f.summary.startMs)

    /** The part of each sample (for the interval from it to the next one); null outside airtime. */
    fun classify(s: List<Sample>, events: List<FlightEvent>): List<SplitPart?> {
        if (s.size < 2) return List(s.size) { null }
        val sorted = events.sortedBy { it.t }
        val from = sorted.firstOrNull { it is FlightEvent.TakeOff }?.t ?: s.first().t
        val to = sorted.lastOrNull { it is FlightEvent.Landing && it.t > from }?.t ?: s.last().t
        val inThermal = BooleanArray(s.size)
        for (r in Circles.thermalRanges(s, events)) for (i in r) inThermal[i] = true
        val around = Circles.turnAround(s, Circles.turns(s), 10_000)
        return s.indices.map { i ->
            when {
                i == s.lastIndex || s[i].t < from || s[i].t >= to -> null
                inThermal[i] -> SplitPart.CLIMBING
                around[i] < 60.0 -> SplitPart.GLIDING
                else -> SplitPart.SEARCHING
            }
        }
    }

    fun of(s: List<Sample>, events: List<FlightEvent>, startMs: Long): TimeSplitResult {
        val parts = classify(s, events)
        var climbMs = 0L; var glideMs = 0L; var searchMs = 0L
        var climbGain = 0.0; var glideDist = 0.0; var glideLoss = 0.0; var searchGain = 0.0
        for (i in 0 until s.size - 1) {
            val p = parts[i] ?: continue
            val a = s[i]; val b = s[i + 1]
            val dt = (b.t - a.t).coerceIn(0, MAX_STEP_MS)
            val dh = Circles.alt(b) - Circles.alt(a)
            when (p) {
                SplitPart.CLIMBING -> { climbMs += dt; climbGain += dh }
                SplitPart.GLIDING -> { glideMs += dt; glideLoss -= dh; glideDist += Stats.haversine(a.lat, a.lon, b.lat, b.lon) }
                SplitPart.SEARCHING -> { searchMs += dt; searchGain += dh }
            }
        }
        val climbS = climbMs / 1000; val glideS = glideMs / 1000; val searchS = searchMs / 1000
        return TimeSplitResult(VERSION, startMs, climbS + glideS + searchS, climbS, glideS, searchS,
            climbGain, glideDist, glideLoss, searchGain)
    }

    /**
     * The last [months] calendar months up to the one holding [nowMs] (in [zone]), oldest first, with
     * empty months included so the bars line up.
     */
    fun monthly(splits: List<TimeSplitResult>, nowMs: Long, zone: TimeZone = TimeZone.getDefault(), months: Int = 12): List<MonthSplit> {
        val cal = Calendar.getInstance(zone).apply { timeInMillis = nowMs }
        val keys = (months - 1 downTo 0).map { back ->
            val c = cal.clone() as Calendar
            c.set(Calendar.DAY_OF_MONTH, 1)
            c.add(Calendar.MONTH, -back)
            c.get(Calendar.YEAR) to c.get(Calendar.MONTH) + 1
        }
        val byKey = splits.groupBy { sp ->
            val c = Calendar.getInstance(zone).apply { timeInMillis = sp.startMs }
            c.get(Calendar.YEAR) to c.get(Calendar.MONTH) + 1
        }
        return keys.map { k ->
            val l = byKey[k].orEmpty()
            MonthSplit(k.first, k.second, l.size, l.sumOf { it.totalS }, l.sumOf { it.climbS }, l.sumOf { it.glideS }, l.sumOf { it.searchS })
        }
    }

    // ---------- cache file ----------

    fun toJson(r: TimeSplitResult): JSONObject = JSONObject().apply {
        put("version", r.version); put("startMs", r.startMs); put("airtimeS", r.airtimeS)
        put("climbS", r.climbS); put("glideS", r.glideS); put("searchS", r.searchS)
        put("climbGainM", r.climbGainM); put("glideDistM", r.glideDistM); put("glideLossM", r.glideLossM)
        put("searchGainM", r.searchGainM)
    }

    /** Reads a cached split; null when unreadable or from an older version, so it is worked out again. */
    fun fromJson(text: String): TimeSplitResult? = try {
        val o = JSONObject(text)
        if (o.optInt("version") != VERSION) null else TimeSplitResult(
            o.getInt("version"), o.getLong("startMs"), o.getLong("airtimeS"),
            o.getLong("climbS"), o.getLong("glideS"), o.getLong("searchS"),
            o.getDouble("climbGainM"), o.getDouble("glideDistM"), o.getDouble("glideLossM"), o.getDouble("searchGainM")
        )
    } catch (e: Exception) {
        null
    }
}
