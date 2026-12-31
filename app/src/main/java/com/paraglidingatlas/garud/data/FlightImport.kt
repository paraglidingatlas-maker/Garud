package com.paraglidingatlas.garud.data

import com.paraglidingatlas.garud.record.VarioFilter
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import com.paraglidingatlas.garud.l10n.tr

// Wave 5, R5: importing IGC files from other varios and apps.

/** What an IGC file's header says. Blank when a line is missing. */
data class IgcHeader(val pilot: String = "", val glider: String = "", val logger: String = "", val dateMs: Long? = null)

/** A file read and worked through, ready to be saved as a flight. [bytes] is the original file, kept as it is. */
class PreparedFlight(
    val name: String,
    val bytes: ByteArray,
    val header: IgcHeader,
    val samples: List<Sample>,
    val events: List<FlightEvent>,
    val wind: List<WindPoint>,
    /** Take-off (or the first fix when none was found), for finding the same flight already in the logbook. */
    val key: FlightKey,
    /** Step 1 (XCTrack): beat-to-beat gaps from a pulse kept beside the flight; empty for a plain import. */
    val rr: List<RrInterval> = emptyList()
)

/** When and where a flight took off, for spotting the same flight twice. */
data class FlightKey(val id: String, val takeOffMs: Long, val lat: Double, val lon: Double)

/** The result of reading one file: a flight, or why not. */
sealed class IgcPrepare {
    class Ok(val flight: PreparedFlight) : IgcPrepare()
    data class Bad(val reason: String) : IgcPrepare()
}

enum class ImportOutcome { IMPORTED, DUPLICATE, UNREADABLE }

/** One file's result, for the list after an import. [id] is the flight saved or found already. */
data class ImportItem(
    val name: String, val outcome: ImportOutcome, val id: String? = null, val reason: String? = null,
    /** The file's glider matched the pilot's wing, so the flight counts for it. */
    val wingMatched: Boolean = false, val glider: String = "", val startMs: Long? = null
)

/** A file to import: its name and a way to open it (a content URI on the phone, a file in tests). */
class ImportSource(val name: String, val open: () -> InputStream)

/**
 * Reads IGC files from other varios and apps (XCTrack, SeeYou Navigator, Flymaster and the like) into Garud flights.
 * Pure Kotlin on files, so it runs in tests: the screen hands it the flights folder and a temporary folder.
 *
 * - Fixes come from [IgcRead] (both HFDTE forms, midnight UTC, fixes marked V left out, I-record extensions ignored).
 * - Pressure altitude is used for climb and events when it is there and believable; when the GPS altitude column
 *   is empty (all zero) the pressure altitude stands in for it.
 * - Ground speed from the positions (over about four seconds; between neighbours for a slow logger), climb through
 *   the same [VarioFilter] the recorder uses (the plain height change between fixes over 5 s apart), pulse empty. Events from [EventDetector.run] and wind from [WindEstimator], as for a recorded flight.
 * - Saved as a normal flight folder with the original file kept byte for byte as flight.igc.
 */
object FlightImport {
    /** Larger than any real IGC file (a 10 h flight at 1 s is about 1.5 MB). */
    const val MAX_BYTES = 25 * 1024 * 1024
    /** Not shown to the pilot: marks a file left for the next look. */
    const val STILL_WRITTEN = "still being written"
    const val MIN_FIXES = 30
    const val MIN_SPAN_MS = 60_000L
    /** The same flight: take-off within 30 s and within 1 km. */
    const val SAME_TIME_MS = 30_000L
    const val SAME_PLACE_M = 1_000.0
    /** A fix this far from the one before, at this speed or more, is not where the glider was. */
    const val JUMP_M = 1_000.0
    const val JUMP_MS = 100.0
    /** Only a short run of fixes (a stale start, a thrown fix or two) is dropped as being in the wrong place. */
    const val JUMP_MAX_FIXES = 60

    // ---------- reading ----------

