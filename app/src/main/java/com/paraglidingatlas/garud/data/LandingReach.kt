package com.paraglidingatlas.garud.data

/*
 * Step 8: "where can I land". The pilot's saved places and the landing fields of the Atlas site guide, each with
 * the height left on arrival from where the pilot is now (Glide.leg: the planning sink, the airspeed and the wind),
 * and whether saved terrain stands in the glide line. Pure, so it runs in JVM tests.
 *
 * It is a planning aid, not a promise: the sink is the glider's trim sink (or worse when measured), sinking air
 * on the way is not known, and a field's surface, slope and obstacles are for the pilot's eyes.
 */
data class LandingField(val name: String, val lat: Double, val lon: Double, val alt: Double, val fromGuide: Boolean)

data class LandingInReach(
    val field: LandingField,
    val distM: Double,
    /** Height left over the field on arrival, m; null when the wind stops all progress. */
    val arrivalM: Double?,
    val reach: Glide.Reach,
    /** Saved terrain rises above the straight glide line to the field. */
    val blocked: Boolean
) {
    /** In reach and nothing known in the way. */
    val ok: Boolean get() = reach != Glide.Reach.NO && !blocked
}

object LandingReach {
    /** Fields further than this are not looked at. */
    const val RADIUS_M = 25_000.0
    /** At most this many are drawn: those in reach first, then the nearest. */
    const val MAX_SHOWN = 14
    /** A guide landing and a saved place closer than this are the same field. */
    private const val SAME_M = 150.0
    private const val STEP_M = 300.0

    /**
     * The fields to look at: every landing of the site guide, and the saved places that are not turnpoints of the
     * task being flown (a waypoint file brings hundreds of those, and a turnpoint is not a landing field).
     */
    fun fields(places: List<Place>, sites: List<Site>, taskPoints: List<Place> = emptyList(), osm: List<OsmSite> = emptyList()): List<LandingField> {
        val out = ArrayList<LandingField>()
        for (s in sites) for (l in s.landings) out += LandingField(if (l.name.isBlank()) s.name else l.name, l.lat, l.lon, l.alt, true)
        // Step 12: OpenStreetMap's landing fields; one the guide already has is not added twice.
        for (o in osm) {
            if (o.takeoff || out.any { Stats.haversine(it.lat, it.lon, o.lat, o.lon) < SAME_M }) continue
            out += LandingField(o.name, o.lat, o.lon, o.altM, false)
        }
        for (p in places) {
            if (taskPoints.any { it.lat == p.lat && it.lon == p.lon }) continue
            if (out.any { Stats.haversine(it.lat, it.lon, p.lat, p.lon) < SAME_M }) continue
            out += LandingField(p.name, p.lat, p.lon, p.alt, false)
        }
        return out
    }

    /**
     * Reach of each field within [RADIUS_M], in reach first (most height to spare first), then the rest by distance;
     * at most [MAX_SHOWN]. [groundAt] is the saved terrain, null where none: it gives a field its height when the
     * field has none, and is sampled along the glide line.
     */
    fun from(
        lat: Double, lon: Double, alt: Double, airspeed: Double, sink: Double, wind: Wind?,
        fields: List<LandingField>, groundAt: (Double, Double) -> Double?
    ): List<LandingInReach> {
        val out = ArrayList<LandingInReach>()
        for (f in fields) {
            val dist = Stats.haversine(lat, lon, f.lat, f.lon)
            if (dist > RADIUS_M) continue
            val fieldAlt = if (f.alt.isNaN() || f.alt == 0.0) groundAt(f.lat, f.lon) ?: if (f.alt.isNaN()) continue else f.alt else f.alt
            val leg = Glide.leg(lat, lon, alt, f.lat, f.lon, fieldAlt, airspeed, sink, wind)
            val arrival = leg.arrivalM
            var blocked = false
            if (arrival != null && arrival >= 0 && dist > STEP_M) {
                // The straight line from here (alt) down to the field (fieldAlt + arrival): any saved ground above it?
                val n = (dist / STEP_M).toInt().coerceAtMost(80)
                for (i in 1 until n) {
                    val k = i.toDouble() / n
                    val g = groundAt(lat + (f.lat - lat) * k, lon + (f.lon - lon) * k) ?: continue
                    if (g > alt + (fieldAlt + arrival - alt) * k) { blocked = true; break }
                }
            }
            out += LandingInReach(f, dist, arrival, leg.reach, blocked)
        }
        return out.sortedWith(compareBy<LandingInReach>({ !it.ok }, { if (it.ok) -(it.arrivalM ?: 0.0) else it.distM })).take(MAX_SHOWN)
    }
}
