package com.paraglidingatlas.garud.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * The largest acceleration felt in one second, in g (1 g = standing still). Wave 7, 7.6: [minG] is the smallest in
 * that second (unloading); NaN for flights recorded before it, whose accel.csv has two columns.
 */
data class AccelPeak(val t: Long, val g: Float, val minG: Float = Float.NaN)

/** A wind estimate from circling, as it changed through the flight. */
data class WindPoint(val t: Long, val speedMs: Double, val fromDeg: Double)

/** How the flight felt to the pilot, 1 (low) to 5 (high), and anything they wrote. */
data class SelfRating(val stress: Int, val confidence: Int, val fatigue: Int, val text: String = "")

/** A short recording pinned to a moment of the flight. [file] is inside the flight's folder. */
data class VoiceNote(val file: String, val t: Long, val lengthMs: Long)

/** A written note on a moment of the flight. */
data class Annotation(val t: Long, val text: String)

data class FlightNotes(
    val rating: SelfRating? = null,
    val voiceNotes: List<VoiceNote> = emptyList(),
    val annotations: List<Annotation> = emptyList(),
    // Wave 5, R7: logbook fields. [site] null means not looked up yet; "" means looked up and nothing near.
    // [wingName] null means "the wing in meta.json"; [text] is the pilot's own note on the flight.
    val site: String? = null,
    val wingName: String? = null,
    val text: String = ""
)

/** Written with every flight from version 2 on. A v1 flight has none. */
data class FlightMeta(
    val version: Int = FlightFiles.VERSION, val app: String = "", val wing: Wing? = null, val demo: Boolean = false,
    // Wave 5, R5: where the flight came from: [SOURCE_GARUD] (recorded here) or [SOURCE_IMPORT] (an IGC file from
    // another device). [sourceName] is the imported file's name, [sourceGlider] the glider type in its header.
    val source: String = SOURCE_GARUD, val sourceName: String? = null, val sourceGlider: String? = null,
    // G0, E2: fixes that came from a mock location app (0 when absent). [importedMs]: when an imported flight was
    // imported (null for recordings and for imports made before G0).
    val mockFixes: Int = 0, val importedMs: Long? = null
) {
    // Wave 5, R5
    val imported: Boolean get() = source == SOURCE_IMPORT

    companion object {
        // Wave 5, R5
        const val SOURCE_GARUD = "garud"
        const val SOURCE_IMPORT = "import"
    }
}

/** Everything recorded besides the samples and beat intervals. */
data class FlightExtras(
    val events: List<FlightEvent> = emptyList(),
    val accel: List<AccelPeak> = emptyList(),
    val wind: List<WindPoint> = emptyList()
)

/**
 * Reading and writing the files in one flight's folder. Plain JVM code (files and JSON), so it can be
 * tested without a phone. Version 1 files (summary.json, flight.igc, samples.csv, rr.csv) are unchanged;
 * version 2 adds meta.json, events.csv, accel.csv, wind.csv and notes.json, all optional when reading.
 */
object FlightFiles {
    const val VERSION = 2

    const val SUMMARY = "summary.json"
    const val IGC = "flight.igc"
    const val SAMPLES = "samples.csv"
    const val RR = "rr.csv"
    const val META = "meta.json"
    const val EVENTS = "events.csv"
    const val ACCEL = "accel.csv"
    const val WIND = "wind.csv"
    const val NOTES = "notes.json"
    /** Wave 4, I4-task: the task flown, when one was active (optional, see [TaskJson]). */
    const val TASK = "task.json"
    /** Wave 4, I4-score: the cross-country score, a cache worked out again when missing or from older rules. */
    const val XC = "xc.json"
    // G0: the verdict at take-off (E1), the tour group (E5), the pilot's cut (E4) and the plausible segments (E4,
    // a cache worked out again when missing or stale).
    const val JUDGEMENT = "judgement.json"
    const val TOUR = "tour.json"
    const val CUT = "cut.json"
    const val SEGMENTS = "segments.json"
    /** G1: "Landed early by choice" and its reason (builder D, `game/Ground.kt`). */
    const val CHOICE = "choice.json"

