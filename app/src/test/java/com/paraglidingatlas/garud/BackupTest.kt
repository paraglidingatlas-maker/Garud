package com.paraglidingatlas.garud

import com.paraglidingatlas.garud.data.Backup
import com.paraglidingatlas.garud.data.Cert
import com.paraglidingatlas.garud.data.DemoFlights
import com.paraglidingatlas.garud.data.FlightFiles
import com.paraglidingatlas.garud.data.FlightImport
import com.paraglidingatlas.garud.data.FlightNotes
import com.paraglidingatlas.garud.data.ImportSource
import com.paraglidingatlas.garud.data.Prefs
import com.paraglidingatlas.garud.data.SelfRating
import com.paraglidingatlas.garud.data.Sos
import com.paraglidingatlas.garud.data.SpeedUnit
import com.paraglidingatlas.garud.data.Wing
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
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// Wave 5, R6
class BackupTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** A logbook with a recorded flight (notes and a voice note), an imported one and a sample flight. */
    private fun logbook(): File {
        val root = tmp.newFolder("flights")
        val (samples, rr) = DemoFlights.build(seed = 3, startMs = 1_766_400_000_000, plannedS = 600)
        val id = FlightImport.idFor(samples.first().t)
        val dir = File(root, id)
        FlightFiles.write(dir, id, samples, rr)
        FlightFiles.writeNotes(dir, FlightNotes(SelfRating(2, 4, 3, "Smooth")))
        File(dir, "voice-1766400300000.m4a").writeBytes(ByteArray(3000) { (it * 7).toByte() })
        File(dir, "notes.json.tmp").writeText("half") // not something to export
        FlightImport.run(listOf(ImportSource("a.igc") { javaClass.getResourceAsStream("/igc/flymaster_annecy.igc")!! }),
            root, tmp.newFolder("t"), Wing(), "x")
        val demo = DemoFlights.PREFIX + "20251101-090000"
        FlightFiles.write(File(root, demo), demo, samples, rr)
        return root
    }

    private fun exportBytes(root: File, samples: Boolean = false, settings: JSONObject? = null): ByteArray {
        val out = ByteArrayOutputStream()
        Backup.export(root, out, settings, samples)
        return out.toByteArray()
    }

    private fun names(zip: ByteArray): List<String> = ZipInputStream(ByteArrayInputStream(zip)).use { z ->
        generateSequence { z.nextEntry }.map { it.name }.toList()
    }

    private fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> for ((n, b) in entries) { z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
        return out.toByteArray()
    }

    private fun tree(root: File): Map<String, ByteArray> =
        root.walkTopDown().filter { it.isFile }.associate { it.relativeTo(root).path to it.readBytes() }

    @Test
    fun exportThenRestoreGivesTheSameFiles() {
        val root = logbook()
        val zip = exportBytes(root)
        val n = names(zip)
        assertTrue(n.contains(Backup.README))
        assertFalse("samples left out", n.any { it.contains(DemoFlights.PREFIX) })
        assertFalse("temporary files left out", n.any { it.endsWith(".tmp") })
        val empty = tmp.newFolder("restored")
        val r = Backup.restore(ByteArrayInputStream(zip), empty, tmp.newFolder("staging"))
        assertNull(r.error)
        assertEquals(2, r.added)
        assertEquals(0, r.alreadyHere)
        val before = tree(root).filterKeys { !it.startsWith(DemoFlights.PREFIX) && !it.endsWith(".tmp") }
        val after = tree(empty)
        assertEquals(before.keys, after.keys)
        for ((k, v) in before) assertArrayEquals(k, v, after[k])
        assertEquals("Added 2 flights", r.text)
    }

    @Test
    fun samplesOnlyWhenAsked() {
        val root = logbook()
        assertTrue(names(exportBytes(root, samples = true)).any { it.startsWith("flights/" + DemoFlights.PREFIX) })
        assertEquals(2, Backup.flightDirs(root, includeSamples = false).size)
        assertEquals(3, Backup.flightDirs(root, includeSamples = true).size)
    }

    @Test
    fun restoreSkipsFlightsAlreadyHereAndNeverOverwrites() {
        val root = logbook()
        val zip = exportBytes(root)
        val id = Backup.flightDirs(root, false).first().name
        val notes = File(File(root, id), FlightFiles.NOTES)
        notes.writeText("""{"changed":true}""")
        val r = Backup.restore(ByteArrayInputStream(zip), root, tmp.newFolder("staging"))
        assertNull(r.error)
        assertEquals(0, r.added)
        assertEquals(2, r.alreadyHere)
        assertEquals("""{"changed":true}""", notes.readText())
        assertEquals("Added 0 flights, 2 already here", r.text)
    }

    @Test
    fun theSameFlightUnderAnotherIdIsAlreadyHere() {
        // Imported once as an IGC file, then a zip from another phone has it under another id.
        val root = logbook()
        val zip = exportBytes(root)
        val other = tmp.newFolder("other")
        val r1 = Backup.restore(ByteArrayInputStream(zip), other, tmp.newFolder("s1"))
        assertEquals(2, r1.added)
        val imported = other.listFiles()!!.first { FlightFiles.read(it)!!.meta!!.imported }
        val renamed = File(other, "20240821-124001")
        assertTrue(imported.renameTo(renamed))
        File(renamed, FlightFiles.SUMMARY).writeText(File(renamed, FlightFiles.SUMMARY).readText().replace(imported.name, renamed.name))
        val zip2 = exportBytes(other)
        val r2 = Backup.restore(ByteArrayInputStream(zip2), root, tmp.newFolder("s2"))
        assertEquals(0, r2.added)
        assertEquals(2, r2.alreadyHere)
    }

    @Test
    fun zipSlipAndOddNamesAreRefused() {
        val ok = "flights/20250101-100000/summary.json" to "{}".toByteArray()
        val bad = listOf(
            "../evil.txt", "/etc/passwd", "flights/../../evil", "flights/20250101-100000/../../../x",
            "flights\\20250101-100000\\summary.json", "C:/x", "flights/./summary.json"
        )
        for (name in bad) {
            val root = tmp.newFolder()
            val staging = File(tmp.root, "staging-" + root.name)
            val r = Backup.restore(ByteArrayInputStream(zipOf(ok, name to "x".toByteArray())), root, staging)
            assertNotNull(name, r.error)
            assertEquals(name, 0, r.added)
            assertTrue(name, root.list()!!.isEmpty())
            assertFalse(name, staging.exists())
            assertFalse(name, File(tmp.root.parentFile, "evil.txt").exists())
        }
        assertNotNull(Backup.restore(ByteArrayInputStream(zipOf("flights/../x/summary.json" to "{}".toByteArray())), tmp.newFolder(), File(tmp.root, "s9")).error)
        assertNotNull("odd folder name", Backup.restore(ByteArrayInputStream(zipOf("flights/a b/summary.json" to "{}".toByteArray())), tmp.newFolder(), File(tmp.root, "s8")).error)
    }

    @Test
    fun unknownFilesAreSkippedAndDamagedFlightsLeftOut() {
        val root = tmp.newFolder("r")
        val zip = zipOf(
            "flights/20250101-100000/summary.json" to "{not json".toByteArray(),
            "flights/20250101-100000/samples.csv" to "t_ms\n".toByteArray(),
            "flights/20250101-100000/run.sh" to "rm -rf /".toByteArray(),
            "other/file.txt" to "x".toByteArray()
        )
        val r = Backup.restore(ByteArrayInputStream(zip), root, File(tmp.root, "st"))
        assertNull(r.error)
        assertEquals(0, r.added)
        assertEquals(1, r.damaged)
        assertEquals(2, r.skippedFiles)
        assertTrue(root.list()!!.isEmpty())
    }

    @Test
    fun oversizeEntriesAreRefused() {
        val big = ByteArray(2 * 1024 * 1024) { 'a'.code.toByte() } // summary.json may be 1 MB at most
        val r = Backup.restore(ByteArrayInputStream(zipOf("flights/20250101-100000/summary.json" to big)), tmp.newFolder(), File(tmp.root, "st"))
        assertNotNull(r.error)
        assertTrue(r.error!!, r.error!!.contains("larger"))
        assertEquals(1L * 1024 * 1024, Backup.capFor("summary.json"))
        assertNotNull(Backup.capFor("voice-1766400300000-2.m4a"))
        assertNull(Backup.capFor("voice-x.m4a"))
        assertNull(Backup.capFor("../summary.json"))
    }

    @Test
    fun notAZip() {
        val r = Backup.restore(ByteArrayInputStream("hello, this is not a zip".toByteArray()), tmp.newFolder(), File(tmp.root, "st"))
        // An empty stream of entries: nothing to add, no error needed, but nothing written either.
        assertEquals(0, r.added)
    }

    @Test
    fun settingsWithoutSecrets() {
        val p = Prefs(openAipKey = "SECRET-KEY-123", pilotName = "Wanjiru", speed = SpeedUnit.KT,
            wing = Wing("Ozone", "Rush 6", "MS", Cert.EN_B, generic = false), bodyKg = 72.5, liveOn = true)
        val json = Backup.settingsJson(p, Sos.Contact("Joseph", "+254700000000"))
        val text = json.toString()
        assertFalse(text.contains("SECRET-KEY-123"))
        assertFalse(text.contains("oaipKey"))
        assertTrue(text.contains("Wanjiru"))
        // Through the zip and back.
        val root = tmp.newFolder("f")
        val out = ByteArrayOutputStream()
        Backup.export(root, out, json, false)
        val r = Backup.restore(ByteArrayInputStream(out.toByteArray()), tmp.newFolder("g"), File(tmp.root, "st"))
        val back = Backup.prefsFrom(r.settings!!, Prefs(openAipKey = "MINE"))!!
        assertEquals(p.copy(openAipKey = "MINE", welcomeDone = true), back)
        assertEquals(Sos.Contact("Joseph", "+254700000000"), Backup.sosFrom(r.settings!!))
        assertNull(Backup.prefsFrom(JSONObject("""{"app":"other"}"""), Prefs()))
    }
}
