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
class FlightJournal private constructor(private val dir: File, append: Boolean = false) {
    // Wave 5, R3: a resumed journal appends to the same files.
    private var samples: Writer = writer(SAMPLES, append)
    private var rr: Writer = writer(RR, append)
    private var events: Writer = writer(FlightFiles.EVENTS, append)
    private var accel: Writer = writer(FlightFiles.ACCEL, append)
    private var wind: Writer = writer(FlightFiles.WIND, append)

    private fun writer(name: String, append: Boolean): Writer =
        java.io.FileOutputStream(File(dir, name), append).bufferedWriter()

    /** Wave 5, R3: marks the journal as a recording in progress (or updates it), written whole each time. */
    @Synchronized
    fun writeActive(a: ActiveFlight) {
        val tmp = File(dir, "$ACTIVE.tmp")
        tmp.writeText(a.toJson())
        if (!tmp.renameTo(File(dir, ACTIVE))) { File(dir, ACTIVE).writeText(a.toJson()); tmp.delete() }
    }

    /**
     * Wave 5 fix: empties the flight's files (samples, beats, events, peaks, wind); active.json stays. For an armed
     * "flight" that was a ride up: armed again, nothing of it is kept.
     */
    @Synchronized
    fun clearFlight() {
        for (w in listOf(samples, rr, events, accel, wind)) try { w.close() } catch (_: Exception) {}
        samples = writer(SAMPLES, false)
        rr = writer(RR, false)
        events = writer(FlightFiles.EVENTS, false)
        accel = writer(FlightFiles.ACCEL, false)
        wind = writer(FlightFiles.WIND, false)
    }

    /**
     * Wave 5 fix: the flight is in the logbook as [id]. Written right after the save and before [discard], so a kill
     * between the two never saves it twice: recovery drops a journal with this marker whose flight is there.
     */
    @Synchronized
    fun markSaved(id: String) {
        File(dir, SAVED).writeText(id)
    }

    /** Wave 5, R3: the recording has ended: what is left is recovered, never resumed. */
    @Synchronized
    fun endActive() {
        File(dir, ACTIVE).delete()
    }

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

    /**
     * Review fix: the mock-location fixes counted so far, kept in the journal so a recovered or resumed recording keeps
     * them. Written on the first one and then every [MOCK_EVERY] (a tiny file; nothing changes in the air).
     */
    @Synchronized
    fun setMockFixes(n: Int) {
        if (n <= 0 || (n != 1 && n % MOCK_EVERY != 0)) return
        writeMockFile(dir, n)
    }

    /** Review fix: the exact count, written when the recording ends or the journal is closed for recovery. */
    @Synchronized
    fun writeMockFixes(n: Int) {
        if (n > 0) writeMockFile(dir, n)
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
        released(this) // Wave 5, R3
    }

    /** Closes the files and removes the journal: the flight has been saved properly. */
    @Synchronized
    fun discard() {
        for (w in listOf(samples, rr, events, accel, wind)) try { w.close() } catch (_: Exception) {}
        dir.deleteRecursively()
        released(this) // Wave 5, R3
    }

    companion object {
        private const val SAMPLES = "samples.csv"
        private const val RR = "rr.csv"
        /** Wave 5 fix: holds the logbook id once the flight is saved ([markSaved]). */
        const val SAVED = "saved.txt"

        /** Review fix: holds the count of mock-location fixes, when there were any. */
        const val MOCK = "mock.txt"
        const val MOCK_EVERY = 30

        private fun writeMockFile(d: File, n: Int) {
            try {
                val tmp = File(d, "$MOCK.tmp")
                tmp.writeText(n.toString())
                if (!tmp.renameTo(File(d, MOCK))) { File(d, MOCK).writeText(n.toString()); tmp.delete() }
            } catch (_: Exception) {}
        }

        /** The mock-location fixes kept in journal [d] (0 when none). */
        fun mockFixesIn(d: File): Int =
            try { File(d, MOCK).takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0 } catch (e: Exception) { 0 }

        /** The logbook id a journal folder [d] was saved as, if it was. */
        fun savedId(d: File): String? = try { File(d, SAVED).takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.isNotEmpty() } } catch (e: Exception) { null }

