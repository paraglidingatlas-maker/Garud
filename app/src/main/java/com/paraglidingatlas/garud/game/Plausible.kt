package com.paraglidingatlas.garud.game

import com.paraglidingatlas.garud.data.Armed
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.TerrainSource
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// G0, E4: take-off to landing segments and whether each one was flown (05, section 1.7). Pure, apart from the cache.

/** Why a segment counts or not. [text] is what the game check shows. */
enum class SegmentCheck(val text: String) {
    FLOWN("Flown"),
    SHORT("Under 3 minutes, or under 50 m of height and 1 km of track"),
    RIDE("A ride up: ended 100 m or more above take-off without a dip"),
    ROAD_SPEED("More than a minute above 110 km/h"),
    ROAD_TERRAIN("Within 30 m of the ground for most of it")
}

/** One take-off to landing stretch of a recording, [fromMs] to [toMs] (sample times). */
data class FlightSegment(val fromMs: Long, val toMs: Long, val check: SegmentCheck) {
    val plausible: Boolean get() = check == SegmentCheck.FLOWN
    val durationS: Long get() = ((toMs - fromMs).coerceAtLeast(0)) / 1000
}

object Plausible {
    /** Ground speed over this, km/h, for more than [ROAD_MAX_S] in all: a car, not a glider. */
    const val ROAD_KMH = 110.0
    const val ROAD_MAX_S = 60.0
    /** Under this height above the terrain for [LOW_SHARE] of the segment: on the ground (a road). */
    const val LOW_AGL_M = 30.0
    const val LOW_SHARE = 0.9
    /** The terrain test needs heights under at least half of the points looked at, and at least this many. */
    const val TERRAIN_MIN_POINTS = 10
    /** Every this many fixes is looked up in the terrain (the test is about most of the segment, not one point). */
    const val TERRAIN_STEP = 5
    /** A gap between two fixes counts at most this long towards the time above road speed. */
    const val MAX_GAP_MS = 5_000L

    /**
     * Take-off to landing pairs from the events, as [com.paraglidingatlas.garud.data.Gear.airtimeS] pairs them: a
     * second take-off before a landing is ignored, a take-off with no landing runs to [endMs].
     */
    fun pairs(events: List<FlightEvent>, endMs: Long): List<Pair<Long, Long>> {
        val out = ArrayList<Pair<Long, Long>>()
        var from: Long? = null
        for (e in events.sortedBy { it.t }) when (e) {
            is FlightEvent.TakeOff -> if (from == null) from = e.t
            is FlightEvent.Landing -> from?.let { out += it to maxOf(it, e.t); from = null }
            else -> {}
        }
        from?.let { out += it to maxOf(it, endMs) }
        return out
    }

    /** True when the events hold at least one take-off. */
    fun hasTakeOff(events: List<FlightEvent>) = events.any { it is FlightEvent.TakeOff }

    /**
     * The segments of a recording. With take-off events, one per take-off to landing pair; without (an early
     * recording), the whole recording as one segment. [terrain]: heights when saved for the area, else null.
     */
    fun segments(samples: List<Sample>, events: List<FlightEvent>, terrain: TerrainSource? = null): List<FlightSegment> {
        if (samples.isEmpty()) return emptyList()
        val end = samples.last().t
        val spans = if (hasTakeOff(events)) pairs(events, end) else listOf(samples.first().t to end)
        val thermals = events.filterIsInstance<FlightEvent.ThermalEntered>().map { it.t }
        return spans.map { (from, to) ->
            val inside = samples.filter { it.t in from..to }
            FlightSegment(from, to, check(inside, from, to, thermals.any { it in from..to }, terrain))
        }
    }

    /** Seconds in the plausible segments. */
    fun airtimeS(segments: List<FlightSegment>): Long = segments.filter { it.plausible }.sumOf { it.durationS }

    /** The plausibility of one segment's fixes [s] (in time order), from [fromMs] to [toMs]. */
    fun check(s: List<Sample>, fromMs: Long, toMs: Long, thermalInside: Boolean, terrain: TerrainSource?): SegmentCheck {
        val t = track(s)
        if (t == null) return if (toMs - fromMs < Armed.MIN_FLIGHT_MS) SegmentCheck.SHORT else SegmentCheck.FLOWN
        val duration = toMs - fromMs
        if (!Armed.isFlight(duration, t.maxAwayM, t.pathM, t.riseM, t.maxDipM)) {
            val short = duration < Armed.MIN_FLIGHT_MS || (t.maxAwayM < Armed.MIN_HEIGHT_M && t.pathM < Armed.MIN_PATH_M)
            return if (short) SegmentCheck.SHORT else SegmentCheck.RIDE
        }
        if (fastSeconds(s) > ROAD_MAX_S) return SegmentCheck.ROAD_SPEED
        // A car never circles in lift: a segment with a thermal is flown, whatever the terrain heights say.
        if (!thermalInside && terrain != null && lowShare(s, terrain)?.let { it >= LOW_SHARE } == true) return SegmentCheck.ROAD_TERRAIN
        return SegmentCheck.FLOWN
    }

