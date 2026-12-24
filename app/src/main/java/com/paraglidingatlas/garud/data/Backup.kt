package com.paraglidingatlas.garud.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// Wave 5, R6: export every flight as one zip, restore from it, and keep live-service state out of Android backup.

/** What an export wrote. */
data class ExportResult(val flights: Int, val files: Int, val bytes: Long)

/** What a restore did. [error] is set when the zip was refused as a whole; nothing was added then. */
data class RestoreResult(
    val added: Int = 0, val alreadyHere: Int = 0, val skippedFiles: Int = 0, val damaged: Int = 0,
    val settings: JSONObject? = null, val error: String? = null,
    val addedIds: List<String> = emptyList()
) {
    /** "Added 31 flights, 9 already here". */
    val text: String
        get() = error ?: buildString {
            append(if (added == 1) "Added 1 flight" else "Added $added flights")
            if (alreadyHere > 0) append(", $alreadyHere already here")
            if (damaged > 0) append(", ${if (damaged == 1) "1 could not be read" else "$damaged could not be read"}")
        }
}

/**
 * The export zip: `flights/<id>/<file>` for each flight folder as it is, `settings.json` (the settings without
 * keys or tokens) and `README.txt`. Restore checks every entry before it writes anything outside a temporary
 * folder: no `..`, no absolute paths, only known flight file names, sizes capped; it never overwrites a flight.
 * Pure Kotlin on streams and files, so it runs in tests.
 */
object Backup {
    const val SETTINGS = "settings.json"
    const val README = "README.txt"
    const val FLIGHTS = "flights/"
    const val FORMAT = 1

    /** Most entries a Garud zip can have; more is not a Garud export. */
    const val MAX_ENTRIES = 200_000
    /** All files of one restore together, uncompressed. */
    const val MAX_TOTAL = 8L * 1024 * 1024 * 1024

    private val ID = Regex("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$")
    private val VOICE = Regex("^voice-\\d{1,16}(-\\d{1,4})?\\.m4a$")

    /** Every file name a flight folder can hold, with the largest size accepted on restore. */
    private val KNOWN: Map<String, Long> = mapOf(
        FlightFiles.SUMMARY to 1 * MB, FlightFiles.META to 1 * MB, FlightFiles.NOTES to 4 * MB,
        FlightFiles.TASK to 4 * MB, FlightFiles.XC to 4 * MB, TimeSplit.FILE to 4 * MB, LiveSession.FILE to 1 * MB,
        "rating-skipped" to 1024L,
        FlightFiles.IGC to 64 * MB, FlightFiles.SAMPLES to 128 * MB, FlightFiles.RR to 64 * MB,
        FlightFiles.EVENTS to 16 * MB, FlightFiles.ACCEL to 32 * MB, FlightFiles.WIND to 16 * MB
    )
    private const val MB = 1024L * 1024
    private const val VOICE_MAX = 8 * MB
    private const val SETTINGS_MAX = 1 * MB

    /** The largest size accepted for [name] in a flight folder, or null for a name Garud does not write. */
    fun capFor(name: String): Long? = KNOWN[name] ?: if (VOICE.matches(name)) VOICE_MAX else null

    fun validId(id: String) = ID.matches(id)

    // ---------- export ----------

    /** Flight folders to export, oldest first; sample flights only when [includeSamples]. */
    fun flightDirs(root: File, includeSamples: Boolean): List<File> =
        (root.listFiles() ?: emptyArray())
            .filter { it.isDirectory && validId(it.name) && File(it, FlightFiles.SUMMARY).isFile }
            .filter { includeSamples || !DemoFlights.isDemo(it.name) }
            .sortedBy { it.name }

