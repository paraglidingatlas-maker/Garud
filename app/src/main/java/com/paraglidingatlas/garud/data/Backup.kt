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
import com.paraglidingatlas.garud.l10n.tr

// Wave 5, R6: export every flight as one zip, restore from it, and keep live-service state out of Android backup.

/** What an export wrote. */
data class ExportResult(val flights: Int, val files: Int, val bytes: Long)

/** What a restore did. [error] is set when the zip was refused as a whole; nothing was added then. */
data class RestoreResult(
    val added: Int = 0, val alreadyHere: Int = 0, val skippedFiles: Int = 0, val damaged: Int = 0,
    val settings: JSONObject? = null, val error: String? = null,
    val addedIds: List<String> = emptyList(),
    /** Top-level extras found in the zip ([Backup.EXTRAS]: gear, places, readiness, tasks), by entry name. */
    val extras: Map<String, String> = emptyMap()
) {
    /** "Added 31 flights, 9 already here". */
    val text: String
        get() = error ?: buildString {
            append(if (added == 1) tr("Added 1 flight") else tr("Added {0} flights", added))
            if (alreadyHere > 0) append(tr(", {0} already here", alreadyHere))
            if (damaged > 0) append(", ${if (damaged == 1) tr("1 could not be read") else tr("{0} could not be read", damaged)}")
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
    const val GEAR = "gear.json"
    const val PLACES = "places.json"
    const val READINESS = "readiness.json"
    const val TASKS = "tasks.json"
    // G0: the game's own files, merged on restore (union, earliest dates kept). files/game/facts.json is a cache: never.
    const val GAME_STATE = "game/state.json"
    const val GAME_ACTIVITY = "game/activity.json"
    const val GAME_LIMITS = "game/limits-history.json"
    // G1: Good Calls and the ground log (builder D), discovery (builder B), the season (weeks, pause, goals; builder D).
    const val GAME_CALLS = "game/calls.json"
    const val GAME_GROUND = "game/ground.json"
    const val GAME_DISCOVERY = "game/discovery.json"
    const val GAME_SEASON = "game/season.json"
    /** Optional top-level entries, restored only with "Restore settings too" ([BackupExtras]). */
    val EXTRAS = setOf(GEAR, PLACES, READINESS, TASKS)
    /** G0: the game's files, carried like [EXTRAS] but merged whether or not settings are restored. */
    val GAME_EXTRAS = setOf(GAME_STATE, GAME_ACTIVITY, GAME_LIMITS, GAME_CALLS, GAME_GROUND, GAME_DISCOVERY, GAME_SEASON)
    /** Every top-level extra the zip may hold. */
    val ALL_EXTRAS = EXTRAS + GAME_EXTRAS
    private const val EXTRA_MAX = 4L * 1024 * 1024
    /** Prefix of the folder a restored flight is copied into, inside the flights root, before its rename. */
    const val STAGING = ".restore-"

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
        FlightFiles.EVENTS to 16 * MB, FlightFiles.ACCEL to 32 * MB, FlightFiles.WIND to 16 * MB,
        ManoeuvreStore.FILE to 1 * MB, // Wave 7, 7.5: the flight's manoeuvre tags
        // G0
        FlightFiles.JUDGEMENT to 1 * MB, FlightFiles.TOUR to 1 * MB, FlightFiles.CUT to 1 * MB, FlightFiles.SEGMENTS to 1 * MB,
        FlightFiles.CHOICE to 1 * MB // G1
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
        extras: Map<String, String> = emptyMap(),
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): ExportResult {
        val dirs = flightDirs(root, includeSamples)
        var files = 0
        var bytes = 0L
        ZipOutputStream(out.buffered(64 * 1024)).use { zip ->
            zip.putNextEntry(ZipEntry(README)); zip.write(readme.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            settings?.let { zip.putNextEntry(ZipEntry(SETTINGS)); zip.write(it.toString(2).toByteArray(Charsets.UTF_8)); zip.closeEntry() }
            for ((name, text) in extras) if (name in ALL_EXTRAS) {
                zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray(Charsets.UTF_8)); zip.closeEntry()
            }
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
        gear.json            the gear log: harness, reserve and their checks
        places.json          your saved places and the goal
        readiness.json       your readiness checks
        tasks.json           your saved tasks
        game/                what the trophy engine found, your ground habits and the history of your limits

        To restore: Garud, Settings, Your flights, Backup and export, Restore from a zip.
        Flights already on the phone are left as they are. Gear, places, readiness and
        tasks come back only with "Restore settings too", and never replace what is on the phone.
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
        name.isEmpty() || name.length > 240 -> tr("a name too long or empty")
        name.startsWith("/") || name.startsWith("\\") -> tr("an absolute path")
        name.contains('\\') || name.contains(':') || name.any { it.code < 32 } -> tr("a name with odd characters")
        name.split('/').any { it == ".." || it == "." } -> tr("a path that leaves its folder")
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
    fun restore(
        input: InputStream, root: File, tmpRoot: File, onProgress: (Int) -> Unit = {},
        /** Wave 8, 8.4: take only this flight from the zip (a cloud copy holds one); others are skipped. */
        onlyId: String? = null,
        /** Wave 8, 8.4: the most the zip may unpack to. */
        maxTotal: Long = MAX_TOTAL
    ): RestoreResult {
        tmpRoot.deleteRecursively()
        tmpRoot.mkdirs()
        root.mkdirs()
        var skipped = 0
        var total = 0L
        var entries = 0
        var settings: JSONObject? = null
        val extras = HashMap<String, String>()
        val present = HashSet<String>() // ids already in the logbook: their entries are not even unpacked
        val staged = LinkedHashSet<String>()
        try {
            ZipInputStream(input.buffered(64 * 1024)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (++entries > MAX_ENTRIES) return refuse(tmpRoot, tr("Too many files for a Garud export."))
                    val name = e.name
                    unsafe(name)?.let { return refuse(tmpRoot, tr("Not restored: the zip has {0} ({1}).", it, name)) }
                    if (e.isDirectory) continue
                    if (name == SETTINGS) {
                        val bytes = Limited(zip, SETTINGS_MAX).readBytes()
                        total += bytes.size
                        settings = try { JSONObject(String(bytes, Charsets.UTF_8)) } catch (x: Exception) { null }
                        continue
                    }
                    if (name in ALL_EXTRAS) {
                        val bytes = try { Limited(zip, EXTRA_MAX).readBytes() } catch (x: TooLarge) {
                            return refuse(tmpRoot, tr("Not restored: {0} is larger than Garud ever writes.", name))
                        }
                        total += bytes.size
                        extras[name] = String(bytes, Charsets.UTF_8)
                        continue
                    }
                    val parts = name.split('/')
                    if (parts.size != 3 || parts[0] != "flights") { skipped++; continue }
                    val id = parts[1]
                    val file = parts[2]
                    if (!validId(id)) return refuse(tmpRoot, tr("Not restored: a flight folder has an odd name ({0}).", id))
                    if (onlyId != null && id != onlyId) { skipped++; continue }
                    val cap = capFor(file)
                    if (cap == null) { skipped++; continue }
                    if (id in present || (id !in staged && File(root, id).exists())) { present += id; continue }
                    val dir = File(tmpRoot, id)
                    dir.mkdirs()
                    val target = File(dir, file)
                    // Belt and braces: the file must end up inside the temporary folder.
                    if (!target.canonicalPath.startsWith(tmpRoot.canonicalPath + File.separator))
                        return refuse(tmpRoot, tr("Not restored: the zip has a path that leaves its folder ({0}).", name))
                    val lim = Limited(zip, cap)
                    try {
                        target.outputStream().use { lim.copyTo(it, 64 * 1024) }
                    } catch (x: TooLarge) {
                        return refuse(tmpRoot, tr("Not restored: {0} is larger than Garud ever writes.", name))
                    }
                    total += lim.count
                    if (total > maxTotal) return refuse(tmpRoot, tr("Not restored: the zip unpacks to more than Garud can take."))
                    staged += id
                    if (staged.size % 10 == 0) onProgress(staged.size)
                }
            }
        } catch (x: Exception) {
            return refuse(tmpRoot, tr("Not restored: the file is not a zip Garud can read."))
        }
        // A staging folder left by a restore that was cut off: never a flight.
        (root.listFiles() ?: emptyArray()).filter { it.isDirectory && it.name.startsWith(STAGING) }.forEach { it.deleteRecursively() }
        val known = FlightImport.known(root)
        var added = 0
        var damaged = 0
        val addedIds = ArrayList<String>()
        for (id in staged) {
            val dir = File(tmpRoot, id)
            val summary = FlightFiles.readSummary(dir)
            val hasTrack = File(dir, FlightFiles.SAMPLES).isFile || File(dir, FlightFiles.IGC).isFile
            if (summary == null || summary.id != id || !hasTrack) { damaged++; continue }
            val key = FlightImport.keyOf(dir)
            if (File(root, id).exists() || (key != null && !DemoFlights.isDemo(id) && FlightImport.isDuplicate(key, known) != null)) {
                present += id; continue
            }
            if (!place(dir, root, id)) { damaged++; continue }
            key?.let { known += it }
            added++
            addedIds += id
        }
        tmpRoot.deleteRecursively()
        return RestoreResult(added, present.size, skipped, damaged, settings, addedIds = addedIds, extras = extras)
    }

    /**
     * Moves a complete flight folder [dir] to `root/id`. A rename when it can (same disk); otherwise a copy into a
     * staging folder inside [root] (never listed as a flight) and then one rename, so the logbook never sees half a
     * flight. On any failure the partial folder is deleted and false returned.
     */
    fun place(dir: File, root: File, id: String): Boolean {
        val target = File(root, id)
        if (target.exists()) return false
        if (dir.renameTo(target)) return true
        val staging = File(root, STAGING + id)
        return try {
            staging.deleteRecursively()
            if (!dir.copyRecursively(staging, overwrite = true)) error("copy")
            if (!staging.renameTo(target)) error("rename")
            true
        } catch (x: Exception) {
            staging.deleteRecursively()
            false
        }
    }

    private fun refuse(tmpRoot: File, why: String): RestoreResult {
        tmpRoot.deleteRecursively()
        return RestoreResult(error = why)
    }
}

/**
 * Wave 5, R6: the gear log, saved places and goal, readiness checks and saved tasks in the export zip, and how they
 * come back. They are restored only with "Restore settings too", and never replace what is on the phone: places and
 * tasks are added by name (one of the same name here stays), readiness checks by time, the goal only when none is
 * set, and the gear log only when this phone's is empty. Pure, for tests.
 */
object BackupExtras {
    /** What a restore of the extras changed, for the pilot. */
    data class Merged(
        val places: List<Place>, val goal: Place?, val placesAdded: Int,
        val tasks: List<FlightTask>, val tasksAdded: Int,
        val readiness: List<ReadinessCheck>, val checksAdded: Int,
        val gear: GearLog?, val gearKept: Boolean, val goalAdded: Boolean = false
    ) {
        /** "3 places, 1 task and 10 readiness checks added. Gear log on this phone kept." or "" when nothing changed. */
        val text: String
            get() {
                val parts = listOfNotNull(
                    count(placesAdded, "place", "places"), if (goalAdded) tr("the goal") else null, count(tasksAdded, "task", "tasks"),
                    count(checksAdded, tr("readiness check"), tr("readiness checks")), if (gear != null) tr("the gear log") else null
                )
                val added = when (parts.size) {
                    0 -> ""
                    1 -> parts[0] + " added."
                    else -> parts.dropLast(1).joinToString(", ") + " and " + parts.last() + " added."
                }
                return listOf(added, if (gearKept) tr("Gear log on this phone kept.") else "").filter { it.isNotEmpty() }.joinToString(" ")
            }

        private fun count(n: Int, one: String, many: String) = when (n) { 0 -> null; 1 -> "1 $one"; else -> "$n $many" }
    }

    fun placesJson(places: List<Place>, goal: Place?): String = JSONObject().apply {
        put("places", org.json.JSONArray(Places.encodeList(places)))
        goal?.let { put("goal", org.json.JSONArray(Places.encodeList(listOf(it))).getJSONObject(0)) }
    }.toString()

    /** The extras for [Backup.export]. */
    fun export(gear: GearLog?, places: List<Place>, goal: Place?, readiness: List<ReadinessCheck>, tasks: List<FlightTask>): Map<String, String> =
        buildMap {
            if (gear != null && !isEmpty(gear)) put(Backup.GEAR, Gear.toJson(gear).toString())
            if (places.isNotEmpty() || goal != null) put(Backup.PLACES, placesJson(places, goal))
            if (readiness.isNotEmpty()) put(Backup.READINESS, Readiness.toJson(readiness))
            if (tasks.isNotEmpty()) put(Backup.TASKS, TaskJson.encodeList(tasks))
        }

    /** A gear log with nothing the pilot entered (the wing name alone is taken from settings). */
    fun isEmpty(g: GearLog) = g.copy(wingName = "") == GearLog()

    private fun key(name: String) = name.trim().lowercase(java.util.Locale.ROOT)

    /** Merges the zip's [extras] into what is on the phone. Entries that do not read are left out. */
    fun merge(
        extras: Map<String, String>, places: List<Place>, goal: Place?, readiness: List<ReadinessCheck>,
        tasks: List<FlightTask>, gear: GearLog?, keepReadiness: Int = 365
    ): Merged {
        // Places: by name, the phone's own wins.
        var newPlaces = places
        var newGoal = goal
        extras[Backup.PLACES]?.let { text ->
            runCatching {
                val o = JSONObject(text)
                val have = places.map { key(it.name) }.toHashSet()
                val add = Places.decodeList(o.optJSONArray("places")?.toString()).filter { have.add(key(it.name)) }
                newPlaces = places + add
                if (goal == null) o.optJSONObject("goal")?.let { g ->
                    newGoal = Places.decodeList(org.json.JSONArray().put(g).toString()).firstOrNull()
                }
            }
        }
        // Tasks: by name, the phone's own wins.
        val haveTasks = tasks.map { key(it.name) }.toHashSet()
        val addTasks = extras[Backup.TASKS]?.let { TaskJson.decodeList(it) }.orEmpty().filter { haveTasks.add(key(it.name)) }
        // Readiness: by time of the check, the phone's own wins; oldest first, the newest [keepReadiness] kept.
        val haveTimes = readiness.map { it.timeMs }.toHashSet()
        val addChecks = extras[Backup.READINESS]?.let { Readiness.fromJson(it) }.orEmpty().filter { haveTimes.add(it.timeMs) }
        val allChecks = (readiness + addChecks).sortedBy { it.timeMs }.takeLast(keepReadiness)
        // Gear: only into an empty log.
        val zipGear = extras[Backup.GEAR]?.let { runCatching { Gear.fromJson(JSONObject(it)) }.getOrNull() }?.takeIf { !isEmpty(it) }
        val localEmpty = gear == null || isEmpty(gear)
        val newGear = if (localEmpty) zipGear else null
        val localTimes = readiness.map { it.timeMs }.toHashSet()
        return Merged(
            newPlaces, newGoal, newPlaces.size - places.size,
            tasks + addTasks, addTasks.size,
            allChecks, allChecks.count { it.timeMs !in localTimes },
            newGear, gearKept = zipGear != null && !localEmpty, goalAdded = goal == null && newGoal != null
        )
    }
}

/**
 * Wave 5, R6: state that belongs to this phone only: the live service's group membership and open alerts (tour
 * session with its guide token, alert ids) and the alarm volume saved while the siren sounds. They used to be in the
 * "garud" preferences, which Android now backs up; a restored copy on another phone would act for this one. They live
 * in "garud.livestate", left out of backup, and are moved there at the first start ([of] is called in
 * MainActivity.onCreate and RecordingService.onCreate, before anything reads them).
 *
 * On a restored install (the not-backed-up "garud.live" holds no identity, yet "garud" still has these keys) they
 * came from another phone: they are deleted, not moved. The move is crash-safe: the new file is written with commit()
 * first, then the keys are removed from the old one; a key found in both files keeps the new file's value.
 */
object LiveStatePrefs {
    const val FILE = "garud.livestate"
    val PREFIXES = listOf("tour.", "alerts.open.")
    val KEYS = setOf("alarm.savedVolume")
    @Volatile private var moved = false

    fun isLocal(key: String) = key in KEYS || PREFIXES.any { key.startsWith(it) }

    /** What to do with the old file's keys: [copy] goes to the new file, every key in [remove] leaves the old one. */
    data class Plan(val copy: Map<String, Any?>, val remove: Set<String>)

    /**
     * Pure: given the old ("garud") and new ("garud.livestate") contents and whether this install was restored from
     * another phone, which keys to copy and which to remove. The new file always wins; nothing is copied when restored.
     */
    fun plan(old: Map<String, *>, new: Map<String, *>, restored: Boolean): Plan {
        val local = old.filterKeys { isLocal(it) }
        val copy = if (restored) emptyMap() else local.filterKeys { it !in new }
        return Plan(copy, local.keys)
    }

    fun of(context: Context): SharedPreferences {
        val app = context.applicationContext
        val target = app.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        if (!moved) synchronized(this) {
            if (!moved) {
                try {
                    move(app.getSharedPreferences("garud", Context.MODE_PRIVATE), target, restored = !LiveIdentity.has(app))
                } catch (_: Exception) {}
                moved = true
            }
        }
        return target
    }

    @android.annotation.SuppressLint("ApplySharedPref") // both files must agree before either is read
    private fun move(from: SharedPreferences, to: SharedPreferences, restored: Boolean) {
        val plan = plan(from.all, to.all, restored)
        if (plan.remove.isEmpty()) return
        if (plan.copy.isNotEmpty()) {
            val e = to.edit()
            for ((k, v) in plan.copy) when (v) {
                is String -> e.putString(k, v)
                is Boolean -> e.putBoolean(k, v)
                is Long -> e.putLong(k, v)
                is Int -> e.putInt(k, v)
                is Float -> e.putFloat(k, v)
                is Set<*> -> e.putStringSet(k, v.filterIsInstance<String>().toSet())
            }
            if (!e.commit()) return // not on disk: keep the old copy for the next start
        }
        from.edit().apply { plan.remove.forEach { remove(it) } }.commit()
    }
}