    const val EVENTS_HEADER = "t_ms,type,value\n"
    const val ACCEL_HEADER = "t_ms,peak_g,min_g\n" // Wave 7, 7.6: min_g added; old two-column files still read
    const val WIND_HEADER = "t_ms,speed_ms,from_deg\n"

    // ---------- writing ----------

    fun write(
        dir: File, id: String, samples: List<Sample>, rr: List<RrInterval>,
        extras: FlightExtras = FlightExtras(), meta: FlightMeta = FlightMeta(),
        /** Wave 5, R7: the pilot's name for the IGC header. */
        pilot: String = Igc.DEFAULT_PILOT
    ): FlightSummary {
        dir.mkdirs()
        val summary = Stats.summarise(id, samples, rr)
        File(dir, SUMMARY).writeText(summaryJson(summary).toString())
        File(dir, IGC).writeText(Igc.write(samples, pilot, Igc.gliderOf(meta.wing))) // Wave 5, R7: pilot and glider
        File(dir, SAMPLES).bufferedWriter().use { w ->
            w.write("t_ms,lat,lon,gps_alt_m,baro_alt_m,speed_ms,vario_ms,hr_bpm\n")
            for (s in samples) w.write(FlightJournal.line(s))
        }
        File(dir, RR).bufferedWriter().use { w ->
            w.write("t_ms,rr_ms\n")
            for (r in rr) w.write("${r.t},${r.ms}\n")
        }
        File(dir, META).writeText(metaJson(meta).toString())
        File(dir, EVENTS).writeText(EVENTS_HEADER + extras.events.joinToString("") { eventLine(it) })
        File(dir, ACCEL).writeText(ACCEL_HEADER + extras.accel.joinToString("") { accelLine(it) })
        File(dir, WIND).writeText(WIND_HEADER + extras.wind.joinToString("") { windLine(it) })
        return summary
    }

    fun eventLine(e: FlightEvent): String {
        val value = when (e) {
            is FlightEvent.ThermalEntered -> String.format(Locale.US, "%.2f", e.avgClimb)
            is FlightEvent.ThermalLeft -> String.format(Locale.US, "%.1f;%d;%.2f", e.gainM, e.durationS, e.avgClimb)
            is FlightEvent.Marker -> e.text.replace('\n', ' ').replace('\r', ' ')
            else -> ""
        }
        return "${e.t},${e.type},$value\n"
    }

    // Wave 7, 7.6: the third column only when the lowest g is known.
    fun accelLine(a: AccelPeak) = if (a.minG.isNaN()) String.format(Locale.US, "%d,%.2f\n", a.t, a.g)
    else String.format(Locale.US, "%d,%.2f,%.2f\n", a.t, a.g, a.minG)

    fun windLine(w: WindPoint) = String.format(Locale.US, "%d,%.2f,%.0f\n", w.t, w.speedMs, w.fromDeg)

    // ---------- reading ----------

    /** Reads a whole flight folder, or null if the version 1 files are missing or damaged. */
    fun read(dir: File): Flight? = try {
        val cut = readCut(dir) // G0, E4: the pilot's cut, applied to everything read
        val samples = samplesOf(dir)
        val rrFile = File(dir, RR)
        val rr = if (!rrFile.exists()) emptyList() else parseRr(rrFile.readText())
        val end = cut?.cutMs ?: Long.MAX_VALUE
        val summary = summaryOf(dir, cut) ?: throw java.io.IOException("no summary")
        Flight(
            summary, samples, rr.filter { it.t <= end },
            events = readEvents(dir),
            accel = (optional(dir, ACCEL) { parseAccel(it) } ?: emptyList()).filter { it.t <= end },
            wind = (optional(dir, WIND) { parseWind(it) } ?: emptyList()).filter { it.t <= end },
            notes = readNotes(dir),
            meta = optional(dir, META) { metaFrom(JSONObject(it)) }
        )
    } catch (e: Exception) {
        null
    }