    /** Seconds spent above [ROAD_KMH], each gap counted at most [MAX_GAP_MS]. */
    fun fastSeconds(s: List<Sample>): Double {
        var ms = 0L
        for (i in 1 until s.size) {
            val dt = (s[i].t - s[i - 1].t).coerceIn(0, MAX_GAP_MS)
            if (s[i].speed * 3.6 > ROAD_KMH) ms += dt
        }
        return ms / 1000.0
    }

    /**
     * The share of looked-up points under [LOW_AGL_M] above the terrain (GPS height minus terrain height), or null when
     * the terrain is not saved under enough of the segment.
     */
    fun lowShare(s: List<Sample>, terrain: TerrainSource): Double? {
        val looked = s.filterIndexed { i, _ -> i % TERRAIN_STEP == 0 }
        if (looked.isEmpty()) return null
        val agl = looked.mapNotNull { x -> runCatching { terrain.heightAt(x.lat, x.lon) }.getOrNull()?.let { x.gpsAlt - it } }
        if (agl.size < TERRAIN_MIN_POINTS || agl.size * 2 < looked.size) return null
        return agl.count { it < LOW_AGL_M }.toDouble() / agl.size
    }

    /** What [Armed.isFlight] needs, measured as the armed recorder measures it (barometer when the first fix has one). */
    class Track(val pathM: Double, val maxAwayM: Double, val riseM: Double, val maxDipM: Double)

    fun track(s: List<Sample>): Track? {
        if (s.isEmpty()) return null
        val baro = s.first().baroAlt != null
        val start = s.first().baroAlt ?: s.first().gpsAlt
        var high = start
        var path = 0.0
        var away = 0.0
        var dip = 0.0
        var rise = 0.0
        for (i in s.indices) {
            if (i > 0) path += Stats.haversine(s[i - 1].lat, s[i - 1].lon, s[i].lat, s[i].lon)
            val alt = if (baro) s[i].baroAlt ?: continue else s[i].gpsAlt
            away = maxOf(away, kotlin.math.abs(alt - start))
            high = maxOf(high, alt)
            dip = maxOf(dip, high - alt)
            rise = alt - start
        }
        return Track(path, away, rise, dip)
    }
}

/**
 * The segments of a flight folder, kept in its segments.json with the stamp of the files they come from, so the
 * logbook reads the samples once. Worked out again when the samples, events or cut change, or when terrain is now
 * saved for a flight that had none. Reads files: never on the main thread.
 */
object SegmentCache {
    const val VERSION = 1

    /** [hasEvents]: the flight has take-off events (else the logbook keeps the whole recording as before). */
    data class Result(val segments: List<FlightSegment>, val hasEvents: Boolean, val terrainUsed: Boolean)

    fun stamp(dir: File): Long = listOf(FlightFiles.SAMPLES, FlightFiles.IGC, FlightFiles.EVENTS, FlightFiles.CUT)
        .sumOf { File(dir, it).let { f -> if (f.exists()) f.lastModified() * 31 + f.length() else 7L } } + VERSION

    fun load(dir: File, terrain: TerrainSource?): Result? {
        val stamp = stamp(dir)
        read(File(dir, FlightFiles.SEGMENTS))?.let { (st, r) ->
            if (st == stamp && (r.terrainUsed || terrain == null || !terrainNow(dir, terrain))) return r
        }
        val r = compute(dir, terrain) ?: return null
        runCatching { FlightFiles.atomic(File(dir, FlightFiles.SEGMENTS), encode(stamp, r)) }
        return r
    }

    private fun terrainNow(dir: File, terrain: TerrainSource): Boolean =
        LogbookIndex.firstFix(dir)?.let { runCatching { terrain.heightAt(it.lat, it.lon) }.getOrNull() } != null

    fun compute(dir: File, terrain: TerrainSource?): Result? {
        val samples = runCatching { FlightFiles.samplesOf(dir) }.getOrNull() ?: return null
        val events = FlightFiles.readEvents(dir)
        val used = terrain != null && samples.isNotEmpty() && runCatching { terrain.heightAt(samples[0].lat, samples[0].lon) }.getOrNull() != null
        return Result(Plausible.segments(samples, events, terrain), Plausible.hasTakeOff(events), used)
    }

    fun encode(stamp: Long, r: Result): String = JSONObject().apply {
        put("version", VERSION); put("stamp", stamp); put("events", r.hasEvents); put("terrain", r.terrainUsed)
        put("segments", JSONArray().apply { r.segments.forEach { put(JSONArray().put(it.fromMs).put(it.toMs).put(it.check.name)) } })
    }.toString()

    fun read(f: File): Pair<Long, Result>? = runCatching {
        if (!f.exists()) return null
        val o = JSONObject(f.readText())
        if (o.optInt("version") != VERSION) return null
        val a = o.getJSONArray("segments")
        val segs = (0 until a.length()).map { i ->
            val x = a.getJSONArray(i)
            FlightSegment(x.getLong(0), x.getLong(1), SegmentCheck.valueOf(x.getString(2)))
        }
        o.getLong("stamp") to Result(segs, o.optBoolean("events"), o.optBoolean("terrain"))
    }.getOrNull()
}
