package com.paraglidingatlas.garud.data

/** Glide numbers for the in-flight Glide page. Pure arithmetic, so it can be tested. */
object Glide {

    /**
     * Glide ratio over the ground from recent ground speeds (m/s) and climb rates (m/s):
     * metres forward per metre lost. Null while not clearly descending.
     */
    fun ratio(speeds: List<Float>, varios: List<Float>): Float? {
        if (speeds.size < 5 || varios.size < 5) return null
        val sink = -varios.average().toFloat()
        if (sink < 0.3f) return null
        return (speeds.average().toFloat() / sink).coerceAtMost(99f)
    }

    /** Glide ratio needed to cover [distanceM] with [heightM] to spare. Null when there is no height to use. */
    fun needed(distanceM: Double, heightM: Double): Float? =
        if (heightM <= 1.0) null else (distanceM / heightM).toFloat()

    enum class Reach { EASY, TIGHT, NO, UNKNOWN }

    /** About the best glide a paraglider manages; needing more than this is out of reach. */
    const val BEST = 12f

    /** Compares the glide being flown with the glide needed, with a margin for wind and sink. */
    fun reach(flying: Float?, needed: Float?): Reach = when {
        needed == null || needed > BEST -> Reach.NO
        flying == null -> Reach.UNKNOWN
        flying >= needed * 1.3f -> Reach.EASY
        flying >= needed -> Reach.TIGHT
        else -> Reach.NO
    }

    /** Trim airspeed assumed when nothing better is known, m/s (36 km/h). */
    const val TRIM_AIRSPEED = 10.0

    /** Sink assumed while not gliding, m/s: the generic EN-B polar at trim. The pilot's own polar is passed in where known. */
    val TRIM_SINK: Double get() = Polar.GENERIC.trimSink

    /**
     * Airspeed from recent ground speeds and tracks, with the wind taken off:
     * the length of (ground velocity − wind), averaged. Ground speed alone when the wind is unknown.
     */
    fun airspeed(speeds: List<Float>, tracks: List<Float?>, wind: Wind?): Double {
        val n = minOf(speeds.size, tracks.size)
        if (n < 5) return TRIM_AIRSPEED
        val vals = (0 until n).mapNotNull { i ->
            val s = speeds[speeds.size - n + i].toDouble()
            val t = tracks[tracks.size - n + i]?.toDouble() ?: return@mapNotNull null
            if (s < 2.0) return@mapNotNull null
            if (wind == null) s else {
                val (e, no) = velocity(s, t)
                kotlin.math.hypot(e - wind.east, no - wind.north)
            }
        }
        return if (vals.size < 5) TRIM_AIRSPEED else vals.average().coerceIn(6.0, 20.0)
    }

    /** Sink to plan with: the last 30 s when on a glide, otherwise the trim sink. */
    fun planningSink(varios: List<Float>, trimSink: Double = TRIM_SINK): Pair<Double, Boolean> {
        val avg = varios.takeIf { it.size >= 5 }?.average()
        return if (avg != null && avg < -0.3) -avg to true else trimSink to false
    }

    /**
     * Ground speed along a course at [bearingDeg], flying at [airspeed] in [wind].
     * The wing crabs into the crosswind, so only what is left of the airspeed goes along the course.
     */
    fun groundSpeedAlong(bearingDeg: Double, airspeed: Double, wind: Wind?): Double {
        if (wind == null) return airspeed
        val (ue, un) = velocity(1.0, bearingDeg)
        val along = wind.east * ue + wind.north * un
        val cross = wind.east * un - wind.north * ue
        val left = airspeed * airspeed - cross * cross
        return if (left <= 0) 0.0 else kotlin.math.sqrt(left) + along
    }

    /** Everything the Glide page shows about getting to one point. */
    data class Leg(
        val distM: Double,
        val bearingDeg: Double,
        /** Height above the point, m. */
        val heightM: Double,
        /** Ground speed expected along the leg, m/s. */
        val groundSpeed: Double,
        /** Glide over the ground expected along the leg; null when the wind stops all progress. */
        val glide: Double?,
        /** Height left on arrival, m; negative means short. Null when the leg cannot be flown. */
        val arrivalM: Double?,
        val reach: Reach
    ) {
        /** Glide over the ground needed to arrive with no height to spare. */
        val needed: Float? get() = needed(distM, heightM)
    }

    /** Arrival height thresholds: 150 m or more to spare is comfortable, 0 to 150 m is tight. */
    const val COMFORT_M = 150.0

    fun leg(
        lat: Double, lon: Double, alt: Double,
        toLat: Double, toLon: Double, toAlt: Double,
        airspeed: Double, sink: Double, wind: Wind?
    ): Leg {
        val dist = Stats.haversine(lat, lon, toLat, toLon)
        val brg = WindEstimator.bearing(lat, lon, toLat, toLon)
        val height = alt - toAlt
        val gs = groundSpeedAlong(brg, airspeed, wind)
        val glide = if (gs < 0.5 || sink <= 0.05) null else gs / sink
        val arrival = glide?.let { height - dist / it }
        val reach = when {
            arrival == null -> Reach.NO
            arrival >= COMFORT_M -> Reach.EASY
            arrival >= 0 -> Reach.TIGHT
            else -> Reach.NO
        }
        return Leg(dist, brg, height, gs, glide, arrival, reach)
    }

    /** Turn from the current track to a bearing: positive is to the right, −180 to 180. */
    fun turn(trackDeg: Double, bearingDeg: Double): Double = WindEstimator.angleDiff(trackDeg, bearingDeg)
}
