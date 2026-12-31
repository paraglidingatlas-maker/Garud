package com.paraglidingatlas.garud.data

import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import com.paraglidingatlas.garud.l10n.tr

/**
 * The gear log: wing, harness and reserve, with their checks. The wing itself (make, model, hours before
 * Garud) comes from settings; everything else is kept in files/gear.json. Pure, so it can be tested.
 */
data class GearLog(
    /** The settings wing name this record belongs to, so a new wing starts its hours afresh. */
    val wingName: String = "",
    /** Since when the wing's logbook hours count; null counts every real flight. */
    val wingSinceMs: Long? = null,
    /** Last line check (trim check) of the wing. */
    val wingCheckMs: Long? = null,
    val harnessMake: String = "",
    val harnessModel: String = "",
    val harnessCheckMs: Long? = null,
    val reserveMake: String = "",
    val reserveModel: String = "",
    val reservePackedMs: Long? = null,
    val repackDays: Int = Gear.DEFAULT_REPACK_DAYS
)

/** One item's next check: days and/or flying hours left. Negative or zero means overdue. */
data class GearDue(val item: String, val what: String, val daysLeft: Int?, val hoursLeft: Double?) {
    val known: Boolean get() = daysLeft != null || hoursLeft != null
    val overdue: Boolean get() = (daysLeft != null && daysLeft < 0) || (hoursLeft != null && hoursLeft <= 0.0)

    /** "Due in 23 days", "Due in 23 days or 40 h", "Due in 12 h of flying", "Overdue", "Set the date". */
    val text: String
        get() = when {
            !known -> tr("Set the date")
            overdue -> tr("Overdue")
            daysLeft == 0 -> tr("Due today")
            daysLeft != null && hoursLeft != null -> tr("Due in {0} or {1}", days(daysLeft), hours(hoursLeft))
            daysLeft != null -> tr("Due in {0}", days(daysLeft))
            else -> tr("Due in {0} of flying", hours(hoursLeft!!))
        }

    private fun days(d: Int) = if (d == 1) tr("1 day") else "$d days"
    private fun hours(h: Double) = "${Math.ceil(h).toInt()} h"
}

object Gear {
    const val FILE = "gear.json"
    const val DEFAULT_REPACK_DAYS = 180
    val REPACK_CHOICES = listOf(90, 120, 180, 365)
    const val LINE_CHECK_HOURS = 100.0
    const val LINE_CHECK_DAYS = 730
    const val HARNESS_CHECK_DAYS = 365
    private const val DAY_MS = 86_400_000L

    // ---------- hours ----------

    /**
     * Airtime from a flight's events: take-off to landing, summed over every pair; a take-off with no
     * landing runs to [endMs]. Null when the flight has no take-off event (version 1 flights, samples).
     */
    fun airtimeS(events: List<FlightEvent>, endMs: Long): Long? {
        var from: Long? = null
        var total = 0L
        var any = false
        for (e in events.sortedBy { it.t }) when (e) {
            is FlightEvent.TakeOff -> if (from == null) { from = e.t; any = true }
            is FlightEvent.Landing -> from?.let { total += (e.t - it).coerceAtLeast(0); from = null }
            else -> {}
        }
        from?.let { total += (endMs - it).coerceAtLeast(0) }
        return if (any) total / 1000 else null
    }

    /**
     * Hours of real flights (samples and simulated flights left out) that started at or after [sinceMs], and of
     * the flights in [counted] whatever their date: airtime from [airtimeS] where the flight has events (by id),
     * else the whole recording.
     */
    fun loggedHours(
        flights: List<FlightSummary>, sinceMs: Long?, airtimeS: Map<String, Long> = emptyMap(), counted: Set<String> = emptySet()
    ): Double =
        flights.filter { !DemoFlights.isDemo(it.id) && (it.id in counted || sinceMs == null || it.startMs >= sinceMs) }
            .sumOf { airtimeS[it.id] ?: it.durationS } / 3600.0

