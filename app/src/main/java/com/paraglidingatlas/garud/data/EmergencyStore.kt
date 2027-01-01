package com.paraglidingatlas.garud.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Step 24: roads and huts for the Emergency page, files/emergency/area_<lat>_<lon>.json, one file per saved area
 * like the cables. From OpenStreetMap through the public Overpass servers: two small questions, saved, asked again
 * after [REFRESH_DAYS]. Roads come for [EmergencyPlaces.ROAD_RADIUS_M] only (they are many); huts and shelters for
 * [EmergencyPlaces.SHELTER_RADIUS_M]. Saved with "Save map for this area" and by the Emergency page itself when it
 * has signal and nothing saved for where the pilot is.
 */
object EmergencyStore {
    const val REFRESH_DAYS = 30

    class Loaded(val roads: List<Road>, val shelters: List<Shelter>, val savedMs: Long, val roadsNear: Boolean)

    private fun dir(c: Context) = File(c.filesDir, "emergency").apply { mkdirs() }

    private fun files(c: Context): List<Pair<File, JSONObject>> =
        dir(c).listFiles()?.filter { it.name.endsWith(".json") }?.mapNotNull { f -> try { f to JSONObject(f.readText()) } catch (_: Exception) { null } } ?: emptyList()

    /**
     * Downloads roads and huts round a point and saves them. Returns roads and huts saved; throws on a network or
     * server error with a message that is safe to show. The last saved copy is kept when it fails.
     */
    fun download(c: Context, lat: Double, lon: Double): Pair<Int, Int> {
        val qs = EmergencyPlaces.queries(lat, lon)
        val roads = EmergencyPlaces.roadsFromOverpass(Overpass.ask(qs[0]))
        // Huts are the lesser part: when that question fails the roads are still worth saving.
        val shelters = try { EmergencyPlaces.sheltersFromOverpass(Overpass.ask(qs[1])) } catch (_: Exception) { null }
        val o = JSONObject().put("v", 1).put("savedMs", System.currentTimeMillis()).put("lat", lat).put("lon", lon)
            .put("roads", EmergencyPlaces.roadsToJson(roads)).put("shelters", EmergencyPlaces.sheltersToJson(shelters.orEmpty()))
        val f = File(dir(c), String.format(Locale.US, "area_%.2f_%.2f.json", lat, lon))
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        for (g in files(c)) if (g.first != f && Stats.haversine(g.second.getDouble("lat"), g.second.getDouble("lon"), lat, lon) < 2_000) g.first.delete()
        return roads.size to shelters.orEmpty().size
    }

    /** When the newest save whose roads cover the point was downloaded, or null when none does. */
    fun savedMsNear(c: Context, lat: Double, lon: Double): Long? =
        files(c).filter { Stats.haversine(it.second.getDouble("lat"), it.second.getDouble("lon"), lat, lon) < EmergencyPlaces.ROAD_RADIUS_M - 1_000 }
            .maxOfOrNull { it.second.optLong("savedMs") }

    fun needsRefresh(c: Context, lat: Double, lon: Double, nowMs: Long = System.currentTimeMillis()): Boolean {
        val saved = files(c).filter { Stats.haversine(it.second.getDouble("lat"), it.second.getDouble("lon"), lat, lon) < EmergencyPlaces.ROAD_RADIUS_M / 2 }
            .maxOfOrNull { it.second.optLong("savedMs") } ?: return true
        return nowMs - saved >= REFRESH_DAYS * 86_400_000L
    }

    /**
     * Everything saved that can matter at the point: roads of an area whose road circle holds it, huts of an area
     * whose hut circle reaches it. Null when nothing is saved for here. Reads files: off the main thread.
     */
    fun loadNear(c: Context, lat: Double, lon: Double): Loaded? {
        val roads = LinkedHashMap<Long, Road>()
        val shelters = LinkedHashMap<Long, Shelter>()
        var oldest = Long.MAX_VALUE
        var roadsNear = false
        for ((_, o) in files(c)) {
            try {
                val d = Stats.haversine(o.getDouble("lat"), o.getDouble("lon"), lat, lon)
                if (d > EmergencyPlaces.SHELTER_RADIUS_M) continue
                for (s in EmergencyPlaces.sheltersFromJson(o.optJSONArray("shelters") ?: JSONArray())) shelters[s.id] = s
                // Inside the road circle with a margin, so "the nearest road" is not just the edge of what was saved.
                if (d <= EmergencyPlaces.ROAD_RADIUS_M - 1_000) {
                    roadsNear = true
                    for (r in EmergencyPlaces.roadsFromJson(o.optJSONArray("roads") ?: JSONArray())) roads[r.id] = r
                }
                oldest = minOf(oldest, o.optLong("savedMs"))
            } catch (_: Exception) {
                // A broken file is skipped, never fatal.
            }
        }
        return if (oldest == Long.MAX_VALUE) null else Loaded(roads.values.toList(), shelters.values.toList(), oldest, roadsNear)
    }
}