    /**
     * Writes the zip to [out], one file at a time (nothing held whole in memory). Only files Garud knows are
     * written, so the zip restores as it was. [onProgress] gets (flights done, flights in all).
     */
    fun export(
        root: File, out: OutputStream, settings: JSONObject?, includeSamples: Boolean, readme: String = readme(),
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): ExportResult {
        val dirs = flightDirs(root, includeSamples)
        var files = 0
        var bytes = 0L
        ZipOutputStream(out.buffered(64 * 1024)).use { zip ->
            zip.putNextEntry(ZipEntry(README)); zip.write(readme.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            settings?.let { zip.putNextEntry(ZipEntry(SETTINGS)); zip.write(it.toString(2).toByteArray(Charsets.UTF_8)); zip.closeEntry() }
            dirs.forEachIndexed { i, dir ->
                onProgress(i, dirs.size)
                val inside = (dir.listFiles() ?: emptyArray()).filter { it.isFile && capFor(it.name) != null }.sortedBy { it.name }
                for (f in inside) {
                    val e = ZipEntry(FLIGHTS + dir.name + "/" + f.name)
                    e.time = f.lastModified()
                    zip.putNextEntry(e)
                    bytes += f.inputStream().use { it.copyTo(zip, 64 * 1024) }
                    zip.closeEntry()
                    files++
                }
            }
            onProgress(dirs.size, dirs.size)
        }
        return ExportResult(dirs.size, files, bytes)
    }

    fun readme(): String = """
        Garud flights export

        flights/<id>/        one folder per flight, as Garud keeps it on the phone:
          flight.igc         the track (an imported flight keeps its original file)
          samples.csv        every point: time, position, heights, speed, climb, pulse
          summary.json       airtime, distance and heights
          events.csv         take-off, thermals, glides and landing
          rr.csv             beat-to-beat intervals from a chest strap
          meta.json          app version, wing and where the flight came from
          notes.json         your rating and notes; voice-*.m4a are voice notes
        settings.json        your settings, without keys or live-tracking tokens

        To restore: Garud, Settings, Your flights, Backup and export, Restore from a zip.
        Flights already on the phone are left as they are.
    """.trimIndent() + "\n"

    // ---------- settings ----------

    /** Settings keys never exported: keys and anything secret. Live identity is in its own preferences file. */
    private val SECRET_KEYS = setOf("set.oaipKey")

    /** The settings as JSON, without the OpenAIP key; with the SOS contact when there is one. */
    fun settingsJson(p: Prefs, sos: Sos.Contact? = null): JSONObject = JSONObject().apply {
        put("format", FORMAT)
        put("app", "garud")
        put("prefs", JSONObject().apply { p.toMap().forEach { (k, v) -> if (v != null && k !in SECRET_KEYS) put(k, v) } })
        sos?.let { put("sos", JSONObject().put("name", it.name).put("number", it.number)) }
    }

    /**
     * The settings from an export, on top of [current]: what this phone keeps for itself (the OpenAIP key, the
     * welcome cards seen) stays as it is. Null when the JSON is not Garud settings.
     */
    fun prefsFrom(o: JSONObject, current: Prefs): Prefs? {
        if (o.optString("app") != "garud") return null
        val p = o.optJSONObject("prefs") ?: return null
        val map = HashMap<String, Any?>()
        for (k in p.keys()) {
            if (k in SECRET_KEYS) continue
            when (val v = p.get(k)) {
                is Boolean, is String -> map[k] = v
                is Number -> map[k] = if (v.toDouble() == v.toInt().toDouble()) v.toInt() else v.toDouble()
            }
        }
        map[Prefs.KEY_SAMPLES_OFFERED] = true // not a first run: demo stays as written in the file
        return Prefs.fromMap(map).copy(openAipKey = current.openAipKey, welcomeDone = true)
    }

    fun sosFrom(o: JSONObject): Sos.Contact? = o.optJSONObject("sos")?.let { s ->
        Sos.cleanNumber(s.optString("number"))?.let { Sos.Contact(s.optString("name").take(60), it) }
    }

    // ---------- restore ----------

    /** Why an entry name is refused, or null when it is safe. */
    fun unsafe(name: String): String? = when {
        name.isEmpty() || name.length > 240 -> "a name too long or empty"
        name.startsWith("/") || name.startsWith("\\") -> "an absolute path"
        name.contains('\\') || name.contains(':') || name.any { it.code < 32 } -> "a name with odd characters"
        name.split('/').any { it == ".." || it == "." } -> "a path that leaves its folder"
        else -> null
    }

    private class Limited(private val inner: InputStream, private val cap: Long) : InputStream() {
        var count = 0L
        override fun read(): Int = inner.read().also { if (it >= 0 && ++count > cap) throw TooLarge() }
        override fun read(b: ByteArray, off: Int, len: Int): Int =
            inner.read(b, off, len).also { if (it > 0) { count += it; if (count > cap) throw TooLarge() } }
    }

    private class TooLarge : Exception()

    /**
     * Restores the flights in the zip read from [input] into [root]. Files go to [tmpRoot] (on the same disk)
     * first; a flight is moved into the logbook only when its folder is complete and reads, its id is free and it
     * is not the same flight as one already there (take-off within 30 s and 1 km). An unsafe entry refuses the whole
     * zip. Entries Garud does not know are skipped. The settings, when in the zip, come back in [RestoreResult.settings].
     */
    fun restore(input: InputStream, root: File, tmpRoot: File, onProgress: (Int) -> Unit = {}): RestoreResult {
        tmpRoot.deleteRecursively()
        tmpRoot.mkdirs()
        root.mkdirs()
        var skipped = 0
        var total = 0L
        var entries = 0
        var settings: JSONObject? = null
        val present = HashSet<String>() // ids already in the logbook: their entries are not even unpacked
        val staged = LinkedHashSet<String>()
        try {
            ZipInputStream(input.buffered(64 * 1024)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (++entries > MAX_ENTRIES) return refuse(tmpRoot, "Too many files for a Garud export.")
                    val name = e.name
                    unsafe(name)?.let { return refuse(tmpRoot, "Not restored: the zip has $it ($name).") }
                    if (e.isDirectory) continue
                    if (name == SETTINGS) {
                        val bytes = Limited(zip, SETTINGS_MAX).readBytes()
                        total += bytes.size
                        settings = try { JSONObject(String(bytes, Charsets.UTF_8)) } catch (x: Exception) { null }
                        continue
                    }
                    val parts = name.split('/')
                    if (parts.size != 3 || parts[0] != "flights") { skipped++; continue }
                    val id = parts[1]
                    val file = parts[2]
                    if (!validId(id)) return refuse(tmpRoot, "Not restored: a flight folder has an odd name ($id).")
                    val cap = capFor(file)
                    if (cap == null) { skipped++; continue }
                    if (id in present || (id !in staged && File(root, id).exists())) { present += id; continue }
                    val dir = File(tmpRoot, id)
                    dir.mkdirs()
                    val target = File(dir, file)
                    // Belt and braces: the file must end up inside the temporary folder.
                    if (!target.canonicalPath.startsWith(tmpRoot.canonicalPath + File.separator))
                        return refuse(tmpRoot, "Not restored: the zip has a path that leaves its folder ($name).")
                    val lim = Limited(zip, cap)
                    try {
                        target.outputStream().use { lim.copyTo(it, 64 * 1024) }
                    } catch (x: TooLarge) {
                        return refuse(tmpRoot, "Not restored: $name is larger than Garud ever writes.")
                    }
                    total += lim.count
                    if (total > MAX_TOTAL) return refuse(tmpRoot, "Not restored: the zip unpacks to more than Garud can take.")
                    staged += id
                    if (staged.size % 10 == 0) onProgress(staged.size)
                }
            }
        } catch (x: Exception) {
            return refuse(tmpRoot, "Not restored: the file is not a zip Garud can read.")
        }
        val known = FlightImport.known(root)
        var added = 0
        var damaged = 0
        val addedIds = ArrayList<String>()
        for (id in staged) {
            val dir = File(tmpRoot, id)
            val summary = FlightFiles.readSummary(dir)
            if (summary == null || summary.id != id || !File(dir, FlightFiles.SAMPLES).isFile) { damaged++; continue }
            val key = FlightImport.keyOf(dir)
            if (File(root, id).exists() || (key != null && !DemoFlights.isDemo(id) && FlightImport.isDuplicate(key, known) != null)) {
                present += id; continue
            }
            if (!dir.renameTo(File(root, id))) {
                dir.copyRecursively(File(root, id), overwrite = false)
            }
            key?.let { known += it }
            added++
            addedIds += id
        }
        tmpRoot.deleteRecursively()
        return RestoreResult(added, present.size, skipped, damaged, settings, addedIds = addedIds)
    }

