package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightImport
import com.paraglidingatlas.garud.data.IgcPrepare
import com.paraglidingatlas.garud.data.ImportOutcome
import com.paraglidingatlas.garud.data.ImportSource
import com.paraglidingatlas.garud.data.PulsePoint
import com.paraglidingatlas.garud.data.Sample
import com.paraglidingatlas.garud.data.Wing
import com.paraglidingatlas.garud.data.XctFile
import com.paraglidingatlas.garud.data.XctLink
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

// Strategy step 1: work with XCTrack.
class XctLinkTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val now = 1_800_000_000_000L
    private fun s(t: Long, hr: Int? = null) = Sample(t, 46.0, 8.0, 1000.0, null, 9f, 0f, hr)

    @Test fun theLineXcTrackReads() {
        assertEquals("\$XCTOD,72\r\n", XctLink.sentence(72))
        assertEquals("\$XCTOD,--\r\n", XctLink.sentence(null))
    }

    @Test fun theLineArrivesOnThePhoneItself() {
        DatagramSocket(0, InetAddress.getLoopbackAddress()).use { server ->
            server.soTimeout = 2_000
            DatagramSocket().use { c ->
                val b = XctLink.sentence(131).toByteArray(Charsets.US_ASCII)
                c.send(DatagramPacket(b, b.size, InetAddress.getLoopbackAddress(), server.localPort))
            }
            val p = DatagramPacket(ByteArray(64), 64)
            server.receive(p)
            assertEquals("\$XCTOD,131\r\n", String(p.data, 0, p.length, Charsets.US_ASCII))
        }
    }

    @Test fun onlyNewSettledIgcFilesAreRead() {
        val old = XctFile("1", "2026-12-01-XCT-ABC-01.igc", 5000, now - 86_400_000)
        val growing = XctFile("2", "2026-12-31-XCT-ABC-01.igc", 900, now - 20_000)
        val done = XctFile("3", "2026-12-30-XCT-ABC-01.IGC", 7000, now - XctLink.SETTLE_MS)
        val noTime = XctFile("4", "2026-12-29-XCT-ABC-01.igc", 7000, 0)
        val other = XctFile("5", "waypoints.wpt", 10, now - 86_400_000)
        val fresh = XctLink.fresh(listOf(growing, old, done, noTime, other), setOf(old.key), now)
        assertEquals(listOf("4", "3"), fresh.map { it.id })
        // The same file two minutes later, larger: a new key, so it is read once it has settled.
        val grown = growing.copy(size = 9000, modifiedMs = now)
        assertTrue(grown.key != growing.key)
        assertEquals(listOf("2"), XctLink.fresh(listOf(grown), setOf(old.key, done.key, noTime.key), now + XctLink.SETTLE_MS).map { it.id })
    }

    @Test fun rememberedKeysAreCapped() {
        val a = (1..XctLink.MAX_SEEN).map { "f$it" }
        val all = XctLink.remember(a, listOf("new1", "new2", "f5"))
        assertEquals(XctLink.MAX_SEEN, all.size)
        assertTrue("new2" in all && "f3" in all && "f1" !in all && "f2" !in all)
    }

    @Test fun pulseLogReadsBackAndSkipsRubbish() {
        val text = XctLink.LOG_HEADER + XctLink.logLine(PulsePoint(2000, 90, listOf(660, 670))) + XctLink.logLine(PulsePoint(1000, 88)) +
            "x,y,z\n3000,400,\n4000,95,100 700 9000\n"
        val log = XctLink.parseLog(text)
        assertEquals(listOf(1000L, 2000L, 4000L), log.map { it.t })
        assertEquals(listOf(660, 670), log[1].rrMs)
        assertEquals(listOf(700), log[2].rrMs)
    }

    @Test fun eachFixTakesThePulseNearestToIt() {
        val samples = (0 until 20).map { s(now + it * 1000L) } + s(now + 20_000, hr = 111)
        val pulse = listOf(PulsePoint(now - 2_000, 80), PulsePoint(now + 3_100, 90, listOf(650)), PulsePoint(now + 4_000, 100, listOf(600)), PulsePoint(now + 60_000, 120, listOf(500)))
        val out = XctLink.withPulse(samples, pulse)
        assertEquals(80, out[0].hr) // 2 s before the first fix
        assertEquals(90, out[3].hr)
        assertEquals(100, out[4].hr)
        assertEquals(100, out[9].hr) // 5 s after the last reading
        assertNull(out[10].hr) // too far from any reading
        assertEquals(111, out[20].hr) // its own pulse stays
        assertEquals(listOf(650, 600), XctLink.rrWithin(samples, pulse).map { it.ms })
        assertSame(samples, XctLink.withPulse(samples, emptyList()))
        assertSame(samples, XctLink.withPulse(samples, listOf(PulsePoint(now + 900_000, 99))))
    }

    @Test fun anXcTrackFlightIsSavedWithItsPulseAndItsFileUntouched() {
        val bytes = javaClass.getResource("/igc/xctrack_kerio.igc")!!.readBytes()
        val p = (FlightImport.prepare("kerio.igc", bytes) as IgcPrepare.Ok).flight
        val from = p.samples.first().t
        val pulse = p.samples.filterIndexed { i, _ -> i % 2 == 0 }.map { PulsePoint(it.t + 300, 100 + ((it.t - from) / 60_000L).toInt() % 40, listOf(600)) }
        val root = tmp.newFolder("flights")
        val items = FlightImport.run(
            listOf(ImportSource("kerio.igc") { bytes.inputStream() }), root, tmp.newFolder("t"), Wing(), "0.1.114",
            enrich = { XctLink.withPulse(it, pulse) }
        )
        assertEquals(ImportOutcome.IMPORTED, items.single().outcome)
        val dir = File(root, items.single().id!!)
        assertArrayEquals(bytes, File(dir, FlightFiles.IGC).readBytes())
        val summary = JSONObject(File(dir, FlightFiles.SUMMARY).readText())
        assertTrue("average pulse in the summary: $summary", summary.optInt("avgHr", 0) in 100..140)
        val saved = FlightFiles.allSamplesOf(dir)
        assertTrue(saved.count { it.hr != null } > saved.size * 9 / 10)
        assertTrue(File(dir, FlightFiles.RR).readText().lines().size > 100)
        // Without a kept pulse the same file imports as before.
        val plain = FlightImport.run(listOf(ImportSource("kerio.igc") { bytes.inputStream() }), tmp.newFolder("f2"), tmp.newFolder("t2"), Wing(), "x")
        assertEquals(ImportOutcome.IMPORTED, plain.single().outcome)
    }

    @Test fun aFlightStillGoingOnIsLeftForLater() {
        val bytes = javaClass.getResource("/igc/xctrack_kerio.igc")!!.readBytes()
        val root = tmp.newFolder("flights")
        val items = FlightImport.run(
            listOf(ImportSource("kerio.igc") { bytes.inputStream() }), root, tmp.newFolder("t"), Wing(), "x", accept = { false }
        )
        assertEquals(ImportOutcome.UNREADABLE, items.single().outcome)
        assertEquals(FlightImport.STILL_WRITTEN, items.single().reason)
        assertTrue(root.listFiles().isNullOrEmpty())
    }

    @Test fun aPulseThatFailsToLoadDoesNotStopTheImport() {
        val bytes = javaClass.getResource("/igc/xctrack_kerio.igc")!!.readBytes()
        val items = FlightImport.run(
            listOf(ImportSource("kerio.igc") { bytes.inputStream() }), tmp.newFolder("flights"), tmp.newFolder("t"), Wing(), "x",
            enrich = { throw IllegalStateException("disk") }
        )
        assertEquals(ImportOutcome.IMPORTED, items.single().outcome)
    }
}
