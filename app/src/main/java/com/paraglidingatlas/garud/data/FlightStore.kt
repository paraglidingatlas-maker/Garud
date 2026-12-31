package com.paraglidingatlas.garud.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Each flight is a folder under files/flights/. The files are described in [FlightFiles]:
 * version 1 (summary, IGC, samples, beat intervals) plus the optional version 2 extras
 * (meta, events, accelerometer peaks, wind, notes).
 */
object FlightStore {

    private fun root(context: Context) = File(context.filesDir, "flights").apply { mkdirs() }

    // G0: bumped whenever the logbook changes (save, delete, notes, edits, cut, import, restore), so the game engine
    // runs again. [MainActivity] and the game listen; nothing in the air does.
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes

    /** G0: the logbook changed outside this object (an import, a restore). */
    fun changed() = _changes.update { it + 1 }

    fun save(
        context: Context, samples: List<Sample>, rr: List<RrInterval>, demo: Boolean = false,
        extras: FlightExtras = FlightExtras(),
        /** Wave 4, I4-task: the task flown in this recording (from [TaskStore.takeForFlight]), written as task.json. */
        task: FlightTask? = null,
        /** G0, E2: fixes the phone marked as coming from a mock location app. */
        mockFixes: Int = 0,
        /** G0, E5: the tour group this flight was flown with, written as tour.json. */
        tour: TourTag? = null
    ): String {
        val f = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        val id = (if (demo) DemoFlights.PREFIX else "") + f.format(Date(samples.first().t))
        val meta = FlightMeta(app = appVersion(context), wing = Settings.state.value.wing, demo = demo, mockFixes = mockFixes)
        FlightFiles.write(File(root(context), id), id, samples, rr, extras, meta,
            pilot = Igc.pilotOf(Settings.state.value.pilotName)) // Wave 5, R7: pilot in the IGC header
        task?.let { runCatching { FlightFiles.writeTask(File(root(context), id), it) } } // Wave 4, I4-task
        tour?.let { runCatching { FlightFiles.writeTour(File(root(context), id), it) } } // G0, E5
        changed() // G0
        return id
    }

    /** Wave 4, I4-task: the task flown with this flight, or null. */
    fun loadTask(context: Context, id: String): FlightTask? = FlightFiles.readTask(File(root(context), id))

    fun list(context: Context): List<FlightSummary> =
        (root(context).listFiles() ?: emptyArray())
            .filter { it.isDirectory && !it.name.startsWith(".") } // Wave 5: ".restore-" staging folders are not flights
            .mapNotNull { FlightFiles.readSummary(it) }
            .sortedByDescending { it.startMs }

    /** Reads a v1 or v2 flight; null when it cannot be opened. */
    fun load(context: Context, id: String): Flight? = FlightFiles.read(File(root(context), id))

    /**
     * Changes a flight's notes: read, [change], write, under one lock, so two writers (the rating and a
     * voice note) never lose each other's work. Returns the notes as written (unchanged if the flight is gone).
     */
    fun updateNotes(context: Context, id: String, change: (FlightNotes) -> FlightNotes): FlightNotes {
        val dir = File(root(context), id)
        if (!dir.isDirectory) return FlightNotes()
        return FlightFiles.updateNotes(dir, change).also { changed() } // G0
    }

    fun loadNotes(context: Context, id: String): FlightNotes = FlightFiles.readNotes(File(root(context), id))

    /**
     * Airtime in seconds (take-off to landing) of each flight in [flights] that has events; flights
     * without events are left out, so callers fall back to the whole recording. Reads files: not on the main thread.
     */
    fun airtimes(context: Context, flights: List<FlightSummary>): Map<String, Long> {
        val terrain = LogbookIndex.terrain(context)
        val geoid = LogbookIndex.geoid(context)
        // G0, E4: road drives left out, so a drive after landing no longer adds wing hours.
        return flights.mapNotNull { f ->
            val r = runCatching { com.paraglidingatlas.garud.game.SegmentCache.load(File(root(context), f.id), terrain, geoid) }.getOrNull()
            r?.takeIf { it.hasEvents }?.let { f.id to com.paraglidingatlas.garud.game.Plausible.airtimeS(it.segments) }
        }.toMap()
    }

    /** G0, E4: ends the recording at [cutMs] for every screen; the recorded files stay as they are. */
    fun cut(context: Context, id: String, cutMs: Long): Boolean =
        FlightFiles.writeCut(File(root(context), id), cutMs).also { if (it) { LogbookIndex.forget(id); changed() } }

    /** G0, E4: "Undo the cut". */
    fun uncut(context: Context, id: String) {
        FlightFiles.removeCut(File(root(context), id))
        LogbookIndex.forget(id)
        changed()
    }

    /** Wave 5 fix: a flight folder [id] with its summary is in the logbook. */
    fun exists(context: Context, id: String): Boolean = File(File(root(context), id), FlightFiles.SUMMARY).exists()

    fun delete(context: Context, id: String) {
        // G0: the game keeps a tombstone, so an award this flight was the evidence for is taken back.
        runCatching { com.paraglidingatlas.garud.game.GameStore.tombstone(context, id) }
        runCatching { WebShareStore.onFlightDeleted(context, id) } // Wave 8, 8.1: its page on the web goes too
        runCatching { AccountStore.onFlightDeleted(context, id) } // Wave 8, 8.4: and its copy in the cloud, when signed in
        File(root(context), id).deleteRecursively()
        changed()
    }

    /** Any sample flight in the logbook; reads folder names only. */
    fun hasDemos(context: Context): Boolean = root(context).list()?.any { DemoFlights.isDemo(it) } == true

    /** Removes every sample (fictional) flight, leaving real ones alone. */
    fun deleteDemos(context: Context) {
        root(context).listFiles()?.filter { DemoFlights.isDemo(it.name) }?.forEach {
            runCatching { WebShareStore.onFlightDeleted(context, it.name) } // Wave 8, 8.1
            it.deleteRecursively()
        }
        changed() // G0
    }

    fun file(context: Context, id: String, name: String) = File(File(root(context), id), name)

    /** G0: one flight's folder. */
    fun dir(context: Context, id: String) = File(root(context), id)

    private fun appVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }
}
