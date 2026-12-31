package com.paraglidingatlas.garud.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Wave 7, 7.5 and 7.6: invented motion for the sample flights, so the manoeuvre screen has something to show.
 * Everything here is made up: an accelerometer trace (one highest and lowest g a second), one or two
 * collapse-like moments on straight glides (an unloading, a surge, a turn and back, a sink spike), and on the
 * first sample flight a stretch of big ears. No screen uses it since the demo flights became real tracks (docs/specs/demo.md); kept for the tests of the
 * manoeuvre and collapse detectors.
 */
object DemoMotion {

    /** The samples with the invented moments worked in, and the accelerometer trace to go with them. */
    fun invent(samples: List<Sample>, seed: Long, collapses: Int = 1, bigEars: Boolean = false): Pair<List<Sample>, List<AccelPeak>> {
        if (samples.size < 300) return samples to emptyList()
        val rnd = Random(seed * 17 + 3)
        val out = samples.toMutableList()
        val m = Motion.of(out, emptyList())
        val busy = BooleanArray(out.size)
        // Straight, moving glides away from launch and landing: where a moment can go.
        fun straightAt(i: Int, len: Int) = i > 120 && i + len < out.size - 120 &&
            (i - 20 until i + len).all { abs(m.turn[it]) < 6 && out[it].speed > 7 && out[it].vario < 0.5f && !busy[it] }

        var extraDrop = 0.0
        val moments = ArrayList<Int>()
        var tries = 0
        while (moments.size < collapses && tries++ < 400) {
            val i = 200 + rnd.nextInt((out.size - 400).coerceAtLeast(1))
            if (!straightAt(i, 12)) continue
            moments += i
            for (k in i - 20 until i + 12) busy[k] = true
        }
        var ears = -1
        if (bigEars) {
            tries = 0
            while (ears < 0 && tries++ < 400) {
                val i = 200 + rnd.nextInt((out.size - 400).coerceAtLeast(1))
                if (straightAt(i, 30)) { ears = i; for (k in i - 20 until i + 30) busy[k] = true }
            }
        }

        // Extra sink per second, and step rotations (degrees) for the turn out and back.
        val sinkAdd = DoubleArray(out.size)
        val rotate = DoubleArray(out.size)
        val lowG = DoubleArray(out.size) { Double.NaN }
        val highG = DoubleArray(out.size) { Double.NaN }
        val dir = if (rnd.nextBoolean()) 1.0 else -1.0
        for (i in moments) {
            lowG[i] = 0.25; highG[i] = 1.15
            lowG[i + 1] = 0.6; highG[i + 1] = 1.95
            lowG[i + 2] = 0.8; highG[i + 2] = 1.45
            lowG[i + 3] = 0.85; highG[i + 3] = 1.3
            listOf(3.2, 2.4, 1.2, 0.4).forEachIndexed { k, d -> sinkAdd[i + k] = d }
            listOf(45.0, 90.0, 45.0).forEachIndexed { k, a -> rotate[i + 1 + k] = dir * a }
        }

        // Rebuild positions and heights from the changed steps, so the track and the climb agree.
        var shiftN = 0.0; var shiftE = 0.0
        for (k in 1 until out.size) {
            val a = samples[k - 1]; val b = samples[k]
            val n = (b.lat - a.lat) * 111_320.0
            val e = (b.lon - a.lon) * 111_320.0 * cos(Math.toRadians(a.lat))
            if (rotate[k] != 0.0) {
                val r = Math.toRadians(rotate[k])
                val e2 = e * cos(r) + n * sin(r)
                val n2 = -e * sin(r) + n * cos(r)
                shiftN += n2 - n; shiftE += e2 - e
            }
            if (ears >= 0 && k in ears until ears + 28) {
                // Big ears: steady sink, so the climb is set rather than added to.
                val v = -(3.2 + (rnd.nextDouble() - 0.5) * 0.4)
                extraDrop += out[k].vario - v
                out[k] = out[k].copy(vario = v.toFloat())
            }
            extraDrop += sinkAdd[k]
            val c = out[k]
            out[k] = c.copy(
                lat = b.lat + shiftN / 111_320.0,
                lon = b.lon + shiftE / (111_320.0 * cos(Math.toRadians(b.lat))),
                gpsAlt = c.gpsAlt - extraDrop,
                baroAlt = c.baroAlt?.let { it - extraDrop },
                vario = (c.vario - sinkAdd[k]).toFloat()
            )
        }

        // The accelerometer: about 1 g gliding, livelier circling, the invented moments where set.
        val accel = out.mapIndexed { k, s ->
            val circling = abs(m.turn[k]) > 8
            val base = if (circling) 1.12 else 1.0
            val swing = if (circling) 0.12 else 0.06
            val hi = if (!highG[k].isNaN()) highG[k] else base + abs(rnd.nextDouble() - 0.3) * swing * 2
            val lo = if (!lowG[k].isNaN()) lowG[k] else base - abs(rnd.nextDouble() - 0.3) * swing * 2
            AccelPeak(Math.floorDiv(s.t, 1000L) * 1000, hi.toFloat(), lo.toFloat())
        }
        return out to accel
    }
}
