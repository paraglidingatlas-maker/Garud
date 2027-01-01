package com.paraglidingatlas.garud.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import com.paraglidingatlas.garud.l10n.tr

// Wave 4, I4-score: the cross-country score, XContest World rules. Pure: no Android, no clock.

/**
 * The scoring rules in one place, so a league can be added later. XContest World: free flight via up to three
 * turnpoints (1.0 point per km), flat triangle (1.2) and FAI triangle (1.4). A triangle is closed when the gap between
 * start and finish is at most 20% of its perimeter; it scores (perimeter minus gap) times the factor. An FAI triangle
 * also needs its shortest side to be at least 28% of the perimeter. A triangle whose gap is at most 5% of its
 * perimeter is "closed" and scores 0.2 more per km (flat 1.4, FAI 1.6); the gap is still taken off. (Version 3: the
 * closed factors were missing until the owner's 367 flights were scored beside igc-xc-score, docs/research/library-run.md.)
 *
 * Distances are on the WGS84 ellipsoid, as XContest and the FAI recommend, using the FCC formula (47 CFR 73.208):
 * typical error 5 m and at most about 10 m per 100 km leg against an exact ellipsoid distance, and the same formula
 * the open-source igc-xc-score uses by default. (Version 1 used the FAI sphere, up to 0.6% off near the equator.)
 */
object XcRules {
    /** Bump when anything here changes, so cached scores (xc.json) are worked out again. */
    const val VERSION = 3
    const val LEAGUE = "XContest World"
    const val FREE_FACTOR = 1.0
    const val FLAT_FACTOR = 1.2
    const val FAI_FACTOR = 1.4
    /** Largest gap between start and finish, as a share of the perimeter, for a closed triangle. */
    const val MAX_CLOSING = 0.2
    /** A gap of at most this share of the perimeter makes a triangle "closed": [CLOSED_BONUS] more per km. */
    const val CLOSED_GAP = 0.05
    const val CLOSED_BONUS = 0.2
    /** Shortest side of an FAI triangle, as a share of the perimeter. */
    const val FAI_MIN_SIDE = 0.28
    /** Points closer than this to the last one kept are dropped before the search (the turnpoints are refined after). */
    const val THIN_M = 50.0
    val NOTE: String get() = tr("Estimated. XContest decides the official score.")
    const val UPLOAD_URL = "https://www.xcontest.org/world/en/flights/add/"
    /** The season: the best this many flights of the last [SEASON_DAYS] days. */
    const val SEASON_FLIGHTS = 6
    const val SEASON_DAYS = 365

    fun factor(t: XcType) = when (t) {
        XcType.FREE -> FREE_FACTOR
        XcType.FLAT -> FLAT_FACTOR
        XcType.FAI -> FAI_FACTOR
    }

    /** The factor of a triangle of perimeter [perimM] with the gap [gapM] (free flight: [gapM] 0, no bonus). */
    fun factor(t: XcType, gapM: Double, perimM: Double): Double =
        factor(t) + if (t != XcType.FREE && gapM <= CLOSED_GAP * perimM) CLOSED_BONUS else 0.0

    /** Distance on the WGS84 ellipsoid, metres, by the FCC formula (good to about 10 m per 100 km). */
    fun distM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val df = lat2 - lat1
        val dg = lon2 - lon1
        val cosfm = cos(toRadians((lat1 + lat2) / 2))
        val cos2fm = 2 * cosfm * cosfm - 1
        val cos3fm = cosfm * (2 * cos2fm - 1)
        val cos4fm = 2 * cos2fm * cos2fm - 1
        val cos5fm = 2 * cos2fm * cos3fm - cosfm
        val k1 = 111.13209 - 0.566605 * cos2fm + 0.00120 * cos4fm
        val k2 = 111.41513 * cosfm - 0.09455 * cos3fm + 0.00012 * cos5fm
        return 1000.0 * sqrt((k1 * df) * (k1 * df) + (k2 * dg) * (k2 * dg))
    }
}