        private fun dir(context: Context) = File(context.filesDir, "in-flight")

        // Wave 5, R3: the journal a recording writes into now. Opening, resuming and setting a journal aside for
        // recovery all happen under [lock], so recovery never takes the journal of a flight in progress and a
        // restarted service and the app opening cannot both pick the same journal.
        private val lock = Any()
        @Volatile private var owner: FlightJournal? = null

        private fun released(j: FlightJournal) = synchronized(lock) { if (owner === j) owner = null }

        /** A recording holds the live journal now. */
        val inUse: Boolean get() = owner != null

        fun open(context: Context): FlightJournal = synchronized(lock) { openIn(dir(context)).also { owner = it } }

        /** File holding [ActiveFlight]: present from the start of a real recording to its normal end. */
        const val ACTIVE = "active.json"

        /** Wave 5, R3: a journal this fresh (last fix or update) is resumed instead of recovered. */
        const val RESUME_WITHIN_MS = 15 * 60_000L

        enum class Plan { NONE, RESUME, RECOVER }

        fun readActive(d: File): ActiveFlight? =
            try { File(d, ACTIVE).takeIf { it.exists() }?.readText()?.let { ActiveFlight.fromJson(it) } } catch (e: Exception) { null }

        /** Time of the last fix in the journal [d], from the end of its samples file only. */
        fun lastSampleT(d: File): Long? {
            val f = File(d, SAMPLES)
            if (!f.exists() || f.length() == 0L) return null
            return try {
                java.io.RandomAccessFile(f, "r").use { raf ->
                    val n = minOf(raf.length(), 8192L).toInt()
                    raf.seek(raf.length() - n)
                    val b = ByteArray(n)
                    raf.readFully(b)
                    parse(String(b, Charsets.US_ASCII).substringAfter('\n', "")).lastOrNull()?.t
                        ?: parse(String(b, Charsets.US_ASCII)).lastOrNull()?.t
                }
            } catch (e: Exception) { null }
        }

        /** What to do with the journal in [d] when nothing records into it. */
        fun plan(d: File, nowMs: Long): Plan {
            if (!d.isDirectory || d.listFiles().isNullOrEmpty()) return Plan.NONE
            val a = readActive(d) ?: return Plan.RECOVER
            if (a.demo) return Plan.RECOVER
            if (savedId(d) != null) return Plan.RECOVER // Wave 5 fix: saved already, only left to clear away
            // Wave 5 fix: the phone's clock only (updatedMs is written about once a minute); fixes carry GPS time.
            return if (nowMs - a.updatedMs in 0 until RESUME_WITHIN_MS) Plan.RESUME else Plan.RECOVER
        }

        fun plan(context: Context, nowMs: Long): Plan = if (inUse) Plan.NONE else plan(dir(context), nowMs)

        class Resumed(val contents: Contents, val active: ActiveFlight, val journal: FlightJournal)

        /** Reopens the fresh journal in [d] to go on writing into it; null when it is not one to resume. */
        fun resumeIn(d: File, nowMs: Long): Resumed? {
            if (plan(d, nowMs) != Plan.RESUME) return null
            val a = readActive(d) ?: return null
            for (name in listOf(SAMPLES, RR, FlightFiles.EVENTS, FlightFiles.ACCEL, FlightFiles.WIND)) cutPartialLine(File(d, name))
            val c = read(d)
            return Resumed(c, a, FlightJournal(d, append = true))
        }

        /** Takes the live journal to resume it, unless a recording holds it or it is not fresh. */
        fun claimForResume(context: Context, nowMs: Long): Resumed? = synchronized(lock) {
            if (owner != null) return null
            resumeIn(dir(context), nowMs)?.also { owner = it.journal }
        }

