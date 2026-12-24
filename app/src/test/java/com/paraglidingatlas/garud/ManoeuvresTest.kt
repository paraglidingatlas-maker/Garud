package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AccelPeak
import com.paraglidingatlas.garud.data.AccelPeaks
import com.paraglidingatlas.garud.data.Backup
import com.paraglidingatlas.garud.data.CollapseConfidence
import com.paraglidingatlas.garud.data.Collapses
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.DemoMotion
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightManoeuvres
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.data.LoggedManoeuvre
import com.paraglidingatlas.garud.data.ManoeuvreJson
import com.paraglidingatlas.garud.data.ManoeuvreStore
import com.paraglidingatlas.garud.data.ManoeuvreTag
import com.paraglidingatlas.garud.data.ManoeuvreType
import com.paraglidingatlas.garud.data.Manoeuvres
import com.paraglidingatlas.garud.data.Motion
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.SivLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class ManoeuvresTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** One second of an invented flight: heading change this second, speed, climb, g range and pulse. */
    private data class Sec(val turn: Double = 0.0, val speed: Double = 10.0, val vario: Double = -1.1,
                           val hi: Double = 1.05, val lo: Double = 0.95, val hr: Int? = 100)

    private val t0 = 1_766_400_000_000L

    /** Builds samples (moving along the heading) and accelerometer peaks from [secs]. */
    private fun fly(secs: List<Sec>, withAccel: Boolean = true, withMin: Boolean = true): Pair<List<Sample>, List<AccelPeak>> {
        var lat = 0.67; var lon = 35.5; var alt = 2500.0; var h = 90.0
        val s = ArrayList<Sample>(); val a = ArrayList<AccelPeak>()
        secs.forEachIndexed { i, x ->
            h += x.turn
            lat += cos(Math.toRadians(h)) * x.speed / 111_320.0
            lon += sin(Math.toRadians(h)) * x.speed / (111_320.0 * cos(Math.toRadians(lat)))
            alt += x.vario
            val t = t0 + i * 1000L
            s += Sample(t, lat, lon, alt, alt, x.speed.toFloat(), x.vario.toFloat(), x.hr)
            if (withAccel) a += AccelPeak(t, x.hi.toFloat(), if (withMin) x.lo.toFloat() else Float.NaN)
        }
        return s to a
    }

    private fun glide(n: Int, rnd: Random? = null) = List(n) {
        if (rnd == null) Sec() else Sec(turn = (rnd.nextDouble() - 0.5) * 3, vario = -1.1 + (rnd.nextDouble() - 0.5) * 0.4)
    }

    private fun spiral(n: Int) = List(n) { Sec(turn = 90.0, speed = 16.0, vario = -13.0, hi = 2.6, lo = 2.2, hr = 130) }

    private fun motion(secs: List<Sec>, withAccel: Boolean = true, withMin: Boolean = true): Motion {
        val (s, a) = fly(secs, withAccel, withMin)
        return Motion.of(s, a)
    }

    // ---------- suggestions ----------

    @Test
    fun spiralDiveIsSuggested() {
        val m = motion(glide(60) + spiral(15) + glide(60))
        val sg = Manoeuvres.suggest(m)
        assertEquals(listOf(ManoeuvreType.SPIRAL), sg.map { it.type })
        assertEquals(15_000.0, (sg[0].endMs - sg[0].startMs).toDouble(), 2_000.0)
        assertTrue(sg[0].why, sg[0].why.contains("g"))
    }

    @Test
    fun shortOrLowGSpiralIsNotSuggested() {
        assertTrue(Manoeuvres.suggest(motion(glide(60) + spiral(7) + glide(60))).isEmpty())
        // Steep sink and turning but no raised g: not a spiral.
        val lowG = List(15) { Sec(turn = 90.0, speed = 16.0, vario = -13.0, hi = 1.1, lo = 0.9) }
        assertTrue(Manoeuvres.suggest(motion(glide(60) + lowG + glide(60))).isEmpty())
    }

    @Test
    fun spiralWithoutAccelerometerSaysSo() {
        val sg = Manoeuvres.suggest(motion(glide(60) + spiral(15) + glide(60), withAccel = false))
        assertEquals(ManoeuvreType.SPIRAL, sg.single().type)
        assertTrue(sg[0].why.contains("g not recorded"))
    }

    @Test
    fun bigEarsAreSuggested() {
        val rnd = Random(4)
        val ears = List(30) { Sec(vario = -3.4 + (rnd.nextDouble() - 0.5) * 0.4, speed = 9.0) }
        val sg = Manoeuvres.suggest(motion(glide(60) + ears + glide(60)))
        assertEquals(listOf(ManoeuvreType.BIG_EARS), sg.map { it.type })
    }

    @Test
    fun bigEarsNeedStraightSteadyFlight() {
        val turning = List(30) { Sec(vario = -3.4, speed = 9.0, turn = 15.0) }
        assertTrue(Manoeuvres.suggest(motion(glide(60) + turning + glide(60))).isEmpty())
        val ragged = List(30) { i -> Sec(vario = if (i % 2 == 0) -2.0 else -5.6, speed = 9.0) }
        assertTrue(Manoeuvres.suggest(motion(glide(60) + ragged + glide(60))).isEmpty())
        val short = List(12) { Sec(vario = -3.4, speed = 9.0) }
        assertTrue(Manoeuvres.suggest(motion(glide(60) + short + glide(60))).isEmpty())
    }

    @Test
    fun reserveThrowIsSuggestedAfterASharpEvent() {
        val event = listOf(Sec(turn = 70.0, vario = -9.0, hi = 2.8, lo = 0.2), Sec(turn = 60.0, vario = -7.0, hi = 2.0, lo = 0.5))
        val down = List(60) { Sec(speed = 2.5, vario = -5.2, turn = 0.0, hi = 1.1, lo = 0.9) }
        val sg = Manoeuvres.suggest(motion(glide(60) + event + down))
        assertEquals(ManoeuvreType.RESERVE, sg.single().type)
        // The same descent with nothing sharp before it is not a reserve.
        assertTrue(Manoeuvres.suggest(motion(glide(60) + down)).isEmpty())
    }

    @Test
    fun openSuggestionsLeaveOutConfirmedAndRemoved() {
        val m = motion(glide(60) + spiral(15) + glide(200) + spiral(15) + glide(60))
        val sg = Manoeuvres.suggest(m)
        assertEquals(2, sg.size)
        val saved = FlightManoeuvres(tags = listOf(sg[0].toTag()), dismissed = setOf(sg[1].key))
        assertTrue(Manoeuvres.open(sg, saved).isEmpty())
        assertEquals(1, Manoeuvres.open(sg, FlightManoeuvres(tags = listOf(sg[0].toTag()))).size)
    }

    @Test
    fun runsAllowShortGaps() {
        val ok = BooleanArray(30) { it in 5..25 && it != 12 }
        assertEquals(listOf(5..25), Manoeuvres.runs(30, 10, gap = 1) { ok[it] })
        assertEquals(listOf(13..25), Manoeuvres.runs(30, 10, gap = 0) { ok[it] })
    }

    // ---------- numbers ----------

    @Test
    fun tagNumbersComeFromTheData() {
        val hrUp = List(15) { Sec(turn = 90.0, speed = 16.0, vario = -13.0, hi = 2.6, lo = 2.2, hr = 100 + it * 3) }
        val after = List(120) { Sec(hr = maxOf(100, 142 - it)) }
        val (s, a) = fly(glide(60) + hrUp + after)
        val m = Motion.of(s, a)
        val n = Manoeuvres.numbers(m, ManoeuvreTag(ManoeuvreType.SPIRAL, s[60].t, s[74].t))
        assertEquals(14, n.durationS)
        assertEquals(2.6, n.peakG!!, 1e-3)
        assertEquals(13.0, n.maxSinkMs!!, 1e-3)
        assertEquals(100, n.hrStart)
        assertEquals(142, n.hrPeak)
        // Back within 10 bpm (110) once the pulse falls to 110: index 107, 47 s from the start.
        assertEquals(47L, n.hrBackS)
        assertTrue(Manoeuvres.numbersLine(n).contains("back within 10 bpm after 47 s"))
    }

    @Test
    fun numbersWithoutPulseOrAccelerometer() {
        val (s, _) = fly(glide(30).map { it.copy(hr = null) })
        val n = Manoeuvres.numbers(Motion.of(s, emptyList()), s[5].t, s[15].t)
        assertNull(n.peakG); assertNull(n.hrStart); assertNull(n.hrBackS)
        assertFalse(Manoeuvres.numbersLine(n).contains("pulse"))
    }

    // ---------- 7.6 collapse-like moments ----------

    /** An unloading, a surge, a turn out and back, and a sink spike, on a straight glide. */
    private fun collapse() = listOf(
        Sec(vario = -4.5, hi = 1.1, lo = 0.25, hr = 100),
        Sec(turn = 45.0, vario = -3.5, hi = 1.9, lo = 0.6, hr = 108),
        Sec(turn = 45.0, vario = -2.5, hi = 1.4, lo = 0.8, hr = 116),
        Sec(turn = -45.0, vario = -1.5, hi = 1.2, lo = 0.9, hr = 120),
        Sec(turn = -45.0, vario = -1.2, hi = 1.1, lo = 0.9, hr = 122)
    )

    @Test
    fun aCollapseLikeMomentIsFound() {
        val (s, a) = fly(glide(60) + collapse() + glide(60).map { it.copy(hr = 118) })
        val r = Collapses.find(s, a)
        assertTrue(r.recorded)
        val m = r.moments.single()
        assertEquals(s[60].t, m.tMs)
        assertEquals(0.25, m.lowestG, 1e-3)
        assertTrue(m.surge); assertTrue(m.turn); assertFalse(m.circling)
        assertEquals(CollapseConfidence.HIGH, m.confidence)
        assertEquals(5L, m.straightAgainS)
        assertEquals(22, m.hrRise)
        assertEquals("12:41: unloaded to 0.3 g, straight again in 5 s, pulse +22", Collapses.line(m, "12:41"))
    }

    @Test
    fun turbulenceIsNotACollapse() {
        val rnd = Random(9)
        val rough = List(300) {
            Sec(turn = (rnd.nextDouble() - 0.5) * 8, vario = -1.0 + (rnd.nextDouble() - 0.5) * 3,
                hi = 1.15 + rnd.nextDouble() * 0.3, lo = 0.6 + rnd.nextDouble() * 0.3)
        }
        assertTrue(Collapses.find(motion(rough)).moments.isEmpty())
        // A sharper bump that unloads but has no sink spike and no turn: not counted either.
        val bump = listOf(Sec(hi = 1.3, lo = 0.4), Sec(hi = 1.5, lo = 0.8))
        assertTrue(Collapses.find(motion(glide(60) + bump + glide(60))).moments.isEmpty())
    }

    @Test
    fun aSpiralIsNotACollapse() {
        assertTrue(Collapses.find(motion(glide(60) + spiral(20) + glide(60))).moments.isEmpty())
    }

    @Test
    fun whileCirclingOnlyLowConfidence() {
        val circling = List(60) { Sec(turn = 15.0, vario = 1.5, hi = 1.2, lo = 0.9) }
        val hit = listOf(Sec(turn = 15.0, vario = -1.5, hi = 1.0, lo = 0.3), Sec(turn = 15.0, vario = -0.5, hi = 1.9, lo = 0.8))
        val m = Collapses.find(motion(circling + hit + circling)).moments.single()
        assertTrue(m.circling); assertFalse(m.turn)
        assertEquals(CollapseConfidence.LOW, m.confidence)
    }

    @Test
    fun takeOffRunningIsNotACollapse() {
        val (s, a) = fly(List(30) { Sec(speed = 4.0, vario = if (it % 2 == 0) -3.0 else 0.5, hi = 2.0, lo = 0.3, turn = if (it % 3 == 0) 50.0 else -50.0) } + glide(60))
        assertTrue(Collapses.find(s, a, listOf(FlightEvent.TakeOff(s[25].t))).moments.isEmpty())
    }

    @Test
    fun missingMotionDataSaysNotRecorded() {
        val secs = glide(60) + collapse() + glide(60)
        val none = Collapses.find(motion(secs, withAccel = false))
        assertFalse(none.recorded)
        // A flight from before Wave 7: peaks but no lowest g.
        assertFalse(Collapses.find(motion(secs, withMin = false)).recorded)
        assertTrue(Collapses.NOT_RECORDED.startsWith("Not recorded on this flight"))
    }

    // ---------- motion data in the file ----------

    @Test
    fun accelerometerKeepsTheLowestGToo() {
        val a = AccelPeaks()
        a.add(10_100, 0f, 0f, 9.81f)
        a.add(10_400, 0f, 0f, 2.0f)
        a.add(10_700, 0f, 0f, 15f)
        val p = a.add(11_000, 0f, 0f, 9.81f)!!
        assertEquals(15 / 9.80665, p.g.toDouble(), 1e-4)
        assertEquals(2 / 9.80665, p.minG.toDouble(), 1e-4)
    }

    @Test
    fun accelFileReadsOldAndNewLines() {
        val read = FlightFiles.parseAccel(FlightFiles.ACCEL_HEADER + "1000,1.20\n2000,1.80,0.40\n" +
            FlightFiles.accelLine(AccelPeak(3000, 1.1f)) + FlightFiles.accelLine(AccelPeak(4000, 1.5f, 0.3f)))
        assertEquals(4, read.size)
        assertTrue(read[0].minG.isNaN())
        assertEquals(0.4f, read[1].minG, 1e-4f)
        assertTrue(read[2].minG.isNaN())
        assertEquals(0.3f, read[3].minG, 1e-4f)
        assertEquals("3000,1.10\n", FlightFiles.accelLine(AccelPeak(3000, 1.1f)))
    }

    // ---------- storage and the log ----------

    @Test
    fun manoeuvresSurviveJsonAndKeepUnknownTypes() {
        val m = FlightManoeuvres(
            tags = listOf(ManoeuvreTag(ManoeuvreType.OTHER, 5000, 9000, "Tail slide", found = false),
                ManoeuvreTag(ManoeuvreType.BIG_EARS, 1000, 21_000, found = true)),
            dismissed = setOf("spiral@100"), sivCourse = true
        )
        val back = ManoeuvreJson.decode(ManoeuvreJson.encode(m))
        assertEquals(m.tags.sortedBy { it.startMs }, back.tags)
        assertEquals(m.dismissed, back.dismissed)
        assertTrue(back.sivCourse)
        assertEquals("Tail slide", back.tags[1].title)

        val f = File(tmp.root, ManoeuvreStore.FILE)
        f.writeText("""{"version":2,"tags":[{"type":"helicopter","start_ms":7},{"type":"spiral","start_ms":10,"end_ms":20}]}""")
        val updated = ManoeuvreStore.update(f) { it.copy(sivCourse = true) }
        assertEquals(1, updated.tags.size)
        assertTrue(f.readText().contains("helicopter"))
        assertEquals(1, ManoeuvreStore.read(f).tags.size)
        // A damaged file reads as nothing logged.
        f.writeText("{not json")
        assertTrue(ManoeuvreStore.read(f).tags.isEmpty())
    }

    @Test
    fun allTagsAndTheSivLog() {
        fun summary(id: String, start: Long) = FlightSummary(id, start, 3600, 2000, 2f, 10f, null, null, null)
        val a = tmp.newFolder("20261201-100000"); val b = tmp.newFolder("20261210-100000"); val d = tmp.newFolder("demo-x")
        ManoeuvreStore.update(File(a, ManoeuvreStore.FILE)) {
            FlightManoeuvres(listOf(ManoeuvreTag(ManoeuvreType.SPIRAL, 1000, 2000), ManoeuvreTag(ManoeuvreType.BIG_EARS, 500, 900)), sivCourse = true)
        }
        ManoeuvreStore.update(File(b, ManoeuvreStore.FILE)) { FlightManoeuvres(listOf(ManoeuvreTag(ManoeuvreType.SPIRAL, 9000, 9500))) }
        ManoeuvreStore.update(File(d, ManoeuvreStore.FILE)) { FlightManoeuvres(listOf(ManoeuvreTag(ManoeuvreType.RESERVE, 1, 2))) }
        val flights = listOf(summary(a.name, 100), summary(b.name, 200), summary(d.name, 300), summary("20261211-100000", 400))
        val all: List<LoggedManoeuvre> = ManoeuvreStore.collect(flights) { File(tmp.root, "$it/${ManoeuvreStore.FILE}") }
        assertEquals(4, all.size)
        assertEquals(listOf(1L, 500L, 1000L, 9000L), all.map { it.tag.startMs })
        assertEquals(2, ManoeuvreStore.countsOf(all.filter { !it.sample })[ManoeuvreType.SPIRAL])

        val log = SivLog.of(all)
        assertFalse(log.samplesOnly)
        assertEquals(3, log.entries.size)
        assertEquals(2, log.flights)
        assertEquals(1, log.sivFlights)
        assertEquals(ManoeuvreType.SPIRAL, log.byType.first().type)
        assertEquals(9000L, log.byType.first().lastMs)
        assertEquals(b.name, log.byFlight.first().flightId)
        assertTrue(SivLog.of(all.filter { it.sample }).samplesOnly)
    }

    @Test
    fun manoeuvreFileIsRestored() {
        assertNotNull(Backup.capFor(ManoeuvreStore.FILE))
    }

    @Test
    fun sampleFlightsShowCollapseLikeMomentsAndBigEars() {
        val (built, _) = DemoFlights.build(seed = 11, startMs = t0, plannedS = 6000)
        val (s, a) = DemoMotion.invent(built, 11, collapses = 1, bigEars = true)
        assertEquals(built.size, s.size)
        assertEquals(s.size, a.size)
        val r = Collapses.find(s, a, com.paraglidingatlas.garud.data.EventDetector.run(s))
        assertTrue(r.recorded)
        assertTrue("found ${r.moments.size}", r.moments.isNotEmpty())
        assertTrue(Manoeuvres.suggest(Motion.of(s, a)).any { it.type == ManoeuvreType.BIG_EARS })

        val (built2, _) = DemoFlights.build(seed = 37, startMs = t0, plannedS = 8100)
        val (s2, a2) = DemoMotion.invent(built2, 37, collapses = 2)
        assertEquals(2, Collapses.find(s2, a2, com.paraglidingatlas.garud.data.EventDetector.run(s2)).moments.size)
    }
}