    /** G0, E4: the flight's events, with the pilot's cut applied. Empty when there are none. */
    fun readEvents(dir: File): List<FlightEvent> {
        val all = optional(dir, EVENTS) { parseEvents(it) } ?: emptyList()
        return readCut(dir)?.let { applyCut(all, it.cutMs) } ?: all
    }

    // ---------- G0, E4: cut the recording ----------

    /** The pilot's cut: the recording ends at [cutMs]; [summary] is the summary of the part kept. */
    data class FlightCut(val cutMs: Long, val summary: FlightSummary?)

    fun readCut(dir: File): FlightCut? = optional(dir, CUT) { text ->
        val o = JSONObject(text)
        if (!o.has("cutMs")) null else FlightCut(o.getLong("cutMs"), o.optJSONObject("summary")?.let { runCatching { summaryFrom(it) }.getOrNull() })
    }

    /** Events at or before [cutMs]; a take-off still open there gets its landing at [cutMs]. */
    fun applyCut(events: List<FlightEvent>, cutMs: Long): List<FlightEvent> {
        val kept = events.filter { it.t <= cutMs }.sortedBy { it.t }
        var flying = false
        for (e in kept) when (e) {
            is FlightEvent.TakeOff -> flying = true
            is FlightEvent.Landing -> flying = false
            else -> {}
        }
        return if (flying) kept + FlightEvent.Landing(cutMs) else kept
    }

    /** Caches worked out from the samples, dropped when the cut changes. */
    private val CUT_CACHES = listOf(XC, SEGMENTS, TimeSplit.FILE)

    /**
     * Ends the recording at [cutMs] without changing any recorded file: writes cut.json with the summary of the part
     * kept and drops the caches. False when there is too little before the cut (under 2 fixes) or nothing after it.
     */
    fun writeCut(dir: File, cutMs: Long): Boolean {
        val id = runCatching { summaryFrom(JSONObject(File(dir, SUMMARY).readText())).id }.getOrNull() ?: return false
        val all = allSamplesOf(dir)
        val kept = all.filter { it.t <= cutMs }
        if (kept.size < 2 || kept.size == all.size) return false
        val rr = File(dir, RR).takeIf { it.exists() }?.let { parseRr(it.readText()) }.orEmpty().filter { it.t <= cutMs }
        val summary = Stats.summarise(id, kept, rr)
        atomic(File(dir, CUT), JSONObject().put("version", 1).put("cutMs", cutMs).put("summary", summaryJson(summary)).toString())
        CUT_CACHES.forEach { File(dir, it).delete() }
        return true
    }

    /** "Undo the cut": the whole recording again. */
    fun removeCut(dir: File) {
        val had = File(dir, CUT).exists()
        File(dir, CUT).delete()
        if (had) CUT_CACHES.forEach { File(dir, it).delete() }
    }

    /**
     * Wave 5, R6: the points from samples.csv, or, when it is missing (a zip or backup that kept only the IGC),
     * rebuilt from flight.igc with [IgcRead] (speed and climb worked out as for an imported flight).
     */
    internal fun samplesOf(dir: File): List<Sample> {
        val all = allSamplesOf(dir)
        val cut = readCut(dir) ?: return all // G0, E4
        return all.filter { it.t <= cut.cutMs }
    }

    /** Every fix as recorded, the pilot's cut left out of it (for cutting and undoing). */
    internal fun allSamplesOf(dir: File): List<Sample> {
        val csv = File(dir, SAMPLES)
        if (csv.exists()) return FlightJournal.parse(csv.readText())
        val igc = File(dir, IGC)
        val text = String(igc.readBytes(), Charsets.ISO_8859_1)
        return FlightImport.derive(FlightImport.inOrder(IgcRead.samples(text)))
    }

    fun readSummary(dir: File): FlightSummary? = try {
        summaryOf(dir, readCut(dir)) // G0, E4: the part kept
    } catch (e: Exception) {
        null
    }