enum class XcType(val label: String, val short: String) {
    FREE(tr("Free flight"), "free"), FLAT(tr("Flat triangle"), "flat"), FAI(tr("FAI triangle"), "FAI")
}

data class XcPoint(val t: Long, val lat: Double, val lon: Double)

data class XcResult(
    val type: XcType,
    /** The route: free flight start to finish via the turnpoints; triangles their perimeter. */
    val km: Double,
    val points: Double,
    /** The chosen track points, in time order (free: up to 5 with start and finish; triangles: 3). */
    val turnpoints: List<XcPoint>,
    /** Triangles: the closing pair. */
    val start: XcPoint?,
    val finish: XcPoint?,
    /** Triangles only: the gap between start and finish. */
    val closingKm: Double?
) {
    /** A triangle with a gap of at most 5% of its perimeter: 0.2 more per km. */
    val closed: Boolean get() = closingKm != null && closingKm <= XcRules.CLOSED_GAP * km
    val factor: Double get() = XcRules.factor(type, (closingKm ?: 0.0) * 1000, km * 1000)
}

data class XcScore(val best: XcResult?, val free: XcResult?, val flat: XcResult?, val fai: XcResult?)

/** What the live scorer publishes in the air. */
data class XcLive(
    val best: XcResult?,
    /** An FAI triangle not closed yet that would beat [best] once closed: its perimeter, and how far is left to close it. */
    val openFaiKm: Double? = null,
    val closeKm: Double? = null,
    /** Step 9: that open triangle, for the map: its corners and where to fly to close it. */
    val open: XcOpen? = null,
    /** Step 9: the longest stretch flown so far, which the FAI sectors are drawn for; null when too short. */
    val leg: Pair<XcPoint, XcPoint>? = null
)

/**
 * Step 9: an FAI triangle that is flown but not closed. [corners] are its three turnpoints (from the coarse search,
 * so within a few hundred metres), [closeAt] the early point of the track nearest to the glider, and flying to
 * within [closeM] of it closes the triangle (20% of the way round); within [bonusM] (5%) it counts as closed for the
 * higher factor.
 */
data class XcOpen(val corners: List<XcPoint>, val closeAt: XcPoint, val closeM: Double, val bonusM: Double)

/**
 * How much work the optimiser may do. [freeMax]: most points the free-flight programme runs over (more are sampled
 * down, then the turnpoints refined on the full track). [coarse]: points of the coarse triangle search.
 * [candidates]: best coarse triangles of each type refined on the full track.
 */
enum class Budget(val freeMax: Int, val coarse: Int, val candidates: Int) {
    /** In the air, every minute: about 150 ms on a phone. */
    LIVE(500, 70, 3),
    /** After landing: up to about 2 s. */
    DEBRIEF(3000, 200, 10)
}

object XcScorer {

    fun score(track: List<XcPoint>, budget: Budget = Budget.DEBRIEF): XcScore {
        if (track.size < 2) return XcScore(null, null, null, null)
        val e = Engine(track, budget)
        return e.all(open = false).first
    }

    /** The live score: as [score] with [Budget.LIVE], plus an open FAI triangle from the last point (the glider now). */
    fun live(track: List<XcPoint>): XcLive {
        if (track.size < 2) return XcLive(null)
        val engine = Engine(track, Budget.LIVE)
        val (s, open) = engine.all(open = true)
        val best = s.best
        // Step 9: the sectors are for a pilot who has no triangle yet.
        val leg = if (best == null || best.type == XcType.FREE) FaiSector.baseLeg(track) else null
        if (open != null) {
            val (perimM, closeM) = open
            // Only worth saying when closing it would beat what is already scored.
            val wouldBe = perimM * (1 - XcRules.MAX_CLOSING) * XcRules.FAI_FACTOR / 1000
            if (closeM > 0 && wouldBe > (best?.points ?: 0.0)) return XcLive(best, perimM / 1000, closeM / 1000, engine.openShape, leg)
        }
        return XcLive(best, leg = leg)
    }

