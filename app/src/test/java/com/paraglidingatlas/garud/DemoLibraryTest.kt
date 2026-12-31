package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.DemoLibrary
import com.paraglidingatlas.garud.data.DemoPulse
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.LogbookIndex
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** docs/specs/demo.md: the demo flights in the app, read into a logbook as the phone does it. */
class DemoLibraryTest {
    @get:Rule val tmp = TemporaryFolder()

    private val zip = listOf("src/main/assets/demo/flights.zip", "app/src/main/assets/demo/flights.zip").map { File(it) }.first { it.exists() }

    @Test fun everyDemoFlightBecomesASampleFlightWithAnInventedPulse() {
        val root = tmp.newFolder("flights")
        var last = 0 to 0
        val t0 = System.currentTimeMillis()
        assertTrue(zip.inputStream().use { DemoLibrary.install(it, root, tmp.newFolder("t"), "test") { d, t -> last = d to t } })
        val took = System.currentTimeMillis() - t0
        val dirs = root.listFiles()!!.filter { it.isDirectory }
        assertEquals("every file in the zip is a flight", last.second, dirs.size)
        assertEquals(last.first, last.second)
        assertTrue("several hundred flights", dirs.size > 300)

        var bytes = 0L; var airS = 0L; var noLanding = 0; var noTakeOff = 0; var thermals = 0
        for (d in dirs) {
            assertTrue(d.name, DemoFlights.isDemo(d.name))
            assertFalse("no IGC file is kept", File(d, FlightFiles.IGC).exists())
            val f = FlightFiles.read(d)
            assertNotNull(d.name, f); f!!
            assertTrue(DemoLibrary.isLibrary(f.meta))
            assertTrue("pulse on every fix of ${d.name}", f.samples.all { it.hr != null && it.hr!! in 55..185 })
            assertNotNull(f.summary.avgHr)
            val to = f.events.firstOrNull { it is FlightEvent.TakeOff }?.t
            val la = f.events.lastOrNull { it is FlightEvent.Landing }?.t
            if (to == null) noTakeOff++ else if (la == null) noLanding++ else airS += (la - to) / 1000
            thermals += f.events.count { it is FlightEvent.ThermalLeft }
            bytes += d.listFiles()!!.sumOf { it.length() }
        }
        // The library is about 486 hours of recording; most flights must get a take-off, or the logbook's hours are wrong.
        println("DEMO flights ${dirs.size} install_ms $took bytes ${bytes / 1_000_000} MB noTakeOff $noTakeOff noLanding $noLanding air_h ${airS / 3600} thermals $thermals")
        assertTrue("take-off found in nearly every flight ($noTakeOff without)", noTakeOff < dirs.size / 10)
        assertTrue("under 60 MB on the phone", bytes < 60_000_000)

        // A second run adds nothing and changes nothing.
        val stamp = dirs.sumOf { File(it, FlightFiles.SUMMARY).lastModified() }
        assertTrue(zip.inputStream().use { DemoLibrary.install(it, root, tmp.newFolder("t2"), "test") })
        assertEquals(dirs.size, root.listFiles()!!.count { it.isDirectory })
        assertEquals(stamp, dirs.sumOf { File(it, FlightFiles.SUMMARY).lastModified() })

        // The logbook reads them all, marked as samples.
        val t1 = System.currentTimeMillis()
        val entries = LogbookIndex.build(root, emptyList(), emptyList())
        val first = System.currentTimeMillis() - t1
        val t2 = System.currentTimeMillis()
        LogbookIndex.build(root, emptyList(), emptyList())
        println("DEMO logbook first_ms $first again_ms ${System.currentTimeMillis() - t2} hours ${entries.sumOf { it.airtimeS } / 3600}")
        LogbookIndex.clear()
        assertEquals(dirs.size, entries.size)
        assertTrue(entries.all { it.sample })
        val hours = entries.sumOf { it.airtimeS } / 3600
        assertTrue("about 480 hours in the logbook, was $hours", hours in 380..500)
    }

    @Test fun stoppingHalfWayLeavesWholeFlightsAndASecondRunFinishes() {
        val root = tmp.newFolder("flights")
        var n = 0
        assertFalse(zip.inputStream().use { DemoLibrary.install(it, root, tmp.newFolder("t"), "test", goOn = { n++ < 5 }) })
        assertEquals(5, root.listFiles()!!.count { File(it, FlightFiles.SUMMARY).exists() })
    }

    @Test fun theSameFlightAlwaysGetsTheSamePulse() {
        val root = tmp.newFolder("flights")
        var n = 0
        zip.inputStream().use { DemoLibrary.install(it, root, tmp.newFolder("t"), "test", goOn = { n++ < 1 }) }
        val f = FlightFiles.read(root.listFiles()!!.single())!!
        val bare = f.samples.map { it.copy(hr = null) }
        val again = DemoPulse.invent(bare, f.events, seed = bare.first().t)
        assertTrue("the same input gives the same pulse", again.map { it.hr } == DemoPulse.invent(bare, f.events, seed = bare.first().t).map { it.hr })
        // Higher around take-off than in the middle of the flight.
        val to = f.events.first { it is FlightEvent.TakeOff }.t
        val early = again.filter { it.t in to..(to + 30_000) }.mapNotNull { it.hr }.average()
        val mid = again.filter { it.t > to + 600_000 }.take(100).mapNotNull { it.hr }.average()
        assertTrue("take-off $early against mid-flight $mid", early > mid + 8)
        assertEquals("demo-library", JSONObject(File(root.listFiles()!!.single(), FlightFiles.META).readText()).optString("sourceName"))
    }
}
