package com.paraglidingatlas.garud.data

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Step 9: the FAI triangle helper. With one leg flown, the "sector" is every place a third turnpoint can be so that
 * the triangle is an FAI one (each side at least 28% of the perimeter). There is one sector on each side of the leg.
 * Worked out on a flat map round the leg's middle: good to well under a percent for legs of a flight's size, and it
 * is only drawn, never scored (the score is XcScorer's).
 */
object FaiSector {
    /** Legs shorter than this give no sector: every flight starts with one. */
    const val MIN_LEG_M = 3_000.0
    private const val RAYS = 60
    private const val M_PER_DEG = 111_195.0

    /** True when a triangle with sides [a], [b], [c] is an FAI one. */
    fun isFai(a: Double, b: Double, c: Double): Boolean {
        val p = a + b + c
        return p > 0 && min(a, min(b, c)) >= XcRules.FAI_MIN_SIDE * p
    }

    /**
     * The sector on one side of the leg from (0, 0) to ([c], 0), as (x, y) corners in metres; [side] +1 is the
     * side of positive y. The shape is traced from the tip of the equilateral triangle outwards.
     */
    fun flat(c: Double, side: Int): List<DoubleArray> {
        val ex = c / 2; val ey = side * c * sqrt(3.0) / 2
        fun ok(x: Double, y: Double) = y * side > 0 && isFai(hypot(x - c, y), hypot(x, y), c) // this side of the leg only
        return (0 until RAYS).map { i ->
            val t = 2 * PI * i / RAYS
            val dx = cos(t); val dy = sin(t)
            var lo = 0.0; var hi = 3 * c
            repeat(30) { val mid = (lo + hi) / 2; if (ok(ex + dx * mid, ey + dy * mid)) lo = mid else hi = mid }
            doubleArrayOf(ex + dx * lo, ey + dy * lo)
        }
    }

    /** Both sectors of the leg [a] to [b] as (lat, lon) outlines; empty when the leg is shorter than [MIN_LEG_M]. */
    fun sectors(a: XcPoint, b: XcPoint): List<List<DoubleArray>> {
        val k = cos((a.lat + b.lat) / 2 * PI / 180)
        val bx = (b.lon - a.lon) * M_PER_DEG * k; val by = (b.lat - a.lat) * M_PER_DEG
        val c = hypot(bx, by)
        if (c < MIN_LEG_M) return emptyList()
        val ux = bx / c; val uy = by / c // along the leg; (-uy, ux) is to its left
        return listOf(1, -1).map { side ->
            flat(c, side).map { p ->
                val x = p[0] * ux - p[1] * uy; val y = p[0] * uy + p[1] * ux
                doubleArrayOf(a.lat + y / M_PER_DEG, a.lon + x / (M_PER_DEG * k))
            }
        }
    }

    /**
     * The leg the sectors are drawn for: the two points of the track that lie furthest apart (in time order).
     * In an FAI triangle no side is longer than 44% of the way round, so the longest stretch flown so far is the
     * side to build on. The track is sampled down to [max] points first.
     */
    fun baseLeg(track: List<XcPoint>, max: Int = 120): Pair<XcPoint, XcPoint>? {
        if (track.size < 2) return null
        val n = min(track.size, max)
        val s = List(n) { track[if (n == track.size) it else (it.toLong() * (track.size - 1) / (n - 1)).toInt()] }
        var best = 0.0; var bi = 0; var bj = 0
        for (i in 0 until n) for (j in i + 1 until n) {
            val d = XcRules.distM(s[i].lat, s[i].lon, s[j].lat, s[j].lon)
            if (d > best) { best = d; bi = i; bj = j }
        }
        return if (best >= MIN_LEG_M) s[bi] to s[bj] else null
    }
}
