package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Budget
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.Igc
import com.paraglidingatlas.garud.data.IgcRead
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.XcEntry
import com.paraglidingatlas.garud.data.XcJson
import com.paraglidingatlas.garud.data.XcLive
import com.paraglidingatlas.garud.data.XcPoint
import com.paraglidingatlas.garud.data.XcResult
import com.paraglidingatlas.garud.data.XcSeasons
import com.paraglidingatlas.garud.data.XcRules
import com.paraglidingatlas.garud.data.XcScorer
import com.paraglidingatlas.garud.data.XcType
import com.paraglidingatlas.garud.data.DistUnit
import com.paraglidingatlas.garud.record.Announcer
import com.paraglidingatlas.garud.ui.Units
import com.paraglidingatlas.garud.ui.xcChipText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Wave 4, I4-score: the cross-country optimiser and the IGC reader. */
class XcScoreTest {

    private val t0 = 1_764_000_000_000L // 24 Nov 2025, 16:00 UTC
    private val lat0 = 46.0
    private val lon0 = 8.0
    private val mLat = 111_195.0
    private val mLon = 111_195.0 * cos(Math.toRadians(lat0))

    private fun at(eastKm: Double, northKm: Double) = doubleArrayOf(lat0 + northKm * 1000 / mLat, lon0 + eastKm * 1000 / mLon)

