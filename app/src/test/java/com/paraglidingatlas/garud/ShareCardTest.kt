package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.CardRect
import com.paraglidingatlas.garud.data.Igc
import com.paraglidingatlas.garud.data.IgcCheck
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.ShareCard
import com.paraglidingatlas.garud.data.ShareCardFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos

class ShareCardTest {

    private val t0 = 1_766_570_000_000L // 24 Dec 2025, 09:53:20 UTC

    private fun samples(n: Int, stepS: Long = 1) = (0 until n).map {
        Sample(t0 + it * stepS * 1000, -0.67 + it * 1e-5, 35.51 + it * 2e-5, 2000.0 + it, null, 9f, 0.5f, null)
    }

    @Test
    fun ourOwnIgcPasses() {
        val r = IgcCheck.check(Igc.write(samples(120)))
        assertTrue(r.problems.toString(), r.ok)
        assertTrue(r.warnings.isEmpty())
        assertEquals(120, r.fixes)
    }

    @Test
    fun missingHeaderAndDateAndFixes() {
        val r = IgcCheck.check("HFPLTPILOTINCHARGE:Me\r\n")
        assertFalse(r.ok)
        assertTrue(r.problems.any { "A record" in it })
        assertTrue(r.problems.any { "HFDTE" in it })
        assertTrue(r.problems.any { "no readable track points" in it })
        assertFalse(IgcCheck.check("").ok)
        assertFalse(IgcCheck.check("AXGD\r\nHFDTE321326\r\n" + Igc.bRecord(samples(1)[0])).ok) // day 32, month 13
        assertTrue(IgcCheck.check("AXGD\r\nHFDTEDATE:241226,01\r\n" + Igc.bRecord(samples(1)[0])).ok)
    }

    @Test
    fun badCoordinatesAreProblems() {
        val good = Igc.bRecord(samples(1)[0])
        val badLat = good.substring(0, 9) + "61000" + good.substring(14) // 61 minutes
        val badHem = good.substring(0, 14) + "X" + good.substring(15)
        val badLon = good.substring(0, 15) + "181" + good.substring(18)
        for (b in listOf(badLat, badHem, badLon, good.take(20))) {
            val r = IgcCheck.check("AXGD\r\nHFDTE241226\r\n$good\r\n$b\r\n")
            assertFalse(b, r.ok)
            assertTrue(r.problems.first(), r.problems.first().contains("line 4"))
        }
    }

    @Test
    fun outOfOrderIsAProblemAndMidnightIsNot() {
        val s = samples(3)
        val order = "AXGD\r\nHFDTE241226\r\n" + listOf(s[0], s[2], s[1]).joinToString("\r\n") { Igc.bRecord(it) }
        val r = IgcCheck.check(order)
        assertFalse(r.ok)
        assertTrue(r.problems.any { "out of time order" in it })
        val midnight = "AXGD\r\nHFDTE241226\r\nB2359590040200S03530600EA0200002000\r\nB0000010040200S03530600EA0200002000\r\n"
        assertTrue(IgcCheck.check(midnight).ok)
    }

    @Test
    fun gapsOverAMinuteAreWarnings() {
        val s = samples(10).toMutableList()
        s += s.last().copy(t = s.last().t + 200_000)
        val r = IgcCheck.check(Igc.write(s))
        assertTrue(r.ok)
        assertEquals(1, r.warnings.size)
        assertTrue(r.warnings[0], r.warnings[0].startsWith("Gap of 3 min 20 s"))
        assertTrue(IgcCheck.check(Igc.write(samples(5, stepS = 60))).warnings.isEmpty()) // exactly 60 s is fine
    }