    /**
     * Wing hours: hours before Garud plus the logbook since the wing was entered. Imported flights the pilot said
     * count for this wing ([counted], from their meta) count whatever their date; the caller leaves out the others.
     */
    fun wingHours(
        wing: Wing, log: GearLog, flights: List<FlightSummary>, airtimeS: Map<String, Long> = emptyMap(), counted: Set<String> = emptySet()
    ): Double =
        wing.hoursOffset + loggedHours(flights, log.wingSinceMs, airtimeS, counted)

    /** How the wing in settings relates to the one the gear log counts for. */
    enum class WingChange {
        /** The same wing. */
        SAME,
        /** Placeholder to a named wing or back: the log just takes the name and keeps every hour. */
        ADOPT,
        /** One named wing to another: a rename or a new wing; only the pilot can say which. */
        ASK
    }

    private fun nameOf(wing: Wing) = if (wing.generic) "" else wing.name

    fun wingChange(log: GearLog, wing: Wing): WingChange {
        val name = nameOf(wing)
        return when {
            name == log.wingName -> WingChange.SAME
            log.wingName.isEmpty() || name.isEmpty() -> WingChange.ADOPT
            else -> WingChange.ASK
        }
    }

    /**
     * The log for the wing now in settings, without asking: the same log, or with the name adopted. A
     * change from one named wing to another keeps the log as it is (hours and line check) until the pilot
     * answers [WingChange.ASK] with [renameWing] or [newWing].
     */
    fun forWing(log: GearLog, wing: Wing): GearLog =
        if (wingChange(log, wing) == WingChange.ADOPT) log.copy(wingName = nameOf(wing)) else log

    /** "No, just rename": the same wing under its new name; hours and line check kept. */
    fun renameWing(log: GearLog, wing: Wing): GearLog = log.copy(wingName = nameOf(wing))

    /** "Yes, a new wing": its hours count from [nowMs] and it has no line check yet. */
    fun newWing(log: GearLog, wing: Wing, nowMs: Long): GearLog =
        log.copy(wingName = nameOf(wing), wingSinceMs = nowMs, wingCheckMs = null)

    // ---------- due dates ----------

    fun daysLeft(dueMs: Long, nowMs: Long): Int = Math.floorDiv(dueMs - nowMs, DAY_MS).toInt()

    /**
     * Line check: every 100 hours or 2 years, whichever comes first, from the last check (or from new:
     * hours before Garud plus the logbook). Unknown for the generic wing until a check is dated.
     */
    fun lineCheck(
        wing: Wing, log: GearLog, flights: List<FlightSummary>, nowMs: Long, airtimeS: Map<String, Long> = emptyMap(),
        counted: Set<String> = emptySet()
    ): GearDue {
        val since = log.wingCheckMs
        // No wing entered and no check dated: nothing to count from yet.
        if (wing.generic && since == null) return GearDue(tr("Wing"), tr("Line check"), null, null)
        val hoursSince = if (since != null) loggedHours(flights, since, airtimeS) else wingHours(wing, log, flights, airtimeS, counted)
        val from = since ?: log.wingSinceMs
        val days = from?.let { daysLeft(it + LINE_CHECK_DAYS * DAY_MS, nowMs) }
        return GearDue(tr("Wing"), tr("Line check"), days, LINE_CHECK_HOURS - hoursSince)
    }

    fun harnessCheck(log: GearLog, nowMs: Long) =
        GearDue(tr("Harness"), tr("Yearly check"), log.harnessCheckMs?.let { daysLeft(it + HARNESS_CHECK_DAYS * DAY_MS, nowMs) }, null)

    fun reserveRepack(log: GearLog, nowMs: Long) =
        GearDue(tr("Reserve"), tr("Repack"), log.reservePackedMs?.let { daysLeft(it + log.repackDays * DAY_MS, nowMs) }, null)

