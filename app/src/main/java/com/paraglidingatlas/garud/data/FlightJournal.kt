package com.paraglidingatlas.garud.data

import android.content.Context
import java.io.File
import java.io.Writer
import java.util.Locale

/**
 * Writes a flight to disk while it is being recorded, one line per fix, so that a flight
 * survives if Android closes the app or the phone restarts mid-air. A clean landing
 * saves the flight normally and deletes the journal; anything left over is recovered
 * into the logbook the next time the app opens.
 */
class FlightJournal private constructor(private val dir: File) {
    private val samples: Writer = File(dir, SAMPLES).bufferedWriter()
    private val rr: Writer = File(dir, RR).bufferedWriter()

    @Synchronized
    fun add(s: Sample) {
        samples.write(line(s))
        samples.flush()
    }

    @Synchronized
    fun addRr(r: RrInterval) {
        rr.write("${r.t},${r.ms}\n")
    }

    /** Closes the files and removes the journal: the flight has been saved properly. */
    @Synchronized
    fun discard() {
        try { samples.close() } catch (_: Exception) {}
        try { rr.close() } catch (_: Exception) {}
        dir.deleteRecursively()
    }

    companion object {
        private const val SAMPLES = "samples.csv"
        private const val RR = "rr.csv"

        private fun dir(context: Context) = File(context.filesDir, "in-flight")

        fun open(context: Context): FlightJournal {
            val d = dir(context)
            d.deleteRecursively()
            d.mkdirs()
            return FlightJournal(d)
        }

        fun line(s: Sample): String = String.format(
            Locale.US, "%d,%.6f,%.6f,%.1f,%s,%.2f,%.2f,%s\n",
            s.t, s.lat, s.lon, s.gpsAlt, s.baroAlt?.let { String.format(Locale.US, "%.1f", it) } ?: "",
            s.speed, s.vario, s.hr?.toString() ?: ""
        )

        fun parse(text: String): List<Sample> = text.lineSequence().mapNotNull { l ->
            val p = l.split(',')
            if (p.size < 8) return@mapNotNull null
            try {
                Sample(
                    t = p[0].toLong(), lat = p[1].toDouble(), lon = p[2].toDouble(), gpsAlt = p[3].toDouble(),
                    baroAlt = p[4].toDoubleOrNull(), speed = p[5].toFloat(), vario = p[6].toFloat(), hr = p[7].toIntOrNull()
                )
            } catch (e: NumberFormatException) {
                null // a line cut short when the app was closed
            }
        }.toList()

        /**
         * Saves an unfinished flight left behind by a crash or forced close.
         * Returns its id, or null when there was nothing worth keeping.
         */
        fun recover(context: Context, recordingNow: Boolean): String? {
            if (recordingNow) return null
            val d = dir(context)
            val f = File(d, SAMPLES)
            if (!f.exists()) return null
            return try {
                val samples = parse(f.readText())
                val rr = File(d, RR).takeIf { it.exists() }?.readLines()?.mapNotNull { l ->
                    val p = l.split(',')
                    if (p.size == 2) p[0].toLongOrNull()?.let { t -> p[1].toIntOrNull()?.let { RrInterval(t, it) } } else null
                } ?: emptyList()
                if (samples.size >= 10) FlightStore.save(context, samples, rr) else null
            } catch (e: Exception) {
                null
            } finally {
                d.deleteRecursively()
            }
        }
    }
}