    @Test
    fun layoutFitsBothSizes() {
        for (f in ShareCardFormat.entries) for (pulse in listOf(false, true)) {
            val l = ShareCard.layout(f, pulse)
            val all = listOfNotNull(l.header, l.title, l.track, l.hero, l.pulse) + l.stats
            all.forEach { assertTrue("$f $pulse $it", it.inside(f.width, f.height)) }
            // Top to bottom without overlap.
            assertTrue(l.header.bottom <= l.title.top && l.title.bottom <= l.track.top && l.track.bottom <= l.hero.top)
            l.pulse?.let { assertTrue(l.hero.bottom <= it.top) }
            assertTrue(l.stats.zipWithNext().all { (a, b) -> a.bottom <= b.top })
            assertTrue("track tall enough", l.track.height > 400)
        }
        assertTrue(ShareCard.layout(ShareCardFormat.STORY, false).track.height > ShareCard.layout(ShareCardFormat.POST, false).track.height)
    }

    @Test
    fun trackScalingKeepsShapeAndFitsTheBox() {
        // A 2 km east by 1 km north rectangle at 60° north.
        val lat = 60.0
        val dLat = 1000.0 / 110_540
        val dLon = 2000.0 / (111_320 * cos(Math.toRadians(lat)))
        val pts = listOf(doubleArrayOf(lat, 10.0), doubleArrayOf(lat, 10 + dLon), doubleArrayOf(lat + dLat, 10 + dLon), doubleArrayOf(lat + dLat, 10.0))
        val box = CardRect(100f, 200f, 800f, 800f)
        val fit = ShareCard.fitTrack(pts, box, 50f)
        val xs = (0 until fit.size).map { fit.xy[2 * it] }
        val ys = (0 until fit.size).map { fit.xy[2 * it + 1] }
        val w = xs.max() - xs.min(); val h = ys.max() - ys.min()
        assertEquals(2.0, (w / h).toDouble(), 0.02) // shape kept
        assertEquals(700f, w, 1f) // the long side fills the box less padding
        assertTrue(xs.all { it >= box.left + 49 && it <= box.right - 49 })
        assertTrue(ys.all { it >= box.top + 49 && it <= box.bottom - 49 })
        assertEquals(box.top + box.height / 2, (ys.max() + ys.min()) / 2, 1f) // centred
        assertTrue(ys[2] < ys[1]) // north is up
        assertEquals(2000.0 / 700, fit.metresPerPx, 0.05)
        // A single point does not divide by zero.
        val one = ShareCard.fitTrack(listOf(doubleArrayOf(0.0, 0.0)), box, 50f)
        assertEquals(500f, one.xy[0], 0.01f)
    }

    @Test
    fun scaleBarIsRoundAndShort() {
        val (v, px) = ShareCard.scaleBar(metresPerPx = 10.0, maxPx = 280f, unitM = 1000.0) // 2.8 km at most
        assertEquals(2.0, v, 1e-9)
        assertEquals(200f, px, 0.01f)
        assertEquals("2 km", ShareCard.scaleText(2.0, false))
        assertEquals("500 m", ShareCard.scaleText(0.5, false))
        assertEquals("0.5 mi", ShareCard.scaleText(0.5, true))
        val (small, _) = ShareCard.scaleBar(1.0, 280f, 1000.0)
        assertEquals(0.2, small, 1e-9)
    }

    @Test
    fun siteNameAndThinning() {
        val places = listOf(Place("Kerio View", -0.67, 35.52, 2300.0), Place("Far away", 10.0, 10.0, 0.0))
        assertEquals("Kerio View", ShareCard.siteName(-0.671, 35.519, places))
        assertEquals("0.67° S, 35.62° E", ShareCard.siteName(-0.671, 35.62, places)) // 11 km off: coordinates
        assertEquals("46.01° N, 7.75° W", ShareCard.siteName(46.0109, -7.7461, emptyList()))
        val many = (0 until 10_000).map { doubleArrayOf(it.toDouble(), 0.0) }
        val thin = ShareCard.thin(many, 1500)
        assertEquals(1500, thin.size)
        assertEquals(0.0, thin.first()[0], 0.0)
        assertEquals(9999.0, thin.last()[0], 0.0)
        assertEquals("2:05", ShareCard.airtime(7_500))
        assertTrue(abs(1) == 1)
    }
}
