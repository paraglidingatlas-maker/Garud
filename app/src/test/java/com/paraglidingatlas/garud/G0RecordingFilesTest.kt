package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Backup
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightMeta
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.TourRole
import com.paraglidingatlas.garud.data.TourSample
import com.paraglidingatlas.garud.data.TourSession
import com.paraglidingatlas.garud.data.TourTag
import com.paraglidingatlas.garud.data.TourTags
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** G0 pre-work, E2 (mock fixes) and E5 (tour tag). */
class G0RecordingFilesTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun fix(t: Long) = com.paraglidingatlas.garud.data.Sample(t, 0.6, 35.5, 1500.0, 1480.0, 8f, 0f, null)

    @Test
    fun aRecoveredJournalKeepsItsMockFixes() {
        // Review fix: the mock count is kept in the journal, so a recovered recording still never counts.
        val live = File(tmp.root, "in-flight")
        val j = com.paraglidingatlas.garud.data.FlightJournal.openIn(live)
        (0 until 40).forEach { j.add(fix(1_798_000_000_000L + it * 1000L)) }
        assertEquals(0, com.paraglidingatlas.garud.data.FlightJournal.read(live).mockFixes)
        j.setMockFixes(1) // written on the first one
        assertEquals(1, com.paraglidingatlas.garud.data.FlightJournal.read(live).mockFixes)
        j.setMockFixes(2) // not every fix
        assertEquals(1, com.paraglidingatlas.garud.data.FlightJournal.read(live).mockFixes)
        j.setMockFixes(com.paraglidingatlas.garud.data.FlightJournal.MOCK_EVERY)
        assertEquals(com.paraglidingatlas.garud.data.FlightJournal.MOCK_EVERY, com.paraglidingatlas.garud.data.FlightJournal.read(live).mockFixes)
        j.writeMockFixes(37) // the exact count when the journal is closed
        // The app was killed here: recovery saves the flight with the count.
        var mocks = -1
        val ids = com.paraglidingatlas.garud.data.FlightJournal.recoverAll(live, recordingNow = false) { mocks = it.mockFixes; "id" }
        assertEquals(listOf("id"), ids)
        assertEquals(37, mocks)
        // A resumed journal keeps it too.
        val again = com.paraglidingatlas.garud.data.FlightJournal.openIn(live)
        (0 until 20).forEach { again.add(fix(1_798_000_100_000L + it * 1000L)) }
        again.setMockFixes(1)
        val now = System.currentTimeMillis()
        again.writeActive(com.paraglidingatlas.garud.data.ActiveFlight(startMs = now - 60_000, updatedMs = now))
        again.close()
        assertEquals(1, com.paraglidingatlas.garud.data.FlightJournal.resumeIn(live, now)!!.contents.mockFixes)
        // The recording service restores it on resume and passes it on at recovery.
        val service = File("src/main/java/com/paraglidingatlas/garud/record/RecordingService.kt").readText()
        assertTrue(service.contains("mockFixes = r.contents.mockFixes"))
        assertTrue(File("src/main/java/com/paraglidingatlas/garud/data/FlightJournal.kt").readText().contains("mockFixes = j.mockFixes"))
    }

    @Test
    fun metaKeepsMockFixesAndImportTime() {
        val m = FlightMeta(app = "0.1.54", mockFixes = 12, importedMs = 1_766_000_000_000)
        val back = FlightFiles.metaFrom(JSONObject(FlightFiles.metaJson(m).toString()))
        assertEquals(12, back.mockFixes)
        assertEquals(1_766_000_000_000, back.importedMs)
    }

    @Test
    fun metaWithoutTheFieldsReadsZeroAndNull() {
        val old = JSONObject("""{"version":2,"app":"0.1.50","demo":false,"source":"garud"}""")
        val m = FlightFiles.metaFrom(old)
        assertEquals(0, m.mockFixes)
        assertNull(m.importedMs)
    }

    @Test
    fun negativeMockCountReadsAsZero() {
        assertEquals(0, FlightFiles.metaFrom(JSONObject("""{"mockFixes":-3}""")).mockFixes)
    }

    @Test
    fun pilotLevelRoundTripsAndUnknownIsDropped() {
        val p = Prefs(pilotLevel = "club")
        assertEquals(p, Prefs.fromMap(p.toMap().filterValues { it != null }))
        assertEquals("", Prefs.fromMap(p.toMap().filterValues { it != null } + (Prefs.KEY_PILOT_LEVEL to "ace")).pilotLevel)
        assertEquals("", Prefs.fromMap(emptyMap<String, Any>()).pilotLevel)
    }

    @Test
    fun tourTagRoundTrip() {
        val t = TourTag("ABC234", "Kerio week", TourRole.PILOT, sample = false)
        val dir = tmp.newFolder("f")
        FlightFiles.writeTour(dir, t)
        assertEquals(t, FlightFiles.readTour(dir))
        assertFalse(File(dir, FlightFiles.TOUR + ".tmp").exists())
    }

    @Test
    fun tourTagOnlyInAGroupAndSampleGroupMarked() {
        assertNull(TourTags.of(TourSession()))
        val guide = TourTags.of(TourSession(TourRole.GUIDE, "ABC234", "Bir trip"))!!
        assertEquals(TourRole.GUIDE, guide.role)
        assertFalse(guide.sample)
        assertTrue(TourTags.of(TourSession(TourRole.PILOT, "ABC234", TourSample.NAME))!!.sample)
        assertNull(TourTags.decode("not json"))
        assertNull(FlightFiles.readTour(tmp.newFolder("none")))
    }

    @Test
    fun newFlightFilesAreKnownToTheBackup() {
        for (n in listOf(FlightFiles.JUDGEMENT, FlightFiles.TOUR, FlightFiles.CUT, FlightFiles.SEGMENTS)) assertNotNull(n, Backup.capFor(n))
        assertTrue(Backup.ALL_EXTRAS.containsAll(listOf("game/state.json", "game/activity.json", "game/limits-history.json")))
        assertFalse(Backup.ALL_EXTRAS.contains("game/facts.json"))
    }

    @Test
    fun backupRulesListTheGameFilesButNotTheCache() {
        for (name in listOf("data_extraction_rules.xml", "backup_rules.xml")) {
            val xml = File("src/main/res/xml/$name").readText()
            for (f in listOf("game/state.json", "game/activity.json", "game/limits-history.json")) assertTrue("$name: $f", xml.contains("path=\"$f\""))
            assertFalse(xml.contains("facts.json\""))
        }
    }
}