    /** Points closer than [XcRules.THIN_M] to the last kept one dropped, time order kept. Indices into [track]. */
    fun thin(track: List<XcPoint>, minM: Double = XcRules.THIN_M): IntArray {
        if (track.isEmpty()) return IntArray(0)
        val out = ArrayList<Int>(track.size / 4 + 1)
        out += 0
        var last = track[0]
        for (i in 1 until track.size) {
            val p = track[i]
            if (XcRules.distM(last.lat, last.lon, p.lat, p.lon) > minM) { out += i; last = p }
        }
        return out.toIntArray()
    }

    // ---------- the engine ----------

    /** The search runs on a sphere (fast chord maths); the reported distances are measured on the WGS84 ellipsoid. */
    private const val R = 6_371_000.0

    private fun arcOfC2(c2: Double): Double = 2 * R * asin(min(1.0, sqrt(c2) / 2))
    private fun c2OfArc(m: Double): Double { val s = 2 * sin(min(PI / 2, m / (2 * R))); return s * s }

    private class Engine(val pts: List<XcPoint>, val budget: Budget) {
        val n = pts.size
        // Unit vectors: chord lengths are cheap and order distances the same way arcs do.
        val x = DoubleArray(n); val y = DoubleArray(n); val z = DoubleArray(n)
        init {
            for (i in 0 until n) {
                val la = toRadians(pts[i].lat); val lo = toRadians(pts[i].lon)
                x[i] = cos(la) * cos(lo); y[i] = cos(la) * sin(lo); z[i] = sin(la)
            }
        }
        /** The thinned track (indices into pts). Small tracks are not thinned, so they are searched exactly. */
        val th: IntArray = if (n <= budget.coarse) IntArray(n) { it } else thinIdx()
        val nt = th.size
        /** For each raw point, the thinned position whose point it follows (th[blk[i]] <= i). */
        val blk = IntArray(n).also { b -> var p = 0; for (i in 0 until n) { while (p + 1 < nt && th[p + 1] <= i) p++; b[i] = p } }

        private fun thinIdx(): IntArray {
            val out = ArrayList<Int>(n / 4 + 1); out += 0
            var last = 0
            val lim = c2OfArc(XcRules.THIN_M)
            for (i in 1 until n) if (c2(i, last) > lim) { out += i; last = i }
            return out.toIntArray()
        }

        fun c2(i: Int, j: Int): Double { val dx = x[i] - x[j]; val dy = y[i] - y[j]; val dz = z[i] - z[j]; return dx * dx + dy * dy + dz * dz }
        fun arc(i: Int, j: Int): Double = if (i == j) 0.0 else arcOfC2(c2(i, j))
        /** Reported distance between two track points, on the WGS84 ellipsoid. */
        fun ell(i: Int, j: Int): Double = if (i == j) 0.0 else XcRules.distM(pts[i].lat, pts[i].lon, pts[j].lat, pts[j].lon)
        /** Last raw index of thinned position p's block. */
        fun blockEnd(p: Int) = if (p + 1 < nt) th[p + 1] - 1 else n - 1

        /** Step 9: the open triangle of the last [all] (open = true), for the map. */
        var openShape: XcOpen? = null

        fun all(open: Boolean): Pair<XcScore, Pair<Double, Double>?> {
            val free = free()
            val tri = triangles(open)
            val list = listOfNotNull(free, tri.flat, tri.fai)
            val best = list.maxByOrNull { it.points }?.takeIf { it.points > 0 }
            return XcScore(best, free, tri.flat, tri.fai) to tri.open
        }

        private fun point(i: Int) = pts[i]

        // ----- free flight: start, up to three turnpoints, finish -----