    private fun refuse(tmpRoot: File, why: String): RestoreResult {
        tmpRoot.deleteRecursively()
        return RestoreResult(error = why)
    }
}

/**
 * Wave 5, R6: the live service's group membership and open alerts (tour session with its guide token, alert ids).
 * They used to be in the "garud" preferences, which Android now backs up; a restored copy on another phone would
 * act for this one. They live in "garud.livestate", left out of backup, and are moved there once.
 */
object LiveStatePrefs {
    const val FILE = "garud.livestate"
    val PREFIXES = listOf("tour.", "alerts.open.")
    @Volatile private var moved = false

    fun of(context: Context): SharedPreferences {
        val app = context.applicationContext
        val target = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (!moved) synchronized(this) {
            if (!moved) {
                move(app.getSharedPreferences("garud", Context.MODE_PRIVATE), target)
                moved = true
            }
        }
        return target
    }

    @android.annotation.SuppressLint("ApplySharedPref") // both files must agree before either is read
    private fun move(from: SharedPreferences, to: SharedPreferences) {
        val keys = from.all.filterKeys { k -> PREFIXES.any { k.startsWith(it) } }
        if (keys.isEmpty()) return
        val e = to.edit()
        for ((k, v) in keys) when (v) {
            is String -> e.putString(k, v)
            is Boolean -> e.putBoolean(k, v)
            is Long -> e.putLong(k, v)
            is Int -> e.putInt(k, v)
            is Float -> e.putFloat(k, v)
        }
        e.commit()
        from.edit().apply { keys.keys.forEach { remove(it) } }.commit()
    }
}
