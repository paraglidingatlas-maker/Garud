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

    /** Closes the files and keeps them, for recovery at the next start. */
    @Synchronized
    fun close() {
        for (w in listOf(samples, rr, events, accel, wind)) try { w.close() } catch (_: Exception) {}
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

        /** Prefix of a journal set aside for recovery, so a new flight can start its own. */
        const val RECOVERING = "in-flight-recovering-"

        /**
         * A journal in [d], for tests and for [open]. A journal already there (left by a crash) is not
         * deleted: it is set aside for [recoverAll].
         */
        fun openIn(d: File): FlightJournal {
            stash(d)
            d.deleteRecursively() // only if the rename failed and nothing could be kept
            d.mkdirs()
            return FlightJournal(d)
        }

        /** Renames a left-over journal [d] to in-flight-recovering-<time> next to it. */
        fun stash(d: File, nowMs: Long = System.currentTimeMillis()) {
            if (!d.isDirectory) return
            if (d.listFiles().isNullOrEmpty()) { d.delete(); return }
            var n = 0
            var target: File
            do { target = File(d.parentFile, RECOVERING + nowMs + if (n > 0) "-$n" else ""); n++ } while (target.exists())
            d.renameTo(target)
        }

        /**
         * Saves every unfinished flight left behind by a crash or forced close. The live journal in [d] is
         * set aside first unless a flight is recording now; set-aside journals from earlier attempts are
         * tried again. A journal is deleted only once [save] has returned; if it throws, the folder stays for
         * the next start. Journals with too little in them are dropped. Returns the ids saved, oldest first.
         */
        fun recoverAll(d: File, recordingNow: Boolean, save: (Contents) -> String): List<String> {
            if (!recordingNow) stash(d)
            val left = d.parentFile?.listFiles { f -> f.isDirectory && f.name.startsWith(RECOVERING) }?.sortedBy { it.name } ?: return emptyList()
            val ids = ArrayList<String>()
            for (r in left) {
                val j = try { read(r) } catch (e: Exception) { continue }
                if (j.samples.size < 10) { r.deleteRecursively(); continue }
                val id = try { save(j) } catch (e: Exception) { continue }
                ids += id
                r.deleteRecursively()
            }
            return ids
        }

        /** Saves left-over flights to the logbook; returns the id of the latest one, or null. */
        fun recover(context: Context, recordingNow: Boolean): String? =
            recoverAll(dir(context), recordingNow) { j -> FlightStore.save(context, j.samples, j.rr, extras = j.extras) }.lastOrNull()
    }
}