        fun free(): XcResult? {
            // The points the programme runs over: the whole track when it fits the budget, else the thinned track,
            // sampled down to the budget if need be.
            val p: IntArray = if (n <= budget.freeMax) IntArray(n) { it } else if (nt <= budget.freeMax) th else IntArray(budget.freeMax) { th[((it.toLong() * (nt - 1)) / (budget.freeMax - 1)).toInt()] }
            val m = p.size
            // f[k][j]: the longest route of k+1 legs ending at p[j]; par: where its last leg starts.
            val f = Array(4) { DoubleArray(m) }
            val par = Array(4) { k -> IntArray(m) { it } }
            val f0 = f[0]; val f1 = f[1]; val f2 = f[2]; val f3 = f[3]
            val p0 = par[0]; val p1 = par[1]; val p2 = par[2]; val p3 = par[3]
            for (j in 0 until m) {
                val pj = p[j]
                for (i in 0 until j) {
                    val d = arc(p[i], pj)
                    if (d > f0[j]) { f0[j] = d; p0[j] = i }
                    var v = f0[i] + d; if (v > f1[j]) { f1[j] = v; p1[j] = i }
                    v = f1[i] + d; if (v > f2[j]) { f2[j] = v; p2[j] = i }
                    v = f2[i] + d; if (v > f3[j]) { f3[j] = v; p3[j] = i }
                }
                // Fewer legs are routes with repeated points.
                if (f0[j] > f1[j]) { f1[j] = f0[j]; p1[j] = j }
                if (f1[j] > f2[j]) { f2[j] = f1[j]; p2[j] = j }
                if (f2[j] > f3[j]) { f3[j] = f2[j]; p3[j] = j }
            }
            var j4 = 0
            for (j in 1 until m) if (f3[j] > f3[j4]) j4 = j
            if (f3[j4] <= 0) return null
            val j3 = p3[j4]; val j2 = p2[j3]; val j1 = p1[j2]; val j0 = p0[j1]
            val pos = intArrayOf(j0, j1, j2, j3, j4)
            val q = IntArray(5) { p[pos[it]] }
            // Refine on the full track: each point within the stretch between its neighbours in the programme.
            val lo = IntArray(5) { if (pos[it] > 0) p[pos[it] - 1] else 0 }
            val hi = IntArray(5) { if (pos[it] + 1 < m) p[pos[it] + 1] else n - 1 }
            for (round in 0 until 30) {
                var changed = false
                for (k in 0 until 5) {
                    val a = max(lo[k], if (k > 0) q[k - 1] else 0)
                    val b = min(hi[k], if (k < 4) q[k + 1] else n - 1)
                    fun legs(r: Int) = (if (k > 0) ell(q[k - 1], r) else 0.0) + (if (k < 4) ell(r, q[k + 1]) else 0.0)
                    var best = legs(q[k]); var at = q[k]
                    for (r in a..b) { val v = legs(r); if (v > best + 1e-6) { best = v; at = r } }
                    if (at != q[k]) { q[k] = at; changed = true }
                }
                if (!changed) break
            }
            var total = 0.0
            for (k in 0 until 4) total += ell(q[k], q[k + 1])
            val tps = ArrayList<XcPoint>(5)
            for (k in 0 until 5) if (k == 0 || q[k] != q[k - 1]) tps += point(q[k])
            val km = total / 1000
            return XcResult(XcType.FREE, km, km * XcRules.FREE_FACTOR, tps, null, null, null)
        }

        // ----- triangles -----

        class Tri(val flat: XcResult?, val fai: XcResult?, val open: Pair<Double, Double>?)

        /** The best coarse triangles of one kind, keeping only one of any that sit on nearly the same points. */
        private class TopK(val k: Int, val sep: Int) {
            val s = DoubleArray(k); val a = IntArray(k); val b = IntArray(k); val c = IntArray(k)
            var size = 0
            fun min(): Double = if (size < k) Double.NEGATIVE_INFINITY else { var m = s[0]; for (i in 1 until size) if (s[i] < m) m = s[i]; m }
            var floor = Double.NEGATIVE_INFINITY
            fun offer(score: Double, ia: Int, ib: Int, ic: Int) {
                if (score <= floor) return
                for (i in 0 until size) {
                    if (abs(a[i] - ia) <= sep && abs(b[i] - ib) <= sep && abs(c[i] - ic) <= sep) {
                        if (score > s[i]) { s[i] = score; a[i] = ia; b[i] = ib; c[i] = ic; floor = min() }
                        return
                    }
                }
                val at = if (size < k) size++ else (0 until size).minByOrNull { s[it] }!!
                s[at] = score; a[at] = ia; b[at] = ib; c[at] = ic
                floor = min()
            }
            fun order(): List<Int> = (0 until size).sortedByDescending { s[it] }
        }

