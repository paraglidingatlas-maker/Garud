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
    private val events: Writer = File(dir, FlightFiles.EVENTS).bufferedWriter()
    private val accel: Writer = File(dir, FlightFiles.ACCEL).bufferedWriter()
    private val wind: Writer = File(dir, FlightFiles.WIND).bufferedWriter()

    @Synchronized
    fun add(s: Sample) {
        samples.write(line(s))
        samples.flush()
        // Beat intervals and accelerometer peaks are written as they come and flushed with each fix.
        rr.flush()
        accel.flush()
    }

    @Synchronized
    fun addRr(r: RrInterval) {
        rr.write("${r.t},${r.ms}\n")
    }

    /** Events are rare and matter, so each is flushed at once. */
    @Synchronized
    fun addEvent(e: FlightEvent) {
        events.write(FlightFiles.eventLine(e))
        events.flush()
    }

    @Synchronized
    fun addAccel(a: AccelPeak) {
        accel.write(FlightFiles.accelLine(a))
    }

    @Synchronized
    fun addWind(w: WindPoint) {
        wind.write(FlightFiles.windLine(w))
        wind.flush()
    }

    /** Closes the files and removes the journal: the flight has been saved properly. */
    @Synchronized
    fun discard() {
        for (w in listOf(samples, rr, events, accel, wind)) try { w.close() } catch (_: Exception) {}
        dir.deleteRecursively()
    }

    companion object {
        private const val SAMPLES = "samples.csv"
        private const val RR = "rr.csv"

        private fun dir(context: Context) = File(context.filesDir, "in-flight")

        fun open(context: Context): FlightJournal = openIn(dir(context))

        fun line(s: Sample): String = String.format(
            Locale.US, "%d,%.6f,%.6f,%.1f,%s,%.2f,%.2f,%s\n",
            s.t, s.lat, s.lon, s.gpsAlt, s.baroAlt?.let { String.format(Locale.US, "%.1f", it) } ?: "",
            s.speed, s.vario, s.hr?.toString() ?: ""
        )

        /** Reads sample lines; the header and any line cut short are skipped. */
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

        class Contents(val samples: List<Sample>, val rr: List<RrInterval>, val extras: FlightExtras)

        /** Everything a journal folder holds; missing or cut-off files give what could be read. */
        fun read(d: File): Contents {
            fun text(name: String) = File(d, name).takeIf { it.exists() }?.readText() ?: ""
            return Contents(
                parse(text(SAMPLES)),
                FlightFiles.parseRr(text(RR)),
                FlightExtras(
                    events = FlightFiles.parseEvents(text(FlightFiles.EVENTS)),
                    accel = FlightFiles.parseAccel(text(FlightFiles.ACCEL)),
                    wind = FlightFiles.parseWind(text(FlightFiles.WIND))
                )
            )
        }

        /** A journal in [d], for tests and for [open]. */
        fun openIn(d: File): FlightJournal {
            d.deleteRecursively()
            d.mkdirs()
            return FlightJournal(d)
        }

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
                val j = read(d)
                if (j.samples.size >= 10) FlightStore.save(context, j.samples, j.rr, extras = j.extras) else null
            } catch (e: Exception) {
                null
            } finally {
                d.deleteRecursively()
            }
        }
    }
}
