package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Backup
import com.paraglidingatlas.garud.data.BackupExtras
import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightImport
import com.paraglidingatlas.garud.data.FlightSummary
import com.paraglidingatlas.garud.data.FlightTask
import com.paraglidingatlas.garud.data.Gear
import com.paraglidingatlas.garud.data.GearLog
import com.paraglidingatlas.garud.data.ImportSource
import com.paraglidingatlas.garud.data.LiveResult
import com.paraglidingatlas.garud.data.LiveStatePrefs
import com.paraglidingatlas.garud.data.Logbook
import com.paraglidingatlas.garud.data.LogbookEntry
import com.paraglidingatlas.garud.data.LogbookFilter
import com.paraglidingatlas.garud.data.LogbookIndex
import com.paraglidingatlas.garud.data.Place
import com.paraglidingatlas.garud.data.ReadinessCheck
import com.paraglidingatlas.garud.data.ReportSend
import com.paraglidingatlas.garud.data.Reports
import com.paraglidingatlas.garud.data.Scrub
import com.paraglidingatlas.garud.data.TpKind
import com.paraglidingatlas.garud.data.Turnpoint
import com.paraglidingatlas.garud.data.Wing
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.TimeZone

// Wave 5 data-side review fixes
class Wave5DataFixTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val iota = Wing("Advance", "Iota 2", "26", Cert.EN_C, generic = false)

    // ---------- 1: live state out of the backed-up prefs ----------

    @Test
    fun liveStateMovesOnceAndTheNewFileWins() {
        val old = mapOf("tour.code" to "ABC123", "alerts.open.1" to 5L, "alarm.savedVolume" to 4, "set.units" to "metric", "set.oaipKey" to "k")
        val p = LiveStatePrefs.plan(old, emptyMap<String, Any>(), restored = false)
        assertEquals(setOf("tour.code", "alerts.open.1", "alarm.savedVolume"), p.copy.keys)
        assertEquals(p.copy.keys, p.remove)
        // A start cut off after the new file was written: both hold the key; the new value is kept.
        val again = LiveStatePrefs.plan(old, mapOf("tour.code" to "NEWER1"), restored = false)
        assertFalse("never copy old over new", "tour.code" in again.copy)
        assertTrue("tour.code" in again.remove)
        // Restored from another phone: deleted, never moved.
        val restored = LiveStatePrefs.plan(old, emptyMap<String, Any>(), restored = true)
        assertTrue(restored.copy.isEmpty())
        assertEquals(setOf("tour.code", "alerts.open.1", "alarm.savedVolume"), restored.remove)
        // Settings, the OpenAIP key included, stay where they are.
        assertTrue(LiveStatePrefs.plan(mapOf("set.oaipKey" to "k"), emptyMap<String, Any>(), false).remove.isEmpty())
    }

    // ---------- 2: reports are dropped only on bad_input ----------

    @Test
    fun reportsWaitUnlessRefusedForGood() {
        assertEquals(ReportSend.SENT, Reports.outcome(LiveResult.Ok(Unit)))
        assertEquals(ReportSend.DROP, Reports.outcome(LiveResult.Failed(LiveResult.BAD_INPUT)))
        listOf("http_404", "http_401", "http_403", "http_500", "http_503", LiveResult.BUSY, "bad_response", "unknown").forEach {
            assertEquals(it, ReportSend.RETRY, Reports.outcome(LiveResult.Failed(it)))
        }
        assertEquals(ReportSend.RETRY, Reports.outcome(LiveResult.Failed(LiveResult.OFFLINE, offline = true)))
    }

    @Test
    fun onlyFilesTheServerAcceptedCountAsSent() = runBlocking {
        val d = tmp.newFolder("reports")
        val first = Reports.writeFeedback(d, "one", 1_000L)
        val second = Reports.writeFeedback(d, "two", 2_000L)
        // The first goes, the second waits: the second is not "Sent".
        var n = 0
        val sent = Reports.sendQueuedNames(d, "install1234") { if (n++ == 0) ReportSend.SENT else ReportSend.RETRY }
        assertEquals(setOf(first.name), sent)
        assertFalse(second.name in sent)
        assertTrue(second.exists())
        // Refused for good: removed, but still not "Sent".
        val dropped = Reports.sendQueuedNames(d, "install1234") { ReportSend.DROP }
        assertTrue(dropped.isEmpty())
        assertFalse(second.exists())
    }

    // ---------- 3: a flight with its IGC only still opens ----------

    @Test
    fun aFlightWithoutSamplesIsReadFromItsIgc() {
        val root = tmp.newFolder("flights")
        val r = FlightImport.run(listOf(ImportSource("a.igc") { javaClass.getResourceAsStream("/igc/flymaster_annecy.igc")!! }),
            root, tmp.newFolder("t"), iota, "x")
        val dir = File(root, r.single().id!!)
        val full = FlightFiles.read(dir)!!
        assertTrue(File(dir, FlightFiles.SAMPLES).delete())
        val fromIgc = FlightFiles.read(dir)
        assertNotNull("opens without samples.csv", fromIgc)
        assertEquals(full.samples.size, fromIgc!!.samples.size)
        assertEquals(full.samples.first().t, fromIgc.samples.first().t)
        assertEquals(full.samples.last().lat, fromIgc.samples.last().lat, 1e-5)
        assertNotNull("the duplicate check still knows it", FlightImport.keyOf(dir))
        assertNotNull(LogbookIndex.firstFix(dir))
    }

    @Test
    fun aZipFlightWithItsIgcOnlyIsRestored() {
        val root = tmp.newFolder("flights")
        FlightImport.run(listOf(ImportSource("a.igc") { javaClass.getResourceAsStream("/igc/flymaster_annecy.igc")!! }),
            root, tmp.newFolder("t"), iota, "x")
        val dir = root.listFiles()!!.single()
        File(dir, FlightFiles.SAMPLES).delete()
        val out = ByteArrayOutputStream()
        Backup.export(root, out, null, false)
        val empty = tmp.newFolder("empty")
        val res = Backup.restore(ByteArrayInputStream(out.toByteArray()), empty, File(tmp.root, "st"))
        assertEquals(1, res.added)
        assertNotNull(FlightFiles.read(File(empty, dir.name)))
    }

    // ---------- 6: gear, places, readiness and tasks in the zip ----------

    private val task = FlightTask("Annecy 40", listOf(
        Turnpoint(Place("Forclaz", 45.81, 6.24, 1250.0), 400.0, TpKind.TAKEOFF),
        Turnpoint(Place("Montmin", 45.80, 6.27, 1400.0), 1000.0, TpKind.TURN),
        Turnpoint(Place("Doussard", 45.78, 6.22, 450.0), 400.0, TpKind.TURN)
    ))

    @Test
    fun extrasGoIntoTheZipAndComeBack() {
        val root = tmp.newFolder("flights")
        val gear = GearLog(wingName = iota.name, harnessMake = "Woody Valley", reservePackedMs = 1_700_000_000_000)
        val places = listOf(Place("Doussard", 45.78, 6.22, 450.0), Place("Talloires", 45.84, 6.21, 450.0))
        val checks = listOf(ReadinessCheck(1_700_000_000_000, sleepH = 7.5, reactionMs = 320), ReadinessCheck(1_700_086_400_000, sleepH = 6.0))
        val extras = BackupExtras.export(gear, places, places[0], checks, listOf(task))
        assertEquals(Backup.EXTRAS, extras.keys)
        val out = ByteArrayOutputStream()
        Backup.export(root, out, null, false, extras = extras)
        val r = Backup.restore(ByteArrayInputStream(out.toByteArray()), tmp.newFolder("other"), File(tmp.root, "st"))
        assertNull(r.error)
        assertEquals(extras, r.extras)
        assertEquals("only README.txt is skipped", 1, r.skippedFiles)

        // Into an empty phone: everything comes back.
        val m = BackupExtras.merge(r.extras, emptyList(), null, emptyList(), emptyList(), GearLog())
        assertEquals(places, m.places)
        assertEquals(places[0], m.goal)
        assertEquals(checks, m.readiness)
        assertEquals(listOf("Annecy 40"), m.tasks.map { it.name })
        assertEquals(3, m.tasks.single().points.size)
        assertEquals(gear, m.gear)
        assertEquals("2 places, the goal, 1 task, 2 readiness checks and the gear log added.", m.text)
    }

    @Test
    fun extrasNeverReplaceWhatIsOnThePhone() {
        val zipPlaces = listOf(Place("Doussard", 45.78, 6.22, 450.0), Place("Talloires", 45.84, 6.21, 450.0))
        val zipChecks = listOf(ReadinessCheck(1_000, sleepH = 5.0), ReadinessCheck(2_000, sleepH = 6.0))
        val extras = BackupExtras.export(GearLog(harnessMake = "Old"), zipPlaces, zipPlaces[1], zipChecks, listOf(task))
        val localPlaces = listOf(Place("doussard", 1.0, 2.0, 3.0))
        val localGoal = Place("Home", 0.0, 0.0, 0.0)
        val localChecks = listOf(ReadinessCheck(2_000, sleepH = 8.0), ReadinessCheck(3_000))
        val localTask = task.copy(points = task.points.take(2))
        val m = BackupExtras.merge(extras, localPlaces, localGoal, localChecks, listOf(localTask), GearLog(harnessMake = "New"))
        assertEquals("the phone's own place of the same name stays", listOf(localPlaces[0], zipPlaces[1]), m.places)
        assertEquals(localGoal, m.goal)
        assertEquals(1, m.placesAdded)
        assertEquals("the phone's own task of the same name stays", listOf(localTask), m.tasks)
        assertEquals(listOf(1_000L, 2_000L, 3_000L), m.readiness.map { it.timeMs })
        assertEquals("the phone's check of the same time stays", 8.0, m.readiness[1].sleepH!!, 0.0)
        assertEquals(1, m.checksAdded)
        assertNull("gear only into an empty log", m.gear)
        assertTrue(m.gearKept)
        assertEquals("1 place and 1 readiness check added. Gear log on this phone kept.", m.text)
        // A gear log with only the wing name taken from settings is still empty.
        assertNotNull(BackupExtras.merge(extras, emptyList(), null, emptyList(), emptyList(), GearLog(wingName = "X")).gear)
        assertEquals("", BackupExtras.merge(emptyMap(), emptyList(), null, emptyList(), emptyList(), null).text)
    }

    @Test
    fun damagedExtrasAreLeftOut() {
        val m = BackupExtras.merge(
            mapOf(Backup.PLACES to "{oops", Backup.TASKS to "[1,2]", Backup.READINESS to "nope", Backup.GEAR to "[]"),
            emptyList(), null, emptyList(), emptyList(), null
        )
        assertTrue(m.places.isEmpty() && m.tasks.isEmpty() && m.readiness.isEmpty() && m.gear == null)
    }

    // ---------- 13: restore moves a whole folder or nothing ----------

    @Test
    fun placeLeavesNoHalfFlight() {
        val root = tmp.newFolder("flights")
        val src = tmp.newFolder("src", "20250101-100000")
        File(src, FlightFiles.SUMMARY).writeText("{}")
        assertTrue(Backup.place(src, root, "20250101-100000"))
        assertTrue(File(root, "20250101-100000/summary.json").exists())
        // Already there: refused, nothing changed.
        val again = tmp.newFolder("src2", "20250101-100000")
        File(again, FlightFiles.SUMMARY).writeText("{\"x\":1}")
        assertFalse(Backup.place(again, root, "20250101-100000"))
        assertEquals("{}", File(root, "20250101-100000/summary.json").readText())
        // A missing source: nothing left behind.
        assertFalse(Backup.place(File(tmp.root, "gone"), root, "20250101-110000"))
        assertFalse(File(root, "20250101-110000").exists())
        assertTrue(root.listFiles()!!.none { it.name.startsWith(Backup.STAGING) })
    }

    // ---------- 8: imported flights count by the pilot's answer ----------

    @Test
    fun importedFlightsCountByTheirMetaNotTheirDate() {
        val day = 86_400_000L
        val flights = listOf(
            FlightSummary("a", 10 * day, 3600, 2000, 2f, 10f, null, null, null),
            FlightSummary("imp", 1 * day, 7200, 2000, 2f, 10f, null, null, null)
        )
        val log = GearLog(wingSinceMs = 5 * day)
        assertEquals(1.0, Gear.loggedHours(flights, log.wingSinceMs), 1e-9)
        assertEquals("counted import before the since date", 3.0, Gear.wingHours(Wing(generic = false), log, flights, counted = setOf("imp")), 1e-9)

        val root = tmp.newFolder("flights")
        val r = FlightImport.run(listOf("xctrack_kerio.igc", "flymaster_annecy.igc").map { n -> ImportSource(n) { javaClass.getResourceAsStream("/igc/$n")!! } },
            root, tmp.newFolder("t"), iota, "x")
        val matched = r.filter { it.wingMatched }.map { it.id!! }.toSet()
        val other = r.filter { !it.wingMatched }.map { it.id!! }.toSet()
        val g = FlightImport.gearImports(root, iota)
        assertEquals(matched, g.counted)
        assertEquals(other, g.notCounted)
        // Another wing in settings: none of them count for it.
        val rush = Wing("Ozone", "Rush 6", "MS", generic = false)
        assertTrue(FlightImport.gearImports(root, rush).counted.isEmpty())
        // "Just rename": the counted flights follow the wing.
        val renamed = iota.copy(model = "IOTA 2", size = "27")
        FlightImport.relabel(root, iota.name, renamed)
        assertEquals(matched, FlightImport.gearImports(root, renamed).counted)
    }

    // ---------- 11: an unreadable notes.json is never written over ----------

    @Test
    fun brokenNotesAreNotWrittenOver() {
        val root = tmp.newFolder("flights")
        val (samples, rr) = DemoFlights.build(seed = 4, startMs = 1_766_400_000_000, plannedS = 600)
        val id = FlightImport.idFor(samples.first().t)
        val dir = File(root, id)
        FlightFiles.write(dir, id, samples, rr)
        File(dir, FlightFiles.NOTES).writeText("{\"rating\": {broken")
        assertNull(FlightFiles.updateNotesIfReadable(dir) { it.copy(site = "X") })
        val near = Place("Nearby", samples.first().lat, samples.first().lon, 0.0)
        val e = LogbookIndex.entry(dir, emptyList(), listOf(near))
        assertEquals("{\"rating\": {broken", File(dir, FlightFiles.NOTES).readText())
        assertEquals("the name is shown, not stored", "Nearby", e!!.site)
        // A missing file is written as before.
        File(dir, FlightFiles.NOTES).delete()
        assertEquals("Y", FlightFiles.updateNotesIfReadable(dir) { it.copy(site = "Y") }!!.site)
        assertEquals("Y", FlightFiles.readNotes(dir).site)
    }

    // ---------- 12: scrubbing ----------

    @Test
    fun scrubCatchesShortCoordinatesFirstNamesPlacesAndNotes() {
        val p = Scrub.Personal(
            names = listOf("Anna Kamau", "Jo"),
            places = listOf("Doussard landing", "Bir"),
            notes = listOf("Strong thermals over the ridge, landed out")
        )
        val s = Scrub.text(
            "Anna said: at 46.12, 6.98 then lat 45.81 and 6.24E; Kamau too. Landed at Doussard landing. " +
                "Note: Strong thermals over the ridge, landed out. Joanna and Annabel are other people. Bir is a site.", p
        )
        listOf("46.12", "6.98", "45.81", "6.24", "Anna said", "Kamau", "Doussard", "Strong thermals", "Bir is").forEach {
            assertFalse("$it left in: $s", s.contains(it))
        }
        assertTrue("whole words only: $s", s.contains("Joanna") && s.contains("Annabel"))
        assertTrue(s.contains(Scrub.NAME) && s.contains(Scrub.SITE) && s.contains(Scrub.NOTE) && s.contains(Scrub.PLACE))
        // Versions, line numbers and short decimals alone stay.
        val trace = "App 0.1.40 on Android 14.0\n\tat a.B.c(Stats.kt:123) took 1.25 s"
        assertEquals(trace, Scrub.text(trace, p))
    }

    // ---------- 16: the logbook search ----------

    @Test
    fun searchTextIsMadeOncePerEntry() {
        val e = LogbookEntry("x", 1_798_106_400_000L, 3600, 10f, 2000, null, "Bir", "Iota", "Windy", false, false)
        val utc = TimeZone.getTimeZone("UTC")
        val first = e.searchText(utc)
        assertTrue(first === e.searchText(utc))
        assertTrue(Logbook.matches(e, "bir dec 2026", utc))
        assertEquals(1, Logbook.filter(listOf(e), LogbookFilter(query = "24 december"), utc).size)
        assertTrue(Logbook.filter(listOf(e), LogbookFilter(query = "annecy"), utc).isEmpty())
    }
}