        fun triangles(open: Boolean): Tri {
            if (n < 3) return Tri(null, null, null)
            // Coarse points: thinned positions, sampled down to the budget.
            val m = min(nt, budget.coarse)
            if (m < 3) return Tri(null, null, null)
            val cpos = IntArray(m) { if (nt <= budget.coarse) it else ((it.toLong() * (nt - 1)) / (m - 1)).toInt() }
            val craw = IntArray(m) { th[cpos[it]] }
            val arcs = DoubleArray(m * m)
            for (i in 0 until m) for (j in i + 1 until m) { val d = ell(craw[i], craw[j]); arcs[i * m + j] = d; arcs[j * m + i] = d }

            // gc[a*m+c]: smallest squared chord between a thinned start at or before coarse a and a finish at or after coarse c.
            val gc = DoubleArray(m * m) { Double.POSITIVE_INFINITY }
            for (c in m - 1 downTo 0) {
                val f0 = cpos[c]; val f1 = if (c + 1 < m) cpos[c + 1] - 1 else nt - 1
                for (a in 0..c) {
                    val s0 = if (a > 0) cpos[a - 1] + 1 else 0; val s1 = cpos[a]
                    var best = Double.POSITIVE_INFINITY
                    for (s in s0..s1) { val rs = th[s]; for (f in f0..f1) { val v = c2(rs, th[f]); if (v < best) best = v } }
                    if (a > 0) best = min(best, gc[(a - 1) * m + c])
                    if (c + 1 < m) best = min(best, gc[a * m + c + 1])
                    gc[a * m + c] = best
                }
            }
            // Open triangle (live): from the glider now, the nearest thinned start at or before each coarse point.
            val startAt = IntArray(m) // Step 9: which thinned start that is
            val toStart = if (open) DoubleArray(m).also { d ->
                var best = Double.POSITIVE_INFINITY; var s = 0; var at = 0
                for (a in 0 until m) {
                    while (s <= cpos[a]) { val v = c2(n - 1, th[s]); if (v < best) { best = v; at = s }; s++ }
                    d[a] = arcOfC2(best); startAt[a] = at
                }
            } else null

            val sep = if (nt <= budget.coarse) 0 else 2
            val flatTop = TopK(budget.candidates, sep); val faiTop = TopK(budget.candidates, sep)
            var openBest = Double.NEGATIVE_INFINITY; var openP = 0.0; var openClose = 0.0
            var oa = 0; var ob = 0; var oc = 0
            for (a in 0 until m - 2) {
                for (c in a + 2 until m) {
                    val ac = arcs[a * m + c]
                    val gap = arcOfC2(gc[a * m + c])
                    for (b in a + 1 until c) {
                        val ab = arcs[a * m + b]; val bc = arcs[b * m + c]
                        val p = ab + bc + ac
                        if (p <= 0) continue
                        // A little slack on both rules here: the gap is a sphere figure; the refiner checks them exactly.
                        val faiShape = min(ab, min(bc, ac)) >= XcRules.FAI_MIN_SIDE * p * 0.99
                        if (gap <= XcRules.MAX_CLOSING * p * 1.01) {
                            val bonus = if (gap <= XcRules.CLOSED_GAP * p * 1.01) XcRules.CLOSED_BONUS else 0.0
                            flatTop.offer((p - gap) * (XcRules.FLAT_FACTOR + bonus), a, b, c)
                            if (faiShape) faiTop.offer((p - gap) * (XcRules.FAI_FACTOR + bonus), a, b, c)
                        } else if (toStart != null && faiShape) {
                            val need = max(0.0, toStart[a] - XcRules.MAX_CLOSING * p)
                            val v = p - need
                            if (v > openBest) { openBest = v; openP = p; openClose = need; oa = a; ob = b; oc = c }
                        }
                    }
                }
            }
            val refine = Refiner(cpos)
            fun bestOf(top: TopK, type: XcType): XcResult? {
                var best: XcResult? = null
                for (i in top.order()) {
                    val r = refine.run(top.a[i], top.b[i], top.c[i], type) ?: continue
                    if (best == null || r.points > best.points) best = r
                }
                return best
            }
            val flat = bestOf(flatTop, XcType.FLAT)
            val fai = bestOf(faiTop, XcType.FAI)
            openShape = if (openBest > 0) XcOpen(listOf(pts[craw[oa]], pts[craw[ob]], pts[craw[oc]]), pts[th[startAt[oa]]],
                XcRules.MAX_CLOSING * openP, XcRules.CLOSED_GAP * openP) else null
            return Tri(flat, fai, if (openBest > 0) openP to openClose else null)
        }

