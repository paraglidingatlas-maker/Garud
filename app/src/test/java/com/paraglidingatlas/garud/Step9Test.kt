package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FaiSector
import com.paraglidingatlas.garud.data.XcPoint
import com.paraglidingatlas.garud.data.XcRules
import com.paraglidingatlas.garud.data.XcScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** Step 9: the FAI sector and the open triangle of the live score. */
class Step9Test {
    @Test fun theRule() {
        assertTrue(FaiSector.isFai(10.0, 10.0, 10.0))
        assertTrue(FaiSector.isFai(28.1, 36.0, 35.9))
        assertFalse(FaiSector.isFai(27.0, 36.5, 36.5))
        assertFalse(FaiSector.isFai(0.0, 0.0, 0.0))
    }

    @Test fun theSectorIsSeenWholeFromTheEquilateralTip() {
        // Along every ray from the tip the triangle stays FAI up to one edge and never again after it,
        // so tracing the edge along rays gives the whole sector.
        val c = 10_000.0
        val ex = c / 2; val ey = c * sqrt(3.0) / 2
        for (i in 0 until 90) {
            val t = 2 * PI * i / 90
            var left = false
            var r = 0.0
            while (r < 3 * c) {
                val x = ex + cos(t) * r; val y = ey + sin(t) * r
                val ok = y > 0 && FaiSector.isFai(hypot(x - c, y), hypot(x, y), c) // the far side of the leg has its own sector
                if (!ok) left = true else assertFalse("ray $i comes back in at $r", left)
                r += 50.0
            }
        }
    }

    @Test fun everyCornerOfTheSectorIsOnTheLimit() {
        val c = 20_000.0
        val s = FaiSector.flat(c, 1)
        assertEquals(60, s.size)
        for (p in s) {
            val a = hypot(p[0] - c, p[1]); val b = hypot(p[0], p[1])
            assertEquals(0.28, minOf(a, b, c) / (a + b + c), 0.0005)
            assertTrue(p[1] > 0)
        }
        assertTrue(FaiSector.flat(c, -1).all { it[1] < 0 }) // the other side is the mirror image
        // Its tip nearest the leg: both far sides equal, the leg 44% of the way round.
        val side = 0.28 / 0.44 * c
        assertEquals(sqrt(side * side - (c / 2) * (c / 2)), s.minOf { it[1] }, c * 0.02)
    }

    @Test fun sectorsOnTheMap() {
        val a = XcPoint(0, 46.0, 7.0); val b = XcPoint(1, 46.0, 7.3) // about 23 km east
        val s = FaiSector.sectors(a, b)
        assertEquals(2, s.size)
        assertTrue(s[0].all { it[0] > 46.0 })  // left of an eastward leg is north
        assertTrue(s[1].all { it[0] < 46.0 })
        // A corner of the sector really makes an FAI triangle, measured the way the score measures.
        val p = s[0][7]
        val ab = XcRules.distM(a.lat, a.lon, b.lat, b.lon)
        val ac = XcRules.distM(a.lat, a.lon, p[0], p[1]); val bc = XcRules.distM(b.lat, b.lon, p[0], p[1])
        assertEquals(0.28, minOf(ab, ac, bc) / (ab + ac + bc), 0.003)
        assertTrue(FaiSector.sectors(a, XcPoint(1, 46.0, 7.01)).isEmpty()) // under 3 km
    }

    private fun line(from: DoubleArray, to: DoubleArray, t0: Long, n: Int) =
        (0 until n).map { XcPoint(t0 + it * 10_000L, from[0] + (to[0] - from[0]) * it / n, from[1] + (to[1] - from[1]) * it / n) }

    @Test fun theLegIsTheLongestStretchFlown() {
        val out = line(doubleArrayOf(46.0, 7.0), doubleArrayOf(46.0, 7.2), 0, 100)
        val leg = FaiSector.baseLeg(out)!!
        assertEquals(7.0, leg.first.lon, 0.003); assertEquals(7.2, leg.second.lon, 0.003)
        assertNull(FaiSector.baseLeg(out.take(10))) // 1.5 km
        val live = XcScorer.live(out)
        assertNotNull(live.leg)
        assertNull(live.open)
    }

    @Test fun anOpenTriangleGivesTheCircleToCloseIt() {
        // Two sides and a third of the last side of a triangle with 20 km sides: FAI in shape, far from closed.
        val a = doubleArrayOf(46.0, 7.0); val b = doubleArrayOf(46.0, 7.26); val c = doubleArrayOf(46.156, 7.13)
        val back = doubleArrayOf(c[0] + (a[0] - c[0]) / 3, c[1] + (a[1] - c[1]) / 3)
        val track = line(a, b, 0, 80) + line(b, c, 800_000, 80) + line(c, back, 1_600_000, 30)
        val live = XcScorer.live(track)
        val open = live.open!!
        assertEquals(3, open.corners.size)
        assertEquals(46.0, open.closeAt.lat, 0.01); assertEquals(7.0, open.closeAt.lon, 0.02) // back at the start
        val perim = live.openFaiKm!! * 1000
        assertEquals(0.2 * perim, open.closeM, 1.0)
        assertEquals(0.05 * perim, open.bonusM, 1.0)
        assertTrue("perimeter $perim", perim in 55_000.0..62_000.0)
        // The distance left is the way to the edge of the closing circle.
        val toStart = XcRules.distM(track.last().lat, track.last().lon, open.closeAt.lat, open.closeAt.lon)
        assertEquals(toStart - open.closeM, live.closeKm!! * 1000, 300.0)
    }
}