    fun header(text: String): IgcHeader {
        var pilot = ""; var glider = ""; var logger = ""; var date: Long? = null
        for (raw in text.lineSequence()) {
            val line = raw.trimEnd('\r', '\n', ' ')
            if (line.startsWith("B")) break // the header is over
            if (line.length < 5 || !(line.startsWith("H"))) continue
            val code = line.substring(2, 5)
            val value = line.substringAfter(':', "").trim()
            when (code) {
                "DTE" -> if (date == null) date = IgcRead.dateOf(line)
                "PLT" -> if (pilot.isEmpty()) pilot = clean(value)
                "GTY" -> if (glider.isEmpty()) glider = clean(value)
                "FTY" -> if (logger.isEmpty()) logger = clean(value)
            }
        }
        return IgcHeader(pilot, glider, logger, date)
    }

    /** Header values some loggers fill with "NIL", "NKN" or "-" mean nothing. */
    private fun clean(v: String): String {
        val t = v.trim().take(80)
        return if (t.uppercase(Locale.US) in setOf("NIL", "NKN", "NONE", "-", "UNKNOWN", "N/A")) "" else t
    }

    /** Reads a whole file, refusing one over [MAX_BYTES]; null when too large. */
    fun readCapped(input: InputStream): ByteArray? = input.use { s ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val n = s.read(buf)
            if (n < 0) break
            total += n
            if (total > MAX_BYTES) return null
            out.write(buf, 0, n)
        }
        out.toByteArray()
    }

    /** Reads one file into a flight, or says why it cannot be. */
    fun prepare(name: String, bytes: ByteArray): IgcPrepare {
        if (bytes.isEmpty()) return IgcPrepare.Bad(tr("The file is empty."))
        if (bytes.size > MAX_BYTES) return IgcPrepare.Bad(tr("Too large for an IGC file."))
        if (bytes.any { it == 0.toByte() }) return IgcPrepare.Bad(tr("Not an IGC file."))
        // IGC is plain ASCII; Latin-1 reads every byte, so odd characters in a header never stop the import.
        val text = String(bytes, Charsets.ISO_8859_1).removePrefix("\u00EF\u00BB\u00BF")
        val head = header(text)
        val raw = IgcRead.samples(text)
        val anyB = text.lineSequence().any { it.startsWith("B") }
        if (head.dateMs == null) return IgcPrepare.Bad(if (anyB) tr("No date line (HFDTE) in the file.") else tr("Not an IGC file."))
        if (raw.isEmpty()) return IgcPrepare.Bad(if (anyB) tr("No valid track points.") else tr("No track points (B records)."))
        val ordered = withoutJumps(inOrder(raw))
        if (ordered.size < MIN_FIXES || ordered.last().t - ordered.first().t < MIN_SPAN_MS)
            return IgcPrepare.Bad(tr("Too short to be a flight ({0} points).", ordered.size))
        val samples = derive(ordered)
        val events = landedAtEnd(samples, EventDetector.run(samples))
        val wind = winds(samples)
        val key = keyOf(idFor(samples.first().t), samples, events)
        return IgcPrepare.Ok(PreparedFlight(name, bytes, head, samples, events, wind, key))
    }

    /**
     * A file that stops while the glider is still "flying" (most varios stop recording at touch-down, before the
     * minute of standing still a landing needs) gets its landing at the last fix that was clearly moving: ground
     * speed over 8 km/h or a climb or sink over 1 m/s. For a recording that really ends in the air, that is its
     * last fix. An open thermal is closed there too. 277 of the owner's 367 files end this way.
     */
    internal fun landedAtEnd(samples: List<Sample>, events: List<FlightEvent>): List<FlightEvent> {
        val takeOff = events.lastOrNull { it is FlightEvent.TakeOff || it is FlightEvent.Landing } as? FlightEvent.TakeOff ?: return events
        val moving = samples.lastOrNull { it.t > takeOff.t && (it.speed > EventDetector.MOVING_SPEED || abs(it.vario) > 1f) } ?: return events
        // Never before the last thing found in the air.
        val at = maxOf(moving.t, events.last().t)
        val out = events.toMutableList()
        val open = events.lastOrNull { it is FlightEvent.ThermalEntered || it is FlightEvent.ThermalLeft } as? FlightEvent.ThermalEntered
        if (open != null) {
            val a = samples.firstOrNull { it.t >= open.t }; val b = samples.lastOrNull { it.t <= at }
            if (a != null && b != null && b.t > a.t) {
                val gain = (b.baroAlt ?: b.gpsAlt) - (a.baroAlt ?: a.gpsAlt); val s = (b.t - a.t) / 1000
                out += FlightEvent.ThermalLeft(at, gain, s, gain / s)
            }
        }
        out += FlightEvent.Landing(at)
        return out
    }

        /** Keeps fixes in time order: a fix at or before the one kept last (a repeat) is dropped. */
    internal fun inOrder(raw: List<Sample>): List<Sample> {
        val out = ArrayList<Sample>(raw.size)
        for (s in raw) if (out.isEmpty() || s.t > out.last().t) out += s
        return out
    }

    /**
     * Drops fixes in the wrong place: a logger that starts with its last known position (often another country),
     * or a single fix thrown far off. The track is cut wherever the next fix is over [JUMP_M] away at more than
     * [JUMP_MS] m/s, which no glider does; the longest piece is kept, with every other piece that joins on to it
     * at a believable speed or is longer than [JUMP_MAX_FIXES] fixes. Found in 5 of the owner's 367 flights (docs/research/library-run.md).
     */
    internal fun withoutJumps(s: List<Sample>): List<Sample> {
        fun jump(a: Sample, b: Sample): Boolean {
            val d = Stats.haversine(a.lat, a.lon, b.lat, b.lon)
            return d > JUMP_M && d / ((b.t - a.t).coerceAtLeast(1_000L) / 1000.0) > JUMP_MS
        }
        val cuts = (1 until s.size).filter { jump(s[it - 1], s[it]) }
        if (cuts.isEmpty()) return s
        val pieces = (listOf(0) + cuts).zip(cuts + s.size).map { (a, b) -> s.subList(a, b) }
        val main = pieces.indices.maxBy { pieces[it].size }
        val keep = BooleanArray(pieces.size).also { it[main] = true }
        var edge = pieces[main].last()
        // A long piece is never dropped: two long pieces that do not join are a logger that lost time, not a glitch.
        for (i in main + 1 until pieces.size) if (pieces[i].size > JUMP_MAX_FIXES || !jump(edge, pieces[i].first())) { keep[i] = true; edge = pieces[i].last() }
        edge = pieces[main].first()
        for (i in main - 1 downTo 0) if (pieces[i].size > JUMP_MAX_FIXES || !jump(pieces[i].last(), edge)) { keep[i] = true; edge = pieces[i].first() }
        return pieces.filterIndexed { i, _ -> keep[i] }.flatten()
    }

    /**
     * Pressure altitude is believable when nearly every fix has one, it stays in the range of the air (-500 m to
     * 9000 m), it never jumps 100 m between close fixes, and it is within 1000 m of the GPS altitude (the two differ
     * by the day's pressure, a few hundred metres at most).
     */
    internal fun pressureOk(s: List<Sample>): Boolean {
        val withBaro = s.count { it.baroAlt != null }
        if (withBaro < s.size * 0.9) return false
        for (i in s.indices) {
            val b = s[i].baroAlt ?: continue
            if (b < -500 || b > 9_000) return false
            if (i > 0) {
                val p = s[i - 1].baroAlt
                if (p != null && s[i].t - s[i - 1].t <= 5_000 && abs(b - p) > 100) return false
            }
        }
        val diffs = s.filter { it.baroAlt != null && it.gpsAlt != 0.0 }.map { abs(it.baroAlt!! - it.gpsAlt) }.sorted()
        return diffs.isEmpty() || diffs[diffs.size / 2] < 1_000
    }

    /** Speed from the positions, climb through the recorder's filter, pressure altitude used when believable. */
    internal fun derive(fixes: List<Sample>): List<Sample> {
        val baro = pressureOk(fixes)
        // A logger without GPS altitude writes zeros there: the pressure altitude is then the only height.
        val noGpsAlt = fixes.count { it.gpsAlt == 0.0 } > fixes.size * 0.9
        val pts = fixes.map { f ->
            val b = if (baro) f.baroAlt else null
            f.copy(baroAlt = b, gpsAlt = if (noGpsAlt && b != null) b else f.gpsAlt)
        }
        // Same filters as FlightRecorder: the barometer's default one, or the slower one for GPS height.
        val filter = if (baro) VarioFilter() else VarioFilter(altitudeTauS = 1.5, varioTauS = 3.0)
        val n = pts.size
        return pts.mapIndexed { i, p ->
            // Two fixes either side at a fix a second; one either side for a slow logger (a fix every 8 s or more
            // read as standing still before chat 25, and its climb as zero).
            var a = pts[maxOf(0, i - 2)]
            var z = pts[minOf(n - 1, i + 2)]
            if (z.t - a.t > 30_000) { a = pts[maxOf(0, i - 1)]; z = pts[minOf(n - 1, i + 1)] }
            val dt = (z.t - a.t) / 1000.0
            val speed = if (dt > 0 && dt <= 60) (Stats.haversine(a.lat, a.lon, z.lat, z.lon) / dt) else 0.0
            val alt = p.baroAlt ?: p.gpsAlt
            // The recorder's filter starts again after 5 s without a fix; between slow fixes the climb is the
            // height change over the time between them.
            val filtered = filter.update(alt, p.t / 1000.0)
            val step = if (i > 0) (p.t - pts[i - 1].t) / 1000.0 else 0.0
            val vario = if (step > 5.0 && step <= 60.0) (alt - (pts[i - 1].baroAlt ?: pts[i - 1].gpsAlt)) / step else filtered
            p.copy(speed = speed.toFloat(), vario = vario.toFloat(), hr = null)
        }
    }

    private fun winds(samples: List<Sample>): List<WindPoint> {
        val est = WindEstimator()
        val out = ArrayList<WindPoint>()
        var track: Double? = null
        for (i in samples.indices) {
            val s = samples[i]
            if (i > 0) {
                val p = samples[i - 1]
                if (Stats.haversine(p.lat, p.lon, s.lat, s.lon) > 2.0) track = WindEstimator.bearing(p.lat, p.lon, s.lat, s.lon)
            }
            est.add(s.t, s.speed.toDouble(), track)?.let { w ->
                if (w.atMs != out.lastOrNull()?.t) out += WindPoint(w.atMs, w.speed, w.fromDeg)
            }
        }
        return out
    }

    /** The flight id, from the first fix in UTC, as for recorded flights: one file can only be saved once. */
    fun idFor(firstMs: Long): String {
        val f = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
        f.timeZone = TimeZone.getTimeZone("UTC")
        return f.format(Date(firstMs))
    }

    fun keyOf(id: String, samples: List<Sample>, events: List<FlightEvent>): FlightKey {
        val t = events.firstOrNull { it is FlightEvent.TakeOff }?.t ?: samples.first().t
        val at = samples.firstOrNull { it.t >= t } ?: samples.last()
        return FlightKey(id, t, at.lat, at.lon)
    }

    fun isDuplicate(key: FlightKey, known: Collection<FlightKey>): FlightKey? = known.firstOrNull {
        it.id == key.id || (abs(it.takeOffMs - key.takeOffMs) <= SAME_TIME_MS &&
            Stats.haversine(it.lat, it.lon, key.lat, key.lon) <= SAME_PLACE_M)
    }

    // ---------- the logbook already there ----------

    /**
     * Take-off time and place of every real flight in [root], for spotting duplicates. Reads events.csv and the
     * start of samples.csv only (up to take-off), so a long logbook is quick. Sample flights are left out.
     */
    fun known(root: File): MutableList<FlightKey> =
        (root.listFiles() ?: emptyArray()).filter { it.isDirectory && !DemoFlights.isDemo(it.name) }
            .mapNotNull { keyOf(it) }.toMutableList()

    fun keyOf(dir: File): FlightKey? = try {
        val events = File(dir, FlightFiles.EVENTS).takeIf { it.exists() }?.let { FlightFiles.parseEvents(it.readText()) } ?: emptyList()
        val takeOff = events.firstOrNull { it is FlightEvent.TakeOff }?.t
        var found: FlightKey? = null
        if (!File(dir, FlightFiles.SAMPLES).exists()) { // Wave 5: a flight kept with its IGC only
            val s = FlightFiles.samplesOf(dir)
            found = (s.firstOrNull { takeOff == null || it.t >= takeOff } ?: s.lastOrNull())?.let { FlightKey(dir.name, takeOff ?: it.t, it.lat, it.lon) }
        } else File(dir, FlightFiles.SAMPLES).bufferedReader().use { r ->
            var last: FlightKey? = null
            while (true) {
                val line = r.readLine() ?: break
                val p = line.split(',', limit = 4)
                if (p.size < 3) continue
                val t = p[0].toLongOrNull() ?: continue
                val lat = p[1].toDoubleOrNull() ?: continue
                val lon = p[2].toDoubleOrNull() ?: continue
                last = FlightKey(dir.name, takeOff ?: t, lat, lon)
                if (takeOff == null || t >= takeOff) { found = last; break }
            }
            if (found == null) found = last
        }
        found
    } catch (e: Exception) {
        null
    }

    // ---------- the wing ----------

    /** Words and number groups, lower case: "ADVANCE IOTA2 (26)" is advance, iota, 2, 26. */
    private fun tokens(s: String): List<String> =
        Regex("[\\p{L}]+|[0-9]+").findAll(s.lowercase(Locale.ROOT)).map { it.value }.toList()

    /**
     * The file's glider type is the pilot's wing: the wing's model, as whole words and number groups, appears in the
     * glider type, and is not followed by a one-digit number (a newer version). "ADVANCE IOTA2", "Iota 2 26" and
     * "Advance IOTA 2 26" match an Advance Iota 2; "Iota DLS" does not, and a wing "Iota" does not match "Iota 2".
     * A wing with no model, or the generic wing, never matches: the make alone says too little.
     */
    fun wingMatches(glider: String, wing: Wing): Boolean {
        if (wing.generic) return false
        val m = tokens(wing.model)
        val g = tokens(glider)
        if (m.isEmpty() || g.size < m.size) return false
        for (i in 0..g.size - m.size) {
            if (g.subList(i, i + m.size) != m) continue
            val next = g.getOrNull(i + m.size)
            val newerVersion = next != null && next.length == 1 && next[0].isDigit()
            if (!newerVersion) return true
        }
        return false
    }

    // ---------- saving ----------

    /**
     * Saves [p] as a flight in [root], through [tmpRoot] (on the same disk) so a half-written flight never shows in
     * the logbook. [wing] is set in meta when the flight counts for it. Returns the id, or null when the folder exists.
     */
    fun write(root: File, tmpRoot: File, p: PreparedFlight, wing: Wing?, app: String, nowMs: Long = System.currentTimeMillis()): String? {
        val id = p.key.id
        val dir = File(root, id)
        if (dir.exists()) return null
        root.mkdirs()
        val tmp = File(tmpRoot, id)
        tmp.deleteRecursively()
        tmpRoot.mkdirs()
        try {
            val meta = FlightMeta(
                app = app, wing = wing, demo = false, source = FlightMeta.SOURCE_IMPORT,
                sourceName = p.name, sourceGlider = p.header.glider.ifBlank { null },
                importedMs = nowMs // G0: fresh import or history
            )
            FlightFiles.write(tmp, id, p.samples, p.rr, FlightExtras(events = p.events, wind = p.wind), meta)
            // The original file, byte for byte: its security record stays valid for contest servers.
            File(tmp, FlightFiles.IGC).writeBytes(p.bytes)
            if (!tmp.renameTo(dir)) {
                tmp.copyRecursively(dir, overwrite = false)
                tmp.deleteRecursively()
            }
            return id
        } catch (e: Exception) {
            tmp.deleteRecursively()
            throw e
        }
    }

    /**
     * Imports every source in turn: read, check, save. Reports progress as (done, total). Files already in the
     * logbook, or twice in the same import, are reported as duplicates and not written.
     */
    fun run(
        sources: List<ImportSource>, root: File, tmpRoot: File, wing: Wing, app: String,
        /** Step 1 (XCTrack): adds what Garud kept beside the flight (the pulse) before it is saved. */
        enrich: (PreparedFlight) -> PreparedFlight = { it },
        /** Step 1 (XCTrack): false for a file to leave for now (its flight is still going on); it is reported with [STILL_WRITTEN]. */
        accept: (PreparedFlight) -> Boolean = { true },
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<ImportItem> {
        val known = known(root)
        val out = ArrayList<ImportItem>(sources.size)
        sources.forEachIndexed { i, src ->
            onProgress(i, sources.size)
            out += one(src, root, tmpRoot, wing, app, known, enrich, accept)
        }
        onProgress(sources.size, sources.size)
        tmpRoot.deleteRecursively()
        return out
    }

    private fun one(
        src: ImportSource, root: File, tmpRoot: File, wing: Wing, app: String, known: MutableList<FlightKey>,
        enrich: (PreparedFlight) -> PreparedFlight, accept: (PreparedFlight) -> Boolean
    ): ImportItem {
        val bytes = try { readCapped(src.open()) } catch (e: Exception) {
            return ImportItem(src.name, ImportOutcome.UNREADABLE, reason = tr("Could not open the file."))
        } ?: return ImportItem(src.name, ImportOutcome.UNREADABLE, reason = tr("Too large for an IGC file."))
        val p = when (val r = prepare(src.name, bytes)) {
            is IgcPrepare.Bad -> return ImportItem(src.name, ImportOutcome.UNREADABLE, reason = r.reason)
            is IgcPrepare.Ok -> r.flight
        }
        val start = p.samples.first().t
        if (!accept(p)) return ImportItem(src.name, ImportOutcome.UNREADABLE, reason = STILL_WRITTEN, glider = p.header.glider, startMs = start)
        isDuplicate(p.key, known)?.let {
            return ImportItem(src.name, ImportOutcome.DUPLICATE, id = it.id, glider = p.header.glider, startMs = start)
        }
        val match = wingMatches(p.header.glider, wing)
        val id = try { write(root, tmpRoot, runCatching { enrich(p) }.getOrDefault(p), if (match) wing else null, app) } catch (e: Exception) {
            return ImportItem(src.name, ImportOutcome.UNREADABLE, reason = tr("Could not save it: phone storage full?"))
        } ?: return ImportItem(src.name, ImportOutcome.DUPLICATE, id = p.key.id, glider = p.header.glider, startMs = start)
        known += p.key
        return ImportItem(src.name, ImportOutcome.IMPORTED, id = id, wingMatched = match, glider = p.header.glider, startMs = start)
    }

    /** "Yes, count them": sets [wing] in the meta of each flight in [ids]. */
    fun countFor(root: File, ids: Collection<String>, wing: Wing) {
        for (id in ids) {
            val file = File(File(root, id), FlightFiles.META)
            val meta = try { FlightFiles.metaFrom(JSONObject(file.readText())) } catch (e: Exception) { continue }
            val tmp = File(file.parentFile, FlightFiles.META + ".tmp")
            tmp.writeText(FlightFiles.metaJson(meta.copy(wing = wing)).toString())
            if (!tmp.renameTo(file)) { file.writeText(tmp.readText()); tmp.delete() }
        }
    }

    /** Imported flights for the gear log of one wing: [counted] name it in their meta; [notCounted] are the rest. */
    data class GearImports(val counted: Set<String>, val notCounted: Set<String>)

    /** The wing an imported flight counts for, as make and model (the size left out), or null for none. */
    private fun wingKey(w: Wing?): String? =
        w?.takeIf { !it.generic }?.let { "${it.make} ${it.model}".lowercase(Locale.ROOT).filter { c -> c.isLetterOrDigit() } }?.ifEmpty { null }

    /**
     * Wave 5: the pilot's answer decides, not the date. An imported flight counts for [wing] (the wing in settings,
     * matched by make and model) only when its meta names that wing, whatever its date; every other
     * imported flight is left out. Reads each flight's meta.json: call off the main thread.
     */
    fun gearImports(root: File, wing: Wing): GearImports {
        val key = wingKey(wing)
        val counted = HashSet<String>()
        val not = HashSet<String>()
        for (dir in root.listFiles() ?: emptyArray()) {
            if (!dir.isDirectory) continue
            val f = File(dir, FlightFiles.META)
            if (!f.exists()) continue
            val m = try { FlightFiles.metaFrom(JSONObject(f.readText())) } catch (e: Exception) { continue }
            if (!m.imported) continue
            if (key != null && wingKey(m.wing) == key) counted += dir.name else not += dir.name
        }
        return GearImports(counted, not)
    }

    /** "No, just rename": imported flights counted for the wing named [oldName] ([Wing.name]) now count for [wing]. */
    fun relabel(root: File, oldName: String, wing: Wing) {
        if (oldName.isEmpty()) return
        val ids = (root.listFiles() ?: emptyArray()).filter { it.isDirectory }.mapNotNull { dir ->
            val m = try { FlightFiles.metaFrom(JSONObject(File(dir, FlightFiles.META).readText())) } catch (e: Exception) { return@mapNotNull null }
            dir.name.takeIf { m.imported && m.wing?.takeIf { w -> !w.generic }?.name == oldName }
        }
        if (ids.isNotEmpty()) countFor(root, ids, wing)
    }

    /**
     * Imported flights that do not count for any wing (the pilot said no, or the glider did not match): left out
     * of the gear log's hours. Reads each flight's meta.json: call off the main thread.
     */
    fun notCounted(root: File): Set<String> =
        (root.listFiles() ?: emptyArray()).filter { it.isDirectory }.mapNotNull { dir ->
            val f = File(dir, FlightFiles.META)
            if (!f.exists()) return@mapNotNull null
            val m = try { FlightFiles.metaFrom(JSONObject(f.readText())) } catch (e: Exception) { return@mapNotNull null }
            dir.name.takeIf { m.imported && m.wing == null }
        }.toSet()
}

/** Wave 5, R5: where imports and restores go on the phone. The temporary folder is on the same disk, for renames. */
object ImportStore {
    fun flights(context: android.content.Context) = File(context.filesDir, "flights").apply { mkdirs() }
    fun tmp(context: android.content.Context, what: String) = File(File(context.filesDir, "import-tmp"), what)

    /**
     * The logbook for the gear log of [wing]: imported flights that do not count for it left out, and the ids of
     * those that do (counted whatever their date). Reads files: off the main thread.
     */
    fun forGear(context: android.content.Context, flights: List<FlightSummary>, wing: Wing): Pair<List<FlightSummary>, Set<String>> {
        val g = FlightImport.gearImports(flights(context), wing)
        return (if (g.notCounted.isEmpty()) flights else flights.filter { it.id !in g.notCounted }) to g.counted
    }
}
