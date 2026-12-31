package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightImport
import com.paraglidingatlas.garud.data.FlightKey
import com.paraglidingatlas.garud.data.FlightMeta
import com.paraglidingatlas.garud.data.Gear
import com.paraglidingatlas.garud.data.IgcCheck
import com.paraglidingatlas.garud.data.IgcPrepare
import kotlin.math.abs
import com.paraglidingatlas.garud.data.ImportOutcome
import com.paraglidingatlas.garud.data.ImportSource
import com.paraglidingatlas.garud.data.PreparedFlight
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.TimeSplit
import com.paraglidingatlas.garud.data.Wing
import com.paraglidingatlas.garud.data.XcScorer
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Calendar
import java.util.TimeZone

// Wave 5, R5
class FlightImportTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun bytes(name: String): ByteArray = javaClass.getResource("/igc/$name")!!.readBytes()

    private fun ok(name: String): PreparedFlight {
        val r = FlightImport.prepare(name, bytes(name))
        assertTrue("$name: $r", r is IgcPrepare.Ok)
        return (r as IgcPrepare.Ok).flight
    }

    private fun utc(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(y, mo - 1, d, h, mi, s) }.timeInMillis

    private val iota = Wing("Advance", "Iota 2", "26", Cert.EN_C, generic = false)

    private fun takeOff(p: PreparedFlight) = p.events.filterIsInstance<FlightEvent.TakeOff>().firstOrNull()

    private fun assertFlight(p: PreparedFlight, start: Long, landing: Boolean = true) {
        assertEquals(start, p.samples.first().t)
        assertTrue(p.samples.zipWithNext().all { (a, b) -> b.t > a.t })
        val to = takeOff(p)
        assertNotNull("take-off found", to)
        // Two minutes on the ground before the launch run.
        assertTrue("take-off near 120 s: ${(to!!.t - start) / 1000}", (to.t - start) in 60_000L..200_000L)
        assertTrue("a thermal", p.events.any { it is FlightEvent.ThermalEntered })
        if (landing) assertTrue("landing found", p.events.any { it is FlightEvent.Landing })
        assertTrue(p.samples.all { it.hr == null })
        // Speed from the positions: the glides are flown at about 10 m/s plus the wind.
        val fast = p.samples.maxOf { it.speed }
        assertTrue("speed $fast", fast in 7f..16f)
        assertTrue("climb ${p.samples.maxOf { it.vario }}", p.samples.maxOf { it.vario } > 1f)
        assertEquals(p.key.takeOffMs, to.t)
    }

    @Test
    fun xcTrackFileWithExtensionsAndLongDateForm() {
        val p = ok("xctrack_kerio.igc")
        assertEquals("Jane Kiprop", p.header.pilot)
        assertEquals("Advance Iota 2", p.header.glider)
        assertEquals("XCTracer,XCTrack", p.header.logger)
        assertFlight(p, utc(2025, 5, 17, 9, 30))
        // Pressure altitude is believable, so it is used for climb (38 m above the GPS height in this file).
        assertNotNull(p.samples.first().baroAlt)
        assertEquals(p.samples.first().gpsAlt + 38, p.samples.first().baroAlt!!, 0.5)
        assertEquals("20250517-093000", p.key.id)
        assertTrue("wind from circling", p.wind.isNotEmpty())
    }

    @Test
    fun seeYouNavigatorFile() {
        val p = ok("seeyou_navigator_bassano.igc")
        assertEquals("Marco Rossi", p.header.pilot)
        assertEquals("Ozone Rush 6", p.header.glider)
        assertFlight(p, utc(2024, 6, 8, 11, 5))
        assertEquals(45.79, p.samples.first().lat, 0.01)
    }

    @Test
    fun flymasterFileWithShortDateForm() {
        val p = ok("flymaster_annecy.igc")
        assertEquals("Claire Martin", p.header.pilot)
        assertEquals("GIN Bonanza 3", p.header.glider)
        assertFlight(p, utc(2024, 8, 21, 12, 40))
        assertNotNull(p.samples[500].baroAlt)
    }

    @Test
    fun flightOverMidnightUtcWithoutPressure() {
        val p = ok("midnight_queenstown.igc")
        assertFlight(p, utc(2025, 12, 31, 23, 50), landing = false)
        assertTrue("last fix on 1 January", p.samples.last().t > utc(2026, 1, 1, 0, 0))
        assertTrue("no barometer", p.samples.all { it.baroAlt == null })
        assertTrue("south and east", p.samples.first().lat < -44 && p.samples.first().lon > 168)
    }

    @Test
    fun invalidFixesAreLeftOut() {
        val b = bytes("invalid_fixes_valle.igc")
        val all = String(b, Charsets.ISO_8859_1).lines().count { it.startsWith("B") }
        val p = ok("invalid_fixes_valle.igc")
        assertEquals(all - 60, p.samples.size)
        assertEquals("Luis Garcia", p.header.pilot) // HFPLTPILOT: without "INCHARGE"
        assertEquals("", p.header.glider)
        assertTrue("west", p.samples.first().lon < -100)
        assertTrue(takeOff(p) != null)
        assertEquals(utc(2025, 1, 3, 19, 0), p.samples.first().t)
    }

    @Test
    fun brokenFilesSayWhy() {
        val broken = FlightImport.prepare("broken.igc", bytes("broken.igc"))
        assertTrue(broken is IgcPrepare.Bad)
        assertEquals("No valid track points.", (broken as IgcPrepare.Bad).reason)
        assertEquals("The file is empty.", (FlightImport.prepare("e.igc", ByteArray(0)) as IgcPrepare.Bad).reason)
        assertEquals("Not an IGC file.", (FlightImport.prepare("p.igc", byteArrayOf(0x50, 0x4b, 0x03, 0x04, 0, 0)) as IgcPrepare.Bad).reason)
        assertEquals("Not an IGC file.", (FlightImport.prepare("t.igc", "hello\nworld\n".toByteArray()) as IgcPrepare.Bad).reason)
        val noDate = String(bytes("flymaster_annecy.igc"), Charsets.ISO_8859_1).lines().filterNot { it.startsWith("HFDTE") }.joinToString("\r\n")
        assertEquals("No date line (HFDTE) in the file.", (FlightImport.prepare("n.igc", noDate.toByteArray()) as IgcPrepare.Bad).reason)
        val short = String(bytes("flymaster_annecy.igc"), Charsets.ISO_8859_1).lines().take(30).joinToString("\r\n")
        assertTrue((FlightImport.prepare("s.igc", short.toByteArray()) as IgcPrepare.Bad).reason.startsWith("Too short"))
    }

    @Test
    fun pressureAltitudeOnlyWhenBelievable() {
        fun s(i: Int, gps: Double, baro: Double?) = Sample(1_000L * i, 45.0, 6.0, gps, baro, 0f, 0f, null)
        val good = (0 until 100).map { s(it, 1000.0 + it, 1040.0 + it) }
        assertTrue(FlightImport.pressureOk(good))
        assertFalse("out of range", FlightImport.pressureOk((0 until 100).map { s(it, 1000.0, 15_000.0) }))
        assertFalse("far from GPS", FlightImport.pressureOk((0 until 100).map { s(it, 1000.0, 3000.0) }))
        assertFalse("a jump", FlightImport.pressureOk(good.mapIndexed { i, x -> if (i == 50) x.copy(baroAlt = 1500.0) else x }))
        assertFalse("mostly missing", FlightImport.pressureOk(good.mapIndexed { i, x -> if (i % 3 == 0) x.copy(baroAlt = null) else x }))
        // No GPS height in the file (zeros): the pressure altitude stands in for it.
        val noGps = FlightImport.derive((0 until 100).map { s(it, 0.0, 1040.0 + it) })
        assertEquals(1040.0, noGps.first().gpsAlt, 0.001)
        // Unbelievable pressure is dropped: climb then comes from GPS height.
        val bad = FlightImport.derive((0 until 100).map { s(it, 1000.0 + it, 15_000.0) })
        assertTrue(bad.all { it.baroAlt == null })
        assertTrue(bad.last().vario > 0.5f)
    }

    @Test
    fun repeatedFixesAreDropped() {
        fun s(t: Long) = Sample(t, 45.0, 6.0, 1000.0, null, 0f, 0f, null)
        assertEquals(listOf(0L, 1000L, 2000L), FlightImport.inOrder(listOf(s(0), s(1000), s(1000), s(500), s(2000))).map { it.t })
    }

    @Test
    fun importKeepsTheOriginalBytesAndReadsBack() {
        val root = tmp.newFolder("flights")
        val src = File(javaClass.getResource("/igc/xctrack_kerio.igc")!!.toURI())
        val items = FlightImport.run(listOf(ImportSource(src.name) { src.inputStream() }), root, tmp.newFolder("t"), iota, "0.1.40")
        assertEquals(1, items.size)
        val item = items.single()
        assertEquals(ImportOutcome.IMPORTED, item.outcome)
        assertTrue("Advance Iota 2 matches the wing", item.wingMatched)
        val dir = File(root, item.id!!)
        assertArrayEquals(src.readBytes(), File(dir, FlightFiles.IGC).readBytes())
        assertTrue(IgcCheck.check(File(dir, FlightFiles.IGC).readText()).ok)
        val f = FlightFiles.read(dir)!!
        assertEquals(item.id, f.summary.id)
        val m = f.meta!!
        assertEquals(FlightMeta.SOURCE_IMPORT, m.source)
        assertTrue(m.imported)
        assertEquals("xctrack_kerio.igc", m.sourceName)
        assertEquals("Advance Iota 2", m.sourceGlider)
        assertEquals(iota.name, m.wing!!.name)
        assertFalse(m.demo)
        assertEquals("0.1.40", m.app)
        assertTrue(f.events.any { it is FlightEvent.TakeOff })
        assertTrue(f.rr.isEmpty())
        assertNull(f.summary.avgHr)
        assertTrue(f.samples.size > 1500)
        assertTrue(f.summary.distanceKm > 5f)
        // Airtime for the gear log and stats works from the events.
        val air = Gear.airtimeS(f.events, f.summary.startMs + f.summary.durationS * 1000)!!
        assertTrue("airtime $air", air in 1200L..f.summary.durationS)
        // Time split and the cross-country score work on an imported flight.
        val split = TimeSplit.of(f)
        assertTrue(split.toString(), split.toString().isNotEmpty())
        val score = XcScorer.score(f.samples.map { com.paraglidingatlas.garud.data.XcPoint(it.t, it.lat, it.lon) })
        assertTrue((score.best?.km ?: 0.0) > 1.0)
        // No half-written folder left behind.
        assertEquals(listOf(item.id), root.list()!!.toList())
    }

    @Test
    fun aSecondImportFindsDuplicates() {
        val root = tmp.newFolder("flights")
        val names = listOf("xctrack_kerio.igc", "flymaster_annecy.igc", "broken.igc", "xctrack_kerio.igc")
        val sources = names.map { n -> ImportSource(n) { javaClass.getResourceAsStream("/igc/$n")!! } }
        val first = FlightImport.run(sources, root, tmp.newFolder("t1"), iota, "x")
        assertEquals(listOf(ImportOutcome.IMPORTED, ImportOutcome.IMPORTED, ImportOutcome.UNREADABLE, ImportOutcome.DUPLICATE), first.map { it.outcome })
        assertEquals(2, root.list()!!.size)
        val again = FlightImport.run(sources.take(2), root, tmp.newFolder("t2"), iota, "x")
        assertTrue(again.all { it.outcome == ImportOutcome.DUPLICATE })
        assertEquals(first[0].id, again[0].id)
        assertEquals(2, root.list()!!.size)
    }

    @Test
    fun sameTakeOffTimeAndPlaceIsADuplicate() {
        val k = FlightKey("a", 1_000_000L, 45.0, 6.0)
        assertNotNull(FlightImport.isDuplicate(FlightKey("b", 1_020_000L, 45.003, 6.0), listOf(k)))
        assertNull("40 s later", FlightImport.isDuplicate(FlightKey("b", 1_040_000L, 45.0, 6.0), listOf(k)))
        assertNull("2 km away", FlightImport.isDuplicate(FlightKey("b", 1_000_000L, 45.018, 6.0), listOf(k)))
        assertNotNull("same id", FlightImport.isDuplicate(FlightKey("a", 9_000_000L, 0.0, 0.0), listOf(k)))
    }

    @Test
    fun aGarudFlightOfTheSameTakeOffIsFound() {
        // The same flight recorded by Garud: started earlier, its own id, the same take-off.
        val root = tmp.newFolder("flights")
        val p = ok("seeyou_navigator_bassano.igc")
        val garud = p.samples.map { it.copy(t = it.t + 4_000) }
        FlightFiles.write(File(root, "20240608-110300"), "20240608-110300", garud, emptyList(),
            com.paraglidingatlas.garud.data.FlightExtras(events = p.events.map { if (it is FlightEvent.TakeOff) FlightEvent.TakeOff(it.t + 4_000) else it }))
        val known = FlightImport.known(root)
        assertEquals(1, known.size)
        assertEquals("20240608-110300", FlightImport.isDuplicate(p.key, known)?.id)
        val r = FlightImport.run(listOf(ImportSource("x.igc") { bytes("seeyou_navigator_bassano.igc").inputStream() }), root, tmp.newFolder("t"), iota, "x")
        assertEquals(ImportOutcome.DUPLICATE, r.single().outcome)
        assertEquals("20240608-110300", r.single().id)
    }

    @Test
    fun wingMatchingIsLoose() {
        assertTrue(FlightImport.wingMatches("ADVANCE IOTA2", iota))
        assertTrue(FlightImport.wingMatches("Iota 2 26", iota))
        assertTrue(FlightImport.wingMatches("advance iota-2 (blue)", iota))
        assertFalse(FlightImport.wingMatches("Advance Iota DLS", iota))
        assertFalse(FlightImport.wingMatches("Ozone Rush 6", iota))
        assertFalse(FlightImport.wingMatches("", iota))
        assertFalse("generic wing", FlightImport.wingMatches("Advance Iota 2", Wing()))
        // Wave 5 fix: the make alone never matches; the model matches as whole words and number groups.
        assertFalse("make alone", FlightImport.wingMatches("Ozone Rush 6", Wing("Ozone", "", "", generic = false)))
        assertTrue(FlightImport.wingMatches("Advance IOTA 2 26", iota))
        val iota1 = Wing("Advance", "Iota", "26", Cert.EN_C, generic = false)
        assertFalse("Iota is not Iota 2", FlightImport.wingMatches("Advance Iota 2", iota1))
        assertFalse("Iota is not Iota2", FlightImport.wingMatches("IOTA2 26", iota1))
        assertTrue("Iota with its size", FlightImport.wingMatches("Advance Iota 26", iota1))
        assertFalse("part of a word", FlightImport.wingMatches("Advance Iotaz 2", iota))
        assertFalse("Rush is not Rush 6", FlightImport.wingMatches("Ozone Rush 6", Wing("Ozone", "Rush", "", generic = false)))
    }

    @Test
    fun unmatchedImportsCountOnlyWhenThePilotSaysSo() {
        val root = tmp.newFolder("flights")
        val names = listOf("xctrack_kerio.igc", "flymaster_annecy.igc")
        val r = FlightImport.run(names.map { n -> ImportSource(n) { javaClass.getResourceAsStream("/igc/$n")!! } }, root, tmp.newFolder("t"), iota, "x")
        val gin = r.single { it.name == "flymaster_annecy.igc" }
        assertFalse(gin.wingMatched)
        assertEquals(setOf(gin.id), FlightImport.notCounted(root))
        // A recorded flight never counts as "not counted".
        FlightFiles.write(File(root, "20260101-100000"), "20260101-100000", ok("flymaster_annecy.igc").samples, emptyList())
        assertEquals(setOf(gin.id), FlightImport.notCounted(root))
        FlightImport.countFor(root, listOf(gin.id!!), iota)
        assertTrue(FlightImport.notCounted(root).isEmpty())
        val meta = FlightFiles.metaFrom(JSONObject(File(File(root, gin.id!!), FlightFiles.META).readText()))
        assertEquals(iota.name, meta.wing!!.name)
        assertEquals(FlightMeta.SOURCE_IMPORT, meta.source)
        assertEquals("flymaster_annecy.igc", meta.sourceName)
    }

    @Test
    fun oldMetaReadsAsRecordedByGarud() {
        val m = FlightFiles.metaFrom(JSONObject("""{"version":2,"app":"0.1.20","demo":false}"""))
        assertEquals(FlightMeta.SOURCE_GARUD, m.source)
        assertFalse(m.imported)
        assertNull(m.sourceName)
        val back = FlightFiles.metaFrom(FlightFiles.metaJson(FlightMeta(source = FlightMeta.SOURCE_IMPORT, sourceName = "a.igc", sourceGlider = "X")))
        assertEquals(FlightMeta(source = FlightMeta.SOURCE_IMPORT, sourceName = "a.igc", sourceGlider = "X", version = FlightFiles.VERSION), back)
    }

    @Test
    fun headerReadsBothDateForms() {
        assertEquals(utc(2025, 5, 17, 0, 0), FlightImport.header("AXCT\r\nHFDTEDATE:170525,01\r\n").dateMs)
        assertEquals(utc(2024, 8, 21, 0, 0), FlightImport.header("AXFM\r\nHFDTE210824\r\n").dateMs)
        assertEquals("", FlightImport.header("HFGTYGLIDERTYPE:NKN\r\n").glider)
        assertNull(FlightImport.header("AXXX\r\n").dateMs)
    }

    // ---------- chat 25: wrong-place fixes, slow loggers, files that stop at touch-down ----------

    @Test
    fun fixesInTheWrongPlaceAreDropped() {
        fun s(i: Int, lat: Double, lon: Double) = Sample(1_000L * i, lat, lon, 1000.0, null, 0f, 0f, null)
        // A logger that starts with its last known position, 5,000 km away, then finds itself.
        val stale = (0 until 12).map { s(it, 0.6, 35.5) }
        val flight = (12 until 400).map { s(it, 46.0 + it * 1e-4, 7.0) }
        assertEquals(flight, FlightImport.withoutJumps(stale + flight))
        // One fix thrown 30 km off in the middle: only that one goes.
        val thrown = flight.toMutableList().also { it[200] = it[200].copy(lon = 7.4) }
        assertEquals(flight.size - 1, FlightImport.withoutJumps(thrown).size)
        assertTrue(FlightImport.withoutJumps(thrown).none { it.lon == 7.4 })
        // A real gap (no fixes for ten minutes, 6 km on) is kept: that is 10 m/s, not a jump.
        val gap = flight.take(100) + (0 until 100).map { s(700 + it, 46.064 + it * 1e-4, 7.0) }
        assertEquals(gap, FlightImport.withoutJumps(gap))
        assertEquals(flight, FlightImport.withoutJumps(flight))
        // Two long pieces that do not join (the logger lost time): both kept, nothing is thrown away.
        val lost = flight.take(200) + (0 until 150).map { s(200 + it, 46.05 + it * 1e-4, 7.0) }
        assertEquals(lost, FlightImport.withoutJumps(lost))
    }

    /** The file [name] with only the first [keep] fixes, or one fix in every [every]. */
    private fun cutFile(name: String, keep: Int = Int.MAX_VALUE, every: Int = 1): ByteArray {
        var n = 0
        return String(bytes(name), Charsets.ISO_8859_1).lineSequence().filter { line ->
            if (!line.startsWith("B")) !line.startsWith("G") else { n++; n <= keep && (n - 1) % every == 0 }
        }.joinToString("\r\n").toByteArray(Charsets.ISO_8859_1)
    }

    @Test
    fun aFileFromASlowLoggerGetsItsLanding() {
        val full = ok("flymaster_annecy.igc")
        val landed = full.events.filterIsInstance<FlightEvent.Landing>().last().t
        for (every in listOf(4, 5, 10)) {
            val p = (FlightImport.prepare("slow.igc", cutFile("flymaster_annecy.igc", every = every)) as IgcPrepare.Ok).flight
            val l = p.events.filterIsInstance<FlightEvent.Landing>()
            assertEquals("one fix in $every", 1, l.size)
            assertTrue("one fix in $every: ${(l[0].t - landed) / 1000} s from the full file's landing", abs(l[0].t - landed) <= 30_000)
            assertTrue(p.events.any { it is FlightEvent.TakeOff })
        }
    }

    @Test
    fun aFileThatStopsAtTouchDownOrInTheAirGetsALanding() {
        val full = ok("flymaster_annecy.igc")
        val landed = full.events.filterIsInstance<FlightEvent.Landing>().last().t
        // Stops 20 s after touch-down, as a vario that switches itself off: the landing is where the moving stopped.
        val atTouchDown = full.samples.count { it.t <= landed + 20_000 }
        val a = (FlightImport.prepare("a.igc", cutFile("flymaster_annecy.igc", keep = atTouchDown)) as IgcPrepare.Ok).flight
        val la = a.events.filterIsInstance<FlightEvent.Landing>()
        assertEquals(1, la.size)
        assertEquals("the landing is the last event", la[0], a.events.last())
        assertTrue("${(la[0].t - landed) / 1000} s from the full file's landing", abs(la[0].t - landed) <= 25_000)
        // Stops in the air, ten minutes before landing: the landing is the last fix.
        val inAir = full.samples.count { it.t <= landed - 600_000 }
        val b = (FlightImport.prepare("b.igc", cutFile("flymaster_annecy.igc", keep = inAir)) as IgcPrepare.Ok).flight
        val lb = b.events.filterIsInstance<FlightEvent.Landing>()
        assertEquals(1, lb.size)
        assertTrue("${(b.samples.last().t - lb[0].t) / 1000} s before the last fix", b.samples.last().t - lb[0].t <= 5_000)
        // Every thermal entered is left.
        assertEquals(b.events.count { it is FlightEvent.ThermalEntered }, b.events.count { it is FlightEvent.ThermalLeft })
        // A whole file is not touched.
        assertEquals(full.events, FlightImport.landedAtEnd(full.samples, full.events))
    }
}