    /**
     * The summary of what is kept: the recording's own without a cut; with one, the cut's, and when that does not read,
     * worked out again from the samples before the cut (review fix: never the whole recording's summary with the cut
     * samples). Throws when the recording's summary does not read.
     */
    private fun summaryOf(dir: File, cut: FlightCut?): FlightSummary? {
        val whole = summaryFrom(JSONObject(File(dir, SUMMARY).readText()))
        if (cut == null) return whole
        cut.summary?.let { return it }
        val kept = allSamplesOf(dir).filter { it.t <= cut.cutMs }
        if (kept.size < 2) return whole
        val rr = File(dir, RR).takeIf { it.exists() }?.let { parseRr(it.readText()) }.orEmpty().filter { it.t <= cut.cutMs }
        return Stats.summarise(whole.id, kept, rr)
    }

    /** An optional file: null when missing or unreadable, so a damaged extra never hides the flight. */
    private fun <T> optional(dir: File, name: String, parse: (String) -> T): T? {
        val f = File(dir, name)
        if (!f.exists()) return null
        return try { parse(f.readText()) } catch (e: Exception) { null }
    }

    fun parseRr(text: String): List<RrInterval> = text.lineSequence().mapNotNull { l ->
        val p = l.split(',')
        if (p.size == 2) p[0].trim().toLongOrNull()?.let { t -> p[1].trim().toIntOrNull()?.let { RrInterval(t, it) } } else null
    }.toList()

    /** Lines that do not read (the header, a line cut short) are skipped. */
    fun parseEvents(text: String): List<FlightEvent> = text.lineSequence().mapNotNull { l ->
        val p = l.split(',', limit = 3)
        if (p.size < 2) return@mapNotNull null
        val t = p[0].trim().toLongOrNull() ?: return@mapNotNull null
        val v = p.getOrElse(2) { "" }
        when (p[1].trim()) {
            "takeoff" -> FlightEvent.TakeOff(t)
            "landing" -> FlightEvent.Landing(t)
            "thermal_in" -> v.trim().toDoubleOrNull()?.let { FlightEvent.ThermalEntered(t, it) }
            "thermal_out" -> {
                val q = v.split(';')
                val gain = q.getOrNull(0)?.trim()?.toDoubleOrNull()
                val dur = q.getOrNull(1)?.trim()?.toLongOrNull()
                val avg = q.getOrNull(2)?.trim()?.toDoubleOrNull()
                if (gain != null && dur != null && avg != null) FlightEvent.ThermalLeft(t, gain, dur, avg) else null
            }
            "glide" -> FlightEvent.GlideStarted(t)
            "marker" -> FlightEvent.Marker(t, v)
            else -> null
        }
    }.toList()

    fun parseAccel(text: String): List<AccelPeak> = text.lineSequence().mapNotNull { l ->
        val p = l.split(',')
        if (p.size != 2 && p.size != 3) return@mapNotNull null // Wave 7, 7.6: two columns before, three from now
        val t = p[0].trim().toLongOrNull()
        val g = p[1].trim().toFloatOrNull()
        val low = if (p.size == 3) p[2].trim().toFloatOrNull() ?: Float.NaN else Float.NaN
        // Wave 7, 7.6: a lowest g above the highest cannot be: the line is damaged.
        if (t != null && g != null && !g.isNaN() && !(low > g)) AccelPeak(t, g, low) else null
    }.toList()

    fun parseWind(text: String): List<WindPoint> = text.lineSequence().mapNotNull { l ->
        val p = l.split(',')
        if (p.size != 3) return@mapNotNull null
        val t = p[0].trim().toLongOrNull()
        val s = p[1].trim().toDoubleOrNull()
        val d = p[2].trim().toDoubleOrNull()
        if (t != null && s != null && d != null) WindPoint(t, s, d) else null
    }.toList()

    // Wave 4, I4-task: the task flown, kept with the flight.
    fun writeTask(dir: File, task: FlightTask) = File(dir, TASK).writeText(TaskJson.encode(task))
    fun readTask(dir: File): FlightTask? = optional(dir, TASK) { TaskJson.decode(it) }

    // G0, E5: the tour group the flight was flown with.
    fun writeTour(dir: File, t: TourTag) = atomic(File(dir, TOUR), TourTags.encode(t))
    fun readTour(dir: File): TourTag? = optional(dir, TOUR) { TourTags.decode(it) }

