package com.paraglidingatlas.garud.data

import kotlin.math.abs
import kotlin.math.floor

// Strategy step "boxes": the wind and direction ring and the speed dial (the owner's designs, chat 14). The plain
// rules behind the two drawings, so they run in tests.

/** Where the wind comes from, as the pilot feels it on the current track. */
enum class WindSide { HEAD, TAIL, LEFT, RIGHT }

object RingMaths {
    /** [deg] turned into -180..180: how far right (+) or left (-) of the track a bearing lies. */
    fun relative(deg: Double, trackDeg: Double): Double = ((deg - trackDeg) % 360.0 + 540.0) % 360.0 - 180.0

    /** Within 45 degrees of the nose it is a headwind, within 45 of the tail a tailwind, else from a side. */
    fun windSide(fromDeg: Double, trackDeg: Double): WindSide {
        val rel = relative(fromDeg, trackDeg)
        return when {
            abs(rel) <= 45.0 -> WindSide.HEAD
            abs(rel) >= 135.0 -> WindSide.TAIL
            rel < 0 -> WindSide.LEFT
            else -> WindSide.RIGHT
        }
    }

    /** The newest known track, degrees; null before the glider has moved. */
    fun lastTrack(track: List<Float?>): Double? = track.lastOrNull { it != null }?.toDouble()
}

object DialMaths {
    /** The dial runs from 0 to this, km/h: past any paraglider's ground speed in normal air. */
    const val MAX_KMH = 70.0
    const val SEGMENTS = 20
    /** The arc opens downwards: it starts this far left of straight up and ends as far right, degrees. */
    const val HALF_SWEEP = 125.0
    /** An airspeed estimate under this, in flight, turns the tile orange. A cue to look, nothing more. */
    const val SLOW_KMH = 24.0

    /** Where [kmh] sits on the arc, degrees from straight up (negative is left). */
    fun angle(kmh: Double): Double = -HALF_SWEEP + kmh.coerceIn(0.0, MAX_KMH) / MAX_KMH * 2 * HALF_SWEEP

    /** How many of the [SEGMENTS] blocks are lit at [kmh]. */
    fun lit(kmh: Double): Int = floor(kmh.coerceIn(0.0, MAX_KMH) / (MAX_KMH / SEGMENTS)).toInt()

    /** Slow only in the air, with an airspeed estimate: never on the ground and never from ground speed alone. */
    fun slow(airKmh: Double?, flying: Boolean): Boolean = flying && airKmh != null && airKmh < SLOW_KMH
}
