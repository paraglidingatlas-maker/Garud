package com.paraglidingatlas.garud.data

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Wave 5, R7: the logbook's list of flights, read from the flight folders. Reads files: call on IO, never in
 * composition. Each flight is read once and kept in memory until one of its files changes. A flight with no site
 * name gets one from the nearest Atlas take-off or saved place (see [Logbook.siteName]), written to its notes so
 * the lookup is done once.
 */
object LogbookIndex {
    private val cache = ConcurrentHashMap<String, Pair<Long, LogbookEntry>>()

    /** Every flight, newest first. */
    fun load(context: Context): List<LogbookEntry> =
        build(File(context.filesDir, "flights"), runCatching { SiteStore.load(context)?.sites }.getOrNull(), Places.all.value,
            terrain(context))

    /** G0, E4: saved terrain for the road test, or null when it cannot be read. */
    fun terrain(context: Context): TerrainSource? = runCatching { TerrainStore.init(context); TerrainStore }.getOrNull()

    /** G0, E4: bumped when the airtime rule changes, so cached entries are read again. */
    const val VERSION = 2

    /** The [n] newest flights (for the home screen). */
    fun latest(context: Context, n: Int): List<LogbookEntry> = load(context).take(n)

    /**
     * Reads every flight folder under [root]. [sites] null means the Atlas could not be read: missing site names
     * are then left for a later load rather than stored as "none near".
     */
    fun build(root: File, sites: List<Site>?, places: List<Place>, terrain: TerrainSource? = null): List<LogbookEntry> {
        val dirs = (root.listFiles() ?: emptyArray()).filter { it.isDirectory }
        val seen = HashSet<String>()
        val out = dirs.mapNotNull { dir ->
            seen += dir.name
            val stamp = stamp(dir)
            cache[dir.name]?.takeIf { it.first == stamp }?.second ?: entry(dir, sites, places, terrain)?.also {
                // Without the Atlas a missing site name is not looked up: read the flight again next time.
                if (sites != null) cache[dir.name] = stamp(dir) to it
            }
        }
        cache.keys.retainAll(seen)
        return out.sortedByDescending { it.startMs }
    }

    /** One flight, or null when its summary cannot be read. */
    fun entry(dir: File, sites: List<Site>?, places: List<Place>, terrain: TerrainSource? = null): LogbookEntry? {
        val s = FlightFiles.readSummary(dir) ?: return null
        var notes = FlightFiles.readNotes(dir)
        val metaJson = runCatching { JSONObject(File(dir, FlightFiles.META).readText()) }.getOrNull()
        val meta = metaJson?.let { runCatching { FlightFiles.metaFrom(it) }.getOrNull() }
        val imported = metaJson?.optString("source") == "import"
        val first = firstFix(dir)
        if (notes.site == null && first != null && sites != null) {
            val name = Logbook.siteName(first.lat, first.lon, sites, places)
            // A notes.json that does not read is never written over: the name is shown, not stored.
            notes = runCatching { FlightFiles.updateNotesIfReadable(dir) { if (it.site == null) it.copy(site = name) else it } }.getOrNull()
                ?: notes.copy(site = name)
        }
        // G0, E4: take-off to landing over the plausible segments only (a drive or a ride up after landing does not
        // count); a flight without take-off events keeps its whole recording, as before.
        val airtime = airtimeS(dir, s, terrain)
        return LogbookEntry(
            id = s.id, startMs = s.startMs, airtimeS = airtime, distanceKm = s.distanceKm, maxAltM = s.maxAltM, avgHr = s.avgHr,
            site = notes.site.orEmpty(), wing = wingName(notes, meta), text = notes.text,
            sample = DemoFlights.isDemo(s.id), imported = imported, lat = first?.lat, lon = first?.lon
        )
    }

    /** G0, E4: the logbook airtime of one flight folder: plausible segments, else the whole recording. */
    fun airtimeS(dir: File, s: FlightSummary, terrain: TerrainSource? = null): Long =
        runCatching { com.paraglidingatlas.garud.game.SegmentCache.load(dir, terrain) }.getOrNull()
            ?.takeIf { it.hasEvents }?.let { com.paraglidingatlas.garud.game.Plausible.airtimeS(it.segments) } ?: s.durationS

    /** The edited wing name, else the wing saved with the flight; blank for the generic wing. */
    fun wingName(notes: FlightNotes, meta: FlightMeta?): String =
        notes.wingName ?: meta?.wing?.takeIf { !it.generic }?.name.orEmpty()

    /** The first sample of the flight, reading only the start of samples.csv (or flight.igc when it has none). */
    fun firstFix(dir: File): Sample? = runCatching {
        val csv = File(dir, FlightFiles.SAMPLES)
        if (!csv.exists()) return@runCatching File(dir, FlightFiles.IGC).takeIf { it.exists() }?.let {
            IgcRead.samples(String(it.readBytes(), Charsets.ISO_8859_1)).firstOrNull()
        }
        csv.bufferedReader().use { r ->
            generateSequence { r.readLine() }.take(20).firstNotNullOfOrNull { FlightJournal.parse(it).firstOrNull() }
        }
    }.getOrNull()

    private fun stamp(dir: File): Long =
        listOf(FlightFiles.SUMMARY, FlightFiles.NOTES, FlightFiles.META, FlightFiles.EVENTS, FlightFiles.CUT, FlightFiles.SAMPLES)
            .sumOf { File(dir, it).let { f -> if (f.exists()) f.lastModified() * 31 + f.length() else 0L } } + VERSION

    /** The flights read so far, from memory only (for scrubbing reports; may be empty). */
    fun cached(): List<LogbookEntry> = cache.values.map { it.second }

    /** Forgets one flight, so the next [load] reads it again (after an edit). */
    fun forget(id: String) { cache.remove(id) }

    /** Forgets everything read, so the next [load] reads the folders again. */
    fun clear() = cache.clear()
}
