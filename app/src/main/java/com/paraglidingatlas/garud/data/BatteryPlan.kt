package com.paraglidingatlas.garud.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.paraglidingatlas.garud.l10n.tr

/** Wave 6, 6.5: one battery reading during a recording (phone clock). */
data class BatterySample(val tMs: Long, val percent: Int, val charging: Boolean)

/** Wave 6, 6.5: one past flight's drain, kept so the pre-flight check can say how long a full flight lasts. */
data class BatteryFlight(val startMs: Long, val perHour: Double, val lowPower: Boolean)

/**
 * Wave 6, 6.5: the battery planner, pure. Drain is measured only over stretches on battery (charging stretches are
 * left out), and only once there are [MIN_SPAN_MS] of them; the live figure uses the last [WINDOW_MS].
 */
object BatteryPlan {
    const val WINDOW_MS = 30 * 60_000L
    const val MIN_SPAN_MS = 10 * 60_000L
    /** Readings once a minute. */
    const val EVERY_MS = 60_000L
    val ALERTS = listOf(20, 10)
    /** The offer comes when the battery would end within this of now, or before sunset. */
    const val OFFER_HOURS = 2.0
    /** How many past flights the usual rate is taken from. */
    const val USUAL_FLIGHTS = 10

    /**
     * Percent per hour over the stretches on battery in [samples] (any order) from [fromMs] on, or null with less than
     * [MIN_SPAN_MS] of them. A stretch that lost nothing still counts as losing 1% (a reading has 1% steps), so the
     * estimate errs short, never long.
     */
    fun drainPerHour(samples: List<BatterySample>, fromMs: Long = Long.MIN_VALUE): Double? {
        val s = samples.filter { it.tMs >= fromMs }.sortedBy { it.tMs }
        var span = 0L
        var drop = 0
        var i = 0
        while (i < s.size) {
            if (s[i].charging) { i++; continue }
            var j = i
            while (j + 1 < s.size && !s[j + 1].charging) j++
            if (j > i) {
                span += s[j].tMs - s[i].tMs
                drop += (s[i].percent - s[j].percent).coerceAtLeast(0)
            }
            i = j + 1
        }
        if (span < MIN_SPAN_MS) return null
        return drop.coerceAtLeast(1) * 3_600_000.0 / span
    }

    /** The live figure: the last [WINDOW_MS] up to [nowMs]. */
    fun liveDrain(samples: List<BatterySample>, nowMs: Long): Double? = drainPerHour(samples, nowMs - WINDOW_MS)

    /** Hours from [percent] to empty at [perHour]; null when either is unknown or the rate is not a drain. */
    fun hoursLeft(percent: Int?, perHour: Double?): Double? {
        if (percent == null || perHour == null || perHour <= 0.0) return null
        return percent.coerceIn(0, 100) / perHour
    }

    /**
     * The usual rate from [history] (any order): the median of the last [USUAL_FLIGHTS] flights flown in the same mode
     * ([lowPower]), or of all of them when none was; null with no history.
     */
    fun usualDrain(history: List<BatteryFlight>, lowPower: Boolean): Double? {
        val last = history.sortedBy { it.startMs }
        val same = last.filter { it.lowPower == lowPower }.takeLast(USUAL_FLIGHTS)
        val use = same.ifEmpty { last.takeLast(USUAL_FLIGHTS) }
        return median(use.map { it.perHour })
    }

    /**
     * The alerts to give now at [percent] when [said] already holds the ones given this flight: each of 20% and 10%
     * once, never while charging. Starting below both gives the lower one only; both then count as said.
     */
    fun alertDue(percent: Int, charging: Boolean, said: Set<Int>): Int? {
        if (charging) return null
        val crossed = ALERTS.filter { percent <= it && it !in said }
        return crossed.minOrNull()
    }

    /** What the alert says, shown and spoken. */
    fun alertText(percent: Int, hoursLeft: Double?): String =
        tr("Battery {0}%", percent) + (hoursLeft?.let { tr(", about {0} left", hm(it)) } ?: "") + "."

    /**
     * Offer low-power mode now? Once a flight ([offered]), not when it is on or the phone is charging, and only when the
     * estimate says the battery ends before [OFFER_HOURS] or before [sunsetMs] (when known).
     */
    fun shouldOffer(hoursLeft: Double?, nowMs: Long, sunsetMs: Long?, offered: Boolean, lowPower: Boolean, charging: Boolean): Boolean {
        if (offered || lowPower || charging || hoursLeft == null) return false
        if (hoursLeft < OFFER_HOURS) return true
        return sunsetMs != null && sunsetMs > nowMs && nowMs + (hoursLeft * 3_600_000).toLong() < sunsetMs
    }

