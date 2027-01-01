package com.paraglidingatlas.garud.data

import android.content.Context
import java.io.File

/**
 * A5: keeps each flight's check of the forecast in files/daycheck/, and makes one: from the forecast Garud kept on the
 * morning of the flight when there is one, else (on the pilot's tap, as it needs signal) from Open-Meteo's kept
 * forecast of that day, or from the weather record for the years before that. Files and network: call on IO.
 */
object DayCheckStore {
    private fun dir(context: Context) = File(context.filesDir, "daycheck").apply { mkdirs() }
    private fun file(context: Context, id: String) = File(dir(context), "$id.json")

    fun load(context: Context, id: String): DayCheck? =
        file(context, id).takeIf { it.exists() }?.let { runCatching { DayChecks.fromJson(it.readText()) }.getOrNull() }

    private fun save(context: Context, c: DayCheck) {
        val f = file(context, c.flightId)
        val tmp = File(f.path + ".tmp")
        tmp.writeText(DayChecks.toJson(c))
        tmp.renameTo(f)
    }

    /** Every kept check whose flight is still in the logbook, newest first. */
    fun all(context: Context): List<DayCheck> {
        val ids = FlightStore.list(context).map { it.id }.toSet()
        return dir(context).listFiles()?.filter { it.name.endsWith(".json") && it.name.removeSuffix(".json") in ids }
            ?.mapNotNull { runCatching { DayChecks.fromJson(it.readText()) }.getOrNull() }?.sortedByDescending { it.startMs }.orEmpty()
    }

    /** The check from the forecast kept that morning; null when none was kept near the take-off. No network. */
    fun fromKept(context: Context, f: Flight): DayCheck? {
        val first = f.samples.firstOrNull() ?: return null
        val date = DayChecks.solarDate(first.t, first.lon)
        val kept = WeatherStore.keptDay(context, date, first.lat, first.lon) ?: return null
        val flown = DayChecks.flown(f, kept.forecast.utcOffsetS) ?: return null
        return DayChecks.of(f.summary.id, f.summary.startMs, kept.forecast, flown, CheckSource.KEPT).also { save(context, it) }
    }

    /**
     * The check from Open-Meteo: the kept forecast of the day (its missing top of lift filled from the weather
     * record), or the record alone for a day before [DayChecks.PAST_FROM]. Throws when there is no signal.
     */
    fun download(context: Context, f: Flight): DayCheck? {
        val first = f.samples.firstOrNull() ?: return null
        val date = DayChecks.solarDate(first.t, first.lon)
        val record = runCatching { Weather.parse(record(first.lat, first.lon, date)) }
        val past = if (date >= DayChecks.PAST_FROM)
            runCatching { Weather.parse(WeatherStore.download(DayChecks.pastUrl(first.lat, first.lon, date))) }.getOrNull()
                ?.takeIf { w -> w.hours.any { it.windKmh != null } } else null
        val (forecast, source, filled) = when {
            past != null -> DayChecks.fillLift(past, record.getOrNull()).let { Triple(it.first, CheckSource.PAST, it.second) }
            else -> Triple(record.getOrThrow(), CheckSource.RECORD, false)
        }
        val flown = DayChecks.flown(f, forecast.utcOffsetS) ?: return null
        return DayChecks.of(f.summary.id, f.summary.startMs, forecast, flown, source, filled).also { save(context, it) }
    }

    /** The record with the winds by height; when the service refuses those (HTTP 400), without them. */
    private fun record(lat: Double, lon: Double, date: String): String = try {
        WeatherStore.download(DayChecks.recordUrl(lat, lon, date))
    } catch (e: java.io.IOException) {
        if (e.message?.contains("400") == true) WeatherStore.download(DayChecks.recordUrl(lat, lon, date, levels = false)) else throw e
    }
}