        /** Drops a last line cut short when the app was stopped, so appended lines start on their own line. */
        fun cutPartialLine(f: File) {
            if (!f.exists() || f.length() == 0L) return
            java.io.RandomAccessFile(f, "rw").use { raf ->
                var pos = raf.length() - 1
                val buf = ByteArray(1)
                while (pos >= 0) {
                    raf.seek(pos); raf.readFully(buf)
                    if (buf[0] == '\n'.code.toByte()) break
                    pos--
                }
                if (pos + 1 < raf.length()) raf.setLength(pos + 1)
            }
        }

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

        /** [mockFixes]: review fix, the mock-location fixes kept in the journal. */
        class Contents(val samples: List<Sample>, val rr: List<RrInterval>, val extras: FlightExtras, val mockFixes: Int = 0)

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
                ),
                mockFixesIn(d)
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
        fun recoverAll(d: File, recordingNow: Boolean, isSaved: (String) -> Boolean = { false }, save: (Contents) -> String): List<String> {
            if (!recordingNow) stash(d)
            val left = d.parentFile?.listFiles { f -> f.isDirectory && f.name.startsWith(RECOVERING) }?.sortedBy { it.name } ?: return emptyList()
            val ids = ArrayList<String>()
            for (r in left) {
                // Wave 5 fix: stopped between saving and clearing the journal: the flight is in the logbook already.
                val saved = savedId(r)
                if (saved != null && isSaved(saved)) { r.deleteRecursively(); continue }
                val j = try { read(r) } catch (e: Exception) { continue }
                if (j.samples.size < 10) { r.deleteRecursively(); continue }
                val id = try { save(j) } catch (e: Exception) { continue }
                ids += id
                r.deleteRecursively()
            }
            return ids
        }

        private val recovering = Any()

        /**
         * Saves left-over flights to the logbook; returns the id of the latest one, or null. Wave 5, R3: the live
         * journal is set aside only when no recording holds it and [keepLive] is false (the app is about to resume it).
         */
        fun recover(context: Context, keepLive: Boolean): String? {
            val d = dir(context)
            synchronized(lock) { if (!keepLive && owner == null) stash(d) }
            return synchronized(recovering) {
                recoverAll(d, recordingNow = true, isSaved = { id -> FlightStore.exists(context, id) }) { j ->
                    FlightStore.save(context, j.samples, j.rr, extras = j.extras, mockFixes = j.mockFixes) // review fix
                }.lastOrNull()
            }
        }
    }
}

/**
 * Wave 5, R3: the journal's `active.json`: a real recording in progress. Written at the start, at take-off of an
 * armed flight and about once a minute ([updatedMs]); removed when the recording ends normally. Times are epoch ms.
 */
data class ActiveFlight(
    val startMs: Long,
    val demo: Boolean = false,
    /** Armed and not yet taken off: nothing is in the journal yet. */
    val armed: Boolean = false,
    /** Armed with "Stop by itself after landing" on. */
    val autoStop: Boolean = false,
    val armedAtMs: Long = startMs,
    /** Take-off that began an armed recording; null for a flight started by hand or still armed. */
    val takeOffMs: Long? = null,
    val updatedMs: Long = startMs
) {
    fun toJson(): String = org.json.JSONObject().apply {
        put("startMs", startMs); put("demo", demo); put("armed", armed); put("autoStop", autoStop)
        put("armedAtMs", armedAtMs); takeOffMs?.let { put("takeOffMs", it) }; put("updatedMs", updatedMs)
    }.toString()

    companion object {
        fun fromJson(text: String): ActiveFlight? = try {
            val o = org.json.JSONObject(text)
            val start = o.getLong("startMs")
            ActiveFlight(
                startMs = start, demo = o.optBoolean("demo", false), armed = o.optBoolean("armed", false),
                autoStop = o.optBoolean("autoStop", false), armedAtMs = o.optLong("armedAtMs", start),
                takeOffMs = if (o.has("takeOffMs")) o.getLong("takeOffMs") else null, updatedMs = o.optLong("updatedMs", start)
            )
        } catch (e: Exception) { null }
    }
}
