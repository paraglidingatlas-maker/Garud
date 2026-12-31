package com.paraglidingatlas.garud.data

import kotlin.math.sqrt

/** One point of a wing's polar: airspeed in km/h and sink in m/s (positive down). */
data class PolarPoint(val kmh: Double, val sink: Double)

/**
 * A wing's speed polar: sink against airspeed, a parabola through three measured points
 * (min sink, trim and full speed bar). Pure arithmetic, so it can be tested.
 *
 * Speeds are km/h, sinks m/s down. A heavier wing load moves the whole polar along lines
 * through the origin: speeds and sinks both scale by sqrt(weight / reference), the glide ratio stays.
 */
class Polar(
    val minSinkPoint: PolarPoint,
    val trimPoint: PolarPoint,
    val fullBarPoint: PolarPoint,
    weightKg: Double? = null,
    referenceKg: Double? = null
) {
    /** Wing load factor: 1 when no weights are given. */
    val load: Double = if (weightKg != null && referenceKg != null && weightKg > 0 && referenceKg > 0)
        sqrt(weightKg / referenceKg) else 1.0

    // sink(v) = a v² + b v + c, fitted through the three points as given (unloaded).
    private val a: Double
    private val b: Double
    private val c: Double

    init {
        val (x1, y1) = minSinkPoint.kmh to minSinkPoint.sink
        val (x2, y2) = trimPoint.kmh to trimPoint.sink
        val (x3, y3) = fullBarPoint.kmh to fullBarPoint.sink
        val d = (x1 - x2) * (x1 - x3) * (x2 - x3)
        if (kotlin.math.abs(d) < 1e-9) {
            // Points on top of each other: fall back to a straight line through trim.
            a = 0.0; b = 0.0; c = y2
        } else {
            a = (x3 * (y2 - y1) + x2 * (y1 - y3) + x1 * (y3 - y2)) / d
            b = (x3 * x3 * (y1 - y2) + x2 * x2 * (y3 - y1) + x1 * x1 * (y2 - y3)) / d
            c = (x2 * x3 * (x2 - x3) * y1 + x3 * x1 * (x3 - x1) * y2 + x1 * x2 * (x1 - x2) * y3) / d
        }
    }

    /** Slowest and fastest speed the polar covers, km/h, after the wing load. */
    val minKmh: Double get() = minOf(minSinkPoint.kmh, trimPoint.kmh, fullBarPoint.kmh) * load
    val maxKmh: Double get() = maxOf(minSinkPoint.kmh, trimPoint.kmh, fullBarPoint.kmh) * load

    private fun raw(v: Double) = a * v * v + b * v + c

    /** Sink at [vKmh], m/s down, clamped to the polar's speed range. */
    fun sink(vKmh: Double): Double {
        val v = (vKmh.coerceIn(minKmh, maxKmh)) / load
        return raw(v) * load
    }

    val trimKmh: Double get() = trimPoint.kmh * load
    val trimSink: Double get() = sink(trimKmh)

    /** Speed (km/h) and sink (m/s) of the lowest sink inside the polar's range. */
    val minSink: Pair<Double, Double>
        get() {
            val v = if (a > 1e-12) (-b / (2 * a) * load).coerceIn(minKmh, maxKmh) else minKmh
            return v to sink(v)
        }

    /** Best glide in still air: speed (km/h) and glide ratio. */
    val bestGlide: Pair<Double, Double>
        get() {
            val v = speedToFly(0.0, 0.0, 0.0)
            return v to (v / 3.6) / sink(v)
        }

    /**
     * MacCready speed to fly, km/h: the speed that makes good the most ground towards the next climb of
     * [mc] m/s, through air sinking at [airmassSink] m/s (negative when rising) with a [headwindKmh] on the
     * nose (negative for a tailwind). The tangent from (headwind, -(mc + airmass)) to the polar.
     */
    fun speedToFly(mc: Double, airmassSink: Double, headwindKmh: Double): Double {
        // Work on the unloaded polar, then scale back. Minimise (sink(v) + k) / (v - h).
        val h = headwindKmh / load
        val k = (mc + airmassSink) / load
        val lo = minKmh / load
        val hi = maxKmh / load
        val v = if (a > 1e-12) {
            val disc = h * h + (b * h + c + k) / a
            if (disc >= 0) h + sqrt(disc) else lo
        } else {
            // Not a proper parabola: search the range.
            var best = lo
            var bestCost = Double.MAX_VALUE
            var x = lo
            while (x <= hi) {
                val cost = if (x - h > 0.1) (raw(x) + k) / (x - h) else Double.MAX_VALUE
                if (cost < bestCost) { bestCost = cost; best = x }
                x += 0.25
            }
            best
        }
        return (v.coerceIn(lo, hi)) * load
    }

    companion object {
        /** A typical EN-B, used until the pilot enters their own wing. */
        val GENERIC_MIN_SINK = PolarPoint(32.0, 1.0)
        val GENERIC_TRIM = PolarPoint(38.0, 1.15)
        val GENERIC_FULL_BAR = PolarPoint(52.0, 2.1)
        val GENERIC = Polar(GENERIC_MIN_SINK, GENERIC_TRIM, GENERIC_FULL_BAR)
    }
}
