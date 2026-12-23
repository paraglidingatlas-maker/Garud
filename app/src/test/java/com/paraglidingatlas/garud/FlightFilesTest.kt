package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.AccelPeak
import com.paraglidingatlas.garud.data.AccelPeaks
import com.paraglidingatlas.garud.data.Annotation
import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightEvent
import com.paraglidingatlas.garud.data.FlightExtras
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightJournal
import com.paraglidingatlas.garud.data.FlightMeta
import com.paraglidingatlas.garud.data.FlightNotes
import com.paraglidingatlas.garud.data.Igc
import com.paraglidingatlas.garud.data.SelfRating
import com.paraglidingatlas.garud.data.Stats
import com.paraglidingatlas.garud.data.VoiceNote
import com.paraglidingatlas.garud.data.WindPoint
import com.paraglidingatlas.garud.data.Wing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FlightFilesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val built = DemoFlights.build(seed = 5, startMs = 1_766_400_000_000, plannedS = 900)
    private val samples = built.first
    private val rr = built.second
    private val t0 = samples.first().t

    private val extras = FlightExtras(
        events = listOf(
            FlightEvent.TakeOff(t0 + 12_000),
            FlightEvent.ThermalEntered(t0 + 60_000, 1.42),
            FlightEvent.ThermalLeft(t0 + 400_000, 512.5, 340, 1.51),
            FlightEvent.GlideStarted(t0 + 430_000),
            FlightEvent.Marker(t0 + 500_000, "Big ears, then out, through the gap"),
            FlightEvent.Landing(t0 + 900_000)
        ),
        accel = listOf(AccelPeak(t0, 1.02f), AccelPeak(t0 + 1000, 1.37f)),
        wind = listOf(WindPoint(t0 + 90_000, 3.04, 263.0))
    )

    @Test
    fun versionTwoWritesAndReadsBack() {
        val dir = File(tmp.root, "f2")
        val wing = Wing("Advance", "Iota 2", "26", Cert.EN_C, generic = false, trimKmh = 39.0, referenceKg = 100.0)
        FlightFiles.write(dir, "f2", samples, rr, extras, FlightMeta(app = "0.1.17", wing = wing, demo = true))
        val notes = FlightNotes(
            SelfRating(4, 2, 3, "Tense near the ridge"),
            listOf(VoiceNote("voice-1.m4a", t0 + 900_000, 20_000)),
            listOf(Annotation(t0 + 300_000, "Turned too wide"))
        )
        FlightFiles.writeNotes(dir, notes)

        val f = FlightFiles.read(dir)!!
        assertEquals(samples.size, f.samples.size)
        assertEquals(rr.size, f.rr.size)
        assertEquals(extras.events, f.events)
        assertEquals(extras.accel, f.accel)
        assertEquals(extras.wind, f.wind)
        assertEquals(notes, f.notes)
        val meta = f.meta!!
        assertEquals(2, meta.version)
        assertEquals("0.1.17", meta.app)
        assertTrue(meta.demo)
        assertEquals(wing.copy(hoursOffset = 0.0), meta.wing)
    }

    @Test
    fun versionOneFolderStillOpens() {
        // Written the way builds up to 0.1.16 wrote it: four files, no extras.
        val dir = File(tmp.root, "v1").apply { mkdirs() }
        File(dir, "summary.json").writeText(FlightFiles.summaryJson(Stats.summarise("v1", samples, rr)).toString())
        File(dir, "flight.igc").writeText(Igc.write(samples))
        File(dir, "samples.csv").writeText("t_ms,lat,lon,gps_alt_m,baro_alt_m,speed_ms,vario_ms,hr_bpm\n" +
            samples.joinToString("") { FlightJournal.line(it) })
        File(dir, "rr.csv").writeText("t_ms,rr_ms\n" + rr.joinToString("") { "${it.t},${it.ms}\n" })

        val f = FlightFiles.read(dir)!!
        assertEquals("v1", f.summary.id)
        assertEquals(samples.size, f.samples.size)
        assertEquals(rr.size, f.rr.size)
        assertTrue(f.events.isEmpty() && f.accel.isEmpty() && f.wind.isEmpty())
        assertEquals(FlightNotes(), f.notes)
        assertNull(f.meta)
        // An old flight with no rr.csv at all.
        File(dir, "rr.csv").delete()
        assertTrue(FlightFiles.read(dir)!!.rr.isEmpty())
    }

    @Test
    fun damagedExtrasGiveEmptyListsNotAMissingFlight() {
        val dir = File(tmp.root, "bad")
        FlightFiles.write(dir, "bad", samples, rr, extras)
        File(dir, "events.csv").writeText("t_ms,type,value\n123,thermal_out,abc\nnonsense\n456,landing,\n789,unknown,1\n")
        File(dir, "accel.csv").writeText("garbage\u0000\n1,2,3\n")
        File(dir, "wind.csv").delete()
        File(dir, "notes.json").writeText("{ not json")
        File(dir, "meta.json").writeText("[]")

        val f = FlightFiles.read(dir)
        assertNotNull(f)
        assertEquals(listOf(FlightEvent.Landing(456)), f!!.events)
        assertTrue(f.accel.isEmpty())
        assertTrue(f.wind.isEmpty())
        assertEquals(FlightNotes(), f.notes)
        assertNull(f.meta)
        // Without the version 1 files there is no flight.
        File(dir, "summary.json").delete()
        assertNull(FlightFiles.read(dir))
    }

    @Test
    fun journalKeepsEventsAndAccelForRecovery() {
        val dir = File(tmp.root, "in-flight")
        val j = FlightJournal.openIn(dir)
        samples.take(30).forEach { j.add(it) }
        extras.events.take(2).forEach { j.addEvent(it) }
        extras.accel.forEach { j.addAccel(it) }
        extras.wind.forEach { j.addWind(it) }
        j.add(samples[30]) // the next fix flushes the accelerometer peaks
        // No discard: the app was killed here.
        val back = FlightJournal.read(dir)
        assertEquals(31, back.samples.size)
        assertEquals(extras.events.take(2), back.extras.events)
        assertEquals(extras.accel, back.extras.accel)
        assertEquals(extras.wind, back.extras.wind)
    }

    @Test
    fun accelerometerGivesOnePeakASecond() {
        val a = AccelPeaks()
        assertNull(a.add(10_100, 0f, 0f, 9.81f))
        assertNull(a.add(10_300, 0f, 3f, 12f))
        assertNull(a.add(10_900, 0f, 0f, 9.5f))
        val p = a.add(11_050, 0f, 0f, 9.81f)!!
        assertEquals(10_000, p.t)
        assertEquals(Math.sqrt(9.0 + 144.0) / 9.80665, p.g.toDouble(), 1e-4)
    }

    private fun crashedJournal(dir: File, n: Int) {
        val j = FlightJournal.openIn(dir)
        samples.take(n).forEach { j.add(it) }
        // No discard: the app was killed here.
    }

    @Test
    fun aFailedSaveKeepsTheJournalForTheNextStart() {
        val live = File(tmp.root, "in-flight")
        crashedJournal(live, 40)
        val failed = FlightJournal.recoverAll(live, recordingNow = false) { throw java.io.IOException("disk full") }
        assertTrue(failed.isEmpty())
        val kept = tmp.root.listFiles()!!.filter { it.name.startsWith(FlightJournal.RECOVERING) }
        assertEquals(1, kept.size)
        assertEquals(40, FlightJournal.read(kept[0]).samples.size)

        // Next start: the save works, the folder goes.
        val saved = ArrayList<Int>()
        val ids = FlightJournal.recoverAll(live, recordingNow = false) { saved += it.samples.size; "id-${saved.size}" }
        assertEquals(listOf("id-1"), ids)
        assertEquals(listOf(40), saved)
        assertTrue(tmp.root.listFiles()!!.none { it.name.startsWith(FlightJournal.RECOVERING) })
    }

    @Test
    fun aNewFlightKeepsItsOwnJournalDuringRecovery() {
        val live = File(tmp.root, "in-flight")
        crashedJournal(live, 40)
        // A new flight starts before recovery has run: the old journal is set aside, not deleted.
        val j = FlightJournal.openIn(live)
        samples.take(5).forEach { j.add(it) }
        val ids = FlightJournal.recoverAll(live, recordingNow = true) { "old-${it.samples.size}" }
        assertEquals(listOf("old-40"), ids)
        assertEquals(5, FlightJournal.read(live).samples.size) // the live journal is untouched
        // Too short to keep: dropped.
        FlightJournal.stash(live)
        assertTrue(FlightJournal.recoverAll(live, recordingNow = false) { "x" }.isEmpty())
        assertTrue(tmp.root.listFiles()!!.none { it.name.startsWith(FlightJournal.RECOVERING) })
    }
}