        /** Refines a coarse triangle on the full track, then finds its exact closing pair. */
        private inner class Refiner(val cpos: IntArray) {
            val m = cpos.size
            fun rawLo(a: Int) = if (a > 0) th[cpos[a - 1]] else 0
            fun rawHi(a: Int) = if (a + 1 < m) th[cpos[a + 1]] else n - 1

            fun run(ca: Int, cb: Int, cc: Int, type: XcType): XcResult? {
                val w1 = rawLo(ca)..rawHi(ca); val w2 = rawLo(cb)..rawHi(cb); val w3 = rawLo(cc)..rawHi(cc)
                val gap = GapTable(w1, w3)
                fun eval(i1: Int, i2: Int, i3: Int): Double {
                    if (!(i1 < i2 && i2 < i3)) return Double.NEGATIVE_INFINITY
                    // Refined in the reported (ellipsoid) distances, so the final turnpoints are the best by that measure.
                    val ab = ell(i1, i2); val bc = ell(i2, i3); val ca2 = ell(i3, i1)
                    val p = ab + bc + ca2
                    val g = arcOfC2(gap.ub(i1, i3))
                    if (g > XcRules.MAX_CLOSING * p) return Double.NEGATIVE_INFINITY
                    if (type == XcType.FAI && min(ab, min(bc, ca2)) < XcRules.FAI_MIN_SIDE * p) return Double.NEGATIVE_INFINITY
                    return (p - g) * XcRules.factor(type, g, p)
                }
                val q = intArrayOf(th[cpos[ca]], th[cpos[cb]], th[cpos[cc]])
                var best = eval(q[0], q[1], q[2])
                if (best == Double.NEGATIVE_INFINITY) return null
                val wins = arrayOf(w1, w2, w3)
                for (round in 0 until 30) {
                    var changed = false
                    for (k in 0 until 3) {
                        for (r in wins[k]) {
                            val save = q[k]; q[k] = r
                            val v = eval(q[0], q[1], q[2])
                            if (v > best + 1e-6) { best = v; changed = true } else q[k] = save
                        }
                    }
                    if (!changed) break
                }
                val (i1, i2, i3) = Triple(q[0], q[1], q[2])
                val (s, f) = exactClosing(i1, i3, gap.ub(i1, i3))
                val ab = ell(i1, i2); val bc = ell(i2, i3); val ca2 = ell(i3, i1)
                val p = ab + bc + ca2
                val g = ell(s, f)
                return XcResult(type, p / 1000, (p - g) / 1000 * XcRules.factor(type, g, p), listOf(point(i1), point(i2), point(i3)), point(s), point(f), g / 1000)
            }

            /**
             * The closing pair at full resolution: every raw point lies within [XcRules.THIN_M] of the thinned point
             * it follows, so only thinned pairs within the bound plus twice that can hold a closer raw pair.
             */
            fun exactClosing(i1: Int, i3: Int, boundC2: Double): Pair<Int, Int> {
                val ka = blk[i1]; val kb = blk[i3]
                // Chords only prune; the pair is chosen by the reported (ellipsoid) distance, which can differ from the
                // sphere by up to about 0.6%, hence the 2% slack on the chord bound.
                val lim = 1.04 * (if (nt == n) boundC2 else c2OfArc(arcOfC2(boundC2) + 2 * XcRules.THIN_M + 1))
                var best = Double.POSITIVE_INFINITY; var bs = 0; var bf = n - 1
                for (a in 0..ka) {
                    val ra = th[a]
                    for (b in kb until nt) {
                        if (c2(ra, th[b]) > lim) continue
                        val s1 = min(blockEnd(a), i1); val f0 = max(th[b], i3); val f1 = blockEnd(b)
                        for (s in ra..s1) for (f in f0..f1) {
                            if (c2(s, f) > lim) continue
                            val v = ell(s, f)
                            if (v < best || (v == best && (s < bs || f > bf))) { best = v; bs = s; bf = f }
                        }
                    }
                }
                return bs to bf
            }
        }

