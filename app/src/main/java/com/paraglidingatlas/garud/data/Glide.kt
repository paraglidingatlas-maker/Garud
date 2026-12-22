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
}
