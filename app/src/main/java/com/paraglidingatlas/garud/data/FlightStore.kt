package com.paraglidingatlas.garud.data

import android.content.Context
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

    fun save(
        context: Context, samples: List<Sample>, rr: List<RrInterval>, demo: Boolean = false,
        extras: FlightExtras = FlightExtras()
    ): String {
        val f = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        val id = (if (demo) DemoFlights.PREFIX else "") + f.format(Date(samples.first().t))
        val meta = FlightMeta(app = appVersion(context), wing = Settings.state.value.wing, demo = demo)
        FlightFiles.write(File(root(context), id), id, samples, rr, extras, meta)
        return id
    }

    fun list(context: Context): List<FlightSummary> =
        (root(context).listFiles() ?: emptyArray())
            .filter { it.isDirectory }
            .mapNotNull { FlightFiles.readSummary(it) }
            .sortedByDescending { it.startMs }

    /** Reads a v1 or v2 flight; null when it cannot be opened. */
    fun load(context: Context, id: String): Flight? = FlightFiles.read(File(root(context), id))

    fun saveNotes(context: Context, id: String, notes: FlightNotes) {
        val dir = File(root(context), id)
        if (dir.isDirectory) FlightFiles.writeNotes(dir, notes)
    }

    fun loadNotes(context: Context, id: String): FlightNotes = FlightFiles.readNotes(File(root(context), id))

    fun delete(context: Context, id: String) {
        File(root(context), id).deleteRecursively()
    }

    /** Removes every sample (fictional) flight, leaving real ones alone. */
    fun deleteDemos(context: Context) {
        root(context).listFiles()?.filter { DemoFlights.isDemo(it.name) }?.forEach { it.deleteRecursively() }
    }

    fun file(context: Context, id: String, name: String) = File(File(root(context), id), name)

    private fun appVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
    } catch (e: Exception) {
        ""
    }
}