        /**
         * An upper bound on the closing gap (squared chord) for TP1 = i1 in [w1] and TP3 = i3 in [w3]: the nearest pair
         * of a thinned start at or before i1 and a finish that is i3 itself or a thinned point after its block. Exact
         * when the track is not thinned.
         */
        private inner class GapTable(w1: IntRange, w3: IntRange) {
            val k1lo = blk[w1.first]; val k1hi = blk[w1.last]
            val k3lo = blk[w3.first]; val k3hi = min(blk[w3.last] + 1, nt)
            val w3lo = w3.first
            val cols = k3hi - k3lo + 1
            /** gt[(ka-k1lo)*cols + (kb-k3lo)]: nearest thinned s <= ka, thinned f >= kb. */
            val gt = DoubleArray((k1hi - k1lo + 1) * cols) { Double.POSITIVE_INFINITY }
            /** pm[(i3-w3lo)*(k1hi-k1lo+1) + (ka-k1lo)]: nearest thinned s <= ka to raw i3. */
            val pm: DoubleArray
            init {
                // Starts before the window: one sweep over finishes from the end.
                val base = DoubleArray(cols) { Double.POSITIVE_INFINITY }
                var run = Double.POSITIVE_INFINITY
                for (kb in nt - 1 downTo k3lo) {
                    var col = Double.POSITIVE_INFINITY
                    val rf = th[kb]
                    for (s in 0 until k1lo) { val v = c2(th[s], rf); if (v < col) col = v }
                    run = min(run, col)
                    if (kb <= k3hi) base[kb - k3lo] = run
                }
                for (ka in k1lo..k1hi) {
                    val rs = th[ka]
                    var suf = Double.POSITIVE_INFINITY
                    val row = DoubleArray(cols) { Double.POSITIVE_INFINITY }
                    for (kb in nt - 1 downTo k3lo) { val v = c2(rs, th[kb]); if (v < suf) suf = v; if (kb <= k3hi) row[kb - k3lo] = suf }
                    for (j in 0 until cols) {
                        val prev = if (ka > k1lo) gt[(ka - 1 - k1lo) * cols + j] else base[j]
                        gt[(ka - k1lo) * cols + j] = min(prev, row[j])
                    }
                }
                val rows = k1hi - k1lo + 1
                pm = DoubleArray(w3.count() * rows)
                for (i3 in w3) {
                    var best = Double.POSITIVE_INFINITY
                    for (s in 0..k1hi) {
                        val v = c2(th[s], i3); if (v < best) best = v
                        if (s >= k1lo) pm[(i3 - w3lo) * rows + (s - k1lo)] = best
                    }
                }
            }

            fun ub(i1: Int, i3: Int): Double {
                val ka = blk[i1]; val kb = blk[i3]
                val rows = k1hi - k1lo + 1
                val after = if (kb + 1 <= k3hi && kb + 1 < nt) gt[(ka - k1lo) * cols + (kb + 1 - k3lo)] else Double.POSITIVE_INFINITY
                return min(after, pm[(i3 - w3lo) * rows + (ka - k1lo)])
            }
        }
    }
}
