package com.paraglidingatlas.garud.data

import android.content.Context

/**
 * The time split of each flight, cached as split.json in the flight's folder and worked out again when the
 * file is missing or from an older version. Reads and writes files: call off the main thread.
 */
object TimeSplitStore {

    /** The split of an already loaded flight, from the cache when it is there. */
    fun get(context: Context, f: Flight): TimeSplitResult {
        cached(context, f.summary.id)?.let { return it }
        return TimeSplit.of(f).also { write(context, f.summary.id, it) }
    }

    /** The split of a logbook entry, loading the flight only when the cache is missing; null if it cannot be read. */
    fun get(context: Context, s: FlightSummary): TimeSplitResult? {
        cached(context, s.id)?.let { return it }
        val f = FlightStore.load(context, s.id)?.takeIf { it.samples.size >= 2 } ?: return null
        return TimeSplit.of(f).also { write(context, s.id, it) }
    }

    private fun cached(context: Context, id: String): TimeSplitResult? {
        val file = FlightStore.file(context, id, TimeSplit.FILE)
        if (!file.exists()) return null
        return try { TimeSplit.fromJson(file.readText()) } catch (e: Exception) { null }
    }

    private fun write(context: Context, id: String, r: TimeSplitResult) {
        val file = FlightStore.file(context, id, TimeSplit.FILE)
        val dir = file.parentFile?.takeIf { it.isDirectory } ?: return
        try {
            val tmp = java.io.File(dir, TimeSplit.FILE + ".tmp")
            tmp.writeText(TimeSplit.toJson(r).toString())
            tmp.renameTo(file)
        } catch (e: Exception) {
            // A cache only: if it cannot be written it is worked out again next time.
        }
    }
}