    /** A 1 Hz track at about 10 m/s through the corners given (km east and north of the origin). */
    private fun path(vararg km: Pair<Double, Double>, speed: Double = 10.0): List<XcPoint> {
        val out = ArrayList<XcPoint>()
        var t = t0
        val pts = km.map { at(it.first, it.second) }
        out += XcPoint(t, pts[0][0], pts[0][1])
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]
            val d = XcRules.distM(a[0], a[1], b[0], b[1])
            val steps = max(1, (d / speed).toInt())
            for (s in 1..steps) {
                val f = s.toDouble() / steps
                t += 1000
                out += XcPoint(t, a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f)
            }
        }
        return out
    }

    private fun d(a: XcPoint, b: XcPoint) = XcRules.distM(a.lat, a.lon, b.lat, b.lon)

    // ---------- brute force ----------

    private class Brute(val free: Double, val flat: Double, val fai: Double)

    /** Every choice of points, scored by the rules directly. Points (score), not km. */
    private fun brute(p: List<XcPoint>): Brute {
        val n = p.size
        val dm = Array(n) { i -> DoubleArray(n) { j -> d(p[i], p[j]) } }
        // Free: start, three turnpoints, finish in time order (repeats allowed), 4 legs.
        var free = 0.0
        for (a in 0 until n) for (b in a until n) for (c in b until n) {
            var bestStart = 0.0
            for (s in 0..a) bestStart = max(bestStart, dm[s][a])
            var bestEnd = 0.0
            for (f in c until n) bestEnd = max(bestEnd, dm[c][f])
            free = max(free, bestStart + dm[a][b] + dm[b][c] + bestEnd)
        }
        // Triangles: TP1 < TP2 < TP3, start <= TP1, finish >= TP3, the closest such pair.
        var flat = 0.0; var fai = 0.0
        for (a in 0 until n) for (c in a + 2 until n) {
            var gap = Double.MAX_VALUE
            for (s in 0..a) for (f in c until n) gap = min(gap, dm[s][f])
            for (b in a + 1 until c) {
                val per = dm[a][b] + dm[b][c] + dm[c][a]
                if (per <= 0 || gap > XcRules.MAX_CLOSING * per) continue
                flat = max(flat, (per - gap) * XcRules.factor(XcType.FLAT, gap, per))
                if (min(dm[a][b], min(dm[b][c], dm[c][a])) >= XcRules.FAI_MIN_SIDE * per) fai = max(fai, (per - gap) * XcRules.factor(XcType.FAI, gap, per))
            }
        }
        return Brute(free / 1000, flat / 1000, fai / 1000)
    }

    private fun randomTrack(seed: Int, n: Int, closeBack: Boolean): List<XcPoint> {
        val r = Random(seed)
        var e = 0.0; var nn = 0.0
        val out = ArrayList<XcPoint>()
        for (i in 0 until n) {
            if (closeBack && i > n * 2 / 3) { e *= 0.7; nn *= 0.7; e += r.nextDouble(-0.3, 0.3); nn += r.nextDouble(-0.3, 0.3) }
            else { e += r.nextDouble(-3.0, 3.0); nn += r.nextDouble(-3.0, 3.0) }
            val p = at(e, nn)
            out += XcPoint(t0 + i * 60_000L, p[0], p[1])
        }
        return out
    }

    @Test fun optimiserEqualsBruteForceOnSmallTracks() {
        for (seed in 1..12) {
            val n = 26 + seed % 3 * 7 // 26 to 40 points
            val tr = randomTrack(seed, n, closeBack = seed % 2 == 0)
            val b = brute(tr)
            for (budget in Budget.entries) {
                val s = XcScorer.score(tr, budget)
                val msg = "seed $seed, $budget"
                assertEquals("$msg free", b.free, s.free?.points ?: 0.0, 1e-9)
                assertEquals("$msg flat", b.flat, s.flat?.points ?: 0.0, 1e-9)
                assertEquals("$msg fai", b.fai, s.fai?.points ?: 0.0, 1e-9)
                assertEquals(msg, maxOf(b.free, b.flat, b.fai), s.best?.points ?: 0.0, 1e-9)
            }
        }
    }

    // ---------- synthetic flights with a known answer ----------

    /** Equilateral-ish FAI triangle of 10 km sides from (0,0), back to 1 km short of the start. */
    private fun faiTriangle() = path(0.0 to 0.0, 10.0 to 0.0, 5.0 to 8.66, 0.0 to 1.0)
    /** A long thin triangle (sides about 10, 10 and 4 km) that fails the 28% rule, closed to 0.5 km. */
    private fun flatTriangle() = path(0.0 to 0.0, 9.8 to 2.0, 0.0 to 4.0, 0.5 to 0.0)
    private fun outAndReturn() = path(0.0 to 0.0, 15.0 to 0.0, 0.0 to 0.0)
    private fun straight() = path(0.0 to 0.0, 20.0 to 0.0)
    private fun zigzag() = path(0.0 to 0.0, 4.0 to 3.0, 8.0 to 0.0, 12.0 to 3.0, 16.0 to 0.0, 20.0 to 3.0)

    private fun corner(t: List<XcPoint>, e: Double, n: Double): XcPoint { val p = at(e, n); return XcPoint(0, p[0], p[1]) }

    @Test fun faiTriangleWithOneKmGap() {
        val tr = faiTriangle()
        val s = XcScorer.score(tr)
        val a = corner(tr, 0.0, 0.0); val b = corner(tr, 10.0, 0.0); val c = corner(tr, 5.0, 8.66); val f = corner(tr, 0.0, 1.0)
        val per = d(a, b) + d(b, c) + d(c, a)
        val gap = d(a, f)
        assertEquals(XcType.FAI, s.best?.type)
        assertEquals(per / 1000, s.fai!!.km, 0.002)
        assertEquals(gap / 1000, s.fai!!.closingKm!!, 0.002)
        // A gap of 1 km in 30: under 5%, so a closed FAI triangle at 1.6.
        assertTrue(s.fai!!.closed)
        assertEquals((per - gap) / 1000 * 1.6, s.fai!!.points, 0.005)
        assertEquals(3, s.fai!!.turnpoints.size)
        // Free: start at the first corner, the other two corners, finish.
        assertEquals((d(a, b) + d(b, c) + d(c, f)) / 1000, s.free!!.points, 0.002)
    }

    @Test fun flatTriangleFailsTheFaiRule() {
        val s = XcScorer.score(flatTriangle())
        val a = corner(listOf(), 0.0, 0.0); val b = corner(listOf(), 9.8, 2.0); val c = corner(listOf(), 0.0, 4.0); val f = corner(listOf(), 0.5, 0.0)
        val per = d(a, b) + d(b, c) + d(c, a)
        assertTrue(min(d(a, b), min(d(b, c), d(c, a))) < 0.28 * per)
        assertEquals(XcType.FLAT, s.best?.type)
        // The gap of 0.5 km is under 5% of the perimeter: a closed flat triangle at 1.4.
        assertEquals((per - d(a, f)) / 1000 * 1.4, s.flat!!.points, 0.01)
        assertTrue((s.fai?.points ?: 0.0) < s.flat!!.points)
    }

    @Test fun outAndReturnScoresAsAFlatTriangle() {
        val s = XcScorer.score(outAndReturn())
        val far = d(corner(listOf(), 0.0, 0.0), corner(listOf(), 15.0, 0.0)) / 1000
        assertEquals(2 * far, s.free!!.points, 0.002)
        // XContest has no out-and-return type: it counts as a flat triangle with a side of nearly nothing.
        assertEquals(XcType.FLAT, s.best?.type)
        assertEquals(2 * far * 1.4, s.flat!!.points, 0.005) // closed: 1.4
        assertNull(s.fai)
    }

    @Test fun straightLineIsFreeOnly() {
        val s = XcScorer.score(straight())
        val len = d(corner(listOf(), 0.0, 0.0), corner(listOf(), 20.0, 0.0)) / 1000
        assertEquals(XcType.FREE, s.best?.type)
        assertEquals(len, s.free!!.points, 0.002)
        assertNull(s.flat); assertNull(s.fai)
        // Fewer turnpoints than three are fine: only the two ends are left once repeats are dropped.
        assertTrue(s.free!!.turnpoints.size <= 5)
    }

    @Test fun zigzagUsesTheBestCorners() {
        val corners = listOf(0.0 to 0.0, 4.0 to 3.0, 8.0 to 0.0, 12.0 to 3.0, 16.0 to 0.0, 20.0 to 3.0).map { corner(listOf(), it.first, it.second) }
        // The best of five corners in order: on straight legs the sum of distances is largest at a corner.
        var best = 0.0
        val n = corners.size
        for (a in 0 until n) for (b in a until n) for (c in b until n) for (e in c until n) for (f in e until n)
            best = max(best, d(corners[a], corners[b]) + d(corners[b], corners[c]) + d(corners[c], corners[e]) + d(corners[e], corners[f]))
        val s = XcScorer.score(zigzag())
        assertEquals(best / 1000, s.free!!.points, 0.002)
        assertEquals(XcType.FREE, s.best?.type)
    }

    // ---------- reference: igc-xc-score ----------

    /**
     * Reference numbers from igc-xc-score 1.8.0 (npm, LGPL, by Momtchil Momtchev), run once with node in the build box on
     * 24 Dec 2026, outside the app: the IGC files below were written by [dumpReferenceFiles] (Igc.write, then read back
     * here with IgcRead so both score the same rounded points), and scored with its "XContest" rules limited to the three
     * types Garud uses (free flight, flat triangle, FAI triangle; its "closed" 5% variants left out), with no time
     * limit (bar one, noted), so its answers are optimal. Chat 25 (31 Dec 2026): the closed variants are real XContest
     * rules and are in Garud now (rules version 3). The three triangles below all close within 5%, so their scores are
     * the same route at the closed factor (1.4 became 1.6, 1.2 became 1.4); the closed rules themselves were checked
     * against igc-xc-score's full XContest set on the owner's 367 real flights (docs/research/library-run.md). Each entry: file, igc-xc-score's best type, its distance in km
     * (route: free start to finish, triangle perimeter) and its score. The node script, in short:
     *
     *     rules = scoringRules.XContest.filter(r => ['Free Flight', 'Free Triangle', 'FAI Triangle'].includes(r.name))
     *     flight = IGCParser.parse(text, { lenient: true }); it = solver(flight, rules); run it.next() until done
     *
     * Both measure on the WGS84 ellipsoid with the FCC formula (rules version 2; version 1 used the FAI sphere and was
     * up to 0.6% off). igc-xc-score rounds to 0.01 km; Garud agrees within 0.02% on every flight (about 10 m on 70 km),
     * and the test holds it to 0.05%.
     */
    private data class Ref(val name: String, val type: XcType, val km: Double, val points: Double)

    private val refs = listOf(
        Ref("fai-triangle", XcType.FAI, 30.03, 46.45),
        Ref("flat-triangle", XcType.FLAT, 24.05, 32.97),
        Ref("out-and-return", XcType.FLAT, 30.09, 42.13),
        // igc-xc-score stopped after 150 s on this one (its known slow case, a straight line) without proving it optimal;
        // the answer of a straight line is its two ends, 20.057 km on the ellipsoid (FCC), so that is the reference here.
        Ref("straight", XcType.FREE, 20.057, 20.057),
        Ref("zigzag", XcType.FREE, 23.05, 23.05),
        Ref("demo-11", XcType.FREE, 70.02, 70.02),
        Ref("demo-23", XcType.FREE, 45.53, 45.53),
        Ref("demo-37", XcType.FREE, 93.02, 93.02)
    )

    private fun referenceFlights(): List<Pair<String, List<Sample>>> {
        fun samples(p: List<XcPoint>) = p.mapIndexed { i, q -> Sample(q.t, q.lat, q.lon, 1500.0 + (i % 300), 1490.0 + (i % 300), 10f, 0f, null) }
        val demos = listOf(Triple(6000, 11L, "demo-11"), Triple(3300, 23L, "demo-23"), Triple(8100, 37L, "demo-37")).map { (sec, seed, name) ->
            name to DemoFlights.build(seed, t0, sec).first
        }
        return listOf(
            "fai-triangle" to samples(faiTriangle()), "flat-triangle" to samples(flatTriangle()),
            "out-and-return" to samples(outAndReturn()), "straight" to samples(straight()), "zigzag" to samples(zigzag())
        ) + demos
    }

    /** Writes the reference IGC files when XC_DUMP_DIR is set; does nothing in a normal run. */
    @Test fun dumpReferenceFiles() {
        val dir = System.getenv("XC_DUMP_DIR") ?: return
        File(dir).mkdirs()
        for ((name, s) in referenceFlights()) {
            val text = Igc.write(s)
            File(dir, "$name.igc").writeText(text)
            val r = XcScorer.score(IgcRead.points(text))
            println("XC ref $name: best ${r.best?.type} ${r.best?.km} ${r.best?.points} | free ${r.free?.points} | flat ${r.flat?.km} ${r.flat?.points} | fai ${r.fai?.km} ${r.fai?.points}")
        }
    }

    @Test fun referenceAgreesWithinFiveHundredthsOfAPercent() {
        val flights = referenceFlights().toMap()
        for (r in refs) {
            val pts = IgcRead.points(Igc.write(flights.getValue(r.name)))
            val s = XcScorer.score(pts)
            val best = s.best!!
            assertEquals(r.name, r.type, best.type)
            val gap = abs(best.km - r.km) / r.km
            assertTrue("${r.name}: Garud ${best.km} km, igc-xc-score ${r.km} km", gap <= 0.0005)
            assertTrue("${r.name}: Garud ${best.points}, igc-xc-score ${r.points}", abs(best.points - r.points) / r.points <= 0.0005)
        }
    }

    // ---------- live ----------

    /** A plausible 4-hour flight at 1 Hz: climbs in drifting circles, glides between, round a big loop. */
    private fun longFlight(seconds: Int = 4 * 3600): List<XcPoint> {
        val r = Random(7)
        val out = ArrayList<XcPoint>(seconds)
        var e = 0.0; var n = 0.0; var heading = 0.0; var course = 0.3
        var t = 0
        while (t < seconds) {
            // Circle for 2 to 5 minutes, drifting with the wind.
            val circle = 120 + r.nextInt(180)
            for (i in 0 until circle) {
                if (t >= seconds) break
                heading += 0.2
                e += 7 * sin(heading) + 1.5; n += 7 * cos(heading)
                val p = at(e / 1000, n / 1000); out += XcPoint(t0 + t * 1000L, p[0], p[1]); t++
            }
            // Glide 3 to 6 km, the course turning slowly round a loop.
            course += 0.35 + r.nextDouble(-0.2, 0.2)
            val glide = 300 + r.nextInt(300)
            for (i in 0 until glide) {
                if (t >= seconds) break
                e += 11 * sin(course); n += 11 * cos(course)
                val p = at(e / 1000, n / 1000); out += XcPoint(t0 + t * 1000L, p[0], p[1]); t++
            }
        }
        return out
    }

    @Test fun liveBudgetIsFastOnAFourHourTrack() {
        val tr = longFlight()
        assertEquals(14_400, tr.size)
        XcScorer.live(tr) // warm up the JIT
        var best = Long.MAX_VALUE
        repeat(3) {
            val a = System.nanoTime()
            val l = XcScorer.live(tr)
            best = min(best, (System.nanoTime() - a) / 1_000_000)
            assertNotNull(l.best)
        }
        println("XC live, 14,400 points: $best ms")
        assertTrue("live scoring took $best ms", best < 150)
        val a = System.nanoTime()
        val full = XcScorer.score(tr, Budget.DEBRIEF)
        val ms = (System.nanoTime() - a) / 1_000_000
        println("XC debrief, 14,400 points: $ms ms, ${full.best}")
        assertTrue("debrief scoring took $ms ms", ms < 2000)
        // The live answer is close to the full one.
        val live = XcScorer.live(tr).best!!
        assertTrue(live.points >= full.best!!.points * 0.97)
        assertTrue(live.points <= full.best!!.points + 1e-6)
    }

    @Test fun liveSaysHowFarToCloseAnOpenFaiTriangle() {
        // Two sides of a big FAI triangle flown; the glider is on the third side, 6 km from the start.
        val tr = path(0.0 to 0.0, 10.0 to 0.0, 5.0 to 8.66, 3.0 to 5.2)
        val l = XcScorer.live(tr)
        assertNotNull(l.closeKm)
        assertTrue(l.openFaiKm!! > 20)
        val left = d(tr.first(), tr.last()) / 1000
        assertEquals(left - 0.2 * l.openFaiKm!!, l.closeKm!!, 0.3)
        // Once it is closed there is nothing left to close.
        assertNull(XcScorer.live(faiTriangle()).closeKm)
    }

    @Test fun tooShortTracksScoreNothing() {
        assertNull(XcScorer.score(emptyList()).best)
        assertNull(XcScorer.score(listOf(XcPoint(t0, 46.0, 8.0))).best)
        assertNull(XcScorer.score(List(10) { XcPoint(t0 + it * 1000L, 46.0, 8.0) }).best)
    }

    @Test fun thinningDropsPointsNearTheLastKept() {
        val tr = path(0.0 to 0.0, 1.0 to 0.0) // 100 points 10 m apart
        val th = XcScorer.thin(tr)
        assertEquals(0, th.first())
        for (i in 1 until th.size) assertTrue(d(tr[th[i - 1]], tr[th[i]]) > 50.0)
        assertTrue(th.size in 15..21)
    }

    // ---------- IGC reader ----------

    @Test fun igcRoundTrip() {
        val s = listOf(
            Sample(t0, 0.6705, 35.516, 2350.0, 2340.0, 0f, 0f, null),
            Sample(t0 + 1000, -33.85, -70.25, 1234.0, null, 0f, 0f, null),
            Sample(t0 + 2000, 46.5, 7.99999, -12.0, -20.0, 0f, 0f, null)
        )
        val back = IgcRead.samples(Igc.write(s))
        assertEquals(3, back.size)
        for (i in s.indices) {
            assertEquals(s[i].t, back[i].t)
            assertEquals(s[i].lat, back[i].lat, 1e-5)
            assertEquals(s[i].lon, back[i].lon, 1e-5)
            assertEquals(s[i].gpsAlt, back[i].gpsAlt, 0.5)
            // Igc.write puts the GPS height in the pressure column when there is no barometer.
            assertEquals(s[i].baroAlt ?: s[i].gpsAlt, back[i].baroAlt!!, 0.5)
        }
    }

    @Test fun igcReaderToleratesOtherRecordsAndMidnight() {
        val text = """
            AXXX123 Some logger
            HFDTEDATE:311226,01
            HFPLTPILOTINCHARGE:Test
            I023638FXA3940SIU
            LXXX a comment
            B2359584612345N00759876EA0123401300
            E235959PEV
            B2359594612346N00759877EA0123501301
            B0000004612347N00759878EA0123601302
            B000001461234XN00759878EA0123601302
            B0000024612348N00759879EV0123601302
            B00000346
            G1234567890
        """.trimIndent().replace("\n", "\r\n")
        val s = IgcRead.samples(text)
        assertEquals(3, s.size)
        val midnight = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(2026, 11, 31) }.timeInMillis
        assertEquals(midnight + (23 * 3600 + 59 * 60 + 58) * 1000L, s[0].t)
        assertEquals(midnight + 86_400_000L, s[2].t) // past midnight: the next day
        assertEquals(46 + 12.345 / 60, s[0].lat, 1e-9)
        assertEquals(7 + 59.876 / 60, s[0].lon, 1e-9)
        assertEquals(1300.0, s[0].gpsAlt, 0.0)
        assertEquals(1234.0, s[0].baroAlt!!, 0.0)
        // The fix marked V is kept only on request.
        assertEquals(4, IgcRead.samples(text, includeInvalid = true).size)
        // The old date form.
        assertEquals(midnight, IgcRead.samples("HFDTE311226\nB0000004612347N00759878EA0123601302").first().t)
    }

    // ---------- cache, season, words ----------

    @Test fun cachedScoreRoundTripsAndOldRulesAreIgnored() {
        val sc = XcScorer.score(faiTriangle())
        val text = XcJson.toJson(sc).toString()
        assertEquals(sc, XcJson.fromJson(text))
        val old = org.json.JSONObject(text).put("version", XcRules.VERSION - 1).toString()
        assertNull(XcJson.fromJson(old))
        assertNull(XcJson.fromJson("not json"))
    }

    private fun res(points: Double) = XcResult(XcType.FREE, points, points, emptyList(), null, null, null)

    @Test fun seasonIsTheBestSixRealFlightsOfTheLastYear() {
        val now = t0
        val day = 86_400_000L
        val e = listOf(
            XcEntry("a", now - 1 * day, res(10.0)), XcEntry("b", now - 2 * day, res(20.0)), XcEntry("c", now - 3 * day, res(30.0)),
            XcEntry("d", now - 4 * day, res(40.0)), XcEntry("e", now - 5 * day, res(50.0)), XcEntry("f", now - 6 * day, res(60.0)),
            XcEntry("g", now - 7 * day, res(5.0)),
            XcEntry("old", now - 400 * day, res(500.0)), XcEntry(DemoFlights.PREFIX + "x", now - day, res(900.0)),
            XcEntry("none", now - day, null)
        )
        val s = XcSeasons.of(e, now)
        assertEquals(210.0, s.points, 1e-9)
        assertEquals(6, s.counted.size)
        assertEquals("f", s.best!!.id)
        assertEquals(7, s.scored)
        assertNull(XcSeasons.of(emptyList(), now).best)
    }

    @Test fun wordsForTheChipAndTheVoice() {
        val km = Units()
        val fai = XcResult(XcType.FAI, 31.24, 40.0, emptyList(), null, null, 1.0)
        assertEquals("XC 31.2 km FAI", xcChipText(XcLive(fai), km))
        assertEquals("XC 23.4 km free", xcChipText(XcLive(res(23.4)), km))
        assertEquals("FAI 40.0 km, close 2.1 km", xcChipText(XcLive(res(23.4), 40.0, 2.1), km))
        assertNull(xcChipText(null, km))
        assertEquals("Score 23 kilometres", Announcer.scoreWords(km, res(23.4)))
        assertEquals("Score 31 kilometres FAI triangle", Announcer.scoreWords(km, fai))
        assertEquals("Score 19 miles", Announcer.scoreWords(Units(distUnit = DistUnit.MI), res(31.0)))
    }
}
