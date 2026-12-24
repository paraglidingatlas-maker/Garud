package com.paraglidingatlas.garud.data

import android.content.Context
import java.io.File

/**
 * Wave 7, 7.5: one flight's manoeuvre tags, kept as [FILE] in the flight's folder (in the restore allow-list of
 * [Backup]). File work only: call off the main thread.
 *
 * **Public read API (for the licence logbook, 7.4, and anyone else):** [allTags] returns every confirmed tag across
 * the logbook, oldest first, as [LoggedManoeuvre]; [counts] gives the number per type. Suggestions the pilot has not
 * confirmed are never in either. Sample flights are left out unless asked for.
 */
object ManoeuvreStore {
    const val FILE = "manoeuvres.json"

    private val lock = Any()

    /** The flight's manoeuvres; empty when none were logged or the file does not read. */
    fun load(context: Context, id: String): FlightManoeuvres = read(FlightStore.file(context, id, FILE))

    /** Reads, applies [change] and writes, under one lock. Tags of types a later version wrote are kept. */
    fun update(context: Context, id: String, change: (FlightManoeuvres) -> FlightManoeuvres): FlightManoeuvres =
        update(FlightStore.file(context, id, FILE), change)

    fun read(f: File): FlightManoeuvres = if (!f.exists()) FlightManoeuvres() else
        try { ManoeuvreJson.decode(f.readText()) } catch (e: Exception) { FlightManoeuvres() }

    fun update(f: File, change: (FlightManoeuvres) -> FlightManoeuvres): FlightManoeuvres = synchronized(lock) {
        val (now, unknown) = if (!f.exists()) FlightManoeuvres() to emptyList()
        else try { ManoeuvreJson.decodeKeeping(f.readText()) } catch (e: Exception) { FlightManoeuvres() to emptyList() }
        val next = change(now).let { it.copy(tags = it.tags.sortedBy { t -> t.startMs }) }
        if (!f.parentFile.exists()) return next // the flight is gone
        val tmp = File(f.parentFile, "$FILE.tmp")
        tmp.writeText(ManoeuvreJson.encode(next, unknown))
        if (!tmp.renameTo(f)) { f.writeText(tmp.readText()); tmp.delete() }
        next
    }

    /**
     * Every confirmed manoeuvre in the logbook, oldest first. Reads one small file per flight; call off the main
     * thread. [includeSamples]: also the invented sample flights (the SIV log leaves them out unless only they exist).
     */
    fun allTags(context: Context, includeSamples: Boolean = false): List<LoggedManoeuvre> =
        collect(FlightStore.list(context).filter { includeSamples || !DemoFlights.isDemo(it.id) }) { id ->
            FlightStore.file(context, id, FILE)
        }

    /** Number of confirmed tags per type across the logbook (sample flights left out). */
    fun counts(context: Context): Map<ManoeuvreType, Int> = countsOf(allTags(context))

    fun countsOf(all: List<LoggedManoeuvre>): Map<ManoeuvreType, Int> = all.groupingBy { it.tag.type }.eachCount()

    /** [allTags] over any set of flights: pure apart from reading [fileOf]. */
    fun collect(flights: List<FlightSummary>, fileOf: (String) -> File): List<LoggedManoeuvre> =
        flights.flatMap { s ->
            val f = fileOf(s.id)
            if (!f.exists()) return@flatMap emptyList()
            val m = read(f)
            m.tags.map { LoggedManoeuvre(s.id, s.startMs, it, m.sivCourse, DemoFlights.isDemo(s.id)) }
        }.sortedWith(compareBy({ it.tag.startMs }, { it.flightId }))
}

/** One confirmed manoeuvre with its flight: [flightStartMs] for dates, [sivCourse] when the flight was part of one. */
data class LoggedManoeuvre(
    val flightId: String, val flightStartMs: Long, val tag: ManoeuvreTag, val sivCourse: Boolean, val sample: Boolean
)

/** Wave 7, 7.5: the SIV log's summary over [LoggedManoeuvre]s. Pure. */
data class SivLog(
    val entries: List<LoggedManoeuvre>,
    /** Only sample flights have tags: they are shown, marked. Once the pilot has his own, samples are left out. */
    val samplesOnly: Boolean,
    val flights: Int,
    val sivFlights: Int,
    /** Most done first. */
    val byType: List<TypeRow>,
    /** Newest first. */
    val byFlight: List<FlightRow>
) {
    data class TypeRow(val type: ManoeuvreType, val count: Int, val lastMs: Long)
    data class FlightRow(val flightId: String, val startMs: Long, val sivCourse: Boolean, val sample: Boolean, val titles: List<String>)

    companion object {
        fun of(all: List<LoggedManoeuvre>): SivLog {
            val real = all.filter { !it.sample }
            val samplesOnly = real.isEmpty() && all.isNotEmpty()
            val use = if (samplesOnly) all else real
            val byType = use.groupBy { it.tag.type }.map { (t, l) -> TypeRow(t, l.size, l.maxOf { it.tag.startMs }) }
                .sortedWith(compareByDescending<TypeRow> { it.count }.thenByDescending { it.lastMs })
            val byFlight = use.groupBy { it.flightId }.map { (id, l) ->
                FlightRow(id, l.first().flightStartMs, l.first().sivCourse, l.first().sample, l.sortedBy { it.tag.startMs }.map { it.tag.title })
            }.sortedByDescending { it.startMs }
            return SivLog(use, samplesOnly, byFlight.size, byFlight.count { it.sivCourse }, byType, byFlight)
        }
    }
}
