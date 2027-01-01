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
            terrain(context), geoid(context))

    /** G0, E4: saved terrain for the road test, or null when it cannot be read. */
    fun terrain(context: Context): TerrainSource? = runCatching { TerrainStore.init(context); TerrainStore }.getOrNull()

    /**
     * Review fix: the geoid for the road test (samples keep GPS's ellipsoid height, the terrain is above sea level), or
     * null on phones without Android's geoid model (then the terrain test is not made).
     */
    fun geoid(context: Context): com.paraglidingatlas.garud.game.GeoidSource? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        com.paraglidingatlas.garud.record.AltimeterFeed.install(context)
        return com.paraglidingatlas.garud.game.GeoidSource { lat, lon -> com.paraglidingatlas.garud.record.AltimeterFeed.geoidNow(lat, lon) }
    }

    /** G0, E4: bumped when the airtime rule changes, so cached entries are read again. Review fix: 3, road only. */
    const val VERSION = 3

    /** The [n] newest flights (for the home screen). */
    fun latest(context: Context, n: Int): List<LogbookEntry> = load(context).take(n)

    /**
     * Reads every flight folder under [root]. [sites] null means the Atlas could not be read: missing site names
     * are then left for a later load rather than stored as "none near".
     */
    fun build(root: File, sites: List<Site>?, places: List<Place>, terrain: TerrainSource? = null,
              geoid: com.paraglidingatlas.garud.game.GeoidSource? = null): List<LogbookEntry> {
        val dirs = (root.listFiles() ?: emptyArray()).filter { it.isDirectory }
        val seen = HashSet<String>()
        val out = dirs.mapNotNull { dir ->
            seen += dir.name
            val hit = cache[dir.name]
            val stamp = stamp(dir, terrainAt(hit?.second, terrain, geoid))
            hit?.takeIf { it.first == stamp }?.second ?: entry(dir, sites, places, terrain, geoid)?.also {
                // Without the Atlas a missing site name is not looked up: read the flight again next time.
                if (sites != null) cache[dir.name] = stamp(dir, terrainAt(it, terrain, geoid)) to it
            }
        }
        cache.keys.retainAll(seen)
        return out.sortedByDescending { it.startMs }
    }

    /** One flight, or null when its summary cannot be read. */
    fun entry(dir: File, sites: List<Site>?, places: List<Place>, terrain: TerrainSource? = null,
              geoid: com.paraglidingatlas.garud.game.GeoidSource? = null): LogbookEntry? {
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
        val airtime = airtimeS(dir, s, terrain, geoid)
        return LogbookEntry(
            id = s.id, startMs = s.startMs, airtimeS = airtime, distanceKm = s.distanceKm, maxAltM = s.maxAltM, avgHr = s.avgHr,
            site = notes.site.orEmpty(), wing = wingName(notes, meta), text = notes.text,
            sample = DemoFlights.isDemo(s.id), imported = imported, lat = first?.lat, lon = first?.lon, tandem = notes.tandem
        )
    }

    /**
     * G0, E4: the logbook airtime of one flight folder: every segment but a road drive (review fix: a ride up or a
     * short hop still counts here; only the game leaves them out), else the whole recording.
     */
    fun airtimeS(dir: File, s: FlightSummary, terrain: TerrainSource? = null, geoid: com.paraglidingatlas.garud.game.GeoidSource? = null): Long =
        runCatching { com.paraglidingatlas.garud.game.SegmentCache.load(dir, terrain, geoid) }.getOrNull()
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

    /**
     * Review fix: the stamp also holds segments.json (the game may work the segments out again) and whether the terrain
     * test can be made at the flight's take-off now ([terrainNow]), so the airtime is read again once terrain is saved.
     */
    private fun stamp(dir: File, terrainNow: Boolean): Long =
        listOf(FlightFiles.SUMMARY, FlightFiles.NOTES, FlightFiles.META, FlightFiles.EVENTS, FlightFiles.CUT, FlightFiles.SAMPLES,
            FlightFiles.SEGMENTS)
            .sumOf { File(dir, it).let { f -> if (f.exists()) f.lastModified() * 31 + f.length() else 0L } } + VERSION +
            (if (terrainNow) 1_000_003L else 0L)

    /** Whether the terrain test can be made at [e]'s take-off: terrain saved there and the geoid known. */
    private fun terrainAt(e: LogbookEntry?, terrain: TerrainSource?, geoid: com.paraglidingatlas.garud.game.GeoidSource?): Boolean {
        val lat = e?.lat ?: return false
        val lon = e.lon ?: return false
        if (terrain == null || geoid == null) return false
        val has = if (terrain === TerrainStore) TerrainStore.hasTileAt(lat, lon) else runCatching { terrain.heightAt(lat, lon) }.getOrNull() != null
        return has && runCatching { geoid.at(lat, lon) }.getOrNull() != null
    }

    /** The flights read so far, from memory only (for scrubbing reports; may be empty). */
    fun cached(): List<LogbookEntry> = cache.values.map { it.second }

    /** Forgets one flight, so the next [load] reads it again (after an edit). */
    fun forget(id: String) { cache.remove(id) }

    /** Forgets everything read, so the next [load] reads the folders again. */
    fun clear() = cache.clear()
}
