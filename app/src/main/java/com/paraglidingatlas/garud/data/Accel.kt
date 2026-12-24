package com.paraglidingatlas.garud.data

import kotlin.math.sqrt

/**
 * Turns accelerometer readings into one peak a second: the largest acceleration felt in each
 * whole second, in g, and (Wave 7, 7.6) the smallest. Pure, so it can be tested.
 */
class AccelPeaks {
    private var second = Long.MIN_VALUE
    private var peak = 0f
    private var low = 0f // Wave 7, 7.6: the smallest acceleration in the second, for unloading (collapse-like moments)

    /**
     * Feeds one reading (m/s² on three axes, gravity included) at [tMs]. Returns the finished
     * peak of the previous second when this reading starts a new one, else null.
     */
    fun add(tMs: Long, x: Float, y: Float, z: Float): AccelPeak? {
        val g = (sqrt((x * x + y * y + z * z).toDouble()) / G).toFloat()
        if (g.isNaN()) return null
        val s = Math.floorDiv(tMs, 1000L)
        var done: AccelPeak? = null
        if (s != second) {
            if (second != Long.MIN_VALUE) done = AccelPeak(second * 1000, peak, low)
            second = s
            peak = g
            low = g // Wave 7, 7.6
        } else {
            if (g > peak) peak = g
            if (g < low) low = g // Wave 7, 7.6
        }
        return done
    }

    fun reset() { second = Long.MIN_VALUE; peak = 0f; low = 0f }

    companion object {
        const val G = 9.80665
    }
}