    fun allDue(
        wing: Wing, log: GearLog, flights: List<FlightSummary>, nowMs: Long, airtimeS: Map<String, Long> = emptyMap(),
        counted: Set<String> = emptySet()
    ) =
        listOf(lineCheck(wing, log, flights, nowMs, airtimeS, counted), harnessCheck(log, nowMs), reserveRepack(log, nowMs))

    /** The item to show on home: anything overdue first, then the soonest; null when no date is set at all. */
    fun next(due: List<GearDue>): GearDue? = due.filter { it.known }.minWithOrNull(
        compareBy<GearDue>({ if (it.overdue) 0 else 1 }, { it.daysLeft ?: Int.MAX_VALUE }, { it.hoursLeft ?: Double.MAX_VALUE })
    )

    // ---------- dates as typed ----------

    /** Reads "2026-11-03", "3.11.2026", "3/11/2026" or "3-11-2026" as midnight that day in [zone]; null otherwise. */
    fun parseDate(text: String, zone: TimeZone = TimeZone.getDefault()): Long? {
        val t = text.trim()
        val iso = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$").find(t)
        val dmy = Regex("^(\\d{1,2})[./-](\\d{1,2})[./-](\\d{4})$").find(t)
        val (y, m, d) = when {
            iso != null -> iso.groupValues.let { Triple(it[1].toInt(), it[2].toInt(), it[3].toInt()) }
            dmy != null -> dmy.groupValues.let { Triple(it[3].toInt(), it[2].toInt(), it[1].toInt()) }
            else -> return null
        }
        if (y !in 1980..2100 || m !in 1..12 || d !in 1..31) return null
        val cal = Calendar.getInstance(zone).apply { isLenient = false; clear(); set(y, m - 1, d) }
        return try { cal.timeInMillis } catch (e: IllegalArgumentException) { null }
    }

    fun formatDate(ms: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val cal = Calendar.getInstance(zone).apply { timeInMillis = ms }
        return String.format(Locale.US, "%04d-%02d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
    }

    // ---------- file ----------

    fun toJson(g: GearLog) = JSONObject().apply {
        put("version", 1)
        put("wing", JSONObject().put("name", g.wingName).apply {
            g.wingSinceMs?.let { put("since_ms", it) }
            g.wingCheckMs?.let { put("check_ms", it) }
        })
        put("harness", JSONObject().put("make", g.harnessMake).put("model", g.harnessModel).apply {
            g.harnessCheckMs?.let { put("check_ms", it) }
        })
        put("reserve", JSONObject().put("make", g.reserveMake).put("model", g.reserveModel).put("repack_days", g.repackDays).apply {
            g.reservePackedMs?.let { put("packed_ms", it) }
        })
    }

    fun fromJson(o: JSONObject): GearLog {
        fun JSONObject.ms(k: String): Long? = if (has(k)) optLong(k) else null
        val w = o.optJSONObject("wing") ?: JSONObject()
        val h = o.optJSONObject("harness") ?: JSONObject()
        val r = o.optJSONObject("reserve") ?: JSONObject()
        return GearLog(
            wingName = w.optString("name"), wingSinceMs = w.ms("since_ms"), wingCheckMs = w.ms("check_ms"),
            harnessMake = h.optString("make"), harnessModel = h.optString("model"), harnessCheckMs = h.ms("check_ms"),
            reserveMake = r.optString("make"), reserveModel = r.optString("model"), reservePackedMs = r.ms("packed_ms"),
            repackDays = r.optInt("repack_days", DEFAULT_REPACK_DAYS).takeIf { it in 30..730 } ?: DEFAULT_REPACK_DAYS
        )
    }

    /** Missing or damaged file: an empty log, so the screen still opens. */
    fun read(file: File): GearLog = try {
        if (file.exists()) fromJson(JSONObject(file.readText())) else GearLog()
    } catch (e: Exception) {
        GearLog()
    }

    /** Written to a temporary file first, so a crash mid-write never leaves half a file. */
    fun write(file: File, g: GearLog) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(toJson(g).toString())
        if (!tmp.renameTo(file)) { file.writeText(tmp.readText()); tmp.delete() }
    }
}