    /**
     * G0: a temporary file renamed over the old one. Review fix: the temporary file has a name of its own, so two
     * writers of the same file (the logbook and the game) never write into one temporary file.
     */
    internal fun atomic(f: File, text: String) {
        val tmp = File.createTempFile(f.name + ".", ".tmp", f.parentFile)
        try {
            tmp.writeText(text)
            if (!tmp.renameTo(f)) f.writeText(text)
        } finally { if (tmp.exists()) tmp.delete() }
    }

    // ---------- notes ----------

    /** Lock for every notes.json read-modify-write, so the rating and voice notes never overwrite each other. */
    private val notesLock = Any()

    /** Written to a temporary file and renamed over the old one, so a crash mid-write never leaves half a file. */
    fun writeNotes(dir: File, notes: FlightNotes) = synchronized(notesLock) {
        val tmp = File(dir, "$NOTES.tmp")
        tmp.writeText(notesJson(notes).toString())
        if (!tmp.renameTo(File(dir, NOTES))) {
            File(dir, NOTES).writeText(tmp.readText()); tmp.delete()
        }
    }

    /** Reads notes.json, applies [change] and writes the result, all under one lock. Returns what was written. */
    fun updateNotes(dir: File, change: (FlightNotes) -> FlightNotes): FlightNotes = synchronized(notesLock) {
        val next = change(readNotes(dir))
        writeNotes(dir, next)
        next
    }

    /**
     * Wave 5: as [updateNotes], but only when notes.json is missing or reads; a file that exists and does not read
     * is never written over (it may hold the pilot's notes, to be recovered). Returns null then.
     */
    fun updateNotesIfReadable(dir: File, change: (FlightNotes) -> FlightNotes): FlightNotes? = synchronized(notesLock) {
        val f = File(dir, NOTES)
        val current = if (!f.exists()) FlightNotes() else try { notesFrom(JSONObject(f.readText())) } catch (e: Exception) { return null }
        val next = change(current)
        writeNotes(dir, next)
        next
    }

    fun readNotes(dir: File): FlightNotes = optional(dir, NOTES) { notesFrom(JSONObject(it)) } ?: FlightNotes()

    fun notesJson(n: FlightNotes) = JSONObject().apply {
        n.rating?.let { r ->
            put("rating", JSONObject().put("stress", r.stress).put("confidence", r.confidence).put("fatigue", r.fatigue).put("text", r.text))
        }
        put("voiceNotes", JSONArray().apply {
            n.voiceNotes.forEach { put(JSONObject().put("file", it.file).put("t_ms", it.t).put("length_ms", it.lengthMs)) }
        })
        put("annotations", JSONArray().apply { n.annotations.forEach { put(JSONObject().put("t_ms", it.t).put("text", it.text)) } })
        // Wave 5, R7
        n.site?.let { put("site", it) }
        n.wingName?.let { put("wingName", it) }
        if (n.text.isNotEmpty()) put("text", n.text)
    }

    fun notesFrom(o: JSONObject): FlightNotes {
        val rating = o.optJSONObject("rating")?.let { r ->
            SelfRating(r.optInt("stress", 3).coerceIn(1, 5), r.optInt("confidence", 3).coerceIn(1, 5),
                r.optInt("fatigue", 3).coerceIn(1, 5), r.optString("text", ""))
        }
        val voice = o.optJSONArray("voiceNotes")?.let { a ->
            (0 until a.length()).mapNotNull { i ->
                a.optJSONObject(i)?.let { v -> v.optString("file").takeIf { it.isNotEmpty() }?.let { VoiceNote(it, v.optLong("t_ms"), v.optLong("length_ms")) } }
            }
        } ?: emptyList()
        val notes = o.optJSONArray("annotations")?.let { a ->
            (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { Annotation(it.optLong("t_ms"), it.optString("text")) } }
        } ?: emptyList()
        // Wave 5, R7: logbook fields, absent in notes written before Wave 5.
        val site = if (o.has("site") && !o.isNull("site")) o.optString("site") else null
        val wingName = if (o.has("wingName") && !o.isNull("wingName")) o.optString("wingName") else null
        return FlightNotes(rating, voice, notes, site, wingName, o.optString("text", ""))
    }