    fun offerText(hoursLeft: Double): String = tr("Battery may run out in {0}. Low-power mode?", hm(hoursLeft))

    /** "5 h 40", "50 min". */
    fun hm(hours: Double): String {
        val m = (hours * 60).roundToInt().coerceAtLeast(0)
        return if (m < 60) "$m min" else "${m / 60} h ${String.format(java.util.Locale.UK, "%02d", m % 60)}"
    }

    /** Short form for the status row: "5h40", "50m". */
    fun hmShort(hours: Double): String {
        val m = (hours * 60).roundToInt().coerceAtLeast(0)
        return if (m < 60) "${m}m" else "${m / 60}h${String.format(java.util.Locale.UK, "%02d", m % 60)}"
    }

    /**
     * Sunset at [lat], [lon] on the local day of [dayMs], epoch ms; null in polar day or night. The NOAA sunrise
     * equation, good to a minute or two, which is plenty for "before sunset". Review fix: the day is the local solar
     * date (UTC shifted by [lon] / 15 h), not the UTC date, so west of about 60° W after UTC midnight it is still
     * today's sunset (not tomorrow's), and far east before UTC midnight not yesterday's.
     */
    fun sunsetMs(lat: Double, lon: Double, dayMs: Long): Long? {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = dayMs + (lon / 15.0 * 3_600_000).toLong()
        val doy = cal.get(Calendar.DAY_OF_YEAR)
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val midnight = cal.timeInMillis
        val g = 2 * Math.PI / 365 * (doy - 1)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val decl = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) + 0.000907 * sin(2 * g) -
            0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val latR = Math.toRadians(lat)
        val cosH = (cos(Math.toRadians(90.833)) / (cos(latR) * cos(decl))) - Math.tan(latR) * Math.tan(decl)
        if (cosH < -1 || cosH > 1) return null
        val ha = Math.toDegrees(acos(cosH))
        val minutes = 720 - 4 * (lon - ha) - eqTime
        return midnight + (minutes * 60_000).toLong()
    }

    /**
     * Review fix: the flight screen's brightness in low-power mode, never brighter than now. [window]: the screen's own
     * setting (0 to 1, or negative when it follows the phone). [systemAuto]: the phone's auto-brightness is on.
     * [system]: the phone's brightness level, 0 to 1, when known. Null: leave it as it is (auto-brightness keeps
     * working, and an unknown level is never raised).
     */
    fun lowPowerBrightness(window: Float, systemAuto: Boolean, system: Float?, target: Float = 0.5f): Float? {
        val now = when {
            window >= 0f -> window
            systemAuto -> return null
            system != null && system in 0f..1f -> system
            else -> return null
        }
        return if (now <= target) null else target
    }

    // ---------- file format ----------

    fun toJson(l: List<BatteryFlight>): String = JSONArray().apply {
        l.forEach { put(JSONObject().put("t", it.startMs).put("ph", it.perHour).put("lp", it.lowPower)) }
    }.toString()

    fun fromJson(s: String?): List<BatteryFlight> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val ph = o.optDouble("ph", Double.NaN)
            if (!ph.isFinite() || ph <= 0) null else BatteryFlight(o.getLong("t"), ph, o.optBoolean("lp", false))
        }
    }.getOrDefault(emptyList())
}

/** Wave 6, 6.5: past flights' drain in `files/battery-history.json` (in the Android backup rules). Off the main thread. */
object BatteryHistory {
    const val FILE = "battery-history.json"
    private const val KEEP = 30

    private fun file(context: Context) = File(context.filesDir, FILE)

    @Synchronized
    fun load(context: Context): List<BatteryFlight> =
        try { file(context).takeIf { it.exists() }?.let { BatteryPlan.fromJson(it.readText()) } ?: emptyList() } catch (_: Exception) { emptyList() }

    @Synchronized
    fun add(context: Context, f: BatteryFlight) {
        try {
            val l = (load(context) + f).sortedBy { it.startMs }.takeLast(KEEP)
            val out = file(context)
            val tmp = File(out.parentFile, out.name + ".tmp")
            tmp.writeText(BatteryPlan.toJson(l))
            if (!tmp.renameTo(out)) { out.writeText(tmp.readText()); tmp.delete() }
        } catch (_: Exception) {}
    }
}