    // ---------- meta and summary ----------

    fun metaJson(m: FlightMeta) = JSONObject().apply {
        put("version", m.version)
        put("app", m.app)
        put("demo", m.demo)
        // Wave 5, R5
        put("source", m.source)
        m.sourceName?.let { put("sourceName", it) }
        m.sourceGlider?.let { put("sourceGlider", it) }
        put("mockFixes", m.mockFixes) // G0, E2
        m.importedMs?.let { put("importedMs", it) }
        m.wing?.let { w ->
            put("wing", JSONObject().apply {
                put("make", w.make); put("model", w.model); put("size", w.size); put("cert", w.cert.name)
                put("generic", w.generic)
                put("polar", JSONArray().apply {
                    listOf(w.minSinkKmh to w.minSink, w.trimKmh to w.trimSink, w.fullBarKmh to w.fullBarSink)
                        .forEach { (v, s) -> put(JSONArray().put(v).put(s)) }
                })
                w.referenceKg?.let { put("referenceKg", it) }
            })
        }
    }

    fun metaFrom(o: JSONObject): FlightMeta {
        val wing = o.optJSONObject("wing")?.let { w ->
            val p = w.optJSONArray("polar")
            fun pt(i: Int, j: Int, def: Double) = p?.optJSONArray(i)?.optDouble(j, def) ?: def
            val d = Wing()
            Wing(
                make = w.optString("make"), model = w.optString("model"), size = w.optString("size"),
                cert = Cert.entries.firstOrNull { it.name == w.optString("cert") } ?: Cert.EN_B,
                generic = w.optBoolean("generic", true),
                minSinkKmh = pt(0, 0, d.minSinkKmh), minSink = pt(0, 1, d.minSink),
                trimKmh = pt(1, 0, d.trimKmh), trimSink = pt(1, 1, d.trimSink),
                fullBarKmh = pt(2, 0, d.fullBarKmh), fullBarSink = pt(2, 1, d.fullBarSink),
                referenceKg = if (w.has("referenceKg")) w.optDouble("referenceKg") else null
            )
        }
        return FlightMeta(
            o.optInt("version", 1), o.optString("app"), wing, o.optBoolean("demo", false),
            // Wave 5, R5: older flights have no source: recorded by Garud.
            source = o.optString("source").ifBlank { FlightMeta.SOURCE_GARUD },
            sourceName = o.optString("sourceName").takeIf { o.has("sourceName") },
            sourceGlider = o.optString("sourceGlider").takeIf { o.has("sourceGlider") },
            // G0, E2: older flights have neither.
            mockFixes = o.optInt("mockFixes", 0).coerceAtLeast(0),
            importedMs = if (o.has("importedMs")) o.optLong("importedMs") else null
        )
    }

    fun summaryJson(s: FlightSummary) = JSONObject().apply {
        put("id", s.id)
        put("startMs", s.startMs)
        put("durationS", s.durationS)
        put("maxAltM", s.maxAltM)
        put("maxClimb", s.maxClimb.toDouble())
        put("distanceKm", s.distanceKm.toDouble())
        s.avgHr?.let { put("avgHr", it) }
        s.maxHr?.let { put("maxHr", it) }
        s.rmssdMs?.let { put("rmssdMs", it) }
    }

    fun summaryFrom(o: JSONObject) = FlightSummary(
        id = o.getString("id"),
        startMs = o.getLong("startMs"),
        durationS = o.getLong("durationS"),
        maxAltM = o.getInt("maxAltM"),
        maxClimb = o.getDouble("maxClimb").toFloat(),
        distanceKm = o.getDouble("distanceKm").toFloat(),
        avgHr = if (o.has("avgHr")) o.getInt("avgHr") else null,
        maxHr = if (o.has("maxHr")) o.getInt("maxHr") else null,
        rmssdMs = if (o.has("rmssdMs")) o.getInt("rmssdMs") else null
    )
}
